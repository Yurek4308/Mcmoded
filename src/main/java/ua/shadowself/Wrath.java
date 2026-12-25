package ua.shadowself;

import net.minecraft.entity.LivingEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Гнів: сили зброї третього покоління. Одразу з 40 рівня літаючі ікла повторюють удар по інших ворогах;
 * перший ранг пробудження запалює рани чорним вогнем, другий випускає пащу на завершальному ударі,
 * а на третьому вогонь перескакує із ворога на ворога.
 */
public final class Wrath {
    /** Хто горить: чий вогонь, скільки тіків лишилось і скільки разів він ще може перескочити. */
    private static final class Burn {
        UUID owner;
        int left, jumps, shown;
        float power;
    }

    private static final Map<LivingEntity, Burn> BURNS = new HashMap<>();

    private Wrath() {
    }

    static void clear() {
        BURNS.clear();
    }

    public static boolean burns(LivingEntity e) {
        return BURNS.containsKey(e);
    }

    static boolean has(ShadowData d, ShadowWeapon w) {
        return w != null && ShadowData.stage(d.level) == 2;
    }

    /** Удар зброєю влучив. finish - завершальний у серії. */
    static void struck(ServerPlayerEntity p, ShadowData d, LivingEntity target, ShadowWeapon w, boolean finish) {
        if (!has(d, w) || !target.isAlive() && !finish) return;
        int rank = d.rank(w);
        long now = p.getWorld().getTime();
        if (now - d.flockAt >= 9 || now < d.flockAt) {
            d.flockAt = now;
            flock(p, d, target, w, rank);
        }
        if (rank >= 1) ignite(p, target, 70 + 20 * rank, power(d, rank), rank >= 3 ? 2 : 0);
        if (rank >= 2 && finish) bite(p, d, target, w, rank);
    }

    private static float power(ShadowData d, int rank) {
        return (0.8f + d.level * 0.03f) * (1 + 0.15f * rank);
    }

    /** Звідки зриваються ікла: зброя праворуч від тулуба. */
    private static Vec3d hand(ServerPlayerEntity p) {
        float a = p.getYaw() * MathHelper.RADIANS_PER_DEGREE;
        return p.getPos().add(-MathHelper.cos(a) * 0.45 - MathHelper.sin(a) * 0.5, p.getHeight() * 0.68, -MathHelper.sin(a) * 0.45 + MathHelper.cos(a) * 0.5);
    }

    /** Ікла летять у сусідів, а коли їх немає, одне добиває ту саму ціль. */
    private static void flock(ServerPlayerEntity p, ShadowData d, LivingEntity target, ShadowWeapon w, int rank) {
        int count = 1 + rank;
        List<LivingEntity> prey = ShadowLogic.enemies(p, target.getPos(), 5.5 + rank);
        prey.remove(target);
        prey.removeIf(e -> !p.canSee(e));
        prey.sort(Comparator.comparingDouble(e -> e.squaredDistanceTo(target)));
        List<LivingEntity> aims = new ArrayList<>(prey.subList(0, Math.min(count, prey.size())));
        boolean alone = aims.isEmpty();
        if (alone) aims.add(target);
        float amount = ((float) w.damage * 0.3f + d.level * 0.05f) * (1 + 0.1f * rank) * (alone ? 0.7f : 1);
        ServerWorld world = p.getServerWorld();
        int n = 0;
        for (LivingEntity e : aims) {
            int fly = 4 + (int) Math.min(5, p.distanceTo(e) * 0.45), wait = n * 2;
            float seed = (n * 7 + p.getRandom().nextInt(40)) + 0.5f;
            n++;
            boolean[] out = {false};
            ShadowTasks.run(i -> {
                if (!p.isAlive() || p.getWorld() != world || !e.isAlive() || e.getWorld() != world) return false;
                if (i < wait) return true;
                if (!out[0]) {
                    out[0] = true;
                    Vec3d from = hand(p);
                    ShadowLogic.fx(p, new Net.Fx(Net.FX_FANG, e.getId(), from.x, from.y, from.z, fly, seed, fly + 12));
                    ShadowLogic.sound(p, ModSounds.WHOOSH, 1.7f);
                }
                if (i < wait + fly) return true;
                Skills.hit(p, e, amount);
                ShadowLogic.sound(e, ModSounds.CUT, 1.5f);
                if (rank >= 1) ignite(p, e, 50 + 15 * rank, power(d, rank) * 0.7f, 0);
                return false;
            });
        }
    }

