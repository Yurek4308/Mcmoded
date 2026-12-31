package ua.shadowself;

import com.mojang.serialization.Codec;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Спільний удар: двоє поруч натиснули навички майже водночас, і ті зливаються в одну. Що саме вийде,
 * вирішують стихії обох навичок; хто встигає в самісіньку мить, той б'є ще дужче.
 */
public final class Duet {
    /** Чим навичка є насправді. */
    public enum Element {
        NONE, CHAIN, FIRE, BLADE, QUAKE, WIND, DREAD;

        public static Element of(Skill s) {
            return switch (s) {
                case BIND, SEW, LASSO, MILL, ANCHOR, GALLOWS, GRAB, SOUL_PULL, WEB -> CHAIN;
                case BREATH, METEOR, BURST, SHADOW_BOOM, THUNDER, DRAGON, SKULLS -> FIRE;
                case DASH, BLADE_WAVE, WHIRL, SKY_CLEAVE, BACKSTAB, KNIVES, ROT, DANCE, REAP, HARVEST, REAPER, LUNGE, THROW, TRIPLE, SPIKES, CLAW -> BLADE;
                case SLAM, BARRAGE, UPPERCUT, SPEAR_FOREST, STOMP, TRAMPLE, RAM, HEARTBEAT, DIVE, POUNCE, HARDEN -> QUAKE;
                case AIR_DASH, FEATHERS, GUST, VORTEX, RAPID, FAN, RAIN, STARS, VOLLEY, HURL, STEP, SHADE_LEAP -> WIND;
                case FEAR, GLOOM, DECOY, CURSE, ABYSS, ABSORB, POWER, GROW, BROOD, SWAP, GUARD, MIRROR, WILL, MIRE -> DREAD;
                default -> NONE;
            };
        }
    }

    /** Що виходить із двох. */
    public enum Kind {
        CAROUSEL, FLAMES, CROSS, HAMMER, STORM, STRING, GIANT, SUN;

        public static Kind of(Element a, Element b) {
            if (a == Element.NONE || b == Element.NONE) return null;
            if (a.ordinal() > b.ordinal()) return of(b, a);
            return switch (a) {
                case CHAIN -> b == Element.BLADE || b == Element.QUAKE || b == Element.WIND ? CAROUSEL : STRING;
                case FIRE -> b == Element.FIRE ? SUN : b == Element.BLADE ? FLAMES : b == Element.QUAKE ? HAMMER : b == Element.WIND ? STORM : GIANT;
                case BLADE -> b == Element.BLADE ? CROSS : b == Element.QUAKE ? HAMMER : b == Element.WIND ? STORM : GIANT;
                case QUAKE -> b == Element.QUAKE ? HAMMER : b == Element.WIND ? STORM : GIANT;
                case WIND -> b == Element.WIND ? STORM : GIANT;
                default -> GIANT;
            };
        }

        public static Kind of(Skill a, Skill b) {
            return of(Element.of(a), Element.of(b));
        }

        public String id() {
            return name().toLowerCase(java.util.Locale.ROOT);
        }
    }

    /** Скільки тіків чекає перша навичка; наскільки близько в часі має бути друга, щоб вийшло ідеально; відпочинок; відстань. */
    public static final int WINDOW = 26, PERFECT = 7, REST = 200;
    public static final double REACH = 16;

    private record Last(Skill skill, long at, ServerWorld world) {
    }

    /** Двоє, що б'ють разом. */
    private record Two(ServerPlayerEntity a, ServerPlayerEntity b, Skill sa, Skill sb, float k, float power, boolean fire) {
        ServerWorld w() {
            return a.getServerWorld();
        }

        Vec3d mid() {
            return a.getPos().add(b.getPos()).multiply(0.5);
        }

        /** Обоє живі, тут і не надто далеко. */
        boolean whole(ServerWorld w, double most) {
            return a.isAlive() && b.isAlive() && !a.isDisconnected() && !b.isDisconnected() && a.getWorld() == w && b.getWorld() == w && a.squaredDistanceTo(b) < most * most;
        }

