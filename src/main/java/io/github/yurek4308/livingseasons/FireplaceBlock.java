package io.github.yurek4308.livingseasons;

import com.mojang.serialization.MapCodec;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.ItemTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.ShovelItem;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;
import org.jetbrains.annotations.Nullable;

/**
 * A stone fireplace. It warms a room more than a campfire does, but only while there is wood in it: logs, planks or coal
 * are put in by hand, each piece of wood burns for a while, and when the last of it is gone the fire goes out. Lit with
 * flint and steel or a fire charge, put out with a shovel. While it burns, smoke rises from the roof above it.
 */
public class FireplaceBlock extends HorizontalDirectionalBlock {
	public static final MapCodec<FireplaceBlock> CODEC = simpleCodec(FireplaceBlock::new);
	public static final BooleanProperty LIT = BlockStateProperties.LIT;
	public static final int MOST_FUEL = 15;
	public static final IntegerProperty FUEL = IntegerProperty.create("fuel", 0, MOST_FUEL);
	/** How long one share of wood burns: a log has three of them, four minutes; a full fireplace burns a whole day. */
	public static final int BURN = 1600;
	public static final int LOG = 3;
	public static final int PLANKS = 1;
	public static final int COAL = 6;
	/** How much it warms: a campfire gives 14. */
	public static final float HEAT = 18.0F;
	/**
	 * Fireplaces the game has shown burning lately, and when. The game draws the smoke of each from the roof above it for a
	 * while after it was last seen, so that it rises steadily. Only touched by the game that draws them.
	 */
	public static final Map<BlockPos, Long> SEEN = new HashMap<>();

