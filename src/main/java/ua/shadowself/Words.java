package ua.shadowself;

import com.mojang.serialization.Codec;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.message.v1.ServerMessageEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.entity.Entity;
import net.minecraft.entity.ExperienceOrbEntity;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.mob.Monster;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.MutableText;
import net.minecraft.text.Text;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Слово тіні. Пишеш у чат «принеси» чи «чекай», і вона слухається; спитаєш, котра година, - відповість.
 * З рівнем розуміє більше, а з десятого її можна вчити власних слів: «гайда це скакун».
 */
public final class Words {
    /** Що вона вміє робити, з якого рівня й на які слова озивається: спершу українські, далі англійські. */
    public enum Word {
        HERE(1, "до мене|сюди|назад|ходи сюди|йди сюди|верніться|повернись|вернись|come|come here|here|come back|back"),
        WAIT(1, "чекай|стій|жди|зачекай|почекай|стоп|сиди|wait|stay|stop|hold"),
        SCOUT(1, "розвідай|розвідка|глянь|подивись|подивися|розвідай там|scout|look|look there"),
        FETCH(3, "принеси|збери|підбери|принеси все|збери все|візьми|fetch|bring|gather|pick up"),
        HIDE(3, "ховайся|сховай мене|сховайся|ховаємось|стань мною|темрява|hide|hide me"),
        FIND(5, ""),
        ARMOR(5, "броня|вдягни мене|захисти мене|обійми мене|armor|protect me"),
        POCKET(5, "кишеня|покажи кишеню|відкрий кишеню|pocket|open pocket"),
        WINGS(8, "крила|летімо|полетіли|лети|wings|fly|let's fly"),
        GUARD(12, "стережи|охороняй|вставай|прикрий|прикрий мене|guard|cover me|rise"),
        STRIKE(12, "бий|фас|взяти|атакуй|убий|рви|вперед|attack|kill|sic|get them|strike"),
        STEED(15, "кінь|скакун|коня|поїхали|кінь до мене|steed|horse|ride"),
        SEE(20, "нічого не бачу|я нічого не бачу|темно|посвіти|світи|i can't see|it's dark|light"),
        SHIELD(22, "щит|закрий мене|shield|block"),
        EYES(4, "дай очі|очі|дай мені очі|хочу бачити|дивись за мене|your eyes|give me eyes|night vision|eyes"),
        MAP(5, "покажи мапу|мапа|карта|покажи карту|що довкола|show me the map|map|show map"),
        SEW(10, "зший їх|зв'яжи їх|зший|зв'яжи|sew them|stitch them|tie them"),
        LEND(6, "допоможи йому|попрацюй за нього|попрацюй у нього|позич себе|побудь із ним|help him|work for him|stay with him"),
        GULP(11, "з'їж світло|погаси світло|проковтни світло|випльонь|випльовуй|eat the light|swallow the light|spit it out"),
        SCARE(10, "налякай його|налякай|бу|scare him|scare her|scare|boo"),
        BRIDGE(13, "міст|зроби міст|проклади міст|bridge|make a bridge"),
        RAIN(17, "злови дощ|злови погоду|злови сніг|злови туман|випусти дощ|випусти погоду|catch the rain|catch the weather|let it rain"),
        DOLL(23, "візьми на нитки|на нитки|обріж нитки|take the strings|cut the strings"),
        BORROW(19, "позич у завтра|дай сили в борг|позика|borrow from tomorrow|borrow"),
        FREEZE(38, "замри|зупини час|зупини мить|freeze|stop the time"),
        CREEPER(3, "засичи|засичи кріпером|шшш|hiss|hiss like a creeper"),
        WOLF(3, "завий|завий вовком|вий|howl|howl like a wolf"),
        CAT(3, "нявкни|нявкни котом|мяукни|meow"),
        VILLAGER(3, "загмикай|заговори селянином|поклич їх|hum|hum like a villager"),
        ZOMBIE(5, "застогни|застогни мерцем|прикинься мертвою|groan|groan like a zombie"),
        COW(3, "замукай|муу|moo"),
        SHEEP(3, "замекай|забекай|беее|baa"),
        PIG(3, "захрюкай|хрюкни|oink"),
        CHICKEN(3, "закудкудач|кудкудакни|cluck"),
        HORSE(5, "заіржи|іржи|neigh"),
        ENDERMAN(9, "заверещи ендерменом|закричи порожнечею|scream like an enderman"),
        PIGLIN(9, "зарохкай|зарохкай пігліном|snort"),
        GHAST(12, "заплач гастом|заквили|cry like a ghast"),
        WARDEN(25, "зареви|зареви варденом|рикни|roar"),
        // Розмова: рівня не питає
        HELLO(1, "привіт|вітаю|добрий день|добрий ранок|добрий вечір|хай|здоров|hello|hi|hey"),
        HOW(1, "як ти|як справи|що робиш|ти як|how are you|what are you doing"),
        WHO(1, "хто ти|ти хто|як тебе звати|who are you|what is your name|what's your name"),
        THANKS(1, "дякую|спасибі|дяка|молодець|розумниця|thanks|thank you|good job"),
        SORRY(1, "вибач|пробач|вибачай|sorry"),
        LOVE(1, "люблю тебе|я тебе люблю|ти найкраща|i love you|you're the best"),
        NIGHT(1, "добраніч|на добраніч|солодких снів|good night|goodnight"),
        AFRAID(1, "я боюсь|мені страшно|страшно|i'm scared|i am scared"),
        BORED(1, "нудно|що робити|мені нудно|що далі|i'm bored|what now|what next"),
        JOKE(1, "розкажи жарт|жарт|насміши мене|tell me a joke|joke"),
        TIME(1, "котра година|який час|скільки до ночі|скільки до ранку|what time is it|time"),
        HOME(1, "де дім|де ліжко|додому|де я живу|where is home|home"),
        WHERE(1, "де я|де ми|куди ми зайшли|where am i|where are we"),
        DANGER(1, "хто тут|є хтось|є хто|тут хтось є|хто поруч|who is here|is anyone here|anyone"),
        WITNESS(3, "що тут було|хто тут був|що тут сталося|хто це зробив|що трапилося|що тут трапилося|what happened here|who was here|what happened|who did this"),
        SHAPE(6, "перекинься|перетворись|перетворися|стань звіром|вдягни шкуру|перекинутися|shift|transform|turn into a beast"),
        DANCE(1, "танцюй|танцюймо|потанцюймо|танці|dance|let's dance"),
        QUIET(1, "мовчи|тихо|замовкни|be quiet|shut up"),
        LIST(1, "що ти вмієш|які слова ти знаєш|слова|допоможи|поможи|what can you do|words|help me");

