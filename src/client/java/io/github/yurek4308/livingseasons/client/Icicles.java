package io.github.yurek4308.livingseasons.client;

import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.util.Mth;

import java.util.Arrays;

/**
 * Little icicles below the wool of a sheep in a hard frost. Takes the model as it is drawn, keeps the faces that look
 * down, and hangs icicles from them a little below the wool: each two crossed blades that narrow to a point.
 */
final class Icicles implements VertexConsumer {
	private static final float DOT = 1.0F / 16.0F;
	/** Three floats for each corner, and three for the direction the face looks to. */
	private static final int FACE = 15;
	private static final int MOST_ON_A_FACE = 12;
	private static final int ICE = 0xFF000000 | 0xCFE6FF;

	private float[] faces = new float[FACE * 16];
	private int count;
	private int corner;
	private float upwards = 1.0F;
	private VertexConsumer out;
	private int light;

	void clear(float up) {
		count = 0;
		corner = 0;
		upwards = up;
	}

	@Override
	public void addVertex(float x, float y, float z, int color, float u, float v, int overlay, int lightmap, float nx, float ny, float nz) {
		int at = corner;
		corner = corner + 1 & 3;
		if (ny * upwards > -0.78F) {
			return;
		}
		if (at == 0) {
			if ((count + 1) * FACE > faces.length) {
				faces = Arrays.copyOf(faces, faces.length * 2);
			}
			count++;
		} else if (count == 0) {
			return;
		}
		int base = (count - 1) * FACE;
		faces[base + at * 3] = x;
		faces[base + at * 3 + 1] = y;
		faces[base + at * 3 + 2] = z;
		faces[base + 12] = nx;
		faces[base + 13] = ny;
		faces[base + 14] = nz;
	}

	/**
	 * @param frost how frozen the wool is, 0 to 1: more and longer icicles
	 * @param below how far below the face the wool ends, in dots
	 */
	void build(VertexConsumer target, int lightmap, float frost, float below, int seed) {
		out = target;
		light = lightmap;
		float grown = Mth.clamp((frost - 0.25F) / 0.75F, 0.0F, 1.0F);
		if (grown <= 0.0F) {
			return;
		}
		for (int face = 0; face < count; face++) {
			int at = face * FACE;
			float x = faces[at];
			float y = faces[at + 1];
			float z = faces[at + 2];
			float ux = faces[at + 3] - x;
			float uy = faces[at + 4] - y;
			float uz = faces[at + 5] - z;
			float vx = faces[at + 9] - x;
			float vy = faces[at + 10] - y;
			float vz = faces[at + 11] - z;
			float nx = faces[at + 12];
			float ny = faces[at + 13];
			float nz = faces[at + 14];
			float wide = Mth.sqrt(ux * ux + uy * uy + uz * uz);
			float deep = Mth.sqrt(vx * vx + vy * vy + vz * vz);
			// Not under the feet: only the belly and the chin are broad enough.
			if (wide < 5.0F * DOT || deep < 5.0F * DOT) {
				continue;
			}
			int many = Math.min(MOST_ON_A_FACE, Math.round(wide * deep / (9.0F * DOT * DOT) * grown));
			for (int k = 0; k < many; k++) {
				float a = 0.1F + 0.8F * noise(seed + face * 13, k, 1);
				float b = 0.1F + 0.8F * noise(seed + face * 13, k, 2);
				float length = (1.0F + 2.2F * noise(seed + face * 13, k, 3)) * grown * DOT;
				float half = (0.3F + 0.2F * noise(seed + face * 13, k, 4)) * DOT;
				// The top of the icicle, just below the wool.
				float tx = x + ux * a + vx * b + nx * below * DOT;
				float ty = y + uy * a + vy * b + ny * below * DOT;
				float tz = z + uz * a + vz * b + nz * below * DOT;
				blade(tx, ty, tz, ux / wide * half, uy / wide * half, uz / wide * half, nx * length, ny * length, nz * length, vx / deep, vy / deep, vz / deep);
				blade(tx, ty, tz, vx / deep * half, vy / deep * half, vz / deep * half, nx * length, ny * length, nz * length, ux / wide, uy / wide, uz / wide);
			}
		}
	}

	/** A flat blade, as wide as twice the given side at the top and a point at the bottom, looking along the given way. */
	private void blade(float x, float y, float z, float sx, float sy, float sz, float dx, float dy, float dz, float lx, float ly, float lz) {
		vertex(x - sx, y - sy, z - sz, 0.0F, 0.0F, lx, ly, lz);
		vertex(x + sx, y + sy, z + sz, 0.1F, 0.0F, lx, ly, lz);
		vertex(x + dx + sx * 0.08F, y + dy + sy * 0.08F, z + dz + sz * 0.08F, 0.06F, 0.2F, lx, ly, lz);
		vertex(x + dx - sx * 0.08F, y + dy - sy * 0.08F, z + dz - sz * 0.08F, 0.04F, 0.2F, lx, ly, lz);
	}

	private void vertex(float x, float y, float z, float u, float v, float nx, float ny, float nz) {
		out.addVertex(x, y, z, ICE, u + 0.4F, v + 0.4F, SnowCover.UNHURT, light, nx, ny, nz);
	}

	private static float noise(int seed, int k, int salt) {
		int mixed = (seed * 73428767 ^ k * 912931 ^ salt * 438289) * 1274126177;
		mixed ^= mixed >>> 15;
		mixed *= -2048144777;
		mixed ^= mixed >>> 13;
		return (mixed >>> 8 & 0xFFFF) / 65535.0F;
	}

	@Override
	public VertexConsumer addVertex(float x, float y, float z) {
		return this;
	}

	@Override
	public VertexConsumer setColor(int red, int green, int blue, int alpha) {
		return this;
	}

	@Override
	public VertexConsumer setUv(float u, float v) {
		return this;
	}

	@Override
	public VertexConsumer setUv1(int u, int v) {
		return this;
	}

	@Override
	public VertexConsumer setUv2(int u, int v) {
		return this;
	}

	@Override
	public VertexConsumer setNormal(float x, float y, float z) {
		return this;
	}
}
