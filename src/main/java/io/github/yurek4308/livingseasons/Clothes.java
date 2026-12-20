package io.github.yurek4308.livingseasons;

import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/** The places for clothes. They are apart from armour, so armour stays where it is. New ones go to the end, because worlds remember the order. */
public enum Clothes {
	HAT, SCARF, MITTENS, BOOTS,
	/** A whole suit right on the skin, below all armour. */
	UNDER;

	/** From head to foot, as the wardrobe shows them. */
	public static final List<Clothes> FROM_HEAD_TO_FOOT = List.of(HAT, SCARF, UNDER, MITTENS, BOOTS);

	/** Where this is worn, or null for anything but clothes. */
	@Nullable
	public static Clothes of(ItemStack stack) {
		return stack.getItem() instanceof ClothesItem item ? item.place : null;
	}
}