        /** Куди дивляться обоє разом. Дивляться один на одного - тоді туди, де найближчий ворог. */
        Vec3d way() {
            Vec3d v = Vec3d.fromPolar(0, a.getYaw()).add(Vec3d.fromPolar(0, b.getYaw()));
            if (v.lengthSquared() > 0.4) return v.normalize();
            Vec3d mid = mid();
            LivingEntity near = null;
            for (LivingEntity e : foes(this, mid, 14)) if (near == null || e.squaredDistanceTo(mid) < near.squaredDistanceTo(mid)) near = e;
            Vec3d to = near == null ? Vec3d.ZERO : near.getPos().subtract(mid).multiply(1, 0, 1);
            return to.lengthSquared() < 0.3 ? Vec3d.fromPolar(0, b.getYaw() + 90) : to.normalize();
        }
    }

    private static final Map<UUID, Last> LAST = new HashMap<>();
    private static final Map<UUID, Long> RESTS = new HashMap<>(), FLAMES = new HashMap<>();
    /** Хто з ким нещодавно бився: ті разом не б'ють. */
    private static final Map<Long, Long> QUARRELS = new HashMap<>();
    private static AttachmentType<Integer> done;
    private static boolean splashing;
    /** Для перевірки: що вийшло востаннє й чи ідеально. */
    public static Kind lastKind;
    public static boolean lastPerfect;

    private Duet() {
    }

    static void init() {
        done = AttachmentRegistry.create(ShadowSelf.id("duets"), b -> b.persistent(Codec.INT).copyOnDeath());
        ServerLivingEntityEvents.AFTER_DAMAGE.register((e, source, base, taken, blocked) -> {
            if (!(source.getAttacker() instanceof ServerPlayerEntity by) || by == e) return;
            if (e instanceof ServerPlayerEntity to) QUARRELS.put(pair(by, to), by.getWorld().getTime());
            else if (!splashing && source.getSource() == by) burn(by, e);
        });
    }

    static void clear() {
        LAST.clear();
        RESTS.clear();
        FLAMES.clear();
        QUARRELS.clear();
        splashing = false;
    }

    private static long pair(Entity a, Entity b) {
        return (long) Math.min(a.getId(), b.getId()) << 32 | Math.max(a.getId(), b.getId());
    }

    /** Чи можуть бити разом: свої завжди, а решта - якщо хвилину не билися між собою. */
    static boolean friends(ServerPlayerEntity a, ServerPlayerEntity b) {
        if (Commune.same(a, b)) return true;
        Long q = QUARRELS.get(pair(a, b));
        return q == null || a.getWorld().getTime() - q > 20 * 60 || a.getWorld().getTime() < q;
    }

    private static boolean rested(ServerPlayerEntity p, long now) {
        Long until = RESTS.get(p.getUuid());
        return until == null || now >= until || until - now > 20 * 60;
    }

    public static int known(ServerPlayerEntity p) {
        return p.getAttachedOrElse(done, 0);
    }

    // ---- Двоє натиснули ----

    /** Навичка вдалася: може, хтось поруч уже чекає, а як ні - покликати. */
    static void cast(ServerPlayerEntity p, Skill s, long now) {
        if (Element.of(s) == Element.NONE || p.getServer().getCurrentPlayerCount() < 2) return;
        ServerWorld w = p.getServerWorld();
        if (!rested(p, now)) return;
        ServerPlayerEntity with = null;
        for (ServerPlayerEntity o : w.getPlayers()) {
            if (o == p || !o.isAlive() || o.isSpectator() || o.squaredDistanceTo(p) > REACH * REACH || !friends(p, o)) continue;
            Last l = LAST.get(o.getUuid());
            if (l == null || l.world != w || now - l.at > WINDOW || now < l.at || !rested(o, now)) continue;
            if (with == null || o.squaredDistanceTo(p) < with.squaredDistanceTo(p)) with = o;
        }
        if (with != null) {
            Last l = LAST.remove(with.getUuid());
            LAST.remove(p.getUuid());
            merge(with, p, l.skill, s, now - l.at <= PERFECT, now);
            return;
        }
        LAST.put(p.getUuid(), new Last(s, now, w));
        for (ServerPlayerEntity o : w.getPlayers()) if (o != p && !o.isSpectator() && o.squaredDistanceTo(p) <= REACH * REACH && friends(p, o) && rested(o, now)) ServerPlayNetworking.send(o, new Net.Duo(Net.Duo.OFFER, p.getId(), s.ordinal(), 0, WINDOW));
    }

