package io.github.yurek4308.livingseasons;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;

/** Rare sights: a rainbow when the rain has passed, northern lights on a cold clear night. */
public enum SkyShow {
	NONE("none"), RAINBOW("rainbow"), AURORA("aurora");

	private static final int NIGHTFALL = 13400;
	private static final int DAWN = 22600;
	private static final int DAY_LENGTH = 24000;

	public final String id;

	SkyShow(String id) {
		this.id = id;
	}

	public Component describe() {
		return Component.translatable("livingseasons.sky." + id);
	}

	private static int time(ServerLevel level) {
		return Math.floorMod(level.getDayTime(), DAY_LENGTH);
	}

	/** Whether this can be seen at the current time of day and year. */
	boolean isPossible(ServerLevel level, SeasonData data) {
		int time = time(level);
		return switch (this) {
			case NONE -> true;
			// Through a shower with gaps in the clouds, the sun shines onto the rain.
			case RAINBOW -> (!data.weather().wet || data.cloudiness() < 0.5F) && time > 300 && time < 11700;
			case AURORA -> !data.weather().wet && data.weather() != Weather.FOG && time > NIGHTFALL - 400 && time < DAWN;
		};
	}

	static void tick(ServerLevel level, SeasonData data, Weather before) {
		if (data.sky() != NONE) {
			data.setSkyTicks(data.skyTicks() - 1);
			if (data.skyTicks() <= 0 || !data.sky().isPossible(level, data)) {
				data.setSky(NONE, 0);
			}
			return;
		}
		if (!SeasonConfig.get().skyShows) {
			return;
		}
		RandomSource random = level.getRandom();
		boolean clearedUp = before.wet && !data.weather().wet;
		boolean sunShower = data.weather().wet && data.cloudiness() < 0.5F && level.getGameTime() % 600L == 0L;
		boolean frosty = SeasonClock.cooling(data.year()) > 0.35F;
		if ((clearedUp || sunShower) && !frosty && RAINBOW.isPossible(level, data) && random.nextInt(10) < 6) {
			data.setSky(RAINBOW, 2400 + random.nextInt(2400));
		} else if (frosty && (clearedUp || time(level) == NIGHTFALL) && AURORA.isPossible(level, data) && random.nextInt(100) < 45) {
			data.setSky(AURORA, DAY_LENGTH / 2);
		}
	}
}
