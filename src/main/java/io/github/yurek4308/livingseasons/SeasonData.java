package io.github.yurek4308.livingseasons;

import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;

/** Remembers the position in the year together with the world save. */
public final class SeasonData extends SavedData {
	private static final long TICKS_PER_DAY = 24000L;
	private static final Factory<SeasonData> FACTORY = new Factory<>(SeasonData::new, SeasonData::load, null);

	/** Position in the year, 0..4. A new world starts in the middle of summer. */
	private double year = 1.5;
	private long lastDayTime = -1L;
	private Weather weather = Weather.CLEAR;
	private float severity;
	private int weatherTicks = 6000;
	/** Set by command, or negative to let the weather decide. */
	private float windOverride = -1.0F;
	private Direction wind = Direction.EAST;

	public static SeasonData get(ServerLevel overworld) {
		return overworld.getDataStorage().computeIfAbsent(FACTORY, LivingSeasons.MOD_ID);
	}

	private static SeasonData load(CompoundTag tag, HolderLookup.Provider registries) {
		SeasonData data = new SeasonData();
		data.year = wrap(tag.getDouble("Year"));
		data.lastDayTime = tag.getLong("LastDayTime");
		if (tag.contains("Weather")) {
			for (Weather weather : Weather.values()) {
				if (weather.id.equals(tag.getString("Weather"))) {
					data.weather = weather;
				}
			}
			data.severity = tag.getFloat("Severity");
			data.weatherTicks = tag.getInt("WeatherTicks");
		}
		data.wind = Direction.from2DDataValue(tag.getInt("Wind"));
		return data;
	}

	@Override
	public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
		tag.putDouble("Year", year);
		tag.putLong("LastDayTime", lastDayTime);
		tag.putString("Weather", weather.id);
		tag.putFloat("Severity", severity);
		tag.putInt("WeatherTicks", weatherTicks);
		tag.putInt("Wind", wind.get2DDataValue());
		return tag;
	}

	/**
	 * Follows the day counter, so a slept-through night counts too.
	 * Jumping back ("/time set day") leaves the season as it is.
	 */
	public void advance(long dayTime, double daysPerSeason) {
		if (lastDayTime >= 0L) {
			long passed = dayTime - lastDayTime;
			if (passed > 0L && passed <= TICKS_PER_DAY) {
				year = wrap(year + passed / (TICKS_PER_DAY * daysPerSeason));
			}
		}
		if (lastDayTime != dayTime) {
			lastDayTime = dayTime;
			setDirty();
		}
	}

	public float year() {
		// Guard against rounding up to exactly 4.
		return Math.min((float) year, 3.9999F);
	}

	public void setYear(double value) {
		year = wrap(value);
		setDirty();
	}

	public Weather weather() {
		return weather;
	}

	public float severity() {
		return severity;
	}

	public int weatherTicks() {
		return weatherTicks;
	}

	void setWeatherTicks(int ticks) {
		weatherTicks = ticks;
		setDirty();
	}

	void setWeather(Weather next, float severityNow, int ticks) {
		weather = next;
		severity = severityNow;
		weatherTicks = ticks;
		windOverride = -1.0F;
		setDirty();
	}

	public float windStrength() {
		return windOverride >= 0.0F ? windOverride : weather.windAt(severity);
	}

	void setWindStrength(float strength) {
		windOverride = strength;
	}

	public Direction wind() {
		return wind;
	}

	public void setWind(Direction direction) {
		wind = direction;
		setDirty();
	}

	private static double wrap(double value) {
		double wrapped = value % 4.0;
		return wrapped < 0.0 ? wrapped + 4.0 : wrapped;
	}
}