    /** Чорний вогонь: ранить двічі на секунду, а господаря трохи лікує. */
    static void ignite(ServerPlayerEntity p, LivingEntity e, int ticks, float power, int jumps) {
        if (!e.isAlive()) return;
        Burn b = BURNS.get(e);
        if (b == null) {
            b = new Burn();
            BURNS.put(e, b);
            ShadowLogic.sound(e, ModSounds.FLOW_OUT, 1.5f);
        }
        b.owner = p.getUuid();
        b.left = Math.max(b.left, ticks);
        b.power = Math.max(b.power, power);
        b.jumps = Math.max(b.jumps, jumps);
        show(e, b);
    }

    private static void show(LivingEntity e, Burn b) {
        if (b.shown > 12) return; // клієнт іще малює попереднє полумʼя
        b.shown = b.left;
        ShadowLogic.fx(e, Net.Fx.on(Net.FX_BLAZE, e, b.power, 0, b.left));
    }

    static void tick(ServerWorld w) {
        if (BURNS.isEmpty()) return;
        List<Runnable> after = new ArrayList<>();
        for (Iterator<Map.Entry<LivingEntity, Burn>> it = BURNS.entrySet().iterator(); it.hasNext(); ) {
            Map.Entry<LivingEntity, Burn> en = it.next();
            LivingEntity e = en.getKey();
            Burn b = en.getValue();
            if (e.isRemoved() && e.isAlive()) {
                it.remove();
                continue;
            }
            if (e.getWorld() != w) continue;
            ServerPlayerEntity p = w.getServer().getPlayerManager().getPlayer(b.owner);
            if (p == null || p.getWorld() != w || e.isTouchingWater() && e.age % 2 == 0 && --b.left <= 0) {
                it.remove();
                continue;
            }
            b.shown--;
            if (!e.isAlive()) { // згорів: вогонь шукає наступного
                it.remove();
                if (b.jumps > 0) after.add(() -> spread(p, e, b, 4.5));
                ShadowLogic.fx(e, Net.Fx.at(Net.FX_BURST, e.getPos().add(0, e.getHeight() * 0.5, 0), 1.3f, 3, 10));
                continue;
            }
            if (--b.left <= 0) {
                it.remove();
                continue;
            }
            if (b.left % 10 == 0) {
                after.add(() -> {
                    sear(p, e, b.power);
                    if (p.getHealth() < p.getMaxHealth()) p.heal(0.12f + b.power * 0.08f);
                });
                if (b.jumps > 0 && b.left % 30 == 0) after.add(() -> spread(p, e, b, 3));
            }
            if (b.shown <= 0) show(e, b);
        }
        after.forEach(Runnable::run);
    }

    private static void spread(ServerPlayerEntity p, LivingEntity from, Burn b, double far) {
        for (LivingEntity e : ShadowLogic.enemies(p, from.getPos(), far)) {
            if (e == from || BURNS.containsKey(e)) continue;
            ignite(p, e, 60, b.power * 0.8f, b.jumps - 1);
            b.jumps--;
            return;
        }
    }

    /** Опік точить життя тихо: без спалаху, поштовху й без шкоди для наступного удару. Останню краплю рахує вже звичайна шкода. */
    private static void sear(ServerPlayerEntity p, LivingEntity e, float amount) {
        if (!e.isAlive() || e.isInvulnerable()) return;
        if (e.getHealth() - amount > 0.5f) {
            e.setHealth(e.getHealth() - amount);
            return;
        }
        e.timeUntilRegen = 0;
        e.damage(p.getDamageSources().indirectMagic(p, p), amount + 1);
    }

    /** Паща зривається зі зброї, хапає ціль і лікує господаря її життям. */
    private static void bite(ServerPlayerEntity p, ShadowData d, LivingEntity target, ShadowWeapon w, int rank) {
        ServerWorld world = p.getServerWorld();
        Vec3d from = hand(p);
        float size = MathHelper.clamp(0.75f + target.getHeight() * 0.35f, 1, 2.6f);
        ShadowLogic.fx(p, new Net.Fx(Net.FX_BITE, target.getId(), from.x, from.y, from.z, p.getYaw(), size, 19));
        ShadowLogic.sound(p, ModSounds.RIFT, 1.5f);
        ShadowTasks.run(i -> {
            if (i < 7) return true;
            if (!p.isAlive() || p.getWorld() != world || !target.isAlive()) return false;
            float amount = (float) w.damage * 0.8f + d.level * (0.12f + 0.03f * rank), before = target.getHealth();
            Skills.hit(p, target, amount);
            p.heal(Math.min(5, Math.max(0, before - target.getHealth()) * 0.25f));
            ShadowLogic.sound(target, ModSounds.ABSORB, 1.35f);
            ShadowLogic.sound(target, ModSounds.SPLAT, 0.7f);
            return false;
        });
    }
}
