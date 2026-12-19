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
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;

/** A hailstone that falls fast, knocks on the ground and hops away. Bad hail has bigger stones. */
final class HailParticle extends TextureSheetParticle {
	private boolean bounced;

	private HailParticle(ClientLevel level, double x, double y, double z, SpriteSet sprites) {
		super(level, x, y, z);
		pickSprite(sprites);
		float severity = SeasonClock.severity();
		Direction wind = SeasonClock.wind();
		quadSize = 0.04F + 0.12F * severity * (0.6F + 0.4F * random.nextFloat());
		lifetime = 70;
		xd = wind.getStepX() * SeasonClock.windStrength() * 0.25;
		zd = wind.getStepZ() * SeasonClock.windStrength() * 0.25;
		yd = -0.9 - 0.4 * severity;
		hasPhysics = true;
		setSize(0.1F, 0.1F);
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
		if (onGround && !bounced) {
			bounced = true;
			lifetime = age + 12 + random.nextInt(14);
			yd = 0.16 + random.nextDouble() * 0.14;
			xd = (random.nextDouble() - 0.5) * 0.16;
			zd = (random.nextDouble() - 0.5) * 0.16;
			if (random.nextInt(10) == 0) {
				level.playLocalSound(x, y, z, SoundEvents.BONE_BLOCK_HIT, SoundSource.WEATHER,
						0.12F + 0.3F * SeasonClock.severity(), 1.7F - 0.7F * SeasonClock.severity(), false);
			}
		} else if (bounced) {
			yd -= 0.04;
		}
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
			return new HailParticle(level, x, y, z, sprites);
		}
	}
}
