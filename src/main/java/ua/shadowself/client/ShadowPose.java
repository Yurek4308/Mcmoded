package ua.shadowself.client;

import net.minecraft.client.model.ModelPart;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.model.BipedEntityModel;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.Arm;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import ua.shadowself.Act;
import ua.shadowself.RebelShadow;
import ua.shadowself.RiftShade;
import ua.shadowself.ShadowData;
import ua.shadowself.ShadowEntity;
import ua.shadowself.ShadowWeapon;
import ua.shadowself.ShadowWeaponItem;
import ua.shadowself.Skill;

import java.util.HashMap;
import java.util.Map;

/**
 * Оживляє скелет: серії ударів і жести навичок із {@link Moves}, а ще біг тінню, політ, бойова стійка.
 * Кожен рух перетікає з попереднього, руки ніколи не заходять у крила за спиною.
 */
public class ShadowPose {
    private static class State {
        Moves act, old;
        float oldTick, oldTurn;
        float start;
        int chain, lastSwing = -100, lastAct = -100;
        /** Завмирання в мить влучання: скільки тіків ще стояти й на якій частці тіка застигли. */
        int freeze;
        float held;
        float run, lastRun, fly, lastFly, stance, lastStance, guard, lastGuard;
        // Кадр, що малюється зараз: поза до удару, погляд, крила
        float[] base;
        float aim, wings, size = 1, legs = 1;
        boolean left;
    }

    private static final Map<Integer, State> STATES = new HashMap<>();
    private static int clock;

    static void clear() {
        STATES.clear();
    }

    /** Скільки триває рух; поки удар завмер у тілі ворога, час стоїть. */
    private static float now(State s, float tickDelta) {
        return clock - s.start + (s.freeze > 0 ? s.held : tickDelta);
    }

    /** Лезо зустріло тіло: рух завмирає на кілька тіків, а тоді продовжується з того самого місця. */
    static void freeze(int entity, int ticks, float tickDelta) {
        State s = STATES.get(entity);
        if (s == null || s.act == null || s.freeze > 0 || clock - s.start >= s.act.ticks) return;
        s.freeze = ticks;
        s.held = tickDelta;
    }

    /** Наскільки розлетілися уламки: удар розкидає їх уздовж леза, а тоді вони сходяться. */
    static float spread(int entity, float tickDelta) {
        State s = STATES.get(entity);
        if (s == null || s.act == null || s.act.cutTo > s.act.ticks) return 0;
        float t = now(s, tickDelta);
        return Moves.ease(MathHelper.clamp((t - s.act.cutFrom + 0.9f) / 1.5f, 0, 1)) * Moves.ease(MathHelper.clamp((s.act.cutTo + 4 - t) / 4, 0, 1));
    }

    private static State state(int entity) {
        return STATES.computeIfAbsent(entity, k -> new State());
    }

    private static ShadowWeapon weapon(LivingEntity e) {
        return e.getMainHandStack().getItem() instanceof ShadowWeaponItem w ? w.weapon : null;
    }

