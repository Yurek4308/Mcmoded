package io.github.yurek4308.livingseasons.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import io.github.yurek4308.livingseasons.Climate;
import io.github.yurek4308.livingseasons.LivingSeasons;
import io.github.yurek4308.livingseasons.SeasonClock;
import io.github.yurek4308.livingseasons.SeasonConfig;
import io.github.yurek4308.livingseasons.Weather;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.Map;

/**
 * Snow settles on heads, shoulders and backs of everybody who is out in it. It falls off while running, and melts
 * and drips near a fire or in a warm room.
 */
final class SnowCover {
	private static final double REACH = 64.0;

	private static final class Coat {
		float amount;
		/** Change per tick, worked out twice a second. */
		float change;
		boolean melting;
		long seen;
	}

	private static final Map<Integer, Coat> COATS = new HashMap<>();

	private SnowCover() {
	}

	static void reset() {
		COATS.clear();
	}

	/** Draws something in snow, as far as it faces the sky. */
	static VertexConsumer settling(MultiBufferSource buffers, float amount) {
		return new Settling(buffers.getBuffer(Layer.SNOW), amount);
	}

	static float on(Entity entity) {
		Coat coat = COATS.get(entity.getId());
		return coat == null ? 0.0F : coat.amount;
	}

	static void tick(ClientLevel level, Vec3 camera) {
		if (!SeasonConfig.get().snowOnBodies) {
			COATS.clear();
			return;
		}
		long now = level.getGameTime();
		boolean snowing = level.isRaining();
		for (Entity entity : level.entitiesForRendering()) {
			if (!(entity instanceof LivingEntity living) || entity.distanceToSqr(camera) > REACH * REACH) {
				continue;
			}
			Coat coat = COATS.get(entity.getId());
			if (coat == null) {
				if (!snowing) {
					continue;
				}
				coat = new Coat();
				COATS.put(entity.getId(), coat);
			}
			coat.seen = now;
			if ((now + entity.getId()) % 10L == 0L) {
				feel(level, living, coat);
			}
			coat.amount = Mth.clamp(coat.amount + coat.change, 0.0F, 1.0F);
			if (coat.melting && coat.amount > 0.05F && level.getRandom().nextInt(9) == 0) {
				level.addParticle(ParticleTypes.FALLING_WATER, entity.getRandomX(0.5), entity.getRandomY(), entity.getRandomZ(0.5), 0.0, 0.0, 0.0);
			}
		}
		if (now % 100L == 0L) {
			COATS.values().removeIf(coat -> now - coat.seen > 200L || coat.amount <= 0.0F && coat.change <= 0.0F);
		}
	}

	private static void feel(ClientLevel level, LivingEntity entity, Coat coat) {
		BlockPos head = BlockPos.containing(entity.getX(), entity.getEyeY() + 0.2, entity.getZ());
		coat.melting = false;
		if (entity.isInWater() || entity.isOnFire()) {
			coat.change = -0.1F;
			return;
		}
		Biome.Precipitation falling = level.getBiome(head).value().getPrecipitationAt(head);
		boolean open = level.canSeeSky(head);
		if (level.isRaining() && open && falling == Biome.Precipitation.SNOW) {
			float strength = SeasonClock.weather() == Weather.BLIZZARD ? 1.0F : 0.25F + 0.4F * SeasonClock.severity();
			// Whoever runs shakes most of it off.
			float shaken = entity.isSprinting() ? 0.0012F : 0.0F;
			coat.change = strength / 700.0F - shaken;
			return;
		}
		if (coat.amount <= 0.0F) {
			coat.change = 0.0F;
			return;
		}
		if (level.isRaining() && open && falling == Biome.Precipitation.RAIN) {
			coat.change = -0.02F;
			return;
		}
		float temperature = Climate.temperature(level, head);
		coat.melting = temperature > 1.5F;
		// About ten seconds by the stove, a good while in a cool hall.
		coat.change = coat.melting ? -Mth.clamp(temperature / 2600.0F, 0.0015F, 0.012F) : -0.0002F - (entity.isSprinting() ? 0.001F : 0.0F);
	}

	/** Draws the body once more, in snow, wherever it faces the sky. */
	static final class Layer<T extends LivingEntity, M extends EntityModel<T>> extends RenderLayer<T, M> {
		private static final RenderType SNOW = Overlays.type(LivingSeasons.id("textures/entity/snow_cover.png"));

		Layer(RenderLayerParent<T, M> parent) {
			super(parent);
		}

		@Override
		public void render(PoseStack poses, MultiBufferSource buffers, int light, T entity, float limbSwing, float limbSwingAmount,
				float partialTick, float age, float headYaw, float headPitch) {
			float amount = on(entity);
			if (amount > 0.03F && !entity.isInvisible() && !(entity instanceof ArmorStand stand && stand.isMarker())) {
				getParentModel().renderToBuffer(poses, new Settling(buffers.getBuffer(SNOW), amount), light, OverlayTexture.NO_OVERLAY, -1);
			}
		}
	}

	/** Passes a model on and hides everything that faces down or sideways. */
	private record Settling(VertexConsumer target, float amount) implements VertexConsumer {
		@Override
		public void addVertex(float x, float y, float z, int color, float u, float v, int overlay, int light, float nx, float ny, float nz) {
			float up = Mth.clamp((ny - 0.25F) / 0.45F, 0.0F, 1.0F);
			float side = Math.abs(ny) < 0.5F ? Math.max(0.0F, amount - 0.3F) * 0.5F : 0.0F;
			float alpha = Math.min(1.0F, Math.max(up * Math.min(1.0F, amount * 1.8F), side));
			target.addVertex(x, y, z, Math.round(alpha * 255.0F) << 24 | color & 0xFFFFFF, u, v, overlay, light, nx, ny, nz);
		}

		@Override
		public VertexConsumer addVertex(float x, float y, float z) {
			target.addVertex(x, y, z);
			return this;
		}

		@Override
		public VertexConsumer setColor(int red, int green, int blue, int alpha) {
			target.setColor(red, green, blue, 0);
			return this;
		}

		@Override
		public VertexConsumer setUv(float u, float v) {
			target.setUv(u, v);
			return this;
		}

		@Override
		public VertexConsumer setUv1(int u, int v) {
			target.setUv1(u, v);
			return this;
		}

		@Override
		public VertexConsumer setUv2(int u, int v) {
			target.setUv2(u, v);
			return this;
		}

		@Override
		public VertexConsumer setNormal(float x, float y, float z) {
			target.setNormal(x, y, z);
			return this;
		}
	}
}