    private static void merge(ServerPlayerEntity a, ServerPlayerEntity b, Skill sa, Skill sb, boolean perfect, long now) {
        Kind kind = Kind.of(sa, sb);
        lastKind = kind;
        lastPerfect = perfect;
        float power = (perfect ? 1.25f : 1) * Commune.power(a, b);
        int rest = Commune.rest(a, b, REST);
        for (ServerPlayerEntity p : new ServerPlayerEntity[]{a, b}) {
            RESTS.put(p.getUuid(), now + rest);
            Path.done(p, Path.DUET);
            Lore.open(p, Lore.Page.DUET);
            int was = known(p);
            if ((was >> kind.ordinal() & 1) == 0) {
                p.setAttached(done, was | 1 << kind.ordinal());
                ShadowLogic.task(p, "duet", 0.08f);
                if (Integer.bitCount(was | 1 << kind.ordinal()) >= Kind.values().length) Path.done(p, Path.DUET_ALL);
            }
        }
        Net.Duo shown = new Net.Duo(Net.Duo.DONE, a.getId(), kind.ordinal(), b.getId(), perfect ? 1 : 0);
        Set<ServerPlayerEntity> all = new LinkedHashSet<>(PlayerLookup.tracking(a));
        all.add(a);
        all.add(b);
        for (ServerPlayerEntity o : all) ServerPlayNetworking.send(o, shown);
        ShadowLogic.sound(b, ModSounds.COMBO, perfect ? 0.7f : 0.85f);
        ShadowLogic.sound(a, SoundEvents.BLOCK_BEACON_POWER_SELECT, 1.5f);
        boolean fire = Element.of(sa) == Element.FIRE || Element.of(sb) == Element.FIRE;
        Two t = new Two(a, b, sa, sb, (ShadowData.get(a).level + ShadowData.get(b).level) / 2f, power, fire);
        switch (kind) {
            case CAROUSEL -> carousel(t);
            case FLAMES -> flames(t);
            case CROSS -> cross(t);
            case HAMMER -> hammer(t);
            case STORM -> storm(t);
            case STRING -> string(t);
            case GIANT -> giant(t);
            case SUN -> sun(t);
        }
        Commune.warm(a, b, "duet", 1);
    }

    // ---- Спільне ----

    /** Вороги обох. */
    private static List<LivingEntity> foes(Two t, Vec3d at, double r) {
        Set<LivingEntity> all = new LinkedHashSet<>(ShadowLogic.enemies(t.a, at, r));
        all.addAll(ShadowLogic.enemies(t.b, at, r));
        return new ArrayList<>(all);
    }

    /** Удар рахується то одному, то другому: здобич і досвід навпіл. */
    private static void hit(Two t, LivingEntity e, float amount) {
        ServerPlayerEntity p = (e.getId() + e.age / 3 & 1) == 0 ? t.a : t.b;
        splashing = true;
        try {
            Skills.wound(p, e, amount * t.power);
        } finally {
            splashing = false;
        }
        if (t.fire && e.isAlive()) Wrath.ignite(p, e, 60, 0.6f + t.k * 0.02f, 0);
    }

    private static void toss(LivingEntity e, double x, double y, double z) {
        if (e.getMaxHealth() >= 100) return;
        e.setVelocity(x, y, z);
        e.velocityModified = true;
    }

    // ---- Вісім ударів ----

