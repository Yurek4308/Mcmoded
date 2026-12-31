package io.github.yurek4308.livingseasons.client;

import com.mojang.blaze3d.vertex.VertexConsumer;
import io.github.yurek4308.livingseasons.Climate;
import io.github.yurek4308.livingseasons.Noise;
import io.github.yurek4308.livingseasons.SeasonClock;
import io.github.yurek4308.livingseasons.SeasonConfig;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;

/**
 * The sky of a clear night of frost: the dry cold air lets through stars too faint to see on other nights, they twinkle, and the
 * pale band of the Milky Way crosses the sky. It turns with the stars of the game.
 */
public final class WinterStars {
	private static final RenderType STARS = SkyRenderer.skyType("livingseasons_winter_stars", true);
	private static final int COUNT = 1800;
	private static final float[] X = new float[COUNT];
	private static final float[] Y = new float[COUNT];
	private static final float[] Z = new float[COUNT];
	private static final float[] SIZE = new float[COUNT];
	private static final float[] LIGHT = new float[COUNT];
	private static final float[] TWINKLE = new float[COUNT];
	private static final int[] COLOR = new int[COUNT];
	private static final int BAND = 160;
	/** The pole of the Milky Way in the frame of the stars, and two directions in its plane. */
	private static final Vec3 POLE = new Vec3(0.35, 0.42, 0.84).normalize();
	private static final Vec3 ALONG = new Vec3(0.0, 1.0, 0.0).cross(POLE).normalize();
	private static final Vec3 ACROSS = POLE.cross(ALONG).normalize();
	private static float strength;
	private static float previous;

	static {
		RandomSource random = RandomSource.create(1606L);
		for (int i = 0; i < COUNT; i++) {
			Vec3 at;
			// A third of them crowd towards the band of the Milky Way.
			if (i % 3 == 0) {
				double around = random.nextDouble() * Mth.TWO_PI;
				double off = random.nextGaussian() * 0.12;
				at = ALONG.scale(Math.cos(around)).add(ACROSS.scale(Math.sin(around))).add(POLE.scale(off)).normalize();
			} else {
				at = new Vec3(random.nextGaussian(), random.nextGaussian(), random.nextGaussian()).normalize();
			}
			X[i] = (float) at.x;
			Y[i] = (float) at.y;
			Z[i] = (float) at.z;
			float faint = random.nextFloat();
			LIGHT[i] = 0.12F + 0.88F * faint * faint * faint;
			SIZE[i] = 0.0016F + 0.0022F * LIGHT[i] + random.nextFloat() * 0.0008F;
			TWINKLE[i] = 1.0F + random.nextFloat() * 3.0F;
			float hue = random.nextFloat();
			COLOR[i] = hue < 0.15F ? 0xFFE2C0 : hue < 0.35F ? 0xD8E4FF : 0xFFFFFF;
		}
	}

	private WinterStars() {
	}

	static void reset() {
		strength = 0.0F;
		previous = 0.0F;
	}

	/** From a light frost to twelve degrees below, the clearer and colder the more. */
	private static float wanted(ClientLevel level, BlockPos eye) {
		if (!SeasonConfig.get().winterStars || !SeasonClock.isRunning() || SeasonClock.weather().wet || SeasonClock.cloudiness() > 0.35F) {
			return 0.0F;
		}
		return Mth.clamp((-2.0F - Climate.outdoorTemperature(level, eye)) / 10.0F, 0.0F, 1.0F);
	}

	static void tick(ClientLevel level, BlockPos eye) {
		previous = strength;
		strength = Mth.approach(strength, wanted(level, eye), 0.01F);
	}

	/** How strongly the winter stars show now, for the photographs to tell. */
	public static float strength() {
		return strength;
	}

