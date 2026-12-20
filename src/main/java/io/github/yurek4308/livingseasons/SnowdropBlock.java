package io.github.yurek4308.livingseasons;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.level.block.FlowerBlock;
import net.minecraft.world.level.block.state.BlockState;

/** The first flower of the year. It comes up beside melting snow and is gone before summer. */
public class SnowdropBlock extends FlowerBlock {
	public SnowdropBlock(Properties properties) {
		super(MobEffects.REGENERATION, 4.0F, properties);
	}

	@Override
	protected void randomTick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
		float year = SeasonClock.year();
		if (year > 0.75F && year < 3.0F && random.nextInt(4) == 0) {
			level.removeBlock(pos, false);
		}
	}
}