        public final int level;
        private final List<String> says;

        Word(int level, String says) {
            this.level = level;
            this.says = says.isEmpty() ? List.of() : List.of(says.split("\\|"));
        }

        public String id() {
            return name().toLowerCase(Locale.ROOT);
        }

        /** Наказ, а не балачка. */
        boolean order() {
            return ordinal() < HELLO.ordinal();
        }

        Text name0() {
            return Text.translatable("word.shadowself." + id());
        }
    }

    private static final Map<String, Word> KNOWN = new HashMap<>();
    /** Назви зброї: перша основа, що збіглася, вирішує. */
    private static final Map<String, ShadowWeapon> ARMS = new LinkedHashMap<>();
    /** Що можна шукати словом: основа й предмет, який це означає для нюху. */
    private static final Map<String, Item> THINGS = new LinkedHashMap<>();
    /** Назви рухів: номер той самий, що й у client/Groove. */
    private static final Map<String, Integer> JIGS = new LinkedHashMap<>();
    private static final int LEARN = 10, MOST = 12;

    private static AttachmentType<Map<String, String>> taught;

    static {
        for (Word w : Word.values()) for (String s : w.says) KNOWN.put(s, w);
        String[][] arms = {{"меч", "sword"}, {"спис", "spear"}, {"кинджал", "dagger"}, {"кос", "scythe"}, {"лук", "bow"}, {"рукавиц", "кулак", "gauntlet", "fist"}, {"копй", "копь", "javelin"}, {"ланцюг", "серп", "chain", "kusarigama", "sickle"}};
        ShadowWeapon[] kinds = kinds();
        for (int i = 0; i < arms.length; i++) if (kinds[i] != null) for (String s : arms[i]) ARMS.put(s, kinds[i]);
        Object[][] things = {{"алмаз", Items.DIAMOND}, {"діамант", Items.DIAMOND}, {"diamond", Items.DIAMOND}, {"заліз", Items.RAW_IRON}, {"iron", Items.RAW_IRON}, {"золот", Items.RAW_GOLD}, {"gold", Items.RAW_GOLD},
                {"вугіл", Items.COAL}, {"coal", Items.COAL}, {"мід", Items.RAW_COPPER}, {"copper", Items.RAW_COPPER}, {"редстоун", Items.REDSTONE}, {"червон", Items.REDSTONE}, {"redstone", Items.REDSTONE},
                {"лазурит", Items.LAPIS_LAZULI}, {"lapis", Items.LAPIS_LAZULI}, {"смарагд", Items.EMERALD}, {"ізумруд", Items.EMERALD}, {"emerald", Items.EMERALD}, {"кварц", Items.QUARTZ}, {"quartz", Items.QUARTZ},
                {"незерит", Items.NETHERITE_SCRAP}, {"уламк", Items.NETHERITE_SCRAP}, {"netherite", Items.NETHERITE_SCRAP}, {"debris", Items.NETHERITE_SCRAP}, {"аметист", Items.AMETHYST_SHARD}, {"amethyst", Items.AMETHYST_SHARD},
                {"скрин", Items.CHEST}, {"сундук", Items.CHEST}, {"chest", Items.CHEST},
                {"павук", Items.SPIDER_EYE}, {"spider", Items.SPIDER_EYE}, {"кріпер", Items.GUNPOWDER}, {"крипер", Items.GUNPOWDER}, {"creeper", Items.GUNPOWDER}, {"зомбі", Items.ROTTEN_FLESH}, {"zombie", Items.ROTTEN_FLESH},
                {"скелет", Items.BONE}, {"кіст", Items.BONE}, {"skeleton", Items.BONE}, {"ендермен", Items.ENDER_PEARL}, {"enderman", Items.ENDER_PEARL}, {"коров", Items.BEEF}, {"cow", Items.BEEF}, {"свин", Items.PORKCHOP}, {"pig", Items.PORKCHOP},
                {"вівц", Items.MUTTON}, {"вівц", Items.MUTTON}, {"sheep", Items.MUTTON}, {"курк", Items.CHICKEN}, {"курей", Items.CHICKEN}, {"chicken", Items.CHICKEN}, {"крол", Items.RABBIT}, {"rabbit", Items.RABBIT}};
        for (Object[] t : things) THINGS.put((String) t[0], (Item) t[1]);
        String[] jigs = {"деб|дебни|зроби деб|dab", "шафл|shuffle", "каблук|каблучок|п'ята носок|griddy", "курча|танець курчати|каченята|chicken dance", "макарена|macarena", "поливалка|sprinkler", "черв'як|зроби черв'яка|worm", "т поза|т-поза|стань літерою т|t pose|t-pose", "щур|крутись щуром|дзиґа|rat|spin", "вайб|вайбуй|vibe", "розніжка|гопак|split", "стеля|підніми стелю|raise the roof", "фонк|phonk", "проводи|труна|танець із труною|coffin dance"};
        for (int i = 0; i < jigs.length; i++) for (String s : jigs[i].split("\\|")) JIGS.put(s, 22 + i);
    }

