package io.github.yurek4308.livingseasons.client;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Paints what collects on window panes. Every picture covers two by two blocks, repeats without a seam and can be
 * made in any resolution, so that it fits the resource pack. Colours are alpha, red, green, blue.
 *
 * <p>Nothing in here needs the game, so the pictures can also be looked at without it.
 */
final class WindowArt {
	/** Blocks along one side of a picture. */
	static final int SPAN = 2;

	final int size;
	private final float pixelsPerBlock;

	WindowArt(int pixelsPerBlock) {
		this.size = pixelsPerBlock * SPAN;
		this.pixelsPerBlock = pixelsPerBlock;
	}

	// Frost ------------------------------------------------------------------------------------

	/** Ice ferns: stems with side branches that cross the glass, on a thin white haze. */
	int[] frost() {
		float[] light = new float[size * size];
		Random random = new Random(7);
		for (int i = 0; i < 26; i++) {
			fern(light, random, random.nextFloat() * SPAN, random.nextFloat() * SPAN, random.nextFloat() * 6.283F,
					0.35F + random.nextFloat() * 0.5F, 0);
		}
		int[] pixels = new int[size * size];
		for (int y = 0; y < size; y++) {
			for (int x = 0; x < size; x++) {
				float haze = 0.3F + 0.25F * noise(x, y, 5, 3) + 0.15F * noise(x, y, 17, 4);
				float crystal = Math.min(1.0F, light[y * size + x]);
				float alpha = Math.min(1.0F, haze + 0.65F * crystal);
				pixels[y * size + x] = argb(alpha, 0.80F + 0.2F * crystal, 0.89F + 0.11F * crystal, 1.0F);
			}
		}
		return pixels;
	}

	private void fern(float[] light, Random random, float x, float y, float direction, float length, int generation) {
		int steps = Math.max(2, Math.round(length * pixelsPerBlock));
		float bend = (random.nextFloat() - 0.5F) * 1.2F / steps;
		int gap = Math.max(2, Math.round(pixelsPerBlock * (generation == 0 ? 0.07F : 0.05F)));
		for (int i = 0; i < steps; i++) {
			float left = 1.0F - i / (float) steps;
			add(light, Math.round(x * pixelsPerBlock), Math.round(y * pixelsPerBlock), (generation == 0 ? 1.0F : 0.7F) * (0.35F + 0.65F * left));
			if (generation < 2 && i % gap == gap - 1) {
				float branch = length * left * (generation == 0 ? 0.42F : 0.35F);
				if (branch * pixelsPerBlock >= 1.5F) {
					// Ice crystals branch at sixty degrees.
					fern(light, random, x, y, direction + 1.047F, branch, generation + 1);
					fern(light, random, x, y, direction - 1.047F, branch, generation + 1);
				}
			}
			direction += bend;
			x += Math.cos(direction) / pixelsPerBlock;
			y += Math.sin(direction) / pixelsPerBlock;
		}
	}

	private void add(float[] light, int x, int y, float value) {
		int i = Math.floorMod(y, size) * size + Math.floorMod(x, size);
		light[i] = Math.max(light[i], value);
	}

	// Dust ---------------------------------------------------------------------------------------

	/** Blotches, specks and the tracks of old rain drops. White, so that it can take the colour of the land. */
	int[] dust() {
		float[] tracks = new float[size * size];
		Random random = new Random(19);
		for (int i = 0; i < 16; i++) {
			float x = random.nextFloat() * size;
			int from = random.nextInt(size);
			int length = size / 5 + random.nextInt(size / 2);
			for (int s = 0; s < length; s++) {
				x += (random.nextFloat() - 0.5F) * 0.5F;
				float fade = Math.min(1.0F, Math.min(s, length - s) / (size * 0.06F));
				tracks[Math.floorMod(from + s, size) * size + Math.floorMod(Math.round(x), size)] = 0.75F * fade;
			}
		}
		int[] pixels = new int[size * size];
		for (int y = 0; y < size; y++) {
			for (int x = 0; x < size; x++) {
				float film = 0.35F + 0.4F * noise(x, y, 4, 11) + 0.25F * noise(x, y, 11, 12);
				float speck = random.nextFloat() < 0.05F ? 0.35F * random.nextFloat() : 0.0F;
				float alpha = film * (1.0F - tracks[y * size + x]) * 0.75F + speck;
				float tone = 0.86F + 0.14F * noise(x, y, 23, 13);
				pixels[y * size + x] = argb(alpha, tone, tone, tone);
			}
		}
		return pixels;
	}

