package io.github.yurek4308.livingseasons;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;

/** What sticks to one side of a block: 32 by 32 spots of snow or mud, or wiped places on a dirty window. */
public final class Canvas {
	public static final int SIZE = 32;
	public static final byte NONE = 0;
	public static final byte SNOW = 1;
	public static final byte MUD = 2;
	/** Wiped glass. Dirt, drops and frost leave this spot out for a while. */
	public static final byte CLEAN = 3;
	/** Four spots fit in a byte. */
	static final int PACKED = SIZE * SIZE / 4;

	/**
	 * The side of a block that a canvas belongs to.
	 *
	 * @param depth where the side lies along its axis, in 32nds of a block. Stairs and panes have sides in the middle.
	 */
	public record Key(BlockPos pos, Direction face, int depth) {
		public static Key at(BlockPos pos, Direction face, Vec3 hit) {
			Vec3 inside = hit.subtract(pos.getX(), pos.getY(), pos.getZ());
			return new Key(pos.immutable(), face, Math.clamp(Math.round(inside.get(face.getAxis()) * SIZE), 0, SIZE));
		}
	}

	private final byte[] spots = new byte[SIZE * SIZE];
	private int used;
	/** Dry mud is lighter. */
	private boolean dry;

	public byte at(int u, int v) {
		return spots[v * SIZE + u];
	}

	/** @return whether the spot changed */
	boolean set(int u, int v, byte spot) {
		int i = v * SIZE + u;
		if (spots[i] == spot) {
			return false;
		}
		used += (spot == NONE ? 0 : 1) - (spots[i] == NONE ? 0 : 1);
		spots[i] = spot;
		return true;
	}

	public boolean isEmpty() {
		return used == 0;
	}

	public boolean isDry() {
		return dry;
	}

	void setDry(boolean value) {
		dry = value;
	}

	boolean has(byte kind) {
		for (byte spot : spots) {
			if (spot == kind) {
				return true;
			}
		}
		return false;
	}

	/** The column of a point on a side: along x, or along z for sides that face east or west. */
	public static float across(Direction face, Vec3 inside) {
		return (float) (face.getAxis() == Direction.Axis.X ? inside.z : inside.x);
	}

	/** The row of a point on a side: from the top down, or along z on floors and ceilings. */
	public static float down(Direction face, Vec3 inside) {
		return (float) (face.getAxis() == Direction.Axis.Y ? inside.z : 1.0 - inside.y);
	}

	/**
	 * Draws a line with a round brush. Works the same on both sides, so that the painter sees the stroke at once.
	 *
	 * @return how many spots changed
	 */
	public int stroke(float u0, float v0, float u1, float v1, float radius, byte spot) {
		float length = (float) Math.hypot(u1 - u0, v1 - v0) * SIZE;
		int steps = Math.max(1, (int) Math.ceil(length * 2.0F));
		int changed = 0;
		for (int i = 0; i <= steps; i++) {
			float t = i / (float) steps;
			changed += dab((u0 + (u1 - u0) * t) * SIZE, (v0 + (v1 - v0) * t) * SIZE, radius, spot);
		}
		return changed;
	}

	private int dab(float cu, float cv, float radius, byte spot) {
		int changed = 0;
		for (int v = Math.max(0, (int) (cv - radius)); v <= Math.min(SIZE - 1, (int) (cv + radius)); v++) {
			for (int u = Math.max(0, (int) (cu - radius)); u <= Math.min(SIZE - 1, (int) (cu + radius)); u++) {
				float du = u + 0.5F - cu;
				float dv = v + 0.5F - cv;
				if (du * du + dv * dv <= radius * radius && set(u, v, spot)) {
					changed++;
				}
			}
		}
		return changed;
	}

	/** A thrown ball bursts: a ragged blot with splashes around it. */
	void splat(float u, float v, float radius, byte spot, RandomSource random) {
		float cu = u * SIZE;
		float cv = v * SIZE;
		dab(cu, cv, radius, spot);
		for (int i = 0; i < 16; i++) {
			double angle = random.nextDouble() * Math.PI * 2.0;
			float far = radius * (0.7F + random.nextFloat() * 1.3F);
			dab(cu + (float) Math.cos(angle) * far, cv + (float) Math.sin(angle) * far, 0.6F + random.nextFloat() * radius * 0.28F, spot);
		}
	}

	byte[] pack() {
		byte[] packed = new byte[PACKED];
		for (int i = 0; i < spots.length; i++) {
			packed[i >> 2] |= (byte) (spots[i] << (i & 3) * 2);
		}
		return packed;
	}

	static Canvas unpack(byte[] packed, boolean dry) {
		Canvas canvas = new Canvas();
		canvas.dry = dry;
		if (packed.length == PACKED) {
			for (int i = 0; i < canvas.spots.length; i++) {
				canvas.spots[i] = (byte) (packed[i >> 2] >> (i & 3) * 2 & 3);
				canvas.used += canvas.spots[i] == NONE ? 0 : 1;
			}
		}
		return canvas;
	}
}
