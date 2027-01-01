package ua.shadowself;

import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.advancement.AdvancementEntry;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.CustomModelDataComponent;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.MutableText;
import net.minecraft.text.Text;

/**
 * Шлях тіні: кроки, що ведуть від першої розвідки до кінця гри. Кожен крок - звичайне досягнення гри
 * (data/shadowself/advancement/path, їх пише tools/path.py просто з цього списку), тож прогрес зберігає сама гра.
 * Порядок тут - це порядок підказок.
 */
public enum Path {
    AWAKE("item/shadow_essence", 1, null, "key.shadowself.menu"),
    SCOUT("gui/scout", 1, AWAKE, "key.shadowself.skill1"),
    FIND("gui/skill/hunt", 1, SCOUT),
    WEAPON("item/shadow_dagger", 1, AWAKE, "key.shadowself.weapon"),
    SPECIAL("gui/special/dagger", 1, WEAPON, "key.use"),
    MEDITATE("gui/meditate", 1, AWAKE, "key.shadowself.meditate"),
    MOVE("gui/skill/dash", 1, WEAPON, "key.shadowself.dodge"),
    CONTROL("gui/control", 1, SCOUT, "key.shadowself.control"),
    BIND("gui/bind", 2, SCOUT, "key.shadowself.skill2"),
    FORM("gui/form", 3, MEDITATE, "key.shadowself.form"),
    PUDDLE("gui/skill/mire", 3, FORM, "key.sneak"),
    MORPH("item/shadow_sword", 4, WEAPON, "key.swapOffhand"),
    SWIM("gui/swim", 4, MEDITATE),
    PLUNGE("gui/skill/slam", 4, MOVE, "key.attack"),
    COMBO("gui/skill/backstab", 4, SPECIAL, "key.shadowself.skill5", "key.shadowself.skill1"),
    ARMOR("gui/armor", 5, MEDITATE, "key.shadowself.armor"),
    POCKET("gui/pocket", 5, FORM, "key.shadowself.pocket"),
    CEILING("gui/skill/decoy", 5, PUDDLE, "key.sneak"),
    RIFT("gui/rift", 5, AWAKE),
    AWAKEN("item/shadow_core", 5, RIFT, "key.shadowself.menu"),
    WINGS("gui/wings", 8, ARMOR, "key.shadowself.wings"),
    ABSORB("gui/skill/absorb", 9, BIND, "key.shadowself.skill4"),
    PACK("gui/guard", 12, RIFT, "key.shadowself.skill5"),
    ORDER("gui/pack", 12, PACK, "key.pickItem"),
    STEED("gui/steed", 15, RIFT, "key.shadowself.steed"),
    WALL_RIDE("gui/skill/trample", 15, STEED),
    PREDATOR("item/shadow_scythe", 20, RIFT),
    ABYSS("gui/abyss", 20, PREDATOR, "key.shadowself.form", "key.sneak"),
    SHIELD("gui/shield", 22, ARMOR, "key.shadowself.shield"),
    REBEL("gui/rebel", 25, PREDATOR, "key.shadowself.menu"),
    SHARDS("item/shadow_javelin", 40, REBEL),
    HEART("item/rift_heart", 40, SHARDS),
    LORD("item/lord_seal", 49, HEART),
    MAX("item/dark_matter", 50, LORD),
    MEMORIES("item/drop_lamp", 50, ABYSS),
    FIRST("item/first_lamp", 50, MEMORIES),
    WITHER("gui/skill/skulls", 1, WEAPON),
    DRAGON("gui/skill/breath", 1, WITHER),
    WARDEN("gui/skill/heartbeat", 1, WITHER),
    GUARDIAN("gui/skill/curse", 1, WITHER),
    ALL_COMBOS("gui/skill/stars", 5, COMBO),
    ALL_AWAKE("item/rift_key", 5, AWAKEN),
    LAIR("gui/lair", 20, ABYSS),
    BEAST("item/star_bloom", 20, ABYSS),
    HERD("gui/herd", 20, BEAST),
    DEPTH("gui/depth", 50, FIRST),
    DEEP("item/rift_heart", 50, DEPTH),
    HOME("item/shadow_well", 50, FIRST),
    ECLIPSE("item/eclipse_eye", 1, RIFT),
    CANDLE("item/house_candle", 12, PACK),
    FAIR("item/lost_mask", 20, ABYSS),
    CURIOS("item/cat_bell", 20, FAIR),
    HOUNDS("gui/hounds", 25, ABYSS),
    EEL("gui/eel", 30, HOUNDS),
    RIDE("gui/ride", 20, FAIR),
    WINNER("item/fair_token", 20, FAIR),
    TOYS("item/toy_fox", 20, WINNER),
    PUP("gui/pup", 25, HOUNDS),
    NOSE("gui/nose", 25, PUP),
    GROWN("gui/grown", 25, PUP),
    LOST("gui/lost", 20, ABYSS),
    CHIME("item/drop_lamp", 20, ABYSS),
    GLIMPSE("item/shadow_well", 8, PUDDLE),
    REALMS("item/frost_shard", 20, ABYSS),
    CARRY("gui/carry", 3, FORM, "key.forward"),
    WORDS("gui/words", 1, AWAKE, "key.chat"),
    ODD("gui/odd", 2, SCOUT, "key.sneak"),
    DREAM("gui/dream", 1, AWAKE),
    ANGLE("gui/angle", 5, PUDDLE, "key.use"),
    ALL_ODD("gui/skill/decoy", 2, ODD),
    ALL_FISH("item/noonfish", 5, ANGLE),
    CANVAS("gui/canvas", 4, FORM, "key.use"),
    WITNESS("gui/witness", 3, SCOUT, "key.sneak"),
    GUEST("gui/guest", 1, AWAKE, "key.use"),
    DANCE("gui/dance", 1, AWAKE, "key.sneak"),
    GALLERY("gui/gallery", 4, CANVAS),
    ALL_SONGS("gui/songs", 1, DANCE),
    MASK("gui/mask", 6, ABSORB, "key.shadowself.mask"),
    SHIFTER("gui/skill/shift", 8, MASK, "key.shadowself.skill3"),
    ALL_MASKS("gui/masks", 6, MASK),
    NAIL("gui/nail", 1, WEAPON, "key.use"),
    NAIL_TEAR("gui/nail_tear", 1, NAIL, "key.use"),
    SEAM("gui/skill/sew", 10, BIND, "key.sneak", "key.shadowself.skill2"),
    RELIEF("gui/skill/relief", 5, SCOUT, "key.sneak", "key.shadowself.skill1"),
    RELIEF_STEP("gui/relief_step", 14, RELIEF, "key.shadowself.skill3"),
    VOICE("gui/voice", 3, WORDS, "key.sneak"),
    VOICE_FOOL("gui/voice_fool", 3, VOICE, "key.shadowself.voice"),
    ALL_VOICES("gui/voices", 3, VOICE),
    LENT("gui/skill/lend", 6, PACK, "key.sneak", "key.shadowself.skill5"),
    ALL_CRAFTS("gui/crafts", 6, LENT),
    CHESS("gui/chess", 20, FAIR, "key.use"),
    CHESS_ALL("gui/crown", 20, CHESS),
    GULP("gui/skill/gulp", 11, ABSORB, "key.sneak", "key.shadowself.skill4"),
    GULP_ALL("gui/feast", 11, GULP),
    FRUIT("item/dusk_acorn", 1, SCOUT, "key.sneak", "key.use"),
    ALL_FRUIT("gui/orchard", 1, FRUIT),
    SCARE("gui/skill/dream", 10, WORDS, "key.shadowself.next_set", "key.shadowself.skill4"),
    NIGHTMARE("gui/nightmare", 10, SCARE, "key.shadowself.skill4"),
    SPAN("gui/skill/span", 13, STEED, "key.shadowself.skill3"),
    SKY("gui/skill/weather", 17, GULP, "key.shadowself.skill2"),
    SKY_LOOSE("gui/skill/weather_storm", 17, SKY, "key.shadowself.skill2"),
    PUPPET("gui/skill/puppet", 23, SEAM, "key.shadowself.skill1"),
    PUPPET_KILL("gui/puppet_kill", 23, PUPPET, "key.attack"),
    STILL("gui/skill/still", 38, PUPPET, "key.shadowself.skill5"),
    STAR("item/star_jar", 1, SCOUT),
    ALL_STARS("gui/stars", 1, STAR),
    TRAIN("item/train_ticket", 1, STAR, "key.use"),
    TRAIN_FAR("gui/train", 1, TRAIN),
    UNDER("gui/under", 1, WITNESS, "key.sneak"),
    ALL_UNDER("gui/under_all", 1, UNDER),
    GOSSIP("gui/gossip", 1, WORDS, "key.sneak"),
    STASH("gui/stash", 1, GOSSIP),
    STRANGER("gui/stranger", 1, UNDER, "key.attack"),
    STRANGER_IN("gui/stranger_in", 1, STRANGER, "key.attack"),
    MASTER("gui/master", 1, SPECIAL),
    MASTER_TOP("gui/master_top", 1, MASTER),
    BREW("gui/brew", 7, MASK, "key.attack"),
    MEME("gui/meme", 1, DANCE, "key.hotbar.1"),
    PALSY("gui/palsy", 2, DREAM, "key.left", "key.right"),
    DEBT("gui/skill/loan", 19, STEED, "key.sneak", "key.shadowself.skill3"),
    HIDE("gui/hide", 2, UNDER, "key.use"),
    HIDE_FAST("gui/hide_fast", 2, HIDE),
    SIGHT("gui/sight", 4, FORM, "key.sneak", "key.shadowself.voice"),
    SLIT("gui/slit", 3, PUDDLE, "key.sneak"),
    DREAD("gui/dread", 1, AWAKE),
    GRUDGE("gui/grudge", 1, DREAD),
    HOLLOW("gui/hollow", 6, GRUDGE, "key.attack"),
    BLIND("gui/blind", 10, HOLLOW, "key.sneak"),
    BLIND_FOOL("gui/blind_fool", 10, BLIND, "key.shadowself.voice"),
    MERCY("gui/mercy", 1, GRUDGE, "key.use"),
    FRIEND("gui/friend", 1, MERCY),
    LURE("gui/lure", 7, HOLLOW, "key.attack"),
    CHANGELING("gui/changeling", 3, GRUDGE, "key.attack"),
    SWARM("gui/swarm", 8, CHANGELING),
    SNAIL("gui/snail", 1, AWAKE, "key.use"),
    STALKER("gui/stalker", 8, HOLLOW),
    STALKER_DEAD("gui/stalker_dead", 8, STALKER, "key.attack"),
    DUET("gui/duet", 2, POCKET, "key.shadowself.skill1"),
    DUET_ALL("gui/duet_all", 2, DUET),
    COMMUNE("item/hearth_ember", 1, POCKET, "key.use"),
    HALL("gui/hall", 1, COMMUNE),
    BANNER("gui/banner", 1, HALL, "key.use"),
    COMMUNE_FULL("gui/commune_full", 1, HALL),
    EXPOSE("gui/expose", 1, DUET, "key.sneak", "key.use"),
    OUTWIT("gui/outwit", 1, EXPOSE),
    KEEPER("gui/keeper", 1, WORDS),
    FEUD("gui/feud", 5, GRUDGE, "key.attack"),
    FEUD_LAST("gui/feud_last", 5, FEUD),
    TRACKER("gui/tracker", 6, HOLLOW, "key.attack"),
    TRACKER_LOST("gui/tracker_lost", 6, TRACKER, "key.back"),
    TRACKER_FOOL("gui/tracker_fool", 6, TRACKER, "key.drop"),
    BROOD("gui/brood", 4, SNAIL, "key.use"),
    BROOD_CALM("gui/brood_calm", 4, BROOD, "key.sneak"),
    BROOD_CALL("item/brood_feather", 4, BROOD, "key.use"),
    SIEGE("gui/siege", 5, RIFT, "key.use"),
    SIEGE_CLEAN("gui/siege_clean", 5, SIEGE),
    VEILED("gui/veiled", 5, DUET, "key.attack"),
    VEILED_SHOW("gui/veiled_show", 5, VEILED),
    HUSH("gui/hush", 7, HOLLOW, "key.attack"),
    HUSH_BURST("gui/hush_burst", 7, HUSH),
    BURDEN("gui/burden", 5, DUET, "key.attack", "key.use"),
    BURDEN_PASS("gui/burden_pass", 5, BURDEN, "key.use"),
    BOUT("gui/bout", 3, GRUDGE, "key.shadowself.skill1"),
    BOUT_WIN("gui/bout_win", 3, BOUT),
    RIME("gui/rime", 6, HOLLOW, "key.attack"),
    RIME_HAUL("gui/rime_haul", 6, RIME, "key.use"),
    STRAW("gui/straw", 4, GRUDGE, "key.attack"),
    STRAW_SPARE("gui/straw_spare", 4, STRAW, "key.use"),
    DICE("gui/dice", 5, CURIOS, "key.use"),
    DICE_ALL("gui/dice_all", 5, DICE),
    DICE_TWIN("gui/dice_twin", 5, DICE),
    BROLLY("gui/brolly", 4, CURIOS),
    BROLLY_FLY("gui/brolly_fly", 4, BROLLY),
    WHISTLE("item/thing_whistle", 4, CURIOS, "key.use"),
    WHISTLE_ALL("gui/whistle_all", 4, WHISTLE),
    RECKONER("gui/reckoner", 8, HOLLOW, "key.attack"),
    RECKONER_EXACT("gui/reckoner_exact", 8, RECKONER),
    LIMNER("gui/limner", 7, HOLLOW, "key.attack"),
    LIMNER_DOOR("gui/limner_door", 7, LIMNER),
    LUNE("gui/lune", 4, ECLIPSE),
    LUNE_TEARS("gui/lune_tears", 4, LUNE),
    UPRAIN("gui/uprain", 4, ECLIPSE, "key.jump"),
    UPRAIN_MILK("gui/uprain_milk", 4, UPRAIN, "key.use"),
    UPRAIN_BOTTLE("item/rain_bottle", 4, UPRAIN, "key.use"),
    NAMES("gui/names", 6, HOLLOW),
    NAMES_LIE("gui/names_lie", 6, NAMES, "key.chat"),
    NAMES_BACK("gui/names_back", 6, NAMES, "key.attack"),
    BALLOON("gui/balloon", 5, ECLIPSE, "key.use"),
    BALLOON_CLOUD("item/cloud_jar", 5, BALLOON, "key.use"),
    STILTER("gui/stilter", 8, HOLLOW, "key.attack"),
    STILTS("item/stilts", 8, STILTER, "key.use"),
    GLOAM("item/gloam_bucket", 6, CURIOS, "key.use"),
    VANE("item/grudge_compass", 4, CURIOS),
    VANE_PAID("gui/vane_paid", 4, VANE, "key.attack"),
    DIVER("gui/diver", 7, HOLLOW, "key.attack"),
    DIVER_WALK("item/diver_helmet", 7, DIVER),
    ISLE("gui/isle", 5, CURIOS),
    ISLE_FED("gui/isle_fed", 5, ISLE, "key.use"),
    ISLE_DIVE("gui/isle_dive", 5, ISLE),
    ISLE_CALL("gui/isle_call", 5, ISLE_FED, "key.drop"),
    ISLE_SPOUT("gui/isle_spout", 5, ISLE),
    TWAIN("gui/twain", 9, HOLLOW, "key.attack"),
    TWAIN_BICKER("gui/twain_bicker", 9, TWAIN, "key.drop"),
    TWAIN_SULK("gui/twain_sulk", 9, TWAIN, "key.drop"),
    APPLE("item/discord_apple", 9, TWAIN, "key.use"),
    SMITHY("gui/smithy", 8, HOLLOW, "key.attack"),
    SMITHY_CRACK("gui/smithy_crack", 8, SMITHY, "key.attack"),
    SMITHY_WATER("gui/smithy_water", 8, SMITHY, "key.use"),
    SMITHY_GEAR("gui/smithy_gear", 8, SMITHY, "key.drop"),
    MALLET("item/traveling_hammer", 8, SMITHY, "key.use"),
    MALLET_FRIEND("gui/mallet_friend", 8, MALLET, "key.sneak", "key.use"),
    SQUALL("gui/squall", 9, HOLLOW, "key.forward"),
    SQUALL_ROD("gui/squall_rod", 9, SQUALL, "key.use"),
    SQUALL_RIDE("gui/squall_ride", 9, SQUALL, "key.use"),
    SQUALL_BOLT("gui/squall_bolt", 9, SQUALL_RIDE, "key.attack"),
    LASH("item/thunder_lash", 9, SQUALL, "key.use"),
    CURATOR("gui/curator", 10, HOLLOW, "key.attack"),
    CURATOR_HEAD("gui/curator_head", 10, CURATOR, "key.attack"),
    CURATOR_MINE("gui/curator_mine", 10, CURATOR, "key.attack"),
    LENS("item/collector_lens", 10, CURATOR, "key.use"),
    TUG("gui/tug", 8, HOLLOW, "key.use", "key.attack"),
    TUG_BEAT("gui/tug_beat", 8, TUG, "key.attack"),
    ROPE("item/chasm_rope", 8, TUG, "key.use"),
    ROPE_RIDE("gui/rope_ride", 8, ROPE, "key.use");

