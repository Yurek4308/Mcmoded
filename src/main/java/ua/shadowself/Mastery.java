package ua.shadowself;

import com.mojang.serialization.Codec;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Навичка росте від ужитку. Кожне влучання додає їй досвіду, і на кожному ступені вона міняється: стає ширшою, перескакує на сусіда, лишає калюжу.
 * У кожної три свої дари, четвертий ступінь їх посилює, а на п'ятому кожне п'яте застосування виходить великим і нічого не коштує.
 */
public final class Mastery {
    /** Чим саме міняється навичка. */
    public enum Gift {
        /** Ширша; важча; довша; дістає далі; п'є життя; перескакує на сусіда; лишає калюжу; повторюється луною; часом б'є вдвічі. */
        WIDE, HARD, LONG, FAR, THIRST, LEAP, MIRE, AGAIN, KEEN,
        /** За вбитого вертає сили; їх стає більше; після неї ти швидший; після неї ти в оболонці; дешевша; швидше готова. */
        HUNGRY, MORE, SWIFT, SHELL, THRIFT, QUICK;

        public String id() {
            return name().toLowerCase(java.util.Locale.ROOT);
        }
    }

    /** Скільки разів треба вжити її з толком. */
    public static final int[] STEPS = {15, 50, 120, 250, 500};
    public static final int TOP = STEPS.length, GREAT = 5;

    private static final Map<Skill, Gift[]> GIFTS = new HashMap<>();

    private static void put(Skill s, Gift a, Gift b, Gift c) {
        GIFTS.put(s, new Gift[]{a, b, c});
    }

