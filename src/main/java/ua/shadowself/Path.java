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
    ALL_MASKS("gui/masks", 6, MASK);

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

    /** Для тих, хто хоче все: у підказках їх немає. */
    public boolean extra() {
        return this == ALL_COMBOS || this == ALL_AWAKE || this == ALL_ODD || this == ALL_FISH || this == GALLERY || this == ALL_SONGS || this == ALL_MASKS || trophy();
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

    /** Лише для перших шістдесяти чотирьох; решта живе в другому числі. */
    public boolean in(long done) {
        return ordinal() < 64 && (done >> ordinal() & 1) != 0;
    }

    public boolean in(long done, long more) {
        return ordinal() < 64 ? in(done) : (more >> ordinal() - 64 & 1) != 0;
    }

    public boolean in(ShadowData d) {
        return in(d.path, d.path2);
    }

    /** Поставити чи зняти позначку, не чіпаючи досягнень. */
    public void mark(ShadowData d, boolean yes) {
        long bit = 1L << (ordinal() & 63);
        if (ordinal() < 64) d.path = yes ? d.path | bit : d.path & ~bit;
        else d.path2 = yes ? d.path2 | bit : d.path2 & ~bit;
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
            long now = read(p), more = read(p, 1);
            if (now != d.path || more != d.path2) {
                d.path = now;
                d.path2 = more;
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
        if (!s.grows() && s != REBEL) ShadowLogic.addXp(p, d, s.extra() || s == LORD || s == FIRST ? 200 : 8 + s.level);
    }

    private static boolean grant(ServerPlayerEntity p, ShadowData d, Path s) {
        s.mark(d, true);
        AdvancementEntry e = s.entry(p);
        return e != null && p.getAdvancementTracker().grantCriterion(e, "done");
    }

    private static void send(ServerPlayerEntity p, ShadowData d) {
        ServerPlayNetworking.send(p, new Net.Steps(d.path, d.path2));
    }
}