    /** Картинка кроку, рівень, з якого він можливий, попередній крок і клавіші для підказки. */
    public final String icon;
    public final int level;
    public final Path after;
    public final String[] keys;

    Path(String icon, int level, Path after, String... keys) {
        this.icon = icon;
        this.level = level;
        this.after = after;
        this.keys = keys;
    }

    public String id() {
        return name().toLowerCase(java.util.Locale.ROOT);
    }

    /** Стається само, коли тінь доросла: підказувати тут нічого. */
    public boolean grows() {
        return this == PREDATOR || this == SHARDS || this == MAX;
    }

    /** Самому не зробити: потрібен ще хтось. У підказках таких немає. */
    public boolean together() {
        return ordinal() >= DUET.ordinal() && ordinal() <= KEEPER.ordinal() || this == VEILED || this == VEILED_SHOW || this == BURDEN || this == BURDEN_PASS || this == BOUT_WIN || this == MALLET_FRIEND || this == TUG || this == TUG_BEAT;
    }

    /** Для тих, хто хоче все: у підказках їх немає. */
    public boolean extra() {
        return together() || this == ALL_COMBOS || this == ALL_AWAKE || this == ALL_ODD || this == ALL_FISH || this == GALLERY || this == ALL_SONGS || this == ALL_MASKS || this == ALL_VOICES || this == ALL_CRAFTS || this == CHESS_ALL || this == GULP_ALL || this == ALL_FRUIT || this == ALL_STARS || this == TRAIN_FAR || this == ALL_UNDER || this == STRANGER_IN || this == MASTER_TOP || this == HIDE_FAST || this == BREW || this == PALSY || this == DREAD || this == GRUDGE || this == HOLLOW || ordinal() >= BLIND.ordinal() || trophy();
    }

