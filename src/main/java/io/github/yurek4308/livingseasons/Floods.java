package io.github.yurek4308.livingseasons;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BiomeTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Meltwater lifts rivers and lakes by a block in spring, at sea level and up in the mountains.
 * Hollows keep it as ponds until the summer dries them out.
 */
public final class Floods {
	/** A lake has at least this much water on every side of some point. Wells and irrigation ditches have not. */
	private static final int LAKE_RADIUS = 3;
	/** Lakes have no current behind them, so they do not reach as far as rivers. */
	private static final int LAKE_DISTANCE = 4;

	private Floods() {
	}

	static boolean isHigh(float year, BlockPos pos, boolean overRiver) {
		float noise = 0.75F * Noise.smooth(pos.getX(), pos.getZ(), 7, 1) + 0.25F * Noise.at(pos.getX(), 1, pos.getZ());
		if (year < 0.15F + 0.15F * noise || year >= 2.0F) {
			return false;
		}
		boolean pond = !overRiver && Noise.smooth(pos.getX(), pos.getZ(), 6, 2) > 0.8F;
		return year < (pond ? 1.15F + 0.25F * noise : 0.62F + 0.12F * noise);
	}

	static int tickColumn(ServerLevel level, BlockPos top, Holder<Biome> biome, RandomSource random) {
		float year = SeasonClock.year();
		BlockPos below = top.below();
		BlockState ground = level.getBlockState(below);
		if (ground.is(SeasonBlocks.FLOOD_WATER)) {
			if (SeasonConfig.get().floods && isHigh(year, below, isWater(level.getBlockState(below.below())))) {
				return rise(level, below, ground);
			}
			drain(level, below, random);
			return 1;
		}
		if (!SeasonConfig.get().floods || year >= 2.0F || !level.getFluidState(top).isEmpty()) {
			return 0;
		}
		boolean water = isWater(ground);
		if (!isHigh(year, top, water)) {
			return 0;
		}
		if (water && biome.is(BiomeTags.IS_RIVER)) {
			return flood(level, top, 0);
		}
		return water && isLake(level, below, biome) ? flood(level, top, LAKE_DISTANCE) : spread(level, top);
	}

	private static boolean isWater(BlockState state) {
		return state.is(Blocks.WATER) && state.getFluidState().isSource();
	}

	private static boolean isLake(ServerLevel level, BlockPos water, Holder<Biome> biome) {
		if (biome.is(BiomeTags.IS_OCEAN) || biome.is(BiomeTags.IS_DEEP_OCEAN) || biome.is(BiomeTags.IS_BEACH)) {
			return false;
		}
		for (int x = -LAKE_RADIUS; x <= LAKE_RADIUS; x++) {
			for (int z = -LAKE_RADIUS; z <= LAKE_RADIUS; z++) {
				if (!isWater(level.getBlockState(water.offset(x, 0, z)))) {
					return false;
				}
			}
		}
		return true;
	}

	/** Lets the flood reach this block from a neighbour. */
	public static int spread(ServerLevel level, BlockPos pos) {
		int nearest = FloodWaterBlock.REACH;
		for (Direction side : Direction.Plane.HORIZONTAL) {
			BlockState neighbour = level.getBlockState(pos.relative(side));
			if (neighbour.is(SeasonBlocks.FLOOD_WATER)) {
				nearest = Math.min(nearest, neighbour.getValue(FloodWaterBlock.DISTANCE));
			}
		}
		if (nearest >= FloodWaterBlock.REACH) {
			return 0;
		}
		// Open water carries the flood along, dry land slows it down.
		return flood(level, pos, isWater(level.getBlockState(pos.below())) ? nearest : nearest + 1);
	}

	private static int flood(ServerLevel level, BlockPos pos, int distance) {
		BlockState state = level.getBlockState(pos);
		if (state.getBlock() instanceof CropBlock) {
			level.destroyBlock(pos, true);
		} else if (!state.isAir() && !state.is(Blocks.SHORT_GRASS) && !state.is(Blocks.FERN)
				&& !state.is(Blocks.TALL_GRASS) && !state.is(Blocks.LARGE_FERN) && !state.is(SeasonBlocks.LEAF_PILE)
				&& !state.is(SeasonBlocks.HAILSTONES) && !state.is(SeasonBlocks.MUD_PUDDLE)) {
			return 0;
		}
		BlockState water = SeasonBlocks.FLOOD_WATER.defaultBlockState().setValue(FloodWaterBlock.DISTANCE, distance);
		level.setBlock(pos, water.setValue(LiquidBlock.LEVEL, fittingHeight(level, pos)), Block.UPDATE_ALL);
		return 1;
	}

	/** Lets the water grow deeper where it has more water around it. */
	private static int rise(ServerLevel level, BlockPos pos, BlockState state) {
		int height = fittingHeight(level, pos);
		if (height == state.getValue(LiquidBlock.LEVEL)) {
			return 0;
		}
		level.setBlock(pos, state.setValue(LiquidBlock.LEVEL, height), Block.UPDATE_ALL);
		return 1;
	}

	/** Two eighths above the lowest neighbour, so the surface slopes gently down to the edge. */
	private static int fittingHeight(ServerLevel level, BlockPos pos) {
		int height = FloodWaterBlock.FULL;
		for (Direction side : Direction.Plane.HORIZONTAL) {
			BlockState neighbour = level.getBlockState(pos.relative(side));
			if (neighbour.is(SeasonBlocks.FLOOD_WATER)) {
				height = Math.min(height, FloodWaterBlock.heightOf(neighbour) + 2);
			} else if (neighbour.getFluidState().isEmpty() && !neighbour.blocksMotion()) {
				height = 1;
			}
		}
		return height;
	}

	private static void drain(ServerLevel level, BlockPos pos, RandomSource random) {
		BlockState left = Blocks.AIR.defaultBlockState();
		BlockState mud = SeasonBlocks.MUD_PUDDLE.defaultBlockState().setValue(MudPuddleBlock.SIZE, 1 + random.nextInt(MudPuddleBlock.BIGGEST));
		if (SeasonConfig.get().mud && Mud.getsMuddy(level.getBlockState(pos.below())) && random.nextInt(2) == 0) {
			left = mud;
		} else if (level.getBlockState(pos.below()).is(Blocks.GRASS_BLOCK) && random.nextInt(4) == 0) {
			left = Blocks.SHORT_GRASS.defaultBlockState();
		}
		level.setBlockAndUpdate(pos, left);
	}
}