    static void tick(ClientWorld world) {
        clock++;
        STATES.keySet().removeIf(id -> world.getEntityById(id) == null);
        for (State s : STATES.values()) {
            if (s.freeze > 0) {
                s.start++;
                // Відмерзає рівно з тієї частки тіка, на якій застигло
                if (--s.freeze == 0) s.start -= s.held;
            }
            if (s.act != null && clock - s.start >= s.act.ticks) s.act = null;
        }
        for (AbstractClientPlayerEntity p : world.getPlayers()) {
            State s = state(p.getId());
            int flags = ua.shadowself.Net.flags(p);
            double dx = p.getX() - p.prevX, dz = p.getZ() - p.prevZ;
            float speed = (float) Math.sqrt(dx * dx + dz * dz);
            boolean form = (flags & ShadowData.FORM) != 0, wings = (flags & ShadowData.WINGS) != 0, water = p.isTouchingWater();
            boolean air = wings && !p.isOnGround() && !water && !p.getAbilities().flying && !p.hasVehicle();
            ShadowWeapon w = weapon(p);
            if (w == ShadowWeapon.GAUNTLETS && p.isUsingItem()) { // удар накопичується, поки тримають кнопку
                if (s.act != Moves.CHARGE) play(p.getId(), Moves.CHARGE);
                else if (clock - s.start > 5) s.start = clock - 5;
            }
            s.lastRun = s.run;
            s.run = MathHelper.lerp(0.25f, s.run, form && speed > 0.2f && !p.isClimbing() && !p.hasVehicle() ? 1 : 0);
            s.lastFly = s.fly;
            s.fly = MathHelper.lerp(0.16f, s.fly, air ? Math.min(1, 0.25f + speed * 1.4f) : 0);
            s.lastStance = s.stance;
            s.stance = MathHelper.lerp(0.2f, s.stance, w != null && long_(w) && !p.isUsingItem() && !water ? 1 : 0);
            s.lastGuard = s.guard;
            boolean ready = w != null && w != ShadowWeapon.BOW && clock - s.lastSwing < 70 && speed < 0.06f && p.isOnGround() && !p.isSneaking() && !p.hasVehicle() && (flags & ShadowData.MEDITATE) == 0;
            s.guard = MathHelper.lerp(0.22f, s.guard, ready ? 1 : 0);
        }
    }

    private static boolean long_(ShadowWeapon w) {
        return w == ShadowWeapon.SCYTHE || w == ShadowWeapon.SPEAR || w == ShadowWeapon.JAVELIN;
    }

    public static void play(int entity, Moves act) {
        State s = state(entity);
        float tick = clock - s.start;
        s.freeze = 0;
        if (s.act != null && tick < s.act.ticks) {
            s.old = s.act;
            s.oldTick = tick;
            s.oldTurn = MathHelper.wrapDegrees(s.act.sample(tick)[Moves.ROOT]);
        } else s.old = null;
        s.act = act;
        s.start = s.lastAct = clock;
    }

    /** Наступний удар серії; повертає його номер або -1, якщо попередній ще летить. */
    static int swing(LivingEntity e, ShadowWeapon weapon) {
        State s = state(e.getId());
        // Поки лезо в русі, новий замах не рве удар посередині
        if (s.act != null && s.act.cutTo < 9 && clock - s.start < s.act.cutTo - 0.5f && clock - s.lastSwing < 9) return -1;
        s.chain = clock - s.lastSwing < 26 ? s.chain + 1 : 0;
        s.lastSwing = clock;
        int i = s.chain % 4;
        play(e.getId(), switch (weapon) {
            case GAUNTLETS -> pick(i, Moves.FIST_1, Moves.FIST_2, Moves.FIST_3, Moves.SLAM);
            case SPEAR, JAVELIN -> pick(i, Moves.SPEAR_1, Moves.SPEAR_2, Moves.SCYTHE_1, Moves.SCYTHE_2);
            case DAGGER -> pick(i, Moves.DAGGER_1, Moves.DAGGER_2, Moves.DAGGER_3, Moves.DAGGER_4);
            case SCYTHE -> pick(i, Moves.SCYTHE_1, Moves.SCYTHE_2, Moves.SCYTHE_3, Moves.SCYTHE_4);
            case BOW -> Moves.SWIPE;
            case SWORD -> pick(i, Moves.SWORD_1, Moves.SWORD_2, Moves.SWORD_3, Moves.SWORD_4);
        });
        return i;
    }

