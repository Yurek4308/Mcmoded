package ua.shadowself;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.entity.event.v1.ServerEntityCombatEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.networking.v1.EntityTrackingEvents;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityDimensions;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.Flutterer;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.attribute.DefaultAttributeContainer;
import net.minecraft.entity.attribute.DefaultAttributeRegistry;
import net.minecraft.entity.attribute.EntityAttribute;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.boss.dragon.EnderDragonEntity;
import net.minecraft.entity.damage.DamageTypes;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.mob.FlyingEntity;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.mob.Monster;
import net.minecraft.entity.mob.SlimeEntity;
import net.minecraft.entity.mob.SpiderEntity;
import net.minecraft.entity.mob.WaterCreatureEntity;
import net.minecraft.entity.passive.AbstractHorseEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.registry.Registries;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Чужа шкура: тінь памʼятає кожного, кого здолав господар, і може стати ним. Розмір - який заманеться, від крихітного до велетня.
 * Сили моба лишаються з тобою: павук лазить, кажан літає, а кожен твій удар і навичка дістають його стихію.
 */
public final class Morph {
    public static final int LEVEL = 6;

    /** Що тіло вміє саме. */
    public enum Trait {CLIMB, FLY, GLIDE, WATER, FIRE, JUMP, SWIFT, HEAVY, NIGHT}

