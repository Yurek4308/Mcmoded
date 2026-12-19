package io.github.yurek4308.livingseasons.client;

import io.github.yurek4308.livingseasons.SeasonClock;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleProvider;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.client.particle.TextureSheetParticle;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.SimpleParticleType;

/** A leaf that sways down and drifts with the wind. */
final class LeafParticle extends TextureSheetParticle {
	private static final int[] COLORS = {0xD0A62B, 0xCF6E1E, 0xB2361C, 0x9A7A2A};

	private final float sway;
	private final float spin;

	private LeafParticle(ClientLevel level, double x, double y, double z, SpriteSet sprites) {
		super(level, x, y, z);
		pickSprite(sprites);
		int color = COLORS[random.nextInt(COLORS.length)];
		setColor((color >> 16 & 255) / 255.0F, (color >> 8 & 255) / 255.0F, (color & 255) / 255.0F);
		quadSize = 0.09F + random.nextFloat() * 0.06F;
		lifetime = 160 + random.nextInt(80);
		sway = random.nextFloat() * 6.28F;
		spin = (random.nextFloat() - 0.5F) * 0.2F;
		hasPhysics = true;
		setSize(0.1F, 0.1F);
	}

	@Override
	public void tick() {
		xo = x;
		yo = y;
		zo = z;
		oRoll = roll;
		if (age++ >= lifetime) {
			remove();
			return;
		}
		if (onGround) {
			return;
		}
		Direction wind = SeasonClock.wind();
		double blow = 0.015 + SeasonClock.windStrength() * 0.22;
		double swing = Math.sin(age * 0.12 + sway) * 0.02;
		xd = wind.getStepX() * blow + swing;
		zd = wind.getStepZ() * blow + Math.cos(age * 0.1 + sway) * 0.02;
		yd = -0.05 - Math.abs(swing);
		roll += spin;
		move(xd, yd, zd);
	}

	@Override
	public ParticleRenderType getRenderType() {
		return ParticleRenderType.PARTICLE_SHEET_OPAQUE;
	}

	record Provider(SpriteSet sprites) implements ParticleProvider<SimpleParticleType> {
		@Override
		public Particle createParticle(SimpleParticleType type, ClientLevel level, double x, double y, double z,
				double xSpeed, double ySpeed, double zSpeed) {
			return new LeafParticle(level, x, y, z, sprites);
		}
	}
}
