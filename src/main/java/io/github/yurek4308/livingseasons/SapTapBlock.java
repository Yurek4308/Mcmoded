package io.github.yurek4308.livingseasons;

import com.mojang.serialization.MapCodec;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUtils;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

/** A wooden spout in the bark of a birch, with a small bucket below it. */
public final class SapTapBlock extends HorizontalDirectionalBlock {
	public static final int MOST = 4;
	public static final MapCodec<SapTapBlock> CODEC = simpleCodec(SapTapBlock::new);
	public static final IntegerProperty LEVEL = IntegerProperty.create("level", 0, MOST);
	/** Whether it drips, as the server has found out. */
	public static final BooleanProperty DRIPPING = BooleanProperty.create("dripping");
	private static final VoxelShape[] SHAPES = new VoxelShape[4];

	static {
		for (Direction facing : Direction.Plane.HORIZONTAL) {
			SHAPES[facing.get2DDataValue()] = Shapes.or(turned(facing, 4, 1, 7, 12, 8, 14), turned(facing, 7, 8, 10, 9, 12, 16));
		}
	}

	SapTapBlock(Properties properties) {
		super(properties);
		registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(LEVEL, 0).setValue(DRIPPING, false));
	}

	/** A box measured on a tap that faces north. */
	private static VoxelShape turned(Direction facing, double x0, double y0, double z0, double x1, double y1, double z1) {
		return switch (facing) {
			case SOUTH -> Block.box(16 - x1, y0, 16 - z1, 16 - x0, y1, 16 - z0);
			case EAST -> Block.box(16 - z1, y0, x0, 16 - z0, y1, x1);
			case WEST -> Block.box(z0, y0, 16 - x1, z1, y1, 16 - x0);
			default -> Block.box(x0, y0, z0, x1, y1, z1);
		};
	}

	@Override
	protected MapCodec<? extends HorizontalDirectionalBlock> codec() {
		return CODEC;
	}

	@Override
	protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
		builder.add(FACING, LEVEL, DRIPPING);
	}

	@Override
	protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
		return SHAPES[state.getValue(FACING).get2DDataValue()];
	}

	private static BlockPos log(BlockState state, BlockPos pos) {
		return pos.relative(state.getValue(FACING).getOpposite());
	}

	@Override
	protected boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
		return BirchSap.isTappable(level.getBlockState(log(state, pos)));
	}

	@Nullable
	@Override
	public BlockState getStateForPlacement(BlockPlaceContext context) {
		Direction side = context.getClickedFace();
		if (side.getAxis().isVertical()) {
			return null;
		}
		BlockState state = defaultBlockState().setValue(FACING, side);
		return state.canSurvive(context.getLevel(), context.getClickedPos()) ? state : null;
	}

	@Override
	public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity placer, ItemStack stack) {
		if (level instanceof ServerLevel server) {
			BirchSap.Flow flow = BirchSap.flow(server, log(state, pos));
			level.setBlockAndUpdate(pos, state.setValue(DRIPPING, flow.speed > 0.0F));
			if (placer instanceof Player player) {
				player.displayClientMessage(flow.message(), true);
			}
		}
	}

	@Override
	protected BlockState updateShape(BlockState state, Direction side, BlockState beside, LevelAccessor level, BlockPos pos, BlockPos besidePos) {
		return side == state.getValue(FACING).getOpposite() && !state.canSurvive(level, pos) ? Blocks.AIR.defaultBlockState()
				: super.updateShape(state, side, beside, level, pos, besidePos);
	}

	@Override
	protected void randomTick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
		BlockPos log = log(state, pos);
		BirchSap.Flow flow = BirchSap.flow(level, log);
		int filled = state.getValue(LEVEL);
		if (filled < MOST && random.nextFloat() < BirchSap.chance(level, flow)) {
			filled++;
			BirchSap.give(level, log);
		}
		BlockState next = state.setValue(LEVEL, filled).setValue(DRIPPING, flow.speed > 0.0F && filled < MOST);
		if (next != state) {
			level.setBlockAndUpdate(pos, next);
		}
	}

	@Override
	protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
		if (!stack.is(Items.GLASS_BOTTLE) || state.getValue(LEVEL) == 0) {
			return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
		}
		if (!level.isClientSide) {
			player.setItemInHand(hand, ItemUtils.createFilledResult(stack, player, new ItemStack(BirchSap.SAP)));
			level.setBlockAndUpdate(pos, state.setValue(LEVEL, state.getValue(LEVEL) - 1));
			level.playSound(null, pos, SoundEvents.BOTTLE_FILL, SoundSource.BLOCKS, 1.0F, 1.1F);
		}
		return ItemInteractionResult.sidedSuccess(level.isClientSide);
	}

	/** An empty hand learns how the tree is doing. */
	@Override
	protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
		if (level instanceof ServerLevel server) {
			BirchSap.Flow flow = BirchSap.flow(server, log(state, pos));
			player.displayClientMessage(state.getValue(LEVEL) == MOST
					? Component.translatable("livingseasons.sap.full").withStyle(ChatFormatting.GREEN)
					: flow.message(), true);
		}
		return InteractionResult.sidedSuccess(level.isClientSide);
	}

	@Override
	public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
		if (!state.getValue(DRIPPING) || random.nextInt(5) != 0) {
			return;
		}
		Direction facing = state.getValue(FACING);
		double x = pos.getX() + 0.5 + facing.getStepX() * 0.13;
		double z = pos.getZ() + 0.5 + facing.getStepZ() * 0.13;
		level.addParticle(ParticleTypes.DRIPPING_WATER, x, pos.getY() + 0.62, z, 0.0, 0.0, 0.0);
		if (random.nextInt(2) == 0) {
			level.playLocalSound(x, pos.getY() + 0.4, z, SoundEvents.POINTED_DRIPSTONE_DRIP_WATER, SoundSource.BLOCKS, 0.3F,
					1.1F + 0.3F * random.nextFloat(), false);
		}
	}

	@Override
	protected boolean hasAnalogOutputSignal(BlockState state) {
		return true;
	}

	@Override
	protected int getAnalogOutputSignal(BlockState state, Level level, BlockPos pos) {
		return state.getValue(LEVEL) * 15 / MOST;
	}
}