    /**
     * Скільки досвіду за крок: частка теперішнього рівня, а не стале число. Інакше перший же танець перекидав би новачка через три рівні,
     * а на сороковому та сама знахідка не важила б нічого.
     */
    public int worth(int level) {
        float need = ShadowData.xpNeeded(level);
        return Math.round(this == LORD || this == FIRST ? need * 0.8f : extra() && !together() ? Math.max(24, need * 0.5f) : Math.max(8 + this.level, need * 0.16f));
    }

    /** Перемога над босом: лишає його тінь. */
    public boolean trophy() {
        return this == WITHER || this == DRAGON || this == WARDEN || this == GUARDIAN;
    }

    public MutableText title() {
        return Text.translatable("path.shadowself." + id());
    }

    public MutableText how() {
        Object[] names = new Object[keys.length];
        for (int i = 0; i < keys.length; i++) names[i] = Text.keybind(keys[i]).formatted(net.minecraft.util.Formatting.GOLD);
        return Text.translatable("path.shadowself." + id() + ".tip", names);
    }

    public ItemStack stack() {
        if (icon.startsWith("item/")) return new ItemStack(Registries.ITEM.get(ShadowSelf.id(icon.substring(5))));
        ItemStack s = new ItemStack(ModItems.SIGN);
        s.set(DataComponentTypes.CUSTOM_MODEL_DATA, new CustomModelDataComponent(ordinal()));
        return s;
    }

