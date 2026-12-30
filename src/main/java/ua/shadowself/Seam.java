package ua.shadowself;

import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.effect.StatusEffectCategory;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.mob.WitchEntity;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.Vec3d;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Зв'язані тіні: нитка зшиває тіні ворогів, і біль біжить нею від одного до другого. Рана, вогонь, отрута, поштовх - усе на двох.
 * Прорахунок простий: щотіка дивимось, у кого поменшало здоров'я, і те саме за мить болить решті.
 */
public final class Seam {
    static final class Knot {
        final LivingEntity who;
        float health;

        Knot(LivingEntity who) {
            this.who = who;
            health = who.getHealth();
        }
    }

    static final class Strand {
        final ServerWorld world;
        final List<Knot> all = new ArrayList<>();
        long until;
        boolean waits = true;

        Strand(ServerWorld world) {
            this.world = world;
        }

        Knot of(LivingEntity e) {
            for (Knot k : all) if (k.who == e) return k;
            return null;
        }
    }

    /** Скільки тіків біль біжить ниткою; доки нитка тримає голку, друга тінь ще не зшита. */
    static final int RUN = 3, NEEDLE = 160;
    private static final Map<UUID, Strand> ALL = new HashMap<>();
    /** Скільки болю перебігло ниткою загалом: для перевірки. */
    public static float passed;

    private Seam() {
    }

    static void clear() {
        ALL.clear();
    }

    static int most(ShadowData d) {
        return d.level >= 34 ? 4 : d.level >= 22 ? 3 : 2;
    }

    /** Частка болю, що дістається кожному іншому. */
    private static float share(int n) {
        return n <= 2 ? 1 : n == 3 ? 0.7f : 0.55f;
    }

    // ---- Шити ----

    /** true - стібок зроблено й за нього треба платити. */
    static boolean sew(ServerPlayerEntity p, ShadowData d) {
        LivingEntity e = ShadowLogic.lookTarget(p, p, 12 + d.level * 0.5);
        if (e == null) {
            ShadowLogic.say(p, "no_target");
            return false;
        }
        Strand s = ALL.get(p.getUuid());
        if (s != null && s.world != p.getWorld()) s = null;
        if (s != null && s.of(e) != null) {
            if (s.all.size() < 2) {
                ShadowLogic.say(p, "seam_same");
                return false;
            }
            return pull(p, d, s);
        }
        add(p, d, s, e);
        return true;
    }

    private static void add(ServerPlayerEntity p, ShadowData d, Strand s, LivingEntity e) {
        long now = p.getWorld().getTime();
        if (s == null || s.all.size() >= most(d)) { // повна нитка рветься, починається нова
            s = new Strand(p.getServerWorld());
            ALL.put(p.getUuid(), s);
        }
        s.all.add(new Knot(e));
        s.waits = s.all.size() < 2;
        s.until = now + (s.waits ? NEEDLE : 240 + d.level * 6);
        ShadowLogic.sound(e, s.waits ? ModSounds.HOOK : ModSounds.BIND, s.waits ? 1.5f : 1.2f);
        ShadowLogic.fx(e, Net.Fx.at(Net.FX_PUDDLE, e.getPos(), e.getWidth() * 0.6f + 0.4f, 0, 18));
        ShadowLogic.say(p, s.waits ? "seam_first" : s.all.size() < most(d) ? "seam_more" : "seam_done", e.getDisplayName());
        send(p, s);
        if (s.waits) return;
        Lore.open(p, Lore.Page.SEAM);
        Lore.say(p, Lore.Line.SEAM);
    }

    /** Додати до нитки ще одного, якщо є куди: на слово, без прицілювання. */
    static void join(ServerPlayerEntity p, ShadowData d, LivingEntity e) {
        Strand s = ALL.get(p.getUuid());
        if (s != null && s.world == p.getWorld() && s.all.size() < most(d) && s.of(e) == null && d.spend(8)) add(p, d, s, e);
    }

    /** Цвях теж тягне нитку за собою, якщо голка вже чекає. */
    static void nailed(ServerPlayerEntity p, LivingEntity e) {
        Strand s = ALL.get(p.getUuid());
        if (s != null && s.waits && s.world == p.getWorld() && s.of(e) == null) add(p, ShadowData.get(p), s, e);
    }

    /** Смикнути за нитку: усі зшиті летять одне одному назустріч. */
    private static boolean pull(ServerPlayerEntity p, ShadowData d, Strand s) {
        Vec3d mid = Vec3d.ZERO;
        for (Knot k : s.all) mid = mid.add(k.who.getPos().multiply(1.0 / s.all.size()));
        for (Knot k : s.all) {
            Vec3d way = mid.subtract(k.who.getPos());
            double far = way.horizontalLength(), heavy = k.who.getMaxHealth() >= 100 ? 0.3 : 1;
            if (far > 0.5) k.who.setVelocity(way.multiply(Math.min(1.7, 0.3 + far * 0.19) / far * heavy).add(0, 0.24 * heavy, 0));
            k.who.velocityModified = true;
        }
        List<Knot> all = List.copyOf(s.all);
        Vec3d at = mid;
        Skills.after(p, 7, () -> {
            for (Knot k : all) if (k.who.isAlive() && k.who.getPos().isInRange(at, 3.4)) {
                Skills.hit(p, k.who, 5 + d.level * 0.2f);
                Special.stun(p, k.who, 22);
            }
            ShadowLogic.fx(p, Net.Fx.at(Net.FX_BURST, at.add(0, 0.9, 0), 1.8f, 0, 10));
        });
        ShadowLogic.sound(all.get(0).who, ModSounds.HOOK, 0.8f);
        ShadowLogic.act(p, Act.HAUL);
        s.until = Math.max(s.until - 80, p.getWorld().getTime() + 20);
        send(p, s);
        return true;
    }

