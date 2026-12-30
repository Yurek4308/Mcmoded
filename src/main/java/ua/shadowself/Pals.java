package ua.shadowself;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.attribute.EntityAttributeInstance;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.boss.WitherEntity;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.mob.CreeperEntity;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.mob.Monster;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.MutableText;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Помилувані. Кривий, якого не добили, іде собі, та борг пам'ятає. І коли тобі стане зовсім зле, він вискочить із темряви й стане поруч.
 * Приходить тричі, а тоді віддає свою річ: квити.
 */
public final class Pals {
    /** helped - скільки разів уже приходив, due - з якого дня може знову. */
    public record Pal(String type, int name, int scars, int ways, long due, int helped) {
        static final Codec<Pal> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.STRING.fieldOf("type").forGetter(Pal::type), Codec.INT.fieldOf("name").forGetter(Pal::name), Codec.INT.fieldOf("scars").forGetter(Pal::scars), Codec.INT.fieldOf("ways").forGetter(Pal::ways),
                Codec.LONG.fieldOf("due").forGetter(Pal::due), Codec.INT.fieldOf("helped").forGetter(Pal::helped)).apply(i, Pal::new));

        public MutableText title() {
            return Text.translatable("grudge.shadowself.name." + name);
        }

        Grudge.Foe foe() {
            return new Grudge.Foe(type, name, scars, ways, 0, false, "");
        }
    }

    private static final class Ally {
        MobEntity m;
        ServerPlayerEntity p;
        Pal pal;
        int t, calm, bye = -1, boom;
        float dealt;
    }

    /** Скільки разів приходить, перш ніж ви квити. */
    public static final int TIMES = 3;
    private static final int LONG = 20 * 80;
    private static AttachmentType<List<Pal>> type;
    private static AttachmentType<Boolean> mark;
    private static final Map<UUID, Ally> WITH = new HashMap<>();
    private static final List<MobEntity> STALE = new ArrayList<>();

    private Pals() {
    }

    static void init() {
        type = AttachmentRegistry.create(ShadowSelf.id("pals"), b -> b.persistent(Pal.CODEC.listOf()).copyOnDeath());
        mark = AttachmentRegistry.create(ShadowSelf.id("pal_mob"), b -> b.persistent(Codec.BOOL));
        ServerLivingEntityEvents.ALLOW_DAMAGE.register((e, source, amount) -> {
            if (WITH.isEmpty()) return true;
            Entity by = source.getAttacker();
            // Своїх не б'ють: ні він тебе, ні ти його, ні твоя зграя
            if (e instanceof ServerPlayerEntity p && by instanceof MobEntity m && of(m) != null) return false;
            Ally a = e instanceof MobEntity m ? of(m) : null;
            return a == null || !(by instanceof ServerPlayerEntity) && !(by instanceof MobEntity m && of(m) != null);
        });
        ServerLivingEntityEvents.AFTER_DAMAGE.register((e, source, base, taken, blocked) -> {
            Ally a = WITH.isEmpty() || !(source.getAttacker() instanceof MobEntity m) ? null : of(m);
            if (a != null) a.dealt += taken;
        });
        ServerLivingEntityEvents.AFTER_DEATH.register((e, source) -> {
            Ally a = WITH.remove(e.getUuid());
            if (a != null) fell(a);
        });
        ServerEntityEvents.ENTITY_LOAD.register((e, w) -> {
            if (e instanceof MobEntity m && m.getAttachedOrElse(mark, false) && !WITH.containsKey(m.getUuid())) STALE.add(m);
        });
        ServerTickEvents.END_SERVER_TICK.register(s -> {
            STALE.forEach(Entity::discard);
            STALE.clear();
            for (Ally a : new ArrayList<>(WITH.values())) if (!step(a)) WITH.remove(a.m.getUuid());
        });
    }

    static void clear() {
        WITH.clear();
        STALE.clear();
    }

    public static List<Pal> all(ServerPlayerEntity p) {
        return p.getAttachedOrElse(type, List.of());
    }

    private static Ally of(MobEntity m) {
        return WITH.get(m.getUuid());
    }

    /** Чи це той, хто прийшов по дружбі. */
    public static boolean ours(LivingEntity e) {
        return !WITH.isEmpty() && WITH.containsKey(e.getUuid());
    }

    static int scars(MobEntity m) {
        return of(m).pal.scars;
    }

    private static void keep(ServerPlayerEntity p, Pal f, boolean stays) {
        List<Pal> now = new ArrayList<>(all(p));
        now.removeIf(o -> o.name == f.name);
        if (stays) now.add(f);
        while (now.size() > 3) now.remove(0);
        p.setAttached(type, List.copyOf(now));
    }

    static void spared(ServerPlayerEntity p, Grudge.Foe f) {
        keep(p, new Pal(f.type(), f.name(), f.scars(), f.ways(), Grudge.day(p) + 1, 0), true);
    }

    // ---- Приходить ----

    static void tick(ServerPlayerEntity p, ShadowData d) {
        if (p.age % 20 != 11 || Wonder.off || all(p).isEmpty() || p.isCreative() || p.isSpectator() || !p.isAlive() || d.has(ShadowData.LENT | ShadowData.SPIRIT) || d.has(ShadowData.INSIDE) || Abyss.within(p)) return;
        for (Ally a : WITH.values()) if (a.p == p) return;
        if (!trouble(p)) return;
        for (Pal f : all(p)) if (f.due <= Grudge.day(p)) {
            aid(p, f);
            return;
        }
    }

    /** Зле - це коли крові мало, а довкола ще є кому добивати. */
    static boolean trouble(ServerPlayerEntity p) {
        float left = p.getHealth() / p.getMaxHealth();
        if (left > 0.7f) return false;
        int n = 0;
        for (MobEntity m : foes(p, 14)) n += m.getTarget() == p ? m.getMaxHealth() > 90 ? 4 : 1 : 0;
        return left < 0.42f ? n >= 1 : n >= 4;
    }

    private static List<MobEntity> foes(ServerPlayerEntity p, double far) {
        return p.getServerWorld().getEntitiesByClass(MobEntity.class, p.getBoundingBox().expand(far, 7, far), m -> m.isAlive() && (m instanceof Monster || m instanceof WitherEntity || m.getTarget() == p) && !ours(m) && !Grudge.kneels(m) && !(m instanceof ShadowEntity));
    }

    /** Вискакує збоку. null - стати нема де. */
    public static MobEntity aid(ServerPlayerEntity p, Pal f) {
        ServerWorld w = p.getServerWorld();
        EntityType<?> t = Registries.ENTITY_TYPE.getOrEmpty(Identifier.of(f.type)).orElse(null);
        if (t == null) return null;
        Vec3d at = null;
        for (int i = 0; i < 24 && at == null; i++) {
            double a = Math.toRadians(p.getYaw() + 90 + (i % 2 == 0 ? 1 : -1) * (100 + 8 * i)), r = 3 + (i % 4) * 0.8;
            for (int y = 2; y >= -3 && at == null; y--) {
                Vec3d v = new Vec3d(MathHelper.floor(p.getX() + Math.cos(a) * r) + 0.5, p.getBlockY() + y, MathHelper.floor(p.getZ() + Math.sin(a) * r) + 0.5);
                net.minecraft.util.math.BlockPos b = net.minecraft.util.math.BlockPos.ofFloored(v);
                if (w.getBlockState(b.down()).isSolidBlock(w, b.down()) && w.getFluidState(b).isEmpty() && w.isSpaceEmpty(t.getSpawnBox(v.x, v.y, v.z))) at = v;
            }
        }
        if (at == null) at = Grudge.place(p, t);
        if (at == null || !(t.create(w) instanceof MobEntity m)) return null;
        m.refreshPositionAndAngles(at.x, at.y, at.z, p.getYaw(), 0);
        m.initialize(w, w.getLocalDifficulty(m.getBlockPos()), net.minecraft.entity.SpawnReason.EVENT, null);
        if (m instanceof net.minecraft.entity.mob.ZombieEntity z) z.setBaby(false);
        m.setAttached(mark, true);
        m.setPersistent();
        m.setCustomName(f.title());
        m.setCustomNameVisible(true);
        m.setCanPickUpLoot(false);
        ShadowData d = ShadowData.get(p);
        set(m, EntityAttributes.GENERIC_MAX_HEALTH, 40 + 14 * f.scars + d.level);
        set(m, EntityAttributes.GENERIC_ATTACK_DAMAGE, 6 + 1.5 * f.scars + d.level * 0.14);
        EntityAttributeInstance speed = m.getAttributeInstance(EntityAttributes.GENERIC_MOVEMENT_SPEED), far = m.getAttributeInstance(EntityAttributes.GENERIC_FOLLOW_RANGE);
        if (speed != null) speed.setBaseValue(speed.getBaseValue() * 1.25);
        if (far != null) far.setBaseValue(48);
        m.setHealth(m.getMaxHealth());
        Grudge.dress(m, f.foe());
        Ally a = new Ally();
        a.m = m;
        a.p = p;
        a.pal = f;
        WITH.put(m.getUuid(), a);
        w.spawnEntity(m);
        ShadowLogic.fx(m, Net.Fx.at(Net.FX_RING, at, 3.2f, 0, 14));
        ShadowLogic.puff(m, 18);
        m.playSound(SoundEvents.ENTITY_ZOMBIE_ATTACK_WOODEN_DOOR, 1, 0.8f);
        ShadowLogic.sound(m, ModSounds.AWAKEN, 1.2f);
        // Крик, від якого всі обертаються на нього
        for (MobEntity e : foes(p, 14)) if (e.getMaxHealth() < 100) e.setTarget(m);
        Dread.tell(m);
        ShadowLogic.say(p, f.helped >= TIMES - 1 ? "pal_last" : "pal_comes", f.title());
        Lore.say(p, Lore.Line.PAL);
        keep(p, new Pal(f.type, f.name, f.scars, f.ways, Grudge.day(p) + 2, f.helped + 1), true); // хай там що, а прийшов
        Path.done(p, Path.FRIEND);
        return m;
    }

    private static void set(MobEntity m, net.minecraft.registry.entry.RegistryEntry<net.minecraft.entity.attribute.EntityAttribute> a, double v) {
        EntityAttributeInstance i = m.getAttributeInstance(a);
        if (i != null) i.setBaseValue(v);
    }

    private static boolean step(Ally a) {
        MobEntity m = a.m;
        ServerPlayerEntity p = a.p;
        if (!m.isAlive()) return true;
        if (m.isRemoved()) return false;
        if (p.isDisconnected() || p.getWorld() != m.getWorld()) {
            m.discard();
            return false;
        }
        a.t++;
        m.setFireTicks(0);
        if (a.bye >= 0) return leave(a);
        if (a.t % 10 == 1) {
            LivingEntity best = null;
            double near = 1e9;
            for (MobEntity e : foes(p, 18)) {
                double k = e.squaredDistanceTo(m) * (e.getTarget() == p ? 0.4 : 1);
                if (k < near && (e.getTarget() != null || e.squaredDistanceTo(p) < 100)) {
                    near = k;
                    best = e;
                }
            }
            if (best != null) {
                m.setTarget(best);
                m.setAttacking(true);
                if (best instanceof MobEntity e && e.getTarget() == p && e.getMaxHealth() < 100 && e.squaredDistanceTo(m) < 64) e.setTarget(m);
            } else m.setTarget(null);
            a.calm = best == null ? a.calm + 10 : 0;
        }
        LivingEntity t = m.getTarget();
        if (t == p || t != null && !t.isAlive()) m.setTarget(null);
        if (t == null && m.squaredDistanceTo(p) > 16 && a.t % 10 == 4) m.getNavigation().startMovingTo(p, 1.15);
        if (m instanceof CreeperEntity c) burst(a, c);
        if (a.t > LONG || a.calm > 90 && a.t > 100 || !p.isAlive()) {
            a.bye = 0;
            m.setTarget(null);
            m.getNavigation().stop();
            boolean even = a.pal.helped + 1 >= TIMES;
            ShadowLogic.say(p, even ? "pal_even" : a.t > LONG ? "pal_tired" : "pal_bye", a.pal.title());
            if (even) {
                keep(p, a.pal, false);
                ItemStack gift = Grudge.keepsake(a.pal.foe(), m, p);
                Vec3d to = p.getPos().subtract(m.getPos()).multiply(1, 0, 1).normalize().multiply(0.18);
                for (ItemStack s : new ItemStack[]{gift, new ItemStack(ModItems.ESSENCE, 4 + 2 * a.pal.scars), new ItemStack(ModItems.CORE)}) {
                    net.minecraft.entity.ItemEntity i = m.dropStack(s, 1);
                    if (i != null) i.setVelocity(to.x, 0.2, to.z);
                }
                Lore.say(p, Lore.Line.PAL_EVEN);
            }
            ShadowLogic.task(p, "pal", 0.12f);
        }
        return true;
    }

    /** Кивнув і пішов туди, звідки взявся. */
    private static boolean leave(Ally a) {
        MobEntity m = a.m;
        a.bye++;
        m.setTarget(null);
        m.setAttacking(false);
        if (a.bye < 34) {
            m.getNavigation().stop();
            m.getLookControl().lookAt(a.p.getX(), a.bye % 14 < 7 ? a.p.getEyeY() : a.p.getY() - 1.5, a.p.getZ(), 40, 40);
            return true;
        }
        if (a.bye % 10 == 4) away(m, a.p);
        if (a.bye < 95) return true;
        ShadowLogic.puff(m, 16);
        ShadowLogic.sound(m, ModSounds.FLOW_IN, 0.8f);
        m.discard();
        return false;
    }

    static void away(MobEntity m, ServerPlayerEntity p) {
        Vec3d way = m.getPos().subtract(p.getPos()).multiply(1, 0, 1);
        Vec3d to = m.getPos().add((way.lengthSquared() < 0.01 ? Vec3d.fromPolar(0, p.getYaw()) : way.normalize()).multiply(8));
        if (m instanceof net.minecraft.entity.mob.PathAwareEntity c) {
            Vec3d good = net.minecraft.entity.ai.NoPenaltyTargeting.findFrom(c, 12, 5, p.getPos());
            if (good != null) to = good;
        }
        m.getNavigation().startMovingTo(to.x, to.y, to.z, 0.9);
    }

    /** Кріпер вивчився вибухати й лишатися цілим. */
    private static void burst(Ally a, CreeperEntity c) {
        c.setFuseSpeed(-1);
        LivingEntity t = c.getTarget();
        if (a.boom > 0) a.boom--;
        if (t == null || a.boom > 0 || c.squaredDistanceTo(t) > 9) return;
        a.boom = 46;
        ServerWorld w = (ServerWorld) c.getWorld();
        for (MobEntity e : foes(a.p, 24)) if (e.squaredDistanceTo(c) < 20) e.damage(c.getDamageSources().mobAttack(c), 16 + a.pal.scars * 4);
        ShadowLogic.fx(c, Net.Fx.at(Net.FX_BURST, c.getPos().add(0, 0.8, 0), 2.6f, 0, 16));
        w.playSound(null, c.getBlockPos(), SoundEvents.ENTITY_GENERIC_EXPLODE.value(), net.minecraft.sound.SoundCategory.NEUTRAL, 0.9f, 1.3f);
    }

    /** Упав за тебе. Більше не прийде, та річ його лишиться. */
    private static void fell(Ally a) {
        keep(a.p, a.pal, false);
        if (a.p.isDisconnected()) return;
        a.m.dropStack(Grudge.keepsake(a.pal.foe(), a.m, a.p), 0.5f);
        ShadowLogic.say(a.p, "pal_fallen", a.pal.title());
        Lore.say(a.p, Lore.Line.PAL_FALLEN);
    }

    // ---- Для перевірки ----

    public static void forget(ServerPlayerEntity p) {
        p.removeAttached(type);
        for (Ally a : new ArrayList<>(WITH.values())) if (a.p == p) {
            WITH.remove(a.m.getUuid());
            a.m.discard();
        }
    }

    public static MobEntity who(ServerPlayerEntity p) {
        for (Ally a : WITH.values()) if (a.p == p) return a.m;
        return null;
    }

    public static float dealt(ServerPlayerEntity p) {
        for (Ally a : WITH.values()) if (a.p == p) return a.dealt;
        return 0;
    }

    /** Бій скінчено: хай прощається. */
    public static void hurry(ServerPlayerEntity p) {
        for (Ally a : WITH.values()) if (a.p == p) {
            a.t = Math.max(a.t, 101);
            a.calm = 90;
        }
    }

    /** Відтепер прийде хоч сьогодні. */
    public static void ready(ServerPlayerEntity p, int helped) {
        List<Pal> now = new ArrayList<>();
        for (Pal f : all(p)) now.add(new Pal(f.type, f.name, f.scars, f.ways, 0, helped));
        p.setAttached(type, List.copyOf(now));
    }
}
