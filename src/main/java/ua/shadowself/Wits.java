package ua.shadowself;

import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.entity.LivingEntity;
import net.minecraft.item.PotionItem;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Кмітливість ворогів. Вони б'ють зв'язками, запам'ятовують, куди ти звик тікати, і знають, скільки вас.
 * Усе це видно: довкола того, хто почав зв'язку, кружляє стільки крапель, скільки ударів іще попереду,
 * а після останнього він хапає повітря, і тоді болить йому дужче.
 */
public final class Wits {
    /** Скільки тіків хапає повітря після повної зв'язки. */
    static final int BREATH = 46;
    private static final int HUE = 0xE6C98A;

    /** Що гравець робить, коли на нього замахуються: у який бік відскакує (1 - ліворуч), чи задкує, чи ховається за щит. */
    private static final class Habit {
        float side, back, shield;
        int seen;
        long told = -9999;
        final Map<String, Long> said = new HashMap<>();
    }

    private static final Map<UUID, Habit> HABITS = new HashMap<>();
    /** Хто зараз пробує прийоми; записує лише сервер. */
    private static final Map<LivingEntity, Mind> MINDS = new java.util.WeakHashMap<>();

    private Wits() {
    }

    static void init() {
        net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents.AFTER_DAMAGE.register((e, source, base, taken, blocked) -> {
            Mind m = e instanceof ServerPlayerEntity && taken > 0 && source.getAttacker() instanceof LivingEntity by ? MINDS.get(by) : null;
            if (m != null) m.landed();
        });
    }

    static void clear() {
        HABITS.clear();
        MINDS.clear();
    }

    /** 0 - прості, 1 - кмітливі, 2 - нещадні. */
    static int level(LivingEntity e) {
        return e.getServer() == null ? 1 : Rules.get(e.getServer(), Rules.Rule.WITS) / 100;
    }

    private static boolean fights(ServerPlayerEntity p) {
        return p.isAlive() && !p.isSpectator() && !p.isCreative();
    }

    /** Усі, з ким він зараз б'ється, від найближчого. */
    static List<ServerPlayerEntity> party(LivingEntity e, double r) {
        List<ServerPlayerEntity> all = new ArrayList<>();
        if (e.getWorld() instanceof ServerWorld w) for (ServerPlayerEntity p : w.getPlayers()) if (fights(p) && p.squaredDistanceTo(e) < r * r) all.add(p);
        all.sort(Comparator.comparingDouble(p -> p.squaredDistanceTo(e)));
        return all;
    }

    /** Чи справді їх кілька: тоді в хід ідуть прийоми, яких самотній ніколи не побачить. */
    static boolean many(LivingEntity e) {
        return level(e) > 0 && party(e, 32).size() > 1;
    }

    /** У скільки разів коротший перепочинок. */
    static float quick(LivingEntity e) {
        int n = Math.min(5, party(e, 40).size());
        return (level(e) == 0 ? 1 : level(e) == 1 ? 0.84f : 0.66f) / (1 + 0.13f * Math.max(0, n - 1));
    }

    static int rest(LivingEntity e, int ticks) {
        return Math.max(4, Math.round(ticks * quick(e)));
    }

    /** Наскільки охоче починає зв'язку. */
    static float eager(LivingEntity e, float more) {
        int l = level(e);
        return l == 0 ? 0 : MathHelper.clamp((l == 1 ? 0.34f : 0.55f) + more + 0.06f * (Math.min(4, party(e, 40).size()) - 1), 0, 0.85f);
    }

    /** Найбільше, що може забрати один удар ворога з цього мода: хоч як слабко ти вбраний, з повного здоров'я одним махом не вбивають. 0 - не наша справа. */
    public static float most(LivingEntity t, net.minecraft.entity.damage.DamageSource source) {
        if (!(t instanceof ServerPlayerEntity p) || !(source.getAttacker() instanceof net.minecraft.entity.mob.HostileEntity h) || !h.getClass().getPackageName().equals("ua.shadowself")) return 0;
        return p.getMaxHealth() * (h instanceof RiftLord || h instanceof FirstLight ? 0.85f : level(h) > 1 ? 0.72f : 0.58f);
    }

    /** Їсть чи п'є просто в бою: таке не прощають. */
    static boolean eats(LivingEntity t) {
        return t.isUsingItem() && (t.getActiveItem().contains(DataComponentTypes.FOOD) || t.getActiveItem().getItem() instanceof PotionItem);
    }

    static boolean hides(LivingEntity t) {
        Habit h = HABITS.get(t.getUuid());
        return t.isBlocking() || h != null && h.shield > 0.6f;
    }

