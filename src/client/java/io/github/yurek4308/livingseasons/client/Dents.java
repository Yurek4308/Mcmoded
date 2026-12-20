package io.github.yurek4308.livingseasons.client;

import io.github.yurek4308.livingseasons.RoofSnowBlock;
import io.github.yurek4308.livingseasons.SeasonClock;
import io.github.yurek4308.livingseasons.SnowyPlantBlock;
import io.github.yurek4308.livingseasons.Weather;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Footprints that really go down into snow, sand and mud. For every block that somebody has stepped on this remembers
 * how deep each of its 16 by 16 dots has been pressed, and {@link DentedModel} builds the block that way.
 */
final class Dents {
	static final int DOTS = DentShapes.DOTS;
	private static final int MOST = 3000;
	/** Every block is looked after once in this many ticks. */
	private static final int REFRESH = 40;
	/** Sections are built again at most this often, however many animals run around in them. */
	private static final int REDRAW_TICKS = 3;

	/** What a block looks like now. The arrays are never changed, because other threads build the world from them. */
	private static final Map<Long, byte[]> DEPTHS = new ConcurrentHashMap<>();
	private static final Map<Long, Patch> PATCHES = new ConcurrentHashMap<>();
	private static final List<Long> ORDER = new ArrayList<>();
	private static final Set<Long> REDRAW = new HashSet<>();
	private static int cursor;

	private static final class Patch {
		int surface;
		/** How much of it ought to have been filled up by now, but has not yet. */
		float filled;
	}

	private Dents() {
	}

	static void reset() {
		DEPTHS.clear();
		PATCHES.clear();
		ORDER.clear();
		REDRAW.clear();
	}

	static int count() {
		return DEPTHS.size();
	}

	/** Depths of a block in dots, west to east and then north to south, or null if nobody has stepped on it. */
	@Nullable
	static byte[] at(BlockPos pos) {
		return DEPTHS.isEmpty() ? null : DEPTHS.get(pos.asLong());
	}

	/** Height of the upper side in dots, or 0 for blocks that do not give way. */
	static int surfaceOf(BlockState state) {
		if (state.getBlock() instanceof RoofSnowBlock) {
			return 0;
		}
		if (state.getBlock() instanceof SnowLayerBlock) {
			int layers = state.getValue(SnowLayerBlock.LAYERS);
			return layers * 2 - (layers < 8 && state.getBlock() instanceof SnowyPlantBlock plant && plant.isLow() ? 1 : 0);
		}
		return state.is(Blocks.SNOW_BLOCK) || state.is(Blocks.SAND) || state.is(Blocks.RED_SAND) || state.is(Blocks.MUD) ? DOTS : 0;
	}

	/** How deep a foot goes. Thin snow ends at the ground. */
	private static int deepest(BlockState state, int surface, int wanted) {
		int soft = state.is(BlockTags.SAND) ? 1 : 2;
		return Math.min(wanted + soft - 2, surface <= 2 ? 1 : surface - 1);
	}

	/**
	 * Presses a foot into the ground.
	 *
	 * @param y height of the soles
	 * @param depth 2 for a step, 1 for something light, more for a fall
	 */
	static void press(ClientLevel level, PrintArt.Foot foot, double x, double y, double z, float turn, float half, float stretch, boolean mirrored, int depth) {
		Map<Long, byte[]> changed = new HashMap<>();
		DentShapes.press(foot, x, z, turn, half, stretch, mirrored, depth, (dotX, dotZ, wanted) -> {
			BlockPos pos = soil(level, Math.floorDiv(dotX, DOTS), y, Math.floorDiv(dotZ, DOTS));
			if (pos == null) {
				return;
			}
			BlockState state = level.getBlockState(pos);
			int deep = deepest(state, surfaceOf(state), wanted);
			if (deep <= 0) {
				return;
			}
			byte[] depths = changed.computeIfAbsent(pos.asLong(), key -> {
				byte[] before = DEPTHS.get(key);
				return before == null ? new byte[DOTS * DOTS] : before.clone();
			});
			int at = Math.floorMod(dotZ, DOTS) * DOTS + Math.floorMod(dotX, DOTS);
			depths[at] = (byte) Math.max(depths[at], deep);
		});
		changed.forEach((key, depths) -> {
			if (DEPTHS.put(key, depths) == null) {
				ORDER.add(key);
			}
			Patch patch = PATCHES.computeIfAbsent(key, k -> new Patch());
			patch.surface = surfaceOf(level.getBlockState(BlockPos.of(key)));
			patch.filled = 0.0F;
			redraw(key);
		});
		while (ORDER.size() > MOST) {
			forget(level.getRandom().nextInt(ORDER.size()));
		}
	}

