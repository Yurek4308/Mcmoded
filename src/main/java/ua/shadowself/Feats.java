package ua.shadowself;

import net.minecraft.entity.LivingEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.math.Vec3d;

import java.util.List;

/**
 * Прийоми зграї. Кожна тінь б'ється так, як велить її зброя, а замкнене коло має ще й спільні:
 * ножиці, підкид і карусель.
 */
public final class Feats {
    enum Group {SCISSORS, TOSS, CAROUSEL}

    /** Скільки разів тіні показали прийоми: для перевірки в грі. */
    public static int solo, together;

    private Feats() {
    }

    private static float amount(ShadowData d, int team, float power) {
        return (2 + d.level * 0.2f) * power * (float) Math.pow(Math.max(1, team), -0.42);
    }

    private static void hit(ServerPlayerEntity p, LivingEntity t, float amount) {
        if (!t.isAlive()) return;
        Vec3d v = t.getVelocity();
        t.timeUntilRegen = 0;
        t.damage(p.getDamageSources().playerAttack(p), amount);
        t.setVelocity(v.multiply(0.5, 1, 0.5));
    }

    private static boolean gone(ServerPlayerEntity p, ShadowEntity s) {
        return s.isRemoved() || !p.isAlive() || p.isRemoved() || s.getWorld() != p.getWorld();
    }

    /** Власний прийом тіні за її зброєю. false - зараз не дістане. */
    static boolean perform(ServerPlayerEntity p, ShadowData d, ShadowEntity s, LivingEntity t, int team) {
        if (!(s.getMainHandStack().getItem() instanceof ShadowWeaponItem item)) return false;
        double far = s.distanceTo(t);
        ServerWorld w = p.getServerWorld();
        float base = amount(d, team, 1);
        Vec3d to = t.getPos().subtract(s.getPos()).multiply(1, 0, 1), dir = to.lengthSquared() < 1e-3 ? Vec3d.fromPolar(0, s.getYaw()) : to.normalize();
        switch (item.weapon) {
            case DAGGER -> { // виринає за спиною: два швидкі уколи
                if (far > 12) return false;
                Vec3d at = t.getPos().add(Vec3d.fromPolar(0, t.getYaw()).multiply(-t.getWidth() / 2 - 1));
                ShadowLogic.puddle(s, 0.8f, 16);
                s.leap(at, t.getYaw());
                ShadowLogic.puddle(s, 0.9f, 18);
                s.dash(Vec3d.ZERO, 14);
                ShadowLogic.act(s, Act.HIT_ROLL);
                ShadowTasks.run(i -> {
                    if (gone(p, s) || !t.isAlive()) return false;
                    if (i == 6) ShadowLogic.act(s, Act.HIT_DASH);
                    if (i == 4 || i == 10) hit(p, t, base * 0.75f);
                    return i < 10;
                });
            }
            case SWORD, CHAIN -> { // пролітає наскрізь
                if (far > 9) return false;
                through(p, s, t, dir, far, base * 1.3f, 0);
            }
            case SPEAR -> { // випад здалеку: пробиває всіх на шляху
                if (far > 10 || far < 2) return false;
                s.dash(dir.multiply((far - 1.3) / 5), 6);
                ShadowLogic.act(s, Act.HIT_RUN);
                ShadowLogic.fx(s, Net.Fx.on(Net.FX_TRAIL, s, 0.8f, tone(d), 9));
                Vec3d from = s.getPos();
                ShadowTasks.run(i -> {
                    if (gone(p, s)) return false;
                    if (i < 5) return true;
                    for (LivingEntity e : ShadowLogic.enemies(p, from, far + 3)) {
                        Vec3d v = e.getPos().subtract(from);
                        double along = v.dotProduct(dir);
                        if (along > 0 && along < far + 2 && v.subtract(dir.multiply(along)).horizontalLength() < 1.1 && Math.abs(v.y) < 2) hit(p, e, base * 1.2f);
                    }
                    return false;
                });
            }
            case GAUNTLETS -> { // злітає й падає обома кулаками
                if (far > 8) return false;
                slam(p, d, s, t, base * 1.1f);
            }
            case SCYTHE -> { // коло косою стягує всіх до середини
                if (far > 3.4 + t.getWidth() / 2) return false;
                s.dash(Vec3d.ZERO, 14);
                ShadowLogic.act(s, Act.MORPH_SCYTHE);
                ShadowTasks.run(i -> {
                    if (gone(p, s)) return false;
                    if (i < 5) return true;
                    ShadowLogic.fx(s, Net.Fx.on(Net.FX_SLASH, s, (float) Math.toRadians(s.getYaw()), tone(d), 9));
                    ShadowLogic.sound(s, ModSounds.WHOOSH, 0.9f);
                    for (LivingEntity e : ShadowLogic.enemies(p, s.getPos(), 3.4)) {
                        hit(p, e, base);
                        if (e.getMaxHealth() < 100) {
                            Vec3d in = s.getPos().subtract(e.getPos()).multiply(0.14, 0, 0.14);
                            e.addVelocity(in.x, 0.08, in.z);
                            e.velocityModified = true;
                        }
                    }
                    return false;
                });
            }
            case JAVELIN, BOW -> { // здалеку: один важкий кидок або три швидкі стріли
                if (far > 18 || !s.canSee(t)) return false;
                boolean spear = item.weapon == ShadowWeapon.JAVELIN;
                s.gaze(t);
                s.dash(Vec3d.ZERO, spear ? 12 : 16);
                ShadowLogic.act(s, spear ? Act.THROW : Act.MORPH_BOW);
                ShadowTasks.run(i -> {
                    if (gone(p, s) || !t.isAlive()) return false;
                    if (i < 5 || !spear && (i - 5) % 4 != 0) return true;
                    s.gaze(t);
                    ShadowBolt b = new ShadowBolt(p, w, base * (spear ? 1.2f : 0.5f) / Skills.power(p), 0);
                    if (spear) b.setItem(ShadowWeaponItem.forged(ShadowWeapon.JAVELIN, ShadowData.stage(d.level), 0));
                    Vec3d from = s.getEyePos(), aim = t.getPos().add(0, t.getHeight() * 0.6, 0).subtract(from);
                    b.setPosition(from);
                    b.setVelocity(aim.normalize().add(0, 0.004 * aim.length(), 0).multiply(1.8));
                    w.spawnEntity(b);
                    ShadowLogic.sound(s, SoundEvents.ENTITY_ARROW_SHOOT, spear ? 0.7f : 1.2f);
                    return !spear && i < 13;
                });
            }
        }
        solo++;
        return true;
    }

