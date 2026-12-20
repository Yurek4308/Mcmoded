package io.github.yurek4308.livingseasons.client;

import java.util.EnumMap;
import java.util.Map;

/**
 * Which dots of the ground a foot presses down. Dots are as large as those of the game's own textures, 16 to a block,
 * so that a print looks as if it had been there all along. Needs nothing from the game.
 */
final class DentShapes {
	static final int DOTS = 16;
	/** Samples along each side of a dot. A dot goes down if enough of it lies below the foot. */
	private static final int SAMPLES = 4;
	private static final float SHARE = 0.42F;
	/** A few directions are enough. In between, the dots would only make the edges ragged. */
	private static final double STEP = Math.PI / 8.0;

	/** Takes one dot, counted from the corner of the world. */
	interface Ground {
		void press(int x, int z, int depth);
	}

	/** A print drawn dot by dot: 2 where the foot presses, 1 where it only touches. The front is up. */
	private record Stamp(float half, String... rows) {
	}

	private static final Map<PrintArt.Foot, Stamp> STAMPS = new EnumMap<>(PrintArt.Foot.class);

	static {
		STAMPS.put(PrintArt.Foot.BOOT, new Stamp(0.18F, ".22.", "2222", "2222", "2222", ".11.", "2222", ".22."));
		STAMPS.put(PrintArt.Foot.SMOOTH, new Stamp(0.18F, ".22.", "2222", "2222", "2222", ".222", ".222", ".22."));
		STAMPS.put(PrintArt.Foot.BARE, new Stamp(0.18F, "22.1.", "22.11", ".....", "2222.", "2222.", ".221.", ".22..", ".22.."));
		STAMPS.put(PrintArt.Foot.BONE, new Stamp(0.15F, "1.1.1", "1.1.1", ".121.", "..1..", "..2..", "..2.."));
		STAMPS.put(PrintArt.Foot.CLOVEN, new Stamp(0.129F, ".2.2.", "22.22", "22.22", "22.22"));
		STAMPS.put(PrintArt.Foot.HORSESHOE, new Stamp(0.13F, ".2222.", "22..22", "2....2", "2....2", "22..22", ".1..1."));
		STAMPS.put(PrintArt.Foot.PAW, new Stamp(0.111F, ".2.2.", "2...2", "..2..", ".222.", ".222."));
		STAMPS.put(PrintArt.Foot.BEAR, new Stamp(0.2F, "1..1..1", ".......", "2.2.2.2", ".......", ".22222.", "2222222", "2222222", ".22222."));
		STAMPS.put(PrintArt.Foot.RABBIT, new Stamp(0.19F, "2...2", "2...2", "2...2", ".....", "..1..", ".....", ".1..."));
		STAMPS.put(PrintArt.Foot.BIRD, new Stamp(0.1F, "1.1.1", "1.1.1", ".111.", "..1..", "..1.."));
		STAMPS.put(PrintArt.Foot.DOT, new Stamp(0.06F, "11", "11"));
	}

	private DentShapes() {
	}

	/**
	 * @param atX where the middle of the foot is, in blocks
	 * @param turn 0 for a foot that points to the north, then clockwise
	 * @param mirrored for left feet
	 * @param depth 2 for a step, 1 for something light, more for a fall
	 */
	static void press(PrintArt.Foot foot, double atX, double atZ, float turn, float half, float stretch, boolean mirrored, int depth, Ground ground) {
		double angle = Math.round(turn / STEP) * STEP;
		double cos = Math.cos(angle);
		double sin = Math.sin(angle);
		Stamp stamp = STAMPS.get(foot);
		if (stamp != null) {
			stamp(stamp, atX, atZ, cos, sin, half, mirrored, depth, ground);
			return;
		}
		// Round and square feet come in every size.
		double x = (double) Math.round(atX * DOTS) / DOTS;
		double z = (double) Math.round(atZ * DOTS) / DOTS;
		double reach = half * 1.2 * Math.max(1.0F, stretch) * 1.1;
		for (int dotX = (int) Math.floor((x - reach) * DOTS); dotX <= (x + reach) * DOTS; dotX++) {
			for (int dotZ = (int) Math.floor((z - reach) * DOTS); dotZ <= (z + reach) * DOTS; dotZ++) {
				int below = 0;
				for (int i = 0; i < SAMPLES * SAMPLES; i++) {
					double dx = (dotX + (i % SAMPLES + 0.5) / SAMPLES) / DOTS - x;
					double dz = (dotZ + (i / SAMPLES + 0.5) / SAMPLES) / DOTS - z;
					float side = (float) ((dx * cos + dz * sin) / half);
					float ahead = (float) ((-dx * sin + dz * cos) / half / stretch);
					below += PrintArt.inside(foot, side, ahead) > 0.0F ? 1 : 0;
				}
				if (below >= SHARE * SAMPLES * SAMPLES) {
					ground.press(dotX, dotZ, depth);
				}
			}
		}
	}

	private static void stamp(Stamp stamp, double atX, double atZ, double cos, double sin, float half, boolean mirrored, int depth, Ground ground) {
		int wide = stamp.rows[0].length();
		int high = stamp.rows.length;
		// Young animals have small feet, and giants large ones. All others get the print as it was drawn.
		double size = half / stamp.half;
		size = size < 0.75 ? 0.67 : size > 1.5 ? size : 1.0;
		// The middle of the print sits on a dot or between two, so that straight prints come out as they were drawn.
		boolean across = Math.abs(sin) > 0.8;
		double x = snap(atX * DOTS, across ? high : wide);
		double z = snap(atZ * DOTS, across ? wide : high);
		double reach = Math.hypot(wide, high) * 0.5 * size + 1.0;
		for (int dotX = (int) Math.floor(x - reach); dotX <= x + reach; dotX++) {
			for (int dotZ = (int) Math.floor(z - reach); dotZ <= z + reach; dotZ++) {
				double dx = dotX + 0.5 - x;
				double dz = dotZ + 0.5 - z;
				double side = (dx * cos + dz * sin) / size;
				int column = (int) Math.floor((mirrored ? -side : side) + wide / 2.0);
				int row = (int) Math.floor((-dx * sin + dz * cos) / size + high / 2.0);
				if (column < 0 || row < 0 || column >= wide || row >= high || stamp.rows[row].charAt(column) == '.') {
					continue;
				}
				ground.press(dotX, dotZ, Math.max(1, stamp.rows[row].charAt(column) - '0' + depth - 2));
			}
		}
	}

	private static double snap(double at, int dots) {
		return dots % 2 == 0 ? Math.round(at) : Math.floor(at) + 0.5;
	}
}
