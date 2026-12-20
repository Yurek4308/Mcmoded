package io.github.yurek4308.livingseasons.client;

import com.mojang.blaze3d.vertex.VertexConsumer;
import io.github.yurek4308.livingseasons.Climate;
import io.github.yurek4308.livingseasons.Eclipse;
import io.github.yurek4308.livingseasons.Happening;
import io.github.yurek4308.livingseasons.Noise;
import io.github.yurek4308.livingseasons.SeasonClock;
import io.github.yurek4308.livingseasons.SeasonConfig;
import io.github.yurek4308.livingseasons.SeasonSounds;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/** The moon before the sun, the corona around it and a glow all along the horizon. Made of square dots, like the sun itself. */
final class EclipseSky {
	private static final RenderType SHADE = SkyRenderer.skyType("livingseasons_eclipse_shade", false);
	private static final RenderType GLOW = SkyRenderer.skyType("livingseasons_eclipse_glow", true);

	/** The sun of the game is a square of 60 at a distance of 100, with 32 dots to a side. */
	private static final float SUN_DISTANCE = 100.0F;
	private static final float DOT = 60.0F / 64.0F;
	private static final float MOON_RADIUS = 10.6F;
	/** How far the moon is away from the sun when they first touch. */
	private static final float MOON_WAY = 21.0F;
	private static final int CORONA_DOTS = 64;
	private static final float CORONA_RADIUS = CORONA_DOTS * DOT / 2.0F;
	private static final int[] CORONA_COLOR = {0xFFFFFF, 0xE6EEFF, 0xB9CCF6, 0x8FA6E4};
	private static final float[] CORONA = corona();
	private static final int HORIZON_PARTS = 40;
	private static final float[] HORIZON_HEIGHT = {-0.06F, 0.015F, 0.07F, 0.20F};
	private static final int[] HORIZON_COLOR = {0xFF7A30, 0xFF9A48, 0xE0708A, 0x5A4C9C};
	private static final float[] HORIZON_ALPHA = {0.0F, 0.34F, 0.20F, 0.0F};
	private static final float WARM_MONTHS = 0.55F;

	private static boolean hushed;
	/** Towards the sun, across its way and along it. */
	private static Vec3 towards = Vec3.ZERO;
	private static Vec3 beside = Vec3.ZERO;
	private static Vec3 along = Vec3.ZERO;

	private EclipseSky() {
	}

	static void reset() {
		hushed = false;
	}

	static void tick(Minecraft client, ClientLevel level) {
		SunPath.tick();
		boolean total = Eclipse.covered(level, 0.0F) >= 1.0F;
		if (total && !hushed) {
			Wonders.play(client, SeasonSounds.ECLIPSE, SoundSource.AMBIENT, 0.7F, 1.0F);
		}
		hushed = total;
	}

	/** Crickets take the darkness for a night, if it is the season for them. */
	static float crickets(ClientLevel level, BlockPos ear) {
		float year = SeasonClock.year();
		if (!SeasonConfig.get().crickets || year < WARM_MONTHS || year > 2.6F || ear.getY() < 50 || Climate.outdoorTemperature(level, ear) < 8.0F) {
			return 0.0F;
		}
		return Mth.clamp((Eclipse.darkness(level, 0.0F) - 0.4F) * 2.0F, 0.0F, 0.8F);
	}

	/** How bright each dot of the corona is: rays of different length that reach out from behind the moon. */
	private static float[] corona() {
		float[] light = new float[CORONA_DOTS * CORONA_DOTS];
		for (int row = 0; row < CORONA_DOTS; row++) {
			for (int column = 0; column < CORONA_DOTS; column++) {
				float x = (column + 0.5F) * DOT - CORONA_RADIUS;
				float z = (row + 0.5F) * DOT - CORONA_RADIUS;
				float radius = Mth.sqrt(x * x + z * z);
				if (radius < MOON_RADIUS * 0.8F || radius >= CORONA_RADIUS) {
					continue;
				}
				double around = Math.atan2(z, x);
				// Long rays left and right, shorter ones at the poles, as in a quiet year of the sun.
				double rays = 0.62 + 0.28 * Math.cos(2.0 * around) + 0.16 * Math.sin(7.0 * around + 0.7) + 0.12 * Math.sin(13.0 * around + 2.1)
						+ 0.10 * Math.sin(29.0 * around);
				double reach = MOON_RADIUS + (CORONA_RADIUS - MOON_RADIUS) * Mth.clamp(rays, 0.22, 1.0);
				double fade = Mth.clamp((reach - radius) / (reach - MOON_RADIUS), 0.0, 1.0);
				light[row * CORONA_DOTS + column] = (float) (fade * fade * 0.75 + 0.45 * Math.max(0.0, 1.0 - (radius - MOON_RADIUS) / 4.5));
			}
		}
		return light;
	}