    private Words() {
    }

    /** Зброя в порядку списку слів. */
    private static ShadowWeapon[] kinds() {
        String[] ids = {"SWORD", "SPEAR", "DAGGER", "SCYTHE", "BOW", "GAUNTLETS", "JAVELIN", "CHAIN"};
        ShadowWeapon[] all = new ShadowWeapon[ids.length];
        for (int i = 0; i < ids.length; i++) for (ShadowWeapon w : ShadowWeapon.values()) if (w.name().equals(ids[i])) all[i] = w;
        return all;
    }

    static void init() {
        taught = AttachmentRegistry.create(ShadowSelf.id("words"), b -> b.persistent(Codec.unboundedMap(Codec.STRING, Codec.STRING)).copyOnDeath());
        ServerMessageEvents.ALLOW_CHAT_MESSAGE.register((message, sender, params) -> Memories.of(sender) != null || !hear(sender, message.getSignedContent()));
    }

    // ---- Слухає ----

    /** Повертає true, якщо решті чату цього бачити не треба: сказано саме до тіні або більше нікому й почути. */
    public static boolean hear(ServerPlayerEntity p, String raw) {
        if (Keeper.hear(p, raw)) return heard(p, raw, true);
        String ask = clean(raw);
        for (String who : new String[]{"хто з нас не справжній", "хто з нас", "who among us", "which of us"}) if (ask.equals(who) || ask.equals("тінь " + who) || ask.equals("shadow " + who)) {
            Impostor.propose(p);
            return false;
        }
        String s = clean(raw);
        boolean called = false;
        for (String name : new String[]{"тінь", "тінько", "shadow"}) if (s.startsWith(name + " ")) {
            s = s.substring(name.length() + 1).strip();
            called = true;
        }
        if (s.isEmpty() || s.length() > 60 || p.isSpectator() || !p.isAlive()) return false;
        ShadowData d = ShadowData.get(p);
        if (Carry.of(p) != null) {
            if (called || KNOWN.containsKey(s)) {
                reply(p, "spirit");
                return true;
            }
            return false;
        }
        boolean alone = called || p.getServer().getCurrentPlayerCount() < 2;
        if (Lent.away(p)) { // нікому відповісти
            if (!called && !KNOWN.containsKey(s)) return false;
            ShadowLogic.say(p, "lend_silent");
            return heard(p, raw, alone);
        }
        if (teach(p, d, s)) return heard(p, raw, alone);
        Map<String, String> mine = p.getAttachedOrElse(taught, Map.of());
        String meant = mine.getOrDefault(s, s);
        if (obey(p, d, meant)) return heard(p, raw, alone);
        if (!called) return false;
        reply(p, "unknown." + p.getRandom().nextInt(3));
        return heard(p, raw, true);
    }

