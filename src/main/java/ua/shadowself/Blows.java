package ua.shadowself;

import net.minecraft.entity.LivingEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.math.Vec3d;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;

/**
 * Удари землею й з неба, спільні для всіх ворожих тіней. Кожен видно заздалегідь і кожного можна уникнути:
 * хвилю перестрибнути, з калюжі вийти, від борозни відступити вбік.
 */
final class Blows {
    private Blows() {
    }

    /** Кому вже казали, як вийти із зашморгу: досить разу за гру. */
    private static final Set<java.util.UUID> TAUGHT = new HashSet<>();

    /** Гравці, яких тут можна зачепити. */
    static List<ServerPlayerEntity> prey(ServerWorld w, Vec3d at, double r) {
        List<ServerPlayerEntity> list = new ArrayList<>();
        for (ServerPlayerEntity p : w.getPlayers()) if (p.isAlive() && !p.isSpectator() && !p.isCreative() && p.squaredDistanceTo(at) < r * r) list.add(p);
        return list;
    }

    /** Хвиля біжить землею від точки at: її перестрибують. tint - колір, як у Net.Fx. */
    static void quake(LivingEntity by, Vec3d at, float radius, int ticks, float tint, Consumer<LivingEntity> hit) {
        ServerWorld w = (ServerWorld) by.getWorld();
        ShadowLogic.fx(by, Net.Fx.at(Net.FX_RING, at, radius, tint, ticks));
        ShadowLogic.sound(by, ModSounds.SLAM, 0.75f);
        Set<LivingEntity> done = new HashSet<>();
        ShadowTasks.run(t -> {
            if (by.isRemoved()) return false;
            float k = (t + 0.5f) / ticks, r = 0.4f + radius * (1 - (1 - k) * (1 - k));
            for (ServerPlayerEntity p : prey(w, at, radius + 2)) {
                double far = p.getPos().subtract(at).horizontalLength(), high = p.getY() - at.y;
                if (done.contains(p) || Math.abs(far - r) > 0.85 || high > 0.45 || high < -1.5) continue;
                done.add(p);
                hit.accept(p);
            }
            return t < ticks * 0.8;
        });
    }

    /** Борозна шипів: виростає крок за кроком у напрямі yaw. */
    static void furrow(LivingEntity by, Vec3d from, float yaw, int steps, double step, float wide, float tint, Set<LivingEntity> done, Consumer<LivingEntity> hit) {
        ServerWorld w = (ServerWorld) by.getWorld();
        Vec3d dir = Vec3d.fromPolar(0, yaw);
        ShadowTasks.run(t -> {
            if (by.isRemoved()) return false;
            if (t % 2 != 0) return true;
            int i = t / 2;
            Vec3d at = Skills.ground(w, from.add(dir.multiply(1.6 + step * i)));
            if (Math.abs(at.y - from.y) > 3) return false;
            ShadowLogic.fx(by, Net.Fx.at(Net.FX_SPIKES, at, wide, tint, 17));
            if (i % 3 == 0) w.playSound(null, at.x, at.y, at.z, ModSounds.SPIKES, net.minecraft.sound.SoundCategory.HOSTILE, 0.7f, 1.1f);
            for (ServerPlayerEntity p : prey(w, at, wide + 1.6)) {
                if (done.contains(p) || p.getPos().subtract(at).horizontalLength() > wide + 0.45 || Math.abs(p.getY() - at.y) > 1.3) continue;
                done.add(p);
                hit.accept(p);
            }
            return i + 1 < steps;
        });
    }

