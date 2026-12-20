package io.github.yurek4308.livingseasons;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.level.Level;

import java.util.List;

/** Tea in a bottle. Hot tea warms from the inside and keeps one warm for a while. Cold tea only quenches thirst. */
public final class TeaItem extends Item {
	/** How long it warms, in ticks, or 0 for cold tea. */
	public final int warmsFor;

	TeaItem(int warmsFor, Properties properties) {
		super(properties);
		this.warmsFor = warmsFor;
	}

	@Override
	public ItemStack finishUsingItem(ItemStack stack, Level level, LivingEntity drinker) {
		ItemStack left = super.finishUsingItem(stack, level, drinker);
		if (!level.isClientSide && warmsFor > 0) {
			drinker.addEffect(new MobEffectInstance(SeasonItems.WARMED, warmsFor));
			if (drinker instanceof ServerPlayer player) {
				Body.warm(player, 0.4F);
			}
		}
		if (left.isEmpty()) {
			return new ItemStack(Items.GLASS_BOTTLE);
		}
		if (drinker instanceof Player player && !player.hasInfiniteMaterials()) {
			player.getInventory().placeItemBackInInventory(new ItemStack(Items.GLASS_BOTTLE));
		}
		return left;
	}

	@Override
	public int getUseDuration(ItemStack stack, LivingEntity drinker) {
		return 40;
	}

	@Override
	public UseAnim getUseAnimation(ItemStack stack) {
		return UseAnim.DRINK;
	}

	@Override
	public SoundEvent getDrinkingSound() {
		return SoundEvents.GENERIC_DRINK;
	}

	@Override
	public SoundEvent getEatingSound() {
		return SoundEvents.GENERIC_DRINK;
	}

	@Override
	public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
		if (warmsFor > 0) {
			lines.add(Component.translatable("livingseasons.tea.hot", warmsFor / 1200).withStyle(ChatFormatting.GOLD));
		} else {
			lines.add(Component.translatable("livingseasons.tea.cold").withStyle(ChatFormatting.GRAY));
		}
	}
}