    private static float tone(ShadowData d) {
        int stage = ShadowData.stage(d.level);
        return stage == 1 ? 1 : stage == 2 ? 3 : 0;
    }

    /** Ривок крізь здобич на той бік: лезо торкається її посередині. */
    private static void through(ServerPlayerEntity p, ShadowEntity s, LivingEntity t, Vec3d dir, double far, float amount, int wait) {
        ShadowTasks.run(i -> {
            if (gone(p, s)) return false;
            if (i < wait) return true;
            if (i == wait) {
                s.gaze(t);
                s.dash(dir.multiply((far * 2 + 0.6) / 7), 8);
                ShadowLogic.act(s, Act.HIT_RUN);
                ShadowLogic.fx(s, Net.Fx.on(Net.FX_TRAIL, s, 0.9f, tone(ShadowData.get(p)), 10));
            }
            if (i < wait + 4) return true;
            if (t.isAlive() && s.distanceTo(t) < 3.4 + t.getWidth() / 2) {
                hit(p, t, amount);
                ShadowLogic.sound(t, ModSounds.CUT, 1.2f);
            }
            return false;
        });
    }

    private static void slam(ServerPlayerEntity p, ShadowData d, ShadowEntity s, LivingEntity t, float amount) {
        Vec3d from = s.getPos();
        s.dash(Vec3d.ZERO, 22);
        ShadowLogic.act(s, Act.HIT_JUMP);
        ShadowTasks.run(i -> {
            if (gone(p, s)) return false;
            Vec3d land = Skills.ground(p.getServerWorld(), t.getPos().add(from.subtract(t.getPos()).multiply(1, 0, 1).normalize().multiply(t.getWidth() / 2 + 0.7)));
            if (i < 11) {
                float k = (i + 1) / 11f;
                Vec3d next = from.lerp(land, k).add(0, 2.6 * Math.sin(k * Math.PI), 0);
                s.dash(next.subtract(s.getPos()), 3);
                if (i == 6) ShadowLogic.act(s, Act.HIT_FALL);
                return true;
            }
            s.dash(Vec3d.ZERO, 8);
            ShadowLogic.fx(p, Net.Fx.at(Net.FX_RING, land, 2.6f, tone(d), 12));
            ShadowLogic.sound(s, ModSounds.SLAM, 1.1f);
            for (LivingEntity e : ShadowLogic.enemies(p, land, 2.6)) hit(p, e, amount);
            return false;
        });
    }