    /** Особлива дія зброї або перетікання: серія при цьому не рветься. */
    static void act(int entity, Act a) {
        State s = state(entity);
        play(entity, switch (a) {
            case PARRY -> Moves.PARRY;
            case PARRIED -> Moves.PARRIED;
            case SOULS -> Moves.SOULS;
            case HOOK -> Moves.SPEAR_1;
            case HAUL -> Moves.HAUL;
            case MARK, THROW, MORPH_JAVELIN -> Moves.THROW;
            case JUMP -> Moves.DAGGER_3;
            case PUNCH -> Moves.PUNCH;
            case BLINK -> Moves.SWORD_3;
            case AWAKEN -> Moves.RAISE;
            case ROAR -> Moves.ROAR;
            case MORPH_DAGGER -> Moves.DAGGER_4;
            case MORPH_SWORD -> Moves.MORPH_SWORD;
            case MORPH_GAUNTLETS -> Moves.SLAM;
            case MORPH_SPEAR -> Moves.MORPH_SPEAR;
            case MORPH_BOW -> Moves.MORPH_BOW;
            case MORPH_SCYTHE -> Moves.MORPH_SCYTHE;
        });
        if (a.morph()) {
            s.chain = Math.max(0, s.chain) + 1;
            s.lastSwing = clock;
        }
    }

    private static Moves pick(int i, Moves... list) {
        return list[i];
    }

    static void skill(int entity, Skill k) {
        play(entity, switch (k) {
            case SCOUT, GUARD, DECOY, SPIKES, SPEAR_FOREST -> Moves.KNEEL;
            case BIND, GUST, FEATHERS, FAN, RAPID, WEB -> Moves.PUSH;
            case ABSORB -> Moves.GRASP;
            case FEAR, BURST, WILL, SHADOW_BOOM -> Moves.ROAR;
            case GLOOM, VORTEX, RAIN, STARS, STEP -> Moves.RAISE;
            case HARDEN, MIRROR -> Moves.CROSS;
            case RAM, AIR_DASH, DASH, SWAP -> Moves.RUSH;
            case DIVE, METEOR, DRAGON -> Moves.LEAP;
            case SLAM -> Moves.SLAM;
            case GRAB, SOUL_PULL, RETURN -> Moves.PULL;
            case BARRAGE -> Moves.FIST_1;
            case UPPERCUT -> Moves.FIST_3;
            case THROW, TRIPLE, THUNDER -> Moves.THROW;
            case CLAW, KNIVES -> Moves.SWIPE;
            case LUNGE -> Moves.SPEAR_1;
            case BACKSTAB -> Moves.DAGGER_3;
            case ROT -> Moves.DAGGER_2;
            case DANCE -> Moves.DAGGER_4;
            case BLADE_WAVE -> Moves.SWORD_2;
            case WHIRL -> Moves.SWORD_4;
            case SKY_CLEAVE -> Moves.SWORD_3;
            case HARVEST -> Moves.SCYTHE_1;
            case REAP -> Moves.SCYTHE_4;
            case REAPER -> Moves.SCYTHE_3;
        });
    }

    // ---- Що відбувається зараз ----

    static float run(int entity, float tickDelta) {
        State s = STATES.get(entity);
        return s == null ? 0 : MathHelper.lerp(tickDelta, s.lastRun, s.run);
    }

    static Moves current(int entity) {
        State s = STATES.get(entity);
        return s == null || s.act == null || clock - s.start >= s.act.ticks ? null : s.act;
    }

    /** Скільки тіків триває рух. */
    static float time(int entity, float tickDelta) {
        State s = STATES.get(entity);
        return s == null ? 0 : now(s, tickDelta);
    }

    static Moves previous(int entity) {
        State s = STATES.get(entity);
        return s == null ? null : s.old;
    }

    static float previousTime(int entity) {
        State s = STATES.get(entity);
        return s == null ? 0 : s.oldTick;
    }

    // ---- Скелет ----

    private static void read(ModelPart m, float[] p, int i) {
        p[i] = m.pivotX;
        p[i + 1] = m.pivotY;
        p[i + 2] = m.pivotZ;
        p[i + 3] = m.pitch;
        p[i + 4] = m.yaw;
        p[i + 5] = m.roll;
    }

    private static void write(ModelPart m, float[] p, int i) {
        m.setPivot(p[i], p[i + 1], p[i + 2]);
        m.setAngles(p[i + 3], p[i + 4], p[i + 5]);
    }

