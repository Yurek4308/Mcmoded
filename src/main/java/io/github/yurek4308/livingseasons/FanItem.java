package io.github.yurek4308.livingseasons;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.level.Level;

import java.util.List;

/** A paper fan. It needs neither ice nor water, only a quiet moment. */
public final class FanItem extends Item {
	private static final int WAVE_TICKS = 10;
	/** Each wave takes this much of the heat away, down to what a fan can do. */
	private static final float COOLS = 0.014F;
	private static final float BEST = 0.15F;

	FanItem(Properties properties) {
		super(properties);
	}

	@Override
	public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
		player.startUsingItem(hand);
		return InteractionResultHolder.consume(player.getItemInHand(hand));
	}

	@Override
	public void onUseTick(Level level, LivingEntity user, ItemStack fan, int left) {
		if (left % WAVE_TICKS != 0 || !(user instanceof ServerPlayer player)) {
			return;
		}
		level.playSound(null, player.blockPosition(), SoundEvents.PHANTOM_FLAP, SoundSource.PLAYERS, 0.25F, 1.7F + level.getRandom().nextFloat() * 0.3F);
		float swelter = Body.swelter(player);
		if (swelter > BEST) {
			Body.cool(player, Math.min(COOLS, swelter - BEST));
			if (left % (WAVE_TICKS * 2) == 0) {
				fan.hurtAndBreak(1, player, LivingEntity.getSlotForHand(player.getUsedItemHand()));
			}
		}
	}

	@Override
	public int getUseDuration(ItemStack stack, LivingEntity user) {
		return 72000;
	}

	@Override
	public UseAnim getUseAnimation(ItemStack stack) {
		return UseAnim.BRUSH;
	}

	@Override
	public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
		lines.add(Component.translatable("livingseasons.fan").withStyle(ChatFormatting.GRAY));
	}
}
