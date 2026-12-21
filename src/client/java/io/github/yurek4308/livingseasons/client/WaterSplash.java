package io.github.yurek4308.livingseasons.client;

import io.github.yurek4308.livingseasons.SplashPayload;
import net.minecraft.client.Minecraft;
import net.minecraft.client.ParticleStatus;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;

/** Shows a splash: a crown of water around the place, a column in its middle, flying drops and rings of foam. */
final class WaterSplash {
	private static final double REACH = 64.0;
	/** From this size on the water shoots up in the middle once the hole closes. */
	private static final float WITH_COLUMN = 0.5F;
	private static final int COLUMN_DELAY = 4;
	private static final int MOST_DROPS = 130;

	private WaterSplash() {
	}

	static void receive(Minecraft client, SplashPayload splash) {
		if (client.level != null && client.player != null && client.player.distanceToSqr(splash.x(), splash.y(), splash.z()) < REACH * REACH
				&& Float.isFinite(splash.size())) {
			show(client, client.level, splash.x(), splash.y(), splash.z(), Mth.clamp(splash.size(), 0.1F, 3.0F));
		}
	}

	static void show(Minecraft client, ClientLevel level, double x, double y, double z, float size) {
		client.particleEngine.add(new WaterCrown(level, x, y, z, size));
		if (size >= WITH_COLUMN) {
			client.particleEngine.add(new WaterColumn(level, x, y, z, size, COLUMN_DELAY));
		}
		client.particleEngine.add(new FoamRing(level, x, y, z, 0.0F, 0.35F + 0.55F * size, 0, 34 + Math.round(22.0F * size), true));
		int rings = size < 0.4F ? 1 : size < 1.2F ? 2 : 3;
		for (int i = 0; i < rings; i++) {
			client.particleEngine.add(new FoamRing(level, x, y, z, 0.3F * size, (1.2F + 1.35F * size) * (1.0F - 0.24F * i), 1 + i * 7,
					28 + Math.round(16.0F * size), false));
		}
		ParticleStatus amount = client.options.particles().get();
		int drops = Math.round(Math.min(MOST_DROPS, 10.0F + 55.0F * size) * (amount == ParticleStatus.ALL ? 1.0F : amount == ParticleStatus.DECREASED ? 0.5F : 0.2F));
		spray(client, level, x, y, z, size, drops);
		RandomSource random = level.getRandom();
		for (int i = 0; i < drops / 3; i++) {
			level.addParticle(ParticleTypes.BUBBLE, x + (random.nextDouble() - 0.5) * size, y - 0.3 - random.nextDouble() * size, z + (random.nextDouble() - 0.5) * size,
					0.0, 0.05, 0.0);
		}
	}

	/** Drops that the crown throws up and outwards. */
	private static void spray(Minecraft client, ClientLevel level, double x, double y, double z, float size, int drops) {
		RandomSource random = level.getRandom();
		float force = Mth.sqrt(size);
		for (int i = 0; i < drops; i++) {
			float angle = random.nextFloat() * Mth.TWO_PI;
			float out = (0.05F + 0.11F * random.nextFloat()) * force;
			float up = (0.17F + 0.3F * random.nextFloat()) * force;
			float from = 0.2F + 0.35F * size * random.nextFloat();
			client.particleEngine.add(new WaterDrop(level, x + Mth.cos(angle) * from, y + 0.1, z + Mth.sin(angle) * from,
					Mth.cos(angle) * out, up, Mth.sin(angle) * out, 0.035F + 0.045F * random.nextFloat() * Math.min(1.4F, 0.6F + size * 0.5F)));
		}
	}
}
