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
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

/**
 * A string of little coloured lights hung along a wall. Players make them and they stay; those that villagers hang over their
 * doors in the New Year winter come down by themselves when the holidays are over.
 */
public class StringLightsBlock extends HorizontalDirectionalBlock {
	public static final MapCodec<StringLightsBlock> CODEC = simpleCodec(StringLightsBlock::new);
	/** Hung by a villager for the holidays. */
	public static final BooleanProperty FESTIVE = BooleanProperty.create("festive");
	private static final VoxelShape NORTH = Block.box(0.0, 8.0, 14.0, 16.0, 16.0, 16.0);
	private static final VoxelShape SOUTH = Block.box(0.0, 8.0, 0.0, 16.0, 16.0, 2.0);
	private static final VoxelShape WEST = Block.box(14.0, 8.0, 0.0, 16.0, 16.0, 16.0);
	private static final VoxelShape EAST = Block.box(0.0, 8.0, 0.0, 2.0, 16.0, 16.0);

	public StringLightsBlock(Properties properties) {
		super(properties);
		registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(FESTIVE, false));
	}

	@Override
	protected MapCodec<? extends HorizontalDirectionalBlock> codec() {
		return CODEC;
	}

	@Override
	protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
		builder.add(FACING, FESTIVE);
	}

	/** Facing away from the wall it hangs on, as a ladder does. */
	@Override
	protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
		return switch (state.getValue(FACING)) {
			case SOUTH -> SOUTH;
			case WEST -> WEST;
			case EAST -> EAST;
			default -> NORTH;
		};
	}

	@Override
	protected boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
		Direction facing = state.getValue(FACING);
		BlockPos wall = pos.relative(facing.getOpposite());
		return level.getBlockState(wall).isFaceSturdy(level, wall, facing);
	}

	@Override
	protected BlockState updateShape(BlockState state, Direction side, BlockState neighbour, LevelAccessor level, BlockPos pos, BlockPos neighbourPos) {
		return side == state.getValue(FACING).getOpposite() && !canSurvive(state, level, pos) ? Blocks.AIR.defaultBlockState()
				: super.updateShape(state, side, neighbour, level, pos, neighbourPos);
	}

	@Nullable
	@Override
	public BlockState getStateForPlacement(BlockPlaceContext context) {
		for (Direction look : context.getNearestLookingDirections()) {
			if (look.getAxis().isHorizontal()) {
				BlockState state = defaultBlockState().setValue(FACING, look.getOpposite());
				if (state.canSurvive(context.getLevel(), context.getClickedPos())) {
					return state;
				}
			}
		}
		return null;
	}

	/** Hung by a villager, the lights come down after the holidays. */
	public static BlockState hungFor(Direction away) {
		return HomeThings.STRING_LIGHTS.defaultBlockState().setValue(FACING, away).setValue(FESTIVE, true);
	}

	@Override
	protected boolean isRandomlyTicking(BlockState state) {
		return state.getValue(FESTIVE);
	}

	@Override
	protected void randomTick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
		if (state.getValue(FESTIVE) && !Festive.isNow(level)) {
			level.removeBlock(pos, false);
		}
	}
}
