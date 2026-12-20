package io.github.yurek4308.livingseasons.client;

import io.github.yurek4308.livingseasons.Ground;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleProvider;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.client.particle.TextureSheetParticle;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/** A firefly. It drifts above the grass and glows every few seconds, each to its own beat. */
final class FireflyParticle extends TextureSheetParticle {
	private static final int FULL_BRIGHT = 0xF000F0;
	private static final float JAR = 0.13F;
	/** Those out in the open, so that they can be counted and caught. */
	private static final List<FireflyParticle> FREE = new ArrayList<>();

	private final boolean inJar;
	private final float rhythm;
	private final float beat;
	private final float fullSize;
	private final double startX;
	private final double startZ;
	private double wantedX;
	private double wantedZ;
	private double height;
	private int ground;
	private long lastSeen;

	private FireflyParticle(ClientLevel level, double x, double y, double z, SpriteSet sprites, boolean inJar) {
		super(level, x, y, z);
		this.inJar = inJar;
		pickSprite(sprites);
		startX = x;
		startZ = z;
		rhythm = 0.055F + random.nextFloat() * 0.05F;
		beat = random.nextFloat() * Mth.TWO_PI;
		fullSize = inJar ? 0.06F + random.nextFloat() * 0.02F : (0.16F + random.nextFloat() * 0.08F) * (ShaderSupport.isActive() ? 0.65F : 1.0F);
		lifetime = inJar ? 50 + random.nextInt(50) : 240 + random.nextInt(360);
		height = 0.5 + random.nextDouble() * 1.9;
		ground = Mth.floor(y);
		hasPhysics = !inJar;
		setSize(0.04F, 0.04F);
		float warm = random.nextFloat();
		setColor(0.80F + 0.2F * warm, 1.0F, 0.32F + 0.12F * (1.0F - warm));
		alpha = 0.0F;
		lastSeen = level.getGameTime();
		if (!inJar) {
			FREE.add(this);
		}
	}

	static void reset() {
		FREE.clear();
	}

	/** The game can throw particles away without a word, so those that have not moved for a while do not count. */
	static int count() {
		FREE.removeIf(firefly -> !firefly.isAlive() || firefly.level.getGameTime() - firefly.lastSeen > 40L);
		return FREE.size();
	}

	/** Takes away the firefly that somebody at this place looks at. */
	static boolean catchOne(Vec3 eye, Vec3 view, double reach) {
		for (FireflyParticle firefly : FREE) {
			Vec3 away = new Vec3(firefly.x, firefly.y, firefly.z).subtract(eye);
			double along = away.dot(view);
			if (firefly.isAlive() && along > 0.2 && along < reach && away.subtract(view.scale(along)).length() < 0.35 + along * 0.06) {
				firefly.remove();
				return true;
			}
		}
		return false;
	}

	@Override
	public void tick() {
		xo = x;
		yo = y;
		zo = z;
		lastSeen = level.getGameTime();
		if (age++ >= lifetime) {
			remove();
			return;
		}
		// A little longer dark than bright.
		float light = Mth.sin(age * (inJar ? rhythm * 2.0F : rhythm) + beat) - (inJar ? 0.0F : 0.15F);
		float glow = inJar ? 0.5F + 0.5F * light : light <= 0.0F ? 0.0F : (float) Math.sqrt(light);
		alpha = (inJar ? 0.15F + 0.85F * glow : glow) * Mth.clamp(Math.min(age, lifetime - age) / 14.0F, 0.0F, 1.0F);
		quadSize = fullSize * (0.65F + 0.45F * glow);
		if (inJar) {
			xd = Mth.lerp(0.1, xd, (random.nextDouble() - 0.5) * 0.02 - (x - startX) * 0.02 / JAR);
			zd = Mth.lerp(0.1, zd, (random.nextDouble() - 0.5) * 0.02 - (z - startZ) * 0.02 / JAR);
			yd = (random.nextDouble() - 0.5) * 0.003;
		} else {
			if (age % 30 == 1) {
				double angle = random.nextDouble() * Math.PI * 2.0;
				double speed = random.nextDouble() * 0.035;
				wantedX = Math.cos(angle) * speed;
				wantedZ = Math.sin(angle) * speed;
				ground = Ground.height(level, Mth.floor(x), Mth.floor(z));
			}
			xd = Mth.lerp(0.06, xd, wantedX);
			zd = Mth.lerp(0.06, zd, wantedZ);
			yd = Mth.lerp(0.06, yd, Mth.clamp((ground + height - y) * 0.02, -0.02, 0.02) + Math.sin(age * 0.06 + beat) * 0.008);
		}
		move(xd, yd, zd);
	}

	@Override
	protected int getLightColor(float partialTick) {
		return FULL_BRIGHT;
	}

	@Override
	public ParticleRenderType getRenderType() {
		return ParticleRenderType.PARTICLE_SHEET_TRANSLUCENT;
	}

	record Provider(SpriteSet sprites, boolean inJar) implements ParticleProvider<SimpleParticleType> {
		@Override
		public Particle createParticle(SimpleParticleType type, ClientLevel level, double x, double y, double z, double dx, double dy, double dz) {
			return new FireflyParticle(level, x, y, z, sprites, inJar);
		}
	}
}