    // ---- Спільні ----

    /** Замкнене коло показує щось разом. Повертає, скільки тіків це триває; 0 - не вийшло. */
    static int perform(ServerPlayerEntity p, ShadowData d, List<ShadowEntity> ring, LivingEntity t, Group g) {
        int n = ring.size();
        if (n < 2 || !t.isAlive()) return 0;
        float base = amount(d, n, 1);
        together++;
        switch (g) {
            case SCISSORS -> { // двоє назустріч одне одному крізь здобич, за ними наступна пара
                int pairs = Math.min(3, n / 2);
                for (int i = 0; i < pairs; i++) for (int k = 0; k < 2; k++) {
                    ShadowEntity s = ring.get((i + k * (n / 2)) % n);
                    Vec3d to = t.getPos().subtract(s.getPos()).multiply(1, 0, 1);
                    through(p, s, t, to.normalize(), to.length(), base * 1.15f, i * 6);
                }
                return 14 + pairs * 6;
            }
            case TOSS -> { // одна підкидає, решта добиває в польоті
                boolean giant = t.getMaxHealth() >= 100;
                ShadowEntity first = ring.get(0);
                first.dash(Vec3d.ZERO, 14);
                first.gaze(t);
                ShadowLogic.act(first, Act.HIT_JUMP);
                ShadowTasks.run(i -> {
                    if (gone(p, first) || !t.isAlive()) return false;
                    if (i < 4) return true;
                    hit(p, t, base * 0.9f);
                    if (!giant) {
                        t.setVelocity(0, 0.82, 0);
                        t.velocityModified = true;
                    }
                    ShadowLogic.fx(p, Net.Fx.at(Net.FX_RING, t.getPos(), 1.8f, tone(d), 10));
                    ShadowLogic.sound(t, ModSounds.WHOOSH, 0.8f);
                    return false;
                });
                int others = Math.min(4, n - 1);
                for (int j = 0; j < others; j++) {
                    ShadowEntity s = ring.get(1 + j);
                    int wait = 7 + j * 2;
                    ShadowTasks.run(i -> {
                        if (gone(p, s) || !t.isAlive()) return false;
                        if (i < wait) return true;
                        if (i < wait + 5) { // злітає на висоту здобичі
                            Vec3d side = s.getPos().subtract(t.getPos()).multiply(1, 0, 1).normalize().multiply(0.9);
                            s.gaze(t);
                            s.dash(t.getPos().add(side).add(0, 0.3, 0).subtract(s.getPos()).multiply(1.0 / (wait + 5 - i)), 4);
                            if (i == wait) ShadowLogic.act(s, Act.HIT_DASH);
                            return true;
                        }
                        hit(p, t, base * 0.95f);
                        ShadowLogic.sound(t, ModSounds.CUT, 1.1f);
                        s.dash(Vec3d.ZERO, 5);
                        return false;
                    });
                }
                int down = 13 + others * 2;
                ShadowTasks.run(i -> {
                    if (i < down) return true;
                    if (t.isAlive() && !giant) { // останній удар гепає об землю
                        t.setVelocity(0, -1.1, 0);
                        t.velocityModified = true;
                    }
                    return false;
                });
                return down + 8;
            }
            default -> { // карусель: коло мчить довкола здобичі, і кожна тінь ріже на ходу
                ShadowLogic.sound(t, ModSounds.WHOOSH, 0.7f);
                ShadowTasks.run(i -> {
                    if (!t.isAlive() || !p.isAlive() || t.getWorld() != p.getWorld()) return false;
                    if (i % 3 != 2) return true;
                    ShadowEntity s = ring.get(i / 3 % n);
                    if (!gone(p, s)) {
                        ShadowLogic.act(s, Act.HIT_SLIDE);
                        if (s.distanceTo(t) < 4.4 + t.getWidth() / 2) hit(p, t, base * 0.6f);
                        if (i % 6 == 2) ShadowLogic.sound(s, ModSounds.SWING, 1.2f);
                    }
                    return i < 26;
                });
                return 30;
            }
        }
    }
}
