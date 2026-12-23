package io.github.yurek4308.livingseasons;

import net.minecraft.network.chat.Component;

/** The seasons flow into each other. Each has a beginning, a height and an end with a character of its own. */
public enum Phase {
	/** Snow melts, snowdrops come up, every roof drips. */
	FIRST_THAW("first_thaw", 0.0F, 0.0F),
	SPRING("spring", 0.35F, 0.0F),
	/** Petals in the air. */
	BLOSSOM("blossom", 0.7F, 1.0F),
	/** Poplar fluff. */
	EARLY_SUMMER("early_summer", 1.0F, 0.0F),
	HIGH_SUMMER("high_summer", 1.35F, 2.0F),
	/** Dry grass and shooting stars. */
	LATE_SUMMER("late_summer", 1.7F, 1.0F),
	/** A few warm, still days with gossamer in the air. */
	INDIAN_SUMMER("indian_summer", 2.0F, 5.0F),
	GOLDEN_AUTUMN("golden_autumn", 2.35F, 0.0F),
	/** Hoarfrost in the morning. */
	FIRST_FROSTS("first_frosts", 2.7F, -2.0F),
	EARLY_WINTER("early_winter", 3.0F, 0.0F),
	DEEP_WINTER("deep_winter", 3.3F, -4.0F),
	/** It drips for a day or two, then the frost returns. */
	WINTER_THAW("winter_thaw", 3.74F, 6.0F);

	public final String id;
	private final float begins;
	/** Degrees on top of what the time of the year would bring. */
	final float warmer;

	Phase(String id, float begins, float warmer) {
		this.id = id;
		this.begins = begins;
		this.warmer = warmer;
	}

	public static Phase at(float year) {
		Phase found = FIRST_THAW;
		for (Phase phase : values()) {
			if (year >= phase.begins) {
				found = phase;
			}
		}
		return found;
	}

	public float begins() {
		return begins;
	}

	public Component displayName() {
		return Component.translatable("livingseasons.phase." + id);
	}

	/** How much more often this weather comes than at other times of the season. */
	float favours(Weather weather) {
		if (weather == Weather.SLEET) {
			// Sleet belongs to the edges of winter, when it is neither cold enough for snow nor warm enough for rain.
			return switch (this) {
				case FIRST_THAW, FIRST_FROSTS -> 2.0F;
				case WINTER_THAW -> 2.4F;
				case EARLY_WINTER, SPRING -> 0.6F;
				default -> 0.0F;
			};
		}
		return switch (this) {
			case FIRST_THAW -> weather == Weather.FOG || weather == Weather.DRIZZLE ? 1.8F : weather == Weather.THUNDERSTORM || weather == Weather.HAIL ? 0.1F : 1.0F;
			case SPRING -> weather == Weather.RAIN || weather == Weather.WINDY ? 1.3F : 1.0F;
			case BLOSSOM -> weather == Weather.CLEAR ? 1.5F : weather == Weather.HAIL || weather == Weather.THUNDERSTORM ? 1.4F : 1.0F;
			case EARLY_SUMMER -> weather == Weather.THUNDERSTORM || weather == Weather.DOWNPOUR ? 1.5F : weather == Weather.HEATWAVE ? 0.3F : 1.0F;
			case HIGH_SUMMER -> weather == Weather.HEATWAVE ? 2.2F : weather == Weather.THUNDERSTORM ? 1.3F : weather == Weather.FOG ? 0.2F : 1.0F;
			case LATE_SUMMER -> weather == Weather.CLEAR ? 1.6F : weather.wet ? 0.5F : 1.0F;
			case INDIAN_SUMMER -> weather == Weather.CLEAR ? 3.0F : weather == Weather.FOG ? 1.2F : 0.35F;
			case GOLDEN_AUTUMN -> weather == Weather.WINDY || weather == Weather.RAIN ? 1.3F : 1.0F;
			case FIRST_FROSTS -> weather == Weather.FOG || weather == Weather.DRIZZLE || weather == Weather.WINDY ? 1.5F : weather == Weather.THUNDERSTORM ? 0.0F : 1.0F;
			case EARLY_WINTER -> weather == Weather.SNOWFALL ? 1.4F : weather == Weather.BLIZZARD ? 0.6F : 1.0F;
			case DEEP_WINTER -> weather == Weather.CLEAR ? 1.3F : weather == Weather.BLIZZARD ? 1.5F : weather == Weather.FOG ? 0.5F : 1.0F;
			case WINTER_THAW -> weather == Weather.FOG || weather == Weather.DRIZZLE || weather == Weather.SNOWFALL ? 1.5F
					: weather == Weather.THUNDERSTORM || weather == Weather.HAIL || weather == Weather.BLIZZARD ? 0.2F : 1.0F;
		};
	}
}
