package io.github.yurek4308.livingseasons;

import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/** A shard of a star behind glass. Its light is cold and swells slowly, as if it were breathing. */
public class StarLanternBlock extends LanternBlock {
	private static final VoxelShape STANDING = Block.box(4.0, 0.0, 4.0, 12.0, 10.0, 12.0);
	private static final VoxelShape HANGING_SHAPE = Block.box(4.0, 2.0, 4.0, 12.0, 12.0, 12.0);

	public StarLanternBlock(Properties properties) {
		super(properties);
	}

	@Override
	protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
		return state.getValue(HANGING) ? HANGING_SHAPE : STANDING;
	}

	@Override
	public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
		if (random.nextInt(5) == 0) {
			double angle = random.nextDouble() * Math.PI * 2.0;
			level.addParticle(WonderBlocks.GLITTER_PARTICLE, pos.getX() + 0.5 + Math.cos(angle) * 0.42, pos.getY() + 0.3 + random.nextDouble() * 0.5, pos.getZ() + 0.5 + Math.sin(angle) * 0.42,
					0.0, 0.03, 0.0);
		}
	}
}
