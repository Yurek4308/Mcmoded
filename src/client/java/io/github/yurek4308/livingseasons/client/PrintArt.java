package io.github.yurek4308.livingseasons.client;

/**
 * Paints footprints: one column for every kind of foot and one row for every kind of ground. Each print is a small
 * hollow with soft walls and a raised rim, lit from the upper left. Needs nothing from the game.
 */
final class PrintArt {
	/** Feet that leave different prints. The front points up. */
	enum Foot {
		/** A sole with a heel and a tread. */
		BOOT,
		/** Felt boots and socks: one smooth shape. */
		SMOOTH,
		/** A foot with five toes. */
		BARE,
		/** Skeletons. */
		BONE,
		/** Two halves: cows, sheep, pigs, goats. */
		CLOVEN,
		/** Horses. */
		HORSESHOE,
		/** Four toes and a pad. */
		PAW,
		/** Broad, with claws. */
		BEAR,
		/** The two long hind feet of a rabbit, side by side in front of the small ones. */
		RABBIT,
		BIRD,
		/** Spiders and other small legs. */
		DOT,
		ROUND,
		/** Golems and creepers. */
		SQUARE,
		RUNNER,
		/** What a leg drags through deep snow on its way to the next step. */
		DRAG
	}

	enum Ground {
		SNOW, DEEP_SNOW, MUD, SAND,
		/** Mud from a sole on a clean floor. */
		DIRT,
		/** Water from a sole on a dry floor. */
		WET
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
		for (Foot foot : Foot.values()) {
			for (Ground ground : Ground.values()) {
				for (int py = 0; py < tile; py++) {
					for (int px = 0; px < tile; px++) {
						float x = (px + 0.5F) / tile * 2.2F - 1.1F;
						float y = (py + 0.5F) / tile * 2.2F - 1.1F;
						pixels[(ground.ordinal() * tile + py) * width + foot.ordinal() * tile + px] = color(foot, ground, x, y, grain(px, py), grain(px / 3 + 40, py / 3 + 70));
					}
				}
			}
		}
		return pixels;
	}

	private static int color(Foot foot, Ground ground, float x, float y, float grain, float patch) {
		float inside = inside(foot, x, y);
		if (ground == Ground.DIRT || ground == Ground.WET) {
			float amount = smooth(inside * 9.0F + 0.5F) * (depth(foot, x, y) < 0.78F ? 0.45F : 1.0F);
			if (ground == Ground.WET) {
				return WindowArt.argb(amount * (0.26F + 0.16F * patch), 0.04F, 0.06F, 0.09F);
			}
			// Dirt comes off in crumbs, not evenly.
			float crumbs = grain * 0.6F + patch * 0.7F > 0.42F ? 1.0F : 0.25F;
			return WindowArt.argb(amount * crumbs * 0.82F, 0.25F + 0.07F * grain, 0.165F + 0.05F * grain, 0.1F + 0.03F * grain);
		}
		float step = 0.09F;
		float deep = depth(foot, x, y);
		// Above zero on the walls that turn away from the light.
		float shade = depth(foot, x + step, y + step) - depth(foot, x - step, y - step);
		float ridge = (float) Math.exp(-Math.pow((inside + 0.11F) / 0.075F, 2.0)) * (foot == Foot.DRAG ? 0.4F : 1.0F);
		float ridgeLight = ridge * (0.55F + 0.8F * Math.max(0.0F, (float) Math.exp(-Math.pow((inside(foot, x + 0.1F, y + 0.1F)) / 0.12F, 2.0)) - 0.3F));
		float rough = (grain - 0.5F) * 0.1F;
		return switch (ground) {
			case SNOW, DEEP_SNOW -> {
				float strong = ground == Ground.DEEP_SNOW ? 1.5F : 1.0F;
				float dark = deep * 0.26F * strong + Math.max(0.0F, shade) * 0.55F * strong + rough * deep;
				float light = Math.max(0.0F, -shade) * 0.6F + ridgeLight * 0.75F;
				yield dark > light ? WindowArt.argb(Math.min(0.9F, dark * 1.25F), 0.41F, 0.5F, 0.67F)
						: WindowArt.argb(Math.min(0.95F, light * 1.3F), 1.0F, 1.0F, 1.0F);
			}
			case MUD -> {
				float tone = 1.0F - Math.max(0.0F, shade) * 0.6F + Math.max(0.0F, -shade) * 1.1F + rough;
				if (deep > 0.12F) {
					// Water gathers at the bottom and catches the sky.
					float glint = deep > 0.93F && patch > 0.8F && grain > 0.25F ? 0.17F : 0.0F;
					yield WindowArt.argb(0.5F + 0.45F * deep, 0.2F * tone + glint, 0.135F * tone + glint, 0.085F * tone + glint * 1.15F);
				}
				yield WindowArt.argb(Math.min(0.85F, ridge * 0.9F), 0.4F + 0.16F * ridgeLight, 0.285F + 0.13F * ridgeLight, 0.19F + 0.1F * ridgeLight);
			}
			default -> {
				float dark = deep * 0.16F + Math.max(0.0F, shade) * 0.38F + rough * deep;
				float light = Math.max(0.0F, -shade) * 0.45F + ridgeLight * 0.4F;
				yield dark > light ? WindowArt.argb(Math.min(0.7F, dark * 1.2F), 0.3F, 0.2F, 0.09F)
						: WindowArt.argb(Math.min(0.7F, light * 1.1F), 1.0F, 0.95F, 0.78F);
			}
		};
	}

