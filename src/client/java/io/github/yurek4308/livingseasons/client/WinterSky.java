package io.github.yurek4308.livingseasons.client;

import com.mojang.blaze3d.vertex.VertexConsumer;
import io.github.yurek4308.livingseasons.Climate;
import io.github.yurek4308.livingseasons.SeasonClock;
import io.github.yurek4308.livingseasons.WonderBlocks;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;

/**
 * What ice in the air does to the light on a day of hard frost: a ring around the sun or the moon, 22 degrees wide, red on its inside,
 * with a bright "false sun" on either side of a low sun, and glittering dust that floats in the still air.
 */
final class WinterSky {
	private static final RenderType HALO = SkyRenderer.skyType("livingseasons_halo", true);
	private static final float RING = 22.0F;
	private static final int SEGMENTS = 96;
	/** From the inside of the ring outwards: degrees from the sun, colour and how bright. */
	private static final float[] AT = {20.6F, 21.6F, 22.4F, 23.4F, 25.5F, 28.5F};
	private static final int[] COLOR = {0xFF9070, 0xFFB088, 0xFFF2E0, 0xF4F8FF, 0xE8F0FF, 0xE8F0FF};
	private static final float[] ALPHA = {0.0F, 0.5F, 0.62F, 0.4F, 0.12F, 0.0F};
	private static final int DUST_REACH = 7;

	private static float strength;
	private static float previous;

	private WinterSky() {
	}

	static void reset() {
		strength = 0.0F;
		previous = 0.0F;
	}

	/** How much ice is in the air: none above eight degrees of frost, a ring at its brightest below twenty. Clouds and snow hide it. */
	private static float wanted(ClientLevel level, BlockPos eye) {
		if (!SeasonClock.isRunning() || SeasonClock.weather().wet || SeasonClock.cloudiness() > 0.6F) {
			return 0.0F;
		}
		float frost = Climate.outdoorTemperature(level, eye);
		return Mth.clamp((-8.0F - frost) / 12.0F, 0.0F, 1.0F);
	}

	static void tick(ClientLevel level, BlockPos eye, boolean outside) {
		previous = strength;
		strength = Mth.approach(strength, wanted(level, eye), 0.004F);
		RandomSource random = level.getRandom();
		// Diamond dust: tiny crystals that only glitter where the sun catches them, and only in calm air.
		boolean sunny = Mth.cos(level.getSunAngle(1.0F)) > 0.05F;
		if (outside && sunny && strength > 0.3F && SeasonClock.windStrength() < 0.35F) {
			int dust = Math.round(strength * 4.0F * ParticleBudget.share());
			for (int i = 0; i < dust; i++) {
				double x = eye.getX() + 0.5 + (random.nextDouble() - 0.5) * DUST_REACH * 2;
				double y = eye.getY() + (random.nextDouble() - 0.3) * DUST_REACH;
				double z = eye.getZ() + 0.5 + (random.nextDouble() - 0.5) * DUST_REACH * 2;
				if (level.getBlockState(BlockPos.containing(x, y, z)).isAir()) {
					level.addParticle(WonderBlocks.GLITTER_PARTICLE, x, y, z, (random.nextDouble() - 0.5) * 0.004, -0.003, (random.nextDouble() - 0.5) * 0.004);
				}
			}
		}
	}

	/** Called while the world is drawn, with the camera in the origin. */
	static void render(MultiBufferSource.BufferSource buffers, ClientLevel level, float partialTick, float distance, float clear) {
		// Shader packs draw the shader of lightning as one flat bright colour, so with a pack the ring goes the way of the other glows, which keeps its soft edges.
		float shown = Mth.lerp(partialTick, previous, strength) * clear * (ShaderSupport.isActive() ? 0.7F : 1.0F);
		if (shown <= 0.01F) {
			return;
		}
		float angle = level.getSunAngle(partialTick);
		float sunHeight = Mth.cos(angle);
		VertexConsumer out = Glow.buffer(buffers, HALO);
		if (sunHeight > -0.05F) {
			float low = Mth.clamp(sunHeight * 1.2F + 0.1F, 0.0F, 1.0F);
			ring(out, angle, 1.0F, distance, shown * low);
			// The false suns only stand beside a low sun.
			float beside = shown * Mth.clamp(1.0F - (sunHeight - 0.15F) / 0.45F, 0.0F, 1.0F) * low;
			if (beside > 0.01F) {
				falseSun(out, angle, 1.0F, distance, beside);
				falseSun(out, angle, -1.0F, distance, beside);
			}
		} else if (level.getMoonBrightness() > 0.4F) {
			ring(out, angle, -1.0F, distance, shown * 0.45F * level.getMoonBrightness() * Mth.clamp(-sunHeight * 1.2F, 0.0F, 1.0F));
		}
		Glow.end(buffers, HALO);
	}