    /** Лише для перших шістдесяти чотирьох; решта живе в трьох інших числах. */
    public boolean in(long done) {
        return ordinal() < 64 && (done >> ordinal() & 1) != 0;
    }

    public boolean in(long done, long more, long far, long last) {
        return ordinal() < 64 ? in(done) : ((ordinal() < 128 ? more : ordinal() < 192 ? far : last) >> (ordinal() & 63) & 1) != 0;
    }

    public boolean in(ShadowData d) {
        return in(d.path, d.path2, d.path3, d.path4);
    }

    /** Поставити чи зняти позначку, не чіпаючи досягнень. */
    public void mark(ShadowData d, boolean yes) {
        long bit = 1L << (ordinal() & 63);
        if (ordinal() < 64) d.path = yes ? d.path | bit : d.path & ~bit;
        else if (ordinal() < 128) d.path2 = yes ? d.path2 | bit : d.path2 & ~bit;
        else if (ordinal() < 192) d.path3 = yes ? d.path3 | bit : d.path3 & ~bit;
        else d.path4 = yes ? d.path4 | bit : d.path4 & ~bit;
    }

    // ---- Сервер ----

    /** Що вже пройдено, кажуть самі досягнення: їх могли видати чи забрати й командою. */
    public static long read(ServerPlayerEntity p) {
        return read(p, 0);
    }