	// Snow ---------------------------------------------------------------------------------------

	/** Snow on a sill: solid below, with a soft uneven edge in the upper third of the first block. */
	int[] sill() {
		int[] pixels = new int[size * size];
		for (int x = 0; x < size; x++) {
			float edge = pixelsPerBlock * (0.04F + 0.16F * noise(x, 0, 3, 31) + 0.06F * noise(x, 0, 9, 32));
			for (int y = 0; y < size; y++) {
				float depth = y + 0.5F - edge;
				float shade = depth < pixelsPerBlock * 0.08F ? 1.0F : 0.93F + 0.05F * noise(x, y, 13, 33);
				pixels[y * size + x] = argb(depth < 0.0F ? 0.0F : 0.97F, shade * 0.97F, shade * 0.985F, shade);
			}
		}
		return pixels;
	}

	/** Flakes and clumps that the wind has pressed against the glass. */
	int[] flakes() {
		int[] pixels = new int[size * size];
		Random random = new Random(43);
		for (int i = 0; i < 190; i++) {
			float radius = pixelsPerBlock * (random.nextInt(6) == 0 ? 0.05F + 0.05F * random.nextFloat() : 0.015F + 0.025F * random.nextFloat());
			blob(pixels, random.nextFloat() * size, random.nextFloat() * size, Math.max(0.55F, radius), 0.95F);
		}
		return pixels;
	}

	private void blob(int[] pixels, float cx, float cy, float radius, float alpha) {
		int reach = (int) Math.ceil(radius);
		for (int dy = -reach; dy <= reach; dy++) {
			for (int dx = -reach; dx <= reach; dx++) {
				float distance = (float) Math.sqrt(dx * dx + dy * dy);
				if (distance <= radius) {
					float shade = dy > 0 && distance > radius * 0.6F ? 0.9F : 1.0F;
					set(pixels, Math.round(cx) + dx, Math.round(cy) + dy, argb(alpha, shade * 0.97F, shade * 0.985F, shade));
				}
			}
		}
	}

	// Leaves -------------------------------------------------------------------------------------

	/** Four wet leaves in the four quarters of the picture. White, so that each tree can give its own colour. */
	int[] leaves() {
		int[] pixels = new int[size * size];
		int half = size / 2;
		for (int shape = 0; shape < 4; shape++) {
			for (int y = 0; y < half; y++) {
				for (int x = 0; x < half; x++) {
					float u = (x + 0.5F) / half * 2.0F - 1.0F;
					float v = (y + 0.5F) / half * 2.0F - 1.0F;
					float along = (1.0F - v) / 2.0F;
					// From the stalk at the bottom to the tip at the top.
					float wide = 0.78F * (float) Math.pow(Math.sin(Math.PI * Math.clamp(along * 1.05F - 0.12F, 0.0F, 1.0F)), 0.75);
					float lobes = shape == 0 ? 0.0F : shape == 1 ? 0.22F * (float) Math.sin(along * 22.0F) : shape == 2 ? 0.34F * (float) Math.abs(Math.sin(along * 9.5F)) - 0.2F
							: 0.10F * (float) Math.sin(along * 40.0F);
					boolean leaf = Math.abs(u) < wide * (0.85F + lobes);
					boolean stalk = Math.abs(u - (along - 0.1F) * 0.15F) < 0.07F && along < 0.16F;
					if (!leaf && !stalk) {
						continue;
					}
					float vein = Math.abs(u) < 0.05F || Math.abs((Math.abs(u) * 0.9F + along) * 5.0F % 1.0F) < 0.12F ? 0.78F : 1.0F;
					float edge = leaf && Math.abs(u) > wide * (0.85F + lobes) - 0.12F ? 0.82F : 1.0F;
					float tone = stalk && !leaf ? 0.6F : vein * edge * (0.94F + 0.06F * noise(x, y, 20, 51));
					set(pixels, shape % 2 * half + x, shape / 2 * half + y, argb(1.0F, tone, tone, tone));
				}
			}
		}
		return pixels;
	}

	// Rain ---------------------------------------------------------------------------------------

	/** Rain on the glass: beads that sit and grow, and drops that run down, swallow beads and leave a trail. */
	final class Rain {
		private static final int MOST_BEADS = 420;
		private static final int MOST_RUNNERS = 22;

		private static final class Drop {
			float x;
			float y;
			float radius;
			float speed;
			int rest;
			float trail;
			/** Way to the next bead that stays behind. */
			float gap = 0.1F;
		}

