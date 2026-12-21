package io.github.yurek4308.livingseasons.client;

import io.github.yurek4308.livingseasons.SeasonConfig;
import io.github.yurek4308.livingseasons.Swimwear;
import net.minecraft.client.Minecraft;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.WaterAnimal;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.Map;

/** Whoever comes out of the water drips for a while, a lot at first and then less and less. */
final class Dripping {
	private static final double REACH = 32.0;
	/** Ticks until somebody stops dripping. */
	private static final float LONGEST = 260.0F;
	private static final float SWIMWEAR = 110.0F;
	private static final float OFTEN = 0.55F;

	/** How wet everybody near is, from 0 to 1, by the number of the entity. */
	private static final Map<Integer, Float> WET = new HashMap<>();

	private Dripping() {
	}

	static void tick(Minecraft client) {
		if (client.level == null || client.isPaused()) {
			return;
		}
		if (!SeasonConfig.get().dripping) {
			WET.clear();
			return;
		}
		Vec3 camera = client.gameRenderer.getMainCamera().getPosition();
		RandomSource random = client.level.getRandom();
		for (Entity entity : client.level.entitiesForRendering()) {
			if (!(entity instanceof LivingEntity living) || entity instanceof WaterAnimal || entity.isSpectator() || entity.distanceToSqr(camera) > REACH * REACH) {
				continue;
			}
			if (entity.isInWater()) {
				WET.put(entity.getId(), 1.0F);
				continue;
			}
			Float wet = WET.get(entity.getId());
			if (wet == null) {
				continue;
			}
			float left = wet - 1.0F / (Swimwear.isWorn(living) ? SWIMWEAR : LONGEST);
			if (left <= 0.0F) {
				WET.remove(entity.getId());
				continue;
			}
			WET.put(entity.getId(), left);
			if (random.nextFloat() < OFTEN * left * left * Mth.clamp(entity.getBbWidth() * 1.5F, 0.3F, 2.0F) && !entity.isInvisible()) {
				client.level.addParticle(ParticleTypes.FALLING_WATER, entity.getRandomX(0.45), entity.getY(0.15 + 0.7 * random.nextDouble()), entity.getRandomZ(0.45), 0.0, 0.0, 0.0);
			}
		}
		if (client.level.getGameTime() % 100L == 0L) {
			WET.keySet().removeIf(id -> client.level.getEntity(id) == null);
		}
	}
}
