package ua.shadowself.client;

import net.minecraft.client.model.ModelPart;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.render.entity.model.BipedEntityModel;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;
import ua.shadowself.RebelShadow;
import ua.shadowself.ShadowData;
import ua.shadowself.ShadowEntity;
import ua.shadowself.ShadowWeapon;
import ua.shadowself.ShadowWeaponItem;
import ua.shadowself.Skill;

import java.util.HashMap;
import java.util.Map;

/**
 * Рухи тіла: серії ударів, жести навичок, політ, біг тінню, стійка зі зброєю.
 * Кожен рух накладається на звичайну позу з плавним початком і кінцем.
 */
public class ShadowPose {
    public enum Act {
        SWEEP_LEFT(8), SWEEP_RIGHT(8), CHOP(9), SPIN(11), THRUST(7), JAB_RIGHT(6), JAB_LEFT(6), THROW(9),
        PUSH(11), RAISE(15), PULL(13), SLAM(12), ROAR(22), CROSS(18), RUSH(11), KNEEL(16), GRASP(16), LEAP(16);

        final int ticks;

        Act(int ticks) {
            this.ticks = ticks;
        }
    }

    private static class State {
        Act act;
        int start, chain, lastSwing = -100;
        float run, lastRun, fly, lastFly, stance, lastStance;
    }

    private static final Map<Integer, State> STATES = new HashMap<>();
    private static int clock;

    static void clear() {
        STATES.clear();
    }

    static void tick(ClientWorld world) {
        clock++;
        STATES.keySet().removeIf(id -> world.getEntityById(id) == null);
        for (AbstractClientPlayerEntity p : world.getPlayers()) {
            State s = STATES.computeIfAbsent(p.getId(), k -> new State());
            int flags = ua.shadowself.Net.flags(p);
            double dx = p.getX() - p.prevX, dz = p.getZ() - p.prevZ;
            float speed = (float) Math.sqrt(dx * dx + dz * dz);
            boolean form = (flags & ShadowData.FORM) != 0, wings = (flags & ShadowData.WINGS) != 0;
            boolean air = wings && !p.isOnGround() && !p.isTouchingWater() && !p.getAbilities().flying;
            s.lastRun = s.run;
            s.run = MathHelper.lerp(0.25f, s.run, form && speed > 0.2f && !p.isClimbing() ? 1 : 0);
            s.lastFly = s.fly;
            s.fly = MathHelper.lerp(0.16f, s.fly, air ? Math.min(1, 0.25f + speed * 1.4f) : 0);
            s.lastStance = s.stance;
            boolean longWeapon = p.getMainHandStack().getItem() instanceof ShadowWeaponItem w && (w.weapon == ShadowWeapon.SCYTHE || w.weapon == ShadowWeapon.SPEAR);
            s.stance = MathHelper.lerp(0.2f, s.stance, longWeapon && !form ? 1 : 0);
        }
    }

    public static void play(int entity, Act act) {
        State s = STATES.computeIfAbsent(entity, k -> new State());
        s.act = act;
        s.start = clock;
    }

    /** Наступний удар серії; повертає її номер, щоб слід у повітрі збігався з рухом. */
    static int swing(LivingEntity e, ShadowWeapon weapon) {
        State s = STATES.computeIfAbsent(e.getId(), k -> new State());
        s.chain = clock - s.lastSwing < 24 ? s.chain + 1 : 0;
        s.lastSwing = clock;
        int i = s.chain % 4;
        play(e.getId(), switch (weapon) {
            case GAUNTLETS -> i == 3 ? Act.SLAM : i % 2 == 0 ? Act.JAB_RIGHT : Act.JAB_LEFT;
            case SPEAR, JAVELIN -> i == 2 ? Act.SWEEP_LEFT : i == 3 ? Act.SPIN : Act.THRUST;
            case DAGGER -> i == 0 ? Act.SWEEP_LEFT : i == 1 ? Act.SWEEP_RIGHT : i == 2 ? Act.THRUST : Act.SPIN;
            default -> i == 0 ? Act.SWEEP_LEFT : i == 1 ? Act.SWEEP_RIGHT : i == 2 ? Act.CHOP : Act.SPIN;
        });
        return i;
    }

    public static int chain(int entity) {
        State s = STATES.get(entity);
        return s == null ? 0 : s.chain % 4;
    }