    /** Кого бити, коли їх кілька: хто ближче, за ким менше женуться інші, а нещадні ще й обирають слабшого. */
    static ServerPlayerEntity pick(LivingEntity e, double r, java.util.function.ToIntFunction<ServerPlayerEntity> chased) {
        ServerPlayerEntity best = null;
        double least = 1e9;
        int l = level(e);
        for (ServerPlayerEntity p : party(e, r)) {
            double d = p.distanceTo(e) + (l == 0 ? 0 : 5 * chased.applyAsInt(p)) - (l == 2 ? 6 * (1 - p.getHealth() / p.getMaxHealth()) : 0) - (l > 0 && eats(p) ? 4 : 0) - Burden.lures(p);
            if (d < least) {
                least = d;
                best = p;
            }
        }
        return best;
    }

    /** Найдалі від своїх: такого й забирають. */
    static ServerPlayerEntity loner(List<ServerPlayerEntity> all) {
        ServerPlayerEntity best = null;
        double most = -1;
        for (ServerPlayerEntity p : all) {
            double near = 1e9;
            for (ServerPlayerEntity o : all) if (o != p) near = Math.min(near, o.squaredDistanceTo(p));
            if (near > most) {
                most = near;
                best = p;
            }
        }
        return best;
    }

    /** Сказати гравцеві, що його звичку помітили. Кожну - раз на кілька хвилин. */
    static void notes(LivingEntity t, String what) {
        if (!(t instanceof ServerPlayerEntity p)) return;
        Habit h = HABITS.computeIfAbsent(p.getUuid(), k -> new Habit());
        long now = p.getWorld().getTime();
        if (now - h.told < 20 * 35 || now - h.said.getOrDefault(what, -99999L) < 20 * 60 * 7) return;
        h.told = now;
        h.said.put(what, now);
        ShadowLogic.speak(p, "wits_" + what, HUE);
    }

    /** Для перевірки: ніби гравець завжди так робить. */
    public static void teach(ServerPlayerEntity p, float side, float back, float shield) {
        Habit h = HABITS.computeIfAbsent(p.getUuid(), k -> new Habit());
        h.side = side;
        h.back = back;
        h.shield = shield;
        h.seen = 20;
        h.told = -9999;
        h.said.clear();
    }

    public static float[] habit(ServerPlayerEntity p) {
        Habit h = HABITS.get(p.getUuid());
        return h == null ? new float[3] : new float[]{h.side, h.back, h.shield};
    }

    static void show(LivingEntity e, int left, int spent) {
        Net.Links m = new Net.Links(e.getId(), left, spent);
        for (ServerPlayerEntity p : PlayerLookup.tracking(e)) if (ServerPlayNetworking.canSend(p, Net.Links.ID)) ServerPlayNetworking.send(p, m);
    }

    /** Двоє на одному ланцюзі; ticks 0 - розірвано. */
    static void bond(ServerWorld w, LivingEntity a, LivingEntity b, int hue, int ticks) {
        Net.Bond m = new Net.Bond(a.getId(), b.getId(), hue, ticks);
        for (ServerPlayerEntity p : w.getPlayers()) if (p.squaredDistanceTo(a) < 96 * 96 && ServerPlayNetworking.canSend(p, Net.Bond.ID)) ServerPlayNetworking.send(p, m);
    }

    /** Голова одного ворога: скільки ударів у зв'язці лишилось, чи видихся, куди подінеться здобич. */
    /** Наскільки ця істота в цьому бою любить свій найкращий прийом: для перевірки. */
    public static float fond(LivingEntity e) {
        Mind m = MINDS.get(e);
        float most = 0;
        if (m != null) for (Object t : m.score.keySet()) most = Math.max(most, m.taste(t));
        return most;
    }

    public static final class Mind {
        private final LivingEntity me;
        private int left, spent;
        private Vec3d stood;
        private LivingEntity eyed;

        Mind(LivingEntity me) {
            this.me = me;
        }

        public int left() {
            return left;
        }

        public boolean spent() {
            return spent > 0;
        }

        void tick() {
            if (spent > 0) spent--;
        }

        /** Починає зв'язку з n ударів. */
        void opens(int n) {
            left = n;
            spent = 0;
            show(me, left, 0);
        }

        /** Ще один удар пішов. */
        void next() {
            if (left <= 0) return;
            left--;
            show(me, left, 0);
        }

        /** Видихся: стоїть і хапає повітря. */
        void tires(int ticks) {
            left = 0;
            spent = ticks;
            show(me, 0, ticks);
        }

        /** Збили посеред зв'язки. */
        void breaks() {
            if (left == 0) return;
            left = 0;
            show(me, 0, 0);
        }