	/** @param sun 1 around the sun, -1 around the moon, which stands opposite */
	private static void ring(VertexConsumer out, float angle, float sun, float distance, float alpha) {
		for (int segment = 0; segment < SEGMENTS; segment++) {
			float from = Mth.TWO_PI * segment / SEGMENTS;
			float to = Mth.TWO_PI * (segment + 1) / SEGMENTS;
			for (int band = 0; band < AT.length - 1; band++) {
				point(out, angle, sun, AT[band], from, distance, COLOR[band], ALPHA[band] * alpha);
				point(out, angle, sun, AT[band + 1], from, distance, COLOR[band + 1], ALPHA[band + 1] * alpha);
				point(out, angle, sun, AT[band + 1], to, distance, COLOR[band + 1], ALPHA[band + 1] * alpha);
				point(out, angle, sun, AT[band], to, distance, COLOR[band], ALPHA[band] * alpha);
			}
		}
	}

	/** A bright spot on the ring at the height of the sun, red towards the sun and bluish white away from it, with a faint tail. */
	private static void falseSun(VertexConsumer out, float angle, float side, float distance, float alpha) {
		float[] away = {RING - 1.2F, RING - 0.2F, RING + 1.0F, RING + 4.0F};
		int[] colors = {0xFF8060, 0xFFD8A0, 0xFFFFFF, 0xE0ECFF};
		float[] bright = {0.0F, 1.0F, 0.85F, 0.0F};
		float[] up = {-1.6F, 0.0F, 1.6F};
		float[] upBright = {0.0F, 1.0F, 0.0F};
		for (int i = 0; i < away.length - 1; i++) {
			for (int j = 0; j < up.length - 1; j++) {
				spot(out, angle, side, away[i], up[j], distance, colors[i], bright[i] * upBright[j] * alpha);
				spot(out, angle, side, away[i + 1], up[j], distance, colors[i + 1], bright[i + 1] * upBright[j] * alpha);
				spot(out, angle, side, away[i + 1], up[j + 1], distance, colors[i + 1], bright[i + 1] * upBright[j + 1] * alpha);
				spot(out, angle, side, away[i], up[j + 1], distance, colors[i], bright[i] * upBright[j + 1] * alpha);
			}
		}
	}

	/** A point so many degrees from the sun, around it by the given angle, in the plane where the sun sits straight above. */
	private static void point(VertexConsumer out, float angle, float sun, float degrees, float around, float distance, int color, float alpha) {
		float off = degrees * Mth.DEG_TO_RAD;
		float ring = Mth.sin(off);
		Vec3 point = SunPath.toSky(angle, ring * Mth.cos(around), sun * Mth.cos(off), ring * Mth.sin(around)).scale(distance);
		SkyRenderer.vertex(out, point, color, alpha);
	}

	/** Beside the sun along the horizon, so many degrees away, and a little above or below. */
	private static void spot(VertexConsumer out, float angle, float side, float degrees, float above, float distance, int color, float alpha) {
		float off = degrees * Mth.DEG_TO_RAD;
		float lift = above * Mth.DEG_TO_RAD;
		Vec3 point = SunPath.toSky(angle, side * Mth.sin(off), Mth.cos(off) * Mth.cos(lift), Mth.sin(lift)).scale(distance);
		SkyRenderer.vertex(out, point, color, alpha);
	}
}
