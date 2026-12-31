package io.github.yurek4308.livingseasons;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Frost crystals that grow from the roof of a cave near its mouth in a hard winter, glittering in the dark. They melt away in
 * the thaw; picked in time, they keep.
 */
public class FrostCrystalBlock extends Block {
	public static final MapCodec<FrostCrystalBlock> CODEC = simpleCodec(FrostCrystalBlock::new);
	private static final VoxelShape SHAPE = Block.box(3.0, 4.0, 3.0, 13.0, 16.0, 13.0);
	/** Colder than this outside, and they grow. */
	public static final float GROWS = -8.0F;

	public FrostCrystalBlock(Properties properties) {
		super(properties);
	}

	@Override
	protected MapCodec<? extends Block> codec() {
		return CODEC;
	}

	@Override
	protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
		return SHAPE;
	}

	@Override
	protected boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
		return level.getBlockState(pos.above()).isFaceSturdy(level, pos.above(), Direction.DOWN);
	}

	@Override
	protected BlockState updateShape(BlockState state, Direction side, BlockState neighbour, LevelAccessor level, BlockPos pos, BlockPos neighbourPos) {
		return side == Direction.UP && !canSurvive(state, level, pos) ? Blocks.AIR.defaultBlockState()
				: super.updateShape(state, side, neighbour, level, pos, neighbourPos);
	}

	/** In the thaw they melt and drip. */
	@Override
	protected void randomTick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
		if (Climate.outdoorTemperature(level, pos) > 1.0F) {
			level.sendParticles(ParticleTypes.DRIPPING_WATER, pos.getX() + 0.5, pos.getY() + 0.3, pos.getZ() + 0.5, 4, 0.2, 0.1, 0.2, 0.0);
			level.removeBlock(pos, false);
		}
	}
}
