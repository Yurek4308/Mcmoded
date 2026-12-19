package io.github.yurek4308.livingseasons;

/** A steady pseudo-random value from 0 to 1 for a position, the same on server and client. */
public final class Noise {
	private Noise() {
	}

	public static float at(int x, int y, int z) {
		long h = x * 0x9E3779B97F4A7C15L ^ y * 0xC2B2AE3D27D4EB4FL ^ z * 0x165667B19E3779F9L;
		h = (h ^ h >>> 32) * 0xD6E8FEB86659FD93L;
		h ^= h >>> 32;
		return (h & 0xFFFF) / 65535.0F;
	}
}
