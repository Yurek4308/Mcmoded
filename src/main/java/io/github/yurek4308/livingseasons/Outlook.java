package io.github.yurek4308.livingseasons;

import net.minecraft.world.level.Level;

/** Looks ahead in the forecast. Works on both sides, because the server tells its plans to the clients. */
public final class Outlook {
	private static final int DAY = 24000;

	private Outlook() {
	}

	/** Parts of a day that a forecast names. */
	public enum Part {
		MORNING("morning", 1500), NOON("noon", 6000), EVENING("evening", 11500);

		public final String id;
		private final int time;

		Part(String id, int time) {
			this.id = id;
			this.time = time;
		}

		/** Ticks from now until this time of the next day. */
		public int ticksUntilTomorrow(Level level) {
			return DAY - (int) Math.floorMod(level.getDayTime(), (long) DAY) + time;
		}
	}

	/** The weather when so many ticks have passed. */
	public static Forecast in(int ticks) {
		int end = SeasonClock.weatherTicks();
		Forecast found = new Forecast(SeasonClock.weather(), SeasonClock.severity(), end);
		for (Forecast next : SeasonClock.forecast()) {
			if (ticks < end) {
				break;
			}
			found = next;
			end += next.ticks();
		}
		return found;
	}

	/** Whether the weather is planned at all. Without the weather of this mod there is nothing to foretell. */
	public static boolean isKnown() {
		return SeasonClock.isRunning() && !SeasonClock.forecast().isEmpty();
	}
}
