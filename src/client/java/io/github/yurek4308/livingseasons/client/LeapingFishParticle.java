package io.github.yurek4308.livingseasons.client;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleProvider;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.client.particle.TextureSheetParticle;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;

/** A fish that leaps out of the water at dusk, bends in the air and falls back with a splash. */
final class LeapingFishParticle extends TextureSheetParticle {
	private final double surface;

	private LeapingFishParticle(ClientLevel level, double x, double y, double z, double dx, double dy, double dz, SpriteSet sprites) {
		super(level, x, y, z);
		pickSprite(sprites);
		surface = y;
		xd = dx;
		yd = dy;
		zd = dz;
		gravity = 0.9F;
		friction = 1.0F;
		quadSize = 0.12F + random.nextFloat() * 0.1F;
		lifetime = 40;
		hasPhysics = false;
		float tone = 0.85F + random.nextFloat() * 0.15F;
		setColor(tone, tone, tone);
		splash(level, x, y, z, 4);
	}

	private static void splash(ClientLevel level, double x, double y, double z, int drops) {
		for (int i = 0; i < drops; i++) {
			level.addParticle(ParticleTypes.SPLASH, x + (level.random.nextDouble() - 0.5) * 0.3, y + 0.05, z + (level.random.nextDouble() - 0.5) * 0.3, 0.0, 0.1, 0.0);
		}
	}

	@Override
	public void tick() {
		super.tick();
		// Nose up while rising, nose down while falling.
		oRoll = roll;
		roll = (float) Mth.atan2(yd, Math.sqrt(xd * xd + zd * zd) + 0.01) * (xd >= 0.0 ? 1.0F : -1.0F);
		if (age > 3 && y <= surface && yd < 0.0) {
			splash(level, x, surface, z, 8);
			level.playLocalSound(BlockPos.containing(x, surface, z), SoundEvents.GENERIC_SPLASH, SoundSource.NEUTRAL, 0.25F, 1.4F + random.nextFloat() * 0.4F, false);
			remove();
		}
	}

	@Override
	public ParticleRenderType getRenderType() {
		return ParticleRenderType.PARTICLE_SHEET_OPAQUE;
	}

	record Provider(SpriteSet sprites) implements ParticleProvider<SimpleParticleType> {
		@Override
		public Particle createParticle(SimpleParticleType type, ClientLevel level, double x, double y, double z, double dx, double dy, double dz) {
			return new LeapingFishParticle(level, x, y, z, dx, dy, dz, sprites);
		}
	}
}