    private static boolean heard(ServerPlayerEntity p, String raw, boolean alone) {
        if (!alone) return false; // «back» на сервері могли сказати й не їй: робить, але чат бачать усі
        p.sendMessage(Text.translatable("word.shadowself.said", raw.strip()).withColor(0x8E78B8), false);
        return true;
    }

    /** Малі літери, без розділових знаків і зайвих пробілів; ґ та апострофи не заважають. */
    private static String clean(String raw) {
        return raw.toLowerCase(Locale.ROOT).replace('’', '\'').replace('ʼ', '\'').replaceAll("[.,!?;:\"«»()]+", " ").replaceAll("\\s+", " ").strip();
    }

    /** «Гайда це скакун», «забудь гайда». */
    private static boolean teach(ServerPlayerEntity p, ShadowData d, String s) {
        Map<String, String> mine = new HashMap<>(p.getAttachedOrElse(taught, Map.of()));
        for (String no : new String[]{"забудь ", "forget "}) if (s.startsWith(no)) {
            if (mine.remove(s.substring(no.length())) == null) return false;
            p.setAttached(taught, mine);
            reply(p, "forgot", s.substring(no.length()));
            return true;
        }
        for (String is : new String[]{" це ", " означає ", " means "}) {
            int at = s.indexOf(is);
            if (at < 1) continue;
            String name = s.substring(0, at).strip(), what = s.substring(at + is.length()).strip();
            if (name.length() > 24 || !means(what) || means(name)) return false; // звичайна розмова, а не наука
            if (d.level < LEARN) {
                reply(p, "small", LEARN);
                return true;
            }
            if (mine.size() >= MOST && !mine.containsKey(name)) {
                reply(p, "full", MOST);
                return true;
            }
            mine.put(name, what);
            p.setAttached(taught, mine);
            reply(p, "learnt", name, what);
            ShadowLogic.sound(p, ModSounds.COMBO, 1.2f);
            Path.done(p, Path.WORDS);
            return true;
        }
        return false;
    }

