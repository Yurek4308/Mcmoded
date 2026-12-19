package io.github.yurek4308.livingseasons;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;

/** Leaves fall in autumn, gather in piles and grow back in spring. Leaves placed by players stay. */
public final class Trees {
	private static final int TALLEST_CROWN = 24;
	private static final int QUIET = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;

	private Trees() {
	}

	/** Whether a block of leaves at this position is bare. The same answer for the same day, every year. */
	static boolean isBare(float year, int x, int y, int z) {
		// Leaves come off in handfuls and not one by one all over the tree.
		float noise = 0.7F * Noise.smooth(x, y, z, 4) + 0.3F * Noise.at(x, y, z);
		return year >= 2.62F + 0.3F * noise || year < 0.12F + 0.28F * noise;
	}

	static int tickColumn(ServerLevel level, int x, int z, RandomSource random, boolean settled) {
		int crown = level.getHeight(Heightmap.Types.WORLD_SURFACE, x, z) - 1;
		int ground = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
		if (crown < ground) {
			return 0;
		}
		float year = SeasonClock.year();
		int changes = 0;
		int fallen = 0;
		LeafKind kind = LeafKind.ORANGE;
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
		for (int y = crown; y >= Math.max(ground, crown - TALLEST_CROWN); y--) {
			pos.set(x, y, z);
			BlockState state = level.getBlockState(pos);
			if (!(state.getBlock() instanceof LeavesBlock) || !state.hasProperty(LeavesBlock.PERSISTENT)) {
				continue;
			}
			boolean branches = state.getBlock() instanceof BareBranchesBlock;
			if (!branches && state.getValue(LeavesBlock.PERSISTENT)) {
				continue;
			}
			boolean bare = isBare(year, x, y, z);
			Block target = null;
			if (bare && BareTrees.sheds(state.getBlock())) {
				target = BareTrees.all().get(state.getBlock());
			} else if (!bare && state.getBlock() instanceof BareBranchesBlock bareBlock
					// Trees stripped by a tornado in summer need some time.
					&& (year < 1.0F || !settled || random.nextInt(12) == 0)) {
				target = bareBlock.leaves();
			}
			if (target == null) {
				continue;
			}
			BlockPos above = pos.above();
			if (bare && level.getBlockState(above).getBlock() instanceof SnowLayerBlock) {
				level.removeBlock(above, false);
			}
			replace(level, pos, state, target);
			changes++;
			if (bare && random.nextInt(3) != 0) {
				fallen++;
				kind = LeafKind.of(state.getBlock());
			}
		}
		if (year >= 2.0F && year < 3.0F) {
			for (int i = 0; i < fallen; i++) {
				changes += drop(level, x, z, kind, random);
			}
		}
		return changes;
	}

	/** A tornado pulls the leaves off. Trees that shed stand bare afterwards, evergreen ones only lose a few needles. */
	static void tearOff(ServerLevel level, BlockPos pos, BlockState state, RandomSource random) {
		if (BareTrees.sheds(state.getBlock())) {
			if (random.nextInt(2) == 0) {
				replace(level, pos, state, BareTrees.all().get(state.getBlock()));
			}
		} else if (random.nextInt(12) == 0) {
			level.removeBlock(pos, false);
		}
	}

	/** Swaps leaves and branches. Some mods measure the distance to the trunk their own way, so care is needed. */
	private static void replace(ServerLevel level, BlockPos pos, BlockState old, Block target) {
		BlockState state = target.defaultBlockState();
		if (old.hasProperty(LeavesBlock.WATERLOGGED) && state.hasProperty(LeavesBlock.WATERLOGGED)) {
			state = state.setValue(LeavesBlock.WATERLOGGED, old.getValue(LeavesBlock.WATERLOGGED));
		}
		boolean sameMeasure = old.hasProperty(LeavesBlock.DISTANCE) && state.hasProperty(LeavesBlock.DISTANCE);
		if (sameMeasure) {
			state = state.setValue(LeavesBlock.DISTANCE, old.getValue(LeavesBlock.DISTANCE));
		}
		if (target instanceof BareBranchesBlock) {
			// Persistent branches never decay. That is right where the distance is unknown.
			state = state.setValue(LeavesBlock.PERSISTENT, !sameMeasure);
		}
		level.setBlock(pos, state, QUIET);
		if (!sameMeasure) {
			level.scheduleTick(pos, target, 1);
		}
	}

	/** Carries a handful of leaves with the wind until a wall stops them or the wind lets go. */
	static int drop(ServerLevel level, int x, int z, LeafKind kind, RandomSource random) {
		Direction wind = SeasonClock.wind();
		Direction side = random.nextBoolean() ? wind.getClockWise() : wind.getCounterClockWise();
		int sideways = random.nextInt(3);
		int px = x + side.getStepX() * sideways;
		int pz = z + side.getStepZ() * sideways;
		if (!Snow.isLoaded(level, px, pz)) {
			return 0;
		}
		int height = groundHeight(level, px, pz);
		boolean wall = false;
		for (int i = 1 + random.nextInt(4 + Math.round(SeasonClock.windStrength() * 16.0F)); i > 0; i--) {
			int nx = px + wind.getStepX();
			int nz = pz + wind.getStepZ();
			if (!Snow.isLoaded(level, nx, nz)) {
				return 0;
			}
			int next = groundHeight(level, nx, nz);
			if (next > height) {
				wall = true;
				break;
			}
			px = nx;
			pz = nz;
			height = next;
		}
		return pile(level, new BlockPos(px, height, pz), kind, wall ? LeafPileBlock.MAX_LAYERS : random.nextInt(4) == 0 ? 2 : 1) ? 1 : 0;
	}

	static boolean pile(ServerLevel level, BlockPos pos, LeafKind kind, int deepest) {
		BlockState state = level.getBlockState(pos);
		if (state.is(SeasonBlocks.LEAF_PILE)) {
			int layers = state.getValue(LeafPileBlock.LAYERS);
			if (layers >= deepest) {
				return false;
			}
			BlockState deeper = state.setValue(LeafPileBlock.LAYERS, layers + 1);
			level.setBlockAndUpdate(pos, layers % 3 == 0 ? deeper.setValue(LeafPileBlock.KIND, kind) : deeper);
			return true;
		}
		BlockState pile = SeasonBlocks.LEAF_PILE.defaultBlockState().setValue(LeafPileBlock.KIND, kind);
		if (!state.isAir() && !state.is(SeasonBlocks.MUD_PUDDLE) || !pile.canSurvive(level, pos)) {
			return false;
		}
		level.setBlockAndUpdate(pos, pile);
		return true;
	}

	/** By midwinter the piles have rotted away. */
	static boolean rots(float year, BlockPos pos) {
		return year < 2.0F || year > 2.95F + 0.3F * Noise.at(pos.getX(), 0, pos.getZ());
	}

	private static int groundHeight(ServerLevel level, int x, int z) {
		return level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
	}
}
