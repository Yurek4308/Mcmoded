package io.github.yurek4308.livingseasons;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;

import java.util.List;

/** The name does not warn, but the hint below it does. Who eats it all the same is ill for a while and learns what it was. */
public final class DeathCapItem extends BlockItem {
	DeathCapItem(Block block) {
		super(block, new Item.Properties().food(new FoodProperties.Builder().nutrition(1).saturationModifier(0.1F)
				.effect(new MobEffectInstance(MobEffects.POISON, 12 * 20), 1.0F)
				.effect(new MobEffectInstance(MobEffects.CONFUSION, 10 * 20), 1.0F)
				.effect(new MobEffectInstance(MobEffects.WEAKNESS, 60 * 20), 1.0F).build()));
	}

	@Override
	public ItemStack finishUsingItem(ItemStack stack, Level level, LivingEntity eater) {
		if (!level.isClientSide && eater instanceof Player player) {
			player.displayClientMessage(Component.translatable("livingseasons.death_cap.eaten").withStyle(ChatFormatting.RED), true);
		}
		return super.finishUsingItem(stack, level, eater);
	}

	@Override
	public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
		lines.add(Component.translatable("livingseasons.death_cap.hint").withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC));
	}
}
