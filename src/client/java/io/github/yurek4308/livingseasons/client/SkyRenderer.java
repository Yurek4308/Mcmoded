package io.github.yurek4308.livingseasons.client;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import io.github.yurek4308.livingseasons.Noise;
import io.github.yurek4308.livingseasons.SeasonClock;
import io.github.yurek4308.livingseasons.SkyShow;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/** Draws rainbows and northern lights. */
final class SkyRenderer {
	private static final RenderType RAINBOW = skyType("livingseasons_rainbow", false);
	private static final RenderType AURORA = skyType("livingseasons_aurora", true);

	/** From the inner edge to the outer one. The edges fade out. */
	private static final int[] BOW = {0x5A2CA0, 0x6A3CC8, 0x3F5BE0, 0x2FB4E8, 0x3CD26A, 0xD8E83C, 0xFFB42E, 0xFF5A2A, 0xE0201C};
	private static final float[] BOW_ALPHA = {0.0F, 0.55F, 0.8F, 0.9F, 0.95F, 1.0F, 1.0F, 0.8F, 0.0F};
	private static final int BOW_SEGMENTS = 72;

	private static final int CURTAINS = 4;
	private static final int FOLDS = 90;
	private static final float[] CURTAIN_HEIGHT = {0.0F, 0.06F, 0.22F, 0.5F, 1.0F};
	private static final int[] CURTAIN_COLOR = {0x7CFFB0, 0x4CFF9A, 0x2EE6A8, 0x6A5CFF, 0xB03CE0};
	private static final float[] CURTAIN_ALPHA = {0.0F, 0.85F, 0.55F, 0.22F, 0.0F};

	private static float rainbow;
	private static float previousRainbow;
	private static float aurora;
	private static float previousAurora;

	private SkyRenderer() {
	}

	static RenderType skyType(String name, boolean glowing) {
		return RenderType.create(name, DefaultVertexFormat.POSITION_COLOR, VertexFormat.Mode.QUADS, 1536, false, true,
				RenderType.CompositeState.builder()
						.setShaderState(RenderStateShard.RENDERTYPE_LIGHTNING_SHADER)
						.setTransparencyState(glowing ? RenderStateShard.LIGHTNING_TRANSPARENCY : RenderStateShard.TRANSLUCENT_TRANSPARENCY)
						.setCullState(RenderStateShard.NO_CULL)
						.setWriteMaskState(RenderStateShard.COLOR_WRITE)
						.createCompositeState(false));
	}

	static void reset() {
		rainbow = 0.0F;
		previousRainbow = 0.0F;
		aurora = 0.0F;
		previousAurora = 0.0F;
	}

	static void tick(ClientLevel level) {
		boolean here = level.dimension() == Level.OVERWORLD && SeasonClock.isRunning();
		previousRainbow = rainbow;
		previousAurora = aurora;
		rainbow = Mth.approach(rainbow, here && SeasonClock.sky() == SkyShow.RAINBOW ? 1.0F : 0.0F, 0.008F);
		aurora = Mth.approach(aurora, here && SeasonClock.sky() == SkyShow.AURORA ? 1.0F : 0.0F, 0.006F);
	}

	/** Called while the world is drawn, with the camera in the origin. */
	static void render(Minecraft client, ClientLevel level, float partialTick) {
		float bow = Mth.lerp(partialTick, previousRainbow, rainbow) * (1.0F - ClientWeather.fog(partialTick));
		float lights = Mth.lerp(partialTick, previousAurora, aurora) * (1.0F - ClientWeather.fog(partialTick));
		// Near enough that the fog at the edge of the view does not swallow it.
		float distance = Mth.clamp(client.options.getEffectiveRenderDistance() * 16 * 0.74F, 40.0F, 260.0F);
		MultiBufferSource.BufferSource buffers = client.renderBuffers().bufferSource();
		WinterStars.render(buffers, level, partialTick, distance * 0.98F, 1.0F - ClientWeather.fog(partialTick));
		LightPillars.render(buffers, client.gameRenderer.getMainCamera().getPosition(), partialTick, 1.0F - ClientWeather.fog(partialTick));
		if (bow > 0.0F) {
			drawRainbow(buffers.getBuffer(RAINBOW), level.getSunAngle(partialTick), distance, bow);
			buffers.endBatch(RAINBOW);
		}
		if (PhaseDetails.hasShootingStars() && level.getStarBrightness(partialTick) > 0.2F) {
			drawShootingStar(buffers.getBuffer(AURORA), level.getGameTime() + partialTick, distance * 1.1F);
			buffers.endBatch(AURORA);
		}
		lights *= Mth.clamp(level.getStarBrightness(partialTick) * 2.2F, 0.0F, 1.0F);
		if (lights > 0.0F) {
			drawAurora(buffers.getBuffer(AURORA), CURTAIN_COLOR, 1.0F, (level.getGameTime() % 240000L + partialTick) / 20.0F, distance, lights);
			buffers.endBatch(AURORA);
		}
		WinterSky.render(buffers, level, partialTick, distance * 0.97F, 1.0F - ClientWeather.fog(partialTick));
		DryStorm.render(buffers, partialTick, distance * 0.99F, 1.0F - ClientWeather.fog(partialTick));
	}

