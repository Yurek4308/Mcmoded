package ua.shadowself;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.passive.CatEntity;
import net.minecraft.entity.passive.TameableEntity;
import net.minecraft.entity.passive.VillagerEntity;
import net.minecraft.entity.passive.WolfEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.MutableText;
import net.minecraft.text.Text;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import net.minecraft.world.biome.BiomeKeys;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Лор: літопис, що відкривається сторінка за сторінкою, і голос тіні.
 * Тексти живуть у файлах мови (lore.shadowself.*, voice.shadowself.*), а тут - лише коли що відкривається й кажеться.
 */
public final class Lore {
    /** Частини літопису. */
    public enum Part {
        ABYSS, ORDER, ECHO, DIARY, BOTTOM;

        public MutableText title() {
            return Text.translatable("lore.shadowself.part." + name().toLowerCase(Locale.ROOT));
        }
    }

    /** У збереженні - по біту на сторінку за номером, тож нові сторінки дописувати лише в самий кінець: у літописі вони однаково стануть до своєї частини. */
    public enum Page {
        DROP(Part.ABYSS), LIGHT(Part.ABYSS, 3), OWNER(Part.ABYSS, 6), SHAPE(Part.ABYSS, Path.MORPH), ESSENCE(Part.ABYSS, 9), HORSE(Part.ABYSS, Path.STEED), HUNGER(Part.ABYSS, 20), FIRE(Part.ABYSS, 40),
        ORDER(Part.ORDER, Path.RIFT), YAR(Part.ORDER), VILHA(Part.ORDER), HLOD(Part.ORDER), TUR(Part.ORDER), CORE(Part.ORDER, Path.AWAKEN), VERES(Part.ORDER, Path.HEART),
        WHISPER(Part.ECHO, 25), REBEL(Part.ECHO, Path.REBEL), WITHER(Part.ECHO, Path.WITHER), DRAGON(Part.ECHO, Path.DRAGON), WARDEN(Part.ECHO, Path.WARDEN), GUARDIAN(Part.ECHO, Path.GUARDIAN), LORD(Part.ECHO, Path.LORD), NOON(Part.ECHO, Path.MAX),
        SPRING(Part.DIARY), SUMMER(Part.DIARY), AUTUMN(Part.DIARY), WINTER(Part.DIARY), RHYME(Part.DIARY), SMITH(Part.DIARY), GATE(Part.DIARY),
        KEPT_YAR(Part.BOTTOM), KEPT_VILHA(Part.BOTTOM), KEPT_HLOD(Part.BOTTOM), KEPT_TUR(Part.BOTTOM), KEPT_VERES(Part.BOTTOM), FIRST(Part.BOTTOM), SHORE(Part.BOTTOM);

        public final Part part;
        /** Рівень або крок шляху, що відкриває; якщо немає ні того, ні того - відкриває подія чи знайдена сторінка. */
        public final int level;
        public final Path step;

        Page(Part part) {
            this(part, 0, null);
        }

        Page(Part part, int level) {
            this(part, level, null);
        }

        Page(Part part, Path step) {
            this(part, 0, step);
        }

        Page(Part part, int level, Path step) {
            this.part = part;
            this.level = level;
            this.step = step;
        }

        public String id() {
            return name().toLowerCase(Locale.ROOT);
        }

        public MutableText title() {
            return Text.translatable("lore.shadowself." + id());
        }

        public MutableText text() {
            return Text.translatable("lore.shadowself." + id() + ".text");
        }

        /** Як відкрити: щоб закрита сторінка не була глухою стіною. */
        public MutableText hint() {
            if (level > 0) return Text.translatable("lore.shadowself.hint.level", level);
            if (step != null) return Text.translatable("lore.shadowself.hint.step", step.title());
            return Text.translatable(part == Part.DIARY ? "lore.shadowself.hint.page" : part == Part.BOTTOM ? "lore.shadowself.hint.abyss" : "lore.shadowself.hint.foe");
        }

        public boolean in(long bits) {
            return (bits >> ordinal() & 1) != 0;
        }

        private long bit() {
            return 1L << ordinal();
        }

        private boolean ready(ShadowData d) {
            if (this == DROP) return true;
            if (this == NOON) return Path.MAX.in(d.path) && Path.LORD.in(d.path);
            if (this == YAR || this == VILHA || this == HLOD || this == TUR) return d.rifts > 0;
            return level > 0 && d.level >= level || step != null && step.in(d.path);
        }
    }

    /** Хто говорить: своя тінь, бунтівна, Володар і четверо Погаслих. */
    public enum Who {
        ME, REBEL, VERES, YAR, VILHA, HLOD, TUR, ZORYA, BOY, FIRST;

