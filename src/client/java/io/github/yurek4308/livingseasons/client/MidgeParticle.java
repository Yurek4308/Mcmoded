package io.github.yurek4308.livingseasons.client;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleProvider;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.client.particle.TextureSheetParticle;
import net.minecraft.core.particles.SimpleParticleType;

/** A midge: a speck that darts about in little jerks and hangs in the air. */
final class MidgeParticle extends TextureSheetParticle {
	private MidgeParticle(ClientLevel level, double x, double y, double z, SpriteSet sprites) {
		super(level, x, y, z);
		pickSprite(sprites);
		quadSize = 0.012F + random.nextFloat() * 0.008F;
		lifetime = 30 + random.nextInt(40);
		hasPhysics = false;
		gravity = 0.0F;
		setColor(0.16F, 0.15F, 0.13F);
		alpha = 0.9F;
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
		if (random.nextInt(4) == 0) {
			xd = (random.nextDouble() - 0.5) * 0.09;
			yd = (random.nextDouble() - 0.5) * 0.05;
			zd = (random.nextDouble() - 0.5) * 0.09;
		}
		move(xd, yd, zd);
		xd *= 0.8;
		yd *= 0.8;
		zd *= 0.8;
	}

	@Override
	public ParticleRenderType getRenderType() {
		return ParticleRenderType.PARTICLE_SHEET_TRANSLUCENT;
	}

	record Provider(SpriteSet sprites) implements ParticleProvider<SimpleParticleType> {
		@Override
		public Particle createParticle(SimpleParticleType type, ClientLevel level, double x, double y, double z, double dx, double dy, double dz) {
			return new MidgeParticle(level, x, y, z, sprites);
		}
	}
}
