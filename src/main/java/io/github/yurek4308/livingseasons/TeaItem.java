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

/** Tea or juice in a bottle. Hot tea warms from the inside in winter, cold tea cools in summer, and ice makes it better still. */
public final class TeaItem extends Item {
	enum Kind {
		HOT(0.0F), COLD(0.35F), ICED(0.7F),
		/** Made of what grows in the nether, so nobody has to carry water down there. */
		JUICE(0.5F),
		SAP(0.4F), KVASS(0.6F);

		/** How much of the heat it takes away at once. */
		final float cools;

		Kind(float cools) {
			this.cools = cools;
		}
	}

	private final Kind kind;
	/** How long it helps, in ticks. */
	private final int lasts;

	TeaItem(Kind kind, int lasts, Properties properties) {
		super(properties);
		this.kind = kind;
		this.lasts = lasts;
	}

	/** Whether this is a hot drink, which a thermos keeps hot. */
	public static boolean isHot(ItemStack stack) {
		return stack.getItem() instanceof TeaItem tea && tea.kind == Kind.HOT;
	}

	/** How long it helps, in ticks. */
	public int lasts() {
		return lasts;
	}

	@Override
	public ItemStack finishUsingItem(ItemStack stack, Level level, LivingEntity drinker) {
		ItemStack left = super.finishUsingItem(stack, level, drinker);
		if (!level.isClientSide) {
			drinker.addEffect(new MobEffectInstance(kind == Kind.HOT ? SeasonItems.WARMED : SeasonItems.REFRESHED, lasts));
			if (kind == Kind.HOT) {
				// Hot tea halves what is left of a cold.
				Homestead.ease(drinker);
			}
			drinker.removeEffect(kind == Kind.HOT ? SeasonItems.REFRESHED : SeasonItems.WARMED);
			if (drinker instanceof ServerPlayer player) {
				if (kind == Kind.HOT) {
					Body.warm(player, 0.4F);
				} else {
					Body.cool(player, kind.cools);
				}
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
		int minutes = lasts / 1200;
		if (kind == Kind.HOT) {
			lines.add(Component.translatable("livingseasons.tea.hot", minutes).withStyle(ChatFormatting.GOLD));
			return;
		}
		lines.add(Component.translatable("livingseasons.tea.cool", minutes).withStyle(ChatFormatting.AQUA));
		if (kind == Kind.JUICE) {
			lines.add(Component.translatable("livingseasons.tea.juice").withStyle(ChatFormatting.GRAY));
		}
		if (kind == Kind.SAP) {
			lines.add(Component.translatable("livingseasons.tea.sap").withStyle(ChatFormatting.GRAY));
		}
		if (kind == Kind.COLD) {
			lines.add(Component.translatable("livingseasons.tea.cold").withStyle(ChatFormatting.GRAY));
		}
	}
}
