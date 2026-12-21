package io.github.yurek4308.livingseasons;

import net.minecraft.util.Mth;

/**
 * How a hammock hangs: a curve from post to post that is lower when somebody lies in it. Everything is measured in
 * blocks from its middle and from the bottom of its blocks. The body bends at the hip to follow the curve.
 */
public record HammockShape(int length, float load) {
	/** Where the ropes are tied. */
	public static final float TIED = 0.94F;
	private static final float EMPTY_LOWEST = 0.44F;
	private static final float LOADED_LOWEST = 0.24F;
	/** The hip lies this far from the middle, towards the feet, because the upper half of a body is longer. */
	public static final float HIP = 0.2F;
	private static final float UPPER_BODY = 1.1F;
	private static final float LEGS = 0.7F;
	/** Half of a body, from front to back. */
	private static final float THICKNESS = 0.13F;

	private float bend() {
		float half = length / 2.0F;
		return (TIED - lowest()) / (half * half);
	}

	private float lowest() {
		return Mth.lerp(load, EMPTY_LOWEST, LOADED_LOWEST);
	}

	/** Height of the cloth or the rope this far from the middle. */
	public float height(float along) {
		return lowest() + bend() * along * along;
	}

	/** How far the upper body is raised, in radians. */
	public float back() {
		return (float) Math.atan((height(HIP - UPPER_BODY) - height(HIP)) / UPPER_BODY);
	}

	/** How far the legs are raised, in radians. */
	public float legs() {
		return (float) Math.atan((height(HIP + LEGS) - height(HIP)) / LEGS);
	}

	/** Height of the middle of the hip. The body sinks into the cloth a little. */
	public float hip() {
		return height(HIP) + THICKNESS - 0.12F * bend();
	}

	/** Half the length of the cloth. The rest is rope. */
	public float cloth() {
		return length / 2.0F - (length == HammockBlock.SHORT ? 0.17F : 0.42F);
	}
}
