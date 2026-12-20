package io.github.yurek4308.livingseasons.client;

import io.github.yurek4308.livingseasons.Firefly;
import io.github.yurek4308.livingseasons.Ground;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleProvider;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.client.particle.TextureSheetParticle;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/** A firefly. Every kind flies at its own height and shines in its own way. */
final class FireflyParticle extends TextureSheetParticle {
	private static final int FULL_BRIGHT = 0xF000F0;
	private static final float JAR = 0.13F;
	/** A choir flashes six times, then it is dark for a while. A wave of light runs through the swamp. */
	private static final int SONG = 220;
	private static final int FLASHES = 6;
	private static final int FLASH = 18;
	/** Those out in the open, so that they can be counted and caught. */
	private static final List<FireflyParticle> FREE = new ArrayList<>();

	private final Firefly kind;
	private final boolean inJar;
	private final float beat;
	/** How many ticks from one flash to the next. */
	private final int pause;
	private final float fullSize;
	private final double startX;
	private final double startZ;
	private final double height;
	private double wantedX;
	private double wantedZ;
	private int ground;
	private long lastSeen;

	private FireflyParticle(ClientLevel level, double x, double y, double z, SpriteSet sprites, Firefly kind, boolean inJar) {
		super(level, x, y, z);
		this.kind = kind;
		this.inJar = inJar;
		pickSprite(sprites);
		startX = x;
		startZ = z;
		beat = random.nextFloat() * Mth.TWO_PI;
		pause = switch (kind) {
			case DIPPER -> 80 + random.nextInt(40);
			case CANOPY -> 150 + random.nextInt(80);
			default -> 60 + random.nextInt(50);
		};
		float size = switch (kind) {
			case CANOPY -> 0.20F;
			case GHOST -> 0.13F;
			case GLOWWORM -> 0.12F;
			default -> 0.16F;
		};
		fullSize = inJar ? 0.06F + random.nextFloat() * 0.02F : (size + random.nextFloat() * 0.07F) * (ShaderSupport.isActive() ? 0.65F : 1.0F);
		lifetime = inJar ? 50 + random.nextInt(50) : kind == Firefly.GLOWWORM ? 900 + random.nextInt(900) : 260 + random.nextInt(400);
		height = Mth.lerp(random.nextFloat(), kind.lowest, kind.highest);
		ground = Mth.floor(y);
		hasPhysics = !inJar;
		setSize(0.04F, 0.04F);
		int color = kind.glow.color;
		float tone = 0.9F + random.nextFloat() * 0.1F;
		setColor((color >> 16 & 255) / 255.0F * tone, (color >> 8 & 255) / 255.0F, (color & 255) / 255.0F * tone);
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
		ClientLevel now = Minecraft.getInstance().level;
		FREE.removeIf(firefly -> firefly.level != now || !firefly.isAlive() || now.getGameTime() - firefly.lastSeen > 40L);
		return FREE.size();
	}

	static int count(Firefly kind) {
		count();
		return (int) FREE.stream().filter(firefly -> firefly.kind == kind).count();
	}

	/** Takes away the firefly that somebody at this place looks at, and tells which kind it was. */
	@Nullable
	static Firefly catchOne(Vec3 eye, Vec3 view, double reach) {
		count();
		for (FireflyParticle firefly : FREE) {
			Vec3 away = new Vec3(firefly.x, firefly.y, firefly.z).subtract(eye);
			double along = away.dot(view);
			if (firefly.isAlive() && along > 0.2 && along < reach && away.subtract(view.scale(along)).length() < 0.35 + along * 0.06) {
				firefly.remove();
				return firefly.kind;
			}
		}
		return null;
	}

