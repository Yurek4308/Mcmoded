package io.github.yurek4308.livingseasons.client;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleProvider;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.client.particle.TextureSheetParticle;
import net.minecraft.core.particles.SimpleParticleType;

/** A clear drop that swells at the spout of a sap tap and falls into the bucket. */
final class SapDropParticle extends TextureSheetParticle {
	private static final int HANGS = 26;
	private static final double DEPTH = 0.32;

	private final SpriteSet sprites;
	private final double bottom;

	private SapDropParticle(ClientLevel level, double x, double y, double z, SpriteSet sprites) {
		super(level, x, y, z);
		this.sprites = sprites;
		bottom = y - DEPTH;
		lifetime = HANGS * 2;
		hasPhysics = false;
		quadSize = 0.02F;
		setSprite(sprites.get(0, 1));
		setColor(0.86F, 0.96F, 0.97F);
	}

	@Override
	public void tick() {
		xo = x;
		yo = y;
		zo = z;
		if (age++ >= lifetime || y < bottom) {
			remove();
			return;
		}
		if (age < HANGS) {
			quadSize = 0.02F + 0.05F * age / HANGS;
			return;
		}
		setSprite(sprites.get(1, 1));
		yd -= 0.012;
		move(0.0, yd, 0.0);
	}

	@Override
	public ParticleRenderType getRenderType() {
		return ParticleRenderType.PARTICLE_SHEET_OPAQUE;
	}

	record Provider(SpriteSet sprites) implements ParticleProvider<SimpleParticleType> {
		@Override
		public Particle createParticle(SimpleParticleType type, ClientLevel level, double x, double y, double z, double dx, double dy, double dz) {
			return new SapDropParticle(level, x, y, z, sprites);
		}
	}
}
