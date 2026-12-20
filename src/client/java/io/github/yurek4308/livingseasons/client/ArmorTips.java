package io.github.yurek4308.livingseasons.client;

import io.github.yurek4308.livingseasons.Body;
import io.github.yurek4308.livingseasons.Lining;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

import java.util.List;

/** Tells how warm or cool a piece of armour is, and what it is lined with. */
final class ArmorTips {
	private ArmorTips() {
	}

	static void add(ItemStack stack, List<Component> lines) {
		if (Lining.needed(stack) == 0) {
			return;
		}
		Lining lining = Lining.in(stack);
		int place = Math.min(1, lines.size());
		float warmth = Body.warmthOf(stack);
		float airy = lining == null ? 0.0F : lining.kind().airy;
		if (airy > 0.0F) {
			lines.add(place, Component.translatable("livingseasons.clothes.airy", Math.round(airy)).withStyle(ChatFormatting.AQUA));
		} else if (warmth > 0.0F) {
			lines.add(place, Component.translatable("livingseasons.clothes.warmth", Math.round(warmth * Body.DEGREES_PER_WARMTH)).withStyle(ChatFormatting.GOLD));
		}
		if (lining != null) {
			lines.add(place, Component.translatable("livingseasons.lining." + lining.kind().id).withStyle(ChatFormatting.GRAY));
		}
	}
}