	/** A bow stands opposite the sun, and the lower the sun, the higher the bow. */
	private static void drawRainbow(VertexConsumer buffer, float sunAngle, float distance, float strength) {
		float away = Mth.sin(sunAngle) >= 0.0F ? 1.0F : -1.0F;
		float sunHeight = (float) Math.asin(Mth.clamp(Mth.cos(sunAngle), -1.0F, 1.0F)) * Mth.RAD_TO_DEG;
		float sink = Mth.clamp(sunHeight, 4.0F, 20.0F) * Mth.DEG_TO_RAD;
		Vec3 axis = new Vec3(away * Mth.cos(sink), -Mth.sin(sink), 0.0);
		Vec3 right = new Vec3(0.0, 0.0, 1.0);
		Vec3 up = new Vec3(away * Mth.sin(sink), Mth.cos(sink), 0.0);
		ring(buffer, axis, right, up, 37.5F, 42.5F, false, distance, 0.36F * strength);
		ring(buffer, axis, right, up, 49.5F, 55.5F, true, distance, 0.10F * strength);
	}

	private static void ring(VertexConsumer buffer, Vec3 axis, Vec3 right, Vec3 up, float inner, float outer, boolean mirrored,
			float distance, float alpha) {
		int bands = BOW.length - 1;
		for (int segment = 0; segment < BOW_SEGMENTS; segment++) {
			float from = Mth.PI * (segment / (float) BOW_SEGMENTS * 1.3F - 0.15F);
			float to = Mth.PI * ((segment + 1) / (float) BOW_SEGMENTS * 1.3F - 0.15F);
			for (int band = 0; band < bands; band++) {
				float near = Mth.lerp(band / (float) bands, inner, outer);
				float far = Mth.lerp((band + 1) / (float) bands, inner, outer);
				bowPoint(buffer, axis, right, up, near, from, band, mirrored, distance, alpha);
				bowPoint(buffer, axis, right, up, far, from, band + 1, mirrored, distance, alpha);
				bowPoint(buffer, axis, right, up, far, to, band + 1, mirrored, distance, alpha);
				bowPoint(buffer, axis, right, up, near, to, band, mirrored, distance, alpha);
			}
		}
	}

	private static void bowPoint(VertexConsumer buffer, Vec3 axis, Vec3 right, Vec3 up, float degrees, float around, int color,
			boolean mirrored, float distance, float alpha) {
		float angle = degrees * Mth.DEG_TO_RAD;
		double ring = Mth.sin(angle) * distance;
		Vec3 point = axis.scale(Mth.cos(angle) * distance).add(right.scale(Mth.cos(around) * ring)).add(up.scale(Mth.sin(around) * ring));
		int index = mirrored ? BOW.length - 1 - color : color;
		// The feet of the bow melt into the ground.
		float foot = Mth.clamp((float) (point.y / distance) * 5.0F + 0.5F, 0.0F, 1.0F);
		vertex(buffer, point, BOW[index], BOW_ALPHA[index] * alpha * foot);
	}

