package io.github.yurek4308.livingseasons;

import it.unimi.dsi.fastutil.longs.LongLinkedOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * One knock on a loaded slope breaks the snow loose. The crack runs along the slope while the snow
 * races downhill, picks up more on its way and buries what stands where the ground levels out.
 *
 * <p>The sliding itself is worked out on a map of columns in memory. The world only sees the result of
 * each step, so a big avalanche costs few block changes.
 */
public final class Avalanche {
	private static final int LOOSE_DEPTH = 3;
	private static final int MAX_RUNNING = 3;
	private static final int MAX_COLUMNS = 4000;
	private static final int CRACKS_PER_STEP = 70;
	private static final int MAX_STEPS = 400;
	private static final int REACH = 80;
	private static final int TOP_SPEED = 34;
	/** Slower than this, the snow begins to settle. */
	private static final int SETTLING_SPEED = 10;
	private static final int HEAVIEST = 800;
	/** Settled debris is heavy and wet. It stands steeper than fresh snow. */
	private static final int STEEPEST = 12;
	private static final int ROLLING_DISTANCE = 14;
	/** Snow swells up when it is torn apart. */
	private static final int SWELLING = 3;
	/** In the end the piles slump until no side is steeper than this. */
	private static final int REST_ANGLE = 4;
	/** So much stays behind on a slope. It is too little to slide again. */
	private static final int THIN_COVER = 2;
	private static final int SLUMPING_TICKS = 15;
	private static final int SLUMPS_PER_TICK = 4;
	/** Columns written to the world per tick. The rest waits, so that a big avalanche does not freeze the game. */
	private static final int MAX_UPDATES = 600;

	private static final List<Avalanche> RUNNING = new ArrayList<>();

	private final ServerLevel level;
	private final BlockPos origin;
	private final ArrayDeque<Long> cracks = new ArrayDeque<>();
	private final LongOpenHashSet cracked = new LongOpenHashSet();
	private final Map<Long, Column> columns = new HashMap<>();
	private final LongLinkedOpenHashSet changed = new LongLinkedOpenHashSet();
	private Map<Long, Flow> flows = new HashMap<>();
	private int steps;
	private int slumping;

	/** Ground height and snow depth of one column, in layers. */
	private static final class Column {
		final int ground;
		final boolean holdsSnow;
		int depth;

		Column(int ground, int depth, boolean holdsSnow) {
			this.ground = ground;
			this.depth = depth;
			this.holdsSnow = holdsSnow;
		}

		int surface() {
			return ground + depth;
		}
	}

	private record Flow(int mass, int momentum, Direction direction) {
	}

	private Avalanche(ServerLevel level, BlockPos origin) {
		this.level = level;
		this.origin = origin;
	}

	/** @return true if the snow around this point came loose */
	public static boolean trigger(ServerLevel level, BlockPos pos) {
		if (!SeasonConfig.get().avalanches || level.dimension() != Level.OVERWORLD || RUNNING.size() >= MAX_RUNNING) {
			return false;
		}
		Avalanche avalanche = new Avalanche(level, pos);
		for (int x = -2; x <= 2; x++) {
			for (int z = -2; z <= 2; z++) {
				avalanche.crack(pos.getX() + x, pos.getZ() + z);
			}
		}
		avalanche.cracks.removeIf(column -> !avalanche.isLoose(ChunkPos.getX(column), ChunkPos.getZ(column)));
		if (avalanche.cracks.isEmpty()) {
			return false;
		}
		RUNNING.add(avalanche);
		level.playSound(null, pos, SeasonSounds.AVALANCHE, SoundSource.WEATHER, 1.0F, 1.0F);
		return true;
	}

	static void tickAll(ServerLevel overworld) {
		RUNNING.removeIf(avalanche -> !avalanche.step());
	}

	static void clear() {
		RUNNING.clear();
	}

	public static boolean isAnyRunning() {
		return !RUNNING.isEmpty();
	}

