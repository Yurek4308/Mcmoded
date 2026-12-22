package io.github.yurek4308.livingseasons.client;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleProvider;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.client.particle.TextureSheetParticle;
import net.minecraft.core.particles.SimpleParticleType;

/** A breath of air that wavers over sun-baked ground: barely there, rising and trembling. */
final class ShimmerParticle extends TextureSheetParticle {
	private final SpriteSet sprites;
	private final float wobble;

	private ShimmerParticle(ClientLevel level, double x, double y, double z, SpriteSet sprites) {
		super(level, x, y, z);
		this.sprites = sprites;
		setSpriteFromAge(sprites);
		quadSize = 0.6F + random.nextFloat() * 0.6F;
		lifetime = 30 + random.nextInt(25);
		wobble = random.nextFloat() * 6.28F;
		yd = 0.012 + random.nextDouble() * 0.01;
		alpha = 0.0F;
		hasPhysics = false;
		setColor(1.0F, 0.98F, 0.94F);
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
		setSpriteFromAge(sprites);
		float lived = age / (float) lifetime;
		alpha = 0.16F * (float) Math.sin(Math.PI * lived);
		xd = Math.sin(age * 0.45 + wobble) * 0.006;
		move(xd, yd, zd);
	}

	@Override
	public ParticleRenderType getRenderType() {
		return ParticleRenderType.PARTICLE_SHEET_TRANSLUCENT;
	}

	record Provider(SpriteSet sprites) implements ParticleProvider<SimpleParticleType> {
		@Override
		public Particle createParticle(SimpleParticleType type, ClientLevel level, double x, double y, double z, double dx, double dy, double dz) {
			return new ShimmerParticle(level, x, y, z, sprites);
		}
	}
}
