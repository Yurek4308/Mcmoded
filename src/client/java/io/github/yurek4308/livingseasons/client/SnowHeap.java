package io.github.yurek4308.livingseasons.client;

import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.util.Mth;

import java.util.Arrays;

/**
 * Builds snow up on flat faces, whatever they belong to, once the powder has made them white: a soft blanket without
 * steps, which rises into a low mound in the middle, droops over the edges and in the end hangs down in tapering
 * tongues. Every corner gets the slope of the snow around it, so that light runs smoothly over it.
 */
final class SnowHeap {
	private static final float DOT = 1.0F / 16.0F;
	/** Three floats for each corner, and three for the direction the face looks to. */
	private static final int FACE = 15;
	/** Narrower things are a head rather than a back, in dots. */
	private static final float HEAD = 7.0F;
	/** A heap is made of at most this many cells along each edge. */
	private static final int MOST = 12;
	/** The heap begins when this much snow has fallen, when the powder has made everything white. */
	private static final float BLANKET = 0.4F;
	/** And rises in the middle from here on. */
	private static final float MOUND = 0.6F;

	private float[] faces = new float[FACE * 16];
	private int count;
	private final float[][] heights = new float[MOST + 1][MOST + 1];
	private final float[] across = new float[MOST + 1];
	private final float[] along = new float[MOST + 1];
	/** The heap being built: a corner of the face, both of its edges and the way up, all of them one block long. */
	private float x;
	private float y;
	private float z;
	private float ux;
	private float uy;
	private float uz;
	private float vx;
	private float vy;
	private float vz;
	private float nx;
	private float ny;
	private float nz;
	private int light;
	private VertexConsumer out;
	/** The four corners of the side that is being drawn: where they are, where on the picture, and where they look to. */
	private static final int CORNER = 8;
	private final float[] quad = new float[CORNER * 4];
	private int drawn;

	void clear() {
		count = 0;
	}

	/** Remembers one corner of a face. There are always four in a row. */
	void corner(int corner, float cx, float cy, float cz, float dx, float dy, float dz) {
		if (corner == 0) {
			if ((count + 1) * FACE > faces.length) {
				faces = Arrays.copyOf(faces, faces.length * 2);
			}
			count++;
		}
		int at = (count - 1) * FACE;
		faces[at + corner * 3] = cx;
		faces[at + corner * 3 + 1] = cy;
		faces[at + corner * 3 + 2] = cz;
		faces[at + 12] = dx;
		faces[at + 13] = dy;
		faces[at + 14] = dz;
	}

	boolean isEmpty() {
		return count == 0;
	}

	/**
	 * @param amount how much snow there is, 0 to 1
	 * @param grow how far the heap reaches over the face on all sides, in dots
	 * @param lift how far above the face it begins, in dots, for wool and other things that are in between
	 * @param smallest faces that are narrower stay bare, in dots
	 * @param upwards 1, or -1 where everything is drawn upside down
	 */
	void build(VertexConsumer target, int lightmap, float amount, float grow, float lift, float smallest, float upwards, int seed) {
		out = target;
		light = lightmap;
		for (int face = 0; face < count; face++) {
			int at = face * FACE;
			x = faces[at];
			y = faces[at + 1];
			z = faces[at + 2];
			ux = faces[at + 3] - x;
			uy = faces[at + 4] - y;
			uz = faces[at + 5] - z;
			vx = faces[at + 9] - x;
			vy = faces[at + 10] - y;
			vz = faces[at + 11] - z;
			nx = faces[at + 12];
			ny = faces[at + 13];
			nz = faces[at + 14];
			float wide = Mth.sqrt(ux * ux + uy * uy + uz * uz);
			float deep = Mth.sqrt(vx * vx + vy * vy + vz * vz);
			float narrow = Math.min(wide, deep);
			// Snow slides off where it is steep.
			float flat = Mth.clamp((ny * upwards - 0.78F) / 0.15F, 0.0F, 1.0F);
			if (narrow < smallest * DOT || flat <= 0.0F) {
				continue;
			}
			ux /= wide;
			uy /= wide;
			uz /= wide;
			vx /= deep;
			vy /= deep;
			vz /= deep;
			// Wool is much thinner on a head than on a back.
			float most = narrow < HEAD * DOT ? Math.min(lift, 0.6F) : lift;
			heap(wide, deep, narrow, amount * flat, Math.min(grow, lift > 0.0F ? most + 0.15F : grow) * DOT, most * DOT, seed * 31 + face * 7);
		}
	}

