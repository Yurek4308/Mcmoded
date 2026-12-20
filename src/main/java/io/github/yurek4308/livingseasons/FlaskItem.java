package io.github.yurek4308.livingseasons;

import com.mojang.serialization.Codec;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LayeredCauldronBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;

import java.util.List;

/** Holds eight sips of water. Sneaking pours some of it over the head, which cools longer than it quenches. */
public final class FlaskItem extends Item {
	public static final int MOST = 8;
	private static final int BUCKET_OF_CAULDRON = 3;
	private static final int POURED = 2;
	private static final float SIP = 0.22F;
	public static final DataComponentType<Integer> SIPS = Registry.register(BuiltInRegistries.DATA_COMPONENT_TYPE, LivingSeasons.id("sips"),
			DataComponentType.<Integer>builder().persistent(Codec.intRange(0, MOST)).networkSynchronized(ByteBufCodecs.VAR_INT).build());

	FlaskItem(Properties properties) {
		super(properties);
	}

	public static int sips(ItemStack flask) {
		return flask.getOrDefault(SIPS, 0);
	}

	private static void fill(Player player, ItemStack flask, int sips) {
		flask.set(SIPS, Math.min(MOST, sips));
		player.level().playSound(null, player.blockPosition(), SoundEvents.BOTTLE_FILL, SoundSource.PLAYERS, 1.0F, 0.8F);
	}

	@Override
	public InteractionResult useOn(UseOnContext context) {
		Level level = context.getLevel();
		BlockPos pos = context.getClickedPos();
		BlockState state = level.getBlockState(pos);
		Player player = context.getPlayer();
		if (player == null || !state.is(Blocks.WATER_CAULDRON) || sips(context.getItemInHand()) >= MOST) {
			return InteractionResult.PASS;
		}
		if (!level.isClientSide) {
			fill(player, context.getItemInHand(), sips(context.getItemInHand()) + BUCKET_OF_CAULDRON);
			LayeredCauldronBlock.lowerFillLevel(state, level, pos);
		}
		return InteractionResult.sidedSuccess(level.isClientSide);
	}

	@Override
	public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
		ItemStack flask = player.getItemInHand(hand);
		BlockHitResult hit = getPlayerPOVHitResult(level, player, ClipContext.Fluid.SOURCE_ONLY);
		if (sips(flask) < MOST && hit.getType() == HitResult.Type.BLOCK && level.mayInteract(player, hit.getBlockPos())
				&& level.getFluidState(hit.getBlockPos()).is(FluidTags.WATER)) {
			if (!level.isClientSide) {
				fill(player, flask, MOST);
			}
			return InteractionResultHolder.sidedSuccess(flask, level.isClientSide);
		}
		if (sips(flask) == 0) {
			return InteractionResultHolder.pass(flask);
		}
		if (player.isSecondaryUseActive()) {
			if (level instanceof ServerLevel server && player instanceof ServerPlayer wet) {
				int poured = Math.min(POURED, sips(flask));
				spend(player, flask, poured);
				Body.soak(wet, 0.45F * poured);
				player.clearFire();
				server.playSound(null, player.blockPosition(), SoundEvents.GENERIC_SPLASH, SoundSource.PLAYERS, 0.5F, 1.3F);
				server.sendParticles(ParticleTypes.SPLASH, player.getX(), player.getEyeY() + 0.3, player.getZ(), 30, 0.25, 0.1, 0.25, 0.0);
			}
			player.getCooldowns().addCooldown(this, 12);
			return InteractionResultHolder.sidedSuccess(flask, level.isClientSide);
		}
		player.startUsingItem(hand);
		return InteractionResultHolder.consume(flask);
	}

	private static void spend(Player player, ItemStack flask, int sips) {
		if (!player.hasInfiniteMaterials()) {
			flask.set(SIPS, Math.max(0, sips(flask) - sips));
		}
	}

	@Override
	public ItemStack finishUsingItem(ItemStack flask, Level level, LivingEntity drinker) {
		if (drinker instanceof ServerPlayer player) {
			spend(player, flask, 1);
			Body.drink(player, SIP);
			Body.cool(player, 0.12F);
		}
		return flask;
	}

	@Override
	public int getUseDuration(ItemStack stack, LivingEntity drinker) {
		return 24;
	}

	@Override
	public UseAnim getUseAnimation(ItemStack stack) {
		return UseAnim.DRINK;
	}

	@Override
	public boolean isBarVisible(ItemStack flask) {
		return sips(flask) > 0;
	}

	@Override
	public int getBarWidth(ItemStack flask) {
		return Math.round(13.0F * sips(flask) / MOST);
	}

	@Override
	public int getBarColor(ItemStack flask) {
		return 0x3F92E8;
	}

	@Override
	public void appendHoverText(ItemStack flask, TooltipContext context, List<Component> lines, TooltipFlag flag) {
		lines.add(Component.translatable("livingseasons.flask.sips", sips(flask), MOST).withStyle(ChatFormatting.AQUA));
		lines.add(Component.translatable("livingseasons.flask.fill").withStyle(ChatFormatting.GRAY));
		lines.add(Component.translatable("livingseasons.flask.pour").withStyle(ChatFormatting.GRAY));
	}
}
