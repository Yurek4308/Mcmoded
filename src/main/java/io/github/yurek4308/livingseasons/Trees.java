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
		float noise = Noise.at(x, y, z);
		return year >= 2.62F + 0.3F * noise || year < 0.12F + 0.28F * noise;
	}

	static int tickColumn(ServerLevel level, int x, int z, RandomSource random) {
		int crown = level.getHeight(Heightmap.Types.WORLD_SURFACE, x, z) - 1;
		int ground = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
		if (crown < ground) {
			return 0;
		}
		float year = SeasonClock.year();
		int changes = 0;
		int fallen = 0;
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
		for (int y = crown; y >= Math.max(ground, crown - TALLEST_CROWN); y--) {
			pos.set(x, y, z);
			BlockState state = level.getBlockState(pos);
			if (!(state.getBlock() instanceof LeavesBlock) || state.getValue(LeavesBlock.PERSISTENT)) {
				continue;
			}
			boolean bare = isBare(year, x, y, z);
			Block target = null;
			if (bare) {
				target = SeasonBlocks.bareBranches().get(state.getBlock());
			} else if (state.getBlock() instanceof BareBranchesBlock branches) {
				target = branches.leaves();
			}
			if (target == null) {
				continue;
			}
			BlockPos above = pos.above();
			if (bare && level.getBlockState(above).getBlock() instanceof SnowLayerBlock) {
				level.removeBlock(above, false);
			}
			level.setBlock(pos, target.defaultBlockState()
					.setValue(LeavesBlock.DISTANCE, state.getValue(LeavesBlock.DISTANCE))
					.setValue(LeavesBlock.WATERLOGGED, state.getValue(LeavesBlock.WATERLOGGED)), QUIET);
			changes++;
			if (bare && random.nextInt(3) != 0) {
				fallen++;
			}
		}
		if (year >= 2.0F && year < 3.0F) {
			for (int i = 0; i < fallen; i++) {
				changes += drop(level, x, z, random);
			}
		}
		return changes;
	}

	/** Carries a handful of leaves with the wind until a wall stops them or the wind lets go. */
	static int drop(ServerLevel level, int x, int z, RandomSource random) {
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
		for (int i = 2 + random.nextInt(10); i > 0; i--) {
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
		return pile(level, new BlockPos(px, height, pz), wall ? LeafPileBlock.MAX_LAYERS : 1 + random.nextInt(3)) ? 1 : 0;
	}

	static boolean pile(ServerLevel level, BlockPos pos, int deepest) {
		BlockState state = level.getBlockState(pos);
		if (state.is(SeasonBlocks.LEAF_PILE)) {
			int layers = state.getValue(LeafPileBlock.LAYERS);
			if (layers >= deepest) {
				return false;
			}
			level.setBlockAndUpdate(pos, state.setValue(LeafPileBlock.LAYERS, layers + 1));
			return true;
		}
		BlockState pile = SeasonBlocks.LEAF_PILE.defaultBlockState();
		if (!state.isAir() || !pile.canSurvive(level, pos)) {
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
