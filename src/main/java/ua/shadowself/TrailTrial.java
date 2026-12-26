package ua.shadowself;

import net.minecraft.entity.EntityType;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.passive.WolfEntity;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.math.Vec3d;

import java.util.ArrayList;
import java.util.List;

/** Яр: бігти слідом сина крізь ліс, поки слід не вистиг. Позаду вовки. */
final class TrailTrial extends Memories.Trial {
    /** Хлопець біжить трохи повільніше за розгін гравця; відставши на COLD блоків, слід уже не знайти. */
    static final double PACE = 0.225, COLD = 44, FRESH = 9;

    private AbyssEcho boy, father;
    private double run = 12, mine = 3;
    private final List<WolfEntity> pack = new ArrayList<>();
    private int howl = 120;

    TrailTrial(ServerPlayerEntity p) {
        super(p, AbyssLand.YAR);
    }

    @Override
    double reach() {
        return isle.r() + 8;
    }

    private static Vec3d at(double s) {
        double[] q = AbyssWorks.walk(s);
        return new Vec3d(q[0], q[1], q[2]);
    }

    @Override
    void begin() {
        boy = echo(AbyssEcho.Who.BOY, AbyssEcho.Pose.WAVE, at(run), yaw(run) + 180);
        Lore.say(p, Lore.Line.BOY_RUN);
    }

    private static float yaw(double s) {
        Vec3d a = at(s), b = at(s + 1);
        return (float) Math.toDegrees(Math.atan2(a.x - b.x, b.z - a.z));
    }

    @Override
    void play() {
        double end = AbyssWorks.walk();
        if (time == 30) boy.pose(AbyssEcho.Pose.STAND);
        if (time > 30 && run < end) {
            // Коли його наздоганяють, він сміється й додає ходу; далеко не чекає
            run = Math.min(end, run + PACE * (run - mine < 6 ? 1.45 : 1));
            Vec3d to = at(run);
            double y = boy.getY() + Math.max(-0.4, Math.min(0.4, to.y - boy.getY()));
            boy.walk(to.x, y, to.z);
            if (time % 140 == 0) sound(boy.getPos(), SoundEvents.ENTITY_VILLAGER_YES, 0.35f, 1.9f);
        }
        if (run >= end) {
            boy.look(p);
            boy.pose(AbyssEcho.Pose.WAVE);
        }
        follow(end);
        double gap = run - mine;
        float fresh = (float) (1 - (gap - FRESH) / (COLD - FRESH));
        progress(fresh);
        hot(fresh < 0.35f);
        if (time % 4 == 0 || run >= end) tell(1, (int) (run * 10), (int) (Math.max(0, Math.min(1, fresh)) * 100));
        if (fresh <= 0) {
            lose("memory_cold");
            return;
        }
        if (fresh < 0.35f && time % 40 == 0) hint("hurry");
        wolves();
        if (run >= end && p.squaredDistanceTo(boy) < 3.2 * 3.2) win();
    }

    /** Де на сліду сам гравець: шукаємо поруч із тим місцем, де він був. */
    private void follow(double end) {
        double best = 8 * 8, found = -1;
        for (double s = Math.max(0, mine - 5); s < Math.min(end, mine + 14); s += 0.5) {
            Vec3d q = at(s);
            double dx = q.x - p.getX(), dz = q.z - p.getZ(), far = dx * dx + dz * dz;
            if (far < best) {
                best = far;
                found = s;
            }
        }
        if (found > mine) mine = found;
    }

    private void wolves() {
        if (time == 90) Lore.say(p, Lore.Line.WOLVES);
        if (--howl <= 0 && mine > 24) {
            howl = 150 + p.getRandom().nextInt(60);
            pack.removeIf(f -> !f.isAlive());
            if (pack.size() < 5) for (int i = 0; i < 2; i++) wolf(Math.max(1, mine - 17 - i * 2.5));
            sound(p.getPos().add(Vec3d.fromPolar(0, p.getYaw() + 180).multiply(14)), SoundEvents.ENTITY_WOLF_HOWL, 1.6f, 0.8f + 0.2f * p.getRandom().nextFloat());
        }
        for (WolfEntity f : pack) {
            if (!f.isAlive()) continue;
            f.setAngerTime(400);
            f.setAngryAt(p.getUuid());
            f.setTarget(p);
        }
        // Укус збиває з ходу, але не вбиває погоню
        if (p.hurtTime == p.maxHurtTime - 1 && p.getAttacker() instanceof WolfEntity) p.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOWNESS, 26, 1, false, false));
    }

    private void wolf(double s) {
        WolfEntity f = new WolfEntity(EntityType.WOLF, w);
        Vec3d q = at(s);
        f.refreshPositionAndAngles(q.x, q.y, q.z, yaw(s), 0);
        w.getRegistryManager().get(RegistryKeys.WOLF_VARIANT).getEntry(RegistryKey.of(RegistryKeys.WOLF_VARIANT, ShadowSelf.id("ink"))).ifPresent(f::setVariant);
        f.getAttributeInstance(EntityAttributes.GENERIC_MAX_HEALTH).setBaseValue(12 + level());
        f.getAttributeInstance(EntityAttributes.GENERIC_ATTACK_DAMAGE).setBaseValue(3 + level() * 0.12);
        f.getAttributeInstance(EntityAttributes.GENERIC_MOVEMENT_SPEED).setBaseValue(0.36);
        f.getAttributeInstance(EntityAttributes.GENERIC_FOLLOW_RANGE).setBaseValue(64);
        f.setHealth(f.getMaxHealth());
        f.setPersistent();
        w.spawnEntity(f);
        ShadowLogic.puddle(f, 0.9f, 22);
        pack.add(keep(f));
    }

    @Override
    boolean farewell(int t) {
        if (t == 0) {
            Vec3d side = Vec3d.fromPolar(0, boy.getYaw()).multiply(2.4);
            Vec3d to = new Vec3d(boy.getX() + side.x, boy.getY(), boy.getZ() + side.z);
            father = echo(AbyssEcho.Who.YAR, AbyssEcho.Pose.STAND, to, boy.getYaw() + 180);
            Lore.say(p, Lore.Line.BOY_FOUND);
        }
        boy.look((float) Math.toDegrees(Math.atan2(boy.getX() - father.getX(), father.getZ() - boy.getZ())), 0.3f);
        if (t == 40) father.pose(AbyssEcho.Pose.KNEEL);
        if (t > 40 && t < 60 && boy.squaredDistanceTo(father) > 0.75 * 0.75) {
            Vec3d go = father.getPos().subtract(boy.getPos()).multiply(1, 0, 1).normalize().multiply(0.13);
            boy.walk(boy.getX() + go.x, boy.getY(), boy.getZ() + go.z);
        }
        if (t == 70) Lore.say(p, Lore.Line.YAR_DONE);
        return t > 170;
    }

    @Override
    public void test(String what) {
        run = mine = AbyssWorks.walk() - 26;
    }

    @Override
    public String toString() {
        return String.format(java.util.Locale.ROOT, "run %.0f mine %.0f of %.0f wolves %d", run, mine, AbyssWorks.walk(), pack.size());
    }
}