	public FireplaceBlock(Properties properties) {
		super(properties);
		registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(LIT, false).setValue(FUEL, 0));
	}

	@Override
	protected MapCodec<? extends HorizontalDirectionalBlock> codec() {
		return CODEC;
	}

	@Override
	protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
		builder.add(FACING, LIT, FUEL);
	}

	/** Its opening faces whoever sets it. */
	@Nullable
	@Override
	public BlockState getStateForPlacement(BlockPlaceContext context) {
		return defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
	}

	/** How many shares of burning a piece gives, or 0 for what does not burn in a fireplace. */
	public static int fuelOf(ItemStack stack) {
		if (stack.is(ItemTags.LOGS_THAT_BURN)) {
			return LOG;
		}
		if (stack.is(ItemTags.COALS)) {
			return COAL;
		}
		if (stack.is(ItemTags.PLANKS)) {
			return PLANKS;
		}
		return 0;
	}

	/** Minutes it will still burn. */
	public static int minutesLeft(BlockState state) {
		return (int) Math.ceil(state.getValue(FUEL) * BURN / 1200.0);
	}

	@Override
	protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
		boolean lit = state.getValue(LIT);
		int fuel = state.getValue(FUEL);
		int adds = fuelOf(stack);
		if (adds > 0) {
			if (fuel + adds > MOST_FUEL) {
				if (!level.isClientSide) {
					player.displayClientMessage(Component.translatable("livingseasons.message.fireplace_full"), true);
				}
				return ItemInteractionResult.CONSUME;
			}
			if (!level.isClientSide) {
				level.setBlockAndUpdate(pos, state.setValue(FUEL, fuel + adds));
				stack.consume(1, player);
				level.playSound(null, pos, SoundEvents.WOOD_PLACE, SoundSource.BLOCKS, 0.8F, 0.9F);
				if (lit) {
					level.playSound(null, pos, SoundEvents.CAMPFIRE_CRACKLE, SoundSource.BLOCKS, 1.0F, 1.0F);
				}
			}
			return ItemInteractionResult.sidedSuccess(level.isClientSide);
		}
		boolean striker = stack.is(Items.FLINT_AND_STEEL);
		if ((striker || stack.is(Items.FIRE_CHARGE)) && !lit) {
			if (fuel == 0) {
				if (!level.isClientSide) {
					player.displayClientMessage(Component.translatable("livingseasons.message.fireplace_empty"), true);
				}
				return ItemInteractionResult.CONSUME;
			}
			if (!level.isClientSide) {
				light((ServerLevel) level, pos, state);
				if (striker) {
					stack.hurtAndBreak(1, player, hand == InteractionHand.MAIN_HAND ? EquipmentSlot.MAINHAND : EquipmentSlot.OFFHAND);
					level.playSound(null, pos, SoundEvents.FLINTANDSTEEL_USE, SoundSource.BLOCKS, 1.0F, 1.0F);
				} else {
					stack.consume(1, player);
					level.playSound(null, pos, SoundEvents.FIRECHARGE_USE, SoundSource.BLOCKS, 1.0F, 1.0F);
				}
				if (player instanceof ServerPlayer serverPlayer) {
					SeasonTriggers.happened(serverPlayer, "fireplace_lit");
				}
			}
			return ItemInteractionResult.sidedSuccess(level.isClientSide);
		}
		if (stack.getItem() instanceof ShovelItem && lit) {
			if (!level.isClientSide) {
				douse(level, pos, state);
				stack.hurtAndBreak(1, player, hand == InteractionHand.MAIN_HAND ? EquipmentSlot.MAINHAND : EquipmentSlot.OFFHAND);
			}
			return ItemInteractionResult.sidedSuccess(level.isClientSide);
		}
		return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
	}

	/** Sets the wood in it alight, if there is any. */
	public static boolean light(ServerLevel level, BlockPos pos, BlockState state) {
		if (state.getValue(LIT) || state.getValue(FUEL) == 0) {
			return false;
		}
		level.setBlockAndUpdate(pos, state.setValue(LIT, true));
		level.scheduleTick(pos, state.getBlock(), BURN);
		return true;
	}

	/** Puts the fire out. What wood is left stays in for later. */
	public static void douse(Level level, BlockPos pos, BlockState state) {
		level.setBlockAndUpdate(pos, state.setValue(LIT, false));
		level.playSound(null, pos, SoundEvents.FIRE_EXTINGUISH, SoundSource.BLOCKS, 0.6F, 1.0F);
	}

	/** A share of the wood has burnt away. */
	@Override
	protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
		if (!state.getValue(LIT)) {
			return;
		}
		int fuel = state.getValue(FUEL) - 1;
		if (fuel <= 0) {
			level.setBlockAndUpdate(pos, state.setValue(FUEL, 0).setValue(LIT, false));
			level.playSound(null, pos, SoundEvents.FIRE_EXTINGUISH, SoundSource.BLOCKS, 0.4F, 0.8F);
			return;
		}
		level.setBlockAndUpdate(pos, state.setValue(FUEL, fuel));
		level.scheduleTick(pos, this, BURN);
	}

	/** A burning fireplace that was moved or loaded without its clock still burns down. */
	@Override
	protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState old, boolean moved) {
		if (state.getValue(LIT) && !level.isClientSide && !level.getBlockTicks().hasScheduledTick(pos, this)) {
			level.scheduleTick(pos, this, BURN);
		}
	}

	/** Flames and embers in the hearth, the crackle of the wood; and the game is told that it burns, for the smoke. */
	@Override
	public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
		if (!state.getValue(LIT)) {
			return;
		}
		SEEN.put(pos.immutable(), level.getGameTime());
		Direction front = state.getValue(FACING);
		double x = pos.getX() + 0.5 + front.getStepX() * 0.12;
		double z = pos.getZ() + 0.5 + front.getStepZ() * 0.12;
		if (random.nextInt(8) == 0) {
			level.playLocalSound(x, pos.getY() + 0.3, z, SoundEvents.CAMPFIRE_CRACKLE, SoundSource.BLOCKS, 0.6F + random.nextFloat() * 0.4F,
					0.7F + random.nextFloat() * 0.4F, false);
		}
		for (int i = 0; i < 2; i++) {
			level.addParticle(ParticleTypes.SMALL_FLAME, x + (random.nextDouble() - 0.5) * 0.4, pos.getY() + 0.2 + random.nextDouble() * 0.25,
					z + (random.nextDouble() - 0.5) * 0.4, 0.0, 0.01, 0.0);
		}
		if (random.nextInt(3) == 0) {
			level.addParticle(ParticleTypes.LAVA, x, pos.getY() + 0.25, z, 0.0, 0.0, 0.0);
		}
	}
}