	static void render(Minecraft client, ClientLevel level, float partialTick) {
		float covered = Eclipse.covered(level, partialTick);
		if (covered <= 0.0F) {
			return;
		}
		float darkness = Eclipse.darkness(level, partialTick);
		float distance = Mth.clamp(client.options.getEffectiveRenderDistance() * 16 * 0.74F, 40.0F, 260.0F);
		float sun = level.getSunAngle(partialTick);
		towards = SunPath.toSky(sun, 0.0F, 1.0F, 0.0F);
		beside = SunPath.toSky(sun, 1.0F, 0.0F, 0.0F);
		along = SunPath.toSky(sun, 0.0F, 0.0F, 1.0F);
		Vec3 sky = level.getSkyColor(client.gameRenderer.getMainCamera().getPosition(), partialTick);
		MultiBufferSource.BufferSource buffers = client.renderBuffers().bufferSource();
		float clear = 1.0F - ClientWeather.fog(partialTick);

		VertexConsumer shade = buffers.getBuffer(SHADE);
		// In the end nothing may be left of the sun and its glow.
		float gone = Mth.clamp((covered - 0.9F) / 0.1F, 0.0F, 1.0F) * clear;
		if (gone > 0.0F) {
			disc(shade, distance, 0.0F, CORONA_RADIUS, sky, gone, true);
		}
		float way = MOON_WAY * (1.0F - covered) * (Happening.ECLIPSE.isPassing(level) ? -1.0F : 1.0F);
		disc(shade, distance, way, MOON_RADIUS, sky.scale(1.0 - 0.75 * darkness), clear, false);
		buffers.endBatch(SHADE);

		VertexConsumer glow = buffers.getBuffer(GLOW);
		float shining = Mth.clamp((covered - 0.93F) / 0.07F, 0.0F, 1.0F) * clear;
		if (shining > 0.0F) {
			corona(glow, distance, way, level.getGameTime() + partialTick, shining);
			if (covered < 1.0F) {
				diamond(glow, distance, way, Mth.sin(Mth.PI * shining) * clear);
			}
		}
		if (darkness > 0.2F) {
			horizon(glow, distance, (darkness - 0.2F) * 1.25F * clear);
		}
		buffers.endBatch(GLOW);
	}

	/** A round patch of dots around a point beside the sun. */
	private static void disc(VertexConsumer buffer, float distance, float offset, float radius, Vec3 color, float alpha, boolean soft) {
		float size = DOT * 2.0F;
		int half = Mth.ceil(radius / size);
		int packed = Mth.floor(Mth.clamp(color.x, 0.0, 1.0) * 255.0) << 16 | Mth.floor(Mth.clamp(color.y, 0.0, 1.0) * 255.0) << 8
				| Mth.floor(Mth.clamp(color.z, 0.0, 1.0) * 255.0);
		for (int row = -half; row < half; row++) {
			float z = (row + 0.5F) * size;
			if (!soft) {
				// Whole rows that overlap a little, so that no light shines through between the dots.
				float reach = Math.round(Mth.sqrt(Math.max(0.0F, radius * radius - z * z)) / size) * size;
				SkyRenderer.vertex(buffer, at(distance, -reach, z + offset - size * 0.52F), packed, alpha);
				SkyRenderer.vertex(buffer, at(distance, -reach, z + offset + size * 0.52F), packed, alpha);
				SkyRenderer.vertex(buffer, at(distance, reach, z + offset + size * 0.52F), packed, alpha);
				SkyRenderer.vertex(buffer, at(distance, reach, z + offset - size * 0.52F), packed, alpha);
				continue;
			}
			for (int column = -half; column < half; column++) {
				float x = (column + 0.5F) * size;
				float away = Mth.sqrt(x * x + z * z) / radius;
				if (away < 1.0F) {
					dot(buffer, distance, x, z + offset, size, packed, alpha * Math.min(1.0F, (1.0F - away) * 3.0F));
				}
			}
		}
	}