    public static void apply(BipedEntityModel<?> m, LivingEntity e, float age, float tickDelta) {
        // Модель спільна для всіх гравців, а гра сама скидає не все
        m.body.pivotX = m.body.pivotZ = m.body.roll = 0;
        m.head.pivotX = m.head.pivotZ = m.head.roll = 0;
        State s = STATES.get(e.getId());
        if (s == null) {
            m.hat.copyTransform(m.head);
            return;
        }
        float[] pose = new float[Moves.SIZE];
        read(m.head, pose, Moves.HEAD);
        read(m.body, pose, Moves.BODY);
        read(m.rightArm, pose, Moves.RIGHT_ARM);
        read(m.leftArm, pose, Moves.LEFT_ARM);
        read(m.rightLeg, pose, Moves.RIGHT_LEG);
        read(m.leftLeg, pose, Moves.LEFT_LEG);
        s.left = e.getMainArm() == Arm.LEFT;
        s.size = e instanceof PlayerEntity ? 0.9375f : 1;
        s.wings = e instanceof RebelShadow r ? (!r.isClone() && r.phase() >= 3 ? 1 : 0) : ShadowAnim.get(e.getId(), ShadowData.WINGS, tickDelta);
        s.aim = MathHelper.clamp(e.getPitch(tickDelta), -60, 60) * MathHelper.RADIANS_PER_DEGREE * 0.65f;
        // На бігу ноги біжать далі, б'є лише корпус; верхи й у воді так само
        s.legs = e.hasVehicle() || e.isSwimming() || e.isTouchingWater() ? 0 : 1 - MathHelper.clamp((e.limbAnimator.getSpeed(tickDelta) - 0.12f) * 2.4f, 0, 1);
        if (s.left) Moves.mirror(pose);
        locomotion(s, pose, e, age, tickDelta);
        s.base = pose;
        ShadowWeapon w = weapon(e);
        pose = solve(s, w, now(s, tickDelta));
        if (s.left) Moves.mirror(pose);
        write(m.head, pose, Moves.HEAD);
        write(m.body, pose, Moves.BODY);
        write(m.rightArm, pose, Moves.RIGHT_ARM);
        write(m.leftArm, pose, Moves.LEFT_ARM);
        write(m.rightLeg, pose, Moves.RIGHT_LEG);
        write(m.leftLeg, pose, Moves.LEFT_LEG);
        m.hat.copyTransform(m.head);
    }

