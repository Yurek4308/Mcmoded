package io.github.yurek4308.livingseasons;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

/**
 * A snowman: three balls of snow, coal for the eyes, a carrot for a nose, sticks for arms and a scarf. Villagers build them by
 * the bell in the New Year winter and players can make them too. In the warmth, by a fire or in the thaw, it melts away.
 */
public class SnowmanBlock extends HorizontalDirectionalBlock {
	public static final MapCodec<SnowmanBlock> CODEC = simpleCodec(SnowmanBlock::new);
	private static final VoxelShape SHAPE = Block.box(2.0, 0.0, 2.0, 14.0, 23.0, 14.0);
	/** Above this it melts. */
	public static final float MELTS = 1.5F;

	public SnowmanBlock(Properties properties) {
		super(properties);
		registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH));
	}

	@Override
	protected MapCodec<? extends HorizontalDirectionalBlock> codec() {
		return CODEC;
	}

	@Override
	protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
		builder.add(FACING);
	}

	@Override
	protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
		return SHAPE;
	}

	/** It looks at whoever builds it. */
	@Nullable
	@Override
	public BlockState getStateForPlacement(BlockPlaceContext context) {
		return defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
	}

	@Override
	protected boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
		BlockPos below = pos.below();
		return level.getBlockState(below).isFaceSturdy(level, below, Direction.UP);
	}

	@Override
	protected BlockState updateShape(BlockState state, Direction side, BlockState neighbour, LevelAccessor level, BlockPos pos, BlockPos neighbourPos) {
		return side == Direction.DOWN && !canSurvive(state, level, pos) ? Blocks.AIR.defaultBlockState()
				: super.updateShape(state, side, neighbour, level, pos, neighbourPos);
	}

	/** Whether it is too warm here for a snowman. */
	public static boolean isTooWarm(ServerLevel level, BlockPos pos) {
		return level.getBrightness(LightLayer.BLOCK, pos) > 11 || Climate.temperature(level, pos) > MELTS;
	}

	/** In the warmth it melts, and leaves a little snow where it stood. */
	@Override
	protected void randomTick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
		if (isTooWarm(level, pos)) {
			melt(level, pos);
		}
	}

	public static void melt(ServerLevel level, BlockPos pos) {
		level.levelEvent(2001, pos, Block.getId(Blocks.SNOW_BLOCK.defaultBlockState()));
		BlockState left = Blocks.SNOW.defaultBlockState().setValue(SnowLayerBlock.LAYERS, 2);
		level.setBlockAndUpdate(pos, left.canSurvive(level, pos) && Climate.temperature(level, pos) < 3.0F ? left : Blocks.AIR.defaultBlockState());
	}
}
