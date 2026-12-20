package io.github.yurek4308.livingseasons;

/** The kinds of fireflies. Each has its own place, its own height above the ground and its own way to shine. */
public enum Firefly {
	/** The one everybody knows. It blinks above the grass. */
	MEADOW(Glow.YELLOW, 0.4F, 1.8F),
	/** Flashes while it swings upwards, so that the light draws a hook. */
	DIPPER(Glow.YELLOW, 0.5F, 2.4F),
	/** Hundreds in a swamp that light up together, as if somebody conducted them. */
	CHOIR(Glow.YELLOW, 0.6F, 3.2F),
	/** High between the branches, with long amber strokes. */
	CANOPY(Glow.AMBER, 2.5F, 7.0F),
	/** Close above the ground of dark woods. It never blinks. */
	GHOST(Glow.BLUE, 0.15F, 0.7F),
	/** Cannot fly. It sits in the grass on a blade and waits. */
	GLOWWORM(Glow.GREEN, 0.05F, 0.45F);

	/** The colour of the light, which is also the colour of the jar. */
	public enum Glow {
		YELLOW("firefly", 0xE0FF5A), AMBER("amber_firefly", 0xFFB04A), BLUE("blue_firefly", 0x7CC4FF), GREEN("glowworm", 0x58F0A0);

		public final String id;
		public final int color;

		Glow(String id, int color) {
			this.id = id;
			this.color = color;
		}
	}

	private static final Firefly[] ALL = values();

	public final Glow glow;
	/** Between these heights above the ground it can be found, in blocks. */
	public final float lowest;
	public final float highest;

	Firefly(Glow glow, float lowest, float highest) {
		this.glow = glow;
		this.lowest = lowest;
		this.highest = highest;
	}

	public static Firefly at(int number) {
		return ALL[Math.clamp(number, 0, ALL.length - 1)];
	}

	/** One that has this light. */
	static Firefly inJar(Glow glow) {
		for (Firefly kind : ALL) {
			if (kind.glow == glow) {
				return kind;
			}
		}
		return MEADOW;
	}
}