    static {
        // Сама тінь
        put(Skill.SCOUT, Gift.THRIFT, Gift.SWIFT, Gift.MORE);
        put(Skill.BIND, Gift.FAR, Gift.LONG, Gift.MORE);
        put(Skill.STEP, Gift.FAR, Gift.SHELL, Gift.SWIFT);
        put(Skill.ABSORB, Gift.THRIFT, Gift.SHELL, Gift.MORE);
        put(Skill.GUARD, Gift.THRIFT, Gift.SHELL, Gift.MORE);
        put(Skill.SEW, Gift.FAR, Gift.THRIFT, Gift.SWIFT);
        put(Skill.RELIEF, Gift.THRIFT, Gift.SWIFT, Gift.SHELL);
        put(Skill.GULP, Gift.THRIFT, Gift.SHELL, Gift.SWIFT);
        // Форма
        put(Skill.FEAR, Gift.WIDE, Gift.LONG, Gift.SWIFT);
        put(Skill.GLOOM, Gift.WIDE, Gift.LONG, Gift.SHELL);
        put(Skill.DECOY, Gift.LONG, Gift.SWIFT, Gift.MORE);
        put(Skill.BURST, Gift.WIDE, Gift.MIRE, Gift.AGAIN);
        // Броня
        put(Skill.SPIKES, Gift.WIDE, Gift.MIRE, Gift.THIRST);
        put(Skill.HARDEN, Gift.LONG, Gift.QUICK, Gift.SWIFT);
        put(Skill.RAM, Gift.HARD, Gift.SHELL, Gift.AGAIN);
        put(Skill.MIRROR, Gift.LONG, Gift.QUICK, Gift.SHELL);
        put(Skill.WILL, Gift.THRIFT, Gift.QUICK, Gift.SWIFT);
        // Крила
        put(Skill.AIR_DASH, Gift.THRIFT, Gift.QUICK, Gift.SHELL);
        put(Skill.DIVE, Gift.WIDE, Gift.HARD, Gift.MIRE);
        put(Skill.FEATHERS, Gift.MORE, Gift.KEEN, Gift.THIRST);
        put(Skill.GUST, Gift.WIDE, Gift.HARD, Gift.SWIFT);
        put(Skill.VORTEX, Gift.WIDE, Gift.LONG, Gift.THIRST);
        // Очима тіні
        put(Skill.CLAW, Gift.HARD, Gift.KEEN, Gift.THIRST);
        put(Skill.SWAP, Gift.THRIFT, Gift.SHELL, Gift.SWIFT);
        put(Skill.SHADOW_BOOM, Gift.WIDE, Gift.HARD, Gift.HUNGRY);
        // Кинджал
        put(Skill.BACKSTAB, Gift.FAR, Gift.KEEN, Gift.HUNGRY);
        put(Skill.KNIVES, Gift.MORE, Gift.KEEN, Gift.THIRST);
        put(Skill.ROT, Gift.WIDE, Gift.THIRST, Gift.LEAP);
        put(Skill.DANCE, Gift.HARD, Gift.THIRST, Gift.HUNGRY);
        // Меч
        put(Skill.DASH, Gift.HARD, Gift.KEEN, Gift.HUNGRY);
        put(Skill.BLADE_WAVE, Gift.WIDE, Gift.AGAIN, Gift.LEAP);
        put(Skill.WHIRL, Gift.WIDE, Gift.THIRST, Gift.AGAIN);
        put(Skill.SKY_CLEAVE, Gift.HARD, Gift.WIDE, Gift.MIRE);
        // Рукавиці
        put(Skill.SLAM, Gift.WIDE, Gift.MIRE, Gift.SHELL);
        put(Skill.GRAB, Gift.FAR, Gift.HARD, Gift.QUICK);
        put(Skill.BARRAGE, Gift.KEEN, Gift.THIRST, Gift.LEAP);
        put(Skill.METEOR, Gift.WIDE, Gift.HARD, Gift.MIRE);
        // Спис
        put(Skill.LUNGE, Gift.HARD, Gift.KEEN, Gift.SWIFT);
        put(Skill.UPPERCUT, Gift.WIDE, Gift.HARD, Gift.AGAIN);
        put(Skill.SPEAR_FOREST, Gift.WIDE, Gift.LONG, Gift.THIRST);
        put(Skill.DRAGON, Gift.HARD, Gift.WIDE, Gift.HUNGRY);
        // Метальне копйо
        put(Skill.THROW, Gift.HARD, Gift.KEEN, Gift.QUICK);
        put(Skill.TRIPLE, Gift.KEEN, Gift.MORE, Gift.LEAP);
        put(Skill.RAIN, Gift.MORE, Gift.KEEN, Gift.MIRE);
        put(Skill.THUNDER, Gift.WIDE, Gift.HARD, Gift.LEAP);
        // Лук
        put(Skill.RAPID, Gift.MORE, Gift.KEEN, Gift.HUNGRY);
        put(Skill.FAN, Gift.MORE, Gift.MIRE, Gift.THIRST);
        put(Skill.WEB, Gift.WIDE, Gift.LONG, Gift.QUICK);
        put(Skill.STARS, Gift.MORE, Gift.HARD, Gift.HUNGRY);
        // Коса
        put(Skill.REAP, Gift.WIDE, Gift.THIRST, Gift.HUNGRY);
        put(Skill.HARVEST, Gift.WIDE, Gift.HARD, Gift.SHELL);
        put(Skill.SOUL_PULL, Gift.WIDE, Gift.THIRST, Gift.MIRE);
        put(Skill.REAPER, Gift.HARD, Gift.WIDE, Gift.HUNGRY);
        // Зграя й сідло
        put(Skill.HUNT, Gift.THRIFT, Gift.SWIFT, Gift.SHELL);
        put(Skill.VOLLEY, Gift.HARD, Gift.KEEN, Gift.HUNGRY);
        put(Skill.RALLY, Gift.WIDE, Gift.SHELL, Gift.SWIFT);
        put(Skill.TRAMPLE, Gift.THRIFT, Gift.QUICK, Gift.SHELL);
        put(Skill.STOMP, Gift.WIDE, Gift.HARD, Gift.MIRE);
        put(Skill.SHADE_LEAP, Gift.FAR, Gift.QUICK, Gift.SHELL);
        put(Skill.MIRE, Gift.LONG, Gift.THRIFT, Gift.QUICK);
        put(Skill.HURL, Gift.THRIFT, Gift.QUICK, Gift.SHELL);
        // Ланцюг
        put(Skill.LASSO, Gift.HARD, Gift.MIRE, Gift.QUICK);
        put(Skill.MILL, Gift.HARD, Gift.THIRST, Gift.LEAP);
        put(Skill.ANCHOR, Gift.HARD, Gift.SHELL, Gift.QUICK);
        put(Skill.GALLOWS, Gift.HARD, Gift.THIRST, Gift.HUNGRY);
        // Боси
        put(Skill.SKULLS, Gift.HARD, Gift.WIDE, Gift.LEAP);
        put(Skill.BREATH, Gift.WIDE, Gift.HARD, Gift.MIRE);
        put(Skill.HEARTBEAT, Gift.WIDE, Gift.HARD, Gift.SHELL);
        put(Skill.CURSE, Gift.SHELL, Gift.QUICK, Gift.SWIFT);
        put(Skill.ABYSS, Gift.WIDE, Gift.HARD, Gift.QUICK);
        // Чужа шкура
        put(Skill.POWER, Gift.THRIFT, Gift.QUICK, Gift.SHELL);
        put(Skill.POUNCE, Gift.THRIFT, Gift.SWIFT, Gift.QUICK);
        put(Skill.SHIFT, Gift.THRIFT, Gift.SHELL, Gift.SWIFT);
        put(Skill.GROW, Gift.LONG, Gift.QUICK, Gift.SHELL);
        put(Skill.BROOD, Gift.MORE, Gift.LONG, Gift.THRIFT);
        // Дива
        put(Skill.PUPPET, Gift.FAR, Gift.THRIFT, Gift.QUICK);
        put(Skill.WEATHER, Gift.THRIFT, Gift.QUICK, Gift.SHELL);
        put(Skill.SPAN, Gift.THRIFT, Gift.QUICK, Gift.SWIFT);
        put(Skill.DREAM, Gift.THRIFT, Gift.SWIFT, Gift.SHELL);
        put(Skill.STILL, Gift.LONG, Gift.QUICK, Gift.SHELL);
    }

