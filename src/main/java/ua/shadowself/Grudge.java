package ua.shadowself;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.LoreComponent;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.SpawnReason;
import net.minecraft.entity.attribute.EntityAttributeInstance;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.projectile.ProjectileEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.item.RangedWeaponItem;
import net.minecraft.registry.Registries;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.MutableText;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.Heightmap;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Кривий. Ворог, що вижив у бою з тобою, вертається за день чи два: зі шрамом, з ім'ям і з тим, чого навчився.
 * Чим його били минулого разу, від того він тепер затуляється, тож доводиться бити інакше або ловити мить.
 */
public final class Grudge {
    /** Чим б'є гравець: лезом чи кулаком, стрілою здалеку, навичкою, чужими руками. */
    public enum Way {
        STEEL, SHOT, SKILL, PACK;

        public String id() {
            return name().toLowerCase(java.util.Locale.ROOT);
        }
    }

    /** Той, кого ще зустрінеш. ways - чого вже навчився, due - котрого дня прийде, won - востаннє переміг він. */
    public record Foe(String type, int name, int scars, int ways, long due, boolean won, String where) {
        static final Codec<Foe> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.STRING.fieldOf("type").forGetter(Foe::type), Codec.INT.fieldOf("name").forGetter(Foe::name), Codec.INT.fieldOf("scars").forGetter(Foe::scars), Codec.INT.fieldOf("ways").forGetter(Foe::ways),
                Codec.LONG.fieldOf("due").forGetter(Foe::due), Codec.BOOL.fieldOf("won").forGetter(Foe::won), Codec.STRING.fieldOf("where").forGetter(Foe::where)).apply(i, Foe::new));

        public MutableText title() {
            return Text.translatable("grudge.shadowself.name." + name);
        }
    }

    private static final class Fight {
        MobEntity m;
        ServerPlayerEntity p;
        final float[] ways = new float[Way.values().length];
        float dealt;
        long last;

        int best() {
            int b = 0;
            for (int i = 1; i < ways.length; i++) if (ways[i] > ways[b]) b = i;
            return b;
        }
    }

    private static final class Out {
        MobEntity m;
        ServerPlayerEntity p;
        Foe foe;
        Fight fight = new Fight();
        int t, dodge, told = -1000;
        /** Доки захист тріснутий і доки він розкритий після власного замаху. */
        long cracked = -1, open = -1;
        boolean ran;
        /** Скільки ще стоятиме навколішки; скільки вже йде геть помилуваний, -1 - не йде. */
        int kneels, freed = -1;
        /** Випад: скільки ще замахується, скільки летить, скільки кидків лишилось і скільки відпочиває. */
        int wind, air, chain, cool = 60;
        Wits.Mind mind;
    }

    private static final int NAMES = 12, MOST = 3, TOP = 3;
    private static final Identifier MORE = ShadowSelf.id("grudge");
    private static AttachmentType<List<Foe>> type;
    private static AttachmentType<Long> last;
    private static AttachmentType<Boolean> mark;
    private static final Map<UUID, Fight> FIGHTS = new HashMap<>();
    private static final Map<UUID, Out> OUT = new HashMap<>();
    private static final List<MobEntity> STALE = new ArrayList<>();
    private static boolean busy;

    private Grudge() {
    }

    static void init() {
        type = AttachmentRegistry.create(ShadowSelf.id("grudges"), b -> b.persistent(Foe.CODEC.listOf()).copyOnDeath());
        last = AttachmentRegistry.create(ShadowSelf.id("grudge_day"), b -> b.persistent(Codec.LONG).copyOnDeath());
        mark = AttachmentRegistry.create(ShadowSelf.id("grudge_mob"), b -> b.persistent(Codec.BOOL));
        ServerLivingEntityEvents.ALLOW_DAMAGE.register(Grudge::guard);
        ServerLivingEntityEvents.AFTER_DAMAGE.register((e, source, base, taken, blocked) -> {
            if (!(source.getAttacker() instanceof ServerPlayerEntity p) || !(e instanceof MobEntity m) || taken <= 0) return;
            Out o = OUT.get(m.getUuid());
            if (o == null && (Wonder.off || !Dread.plain(m))) return;
            Fight f = o != null ? o.fight : FIGHTS.computeIfAbsent(m.getUuid(), k -> new Fight());
            f.m = m;
            f.p = p;
            f.last = m.getWorld().getTime();
            f.dealt += taken;
            f.ways[way(source, p).ordinal()] += taken;
        });
        UseEntityCallback.EVENT.register((player, world, hand, entity, hit) -> {
            if (world.isClient || !(player instanceof ServerPlayerEntity p) || !(entity instanceof MobEntity m)) return ActionResult.PASS;
            Out o = OUT.get(m.getUuid());
            if (o == null || o.kneels <= 0 || o.p != p) return ActionResult.PASS;
            spare(o);
            return ActionResult.SUCCESS;
        });
        ServerLivingEntityEvents.AFTER_DEATH.register((e, source) -> {
            FIGHTS.remove(e.getUuid());
            Out o = OUT.remove(e.getUuid());
            if (o != null) fell(o, source);
            if (e instanceof ServerPlayerEntity p && source.getAttacker() instanceof MobEntity m) beat(m, p);
        });
        ServerEntityEvents.ENTITY_LOAD.register((e, w) -> { // світ закрили, поки він був тут: прийде іншим разом
            if (e instanceof MobEntity m && m.getAttachedOrElse(mark, false) && !OUT.containsKey(m.getUuid())) STALE.add(m);
        });
        ServerPlayConnectionEvents.DISCONNECT.register((h, s) -> {
            for (Out o : new ArrayList<>(OUT.values())) if (o.p == h.player) {
                if (o.freed >= 0) o.m.discard();
                else withdraw(o, 1);
            }
        });
        ServerTickEvents.END_SERVER_TICK.register(s -> {
            STALE.forEach(Entity::discard);
            STALE.clear();
            if (s.getTicks() % 40 == 13) fights();
            for (Out o : new ArrayList<>(OUT.values())) if (!step(o)) OUT.remove(o.m.getUuid());
        });
    }

    static void clear() {
        FIGHTS.clear();
        OUT.clear();
        STALE.clear();
    }

    static long day(ServerPlayerEntity p) {
        return p.getServer().getOverworld().getTimeOfDay() / 24000;
    }

    public static List<Foe> of(ServerPlayerEntity p) {
        return p.getAttachedOrElse(type, List.of());
    }

    static boolean back(MobEntity m) {
        return OUT.containsKey(m.getUuid());
    }

    static Way way(DamageSource source, ServerPlayerEntity p) {
        Entity by = source.getSource();
        if (by instanceof ProjectileEntity) return Way.SHOT;
        if (Mastery.now != null) return Way.SKILL;
        return by == null || by == p ? Way.STEEL : Way.PACK;
    }

    // ---- Хто вижив ----

    private static void fights() {
        for (Iterator<Fight> i = FIGHTS.values().iterator(); i.hasNext(); ) {
            Fight f = i.next();
            if (f.p.isDisconnected() || f.p.isRemoved()) {
                i.remove();
                continue;
            }
            long quiet = f.p.getWorld().getTime() - f.last;
            boolean gone = f.m.isRemoved() || f.m.getWorld() != f.p.getWorld();
            if (!gone && (quiet < 300 || f.m.squaredDistanceTo(f.p) < 14 * 14 || Dread.runs(f.m))) continue;
            i.remove();
            if (f.m.isAlive() || gone && f.m.getHealth() > 0) survived(f, gone);
        }
    }

    private static void survived(Fight f, boolean gone) {
        ServerPlayerEntity p = f.p;
        if (f.dealt < f.m.getMaxHealth() * 0.35f || !p.isAlive() || p.isCreative()) return;
        boolean first = p.getAttachedOrElse(last, -1L) < 0;
        if (day(p) <= p.getAttachedOrElse(last, -1L) || !Wonder.may(p) || p.getRandom().nextFloat() > (first ? 0.7f : 0.35f)) return;
        remember(p, f.m, f.best(), 0, 0, false);
        if (!gone) f.m.discard();
    }

    /** Утік від тебе живий: зі страху чи поранений. */
    static void escaped(MobEntity m, ServerPlayerEntity p, boolean sure) {
        Out o = OUT.remove(m.getUuid());
        Fight f = FIGHTS.remove(m.getUuid());
        if (o != null) {
            remember(p, m, o.fight.best(), o.foe.scars, o.foe.ways, false, o.foe.name);
            m.discard();
            return;
        }
        if (Wonder.off || !Dread.plain(m) || day(p) <= p.getAttachedOrElse(last, -1L) || !sure && p.getRandom().nextFloat() > 0.5f) return;
        remember(p, m, f == null ? Way.STEEL.ordinal() : f.best(), 0, 0, false);
        m.discard();
    }

    /** Переміг тебе: такий теж прийде, і вже зверхній. */
    private static void beat(MobEntity m, ServerPlayerEntity p) {
        Out o = OUT.remove(m.getUuid());
        Fight f = FIGHTS.remove(m.getUuid());
        if (o != null) {
            keep(p, new Foe(o.foe.type, o.foe.name, o.foe.scars, o.foe.ways, day(p) + 2, true, o.foe.where));
            m.discard();
        } else if (!Wonder.off && f != null && Dread.plain(m) && day(p) > p.getAttachedOrElse(last, -1L) && Wonder.may(p)) {
            remember(p, m, f.best(), 0, 0, true);
            m.discard();
        }
    }

    private static void remember(ServerPlayerEntity p, MobEntity m, int way, int scars, int ways, boolean won) {
        remember(p, m, way, scars, ways, won, p.getRandom().nextInt(NAMES));
    }

    /** Затаїв. Той самий ворог може приходити тричі, і щоразу вміє більше. */
    public static void remember(ServerPlayerEntity p, MobEntity m, int way, int scars, int ways, boolean won, int name) {
        List<Foe> all = of(p);
        for (int i = 0; scars == 0 && i < NAMES && taken(all, name); i++) name = (name + 1) % NAMES;
        keep(p, new Foe(Registries.ENTITY_TYPE.getId(m.getType()).toString(), name, Math.min(TOP, scars + 1), ways | 1 << way, day(p) + 1 + p.getRandom().nextInt(2), won, m.getWorld().getRegistryKey().getValue().toString()));
        p.setAttached(last, day(p));
        ShadowLogic.say(p, scars > 0 ? "grudge_again" : "grudge", m.getType().getName());
        Lore.open(p, Lore.Page.GRUDGE);
    }

    private static boolean taken(List<Foe> all, int name) {
        for (Foe f : all) if (f.name == name) return true;
        return false;
    }

    private static void keep(ServerPlayerEntity p, Foe f) {
        List<Foe> all = new ArrayList<>(of(p));
        all.removeIf(o -> o.name == f.name);
        while (all.size() >= MOST) all.remove(0);
        all.add(f);
        p.setAttached(type, List.copyOf(all));
    }

    // ---- Вертається ----

    static void tick(ServerPlayerEntity p, ShadowData d) {
        if (p.age % 80 != 37 || Wonder.off || of(p).isEmpty() || p.isCreative() || p.isSpectator() || p.isSleeping() || p.hasVehicle()) return;
        if (d.has(ShadowData.LENT | ShadowData.SPIRIT) || d.has(ShadowData.INSIDE) || d.fighting() || d.dueling() || !Wonder.may(p)) return;
        for (Out o : OUT.values()) if (o.p == p) return;
        ServerWorld w = p.getServerWorld();
        boolean open = w.isSkyVisible(p.getBlockPos().up());
        if (open && !w.isNight() && w.getDimension().hasSkyLight() || p.getRandom().nextInt(6) != 0) return;
        String here = w.getRegistryKey().getValue().toString();
        for (Foe f : of(p)) if (f.due <= day(p) && f.where.equals(here)) {
            come(p, f);
            return;
        }
    }

    /** Прийшов. null - нема де стати. */
    public static MobEntity come(ServerPlayerEntity p, Foe f) {
        ServerWorld w = p.getServerWorld();
        EntityType<?> t = Registries.ENTITY_TYPE.getOrEmpty(Identifier.of(f.type)).orElse(null);
        Vec3d at = t == null ? null : place(p, t);
        if (at == null || !(t.create(w) instanceof MobEntity m)) return null;
        m.refreshPositionAndAngles(at.x, at.y, at.z, p.getYaw(), 0);
        return arrive(p, f, m);
    }

    public static MobEntity arrive(ServerPlayerEntity p, Foe f, MobEntity m) {
        ServerWorld w = p.getServerWorld();
        m.initialize(w, w.getLocalDifficulty(m.getBlockPos()), SpawnReason.EVENT, null);
        if (m instanceof net.minecraft.entity.mob.ZombieEntity z) z.setBaby(false);
        m.setAttached(mark, true);
        m.setPersistent();
        m.setCustomName(f.title());
        m.setCanPickUpLoot(false);
        grow(m, EntityAttributes.GENERIC_MAX_HEALTH, 0.45 * f.scars);
        grow(m, EntityAttributes.GENERIC_ATTACK_DAMAGE, 0.2 * f.scars);
        grow(m, EntityAttributes.GENERIC_MOVEMENT_SPEED, 0.05 * f.scars);
        EntityAttributeInstance far = m.getAttributeInstance(EntityAttributes.GENERIC_FOLLOW_RANGE);
        if (far != null) far.setBaseValue(Math.max(48, far.getBaseValue()));
        m.setHealth(m.getMaxHealth());
        dress(m, f);
        Out o = new Out();
        o.m = m;
        o.p = p;
        o.foe = f;
        o.fight.ways[0] = 0.01f;
        OUT.put(m.getUuid(), o);
        w.spawnEntity(m);
        keep(p, new Foe(f.type, f.name, f.scars, f.ways, day(p) + 2, f.won, f.where)); // якщо гру раптом закриють, він усе одно прийде
        m.setTarget(p);
        Dread.tell(m);
        ShadowLogic.say(p, f.won ? "grudge_proud" : "grudge_back", f.title(), m.getType().getName());
        p.playSoundToPlayer(ModSounds.HEARTBEAT, net.minecraft.sound.SoundCategory.HOSTILE, 0.8f, 0.7f);
        Lore.say(p, Lore.Line.GRUDGE);
        return m;
    }

    private static void grow(MobEntity m, net.minecraft.registry.entry.RegistryEntry<net.minecraft.entity.attribute.EntityAttribute> a, double k) {
        EntityAttributeInstance i = m.getAttributeInstance(a);
        if (i == null) return;
        i.removeModifier(MORE);
        i.addPersistentModifier(new net.minecraft.entity.attribute.EntityAttributeModifier(MORE, k, net.minecraft.entity.attribute.EntityAttributeModifier.Operation.ADD_MULTIPLIED_BASE));
    }

    /** Що він тепер носить: з цього й видно, чого навчився. */
    static void dress(MobEntity m, Foe f) {
        wear(m, EquipmentSlot.HEAD, has(f, Way.SKILL) ? Items.GOLDEN_HELMET : has(f, Way.SHOT) ? Items.IRON_HELMET : Items.LEATHER_HELMET);
        if (has(f, Way.STEEL)) {
            wear(m, EquipmentSlot.CHEST, Items.IRON_CHESTPLATE);
            if (!(m.getMainHandStack().getItem() instanceof RangedWeaponItem)) wear(m, EquipmentSlot.OFFHAND, Items.SHIELD);
        } else if (has(f, Way.SHOT)) wear(m, EquipmentSlot.CHEST, Items.CHAINMAIL_CHESTPLATE);
        if (has(f, Way.PACK)) {
            wear(m, EquipmentSlot.LEGS, Items.IRON_LEGGINGS);
            wear(m, EquipmentSlot.FEET, Items.IRON_BOOTS);
        }
    }

    private static void wear(MobEntity m, EquipmentSlot slot, Item i) {
        m.equipStack(slot, new ItemStack(i));
        m.setEquipmentDropChance(slot, 0);
    }

    static boolean has(Foe f, Way w) {
        return (f.ways >> w.ordinal() & 1) != 0;
    }

    static Vec3d place(ServerPlayerEntity p, EntityType<?> t) {
        ServerWorld w = p.getServerWorld();
        if (w.getDifficulty() == net.minecraft.world.Difficulty.PEACEFUL) return null;
        boolean sky = w.getDimension().hasSkyLight() && w.isSkyVisible(p.getBlockPos().up());
        for (int i = 0; i < 40; i++) {
            double a = Math.toRadians(p.getYaw() + 90 + 180 + (p.getRandom().nextDouble() - 0.5) * (i < 20 ? 160 : 360)), r = (sky ? 15 : 9) + p.getRandom().nextInt(9);
            int x = MathHelper.floor(p.getX() + Math.cos(a) * r), z = MathHelper.floor(p.getZ() + Math.sin(a) * r);
            if (!w.isChunkLoaded(x >> 4, z >> 4)) continue;
            int from = sky ? w.getTopY(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, x, z) : p.getBlockY() + 4;
            for (int y = from; y >= from - (sky ? 0 : 9); y--) {
                BlockPos b = new BlockPos(x, y, z);
                if (Math.abs(y - p.getBlockY()) > 12 || !w.getBlockState(b.down()).isSolidBlock(w, b.down()) || !w.getFluidState(b).isEmpty()) continue;
                Box box = t.getSpawnBox(x + 0.5, y, z + 0.5);
                if (w.isSpaceEmpty(box)) return new Vec3d(x + 0.5, y, z + 0.5);
            }
        }
        return null;
    }

    // ---- Бій ----

    /** false - удар не пройшов: цього він уже навчився. */
    private static boolean guard(LivingEntity e, DamageSource source, float amount) {
        if (busy || !(e instanceof MobEntity m)) return true;
        Out o = OUT.get(m.getUuid());
        if (o == null || !(source.getAttacker() instanceof ServerPlayerEntity p)) return true;
        Way way = way(source, p);
        long now = m.getWorld().getTime();
        if (o.freed >= 0) return false;
        if (o.kneels > 0) { // добити може лише твоя рука, і лише свідомо: замах, що вже летів, не рахується
            if (o.kneels > KNEELS - 18 || way == Way.PACK) return false;
            m.setHealth(Math.min(m.getHealth(), 0.5f));
            return true;
        }
        if (!has(o.foe, way)) {
            o.cracked = now + 60; // несподіване збиває з пантелику, і на мить проходить будь-що
            return true;
        }
        Vec3d to = p.getPos().subtract(m.getPos()).multiply(1, 0, 1);
        boolean behind = to.lengthSquared() > 0.01 && to.normalize().dotProduct(Vec3d.fromPolar(0, m.bodyYaw)) < -0.2;
        if (now < o.cracked || now < o.open || way == Way.STEEL && behind || way == Way.SHOT && !m.isOnGround()) return true;
        busy = true;
        try {
            m.damage(source, amount * 0.22f);
        } finally {
            busy = false;
        }
        m.playSound(way == Way.SKILL ? SoundEvents.BLOCK_AMETHYST_BLOCK_HIT : SoundEvents.ITEM_SHIELD_BLOCK, 0.9f, 0.8f + m.getRandom().nextFloat() * 0.3f);
        Vec3d at = m.getPos().add(0, m.getHeight() * 0.62, 0).add(to.normalize().multiply(m.getWidth() * 0.6));
        ((ServerWorld) m.getWorld()).spawnParticles(ModParticles.SPARK, at.x, at.y, at.z, 9, 0.12, 0.18, 0.12, 0.09);
        if (p.age - o.told > 120 || p.age < o.told) {
            o.told = p.age;
            ShadowLogic.say(p, "grudge_knows." + way.id(), o.foe.title());
        }
        return false;
    }

    /** Звичайний зомбі так не вміє: присідає, замахується й кидається через пів кімнати, а досвідчений ще й не раз. */
    private static void lunges(Out o, ServerWorld w, long now) {
        MobEntity m = o.m;
        LivingEntity t = m.getTarget();
        if (Wits.level(m) == 0 || !(m instanceof net.minecraft.entity.mob.HostileEntity) || m instanceof net.minecraft.entity.mob.CreeperEntity || t == null || !t.isAlive()) return;
        if (o.mind == null) o.mind = new Wits.Mind(m);
        o.mind.tick();
        if (o.wind > 0) {
            m.getNavigation().stop();
            m.lookAtEntity(t, 40, 40);
            m.setBodyYaw(m.getYaw());
            if (o.wind % 3 == 0) w.spawnParticles(ModParticles.SPARK, m.getX(), m.getY() + m.getHeight() * 0.7, m.getZ(), 4, 0.25, 0.2, 0.25, 0.05);
            if (--o.wind > 0) return;
            Vec3d to = o.mind.aim(t, 7).subtract(m.getPos()).multiply(1, 0, 1);
            double k = Math.min(1.15, to.length() * 0.16);
            to = to.normalize();
            m.setVelocity(to.x * k, 0.34, to.z * k);
            m.velocityModified = true;
            m.swingHand(net.minecraft.util.Hand.MAIN_HAND, true);
            o.mind.next();
            o.air = 15;
            ShadowLogic.fx(m, Net.Fx.on(Net.FX_TRAIL, m, 1, 0, 12));
            ShadowLogic.sound(m, ModSounds.WHOOSH, 1);
            return;
        }
        if (o.air > 0) {
            o.air--;
            boolean hit = m.squaredDistanceTo(t) < 2.2 * 2.2 && Math.abs(t.getY() - m.getY()) < 1.8;
            if (hit) {
                double by = m.getAttributes().hasAttribute(net.minecraft.entity.attribute.EntityAttributes.GENERIC_ATTACK_DAMAGE) ? m.getAttributeValue(net.minecraft.entity.attribute.EntityAttributes.GENERIC_ATTACK_DAMAGE) : 4;
                if (t.damage(m.getDamageSources().mobAttack(m), (float) by * 1.15f)) t.takeKnockback(0.6, m.getX() - t.getX(), m.getZ() - t.getZ());
                m.setVelocity(m.getVelocity().multiply(0.2, 1, 0.2));
            }
            if (!hit && o.air > 0) return;
            o.air = 0;
            o.mind.learns();
            if (--o.chain > 0 && m.squaredDistanceTo(t) < 81) {
                o.wind = 8;
                o.mind.eyes(t);
                return;
            }
            o.open = Math.max(o.open, now + Wits.BREATH); // видихся: щит опущено
            o.mind.tires(Wits.BREATH);
            o.cool = Wits.rest(m, 80);
            return;
        }
        double far = m.distanceTo(t);
        if (--o.cool > 0 || far < 2.8 || far > 7.5 || !m.isOnGround() || !m.canSee(t)) return;
        o.wind = 14;
        o.chain = m.getRandom().nextFloat() < Wits.eager(m, 0.1f * o.foe.scars) ? 1 + Math.min(2, Math.max(1, o.foe.scars)) : 1;
        if (o.chain > 1) o.mind.opens(o.chain);
        o.mind.eyes(t);
        ShadowLogic.sound(m, ModSounds.CHARGE, 1.3f);
    }

    private static boolean step(Out o) {
        MobEntity m = o.m;
        ServerPlayerEntity p = o.p;
        o.t++;
        if (!m.isAlive()) return true; // прибере подія смерті
        if (m.isRemoved() || p.isDisconnected() || p.getWorld() != m.getWorld()) {
            if (o.freed >= 0) m.discard();
            else withdraw(o, 1);
            return false;
        }
        if (Dread.runs(m)) return true;
        if (o.kneels > 0 || o.freed >= 0) return yields(o);
        ServerWorld w = (ServerWorld) m.getWorld();
        long now = w.getTime();
        lunges(o, w, now);
        if (m.handSwinging && m.handSwingTicks <= 1) o.open = now + 14; // щойно замахнувся: щит опущено
        if (m.getTarget() == null && p.isAlive() && !p.isCreative() && !p.isSpectator() && o.t % 10 == 0 && m.squaredDistanceTo(p) < 44 * 44) m.setTarget(p);
        if (o.dodge > 0) o.dodge--;
        else if (has(o.foe, Way.SHOT) && m.isOnGround() && aimed(o, w)) {
            Vec3d in = p.getPos().subtract(m.getPos()).multiply(1, 0, 1).normalize();
            double s = m.getRandom().nextBoolean() ? 1 : -1;
            m.setVelocity(-in.z * s * 0.55, 0.28, in.x * s * 0.55);
            m.velocityModified = true;
            ShadowLogic.sound(m, ModSounds.WHOOSH, 1.3f);
            o.dodge = 26 - 4 * o.foe.scars;
        }
        // Обпікся вдруге: ще встигне навчитися
        if (!o.ran && o.t > 60 && m.getHealth() < m.getMaxHealth() * 0.3f) {
            o.ran = true;
            if (o.foe.scars >= TOP || !o.foe.won && m.getRandom().nextFloat() < 0.6f) {
                kneel(o);
                return true;
            }
            if (m.getRandom().nextFloat() < 0.55f) {
                ShadowLogic.say(p, "grudge_runs", o.foe.title());
                Dread.begin(m, p, false);
                return true;
            }
        }
        if (o.t % 40 == 0 && (o.t > 20 * 60 * 6 || w.getDimension().hasSkyLight() && w.isDay() && w.isSkyVisible(m.getBlockPos().up()) && o.t > 400) && m.squaredDistanceTo(p) > 9) { // розвиднілося: піде, але не забуде
            ShadowLogic.say(p, "grudge_leaves", o.foe.title());
            withdraw(o, 2);
            return false;
        }
        return true;
    }

    // ---- Здається ----

    private static final int KNEELS = 230;

    private static void kneel(Out o) {
        MobEntity m = o.m;
        o.kneels = KNEELS;
        m.setTarget(null);
        m.getNavigation().stop();
        m.setHealth(Math.max(m.getHealth(), 2));
        if (m.hasVehicle()) m.stopRiding();
        Dread.tell(m);
        m.playSound(SoundEvents.ITEM_ARMOR_EQUIP_CHAIN.value(), 1, 0.6f);
        ShadowLogic.say(o.p, "grudge_kneels", o.foe.title());
        Lore.say(o.p, Lore.Line.KNEELS);
    }

    /** Кого зараз не б'ють: хто здався і хто прийшов по дружбі. */
    static boolean peace(Entity e) {
        return e instanceof MobEntity m && (kneels(m) || Pals.ours(m) || Bout.puppet(m));
    }

    static boolean kneels(MobEntity m) {
        Out o = OUT.isEmpty() ? null : OUT.get(m.getUuid());
        return o != null && (o.kneels > 0 || o.freed >= 0);
    }

    /** Він більше не б'ється. Не вдариш, доки стоїть навколішки, і це вже відповідь. */
    private static boolean yields(Out o) {
        MobEntity m = o.m;
        m.setTarget(null);
        m.setAttacking(false);
        m.setFireTicks(0);
        if (m instanceof net.minecraft.entity.mob.CreeperEntity c) c.setFuseSpeed(-1);
        ((ua.shadowself.mixin.MobEntityAccessor) m).shadowself$goals().disableControl(net.minecraft.entity.ai.goal.Goal.Control.MOVE);
        if (o.kneels > 0) {
            m.getNavigation().stop();
            m.setVelocity(0, Math.min(0, m.getVelocity().y), 0);
            m.getLookControl().lookAt(o.p.getX(), o.p.getY() - 1, o.p.getZ(), 10, 40);
            if (o.kneels == KNEELS - 50) ShadowLogic.say(o.p, "grudge_choose", o.foe.title());
            if (--o.kneels == 0) spare(o);
            return true;
        }
        o.freed++;
        if (o.freed < 30) {
            m.getNavigation().stop();
            m.getLookControl().lookAt(o.p, 30, 30);
        } else if (o.freed % 10 == 4) Pals.away(m, o.p);
        if (o.freed < 130 && (o.freed < 70 || m.squaredDistanceTo(o.p) < 15 * 15)) return true;
        ShadowLogic.puff(m, 12);
        m.discard();
        return false;
    }

    private static void spare(Out o) {
        ServerPlayerEntity p = o.p;
        o.kneels = 0;
        o.freed = 0;
        List<Foe> left = new ArrayList<>(of(p));
        left.removeIf(x -> x.name == o.foe.name);
        p.setAttached(type, List.copyOf(left));
        Pals.spared(p, o.foe);
        Dread.tell(o.m);
        ShadowLogic.say(p, "grudge_spared", o.foe.title());
        ShadowLogic.task(p, "mercy", 0.12f);
        Path.done(p, Path.MERCY);
        Lore.open(p, Lore.Page.MERCY);
        Lore.say(p, Lore.Line.PARDON);
        p.playSoundToPlayer(ModSounds.SOUL, net.minecraft.sound.SoundCategory.NEUTRAL, 0.7f, 1.1f);
    }

    /** Для перевірки: стає навколішки просто зараз. */
    public static void surrender(ServerPlayerEntity p) {
        for (Out o : OUT.values()) if (o.p == p) kneel(o);
    }

    private static boolean aimed(Out o, ServerWorld w) {
        MobEntity m = o.m;
        if (o.p.isUsingItem() && o.p.getActiveItem().getItem() instanceof RangedWeaponItem && o.p.getItemUseTime() > 16) {
            Vec3d to = m.getEyePos().subtract(o.p.getEyePos()).normalize();
            if (to.dotProduct(o.p.getRotationVector()) > 0.985 && o.t % 12 == 0) return true;
        }
        for (ProjectileEntity a : w.getEntitiesByClass(ProjectileEntity.class, m.getBoundingBox().expand(7), a -> a.getOwner() == o.p && a.getVelocity().lengthSquared() > 0.2)) {
            Vec3d to = m.getPos().add(0, m.getHeight() / 2, 0).subtract(a.getPos());
            if (a.getVelocity().normalize().dotProduct(to.normalize()) > 0.9) return m.getRandom().nextInt(3) != 0;
        }
        return false;
    }

    private static void withdraw(Out o, int days) {
        OUT.remove(o.m.getUuid());
        keep(o.p, new Foe(o.foe.type, o.foe.name, o.foe.scars, o.foe.ways, day(o.p) + days, false, o.foe.where));
        if (!o.m.isRemoved()) {
            ShadowLogic.puff(o.m, 14);
            o.m.discard();
        }
    }

    /** Дістав свого. На пам'ять лишає річ, з якою прийшов. */
    private static void fell(Out o, DamageSource source) {
        MobEntity m = o.m;
        ServerPlayerEntity p = o.p;
        if (!(source.getAttacker() instanceof ServerPlayerEntity by)) return;
        List<Foe> left = new ArrayList<>(of(p));
        left.removeIf(x -> x.name == o.foe.name);
        p.setAttached(type, List.copyOf(left));
        int n = o.foe.scars;
        m.dropStack(new ItemStack(ModItems.ESSENCE, 2 + 2 * n));
        if (n >= 2) m.dropStack(new ItemStack(ModItems.DARK_MATTER));
        if (n >= TOP) m.dropStack(new ItemStack(ModItems.CORE));
        m.dropStack(keepsake(o.foe, m, by), 0.5f);
        ShadowLogic.task(by, "grudge", 0.08f + 0.05f * n);
        ShadowLogic.say(by, "grudge_dead", o.foe.title());
        Path.done(by, Path.GRUDGE);
        Lore.say(p, Lore.Line.GRUDGE_DEAD);
    }

    static ItemStack keepsake(Foe f, MobEntity m, ServerPlayerEntity p) {
        Item i = has(f, Way.STEEL) ? Items.SHIELD : has(f, Way.SKILL) ? Items.GOLDEN_HELMET : has(f, Way.SHOT) ? Items.IRON_HELMET : Items.IRON_BOOTS;
        ItemStack s = new ItemStack(i);
        s.set(DataComponentTypes.CUSTOM_NAME, Text.translatable("grudge.shadowself.item." + (i == Items.SHIELD ? "shield" : i == Items.IRON_BOOTS ? "boots" : "helmet"), f.title()).styled(x -> x.withItalic(false).withColor(ShadowSelf.VIOLET)));
        List<Text> lines = new ArrayList<>();
        lines.add(Text.translatable("grudge.shadowself.item.lore", m.getType().getName(), day(p) + 1).styled(x -> x.withItalic(true).withColor(0x9C8AB8)));
        s.set(DataComponentTypes.LORE, new LoreComponent(lines));
        var all = p.getServerWorld().getRegistryManager().get(net.minecraft.registry.RegistryKeys.ENCHANTMENT);
        all.getEntry(net.minecraft.enchantment.Enchantments.UNBREAKING).ifPresent(e -> s.addEnchantment(e, f.scars));
        if (f.scars >= 2) all.getEntry(i == Items.SHIELD ? net.minecraft.enchantment.Enchantments.MENDING : net.minecraft.enchantment.Enchantments.PROTECTION).ifPresent(e -> s.addEnchantment(e, i == Items.SHIELD ? 1 : f.scars + 1));
        return s;
    }

    /** Що про нього знати екранові; null - звичайний моб у доброму гуморі. */
    static Net.Temper temper(MobEntity m, int mood) {
        Out o = OUT.get(m.getUuid());
        if (Pals.ours(m)) return new Net.Temper(m.getId(), Pals.scars(m), 0, 4);
        if (o != null && o.kneels > 0) mood = 3;
        return o == null && mood == 0 ? null : new Net.Temper(m.getId(), o == null ? 0 : o.foe.scars, o == null ? 0 : o.foe.ways, mood);
    }

    // ---- Для перевірки ----

    public static void forget(ServerPlayerEntity p) {
        p.removeAttached(type);
        p.removeAttached(last);
        for (Out o : new ArrayList<>(OUT.values())) if (o.p == p) {
            OUT.remove(o.m.getUuid());
            o.m.discard();
        }
        FIGHTS.clear();
    }

    /** Минуло досить часу: усі недобиті, що вже далеко, вирішують, чи образилися. */
    public static void settle(ServerPlayerEntity p) {
        for (Fight f : FIGHTS.values()) if (f.p == p) f.last -= 400;
        fights();
    }

    public static MobEntity who(ServerPlayerEntity p) {
        for (Out o : OUT.values()) if (o.p == p) return o.m;
        return null;
    }
}