    static void skill(int entity, Skill k) {
        play(entity, switch (k) {
            case SCOUT, GUARD, DECOY, SPIKES, SPEAR_FOREST, UPPERCUT -> Act.KNEEL;
            case BIND, GUST, FEATHERS, FAN, RAPID, WEB -> Act.PUSH;
            case ABSORB -> Act.GRASP;
            case FEAR, BURST, WILL, SHADOW_BOOM, REAPER -> Act.ROAR;
            case GLOOM, VORTEX, RAIN, STARS, STEP -> Act.RAISE;
            case HARDEN, MIRROR -> Act.CROSS;
            case RAM, AIR_DASH, DASH, LUNGE, BACKSTAB, SWAP -> Act.RUSH;
            case DIVE, METEOR, DRAGON -> Act.LEAP;
            case SLAM -> Act.SLAM;
            case GRAB, SOUL_PULL -> Act.PULL;
            case BARRAGE -> Act.JAB_RIGHT;
            case THROW, TRIPLE, THUNDER, KNIVES -> Act.THROW;
            case BLADE_WAVE, HARVEST, CLAW, RETURN -> Act.SWEEP_LEFT;
            case WHIRL, REAP, ROT, DANCE -> Act.SPIN;
            case SKY_CLEAVE -> Act.CHOP;
        });
    }

    /** {час 0..1, вага 0..1} поточного руху або null. */
    private static float[] progress(State s, float tickDelta) {
        if (s == null || s.act == null) return null;
        float t = (clock - s.start + tickDelta) / s.act.ticks;
        if (t < 0 || t >= 1) return null;
        float in = Math.min(1, t * s.act.ticks / 1.6f), out = Math.min(1, (1 - t) * s.act.ticks / 3.2f);
        return new float[]{t, in * out * out * (3 - 2 * out)};
    }

    /** Жест для рідкої руки від першого лиця. */
    static float run(int entity, float tickDelta) {
        State s = STATES.get(entity);
        return s == null ? 0 : MathHelper.lerp(tickDelta, s.lastRun, s.run);
    }

    static Act current(int entity) {
        State s = STATES.get(entity);
        return progress(s, 0) == null ? null : s.act;
    }

    static float time(int entity, float tickDelta) {
        float[] p = progress(STATES.get(entity), tickDelta);
        return p == null ? 1 : p[0];
    }

    private static float ease(float t) {
        t = MathHelper.clamp(t, 0, 1);
        return t * t * (3 - 2 * t);
    }

    /** Замах і різкий рух: повільно назад, швидко вперед. */
    private static float snap(float t, float windup) {
        return t < windup ? -0.25f * ease(t / windup) : -0.25f + 1.25f * (1 - (float) Math.pow(1 - (t - windup) / (1 - windup), 3));
    }

    private static void set(ModelPart p, float w, float pitch, float yaw, float roll) {
        p.pitch = MathHelper.lerp(w, p.pitch, pitch);
        p.yaw = MathHelper.lerp(w, p.yaw, yaw);
        p.roll = MathHelper.lerp(w, p.roll, roll);
    }

    /** Поворот тулуба разом із плечима. */
    private static void twist(BipedEntityModel<?> m, float w, float yaw) {
        m.body.yaw = MathHelper.lerp(w, m.body.yaw, yaw);
        float s = MathHelper.sin(m.body.yaw) * 5, c = MathHelper.cos(m.body.yaw) * 5;
        m.rightArm.pivotZ = s;
        m.rightArm.pivotX = -c;
        m.leftArm.pivotZ = -s;
        m.leftArm.pivotX = c;
    }

    public static void apply(BipedEntityModel<?> m, LivingEntity e, float age, float tickDelta) {
        State s = STATES.get(e.getId());
        if (s == null) return;
        float stance = MathHelper.lerp(tickDelta, s.lastStance, s.stance), run = MathHelper.lerp(tickDelta, s.lastRun, s.run), fly = MathHelper.lerp(tickDelta, s.lastFly, s.fly);
        if (stance > 0.01f) { // довгу зброю тримають двома руками
            float breath = MathHelper.sin(age * 0.08f) * 0.03f;
            set(m.rightArm, stance, -0.75f + breath, -0.35f, 0.05f);
            set(m.leftArm, stance, -1.05f + breath, 0.62f, 0);
        }
        if (run > 0.01f) { // біг тінню: руки назад
            float shake = MathHelper.sin(age * 0.9f) * 0.06f;
            set(m.rightArm, run, 1.15f + shake, 0.18f, 0.14f);
            set(m.leftArm, run, 1.15f - shake, -0.18f, -0.14f);
        }
        if (fly > 0.01f) {
            float wave = MathHelper.sin(age * 0.22f) * 0.08f;
            set(m.rightArm, fly, 0.45f + wave, 0, 0.42f);
            set(m.leftArm, fly, 0.45f - wave, 0, -0.42f);
            set(m.rightLeg, fly, 0.22f + wave * 1.5f, 0, 0.05f);
            set(m.leftLeg, fly, 0.12f - wave * 1.5f, 0, -0.05f);
            m.head.pitch -= 0.55f * fly;
        }
        float[] p = progress(s, tickDelta);
        if (p != null) act(m, s.act, p[0], p[1]);
        m.hat.copyTransform(m.head);
    }