    /** Три дари навички; null - вона не росте. */
    public static Gift[] gifts(Skill s) {
        return GIFTS.get(s);
    }

    public static int rank(int points) {
        int r = 0;
        while (r < TOP && points >= STEPS[r]) r++;
        return r;
    }

    /** Навички, що ранять самі: їм рахуються лише влучання. Решті досить того, що спрацювали. */
    private static final Set<Skill> QUIET = EnumSet.of(Skill.SCOUT, Skill.BIND, Skill.STEP, Skill.ABSORB, Skill.GUARD, Skill.SEW, Skill.RELIEF, Skill.GULP, Skill.FEAR, Skill.GLOOM, Skill.DECOY, Skill.HARDEN, Skill.MIRROR, Skill.WILL,
            Skill.AIR_DASH, Skill.SWAP, Skill.HUNT, Skill.VOLLEY, Skill.RALLY, Skill.TRAMPLE, Skill.SHADE_LEAP, Skill.MIRE, Skill.HURL, Skill.CURSE, Skill.POWER, Skill.POUNCE, Skill.SHIFT, Skill.GROW, Skill.BROOD,
            Skill.PUPPET, Skill.WEATHER, Skill.SPAN, Skill.DREAM, Skill.STILL, Skill.WEB);

    private static AttachmentType<Map<String, Integer>> type;
    private static final Map<UUID, Session> LIVE = new HashMap<>();

    /** Що памʼятається лише до виходу зі світу. */
    private static final class Session {
        final int[] uses = new int[Skill.values().length];
        final long[] at = new long[Skill.values().length];
        int spare;
    }

    /** Одне застосування: усе, що воно ще зробить за наступні тіки, памʼятає, чиє воно й наскільки доросле. */
    static final class Cast {
        final ServerPlayerEntity p;
        final Skill skill;
        final int rank;
        final boolean great;
        private int leaps, hits;
        private boolean paid, fed;
        private final Set<Integer> mired = new HashSet<>(), echoed = new HashSet<>();

        Cast(ServerPlayerEntity p, Skill s, int rank, boolean great) {
            this.p = p;
            this.skill = s;
            this.rank = rank;
            this.great = great;
        }

        boolean has(Gift g) {
            Gift[] all = gifts(skill);
            if (all != null) for (int i = 0; i < Math.min(3, rank); i++) if (all[i] == g) return true;
            return false;
        }

        /** Наскільки сильний цей дар: четвертий ступінь додає половину. */
        float power(Gift g) {
            return !has(g) ? 0 : rank >= 4 ? 1.5f : 1;
        }

