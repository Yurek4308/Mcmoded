package io.github.yurek4308.livingseasons.client;

import com.mojang.blaze3d.vertex.VertexConsumer;
import io.github.yurek4308.livingseasons.SeasonClock;
import net.minecraft.client.Camera;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleProvider;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.client.particle.TextureSheetParticle;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/** A wisp of mist. It swells, drifts and dissolves, and is never in the way right before the eyes. */
final class MistParticle extends TextureSheetParticle {
	private static final float SEE_THROUGH = 5.0F;
	private static final float FULL = 14.0F;

	private final float dense;
	private final float fullSize;

	private MistParticle(ClientLevel level, double x, double y, double z, SpriteSet sprites) {
		super(level, x, y, z);
		pickSprite(sprites);
		fullSize = 2.2F + random.nextFloat() * 2.2F;
		quadSize = fullSize;
		dense = 0.16F + random.nextFloat() * 0.14F;
		lifetime = 180 + random.nextInt(160);
		hasPhysics = false;
		alpha = 0.0F;
		float tone = 0.93F + random.nextFloat() * 0.07F;
		setColor(0.96F * tone, 0.98F * tone, tone);
		Direction wind = SeasonClock.wind();
		double speed = 0.006 + 0.04 * SeasonClock.windStrength();
		xd = wind.getStepX() * speed + (random.nextDouble() - 0.5) * 0.008;
		zd = wind.getStepZ() * speed + (random.nextDouble() - 0.5) * 0.008;
		yd = 0.0008;
	}

	@Override
	public void tick() {
		xo = x;
		yo = y;
		zo = z;
		if (age++ >= lifetime) {
			remove();
			return;
		}
		float lived = age / (float) lifetime;
		alpha = dense * Mth.sin(lived * Mth.PI);
		quadSize = fullSize * (0.8F + 0.5F * lived);
		move(xd, yd, zd);
	}

	@Override
	public void render(VertexConsumer buffer, Camera camera, float partialTick) {
		float before = alpha;
		float away = (float) camera.getPosition().distanceTo(new Vec3(x, y, z));
		alpha *= Mth.clamp((away - SEE_THROUGH) / (FULL - SEE_THROUGH), 0.0F, 1.0F);
		if (alpha > 0.004F) {
			super.render(buffer, camera, partialTick);
		}
		alpha = before;
	}

	@Override
	public ParticleRenderType getRenderType() {
		return ParticleRenderType.PARTICLE_SHEET_TRANSLUCENT;
	}

	record Provider(SpriteSet sprites) implements ParticleProvider<SimpleParticleType> {
		@Override
		public Particle createParticle(SimpleParticleType type, ClientLevel level, double x, double y, double z, double dx, double dy, double dz) {
			return new MistParticle(level, x, y, z, sprites);
		}
	}
}
