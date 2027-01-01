package ua.shadowself.client;

import net.minecraft.client.particle.ParticleTextureSheet;
import net.minecraft.client.particle.SpriteBillboardParticle;
import net.minecraft.client.particle.SpriteProvider;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

/** Дим, іскри й краплі тіні. */
public class ShadowParticle extends SpriteBillboardParticle {
    public enum Kind {
        WISP, SPARK, DROP, RISE, EMBER,
        /** Пара, язик полум'я, бризки й бульбашка. */
        STEAM, BLAZE, SPRAY, BUBBLE,
        /** Сніжинка, пелюстка й попелинка: кружляють, поки не торкнуться землі. */
        FLAKE, PETAL, CINDER;

        boolean drifts() {
            return ordinal() >= FLAKE.ordinal();
        }
    }

    private final SpriteProvider sprites;
    private final Kind kind;
    private final float size, spin, phase;

    public ShadowParticle(ClientWorld world, double x, double y, double z, double vx, double vy, double vz, SpriteProvider sprites, Kind kind) {
        super(world, x, y, z, vx, vy, vz);
        this.sprites = sprites;
        this.kind = kind;
        phase = random.nextFloat() * MathHelper.TAU;
        spin = (random.nextFloat() - 0.5f) * 0.12f;
        angle = prevAngle = random.nextFloat() * MathHelper.TAU;
        switch (kind) {
            case WISP -> {
                size = 0.14f + random.nextFloat() * 0.16f;
                maxAge = 18 + random.nextInt(16);
                setVelocity(vx, vy * 0.5 + 0.02 + random.nextDouble() * 0.02, vz);
                velocityMultiplier = 0.9f;
                gravityStrength = 0;
            }
            case SPARK -> {
                size = 0.035f + random.nextFloat() * 0.035f;
                maxAge = 14 + random.nextInt(16);
                setVelocity(vx * 1.5, vy + 0.03, vz * 1.5);
                velocityMultiplier = 0.88f;
                gravityStrength = -0.02f;
            }
            case EMBER -> {
                size = 0.03f + random.nextFloat() * 0.045f;
                maxAge = 18 + random.nextInt(26);
                setVelocity(vx * 0.6, Math.abs(vy) + 0.03 + random.nextDouble() * 0.03, vz * 0.6);
                velocityMultiplier = 0.94f;
                gravityStrength = -0.03f;
            }
            case STEAM -> {
                size = 0.2f + random.nextFloat() * 0.22f;
                maxAge = 16 + random.nextInt(18);
                setVelocity(vx, vy + 0.01, vz);
                velocityMultiplier = 0.86f;
                gravityStrength = -0.02f;
            }
            case BLAZE -> {
                size = 0.13f + random.nextFloat() * 0.12f;
                maxAge = 9 + random.nextInt(10);
                setVelocity(vx, vy + 0.02, vz);
                velocityMultiplier = 0.88f;
                gravityStrength = -0.09f;
                angle = prevAngle = (random.nextFloat() - 0.5f) * 0.5f;
            }
            case SPRAY -> {
                size = 0.035f + random.nextFloat() * 0.05f;
                maxAge = 26 + random.nextInt(18);
                setVelocity(vx, vy + 0.06, vz);
                velocityMultiplier = 0.98f;
                gravityStrength = 0.9f;
                angle = prevAngle = 0;
            }
            case BUBBLE -> {
                size = 0.04f + random.nextFloat() * 0.07f;
                maxAge = 20 + random.nextInt(26);
                setVelocity(vx * 0.7, vy * 0.5 + 0.03, vz * 0.7);
                velocityMultiplier = 0.9f;
                gravityStrength = -0.12f;
                angle = prevAngle = 0;
            }
            case RISE -> {
                size = 0.035f + random.nextFloat() * 0.05f;
                maxAge = 70 + random.nextInt(60);
                setVelocity(vx, vy + 0.004, vz);
                velocityMultiplier = 1;
                gravityStrength = -0.02f - random.nextFloat() * 0.03f;
                angle = prevAngle = 0;
            }
            case FLAKE, PETAL, CINDER -> {
                size = kind == Kind.FLAKE ? 0.05f + random.nextFloat() * 0.05f : 0.06f + random.nextFloat() * 0.05f;
                maxAge = 150 + random.nextInt(110);
                setVelocity(0, 0, 0);
                velocityMultiplier = 0.96f;
                gravityStrength = 0.022f + random.nextFloat() * 0.02f;
            }
            default -> {
                size = 0.05f + random.nextFloat() * 0.04f;
                maxAge = 24 + random.nextInt(10);
                setVelocity(vx, vy + 0.08, vz);
                velocityMultiplier = 0.98f;
                gravityStrength = 0.7f;
                angle = prevAngle = 0;
            }
        }
        collidesWithWorld = kind == Kind.DROP || kind == Kind.SPRAY || kind.drifts();
        scale = size;
        if (kind == Kind.STEAM) setSprite(sprites);
        else setSpriteForAge(sprites);
    }