    /** Постава між ударами. */
    private static void locomotion(State s, float[] p, LivingEntity e, float age, float tickDelta) {
        float stance = MathHelper.lerp(tickDelta, s.lastStance, s.stance), run = MathHelper.lerp(tickDelta, s.lastRun, s.run);
        float fly = MathHelper.lerp(tickDelta, s.lastFly, s.fly), guard = MathHelper.lerp(tickDelta, s.lastGuard, s.guard);
        float breath = MathHelper.sin(age * 0.09f) * 0.03f;
        ShadowWeapon w = weapon(e);
        if (run > 0.01f) { // біг тінню: корпус уперед, руки назад
            float shake = MathHelper.sin(age * 0.9f) * 0.06f, armed = w == null ? 1 : 0.45f;
            Moves.angle(p, Moves.RIGHT_ARM, run * armed, 1.15f + shake, 0.18f, 0.14f);
            Moves.angle(p, Moves.LEFT_ARM, run, 1.15f - shake, -0.18f, -0.14f);
        }
        if (guard > 0.01f) { // щойно билися: ноги ширше, корпус боком, зброя напоготові
            float[] base = p.clone();
            boolean fists = w == ShadowWeapon.GAUNTLETS;
            Moves.torso(p, base, guard, 0.14f + breath * 0.5f, fists ? 0.2f : 0.32f, 0);
            Moves.angle(p, Moves.RIGHT_LEG, guard, 0.3f, 0.1f, 0.1f);
            Moves.angle(p, Moves.LEFT_LEG, guard, -0.32f, -0.05f, -0.09f);
            if (fists) {
                Moves.angle(p, Moves.RIGHT_ARM, guard, -1.35f + breath, -0.35f, 0);
                Moves.angle(p, Moves.LEFT_ARM, guard, -1.6f - breath, 0.1f, 0);
            } else if (stance < 0.5f) {
                Moves.angle(p, Moves.RIGHT_ARM, guard, -0.5f + breath, 0.25f, 0);
                Moves.angle(p, Moves.LEFT_ARM, guard, -0.42f - breath, 0.1f, -0.14f);
            }
        }
        if (stance > 0.01f && run < 0.5f) { // довгу зброю тримають двома руками
            float hold = stance * (1 - run);
            Moves.angle(p, Moves.RIGHT_ARM, hold, -0.62f + breath, -0.3f + p[Moves.BODY + 4], 0.05f);
            if (w != null && long_(w)) {
                Rig.Gear g = Rig.gear(w);
                float[] at = Rig.point(Rig.held(p, null, 0, 0, 0, g), w == ShadowWeapon.SCYTHE ? 0 : g.second(), 0);
                Moves.reach(p, Moves.LEFT_ARM, hold, new float[]{at[0] * 16, at[1] * 16, at[2] * 16});
            }
        }
        if (fly > 0.01f) {
            float wave = MathHelper.sin(age * 0.22f) * 0.08f;
            Moves.angle(p, Moves.RIGHT_ARM, fly, 0.05f + wave, 0, 0.38f);
            Moves.angle(p, Moves.LEFT_ARM, fly, 0.05f - wave, 0, -0.38f);
            Moves.angle(p, Moves.RIGHT_LEG, fly, 0.22f + wave * 1.5f, 0, 0.05f);
            Moves.angle(p, Moves.LEFT_LEG, fly, 0.12f - wave * 1.5f, 0, -0.05f);
            p[Moves.HEAD + 3] -= 0.55f * fly;
        }
    }

    /** Поза в мить tick поточного руху, для правші. */
    private static float[] solve(State s, ShadowWeapon w, float tick) {
        float[] pose = s.base.clone();
        Moves act = s.act;
        if (act != null && tick < act.ticks) {
            if (s.old != null && tick < 1.4f) s.old.apply(pose, s.base, s.oldTick, s.old.weight(s.oldTick), s.legs, s.aim);
            float weight = act.weight(tick);
            act.apply(pose, s.base, tick, weight, s.legs, act.cuts() ? s.aim : s.aim * 0.5f);
            if (act.both && w != null && w != ShadowWeapon.BOW) {
                Rig.Gear g = Rig.gear(w);
                float[] at = Rig.point(Rig.held(pose, act, tick, weight, s.aim, g), g.second(), 0);
                Moves.reach(pose, Moves.LEFT_ARM, weight, new float[]{at[0] * 16, at[1] * 16, at[2] * 16});
            }
        }
        Moves.clearOfWings(pose, Moves.RIGHT_ARM, s.wings);
        Moves.clearOfWings(pose, Moves.LEFT_ARM, s.wings);
        return pose;
    }

    private static float[] body(State s, float tick) {
        float[] b = Rig.body(s.act, tick, s.legs);
        if (s.old != null && tick < 1.4f) b[0] += s.oldTurn * (1 - Moves.ease(Math.min(1, tick / 1.4f)));
        return b;
    }

    /** Рух усього тіла: нахил у польоті й бігу, оберт, крок уперед, присідання. */
    public static void root(LivingEntity e, MatrixStack matrices, float tickDelta) {
        State s = STATES.get(e.getId());
        if (s == null) return;
        float run = MathHelper.lerp(tickDelta, s.lastRun, s.run), fly = MathHelper.lerp(tickDelta, s.lastFly, s.fly);
        float height = e.getHeight() * 0.5f, lean = run * 20 + fly * 46;
        if (fly > 0.05f && e instanceof PlayerEntity) matrices.translate(0, 0.07f * fly * MathHelper.sin((e.age + tickDelta) * 0.22f), 0);
        if (lean > 0.1f) {
            matrices.translate(0, height, 0);
            matrices.multiply(RotationAxis.NEGATIVE_X.rotationDegrees(lean));
            matrices.translate(0, -height, 0);
        }
        float tick = now(s, tickDelta);
        if (s.act == null || tick >= s.act.ticks || e.hasVehicle()) return;
        float[] m = Rig.bodyMatrix(body(s, tick));
        matrices.multiplyPositionMatrix(joml(e.getMainArm() == Arm.LEFT ? Rig.mirrored(m) : m));
        matrices.peek().getNormalMatrix().mul(new Matrix3f(joml(e.getMainArm() == Arm.LEFT ? Rig.mirrored(m) : m)));
    }