	/** 0 on the surface, 1 on the floor of the print. */
	private static float depth(Foot foot, float x, float y) {
		float inside = inside(foot, x, y);
		float wall = switch (foot) {
			case BIRD, BONE, BEAR, BARE, RABBIT, CLOVEN, HORSESHOE -> 0.12F;
			default -> 0.19F;
		};
		float depth = smooth(inside / wall + 0.12F);
		if (foot == Foot.BOOT && depth > 0.0F && y < 0.28F) {
			// The bars of the tread press less deep.
			depth *= Math.floorMod((int) Math.floor((y + 3.0F) * 5.6F + Math.abs(x) * 1.4F), 2) == 0 ? 0.74F : 1.0F;
		}
		return depth;
	}

	private static float smooth(float t) {
		float c = Math.clamp(t, 0.0F, 1.0F);
		return c * c * (3.0F - 2.0F * c);
	}

	/** Roughly how far inside the shape a point lies. Below zero outside. */
	static float inside(Foot foot, float x, float y) {
		return switch (foot) {
			case BOOT -> max(ellipse(x, y, 0.02F, -0.4F, 0.42F, 0.54F), ellipse(x, y, 0.0F, 0.02F, 0.3F, 0.34F), box(x, y, -0.02F, 0.66F, 0.31F, 0.27F));
			case SMOOTH -> max(ellipse(x, y, 0.02F, -0.36F, 0.44F, 0.56F), ellipse(x, y, -0.02F, 0.5F, 0.36F, 0.46F), ellipse(x, y, 0.0F, 0.1F, 0.36F, 0.5F));
			case BARE -> max(max(ellipse(x, y, 0.02F, -0.28F, 0.38F, 0.34F), ellipse(x, y, 0.06F, 0.16F, 0.26F, 0.42F), ellipse(x, y, 0.0F, 0.64F, 0.29F, 0.32F)),
					max(ellipse(x, y, -0.3F, -0.76F, 0.15F, 0.18F), ellipse(x, y, -0.07F, -0.8F, 0.1F, 0.13F), ellipse(x, y, 0.13F, -0.75F, 0.09F, 0.12F)),
					max(ellipse(x, y, 0.3F, -0.66F, 0.085F, 0.11F), ellipse(x, y, 0.44F, -0.53F, 0.08F, 0.1F), -1.0F));
			case BONE -> max(max(line(x, y, -0.24F, -0.8F, -0.1F, 0.1F, 0.09F), line(x, y, 0.0F, -0.88F, 0.0F, 0.1F, 0.09F), line(x, y, 0.24F, -0.78F, 0.1F, 0.1F, 0.09F)),
					ellipse(x, y, 0.0F, 0.2F, 0.2F, 0.24F), ellipse(x, y, 0.0F, 0.68F, 0.18F, 0.22F));
			case CLOVEN -> {
				// Two drops that lean towards each other at the tip.
				float ax = Math.abs(x);
				yield Math.min(max(ellipse(ax, y, 0.34F, 0.3F, 0.27F, 0.5F), ellipse(ax, y, 0.27F, -0.2F, 0.2F, 0.62F), -1.0F), ax - 0.05F);
			}
			case HORSESHOE -> {
				float outer = max(ellipse(x, y, 0.0F, -0.08F, 0.68F, 0.78F), -1.0F, -1.0F);
				float hollow = max(ellipse(x, y, 0.0F, 0.14F, 0.36F, 0.56F), box(x, y, 0.0F, 0.7F, 0.24F, 0.5F), -1.0F);
				float frog = line(x, y, 0.0F, 0.05F, 0.0F, 0.5F, 0.1F + 0.1F * Math.max(0.0F, y)) * 0.5F;
				yield max(Math.min(outer, -hollow), frog, -1.0F);
			}
			case PAW -> max(max(ellipse(x, y, 0.0F, 0.36F, 0.46F, 0.38F), ellipse(x, y, -0.6F, -0.14F, 0.19F, 0.26F), ellipse(x, y, 0.6F, -0.14F, 0.19F, 0.26F)),
					ellipse(x, y, -0.23F, -0.56F, 0.19F, 0.28F), ellipse(x, y, 0.23F, -0.56F, 0.19F, 0.28F));
			case BEAR -> {
				float best = max(ellipse(x, y, 0.0F, 0.34F, 0.7F, 0.46F), box(x, y, 0.0F, 0.55F, 0.45F, 0.3F), -1.0F);
				for (int i = -2; i <= 2; i++) {
					float cy = -0.3F + i * i * 0.065F;
					best = max(best, ellipse(x, y, i * 0.32F, cy, 0.16F, 0.2F), line(x, y, i * 0.33F, cy - 0.34F, i * 0.36F, cy - 0.5F, 0.055F));
				}
				yield best;
			}
			case RABBIT -> max(max(ellipse(x, y, -0.4F, -0.42F, 0.2F, 0.5F), ellipse(x, y, 0.4F, -0.42F, 0.2F, 0.5F), -1.0F),
					ellipse(x, y, 0.1F, 0.4F, 0.15F, 0.19F), ellipse(x, y, -0.06F, 0.82F, 0.15F, 0.19F));
			case BIRD -> max(max(line(x, y, 0.0F, 0.3F, 0.0F, -0.85F, 0.1F), line(x, y, 0.0F, 0.3F, -0.62F, -0.5F, 0.1F), line(x, y, 0.0F, 0.3F, 0.62F, -0.5F, 0.1F)),
					line(x, y, 0.0F, 0.3F, 0.0F, 0.82F, 0.08F), ellipse(x, y, 0.0F, 0.3F, 0.16F, 0.16F));
			case DOT -> ellipse(x, y, 0.0F, 0.0F, 0.55F, 0.55F);
			case ROUND -> ellipse(x, y, 0.0F, 0.0F, 0.86F, 0.86F);
			case SQUARE -> box(x, y, 0.0F, 0.0F, 0.72F, 0.82F);
			case RUNNER -> 0.28F - Math.abs(x);
			case DRAG -> ellipse(x, y, 0.0F, 0.0F, 0.3F, 0.98F) * 0.7F;
		};
	}

