package io.github.yurek4308.livingseasons;

/** Steady pseudo-random values from 0 to 1 for a position, the same on server and client. */
public final class Noise {
	private Noise() {
	}

	/** Every block has its own value. */
	public static float at(int x, int y, int z) {
		long h = x * 0x9E3779B97F4A7C15L ^ y * 0xC2B2AE3D27D4EB4FL ^ z * 0x165667B19E3779F9L;
		h = (h ^ h >>> 32) * 0xD6E8FEB86659FD93L;
		h ^= h >>> 32;
		return (h & 0xFFFF) / 65535.0F;
	}

	/** Soft hills and hollows about {@code size} blocks wide, the same at every height. */
	public static float smooth(int x, int z, int size, int seed) {
		int cx = Math.floorDiv(x, size);
		int cz = Math.floorDiv(z, size);
		float tx = ease((Math.floorMod(x, size) + 0.5F) / size);
		float tz = ease((Math.floorMod(z, size) + 0.5F) / size);
		float value = mix(tz, mix(tx, at(cx, seed, cz), at(cx + 1, seed, cz)), mix(tx, at(cx, seed, cz + 1), at(cx + 1, seed, cz + 1)));
		return stretch(value);
	}

	/** Soft clouds about {@code size} blocks wide in every direction. */
	public static float smooth(int x, int y, int z, int size) {
		int cy = Math.floorDiv(y, size);
		float ty = ease((Math.floorMod(y, size) + 0.5F) / size);
		int cx = Math.floorDiv(x, size);
		int cz = Math.floorDiv(z, size);
		float tx = ease((Math.floorMod(x, size) + 0.5F) / size);
		float tz = ease((Math.floorMod(z, size) + 0.5F) / size);
		float[] levels = new float[2];
		for (int i = 0; i < 2; i++) {
			levels[i] = mix(tz, mix(tx, at(cx, cy + i, cz), at(cx + 1, cy + i, cz)),
					mix(tx, at(cx, cy + i, cz + 1), at(cx + 1, cy + i, cz + 1)));
		}
		return stretch(mix(ty, levels[0], levels[1]));
	}

	/** Averages crowd around the middle. This spreads them out again. */
	private static float stretch(float value) {
		return Math.clamp((value - 0.5F) * 1.45F + 0.5F, 0.0F, 1.0F);
	}

	private static float ease(float t) {
		return t * t * (3.0F - 2.0F * t);
	}

	private static float mix(float t, float a, float b) {
		return a + t * (b - a);
	}
}