    public static boolean tracks(LivingEntity e) {
        return e instanceof PlayerEntity || e instanceof ShadowEntity || e instanceof RebelShadow || e instanceof RiftShade;
    }

    private static Matrix4f joml(float[] m) {
        return new Matrix4f(m[0], m[4], m[8], m[12], m[1], m[5], m[9], m[13], m[2], m[6], m[10], m[14], m[3], m[7], m[11], m[15]);
    }

    static void multiply(MatrixStack matrices, float[] m) {
        Matrix4f j = joml(m);
        matrices.multiplyPositionMatrix(j);
        matrices.peek().getNormalMatrix().mul(new Matrix3f(j));
    }

    // ---- Зброя в руці ----

    /** Слід того ж кольору, що й край леза. */
    private static int color(LivingEntity e) {
        return e instanceof RebelShadow ? RebelRenderer.RED : WeaponRenderer.color(e.getMainHandStack());
    }

    /** Кисть повертає лезо в площину удару. Матриця вже в кисті. */
    public static void wrist(LivingEntity e, ShadowWeapon w, Arm arm, MatrixStack matrices, float tickDelta) {
        State s = STATES.get(e.getId());
        if (s == null || s.act == null || s.base == null || arm != e.getMainArm() || w == ShadowWeapon.BOW || w == ShadowWeapon.GAUNTLETS) return;
        float tick = now(s, tickDelta);
        if (tick >= s.act.ticks) return;
        float[] m = Rig.wrist(Rig.hand(solve(s, w, tick)), s.act, tick, s.act.weight(tick), s.aim, Rig.gear(w));
        wrists++;
        if (m != null) multiply(matrices, s.left ? Rig.mirrored(m) : m);
    }

    /** Скільки разів спрацював кожен гачок: перевірка в грі дивиться, що всі вони на місці. */
    public static int wrists, trails, views;

    private static final int STEPS = 24;
    private static final float LASTS = 2.7f;

    /** Слід за вістрям: справжній шлях леза за останні миті, а не намальована окремо дуга. Матриця - простір моделі. */
    public static void trail(LivingEntity e, ShadowWeapon w, Arm arm, MatrixStack matrices, VertexConsumerProvider buffers, int light, float tickDelta) {
        State s = STATES.get(e.getId());
        if (s == null || s.act == null || s.base == null || arm != e.getMainArm() || w == ShadowWeapon.BOW) return;
        if (w == ShadowWeapon.GAUNTLETS) {
            punches(s, e, matrices, buffers, light, tickDelta);
            return;
        }
        if (!s.act.cuts()) return;
        float now = now(s, tickDelta), from = Math.max(s.act.cutFrom, now - LASTS), to = Math.min(now, s.act.cutTo + 0.4f);
        if (to - from < 0.05f || now >= s.act.ticks) return;
        Rig.Gear g = Rig.gear(w);
        float[] here = body(s, now);
        Vector3f[] in = new Vector3f[STEPS], out = new Vector3f[STEPS];
        float[] fresh = new float[STEPS];
        for (int i = 0; i < STEPS; i++) {
            float t = MathHelper.lerp(i / (STEPS - 1f), from, to);
            float[] m = Rig.mul(Rig.between(here, body(s, t), s.size), Rig.held(solve(s, w, t), s.act, t, s.act.weight(t), s.aim, g));
            float[][] b = Rig.blade(m, g);
            float side = s.left ? -1 : 1;
            in[i] = new Vector3f(b[0][0] * side, b[0][1], b[0][2]);
            out[i] = new Vector3f(b[1][0] * side, b[1][1], b[1][2]);
            fresh[i] = 1 - (now - t) / LASTS;
        }
        trails++;
        BladeTrail.draw(matrices, buffers, light, e.age + tickDelta, color(e), -1, in, out, fresh, s.act.thrusts(), s.chain % 4 == 3);
    }