	private void heap(float wide, float deep, float narrow, float amount, float grow, float lift, int seed) {
		float blanket = Mth.clamp((amount - BLANKET) / 0.25F, 0.0F, 1.0F);
		if (blanket <= 0.0F) {
			return;
		}
		float mound = Mth.clamp((amount - MOUND) / (1.0F - MOUND), 0.0F, 1.0F);
		int columns = Mth.clamp(Math.round(wide / (1.5F * DOT)), 3, MOST);
		int rows = Mth.clamp(Math.round(deep / (1.5F * DOT)), 3, MOST);
		float over = grow * (0.4F + 0.6F * blanket);
		// It droops over the edge as far as it reaches past it.
		float droop = over * 0.9F;
		float thick = (0.3F + 0.7F * blanket) * DOT;
		float rise = mound * Math.min(2.4F * DOT, narrow * 0.3F);
		for (int i = 0; i <= columns; i++) {
			across[i] = -over + (wide + over * 2.0F) * i / columns;
		}
		for (int j = 0; j <= rows; j++) {
			along[j] = -over + (deep + over * 2.0F) * j / rows;
		}
		for (int i = 0; i <= columns; i++) {
			for (int j = 0; j <= rows; j++) {
				float a = (float) i / columns;
				float b = (float) j / rows;
				float edge = Math.min(Math.min(a, 1.0F - a), Math.min(b, 1.0F - b)) * 2.0F;
				// Rounded at the edge rather than cut off.
				float full = Mth.clamp(edge / 0.45F, 0.0F, 1.0F);
				full = full * full * (3.0F - 2.0F * full);
				float da = (a - 0.5F) * 2.0F;
				float db = (b - 0.5F) * 2.0F;
				float bell = Math.max(0.0F, 1.0F - da * da - db * db);
				float uneven = (wave(seed + 3, i, j) - 0.5F) * 0.6F * DOT * blanket;
				heights[i][j] = lift + Mth.lerp(full, -droop, thick + rise * bell * bell * (3.0F - 2.0F * bell) + uneven);
			}
		}
		for (int i = 0; i < columns; i++) {
			for (int j = 0; j < rows; j++) {
				smooth(i, j, columns, rows);
				smooth(i, j + 1, columns, rows);
				smooth(i + 1, j + 1, columns, rows);
				smooth(i + 1, j, columns, rows);
			}
		}
		if (amount > 0.55F) {
			float longest = (amount - 0.55F) / 0.45F * Math.min(2.6F * DOT, narrow * 0.34F);
			fringe(wide, deep, over, lift - droop, longest, seed);
		}
	}

	/** One corner of the blanket, turned the way the snow slopes there. */
	private void smooth(int i, int j, int columns, int rows) {
		int left = Math.max(i - 1, 0);
		int right = Math.min(i + 1, columns);
		int back = Math.max(j - 1, 0);
		int front = Math.min(j + 1, rows);
		float du = (heights[right][j] - heights[left][j]) / (across[right] - across[left]);
		float dv = (heights[i][front] - heights[i][back]) / (along[front] - along[back]);
		float sx = nx - du * ux - dv * vx;
		float sy = ny - du * uy - dv * vy;
		float sz = nz - du * uz - dv * vz;
		float length = Mth.sqrt(sx * sx + sy * sy + sz * sz);
		at(across[i], along[j], heights[i][j], across[i], along[j], sx / length, sy / length, sz / length);
	}

	/** Tongues of snow down all four sides, narrowing to a point, each as long as it happens to be. */
	private void fringe(float wide, float deep, float over, float from, float longest, int seed) {
		int alongU = Math.max(2, Math.round(wide / (2.0F * DOT)));
		for (int i = 0; i < alongU; i++) {
			float u0 = wide * i / alongU;
			float u1 = wide * (i + 1) / alongU;
			tongue(u0, -over, u1, -over, from, longest * hang(seed + 11, i), -vx, -vy, -vz);
			tongue(u1, deep + over, u0, deep + over, from, longest * hang(seed + 23, i), vx, vy, vz);
		}
		int alongV = Math.max(2, Math.round(deep / (2.0F * DOT)));
		for (int i = 0; i < alongV; i++) {
			float v0 = deep * i / alongV;
			float v1 = deep * (i + 1) / alongV;
			tongue(-over, v1, -over, v0, from, longest * hang(seed + 37, i), -ux, -uy, -uz);
			tongue(wide + over, v0, wide + over, v1, from, longest * hang(seed + 41, i), ux, uy, uz);
		}
	}