    private static boolean means(String s) {
        return KNOWN.containsKey(s) || JIGS.containsKey(s) || arm(s) != null || thing(s) != null;
    }

    private static ShadowWeapon arm(String s) {
        if (s.contains(" ") && !s.startsWith("дай ") && !s.startsWith("стань ") && !s.startsWith("give me ")) return null;
        String last = s.substring(s.lastIndexOf(' ') + 1);
        for (Map.Entry<String, ShadowWeapon> e : ARMS.entrySet()) if (last.startsWith(e.getKey()) && last.length() <= e.getKey().length() + 3) return e.getValue();
        return null;
    }

    private static Item thing(String s) {
        for (String ask : new String[]{"шукай ", "знайди ", "де ", "пошукай ", "find ", "where is ", "where are ", "seek "}) {
            if (!s.startsWith(ask)) continue;
            String rest = s.substring(ask.length());
            for (Map.Entry<String, Item> e : THINGS.entrySet()) if (rest.startsWith(e.getKey()) && rest.length() <= e.getKey().length() + 6) return e.getValue();
        }
        return null;
    }

    // ---- Робить ----

    private static boolean obey(ServerPlayerEntity p, ShadowData d, String s) {
        ShadowWeapon arm = arm(s);
        if (arm != null) {
            if (d.level < arm.level) return small(p, arm.level);
            if (d.weapon != arm.ordinal()) ShadowLogic.action(p, Net.WEAPON + arm.ordinal());
            return done(p, true, null);
        }
        Item what = thing(s);
        if (what != null) {
            if (d.level < Word.FIND.level) return small(p, Word.FIND.level);
            return done(p, true, find(p, d, what));
        }
        Integer jig = JIGS.get(s);
        if (jig != null) {
            boolean ok = Music.jig(p, d, jig);
            return done(p, false, t(ok ? "jig." + p.getRandom().nextInt(3) : "dance.none"));
        }
        Word w = KNOWN.get(s);
        if (w == null) return false;
        if (d.level < w.level) return small(p, w.level);
        return done(p, w.order(), run(p, d, w));
    }

    private static boolean small(ServerPlayerEntity p, int level) {
        reply(p, "small", level);
        return true;
    }

    /** answer null - діло говорить саме за себе. */
    private static boolean done(ServerPlayerEntity p, boolean order, MutableText answer) {
        if (answer != null) say(p, answer);
        if (order) Path.done(p, Path.WORDS);
        Lore.open(p, Lore.Page.WORDS);
        return true;
    }

