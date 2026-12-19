package io.github.yurek4308.livingseasons;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;

/** The four seasons, in the order they follow each other. */
public enum Season {
	SPRING("spring", ChatFormatting.GREEN),
	SUMMER("summer", ChatFormatting.YELLOW),
	AUTUMN("autumn", ChatFormatting.GOLD),
	WINTER("winter", ChatFormatting.AQUA);

	public final String id;
	private final ChatFormatting color;

	Season(String id, ChatFormatting color) {
		this.id = id;
		this.color = color;
	}

	public Component displayName() {
		return Component.translatable("livingseasons.season." + id).withStyle(color);
	}

	/** @param year position in the year, from 0 (start of spring) to 4 (end of winter) */
	public static Season at(float year) {
		return values()[Math.floorMod((int) Math.floor(year), 4)];
	}
}
