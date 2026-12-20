package io.github.yurek4308.livingseasons;

import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.ArrayList;
import java.util.List;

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
	private float wetness;
	private float grime;
	private float plaster;
	private float cloudiness = 0.15F;
	private SkyShow sky = SkyShow.NONE;
	private int skyTicks;
	private final List<Forecast> forecast = new ArrayList<>();

	public static SeasonData get(ServerLevel overworld) {
		return overworld.getDataStorage().computeIfAbsent(FACTORY, LivingSeasons.MOD_ID);
	}

	private static SeasonData load(CompoundTag tag, HolderLookup.Provider registries) {
		SeasonData data = new SeasonData();
		data.year = wrap(tag.getDouble("Year"));
		data.lastDayTime = tag.getLong("LastDayTime");
		if (tag.contains("Weather")) {
			data.weather = Weather.byName(tag.getString("Weather"));
			data.severity = tag.getFloat("Severity");
			data.weatherTicks = tag.getInt("WeatherTicks");
		}
		data.wind = Direction.from2DDataValue(tag.getInt("Wind"));
		data.wetness = tag.getFloat("Wetness");
		data.grime = tag.getFloat("Grime");
		data.plaster = tag.getFloat("Plaster");
		data.cloudiness = tag.contains("Cloudiness") ? tag.getFloat("Cloudiness") : data.weather.cloudiness(data.severity);
		for (SkyShow show : SkyShow.values()) {
			if (show.id.equals(tag.getString("Sky"))) {
				data.sky = show;
				data.skyTicks = tag.getInt("SkyTicks");
			}
		}
		for (Tag entry : tag.getList("Forecast", Tag.TAG_COMPOUND)) {
			CompoundTag next = (CompoundTag) entry;
			data.forecast.add(new Forecast(Weather.byName(next.getString("Weather")), next.getFloat("Severity"), next.getInt("Ticks")));
		}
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
		tag.putFloat("Wetness", wetness);
		tag.putFloat("Grime", grime);
		tag.putFloat("Plaster", plaster);
		tag.putFloat("Cloudiness", cloudiness);
		tag.putString("Sky", sky.id);
		tag.putInt("SkyTicks", skyTicks);
		ListTag list = new ListTag();
		for (Forecast next : forecast) {
			CompoundTag entry = new CompoundTag();
			entry.putString("Weather", next.weather().id);
			entry.putFloat("Severity", next.severity());
			entry.putInt("Ticks", next.ticks());
			list.add(entry);
		}
		tag.put("Forecast", list);
		return tag;
	}

	/**
	 * Follows the day counter, so a slept-through night counts too.
	 * Jumping back ("/time set day") leaves the season as it is.
	 *
	 * @return how many ticks have passed since the last call
	 */
	public long advance(long dayTime, double daysPerSeason) {
		long counted = 0L;
		if (lastDayTime >= 0L) {
			long passed = dayTime - lastDayTime;
			if (passed > 0L && passed <= TICKS_PER_DAY) {
				year = wrap(year + passed / (TICKS_PER_DAY * daysPerSeason));
				counted = passed;
			}
		}
		if (lastDayTime != dayTime) {
			lastDayTime = dayTime;
			setDirty();
		}
		return counted;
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

	/** How soaked the ground is, 0 to 1. */
	public float wetness() {
		return wetness;
	}

	public void setWetness(float value) {
		wetness = Math.clamp(value, 0.0F, 1.0F);
		setDirty();
	}

	/** Dust on windows, 0 to 1. */
	public float grime() {
		return grime;
	}

	/** How much of the sky is covered, 0 to 1. */
	public float cloudiness() {
		return cloudiness;
	}

	void setCloudiness(float value) {
		cloudiness = Math.clamp(value, 0.0F, 1.0F);
		setDirty();
	}

	/** Snow on windows, 0 to 1. */
	public float plaster() {
		return plaster;
	}

	public void setCoating(float dust, float snow) {
		grime = Math.clamp(dust, 0.0F, 1.0F);
		plaster = Math.clamp(snow, 0.0F, 1.0F);
		setDirty();
	}

	public SkyShow sky() {
		return sky;
	}

	int skyTicks() {
		return skyTicks;
	}

	void setSkyTicks(int ticks) {
		skyTicks = ticks;
	}

	void setSky(SkyShow show, int ticks) {
		sky = show;
		skyTicks = ticks;
		setDirty();
	}

	/** The weather to come, soonest first. {@link WeatherSystem} keeps it filled. */
	List<Forecast> forecast() {
		return forecast;
	}

	private static double wrap(double value) {
		double wrapped = value % 4.0;
		return wrapped < 0.0 ? wrapped + 4.0 : wrapped;
	}
}