	/** Every few seconds a short bright line somewhere in the sky. */
	private static void drawShootingStar(VertexConsumer buffer, float time, float distance) {
		int number = (int) (time / 130.0F);
		float now = time - number * 130.0F - 100.0F * Noise.at(number, 1, 0);
		if (now < 0.0F || now > 16.0F) {
			return;
		}
		float azimuth = Mth.TWO_PI * Noise.at(number, 2, 0);
		float height = 0.5F + 0.7F * Noise.at(number, 3, 0);
		float course = (Noise.at(number, 4, 0) - 0.5F) * 0.5F;
		float head = now / 16.0F;
		float bright = Mth.sin(Mth.PI * head);
		for (int i = 0; i < 8; i++) {
			Vec3 a = onSky(azimuth + course * (head - i * 0.05F), height - 0.28F * (head - i * 0.05F), distance);
			Vec3 b = onSky(azimuth + course * (head - (i + 1) * 0.05F), height - 0.28F * (head - (i + 1) * 0.05F), distance);
			Vec3 across = a.cross(b).normalize().scale(distance * 0.0016F * (1.0F - i / 9.0F));
			float near = bright * (1.0F - i / 8.0F);
			float far = bright * (1.0F - (i + 1) / 8.0F);
			vertex(buffer, a.add(across), 0xE8F2FF, near);
			vertex(buffer, b.add(across), 0xC8DCFF, far);
			vertex(buffer, b.subtract(across), 0xC8DCFF, far);
			vertex(buffer, a.subtract(across), 0xE8F2FF, near);
		}
	}

	static Vec3 onSky(float azimuth, float height, float distance) {
		return new Vec3(Mth.sin(azimuth) * Mth.cos(height), Mth.sin(height), Mth.cos(azimuth) * Mth.cos(height)).scale(distance);
	}

	/** Curtains of light that wave in the northern sky, or in the southern one if the side is -1. */
	static void drawAurora(VertexConsumer buffer, int[] colors, float side, float time, float distance, float strength) {
		for (int curtain = 0; curtain < CURTAINS; curtain++) {
			float spread = 1.05F + 0.12F * curtain;
			float far = distance * (0.98F - 0.13F * curtain);
			float low = distance * (0.28F + 0.16F * curtain);
			float tall = distance * (0.46F - 0.04F * curtain);
			float dim = strength * (0.8F - 0.12F * curtain) * (0.75F + 0.25F * Mth.sin(time * 0.11F + curtain * 2.1F));
			for (int fold = 0; fold < FOLDS; fold++) {
				float a = fold / (float) FOLDS;
				float b = (fold + 1) / (float) FOLDS;
				for (int step = 0; step < CURTAIN_HEIGHT.length - 1; step++) {
					curtainPoint(buffer, colors, side, curtain, a, step, time, spread, far, low, tall, dim);
					curtainPoint(buffer, colors, side, curtain, b, step, time, spread, far, low, tall, dim);
					curtainPoint(buffer, colors, side, curtain, b, step + 1, time, spread, far, low, tall, dim);
					curtainPoint(buffer, colors, side, curtain, a, step + 1, time, spread, far, low, tall, dim);
				}
			}
		}
	}

	private static void curtainPoint(VertexConsumer buffer, int[] colors, float side, int curtain, float along, int step, float time, float spread,
			float far, float low, float tall, float strength) {
		float seed = curtain * 7.3F;
		float wave = Mth.sin(along * 9.0F + time * 0.16F + seed) * 0.09F + Mth.sin(along * 23.0F - time * 0.23F + seed * 2.0F) * 0.035F;
		float direction = (along * 2.0F - 1.0F) * spread + 0.25F * Mth.sin(seed) + wave;
		float depth = far * (1.0F - 0.16F * (0.5F + 0.5F * Mth.sin(along * 14.0F + time * 0.19F + seed * 1.7F)));
		// Bright rays wander along the curtain.
		float rays = 0.45F + 0.3F * Mth.sin(along * 61.0F + time * 0.9F + seed) + 0.25F * Mth.sin(along * 143.0F - time * 1.4F + seed * 3.0F);
		float height = CURTAIN_HEIGHT[step];
		float y = low + 0.05F * far * Mth.sin(along * 6.0F + time * 0.13F + seed) + tall * height * (0.65F + 0.5F * rays);
		// The curtain leans over a little towards the top, as it follows the magnetic field.
		double lean = 1.0 - 0.10 * height;
		Vec3 point = new Vec3(Mth.sin(direction) * depth * lean, y, -Mth.cos(direction) * depth * lean * side);
		float ends = Mth.clamp(Math.min(along, 1.0F - along) * 5.0F, 0.0F, 1.0F);
		vertex(buffer, point, colors[step], CURTAIN_ALPHA[step] * strength * ends * Mth.clamp(0.35F + rays, 0.1F, 1.0F));
	}

	static void vertex(VertexConsumer buffer, Vec3 point, int color, float alpha) {
		buffer.addVertex((float) point.x, (float) point.y, (float) point.z)
				.setColor((color >> 16 & 255) / 255.0F, (color >> 8 & 255) / 255.0F, (color & 255) / 255.0F, Mth.clamp(alpha, 0.0F, 1.0F));
	}
}