	/** Hangs from the edge of the blanket and narrows in two steps, so that it ends in a rounded point. */
	private void tongue(float u0, float v0, float u1, float v1, float from, float length, float dx, float dy, float dz) {
		if (length <= 0.3F * DOT) {
			return;
		}
		float mu = (u0 + u1) * 0.5F;
		float mv = (v0 + v1) * 0.5F;
		float half = from - length * 0.55F;
		float tip = from - length;
		// Up a little into the blanket, so that no gap shows.
		float top = from + 0.4F * DOT;
		float a0u = Mth.lerp(0.2F, mu, u0);
		float a0v = Mth.lerp(0.2F, mv, v0);
		float a1u = Mth.lerp(0.2F, mu, u1);
		float a1v = Mth.lerp(0.2F, mv, v1);
		float m0u = Mth.lerp(0.7F, mu, u0);
		float m0v = Mth.lerp(0.7F, mv, v0);
		float m1u = Mth.lerp(0.7F, mu, u1);
		float m1v = Mth.lerp(0.7F, mv, v1);
		at(u0, v0, top, u0 + v0, -top, dx, dy, dz);
		at(u1, v1, top, u1 + v1, -top, dx, dy, dz);
		at(m1u, m1v, half, m1u + m1v, -half, dx, dy, dz);
		at(m0u, m0v, half, m0u + m0v, -half, dx, dy, dz);
		at(m0u, m0v, half, m0u + m0v, -half, dx, dy, dz);
		at(m1u, m1v, half, m1u + m1v, -half, dx, dy, dz);
		at(a1u, a1v, tip, a1u + a1v, -tip, dx, dy, dz);
		at(a0u, a0v, tip, a0u + a0v, -tip, dx, dy, dz);
	}

	/** Short ones are more common than long ones. */
	private static float hang(int seed, int number) {
		float length = noise(seed, number);
		return 0.15F + 0.85F * length * length;
	}

	/** Noise that changes less from one column to the next. */
	private static float wave(int seed, int i, int j) {
		return (noise(seed, i * 31 + j) + noise(seed, i * 31 + j + 1) + noise(seed, i * 31 + j + 31) + noise(seed, i * 31 + j + 32)) * 0.25F;
	}

	private static float noise(int seed, int number) {
		int mixed = (seed * 73428767 ^ number * 912931) * 1274126177;
		mixed ^= mixed >>> 15;
		return (mixed * 48271 >>> 8 & 0xFFFF) / 65535.0F;
	}

	private void at(float u, float v, float h, float s, float t, float dx, float dy, float dz) {
		int at = drawn * CORNER;
		quad[at] = x + ux * u + vx * v + nx * h;
		quad[at + 1] = y + uy * u + vy * v + ny * h;
		quad[at + 2] = z + uz * u + vz * v + nz * h;
		quad[at + 3] = s + 0.5F;
		quad[at + 4] = t + 0.5F;
		quad[at + 5] = dx;
		quad[at + 6] = dy;
		quad[at + 7] = dz;
		if (++drawn < 4) {
			return;
		}
		drawn = 0;
		// Shader packs work out for themselves where a side looks to, from the order of its corners.
		float ax = quad[CORNER] - quad[0];
		float ay = quad[CORNER + 1] - quad[1];
		float az = quad[CORNER + 2] - quad[2];
		float bx = quad[CORNER * 2] - quad[0];
		float by = quad[CORNER * 2 + 1] - quad[1];
		float bz = quad[CORNER * 2 + 2] - quad[2];
		float lx = quad[5] + quad[CORNER * 2 + 5];
		float ly = quad[6] + quad[CORNER * 2 + 6];
		float lz = quad[7] + quad[CORNER * 2 + 7];
		boolean outwards = (ay * bz - az * by) * lx + (az * bx - ax * bz) * ly + (ax * by - ay * bx) * lz > 0.0F;
		for (int i = 0; i < 4; i++) {
			int from = (outwards ? i : 3 - i) * CORNER;
			out.addVertex(quad[from], quad[from + 1], quad[from + 2], -1, quad[from + 3], quad[from + 4], SnowCover.UNHURT, light, quad[from + 5], quad[from + 6],
					quad[from + 7]);
		}
	}
}
