package io.github.yurek4308.livingseasons;

import com.mojang.serialization.MapCodec;
import java.util.Locale;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.TagKey;
import net.minecraft.util.RandomSource;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * A rack of sticks to dry mushrooms or fish on, up to four at a time. Out in the sun and the wind on a dry day, or under a
 * roof by a fire, they dry in a few minutes; dried, they keep for ever.
 */
public class DryingRackBlock extends Block {
	public static final MapCodec<DryingRackBlock> CODEC = simpleCodec(DryingRackBlock::new);
	public static final TagKey<Item> DRIES_TO_MUSHROOMS = TagKey.create(Registries.ITEM, LivingSeasons.id("dries_to_mushrooms"));
	public static final TagKey<Item> DRIES_TO_FISH = TagKey.create(Registries.ITEM, LivingSeasons.id("dries_to_fish"));
	public static final int MOST = 4;
	public static final int DONE = 3;

	public enum Hanging implements StringRepresentable {
		NOTHING, MUSHROOMS, FISH;

		@Override
		public String getSerializedName() {
			return name().toLowerCase(Locale.ROOT);
		}
	}

	public static final EnumProperty<Hanging> HANGING = EnumProperty.create("hanging", Hanging.class);
	public static final IntegerProperty COUNT = IntegerProperty.create("count", 0, MOST);
	public static final IntegerProperty DRYING = IntegerProperty.create("drying", 0, DONE);
	public static final BooleanProperty DRY = BooleanProperty.create("dry");
	private static final VoxelShape SHAPE = Block.box(1.0, 0.0, 6.0, 15.0, 16.0, 10.0);

	public DryingRackBlock(Properties properties) {
		super(properties);
		registerDefaultState(stateDefinition.any().setValue(HANGING, Hanging.NOTHING).setValue(COUNT, 0).setValue(DRYING, 0).setValue(DRY, false));
	}

	@Override
	protected MapCodec<? extends Block> codec() {
		return CODEC;
	}

	@Override
	protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
		builder.add(HANGING, COUNT, DRYING, DRY);
	}

	@Override
	protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
		return SHAPE;
	}

	public static Hanging kindOf(ItemStack stack) {
		return stack.is(DRIES_TO_MUSHROOMS) ? Hanging.MUSHROOMS : stack.is(DRIES_TO_FISH) ? Hanging.FISH : Hanging.NOTHING;
	}

	/** Hangs up one more of the same kind. */
	@Override
	protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
		Hanging kind = kindOf(stack);
		Hanging now = state.getValue(HANGING);
		int count = state.getValue(COUNT);
		if (kind == Hanging.NOTHING || count >= MOST || now != Hanging.NOTHING && (now != kind || state.getValue(DRY))) {
			return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
		}
		if (!level.isClientSide) {
			level.setBlockAndUpdate(pos, state.setValue(HANGING, kind).setValue(COUNT, count + 1).setValue(DRYING, 0));
			stack.consume(1, player);
			level.playSound(null, pos, SoundEvents.WOOD_PLACE, SoundSource.BLOCKS, 0.5F, 1.4F);
		}
		return ItemInteractionResult.sidedSuccess(level.isClientSide);
	}

	/** Takes down what hangs there: dried, if it is dry. */
	@Override
	protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
		int count = state.getValue(COUNT);
		if (count == 0) {
			return InteractionResult.PASS;
		}
		if (!level.isClientSide) {
			ItemStack taken = takenFrom(state);
			if (!player.getInventory().add(taken)) {
				player.drop(taken, false);
			}
			level.setBlockAndUpdate(pos, defaultBlockState());
			level.playSound(null, pos, SoundEvents.WOOD_HIT, SoundSource.BLOCKS, 0.5F, 1.3F);
		}
		return InteractionResult.sidedSuccess(level.isClientSide);
	}

	/** What comes off the rack. Raw things come back as raw cod or as brown mushrooms, whatever they were. */
	public static ItemStack takenFrom(BlockState state) {
		int count = state.getValue(COUNT);
		boolean dry = state.getValue(DRY);
		return switch (state.getValue(HANGING)) {
			case MUSHROOMS -> new ItemStack(dry ? Homestead.DRIED_MUSHROOMS : net.minecraft.world.item.Items.BROWN_MUSHROOM, count);
			case FISH -> new ItemStack(dry ? Homestead.DRIED_FISH : net.minecraft.world.item.Items.COD, count);
			case NOTHING -> ItemStack.EMPTY;
		};
	}

	/** Whether it dries here now: in the open on a dry day, or by a fire. */
	public static boolean dries(ServerLevel level, BlockPos pos) {
		boolean open = level.canSeeSky(pos);
		if (open) {
			return !level.isRaining() && level.isDay() && Climate.temperature(level, pos) > 3.0F;
		}
		return Climate.warmth(level, pos) > 0.0F || level.getBrightness(LightLayer.SKY, pos) > 10 && Climate.temperature(level, pos) > 12.0F;
	}

	@Override
	protected boolean isRandomlyTicking(BlockState state) {
		return state.getValue(COUNT) > 0 && !state.getValue(DRY);
	}

	@Override
	protected void randomTick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
		if (random.nextInt(2) != 0 || !dries(level, pos)) {
			return;
		}
		int drying = state.getValue(DRYING) + 1;
		level.setBlockAndUpdate(pos, drying >= DONE ? state.setValue(DRYING, DONE).setValue(DRY, true) : state.setValue(DRYING, drying));
	}

	/** What hangs on it falls off when it is broken. */
	@Override
	public BlockState playerWillDestroy(Level level, BlockPos pos, BlockState state, Player player) {
		if (!level.isClientSide && state.getValue(COUNT) > 0 && !player.isCreative()) {
			Block.popResource(level, pos, takenFrom(state));
		}
		return super.playerWillDestroy(level, pos, state, player);
	}
}
