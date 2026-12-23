package io.github.yurek4308.livingseasons.client;

import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.util.Mth;

import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;

/**
 * Builds snow up on flat faces, whatever they belong to, once the powder has made them white: a thin, grainy crust in
 * torn patches with the coat showing between them, thickest along the back, and on it here and there clumps that
 * have caught in the fur. Its ragged edge is where the snow sinks below the face, out of sight. Every corner gets the
 * slope of the snow around it, so that light runs smoothly over it.
 */
final class SnowHeap {
	private static final float DOT = 1.0F / 16.0F;
	/** Three floats for each corner, and three for the direction the face looks to. */
	private static final int FACE = 15;
	/** Narrower things are a head rather than a back, in dots. */
	private static final float HEAD = 7.0F;
	/** The snow is made of at most this many cells along each edge, two for each dot. */
	private static final int MOST = 32;
	/** Cells are half a dot wide where there is room. */
	private static final float CELL = 0.5F;
	/** At most this many clumps on one face. */
	private static final int CLUMPS = 30;
	/** The crust covers nearly everything at this much of the layer, and clumps come only after it. */
	private static final float CRUST_FIRST = 0.6F;
	/** The layer begins when this much snow has fallen, when the powder has made everything white. */
	private static final float BLANKET = 0.4F;
	/** And is whole from here on. */
	private static final float WHOLE = 0.75F;

	private float[] faces = new float[FACE * 16];
	/** How large a dot of the thing being covered is, in blocks: smaller on what the game draws smaller, such as things on the ground. */
	private float dot = DOT;
	private int count;
	/** How high the snow lies above each corner of the grid, in dots; below zero where there is none. */
	private final float[][] above = new float[MOST + 1][MOST + 1];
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
	/** Where the grid begins, before the face where it reaches past its edges, in blocks, and how wide its cells are, in dots. */
	private float ox;
	private float oz;
	private float stepU;
	private float stepV;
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
	private float clumpy;
	/** Whether faces too narrow for a heap get a ridge of snow along them instead, as the rim of a boat or the top edge of a thing does. */
	private boolean ridges;
	/** Places brushed or shaken bare, as SnowCover keeps them, and how many. */
	private float[] bare = new float[0];
	private int bareCount;
	private float driftU;
	private float driftV;
	private int light;
	private VertexConsumer out;
	/**
	 * Heights worked out before, for the same face of the same coat with as much snow. Bodies move every frame, but the snow on each
	 * face only changes when more falls, so most frames take it from here instead of working out all the noise again.
	 */
	private static final Map<Long, float[]> KNOWN = new HashMap<>();
	private static final int MOST_KNOWN = 1024;
	private int coat;
	private int bareHash;

	/** The four corners of the side that is being drawn: where they are, where on the picture, and where they look to. */
	private static final int CORNER = 8;
	private final float[] quad = new float[CORNER * 4];
	private int drawn;

	void clear() {
		count = 0;
	}

	void ridges(boolean on) {
		ridges = on;
	}

	/** Measures the snow in dots of the thing itself, as large as given in blocks, so that it fits a thing that is drawn smaller. */
	void unit(float scale) {
		dot = DOT * scale;
	}

	/** The bare places of the coat that is built next. */
	void bare(float[] places, int howMany) {
		// A coat that was never brushed has no list at all.
		bare = places == null ? new float[0] : places;
		bareCount = places == null ? 0 : howMany;
	}