    /** Калюжа темніє, а за wait тіків із неї б'є. */
    static void burst(LivingEntity by, Vec3d at, float radius, int wait, float tint, Consumer<LivingEntity> hit) {
        ServerWorld w = (ServerWorld) by.getWorld();
        ShadowLogic.fx(by, Net.Fx.at(Net.FX_PUDDLE, at, radius, tint, wait + 14));
        ShadowTasks.run(t -> {
            if (by.isRemoved()) return false;
            if (t < wait) return true;
            ShadowLogic.fx(by, Net.Fx.at(Net.FX_SPIKES, at, radius * 0.92f, tint, 20));
            w.playSound(null, at.x, at.y, at.z, ModSounds.SPIKES, net.minecraft.sound.SoundCategory.HOSTILE, 0.9f, 0.9f);
            for (ServerPlayerEntity p : prey(w, at, radius + 2)) if (p.getPos().subtract(at).horizontalLength() < radius + 0.2 && Math.abs(p.getY() - at.y) < 2) hit.accept(p);
            return false;
        });
    }

    /**
     * Зашморг: коло довкола здобичі спершу світиться, а тоді стискається до середини. Перестрибнути його, коли добіжить,
     * або вийти крізь розрив. gap - куди дивиться розрив, half - половина дуги в градусах (180 - без розриву).
     */
    static void noose(LivingEntity by, Vec3d at, float r0, float gap, float half, int warn, int ticks, int hue, Consumer<LivingEntity> hit) {
        ServerWorld w = (ServerWorld) by.getWorld();
        float yaw = gap + 180;
        for (ServerPlayerEntity p : prey(w, at, r0 + 1)) if (TAUGHT.add(p.getUuid())) ShadowLogic.say(p, half < 180 ? "noose" : "noose_whole");
        for (int i = 0; i < 2; i++) Hush.send(w, new Net.Ripple(at.x, at.y, at.z, r0 + 0.3f * i, r0 + 0.3f * i - 0.02f, yaw, half, warn + 2, hue));
        w.playSound(null, at.x, at.y, at.z, ModSounds.CHARGE, net.minecraft.sound.SoundCategory.HOSTILE, 1, 0.7f);
        Set<LivingEntity> done = new HashSet<>();
        ShadowTasks.run(t -> {
            if (by.isRemoved() || !by.isAlive()) return false;
            if (t < warn) return true;
            int n = t - warn;
            if (n == 0) w.playSound(null, at.x, at.y, at.z, ModSounds.WHOOSH, net.minecraft.sound.SoundCategory.HOSTILE, 1.2f, 0.7f);
            if (n < 5 && n % 2 == 0) Hush.send(w, new Net.Ripple(at.x, at.y, at.z, r0, 0, yaw, half, ticks, n == 0 ? hue : dim(hue, 0.55f)));
            float r = r0 * (1 - (n + 0.5f) / ticks);
            for (ServerPlayerEntity p : prey(w, at, r0 + 2)) {
                Vec3d to = p.getPos().subtract(at);
                double far = to.horizontalLength();
                if (done.contains(p) || Math.abs(far - r) > 0.8 || to.y > 0.45 || to.y < -1.5) continue;
                if (half < 180 && far > 0.9 && Math.abs(net.minecraft.util.math.MathHelper.wrapDegrees(Fauna.bearing(to.x, to.z) - yaw)) > half) continue;
                done.add(p);
                hit.accept(p);
            }
            if (n + 1 < ticks) return true;
            ShadowLogic.fx(by, Net.Fx.at(Net.FX_BURST, at.add(0, 0.3, 0), 1.3f, 0, 10));
            return false;
        });
    }

    private static int dim(int hue, float k) {
        return (int) ((hue >> 16 & 255) * k) << 16 | (int) ((hue >> 8 & 255) * k) << 8 | (int) ((hue & 255) * k);
    }

    /** Земля рветься просто за п'ятами: n разів, щоразу там, де здобич була мить тому, а кожен третій - там, де мала б бути. Не спинятись і міняти бік. */
    static void heels(LivingEntity by, ServerPlayerEntity p, int n, int every, float radius, float tint, Consumer<LivingEntity> hit) {
        ServerWorld w = (ServerWorld) by.getWorld();
        ShadowTasks.run(t -> {
            if (by.isRemoved() || !by.isAlive() || !p.isAlive() || p.getWorld() != w) return false;
            if (t % every != 0) return true;
            int i = t / every;
            Vec3d at = Skills.ground(w, ahead(p, i % 3 == 2 ? 15 : 4).add(0, 0.6, 0));
            burst(by, at, radius, 13, tint, hit);
            return i + 1 < n;
        });
    }