    /** Ланцюг одного розкручує другого, і той косить усе довкола, а тоді летить, куди показав перший. */
    private static void carousel(Two t) {
        boolean first = Element.of(t.sa) == Element.CHAIN;
        ServerPlayerEntity holds = first ? t.a : t.b, flies = first ? t.b : t.a;
        ServerWorld w = t.w();
        flies.stopRiding();
        ShadowData d = ShadowData.get(flies);
        d.slamRadius = 0;
        Swing s = Swing.of(w, holds, flies);
        if (!flies.startRiding(s, true)) {
            s.discard();
            hammer(t);
            return;
        }
        ShadowLogic.fx(holds, new Net.Fx(Net.FX_SWING, holds.getId(), holds.getX(), holds.getY(), holds.getZ(), flies.getId(), 0, Swing.LASTS + 6));
        ShadowLogic.sound(holds, SoundEvents.BLOCK_CHAIN_PLACE, 0.6f);
        Map<LivingEntity, Integer> struck = new HashMap<>();
        ShadowTasks.run(i -> {
            boolean on = !s.isRemoved() && flies.getVehicle() == s && t.whole(w, 24);
            if (!on) {
                s.discard();
                return false;
            }
            flies.fallDistance = 0;
            holds.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOWNESS, 5, 3, false, false, false));
            if (i % 7 == 0) ShadowLogic.sound(flies, ModSounds.SWING, 0.6f + i * 0.012f);
            if (i > 4) for (LivingEntity e : foes(t, holds.getPos(), 6.6)) {
                if (e.squaredDistanceTo(flies) > 3.1 * 3.1 && e.squaredDistanceTo(holds) > 2.2 * 2.2 || i - struck.getOrDefault(e, -99) < 9) continue;
                struck.put(e, i);
                hit(t, e, 7 + t.k * 0.24f);
                Vec3d out = e.getPos().subtract(holds.getPos()).multiply(1, 0, 1).normalize();
                toss(e, out.x * 0.75, 0.42, out.z * 0.75);
                ShadowLogic.fx(e, Net.Fx.on(Net.FX_SLASH, e, i * 1.3f, 0, 7));
            }
            if (i < Swing.LASTS) return true;
            LivingEntity aim = ShadowLogic.lookTarget(holds, holds, 26);
            Vec3d to = aim != null ? aim.getPos() : Skills.lookPoint(holds, 14);
            s.discard();
            flies.stopRiding();
            if (!Skills.fits(flies, flies.getPos())) Skills.move(flies, holds.getPos());
            Vec3d way = to.subtract(flies.getPos());
            double far = MathHelper.clamp(way.horizontalLength(), 2, 20);
            Vec3d flat = way.multiply(1, 0, 1).normalize();
            flies.setVelocity(flat.x * (0.35 + far * 0.082), 0.62 + MathHelper.clamp(way.y * 0.06, -0.1, 0.5), flat.z * (0.35 + far * 0.082));
            flies.velocityModified = true;
            d.armSlam(5.5, (13 + t.k * 0.45f) * t.power);
            ShadowLogic.fx(flies, Net.Fx.on(Net.FX_TRAIL, flies, 1.1f, 0, 18));
            ShadowLogic.sound(flies, ModSounds.BURST, 0.7f);
            return false;
        });
    }

    /** Вісім секунд чорного вогню на клинках обох: кожен удар бризкає полум'ям на сусідів. */
    private static void flames(Two t) {
        long until = t.w().getTime() + 170;
        for (ServerPlayerEntity p : new ServerPlayerEntity[]{t.a, t.b}) {
            FLAMES.put(p.getUuid(), until);
            ShadowLogic.fx(p, Net.Fx.on(Net.FX_FLAMES, p, 1, 0, 170));
            ShadowLogic.fx(p, Net.Fx.at(Net.FX_BURST, p.getPos().add(0, 1, 0), 2.6f, 2, 13));
            for (LivingEntity e : ShadowLogic.enemies(p, p.getPos(), 3.4)) hit(t, e, 4 + t.k * 0.14f);
        }
        ShadowLogic.sound(t.b, SoundEvents.ITEM_FIRECHARGE_USE, 0.6f);
    }

    public static boolean flaming(ServerPlayerEntity p) {
        Long until = FLAMES.get(p.getUuid());
        long left = until == null ? 0 : until - p.getWorld().getTime();
        return left > 0 && left < 1000;
    }

    private static void burn(ServerPlayerEntity p, LivingEntity e) {
        if (!flaming(p)) return;
        float k = ShadowData.get(p).level;
        splashing = true;
        try {
            Wrath.ignite(p, e, 90, 1 + k * 0.03f, 1);
            for (LivingEntity o : ShadowLogic.enemies(p, e.getPos(), 2.8)) if (o != e) Skills.wound(p, o, 3 + k * 0.12f);
        } finally {
            splashing = false;
        }
        Vec3d at = e.getPos().add(0, e.getHeight() * 0.5, 0);
        ShadowLogic.fx(p, Net.Fx.at(Net.FX_BURST, at, 1.8f, 2, 10));
        p.getServerWorld().spawnParticles(ModParticles.EMBER, at.x, at.y, at.z, 14, 0.5, 0.4, 0.5, 0.05);
        p.getServerWorld().playSound(null, at.x, at.y, at.z, SoundEvents.ENTITY_BLAZE_SHOOT, net.minecraft.sound.SoundCategory.PLAYERS, 0.35f, 1.3f);
    }

    /** Мчать назустріч і міняються місцями, а між ними лишається хрест. */
    private static void cross(Two t) {
        ServerWorld w = t.w();
        Vec3d pa = t.a.getPos(), pb = t.b.getPos(), mid = t.mid(), way = pb.subtract(pa);
        double far = Math.max(0.1, way.horizontalLength());
        Vec3d dir = way.multiply(1, 0, 1).normalize();
        // Стоять упритул: ріжуть уперед, куди дивляться
        boolean close = far < 3;
        Vec3d da = close ? turn(t.way(), 24) : dir, db = close ? turn(t.way(), -24) : dir.multiply(-1);
        double run = close ? 8 : far;
        for (ServerPlayerEntity p : new ServerPlayerEntity[]{t.a, t.b}) {
            p.stopRiding();
            ShadowLogic.act(p, Act.DASH);
            ShadowLogic.fx(p, Net.Fx.on(Net.FX_TRAIL, p, 1.1f, 0, 10));
            ShadowLogic.sound(p, ModSounds.SWING, 0.7f);
        }
        Vec3d heart = close ? mid.add(t.way().multiply(4)) : mid;
        ShadowTasks.run(i -> {
            if (!t.whole(w, 40)) return false;
            if (i < 6) {
                double step = run / 6 * 1.12;
                dash(t.a, da, step);
                dash(t.b, db, step);
                return true;
            }
            if (i == 6) {
                stop(t.a);
                stop(t.b);
                ShadowLogic.fx(t.a, new Net.Fx(Net.FX_CROSS, 0, heart.x, heart.y + 1.1, heart.z, (float) Math.toDegrees(Math.atan2(-da.x, da.z)), (float) Math.max(4.5, run * 0.62), 26));
                return true;
            }
            if (i == 9) {
                Set<LivingEntity> cut = new LinkedHashSet<>(foes(t, heart, 4.6));
                for (LivingEntity e : foes(t, heart, run * 0.6 + 3)) if (off(e.getPos(), pa, pa.add(da.multiply(run))) < 2 || off(e.getPos(), pb, pb.add(db.multiply(run))) < 2) cut.add(e);
                for (LivingEntity e : cut) {
                    hit(t, e, 12 + t.k * 0.44f);
                    toss(e, 0, 0.38, 0);
                    ShadowLogic.fx(e, Net.Fx.on(Net.FX_SLASH, e, 0.8f, 0, 8));
                    ShadowLogic.fx(e, Net.Fx.on(Net.FX_SLASH, e, -0.8f, 0, 8));
                }
                ShadowLogic.sound(t.b, ModSounds.CUT, 0.6f);
                ShadowLogic.sound(t.a, ModSounds.CUT, 0.75f);
            }
            return i < 9;
        });
    }

    private static Vec3d turn(Vec3d v, double degrees) {
        double a = Math.toRadians(degrees), c = Math.cos(a), s = Math.sin(a);
        return new Vec3d(v.x * c - v.z * s, 0, v.x * s + v.z * c);
    }

    private static void dash(ServerPlayerEntity p, Vec3d dir, double step) {
        p.setVelocity(dir.x * step, p.isOnGround() ? 0.08 : p.getVelocity().y * 0.5, dir.z * step);
        p.velocityModified = true;
        p.fallDistance = 0;
    }

    private static void stop(ServerPlayerEntity p) {
        p.setVelocity(p.getVelocity().multiply(0.1, 0.5, 0.1));
        p.velocityModified = true;
    }

    /** Відстань від точки до відрізка, без висоти. */
    private static double off(Vec3d p, Vec3d a, Vec3d b) {
        double dx = b.x - a.x, dz = b.z - a.z, l = dx * dx + dz * dz, k = l < 1e-6 ? 0 : MathHelper.clamp(((p.x - a.x) * dx + (p.z - a.z) * dz) / l, 0, 1);
        return Math.hypot(p.x - a.x - dx * k, p.z - a.z - dz * k);
    }

    /** Дві хвилі біжать назустріч, і там, де зустрілись, земля стає дибки. */
    private static void hammer(Two t) {
        ServerWorld w = t.w();
        double far = Math.max(3, t.a.distanceTo(t.b));
        for (ServerPlayerEntity p : new ServerPlayerEntity[]{t.a, t.b}) {
            ShadowLogic.fx(p, Net.Fx.at(Net.FX_RING, p.getPos(), (float) Math.min(9, far * 0.7 + 1.5), t.fire ? 2 : 0, 14));
            ShadowLogic.sound(p, ModSounds.SLAM, 0.8f);
        }
        Vec3d mid = Skills.ground(w, far < 3.5 ? t.mid().add(t.way().multiply(3.5)) : t.mid());
        ShadowTasks.run(i -> {
            if (!t.whole(w, 60)) return false;
            if (i < 9) return true;
            if (i == 9) {
                ShadowLogic.fx(t.a, Net.Fx.at(Net.FX_ANVIL, mid, 1, t.fire ? 1 : 0, 40));
                ShadowLogic.fx(t.a, Net.Fx.at(Net.FX_SPIKES, mid, 6, t.fire ? 2 : 0, 26));
                ShadowLogic.fx(t.a, Net.Fx.at(Net.FX_RING, mid, 8, t.fire ? 2 : 0, 16));
                w.playSound(null, mid.x, mid.y, mid.z, SoundEvents.ENTITY_GENERIC_EXPLODE.value(), net.minecraft.sound.SoundCategory.PLAYERS, 1.2f, 0.6f);
                w.playSound(null, mid.x, mid.y, mid.z, SoundEvents.BLOCK_ANVIL_LAND, net.minecraft.sound.SoundCategory.PLAYERS, 0.7f, 0.5f);
                for (LivingEntity e : foes(t, mid, 6.2)) {
                    float near = (float) MathHelper.clamp(1.25 - e.getPos().distanceTo(mid) / 10, 0.6, 1.25);
                    hit(t, e, (16 + t.k * 0.56f) * near);
                    toss(e, 0, 0.95 * near, 0);
                }
                // Хто опинився просто між вами, тому дістається від обох
                for (LivingEntity e : foes(t, mid, far)) if (e.getPos().distanceTo(mid) > 6.2 && off(e.getPos(), t.a.getPos(), t.b.getPos()) < 1.8) hit(t, e, 8 + t.k * 0.3f);
            }
            return false;
        });
    }

    /** Смерч, що рушає туди, куди дивитеся обоє, і носить у собі клинки. */
    private static void storm(Two t) {
        ServerWorld w = t.w();
        Vec3d from = Skills.ground(w, t.mid().add(t.way().multiply(2.5))), way = t.way();
        ShadowLogic.fx(t.a, new Net.Fx(Net.FX_STORM, 0, from.x, from.y, from.z, (float) Math.toDegrees(Math.atan2(-way.x, way.z)), t.fire ? 1 : 0, STORM));
        ShadowLogic.sound(t.b, SoundEvents.ENTITY_BREEZE_INHALE, 0.5f);
        ShadowTasks.run(i -> {
            if (t.a.isDisconnected() || t.b.isDisconnected() || t.a.getWorld() != w || t.b.getWorld() != w) return false;
            Vec3d at = Skills.ground(w, from.add(way.multiply(i * STORM_PACE)));
            if (i % 16 == 0) w.playSound(null, at.x, at.y, at.z, SoundEvents.ITEM_ELYTRA_FLYING, net.minecraft.sound.SoundCategory.PLAYERS, 0.5f, 1.5f);
            for (LivingEntity e : foes(t, at.add(0, 1.5, 0), 6)) {
                Vec3d in = at.subtract(e.getPos()), side = new Vec3d(-in.z, 0, in.x).normalize();
                if (e.getMaxHealth() < 100) {
                    e.setVelocity(in.x * 0.13 + side.x * 0.3, e.getY() - at.y > 3 ? -0.05 : 0.16, in.z * 0.13 + side.z * 0.3);
                    e.velocityModified = true;
                    e.fallDistance = 0;
                }
                if ((i + e.getId()) % 9 == 0) hit(t, e, 3.4f + t.k * 0.13f);
            }
            if (i < STORM) return true;
            for (LivingEntity e : foes(t, at.add(0, 1.5, 0), 6)) {
                Vec3d out = e.getPos().subtract(at).multiply(1, 0, 1).normalize();
                hit(t, e, 7 + t.k * 0.26f);
                toss(e, out.x * 0.9, 0.55, out.z * 0.9);
            }
            ShadowLogic.fx(t.a, Net.Fx.at(Net.FX_BURST, at.add(0, 1.6, 0), 5, t.fire ? 2 : 0, 15));
            w.playSound(null, at.x, at.y, at.z, ModSounds.BURST, net.minecraft.sound.SoundCategory.PLAYERS, 1, 0.7f);
            return false;
        });
    }

    public static final int STORM = 92;
    public static final double STORM_PACE = 0.13;

    /** Струна між вами: ходіть як завгодно, а вона ріже все, що перетне. */
    private static void string(Two t) {
        ServerWorld w = t.w();
        int lasts = 150;
        ShadowLogic.fx(t.a, new Net.Fx(Net.FX_STRING, t.a.getId(), t.a.getX(), t.a.getY(), t.a.getZ(), t.b.getId(), t.fire ? 1 : 0, lasts));
        ShadowLogic.sound(t.a, SoundEvents.ITEM_CROSSBOW_LOADING_END.value(), 0.6f);
        Map<LivingEntity, Integer> struck = new HashMap<>();
        ShadowTasks.run(i -> {
            if (!t.whole(w, 24)) {
                ShadowLogic.fx(t.a, new Net.Fx(Net.FX_STRING, t.a.getId(), 0, 0, 0, t.b.getId(), 0, 0));
                return false;
            }
            Vec3d pa = t.a.getPos().add(0, 0.9, 0), pb = t.b.getPos().add(0, 0.9, 0);
            double far = pa.distanceTo(pb);
            if (far > 1.5) for (LivingEntity e : foes(t, pa.add(pb).multiply(0.5), far / 2 + 1.5)) {
                if (i - struck.getOrDefault(e, -99) < 8 || off(e.getPos(), pa, pb) > 0.55 + e.getWidth() / 2 || i < 6) continue;
                double y = MathHelper.lerp(MathHelper.clamp(e.getPos().subtract(pa).dotProduct(pb.subtract(pa)) / (far * far), 0, 1), pa.y, pb.y);
                if (y < e.getY() - 0.4 || y > e.getY() + e.getHeight() + 0.4) continue;
                struck.put(e, i);
                hit(t, e, 6 + t.k * 0.22f);
                ShadowLogic.fx(e, Net.Fx.on(Net.FX_SLASH, e, 0.1f, 0, 7));
                w.playSound(null, e.getX(), e.getY(), e.getZ(), ModSounds.CUT, net.minecraft.sound.SoundCategory.PLAYERS, 0.5f, 1.4f);
            }
            return i < lasts;
        });
    }

    /** Дві тіні сходяться в одну двоголову, і та тричі гупає кулаками. */
    private static void giant(Two t) {
        ServerWorld w = t.w();
        Vec3d mid = Skills.ground(w, t.mid());
        LivingEntity near = null;
        for (LivingEntity e : foes(t, mid, 14)) if (near == null || e.squaredDistanceTo(mid) < near.squaredDistanceTo(mid)) near = e;
        Vec3d way = near != null && near.getPos().subtract(mid).horizontalLength() > 0.5 ? near.getPos().subtract(mid).multiply(1, 0, 1).normalize() : t.way();
        ShadowLogic.fx(t.a, new Net.Fx(Net.FX_GIANT, t.a.getId(), mid.x, mid.y, mid.z, (float) Math.toDegrees(Math.atan2(-way.x, way.z)), t.b.getId(), GIANT));
        for (ServerPlayerEntity p : new ServerPlayerEntity[]{t.a, t.b}) ShadowLogic.puddle(p, 1.4f, 30);
        w.playSound(null, mid.x, mid.y, mid.z, SoundEvents.ENTITY_WARDEN_ROAR, net.minecraft.sound.SoundCategory.PLAYERS, 0.9f, 0.7f);
        ShadowTasks.run(i -> {
            if (t.a.isDisconnected() || t.b.isDisconnected() || t.a.getWorld() != w || t.b.getWorld() != w) return false;
            int which = i == BLOWS[0] ? 0 : i == BLOWS[1] ? 1 : i == BLOWS[2] ? 2 : -1;
            if (which >= 0) {
                Vec3d side = new Vec3d(-way.z, 0, way.x), at = Skills.ground(w, mid.add(way.multiply(which == 2 ? 3.6 : 3.2)).add(side.multiply(which == 0 ? 1.4 : which == 1 ? -1.4 : 0)));
                double r = which == 2 ? 6 : 4;
                for (LivingEntity e : foes(t, at, r)) {
                    hit(t, e, which == 2 ? 13 + t.k * 0.46f : 8 + t.k * 0.28f);
                    Special.stun(t.a, e, which == 2 ? 30 : 14);
                    toss(e, 0, which == 2 ? 0.6 : 0.3, 0);
                }
                ShadowLogic.fx(t.a, Net.Fx.at(Net.FX_RING, at, (float) r, 0, 14));
                ShadowLogic.fx(t.a, Net.Fx.essence(at, Net.Fx.OWN, Net.Fx.CRATER, (float) r * 0.8f, 24));
                w.playSound(null, at.x, at.y, at.z, ModSounds.SLAM, net.minecraft.sound.SoundCategory.PLAYERS, 1.2f, which == 2 ? 0.5f : 0.65f);
            }
            return i < GIANT;
        });
    }

    /** Коли двоголовий б'є: права, ліва, обидві. */
    public static final int[] BLOWS = {26, 40, 60};
    public static final int GIANT = 78;

    /** Чорне сонце сходить між вами, тягне все до себе й вибухає. */
    private static void sun(Two t) {
        ServerWorld w = t.w();
        Vec3d at = Skills.ground(w, t.mid().add(t.way().multiply(t.a.distanceTo(t.b) < 5 ? 5 : 0))).add(0, 3.4, 0);
        ShadowLogic.fx(t.a, Net.Fx.at(Net.FX_SUN, at, 1.7f, 0, SUN));
        w.playSound(null, at.x, at.y, at.z, SoundEvents.BLOCK_BEACON_ACTIVATE, net.minecraft.sound.SoundCategory.PLAYERS, 1.4f, 0.5f);
        ShadowTasks.run(i -> {
            if (t.a.isDisconnected() || t.b.isDisconnected() || t.a.getWorld() != w || t.b.getWorld() != w) return false;
            if (i < SUN - 8) {
                if (i > 8) for (LivingEntity e : foes(t, at.add(0, -2, 0), 10)) {
                    Vec3d in = at.add(0, -1.6, 0).subtract(e.getPos());
                    if (e.getMaxHealth() < 100) {
                        Vec3d v = in.normalize().multiply(0.2);
                        e.setVelocity(e.getVelocity().multiply(0.6).add(v.x, v.y * 0.8 + 0.04, v.z));
                        e.velocityModified = true;
                    }
                    if ((i + e.getId()) % 12 == 0) hit(t, e, 2 + t.k * 0.08f);
                }
                return true;
            }
            for (LivingEntity e : foes(t, at.add(0, -1.5, 0), 9)) {
                hit(t, e, 20 + t.k * 0.7f);
                Vec3d out = e.getPos().subtract(at).multiply(1, 0, 1).normalize();
                toss(e, out.x * 0.8, 0.6, out.z * 0.8);
            }
            ShadowLogic.fx(t.a, Net.Fx.at(Net.FX_BURST, at, 9, 2, 18));
            ShadowLogic.fx(t.a, Net.Fx.at(Net.FX_RING, at.add(0, -3.3, 0), 9, 2, 18));
            w.spawnParticles(ModParticles.EMBER, at.x, at.y, at.z, 70, 1.5, 1.2, 1.5, 0.25);
            w.playSound(null, at.x, at.y, at.z, SoundEvents.ENTITY_GENERIC_EXPLODE.value(), net.minecraft.sound.SoundCategory.PLAYERS, 1.6f, 0.7f);
            return false;
        });
    }

    public static final int SUN = 62;

    /** Для перевірки: ніби навичка щойно вдалася. */
    public static void press(ServerPlayerEntity p, Skill s) {
        cast(p, s, p.getWorld().getTime());
    }

    /** Для перевірки: ніби обоє відпочили й нічого не тиснули. */
    public static void fresh() {
        RESTS.clear();
        LAST.clear();
        QUARRELS.clear();
        FLAMES.clear();
        lastKind = null;
    }
}
