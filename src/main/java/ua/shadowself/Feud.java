package ua.shadowself;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.entity.Entity;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.mob.HostileEntity;
import net.minecraft.item.BowItem;
import net.minecraft.item.CrossbowItem;
import net.minecraft.item.HoeItem;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.item.ShearsItem;
import net.minecraft.item.SwordItem;
import net.minecraft.item.TridentItem;
import net.minecraft.registry.Registries;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.MutableText;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.util.Rarity;
import net.minecraft.util.math.Vec3d;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Кровник. Звичайний зомбі, що втік, вертається Кривим (див. {@link Grudge}), а ворог із самої темряви - ось цим. Він один на гравця,
 * пам'ятає зброю, якою його били, і навички, які бачив, забирає трофей, якщо переміг, і з кожною втечею вертається сильнішим.
 */
public final class Feud {
    /** Ким він був до зустрічі; ті самі числа, що й у client/Reaver. */
    public static final int SHADE = 0, ARMOR = 1, BEAST = 2, STONE = 3, LAMP = 4, CHAIN = 5;
    /** Якою лишилась рана: від леза, колота, від важкого, від навички. */
    public static final int BLADE = 0, POINT = 1, HEAVY = 2, SKILL = 3;
    /** На п'ятій зустрічі він уже не тікає. */
    public static final int TOP = 5;
    static final int NAMES = 10, HUE = 0xC79BFF, KNOWS = 4;

