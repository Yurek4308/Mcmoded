package io.github.yurek4308.livingseasons.client;

import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.util.Mth;

import java.util.Arrays;

/**
 * Builds snow up on flat faces, whatever they belong to, once the powder has made them white. It comes in patches that
 * grow together into one lumpy layer, about as thick everywhere, thinner and ragged towards the edges, where snow rolls
 * off. The ragged edge is where the snow sinks below the face. Where there is enough of it, a lip reaches over the edge
 * and droops. Every corner gets the slope of the snow around it, so that light runs smoothly over it.
 */
final class SnowHeap {
	private static final float DOT = 1.0F / 16.0F;
	/** Three floats for each corner, and three for the direction the face looks to. */
	private static final int FACE = 15;
	/** Narrower things are a head rather than a back, in dots. */
	private static final float HEAD = 7.0F;
	/** The snow is made of at most this many cells along each edge, about one for each dot, and one more on each side for its lip. */
	private static final int MOST = 18;
	/** The layer begins when this much snow has fallen, when the powder has made everything white. */
	private static final float BLANKET = 0.4F;
	/** And is whole from here on. */
	private static final float WHOLE = 0.75F;

	private float[] faces = new float[FACE * 16];
	private int count;
	/** Each corner of the layer: along the face, across it and above it, in dots, and how much snow lies there. */
	private final float[][] along = new float[MOST + 3][MOST + 3];
	private final float[][] across = new float[MOST + 3][MOST + 3];
	private final float[][] above = new float[MOST + 3][MOST + 3];
	private final float[][] lying = new float[MOST + 3][MOST + 3];
	/** The face being covered: a corner of it, both of its edges and the way up, all of them one block long. */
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
	private float lift;
	/**
	 * What sets one coat of snow apart from another: how large its patches are, how lumpy and thick it is, how ragged at the edges,
	 * when it begins, and from which side the wind blew it on.
	 */
	private float patchSize;
	private float lumpSize;
	private float thickness;
	private float ragged;
	private float early;
	/** Some keep snow only along the back, as the warmth of the flanks melts it there. */
	private float spine;
	private float driftU;
	private float driftV;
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
	 * @param grow how far the snow can reach over the edges of the face, in dots
	 * @param lift how far above the face it begins, in dots, for wool and other things that are in between
	 * @param smallest faces that are narrower stay bare, in dots
	 * @param upwards 1, or -1 where everything is drawn upside down
	 */
	void build(VertexConsumer target, int lightmap, float amount, float grow, float lift, float smallest, float upwards, int seed) {
		out = target;
		light = lightmap;
		patchSize = 3.0F + 3.8F * noise(seed, 1, 0);
		lumpSize = 0.9F + 0.9F * noise(seed, 2, 0);
		thickness = 0.7F + 0.6F * noise(seed, 3, 0);
		ragged = 0.55F + 1.1F * noise(seed, 4, 0);
		early = (noise(seed, 5, 0) - 0.5F) * 0.24F;
		spine = Math.max(0.0F, noise(seed, 8, 0) * 1.2F - 0.3F);
		float wind = noise(seed, 6, 0) * Mth.TWO_PI;
		float blown = 0.2F + 0.8F * noise(seed, 7, 0);
		driftU = Mth.cos(wind) * blown;
		driftV = Mth.sin(wind) * blown;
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

	private void heap(float wide, float deep, float narrow, float amount, float grow, float raised, int seed) {
		float blanket = Mth.clamp((amount - BLANKET - early) / (WHOLE - BLANKET), 0.0F, 1.0F);
		if (blanket <= 0.0F) {
			return;
		}
		lift = raised;
		int columns = Mth.clamp(Math.round(wide / DOT), 3, MOST);
		int rows = Mth.clamp(Math.round(deep / DOT), 3, MOST);
		float w = wide / DOT;
		float d = deep / DOT;
		// Heads and shoulders hold less than a back.
		float holds = narrow < HEAD * DOT ? 0.7F : 1.0F;
		for (int i = 1; i <= columns + 1; i++) {
			for (int j = 1; j <= rows + 1; j++) {
				float u = w * (i - 1) / columns;
				float v = d * (j - 1) / rows;
				float edge = Math.min(Math.min(u, w - u), Math.min(v, d - v));
				float patches = smooth(seed, u / patchSize, v / patchSize) * 0.65F + smooth(seed + 9, u / (patchSize * 0.5F), v / (patchSize * 0.5F)) * 0.35F;
				float lumps = smooth(seed + 1, u / lumpSize, v / lumpSize);
				// The wind heaps it up on one side and blows the other side bare.
				float drift = (u / w - 0.5F) * driftU + (v / d - 0.5F) * driftV;
				// Near the edges it rolls off, more where it is loose.
				float loss = Math.max(0.0F, 1.0F - edge / (1.6F * ragged)) * (0.25F + 0.6F * lumps) * (1.0F - 0.3F * blanket) * ragged;
				// How far from the middle line of the face, across its narrow side.
				float side = Math.abs((d <= w ? v / d : u / w) - 0.5F) * 2.0F;
				float there = Mth.clamp((blanket * 1.35F + (patches - 0.5F) * 0.9F + drift * 0.9F + spine * (0.3F - 0.75F * side) - loss - 0.5F) / 0.18F, 0.0F, 1.0F);
				there = there * there * (3.0F - 2.0F * there);
				float thick = ((0.35F + 0.9F * blanket) * (0.8F + 0.45F * patches) + 0.5F * (lumps - 0.5F) * blanket) * thickness * holds * (1.0F + drift);
				thick *= Math.min(1.0F, 0.5F + edge / 2.2F);
				along[i][j] = u;
				across[i][j] = v;
				// Where there is none, it lies below the face, out of sight.
				above[i][j] = there * thick - (1.0F - there) * 0.5F;
				lying[i][j] = there;
			}
		}
		lip(columns, rows, grow / DOT * (0.3F + 0.7F * blanket), seed);
		for (int i = 0; i <= columns + 1; i++) {
			for (int j = 0; j <= rows + 1; j++) {
				if (Math.max(Math.max(lying[i][j], lying[i + 1][j]), Math.max(lying[i + 1][j + 1], lying[i][j + 1])) <= 0.0F) {
					continue;
				}
				point(i, j, columns, rows);
				point(i, j + 1, columns, rows);
				point(i + 1, j + 1, columns, rows);
				point(i + 1, j, columns, rows);
			}
		}
	}

	/** Each corner on the rim either reaches over the edge and droops, or stays on the corner inside it, where it is not seen. */
	private void lip(int columns, int rows, float over, int seed) {
		for (int i = 0; i <= columns + 2; i++) {
			for (int j = 0; j <= rows + 2; j++) {
				if (i >= 1 && i <= columns + 1 && j >= 1 && j <= rows + 1) {
					continue;
				}
				int inner = Mth.clamp(i, 1, columns + 1);
				int middle = Mth.clamp(j, 1, rows + 1);
				float u = along[inner][middle];
				float v = across[inner][middle];
				float h = above[inner][middle];
				float outU = i == 0 ? -1.0F : i == columns + 2 ? 1.0F : 0.0F;
				float outV = j == 0 ? -1.0F : j == rows + 2 ? 1.0F : 0.0F;
				float reach = over * (0.45F + 0.55F * smooth(seed + 5, (u + v) / 1.7F, 0.5F)) * lying[inner][middle];
				if (reach > 0.15F && h > 0.2F) {
					along[i][j] = u + outU * reach;
					across[i][j] = v + outV * reach;
					above[i][j] = h * 0.35F - reach * 0.9F;
				} else {
					along[i][j] = u;
					across[i][j] = v;
					above[i][j] = h - 0.02F;
				}
				lying[i][j] = lying[inner][middle];
			}
		}
	}

	/** One corner of the snow, turned the way it slopes there. */
	private void point(int i, int j, int columns, int rows) {
		int left = Math.max(i - 1, 0);
		int right = Math.min(i + 1, columns + 2);
		int back = Math.max(j - 1, 0);
		int front = Math.min(j + 1, rows + 2);
		float au = along[right][j] - along[left][j];
		float av = across[right][j] - across[left][j];
		float ah = above[right][j] - above[left][j];
		float bu = along[i][front] - along[i][back];
		float bv = across[i][front] - across[i][back];
		float bh = above[i][front] - above[i][back];
		float cu = av * bh - ah * bv;
		float cv = ah * bu - au * bh;
		float ch = au * bv - av * bu;
		if (ch < 0.0F) {
			cu = -cu;
			cv = -cv;
			ch = -ch;
		}
		float length = Mth.sqrt(cu * cu + cv * cv + ch * ch);
		if (length < 1.0E-5F) {
			cu = 0.0F;
			cv = 0.0F;
			ch = 1.0F;
			length = 1.0F;
		}
		float sx = (cu * ux + cv * vx + ch * nx) / length;
		float sy = (cu * uy + cv * vy + ch * ny) / length;
		float sz = (cu * uz + cv * vz + ch * nz) / length;
		float u = along[i][j] * DOT;
		float v = across[i][j] * DOT;
		at(u, v, lift + above[i][j] * DOT, u, v, sx, sy, sz);
	}

	/** Noise from 0 to 1 that changes smoothly between whole numbers. */
	private static float smooth(int seed, float u, float v) {
		int u0 = Mth.floor(u);
		int v0 = Mth.floor(v);
		float fu = u - u0;
		float fv = v - v0;
		fu = fu * fu * (3.0F - 2.0F * fu);
		fv = fv * fv * (3.0F - 2.0F * fv);
		float a = noise(seed, u0, v0);
		float b = noise(seed, u0 + 1, v0);
		float c = noise(seed, u0, v0 + 1);
		float e = noise(seed, u0 + 1, v0 + 1);
		return Mth.lerp(fv, Mth.lerp(fu, a, b), Mth.lerp(fu, c, e));
	}

	private static float noise(int seed, int u, int v) {
		int mixed = (seed * 73428767 ^ u * 912931 ^ v * 438289) * 1274126177;
		mixed ^= mixed >>> 15;
		mixed *= -2048144777;
		mixed ^= mixed >>> 13;
		return (mixed >>> 8 & 0xFFFF) / 65535.0F;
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