    /** Граблі: кілька борозен віялом, між ними можна стояти. */
    static void rake(LivingEntity by, Vec3d from, float yaw, int n, float spread, int steps, float tint, Consumer<LivingEntity> hit) {
        Set<LivingEntity> done = new HashSet<>();
        for (int i = 0; i < n; i++) furrow(by, from, yaw + (i - (n - 1) / 2f) * spread, steps, 1.35, 0.8f, tint, done, hit);
    }

    /** Дощ: над кожною калюжею з неба падає снаряд. */
    static void rain(LivingEntity by, List<Vec3d> spots, int wait, float damage, float tint, ItemStack look) {
        ServerWorld w = (ServerWorld) by.getWorld();
        for (int i = 0; i < spots.size(); i++) {
            Vec3d at = spots.get(i);
            int when = wait + i * 2;
            ShadowLogic.fx(by, Net.Fx.at(Net.FX_PUDDLE, at, 1.25f, tint, when + 10));
            ShadowTasks.run(t -> {
                if (by.isRemoved()) return false;
                if (t < when) return true;
                Vec3d from = at.add(0, 9, 0);
                if (!w.getBlockState(net.minecraft.util.math.BlockPos.ofFloored(from)).isAir()) from = at.add(0, 3.5, 0);
                ShadowBolt b = new ShadowBolt(by, w, damage, 0);
                if (look != null) b.setItem(look.copy());
                b.setPosition(from);
                b.setVelocity(0, -1.7, 0);
                w.spawnEntity(b);
                ShadowLogic.sound(b, SoundEvents.ENTITY_ARROW_SHOOT, 1.2f);
                return false;
            });
        }
    }

    /** Жбурнути одного гравця в іншого. Долетів - боляче обом; хто відскочив убік, того й не зачепить. */
    static void toss(LivingEntity by, ServerPlayerEntity p, ServerPlayerEntity at, float damage) {
        ServerWorld w = (ServerWorld) by.getWorld();
        Vec3d to = ahead(at, 5).subtract(p.getPos());
        double k = net.minecraft.util.math.MathHelper.clamp(to.horizontalLength() * 0.17, 0.7, 1.9);
        Vec3d v = to.multiply(1, 0, 1).normalize().multiply(k);
        Vec3d from = p.getPos();
        p.setVelocity(v.x, 0.38, v.z);
        p.velocityModified = true;
        ShadowLogic.fx(by, Net.Fx.on(Net.FX_TRAIL, p, 1.5f, 0, 16));
        ShadowTasks.run(t -> {
            if (!p.isAlive() || !at.isAlive() || p.getWorld() != w || at.getWorld() != w) return false;
            if (t == 3 && p.getPos().distanceTo(from) < 0.8) { // щойно з рук: гра ще ставила його на ноги й поштовх загубила
                p.setVelocity(v.x, 0.38, v.z);
                p.velocityModified = true;
            }
            if (p.squaredDistanceTo(at) < 2.6 * 2.6 && t > 1) {
                for (ServerPlayerEntity q : List.of(p, at)) {
                    q.damage(by.getDamageSources().mobAttack(by), damage);
                    ShadowLogic.fx(by, Net.Fx.at(Net.FX_RING, q.getPos().add(0, 0.05, 0), 1.8f, 0, 10));
                }
                Vec3d off = at.getPos().subtract(p.getPos()).multiply(1, 0, 1).normalize();
                at.addVelocity(off.x * 0.6, 0.32, off.z * 0.6);
                at.velocityModified = true;
                ShadowLogic.say(at, "blind_flung_at");
                return false;
            }
            return t < 26;
        });
    }

