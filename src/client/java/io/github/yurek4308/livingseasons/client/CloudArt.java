package io.github.yurek4308.livingseasons.client;

/** Paints the sheet of clouds for any cover between a clear sky and a closed one. It repeats at the edges. */
final class CloudArt {
	static final int SIZE = 256;

	/** For every spot, how closed the sky has to be for a cloud to stand there. */
	private final float[] needs = new float[SIZE * SIZE];
	/** Some parts of a cloud are thicker than others. */
	private final float[] thickness = new float[SIZE * SIZE];

	CloudArt() {
		float[] height = new float[SIZE * SIZE];
		for (int y = 0; y < SIZE; y++) {
			for (int x = 0; x < SIZE; x++) {
				thickness[y * SIZE + x] = 0.65F * noise(x, y, 23, 4) + 0.35F * noise(x, y, 64, 5);
				height[y * SIZE + x] = 0.55F * noise(x, y, 11, 1) + 0.28F * noise(x, y, 27, 2) + 0.17F * noise(x, y, 64, 3);
			}
		}
		// Sorting turns heights into shares: a cover of one half then really fills half of the sky.
		float[] sorted = height.clone();
		java.util.Arrays.sort(sorted);
		for (int i = 0; i < height.length; i++) {
			int rank = java.util.Arrays.binarySearch(sorted, height[i]);
			needs[i] = 1.0F - Math.abs(rank) / (float) (height.length - 1);
		}
	}

	int[] paint(float cover) {
		int[] pixels = new int[SIZE * SIZE];
		for (int i = 0; i < pixels.length; i++) {
			float depth = cover - needs[i];
			if (depth <= 0.0F) {
				pixels[i] = 0x00FFFFFF;
				continue;
			}
			// Little light comes through the middle of a big cloud.
			float shade = 1.0F - Math.min(0.5F, depth * 0.75F) * (0.25F + 0.95F * thickness[i]);
			int tone = Math.round(255.0F * shade);
			pixels[i] = 0xFF000000 | tone << 16 | tone << 8 | tone;
		}
		return pixels;
	}

	private static float noise(int x, int y, int cells, int seed) {
		float fx = x / (float) SIZE * cells;
		float fy = y / (float) SIZE * cells;
		int cx = (int) fx;
		int cy = (int) fy;
		float tx = fx - cx;
		float ty = fy - cy;
		tx = tx * tx * (3.0F - 2.0F * tx);
		ty = ty * ty * (3.0F - 2.0F * ty);
		float above = hash(cx, cy, cells, seed) * (1.0F - tx) + hash(cx + 1, cy, cells, seed) * tx;
		float below = hash(cx, cy + 1, cells, seed) * (1.0F - tx) + hash(cx + 1, cy + 1, cells, seed) * tx;
		return above * (1.0F - ty) + below * ty;
	}

	private static float hash(int x, int y, int cells, int seed) {
		int h = (x % cells) * 374761393 + (y % cells) * 668265263 + seed * 973813;
		h = (h ^ h >>> 13) * 1274126177;
		return ((h ^ h >>> 16) & 0xFFFF) / 65535.0F;
	}
}
