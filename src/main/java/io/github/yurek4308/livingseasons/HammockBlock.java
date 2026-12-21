package io.github.yurek4308.livingseasons;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.SupportType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

/** A hammock between two posts. It is two or three blocks long, and only the first block knows its colour and drops it. */
public class HammockBlock extends BaseEntityBlock {
	public static final MapCodec<HammockBlock> CODEC = simpleCodec(HammockBlock::new);
	public static final int SHORT = 2;
	public static final int LONG = 3;
	/** From the first part to the last. */
	public static final DirectionProperty FACING = HorizontalDirectionalBlock.FACING;
	public static final IntegerProperty PART = IntegerProperty.create("part", 0, LONG - 1);
	/** Three blocks instead of two. */
	public static final BooleanProperty LONGER = BooleanProperty.create("longer");
	private static final VoxelShape[] ENDS = {box(2.0, 6.0, 1.0, 14.0, 15.0, 15.0), box(1.0, 6.0, 2.0, 15.0, 15.0, 14.0)};
	private static final VoxelShape[] MIDDLE = {box(2.0, 3.0, 0.0, 14.0, 9.0, 16.0), box(0.0, 3.0, 2.0, 16.0, 9.0, 14.0)};

	public HammockBlock(Properties properties) {
		super(properties);
		registerDefaultState(stateDefinition.any().setValue(FACING, Direction.SOUTH).setValue(PART, 0).setValue(LONGER, false));
	}

	@Override
	protected MapCodec<HammockBlock> codec() {
		return CODEC;
	}

	@Override
	protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
		builder.add(FACING, PART, LONGER);
	}

	public static int length(BlockState state) {
		return state.getValue(LONGER) ? LONG : SHORT;
	}

	/** The part that knows everything about the whole. */
	public static BlockPos first(BlockState state, BlockPos pos) {
		return pos.relative(state.getValue(FACING), -state.getValue(PART));
	}

	/** The middle of the whole hammock, at the bottom of its blocks. */
	public static Vec3 middle(BlockState state, BlockPos pos) {
		Direction facing = state.getValue(FACING);
		double along = (length(state) - 1) / 2.0 - state.getValue(PART);
		return Vec3.atBottomCenterOf(pos).add(facing.getStepX() * along, 0.0, facing.getStepZ() * along);
	}

	/** Whether a rope can be tied to this side of a block: to trunks, fences, walls and anything with a firm side. */
	static boolean isPost(BlockGetter level, BlockPos pos, Direction side) {
		BlockState state = level.getBlockState(pos);
		return state.is(SeasonTags.HAMMOCK_POSTS) || state.isFaceSturdy(level, pos, side, SupportType.CENTER);
	}

	@Override
	protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
		VoxelShape[] shapes = state.getValue(LONGER) && state.getValue(PART) != 1 ? ENDS : MIDDLE;
		return shapes[state.getValue(FACING).getAxis() == Direction.Axis.Z ? 0 : 1];
	}

	@Override
	protected RenderShape getRenderShape(BlockState state) {
		return RenderShape.ENTITYBLOCK_ANIMATED;
	}

	/** All parts hold each other, and the ends hold on to their posts. If anything is missing, it comes down. */
	@Override
	protected BlockState updateShape(BlockState state, Direction direction, BlockState neighbour, LevelAccessor level, BlockPos pos, BlockPos neighbourPos) {
		Direction facing = state.getValue(FACING);
		if (direction.getAxis() != facing.getAxis()) {
			return state;
		}
		int next = state.getValue(PART) + (direction == facing ? 1 : -1);
		boolean held = next < 0 || next >= length(state) ? isPost(level, neighbourPos, direction.getOpposite())
				: neighbour.equals(state.setValue(PART, next));
		return held ? state : Blocks.AIR.defaultBlockState();
	}

	/** In creative mode nothing is dropped, whichever part is hit. */
	@Override
	public BlockState playerWillDestroy(Level level, BlockPos pos, BlockState state, Player player) {
		if (!level.isClientSide && player.hasInfiniteMaterials()) {
			BlockPos first = first(state, pos);
			if (!first.equals(pos) && level.getBlockState(first).is(this)) {
				level.setBlock(first, Blocks.AIR.defaultBlockState(), UPDATE_ALL | UPDATE_SUPPRESS_DROPS);
			}
		}
		return super.playerWillDestroy(level, pos, state, player);
	}

	@Override
	protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
		if (!level.isClientSide) {
			Naps.lieDown(player, state, pos);
		}
		return InteractionResult.sidedSuccess(level.isClientSide);
	}

	@Override
	public ItemStack getCloneItemStack(LevelReader level, BlockPos pos, BlockState state) {
		ItemStack stack = super.getCloneItemStack(level, pos, state);
		if (level.getBlockEntity(first(state, pos)) instanceof HammockBlockEntity hammock) {
			stack.applyComponents(hammock.collectComponents());
		}
		return stack;
	}

	@Nullable
	@Override
	public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
		return state.getValue(PART) == 0 ? new HammockBlockEntity(pos, state) : null;
	}

	@Nullable
	@Override
	public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
		return level.isClientSide ? createTickerHelper(type, Leisure.HAMMOCK_ENTITY, HammockBlockEntity::swing) : null;
	}
}