	/** How bare a place is, from 0 to 1, by where it lies on the face, from 0 to 1 each way. */
	private float cleared(float a, float b) {
		float most = 0.0F;
		for (int i = 0; i < bareCount; i++) {
			float du = a - bare[i * 4];
			float dv = b - bare[i * 4 + 1];
			float wide = bare[i * 4 + 2];
			float far = Mth.sqrt(du * du + dv * dv) / wide;
			if (far < 1.0F) {
				// A soft edge, and ragged.
				float edge = Mth.clamp((1.0F - far) / 0.35F, 0.0F, 1.0F);
				most = Math.max(most, edge * edge * (3.0F - 2.0F * edge) * bare[i * 4 + 3]);
			}
		}
		return most;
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
		coat = seed;
		bareHash = bare == null ? 0 : Arrays.hashCode(Arrays.copyOf(bare, Math.min(bare.length, bareCount * 4)));
		patchSize = 1.8F + 1.8F * noise(seed, 1, 0);
		lumpSize = 0.7F + 0.5F * noise(seed, 2, 0);
		thickness = 0.7F + 0.6F * noise(seed, 3, 0);
		ragged = 0.55F + 1.1F * noise(seed, 4, 0);
		early = (noise(seed, 5, 0) - 0.5F) * 0.24F;
		spine = 0.2F + 0.4F * noise(seed, 8, 0);
		clumpy = 0.5F + noise(seed, 9, 0);
		float wind = noise(seed, 6, 0) * Mth.TWO_PI;
		float blown = 0.1F + 0.4F * noise(seed, 7, 0);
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
			if (flat <= 0.0F || narrow < smallest * dot && (!ridges || narrow < 0.25F * dot)) {
				continue;
			}
			ux /= wide;
			uy /= wide;
			uz /= wide;
			vx /= deep;
			vy /= deep;
			vz /= deep;
			// Wool is much thinner on a head than on a back.
			float most = narrow < HEAD * dot ? Math.min(lift, 0.6F) : lift;
			if (narrow < smallest * dot) {
				ridge(wide, deep, amount * flat, most * dot, seed * 31 + face * 7);
			} else {
				heap(wide, deep, narrow, amount * flat, Math.min(grow, lift > 0.0F ? most + 0.15F : grow) * dot, most * dot, seed * 31 + face * 7);
			}
		}
	}

	private void heap(float wide, float deep, float narrow, float amount, float grow, float raised, int seed) {
		float blanket = Mth.clamp((amount - BLANKET - early) / (WHOLE - BLANKET), 0.0F, 1.0F);
		if (blanket <= 0.0F) {
			return;
		}
		// On wool and on armour the snow lies above the body and reaches past its edges, as far as what is worn does.
		boolean worn = grow >= 0.95F * dot;
		float over = raised > 0.0F || worn ? grow : 0.0F;
		lift = worn && raised <= 0.0F ? 1.05F * dot : raised;
		ox = -over;
		oz = -over;
		float w = (wide + over * 2.0F) / dot;
		float d = (deep + over * 2.0F) / dot;
		int columns = Mth.clamp(Math.round(w / CELL), 3, MOST);
		int rows = Mth.clamp(Math.round(d / CELL), 3, MOST);
		stepU = w / columns;
		stepV = d / rows;
		// Heads and shoulders hold less than a back.
		float holds = narrow < HEAD * dot ? 0.75F : 1.0F;
		boolean longways = w >= d;
		long key = key(seed, columns, rows, blanket, w, d, holds < 1.0F ? 1 : 0);
		if (!recall(key, columns, rows)) {
			heights(columns, rows, w, d, blanket, holds, longways, seed);
			remember(key, columns, rows);
		}
		draw(columns, rows);
	}

	private void heights(int columns, int rows, float w, float d, float blanket, float holds, boolean longways, int seed) {
		for (int i = 0; i <= columns; i++) {
			for (int j = 0; j <= rows; j++) {
				float u = i * stepU;
				float v = j * stepV;
				float edge = Math.min(Math.min(u, w - u), Math.min(v, d - v));
				float patches = smooth(seed, u / patchSize, v / patchSize) * 0.6F + smooth(seed + 9, u / (patchSize * 0.45F), v / (patchSize * 0.45F)) * 0.4F;
				// Thickest along the middle of the back, as the warm flanks melt it.
				float middle = 1.0F - Math.abs((longways ? v / d : u / w) - 0.5F) * 2.0F;
				float drift = (u / w - 0.5F) * driftU + (v / d - 0.5F) * driftV;
				float rolls = Math.max(0.0F, 1.0F - edge / 1.4F) * 0.3F * ragged;
				// The patches spread until nearly all of it is white, before any clump comes.
				float spread = Math.min(1.0F, blanket / CRUST_FIRST);
				float there = Mth.clamp((patches + spine * middle + drift - rolls - 1.15F * (1.0F - spread) + 0.12F * spread) / 0.08F, 0.0F, 1.0F);
				there *= 1.0F - cleared(u / w, v / d) * (0.8F + 0.4F * smooth(seed + 13, u / 0.8F, v / 0.8F));
				float grain = smooth(seed + 1, u / lumpSize, v / lumpSize);
				// Thin at first, and thicker and more grainy as more falls.
				float crust = (0.22F + 0.33F * grain * blanket) * thickness * holds * (0.4F + 0.6F * blanket);
				// Rises out of the face bit by bit as snow comes, and sinks back into it as it melts, never all at once.
				above[i][j] = Mth.lerp(there, -0.3F, crust);
			}
		}
		clumps(columns, rows, w, d, blanket, holds, longways, seed);
	}

	private void draw(int columns, int rows) {
		for (int i = 0; i < columns; i++) {
			for (int j = 0; j < rows; j++) {
				if (Math.max(Math.max(above[i][j], above[i + 1][j]), Math.max(above[i + 1][j + 1], above[i][j + 1])) <= 0.0F) {
					continue;
				}
				point(i, j, columns, rows);
				point(i, j + 1, columns, rows);
				point(i + 1, j + 1, columns, rows);
				point(i + 1, j, columns, rows);
			}
		}
	}

	private long key(int seed, int columns, int rows, float blanket, float w, float d, int kind) {
		long key = seed * 0x9E3779B97F4A7C15L;
		key = (key ^ coat) * 0xC2B2AE3D27D4EB4FL;
		key = (key ^ bareHash) * 0x165667B19E3779F9L;
		key = (key ^ Math.round(blanket * 96.0F)) * 0x9E3779B97F4A7C15L;
		key = (key ^ (columns << 8 | rows) ^ (long) Math.round(w * 8.0F) << 20 ^ (long) Math.round(d * 8.0F) << 36) * 0xC2B2AE3D27D4EB4FL;
		return key ^ kind;
	}

	private boolean recall(long key, int columns, int rows) {
		float[] known = KNOWN.get(key);
		if (known == null || known.length != (columns + 1) * (rows + 1)) {
			return false;
		}
		for (int i = 0; i <= columns; i++) {
			System.arraycopy(known, i * (rows + 1), above[i], 0, rows + 1);
		}
		return true;
	}

	private void remember(long key, int columns, int rows) {
		if (KNOWN.size() >= MOST_KNOWN) {
			KNOWN.clear();
		}
		float[] known = new float[(columns + 1) * (rows + 1)];
		for (int i = 0; i <= columns; i++) {
			System.arraycopy(above[i], 0, known, i * (rows + 1), rows + 1);
		}
		KNOWN.put(key, known);
	}

	/**
	 * A ridge of snow along a narrow face, as on the rim of a boat or the top edge of a sword: rounded, a little wider than the edge,
	 * so that it hangs over it on both sides, uneven along it, round at its ends, and broken where little has fallen yet.
	 */
	private void ridge(float wide, float deep, float amount, float raised, int seed) {
		float blanket = Mth.clamp((amount - BLANKET - early) / (WHOLE - BLANKET), 0.0F, 1.0F);
		if (blanket <= 0.0F) {
			return;
		}
		lift = raised;
		boolean longways = wide >= deep;
		float edge = Math.min(wide, deep);
		// It hangs over each side a little, more as more falls, and reaches past both ends just as far,
		// so that the snow on the steps of a slanting edge runs into one band.
		float over = Math.min(0.5F * dot, edge * (0.12F + 0.18F * blanket));
		ox = -over;
		oz = -over;
		float w = (wide + over * 2.0F) / dot;
		float d = (deep + over * 2.0F) / dot;
		float length = longways ? w : d;
		float across = longways ? d : w;
		int cells = Mth.clamp(Math.round(length / CELL), 2, MOST);
		int columns = longways ? cells : 4;
		int rows = longways ? 4 : cells;
		stepU = w / columns;
		stepV = d / rows;
		float spread = Math.min(1.0F, blanket / CRUST_FIRST);
		// A narrow edge holds a lower ridge than a broad one, and never one higher than about half as wide.
		float top = Math.min((0.3F + 0.55F * blanket) * Math.min(1.0F, across * 0.7F + 0.35F) * thickness, across * 0.55F);
		// How far from an end it is rounded off: half of how wide it is, or less on a short edge.
		float rounding = Math.min(across * 0.5F, length * 0.5F);
		long key = key(seed, columns, rows, blanket, w, d, 2);
		if (recall(key, columns, rows)) {
			draw(columns, rows);
			return;
		}
		for (int i = 0; i <= columns; i++) {
			for (int j = 0; j <= rows; j++) {
				float a = longways ? i * stepU : j * stepV;
				float b = (longways ? j * stepV : i * stepU) / across;
				float there = Mth.clamp((smooth(seed, a / 2.5F, 0.5F) * 0.7F + smooth(seed + 9, a / 1.1F, 3.5F) * 0.3F - 1.0F + 0.95F * spread) / 0.1F, 0.0F, 1.0F);
				there *= 1.0F - cleared(longways ? a / length : b, longways ? b : a / length);
				// Round across, and round at both ends, like a roll of snow; just below the edge where it hangs over.
				float side = 1.0F - (2.0F * b - 1.0F) * (2.0F * b - 1.0F);
				float end = 1.0F - Mth.clamp(Math.min(a, length - a) / rounding, 0.0F, 1.0F);
				float round = side * (1.0F - end * end);
				float h = top * (float) Math.pow(round, 0.6F) * (0.8F + 0.4F * smooth(seed + 1, a / 0.9F, 7.5F)) - 0.12F;
				above[i][j] = Mth.lerp(there, -0.3F, h);
			}
		}
		remember(key, columns, rows);
		draw(columns, rows);
	}

	/** Clumps that have caught in the fur, more of them as more snow falls, most along the middle of the back. */
	private void clumps(int columns, int rows, float w, float d, float blanket, float holds, boolean longways, int seed) {
		int count = Math.min(CLUMPS, Math.round(w * d / 7.0F * clumpy));
		for (int k = 0; k < count; k++) {
			// First only the crust; then each clump grows from nothing once its time has come.
			float grown = Mth.clamp((Math.max(0.0F, blanket - CRUST_FIRST) / (1.0F - CRUST_FIRST) * 1.15F - noise(seed + 17, k, 1)) / 0.25F, 0.0F, 1.0F);
			if (grown <= 0.0F) {
				continue;
			}
			// Along the face anywhere, across it mostly near the middle.
			float along = noise(seed + 17, k, 2);
			float across = 0.5F + (noise(seed + 17, k, 3) + noise(seed + 17, k, 4) + noise(seed + 17, k, 5) - 1.5F) * 0.55F;
			float cu = (longways ? along : across) * w;
			float cv = (longways ? across : along) * d;
			grown *= 1.0F - cleared(cu / w, cv / d);
			if (grown <= 0.0F) {
				continue;
			}
			float radius = (0.8F + 1.2F * noise(seed + 17, k, 6)) * (holds < 1.0F ? 0.7F : 1.0F) * (0.45F + 0.55F * grown);
			float top = (0.6F + 0.8F * noise(seed + 17, k, 7)) * thickness * holds * (0.6F + 0.4F * blanket) * grown;
			int fromI = Math.max(0, Mth.floor((cu - radius) / stepU));
			int toI = Math.min(columns, Mth.ceil((cu + radius) / stepU));
			int fromJ = Math.max(0, Mth.floor((cv - radius) / stepV));
			int toJ = Math.min(rows, Mth.ceil((cv + radius) / stepV));
			for (int i = fromI; i <= toI; i++) {
				for (int j = fromJ; j <= toJ; j++) {
					float du = i * stepU - cu;
					float dv = j * stepV - cv;
					float far = (du * du + dv * dv) / (radius * radius);
					if (far < 1.0F) {
						// Below the face while it is still small, so that it comes up out of it.
						float h = top * Mth.sqrt(1.0F - far) + 0.12F * grown * (smooth(seed + 3, i * stepU / 0.7F, j * stepV / 0.7F) - 0.5F) - 0.3F * (1.0F - grown);
						above[i][j] = Math.max(above[i][j], h * 0.85F);
					}
				}
			}
		}
	}

	/** One corner of the snow, turned the way it slopes there. */
	private void point(int i, int j, int columns, int rows) {
		int left = Math.max(i - 1, 0);
		int right = Math.min(i + 1, columns);
		int back = Math.max(j - 1, 0);
		int front = Math.min(j + 1, rows);
		// How much it rises along the face and across it, dots for each dot.
		float du = (above[right][j] - above[left][j]) / ((right - left) * stepU);
		float dv = (above[i][front] - above[i][back]) / ((front - back) * stepV);
		float sx = nx - du * ux - dv * vx;
		float sy = ny - du * uy - dv * vy;
		float sz = nz - du * uz - dv * vz;
		float length = Mth.sqrt(sx * sx + sy * sy + sz * sz);
		float u = ox + i * stepU * dot;
		float v = oz + j * stepV * dot;
		at(u, v, lift + above[i][j] * dot, u, v, sx / length, sy / length, sz / length);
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
