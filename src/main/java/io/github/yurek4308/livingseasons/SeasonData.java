package io.github.yurek4308.livingseasons;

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

	public static SeasonData get(ServerLevel overworld) {
		return overworld.getDataStorage().computeIfAbsent(FACTORY, LivingSeasons.MOD_ID);
	}

	private static SeasonData load(CompoundTag tag, HolderLookup.Provider registries) {
		SeasonData data = new SeasonData();
		data.year = wrap(tag.getDouble("Year"));
		data.lastDayTime = tag.getLong("LastDayTime");
		return data;
	}

	@Override
	public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
		tag.putDouble("Year", year);
		tag.putLong("LastDayTime", lastDayTime);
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

	private static double wrap(double value) {
		double wrapped = value % 4.0;
		return wrapped < 0.0 ? wrapped + 4.0 : wrapped;
	}
}