    private static void send(ServerPlayerEntity p, Strand s) {
        List<Integer> ids = new ArrayList<>();
        if (s != null) for (Knot k : s.all) ids.add(k.who.getId());
        Net.Thread m = new Net.Thread(p.getId(), ids, s == null ? 0 : (int) (s.until - p.getWorld().getTime()));
        ServerPlayNetworking.send(p, m);
        for (ServerPlayerEntity o : PlayerLookup.tracking(p)) if (o != p) ServerPlayNetworking.send(o, m);
    }

    // ---- Щотіка ----

    static void tick(MinecraftServer server) {
        if (ALL.isEmpty()) return;
        ALL.entrySet().removeIf(en -> {
            ServerPlayerEntity p = server.getPlayerManager().getPlayer(en.getKey());
            Strand s = en.getValue();
            if (p == null || !p.isAlive() || p.getWorld() != s.world) {
                if (p != null) send(p, null);
                return true;
            }
            return !holds(p, s);
        });
    }

    private static boolean holds(ServerPlayerEntity p, Strand s) {
        long now = s.world.getTime();
        // Спершу біль: хто щойно помер, теж устигає віддати свій останній
        Map<Knot, Float> pains = new LinkedHashMap<>();
        for (Knot k : s.all) {
            float has = Math.max(0, k.who.getHealth());
            if (has < k.health - 0.01f) pains.put(k, k.health - has);
            k.health = has;
        }
        if (s.all.size() > 1) for (Map.Entry<Knot, Float> e : pains.entrySet()) run(p, s, e.getKey(), e.getValue());
        int was = s.all.size();
        s.all.removeIf(k -> k.who.isRemoved() || !k.who.isAlive());
        boolean far = false;
        for (Knot a : s.all) far |= a.who.squaredDistanceTo(s.all.get(0).who) > 26 * 26;
        if (s.all.isEmpty() || !s.waits && s.all.size() < 2 || far || now >= s.until) {
            if (s.waits && now >= s.until) ShadowLogic.say(p, "seam_lost");
            else if (far) ShadowLogic.say(p, "seam_torn");
            for (Knot k : s.all) ShadowLogic.puff(k.who, 5);
            send(p, null);
            return false;
        }
        if (was != s.all.size()) send(p, s);
        if (s.all.size() > 1 && now % 5 == 0) spread(p, s);
        return true;
    }

    private static void run(ServerPlayerEntity p, Strand s, Knot from, float pain) {
        Vec3d push = from.who.getVelocity().multiply(0.85);
        float part = pain * share(s.all.size());
        for (Knot k : List.copyOf(s.all)) {
            if (k == from || !k.who.isAlive()) continue;
            ShadowLogic.fx(p, Net.Fx.on(Net.FX_PULSE, from.who, k.who.getId(), Math.min(1.6f, 0.6f + pain * 0.06f), RUN));
            Skills.after(p, RUN, () -> {
                if (!k.who.isAlive() || k.who.isRemoved()) return;
                float amount = k.who.getMaxHealth() >= 100 ? Math.min(12, part * 0.5f) : part, before = k.who.getHealth();
                DamageSource how = k.who instanceof WitchEntity ? p.getDamageSources().playerAttack(p) : p.getDamageSources().indirectMagic(p, p); // відьму чари майже не беруть
                k.who.timeUntilRegen = 0;
                k.who.damage(how, amount);
                float lost = Math.max(0, before - Math.max(0, k.who.getHealth()));
                k.health -= lost; // цей біль уже чужий, назад він не біжить
                passed += lost;
                if (push.horizontalLengthSquared() > 0.02 && k.who.getMaxHealth() < 100) {
                    k.who.setVelocity(push.x, Math.max(k.who.getVelocity().y, Math.min(0.42, push.y)), push.z);
                    k.who.velocityModified = true;
                }
                if (lost > 0) Path.done(p, Path.SEAM);
            });
        }
    }

    /** Вогонь і отрута теж на всіх. */
    private static void spread(ServerPlayerEntity p, Strand s) {
        int fire = 0;
        for (Knot k : s.all) fire = Math.max(fire, k.who.getFireTicks());
        for (Knot k : s.all) if (fire > 20 && k.who.getFireTicks() < 10 && !k.who.isFireImmune() && !k.who.isTouchingWaterOrRain()) k.who.setFireTicks(Math.min(fire, 100));
        for (Knot a : s.all) for (StatusEffectInstance e : List.copyOf(a.who.getStatusEffects())) {
            if (e.getEffectType().value().getCategory() != StatusEffectCategory.HARMFUL || e.getDuration() < 30) continue;
            for (Knot b : s.all) if (b != a && !b.who.hasStatusEffect(e.getEffectType()))
                b.who.addStatusEffect(new StatusEffectInstance(e.getEffectType(), Math.min(e.getDuration(), b.who.getMaxHealth() >= 100 ? 40 : 200), e.getAmplifier(), e.isAmbient(), e.shouldShowParticles(), e.shouldShowIcon()), p);
        }
    }

    /** Для перевірки: скільки тіней на нитці. */
    public static int knots(ServerPlayerEntity p) {
        Strand s = ALL.get(p.getUuid());
        return s == null ? 0 : s.all.size();
    }
}