    /** half - котра шістдесят четвірка кроків. */
    private static long read(ServerPlayerEntity p, int half) {
        long done = 0;
        for (int i = half * 64; i < Math.min(values().length, half * 64 + 64); i++) {
            AdvancementEntry e = values()[i].entry(p);
            if (e != null && p.getAdvancementTracker().getProgress(e).isDone()) done |= 1L << (i & 63);
        }
        return done;
    }

    public AdvancementEntry entry(ServerPlayerEntity p) {
        return p.server.getAdvancementLoader().get(ShadowSelf.id("path/" + id()));
    }

    /** До першого пакета з досягненнями: усе, що видано тут, не сипле сповіщеннями на екран. */
    public static void join(ServerPlayerEntity p, ShadowData d) {
        d.path = read(p);
        d.path2 = read(p, 1);
        d.path3 = read(p, 2);
        d.path4 = read(p, 3);
        if (!AWAKE.in(d.path)) {
            grant(p, d, AWAKE);
            // Прийшов зі старшої версії вже прокачаним: прості кроки давно позаду
            if (d.level > 4) for (Path s : values()) if (s.level < d.level - 1 && !s.extra() && !s.proven()) grant(p, d, s);
            check(p, d);
        }
        for (Path s : values()) if (s.trophy() && !s.in(d) && Trophies.before(p, s)) grant(p, d, s);
        if (d.level >= ShadowData.MAX_LEVEL && !LORD.in(d.path)) grant(p, d, LORD); // пʼятдесятий узято ще до появи Володаря
        send(p, d);
    }