    private static MutableText run(ServerPlayerEntity p, ShadowData d, Word w) {
        ServerWorld world = p.getServerWorld();
        switch (w) {
            case HERE -> {
                boolean any = false;
                for (ShadowEntity e : d.shadows) if (e.mode == ShadowEntity.Mode.SCOUT) {
                    e.mode = ShadowEntity.Mode.RETURN;
                    any = true;
                }
                any |= d.pack.back(p, d);
                any |= Kennel.whistle(p, false);
                return any ? null : t("here.none." + p.getRandom().nextInt(2));
            }
            case WAIT -> {
                boolean any = d.pack.stay(p, d);
                any |= Kennel.whistle(p, true);
                return any ? null : t("wait.none." + p.getRandom().nextInt(2));
            }
            case SCOUT -> Skills.use(p, Skill.SCOUT);
            case FETCH -> {
                int n = fetch(p, d);
                return n < 0 ? t("tired") : n == 0 ? t("fetch.none") : t("fetch." + p.getRandom().nextInt(2), n);
            }
            case HIDE -> {
                if (!d.has(ShadowData.FORM)) ShadowLogic.action(p, Net.FORM);
            }
            case ARMOR -> {
                if (!d.has(ShadowData.ARMOR)) ShadowLogic.action(p, Net.ARMOR);
            }
            case POCKET -> ShadowLogic.action(p, Net.POCKET);
            case WINGS -> {
                if (!d.has(ShadowData.WINGS)) ShadowLogic.action(p, Net.WINGS);
            }
            case EYES -> {
                if (!d.has(ShadowData.SIGHT)) ShadowLogic.action(p, Net.SIGHT);
            }
            case SHIELD -> {
                if (!d.has(ShadowData.SHIELD)) ShadowLogic.action(p, Net.SHIELD);
            }
            case GUARD -> Skills.use(p, Skill.GUARD);
            case STRIKE -> {
                LivingEntity t = ShadowLogic.lookTarget(p, p, 26);
                boolean dog = Kennel.sic(p, t);
                if (d.pack.size(d) > 0 || !dog) d.pack.hunt(p, d);
            }
            case STEED -> {
                if (d.steed == null) ShadowLogic.action(p, Net.STEED);
            }
            case MAP -> {
                if (Relief.of(p) == null && !Relief.use(p, d)) return t("map.none");
            }
            case SEW -> {
                LivingEntity t = ShadowLogic.lookTarget(p, p, 12 + d.level * 0.5);
                if (t == null) return t("sew.none");
                if (Seam.knots(p) == 0) Seam.sew(p, d);
                for (LivingEntity e : ShadowLogic.enemies(p, t.getPos(), 12)) if (e != t) Seam.join(p, d, e);
                if (Seam.knots(p) < 2) return t("sew.one");
            }
            case LEND -> Lent.lend(p, d);
            case GULP -> Gulp.use(p, d);
            case SCARE -> Skills.use(p, Skill.DREAM);
            case BRIDGE -> Skills.use(p, Skill.SPAN);
            case RAIN -> Skills.use(p, Skill.WEATHER);
            case DOLL -> Skills.use(p, Skill.PUPPET);
            case FREEZE -> Skills.use(p, Skill.STILL);
            case BORROW -> Debt.use(p, d);
            case CREEPER, WOLF, CAT, VILLAGER, ZOMBIE, COW, SHEEP, PIG, CHICKEN, HORSE, ENDERMAN, PIGLIN, GHAST, WARDEN -> {
                Echoes.Voice v = Echoes.Voice.valueOf(w.name());
                if (!v.in(Echoes.known(p))) return t("voice.none", v.who.getName());
                Echoes.speak(p, v.ordinal());
            }
            case SEE -> {
                if (!d.spend(20)) return t("tired");
                p.addStatusEffect(new StatusEffectInstance(StatusEffects.NIGHT_VISION, 20 * 60, 0, true, false, true));
                return t("see");
            }
            case HELLO -> {
                long time = world.getTimeOfDay() % 24000;
                return t("hello." + (time > 12500 && time < 23500 ? "night" : p.getRandom().nextInt(3)));
            }
            case HOW -> {
                float full = d.energy / d.maxEnergy();
                return p.getHealth() < p.getMaxHealth() * 0.4f ? t("how.hurt") : full < 0.3f ? t("how.empty") : ShadowLogic.isDark(p) ? t("how.dark") : t("how." + p.getRandom().nextInt(3));
            }
            case TIME -> {
                long time = world.getTimeOfDay() % 24000;
                boolean day = time < 12500 || time > 23500;
                int left = (int) Math.max(1, ((day ? 12500 : 23500) - (time > 23500 ? time - 24000 : time)) / 1200);
                return t(day ? "time.day" : "time.night", left);
            }
            case HOME -> {
                BlockPos bed = p.getSpawnPointPosition();
                if (bed == null || p.getSpawnPointDimension() != world.getRegistryKey()) return t("home.none");
                trail(p, Vec3d.ofBottomCenter(bed));
                return t("home", side(p, Vec3d.ofBottomCenter(bed)), (int) Math.sqrt(bed.getSquaredDistance(p.getPos())));
            }
            case WHERE -> {
                Text biome = Text.translatable(net.minecraft.util.Util.createTranslationKey("biome", world.getBiome(p.getBlockPos()).getKey().map(k -> k.getValue()).orElse(null)));
                return Abyss.within(p) ? t("where.abyss") : t("where", biome, p.getBlockPos().toShortString());
            }
            case DANGER -> {
                List<MobEntity> foes = world.getEntitiesByClass(MobEntity.class, p.getBoundingBox().expand(14 + d.level * 0.4, 8, 14 + d.level * 0.4), e -> e instanceof Monster && e.isAlive());
                if (foes.isEmpty()) return t("danger.none");
                foes.sort(java.util.Comparator.comparingDouble(p::squaredDistanceTo));
                foes.stream().limit(6).forEach(e -> e.addStatusEffect(new StatusEffectInstance(StatusEffects.GLOWING, 60, 0, false, false)));
                return t("danger", foes.size(), foes.get(0).getType().getName(), side(p, foes.get(0).getPos()));
            }
            case BORED -> {
                Path next = null;
                for (Path s : Path.values()) if (next == null && !s.in(d) && !s.extra() && !s.grows() && s.level <= d.level) next = s;
                return next == null ? t("bored.all") : t("bored", next.title());
            }
            case JOKE -> {
                return t("joke." + p.getRandom().nextInt(6));
            }
            case WHO -> {
                return t(d.tamed ? "who.tamed" : "who." + (d.level >= ShadowData.LV_PREDATOR ? "old" : "young"));
            }
            case QUIET -> {
                return t("quiet");
            }
            case WITNESS -> {
                return Witness.show(p, true) > 0 ? t("witness") : null;
            }
            case SHAPE -> {
                Morph.toggle(p, d);
                return null;
            }
            case DANCE -> {
                if (Music.hears(p)) Music.join(p, d);
                else if (!Music.jig(p, d, JIGS.values().stream().skip(p.getRandom().nextInt(JIGS.size())).findFirst().orElse(0))) return t("dance.none");
                return t(Music.hears(p) ? "dance" : "dance.hum");
            }
            case LIST -> list(p, d);
            default -> {
                return t(w.id() + "." + p.getRandom().nextInt(2));
            }
        }
        return null;
    }

