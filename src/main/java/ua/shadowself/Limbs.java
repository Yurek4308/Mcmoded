package ua.shadowself;

import com.mojang.serialization.Codec;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.concurrent.ConcurrentHashMap;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.gamerule.v1.GameRuleFactory;
import net.fabricmc.fabric.api.gamerule.v1.GameRuleRegistry;
import net.fabricmc.fabric.api.networking.v1.EntityTrackingEvents;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.attribute.EntityAttribute;
import net.minecraft.entity.attribute.EntityAttributeInstance;
import net.minecraft.entity.attribute.EntityAttributeModifier;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.mob.AbstractPiglinEntity;
import net.minecraft.entity.mob.AbstractSkeletonEntity;
import net.minecraft.entity.mob.CreeperEntity;
import net.minecraft.entity.mob.EndermanEntity;
import net.minecraft.entity.mob.HoglinEntity;
import net.minecraft.entity.mob.IllagerEntity;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.mob.SpiderEntity;
import net.minecraft.entity.mob.WitchEntity;
import net.minecraft.entity.mob.ZoglinEntity;
import net.minecraft.entity.mob.ZombieEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.item.RangedWeaponItem;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Arm;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.math.random.Random;
import net.minecraft.world.GameRules;
import ua.shadowself.mixin.MobEntityAccessor;

/**
 * Відсікання кінцівок. Скільки й чого бракує, пам'ятає сам моб, навіть після перезаходу у світ.
 * Без руки він втрачає зброю й б'є слабше, без ноги кульгає, без обох повзе, а голова злітає лише останнім ударом.
 */
public final class Limbs {
    /** Частини тіла. У чотириногих перші чотири - ноги, у павука до них ще чотири середні. */
    public static final int RIGHT_ARM = 1, LEFT_ARM = 2, RIGHT_LEG = 4, LEFT_LEG = 8, HEAD = 16, ARMS = 3, LEGS = 12, MIDDLE = 32 | 64 | 128 | 256;

    private static final Identifier SLOWER = ShadowSelf.id("lost_legs"), WEAKER = ShadowSelf.id("lost_arms");

    /** Чого бракує мобам на клієнті, ключ - id сутності. */
    public static final Map<Integer, Integer> CLIENT = new ConcurrentHashMap<>();
    /** Коли моба востаннє різали: одним помахом усього не відсікти. */
    private static final Map<Entity, Long> CUT_AT = new WeakHashMap<>();

    private static AttachmentType<Integer> type;
    public static GameRules.Key<GameRules.BooleanRule> rule;
    /** Наскільки часто проти звичайного: 100 - як задумано, 0 - ніколи. */
    public static GameRules.Key<GameRules.IntRule> percent;

    /** Скільки всього відсічено від запуску: для перевірки в грі. */
    public static int cuts;

    private Limbs() {
    }

    static void init() {
        type = AttachmentRegistry.create(ShadowSelf.id("limbs"), b -> b.persistent(Codec.INT));
        rule = GameRuleRegistry.register("shadowSevering", GameRules.Category.MOBS, GameRuleFactory.createBooleanRule(true));
        percent = GameRuleRegistry.register("shadowSeveringPercent", GameRules.Category.MOBS, GameRuleFactory.createIntRule(100, 0, 1000));
        EntityTrackingEvents.START_TRACKING.register((entity, watcher) -> {
            int mask = mask(entity);
            if (mask != 0) ServerPlayNetworking.send(watcher, new Net.Limb(entity.getId(), mask, 0, 0, 0, 0));
        });
        ServerEntityEvents.ENTITY_LOAD.register((entity, world) -> {
            if (!(entity instanceof MobEntity m) || mask(m) == 0) return;
            weaken(m, mask(m));
            m.calculateDimensions();
        });
    }

    // ---- Хто з чого складається ----

    /** Що в цього моба взагалі можна відсікти. */
    public static int parts(Entity e) {
        if (e instanceof RiftShade || e instanceof ZombieEntity || e instanceof AbstractSkeletonEntity || e instanceof AbstractPiglinEntity || e instanceof EndermanEntity || e instanceof IllagerEntity) return ARMS | LEGS | HEAD;
        if (e instanceof CreeperEntity || e instanceof HoglinEntity || e instanceof ZoglinEntity) return ARMS | LEGS | HEAD;
        if (e instanceof WitchEntity) return LEGS | HEAD; // руки сховані в рукавах
        return e instanceof SpiderEntity ? ARMS | LEGS | HEAD | MIDDLE : 0;
    }

