package io.github.yurek4308.livingseasons;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * Snow as a pile on each column of the world. Eight layers fill a block, and deeper piles continue in the block above.
 * Heights are counted in layers, eight to a block.
 */
public final class Snow {
	public static final int LAYERS_PER_BLOCK = 8;
	/** No pile grows deeper than this. */
	public static final int DEEPEST = 48;
	/** Loose snow rests on slopes up to this many layers per block. */
	private static final int STEEPEST = 9;
	private static final int ROLLING_DISTANCE = 10;

	private Snow() {
	}

	public static boolean isLoaded(ServerLevel level, int x, int z) {
		return level.hasChunk(x >> 4, z >> 4);
	}

	/** First block above the ground. Snow does not count as ground, leaves and water do. */
	public static BlockPos ground(ServerLevel level, int x, int z) {
		return level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING, new BlockPos(x, 0, z));
	}

	/** The block where the pile ends: its unfinished top, or the space right above it. */
	public static BlockPos top(ServerLevel level, int x, int z) {
		BlockPos.MutableBlockPos pos = ground(level, x, z).mutable();
		for (int i = 0; i <= DEEPEST / LAYERS_PER_BLOCK; i++) {
			if (layers(level.getBlockState(pos)) < LAYERS_PER_BLOCK) {
				break;
			}
			pos.move(Direction.UP);
		}
		return pos.immutable();
	}

	static int layers(BlockState state) {
		return isSnow(state) ? state.getValue(SnowLayerBlock.LAYERS) : 0;
	}

	/** Snow layers of any kind, from the game or from another mod. */
	public static boolean isSnow(BlockState state) {
		return state.hasProperty(SnowLayerBlock.LAYERS)
				&& (state.getBlock() instanceof SnowLayerBlock || state.is(BlockTags.SNOW));
	}

	public static int depth(ServerLevel level, int x, int z) {
		BlockPos top = top(level, x, z);
		int ground = level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z);
		return (top.getY() - ground) * LAYERS_PER_BLOCK + layers(level.getBlockState(top));
	}

	/** Height of the snow surface, or of the bare ground, in layers. */
	public static int surface(ServerLevel level, int x, int z) {
		BlockPos top = top(level, x, z);
		return top.getY() * LAYERS_PER_BLOCK + layers(level.getBlockState(top));
	}

	/**
	 * Adds snow to a column.
	 *
	 * @param crush whether the snow may flatten tall grass and similar plants
	 * @return how many layers fitted
	 */
	public static int add(ServerLevel level, int x, int z, int amount, int deepest, boolean crush) {
		int added = 0;
		int depth = depth(level, x, z);
		while (added < amount && depth < deepest) {
			BlockPos pos = top(level, x, z);
			BlockState old = level.getBlockState(pos);
			int there = layers(old);
			BlockState base = there > 0 ? old : coverFor(old, crush);
			if (base == null || !base.canSurvive(level, pos)) {
				break;
			}
			int step = Math.min(LAYERS_PER_BLOCK - there, Math.min(amount - added, deepest - depth));
			BlockState deeper = base.setValue(SnowLayerBlock.LAYERS, there + step);
			Block.pushEntitiesUp(old, deeper, level, pos);
			level.setBlockAndUpdate(pos, deeper);
			added += step;
			depth += step;
		}
		return added;
	}

	/**
	 * Drops loose snow on a column. What would stand too steep rolls down to lower ground, so heaps get slopes
	 * instead of walls.
	 *
	 * @return how many layers found a place
	 */
	public static int pour(ServerLevel level, int x, int z, int amount, int deepest) {
		int placed = 0;
		while (placed < amount) {
			int px = x;
			int pz = z;
			for (int hop = 0; hop < ROLLING_DISTANCE; hop++) {
				int lowest = surface(level, px, pz) - STEEPEST;
				Direction down = null;
				for (Direction side : Direction.Plane.HORIZONTAL) {
					int nx = px + side.getStepX();
					int nz = pz + side.getStepZ();
					if (isLoaded(level, nx, nz)) {
						int neighbour = surface(level, nx, nz);
						if (neighbour < lowest && accepts(level, nx, nz)) {
							lowest = neighbour;
							down = side;
						}
					}
				}
				if (down == null) {
					break;
				}
				px += down.getStepX();
				pz += down.getStepZ();
			}
			if (add(level, px, pz, 1, deepest, true) == 0) {
				break;
			}
			placed++;
		}
		return placed;
	}

	private static boolean accepts(ServerLevel level, int x, int z) {
		BlockPos pos = top(level, x, z);
		BlockState state = level.getBlockState(pos);
		BlockState cover = layers(state) > 0 ? state : coverFor(state, true);
		return cover != null && cover.canSurvive(level, pos);
	}

	/** @return how many layers were taken */
	public static int remove(ServerLevel level, int x, int z, int amount) {
		int removed = 0;
		while (removed < amount) {
			BlockPos pos = top(level, x, z);
			BlockState state = level.getBlockState(pos);
			if (layers(state) == 0) {
				pos = pos.below();
				state = level.getBlockState(pos);
			}
			int there = layers(state);
			if (there == 0) {
				break;
			}
			int step = Math.min(there, amount - removed);
			if (step < there) {
				level.setBlockAndUpdate(pos, state.setValue(SnowLayerBlock.LAYERS, there - step));
			} else {
				clear(level, pos, state);
			}
			removed += step;
		}
		return removed;
	}

	/** Takes away a block of snow and brings back the plant inside it. */
	static void clear(ServerLevel level, BlockPos pos, BlockState state) {
		if (state.getBlock() instanceof SnowyPlantBlock snowy) {
			level.setBlockAndUpdate(pos, snowy.plant().defaultBlockState());
		} else {
			level.removeBlock(pos, false);
		}
	}

	/** Moves one new layer to a lower neighbour when this pile would stand two layers above it. */
	static BlockPos settle(ServerLevel level, int x, int z) {
		int depth = depth(level, x, z);
		int ground = level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z);
		BlockPos target = new BlockPos(x, 0, z);
		int lowest = depth - 1;
		for (Direction side : Direction.Plane.HORIZONTAL) {
			int nx = x + side.getStepX();
			int nz = z + side.getStepZ();
			if (!isLoaded(level, nx, nz) || level.getHeight(Heightmap.Types.MOTION_BLOCKING, nx, nz) > ground) {
				continue;
			}
			int neighbour = depth(level, nx, nz);
			if (neighbour < lowest) {
				BlockPos pos = top(level, nx, nz);
				BlockState state = level.getBlockState(pos);
				BlockState cover = layers(state) > 0 ? state : coverFor(state, false);
				if (cover != null && cover.canSurvive(level, pos)) {
					lowest = neighbour;
					target = new BlockPos(nx, 0, nz);
				}
			}
		}
		return target;
	}

	private static BlockState coverFor(BlockState state, boolean crush) {
		if (state.isAir()) {
			return Blocks.SNOW.defaultBlockState();
		}
		SnowyPlantBlock snowy = SeasonBlocks.snowyPlants().get(state.getBlock());
		if (snowy != null) {
			return snowy.defaultBlockState();
		}
		boolean soft = state.is(SeasonBlocks.LEAF_PILE) || state.is(SeasonBlocks.HAILSTONES) || crush && state.canBeReplaced();
		return soft && state.getFluidState().isEmpty() ? Blocks.SNOW.defaultBlockState() : null;
	}
}