    /** Про ці кроки гра памʼятає сама, тож здогадуватись не треба. */
    private boolean proven() {
        return this == RIFT || this == AWAKEN || this == REBEL || this == COMBO || this == HEART || this == LORD || this == ECLIPSE || this == CANDLE || this == FAIR || this == CURIOS || ordinal() >= HOUNDS.ordinal() || trophy() || grows();
    }

    static void tick(ServerPlayerEntity p, ShadowData d) {
        if (p.age % 5 != 0) return;
        if (p.age % 60 == 0) {
            long now = read(p), more = read(p, 1), far = read(p, 2), last = read(p, 3);
            if (now != d.path || more != d.path2 || far != d.path3 || last != d.path4) {
                d.path = now;
                d.path2 = more;
                d.path3 = far;
                d.path4 = last;
                send(p, d);
            }
        }
        check(p, d);
    }

    /** Більшість кроків видно з того, що гравець робить просто зараз. */
    private static void check(ServerPlayerEntity p, ShadowData d) {
        boolean scouting = false, guarded = false;
        for (ShadowEntity s : d.shadows) {
            scouting |= s.mode == ShadowEntity.Mode.SCOUT;
            guarded |= s.mode == ShadowEntity.Mode.GUARD;
        }
        when(p, d, SCOUT, scouting);
        when(p, d, CONTROL, d.controlled != null);
        when(p, d, WEAPON, d.weapon >= 0);
        when(p, d, MEDITATE, d.has(ShadowData.MEDITATE));
        when(p, d, FORM, d.has(ShadowData.FORM));
        when(p, d, PUDDLE, d.has(ShadowData.PUDDLE));
        when(p, d, SIGHT, d.has(ShadowData.SEES));
        when(p, d, CEILING, d.has(ShadowData.PUDDLE) && d.surface == 2);
        when(p, d, SWIM, d.has(ShadowData.SWIM));
        when(p, d, ARMOR, d.has(ShadowData.ARMOR));
        when(p, d, WINGS, d.has(ShadowData.WINGS) && !p.isOnGround());
        when(p, d, SHIELD, d.has(ShadowData.SHIELD));
        when(p, d, PACK, guarded);
        when(p, d, ORDER, guarded && d.pack.order() != Pack.Order.FOLLOW);
        ShadowSteed steed = ShadowSteed.under(p);
        when(p, d, STEED, steed != null);
        when(p, d, WALL_RIDE, steed != null && steed.wall() != null);
        when(p, d, COMBO, d.combos != 0);
        when(p, d, ALL_COMBOS, Integer.bitCount(d.combos) >= Combo.values().length);
        when(p, d, RIFT, d.rifts > 0);
        int ranks = 0;
        for (ShadowWeapon w : ShadowWeapon.values()) ranks += d.rank(w);
        when(p, d, AWAKEN, ranks > 0);
        when(p, d, ALL_AWAKE, ranks >= ShadowData.MAX_RANK * ShadowWeapon.values().length);
        when(p, d, PREDATOR, d.level >= ShadowData.LV_PREDATOR);
        when(p, d, REBEL, d.tamed);
        when(p, d, SHARDS, d.level >= ShadowData.LV_SHARDS);
        when(p, d, MAX, d.level >= ShadowData.MAX_LEVEL);
    }

