package io.github.yurek4308.livingseasons;

import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

/** The places for warm and light clothes. They are apart from armour, so armour stays where it is. */
public enum Clothes {
	HAT, SCARF, MITTENS, BOOTS;

	/** Where this is worn, or null for anything but clothes. */
	@Nullable
	public static Clothes of(ItemStack stack) {
		return stack.getItem() instanceof ClothesItem item ? item.place : null;
	}
}