        float wide() {
            return 1 + 0.22f * power(Gift.WIDE) + (great ? 0.2f : 0);
        }

        float hard() {
            return 1 + 0.2f * power(Gift.HARD) + (great ? 0.5f : 0);
        }
    }

    /** Чиє застосування діє цієї миті. */
    static Cast now;
    private static boolean busy;

    private Mastery() {
    }

    static void init() {
        type = AttachmentRegistry.create(ShadowSelf.id("mastery"), b -> b.persistent(Codec.unboundedMap(Codec.STRING, Codec.INT)).copyOnDeath());
    }

    static void clear() {
        LIVE.clear();
        now = null;
    }

    static void forget(ServerPlayerEntity p) {
        LIVE.remove(p.getUuid());
    }

    private static Session live(ServerPlayerEntity p) {
        return LIVE.computeIfAbsent(p.getUuid(), k -> new Session());
    }

    public static int points(ServerPlayerEntity p, Skill s) {
        return p.getAttachedOrElse(type, Map.of()).getOrDefault(s.id(), 0);
    }

    public static int rank(ServerPlayerEntity p, Skill s) {
        return rank(points(p, s));
    }

    static void send(ServerPlayerEntity p) {
        List<Integer> all = new ArrayList<>();
        for (Skill s : Skill.values()) all.add(points(p, s));
        ServerPlayNetworking.send(p, new Net.Skillful(all, -1));
    }

    /** Для перевірки: вжито стільки разів. */
    public static void set(ServerPlayerEntity p, Skill s, int points) {
        Map<String, Integer> all = new HashMap<>(p.getAttachedOrElse(type, Map.of()));
        if (points <= 0) all.remove(s.id());
        else all.put(s.id(), points);
        p.setAttached(type, all);
        live(p).uses[s.ordinal()] = 0;
        send(p);
    }

    public static void wipe(ServerPlayerEntity p) {
        p.removeAttached(type);
        LIVE.remove(p.getUuid());
        send(p);
    }

    // ---- Застосування ----

    static Cast begin(ServerPlayerEntity p, Skill s) {
        if (gifts(s) == null) return null;
        int rank = rank(p, s), uses = live(p).uses[s.ordinal()];
        return new Cast(p, s, rank, rank >= TOP && uses % GREAT == GREAT - 1);
    }

    /** Навичка вдалася: скільки вона справді коштує й чи дає щось іще. */
    static float cost(Cast c, float base) {
        return c == null ? base : c.great ? 0 : base * (1 - 0.25f * c.power(Gift.THRIFT));
    }

    static float cooldown(Cast c) {
        return c == null ? 1 : 1 - 0.2f * c.power(Gift.QUICK);
    }

    static void done(Cast c, ShadowData d) {
        if (c == null) return;
        ServerPlayerEntity p = c.p;
        Session s = live(p);
        s.uses[c.skill.ordinal()]++;
        if (c.has(Gift.SWIFT)) p.addStatusEffect(new StatusEffectInstance(StatusEffects.SPEED, Math.round(70 * c.power(Gift.SWIFT)), 1, true, false, true));
        if (c.has(Gift.SHELL)) {
            p.addStatusEffect(new StatusEffectInstance(StatusEffects.ABSORPTION, 140, c.rank >= 4 ? 1 : 0, true, false, true));
            ShadowLogic.fx(p, Net.Fx.on(Net.FX_DOME, p, 1.15f, 0, 24));
        }
        if (c.rank > 0) ShadowLogic.fx(p, Net.Fx.essence(p, Net.Fx.OWN, Net.Fx.MASTER, c.rank + (c.great ? 10 : 0), 1, c.great ? 34 : 22));
        if (c.great) ShadowLogic.sound(p, ModSounds.COMBO, 0.8f);
        long time = p.getWorld().getTime();
        if (QUIET.contains(c.skill) && time - s.at[c.skill.ordinal()] >= 80) { // клацати навичку заради самого клацання марно
            s.at[c.skill.ordinal()] = time;
            add(p, d, c.skill, 1);
        }
    }