    /** Чи стоїть він на двох ногах. */
    public static boolean upright(Entity e) {
        return !(e instanceof CreeperEntity || e instanceof HoglinEntity || e instanceof ZoglinEntity || e instanceof SpiderEntity);
    }

    /** Чого вже бракує. */
    public static int mask(Entity e) {
        if (e.getWorld() == null) return 0;
        if (e.getWorld().isClient) return CLIENT.getOrDefault(e.getId(), 0);
        Integer m = type == null || !(e instanceof MobEntity) ? null : e.getAttached(type);
        return m == null ? 0 : m;
    }

    /** Без обох ніг лишається тільки повзти. */
    public static boolean crawls(Entity e) {
        return (mask(e) & LEGS) == LEGS && upright(e);
    }

    // ---- Шанс ----

    /** Шанс із одного звичайного влучання по тяжко пораненому ворогу. */
    public static float chance(ShadowWeapon w, int stage, int rank) {
        return (float) w.sever * (1 + 0.2f * stage + 0.08f * rank);
    }

    /**
     * Удар влучив: зрідка щось і відпаде. part - яка частка шансу цього удару: навички ріжуть рідше за саму зброю.
     * Ворог, у якого лишилося понад половину здоров'я, цілий завжди. Далі шанс росте, а найбільший він у смертельного удару.
     */
    public static void strike(ServerPlayerEntity p, ShadowData d, LivingEntity t, ShadowWeapon w, boolean heavy, int from, float part) {
        if (!(t instanceof MobEntity m) || m.getMaxHealth() >= 100 || !p.getWorld().getGameRules().getBoolean(rule)) return;
        int can = parts(m) & ~mask(m);
        long now = p.getWorld().getTime();
        boolean dead = !m.isAlive();
        if (can == 0 || !dead && now - CUT_AT.getOrDefault(m, -100L) < 40) return;
        float health = dead ? 0 : m.getHealth() / m.getMaxHealth();
        if (health > 0.5f) return;
        float often = p.getWorld().getGameRules().getInt(percent) / 100f;
        float c = chance(w, ShadowData.stage(d.level), d.rank(w)) * part * (1 - health) * (heavy ? 1.5f : 1) * (dead ? 1.5f : 1) * Math.min(1, 40 / m.getMaxHealth());
        if (from != Agile.NONE) c *= 1.2f;
        Random r = p.getRandom();
        if (r.nextFloat() >= Math.min(0.25f, c) * often) return;
        int bit = pick(m, can, w, from, dead, r);
        if (bit == 0) return;
        sever(p, m, bit, w);
    }

    /** Коса любить ноги й голови, рукавиці виривають руки, удар по ногах - це удар по ногах. */
    private static int pick(MobEntity m, int can, ShadowWeapon w, int from, boolean head, Random r) {
        boolean two = upright(m), low = Agile.trips(from), high = from == Agile.JUMP || from == Agile.FALL;
        List<Integer> bits = new ArrayList<>();
        List<Float> weights = new ArrayList<>();
        float sum = 0;
        for (int bit = 1; bit <= 256; bit <<= 1) {
            if ((can & bit) == 0 || bit == HEAD) continue;
            boolean leg = !two || (bit & LEGS) != 0;
            if (low && !leg) continue;
            float k = !two ? 1 : leg ? (float) w.legs * (high ? 0.3f : 1) : 1 - (float) w.legs;
            bits.add(bit);
            weights.add(k);
            sum += k;
        }
        if (head && (can & HEAD) != 0 && !low) {
            float k = sum == 0 ? 1 : sum * (float) (w.heads / (1 - w.heads)) * (high ? 1.6f : 1);
            bits.add(HEAD);
            weights.add(k);
            sum += k;
        }
        float at = r.nextFloat() * sum;
        for (int i = 0; i < bits.size(); i++) if ((at -= weights.get(i)) <= 0) return bits.get(i);
        return bits.isEmpty() ? 0 : bits.get(bits.size() - 1);
    }

    // ---- Наслідки ----

