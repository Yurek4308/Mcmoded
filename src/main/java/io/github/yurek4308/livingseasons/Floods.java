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
import net.minecraft.world.level.block.state.BlockState;

/** Meltwater lifts the rivers by a block in spring. Hollows keep it as ponds until the summer dries them out. */
public final class Floods {
	private Floods() {
	}

	static boolean isHigh(float year, BlockPos pos, boolean overRiver) {
		float noise = Noise.at(pos.getX(), 1, pos.getZ());
		if (year < 0.15F + 0.15F * noise || year >= 2.0F) {
			return false;
		}
		boolean pond = !overRiver && Noise.at(pos.getX() >> 2, 2, pos.getZ() >> 2) > 0.8F;
		return year < (pond ? 1.15F + 0.25F * noise : 0.62F + 0.12F * noise);
	}

	static int tickColumn(ServerLevel level, BlockPos top, Holder<Biome> biome, RandomSource random) {
		float year = SeasonClock.year();
		BlockPos below = top.below();
		BlockState ground = level.getBlockState(below);
		if (ground.is(SeasonBlocks.FLOOD_WATER)) {
			if (SeasonConfig.get().floods && isHigh(year, below, ground.getValue(FloodWaterBlock.DISTANCE) == 0)) {
				return 0;
			}
			drain(level, below, random);
			return 1;
		}
		if (!SeasonConfig.get().floods || top.getY() != level.getSeaLevel()) {
			return 0;
		}
		boolean water = ground.is(Blocks.WATER) && ground.getFluidState().isSource();
		boolean river = water && biome.is(BiomeTags.IS_RIVER);
		if (!isHigh(year, top, river)) {
			return 0;
		}
		return river ? flood(level, top, 0) : spread(level, top);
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
		return nearest < FloodWaterBlock.REACH ? flood(level, pos, nearest + 1) : 0;
	}

	private static int flood(ServerLevel level, BlockPos pos, int distance) {
		BlockState state = level.getBlockState(pos);
		if (state.getBlock() instanceof CropBlock) {
			level.destroyBlock(pos, true);
		} else if (!state.isAir() && !state.is(Blocks.SHORT_GRASS) && !state.is(Blocks.FERN)
				&& !state.is(Blocks.TALL_GRASS) && !state.is(SeasonBlocks.LEAF_PILE)
				&& !state.is(SeasonBlocks.HAILSTONES)) {
			return 0;
		}
		level.setBlock(pos, SeasonBlocks.FLOOD_WATER.defaultBlockState().setValue(FloodWaterBlock.DISTANCE, distance),
				Block.UPDATE_ALL);
		return 1;
	}

	private static void drain(ServerLevel level, BlockPos pos, RandomSource random) {
		boolean meadow = level.getBlockState(pos.below()).is(Blocks.GRASS_BLOCK) && random.nextInt(4) == 0;
		level.setBlockAndUpdate(pos, (meadow ? Blocks.SHORT_GRASS : Blocks.AIR).defaultBlockState());
	}
}