	/** For tests: lets everything that is sliding come to rest at once. */
	public static void finishAll() {
		for (int i = 0; i <= MAX_STEPS * 2 && !RUNNING.isEmpty(); i++) {
			RUNNING.removeIf(avalanche -> !avalanche.step());
		}
	}

	/** What is known about a column, or null outside the loaded world. */
	private Column column(int x, int z) {
		long key = ChunkPos.asLong(x, z);
		Column column = columns.get(key);
		if (column == null && Snow.isLoaded(level, x, z)) {
			int ground = level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z) * Snow.LAYERS_PER_BLOCK;
			column = new Column(ground, Snow.depth(level, x, z), Snow.accepts(level, x, z, true));
			columns.put(key, column);
		}
		return column;
	}

	private void setDepth(int x, int z, Column column, int depth) {
		column.depth = depth;
		changed.add(ChunkPos.asLong(x, z));
	}

	private void crack(int x, int z) {
		if (Math.abs(x - origin.getX()) <= REACH && Math.abs(z - origin.getZ()) <= REACH
				&& cracked.size() < MAX_COLUMNS && Snow.isLoaded(level, x, z) && cracked.add(ChunkPos.asLong(x, z))) {
			cracks.add(ChunkPos.asLong(x, z));
		}
	}

	private boolean isLoose(int x, int z) {
		Column column = column(x, z);
		return column != null && column.depth >= LOOSE_DEPTH && downhill(x, z) != null;
	}

	/** The way the slope falls, or null on level ground. */
	private Direction downhill(int x, int z) {
		int here = column(x, z).surface();
		Direction steepest = null;
		int best = Snow.LAYERS_PER_BLOCK * 2 - 1;
		for (Direction side : Direction.Plane.HORIZONTAL) {
			Column below = column(x + side.getStepX() * 3, z + side.getStepZ() * 3);
			if (below != null && here - below.surface() > best) {
				best = here - below.surface();
				steepest = side;
			}
		}
		return steepest;
	}

	private boolean step() {
		RandomSource random = level.getRandom();
		if (slumping == 0) {
			slide(random);
			if (++steps >= MAX_STEPS || flows.isEmpty() && cracks.isEmpty()) {
				flows = new HashMap<>();
				cracks.clear();
				slumping = 1;
			}
		} else if (slumping <= SLUMPING_TICKS) {
			slumping++;
			for (int i = 0; i < SLUMPS_PER_TICK; i++) {
				slump();
			}
		}
		applyChanges();
		sweepAway();
		showClouds(random);
		return slumping <= SLUMPING_TICKS || !changed.isEmpty();
	}

	private void slide(RandomSource random) {
		Map<Long, Flow> next = new HashMap<>();
		for (int i = 0; i < CRACKS_PER_STEP && !cracks.isEmpty(); i++) {
			long key = cracks.poll();
			int x = ChunkPos.getX(key);
			int z = ChunkPos.getZ(key);
			Column column = column(x, z);
			Direction direction = column == null || column.depth < LOOSE_DEPTH ? null : downhill(x, z);
			if (direction == null) {
				continue;
			}
			join(next, x, z, new Flow((column.depth - 1) * SWELLING, 12, direction));
			setDepth(x, z, column, 1);
			for (Direction side : Direction.Plane.HORIZONTAL) {
				crack(x + side.getStepX(), z + side.getStepZ());
			}
		}
		for (Map.Entry<Long, Flow> entry : flows.entrySet()) {
			move(next, ChunkPos.getX(entry.getKey()), ChunkPos.getZ(entry.getKey()), entry.getValue(), random);
		}
		flows = next;
	}

	private void move(Map<Long, Flow> next, int x, int z, Flow flow, RandomSource random) {
		Column here = column(x, z);
		if (here == null) {
			return;
		}
		Direction lowest = null;
		int best = Integer.MIN_VALUE;
		for (Direction side : Direction.Plane.HORIZONTAL) {
			Column there = column(x + side.getStepX(), z + side.getStepZ());
			if (there != null) {
				int drop = here.surface() - there.surface();
				// Going straight on is worth a block of height, and turning back costs one.
				drop += side == flow.direction ? 8 : side == flow.direction.getOpposite() ? -10 : 0;
				if (drop > best) {
					best = drop;
					lowest = side;
				}
			}
		}
		if (lowest == null) {
			return;
		}
		int nx = x + lowest.getStepX();
		int nz = z + lowest.getStepZ();
		Column there = column(nx, nz);
		if (here.surface() - there.surface() >= 4) {
			// Downhill: speed up and tear more snow loose. Bumps in the debris give no speed, only real slopes do.
			int mass = flow.mass;
			if (there.depth >= LOOSE_DEPTH && mass < HEAVIEST) {
				mass += (there.depth - 1) * SWELLING;
				setDepth(nx, nz, there, 1);
			}
			boolean slope = here.ground - there.ground >= 4;
			join(next, nx, nz, new Flow(mass, slope ? Math.min(TOP_SPEED, flow.momentum + 3) : flow.momentum - 1, lowest));
			return;
		}
		// Level ground: lose speed, then leave snow behind and fan out.
		int mass = flow.mass;
		if (flow.momentum < SETTLING_SPEED) {
			mass -= pour(x, z, flow.momentum <= 0 ? mass : Math.max(1, mass / (flow.momentum / 3 + 2)));
		}
		if (mass <= 0 || flow.momentum <= -8) {
			return;
		}
		Direction direction = flow.direction;
		if (random.nextInt(6) == 0) {
			direction = random.nextBoolean() ? direction.getClockWise() : direction.getCounterClockWise();
		}
		nx = x + direction.getStepX();
		nz = z + direction.getStepZ();
		there = column(nx, nz);
		if (there == null) {
			return;
		}
		int rise = there.surface() - here.surface();
		if (rise > Math.max(8, flow.momentum)) {
			// Against a wall it piles up until it can climb over.
			mass -= pour(x, z, Math.max(1, mass / 2));
			join(next, x, z, new Flow(mass, flow.momentum - 2, flow.direction));
		} else {
			join(next, nx, nz, new Flow(mass, flow.momentum - 2 - Math.max(0, rise) / 6, flow.direction));
		}
	}

	private static void join(Map<Long, Flow> flows, int x, int z, Flow flow) {
		if (flow.mass > 0) {
			flows.merge(ChunkPos.asLong(x, z), flow, (a, b) -> new Flow(a.mass + b.mass, Math.max(a.momentum, b.momentum),
					a.mass >= b.mass ? a.direction : b.direction));
		}
	}

	/** Leaves debris on the map of columns. It rolls on from piles that stand too steep. */
	private int pour(int x, int z, int amount) {
		int placed = 0;
		while (placed < amount) {
			int px = x;
			int pz = z;
			Column at = column(x, z);
			for (int hop = 0; hop < ROLLING_DISTANCE; hop++) {
				int lowest = at.surface() - STEEPEST;
				Direction down = null;
				for (Direction side : Direction.Plane.HORIZONTAL) {
					Column there = column(px + side.getStepX(), pz + side.getStepZ());
					if (there != null && there.surface() < lowest) {
						lowest = there.surface();
						down = side;
					}
				}
				if (down == null) {
					break;
				}
				px += down.getStepX();
				pz += down.getStepZ();
				at = column(px, pz);
			}
			if (at.depth >= Snow.DEEPEST) {
				break;
			}
			if (at.holdsSnow) {
				setDepth(px, pz, at, at.depth + 1);
			}
			placed++;
		}
		return placed;
	}

	/** Piles that are too steep settle sideways. This carries the snow over and around houses, and smooths the debris. */
	private void slump() {
		long[] debris = columns.keySet().stream().mapToLong(Long::longValue).toArray();
		for (long key : debris) {
			Column here = columns.get(key);
			if (here.depth <= THIN_COVER) {
				continue;
			}
			int x = ChunkPos.getX(key);
			int z = ChunkPos.getZ(key);
			int lowest = here.surface() - REST_ANGLE;
			Direction down = null;
			for (Direction side : Direction.Plane.HORIZONTAL) {
				Column there = column(x + side.getStepX(), z + side.getStepZ());
				if (there != null && there.holdsSnow && there.surface() < lowest && there.depth < Snow.DEEPEST) {
					lowest = there.surface();
					down = side;
				}
			}
			if (down != null) {
				int nx = x + down.getStepX();
				int nz = z + down.getStepZ();
				Column there = column(nx, nz);
				int shift = Math.min((here.surface() - lowest - REST_ANGLE) / 2 + 1, here.depth - THIN_COVER);
				shift = Math.min(shift, Snow.DEEPEST - there.depth);
				setDepth(x, z, here, here.depth - shift);
				setDepth(nx, nz, there, there.depth + shift);
			}
		}
	}

	private void applyChanges() {
		for (int i = 0; i < MAX_UPDATES && !changed.isEmpty(); i++) {
			long key = changed.removeFirstLong();
			int x = ChunkPos.getX(key);
			int z = ChunkPos.getZ(key);
			Column column = columns.get(key);
			int difference = column.depth - Snow.depth(level, x, z);
			if (difference > 0) {
				Snow.add(level, x, z, difference, Snow.DEEPEST, true, true);
			} else if (difference < 0) {
				Snow.remove(level, x, z, -difference);
			}
		}
	}

	private void sweepAway() {
		if (flows.isEmpty()) {
			return;
		}
		AABB area = new AABB(origin).inflate(REACH * 2.0, 128.0, REACH * 2.0);
		for (LivingEntity entity : level.getEntitiesOfClass(LivingEntity.class, area)) {
			BlockPos pos = entity.blockPosition();
			Flow flow = flows.get(ChunkPos.asLong(pos.getX(), pos.getZ()));
			if (flow == null || flow.momentum <= 0 || entity.isSpectator()
					|| entity.getY() * Snow.LAYERS_PER_BLOCK > column(pos.getX(), pos.getZ()).surface() + 16) {
				continue;
			}
			entity.hurt(level.damageSources().freeze(), 2.0F);
			entity.setTicksFrozen(Math.min(entity.getTicksRequiredToFreeze(), entity.getTicksFrozen() + 30));
			entity.push(flow.direction.getStepX() * 0.5, 0.2, flow.direction.getStepZ() * 0.5);
			entity.hurtMarked = true;
			if (entity instanceof ServerPlayer player) {
				Feats.sweptAway(player);
			}
		}
	}

	private void showClouds(RandomSource random) {
		if (flows.isEmpty()) {
			return;
		}
		int every = Math.max(1, flows.size() / 70);
		int skip = random.nextInt(every);
		for (long key : flows.keySet()) {
			if (skip-- > 0) {
				continue;
			}
			skip = every - 1;
			int x = ChunkPos.getX(key);
			int z = ChunkPos.getZ(key);
			double y = column(x, z).surface() / (double) Snow.LAYERS_PER_BLOCK + 0.6;
			for (ServerPlayer player : level.players()) {
				level.sendParticles(player, ParticleTypes.CLOUD, true, x + 0.5, y, z + 0.5, 4, 0.8, 0.7, 0.8, 0.05);
				level.sendParticles(player, new BlockParticleOption(ParticleTypes.BLOCK, Blocks.SNOW_BLOCK.defaultBlockState()),
						true, x + 0.5, y, z + 0.5, 4, 0.6, 0.4, 0.6, 0.1);
			}
		}
		if (steps % 70 == 0) {
			long key = flows.keySet().iterator().next();
			BlockPos front = Snow.top(level, ChunkPos.getX(key), ChunkPos.getZ(key));
			level.playSound(null, front, SeasonSounds.AVALANCHE, SoundSource.WEATHER, 1.0F, 1.0F);
		}
	}
}