        // ---- Вчиться просто в бою ----

        private final Map<Object, float[]> score = new HashMap<>();
        private Object trying;
        private long tried = -1000;

        /** Пробує прийом: поки не влучив, вважай, що схибив. */
        void tries(Object trick) {
            trying = trick;
            tried = me.getWorld().getTime();
            score.computeIfAbsent(trick, k -> new float[2])[1]++;
            MINDS.put(me, this);
        }

        void landed() {
            if (trying == null || me.getWorld().getTime() - tried > 70) return;
            float[] s = score.get(trying);
            s[0]++;
            s[1] = Math.max(0, s[1] - 1);
            trying = null;
        }

        /** Наскільки охоче повторить: що влучає, те частіше, від чого відскакують, те рідше. */
        float taste(Object trick) {
            float[] s = score.get(trick);
            return s == null || level(me) == 0 ? 1 : MathHelper.clamp((1 + 0.8f * s[0]) / (1 + 0.45f * s[1]), 0.3f, 3);
        }

        // ---- Пам'ятає, де бачив ----

        private Vec3d seen;
        private int blind;
        private boolean perched;
        private long looked = -100;

        /** Скільки тіків уже не бачить здобичі. Заразом запам'ятовує, де вона була й куди бігла. */
        int blind(LivingEntity t) {
            if (me instanceof net.minecraft.entity.mob.MobEntity m && m.getVisibilityCache().canSee(t)) {
                blind = 0;
                seen = Blows.ahead(t, 16);
            } else blind++;
            return seen == null ? 0 : blind;
        }

        Vec3d seen() {
            return seen;
        }

        /** Здобич вилізла туди, куди не дійти. Шлях рахується раз на секунду. */
        boolean perched(LivingEntity t) {
            long now = me.getWorld().getTime();
            if (now - looked < 20 || !(me instanceof net.minecraft.entity.mob.MobEntity m)) return perched;
            looked = now;
            if (t.getY() - me.getY() < 2.2 || !t.isOnGround() && !t.isClimbing()) return perched = false;
            var way = m.getNavigation().findPathTo(t, 1);
            return perched = way == null || !way.reachesTarget();
        }

        /** Скільки болю справді дійде. */
        float hurts(float amount) {
            return spent > 0 ? amount * 1.3f : amount;
        }

        /** Замахнувся: запам'ятати, де той стоїть. */
        void eyes(LivingEntity t) {
            eyed = t;
            stood = t.getPos();
        }

        /** Ударив: подивитися, куди той подівся. */
        void learns() {
            if (!(eyed instanceof ServerPlayerEntity p) || stood == null || !p.isAlive()) return;
            Vec3d in = stood.subtract(me.getPos()).multiply(1, 0, 1), went = p.getPos().subtract(stood);
            if (in.lengthSquared() < 0.2 || went.lengthSquared() > 200) return;
            in = in.normalize();
            Habit h = HABITS.computeIfAbsent(p.getUuid(), k -> new Habit());
            double side = went.x * -in.z + went.z * in.x, back = went.dotProduct(in);
            if (Math.abs(side) > 0.8) h.side += ((side > 0 ? 1 : -1) - h.side) * 0.3f;
            else h.side *= 0.94f;
            h.back += ((back > 1.2 ? 1 : 0) - h.back) * 0.25f;
            h.shield += ((p.isBlocking() ? 1 : 0) - h.shield) * 0.25f;
            h.seen++;
            eyed = null;
        }

        /** Куди бити, щоб влучити через стільки тіків: туди, де він буде, а кмітливий ще й туди, куди він звик тікати. */
        Vec3d aim(LivingEntity t, int ticks) {
            Vec3d at = Blows.ahead(t, ticks);
            Habit h = t instanceof ServerPlayerEntity ? HABITS.get(t.getUuid()) : null;
            int l = level(me);
            if (h == null || l == 0 || h.seen < 4 || me.getRandom().nextFloat() > 0.25f + 0.25f * l) return at;
            Vec3d in = t.getPos().subtract(me.getPos()).multiply(1, 0, 1);
            if (in.lengthSquared() < 0.2) return at;
            in = in.normalize();
            if (Math.abs(h.side) > 0.6f) {
                double far = Math.signum(h.side) * Math.min(1.9, 0.15 * ticks);
                at = at.add(-in.z * far, 0, in.x * far);
                notes(t, h.side > 0 ? "left" : "right");
            } else if (h.back > 0.6f) {
                at = at.add(in.multiply(Math.min(1.9, 0.14 * ticks)));
                notes(t, "back");
            }
            return at;
        }
    }
}
