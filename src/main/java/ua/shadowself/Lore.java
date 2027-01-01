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
        ABYSS, ORDER, ECHO, DIARY, BOTTOM, LIFE,
        /** Про самого гравця: сторінки цієї частини пише {@link Saga}. */
        MINE;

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
        KEPT_YAR(Part.BOTTOM), KEPT_VILHA(Part.BOTTOM), KEPT_HLOD(Part.BOTTOM), KEPT_TUR(Part.BOTTOM), KEPT_VERES(Part.BOTTOM), FIRST(Part.BOTTOM), SHORE(Part.BOTTOM),
        BEAST_DEER(Part.LIFE), BEAST_FOX(Part.LIFE), BEAST_CRANE(Part.LIFE), BEAST_JELLY(Part.LIFE), BEAST_MOTH(Part.LIFE), BEAST_WHALE(Part.LIFE),
        LAIR(Part.LIFE), DEPTH(Part.LIFE), HOME(Part.LIFE),
        ECLIPSE(Part.ABYSS), FAIR(Part.BOTTOM), CHORES(Part.ORDER), HOUNDS(Part.LIFE), EEL(Part.LIFE), CAROUSEL(Part.BOTTOM), PUP(Part.LIFE), LOST(Part.LIFE), REALMS(Part.LIFE),
        CARRY(Part.ABYSS), WORDS(Part.ABYSS), ODD(Part.LIFE), DREAM(Part.ABYSS), ANGLE(Part.LIFE),
        CANVAS(Part.LIFE), WITNESS(Part.ABYSS), GUEST(Part.ABYSS), DANCE(Part.LIFE),
        NAIL(Part.LIFE), SEAM(Part.LIFE), RELIEF(Part.ABYSS), VOICE(Part.ABYSS), LENT(Part.ABYSS), CHESS(Part.BOTTOM), GULP(Part.ABYSS), FRUIT(Part.LIFE),
        SPAN(Part.ABYSS), PUPPET(Part.ABYSS), SKY(Part.ABYSS), NIGHTMARE(Part.LIFE), STILL(Part.ABYSS), STAR(Part.LIFE), TRAIN(Part.LIFE), UNDER(Part.LIFE), GOSSIP(Part.LIFE), STRANGER(Part.LIFE),
        MASTER(Part.ABYSS), PALSY(Part.LIFE), DEBT(Part.ABYSS), HIDE(Part.LIFE),
        SIGHT(Part.ABYSS), DREAD(Part.LIFE), GRUDGE(Part.LIFE), HOLLOW(Part.LIFE),
        MERCY(Part.LIFE), BLIND(Part.LIFE), LURE(Part.LIFE), CHANGELING(Part.LIFE), SWARM(Part.LIFE), SNAIL(Part.LIFE), STALKER(Part.LIFE),
        DUET(Part.ABYSS), COMMUNE(Part.LIFE), IMPOSTOR(Part.ABYSS), KEEPER(Part.ABYSS),
        FEUD(Part.LIFE), TRACKER(Part.LIFE), BROOD(Part.LIFE), VEILED(Part.LIFE), SIEGE(Part.LIFE), HUSH(Part.LIFE), BURDEN(Part.LIFE), BOUT(Part.LIFE), RIME(Part.LIFE), STRAW(Part.LIFE), DICE(Part.LIFE), BROLLY(Part.LIFE), WHISTLE(Part.LIFE), RECKONER(Part.LIFE), LIMNER(Part.LIFE), LUNE(Part.LIFE), UPRAIN(Part.LIFE), NAMELESS(Part.LIFE), BALLOON(Part.LIFE), STILTER(Part.LIFE), GLOAM(Part.LIFE), VANE(Part.LIFE), DIVER(Part.LIFE), ISLE(Part.LIFE), TWAIN(Part.LIFE), SMITHY(Part.LIFE), SQUALL(Part.LIFE), CURATOR(Part.LIFE), TUG(Part.LIFE);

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
            return Text.translatable(this == ECLIPSE || this == FAIR || this == CHORES || this == HOUNDS || this == EEL || this == CAROUSEL || this == PUP || this == LOST || this == REALMS || ordinal() >= CARRY.ordinal() ? "lore.shadowself.hint." + id() : part == Part.DIARY ? "lore.shadowself.hint.page" : part == Part.BOTTOM ? "lore.shadowself.hint.abyss" : part == Part.LIFE ? "lore.shadowself.hint." + id() : "lore.shadowself.hint.foe");
        }

        /** Лише для перших шістдесяти чотирьох; решта живе в другому числі. */
        public boolean in(long bits) {
            return ordinal() < 64 && (bits >> ordinal() & 1) != 0;
        }

        public boolean in(long bits, long more) {
            return ordinal() < 64 ? in(bits) : (more >> ordinal() - 64 & 1) != 0;
        }

        public boolean open(Data l) {
            return in(l.open, l.openMore);
        }

        private long bit() {
            return 1L << (ordinal() & 63);
        }

        private void write(Data l) {
            if (ordinal() < 64) l.open |= bit();
            else l.openMore |= bit();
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
        ME, REBEL, VERES, YAR, VILHA, HLOD, TUR, ZORYA, BOY, FIRST,
        /** Ті, хто торгує на ярмарку загублених. */
        TAILOR, LAMPLIGHTER, CLOCKMAKER, FISHER, PEDLAR, READER, COOK, TOYMAKER, STRONGMAN, THIMBLE, SHOOTER, BOOKIE, SEER,
        /** Загублена тінь на дикому острові. */
        LOST;

        /** Голос зі спогаду чи з дна, а не з бою. */
        public boolean warm() {
            return ordinal() >= ZORYA.ordinal();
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
        FIRST_WAKE(Who.FIRST), FIRST_2(Who.FIRST), FIRST_3(Who.FIRST), BEHIND_ME(3, 20 * 5), FIRST_WHY(Who.FIRST), WE_ARE(1, 20 * 60), FIRST_QUIET(Who.FIRST),
        DONT(3, 20 * 20), FOX, CRANE, JELLY, MOTHS, LAIR, DEPTH, HOME(Who.ZORYA, 5, 20 * 60), HOPS(Who.ZORYA, 3, 20 * 120), GIFT(Who.ZORYA, 4, 20 * 10), LITTLE(Who.ZORYA, 5, 20 * 6),
        SAGA, ECLIPSE_EVE(1, 20 * 60 * 20), ECLIPSE(3, 20 * 60 * 20), LET_GO(3, 20 * 60), CANDLE, CHORES(4, 20 * 60), FAIR(3, 20 * 60 * 18), HUSHED(1, 20 * 60), CAT_NEW, YESTERDAY(2, 20 * 60),
        TAILOR(Who.TAILOR, 5, 20 * 5), LAMPLIGHTER(Who.LAMPLIGHTER, 5, 20 * 5), CLOCKMAKER(Who.CLOCKMAKER, 5, 20 * 5), FISHER(Who.FISHER, 5, 20 * 5), PEDLAR(Who.PEDLAR, 5, 20 * 5), READER(Who.READER, 5, 20 * 5),
        HOUNDS(3, 20 * 60 * 3), EEL(3, 20 * 60 * 3), CAROUSEL, WHEEL, PARADE(2, 20 * 60 * 3), FIREWORK(2, 20 * 60 * 3), DANCE(2, 20 * 60), RACE(2, 20 * 60),
        COOK(Who.COOK, 5, 20 * 5), TOYMAKER(Who.TOYMAKER, 5, 20 * 5), STRONGMAN(Who.STRONGMAN, 5, 20 * 4), THIMBLE(Who.THIMBLE, 5, 20 * 4), SHOOTER(Who.SHOOTER, 5, 20 * 4), BOOKIE(Who.BOOKIE, 5, 20 * 4),
        SEER(Who.SEER, 3, 20 * 6), FORTUNE(Who.SEER, 8, 20),
        PUP_HEARD(1, 20 * 60), FETCH, NOSE, GROWL(3, 20 * 60 * 4), GROWN, RAID(3, 20 * 60), CHIME,
        ASK_BLOOM(Who.LOST, 2, 20), ASK_LIGHT(Who.LOST, 2, 20), ASK_SONG(Who.LOST, 2, 20), ASK_DOG(Who.LOST, 2, 20), ASK_SIT(Who.LOST, 2, 20), ASK_SEEK(Who.LOST, 2, 20), ASK_MIRROR(Who.LOST, 2, 20),
        SIT_TALK(Who.LOST, 4, 20), SEEK_FOUND(Who.LOST, 3, 20), LOST_THANKS(Who.LOST, 6, 20),
        GLIMPSE, GLIMPSE_END(3, 20 * 60), REALM_ICE, REALM_BLOOM, REALM_ASH,
        TALK, CARRY(3, 20), CARRIED(3, 20), ODD(3, 20 * 60 * 5), ODD_DONE(3, 20), DREAM(3, 20), DREAMT(4, 20), NIGHTMARE(3, 20), ANGLE, ALL_FISH, HAND(2, 20),
        CANVAS, COLORS(4, 20 * 60), WITNESS(3, 20 * 60), QUIET(3, 20 * 10), GUEST, GUEST_BYE, SONG(4, 20 * 60 * 4), TOGETHER(2, 20 * 60 * 2), MASK(4, 20 * 60 * 3),
        NAIL(3, 20 * 60 * 4), SEAM(3, 20 * 60 * 4), RELIEF(3, 20 * 60 * 5), VOICE(4, 20 * 60 * 3), CHESS(3, 20 * 30), GULP(3, 20 * 60 * 2), FRUIT(4, 20 * 60 * 3), FRUIT_ODD(3, 20 * 30),
        STAR(3, 20 * 60), TRAIN(3, 20 * 60), SCARE(4, 20 * 90), SOOTHED(3, 20), UNDER(3, 20 * 60), GOSSIP(3, 20 * 60), STRANGER(3, 20 * 60), STILL(3, 20 * 60 * 3),
        MASTER(3, 20 * 60 * 4), PALSY(3, 20 * 60), DEBT(3, 20 * 60), HIDE(3, 20 * 60),
        SIGHT(3, 20 * 60 * 5), DREAD(3, 20 * 60), MERCY(3, 20 * 60), GRUDGE(3, 20 * 60), GRUDGE_DEAD(3, 20 * 60), HOLLOW(3, 20 * 60),
        BLIND(3, 20 * 60), KNEELS(2, 20 * 20), PARDON(3, 20 * 20), PAL(3, 20 * 20), PAL_EVEN, PAL_FALLEN(2, 20 * 20), LURE(3, 20 * 60), CHANGELING(3, 20 * 60), SWARM(3, 20 * 60), SNAIL(3, 20 * 60), STEPS(3, 20 * 40), STALKER(4, 20 * 60), STALKER_DEAD,
        HALL(3, 20 * 60 * 2), FEUD(3, 20 * 60), TRACKER(3, 20 * 60), BROOD(3, 20 * 60), VEILED(3, 20 * 60), SIEGE(3, 20 * 60), HUSH(3, 20 * 60), BURDEN(3, 20 * 60), BOUT(3, 20 * 60), RIME(3, 20 * 60), STRAW(3, 20 * 60), DICE(3, 20 * 60), BROLLY(3, 20 * 60), WHISTLE(3, 20 * 60), RECKONER(3, 20 * 60), LIMNER(3, 20 * 60), LUNE(3, 20 * 60), UPRAIN(3, 20 * 60), NAMELESS(3, 20 * 60), BALLOON(3, 20 * 60), STILTER(3, 20 * 60), GLOAM(3, 20 * 60), VANE(3, 20 * 60), DIVER(3, 20 * 60), ISLE(3, 20 * 60), TWAIN(3, 20 * 60), SMITHY(3, 20 * 60), SQUALL(3, 20 * 60), CURATOR(3, 20 * 60), TUG(3, 20 * 60);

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

        Line(Who who, int variants, int rest) {
            this(who, null, variants, rest);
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
                Codec.LONG.optionalFieldOf("said_more", 0L).forGetter(d -> d.more),
                Codec.LONG.optionalFieldOf("said_last", 0L).forGetter(d -> d.last),
                Codec.LONG.optionalFieldOf("open_more", 0L).forGetter(d -> d.openMore),
                Codec.LONG.optionalFieldOf("read_more", 0L).forGetter(d -> d.readMore)
        ).apply(i, Data::new));

        /** said - сказані репліки по біту, more - від шістдесят четвертої, last - від сто двадцять восьмої. */
        public long open, read, said, more, last;
        /** Сторінки від шістдесят четвертої. */
        public long openMore, readMore;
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

        private Data(long open, long read, long said, long well, long more, long last, long openMore, long readMore) {
            this();
            this.open = open;
            this.read = read;
            this.said = said;
            this.well = well;
            this.more = more;
            this.last = last;
            this.openMore = openMore;
            this.readMore = readMore;
        }

        public boolean heard(Line s) {
            return ((s.ordinal() < 64 ? said : s.ordinal() < 128 ? more : last) >> s.ordinal() & 1) != 0;
        }

        public void hear(Line s) {
            if (s.ordinal() < 64) said |= 1L << s.ordinal();
            else if (s.ordinal() < 128) more |= 1L << s.ordinal();
            else last |= 1L << s.ordinal();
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
            for (Page g : Page.values()) if (g.ready(d)) g.write(l);
            for (Line s : Line.values()) if (s.step != null && s.step.in(d.path)) l.hear(s);
            if (d.level >= ShadowData.LV_REBEL || d.tamed) l.hear(Line.RESTLESS);
            if (d.level >= ShadowData.LV_LORD) l.hear(Line.LORD_GATE);
        }
        l.here = l.muse = 0;
        send(p, l);
    }

    /** Для перевірки: сказати грі, які сторінки щойно відкрито навпростець. */
    public static void test(ServerPlayerEntity p) {
        send(p, get(p));
    }

    private static void send(ServerPlayerEntity p, Data l) {
        ServerPlayNetworking.send(p, new Net.Chronicle(l.open, l.openMore, l.read, l.readMore, -1));
    }

    public static boolean open(ServerPlayerEntity p, Page g) {
        Data l = get(p);
        if (g.open(l)) return false;
        g.write(l);
        ServerPlayNetworking.send(p, new Net.Chronicle(l.open, l.openMore, l.read, l.readMore, g.ordinal()));
        return true;
    }

    /** Знайдена сторінка: якийсь із ще не прочитаних записів Зорі, Глода чи Тура. */
    public static boolean found(ServerPlayerEntity p) {
        Data l = get(p);
        List<Page> left = new ArrayList<>();
        for (Page g : Page.values()) if (g.part == Part.DIARY && !g.open(l)) left.add(g);
        if (left.isEmpty()) return false;
        // Щоденник читається від весни до зими, а чужі записки трапляються будь-коли
        Page g = p.getRandom().nextFloat() < 0.35f ? left.get(left.size() - 1) : left.get(0);
        open(p, g);
        say(p, left.size() == 1 ? Line.DIARY : Line.PAGE);
        return true;
    }

    static void read(ServerPlayerEntity p, int page) {
        Data l = get(p);
        if (page < 0 || page >= Page.values().length || !Page.values()[page].open(l)) return;
        if (page < 64) l.read |= Page.values()[page].bit();
        else l.readMore |= Page.values()[page].bit();
    }

    // ---- Голос ----

    /** Споглядання: не більше одного на півтори хвилини, інакше вперше вночі тінь виговорилась би за все життя. */
    private static void muse(ServerPlayerEntity p, Data l, Line s) {
        if (Carry.of(p) == null && l.here >= l.muse && say(p, s)) l.muse = l.here + 20 * 90;
    }

    public static boolean say(ServerPlayerEntity p, Line s) {
        Data l = get(p);
        long now = p.getServerWorld().getServer().getTicks();
        if (FairGames.playing(p)) return false;
        if (s.once() ? l.heard(s) : now - l.saidAt[s.ordinal()] < s.rest) return false;
        if (s.once()) l.hear(s);
        l.saidAt[s.ordinal()] = now;
        // Варіанти йдуть по колу з випадкового місця, тому двічі поспіль те саме не звучить
        int turn = l.turn[s.ordinal()] == 0 ? 1 + p.getRandom().nextInt(s.variants) : l.turn[s.ordinal()] + 1;
        l.turn[s.ordinal()] = turn;
        ServerPlayNetworking.send(p, new Net.Voice(s.ordinal(), turn));
        return true;
    }

    /** Для перевірки: усі репліки відпочили й можуть прозвучати знову. */
    public static void rested(ServerPlayerEntity p) {
        java.util.Arrays.fill(get(p).saidAt, -1_000_000);
    }

    /** Для перевірки: чи тінь уже налякана й коли казала про це востаннє. */
    public static String fear(ServerPlayerEntity p) {
        Data l = get(p);
        return "health " + p.getHealth() + " of " + p.getMaxHealth() + ", low " + l.low + ", said " + (p.getServer().getTicks() - l.saidAt[Line.LOW.ordinal()]) + " ticks ago";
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
        for (Page g : Page.values()) if (!g.open(l) && g.ready(d)) open(p, g);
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
            if (d.level >= 2) muse(p, l, Line.TALK);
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