    private static void act(BipedEntityModel<?> m, Act a, float t, float w) {
        switch (a) {
            case SWEEP_LEFT, SWEEP_RIGHT -> {
                float k = snap(t, 0.25f), side = a == Act.SWEEP_LEFT ? 1 : -1;
                twist(m, w, side * (0.55f - 1.15f * k));
                set(m.rightArm, w, -1.45f - 0.25f * MathHelper.sin(k * 3), side * (1.15f - 2.2f * k) + m.body.yaw * 0.4f, 0.15f * side);
                set(m.leftArm, w * 0.8f, 0.35f + 0.3f * k, 0, -0.35f);
                set(m.rightLeg, w * 0.7f, -0.35f, 0.1f, 0.05f);
                set(m.leftLeg, w * 0.7f, 0.4f, 0, -0.05f);
            }
            case CHOP -> {
                float k = snap(t, 0.4f);
                twist(m, w, 0.15f);
                set(m.rightArm, w, -2.9f + 2.45f * k, -0.28f, 0);
                set(m.leftArm, w, -2.8f + 2.35f * k, 0.4f, 0);
                m.body.pitch = MathHelper.lerp(w, m.body.pitch, 0.35f * k);
                set(m.rightLeg, w * 0.8f, -0.45f * k, 0, 0.04f);
                set(m.leftLeg, w * 0.8f, 0.5f * k, 0, -0.04f);
            }
            case SPIN -> {
                set(m.rightArm, w, -1.5f, 0.75f, 0.2f);
                set(m.leftArm, w, -0.35f, 0, -1.15f);
                set(m.rightLeg, w * 0.8f, -0.25f, 0, 0.14f);
                set(m.leftLeg, w * 0.8f, 0.3f, 0, -0.14f);
            }
            case THRUST -> {
                float k = snap(t, 0.3f);
                twist(m, w, 0.65f - 1.2f * k);
                set(m.rightArm, w, -0.7f - 0.9f * k, -0.1f + m.body.yaw * -0.7f, 0);
                set(m.leftArm, w, -0.9f + 1.2f * k, 0.3f, -0.1f);
                set(m.rightLeg, w * 0.8f, -0.6f * k, 0, 0);
                set(m.leftLeg, w * 0.8f, 0.6f * k, 0, 0);
            }
            case JAB_RIGHT, JAB_LEFT -> {
                float k = snap(t, 0.25f), side = a == Act.JAB_RIGHT ? 1 : -1;
                twist(m, w, side * (0.4f - 0.95f * k));
                ModelPart hit = side > 0 ? m.rightArm : m.leftArm, keep = side > 0 ? m.leftArm : m.rightArm;
                set(hit, w, -0.8f - 0.85f * k, -0.12f * side, 0);
                set(keep, w, -1.5f + 0.35f * k, 0.55f * side, 0.2f * side);
            }
            case THROW -> {
                float k = snap(t, 0.4f);
                twist(m, w, 0.6f - 1.05f * k);
                set(m.rightArm, w, -2.75f + 1.9f * k, 0.3f - 0.5f * k, 0);
                set(m.leftArm, w, -1.4f + 1.7f * k, 0.25f, -0.15f);
                set(m.leftLeg, w * 0.8f, -0.4f * k, 0, 0);
                set(m.rightLeg, w * 0.8f, 0.45f * k, 0, 0);
            }
            case PUSH -> {
                float k = snap(t, 0.3f);
                twist(m, w, 0.35f * (1 - k) - 0.2f);
                set(m.leftArm, w, -0.9f - 0.68f * k, 0.12f, 0);
                set(m.rightArm, w * 0.8f, 0.4f * k, 0, 0.3f);
            }
            case RAISE -> {
                float k = ease(Math.min(1, t * 2.2f)), shake = MathHelper.sin(t * 40) * 0.04f * k;
                set(m.rightArm, w, -2.7f * k + shake, 0, 0.42f);
                set(m.leftArm, w, -2.7f * k - shake, 0, -0.42f);
                m.head.pitch = MathHelper.lerp(w, m.head.pitch, -0.55f * k);
            }
            case PULL, GRASP -> {
                float out = ease(Math.min(1, t * 3)), back = ease((t - 0.45f) / 0.4f);
                float reach = -1.6f * out + 0.9f * back;
                set(m.rightArm, w, reach, -0.2f - 0.35f * back, 0);
                set(m.leftArm, w, reach, 0.2f + 0.35f * back, 0);
                m.body.pitch = MathHelper.lerp(w, m.body.pitch, 0.22f * out - 0.35f * back);
            }
            case SLAM -> {
                float k = snap(t, 0.42f);
                set(m.rightArm, w, -3.0f + 2.5f * k, -0.2f, 0);
                set(m.leftArm, w, -3.0f + 2.5f * k, 0.2f, 0);
                m.body.pitch = MathHelper.lerp(w, m.body.pitch, 0.5f * k);
                set(m.rightLeg, w, -0.7f * k, 0.2f, 0.1f);
                set(m.leftLeg, w, 0.5f * k, -0.2f, -0.1f);
            }
            case ROAR -> {
                float k = snap(t, 0.3f), shake = MathHelper.sin(t * 60) * 0.05f;
                set(m.rightArm, w, 0.35f * k + shake, 0, 0.35f + 0.95f * k);
                set(m.leftArm, w, 0.35f * k - shake, 0, -0.35f - 0.95f * k);
                m.head.pitch = MathHelper.lerp(w, m.head.pitch, 0.45f - 1.05f * k);
                m.body.pitch = MathHelper.lerp(w, m.body.pitch, 0.25f - 0.4f * k);
            }
            case CROSS -> {
                float k = ease(Math.min(1, t * 3.5f));
                set(m.rightArm, w, -1.75f * k, -0.75f * k, 0);
                set(m.leftArm, w, -1.55f * k, 0.75f * k, 0);
                m.head.pitch = MathHelper.lerp(w, m.head.pitch, 0.25f);
            }
            case RUSH, LEAP -> {
                set(m.rightArm, w, 1.25f, 0.2f, 0.2f);
                set(m.leftArm, w, 1.25f, -0.2f, -0.2f);
                set(m.rightLeg, w * 0.8f, a == Act.LEAP ? 0.3f : -0.75f, 0, 0.05f);
                set(m.leftLeg, w * 0.8f, a == Act.LEAP ? 0.7f : 0.75f, 0, -0.05f);
            }
            case KNEEL -> {
                float k = ease(Math.min(1, t * 2.6f));
                m.body.pitch = MathHelper.lerp(w, m.body.pitch, 0.5f * k);
                set(m.rightArm, w, -0.95f * k, -0.1f, 0.05f);
                set(m.leftArm, w, 0.35f * k, 0, -0.35f);
                set(m.rightLeg, w, 0.75f * k, 0, 0.03f);
                set(m.leftLeg, w, -0.95f * k, 0, -0.06f);
                m.head.pitch = MathHelper.lerp(w, m.head.pitch, 0.2f);
            }
        }
    }