	private static Vec3 at(float distance, float x, float z) {
		float scale = distance / SUN_DISTANCE;
		return towards.scale(distance).add(beside.scale(x * scale)).add(along.scale(z * scale));
	}

	private static void corona(VertexConsumer buffer, float distance, float way, float time, float strength) {
		for (int row = 0; row < CORONA_DOTS; row++) {
			for (int column = 0; column < CORONA_DOTS; column++) {
				float light = CORONA[row * CORONA_DOTS + column];
				if (light <= 0.02F) {
					continue;
				}
				float x = (column + 0.5F) * DOT - CORONA_RADIUS;
				float z = (row + 0.5F) * DOT - CORONA_RADIUS;
				float moon = z - way;
				if (x * x + moon * moon < MOON_RADIUS * MOON_RADIUS) {
					continue;
				}
				float shimmer = 0.9F + 0.1F * Mth.sin(time * 0.06F + 9.0F * Noise.at(column / 5, row / 5, 3));
				int tone = light > 0.75F ? 0 : light > 0.45F ? 1 : light > 0.2F ? 2 : 3;
				dot(buffer, distance, x, z, DOT, CORONA_COLOR[tone], Math.min(1.0F, light * 1.15F) * strength * shimmer);
			}
		}
	}

	/** The last and the first ray of the sun, at the edge of the moon. */
	private static void diamond(VertexConsumer buffer, float distance, float way, float strength) {
		float edge = way > 0.0F ? -MOON_RADIUS : MOON_RADIUS;
		for (int row = -6; row <= 6; row++) {
			for (int column = -6; column <= 6; column++) {
				int near = Math.min(Math.abs(row), Math.abs(column));
				int far = Math.max(Math.abs(row), Math.abs(column));
				float light = near + far < 3 ? 1.0F : near == 0 ? 1.0F - far / 7.0F : near + far < 5 ? 0.4F : 0.0F;
				if (light > 0.0F) {
					dot(buffer, distance, column * DOT, edge + row * DOT, DOT, 0xFFF6DC, light * strength);
				}
			}
		}
	}

	private static void dot(VertexConsumer buffer, float distance, float x, float z, float size, int color, float alpha) {
		float half = size / 2.0F;
		corner(buffer, distance, x - half, z - half, color, alpha);
		corner(buffer, distance, x - half, z + half, color, alpha);
		corner(buffer, distance, x + half, z + half, color, alpha);
		corner(buffer, distance, x + half, z - half, color, alpha);
	}

	private static void corner(VertexConsumer buffer, float distance, float x, float z, int color, float alpha) {
		SkyRenderer.vertex(buffer, at(distance, x, z), color, alpha);
	}

	/** During an eclipse it is evening in every direction. */
	private static void horizon(VertexConsumer buffer, float distance, float strength) {
		for (int part = 0; part < HORIZON_PARTS; part++) {
			float from = Mth.TWO_PI * part / HORIZON_PARTS;
			float to = Mth.TWO_PI * (part + 1) / HORIZON_PARTS;
			for (int step = 0; step < HORIZON_HEIGHT.length - 1; step++) {
				SkyRenderer.vertex(buffer, SkyRenderer.onSky(from, HORIZON_HEIGHT[step], distance), HORIZON_COLOR[step], HORIZON_ALPHA[step] * strength);
				SkyRenderer.vertex(buffer, SkyRenderer.onSky(to, HORIZON_HEIGHT[step], distance), HORIZON_COLOR[step], HORIZON_ALPHA[step] * strength);
				SkyRenderer.vertex(buffer, SkyRenderer.onSky(to, HORIZON_HEIGHT[step + 1], distance), HORIZON_COLOR[step + 1], HORIZON_ALPHA[step + 1] * strength);
				SkyRenderer.vertex(buffer, SkyRenderer.onSky(from, HORIZON_HEIGHT[step + 1], distance), HORIZON_COLOR[step + 1], HORIZON_ALPHA[step + 1] * strength);
			}
		}
	}
}