		private final Random random = new Random();
		private final List<Drop> beads = new ArrayList<>();
		private final List<Drop> runners = new ArrayList<>();
		/** The wet film behind a running drop. */
		private final float[] film = new float[size * size];
		final int[] pixels = new int[size * size];

		/** @param intensity how hard it rains on the glass, 0 for dry weather */
		void tick(float intensity) {
			// Coarse pictures have no room for many tiny beads.
			int wanted = Math.round(MOST_BEADS * Math.min(1.0F, 0.35F + intensity) * Math.min(1.0F, pixelsPerBlock / 72.0F));
			for (int i = 0; i < 1 + Math.round(intensity * 9.0F) && intensity > 0.0F && beads.size() < wanted; i++) {
				beads.add(drop(0.010F + 0.016F * random.nextFloat() * random.nextFloat() + 0.004F));
			}
			if (runners.size() < MOST_RUNNERS * intensity && random.nextFloat() < 0.1F + 0.4F * intensity) {
				runners.add(drop(0.026F + 0.016F * random.nextFloat()));
			}
			for (int i = beads.size() - 1; i >= 0; i--) {
				Drop bead = beads.get(i);
				bead.radius += intensity > 0.0F ? 0.00008F * intensity : -0.00002F;
				if (bead.radius > 0.030F && runners.size() < MOST_RUNNERS) {
					// Too heavy to hold on.
					beads.remove(i);
					runners.add(bead);
				} else if (bead.radius < 0.006F || intensity <= 0.0F && random.nextInt(900) == 0) {
					beads.remove(i);
				}
			}
			for (int i = film.length - 1; i >= 0; i--) {
				film[i] *= 0.955F;
			}
			for (int i = runners.size() - 1; i >= 0; i--) {
				if (!run(runners.get(i), intensity)) {
					runners.remove(i);
				}
			}
			paint();
		}

		private Drop drop(float radius) {
			Drop drop = new Drop();
			drop.x = random.nextFloat() * SPAN;
			drop.y = random.nextFloat() * SPAN;
			drop.radius = radius;
			return drop;
		}

		private boolean run(Drop drop, float intensity) {
			if (drop.rest > 0) {
				drop.rest--;
				return true;
			}
			// Drops stick, let go and stick again, and heavy ones are faster.
			drop.speed += (drop.radius * 1.5F - 0.012F - drop.speed) * 0.2F;
			if (drop.speed < 0.004F || random.nextInt(26) == 0) {
				drop.rest = 3 + random.nextInt(22);
				drop.speed *= 0.3F;
			}
			int steps = Math.max(1, (int) Math.ceil(drop.speed * pixelsPerBlock));
			for (int s = 0; s < steps; s++) {
				drop.y = (drop.y + drop.speed / steps) % SPAN;
				drop.x = wrap(drop.x + (random.nextFloat() - 0.5F) * drop.speed * 0.35F);
				wet(drop);
			}
			for (int i = beads.size() - 1; i >= 0; i--) {
				Drop bead = beads.get(i);
				float dx = near(bead.x - drop.x);
				float dy = near(bead.y - drop.y);
				float touch = bead.radius + drop.radius * 1.05F;
				if (dx * dx + dy * dy < touch * touch) {
					drop.radius = Math.min(0.055F, (float) Math.sqrt(drop.radius * drop.radius + 0.35F * bead.radius * bead.radius));
					beads.remove(i);
				}
			}
			drop.trail += drop.speed;
			if (drop.trail > drop.gap) {
				// Small beads stay behind, and the drop gets lighter.
				drop.trail = 0.0F;
				drop.gap = 0.05F + 0.28F * random.nextFloat() * random.nextFloat();
				Drop bead = new Drop();
				bead.x = wrap(drop.x + (random.nextFloat() - 0.5F) * drop.radius * 0.6F);
				bead.y = wrap(drop.y - drop.radius * 2.2F);
				bead.radius = 0.006F + 0.011F * random.nextFloat() * random.nextFloat();
				beads.add(bead);
				drop.radius -= 0.0011F;
			}
			return drop.radius > 0.012F && (intensity > 0.0F || random.nextInt(260) != 0);
		}

		private void wet(Drop drop) {
			float half = drop.radius * pixelsPerBlock * 0.7F;
			int x = Math.round(drop.x * pixelsPerBlock - half);
			int y = Math.round(drop.y * pixelsPerBlock);
			for (int i = 0; i <= Math.round(half * 2.0F); i++) {
				film[Math.floorMod(y, size) * size + Math.floorMod(x + i, size)] = 1.0F;
			}
		}

