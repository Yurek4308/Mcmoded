package io.github.yurek4308.livingseasons;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.state.BlockState;

/** Snow with grass or a flower standing in it. The plant comes back when the snow melts. */
public class SnowyPlantBlock extends SnowLayerBlock {
	private final Block plant;

	public SnowyPlantBlock(Block plant, Properties properties) {
		super(properties);
		this.plant = plant;
	}

	public Block plant() {
		return plant;
	}

	@Override
	protected void randomTick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
		if (level.getBrightness(LightLayer.BLOCK, pos) > 11) {
			level.setBlockAndUpdate(pos, plant.defaultBlockState());
		}
	}

	@Override
	public ItemStack getCloneItemStack(LevelReader level, BlockPos pos, BlockState state) {
		return new ItemStack(plant);
	}
}