	/** How brightly it shines at this moment, 0 to 1. */
	private float glow() {
		if (inJar) {
			return 0.55F + 0.45F * Mth.sin(age * 0.15F + beat);
		}
		switch (kind) {
			case DIPPER -> {
				return flash(Math.floorMod(age + (int) (beat * 20.0F), pause), 24);
			}
			case CHOIR -> {
				long time = Math.floorMod(level.getGameTime() - Math.round((x + z) * 0.35), (long) SONG);
				return time < FLASHES * FLASH ? flash((int) (time % FLASH), 9) : 0.0F;
			}
			case CANOPY -> {
				return flash(Math.floorMod(age + (int) (beat * 30.0F), pause), pause * 3 / 5);
			}
			case GHOST -> {
				return 0.6F + 0.12F * Mth.sin(age * 0.05F + beat);
			}
			case GLOWWORM -> {
				return 0.8F + 0.2F * Mth.sin(age * 0.03F + beat);
			}
			default -> {
				// A little longer dark than bright.
				float light = Mth.sin(age * Mth.TWO_PI / pause + beat) - 0.15F;
				return light <= 0.0F ? 0.0F : Mth.sqrt(light);
			}
		}
	}

	private static float flash(int since, int length) {
		return since >= length ? 0.0F : Mth.sin(Mth.PI * (since + 0.5F) / length);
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
		float glow = glow();
		alpha = (inJar ? 0.15F + 0.85F * glow : glow) * Mth.clamp(Math.min(age, lifetime - age) / 14.0F, 0.0F, 1.0F);
		quadSize = fullSize * (0.65F + 0.45F * glow);
		if (!inJar) {
			// Right before the eyes it would be nothing but a large bright square.
			Vec3 eye = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
			alpha *= (float) Mth.clamp(Math.sqrt(eye.distanceToSqr(x, y, z)) - 0.7, 0.0, 1.0);
		}
		if (inJar) {
			xd = Mth.lerp(0.1, xd, (random.nextDouble() - 0.5) * 0.02 - (x - startX) * 0.02 / JAR);
			zd = Mth.lerp(0.1, zd, (random.nextDouble() - 0.5) * 0.02 - (z - startZ) * 0.02 / JAR);
			yd = (random.nextDouble() - 0.5) * 0.003;
		} else if (kind == Firefly.GLOWWORM) {
			return;
		} else {
			fly(glow);
		}
		move(xd, yd, zd);
	}

	private void fly(float glow) {
		if (age % 30 == 1) {
			double angle = random.nextDouble() * Math.PI * 2.0;
			double speed = random.nextDouble() * switch (kind) {
				case GHOST -> 0.013;
				case CHOIR -> 0.02;
				case DIPPER -> 0.045;
				default -> 0.035;
			};
			wantedX = Math.cos(angle) * speed;
			wantedZ = Math.sin(angle) * speed;
			ground = Ground.height(level, Mth.floor(x), Mth.floor(z));
		}
		double climb = Mth.clamp((ground + height - y) * 0.02, -0.02, 0.02) + Math.sin(age * 0.06 + beat) * (kind == Firefly.GHOST ? 0.002 : 0.008);
		if (kind == Firefly.DIPPER) {
			// The light is only on while it swings upwards.
			climb = glow > 0.0F ? 0.055 : Math.min(climb, -0.004);
		}
		double ease = kind == Firefly.DIPPER ? 0.2 : 0.06;
		xd = Mth.lerp(ease, xd, wantedX);
		zd = Mth.lerp(ease, zd, wantedZ);
		yd = Mth.lerp(ease, yd, climb);
	}

	@Override
	protected int getLightColor(float partialTick) {
		return FULL_BRIGHT;
	}

	@Override
	public ParticleRenderType getRenderType() {
		return ParticleRenderType.PARTICLE_SHEET_TRANSLUCENT;
	}

	/** Which kind it is comes in the place of the speed, because this particle chooses its own. */
	record Provider(SpriteSet sprites, boolean inJar) implements ParticleProvider<SimpleParticleType> {
		@Override
		public Particle createParticle(SimpleParticleType type, ClientLevel level, double x, double y, double z, double kind, double dy, double dz) {
			return new FireflyParticle(level, x, y, z, sprites, Firefly.at((int) Math.round(kind)), inJar);
		}
	}
}