        /** Голос зі спогаду чи з дна, а не з бою. */
        public boolean warm() {
            return this == ZORYA || this == BOY || this == FIRST;
        }
    }

    /** Репліки. Одні кажуться раз на все життя (і памʼятаються по біту за номером, тож нові дописувати в кінець), інші мають кілька варіантів і відпочивають між разами. */
    public enum Line {
        HELLO, WEAPON(Path.WEAPON), SCOUT(Path.SCOUT), MEDITATE(Path.MEDITATE), FORM(Path.FORM), PUDDLE(Path.PUDDLE), SWIM(Path.SWIM), ARMOR(Path.ARMOR), WINGS(Path.WINGS),
        STEED(Path.STEED), PACK(Path.PACK), SHIELD(Path.SHIELD), POCKET(Path.POCKET), RIFT_NEAR, RIFT_WON(Path.RIFT), CORE(Path.AWAKEN), PREDATOR(Path.PREDATOR), RESTLESS, TAMED(Path.REBEL), SHARDS(Path.SHARDS), LORD_GATE,
        LORD_DONE(Path.LORD), MAX(Path.MAX), NETHER, END, DEEP, NIGHT, RHYME, RHYME_MORE, MOON, THUNDER, HIGH, BEDROCK, CAT, DOG, VILLAGER, PAGE, DIARY, WELL, WITHER(Path.WITHER), DRAGON(Path.DRAGON), WARDEN(Path.WARDEN), GUARDIAN(Path.GUARDIAN),
        LOW(4, 20 * 150), BACK(4, 20 * 20), IDLE(4, 20 * 60 * 15), SLEEP(3, 20 * 60 * 25),
        REBEL_START(Who.REBEL), REBEL_2(Who.REBEL), REBEL_3(Who.REBEL), REBEL_LEFT(Who.REBEL),
        VERES_START(Who.VERES), VERES_2(Who.VERES), VERES_3(Who.VERES), VERES_LEFT(Who.VERES), VERES_WON(Who.VERES),
        YAR(Who.YAR), VILHA(Who.VILHA), HLOD(Who.HLOD), TUR(Who.TUR),
        ABYSS, SEA(3, 20 * 60 * 3), SPARED(3, 20 * 30), SWAPPED, WHALE, POOLS,
        BOY_RUN(Who.BOY), WOLVES(1, 20 * 60), BOY_FOUND(Who.BOY), YAR_DONE(Who.YAR), BELLS(Who.VILHA), THREAD_PULLED(1, 20 * 60), VILHA_DONE(Who.VILHA), HAMMER(Who.HLOD), HAMMER_HALF(1, 20 * 60), HAMMER_THROUGH(Who.HLOD), HLOD_DONE(Who.HLOD),
        LAMP(Who.TUR), LAMP_QUIET(1, 20 * 60), ENOUGH(1, 20 * 60), TUR_DONE(Who.TUR), COUNTING(Who.ZORYA), SEEN(3, 20 * 6), COUNTED(Who.ZORYA), VERES_DONE(Who.VERES),
        FIRST_WAKE(Who.FIRST), FIRST_2(Who.FIRST), FIRST_3(Who.FIRST), BEHIND_ME(3, 20 * 5), FIRST_WHY(Who.FIRST), WE_ARE(1, 20 * 60), FIRST_QUIET(Who.FIRST);

        public final Who who;
        final Path step;
        final int variants, rest;

        Line() {
            this(Who.ME, null, 1, 0);
        }

        Line(Path step) {
            this(Who.ME, step, 1, 0);
        }

        Line(int variants, int rest) {
            this(Who.ME, null, variants, rest);
        }

        Line(Who who) {
            this(who, null, 1, 20 * 30);
        }

        Line(Who who, Path step, int variants, int rest) {
            this.who = who;
            this.step = step;
            this.variants = variants;
            this.rest = rest;
        }

        private boolean once() {
            return rest == 0;
        }

        public String key(int variant) {
            return "voice.shadowself." + name().toLowerCase(Locale.ROOT) + (variants > 1 ? "." + variant % variants : "");
        }

        public int variants() {
            return variants;
        }
    }

