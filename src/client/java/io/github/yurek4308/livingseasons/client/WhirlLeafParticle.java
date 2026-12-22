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
import net.minecraft.util.Mth;

/** A leaf caught in a little whirlwind: it spins around the middle, climbs, and when the whirl dies it flutters down again. */
final class WhirlLeafParticle extends TextureSheetParticle {
	private static final int[] COLORS = {0xE08C36, 0xEAAE48, 0xC8742E, 0xE6C648, 0xCE5438, 0xDC7046, 0xA9733E, 0xBA8A4C};

	private double middleX;
	private double middleZ;
	private final double climb;
	private final int whirling;
	private float angle;
	private float radius;
	private final float spin;

	private WhirlLeafParticle(ClientLevel level, double x, double y, double z, double middleX, double climb, double middleZ, SpriteSet sprites) {
		super(level, x, y, z);
		pickSprite(sprites);
		int color = COLORS[random.nextInt(COLORS.length)];
		setColor((color >> 16 & 255) / 255.0F, (color >> 8 & 255) / 255.0F, (color & 255) / 255.0F);
		this.middleX = middleX;
		this.middleZ = middleZ;
		this.climb = climb;
		angle = (float) Mth.atan2(z - middleZ, x - middleX);
		radius = (float) Math.max(0.2, Math.sqrt((x - middleX) * (x - middleX) + (z - middleZ) * (z - middleZ)));
		quadSize = 0.09F + random.nextFloat() * 0.06F;
		whirling = 50 + random.nextInt(40);
		lifetime = whirling + 80 + random.nextInt(60);
		spin = (random.nextFloat() - 0.5F) * 0.5F;
		hasPhysics = false;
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
		roll += spin;
		Direction wind = SeasonClock.wind();
		double blow = 0.02 + SeasonClock.windStrength() * 0.08;
		if (age < whirling) {
			// The whirl wanders along with the wind; the leaves widen their circles as they climb.
			middleX += wind.getStepX() * blow;
			middleZ += wind.getStepZ() * blow;
			angle += 0.55F / Math.max(0.6F, radius);
			radius = Math.min(2.6F, radius + 0.012F);
			double nx = middleX + Mth.cos(angle) * radius;
			double nz = middleZ + Mth.sin(angle) * radius;
			xd = nx - x;
			zd = nz - z;
			yd = climb * (1.0 - age / (double) whirling);
		} else {
			// Let go, the leaf sways down.
			double swing = Math.sin(age * 0.12) * 0.02;
			xd = xd * 0.9 + wind.getStepX() * blow * 0.3 + swing;
			zd = zd * 0.9 + wind.getStepZ() * blow * 0.3;
			yd = -0.04 - Math.abs(swing);
			hasPhysics = true;
		}
		move(xd, yd, zd);
		if (onGround && age >= whirling) {
			lifetime = Math.min(lifetime, age + 40);
		}
	}

	@Override
	public ParticleRenderType getRenderType() {
		return ParticleRenderType.PARTICLE_SHEET_OPAQUE;
	}

	record Provider(SpriteSet sprites) implements ParticleProvider<SimpleParticleType> {
		@Override
		public Particle createParticle(SimpleParticleType type, ClientLevel level, double x, double y, double z, double middleX, double climb, double middleZ) {
			return new WhirlLeafParticle(level, x, y, z, middleX, climb, middleZ, sprites);
		}
	}
}
