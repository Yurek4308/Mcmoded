package io.github.yurek4308.livingseasons;

import net.minecraft.network.chat.Component;

/** Kinds of weather. Each comes in any strength, from barely noticeable to dreadful. */
public enum Weather {
	CLEAR("clear", false, 8000, 20000, 0.0F, 0.15F),
	WINDY("windy", false, 4000, 10000, 0.35F, 1.0F),
	FOG("fog", false, 3000, 8000, 0.0F, 0.05F),
	HEATWAVE("heatwave", false, 8000, 18000, 0.0F, 0.1F),
	DRIZZLE("drizzle", true, 4000, 12000, 0.05F, 0.2F),
	RAIN("rain", true, 4000, 12000, 0.1F, 0.45F),
	DOWNPOUR("downpour", true, 2400, 6000, 0.3F, 0.7F),
	THUNDERSTORM("thunderstorm", true, 3000, 8000, 0.4F, 0.9F),
	HAIL("hail", true, 1200, 3000, 0.3F, 0.7F),
	SNOWFALL("snowfall", true, 4000, 14000, 0.05F, 0.5F),
	BLIZZARD("blizzard", true, 2400, 7000, 0.8F, 1.0F),
	TORNADO("tornado", true, 2600, 4200, 0.6F, 1.0F),
	SANDSTORM("sandstorm", false, 2400, 6000, 0.6F, 1.0F),
	/** Wet snow and rain together, around freezing: it soaks through everything. Kept last, the pictures of the forecast go by order. */
	SLEET("sleet", true, 3000, 9000, 0.15F, 0.55F);

	public final String id;
	/** Whether rain or snow falls. */
	public final boolean wet;
	final int shortest;
	final int longest;
	private final float calmWind;
	private final float strongWind;

	Weather(String id, boolean wet, int shortest, int longest, float calmWind, float strongWind) {
		this.id = id;
		this.wet = wet;
		this.shortest = shortest;
		this.longest = longest;
		this.calmWind = calmWind;
		this.strongWind = strongWind;
	}

	/** How hard the wind blows, 0 to 1. */
	float windAt(float severity) {
		return calmWind + (strongWind - calmWind) * severity;
	}

	/** How thick rain or snow looks, 0 to 1. Never so thin that the game calls it dry. */
	public float density(float severity) {
		return switch (this) {
			case DRIZZLE -> 0.3F + 0.2F * severity;
			case HAIL -> 0.45F + 0.3F * severity;
			case RAIN, SNOWFALL -> 0.45F + 0.5F * severity;
			case SLEET -> 0.5F + 0.4F * severity;
			default -> 1.0F;
		};
	}

	static Weather byName(String id) {
		for (Weather weather : values()) {
			if (weather.id.equals(id)) {
				return weather;
			}
		}
		return CLEAR;
	}

	static Weather byNumber(int number) {
		return values()[Math.floorMod(number, values().length)];
	}

	/** Whether lightning comes with it. */
	public boolean thunders() {
		return this == THUNDERSTORM || this == TORNADO;
	}

	/** Whether it can come at this time of the year. */
	boolean fits(float year) {
		boolean winter = SeasonClock.cooling(year) > 0.6F;
		return switch (this) {
			case SNOWFALL, BLIZZARD -> winter;
			case HEATWAVE -> Season.at(year) == Season.SUMMER;
			case CLEAR, WINDY, FOG, SANDSTORM -> true;
			default -> !winter;
		};
	}

	/** Pressure of the air in hectopascal. Bad weather comes with low pressure. */
	float pressure(float severity) {
		return switch (this) {
			case CLEAR -> 1024.0F;
			case FOG -> 1019.0F;
			case HEATWAVE -> 1016.0F;
			case WINDY -> 1009.0F - 14.0F * severity;
			case DRIZZLE -> 1010.0F - 4.0F * severity;
			case RAIN -> 1005.0F - 9.0F * severity;
			case SNOWFALL -> 1007.0F - 10.0F * severity;
			case DOWNPOUR -> 1000.0F - 10.0F * severity;
			case HAIL, THUNDERSTORM -> 998.0F - 16.0F * severity;
			case BLIZZARD -> 988.0F - 18.0F * severity;
			case TORNADO -> 972.0F - 32.0F * severity;
			case SANDSTORM -> 1003.0F - 14.0F * severity;
			case SLEET -> 1004.0F - 8.0F * severity;
		};
	}

	/** How much of the sky is usually covered, 0 to 1. */
	float cloudiness(float severity) {
		return switch (this) {
			case CLEAR -> 0.15F;
			case HEATWAVE -> 0.05F;
			case WINDY -> 0.4F;
			case FOG -> 0.5F;
			case SANDSTORM -> 0.3F;
			case DRIZZLE -> 0.75F + 0.1F * severity;
			case RAIN, SNOWFALL -> 0.85F + 0.15F * severity;
			default -> 1.0F;
		};
	}

	public boolean needsWinter() {
		return this == SNOWFALL || this == BLIZZARD;
	}

	boolean isDangerous(float severity) {
		return switch (this) {
			case BLIZZARD, THUNDERSTORM, TORNADO, SANDSTORM -> true;
			case HAIL -> severity >= 0.25F;
			case DOWNPOUR, WINDY, HEATWAVE -> severity >= 0.6F;
			default -> false;
		};
	}

	/** For example "severe hail". */
	public Component describe(float severity) {
		return Component.translatable("livingseasons.weather." + id,
				Component.translatable("livingseasons.severity." + Severity.of(severity).id));
	}

	/** Named steps of strength, for commands and messages. */
	public enum Severity {
		LIGHT("light", 0.1F),
		MODERATE("moderate", 0.4F),
		SEVERE("severe", 0.7F),
		EXTREME("extreme", 1.0F);

		public final String id;
		public final float value;

		Severity(String id, float value) {
			this.id = id;
			this.value = value;
		}

		static Severity of(float severity) {
			return severity < 0.25F ? LIGHT : severity < 0.55F ? MODERATE : severity < 0.85F ? SEVERE : EXTREME;
		}
	}
}
