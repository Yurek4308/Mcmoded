package io.github.yurek4308.livingseasons;

import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * One knock on a loaded slope breaks the snow loose. The crack runs along the slope while the snow
 * races downhill, picks up more on its way and piles up where the ground levels out.
 */
public final class Avalanche {
	private static final int LOOSE_DEPTH = 3;
	private static final int MAX_RUNNING = 3;
	private static final int MAX_COLUMNS = 2400;
	private static final int CRACKS_PER_STEP = 70;
	private static final int MAX_STEPS = 400;
	private static final int REACH = 72;
	private static final int PILE = 44;
	private static final int TOP_SPEED = 26;
	/** Slower than this, the snow begins to settle. */
	private static final int SETTLING_SPEED = 18;

	private static final List<Avalanche> RUNNING = new ArrayList<>();

	private final ServerLevel level;
	private final BlockPos origin;
	private final ArrayDeque<Long> cracks = new ArrayDeque<>();
	private final LongOpenHashSet cracked = new LongOpenHashSet();
	private Map<Long, Flow> flows = new HashMap<>();
	private int steps;

	private static final class Flow {
		int mass;
		int momentum;
		Direction direction;

		Flow(int mass, int momentum, Direction direction) {
			this.mass = mass;
			this.momentum = momentum;
			this.direction = direction;
		}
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
		level.playSound(null, pos, SoundEvents.SNOW_BREAK, SoundSource.WEATHER, 6.0F, 0.5F);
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
		for (int i = 0; i <= MAX_STEPS && !RUNNING.isEmpty(); i++) {
			RUNNING.removeIf(avalanche -> !avalanche.step());
		}
	}

	private void crack(int x, int z) {
		if (Math.abs(x - origin.getX()) <= REACH && Math.abs(z - origin.getZ()) <= REACH
				&& cracked.size() < MAX_COLUMNS && Snow.isLoaded(level, x, z) && cracked.add(ChunkPos.asLong(x, z))) {
			cracks.add(ChunkPos.asLong(x, z));
		}
	}

	private boolean isLoose(int x, int z) {
		return Snow.depth(level, x, z) >= LOOSE_DEPTH && downhill(x, z) != null;
	}

	/** The way the slope falls, or null on level ground. */
	private Direction downhill(int x, int z) {
		int here = Snow.surface(level, x, z);
		Direction steepest = null;
		int best = Snow.LAYERS_PER_BLOCK * 2 - 1;
		for (Direction side : Direction.Plane.HORIZONTAL) {
			int nx = x + side.getStepX() * 3;
			int nz = z + side.getStepZ() * 3;
			if (Snow.isLoaded(level, nx, nz)) {
				int drop = here - Snow.surface(level, nx, nz);
				if (drop > best) {
					best = drop;
					steepest = side;
				}
			}
		}
		return steepest;
	}

	private boolean step() {
		RandomSource random = level.getRandom();
		Map<Long, Flow> next = new HashMap<>();
		for (int i = 0; i < CRACKS_PER_STEP && !cracks.isEmpty(); i++) {
			long column = cracks.poll();
			int x = ChunkPos.getX(column);
			int z = ChunkPos.getZ(column);
			Direction direction = downhill(x, z);
			int depth = Snow.depth(level, x, z);
			if (direction == null || depth < LOOSE_DEPTH) {
				continue;
			}
			join(next, x, z, new Flow(Snow.remove(level, x, z, depth - 1), 12, direction));
			for (Direction side : Direction.Plane.HORIZONTAL) {
				crack(x + side.getStepX(), z + side.getStepZ());
			}
		}
		for (Map.Entry<Long, Flow> entry : flows.entrySet()) {
			move(next, ChunkPos.getX(entry.getKey()), ChunkPos.getZ(entry.getKey()), entry.getValue(), random);
		}
		flows = next;
		sweepAway();
		showClouds(random);
		return ++steps < MAX_STEPS && !(flows.isEmpty() && cracks.isEmpty());
	}

