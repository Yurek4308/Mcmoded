package ua.shadowself;

import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.projectile.ProjectileEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Ланцюг із серпом: млин на праву кнопку, кидок із гаком і чотири навички. */
final class Chains {
    private Chains() {
    }

    private static int rank(ShadowData d) {
        return d.rank(ShadowWeapon.CHAIN);
    }

    /** Скільки тіків летить вантаж на таку відстань; клієнт малює його з тією ж швидкістю. */
    static int flight(double far) {
        return 3 + (int) Math.round(far / 4.5);
    }

    /** Ланцюг у ворога на кінці: hold - скільки тіків від кидка до повернення. */
    private static void chain(ServerPlayerEntity p, LivingEntity t, int hold) {
        ShadowLogic.fx(p, new Net.Fx(Net.FX_CHAIN, p.getId(), t.getX(), t.getY() + t.getHeight() * 0.55, t.getZ(), t.getId(), hold, hold + 7));
    }

    private static boolean heavy(LivingEntity e) {
        return e.getMaxHealth() >= 100;
    }

    private static void throwAt(LivingEntity e, Vec3d v) {
        e.setVelocity(v);
        e.velocityModified = true;
    }

    // ---- Права кнопка ----

    /** Поки кнопку тримають, вантаж кружляє над головою: ранить тих, хто поруч, і збиває снаряди. */
    static void spin(ServerPlayerEntity p, ShadowData d, int used) {
        if (used == 1) ShadowLogic.sound(p, ModSounds.WHOOSH, 0.9f);
        if (used < 4) return;
        if (!d.spend(0.35f)) {
            ShadowLogic.say(p, "no_energy");
            p.clearActiveItem();
            return;
        }
        float charge = MathHelper.clamp(used / (float) ShadowWeaponItem.CHARGE, 0, 1);
        sweep(p, 1.8 + 1.4 * charge, used % 7 == 0 ? 2 + d.level * 0.07f : 0, 0.25);
        if (used % 7 == 0) ShadowLogic.sound(p, ModSounds.SWING, 0.75f + 0.3f * charge);
    }

    private static void sweep(ServerPlayerEntity p, double radius, float damage, double push) {
        for (ProjectileEntity shot : p.getServerWorld().getEntitiesByClass(ProjectileEntity.class, p.getBoundingBox().expand(radius + 0.4), s -> s.getOwner() != p && !(s instanceof ShadowBolt b && b.getOwner() instanceof ShadowEntity))) {
            if (shot.getVelocity().lengthSquared() < 0.02) continue;
            shot.setVelocity(shot.getVelocity().multiply(-0.8));
            shot.setOwner(p);
            shot.velocityModified = true;
            ShadowLogic.sound(p, ModSounds.PARRY, 1.3f);
        }
        if (damage <= 0) return;
        for (LivingEntity e : ShadowLogic.enemies(p, p.getPos(), radius)) {
            Skills.hit(p, e, damage);
            if (!heavy(e)) e.takeKnockback(push, p.getX() - e.getX(), p.getZ() - e.getZ());
        }
    }

    /** Відпустили: вантаж летить у ворога, впивається й смикає його до тебе. Велетня не зрушити, тож летиш ти. */
    static void cast(ServerPlayerEntity p, int used) {
        ShadowData d = ShadowData.get(p);
        float charge = MathHelper.clamp(used / (float) ShadowWeaponItem.CHARGE, 0, 1);
        LivingEntity t = ShadowLogic.lookTarget(p, p, 12 + rank(d) * 1.5);
        if (t == null) {
            if (used < 6) ShadowLogic.say(p, "no_reach");
            return;
        }
        if (!d.canSpend(5)) {
            ShadowLogic.say(p, "no_energy");
            return;
        }
        d.spend(5);
        int fly = flight(t.distanceTo(p));
        Special.rest(p, d, ShadowWeapon.CHAIN, 34);
        ShadowLogic.act(p, Act.CHAIN_CAST);
        ShadowLogic.sound(p, ModSounds.HOOK, 0.9f);
        chain(p, t, fly + 11);
        ServerWorld w = p.getServerWorld();
        ShadowTasks.run(i -> {
            if (!p.isAlive() || p.getWorld() != w || !t.isAlive()) return false;
            if (i < fly) return true;
            if (i == fly) {
                Skills.hit(p, t, (6 + d.level * 0.2f + rank(d) * 2) * (0.7f + 0.8f * charge));
                if (t.isAlive()) ShadowWeaponItem.weigh(p, d, t, charge > 0.6f);
                if (heavy(t)) Special.stun(p, t, 30);
                ShadowLogic.fx(p, Net.Fx.at(Net.FX_BURST, t.getPos().add(0, t.getHeight() * 0.5, 0), 1.3f, 0, 9));
                ShadowLogic.sound(t, ModSounds.SPLAT, 0.9f);
                return true;
            }
            if (i == fly + 1) ShadowLogic.act(p, Act.CHAIN_HAUL);
            if (i < fly + 3) return true;
            Vec3d way = p.getPos().subtract(t.getPos());
            double far = way.length();
            if (heavy(t)) {
                if (i == fly + 3 && far > 3.5) {
                    p.setVelocity(way.multiply(-Math.min(1.5, 0.3 + far * 0.12) / far).add(0, 0.25, 0));
                    p.velocityModified = true;
                    p.fallDistance = 0;
                }
                return false;
            }
            if (far < 2.4 || i == fly + 10) {
                throwAt(t, way.multiply(0.03));
                Special.stun(p, t, 12 + Math.round(16 * charge));
                return false;
            }
            throwAt(t, way.multiply(Math.min(1.15, 0.25 + far * 0.13) / far).add(0, i == fly + 3 ? 0.22 : 0.02, 0));
            return i < fly + 11;
        });
    }

