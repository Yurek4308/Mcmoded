package io.github.yurek4308.livingseasons.client;

/**
 * Which dots of the ground a foot presses down. Dots are as large as those of the game's own textures, 16 to a block,
 * so that a print looks as if it had been there all along. Needs nothing from the game.
 */
final class DentShapes {
	static final int DOTS = 16;
	/** Samples along each side of a dot. A dot goes down if enough of it lies below the foot. */
	private static final int SAMPLES = 4;
	private static final float SHARE = 0.42F;

	/** Takes one dot, counted from the corner of the world. */
	interface Ground {
		void press(int x, int z, int depth);
	}

	private DentShapes() {
	}

	/** Half the size of a print. Small feet are drawn a little larger than life, or nobody could tell them apart. */
	static float half(PrintArt.Foot foot, float half) {
		return switch (foot) {
			case BOOT, SMOOTH, BARE, BONE -> half * 1.42F;
			case PAW -> Math.max(0.17F, half * 1.35F);
			case CLOVEN -> Math.max(0.15F, half * 1.3F);
			case HORSESHOE -> Math.max(0.2F, half * 1.4F);
			case BIRD -> Math.max(0.15F, half * 1.4F);
			case RABBIT -> Math.max(0.24F, half * 1.2F);
			case BEAR -> Math.max(0.28F, half * 1.2F);
			case DOT -> Math.max(0.075F, half);
			default -> half;
		};
	}

	/**
	 * @param x where the middle of the foot is, in blocks
	 * @param turn 0 for a foot that points to the north, then clockwise
	 * @param mirrored for left feet
	 */
	static void press(PrintArt.Foot foot, double x, double z, float turn, float half, float stretch, boolean mirrored, int depth, Ground ground) {
		float size = half(foot, half);
		double cos = Math.cos(turn);
		double sin = Math.sin(turn);
		double reach = size * 1.1 * Math.max(1.0F, stretch) * 1.1;
		int fromX = (int) Math.floor((x - reach) * DOTS);
		int toX = (int) Math.ceil((x + reach) * DOTS);
		int fromZ = (int) Math.floor((z - reach) * DOTS);
		int toZ = (int) Math.ceil((z + reach) * DOTS);
		for (int dotX = fromX; dotX <= toX; dotX++) {
			for (int dotZ = fromZ; dotZ <= toZ; dotZ++) {
				int below = 0;
				for (int i = 0; i < SAMPLES * SAMPLES; i++) {
					double dx = (dotX + (i % SAMPLES + 0.5) / SAMPLES) / DOTS - x;
					double dz = (dotZ + (i / SAMPLES + 0.5) / SAMPLES) / DOTS - z;
					float side = (float) ((dx * cos + dz * sin) / size);
					float ahead = (float) ((-dx * sin + dz * cos) / size / stretch);
					below += PrintArt.inside(foot, mirrored ? -side : side, ahead) > 0.0F ? 1 : 0;
				}
				if (below >= SHARE * SAMPLES * SAMPLES) {
					ground.press(dotX, dotZ, depth);
				}
			}
		}
	}
}