    /** Брила рідини летить дугою туди, де темніє калюжа. */
    static void lump(LivingEntity by, Vec3d at, float radius, float tint, Consumer<LivingEntity> hit) {
        ServerWorld w = (ServerWorld) by.getWorld();
        int fly = 20;
        Vec3d from = by.getEyePos().add(0, by.getHeight() * 0.25, 0), way = at.subtract(from);
        ShadowBolt b = new ShadowBolt(by, w, 0, 0);
        b.becomeLump();
        b.setPosition(from);
        b.setVelocity(way.x / 18.2, (way.y + 8.93) / 18.2, way.z / 18.2);
        w.spawnEntity(b);
        ShadowLogic.fx(by, Net.Fx.at(Net.FX_PUDDLE, at, radius, tint, fly + 12));
        ShadowLogic.sound(by, ModSounds.WHOOSH, 0.6f);
        ShadowTasks.run(t -> {
            if (by.isRemoved()) return false;
            if (t < fly) return true;
            b.discard();
            ShadowLogic.fx(by, Net.Fx.at(Net.FX_BURST, at.add(0, 0.3, 0), radius * 1.1f, tint, 13));
            if (tint == 5) Hush.send(w, new Net.Ripple(at.x, at.y, at.z, 0.4f, radius + 1.8f, 0, 180, 15, 0xC8EEFF)); // на кризі біле коло, а не темне
            else ShadowLogic.fx(by, Net.Fx.at(Net.FX_RING, at, radius + 0.6f, tint, 12));
            w.playSound(null, at.x, at.y, at.z, ModSounds.SLAM, net.minecraft.sound.SoundCategory.HOSTILE, 1, 0.8f);
            for (ServerPlayerEntity p : prey(w, at, radius + 2)) if (p.getPos().subtract(at).horizontalLength() < radius + 0.3 && Math.abs(p.getY() - at.y) < 2.4) hit.accept(p);
            return false;
        });
    }

    /** Серп рідини, що летить уперед над землею. */
    static void crescent(LivingEntity by, Vec3d start, float yaw, float size, int ticks, int tint, Consumer<LivingEntity> hit) {
        ServerWorld w = (ServerWorld) by.getWorld();
        Vec3d dir = Vec3d.fromPolar(0, yaw);
        ShadowLogic.fx(by, new Net.Fx(Net.FX_WAVE, -tint, start.x, start.y + 0.9, start.z, yaw, size, ticks));
        ShadowLogic.sound(by, ModSounds.WHOOSH, 0.9f);
        Set<LivingEntity> done = new HashSet<>();
        ShadowTasks.run(t -> {
            if (by.isRemoved()) return false;
            Vec3d at = start.add(dir.multiply(t * Skills.WAVE_SPEED));
            for (ServerPlayerEntity p : prey(w, at, size + 2)) {
                Vec3d to = p.getPos().subtract(at).multiply(1, 0, 1);
                double ahead = to.dotProduct(dir), side = Math.abs(to.x * dir.z - to.z * dir.x);
                if (done.contains(p) || Math.abs(ahead) > 1.1 || side > size * 0.95 || Math.abs(p.getY() - start.y) > 1.7) continue;
                done.add(p);
                hit.accept(p);
            }
            return t < ticks;
        });
    }

    /** Точка, де гравець буде за ticks тіків, якщо бігтиме далі. */
    static Vec3d ahead(LivingEntity t, int ticks) {
        Vec3d v = t instanceof ServerPlayerEntity p ? ShadowData.get(p).drift : t.getVelocity();
        Vec3d lead = new Vec3d(v.x * ticks, 0, v.z * ticks); // ривок чи крок крізь тінь не має відводити удар бозна-куди
        double far = lead.length();
        return t.getPos().add(far > 7 ? lead.multiply(7 / far) : lead);
    }
}