    /** Хвіст за кожним кулаком, що б'є. */
    private static void punches(State s, LivingEntity e, MatrixStack matrices, VertexConsumerProvider buffers, int light, float tickDelta) {
        boolean right = s.act != Moves.FIST_2, both = s.act == Moves.SLAM;
        if (!both && s.act != Moves.FIST_1 && s.act != Moves.FIST_2 && s.act != Moves.FIST_3 && s.act != Moves.PUNCH) return;
        float now = now(s, tickDelta), from = Math.max(s.act.cutFrom, now - LASTS), to = Math.min(now, s.act.cutTo);
        if (to - from < 0.05f || now >= s.act.ticks) return;
        float[] here = body(s, now), fresh = new float[STEPS];
        for (int hand = 0; hand < 2; hand++) {
            if (!both && hand == 0 != right) continue;
            Vector3f[] path = new Vector3f[STEPS];
            for (int i = 0; i < STEPS; i++) {
                float t = MathHelper.lerp(i / (STEPS - 1f), from, to);
                float[] m = Rig.mul(Rig.between(here, body(s, t), s.size), Rig.part(solve(s, ShadowWeapon.GAUNTLETS, t), hand == 0 ? Moves.RIGHT_ARM : Moves.LEFT_ARM));
                float[] at = Rig.at(m, hand == 0 ? -0.0625f : 0.0625f, 0.55f, 0);
                path[i] = new Vector3f(s.left ? -at[0] : at[0], at[1], at[2]);
                fresh[i] = 1 - (now - t) / LASTS;
            }
            BladeTrail.comet(matrices, buffers, light, e.age + tickDelta, color(e), -1, path, fresh, 0.2f);
        }
    }

    /** Від першого лиця: зброя й слід за нею. Матриця - осі камери. */
    public static void firstPerson(LivingEntity e, ShadowWeapon w, Arm arm, MatrixStack matrices, VertexConsumerProvider buffers, int light, float tickDelta) {
        State s = state(e.getId());
        Rig.Gear g = Rig.gear(w);
        Moves act = current(e.getId());
        float tick = now(s, tickDelta), breath = MathHelper.sin((e.age + tickDelta) * 0.08f) * 0.008f, side = arm == Arm.LEFT ? -1 : 1;
        if (act != null && act.cuts()) {
            float from = Math.max(act.cutFrom, tick - LASTS), to = Math.min(tick, act.cutTo + 0.4f);
            if (to - from > 0.05f) {
                Vector3f[] in = new Vector3f[STEPS], out = new Vector3f[STEPS];
                float[] fresh = new float[STEPS], display = Rig.display(g);
                for (int i = 0; i < STEPS; i++) {
                    float t = MathHelper.lerp(i / (STEPS - 1f), from, to);
                    float[][] b = Rig.blade(Rig.mul(Rig.view(act, t, s.old, s.oldTick, g, breath), display), g);
                    in[i] = new Vector3f(b[0][0] * side, b[0][1], b[0][2]);
                    out[i] = new Vector3f(b[1][0] * side, b[1][1], b[1][2]);
                    fresh[i] = 1 - (tick - t) / LASTS;
                }
                BladeTrail.draw(matrices, buffers, light, e.age + tickDelta, color(e), 1, in, out, fresh, act.thrusts(), s.chain % 4 == 3);
            }
        }
        views++;
        float[] m = Rig.view(act, tick, act == null ? null : s.old, s.oldTick, g, breath);
        multiply(matrices, arm == Arm.LEFT ? Rig.mirrored(m) : m);
    }
}