    private static void when(ServerPlayerEntity p, ShadowData d, Path s, boolean yes) {
        if (yes && !s.in(d)) done(p, s);
    }

    /** Крок зроблено. Кожен новий додає тіні трохи досвіду. */
    static void done(ServerPlayerEntity p, Path s) {
        ShadowData d = ShadowData.get(p);
        if (s.in(d) || !grant(p, d, s)) return;
        send(p, d);
        Saga.Deed deed = switch (s) {
            case RIFT -> Saga.Deed.RIFT;
            case REBEL -> Saga.Deed.REBEL;
            case LORD -> Saga.Deed.LORD;
            case FIRST -> Saga.Deed.FIRST;
            default -> null;
        };
        if (deed != null) Saga.write(p, deed, p.getName(), null);
        if (!s.grows()) Commune.warm(p, "step", s == RIFT || s == REBEL || s == FIRST ? 6 : 2, s.title());
        if (!s.grows() && s != REBEL) ShadowLogic.addXp(p, d, s.worth(d.level));
    }

    private static boolean grant(ServerPlayerEntity p, ShadowData d, Path s) {
        s.mark(d, true);
        AdvancementEntry e = s.entry(p);
        return e != null && p.getAdvancementTracker().grantCriterion(e, "done");
    }

    private static void send(ServerPlayerEntity p, ShadowData d) {
        ServerPlayNetworking.send(p, new Net.Steps(d.path, d.path2, d.path3, d.path4));
    }
}