    public static final class Data {
        private static final Codec<Data> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.LONG.optionalFieldOf("open", 0L).forGetter(d -> d.open),
                Codec.LONG.optionalFieldOf("read", 0L).forGetter(d -> d.read),
                Codec.LONG.optionalFieldOf("said", 0L).forGetter(d -> d.said),
                Codec.LONG.optionalFieldOf("well", -1L).forGetter(d -> d.well),
                Codec.LONG.optionalFieldOf("said_more", 0L).forGetter(d -> d.more)
        ).apply(i, Data::new));

        /** said - сказані репліки по біту, more - від шістдесят четвертої. */
        public long open, read, said, more;
        /** День, коли криниця востаннє ділилася досвідом. */
        public long well = -1;
        // Не зберігається
        private final long[] saidAt = new long[Line.values().length];
        private final int[] turn = new int[Line.values().length];
        private Vec3d stood = Vec3d.ZERO;
        private int still, here, muse;
        private boolean slept, low;

        Data() {
            java.util.Arrays.fill(saidAt, -1_000_000);
        }

        private Data(long open, long read, long said, long well, long more) {
            this();
            this.open = open;
            this.read = read;
            this.said = said;
            this.well = well;
            this.more = more;
        }

        public boolean heard(Line s) {
            return ((s.ordinal() < 64 ? said : more) >> s.ordinal() & 1) != 0;
        }

        public void hear(Line s) {
            if (s.ordinal() < 64) said |= 1L << s.ordinal();
            else more |= 1L << s.ordinal();
        }
    }

    private static AttachmentType<Data> type;

    private Lore() {
    }

    static void init() {
        type = AttachmentRegistry.create(ShadowSelf.id("lore"), b -> b.initializer(Data::new).persistent(Data.CODEC).copyOnDeath());
    }

    public static Data get(ServerPlayerEntity p) {
        return p.getAttachedOrCreate(type);
    }

    // ---- Літопис ----

    public static void join(ServerPlayerEntity p, ShadowData d) {
        Data l = get(p);
        if (l.open == 0) { // прийшов зі старшої версії: що вже прожито, те записано без галасу
            for (Page g : Page.values()) if (g.ready(d)) l.open |= g.bit();
            for (Line s : Line.values()) if (s.step != null && s.step.in(d.path)) l.hear(s);
            if (d.level >= ShadowData.LV_REBEL || d.tamed) l.hear(Line.RESTLESS);
            if (d.level >= ShadowData.LV_LORD) l.hear(Line.LORD_GATE);
        }
        l.here = l.muse = 0;
        send(p, l);
    }

    private static void send(ServerPlayerEntity p, Data l) {
        ServerPlayNetworking.send(p, new Net.Chronicle(l.open, l.read, -1));
    }

    public static boolean open(ServerPlayerEntity p, Page g) {
        Data l = get(p);
        if (g.in(l.open)) return false;
        l.open |= g.bit();
        ServerPlayNetworking.send(p, new Net.Chronicle(l.open, l.read, g.ordinal()));
        return true;
    }

    /** Знайдена сторінка: якийсь із ще не прочитаних записів Зорі, Глода чи Тура. */
    public static boolean found(ServerPlayerEntity p) {
        Data l = get(p);
        List<Page> left = new ArrayList<>();
        for (Page g : Page.values()) if (g.part == Part.DIARY && !g.in(l.open)) left.add(g);
        if (left.isEmpty()) return false;
        // Щоденник читається від весни до зими, а чужі записки трапляються будь-коли
        Page g = p.getRandom().nextFloat() < 0.35f ? left.get(left.size() - 1) : left.get(0);
        open(p, g);
        say(p, left.size() == 1 ? Line.DIARY : Line.PAGE);
        return true;
    }

    static void read(ServerPlayerEntity p, int page) {
        Data l = get(p);
        if (page < 0 || page >= Page.values().length || !Page.values()[page].in(l.open)) return;
        l.read |= Page.values()[page].bit();
    }

    // ---- Голос ----

    /** Споглядання: не більше одного на півтори хвилини, інакше вперше вночі тінь виговорилась би за все життя. */
    private static void muse(ServerPlayerEntity p, Data l, Line s) {
        if (l.here >= l.muse && say(p, s)) l.muse = l.here + 20 * 90;
    }

    public static boolean say(ServerPlayerEntity p, Line s) {
        Data l = get(p);
        long now = p.getServerWorld().getServer().getTicks();
        if (s.once() ? l.heard(s) : now - l.saidAt[s.ordinal()] < s.rest) return false;
        if (s.once()) l.hear(s);
        l.saidAt[s.ordinal()] = now;
        // Варіанти йдуть по колу з випадкового місця, тому двічі поспіль те саме не звучить
        int turn = l.turn[s.ordinal()] == 0 ? 1 + p.getRandom().nextInt(s.variants) : l.turn[s.ordinal()] + 1;
        l.turn[s.ordinal()] = turn;
        ServerPlayNetworking.send(p, new Net.Voice(s.ordinal(), turn));
        return true;
    }

    static void back(ServerPlayerEntity p) {
        get(p).low = false;
        ShadowTasks.run(t -> {
            if (t < 30) return true;
            if (p.isAlive() && !p.isDisconnected()) say(p, Line.BACK);
            return false;
        });
    }

    /** Чужа тінь виходить із розлому: хто саме, чути з першого слова. */
    static void meet(ServerPlayerEntity p, RiftShade.Kind kind) {
        say(p, switch (kind) {
            case STALKER -> Line.YAR;
            case ARCHER -> Line.VILHA;
            case BRUTE -> Line.HLOD;
            case GUARDIAN -> Line.TUR;
        });
    }

    static void fell(ServerPlayerEntity p, RiftShade.Kind kind) {
        open(p, switch (kind) {
            case STALKER -> Page.YAR;
            case ARCHER -> Page.VILHA;
            case BRUTE -> Page.HLOD;
            case GUARDIAN -> Page.TUR;
        });
    }

    static void tick(ServerPlayerEntity p, ShadowData d) {
        Data l = get(p);
        l.here++;
        // Біда не чекає черги
        boolean low = p.getHealth() <= Math.min(6, p.getMaxHealth() * 0.3f);
        if (low && !l.low) say(p, Line.LOW);
        l.low = low;
        if (p.age % 20 != 7) return;
        for (Page g : Page.values()) if (!g.in(l.open) && g.ready(d)) open(p, g);
        if (l.here < 100) return;
        say(p, Line.HELLO);
        for (Line s : Line.values()) if (s.step != null && s.step.in(d.path)) say(p, s);
        if (d.has(ShadowData.RESTLESS)) say(p, Line.RESTLESS);
        if (d.level == ShadowData.LV_LORD && !Path.LORD.in(d.path)) say(p, Line.LORD_GATE);
        if (d.rift != null && d.rift.squaredDistanceTo(p) < 40 * 40) say(p, Line.RIFT_NEAR);
        if (d.fighting() || d.lord != null || d.rift != null && d.rift.wave() > 0) return; // у бою не до споглядань

        Vec3d at = p.getPos();
        l.still = l.stood.squaredDistanceTo(at) < 0.01 && !d.has(ShadowData.MEDITATE) && !p.isSleeping() ? l.still + 1 : 0;
        l.stood = at;
        if (l.still > 150) {
            l.still = 0;
            say(p, Line.IDLE);
        }
        if (p.isSleeping() && !l.slept) say(p, Line.SLEEP);
        l.slept = p.isSleeping();
        if (l.here < 20 * 40) return; // спершу хай обживеться
        ServerWorld w = p.getServerWorld();
        if (w.getRegistryKey() == World.NETHER) muse(p, l, Line.NETHER);
        else if (w.getRegistryKey() == World.END) muse(p, l, Line.END);
        else if (w.getRegistryKey() == World.OVERWORLD) {
            boolean sky = w.isSkyVisible(p.getBlockPos()), night = Rifts.night(w);
            if (night && sky) {
                muse(p, l, Line.NIGHT);
                if (d.level >= 10) muse(p, l, Line.RHYME);
                if (d.level >= 30) muse(p, l, Line.RHYME_MORE);
                if (w.getMoonPhase() == 0 && d.level >= 6) muse(p, l, Line.MOON);
            }
            if (w.isThundering() && sky) muse(p, l, Line.THUNDER);
            if (p.getY() > 190) muse(p, l, Line.HIGH);
            if (p.getY() < w.getBottomY() + 9) muse(p, l, Line.BEDROCK);
            if (w.getBiome(p.getBlockPos()).matchesKey(BiomeKeys.DEEP_DARK)) muse(p, l, Line.DEEP);
        }
        for (LivingEntity e : w.getEntitiesByClass(LivingEntity.class, p.getBoundingBox().expand(4), e -> e instanceof VillagerEntity || e instanceof TameableEntity t && p.getUuid().equals(t.getOwnerUuid()))) {
            if (e instanceof CatEntity) muse(p, l, Line.CAT);
            else if (e instanceof WolfEntity) muse(p, l, Line.DOG);
            else if (e instanceof VillagerEntity) muse(p, l, Line.VILLAGER);
        }
    }

    /** Чи близько саме той, хто щойно впав: сторінку відкриває свій, а не чужий бій. */
    static boolean near(ServerPlayerEntity p, Entity e) {
        return p != null && p.getWorld() == e.getWorld() && p.squaredDistanceTo(e) < 60 * 60;
    }
}
