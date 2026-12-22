package io.github.yurek4308.livingseasons.client;

import com.mojang.blaze3d.vertex.VertexConsumer;
import io.github.yurek4308.livingseasons.Climate;
import io.github.yurek4308.livingseasons.Noise;
import io.github.yurek4308.livingseasons.Season;
import io.github.yurek4308.livingseasons.SeasonClock;
import io.github.yurek4308.livingseasons.SeasonConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;

/**
 * A dry thunderstorm far away on a hot summer night: the horizon lights up again and again, now and then a bolt can be seen,
 * and long after it a low rumble comes. Not a drop falls here. Every player of a world sees the same nights.
 */
final class DryStorm {
	private static final RenderType FLASH = SkyRenderer.skyType("livingseasons_far_lightning", true);
	private static final int BOLT_STEPS = 9;

	private static float flash;
	private static float previous;
	private static float azimuth;
	private static boolean bolt;
	private static int boltSeed;
	private static int wait = 100;

	private DryStorm() {
	}

	static void reset() {
		flash = 0.0F;
		previous = 0.0F;
		wait = 100;
	}

	/** Whether this is one of the hot nights with a storm on the horizon: about one summer night in four. */
	static boolean isStormNight(ClientLevel level, BlockPos eye) {
		if (!SeasonClock.isRunning() || !SeasonConfig.get().weather || SeasonClock.season() != Season.SUMMER || SeasonClock.weather().wet) {
			return false;
		}
		long time = level.getDayTime() % 24000L;
		if (time < 12600L || time > 22500L) {
			return false;
		}
		long night = Math.floorDiv(level.getDayTime(), 24000L);
		return Noise.at((int) night, 91, 17) < 0.25F && Climate.outdoorTemperature(level, eye) > 14.0F;
	}

	static void tick(Minecraft client, ClientLevel level, BlockPos eye) {
		previous = flash;
		flash *= 0.72F;
		if (!isStormNight(level, eye) || wait-- > 0) {
			return;
		}
		RandomSource random = level.getRandom();
		// Most flashes come in a burst of two or three; the storm stays in about the same part of the sky all night.
		wait = random.nextInt(4) == 0 ? 4 + random.nextInt(6) : 50 + random.nextInt(180);
		long night = Math.floorDiv(level.getDayTime(), 24000L);
		azimuth = Mth.TWO_PI * Noise.at((int) night, 92, 3) + (random.nextFloat() - 0.5F) * 0.9F;
		flash = 0.55F + random.nextFloat() * 0.45F;
		bolt = random.nextInt(3) == 0;
		boltSeed = random.nextInt();
		if (random.nextInt(3) != 0) {
			// Thunder takes its time across many kilometres, and is low and soft when it comes.
			Vec3 from = client.gameRenderer.getMainCamera().getPosition().add(Mth.sin(azimuth) * 8.0, 3.0, Mth.cos(azimuth) * 8.0);
			client.getSoundManager().playDelayed(new SimpleSoundInstance(SoundEvents.LIGHTNING_BOLT_THUNDER, SoundSource.WEATHER, 0.12F + random.nextFloat() * 0.18F,
					0.45F + random.nextFloat() * 0.2F, random, from.x, from.y, from.z), 80 + random.nextInt(300));
		}
	}

	static void render(MultiBufferSource.BufferSource buffers, float partialTick, float distance, float clear) {
		float now = Mth.lerp(partialTick, previous, flash) * clear;
		if (now <= 0.02F) {
			return;
		}
		VertexConsumer out = buffers.getBuffer(FLASH);
		// A glow on the horizon, where the clouds of the storm are lit from inside.
		float wide = 0.45F;
		float[] heights = {-0.02F, 0.06F, 0.18F, 0.32F};
		float[] glow = {0.0F, 1.0F, 0.45F, 0.0F};
		int[] colors = {0xFFE2CC, 0xFFEEE0, 0xE8E4FF, 0xC8C8FF};
		for (int i = -3; i < 3; i++) {
			float a0 = azimuth + wide * i / 3.0F;
			float a1 = azimuth + wide * (i + 1) / 3.0F;
			float s0 = 1.0F - Math.abs(i) / 3.0F;
			float s1 = 1.0F - Math.abs(i + 1) / 3.0F;
			for (int j = 0; j < heights.length - 1; j++) {
				SkyRenderer.vertex(out, SkyRenderer.onSky(a0, heights[j], distance), colors[j], glow[j] * s0 * now * 0.5F);
				SkyRenderer.vertex(out, SkyRenderer.onSky(a1, heights[j], distance), colors[j], glow[j] * s1 * now * 0.5F);
				SkyRenderer.vertex(out, SkyRenderer.onSky(a1, heights[j + 1], distance), colors[j + 1], glow[j + 1] * s1 * now * 0.5F);
				SkyRenderer.vertex(out, SkyRenderer.onSky(a0, heights[j + 1], distance), colors[j + 1], glow[j + 1] * s0 * now * 0.5F);
			}
		}
		if (bolt) {
			RandomSource shape = RandomSource.create(boltSeed);
			float a = azimuth + (shape.nextFloat() - 0.5F) * 0.3F;
			float h = 0.2F;
			for (int step = 0; step < BOLT_STEPS; step++) {
				float a2 = a + (shape.nextFloat() - 0.5F) * 0.03F;
				float h2 = h - 0.2F / BOLT_STEPS;
				Vec3 p = SkyRenderer.onSky(a, h, distance * 0.98F);
				Vec3 q = SkyRenderer.onSky(a2, h2, distance * 0.98F);
				Vec3 side = p.subtract(q).cross(p).normalize().scale(distance * 0.0012F);
				SkyRenderer.vertex(out, p.add(side), 0xF4F0FF, now);
				SkyRenderer.vertex(out, q.add(side), 0xF4F0FF, now);
				SkyRenderer.vertex(out, q.subtract(side), 0xF4F0FF, now);
				SkyRenderer.vertex(out, p.subtract(side), 0xF4F0FF, now);
				a = a2;
				h = h2;
			}
		}
		buffers.endBatch(FLASH);
	}
}
