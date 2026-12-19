package io.github.yurek4308.livingseasons;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.BaseFireBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/** Fire that runs through dry grass and nothing else: trees and buildings do not catch it. */
public class GrassFireBlock extends BaseFireBlock {
	public static final MapCodec<GrassFireBlock> CODEC = simpleCodec(GrassFireBlock::new);

	public GrassFireBlock(Properties properties) {
		super(properties, 1.0F);
	}

	@Override
	protected MapCodec<GrassFireBlock> codec() {
		return CODEC;
	}

	@Override
	protected boolean canBurn(BlockState state) {
		return state.is(Blocks.GRASS_BLOCK);
	}

	@Override
	protected boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
		return canBurn(level.getBlockState(pos.below()));
	}

	@Override
	protected BlockState updateShape(BlockState state, Direction direction, BlockState neighbour, LevelAccessor level,
			BlockPos pos, BlockPos neighbourPos) {
		return state.canSurvive(level, pos) ? state : Blocks.AIR.defaultBlockState();
	}

	@Override
	protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState old, boolean moved) {
		level.scheduleTick(pos, this, 8 + level.getRandom().nextInt(14));
	}

	@Override
	protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
		if (Wildfires.isBurningWeather(level)) {
			for (Direction side : Direction.Plane.HORIZONTAL) {
				for (int dy = -2; dy <= 2; dy++) {
					if (random.nextInt(10) < 8) {
						Wildfires.spreadTo(level, pos.relative(side).above(dy));
					}
				}
			}
			level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
			level.setBlockAndUpdate(pos.below(), SeasonBlocks.SCORCHED_EARTH.defaultBlockState());
		} else {
			level.removeBlock(pos, false);
		}
	}
}
