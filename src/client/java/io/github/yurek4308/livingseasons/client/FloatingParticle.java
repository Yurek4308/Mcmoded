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

/** Light things that the air carries: fluff, gossamer, petals, breath and blown sand. */
final class FloatingParticle extends TextureSheetParticle {
	/** How a kind of particle looks and moves. */
	enum Kind {
		FLUFF(0.05F, 0.05F, 260, -0.006F, 0.5F, 0.85F),
		GOSSAMER(0.12F, 0.08F, 420, -0.002F, 0.4F, 0.45F),
		PETAL(0.06F, 0.04F, 200, -0.028F, 0.8F, 1.0F),
		BREATH(0.055F, 0.03F, 34, 0.004F, 0.15F, 0.44F),
		SAND(0.04F, 0.05F, 40, -0.02F, 1.0F, 0.9F),
		/** Steam over a hot spring: bigger and slower than breath, and it climbs. */
		STEAM(0.55F, 0.35F, 90, 0.02F, 0.35F, 0.5F),
		/** Wet snow in sleet: grey-white blobs that fall fast and melt where they land. */
		SLEET(0.07F, 0.04F, 36, -0.32F, 1.2F, 0.85F);

		/** Whether it is a puff of warm air, which swells and thins out as it goes. */
		boolean puff() {
			return this == BREATH || this == STEAM;
		}

		final float size;
		final float variety;
		final int life;
		final float rise;
		final float wind;
		final float alpha;

		Kind(float size, float variety, int life, float rise, float wind, float alpha) {
			this.size = size;
			this.variety = variety;
			this.life = life;
			this.rise = rise;
			this.wind = wind;
			this.alpha = alpha;
		}
	}

	private final Kind kind;
	private final SpriteSet sprites;
	private final float sway;
	private final float spin;
	private final float fullSize;

	private FloatingParticle(ClientLevel level, double x, double y, double z, double dx, double dy, double dz, SpriteSet sprites, Kind kind) {
		super(level, x, y, z);
		this.kind = kind;
		this.sprites = sprites;
		xd = dx;
		yd = dy;
		zd = dz;
		fullSize = kind.size + random.nextFloat() * kind.variety;
		quadSize = fullSize;
		lifetime = Math.round(kind.life * (0.7F + 0.6F * random.nextFloat()));
		sway = random.nextFloat() * Mth.TWO_PI;
		spin = kind == Kind.PETAL ? (random.nextFloat() - 0.5F) * 0.15F : kind == Kind.GOSSAMER ? (random.nextFloat() - 0.5F) * 0.01F
				: kind.puff() ? (random.nextFloat() - 0.5F) * 0.04F : 0.0F;
		roll = random.nextFloat() * Mth.TWO_PI;
		oRoll = roll;
		hasPhysics = !kind.puff();
		alpha = 0.0F;
		if (kind == Kind.BREATH) {
			// A little grey and blue, as damp air is, so that it shows against snow and not only against the sky.
			float tone = 0.84F + random.nextFloat() * 0.06F;
			setColor(tone, tone + 0.015F, Math.min(1.0F, tone + 0.05F));
		} else if (kind == Kind.STEAM) {
			float tone = 0.92F + random.nextFloat() * 0.06F;
			setColor(tone, tone + 0.01F, Math.min(1.0F, tone + 0.03F));
		}
		setSize(0.06F, 0.06F);
		if (kind.puff()) {
			setSpriteFromAge(sprites);
		} else {
			pickSprite(sprites);
		}
		if (kind == Kind.SLEET) {
			float tone = 0.84F + random.nextFloat() * 0.1F;
			setColor(tone, tone + 0.03F, Math.min(1.0F, tone + 0.08F));
		}
		if (kind == Kind.SAND) {
			float tone = 0.85F + random.nextFloat() * 0.15F;
			setColor(0.87F * tone, 0.77F * tone, 0.55F * tone);
		}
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
		float lived = age / (float) lifetime;
		if (kind.puff()) {
			setSpriteFromAge(sprites);
			// A puff swells and thins out, with a soft start so that it does not pop up. Steam swells less but starts bigger and fades in slower.
			boolean steam = kind == Kind.STEAM;
			quadSize = fullSize * (1.0F + (steam ? 2.6F : 4.2F) * lived);
			alpha = kind.alpha * Math.min(1.0F, age / (steam ? 10.0F : 3.0F)) * (1.0F - lived) * (1.0F - lived * 0.3F);
			// Slows down in the still air, then drifts off with the wind and rises a little, turning slowly.
			Direction wind = SeasonClock.wind();
			double blow = kind.wind * (0.008 + SeasonClock.windStrength() * 0.2) * lived;
			xd = xd * 0.88 + wind.getStepX() * blow * 0.12;
			yd = yd * 0.88 + kind.rise * 0.3;
			zd = zd * 0.88 + wind.getStepZ() * blow * 0.12;
			roll += spin;
		} else {
			alpha = kind.alpha * Math.min(1.0F, Math.min(age / 12.0F, (lifetime - age) / 20.0F));
			if (onGround) {
				return;
			}
			Direction wind = SeasonClock.wind();
			double blow = kind.wind * (0.008 + SeasonClock.windStrength() * 0.2);
			if (kind != Kind.SAND) {
				xd = Mth.lerp(0.1, xd, wind.getStepX() * blow + Math.sin(age * 0.05 + sway) * 0.012);
				zd = Mth.lerp(0.1, zd, wind.getStepZ() * blow + Math.cos(age * 0.043 + sway) * 0.012);
				yd = Mth.lerp(0.1, yd, kind.rise + Math.sin(age * 0.07 + sway * 2.0F) * 0.006);
			}
			roll += spin;
		}
		move(xd, yd, zd);
	}

	@Override
	public ParticleRenderType getRenderType() {
		return ParticleRenderType.PARTICLE_SHEET_TRANSLUCENT;
	}

	record Provider(SpriteSet sprites, Kind kind) implements ParticleProvider<SimpleParticleType> {
		@Override
		public Particle createParticle(SimpleParticleType type, ClientLevel level, double x, double y, double z, double dx, double dy, double dz) {
			return new FloatingParticle(level, x, y, z, dx, dy, dz, sprites, kind);
		}
	}
}