	/** Called while the world is drawn, with the camera in the origin. */
	static void render(MultiBufferSource.BufferSource buffers, ClientLevel level, float partialTick, float distance, float clear) {
		if (ShaderSupport.isActive()) {
			// Shader packs draw a sky of their own.
			return;
		}
		float night = Mth.clamp((level.getStarBrightness(partialTick) - 0.1F) * 2.5F, 0.0F, 1.0F) * (1.0F - level.getRainLevel(partialTick));
		float shown = Mth.lerp(partialTick, previous, strength) * clear * night;
		if (shown <= 0.01F) {
			return;
		}
		float angle = level.getSunAngle(partialTick);
		float time = (level.getGameTime() % 24000L + partialTick) / 20.0F;
		VertexConsumer out = buffers.getBuffer(STARS);
		milkyWay(out, angle, distance, shown);
		for (int i = 0; i < COUNT; i++) {
			Vec3 at = SunPath.toSky(angle, X[i], Y[i], Z[i]);
			if (at.y < -0.02) {
				continue;
			}
			// Low stars are dimmed by the thick air near the horizon, and twinkle more.
			float low = (float) Mth.clamp(at.y * 6.0 + 0.2, 0.0, 1.0);
			float twinkle = 0.78F + 0.22F * Mth.sin(time * TWINKLE[i] * (2.0F - low) + i * 1.7F);
			float alpha = shown * LIGHT[i] * twinkle * low * 0.9F;
			if (alpha < 0.02F) {
				continue;
			}
			star(out, at.scale(distance), SIZE[i] * distance, COLOR[i], alpha);
		}
		buffers.endBatch(STARS);
	}

	private static void star(VertexConsumer out, Vec3 centre, float size, int color, float alpha) {
		Vec3 facing = centre.normalize();
		Vec3 side = Math.abs(facing.y) > 0.95 ? new Vec3(1.0, 0.0, 0.0) : facing.cross(new Vec3(0.0, 1.0, 0.0)).normalize();
		Vec3 up = side.cross(facing).normalize();
		side = side.scale(size);
		up = up.scale(size);
		SkyRenderer.vertex(out, centre.subtract(side).subtract(up), color, alpha);
		SkyRenderer.vertex(out, centre.add(side).subtract(up), color, alpha);
		SkyRenderer.vertex(out, centre.add(side).add(up), color, alpha);
		SkyRenderer.vertex(out, centre.subtract(side).add(up), color, alpha);
	}

	/** A soft uneven band of light, brighter and wider in places, dark rifts across it. */
	private static void milkyWay(VertexConsumer out, float angle, float distance, float shown) {
		float[] across = {-0.16F, -0.05F, 0.05F, 0.16F};
		float[] bright = {0.0F, 1.0F, 1.0F, 0.0F};
		for (int i = 0; i < BAND; i++) {
			double a0 = Mth.TWO_PI * i / BAND;
			double a1 = Mth.TWO_PI * (i + 1) / BAND;
			float glow0 = glow(i);
			float glow1 = glow(i + 1);
			for (int j = 0; j < across.length - 1; j++) {
				point(out, angle, a0, across[j] * (0.7F + glow0 * 0.6F), distance, shown * bright[j] * glow0);
				point(out, angle, a1, across[j] * (0.7F + glow1 * 0.6F), distance, shown * bright[j] * glow1);
				point(out, angle, a1, across[j + 1] * (0.7F + glow1 * 0.6F), distance, shown * bright[j + 1] * glow1);
				point(out, angle, a0, across[j + 1] * (0.7F + glow0 * 0.6F), distance, shown * bright[j + 1] * glow0);
			}
		}
	}

	private static float glow(int i) {
		int step = Math.floorMod(i, BAND);
		float slow = Noise.smooth(step, 0, 12, 7);
		float rift = Noise.smooth(step, 3, 5, 11);
		return Mth.clamp(0.25F + 0.75F * slow - (rift > 0.7F ? (rift - 0.7F) * 2.0F : 0.0F), 0.0F, 1.0F);
	}

	private static void point(VertexConsumer out, float angle, double around, float off, float distance, float alpha) {
		Vec3 dir = ALONG.scale(Math.cos(around)).add(ACROSS.scale(Math.sin(around))).add(POLE.scale(off)).normalize();
		Vec3 at = SunPath.toSky(angle, (float) dir.x, (float) dir.y, (float) dir.z);
		float low = (float) Mth.clamp(at.y * 4.0 + 0.1, 0.0, 1.0);
		SkyRenderer.vertex(out, at.scale(distance), 0xC4D2F4, alpha * low * 0.16F);
	}
}
