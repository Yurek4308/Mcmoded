package ua.shadowself.client;

import net.minecraft.client.model.ModelPart;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.model.BipedEntityModel;
import net.minecraft.client.render.entity.model.PlayerEntityModel;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.Saddleable;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.vehicle.BoatEntity;
import net.minecraft.util.Arm;
import net.minecraft.util.Hand;
import net.minecraft.util.UseAction;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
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
        int chain, lastSwing = -100, lastAct = -100, struck = -100;
        /** Завмирання в мить влучання: скільки тіків ще стояти й на якій частці тіка застигли. */
        int freeze;
        /** До якого тіка кружляє ланцюг. */
        int mill;
        float held;
        float run, lastRun, fly, lastFly, guard, lastGuard;
        /** Зброю тримають у стійці, а не як звичайний предмет; haste - на бігу. */
        float calm, lastCalm, haste, lastHaste;
        /** Хода: у повітрі, вгору чи вниз, приземлення, присід, лежачи, задки, біг стіною; own - наскільки ноги й руки слухаються мода. */
        final float[] body = new float[BODY], lastBody = new float[BODY];
        int falling;
        double sink;
        float paced, course;
        /** Залишок попереднього руху й лічильник змін. */
        final Flow flow = new Flow();
        /** Поза, яку справді намальовано, і мить руху, в яку. */
        float[] shown;
        float shownAt;
        int changes;
        // Кадр, що малюється зараз: поза до удару, погляд, крила
        float[] base;
        /** {лезо, край, вага} стійки. */
        final float[] stance = new float[7];
        float aim, wings, size = 1, legs = 1;
        boolean left;
    }

    private static final int AIR = 0, RISE = 1, FALL = 2, LAND = 3, CROUCH = 4, PRONE = 5, BACK = 6, WALL = 7, OWN = 8,
            /** Розгін і поворот, драбина й плавання; REACH і STROKE - накопичені кроки рук. */
            PUSH = 9, TURN = 10, CLIMB = 11, REACH = 12, SWIM = 13, STROKE = 14, FAST = 15, TREAD = 16, EAT = 17, BODY = 18;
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
            if (s.act != null && clock - s.start >= s.act.ticks) {
                s.act = null;
                s.changes++;
            }
        }
        for (Entity entity : world.getEntities()) {
            if (!(entity instanceof LivingEntity p) || !tracks(p)) continue;
            ShadowWeapon w = weapon(p);
            boolean player = p instanceof PlayerEntity;

            State s = state(p.getId());
            int flags = p instanceof PlayerEntity h ? ua.shadowself.Net.flags(h) : 0;
            double dx = p.getX() - p.prevX, dz = p.getZ() - p.prevZ;
            float speed = (float) Math.sqrt(dx * dx + dz * dz);
            boolean form = (flags & ShadowData.FORM) != 0, wings = (flags & ShadowData.WINGS) != 0, water = p.isTouchingWater();
            boolean air = wings && !p.isOnGround() && !water && !((PlayerEntity) p).getAbilities().flying && !p.hasVehicle();
            if (player && w == ShadowWeapon.GAUNTLETS && p.isUsingItem()) { // удар накопичується, поки тримають кнопку
                if (s.act != Moves.CHARGE) play(p.getId(), Moves.CHARGE);
                else if (clock - s.start > 5) s.start = clock - 5;
            }
            if (player && w == ShadowWeapon.CHAIN && p.isUsingItem()) s.mill = clock + 2;
            if (s.mill > clock && w == ShadowWeapon.CHAIN) { // млин: рука малює коло за колом
                if (s.act != Moves.CHAIN_SPIN) play(p.getId(), Moves.CHAIN_SPIN);
                else if (clock - s.start >= 15) s.start += 12;
            } else if (s.act == Moves.CHAIN_SPIN && clock - s.start < 15) s.start = clock - 15;
            s.lastRun = s.run;
            s.run = MathHelper.lerp(0.25f, s.run, form && speed > 0.2f && !p.isClimbing() && !p.hasVehicle() ? 1 : 0);
            s.lastFly = s.fly;
            s.fly = MathHelper.lerp(0.16f, s.fly, air ? Math.min(1, 0.25f + speed * 1.4f) : 0);
            boolean free = !p.isUsingItem() && !p.isSwimming() && !p.isFallFlying() && !p.isSleeping() && !p.isClimbing() && (flags & ShadowData.MEDITATE) == 0;
            s.lastCalm = s.calm;
            s.calm = MathHelper.lerp(0.24f, s.calm, w != null && Rig.stances(w) != null && free ? 1 : 0);
            s.lastHaste = s.haste;
            s.haste = MathHelper.lerp(0.2f, s.haste, (p.isSprinting() || form) && speed > 0.17f && !p.hasVehicle() && !water ? 1 : 0);
            gait(s, p, flags, speed);
            ghost(s, p, w);
            holds(s, p, flags);
            s.lastGuard = s.guard;
            boolean fights = clock - s.lastSwing < 70 || p instanceof MobEntity m && m.isAttacking();
            boolean ready = w != null && w != ShadowWeapon.BOW && fights && free && !p.hasVehicle();
            s.guard = MathHelper.lerp(0.22f, s.guard, ready ? 1 : 0);
        }
    }

    private static float ease(float now, float want, float k) {
        return now + (want - now) * k;
    }

    /** Що тіло робить цього тіка; усе згладжене, щоб переходи не смикались. */
    private static void gait(State s, LivingEntity p, int flags, float speed) {
        System.arraycopy(s.body, 0, s.lastBody, 0, BODY);
        float[] b = s.body;
        double up = MathHelper.clamp(p.getY() - p.prevY, -3, 1.5);
        boolean flies = p instanceof PlayerEntity h && h.getAbilities().flying, wet = p.isTouchingWater() || p.isInLava();
        boolean air = !p.isOnGround() && !wet && !p.isClimbing() && !p.hasVehicle() && !p.isFallFlying() && !(p instanceof ShadowEntity);
        s.falling = air && up < -0.08 ? s.falling + 1 : 0;
        b[AIR] = ease(b[AIR], air ? 1 : 0, air ? 0.5f : 0.6f);
        b[RISE] = ease(b[RISE], flies ? -0.35f : (float) MathHelper.clamp(up * 2.8, -1, 1), 0.45f);
        b[FALL] = ease(b[FALL], Math.min(1, s.falling / 22f), 0.3f);
        // Приземлення: що швидше летів, то глибший присід
        if (!air && s.lastBody[AIR] > 0.4f && s.sink < -0.3 && p.isOnGround()) b[LAND] = (float) MathHelper.clamp(0.22 - s.sink * 0.75, 0.25, 1);
        else b[LAND] = b[LAND] * 0.74f;
        s.sink = air ? up : 0;
        b[CROUCH] = ease(b[CROUCH], p.isInSneakingPose() ? 1 : 0, 0.45f);
        b[PRONE] = ease(b[PRONE], p.isInSwimmingPose() && !wet && !p.isFallFlying() || ua.shadowself.Limbs.crawls(p) ? 1 : 0, 0.4f);
        float a = p.bodyYaw * MathHelper.RADIANS_PER_DEGREE;
        double along = -(p.getX() - p.prevX) * MathHelper.sin(a) + (p.getZ() - p.prevZ) * MathHelper.cos(a);
        b[BACK] = ease(b[BACK], along < -0.04 ? 1 : 0, 0.3f);
        b[WALL] = ease(b[WALL], (flags & ShadowData.WALL_LEFT) != 0 ? -1 : (flags & ShadowData.WALL_RIGHT) != 0 ? 1 : 0, 0.35f);
        boolean climbs = p.isClimbing() && !p.isOnGround() && !flies, swims = p.isInSwimmingPose() && wet && !p.isFallFlying(), floats = wet && !swims && !p.isOnGround() && !climbs && !flies && !p.hasVehicle() && !(p instanceof ShadowEntity);
        double dx = p.getX() - p.prevX, dy = p.getY() - p.prevY, dz = p.getZ() - p.prevZ;
        float whole = (float) Math.sqrt(dx * dx + dy * dy + dz * dz), turned = MathHelper.wrapDegrees(p.bodyYaw - s.course);
        s.course = p.bodyYaw;
        float gain = MathHelper.clamp((speed - s.paced) * 9, -1, 1);
        s.paced = ease(s.paced, Math.min(speed, 0.8f), 0.4f);
        b[PUSH] = ease(b[PUSH], p.isOnGround() && !p.hasVehicle() && speed < 1.2f ? gain * (1 - 2 * b[BACK]) : 0, 0.42f);
        b[TURN] = ease(b[TURN], p.isOnGround() && !p.hasVehicle() ? MathHelper.clamp(turned * speed * 0.3f, -1, 1) : 0, 0.28f);
        b[CLIMB] = ease(b[CLIMB], climbs ? 1 : 0, 0.35f);
        b[REACH] += climbs ? (float) MathHelper.clamp(dy, -0.3, 0.3) * 5.2f : 0;
        b[SWIM] = ease(b[SWIM], swims ? 1 : 0, 0.25f);
        b[FAST] = ease(b[FAST], swims && whole > 0.42f ? 1 : 0, 0.14f);
        b[STROKE] += swims ? Math.min(0.52f, 0.1f + whole * 0.95f) : 0;
        b[TREAD] = ease(b[TREAD], floats ? 1 : 0, 0.2f);
        b[EAT] = ease(b[EAT], p.isUsingItem() && feeds(p) ? 1 : 0, 0.4f);
        boolean own = !p.hasVehicle() && !p.isFallFlying() && !p.isSleeping() && !p.isUsingRiptide() && !(p.isInSwimmingPose() && wet) && !p.isClimbing() && p.deathTime == 0 && (flags & (ShadowData.MEDITATE | ShadowData.PUDDLE)) == 0;
        b[OWN] = ease(b[OWN], own ? 1 : 0, 0.5f);
    }

    private static boolean feeds(LivingEntity p) {
        UseAction a = p.getActiveItem().getUseAction();
        return a == UseAction.EAT || a == UseAction.DRINK;
    }

    /** Швидкі рухи лишають відбитки тіла. */
    private static void ghost(State s, LivingEntity p, ShadowWeapon w) {
        if (s.act == null || s.base == null || p.isInvisible()) return;
        float t = clock - s.start;
        String n = s.act.name();
        boolean fast = n.startsWith("ROLL_") && !s.act.cuts() && !s.act.fists() || n.startsWith("DASH") || s.act == Moves.SLIDE && t <= 5 && clock % 2 == 0 || n.startsWith("RUN_") && t < 6 || n.startsWith("FALL_") && t < 7 && t > 2 || n.startsWith("DRAW_") && t > 4 && t < 9 || n.startsWith("MORPH_") && t < 8 && t > 1 || s.act == Moves.WALL_JUMP && t < 7;
        if (!fast || t >= s.act.ticks) return;
        float[] pose = solve(s, w, t);
        if (s.left) Moves.mirror(pose);
        float[] body = Rig.bodyMatrix(body(s, t)), model = Rig.mul(Rig.rotY(180 - p.bodyYaw), s.left ? Rig.mirrored(body) : body, Rig.model(s.size));
        Ghosts.add(p, pose, model, w == null ? Forge.skin(0) : skin(p), n.startsWith("DRAW_") ? 0.4f : 0.75f);
    }

    /** Рухи, що тривають, доки триває сам стан: підкат на землі, замах у падінні. */
    /** До землі менше двох тіків: пора опускати зброю, щоб лезо й ноги торкнулись її разом. */
    private static boolean lands(LivingEntity p) {
        double fall = Math.min(p.getVelocity().y, p.getY() - p.prevY);
        return fall < -0.1 && !p.getWorld().isSpaceEmpty(p, p.getBoundingBox().offset(0, fall * 1.7, 0));
    }

    private static void holds(State s, LivingEntity p, int flags) {
        float t = clock - s.start;
        if ((flags & ShadowData.LOW) != 0) {
            if (s.act == null || s.act != Moves.SLIDE && !s.act.name().startsWith("SLIDE_") || s.act != Moves.SLIDE && t >= s.act.ticks - 3) {
                boolean on = s.act != null && s.act != Moves.SLIDE && s.act.tumbles();
                play(p.getId(), Moves.SLIDE);
                if (on) s.start = clock - 5;
            } else if (s.act == Moves.SLIDE && t > 5) s.start = clock - 5;
        }
        if (s.act != null && s.act.name().startsWith("FALL_") && t > 3 && !p.isOnGround() && !p.isTouchingWater() && !p.isClimbing() && t < 60 && !lands(p)) s.start = clock - 3.4f;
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
        s.changes++;
        s.start = s.lastAct = clock;
    }

    /** Чи лезо ще летить: поки так, новий удар не починається. */
    static boolean cutting(int entity) {
        State s = STATES.get(entity);
        return s != null && s.act != null && s.act.cutTo < 9 && clock - s.start < s.act.cutTo - 0.5f && clock - s.lastSwing < 9;
    }

    /** Скільки тіків лишилось, поки удар цієї істоти долетить; 0 - уже долетів або вона нічим не махає. */
    static float untilContact(int entity, float tickDelta) {
        State s = STATES.get(entity);
        if (s == null || s.act == null || s.act.contact <= 0 || s.act.name().startsWith("FALL_")) return 0;
        return MathHelper.clamp(s.act.contact - now(s, tickDelta), 0, 5);
    }

    /** Скільки тіків тому лезо торкнулося ворога, мінус - ще летить; для перевірки в грі. */
    public static float reached(int entity, float tickDelta) {
        State s = STATES.get(entity);
        return s == null || s.act == null || s.act.contact <= 0 ? -1 : now(s, tickDelta) - s.act.contact;
    }

    static int clock() {
        return clock;
    }

    /** Наступний удар серії; повертає його номер або -1, якщо попередній ще летить. */
    static int swing(LivingEntity e, ShadowWeapon weapon) {
        State s = state(e.getId());
        if (clock - s.struck <= 3) return -1; // удар із руху вже показано
        // Поки лезо в русі, новий замах не рве удар посередині
        if (s.act != null && s.act.cutTo < 9 && clock - s.start < s.act.cutTo - 0.5f && clock - s.lastSwing < 9) return -1;
        s.chain = clock - s.lastSwing < 26 ? s.chain + 1 : 0;
        s.lastSwing = clock;
        int i = s.chain % 4;
        play(e.getId(), switch (weapon) {
            case GAUNTLETS -> pick(i, Moves.FIST_1, Moves.FIST_2, Moves.FIST_3, Moves.SLAM);
            case SPEAR, JAVELIN -> pick(i, Moves.SPEAR_1, Moves.SPEAR_2, Moves.SCYTHE_1, Moves.SCYTHE_2);
            case DAGGER -> pick(i, Moves.DAGGER_1, Moves.DAGGER_2, Moves.DAGGER_3, Moves.DAGGER_4);
            case CHAIN -> pick(i, Moves.CHAIN_1, Moves.CHAIN_2, Moves.CHAIN_3, Moves.CHAIN_4);
            case SCYTHE -> pick(i, Moves.SCYTHE_1, Moves.SCYTHE_2, Moves.SCYTHE_3, Moves.SCYTHE_4);
            case BOW -> Moves.SWIPE;
            case SWORD -> pick(i, Moves.SWORD_1, Moves.SWORD_2, Moves.SWORD_3, Moves.SWORD_4);
        });
        if (e instanceof net.minecraft.client.network.ClientPlayerEntity p) Blow.begin(p, s.act, s.start);
        return i;
    }

    private static final String[] FROM = {"JUMP", "FALL", "CROUCH", "PRONE", "RUN", "ROLL", "SLIDE", "DASH"};

    /** Удар із руху: from - число з Agile. false - попередній ще летить. */
    static boolean strike(LivingEntity e, int from) {
        ShadowWeapon w = weapon(e);
        if (w == null || w == ShadowWeapon.BOW || from < 1 || from > FROM.length) return false;
        State s = state(e.getId());
        if (s.act != null && s.act.cutTo < 9 && clock - s.start < s.act.cutTo - 0.5f && clock - s.lastSwing < 9) return false;
        s.chain = clock - s.lastSwing < 26 ? s.chain + 1 : 0;
        s.lastSwing = s.struck = clock;
        play(e.getId(), Moves.valueOf(FROM[from - 1] + (w == ShadowWeapon.SCYTHE || w == ShadowWeapon.CHAIN ? "_SCYTHE" : w == ShadowWeapon.SPEAR || w == ShadowWeapon.JAVELIN ? "_POLE" : w == ShadowWeapon.GAUNTLETS ? "_FIST" : "_ONE")));
        e.getWorld().playSound(e.getX(), e.getY() + 1, e.getZ(), ua.shadowself.ModSounds.SWING, net.minecraft.sound.SoundCategory.PLAYERS, 0.5f, from == 2 ? 0.7f : 0.95f, false);
        if (e instanceof net.minecraft.client.network.ClientPlayerEntity p) Blow.begin(p, s.act, s.start);
        return true;
    }

    /** Нову зброю тіло витягує з власної тіні; якщо воно саме в русі, то не переривається. */
    static void draw(LivingEntity e, ShadowWeapon w) {
        if (!tracks(e) || current(e.getId()) != null || e.hasVehicle() || e.isInSwimmingPose()) return;
        play(e.getId(), switch (w) {
            case SWORD, DAGGER, CHAIN -> Moves.DRAW_BLADE;
            case SPEAR, JAVELIN, SCYTHE -> Moves.DRAW_POLE;
            case GAUNTLETS -> Moves.DRAW_FIST;
            case BOW -> Moves.DRAW_BOW;
        });
    }

    /** Особлива дія зброї або перетікання: серія при цьому не рветься. */
    static void act(int entity, Act a) {
        if (a.moves()) {
            net.minecraft.client.MinecraftClient mc = net.minecraft.client.MinecraftClient.getInstance();
            if (mc.player != null && mc.player.getId() == entity || mc.world == null) return; // свій рух уже показано
            if (!a.strikes()) play(entity, Moves.valueOf(a.name()));
            else if (mc.world.getEntityById(entity) instanceof LivingEntity e) strike(e, a.ordinal() - Act.HIT_JUMP.ordinal() + 1);
            return;
        }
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
            case MORPH_CHAIN, CHAIN_CAST -> a == Act.CHAIN_CAST ? Moves.CHAIN_CAST : Moves.CHAIN_1;
            case CHAIN_HAUL -> Moves.CHAIN_HAUL;
            case CHAIN_SWEEP -> Moves.CHAIN_1;
            case CHAIN_BACK -> Moves.CHAIN_2;
            case CHAIN_SLAM -> Moves.CHAIN_3;
            case CHAIN_ROUND -> Moves.CHAIN_4;
            case CHAIN_MILL -> Moves.CHAIN_SPIN;
            default -> Moves.RUSH;
        });
        if (a == Act.CHAIN_MILL) s.mill = clock + 48;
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
            case SKULLS, HEARTBEAT -> Moves.ROAR;
            case BREATH -> Moves.COMMAND;
            case CURSE, ABYSS -> Moves.RAISE;
            case LASSO -> Moves.CHAIN_CAST;
            case MILL -> Moves.CHAIN_SPIN;
            case ANCHOR -> Moves.CHAIN_3;
            case GALLOWS -> Moves.CHAIN_CAST;
            case HARVEST -> Moves.SCYTHE_1;
            case REAP -> Moves.SCYTHE_4;
            case REAPER -> Moves.SCYTHE_3;
            case HUNT, TRAMPLE -> Moves.POINT;
            case VOLLEY -> Moves.COMMAND;
            case HOLD, FORMATION -> Moves.HALT;
            case RALLY, STOMP -> Moves.PULL;
            case SHADE_LEAP -> Moves.RUSH;
            case MIRE -> Moves.SWIPE;
            case HURL -> Moves.LEAP;
        });
    }

    // ---- Що відбувається зараз ----

    static float run(int entity, float tickDelta) {
        State s = STATES.get(entity);
        return s == null ? 0 : MathHelper.lerp(tickDelta, s.lastRun, s.run);
    }

    public static Moves current(int entity) {
        State s = STATES.get(entity);
        return s == null || s.act == null || clock - s.start >= s.act.ticks ? null : s.act;
    }

    /** Скільки тіків триває рух. */
    static float time(int entity, float tickDelta) {
        State s = STATES.get(entity);
        return s == null ? 0 : now(s, tickDelta);
    }

    /** Коли почався теперішній рух. */
    static int begun(int entity) {
        State s = STATES.get(entity);
        return s == null ? 0 : s.changes;
    }

    /** Наскільки тіло напоготові: щойно билось. */
    static float guard(int entity, float tickDelta) {
        State s = STATES.get(entity);
        return s == null ? 0 : MathHelper.lerp(tickDelta, s.lastGuard, s.guard);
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

    /** Поза, у якій модель зараз: опори, кути, згини ліктів, колін і хребта. Її ж читають тіла, що малюються власноруч. */
    static float[] snapshot(BipedEntityModel<?> m) {
        float[] p = new float[Moves.SIZE];
        read(m.head, p, Moves.HEAD);
        read(m.body, p, Moves.BODY);
        read(m.rightArm, p, Moves.RIGHT_ARM);
        read(m.leftArm, p, Moves.LEFT_ARM);
        read(m.rightLeg, p, Moves.RIGHT_LEG);
        read(m.leftLeg, p, Moves.LEFT_LEG);
        p[Moves.BEND_RIGHT] = bend(m.rightArm);
        p[Moves.BEND_LEFT] = bend(m.leftArm);
        p[Moves.KNEE_RIGHT] = bend(m.rightLeg);
        p[Moves.KNEE_LEFT] = bend(m.leftLeg);
        Spine s = ((Bones.Limb) (Object) m.body).shadowself$spine();
        if (s != null) {
            p[Moves.SPINE] = s.x();
            p[Moves.SPINE + 1] = s.y();
            p[Moves.SPINE + 2] = s.z();
        }
        return p;
    }

    private static float bend(ModelPart m) {
        return ((Bones.Limb) (Object) m).shadowself$bend();
    }

    private static void write(ModelPart m, float[] p, int i) {
        m.setPivot(p[i], p[i + 1], p[i + 2]);
        m.setAngles(p[i + 3], p[i + 4], p[i + 5]);
    }

    public static void apply(BipedEntityModel<?> m, LivingEntity e, float age, float tickDelta) {
        // Модель спільна для всіх гравців, а гра сама скидає не все
        m.body.pivotX = m.body.pivotZ = m.body.roll = 0;
        m.head.pivotX = m.head.pivotZ = m.head.roll = 0;
        if (m instanceof PlayerEntityModel<?>) { // верхи стегна розведені
            m.rightLeg.pivotX = -1.9f;
            m.leftLeg.pivotX = 1.9f;
        }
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
        System.arraycopy(pose, Moves.BODY + 3, pose, Moves.PELVIS, 3);
        s.left = e.getMainArm() == Arm.LEFT;
        s.size = e instanceof PlayerEntity ? 0.9375f : 1;
        s.wings = e instanceof RebelShadow r ? (!r.isClone() && r.phase() >= 3 ? 1 : 0) : ShadowAnim.get(e.getId(), ShadowData.WINGS, tickDelta);
        s.aim = MathHelper.clamp(e.getPitch(tickDelta), -60, 60) * MathHelper.RADIANS_PER_DEGREE * 0.65f;
        // На бігу ноги біжать далі, б'є лише корпус; верхи й у воді так само
        s.legs = (e.hasVehicle() || e.isSwimming() || e.isTouchingWater() ? 0 : 1 - MathHelper.clamp((e.limbAnimator.getSpeed(tickDelta) - 0.12f) * 2.4f, 0, 1)) * (1 - MathHelper.lerp(tickDelta, s.lastBody[AIR], s.body[AIR]));
        if (s.left) Moves.mirror(pose);
        walk(s, pose, m, e, age, tickDelta);
        if (e instanceof PlayerEntity) {
            float calm = ShadowAnim.get(e.getId(), ShadowData.MEDITATE, tickDelta);
            if (calm > 0) Gait.lotus(pose, age, calm);
        }
        if (e instanceof PlayerEntity) { // у сідлі скакуна: коліна обіймають боки, руки тримають повід
            boolean busy = !plain(m.rightArmPose) || !plain(m.leftArmPose) || e.isUsingItem() || m.handSwingProgress > 0 && !(e.getMainHandStack().getItem() instanceof ShadowWeaponItem);
            float right = busy ? 0 : e.getMainHandStack().isEmpty() || weapon(e) != null ? 1 : 0.6f, left = busy ? 0 : e.getOffHandStack().isEmpty() ? 1 : 0.6f;
            if (!SteedRide.sit(pose, e, tickDelta, right, left)) sit(pose, e, age, tickDelta, right, left);
        }
        locomotion(s, pose, e, age, tickDelta);
        s.base = pose;
        ShadowWeapon w = weapon(e);
        float tick = now(s, tickDelta);
        pose = raw(s, w, tick);
        s.flow.pass(pose, clock + tickDelta, s.changes);
        if (s.act != null && tick < s.act.ticks) second(s, w, pose, s.act, tick, s.act.weight(tick)); // друга рука не губить держак
        Spine.settle(pose);
        s.shown = pose.clone();
        s.shownAt = tick;
        if (s.left) Moves.mirror(pose);
        write(m.head, pose, Moves.HEAD);
        write(m.body, pose, Moves.BODY);
        Bones.spine(m.body, pose[Moves.SPINE], pose[Moves.SPINE + 1], pose[Moves.SPINE + 2]);
        write(m.rightArm, pose, Moves.RIGHT_ARM);
        write(m.leftArm, pose, Moves.LEFT_ARM);
        write(m.rightLeg, pose, Moves.RIGHT_LEG);
        write(m.leftLeg, pose, Moves.LEFT_LEG);
        Bones.set(m.rightArm, pose[Moves.BEND_RIGHT], Moves.UPPER);
        Bones.set(m.leftArm, pose[Moves.BEND_LEFT], Moves.UPPER);
        Bones.set(m.rightLeg, pose[Moves.KNEE_RIGHT], Moves.THIGH);
        Bones.set(m.leftLeg, pose[Moves.KNEE_LEFT], Moves.THIGH);
        m.hat.copyTransform(m.head);
    }

    private static boolean plain(BipedEntityModel.ArmPose p) {
        return p == BipedEntityModel.ArmPose.EMPTY || p == BipedEntityModel.ArmPose.ITEM;
    }

    /** Звичайні коні й човни: вершник і весляр теж живі. */
    private static void sit(float[] pose, LivingEntity e, float age, float tickDelta, float right, float left) {
        Entity v = e.getVehicle();
        if (v instanceof BoatEntity b && b.getControllingPassenger() == e) Gait.row(pose, b.interpolatePaddlePhase(1, tickDelta), b.interpolatePaddlePhase(0, tickDelta), Math.min(right, left));
        else if (v instanceof LivingEntity mount && v instanceof Saddleable) {
            float speed = Math.min(1, mount.limbAnimator.getSpeed(tickDelta)), gallop = MathHelper.clamp((float) (Math.hypot(v.getX() - v.prevX, v.getZ() - v.prevZ) - 0.24) * 6, 0, 1);
            boolean air = !v.isOnGround() && !v.isTouchingWater();
            Gait.ride(pose, new Gait.Seat(mount.limbAnimator.getPos(tickDelta) * 0.6662f, speed * (1 - gallop), gallop, air ? 0.8f : 0, air ? (float) MathHelper.clamp((v.getY() - v.prevY) * 2, -1, 1) : 0, 0, 0, 0, 0, 0, age), right, left);
        }
    }

    /** Хода замість ванільної: коліна, лікті, стопи на землі. */
    private static void walk(State s, float[] pose, BipedEntityModel<?> m, LivingEntity e, float age, float tickDelta) {
        float[] v = new float[BODY];
        for (int i = 0; i < BODY; i++) v[i] = MathHelper.lerp(tickDelta, s.lastBody[i], s.body[i]);
        float mine = Math.max(v[OWN], Math.max(v[SWIM], v[CLIMB]));
        if (mine < 0.01f) return;
        if (e instanceof ShadowEntity) { // ніг у неї немає: вона пливе
            Drape.View d = Drape.of(e.getId(), tickDelta);
            Gait.hover(pose, new Gait.Hover(d.back(), d.side() * (s.left ? -1 : 1), d.lift(), age / ShadowEntity.RISE, age, e.getId() % 61 * 1.7f), 1);
            return;
        }
        float tick = now(s, tickDelta);
        if (s.act != null && s.act.whole() && tick < s.act.ticks) v[CROUCH] *= 1 - s.act.weight(tick); // такі рухи самі знають, як низько сісти
        Gait.Body b = new Gait.Body();
        b.age = age;
        b.phase = e.limbAnimator.getPos(tickDelta) * 0.6662f;
        b.speed = Math.min(1, e.limbAnimator.getSpeed(tickDelta)) * (1 - 0.6f * v[AIR] * (1 - Math.abs(v[WALL])));
        b.run = Math.max(MathHelper.lerp(tickDelta, s.lastHaste, s.haste), Math.abs(v[WALL]));
        b.back = v[BACK];
        b.air = v[AIR] * (1 - Math.abs(v[WALL])) * (1 - MathHelper.lerp(tickDelta, s.lastFly, s.fly));
        b.rise = v[RISE];
        b.fall = v[FALL];
        b.crouch = v[CROUCH];
        b.bent = m.sneaking;
        b.land = v[LAND];
        b.prone = v[PRONE];
        // Руки, зайняті луком, щитом чи копанням, лишаються ванільними
        boolean works = m.handSwingProgress > 0 && !(e.getMainHandStack().getItem() instanceof ShadowWeaponItem), eats = v[EAT] > 0.01f;
        boolean busy = !plain(m.rightArmPose) || !plain(m.leftArmPose) || e.isUsingItem() && !eats;
        b.arms = busy ? 0 : 1;
        b.push = v[PUSH];
        b.turn = s.left ? -v[TURN] : v[TURN];
        b.look = pose[Moves.HEAD + 4];
        b.gaze = pose[Moves.HEAD + 3];
        b.seed = e.getId() % 61 * 1.7f;
        b.climb = v[CLIMB];
        b.reach = v[REACH];
        b.swim = v[SWIM];
        b.stroke = v[STROKE];
        b.fast = v[FAST];
        b.tread = v[TREAD] * (1 - v[SWIM]);
        float[] next = pose.clone();
        Gait.apply(next, b);
        if (!busy && works) Gait.chop(next, m.handSwingProgress, b.gaze, e.preferredHand != Hand.OFF_HAND, 1 - v[SWIM]);
        if (eats) Gait.feed(next, age, v[EAT], e.getActiveItem().getUseAction() == UseAction.DRINK, e.getActiveHand() != Hand.OFF_HAND);
        for (int i = 0; i < pose.length; i++) pose[i] += (next[i] - pose[i]) * mine;
    }

    /** Постава між ударами. */
    private static void locomotion(State s, float[] p, LivingEntity e, float age, float tickDelta) {
        float run = MathHelper.lerp(tickDelta, s.lastRun, s.run), fly = MathHelper.lerp(tickDelta, s.lastFly, s.fly);
        float guard = MathHelper.lerp(tickDelta, s.lastGuard, s.guard), calm = MathHelper.lerp(tickDelta, s.lastCalm, s.calm) * (1 - fly), haste = MathHelper.lerp(tickDelta, s.lastHaste, s.haste);
        float breath = MathHelper.sin(age * 0.09f) * 0.03f;
        ShadowWeapon w = weapon(e);
        Rig.Stance[] stances = w == null ? null : Rig.stances(w);
        if (stances == null) calm = 0;
        if (run > 0.01f) { // біг тінню: корпус уперед, руки назад
            float shake = MathHelper.sin(age * 0.9f) * 0.06f, armed = w == null ? 1 : 0.45f;
            Moves.arm(p, Moves.RIGHT_ARM, run * armed, 1.15f + shake, 0.18f, 0.14f, 0.3f);
            Moves.arm(p, Moves.LEFT_ARM, run, 1.15f - shake, -0.18f, -0.14f, 0.3f);
        }
        boolean fists = w == ShadowWeapon.GAUNTLETS;
        float fight = guard * (1 - 0.85f * haste) * (1 - fly);
        if (fight > 0.01f) { // щойно билися: ноги ширше, корпус боком, зброя напоготові
            float still = fight * s.legs, bob = MathHelper.sin(age * 0.22f);
            Moves.torso(p, p.clone(), fight * (0.45f + 0.55f * s.legs), 0.14f + breath * 0.5f, fists ? 0.2f : 0.32f, 0);
            Moves.angle(p, Moves.RIGHT_LEG, still, 0.42f + 0.02f * bob, 0.1f, 0.12f);
            Moves.angle(p, Moves.LEFT_LEG, still, -0.46f + 0.02f * bob, -0.05f, -0.1f);
            // Пружинить на зігнутих колінах
            Moves.plant(p, 24, 1.5f * still + 0.35f * bob * still, still);
            if (fists) { // боксер: кулаки по черзі ледь ходять угору й униз
                Moves.arm(p, Moves.RIGHT_ARM, fight, -1.45f + 0.09f * bob, -0.45f, 0, 1.75f);
                Moves.arm(p, Moves.LEFT_ARM, fight, -1.7f - 0.09f * bob, 0.2f, 0, 1.35f);
            }
        } else if (fists && haste < 0.99f) {
            float k = 0.6f * (1 - haste) * (1 - fly);
            Moves.arm(p, Moves.RIGHT_ARM, k, -0.3f + breath, -0.05f, 0.18f, 0.7f);
            Moves.arm(p, Moves.LEFT_ARM, k, -0.3f - breath, 0.05f, -0.18f, 0.7f);
        }
        s.stance[6] = calm;
        if (calm > 0.01f) {
            // Рука й далі гойдається в такт крокам, лише слабше
            float swing = MathHelper.clamp(p[Moves.LEFT_LEG + 3] - p[Moves.RIGHT_LEG + 3], -1, 1) * -0.18f * (1 - fight) * (1 - s.legs), wave = 0.035f * MathHelper.sin(age * 0.075f + 1);
            Rig.Stance idle = stances[0], ready = stances[1], rush = stances[2];
            float[] arm = new float[3];
            for (int i = 0; i < 3; i++) arm[i] = MathHelper.lerp(haste, MathHelper.lerp(guard, idle.arm()[i], ready.arm()[i]), rush.arm()[i]);
            Moves.arm(p, Moves.RIGHT_ARM, calm, arm[0] + breath + swing, arm[1] + p[Moves.BODY + 4] * 0.6f, arm[2], MathHelper.lerp(haste, MathHelper.lerp(guard, w == ShadowWeapon.SCYTHE ? 1.35f : w == ShadowWeapon.SPEAR ? 0.8f : 0.4f, 1.15f), 0.35f));
            if (ready.off() != null) Moves.arm(p, Moves.LEFT_ARM, calm * fight, ready.off()[0] - breath, ready.off()[1], ready.off()[2], 1.1f);
            if (rush.off() != null) Moves.arm(p, Moves.LEFT_ARM, calm * haste, rush.off()[0], rush.off()[1], rush.off()[2], 0.4f);
            for (int i = 0; i < 3; i++) {
                s.stance[i] = MathHelper.lerp(haste, MathHelper.lerp(guard, idle.blade()[i], ready.blade()[i]), rush.blade()[i]);
                s.stance[i + 3] = MathHelper.lerp(haste, MathHelper.lerp(guard, idle.edge()[i], ready.edge()[i]), rush.edge()[i]);
            }
            s.stance[1] += wave + swing * 0.25f;
            float twirl = twirl(e, w, tickDelta) * (1 - guard) * (1 - haste);
            if (twirl > 0) { // з нудьги прокручує зброю в пальцях
                float[] n = {1, 0, 0};
                Rig.turn(s.stance, 0, n, twirl);
                Rig.turn(s.stance, 3, n, twirl);
            }
            if (w == ShadowWeapon.SCYTHE || w == ShadowWeapon.SPEAR) { // у бою довгу зброю тримають обома руками
                Rig.Gear g = Rig.gear(w);
                float[] at = Rig.point(Rig.held(p, null, 0, 0, 0, g, s.stance), w == ShadowWeapon.SCYTHE ? 0 : g.second(), 0);
                Moves.reach(p, Moves.LEFT_ARM, calm * fight, new float[]{at[0] * 16, at[1] * 16, at[2] * 16});
            }
        }
        if (fly > 0.01f) {
            float wave = MathHelper.sin(age * 0.22f) * 0.08f;
            Moves.arm(p, Moves.RIGHT_ARM, fly, 0.05f + wave, 0, 0.38f, 0.25f);
            Moves.arm(p, Moves.LEFT_ARM, fly, 0.05f - wave, 0, -0.38f, 0.25f);
            Moves.angle(p, Moves.RIGHT_LEG, fly, 0.22f + wave * 1.5f, 0, 0.05f);
            Moves.angle(p, Moves.LEFT_LEG, fly, 0.12f - wave * 1.5f, 0, -0.05f);
            p[Moves.HEAD + 3] -= 0.55f * fly;
        }
    }

    /** Час від часу меч чи кинджал обертається довкола пальців: кут від 0 до 360. */
    private static float twirl(LivingEntity e, ShadowWeapon w, float tickDelta) {
        if (w != ShadowWeapon.DAGGER && w != ShadowWeapon.SWORD || e.isUsingItem()) return 0;
        float t = (e.age + e.getId() * 37 % 200 + tickDelta) % (w == ShadowWeapon.DAGGER ? 380 : 540);
        return t < 15 ? 360 * Moves.ease(t / 15) : 0;
    }

    /** Поза в мить tick поточного руху, для правші. */
    private static float[] solve(State s, ShadowWeapon w, float tick) {
        float[] pose = raw(s, w, tick);
        Spine.settle(pose);
        return pose;
    }

    /** Та сама поза, поки хребет ще рівний. */
    private static float[] raw(State s, ShadowWeapon w, float tick) {
        float[] pose = s.base.clone();
        Moves act = s.act;
        if (act != null && tick < act.ticks) {
            if (s.old != null && tick < 1.4f) s.old.apply(pose, s.base, s.oldTick, s.old.weight(s.oldTick), s.legs, s.aim);
            float weight = act.weight(tick), legs = act.whole() ? 1 : s.legs;
            act.apply(pose, s.base, tick, weight, legs, act.cuts() ? s.aim : s.aim * 0.5f);
            second(s, w, pose, act, tick, weight);
        }
        if (act != null && tick < act.ticks && !act.tumbles()) { // випад опускає стегна, а коліна тримають стопи на землі
            float[] k = act.sample(tick), body = Rig.body(act, tick, act.whole() ? 1 : s.legs);
            float weight = act.weight(tick), legs = (act.whole() ? 1 : s.legs) * weight * (1 - MathHelper.clamp(k[Moves.HOP] * 1.5f, 0, 1));
            Moves.plant(pose, 24 + Math.min(0, body[2]), Rig.sink(k, body[2]) * weight * Math.max(0.35f, act.whole() ? 1 : s.legs), legs);
        }
        Moves.clearOfWings(pose, Moves.RIGHT_ARM, s.wings);
        Moves.clearOfWings(pose, Moves.LEFT_ARM, s.wings);
        return pose;
    }

    /** Друга рука лягає на держак там, де він зараз є. */
    private static void second(State s, ShadowWeapon w, float[] pose, Moves act, float tick, float weight) {
        if (!act.both || w == null || w == ShadowWeapon.BOW) return;
        Rig.Gear g = Rig.gear(w);
        float[] at = Rig.point(Rig.held(pose, act, tick, weight, s.aim, g, s.stance), g.second(), 0);
        Moves.reach(pose, Moves.LEFT_ARM, weight, new float[]{at[0] * 16, at[1] * 16, at[2] * 16});
    }

    private static float[] body(State s, float tick) {
        float[] b = Rig.body(s.act, tick, s.act.whole() ? 1 : s.legs);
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
        float wall = MathHelper.lerp(tickDelta, s.lastBody[WALL], s.body[WALL]);
        if (Math.abs(wall) > 0.01f) { // біжить стіною: ноги до неї, голова від неї
            matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(24 * wall));
            matrices.translate(0.1f * wall, 0, 0);
        }
        float tick = now(s, tickDelta), lie = MathHelper.lerp(tickDelta, s.lastBody[PRONE], s.body[PRONE]) * own(e.getId(), tickDelta);
        boolean acts = s.act != null && tick < s.act.ticks && !e.hasVehicle();
        if (lie > 0.01f && !(acts && s.act == Moves.KIP)) { // лягає вперед, а стопи лишаються на землі
            float a = lie * MathHelper.HALF_PI;
            matrices.translate(0, 0.9f * MathHelper.cos(a) + 0.23f * MathHelper.sin(a), 0.1f * lie);
            matrices.multiply(RotationAxis.POSITIVE_X.rotation(-a));
            matrices.translate(0, -0.9f, 0);
        }
        if (!acts) return;
        float[] m = Rig.bodyMatrix(body(s, tick));
        matrices.multiplyPositionMatrix(joml(e.getMainArm() == Arm.LEFT ? Rig.mirrored(m) : m));
        matrices.peek().getNormalMatrix().mul(new Matrix3f(joml(e.getMainArm() == Arm.LEFT ? Rig.mirrored(m) : m)));
    }

    /** Наскільки тіло веде мод, а не гра: 0 у воді, верхи, на драбині. */
    public static float own(int entity, float tickDelta) {
        State s = STATES.get(entity);
        return s == null ? 0 : MathHelper.lerp(tickDelta, s.lastBody[OWN], s.body[OWN]);
    }

    public static boolean tracks(LivingEntity e) {
        return e instanceof PlayerEntity || e instanceof ShadowEntity || e instanceof RebelShadow || e instanceof RiftShade || e instanceof ua.shadowself.RiftLord;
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

    /** Обідок сліду того ж кольору, що й край леза. */
    private static Forge.Skin skin(LivingEntity e) {
        return e instanceof RebelShadow ? Forge.skin(1) : Forge.skin(ShadowWeaponItem.stage(e.getMainHandStack()));
    }

    /** Кисть повертає лезо в площину удару. Матриця вже в кисті. */
    public static void wrist(LivingEntity e, ShadowWeapon w, Arm arm, MatrixStack matrices, float tickDelta) {
        State s = STATES.get(e.getId());
        if (s == null || s.base == null || arm != e.getMainArm() || w == ShadowWeapon.BOW || w == ShadowWeapon.GAUNTLETS) return;
        float tick = now(s, tickDelta);
        boolean acts = s.act != null && tick < s.act.ticks;
        float[] m = Rig.wrist(Rig.hand(s.shown != null && Math.abs(s.shownAt - tick) < 0.01f ? s.shown : solve(s, w, tick)), acts ? s.act : null, tick, acts ? s.act.weight(tick) : 0, s.aim, Rig.gear(w), s.stance);
        if (acts) wrists++;
        if (m != null) multiply(matrices, s.left ? Rig.mirrored(m) : m);
    }

    /** Скільки разів спрацював кожен гачок: перевірка в грі дивиться, що всі вони на місці. */
    public static int wrists, trails, views;

    private static final int STEPS = 42;
    private static final float LASTS = BladeTrail.LASTS;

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
        float[][] in = new float[STEPS][], out = new float[STEPS][];
        float[] fresh = new float[STEPS];
        for (int i = 0; i < STEPS; i++) {
            float t = MathHelper.lerp(i / (STEPS - 1f), from, to);
            float[] m = Rig.mul(Rig.between(here, body(s, t), s.size), Rig.held(solve(s, w, t), s.act, t, s.act.weight(t), s.aim, g, s.stance));
            float[][] b = Rig.blade(m, g);
            float side = s.left ? -1 : 1;
            in[i] = new float[]{b[0][0] * side, b[0][1], b[0][2]};
            out[i] = new float[]{b[1][0] * side, b[1][1], b[1][2]};
            fresh[i] = 1 - (now - t) / LASTS;
        }
        trails++;
        Metal.draw(matrices, buffers, light, 1, o -> BladeTrail.draw(o, e.age + tickDelta, skin(e), -1, in, out, fresh, s.act.thrusts(), s.chain % 4 == 3));
    }

    /** Хвіст за кожним кулаком, що б'є. */
    private static void punches(State s, LivingEntity e, MatrixStack matrices, VertexConsumerProvider buffers, int light, float tickDelta) {
        boolean right = s.act != Moves.FIST_2, both = s.act == Moves.SLAM || s.act.fists();
        if (!both && s.act != Moves.FIST_1 && s.act != Moves.FIST_2 && s.act != Moves.FIST_3 && s.act != Moves.PUNCH) return;
        float now = now(s, tickDelta), from = Math.max(s.act.cutFrom, now - LASTS), to = Math.min(now, s.act.cutTo);
        if (to - from < 0.05f || now >= s.act.ticks) return;
        float[] here = body(s, now), fresh = new float[STEPS];
        for (int hand = 0; hand < 2; hand++) {
            if (!both && hand == 0 != right) continue;
            float[][] path = new float[STEPS][];
            for (int i = 0; i < STEPS; i++) {
                float t = MathHelper.lerp(i / (STEPS - 1f), from, to);
                float[] m = Rig.mul(Rig.between(here, body(s, t), s.size), Rig.fore(solve(s, ShadowWeapon.GAUNTLETS, t), hand == 0 ? Moves.RIGHT_ARM : Moves.LEFT_ARM));
                float[] at = Rig.at(m, hand == 0 ? -0.0625f : 0.0625f, 0.55f, 0);
                path[i] = new float[]{s.left ? -at[0] : at[0], at[1], at[2]};
                fresh[i] = 1 - (now - t) / LASTS;
            }
            Metal.draw(matrices, buffers, light, 1, o -> BladeTrail.comet(o, e.age + tickDelta, skin(e), -1, path, fresh, 0.2f));
        }
    }

    /** Від першого лиця: зброя, руки, що її тримають, і слід за нею. Матриця - осі камери. */
    public static void firstPerson(ClientPlayerEntity e, ShadowWeapon w, Arm arm, MatrixStack matrices, VertexConsumerProvider buffers, int light, float tickDelta) {
        State s = state(e.getId());
        Rig.Gear g = Rig.gear(w);
        Moves any = current(e.getId()), act = any != null && any.draws() ? null : any; // від першого лиця нова зброя виринає по-своєму
        float tick = now(s, tickDelta), time = e.age + tickDelta, breath = MathHelper.sin(time * 0.08f) * 0.008f, side = arm == Arm.LEFT ? -1 : 1;
        Forge.Skin skin = skin(e);
        multiply(matrices, ShadowFeel.matrix(e, side, tickDelta));
        if (act != null && act.cuts()) {
            float last = LASTS * 0.8f, from = Math.max(act.cutFrom, tick - last), to = Math.min(tick, act.cutTo + 0.4f); // перед очима слід тане швидше, щоб не затуляти ворога
            if (to - from > 0.05f) {
                float[][] in = new float[STEPS][], out = new float[STEPS][];
                float[] fresh = new float[STEPS], display = Rig.display(g);
                for (int i = 0; i < STEPS; i++) {
                    float t = MathHelper.lerp(i / (STEPS - 1f), from, to);
                    float[][] b = Rig.blade(Rig.mul(Rig.view(act, t, s.old, s.oldTick, g, breath), display), g);
                    // Око майже в площині удару, тому мазок трохи розвернутий до нього
                    in[i] = new float[]{b[0][0] * side, b[0][1] - 0.1f, b[0][2]};
                    out[i] = new float[]{b[1][0] * side, b[1][1] + 0.03f, b[1][2]};
                    fresh[i] = 1 - (tick - t) / last;
                }
                Metal.draw(matrices, buffers, light, 1, o -> BladeTrail.draw(o, time, skin, 1, in, out, fresh, act.thrusts(), s.chain % 4 == 3));
            }
        }
        views++;
        float formed = WeaponRenderer.formed(e.getId(), tickDelta), away = WeaponRenderer.away(e.getId(), tickDelta) * (act == null ? 1 : 1 - act.viewWeight(tick));
        float[] m = Rig.view(act, tick, act == null ? null : s.old, s.oldTick, g, breath, act == null ? twirl(e, w, tickDelta) : 0);
        if (Math.abs(away) > 0.001f) { // стара форма йде донизу, нова виринає й провертається в руці
            float[] at = Rig.point(Rig.mul(m, Rig.display(g)), g.grip(), 0);
            // Меч і кинджал роблять повний оберт у пальцях, держак описує дугу над головою
            float turn = w == ShadowWeapon.SWORD || w == ShadowWeapon.DAGGER ? -115 - 245 * Math.max(0, away) * (WeaponRenderer.rises(e.getId(), tickDelta) ? 1 : 0) : -150, lean = w == ShadowWeapon.SWORD || w == ShadowWeapon.DAGGER ? -32 : -75;
            m = Rig.mul(Rig.move(0, -0.27f * Math.abs(away), 0.08f * Math.abs(away)), Rig.move(at[0], at[1], at[2]), Rig.rotX(turn * away), Rig.rotZ(lean * away), Rig.move(-at[0], -at[1], -at[2]), m);
        }
        float[] go = act == null || act.cuts() || act.fists() ? null : carry(act, tick);
        if (go != null) { // тіло котиться чи летить, а зброя тягнеться за ним
            float[] at = Rig.point(Rig.mul(m, Rig.display(g)), g.grip(), 0);
            m = Rig.mul(Rig.move(at[0] + go[0], at[1] + go[1], at[2] + go[2]), Rig.rotX(go[3]), Rig.rotZ(go[4]), Rig.move(-at[0], -at[1], -at[2]), m);
        }
        // Для шульги руки малюються як для правої і віддзеркалюються цілком
        float[] item = Rig.mul(m, Rig.display(g), Steel.ITEM);
        float aid = aid(e, w, act, tick);
        // У широкому помаху списом друга рука зʼїжджає до кінця держака, інакше передпліччя закрило б увесь екран
        float second = act != null && act.cuts() && !act.thrusts() && g.second() > g.grip() ? MathHelper.lerp(Math.min(1, act.viewWeight(tick) * 1.6f), g.second(), g.grip() - 0.2f) : g.second();
        int stage = ShadowWeaponItem.stage(e.getMainHandStack());
        Forge.State calm = new Forge.State(time, Math.max(0.2f, formed), 0, 0, 0, 0, 0, 0, 0);
        matrices.push();
        if (arm == Arm.LEFT) multiply(matrices, new float[]{-1, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1});
        Metal.draw(matrices, buffers, light, 1, skin.glow(), time, o -> Grip.hold(o, stage, calm, item, g.grip(), second, aid, 1));
        matrices.pop();
        multiply(matrices, arm == Arm.LEFT ? Rig.mirrored(m) : m);
    }

    /** Наскільки друга рука лежить на держаку. */
    private static float aid(LivingEntity e, ShadowWeapon w, Moves act, float tick) {
        if (!e.getOffHandStack().isEmpty()) return 0;
        float k = act == null ? 0 : act.viewWeight(tick), rest = w == ShadowWeapon.SPEAR ? 1 : 0;
        return act != null && act.cuts() ? MathHelper.lerp(k, rest, act.both ? 1 : 0) : rest;
    }

    /** Куди веде зброю перед очима рух тіла: зсув і нахили навколо кисті; null - цей рух її не чіпає. */
    private static float[] carry(Moves act, float tick) {
        String n = act.name();
        float u = MathHelper.clamp(tick / act.ticks, 0, 1), w = act.viewWeight(tick), arc = MathHelper.sin(u * MathHelper.PI), whip = MathHelper.sin(u * MathHelper.TAU);
        if (n.startsWith("ROLL_")) return new float[]{0.02f * arc, -0.2f * arc, 0.06f * arc, 52 * arc - 24 * whip, act == Moves.ROLL_LEFT ? 26 * arc : act == Moves.ROLL_RIGHT ? -26 * arc : 0};
        if (n.startsWith("DASH")) return new float[]{0.05f * w, -0.07f * w, 0.12f * w, 40 * w, -16 * w};
        if (act == Moves.SLIDE) return new float[]{0.08f * w, -0.05f * w, 0.08f * w, 16 * w, -48 * w};
        if (act == Moves.KIP) return new float[]{0, -0.22f * arc, 0, 44 * arc - 20 * whip, 0};
        if (act == Moves.WALL_JUMP) return new float[]{0, 0.05f * arc, 0, -30 * whip, 34 * arc};
        return null;
    }

    /** Друга рука зайнята зброєю: звичайну тіньову лапу малювати не треба. */
    static boolean busy(LivingEntity e, float tickDelta) {
        ShadowWeapon w = weapon(e);
        return w != null && (w == ShadowWeapon.BOW || aid(e, w, current(e.getId()), time(e.getId(), tickDelta)) > 0.02f);
    }

    // ---- Пам'ять уламків ----

    /**
     * Де була зброя lag тіків тому, в осях кузні теперішньої; null - вона не рухалась сама.
     * Шлях рахується раз на кадр через пів тіка, а поміж цими точками - пряма.
     */
    static Forge.Drift drift(LivingEntity e, ShadowWeapon w, float tickDelta, boolean first) {
        State s = STATES.get(e.getId());
        Moves act = current(e.getId());
        if (s == null || act == null || !act.cuts() || w == ShadowWeapon.BOW || w == ShadowWeapon.GAUNTLETS || e.getMainArm() == Arm.LEFT || !first && s.base == null) return null;
        float now = now(s, tickDelta);
        Rig.Gear g = Rig.gear(w);
        float[] display = Rig.mul(Rig.display(g), Steel.ITEM), here = first ? null : body(s, now);
        float[] back = Rig.invert(first ? Rig.mul(Rig.view(act, now, s.old, s.oldTick, g, 0), display) : Rig.mul(Rig.held(solve(s, w, now), act, now, act.weight(now), s.aim, g, s.stance), Steel.ITEM));
        float[][] path = new float[10][];
        return lag -> {
            float f = MathHelper.clamp(lag * 2, 0, path.length - 1.001f);
            int i = (int) f;
            for (int j = i; j <= i + 1; j++) if (path[j] == null) {
                float t = Math.max(0, now - j * 0.5f);
                path[j] = Rig.mul(back, first ? Rig.mul(Rig.view(act, t, s.old, s.oldTick, g, 0), display) : Rig.mul(Rig.between(here, body(s, t), s.size), Rig.held(solve(s, w, t), act, t, act.weight(t), s.aim, g, s.stance), Steel.ITEM));
            }
            float[] m = new float[16];
            for (int k = 0; k < 16; k++) m[k] = path[i][k] + (path[i + 1][k] - path[i][k]) * (f - i);
            return m;
        };
    }
}
