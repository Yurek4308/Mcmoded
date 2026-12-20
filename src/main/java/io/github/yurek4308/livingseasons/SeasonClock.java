package io.github.yurek4308.livingseasons;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.level.biome.Biome;

import java.util.List;

/**
 * The current position in the year, shared by game logic and rendering.
 * The server moves it forward, clients receive it over the network.
 *
 * <p>0..1 is spring, 1..2 summer, 2..3 autumn, 3..4 winter.
 */
public final class SeasonClock {
	/** Used when no seasons are running, for example on a server without the mod. */
	public static final float OFF = -1.0F;

	/** Below this temperature water freezes and rain turns to snow. Same as vanilla. */
	private static final float FREEZING = 0.15F;
	/** Biomes at least this warm (deserts, jungles, savannas) have no winter. */
	private static final float TROPICAL = 0.95F;
	/** How much winter cools every other biome. */
	private static final float WINTER_COOLING = 0.95F;

	private static volatile float year = OFF;
	private static volatile Weather weather = Weather.CLEAR;
	private static volatile float severity;
	private static volatile float windStrength;
	private static volatile Direction wind = Direction.EAST;
	private static volatile float wetness;
	private static volatile float grime;
	private static volatile float plaster;
	private static volatile float cloudiness = 0.15F;
	private static volatile SkyShow sky = SkyShow.NONE;
	private static volatile int weatherTicks;
	private static volatile float daysPerSeason = 8.0F;
	private static volatile List<Forecast> forecast = List.of();

	private SeasonClock() {
	}

	public static float year() {
		return year;
	}

	public static void setYear(float value) {
		year = value;
	}

	public static Weather weather() {
		return weather;
	}

	/** How bad the weather is, from 0 for barely noticeable to 1 for dreadful. */
	public static float severity() {
		return severity;
	}

	/** From 0 for a calm to 1 for a storm. */
	public static float windStrength() {
		return windStrength;
	}

	/** Where the wind blows to. */
	public static Direction wind() {
		return wind;
	}

	public static void setWeather(Weather weatherNow, float severityNow, Direction windNow, float strength) {
		weather = weatherNow;
		severity = severityNow;
		wind = windNow;
		windStrength = strength;
	}

	/** How soaked the ground is, 0 to 1. */
	public static float wetness() {
		return wetness;
	}

	public static void setWetness(float value) {
		wetness = value;
	}

	/** How much dust has settled on windows since the last rain, 0 to 1. */
	public static float grime() {
		return grime;
	}

	/** How much snow sticks to windows, 0 to 1. */
	public static float plaster() {
		return plaster;
	}

	public static void setCoating(float dust, float snow) {
		grime = dust;
		plaster = snow;
	}

	/** How much of the sky is covered, 0 to 1. It fits the weather most of the time, but not always. */
	public static float cloudiness() {
		return cloudiness;
	}

	public static void setCloudiness(float value) {
		cloudiness = value;
	}

	public static Phase phase() {
		return Phase.at(Math.max(year, 0.0F));
	}

	public static SkyShow sky() {
		return sky;
	}

	/** Ticks until the weather changes. */
	public static int weatherTicks() {
		return weatherTicks;
	}

	/** What comes after the present weather, soonest first. */
	public static List<Forecast> forecast() {
		return forecast;
	}

	public static float daysPerSeason() {
		return daysPerSeason;
	}

	static void setOutlook(SkyShow skyNow, int ticksLeft, float seasonLength, List<Forecast> next) {
		sky = skyNow;
		weatherTicks = ticksLeft;
		daysPerSeason = seasonLength;
		forecast = List.copyOf(next);
	}

	/** Takes over everything the server has sent. */
	public static void receive(SeasonPayload news) {
		setYear(news.year());
		setWeather(news.weather(), news.severity(), Direction.from2DDataValue(news.wind()), news.windStrength());
		setWetness(news.wetness());
		setCoating(news.grime(), news.plaster());
		setCloudiness(news.cloudiness());
		setOutlook(news.sky(), news.weatherTicks(), news.daysPerSeason(), news.forecast());
	}

	/** Back to a world without seasons. */
	public static void stop() {
		year = OFF;
		weather = Weather.CLEAR;
		windStrength = 0.0F;
		wetness = 0.0F;
		grime = 0.0F;
		plaster = 0.0F;
		sky = SkyShow.NONE;
		forecast = List.of();
	}

	public static boolean isRunning() {
		return year >= 0.0F;
	}

	public static Season season() {
		return Season.at(Math.max(year, 0.0F));
	}

	public static boolean hasSeasons(Biome biome) {
		return biome.getBaseTemperature() < TROPICAL;
	}

	/** Cooling ramps up through late autumn and fades in early spring. */
	static float cooling(float year) {
		if (year < 0.0F) {
			return 0.0F;
		}
		if (year < 1.0F) {
			return WINTER_COOLING * (1.0F - Mth.clamp(year / 0.3F, 0.0F, 1.0F));
		}
		float cooling = WINTER_COOLING * Mth.clamp((year - 2.6F) / 0.5F, 0.0F, 1.0F);
		if (year > 3.74F) {
			// The thaw in the middle of the winter. The frost comes back before spring.
			float middle = 1.0F - Math.abs(year - 3.83F) / 0.09F;
			cooling -= 0.42F * Mth.clamp(middle * 1.6F, 0.0F, 1.0F);
		}
		return cooling;
	}

	/** True where the season alone makes it cold enough for snow. Higher ground gets there first. */
	public static boolean isCold(Biome biome, int y) {
		return isCold(biome, y, year);
	}

	static boolean isCold(Biome biome, int y, float now) {
		if (now < 0.0F || !hasSeasons(biome)) {
			return false;
		}
		float cooling = cooling(now);
		if (cooling <= 0.0F) {
			return false;
		}
		float altitude = Math.max(0, y - 64) * 0.004F;
		return biome.getBaseTemperature() - cooling - altitude < FREEZING;
	}

	public static boolean isCold(Biome biome, BlockPos pos) {
		return isCold(biome, pos.getY());
	}
}