    /** Рух усього тіла: нахил у польоті й бігу, оберт, присідання. */
    public static void root(LivingEntity e, MatrixStack matrices, float tickDelta) {
        State s = STATES.get(e.getId());
        if (s == null) return;
        float run = MathHelper.lerp(tickDelta, s.lastRun, s.run), fly = MathHelper.lerp(tickDelta, s.lastFly, s.fly);
        float height = e.getHeight() * 0.5f, lean = run * 20 + fly * 52;
        float[] p = progress(s, tickDelta);
        if (p != null) {
            float t = p[0], w = p[1];
            switch (s.act) {
                case SPIN -> matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(360 * ease(t) * (t < 0.98f ? 1 : 0)));
                case RUSH -> lean += 30 * w;
                case LEAP -> lean += 38 * w;
                case KNEEL -> matrices.translate(0, -0.34f * ease(Math.min(1, t * 2.6f)) * w, 0);
                case SLAM -> matrices.translate(0, (t < 0.42f ? 0.2f * MathHelper.sin(t / 0.42f * MathHelper.PI) : -0.22f * w), 0);
                default -> {
                }
            }
        }
        if (lean > 0.1f) {
            matrices.translate(0, height, 0);
            matrices.multiply(RotationAxis.NEGATIVE_X.rotationDegrees(lean));
            matrices.translate(0, -height, 0);
        }
        if (fly > 0.05f && e instanceof PlayerEntity) matrices.translate(0, 0.07f * fly * MathHelper.sin((e.age + tickDelta) * 0.22f), 0);
    }

    public static boolean tracks(LivingEntity e) {
        return e instanceof PlayerEntity || e instanceof ShadowEntity || e instanceof RebelShadow;
    }
}