    private static void list(ServerPlayerEntity p, ShadowData d) {
        MutableText know = Text.empty();
        int n = 0, next = 99;
        for (Word w : Word.values()) {
            if (!w.order()) continue;
            if (w.level > d.level) {
                next = Math.min(next, w.level);
                continue;
            }
            if (n++ > 0) know.append(", ");
            know.append(w.name0());
        }
        p.sendMessage(Text.translatable("word.shadowself.list", know).withColor(ShadowSelf.VIOLET), false);
        p.sendMessage(Text.translatable("word.shadowself.list.talk").withColor(0x9F8CC4), false);
        if (next < 99) p.sendMessage(Text.translatable("word.shadowself.list.next", next).withColor(0x9F8CC4), false);
        Map<String, String> mine = p.getAttachedOrElse(taught, Map.of());
        if (!mine.isEmpty()) {
            List<String> all = new ArrayList<>();
            mine.forEach((a, b) -> all.add(a + " = " + b));
            p.sendMessage(Text.translatable("word.shadowself.list.mine", String.join(", ", all)).withColor(ShadowSelf.TEAL), false);
        } else if (d.level >= LEARN) p.sendMessage(Text.translatable("word.shadowself.list.teach").withColor(0x9F8CC4), false);
    }

    /** Усе, що лежить довкола, стікає до ніг. Повертає, скільки речей рушило; -1 - не стало сил. */
    private static int fetch(ServerPlayerEntity p, ShadowData d) {
        double far = 9 + d.level * 0.3;
        List<Entity> all = p.getServerWorld().getOtherEntities(p, p.getBoundingBox().expand(far, far * 0.6, far), e -> e instanceof ItemEntity || e instanceof ExperienceOrbEntity);
        int n = 0;
        for (Entity e : all) if (e instanceof ItemEntity) n++;
        if (n == 0) return 0;
        if (!d.spend(12)) return -1;
        int k = 0;
        for (Entity e : all) {
            if (k++ < 14) ShadowLogic.puddle(e, 0.5f, 16);
            Vec3d at = p.getPos().add(Vec3d.fromPolar(0, p.getRandom().nextFloat() * 360).multiply(0.7)).add(0, 0.2, 0);
            Skills.after(p, 4 + Math.min(12, k / 2), () -> {
                if (e.isRemoved() || !p.isAlive()) return;
                e.requestTeleport(at.x, at.y, at.z);
                e.setVelocity(0, 0.16, 0);
                e.velocityModified = true;
                if (e instanceof ItemEntity i) i.resetPickupDelay();
            });
        }
        Skills.after(p, 4, () -> ShadowLogic.puddle(p, 1.5f, 26));
        ShadowLogic.sound(p, ModSounds.FLOW_IN, 1.1f);
        return n;
    }