	private static float max(float a, float b, float c) {
		return Math.max(a, Math.max(b, c));
	}

	private static float ellipse(float x, float y, float cx, float cy, float rx, float ry) {
		float dx = (x - cx) / rx;
		float dy = (y - cy) / ry;
		return (1.0F - (float) Math.sqrt(dx * dx + dy * dy)) * Math.min(rx, ry);
	}

	/** A box with round corners. */
	private static float box(float x, float y, float cx, float cy, float rx, float ry) {
		float round = 0.14F;
		float dx = Math.abs(x - cx) - rx + round;
		float dy = Math.abs(y - cy) - ry + round;
		return round - (float) Math.hypot(Math.max(dx, 0.0F), Math.max(dy, 0.0F)) - Math.min(Math.max(dx, dy), 0.0F);
	}

	private static float line(float x, float y, float x0, float y0, float x1, float y1, float half) {
		float dx = x1 - x0;
		float dy = y1 - y0;
		float t = Math.clamp(((x - x0) * dx + (y - y0) * dy) / (dx * dx + dy * dy), 0.0F, 1.0F);
		return half - (float) Math.hypot(x - x0 - t * dx, y - y0 - t * dy);
	}

	private static float grain(int x, int y) {
		int h = x * 374761393 + y * 668265263;
		h = (h ^ h >>> 13) * 1274126177;
		return ((h ^ h >>> 16) & 0xFFFF) / 65535.0F;
	}
}
