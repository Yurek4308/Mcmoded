package io.github.yurek4308.livingseasons;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Spruce needles with a string of little lights wound through them, which villagers hang on their fir trees in the New Year
 * winter. They are spruce leaves in every other way, and turn back into plain ones when the holidays are over.
 */
public class GarlandLeavesBlock extends LeavesBlock {
	public static final MapCodec<GarlandLeavesBlock> CODEC = simpleCodec(GarlandLeavesBlock::new);

	public GarlandLeavesBlock(Properties properties) {
		super(properties);
	}

	@Override
	public MapCodec<? extends LeavesBlock> codec() {
		return CODEC;
	}

	/** Leaves with lights, as these spruce leaves are. */
	public static BlockState decorated(BlockState spruce) {
		return HomeThings.GARLAND.defaultBlockState().setValue(DISTANCE, spruce.getValue(DISTANCE)).setValue(PERSISTENT, spruce.getValue(PERSISTENT))
				.setValue(WATERLOGGED, spruce.getValue(WATERLOGGED));
	}

	/** Plain spruce leaves again. */
	public static BlockState undecorated(BlockState garland) {
		return Blocks.SPRUCE_LEAVES.defaultBlockState().setValue(DISTANCE, garland.getValue(DISTANCE)).setValue(PERSISTENT, garland.getValue(PERSISTENT))
				.setValue(WATERLOGGED, garland.getValue(WATERLOGGED));
	}

	@Override
	protected boolean isRandomlyTicking(BlockState state) {
		return true;
	}

	/** After the holidays the lights come off; until then they fall with the needles, as any leaves do. */
	@Override
	protected void randomTick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
		if (!Festive.isNow(level)) {
			level.setBlock(pos, undecorated(state), Block.UPDATE_ALL);
			return;
		}
		super.randomTick(state, level, pos, random);
	}
}