    /** Нюх на слово: те саме чуття, що й у розвідки, та лише до найближчого. */
    private static MutableText find(ServerPlayerEntity p, ShadowData d, Item what) {
        Scent s = Scent.of(new ItemStack(what));
        if (s == null) return t("find.none");
        if (!d.spend(25)) return t("tired");
        int far = 12 + d.level / 3;
        Vec3d at = null;
        if (s.blocks != null) {
            BlockPos b = s.find(p.getServerWorld(), p.getBlockPos(), far, Math.min(12, far / 2));
            if (b != null) {
                at = Vec3d.ofCenter(b);
                List<Net.Mark> marks = new ArrayList<>();
                for (BlockPos q : s.vein(p.getServerWorld(), b)) marks.add(new Net.Mark(q, s.color(p.getServerWorld().getBlockState(q))));
                ServerPlayNetworking.send(p, new Net.Marks(marks));
            }
        } else {
            Entity e = s.find(p.getServerWorld(), p, far * 2);
            if (e instanceof LivingEntity l) {
                at = e.getPos();
                l.addStatusEffect(new StatusEffectInstance(StatusEffects.GLOWING, 120, 0, false, false));
            }
        }
        if (at == null) return t("find.none");
        trail(p, at);
        int up = MathHelper.floor(at.y - p.getY()), flat = (int) Math.round(at.subtract(p.getPos()).horizontalLength());
        return up < -2 ? t("find.down", side(p, at), flat, -up) : up > 2 ? t("find.up", side(p, at), flat, up) : t("find", side(p, at), flat);
    }

    /** Кілька крапель течуть туди, куди треба. */
    private static void trail(ServerPlayerEntity p, Vec3d to) {
        Vec3d from = p.getPos().add(0, 0.3, 0), way = to.subtract(from).normalize();
        ShadowTasks.run(t -> {
            if (p.isRemoved() || t > 30) return false;
            Vec3d at = from.add(way.multiply(0.8 + t * 0.45));
            p.getServerWorld().spawnParticles(p, ModParticles.SPARK, true, at.x, at.y, at.z, 3, 0.05, 0.05, 0.05, 0);
            p.getServerWorld().spawnParticles(p, ModParticles.WISP, true, at.x, at.y, at.z, 1, 0.05, 0.05, 0.05, 0);
            return true;
        });
    }

    /** Де це відносно погляду: попереду, праворуч, ліворуч, за спиною. */
    static Text side(ServerPlayerEntity p, Vec3d at) {
        double yaw = Math.toDegrees(Math.atan2(-(at.x - p.getX()), at.z - p.getZ()));
        float off = MathHelper.wrapDegrees((float) yaw - p.getYaw());
        return Text.translatable("word.shadowself.side." + (Math.abs(off) < 40 ? "front" : Math.abs(off) > 140 ? "back" : off > 0 ? "right" : "left"));
    }

    // ---- Відповідає ----

    private static MutableText t(String key, Object... args) {
        return Text.translatable("word.shadowself.re." + key, args);
    }

    private static void reply(ServerPlayerEntity p, String key, Object... args) {
        say(p, t(key, args));
    }

    /** Сказати щось своїм голосом саме цими словами. */
    static void say(ServerPlayerEntity p, Text words) {
        ServerPlayNetworking.send(p, new Net.Reply(words, 0));
    }
}