    /** Відсікає саме цю частину. */
    public static void sever(ServerPlayerEntity p, MobEntity m, int bit, ShadowWeapon w) {
        if ((parts(m) & bit) == 0 || (mask(m) & bit) != 0) return;
        ShadowData d = ShadowData.get(p);
        int mask = mask(m) | bit;
        m.setAttached(type, mask);
        CUT_AT.put(m, p.getWorld().getTime());
        cuts++;
        Net.Limb packet = new Net.Limb(m.getId(), mask, bit, p.getYaw(), w.ordinal() + 10 * ShadowData.stage(d.level), p.getId());
        for (ServerPlayerEntity near : PlayerLookup.tracking(m)) ServerPlayNetworking.send(near, packet);
        boolean alive = m.isAlive();
        if (bit != HEAD) {
            if (upright(m) && (bit & ARMS) != 0) disarm(m, bit, alive);
            if (alive) weaken(m, mask);
            m.calculateDimensions();
            return;
        }
        if (alive) hurt(p, m, m.getHealth() * 20 + 100);
        Item skull = skull(m);
        if (skull != null && !m.isAlive() && m.getWorld().getGameRules().getBoolean(GameRules.DO_MOB_LOOT) && p.getRandom().nextFloat() < (skull == Items.WITHER_SKELETON_SKULL ? 0.06f : 0.15f)) m.dropStack(new ItemStack(skull));
    }

    private static void hurt(ServerPlayerEntity p, MobEntity m, float amount) {
        // Відсікання саме не штовхає: поштовх уже дав удар
        Vec3d was = m.getVelocity();
        m.timeUntilRegen = 0;
        m.damage(p.getDamageSources().playerAttack(p), amount);
        m.setVelocity(was);
    }

    private static Item skull(MobEntity m) {
        EntityType<?> t = m.getType();
        return t == EntityType.ZOMBIE ? Items.ZOMBIE_HEAD : t == EntityType.SKELETON ? Items.SKELETON_SKULL : t == EntityType.CREEPER ? Items.CREEPER_HEAD : t == EntityType.PIGLIN ? Items.PIGLIN_HEAD
                : t == EntityType.WITHER_SKELETON ? Items.WITHER_SKELETON_SKULL : null;
    }

    /** Рука падає, і те, що вона тримала, теж. Лук однією рукою не натягнеш. */
    private static void disarm(MobEntity m, int bit, boolean alive) {
        Arm lost = bit == RIGHT_ARM ? Arm.RIGHT : Arm.LEFT;
        boolean main = m.getMainArm() == lost;
        if (main || m.getMainHandStack().getItem() instanceof RangedWeaponItem) letGo(m, EquipmentSlot.MAINHAND, alive);
        if (!main) letGo(m, EquipmentSlot.OFFHAND, alive);
        if (m instanceof EndermanEntity e && e.getCarriedBlock() != null) {
            if (alive) e.dropStack(new ItemStack(e.getCarriedBlock().getBlock()));
            e.setCarriedBlock(null);
        }
        m.setCanPickUpLoot(false);
    }

    private static void letGo(MobEntity m, EquipmentSlot slot, boolean alive) {
        ItemStack held = m.getEquippedStack(slot);
        if (held.isEmpty()) return;
        // Підібране в гравця повертається завжди, а власне - з невеликим шансом, як і після смерті
        float own = ((MobEntityAccessor) m).shadowself$handDropChances()[slot.getEntitySlotId()];
        if (alive && !(held.getItem() instanceof ShadowWeaponItem) && (own > 1 || m.getWorld().getGameRules().getBoolean(GameRules.DO_MOB_LOOT) && m.getRandom().nextFloat() < (held.isOf(Items.TRIDENT) ? own : Math.max(own, 0.3f)))) {
            ItemStack drop = held.copy();
            if (own <= 1 && drop.isDamageable()) drop.setDamage(drop.getMaxDamage() - m.getRandom().nextInt(1 + m.getRandom().nextInt(Math.max(drop.getMaxDamage() - 3, 1))));
            m.dropStack(drop);
        }
        m.equipStack(slot, ItemStack.EMPTY);
    }

    private static void weaken(MobEntity m, int mask) {
        int arms = Integer.bitCount(mask & ARMS), legs = Integer.bitCount(mask & LEGS);
        if (upright(m)) {
            put(m, EntityAttributes.GENERIC_MOVEMENT_SPEED, SLOWER, legs == 0 ? 0 : legs == 1 ? -0.3 : -0.55);
            put(m, EntityAttributes.GENERIC_ATTACK_DAMAGE, WEAKER, arms == 0 ? 0 : arms == 1 ? -0.25 : -0.6);
        } else put(m, EntityAttributes.GENERIC_MOVEMENT_SPEED, SLOWER, -(m instanceof SpiderEntity ? 0.11 : 0.22) * Integer.bitCount(mask & ~HEAD));
    }

    private static void put(MobEntity m, RegistryEntry<EntityAttribute> what, Identifier id, double amount) {
        EntityAttributeInstance a = m.getAttributeInstance(what);
        if (a == null) return;
        a.removeModifier(id);
        if (amount != 0) a.addTemporaryModifier(new EntityAttributeModifier(id, amount, EntityAttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
    }
}
