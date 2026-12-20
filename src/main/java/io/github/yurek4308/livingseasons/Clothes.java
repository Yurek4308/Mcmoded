package io.github.yurek4308.livingseasons;

import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

/** Warm things to wear. They have places of their own, so armour stays where it is. */
public enum Clothes {
	HAT("warm_hat", 2.0F, 0xB5473C),
	SCARF("scarf", 1.5F, 0x3F7FA6),
	MITTENS("mittens", 1.0F, 0xB5473C),
	BOOTS("felt_boots", 1.5F, 0x8C8479);

	public final String id;
	/** How much it keeps out the cold. One point stands for about three degrees. */
	public final float warmth;
	/** The colour until somebody dyes it. */
	public final int color;

	Clothes(String id, float warmth, int color) {
		this.id = id;
		this.warmth = warmth;
		this.color = color;
	}

	/** What kind of clothing this is, or null for anything else. */
	@Nullable
	public static Clothes of(ItemStack stack) {
		return stack.getItem() instanceof ClothesItem item ? item.kind : null;
	}
}
