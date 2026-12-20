package io.github.yurek4308.livingseasons.client;

import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.util.Mth;

import java.util.Arrays;

/**
 * Builds snow up on flat faces, whatever they belong to. It starts with scattered patches, grows into an uneven heap
 * that is highest in the middle, and in the end hangs over the sides in a ragged edge.
 */
final class SnowHeap {
	private static final float DOT = 1.0F / 16.0F;
	/** Three floats for each corner, and three for the direction the face looks to. */
	private static final int FACE = 15;
	/** Narrower things are a head rather than a back, in dots. */
	private static final float HEAD = 7.0F;
	/** A heap is made of at most this many little columns along each edge. */
	private static final int MOST = 12;

	private float[] faces = new float[FACE * 16];
	private int count;
	private final float[][] heights = new float[MOST + 2][MOST + 2];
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
	/** The four corners of the side that is being drawn: where they are, and where on the picture. */
	private final float[] quad = new float[20];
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
		int columns = Mth.clamp(Math.round(wide / (2.0F * DOT)), narrow < 5.0F * DOT ? 3 : 2, MOST);
		int rows = Mth.clamp(Math.round(deep / (2.0F * DOT)), narrow < 5.0F * DOT ? 3 : 2, MOST);
		// The first flakes lie here and there, until they meet.
		boolean whole = amount > 0.32F;
		for (int i = 0; i < columns; i++) {
			for (int j = 0; j < rows; j++) {
				int edge = Math.min(Math.min(i, columns - 1 - i), Math.min(j, rows - 1 - j));
				float round = edge == 0 ? 0.35F : edge == 1 ? 0.8F : 1.0F;
				float dots = 0.4F + amount * 2.6F * round * (0.45F + 1.1F * wave(seed + 3, i, j));
				// Steps of a quarter of a dot, so that neighbours often form one even patch.
				heights[i + 1][j + 1] = whole || noise(seed, i * 17 + j) < amount * 3.0F ? Math.round(dots * 4.0F) * 0.25F * DOT : 0.0F;
			}
			heights[i + 1][0] = heights[i + 1][rows + 1] = 0.0F;
		}
		Arrays.fill(heights[0], 0.0F);
		Arrays.fill(heights[columns + 1], 0.0F);
		float over = whole ? grow : 0.0F;
		float base = lift - 0.02F * DOT;
		for (int i = 0; i < columns; i++) {
			float u0 = i == 0 ? -over : wide * i / columns;
			float u1 = i == columns - 1 ? wide + over : wide * (i + 1) / columns;
			for (int j = 0; j < rows; j++) {
				float height = heights[i + 1][j + 1];
				if (height <= 0.0F) {
					continue;
				}
				float v0 = j == 0 ? -over : deep * j / rows;
				float v1 = j == rows - 1 ? deep + over : deep * (j + 1) / rows;
				float top = lift + height;
				top(u0, v0, u1, v1, top);
				if (heights[i][j + 1] < height) {
					side(u0, v0, u0, v1, base + heights[i][j + 1], top, -ux, -uy, -uz);
				}
				if (heights[i + 2][j + 1] < height) {
					side(u1, v1, u1, v0, base + heights[i + 2][j + 1], top, ux, uy, uz);
				}
				if (heights[i + 1][j] < height) {
					side(u1, v0, u0, v0, base + heights[i + 1][j], top, -vx, -vy, -vz);
				}
				if (heights[i + 1][j + 2] < height) {
					side(u0, v1, u1, v1, base + heights[i + 1][j + 2], top, vx, vy, vz);
				}
			}
		}
		if (amount > 0.35F) {
			float longest = (amount - 0.35F) / 0.65F * Math.min(2.8F * DOT, narrow * 0.36F);
			fringe(wide, deep, over, lift, longest, seed);
		}
	}

	/** Tongues of snow on all four sides, each as long as it happens to be. */
	private void fringe(float wide, float deep, float grow, float lift, float longest, int seed) {
		float thick = grow + 0.25F * DOT;
		int along = Math.max(2, Math.round(wide / (1.6F * DOT)));
		for (int i = 0; i < along; i++) {
			float from = -thick + (wide + thick * 2.0F) * i / along;
			float to = -thick + (wide + thick * 2.0F) * (i + 1) / along;
			tongue(from, -thick, to, 0.0F, lift, longest * hang(seed + 11, i));
			tongue(from, deep, to, deep + thick, lift, longest * hang(seed + 23, i));
		}
		int across = Math.max(2, Math.round(deep / (1.6F * DOT)));
		for (int i = 0; i < across; i++) {
			float from = deep * i / across;
			float to = deep * (i + 1) / across;
			tongue(-thick, from, 0.0F, to, lift, longest * hang(seed + 37, i));
			tongue(wide, from, wide + thick, to, lift, longest * hang(seed + 41, i));
		}
	}

	private void tongue(float u0, float v0, float u1, float v1, float lift, float length) {
		if (length > 0.25F * DOT) {
			box(u0, v0, u1, v1, lift - length, lift + 0.3F * DOT);
		}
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

	/** One dot of the picture lies on one dot of the body. */
	private void top(float u0, float v0, float u1, float v1, float h) {
		corner(u0, v0, h, u0, v0, nx, ny, nz);
		corner(u0, v1, h, u0, v1, nx, ny, nz);
		corner(u1, v1, h, u1, v1, nx, ny, nz);
		corner(u1, v0, h, u1, v0, nx, ny, nz);
	}

	/** A box on the face, from one corner to the other and from one height to the other. */
	private void box(float u0, float v0, float u1, float v1, float h0, float h1) {
		top(u0, v0, u1, v1, h1);
		corner(u0, v0, h0, u0, v0, -nx, -ny, -nz);
		corner(u1, v0, h0, u1, v0, -nx, -ny, -nz);
		corner(u1, v1, h0, u1, v1, -nx, -ny, -nz);
		corner(u0, v1, h0, u0, v1, -nx, -ny, -nz);
		side(u0, v0, u0, v1, h0, h1, -ux, -uy, -uz);
		side(u1, v1, u1, v0, h0, h1, ux, uy, uz);
		side(u1, v0, u0, v0, h0, h1, -vx, -vy, -vz);
		side(u0, v1, u1, v1, h0, h1, vx, vy, vz);
	}

	private void side(float u0, float v0, float u1, float v1, float h0, float h1, float dx, float dy, float dz) {
		corner(u0, v0, h0, u0 + v0, -h0, dx, dy, dz);
		corner(u1, v1, h0, u1 + v1, -h0, dx, dy, dz);
		corner(u1, v1, h1, u1 + v1, -h1, dx, dy, dz);
		corner(u0, v0, h1, u0 + v0, -h1, dx, dy, dz);
	}

	private void corner(float u, float v, float h, float s, float t, float dx, float dy, float dz) {
		int at = drawn * 5;
		quad[at] = x + ux * u + vx * v + nx * h;
		quad[at + 1] = y + uy * u + vy * v + ny * h;
		quad[at + 2] = z + uz * u + vz * v + nz * h;
		quad[at + 3] = s + 0.5F;
		quad[at + 4] = t + 0.5F;
		if (++drawn < 4) {
			return;
		}
		drawn = 0;
		// Shader packs work out for themselves where a side looks to, from the order of its corners.
		float ax = quad[5] - quad[0];
		float ay = quad[6] - quad[1];
		float az = quad[7] - quad[2];
		float bx = quad[10] - quad[0];
		float by = quad[11] - quad[1];
		float bz = quad[12] - quad[2];
		boolean outwards = (ay * bz - az * by) * dx + (az * bx - ax * bz) * dy + (ax * by - ay * bx) * dz > 0.0F;
		for (int i = 0; i < 4; i++) {
			int from = (outwards ? i : 3 - i) * 5;
			out.addVertex(quad[from], quad[from + 1], quad[from + 2], -1, quad[from + 3], quad[from + 4], SnowCover.UNHURT, light, dx, dy, dz);
		}
	}
}