    /** Довше триває те, що накладено на самого гравця цим застосуванням. */
    static Map<net.minecraft.registry.entry.RegistryEntry<net.minecraft.entity.effect.StatusEffect>, StatusEffectInstance> before(Cast c) {
        return c == null || !c.has(Gift.LONG) ? null : new HashMap<>(c.p.getActiveStatusEffects());
    }

    static void stretch(Cast c, Map<net.minecraft.registry.entry.RegistryEntry<net.minecraft.entity.effect.StatusEffect>, StatusEffectInstance> was) {
        if (was == null) return;
        for (StatusEffectInstance e : new ArrayList<>(c.p.getStatusEffects())) {
            StatusEffectInstance old = was.get(e.getEffectType());
            if (old != null && old.getDuration() >= e.getDuration() || e.isInfinite()) continue;
            c.p.addStatusEffect(new StatusEffectInstance(e.getEffectType(), lasts(c, e.getDuration()), e.getAmplifier(), e.isAmbient(), e.shouldShowParticles(), e.shouldShowIcon()));
        }
    }

    // ---- Цим користуються самі навички ----

    private static int lasts(Cast c, int ticks) {
        return c == null ? ticks : Math.round(ticks * (1 + 0.4f * c.power(Gift.LONG)));
    }

    /** Стільки триває насправді. */
    static int lasts(int ticks) {
        return lasts(now, ticks);
    }

    static double far(double range) {
        return now == null ? range : range * (1 + 0.3 * now.power(Gift.FAR));
    }

    static double wide(double radius) {
        return now == null ? radius : radius * now.wide();
    }

    /** Скільки ще додати до того, що навичка випускає. */
    static int more(int extra) {
        return now == null || !now.has(Gift.MORE) ? 0 : now.rank >= 4 ? extra * 3 / 2 + (extra == 1 ? 1 : 0) : extra;
    }

    static float hard(float damage) {
        return now == null ? damage : damage * now.hard();
    }

    /** Те саме видно й на землі: ширший удар ширший і на вигляд. */
    static Net.Fx look(Net.Fx m) {
        if (now == null || now.wide() == 1) return m;
        float k = now.wide();
        return switch (m.kind()) {
            case Net.FX_RING, Net.FX_SPIKES, Net.FX_BURST, Net.FX_PUDDLE, Net.FX_TORNADO -> new Net.Fx(m.kind(), m.entity(), m.x(), m.y(), m.z(), m.a() * k, m.b(), m.ticks());
            case Net.FX_WAVE -> new Net.Fx(m.kind(), m.entity(), m.x(), m.y(), m.z(), m.a(), m.b() * k, m.ticks());
            case Net.FX_ESSENCE -> m.entity() == 0 ? new Net.Fx(m.kind(), 0, m.x(), m.y(), m.z(), m.a() * k, m.b(), m.ticks()) : m;
            default -> m;
        };
    }

    static void with(Cast c, Runnable what) {
        Cast was = now;
        now = c;
        try {
            what.run();
        } finally {
            now = was;
        }
    }

