package io.github.yurek4308.livingseasons.client;

/** Paints footprints: one column for every kind of foot and one row for every kind of ground. Needs nothing from the game. */
final class PrintArt {
	/** Feet that leave different prints. The front points up. */
	enum Foot {
		BOOT, HOOF, PAW, BIRD, DOT, ROUND, RUNNER
	}

	enum Ground {
		SNOW, MUD, SAND
	}

	final int tile;
	final int width;
	final int height;

	PrintArt(int tile) {
		this.tile = tile;
		width = tile * Foot.values().length;
		height = tile * Ground.values().length;
	}

	int[] paint() {
		int[] pixels = new int[width * height];
		// The light comes from the upper left: that edge lies in the shade and the far rim shines.
		float step = Math.max(0.16F, 2.2F / tile);
		for (Foot foot : Foot.values()) {
			for (Ground ground : Ground.values()) {
				for (int py = 0; py < tile; py++) {
					for (int px = 0; px < tile; px++) {
						float x = (px + 0.5F) / tile * 2.2F - 1.1F;
						float y = (py + 0.5F) / tile * 2.2F - 1.1F;
						boolean inside = isInside(foot, x, y);
						boolean beforeLight = isInside(foot, x - step, y - step);
						int color = 0;
						if (inside) {
							color = floor(ground, !beforeLight, foot == Foot.BOOT && tile >= 24 && hasTread(y), grain(px, py));
						} else if (beforeLight || isInside(foot, x + step * 0.5F, y + step * 0.5F) && grain(px, py) > 0.45F) {
							color = rim(ground, beforeLight, grain(px, py));
						}
						pixels[(ground.ordinal() * tile + py) * width + foot.ordinal() * tile + px] = color;
					}
				}
			}
		}
		return pixels;
	}

	private static int floor(Ground ground, boolean shaded, boolean tread, float grain) {
		float tone = (shaded ? 0.78F : 1.0F) * (tread ? 1.12F : 1.0F) * (0.96F + 0.08F * grain);
		return switch (ground) {
			case SNOW -> WindowArt.argb(shaded ? 0.85F : 0.7F, 0.66F * tone, 0.74F * tone, 0.86F * tone);
			case MUD -> WindowArt.argb(0.92F, 0.17F * tone + (grain > 0.93F ? 0.25F : 0.0F), 0.115F * tone + (grain > 0.93F ? 0.25F : 0.0F),
					0.075F * tone + (grain > 0.93F ? 0.27F : 0.0F));
			case SAND -> WindowArt.argb(shaded ? 0.42F : 0.24F, 0.28F, 0.19F, 0.08F);
		};
	}

	private static int rim(Ground ground, boolean lit, float grain) {
		return switch (ground) {
			case SNOW -> WindowArt.argb(lit ? 0.95F : 0.4F, 1.0F, 1.0F, 1.0F);
			case MUD -> WindowArt.argb(lit ? 0.85F : 0.5F, 0.44F + 0.06F * grain, 0.32F + 0.05F * grain, 0.22F);
			case SAND -> WindowArt.argb(lit ? 0.5F : 0.2F, 1.0F, 0.95F, 0.78F);
		};
	}

	private static boolean hasTread(float y) {
		return Math.floorMod((int) Math.floor((y + 2.0F) * 6.5F), 2) == 0;
	}

	private static boolean isInside(Foot foot, float x, float y) {
		return switch (foot) {
			case BOOT -> ellipse(x, y, 0.02F, -0.42F, 0.40F, 0.52F) || ellipse(x, y, -0.02F, 0.62F, 0.31F, 0.32F)
					|| Math.abs(x) < 0.24F && y > -0.3F && y < 0.6F;
			case HOOF -> Math.abs(x) > 0.07F && ellipse(x, y, 0.0F, 0.0F, 0.62F, 0.82F) && !(y > 0.35F && Math.abs(x) < 0.3F);
			case PAW -> ellipse(x, y, 0.0F, 0.34F, 0.48F, 0.40F) || ellipse(x, y, -0.58F, -0.18F, 0.18F, 0.24F) || ellipse(x, y, 0.58F, -0.18F, 0.18F, 0.24F)
					|| ellipse(x, y, -0.22F, -0.56F, 0.18F, 0.25F) || ellipse(x, y, 0.22F, -0.56F, 0.18F, 0.25F);
			case BIRD -> line(x, y, 0.0F, 0.4F, 0.0F, -0.85F) || line(x, y, 0.0F, 0.35F, -0.65F, -0.45F) || line(x, y, 0.0F, 0.35F, 0.65F, -0.45F)
					|| line(x, y, 0.0F, 0.35F, 0.0F, 0.85F);
			case DOT -> ellipse(x, y, 0.0F, 0.0F, 0.55F, 0.55F);
			case ROUND -> ellipse(x, y, 0.0F, 0.0F, 0.86F, 0.86F);
			case RUNNER -> Math.abs(x) < 0.28F;
		};
	}

	private static boolean ellipse(float x, float y, float cx, float cy, float rx, float ry) {
		float dx = (x - cx) / rx;
		float dy = (y - cy) / ry;
		return dx * dx + dy * dy <= 1.0F;
	}

	private static boolean line(float x, float y, float x0, float y0, float x1, float y1) {
		float dx = x1 - x0;
		float dy = y1 - y0;
		float t = Math.clamp(((x - x0) * dx + (y - y0) * dy) / (dx * dx + dy * dy), 0.0F, 1.0F);
		return Math.hypot(x - x0 - t * dx, y - y0 - t * dy) < 0.13F;
	}

	private static float grain(int x, int y) {
		int h = x * 374761393 + y * 668265263;
		h = (h ^ h >>> 13) * 1274126177;
		return ((h ^ h >>> 16) & 0xFFFF) / 65535.0F;
	}
}
