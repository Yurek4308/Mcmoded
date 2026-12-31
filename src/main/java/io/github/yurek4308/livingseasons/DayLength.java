package io.github.yurek4308.livingseasons;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;

/**
 * Short days in winter and long ones in summer. A day of the game keeps its 24000 ticks, so the seasons, the moon and
 * everything that counts days go on as before; only the clock runs faster while the sun is up in winter, and slower at
 * night, and the other way round in summer. The game window runs its clock the same way, so the sun moves smoothly.
 */
public final class DayLength {
	/** The sun is up from about 23000 to about 13000: 14000 ticks of the day. */
	public static final long SUNRISE = 23000L;
	public static final long SUNSET = 13000L;
	private static final float SUNLIT = 14000.0F / 24000.0F;
	/** How much longer the days grow by midsummer, and shorter by midwinter: about a quarter of the day either way. */
	private static final float MOST_CHANGE = 0.15F;

	private static long before = -1L;
	private static float behind;

	private DayLength() {
	}

	static void init() {
		ServerTickEvents.START_WORLD_TICK.register(level -> {
			if (level.dimension() == Level.OVERWORLD) {
				before = level.getDayTime();
			}
		});
		ServerTickEvents.END_WORLD_TICK.register(level -> {
			if (level.dimension() == Level.OVERWORLD) {
				before = adjust(level, before);
			}
		});
	}

	/** Whether the sun is up at this time of the day. */
	public static boolean isDay(long dayTime) {
		long time = Math.floorMod(dayTime, 24000L);
		return time >= SUNRISE || time < SUNSET;
	}

	/** How much of a whole day, from 0 to 1, the sun is up at this time of the year: two thirds in midsummer, a third in midwinter. */
	public static float daylight(float year) {
		if (!SeasonConfig.get().dayLength || !SeasonClock.isRunning()) {
			return SUNLIT;
		}
		// 1 in the middle of summer, -1 in the middle of winter.
		float summer = Mth.cos((year - 1.5F) * Mth.PI / 2.0F);
		return SUNLIT + MOST_CHANGE * summer;
	}

	/** How fast the clock runs now: faster through the short days and slower through the long nights of winter. */
	public static float speed(long dayTime, float year) {
		float share = daylight(year);
		return isDay(dayTime) ? SUNLIT / share : (1.0F - SUNLIT) / (1.0F - share);
	}

	/**
	 * Runs the clock a little faster or slower after the game has moved it on by one tick. Only when it did move by one: a
	 * clock that stands still, or is set by a command or by sleeping, is left as it is.
	 *
	 * @return the day time now
	 */
	static long adjust(ServerLevel level, long was) {
		long now = level.getDayTime();
		if (was < 0L || now != was + 1L || !level.tickRateManager().runsNormally()) {
			behind = 0.0F;
			return now;
		}
		long moved = step(now, SeasonClock.year());
		if (moved != 0L) {
			now += moved;
			level.setDayTime(now);
		}
		return now;
	}

	/** Ticks to add to the clock this tick, which the fractions of the ticks before add up to. */
	public static long step(long dayTime, float year) {
		behind += speed(dayTime, year) - 1.0F;
		long whole = (long) behind;
		behind -= whole;
		return whole;
	}

	/** For the game window, which keeps a count of its own. */
	public static final class Counter {
		private float behind;

		public long step(long dayTime, float year) {
			behind += speed(dayTime, year) - 1.0F;
			long whole = (long) behind;
			behind -= whole;
			return whole;
		}

		public void reset() {
			behind = 0.0F;
		}
	}
}
