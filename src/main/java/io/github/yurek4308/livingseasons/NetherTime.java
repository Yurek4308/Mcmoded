package io.github.yurek4308.livingseasons;

import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;

/** The four times of the Nether. They follow the year of the overworld and melt into one another. */
public enum NetherTime {
	SPORES("spores", -2.0F),
	HEAT("heat", 5.0F),
	ASH("ash", -1.0F),
	COOL("cool", -10.0F);

	/** Two times share the days around the turn of a season. */
	private static final float OVERLAP = 0.16F;

	public final String id;
	private final float warmer;

	NetherTime(String id, float warmer) {
		this.id = id;
		this.warmer = warmer;
	}

	/** How much of this time is in the air, 0 to 1. */
	public float strength() {
		if (!SeasonClock.isRunning() || !SeasonConfig.get().netherSeasons) {
			return 0.0F;
		}
		float away = Math.abs(SeasonClock.year() - ordinal() - 0.5F);
		away = Math.min(away, 4.0F - away);
		float part = Mth.clamp((0.5F + OVERLAP / 2.0F - away) / OVERLAP, 0.0F, 1.0F);
		return part * part * (3.0F - 2.0F * part);
	}

	public static NetherTime now() {
		return values()[SeasonClock.season().ordinal()];
	}

	public Component describe() {
		return Component.translatable("livingseasons.nether." + id);
	}

	/** How many degrees hotter it is than usual. */
	static float warmth() {
		float warmth = 0.0F;
		for (NetherTime time : values()) {
			warmth += time.warmer * time.strength();
		}
		return warmth;
	}

	public static boolean isHere(Level level) {
		return level.dimension() == Level.NETHER && SeasonClock.isRunning() && SeasonConfig.get().netherSeasons;
	}
}