    // ---- Навички ----

    /** Петля: до трьох ворогів попереду, усі стягнуті в одну купу перед тобою. */
    static boolean lasso(ServerPlayerEntity p, ShadowData d) {
        List<LivingEntity> prey = Skills.cone(p, 10, 0.6);
        prey.removeIf(e -> !p.canSee(e));
        prey.sort(Comparator.comparingDouble(e -> e.squaredDistanceTo(p)));
        if (prey.isEmpty()) {
            ShadowLogic.say(p, "no_target");
            return false;
        }
        List<LivingEntity> caught = new ArrayList<>(prey.subList(0, Math.min(3 + rank(d), prey.size())));
        int fly = flight(caught.get(caught.size() - 1).distanceTo(p));
        for (LivingEntity e : caught) chain(p, e, fly + 12);
        ServerWorld w = p.getServerWorld();
        float k = d.level;
        ShadowTasks.run(i -> {
            if (!p.isAlive() || p.getWorld() != w) return false;
            if (i < fly) return true;
            if (i == fly) for (LivingEntity e : caught) if (e.isAlive()) {
                Skills.hit(p, e, 5 + k * 0.17f);
                if (heavy(e)) Special.stun(p, e, 34);
            }
            if (i == fly + 1) ShadowLogic.act(p, Act.CHAIN_HAUL);
            if (i < fly + 3) return true;
            Vec3d heap = p.getPos().add(Vec3d.fromPolar(0, p.getYaw()).multiply(2.4));
            for (LivingEntity e : caught) {
                if (!e.isAlive() || heavy(e)) continue;
                if (i == fly + 11) {
                    Special.stun(p, e, 26);
                    continue;
                }
                Vec3d way = heap.subtract(e.getPos());
                double far = way.length();
                throwAt(e, far < 0.7 ? Vec3d.ZERO : way.multiply(Math.min(1.1, 0.2 + far * 0.15) / far).add(0, i == fly + 3 ? 0.2 : 0, 0));
            }
            return i < fly + 11;
        });
        return true;
    }

    static final int MILL = 48;
    static final double MILL_RADIUS = 4.4;

    /** Млин: дві з половиною секунди ланцюг косить усе довкола, а ти йдеш куди хочеш. */
    static void mill(ServerPlayerEntity p, ShadowData d) {
        ShadowLogic.act(p, Act.CHAIN_MILL);
        ServerWorld w = p.getServerWorld();
        float k = d.level;
        ShadowTasks.run(i -> {
            if (!p.isAlive() || p.getWorld() != w || d.weapon != ShadowWeapon.CHAIN.ordinal()) return false;
            if (i < 4) return true;
            sweep(p, MILL_RADIUS, i % 8 == 4 ? 3 + k * 0.12f : 0, 0.18);
            if (i % 8 == 4) ShadowLogic.sound(p, ModSounds.SWING, 0.8f);
            return i < MILL;
        });
    }