    /** Навичка дістала ворога: звідси вона й росте, звідси ж і її дари. */
    static void landed(ServerPlayerEntity p, LivingEntity e, float dealt) {
        Cast c = now;
        if (c == null || busy || c.p != p || dealt <= 0) return;
        ShadowData d = ShadowData.get(p);
        c.hits++;
        if (!c.paid && !QUIET.contains(c.skill)) {
            c.paid = true;
            add(p, d, c.skill, 1);
        } else if (c.hits == 4 && !QUIET.contains(c.skill)) add(p, d, c.skill, 1); // дістала цілий гурт
        busy = true;
        try {
            if (c.has(Gift.THIRST)) p.heal(Math.min(2.5f, dealt * 0.09f * c.power(Gift.THIRST)));
            if (c.has(Gift.KEEN) && e.isAlive() && p.getRandom().nextFloat() < 0.16f * c.power(Gift.KEEN)) {
                Skills.wound(p, e, dealt * 0.9f);
                ShadowLogic.fx(e, Net.Fx.at(Net.FX_BURST, e.getPos().add(0, e.getHeight() * 0.6, 0), 1.3f, 0, 9));
                ShadowLogic.sound(e, ModSounds.SPLAT, 0.7f);
            }
            if (c.has(Gift.MIRE) && c.mired.add(e.getId())) {
                e.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOWNESS, Math.round(60 * c.power(Gift.MIRE)), 2, false, false, true), p);
                ShadowLogic.fx(p, Net.Fx.at(Net.FX_PUDDLE, Skills.ground(p.getServerWorld(), e.getPos()), 1 + e.getWidth() * 0.5f, 0, 54));
            }
            if (c.has(Gift.LEAP) && c.leaps < (c.rank >= 4 ? 5 : 3)) {
                LivingEntity next = null;
                for (LivingEntity o : ShadowLogic.enemies(p, e.getPos(), 5)) if (o != e && (next == null || o.squaredDistanceTo(e) < next.squaredDistanceTo(e))) next = o;
                if (next != null) {
                    c.leaps++;
                    ShadowLogic.fx(next, new Net.Fx(Net.FX_BIND, next.getId(), e.getX(), e.getY() + e.getHeight() * 0.5, e.getZ(), 0, 0, 10));
                    Skills.wound(p, next, dealt * 0.4f);
                }
            }
        } finally {
            busy = false;
        }
        if (c.has(Gift.AGAIN) && c.echoed.add(e.getId())) {
            float back = dealt * 0.35f * c.power(Gift.AGAIN);
            Skills.after(p, 11, () -> {
                if (!e.isAlive()) return;
                busy = true;
                try {
                    Skills.wound(p, e, back);
                } finally {
                    busy = false;
                }
                ShadowLogic.fx(e, Net.Fx.on(Net.FX_SLASH, e, p.getRandom().nextFloat() * MathHelper.TAU, 0, 8));
                ShadowLogic.sound(e, ModSounds.SWING, 0.7f);
            });
        }
        if (!e.isAlive() && c.has(Gift.HUNGRY) && !c.fed) {
            c.fed = true;
            d.energy = Math.min(d.maxEnergy(), d.energy + d.cost(c.skill.cost) * 0.6f * c.power(Gift.HUNGRY));
            long time = p.getWorld().getTime(), left = d.readyAt[c.skill.ordinal()] - time;
            if (left > 0) {
                int ticks = (int) (left * (c.rank >= 4 ? 0.3f : 0.5f));
                d.readyAt[c.skill.ordinal()] = time + ticks;
                ServerPlayNetworking.send(p, new Net.Cooldown(c.skill.ordinal(), ticks));
            }
        }
    }

    // ---- Росте ----

    static void add(ServerPlayerEntity p, ShadowData d, Skill s, int n) {
        if (gifts(s) == null) return;
        Map<String, Integer> all = new HashMap<>(p.getAttachedOrElse(type, Map.of()));
        int was = all.getOrDefault(s.id(), 0), now = Math.min(9999, was + n);
        if (now == was) return;
        all.put(s.id(), now);
        p.setAttached(type, all);
        boolean up = rank(now) > rank(was);
        List<Integer> one = List.of(now);
        ServerPlayNetworking.send(p, new Net.Skillful(one, s.ordinal()));
        if (!up) return;
        ShadowLogic.sound(p, ModSounds.COMBO, 1.3f);
        ShadowLogic.puddle(p, 1.3f, 30);
        Path.done(p, Path.MASTER);
        if (rank(now) >= TOP) Path.done(p, Path.MASTER_TOP);
        Lore.open(p, Lore.Page.MASTER);
        Lore.say(p, Lore.Line.MASTER);
    }

    /** Після п'ятдесятого досвід тече не в рівень, а в ту навичку, якою били останньою. */
    static void feed(ServerPlayerEntity p, ShadowData d, int xp) {
        Skill s = d.lastSkill;
        if (s == null || gifts(s) == null || points(p, s) >= STEPS[TOP - 1]) return;
        Session l = live(p);
        l.spare += xp;
        int n = l.spare / 60;
        if (n <= 0) return;
        l.spare %= 60;
        add(p, d, s, Math.min(3, n));
    }

    /** Для перевірки: чи наступне застосування буде великим. */
    public static boolean great(ServerPlayerEntity p, Skill s) {
        return rank(p, s) >= TOP && live(p).uses[s.ordinal()] % GREAT == GREAT - 1;
    }
}
