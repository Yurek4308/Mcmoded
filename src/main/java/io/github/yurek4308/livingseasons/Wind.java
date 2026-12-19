package io.github.yurek4308.livingseasons;

import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;

/** Wind strips snow from open ground and drops it in the shelter behind houses, hills and trees. */
public final class Wind {
	private static final int REACH = 24;
	private static final int HIGHEST_HOP = 12 * Snow.LAYERS_PER_BLOCK;

	private Wind() {
	}

	/** Picks up one layer here, if the wind can reach it, and puts it down in the first shelter downwind. */
	public static int drift(ServerLevel level, int x, int z) {
		if (Snow.depth(level, x, z) <= 0) {
			return 0;
		}
		Direction wind = SeasonClock.wind();
		int here = Snow.surface(level, x, z);
		for (int i = 1; i <= 4; i++) {
			int ux = x - wind.getStepX() * i;
			int uz = z - wind.getStepZ() * i;
			if (Snow.isLoaded(level, ux, uz) && Snow.surface(level, ux, uz) > here + Snow.LAYERS_PER_BLOCK) {
				return 0;
			}
		}
		for (int i = 1; i <= REACH; i++) {
			int dx = x + wind.getStepX() * i;
			int dz = z + wind.getStepZ() * i;
			if (!Snow.isLoaded(level, dx, dz) || Snow.surface(level, dx, dz) > here + HIGHEST_HOP) {
				return 0;
			}
			if (isSheltered(level, dx, dz, wind) && Snow.add(level, dx, dz, 1, Snow.DEEPEST, false) > 0) {
				Snow.remove(level, x, z, 1);
				return 2;
			}
		}
		return 0;
	}

	/** Shelter reaches two blocks out for every block of height, which shapes drifts into ramps. */
	static boolean isSheltered(ServerLevel level, int x, int z, Direction wind) {
		int here = Snow.surface(level, x, z);
		for (int i = 1; i <= 8; i++) {
			int ux = x - wind.getStepX() * i;
			int uz = z - wind.getStepZ() * i;
			if (Snow.isLoaded(level, ux, uz)
					&& Snow.surface(level, ux, uz) - here >= Snow.LAYERS_PER_BLOCK + i * Snow.LAYERS_PER_BLOCK / 2) {
				return true;
			}
		}
		return false;
	}
}