	/** The soft block whose upper side is about where the soles are, or null. */
	@Nullable
	private static BlockPos soil(ClientLevel level, int x, double y, int z) {
		BlockPos pos = BlockPos.containing(x, y + 0.15, z);
		for (int i = 0; i < 2; i++) {
			int surface = surfaceOf(level.getBlockState(pos));
			// Soles sink into snow and mud by an eighth of a block, that is how the game has it.
			if (surface > 0) {
				return Math.abs(pos.getY() + surface / 16.0 - y) < 0.2 && !level.getBlockState(pos.above()).canOcclude() ? pos : null;
			}
			if (!level.getBlockState(pos).getCollisionShape(level, pos).isEmpty()) {
				return null;
			}
			pos = pos.below();
		}
		return null;
	}

	private static void redraw(long key) {
		int x = BlockPos.getX(key);
		int y = SectionPos.blockToSectionCoord(BlockPos.getY(key));
		int z = BlockPos.getZ(key);
		// Walls between two blocks belong to the deeper one, which may lie in the next section.
		for (int dx = -1; dx <= 1; dx++) {
			for (int dz = -1; dz <= 1; dz++) {
				if (dx == 0 || dz == 0) {
					REDRAW.add(SectionPos.asLong(SectionPos.blockToSectionCoord(x + dx), y, SectionPos.blockToSectionCoord(z + dz)));
				}
			}
		}
	}

	private static void forget(int index) {
		long key = ORDER.get(index);
		ORDER.set(index, ORDER.getLast());
		ORDER.removeLast();
		DEPTHS.remove(key);
		PATCHES.remove(key);
		redraw(key);
	}

	static void tick(Minecraft client, ClientLevel level) {
		int share = ORDER.size() / REFRESH + 1;
		for (int i = 0; i < share && !ORDER.isEmpty(); i++) {
			cursor = (cursor + 1) % ORDER.size();
			if (!lookAfter(level, ORDER.get(cursor))) {
				forget(cursor);
			}
		}
		if (level.getGameTime() % REDRAW_TICKS == 0L && !REDRAW.isEmpty()) {
			for (long section : REDRAW) {
				client.levelRenderer.setSectionDirty(SectionPos.x(section), SectionPos.y(section), SectionPos.z(section));
			}
			REDRAW.clear();
		}
	}

	/** @return false once nothing is left of the prints in a block */
	private static boolean lookAfter(ClientLevel level, long key) {
		BlockPos pos = BlockPos.of(key);
		BlockState state = level.getBlockState(pos);
		int surface = surfaceOf(state);
		Patch patch = PATCHES.get(key);
		byte[] depths = DEPTHS.get(key);
		if (surface == 0 || patch == null || depths == null || level.getBlockState(pos.above()).canOcclude()) {
			return false;
		}
		int raised = surface - patch.surface;
		patch.surface = surface;
		if (raised > 0) {
			// Fresh snow on top covers as much as it is thick.
			return fill(level.getRandom(), key, depths, raised, 1.0F);
		}
		patch.filled += loss(level, state, pos) * REFRESH;
		if (patch.filled < 0.15F) {
			return true;
		}
		float part = patch.filled;
		patch.filled = 0.0F;
		return fill(level.getRandom(), key, depths, 1, part);
	}

	/** Share of the dots that rise by one every tick. */
	private static float loss(ClientLevel level, BlockState state, BlockPos pos) {
		float wind = SeasonClock.isRunning() ? SeasonClock.windStrength() : 0.1F;
		float severity = SeasonClock.severity();
		boolean open = level.canSeeSky(pos.above());
		boolean falling = open && level.isRaining();
		if (state.is(BlockTags.SAND)) {
			return 1.0F / 5000.0F + (open ? wind * wind / 800.0F + (falling ? 1.0F / 400.0F : 0.0F) : 0.0F);
		}
		if (state.is(Blocks.MUD)) {
			return 1.0F / 9000.0F + (falling ? (0.4F + severity) / 900.0F : 0.0F);
		}
		return 1.0F / 14000.0F + (open ? wind * wind / 5000.0F : 0.0F) + (falling ? (0.4F + severity) / 900.0F : 0.0F)
				+ (open && SeasonClock.weather() == Weather.BLIZZARD ? 1.0F / 200.0F : 0.0F);
	}

	private static boolean fill(RandomSource random, long key, byte[] depths, int by, float part) {
		byte[] after = depths.clone();
		boolean left = false;
		for (int i = 0; i < after.length; i++) {
			if (after[i] > 0 && random.nextFloat() < part) {
				after[i] = (byte) Math.max(0, after[i] - by);
			}
			left |= after[i] > 0;
		}
		DEPTHS.put(key, after);
		redraw(key);
		return left;
	}
}
