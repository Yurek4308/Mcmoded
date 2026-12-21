package io.github.yurek4308.livingseasons;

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
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/** A soft layer of ash. What a storm has left blows away again, what a player has put down stays. */
public class AshBlock extends Block {
	public static final int MOST = 4;
	public static final IntegerProperty LAYERS = IntegerProperty.create("layers", 1, MOST);
	/** Whether a storm brought it. */
	public static final BooleanProperty BLOWN = BooleanProperty.create("blown");
	/** Height of one layer in sixteenths of a block. */
	public static final int LAYER_HEIGHT = 2;
	private static final VoxelShape[] SHAPES = new VoxelShape[MOST + 1];

	static {
		for (int layers = 1; layers <= MOST; layers++) {
			SHAPES[layers] = Block.box(0.0, 0.0, 0.0, 16.0, layers * LAYER_HEIGHT, 16.0);
		}
	}

	public AshBlock(Properties properties) {
		super(properties);
		registerDefaultState(stateDefinition.any().setValue(LAYERS, 1).setValue(BLOWN, false));
	}

	@Override
	protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
		builder.add(LAYERS, BLOWN);
	}

	@Override
	protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
		return SHAPES[state.getValue(LAYERS)];
	}

	@Override
	protected boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
		return level.getBlockState(pos.below()).isFaceSturdy(level, pos.below(), Direction.UP);
	}

	@Override
	protected BlockState updateShape(BlockState state, Direction direction, BlockState neighbour, LevelAccessor level, BlockPos pos, BlockPos neighbourPos) {
		return state.canSurvive(level, pos) ? state : Blocks.AIR.defaultBlockState();
	}

	@Override
	protected boolean canBeReplaced(BlockState state, BlockPlaceContext context) {
		return context.getItemInHand().is(asItem()) ? state.getValue(LAYERS) < MOST : state.getValue(LAYERS) == 1;
	}

	@Override
	public BlockState getStateForPlacement(BlockPlaceContext context) {
		BlockState there = context.getLevel().getBlockState(context.getClickedPos());
		return there.is(this) ? there.setValue(LAYERS, Math.min(MOST, there.getValue(LAYERS) + 1)).setValue(BLOWN, false) : super.getStateForPlacement(context);
	}

	@Override
	protected boolean isRandomlyTicking(BlockState state) {
		return state.getValue(BLOWN);
	}

	@Override
	protected void randomTick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
		if (Happening.ASH_STORM.isOn(level)) {
			return;
		}
		int layers = state.getValue(LAYERS);
		if (layers > 1) {
			level.setBlock(pos, state.setValue(LAYERS, layers - 1), UPDATE_CLIENTS);
		} else {
			level.removeBlock(pos, false);
		}
	}
}