    /** Кого здолано й скільки разів, ким був востаннє (найсвіжіший перший), який розмір. */
    public static final class Book {
        private static final Codec<Book> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.unboundedMap(Codec.STRING, Codec.INT).optionalFieldOf("slain", Map.of()).forGetter(b -> b.slain),
                Codec.STRING.listOf().optionalFieldOf("recent", List.of()).forGetter(b -> b.recent),
                Codec.STRING.listOf().optionalFieldOf("tried", List.of()).forGetter(b -> b.tried),
                Codec.BOOL.optionalFieldOf("flies", false).forGetter(b -> b.flies)
        ).apply(i, Book::new));

        final Map<String, Integer> slain;
        final List<String> recent, tried;
        /** Літати навчила подоба, а не режим гри: якщо світ закрився посеред польоту, при вході це забереться назад. */
        boolean flies;

        Book() {
            this(Map.of(), List.of(), List.of(), false);
        }

        private Book(Map<String, Integer> slain, List<String> recent, List<String> tried, boolean flies) {
            this.slain = new LinkedHashMap<>(slain);
            this.recent = new ArrayList<>(recent);
            this.tried = new ArrayList<>(tried);
            this.flies = flies;
        }
    }

    private static final class Now {
        EntityType<?> type;
        int giant, chain, links, told;
        float before = 1;
        boolean flies;
        Vec3d pounce;
    }

    private static AttachmentType<Book> book;
    private static final Map<UUID, Now> ON = new HashMap<>();
    private static final Map<EntityType<?>, Set<Trait>> TRAITS = new HashMap<>();
    private static boolean busy;

    private Morph() {
    }

    static void init() {
        book = AttachmentRegistry.create(ShadowSelf.id("shapes"), b -> b.initializer(Book::new).persistent(Book.CODEC).copyOnDeath());
        ServerEntityCombatEvents.AFTER_KILLED_OTHER_ENTITY.register((w, killer, killed) -> {
            ServerPlayerEntity p = killer instanceof ServerPlayerEntity q ? q : killer instanceof ShadowEntity s && s.ownerId() != null ? w.getServer().getPlayerManager().getPlayer(s.ownerId()) : null;
            if (p != null) learn(p, killed);
        });
        ServerLivingEntityEvents.AFTER_DAMAGE.register((e, source, base, taken, blocked) -> {
            if (!busy && taken > 0 && source.getAttacker() instanceof ServerPlayerEntity p && e != p) infuse(p, e, taken);
        });
        ServerLivingEntityEvents.ALLOW_DAMAGE.register((e, source, amount) -> !(e instanceof ServerPlayerEntity p) || !source.isOf(DamageTypes.FALL) || !soft(p));
        ServerPlayConnectionEvents.JOIN.register((h, sender, server) -> server.execute(() -> {
            Book b = h.player.getAttachedOrCreate(book);
            if (b.flies && !ON.containsKey(h.player.getUuid())) wings(h.player, false);
            list(h.player);
        }));
        ServerPlayConnectionEvents.DISCONNECT.register((h, server) -> {
            Now n = ON.remove(h.player.getUuid());
            if (n != null && n.flies) wings(h.player, false);
        });
        EntityTrackingEvents.START_TRACKING.register((seen, p) -> {
            if (seen instanceof ServerPlayerEntity o && ON.containsKey(o.getUuid())) ServerPlayNetworking.send(p, packet(o));
        });
    }

    static void clear() {
        ON.clear();
        Brew.clear();
        Alloy.clear();
    }

    // ---- Кого вже знає ----

    public static boolean fits(EntityType<?> t, LivingEntity e) {
        return e instanceof MobEntity && !(e instanceof EnderDragonEntity) && !Registries.ENTITY_TYPE.getId(t).getNamespace().equals("shadowself");
    }

    private static void learn(ServerPlayerEntity p, LivingEntity e) {
        if (!fits(e.getType(), e)) return;
        String id = id(e.getType());
        Book b = p.getAttachedOrCreate(book);
        int n = b.slain.merge(id, 1, Integer::sum);
        p.setAttached(book, b);
        if (n > 1) return;
        list(p);
        ShadowData d = ShadowData.get(p);
        if (d.level >= LEVEL) p.sendMessage(Text.translatable("msg.shadowself.shape_new", e.getType().getName(), Text.keybind("key.shadowself.mask")).withColor(ShadowSelf.VIOLET), true);
    }

    static String id(EntityType<?> t) {
        return Registries.ENTITY_TYPE.getId(t).toString();
    }

    public static EntityType<?> type(String id) {
        Identifier i = Identifier.tryParse(id);
        return i == null || !Registries.ENTITY_TYPE.containsId(i) ? null : Registries.ENTITY_TYPE.get(i);
    }

    private static void list(ServerPlayerEntity p) {
        Book b = p.getAttachedOrCreate(book);
        ServerPlayNetworking.send(p, new Net.Shapes(new ArrayList<>(b.slain.keySet()), new ArrayList<>(b.slain.values()), b.recent.isEmpty() ? "" : b.recent.get(0)));
    }

    /** Для перевірки: наче вже здолав. */
    public static void teach(ServerPlayerEntity p, EntityType<?>... types) {
        Book b = p.getAttachedOrCreate(book);
        for (EntityType<?> t : types) b.slain.putIfAbsent(id(t), 1);
        p.setAttached(book, b);
        list(p);
    }

    /** Для перевірки: наче ще нікого не здолав. */
    public static void forget(ServerPlayerEntity p) {
        p.removeAttached(book);
        list(p);
    }

    /** Кого й скільки разів здолано. */
    static Map<String, Integer> slain(ServerPlayerEntity p) {
        return p.getAttachedOrCreate(book).slain;
    }

    public static int known(ServerPlayerEntity p) {
        return p.getAttachedOrCreate(book).slain.size();
    }

    static double base(EntityType<?> t, RegistryEntry<EntityAttribute> a, double other) {
        if (!DefaultAttributeRegistry.hasDefinitionFor(t)) return other;
        @SuppressWarnings("unchecked") DefaultAttributeContainer c = DefaultAttributeRegistry.get((EntityType<? extends LivingEntity>) t);
        return c.has(a) ? c.getBaseValue(a) : other;
    }

    /** З якого рівня тінь утримає таку подобу: чим більше в ній життя, тим важче; крила теж чогось варті. */
    public static int need(EntityType<?> t, boolean flies) {
        double hp = base(t, EntityAttributes.GENERIC_MAX_HEALTH, 20);
        return MathHelper.clamp((int) Math.round((hp - 8) / 2.1) + (flies ? 8 : 0), LEVEL, ShadowData.MAX_LEVEL);
    }

    public static Set<Trait> traits(EntityType<?> t, net.minecraft.world.World w) {
        return TRAITS.computeIfAbsent(t, k -> {
            Set<Trait> s = EnumSet.noneOf(Trait.class);
            Entity e = k.create(w);
            if (e == null) return s;
            boolean bird = k == EntityType.CHICKEN;
            if (e instanceof SpiderEntity || k == EntityType.SILVERFISH || k == EntityType.ENDERMITE) s.add(Trait.CLIMB);
            if (!bird && (e instanceof FlyingEntity || e instanceof Flutterer || k == EntityType.BAT || k == EntityType.VEX || k == EntityType.ALLAY || k == EntityType.WITHER || k == EntityType.BLAZE)) s.add(Trait.FLY);
            if (bird || k == EntityType.CAT || k == EntityType.OCELOT || k == EntityType.BREEZE || s.contains(Trait.FLY)) s.add(Trait.GLIDE);
            if (e instanceof WaterCreatureEntity || k == EntityType.DROWNED || k == EntityType.GUARDIAN || k == EntityType.ELDER_GUARDIAN || k == EntityType.AXOLOTL || k == EntityType.TURTLE || k == EntityType.FROG || k == EntityType.POLAR_BEAR) s.add(Trait.WATER);
            if (k.isFireImmune()) s.add(Trait.FIRE);
            if (e instanceof SlimeEntity || k == EntityType.RABBIT || k == EntityType.GOAT || k == EntityType.FROG || k == EntityType.BREEZE || k == EntityType.CAMEL) s.add(Trait.JUMP);
            if (e instanceof AbstractHorseEntity || k == EntityType.WOLF || k == EntityType.FOX || k == EntityType.CAT || k == EntityType.OCELOT || k == EntityType.RABBIT || k == EntityType.STRIDER) s.add(Trait.SWIFT);
            if (base(k, EntityAttributes.GENERIC_MAX_HEALTH, 20) >= 40 && !s.contains(Trait.FLY) && k != EntityType.ENDERMAN) s.add(Trait.HEAVY);
            if (e instanceof SpiderEntity || k == EntityType.BAT || k == EntityType.CAT || k == EntityType.OCELOT || k == EntityType.FOX || k == EntityType.PHANTOM || k == EntityType.ENDERMAN || k == EntityType.WARDEN) s.add(Trait.NIGHT);
            e.discard();
            return s;
        });
    }

    // ---- Подоба ----

    /** Ким гравець є зараз, або null; працює і на сервері, і на екрані. */
    public static EntityType<?> of(PlayerEntity p) {
        if (p.getWorld() == null) return null;
        if (p.getWorld().isClient) {
            Net.Shape s = Net.SHAPES.get(p.getId());
            return s == null ? null : s.shape();
        }
        Now n = ON.get(p.getUuid());
        return n == null ? null : n.type;
    }

    /** Велетенських одразу трохи меншає, щоб у двері пролазили; далі розмір міняє сам гравець. */
    public static float natural(EntityType<?> t) {
        float h = Math.max(t.getDimensions().height(), t.getDimensions().width() * 0.8f);
        return h > 2.9f ? 2.9f / h : 1;
    }

    public static EntityDimensions body(EntityType<?> t) {
        EntityDimensions d = t.getDimensions();
        float k = natural(t);
        return k == 1 ? d : d.scaled(k);
    }

    private static Net.Shape packet(ServerPlayerEntity p) {
        Now n = ON.get(p.getUuid());
        return new Net.Shape(p.getId(), n == null ? "" : id(n.type));
    }

    private static void tell(ServerPlayerEntity p) {
        Net.Shape m = packet(p);
        ServerPlayNetworking.send(p, m);
        for (ServerPlayerEntity o : PlayerLookup.tracking(p)) if (o != p) ServerPlayNetworking.send(o, m);
    }

    /** Клавіша: назад у себе або в того, ким був востаннє. */
    static void toggle(ServerPlayerEntity p, ShadowData d) {
        if (ON.containsKey(p.getUuid())) {
            leave(p, d, true);
            return;
        }
        Book b = p.getAttachedOrCreate(book);
        if (b.slain.isEmpty()) {
            ShadowLogic.say(p, "shape_none");
            return;
        }
        become(p, d, b.recent.isEmpty() ? b.slain.keySet().iterator().next() : b.recent.get(0), 0);
    }

    /** size 0 - лишити, який є. */
    public static boolean become(ServerPlayerEntity p, ShadowData d, String what, float size) {
        if (what.isEmpty()) {
            leave(p, d, true);
            return true;
        }
        Book b = p.getAttachedOrCreate(book);
        EntityType<?> t = type(what);
        if (t == null || !b.slain.containsKey(what) || !p.isAlive() || p.isSpectator() || p.hasVehicle() || d.has(ShadowData.SPIRIT) || d.has(ShadowData.INSIDE)) return false;
        Set<Trait> can = traits(t, p.getWorld());
        int need = need(t, can.contains(Trait.FLY));
        if (d.level < need) {
            ShadowLogic.say(p, "locked", need);
            return false;
        }
        Now n = ON.get(p.getUuid());
        if (!d.canSpend(n == null ? 12 : 6)) {
            ShadowLogic.say(p, "no_energy");
            return false;
        }
        float want = MathHelper.clamp(size <= 0 ? d.size : size, d.minSize(), d.maxSize());
        while (want > d.minSize() && !room(p, body(t), want)) want = Math.max(d.minSize(), want - 0.1f);
        if (!room(p, body(t), want)) {
            ShadowLogic.say(p, "no_space");
            return false;
        }
        d.energy -= d.cost(n == null ? 12 : 6);
        for (int f : new int[]{ShadowData.FORM, ShadowData.PUDDLE, ShadowData.MEDITATE, ShadowData.WINGS, ShadowData.ARMOR}) d.set(f, false);
        if (n == null) ON.put(p.getUuid(), n = new Now());
        if (n.giant > 0) n.giant = 0;
        n.type = t;
        d.size = want;
        d.set(ShadowData.MORPH, true);
        reshape(p, d);
        b.recent.remove(what);
        b.recent.add(0, what);
        while (b.recent.size() > 6) b.recent.remove(b.recent.size() - 1);
        if (!b.tried.contains(what)) b.tried.add(what);
        p.setAttached(book, b);
        p.calculateDimensions();
        tell(p);
        list(p);
        ShadowLogic.puddle(p, 1.2f, 26);
        ShadowLogic.puff(p, 20);
        ShadowLogic.sound(p, ModSounds.FLOW_IN, 0.8f);
        ShadowLogic.fx(p, Net.Fx.essence(p, Net.Fx.TURN, element(t, p).ordinal(), 0, 1, 22));
        Path.done(p, Path.MASK);
        if (b.tried.size() >= 15) Path.done(p, Path.ALL_MASKS);
        Lore.say(p, Lore.Line.MASK);
        if (Brew.slings(t)) ShadowLogic.say(p, t == EntityType.WITCH ? "sling_witch" : "sling", Text.keybind("key.attack"), Text.keybind("key.sneak"));
        return true;
    }

    /** Нове тіло, а рани ті самі: здоровʼя лишається тією ж часткою, що й було. */
    private static void reshape(ServerPlayerEntity p, ShadowData d) {
        if (!p.isAlive()) return;
        float part = p.getHealth() / p.getMaxHealth();
        ShadowLogic.attributes(p, d);
        p.setHealth(Math.max(1, part * p.getMaxHealth()));
    }

    private static boolean room(ServerPlayerEntity p, EntityDimensions e, float k) {
        double half = e.width() * k / 2 - 0.02;
        return p.getWorld().isSpaceEmpty(p, new Box(p.getX() - half, p.getY() + 0.01, p.getZ() - half, p.getX() + half, p.getY() + e.height() * k, p.getZ() + half));
    }

    static void leave(ServerPlayerEntity p, ShadowData d, boolean loud) {
        Now n = ON.remove(p.getUuid());
        d.set(ShadowData.MORPH, false);
        if (n == null) return;
        if (n.giant > 0) d.size = n.before;
        reshape(p, d);
        ground(p, n);
        p.calculateDimensions();
        tell(p);
        if (!loud) return;
        ShadowLogic.fx(p, Net.Fx.essence(p, Net.Fx.TURN, element(n.type, p).ordinal(), 0, 1, 20));
        ShadowLogic.puddle(p, 1.1f, 24);
        ShadowLogic.puff(p, 16);
        ShadowLogic.sound(p, ModSounds.FLOW_OUT, 0.9f);
    }

    /** Крила забираються разом із подобою, а падіння буде мʼяким. */
    private static void ground(ServerPlayerEntity p, Now n) {
        if (!n.flies) return;
        n.flies = false;
        if (p.isCreative() || p.isSpectator()) return;
        boolean high = p.getAbilities().flying;
        wings(p, false);
        if (high) p.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOW_FALLING, 120, 0, false, false, false));
    }

    private static void wings(ServerPlayerEntity p, boolean on) {
        Book b = p.getAttachedOrCreate(book);
        b.flies = on;
        p.setAttached(book, b);
        if (!on && (p.isCreative() || p.isSpectator())) return;
        p.getAbilities().allowFlying = on;
        if (!on) p.getAbilities().flying = false;
        p.sendAbilitiesUpdate();
    }

    static void tick(ServerPlayerEntity p, ShadowData d) {
        Now n = ON.get(p.getUuid());
        if (n == null) {
            if (d.has(ShadowData.MORPH)) d.set(ShadowData.MORPH, false);
            return;
        }
        // Форма, калюжа й чужа шкура разом не вдягаються: хто останній, той і зверху
        if (!d.has(ShadowData.MORPH) || !p.isAlive() || d.has(ShadowData.FORM) || d.has(ShadowData.PUDDLE) || d.has(ShadowData.SPIRIT) || d.has(ShadowData.INSIDE) || d.has(ShadowData.MEDITATE)) {
            leave(p, d, p.isAlive());
            return;
        }
        if (++n.told % 100 == 0) tell(p);
        Set<Trait> can = traits(n.type, p.getWorld());
        if (can.contains(Trait.FLY)) {
            if (!p.getAbilities().allowFlying && (d.infinite() || d.energy >= Math.min(20, d.maxEnergy() * 0.15f))) {
                n.flies = true;
                wings(p, true);
            }
            if (p.getAbilities().flying && !p.isCreative()) {
                d.energy = Math.max(0, d.energy - d.cost(0.16f * Math.max(0.6f, d.size)));
                if (d.energy <= 0 && n.flies && !d.infinite()) { // сили скінчились: донизу планерує
                    wings(p, false);
                    ShadowLogic.say(p, "no_energy");
                }
            }
        } else if (n.flies) ground(p, n);
        if (p.age % 10 == 0) {
            if (can.contains(Trait.WATER)) {
                effect(p, StatusEffects.WATER_BREATHING, 0);
                if (p.isTouchingWater()) effect(p, StatusEffects.DOLPHINS_GRACE, 0);
            }
            if (can.contains(Trait.FIRE)) effect(p, StatusEffects.FIRE_RESISTANCE, 0);
            if (can.contains(Trait.NIGHT)) p.addStatusEffect(new StatusEffectInstance(StatusEffects.NIGHT_VISION, 240, 0, true, false, false));
        }
        if (can.contains(Trait.GLIDE) && !p.isOnGround() && p.getVelocity().y < -0.35 && !p.isSneaking() && !p.getAbilities().flying) {
            p.setVelocity(p.getVelocity().x, -0.35, p.getVelocity().z);
            p.fallDistance = 0;
        }
        if (n.giant > 0 && --n.giant == 0) {
            d.size = n.before;
            ShadowLogic.puff(p, 18);
            ShadowLogic.sound(p, ModSounds.FLOW_OUT, 1.1f);
        }
        if (n.pounce != null) land(p, d, n);
    }

    private static void effect(ServerPlayerEntity p, RegistryEntry<net.minecraft.entity.effect.StatusEffect> e, int k) {
        p.addStatusEffect(new StatusEffectInstance(e, 30, k, true, false, false));
    }

    /** Чим подоба міняє тіло; 0 - без подоби. Порядок: здоровʼя, шкода, швидкість, стрибок, крок, стійкість, дальність, мʼяке падіння. */
    static double[] body(ServerPlayerEntity p, ShadowData d) {
        Now n = ON.get(p.getUuid());
        double[] r = new double[8];
        if (n == null) return r;
        Set<Trait> can = traits(n.type, p.getWorld());
        double k = d.size, hp = base(n.type, EntityAttributes.GENERIC_MAX_HEALTH, 20), hit = base(n.type, EntityAttributes.GENERIC_ATTACK_DAMAGE, 1), pace = base(n.type, EntityAttributes.GENERIC_MOVEMENT_SPEED, 0.25);
        boolean armed = p.getMainHandStack().getItem() instanceof ShadowWeaponItem;
        r[0] = Math.round(MathHelper.clamp((hp * k - 20) * 0.4, -6, 24));
        r[1] = Math.round(MathHelper.clamp(hit * Math.sqrt(k) * (armed ? 0.3 : 0.8) + (armed ? 0 : d.level * 0.08), 0, 14) * 10) / 10.0;
        r[2] = MathHelper.clamp(pace / 0.25 - 1, -0.15, 0.45) + (can.contains(Trait.SWIFT) ? 0.25 : 0) - MathHelper.clamp((k - 1) * 0.1, -0.15, 0.2) + d.level * 0.004;
        r[3] = (can.contains(Trait.JUMP) ? 0.24 : 0) + MathHelper.clamp((k - 1) * 0.11, -0.08, 0.26);
        r[4] = 0.4 + MathHelper.clamp((k - 1) * 0.5, -0.2, 1.2);
        r[5] = MathHelper.clamp((can.contains(Trait.HEAVY) ? 0.5 : 0) + (k - 1) * 0.35, 0, 1);
        r[6] = MathHelper.clamp((k - 1) * 1.4 + (n.type.getDimensions().width() * natural(n.type) - 0.6) * 0.5, -0.6, 4);
        r[7] = 3 * k + (can.contains(Trait.GLIDE) || can.contains(Trait.JUMP) ? 20 : 0);
        return r;
    }

    private static boolean soft(ServerPlayerEntity p) {
        Now n = ON.get(p.getUuid());
        return n != null && (traits(n.type, p.getWorld()).contains(Trait.GLIDE) || traits(n.type, p.getWorld()).contains(Trait.CLIMB) || n.pounce != null);
    }

    public static boolean climbs(PlayerEntity p) {
        EntityType<?> t = of(p);
        return t != null && traits(t, p.getWorld()).contains(Trait.CLIMB);
    }

    /** Свої своїх не чіпають, доки перший не вдарив. */
    public static boolean fools(MobEntity mob, ServerPlayerEntity p) {
        Now n = ON.get(p.getUuid());
        if (n == null || !(mob instanceof Monster) || mob instanceof Calm || Registries.ENTITY_TYPE.getId(mob.getType()).getNamespace().equals("shadowself")) return false;
        if (mob.getAttacker() == p || p.age - p.getLastAttackTime() < 160 && p.getLastAttackTime() > 0) return false;
        return n.type == mob.getType() || !n.type.getSpawnGroup().isPeaceful();
    }

    // ---- Поєднання: стихія моба в кожному твоєму ударі ----

    /** Скільки ланок у ланцюжку перекидань: кожна додає сили ударам. */
    public static float chain(ServerPlayerEntity p) {
        Now n = ON.get(p.getUuid());
        return n == null || p.age > n.chain ? 1 : 1 + 0.15f * n.links;
    }

    private static final Map<Integer, Long> STRUCK = new HashMap<>();

    private static final Map<EntityType<?>, Absorbed> ELEMENTS = new HashMap<>();

    /** Стихія подоби. */
    static Absorbed element(EntityType<?> t, ServerPlayerEntity p) {
        return ELEMENTS.computeIfAbsent(t, k -> {
            Entity sample = k.create(p.getServerWorld());
            Absorbed a = sample instanceof LivingEntity l ? Absorbed.of(l) : Absorbed.FURY;
            if (sample != null) sample.discard();
            return a;
        });
    }

    private static void infuse(ServerPlayerEntity p, LivingEntity e, float taken) {
        Now n = ON.get(p.getUuid());
        if (n == null) return;
        long now = p.getWorld().getTime();
        Long was = STRUCK.get(e.getId());
        if (was != null && now - was < 9 && now >= was) return;
        if (STRUCK.size() > 200) STRUCK.clear();
        STRUCK.put(e.getId(), now);
        ShadowData d = ShadowData.get(p);
        ServerWorld w = p.getServerWorld();
        float k = (0.6f + 0.4f * d.size) * chain(p), extra = 0;
        Absorbed kind = element(n.type, p);
        switch (kind) {
            case FIRE, FIREBALL -> e.setOnFireFor(3 + 2 * k);
            case WEB -> {
                e.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOWNESS, 50, 2), p);
                e.addStatusEffect(new StatusEffectInstance(StatusEffects.POISON, 50, 0), p);
            }
            case DECAY -> e.addStatusEffect(new StatusEffectInstance(StatusEffects.WITHER, 70, 1), p);
            case WITCH -> {
                e.addStatusEffect(new StatusEffectInstance(StatusEffects.POISON, 80, 1), p);
                p.heal(0.5f);
            }
            case WARP -> {
                if (p.getRandom().nextInt(3) == 0 && e.getMaxHealth() < 100) for (int i = 0; i < 6; i++) { // ворог блимає й лишається спиною
                    Vec3d a = e.getPos().add((p.getRandom().nextFloat() - 0.5) * 7, 0, (p.getRandom().nextFloat() - 0.5) * 7);
                    if (e.teleport(a.x, a.y, a.z, true)) break;
                }
                extra = taken * 0.12f;
            }
            case SONIC, BEAM -> extra = taken * 0.3f;
            case ARROWS -> {
                if (p.getRandom().nextInt(2) == 0) Skills.bolt(p, 2 + d.level * 0.08f, p.getPitch(), p.getYaw(), 2.6f, 1);
            }
            case FIST -> {
                e.addVelocity(0, 0.32 * k, 0);
                e.velocityModified = true;
                extra = taken * 0.12f;
            }
            case BLAST -> {
                for (LivingEntity o : ShadowLogic.enemies(p, e.getPos(), 2.4 * k)) if (o != e) hurt(p, o, taken * 0.4f);
            }
            case HORDE, FEAST -> p.heal(Math.min(1.2f, taken * 0.12f));
            case FANGS -> {
                if (p.getRandom().nextInt(3) == 0) extra = taken * 0.45f;
            }
            case SOAR -> {
                Vec3d off = e.getPos().subtract(p.getPos()).multiply(1, 0, 1).normalize();
                e.addVelocity(off.x * 0.45 * k, 0.24, off.z * 0.45 * k);
                e.velocityModified = true;
            }
            case SWIFT -> p.addStatusEffect(new StatusEffectInstance(StatusEffects.HASTE, 40, 1, true, false, false));
            case FURY -> extra = taken * 0.18f;
        }
        extra += taken * (chain(p) - 1);
        if (extra > 0.05f && e.isAlive()) hurt(p, e, extra);
        ShadowLogic.fx(e, Net.Fx.essence(e, Net.Fx.STRIKE, kind.ordinal(), 0, 1, kind.lasts()));
        Alloy.touch(p, e, kind, taken);
    }

    static void hurt(ServerPlayerEntity p, LivingEntity e, float amount) {
        busy = true;
        try {
            e.timeUntilRegen = 0;
            e.damage(p.getDamageSources().playerAttack(p), amount);
        } finally {
            busy = false;
        }
    }

    // ---- П'ять кнопок ----

    /** Сила самого моба: вибух кріпера, сітка павука, погляд вартового. */
    static boolean power(ServerPlayerEntity p, ShadowData d) {
        Now n = ON.get(p.getUuid());
        Entity e = n == null ? null : n.type.create(p.getWorld());
        if (!(e instanceof LivingEntity l)) return false;
        Absorbed a = Absorbed.of(l);
        e.discard();
        p.swingHand(net.minecraft.util.Hand.MAIN_HAND, true);
        return a.use(p, d);
    }

    /** Стрибок усім тілом: чим більший, тим важче приземлення. */
    static boolean pounce(ServerPlayerEntity p, ShadowData d) {
        Now n = ON.get(p.getUuid());
        if (n == null) return false;
        Vec3d v = p.getRotationVector();
        double k = 0.9 + 0.25 * Math.min(2.2, d.size);
        p.setVelocity(v.x * 1.25 * k, Math.max(0.42, v.y * 0.9 + 0.35), v.z * 1.25 * k);
        p.velocityModified = true;
        n.pounce = p.getPos();
        n.told = 0;
        ShadowLogic.sound(p, ModSounds.WHOOSH, 0.8f);
        ShadowLogic.fx(p, Net.Fx.on(Net.FX_TRAIL, p, 1.2f, 0, 14));
        return true;
    }

    private static void land(ServerPlayerEntity p, ShadowData d, Now n) {
        p.fallDistance = 0;
        double reach = 1.1 + 0.7 * d.size;
        List<LivingEntity> near = ShadowLogic.enemies(p, p.getPos().add(0, p.getHeight() / 2, 0), reach + 0.6);
        boolean down = n.told > 5 && (p.isOnGround() || p.isTouchingWater());
        if (near.isEmpty() && !down && n.told < 60) return;
        n.pounce = null;
        float power = 6 + d.level * 0.3f;
        for (LivingEntity e : ShadowLogic.enemies(p, p.getPos(), reach + 1 + 0.6 * d.size)) {
            Skills.hit(p, e, power * (0.75f + 0.25f * d.size) * chain(p));
            Vec3d off = e.getPos().subtract(p.getPos()).multiply(1, 0, 1).normalize();
            e.addVelocity(off.x * 0.5, 0.3, off.z * 0.5);
            e.velocityModified = true;
        }
        ShadowLogic.fx(p, Net.Fx.essence(p.getPos(), Net.Fx.LAND, 0, (float) (reach + 1 + 0.6 * d.size), 20));
        ShadowLogic.sound(p, ModSounds.SLAM, Math.max(0.6f, 1.2f - 0.2f * d.size));
    }

    /** Перекинутися посеред бою в того, ким був перед тим: сила одразу готова, а удари з кожною ланкою важчі. */
    static boolean shift(ServerPlayerEntity p, ShadowData d) {
        Now n = ON.get(p.getUuid());
        List<String> last = p.getAttachedOrCreate(book).recent;
        if (n == null) return false;
        if (last.size() < 2) {
            ShadowLogic.say(p, "shape_one");
            return false;
        }
        int links = p.age <= n.chain ? Math.min(3, n.links + 1) : 1;
        // Три останні подоби ходять колом
        String next = last.get(Math.min(2, last.size() - 1));
        if (!become(p, d, next, 0)) return false;
        n.links = links;
        n.chain = p.age + 90;
        d.readyAt[Skill.POWER.ordinal()] = 0;
        ServerPlayNetworking.send(p, new Net.Cooldown(Skill.POWER.ordinal(), 0));
        for (LivingEntity e : ShadowLogic.enemies(p, p.getPos(), 3 + d.size)) Skills.hit(p, e, (3 + d.level * 0.12f) * chain(p));
        ShadowLogic.fx(p, Net.Fx.at(Net.FX_BURST, p.getPos().add(0, p.getHeight() / 2, 0), 1.6f + 0.5f * d.size, 0, 12));
        if (links >= 3) Path.done(p, Path.SHIFTER);
        return true;
    }

    /** На вісім секунд - удвічі більший. */
    static boolean grow(ServerPlayerEntity p, ShadowData d) {
        Now n = ON.get(p.getUuid());
        if (n == null || n.giant > 0) return false;
        float want = d.size * 2;
        while (want > d.size * 1.2f && !room(p, body(n.type), want)) want -= 0.1f;
        if (want <= d.size * 1.2f) {
            ShadowLogic.say(p, "no_space");
            return false;
        }
        n.before = d.size;
        n.giant = Mastery.lasts(160);
        d.size = want;
        p.heal(4);
        p.addStatusEffect(new StatusEffectInstance(StatusEffects.RESISTANCE, 160, 0, false, false, true));
        Skills.burst(p, p.getPos(), 2.5 + 1.2 * want, 6 + d.level * 0.25f);
        ShadowLogic.fx(p, Net.Fx.essence(p, Net.Fx.RISE, element(n.type, p).ordinal(), 0, 1, 28));
        ShadowLogic.sound(p, ModSounds.FLOW_IN, 0.5f);
        return true;
    }

    /** Кличе свою зграю, і вся вона в тій самій подобі. */
    static boolean brood(ServerPlayerEntity p, ShadowData d) {
        for (int i = 0; i < 3 + d.level / 17 + Mastery.more(2); i++) ShadowEntity.release(p, d, ShadowEntity.Mode.GUARD, p.getPos()).temporary(Mastery.lasts(520));
        Now n = ON.get(p.getUuid());
        if (n != null) ShadowLogic.fx(p, Net.Fx.essence(p, Net.Fx.CALL, element(n.type, p).ordinal(), 0, Math.max(0.9f, p.getWidth()), 40));
        return true;
    }

    /** Для перевірки в грі. */
    public static String state(ServerPlayerEntity p) {
        Now n = ON.get(p.getUuid());
        ShadowData d = ShadowData.get(p);
        return n == null ? "self" : id(n.type) + " size " + d.size + " giant " + n.giant + " links " + n.links + " box " + p.getWidth() + "x" + p.getHeight() + " eye " + p.getStandingEyeHeight();
    }
}