    public record Foe(int from, int name, int rank, int cut, String weapon, List<String> learned, long due, boolean won, String where, ItemStack taken) {
        static final Codec<Foe> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.INT.fieldOf("from").forGetter(Foe::from), Codec.INT.fieldOf("name").forGetter(Foe::name), Codec.INT.fieldOf("rank").forGetter(Foe::rank), Codec.INT.fieldOf("cut").forGetter(Foe::cut),
                Codec.STRING.fieldOf("weapon").forGetter(Foe::weapon), Codec.STRING.listOf().fieldOf("learned").forGetter(Foe::learned), Codec.LONG.fieldOf("due").forGetter(Foe::due), Codec.BOOL.fieldOf("won").forGetter(Foe::won),
                Codec.STRING.fieldOf("where").forGetter(Foe::where), ItemStack.OPTIONAL_CODEC.optionalFieldOf("taken", ItemStack.EMPTY).forGetter(Foe::taken)).apply(i, Foe::new));

        public MutableText title() {
            return Text.translatable("feud.shadowself.name." + name, Text.translatable("feud.shadowself.rank." + Math.min(TOP, rank)));
        }

        public MutableText called() {
            return Text.translatable("feud.shadowself.short." + name);
        }

        /** Те, що застрягло в ньому назавжди. */
        public ItemStack shard() {
            return new ItemStack(Registries.ITEM.getOrEmpty(Identifier.tryParse(weapon)).orElse(Items.IRON_SWORD));
        }

        /** Скільки на ньому ран. Той, хто переміг, першого разу приходить лише з однією. */
        public int scars() {
            return Math.min(5, rank);
        }

        Foe due(long day) {
            return new Foe(from, name, rank, cut, weapon, learned, day, won, where, taken);
        }
    }

    private static final class Fight {
        LivingEntity m;
        ServerPlayerEntity p;
        final Map<String, Float> items = new HashMap<>();
        final float[] cuts = new float[4];
        final Set<String> skills = new LinkedHashSet<>();
        float dealt;
        long last;
    }

    private static AttachmentType<Foe> type;
    private static final Map<UUID, Fight> FIGHTS = new HashMap<>();
    private static final Map<UUID, Avenger> OUT = new HashMap<>();
    private static final Map<UUID, Long> WARNED = new HashMap<>();

    /** Уламок клятви: лишається там, звідки він утік. Переламаєш, і він прийде просто зараз. */
    public static final Item OATH = Curios.item("oath_shard", new Item.Settings().maxCount(1).rarity(Rarity.EPIC).fireproof(), 40, (p, s) -> {
        Foe f = of(p);
        if (f == null || who(p) != null) {
            ShadowLogic.say(p, f == null ? "feud_nobody" : "feud_here");
            return false;
        }
        Avenger a = come(p, f);
        if (a == null) {
            ShadowLogic.say(p, "feud_cramped");
            return false;
        }
        s.decrementUnlessCreative(1, p);
        ShadowLogic.sound(p, net.minecraft.sound.SoundEvents.BLOCK_AMETHYST_CLUSTER_BREAK, 0.6f);
        return true;
    });

    private Feud() {
    }

    static void init() {
        type = AttachmentRegistry.create(ShadowSelf.id("feud"), b -> b.persistent(Foe.CODEC).copyOnDeath());
        ServerLivingEntityEvents.AFTER_DAMAGE.register((e, source, base, taken, blocked) -> {
            if (!(source.getAttacker() instanceof ServerPlayerEntity p) || taken <= 0 || e instanceof Avenger || from(e) < 0) return;
            Fight f = FIGHTS.computeIfAbsent(e.getUuid(), k -> new Fight());
            f.m = e;
            f.p = p;
            f.last = e.getWorld().getTime();
            f.dealt += taken;
            Skill s = Mastery.now == null ? null : ShadowData.get(p).lastSkill;
            ItemStack held = p.getMainHandStack();
            f.items.merge(Registries.ITEM.getId(held.isEmpty() ? Items.IRON_SWORD : held.getItem()).toString(), taken, Float::sum);
            if (s != null) {
                f.cuts[SKILL] += taken;
                f.skills.add(s.name());
            } else f.cuts[cut(held)] += taken;
        });
        ServerLivingEntityEvents.AFTER_DEATH.register((e, source) -> {
            FIGHTS.remove(e.getUuid());
            if (e instanceof ServerPlayerEntity p && source.getAttacker() instanceof HostileEntity m) beat(m, p);
        });
        ServerPlayConnectionEvents.DISCONNECT.register((h, s) -> {
            Avenger a = OUT.remove(h.player.getUuid());
            if (a != null) a.leave();
        });
        ServerTickEvents.END_SERVER_TICK.register(s -> {
            if (s.getTicks() % 40 == 27) fights();
        });
    }

    static void clear() {
        FIGHTS.clear();
        OUT.clear();
        WARNED.clear();
    }

    static long day(ServerPlayerEntity p) {
        return p.getServer().getOverworld().getTimeOfDay() / 24000;
    }

    public static Foe of(ServerPlayerEntity p) {
        return p.getAttached(type);
    }

    public static Avenger who(ServerPlayerEntity p) {
        Avenger a = OUT.get(p.getUuid());
        return a == null || a.isRemoved() || !a.isAlive() ? null : a;
    }

    static void keep(ServerPlayerEntity p, Foe f) {
        if (f == null) p.removeAttached(type);
        else p.setAttached(type, f);
    }

    /** Ким він може стати; -1 - кровної помсти від такого не чекай. */
    static int from(Entity e) {
        if (e instanceof RiftShade s) return s.will == null && !s.eternal ? SHADE : -1;
        if (e instanceof Hollow) return ARMOR;
        if (e instanceof AbyssHound || e instanceof AbyssEel || e instanceof Changeling || e instanceof Stalker || e instanceof Tracker) return BEAST;
        if (e instanceof Sightless) return STONE;
        if (e instanceof FalseLight || e instanceof Swarm) return LAMP;
        return e instanceof RiftLord ? CHAIN : -1;
    }

    static int cut(ItemStack s) {
        if (s.getItem() instanceof ShadowWeaponItem w) return switch (w.weapon) {
            case DAGGER, SPEAR, JAVELIN, BOW -> POINT;
            case GAUNTLETS -> HEAVY;
            default -> BLADE;
        };
        Item i = s.getItem();
        if (i instanceof TridentItem || i instanceof BowItem || i instanceof CrossbowItem) return POINT;
        return i instanceof SwordItem || i instanceof HoeItem || i instanceof ShearsItem ? BLADE : HEAVY;
    }

    /** Тінь якої зброї він тепер носить: найближча до твоєї. */
    static ShadowWeapon wields(Foe f) {
        ItemStack s = f.shard();
        if (s.getItem() instanceof ShadowWeaponItem w) return w.weapon;
        return s.getItem() instanceof TridentItem ? ShadowWeapon.SPEAR : f.cut == HEAVY ? ShadowWeapon.SCYTHE : f.cut == POINT ? ShadowWeapon.DAGGER : ShadowWeapon.SWORD;
    }

    // ---- Звідки береться ----

    private static void fights() {
        for (Iterator<Fight> i = FIGHTS.values().iterator(); i.hasNext(); ) {
            Fight f = i.next();
            if (f.p.isDisconnected() || f.p.isRemoved()) {
                i.remove();
                continue;
            }
            boolean gone = f.m.isRemoved() || f.m.getWorld() != f.p.getWorld();
            if (!gone && (f.p.getWorld().getTime() - f.last < 500 || f.m.squaredDistanceTo(f.p) < 30 * 30)) continue;
            i.remove();
            if (f.m.getHealth() <= 0 || f.dealt < f.m.getMaxHealth() * 0.4f || !f.p.isAlive() || f.p.getRandom().nextFloat() > 0.5f) continue;
            if (born(f, false)) f.m.discard();
        }
    }

    /** Поранений утік по-справжньому: цей не забуде. */
    static boolean fled(LivingEntity m, ServerPlayerEntity p) {
        Fight f = FIGHTS.remove(m.getUuid());
        return f != null && f.p == p && born(f, false);
    }

    private static void beat(HostileEntity m, ServerPlayerEntity p) {
        Fight f = FIGHTS.remove(m.getUuid());
        if (m instanceof Avenger a) {
            a.triumph(p);
            return;
        }
        if (from(m) < 0) return;
        if (f == null) {
            f = new Fight();
            f.m = m;
        }
        f.p = p;
        if (born(f, true) && !(m instanceof RiftLord)) m.discard();
    }

    /** Він народився: віднині це твій Кровник. Один на гравця. */
    private static boolean born(Fight f, boolean won) {
        ServerPlayerEntity p = f.p;
        if (p.isCreative() || of(p) != null || !Wonder.may(p)) return false;
        String weapon = "minecraft:iron_sword";
        float most = 0;
        for (var e : f.items.entrySet()) if (e.getValue() > most) {
            most = e.getValue();
            weapon = e.getKey();
        }
        int cut = BLADE;
        for (int i = 1; i < 4; i++) if (f.cuts[i] > f.cuts[cut]) cut = i;
        List<String> learned = new ArrayList<>(f.skills);
        make(p, from(f.m), cut, weapon, learned.subList(0, Math.min(2, learned.size())), won);
        return true;
    }

    public static Foe make(ServerPlayerEntity p, int from, int cut, String weapon, List<String> learned, boolean won) {
        Foe f = new Foe(from, p.getRandom().nextInt(NAMES), 1, cut, weapon, List.copyOf(learned), day(p) + 1 + p.getRandom().nextInt(2), won, p.getWorld().getRegistryKey().getValue().toString(), won ? trophy(p) : ItemStack.EMPTY);
        keep(p, f);
        ShadowLogic.say(p, won ? "feud_born_won" : "feud_born", f.called());
        Lore.open(p, Lore.Page.FEUD);
        return f;
    }

    /** Переможець не йде з порожніми руками: бере щось одне з того, що випало. Нічого цінного з витривалістю не чіпає. */
    static ItemStack trophy(ServerPlayerEntity p) {
        List<ItemEntity> all = p.getServerWorld().getEntitiesByClass(ItemEntity.class, p.getBoundingBox().expand(3), e -> e.age < 10 && !e.getStack().isDamageable() && !(e.getStack().getItem() instanceof ShadowWeaponItem) && !e.getStack().contains(net.minecraft.component.DataComponentTypes.CONTAINER));
        if (all.isEmpty()) return ItemStack.EMPTY;
        ItemEntity e = all.get(p.getRandom().nextInt(all.size()));
        ItemStack s = e.getStack().copy();
        e.discard();
        return s;
    }

    // ---- Вертається ----

    static void tick(ServerPlayerEntity p, ShadowData d) {
        if (p.age % 80 != 51 || Wonder.off) return;
        Foe f = of(p);
        if (f == null || p.isCreative() || p.isSpectator() || p.isSleeping() || p.hasVehicle() || who(p) != null || Grudge.who(p) != null) return;
        if (d.has(ShadowData.LENT | ShadowData.SPIRIT) || d.has(ShadowData.INSIDE) || d.fighting() || d.dueling() || !Wonder.may(p) || !f.where.equals(p.getWorld().getRegistryKey().getValue().toString())) return;
        ServerWorld w = p.getServerWorld();
        long day = day(p);
        if (f.due > day) return;
        if (WARNED.getOrDefault(p.getUuid(), -1L) != day) { // спершу знак, і лише потім він сам
            WARNED.put(p.getUuid(), day);
            ShadowLogic.say(p, "feud_eve", f.called());
            p.playSoundToPlayer(ModSounds.HEARTBEAT, net.minecraft.sound.SoundCategory.HOSTILE, 0.7f, 0.6f);
            return;
        }
        boolean open = w.isSkyVisible(p.getBlockPos().up());
        if (open && !w.isNight() && w.getDimension().hasSkyLight() || p.getRandom().nextInt(6) != 0) return;
        come(p, f);
    }

    public static Avenger come(ServerPlayerEntity p, Foe f) {
        Vec3d at = Grudge.place(p, ModEntities.AVENGER);
        return at == null ? null : arrive(p, f, at);
    }

    public static Avenger arrive(ServerPlayerEntity p, Foe f, Vec3d at) {
        keep(p, f.due(day(p) + 1)); // якщо гру раптом закриють, він усе одно прийде
        Avenger a = Avenger.create(p, f, at);
        OUT.put(p.getUuid(), a);
        ShadowLogic.say(p, "feud_comes", f.title());
        p.playSoundToPlayer(ModSounds.HEARTBEAT, net.minecraft.sound.SoundCategory.HOSTILE, 1, 0.7f);
        Lore.say(p, Lore.Line.FEUD);
        return a;
    }

    /** Утік: одна рана більше, і ще дещо підгледів. */
    static void escaped(ServerPlayerEntity p, Avenger a) {
        Foe f = a.foe;
        List<String> learned = new ArrayList<>(f.learned);
        for (String s : a.seen) if (!learned.contains(s)) learned.add(s);
        while (learned.size() > KNOWS) learned.remove(0);
        ItemStack held = a.marked.isEmpty() ? f.shard() : a.marked;
        keep(p, new Foe(f.from, f.name, Math.min(TOP, f.rank + 1), a.cut >= 0 ? a.cut : f.cut, Registries.ITEM.getId(held.getItem()).toString(), List.copyOf(learned), day(p) + 1 + p.getRandom().nextInt(2), false, f.where, f.taken));
        OUT.remove(p.getUuid());
    }

    /** Переміг знову: наступного разу прийде певніший себе, але не сильніший. */
    static void triumphed(ServerPlayerEntity p, Avenger a) {
        Foe f = a.foe;
        keep(p, new Foe(f.from, f.name, f.rank, f.cut, f.weapon, f.learned, day(p) + 2, true, f.where, f.taken.isEmpty() ? trophy(p) : f.taken));
        OUT.remove(p.getUuid());
    }

    static void left(ServerPlayerEntity p, Avenger a) {
        keep(p, a.foe.due(day(p) + 1));
        OUT.remove(p.getUuid());
    }

    static void slain(ServerPlayerEntity p) {
        keep(p, null);
        OUT.remove(p.getUuid());
    }

    // ---- Для перевірки ----

    public static void forget(ServerPlayerEntity p) {
        Avenger a = OUT.remove(p.getUuid());
        if (a != null) a.discard();
        keep(p, null);
        FIGHTS.clear();
        WARNED.clear();
    }

    /** Старший на одну зустріч. */
    public static Foe older(ServerPlayerEntity p) {
        Foe f = of(p);
        keep(p, new Foe(f.from, f.name, Math.min(TOP, f.rank + 1), f.cut, f.weapon, f.learned, f.due, f.won, f.where, f.taken));
        return of(p);
    }

    public static void settle(ServerPlayerEntity p) {
        for (Fight f : FIGHTS.values()) if (f.p == p) f.last -= 900;
        fights();
    }
}
