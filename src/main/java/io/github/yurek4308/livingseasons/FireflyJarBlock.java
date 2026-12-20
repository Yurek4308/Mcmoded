package io.github.yurek4308.livingseasons;

import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.state.BlockState;

/** A jar full of fireflies of one kind. A soft light without any fire, so it melts no snow. */
public class FireflyJarBlock extends LanternBlock {
	public final Firefly.Glow glow;

	public FireflyJarBlock(Firefly.Glow glow, Properties properties) {
		super(properties);
		this.glow = glow;
	}

	@Override
	public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
		if (random.nextInt(3) == 0) {
			level.addParticle(SeasonBlocks.JAR_FIREFLY_PARTICLE, pos.getX() + 0.5 + (random.nextDouble() - 0.5) * 0.2,
					pos.getY() + (state.getValue(HANGING) ? 0.2 : 0.14) + random.nextDouble() * 0.22, pos.getZ() + 0.5 + (random.nextDouble() - 0.5) * 0.2, Firefly.inJar(glow).ordinal(), 0.0, 0.0);
		}
	}
}
