package io.github.yurek4308.livingseasons;

import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;

/** The End is quiet for most of the year. In late spring its chorus trees bloom, and the long nights of autumn and winter bring star storms. */
public enum EndTime {
	QUIET("quiet"), BLOOM("bloom");

	private static final float FULL_BLOOM = 0.95F;
	private static final float BLOOM_LENGTH = 0.62F;
	private static final float FADE = 0.2F;

	public final String id;

	EndTime(String id) {
		this.id = id;
	}

	public Component describe() {
		return Component.translatable("livingseasons.end." + id);
	}

	public static boolean isHere(Level level) {
		return level.dimension() == Level.END && SeasonClock.isRunning() && SeasonConfig.get().endSeasons;
	}

	public static EndTime now() {
		return bloom() > 0.5F ? BLOOM : QUIET;
	}

	/** How much the chorus trees are in bloom, 0 to 1. */
	public static float bloom() {
		if (!SeasonClock.isRunning() || !SeasonConfig.get().endSeasons) {
			return 0.0F;
		}
		return Mth.clamp((BLOOM_LENGTH - Math.abs(SeasonClock.year() - FULL_BLOOM)) / FADE, 0.0F, 1.0F);
	}

	/** 1 in the months of star storms, 0 in the others. */
	static float starry() {
		return Mth.clamp((SeasonClock.year() - 2.0F) / 0.2F, 0.0F, 1.0F);
	}
}
