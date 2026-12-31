package io.github.yurek4308.livingseasons;

import java.time.LocalDate;
import java.time.Month;
import net.minecraft.world.level.Level;

/**
 * The New Year winter. In the depth of the winter of the game, and the whole of it when New Year is near in the real world as
 * well, villagers hang lights on their fir trees and over their doors and build snowmen by the bell. When it is over the lights
 * come down by themselves; the snowmen stay until the thaw melts them.
 */
public final class Festive {
	/** The depth of the winter of the game, and from the first winter days while New Year is near outside the game too. */
	private static final float DEEP = 3.15F;
	private static final float EARLY = 2.95F;
	private static final float OVER = 3.74F;

	private Festive() {
	}

	/** Whether it is the New Year winter now. */
	public static boolean isNow(Level level) {
		if (!SeasonConfig.get().festive || !SeasonClock.isRunning() || level.dimension() != Level.OVERWORLD) {
			return false;
		}
		return isWinter(SeasonClock.year(), LocalDate.now());
	}

	/** Whether this time of the year of the game, on this day of the real one, is the New Year winter. */
	public static boolean isWinter(float year, LocalDate today) {
		if (year >= OVER) {
			return false;
		}
		return year >= DEEP || year >= EARLY && isNewYearNear(today);
	}

	/** From the middle of December to the middle of January. */
	public static boolean isNewYearNear(LocalDate today) {
		return today.getMonth() == Month.DECEMBER && today.getDayOfMonth() >= 15 || today.getMonth() == Month.JANUARY && today.getDayOfMonth() <= 15;
	}
}