	private void move(Map<Long, Flow> next, int x, int z, Flow flow, RandomSource random) {
		int here = Snow.surface(level, x, z);
		Direction lowest = flow.direction;
		int best = Integer.MIN_VALUE;
		for (Direction side : Direction.Plane.HORIZONTAL) {
			int nx = x + side.getStepX();
			int nz = z + side.getStepZ();
			if (Snow.isLoaded(level, nx, nz)) {
				// Going straight on is worth half a block of height.
				int drop = here - Snow.surface(level, nx, nz) + (side == flow.direction ? 4 : 0);
				if (drop > best) {
					best = drop;
					lowest = side;
				}
			}
		}
		if (best == Integer.MIN_VALUE) {
			return;
		}
		int nx = x + lowest.getStepX();
		int nz = z + lowest.getStepZ();
		int drop = here - Snow.surface(level, nx, nz);
		if (drop >= 4) {
			// Downhill: speed up and tear more snow loose.
			int depth = Snow.depth(level, nx, nz);
			if (depth >= LOOSE_DEPTH && flow.mass < 160) {
				flow.mass += Snow.remove(level, nx, nz, depth - 1);
			}
			join(next, nx, nz, new Flow(flow.mass, Math.min(TOP_SPEED, flow.momentum + 3), lowest));
			return;
		}
		// Level ground: lose speed, then leave snow behind and fan out.
		if (flow.momentum < SETTLING_SPEED) {
			int dropped = flow.momentum <= 0 ? flow.mass : Math.max(1, flow.mass / (flow.momentum / 3 + 2));
			flow.mass -= Snow.pour(level, x, z, dropped, PILE);
		}
		if (flow.mass <= 0 || flow.momentum <= -8) {
			return;
		}
		Direction direction = flow.direction;
		if (random.nextInt(6) == 0) {
			direction = random.nextBoolean() ? direction.getClockWise() : direction.getCounterClockWise();
		}
		nx = x + direction.getStepX();
		nz = z + direction.getStepZ();
		if (!Snow.isLoaded(level, nx, nz)) {
			return;
		}
		boolean blocked = Snow.surface(level, nx, nz) > Snow.surface(level, x, z) + Snow.LAYERS_PER_BLOCK;
		if (blocked) {
			// Against a wall it piles up right there.
			flow.mass -= Snow.pour(level, x, z, Math.max(1, flow.mass / 2), PILE);
			nx = x;
			nz = z;
		}
		join(next, nx, nz, new Flow(flow.mass, flow.momentum - 2, flow.direction));
	}

	private static void join(Map<Long, Flow> flows, int x, int z, Flow flow) {
		if (flow.mass > 0) {
			flows.merge(ChunkPos.asLong(x, z), flow, (a, b) -> {
				Flow stronger = a.mass >= b.mass ? a : b;
				return new Flow(a.mass + b.mass, Math.max(a.momentum, b.momentum), stronger.direction);
			});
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
					|| entity.getY() * Snow.LAYERS_PER_BLOCK > Snow.surface(level, pos.getX(), pos.getZ()) + 16) {
				continue;
			}
			entity.hurt(level.damageSources().freeze(), 2.0F);
			entity.setTicksFrozen(Math.min(entity.getTicksRequiredToFreeze(), entity.getTicksFrozen() + 30));
			entity.push(flow.direction.getStepX() * 0.5, 0.2, flow.direction.getStepZ() * 0.5);
			entity.hurtMarked = true;
		}
	}

	private void showClouds(RandomSource random) {
		if (flows.isEmpty()) {
			return;
		}
		int every = Math.max(1, flows.size() / 70);
		int skip = random.nextInt(every);
		for (long column : flows.keySet()) {
			if (skip-- > 0) {
				continue;
			}
			skip = every - 1;
			int x = ChunkPos.getX(column);
			int z = ChunkPos.getZ(column);
			double y = Snow.surface(level, x, z) / (double) Snow.LAYERS_PER_BLOCK + 0.6;
			for (ServerPlayer player : level.players()) {
				level.sendParticles(player, ParticleTypes.CLOUD, true, x + 0.5, y, z + 0.5, 4, 0.8, 0.7, 0.8, 0.05);
				level.sendParticles(player, new BlockParticleOption(ParticleTypes.BLOCK, Blocks.SNOW_BLOCK.defaultBlockState()),
						true, x + 0.5, y, z + 0.5, 4, 0.6, 0.4, 0.6, 0.1);
			}
		}
		if (steps % 5 == 0) {
			long column = flows.keySet().iterator().next();
			BlockPos pos = Snow.top(level, ChunkPos.getX(column), ChunkPos.getZ(column));
			level.playSound(null, pos, SoundEvents.POWDER_SNOW_BREAK, SoundSource.WEATHER, 5.0F, 0.5F);
		}
	}
}