    @Override
    public void tick() {
        super.tick();
        if (dead) return;
        if (kind != Kind.STEAM) setSpriteForAge(sprites);
        float t = age / (float) maxAge;
        if (kind == Kind.WISP) {
            prevAngle = angle;
            angle += spin;
            // Клуби закручуються, а не летять рівно
            velocityX += MathHelper.sin(phase + age * 0.35f) * 0.003;
            velocityZ += MathHelper.cos(phase + age * 0.35f) * 0.003;
            scale = size * (0.6f + 1.1f * MathHelper.sin(Math.min(1, t * 1.15f) * MathHelper.HALF_PI));
            alpha = 0.85f * (1 - t * t);
        } else if (kind == Kind.STEAM) {
            prevAngle = angle;
            angle += spin;
            scale = size * (0.5f + 1.9f * MathHelper.sin(t * MathHelper.HALF_PI));
            alpha = 0.55f * (1 - t) * Math.min(1, t * 7);
        } else if (kind == Kind.BLAZE) { // жовте гасне в червоне, язик тоншає
            velocityX += 0.004 * MathHelper.sin(phase + age * 0.7f);
            velocityZ += 0.004 * MathHelper.cos(phase * 1.4f + age * 0.6f);
            scale = size * (0.7f + 0.8f * MathHelper.sin(t * 2.4f)) * (1 - 0.5f * t);
            setColor(1, 1 - 0.55f * t, 1 - 0.8f * t);
            alpha = Math.min(1, (1 - t) * 2);
        } else if (kind == Kind.BUBBLE) {
            velocityX += 0.003 * MathHelper.sin(phase + age * 0.4f);
            velocityZ += 0.003 * MathHelper.cos(phase + age * 0.37f);
            scale = size * (0.6f + 0.6f * t);
            alpha = 0.8f * Math.min(1, (1 - t) * 6);
        } else if (kind == Kind.RISE) { // набухає, відривається й тане вгорі
            alpha = Math.min(1, t * 8) * Math.min(1, (1 - t) * 4) * 0.95f;
            scale = size * Math.min(1, 0.3f + t * 6);
        } else if (kind.drifts()) { // несе то в один бік, то в інший
            prevAngle = angle;
            if (!onGround) {
                angle += spin;
                velocityX += 0.0016 * MathHelper.sin(phase + age * 0.05f);
                velocityZ += 0.0016 * MathHelper.cos(phase * 1.7f + age * 0.043f);
            } else if (age < maxAge - 24) age = maxAge - 24;
            alpha = Math.min(1, t * 12) * Math.min(1, (maxAge - age) / 24f) * 0.92f;
        } else if (kind == Kind.EMBER) { // тремтить, мов від протягу, і гасне
            velocityX += 0.0035 * MathHelper.sin(phase + age * 0.5f);
            velocityZ += 0.0035 * MathHelper.cos(phase * 1.3f + age * 0.45f);
            alpha = Math.min(1, (1 - t) * 2.2f) * (0.8f + 0.2f * MathHelper.sin(phase + age * 1.3f));
            scale = size * (1 - 0.5f * t);
        } else if (kind == Kind.SPARK) {
            alpha = 1 - t;
            scale = size * (1 - 0.6f * t);
        } else if (onGround) {
            scale = size * 1.4f;
            alpha = 1 - t;
        }
    }

    /** Упритул до ока дим розчиняється, інакше він перетворюється на великі квадрати. */
    @Override
    public void buildGeometry(VertexConsumer out, Camera camera, float tickDelta) {
        double d = camera.getPos().distanceTo(new Vec3d(MathHelper.lerp(tickDelta, prevPosX, x), MathHelper.lerp(tickDelta, prevPosY, y), MathHelper.lerp(tickDelta, prevPosZ, z)));
        float whole = alpha, near = MathHelper.clamp((float) (d - 0.9) / 1.9f, 0, 1);
        if (near * whole < 0.02f) return;
        alpha = whole * near;
        super.buildGeometry(out, camera, tickDelta);
        alpha = whole;
    }

    @Override
    public int getBrightness(float tint) {
        return kind == Kind.SPARK || kind == Kind.EMBER || kind == Kind.BLAZE || kind == Kind.RISE || kind == Kind.FLAKE || kind == Kind.PETAL ? Liquid.BRIGHT : super.getBrightness(tint);
    }

    @Override
    public ParticleTextureSheet getType() {
        return ParticleTextureSheet.PARTICLE_SHEET_TRANSLUCENT;
    }
}