    /** Якір: серп у землі тримає всіх довкола на ланцюгах, і біль одного дістається кожному. */
    static boolean anchor(ServerPlayerEntity p, ShadowData d) {
        LivingEntity look = ShadowLogic.lookTarget(p, p, 14);
        Vec3d at = Skills.ground(p.getServerWorld(), look != null ? look.getPos() : p.getPos().add(Vec3d.fromPolar(0, p.getYaw()).multiply(3.5)));
        List<LivingEntity> held = ShadowLogic.enemies(p, at, 6);
        if (held.isEmpty()) {
            ShadowLogic.say(p, "no_target");
            return false;
        }
        held.sort(Comparator.comparingDouble(e -> e.squaredDistanceTo(at)));
        List<LivingEntity> linked = new ArrayList<>(held.subList(0, Math.min(8, held.size())));
        ServerWorld w = p.getServerWorld();
        int lasts = 130;
        ShadowLogic.fx(p, Net.Fx.at(Net.FX_PUDDLE, at, 2.2f, ShadowData.stage(d.level) == 2 ? 3 : ShadowData.stage(d.level), lasts));
        for (LivingEntity e : linked) ShadowLogic.fx(p, new Net.Fx(Net.FX_CHAIN, 0, at.x, at.y + 0.1, at.z, e.getId(), lasts, lasts + 6));
        Map<LivingEntity, Float> health = new HashMap<>();
        float k = d.level;
        ShadowTasks.run(i -> {
            if (!p.isAlive() || p.getWorld() != w) return false;
            if (i == 5) {
                Skills.spikes(p, at, 2.2, 4 + k * 0.12f, 0.15);
                for (LivingEntity e : linked) health.put(e, e.getHealth());
                return true;
            }
            if (i < 6) return true;
            linked.removeIf(e -> !e.isAlive() || e.isRemoved());
            if (linked.isEmpty()) return false;
            Map<LivingEntity, Float> hurt = new HashMap<>();
            for (LivingEntity e : linked) {
                float lost = health.getOrDefault(e, e.getHealth()) - e.getHealth();
                if (lost > 0.5f) hurt.put(e, lost);
                Vec3d way = at.subtract(e.getPos());
                double far = way.horizontalLength();
                if (!heavy(e) && far > 4) throwAt(e, way.multiply(0.12 * Math.min(4, far - 3) / far).add(0, Math.max(-0.4, e.getVelocity().y), 0));
            }
            for (Map.Entry<LivingEntity, Float> h : hurt.entrySet()) for (LivingEntity e : linked) if (e != h.getKey()) {
                e.timeUntilRegen = 0;
                e.damage(p.getDamageSources().magic(), Math.min(14, h.getValue() * 0.4f));
                w.spawnParticles(ModParticles.SPARK, e.getX(), e.getBodyY(0.6), e.getZ(), 5, 0.2, 0.2, 0.2, 0.04);
            }
            for (LivingEntity e : linked) health.put(e, e.getHealth());
            return i < lasts;
        });
        return true;
    }

    /** Шибениця: здіймає ворога в небо й гепає ним об землю. */
    static boolean gallows(ServerPlayerEntity p, ShadowData d) {
        LivingEntity t = ShadowLogic.lookTarget(p, p, 15);
        if (t == null) {
            ShadowLogic.say(p, "no_target");
            return false;
        }
        int fly = flight(t.distanceTo(p));
        chain(p, t, fly + 26);
        ServerWorld w = p.getServerWorld();
        float k = d.level;
        double floor = t.getY();
        ShadowTasks.run(i -> {
            if (!p.isAlive() || p.getWorld() != w || !t.isAlive()) return false;
            if (i < fly) return true;
            if (i == fly) {
                Skills.hit(p, t, 6 + k * 0.15f);
                if (heavy(t)) Special.stun(p, t, 40);
                ShadowLogic.act(p, Act.CHAIN_HAUL);
            }
            boolean big = heavy(t);
            if (i < fly + 14) {
                if (!big) throwAt(t, new Vec3d(0, t.getY() < floor + 5 ? 0.62 : 0.04, 0));
                t.fallDistance = 0;
                return true;
            }
            if (i == fly + 14) ShadowLogic.act(p, Act.CHAIN_CAST);
            if (i < fly + 17) return true;
            if (!big) throwAt(t, new Vec3d(0, -2.3, 0));
            t.fallDistance = 0;
            if (!big && !t.isOnGround() && i < fly + 30) return true;
            Vec3d at = t.getPos();
            for (LivingEntity e : ShadowLogic.enemies(p, at, 4.2)) {
                Skills.hit(p, e, e == t ? 16 + k * 0.5f : 9 + k * 0.25f);
                if (e != t) e.takeKnockback(0.9, at.x - e.getX(), at.z - e.getZ());
            }
            if (t.isAlive()) ShadowWeaponItem.weigh(p, d, t, true);
            ShadowLogic.fx(p, Net.Fx.at(Net.FX_RING, at, 4.4f, 0, 14));
            ShadowLogic.fx(p, Net.Fx.at(Net.FX_SPIKES, at, 2.6f, 0, 22));
            w.spawnParticles(ModParticles.DROP, at.x, at.y + 0.2, at.z, 30, 1, 0.1, 1, 0.2);
            ShadowLogic.sound(t, ModSounds.SLAM, 0.6f);
            return false;
        });
        return true;
    }

    /** Кому ланцюг ще не дотягнувся, а хто вже поруч: удар серії номер hits дістає по-своєму. {дальність, косинус кута}. */
    static double[] arc(int hits) {
        return switch (Math.floorMod(hits, 4)) {
            case 2 -> new double[]{6.4, 0.9};
            case 3 -> new double[]{5.2, -1};
            default -> new double[]{5.6, 0.1};
        };
    }
}
