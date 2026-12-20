package io.github.yurek4308.livingseasons.client;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleProvider;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.client.particle.TextureSheetParticle;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.util.Mth;

/** Small things in the air of other worlds: ash, embers, glowing spores, rime and glitter. */
final class MoteParticle extends TextureSheetParticle {
	enum Kind {
		ASH(0.04F, 0.09F, 60, false, 0.95F), EMBER(0.04F, 0.06F, 90, true, 1.0F), SPORE(0.08F, 0.10F, 170, true, 1.0F), FROST(0.03F, 0.04F, 70, false, 0.8F),
		GLITTER(0.06F, 0.08F, 34, true, 1.0F), CHORUS(0.05F, 0.03F, 190, false, 1.0F);

		final float size;
		final float variety;
		final int life;
		final boolean glows;
		final float alpha;

		Kind(float size, float variety, int life, boolean glows, float alpha) {
			this.size = size;
			this.variety = variety;
			this.life = life;
			this.glows = glows;
			this.alpha = alpha;
		}
	}

	private static final int FULL_BRIGHT = 0xF000F0;
	private static final int PALE = 0xB0;

	private final Kind kind;
	private final float sway;
	private final float spin;
	private final float fullSize;

	private MoteParticle(ClientLevel level, double x, double y, double z, double dx, double dy, double dz, SpriteSet sprites, Kind kind) {
		super(level, x, y, z);
		this.kind = kind;
		xd = kind == Kind.SPORE ? 0.0 : dx;
		yd = dy;
		zd = dz;
		fullSize = kind.size + random.nextFloat() * kind.variety;
		quadSize = fullSize;
		lifetime = Math.round(kind.life * (0.6F + 0.8F * random.nextFloat()));
		sway = random.nextFloat() * Mth.TWO_PI;
		spin = kind == Kind.ASH || kind == Kind.CHORUS ? (random.nextFloat() - 0.5F) * 0.5F : 0.0F;
		roll = kind == Kind.ASH ? random.nextFloat() * Mth.TWO_PI : 0.0F;
		oRoll = roll;
		alpha = 0.0F;
		setSize(0.04F, 0.04F);
		pickSprite(sprites);
		float tone = 0.75F + random.nextFloat() * 0.25F;
		switch (kind) {
			case ASH -> setColor(0.80F * tone, 0.765F * tone, 0.74F * tone);
			case EMBER -> setColor(1.0F, 0.45F + 0.4F * random.nextFloat(), 0.15F);
			case FROST -> setColor(0.86F * tone, 0.94F * tone, 1.0F);
			case GLITTER -> setColor(0.9F + 0.1F * tone, 0.8F + 0.2F * tone, 1.0F);
			case CHORUS -> setColor(0.85F + 0.15F * tone, 0.62F * tone + 0.2F, 0.95F);
			case SPORE -> {
				int color = (int) dx;
				// Mixed with white, because it is light and not paint.
				setColor(0.35F + 0.65F * (color >> 16 & 255) / 255.0F, 0.35F + 0.65F * (color >> 8 & 255) / 255.0F, 0.35F + 0.65F * (color & 255) / 255.0F);
			}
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
		float fade = Math.min(1.0F, Math.min(age / 8.0F, (lifetime - age) / 14.0F));
		switch (kind) {
			case ASH -> yd += (random.nextFloat() - 0.5F) * 0.012;
			case EMBER -> {
				xd = xd * 0.94 + Math.sin(age * 0.11 + sway) * 0.0022;
				zd = zd * 0.94 + Math.cos(age * 0.09 + sway) * 0.0022;
				yd = Mth.lerp(0.05, yd, 0.045);
				fade *= 0.65F + 0.35F * Mth.sin(age * 0.5F + sway);
			}
			case SPORE -> {
				xd = Math.sin(age * 0.035 + sway) * 0.012;
				zd = Math.cos(age * 0.028 + sway * 1.7F) * 0.012;
				yd = 0.006 + Math.sin(age * 0.05 + sway) * 0.006;
				fade *= 0.7F + 0.3F * Mth.sin(age * 0.12F + sway);
			}
			case CHORUS -> {
				xd = Mth.lerp(0.1, xd, 0.018 + Math.sin(age * 0.06 + sway) * 0.016);
				zd = Mth.lerp(0.1, zd, Math.cos(age * 0.05 + sway) * 0.016);
				yd = Mth.lerp(0.1, yd, -0.022 + Math.sin(age * 0.08 + sway) * 0.01);
			}
			case FROST -> yd -= 0.0006;
			case GLITTER -> {
				yd -= 0.0035;
				xd *= 0.96;
				zd *= 0.96;
				quadSize = fullSize * (0.5F + 0.5F * Math.abs(Mth.sin(age * 0.6F + sway)));
			}
		}
		alpha = Math.max(0.0F, kind.alpha * fade);
		roll += spin;
		move(xd, yd, zd);
		if (onGround && kind != Kind.SPORE) {
			xd *= 0.6;
			zd *= 0.6;
		}
	}

	@Override
	protected int getLightColor(float partialTick) {
		// Ash stays pale in the dark of the Nether, or one would take it for soot.
		return kind.glows ? FULL_BRIGHT : Math.max(super.getLightColor(partialTick), kind == Kind.ASH || kind == Kind.CHORUS ? PALE : 0);
	}

	@Override
	public ParticleRenderType getRenderType() {
		return ParticleRenderType.PARTICLE_SHEET_TRANSLUCENT;
	}

	record Provider(SpriteSet sprites, Kind kind) implements ParticleProvider<SimpleParticleType> {
		@Override
		public Particle createParticle(SimpleParticleType type, ClientLevel level, double x, double y, double z, double dx, double dy, double dz) {
			return new MoteParticle(level, x, y, z, dx, dy, dz, sprites, kind);
		}
	}
}