		private void paint() {
			for (int i = 0; i < pixels.length; i++) {
				float wet = film[i];
				pixels[i] = wet < 0.05F ? 0 : argb(0.20F * wet, 0.78F, 0.87F, 0.97F);
			}
			for (Drop bead : beads) {
				lens(bead, 1.0F);
			}
			for (Drop runner : runners) {
				lens(runner, 1.0F + Math.min(0.8F, runner.speed * 10.0F));
			}
		}

		/** A drop is a little lens: dark towards the sky, bright below, with a glint. */
		private void lens(Drop drop, float stretch) {
			float radius = Math.max(0.5F, drop.radius * pixelsPerBlock);
			float cx = drop.x * pixelsPerBlock;
			float cy = drop.y * pixelsPerBlock;
			if (radius < 0.85F) {
				// Smaller than a dot of the picture: just a glint.
				set(pixels, (int) Math.floor(cx), (int) Math.floor(cy), argb(0.3F + 0.35F * radius, 0.88F, 0.94F, 1.0F));
				return;
			}
			int reach = (int) Math.ceil(radius);
			int high = (int) Math.ceil(radius * stretch);
			for (int py = (int) Math.floor(cy) - high; py <= Math.ceil(cy) + reach; py++) {
				for (int px = (int) Math.floor(cx) - reach; px <= Math.ceil(cx) + reach; px++) {
					float dx = (px + 0.5F - cx) / radius;
					float dy = (py + 0.5F - cy) / radius;
					if (dy < 0.0F) {
						dy /= stretch;
					}
					// The tail of a running drop is thinner than its head.
					float wide = dy < 0.0F ? dx * (1.0F + 0.5F * -dy * (stretch - 1.0F)) : dx;
					float distance = (float) Math.sqrt(wide * wide + dy * dy);
					float cover = Math.min(1.0F, (1.0F - distance) * radius + 0.5F);
					if (cover <= 0.0F) {
						continue;
					}
					float bright = 0.52F + 0.36F * dy + 0.10F * (1.0F - distance);
					float alpha = (0.42F + 0.28F * distance) * cover;
					if (dx * dx + (dy + 0.45F) * (dy + 0.45F) < 0.06F + 0.12F / radius) {
						bright = 1.0F;
						alpha = Math.max(alpha, 0.8F * cover);
					}
					set(pixels, px, py, argb(alpha, bright * 0.93F, bright * 0.97F, Math.min(1.0F, bright * 1.04F)));
				}
			}
		}

		private static float wrap(float value) {
			return value < 0.0F ? value + SPAN : value >= SPAN ? value - SPAN : value;
		}

		/** The shortest way between two places of a picture that repeats. */
		private static float near(float difference) {
			return difference > SPAN / 2.0F ? difference - SPAN : difference < -SPAN / 2.0F ? difference + SPAN : difference;
		}
	}

	// Helpers ------------------------------------------------------------------------------------

	private void set(int[] pixels, int x, int y, int color) {
		pixels[Math.floorMod(y, size) * size + Math.floorMod(x, size)] = color;
	}

	static int argb(float alpha, float red, float green, float blue) {
		return channel(alpha) << 24 | channel(red) << 16 | channel(green) << 8 | channel(blue);
	}

	private static int channel(float value) {
		return Math.clamp(Math.round(value * 255.0F), 0, 255);
	}

	/** Smooth noise with {@code cells} hills along one side of the picture, the same at opposite edges. */
	private float noise(int x, int y, int cells, int seed) {
		float fx = (x + 0.5F) / size * cells;
		float fy = (y + 0.5F) / size * cells;
		int cx = (int) fx;
		int cy = (int) fy;
		float tx = ease(fx - cx);
		float ty = ease(fy - cy);
		float above = hash(cx, cy, cells, seed) * (1.0F - tx) + hash(cx + 1, cy, cells, seed) * tx;
		float below = hash(cx, cy + 1, cells, seed) * (1.0F - tx) + hash(cx + 1, cy + 1, cells, seed) * tx;
		return above * (1.0F - ty) + below * ty;
	}

	private static float ease(float t) {
		return t * t * (3.0F - 2.0F * t);
	}

	private static float hash(int x, int y, int cells, int seed) {
		int h = (x % cells) * 374761393 + (y % cells) * 668265263 + seed * 144665;
		h = (h ^ h >>> 13) * 1274126177;
		return ((h ^ h >>> 16) & 0xFFFF) / 65535.0F;
	}
}
