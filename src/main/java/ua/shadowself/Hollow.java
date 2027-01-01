package ua.shadowself;

import com.mojang.serialization.Codec;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.block.AbstractCandleBlock;
import net.minecraft.block.BlockState;
import net.minecraft.block.CampfireBlock;
import net.minecraft.block.LanternBlock;
import net.minecraft.block.TorchBlock;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.ai.goal.SwimGoal;
import net.minecraft.entity.attribute.DefaultAttributeContainer;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.data.DataTracker;
import net.minecraft.entity.data.TrackedData;
import net.minecraft.entity.data.TrackedDataHandlerRegistry;
import net.minecraft.entity.mob.HostileEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.projectile.PersistentProjectileEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.registry.tag.DamageTypeTags;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundEvent;
import net.minecraft.sound.SoundEvents;
import net.minecraft.state.property.Properties;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.GameRules;
import net.minecraft.world.RaycastContext;
import net.minecraft.world.World;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Порожні лати. Стоять у темних місцях, наче хтось забув. Усередині нікого, тож бити їх марно: б'ють вони, а болить їхній тіні на підлозі.
 * Тінь є лише там, де є світло, і лати це знають, тому гасять кожен смолоскип, до якого дістануть. У темряві тінь ховається в них самих.
 */
public class Hollow extends HostileEntity {
    /** Стоїть, прокидається, б'ється, розсипається. */
    public static final int STANDS = 0, WAKES = 1, FIGHTS = 2;

    /** warn - скільки видно замах, rest - перепочинок потім, near і far - з якої відстані. */
    public enum Trick {
        SLASH(15, 30, 0, 3.0, 1), SMASH(23, 44, 0, 3.7, 1.4f), CHARGE(18, 40, 4.6, 12, 1.2f), SNUFF(11, 16, 0, 2.6, 0),
        THRUST(11, 28, 0, 4.4, 1.1f), SHADE(16, 24, 3, 14, 0.9f),
        STOMP(20, 34, 0, 5.5, 0.9f), HURL(18, 40, 4.5, 14, 1);

        public final int warn;
        final int rest;
        final double near, far;
        final float power;

        Trick(int warn, int rest, double near, double far, float power) {
            this.warn = warn;
            this.rest = rest;
            this.near = near;
            this.far = far;
            this.power = power;
        }
    }

    private static final TrackedData<Integer> STAGE = DataTracker.registerData(Hollow.class, TrackedDataHandlerRegistry.INTEGER), WINDUP = DataTracker.registerData(Hollow.class, TrackedDataHandlerRegistry.INTEGER),
            TRICK = DataTracker.registerData(Hollow.class, TrackedDataHandlerRegistry.INTEGER);
    /** Чи є в них тінь на підлозі. */
    private static final TrackedData<Boolean> LIT = DataTracker.registerData(Hollow.class, TrackedDataHandlerRegistry.BOOLEAN);
    /** Куди від ніг відбігла власна тінь; нуль - лежить, де має. */
    private static final TrackedData<org.joml.Vector3f> AWAY = DataTracker.registerData(Hollow.class, TrackedDataHandlerRegistry.VECTOR3F);
    /** Зв'язки: меч важкий, але вести його далі легше, ніж спинити. */
    private static final Trick[][] COMBOS = {{Trick.SLASH, Trick.THRUST}, {Trick.SLASH, Trick.SLASH, Trick.SMASH}, {Trick.THRUST, Trick.SLASH, Trick.SMASH}, {Trick.CHARGE, Trick.SLASH}, {Trick.SMASH, Trick.THRUST, Trick.SHADE},
            {Trick.THRUST, Trick.SHADE}, {Trick.STOMP, Trick.SLASH, Trick.SMASH}, {Trick.HURL, Trick.STOMP}};
    /** У якому порядку відвалюється, коли болить тіні. */
    private static final EquipmentSlot[] FALLS = {EquipmentSlot.FEET, EquipmentSlot.HEAD, EquipmentSlot.LEGS, EquipmentSlot.CHEST};
    private static final Item[][] SETS = {
            {Items.CHAINMAIL_BOOTS, Items.CHAINMAIL_HELMET, Items.CHAINMAIL_LEGGINGS, Items.CHAINMAIL_CHESTPLATE, Items.IRON_SWORD},
            {Items.IRON_BOOTS, Items.IRON_HELMET, Items.IRON_LEGGINGS, Items.IRON_CHESTPLATE, Items.IRON_SWORD},
            {Items.GOLDEN_BOOTS, Items.GOLDEN_HELMET, Items.GOLDEN_LEGGINGS, Items.GOLDEN_CHESTPLATE, Items.GOLDEN_SWORD},
            {Items.DIAMOND_BOOTS, Items.DIAMOND_HELMET, Items.DIAMOND_LEGGINGS, Items.DIAMOND_CHESTPLATE, Items.DIAMOND_SWORD}};

    private static AttachmentType<Long> last;
    private static final Map<UUID, Long> STRUCK = new HashMap<>(), TOLD = new HashMap<>();
    private static final Set<Hollow> ALL = new HashSet<>();

    /** Для екрана: скільки минуло від удару й наскільки темрява зайшла досередини. */
    public int since = 100;
    public float inside, lastInside;
    private int set = 1, rest = 20, gone, doing, idle, lampIn = 90, lampFor, wake;
    private Trick trick = Trick.SLASH, wish;
    private Vec3d course = Vec3d.ZERO;
    private BlockPos lamp;
    private boolean bare, touched;
    private final Set<Integer> arrows = new HashSet<>();
    private final Wits.Mind mind = new Wits.Mind(this);
    private final java.util.Deque<Trick> plan = new java.util.ArrayDeque<>();
    private boolean winded;
    /** Тінь на волі: де вона, скільки ще бігає, скільки вже вкусила. */
    private Vec3d stray;
    private ServerPlayerEntity hunted;
    private int strayFor, pounce, bites, feint;
    private long loosed = -9999;
    private Vec3d off = Vec3d.ZERO, lastOff = Vec3d.ZERO;
    /** Для екрана: де були руки, щоб удар перетікав в удар. */
    public final float[] arms = new float[7];
    public float posed = -1;

    public Hollow(EntityType<? extends Hollow> type, World world) {
        super(type, world);
        setPersistent();
        experiencePoints = 14;
    }

    public static DefaultAttributeContainer.Builder createAttributes() {
        return HostileEntity.createHostileAttributes()
                .add(EntityAttributes.GENERIC_MAX_HEALTH, 44)
                .add(EntityAttributes.GENERIC_ATTACK_DAMAGE, 6)
                .add(EntityAttributes.GENERIC_MOVEMENT_SPEED, 0.25)
                .add(EntityAttributes.GENERIC_FOLLOW_RANGE, 32)
                .add(EntityAttributes.GENERIC_KNOCKBACK_RESISTANCE, 0.85)
                .add(EntityAttributes.GENERIC_STEP_HEIGHT, 1.1);
    }

    static void init() {
        last = AttachmentRegistry.create(ShadowSelf.id("hollow_day"), b -> b.persistent(Codec.LONG).copyOnDeath());
        net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents.END_SERVER_TICK.register(s -> {
            Pieces.tick();
            if (!ALL.isEmpty() && s.getTicks() % 20 == 0) ALL.removeIf(net.minecraft.entity.Entity::isRemoved);
        });
    }

    static void clear() {
        STRUCK.clear();
        TOLD.clear();
        ALL.clear();
        Pieces.ALL.clear();
    }

    /** Убрати в лати. */
    public void dress(int set) {
        for (int i = 0; i < 4; i++) equipStack(FALLS[i], new ItemStack(SETS[set][i]));
        equipStack(EquipmentSlot.MAINHAND, new ItemStack(SETS[set][4]));
    }

    public static Hollow create(ServerWorld w, Vec3d at, float yaw, int set, int level) {
        Hollow h = new Hollow(ModEntities.HOLLOW, w);
        h.set = MathHelper.clamp(set, 0, SETS.length - 1);
        h.getAttributeInstance(EntityAttributes.GENERIC_MAX_HEALTH).setBaseValue(26 + level * 1.5 + h.set * 4);
        h.getAttributeInstance(EntityAttributes.GENERIC_ATTACK_DAMAGE).setBaseValue(2 + level * 0.09);
        h.setHealth(h.getMaxHealth());
        Rules.harden(h, w);
        h.dress(h.set);
        for (EquipmentSlot s : EquipmentSlot.values()) h.setEquipmentDropChance(s, 0);
        h.refreshPositionAndAngles(at.x, at.y, at.z, yaw, 0);
        h.setBodyYaw(yaw);
        h.setHeadYaw(yaw);
        w.spawnEntity(h);
        ALL.add(h);
        return h;
    }

    @Override
    protected void initDataTracker(DataTracker.Builder b) {
        super.initDataTracker(b);
        b.add(STAGE, STANDS);
        b.add(WINDUP, 0);
        b.add(TRICK, 0);
        b.add(LIT, false);
        b.add(AWAY, new org.joml.Vector3f());
    }

    @Override
    protected void initGoals() {
        goalSelector.add(1, new SwimGoal(this));
    }

    public int stage() {
        return dataTracker.get(STAGE);
    }

    public int windup() {
        return dataTracker.get(WINDUP);
    }

    public Trick trick() {
        return Trick.values()[MathHelper.clamp(dataTracker.get(TRICK), 0, Trick.values().length - 1)];
    }

    /** Бій бестіаріїв: веде не власний розум, а {@link Bout}; лишаються тільки рухи. */
    void puppet(int trick, int left) {
        dataTracker.set(STAGE, FIGHTS);
        dataTracker.set(LIT, true);
        dataTracker.set(TRICK, trick);
        dataTracker.set(WINDUP, left);
    }

    public boolean lit() {
        return dataTracker.get(LIT);
    }

    @Override
    public void tick() {
        super.tick();
        if (!getWorld().isClient) return;
        since = windup() > 0 ? 0 : trick() == Trick.SHADE && loose() ? Math.min(since + 1, 6) : since + 1;
        lastOff = off;
        org.joml.Vector3f a = dataTracker.get(AWAY);
        off = off.lerp(new Vec3d(a.x, a.y, a.z), 0.45);
        lastInside = inside;
        inside = MathHelper.clamp(inside + (lit() ? -0.09f : 0.09f), 0, 1);
    }

    public boolean loose() {
        return dataTracker.get(AWAY).lengthSquared() > 0.01f;
    }

    /** Де на екрані лежить тінь відносно ніг. */
    public Vec3d away(float delta) {
        return lastOff.lerp(off, delta);
    }

    /** Звідки росте тінь: зазвичай з-під ніг. */
    public Vec3d feet() {
        return getWorld().isClient ? getPos().add(off) : stray != null ? stray : getPos();
    }

    // ---- Де трапляються ----

    static void tick(ServerPlayerEntity p, ShadowData d) {
        if (p.age % 100 != 71 || Wonder.off || d.level < 6 || p.isCreative() || p.isSpectator() || p.hasVehicle() || d.has(ShadowData.LENT | ShadowData.SPIRIT) || d.has(ShadowData.INSIDE) || Abyss.within(p)) return;
        ServerWorld w = p.getServerWorld();
        long day = w.getServer().getOverworld().getTimeOfDay() / 24000;
        if (p.getAttachedOrElse(last, -9L) + 2 > day || w.isSkyVisible(p.getBlockPos().up()) || w.getDimension().hasSkyLight() && p.getY() > w.getSeaLevel() - 6 || !Wonder.may(p) || p.getRandom().nextInt(9) != 0) return;
        Vec3d at = place(p, w);
        if (at == null) return;
        p.setAttached(last, day);
        double r = p.getRandom().nextDouble();
        int set = p.getY() < 0 && r < 0.18 ? 3 : r < 0.5 ? 1 : r < 0.8 ? 0 : 2;
        create(w, at, (float) Math.toDegrees(MathHelper.atan2(-(p.getX() - at.x), p.getZ() - at.z)) + p.getRandom().nextInt(60) - 30, set, d.level);
    }

    /** За рогом: близько, але не на очах. */
    private static Vec3d place(ServerPlayerEntity p, ServerWorld w) {
        for (int i = 0; i < 40; i++) {
            double a = p.getRandom().nextDouble() * MathHelper.TAU, r = 9 + p.getRandom().nextInt(9);
            int x = MathHelper.floor(p.getX() + Math.cos(a) * r), z = MathHelper.floor(p.getZ() + Math.sin(a) * r);
            if (!w.isChunkLoaded(x >> 4, z >> 4)) continue;
            for (int y = p.getBlockY() + 3; y >= p.getBlockY() - 5; y--) {
                BlockPos b = new BlockPos(x, y, z);
                if (!w.getBlockState(b.down()).isSolidBlock(w, b.down()) || !w.getFluidState(b).isEmpty()) continue;
                Vec3d at = Vec3d.ofBottomCenter(b);
                if (!w.isSpaceEmpty(new Box(at.x - 0.6, y, at.z - 0.6, at.x + 0.6, y + 2.1, at.z + 0.6))) continue;
                if (w.raycast(new RaycastContext(p.getEyePos(), at.add(0, 1.5, 0), RaycastContext.ShapeType.COLLIDER, RaycastContext.FluidHandling.NONE, p)).getType() == HitResult.Type.MISS) continue;
                return at;
            }
        }
        return null;
    }

    // ---- Удари по тіні ----

    private static BlockHitResult ground(ServerPlayerEntity p, double far) {
        Vec3d eye = p.getEyePos();
        return p.getWorld().raycast(new RaycastContext(eye, eye.add(p.getRotationVector().multiply(far)), RaycastContext.ShapeType.COLLIDER, RaycastContext.FluidHandling.NONE, p));
    }

    /** Змах будь-чим: чи пройшло лезо крізь тінь на підлозі. */
    public static void swing(ServerPlayerEntity p, double reach, float amount) {
        if (ALL.isEmpty() || p.isSpectator() || p.getPitch() < 12) return;
        long now = p.getWorld().getTime();
        if (Math.abs(now - STRUCK.getOrDefault(p.getUuid(), -100L)) < 6) return;
        BlockHitResult hit = ground(p, reach + 1.8);
        for (Hollow h : near(p, 14)) {
            if (hit.getType() != HitResult.Type.MISS && h.getBoundingBox().raycast(p.getEyePos(), hit.getPos()).isPresent()) continue; // лезо зупинили самі лати
            float at = -1;
            if (hit.getType() != HitResult.Type.MISS && hit.getSide().getOffsetY() > 0) at = Slant.along(h, hit.getPos(), 0.3);
            Vec3d way = Vec3d.fromPolar(0, p.getYaw());
            for (double far = 0.5; at < 0 && far <= Math.min(reach, 0.6 + Math.max(0.6, 70 - p.getPitch()) / 14); far += 0.4) at = Slant.along(h, p.getPos().add(way.multiply(far)), 0.22);
            if (at < 0) continue;
            STRUCK.put(p.getUuid(), now);
            h.strike(p, amount, at > 0.5f && at < 0.82f, hit.getType() == HitResult.Type.MISS ? null : hit.getPos());
            return;
        }
    }

    /** Щось упало сюди: стріла, краплина, цвях. */
    static boolean point(ServerPlayerEntity p, Vec3d at, float amount) {
        for (Hollow h : ALL.isEmpty() ? List.<Hollow>of() : near(p, 48)) {
            float k = Slant.along(h, at, 0.3);
            if (k < 0) continue;
            h.strike(p, amount, k > 0.5f && k < 0.82f, at);
            return true;
        }
        return false;
    }

    private static List<Hollow> near(ServerPlayerEntity p, double far) {
        return p.getWorld().getEntitiesByClass(Hollow.class, p.getBoundingBox().expand(far), h -> h.isAlive() && h.stage() != WAKES);
    }

    /** Біль доходить лише через тінь. heart - влучив просто в серце. */
    public void strike(ServerPlayerEntity p, float amount, boolean heart, Vec3d at) {
        if (stage() == STANDS) rouse();
        bare = true;
        timeUntilRegen = 0;
        try {
            damage(p.getDamageSources().playerAttack(p), mind.hurts(amount * (heart ? 1.6f : 1)));
        } finally {
            bare = false;
        }
        Vec3d on = at == null ? heartAt() : at;
        if (on != null) {
            ShadowLogic.fx(this, Net.Fx.at(Net.FX_PUDDLE, on, heart ? 0.55f : 0.38f, 0, 14));
            ((ServerWorld) getWorld()).spawnParticles(ModParticles.DROP, on.x, on.y + 0.12, on.z, heart ? 16 : 8, 0.2, 0.05, 0.2, 0.14);
        }
        ShadowLogic.sound(this, heart ? ModSounds.BURST : ModSounds.SPLAT, heart ? 1.2f : 0.9f);
        if (heart) rest = Math.max(rest, 18);
        if (heart && stray != null && strayFor > 0) { // спіймав її на бігу просто в серце
            strayFor = 0;
            pounce = 0;
            plan.clear();
            winded = false;
            mind.tires(Wits.BREATH + 14);
            rest = Math.max(rest, 60);
            ShadowLogic.say(p, "hollow_caught");
        }
        shed();
        Path.done(p, Path.HOLLOW);
    }

    /** Де на підлозі б'ється серце; null - світла нема. */
    public Vec3d heartAt() {
        float[] way = Slant.of(getWorld(), getPos(), 1);
        Vec3d f = way == null ? null : Slant.foot(getWorld(), feet(), way);
        return f == null ? null : f.add(way[0] * getHeight() * 0.66, 0.02, way[1] * getHeight() * 0.66);
    }

    @Override
    public boolean damage(DamageSource source, float amount) {
        if (source.isIn(DamageTypeTags.BYPASSES_INVULNERABILITY) || bare) return super.damage(source, amount);
        if (getWorld().isClient || !(source.getAttacker() instanceof ServerPlayerEntity p)) return false;
        if (stage() == STANDS) rouse();
        // Навичка сама тінь, тож тінь на підлозі її відчуває, хоч і слабко
        if (Mastery.now != null && Slant.of(getWorld(), getPos(), 1) != null) {
            bare = true;
            try {
                return super.damage(source, amount * 0.3f);
            } finally {
                bare = false;
                shed();
            }
        }
        playSound(SoundEvents.BLOCK_ANVIL_PLACE, 0.45f, 1.5f + random.nextFloat() * 0.3f);
        ((ServerWorld) getWorld()).spawnParticles(ModParticles.SPARK, getX(), getY() + 1.1, getZ(), 6, 0.25, 0.3, 0.25, 0.06);
        long now = getWorld().getTime();
        if (Math.abs(now - TOLD.getOrDefault(p.getUuid(), -1000L)) > 110) {
            TOLD.put(p.getUuid(), now);
            ShadowLogic.say(p, lit() ? "hollow_empty" : "hollow_dark");
            Lore.open(p, Lore.Page.HOLLOW);
            Lore.say(p, Lore.Line.HOLLOW);
        }
        return false;
    }

    /** Що слабша тінь, то менше лат на ній тримається. */
    private void shed() {
        int left = isAlive() ? (int) Math.ceil(getHealth() / getMaxHealth() * 5) - 1 : 0, lose = MathHelper.clamp(4 - Math.max(left, isAlive() ? 1 : 0), 0, 4);
        while (gone < lose) {
            EquipmentSlot s = FALLS[gone++];
            ItemStack had = getEquippedStack(s);
            equipStack(s, ItemStack.EMPTY);
            if (!had.isEmpty()) scatter(had, s == EquipmentSlot.HEAD ? 1.7 : s == EquipmentSlot.CHEST ? 1.2 : 0.5);
            playSound(SoundEvents.ENTITY_ZOMBIE_ATTACK_IRON_DOOR, 0.5f, 1.3f);
        }
    }

    /** Брязкає й котиться, та підібрати нічого: з них сиплеться сама іржа. */
    private void scatter(ItemStack s, double up) {
        ItemEntity i = new ItemEntity(getWorld(), getX(), getY() + up, getZ(), s.copy());
        i.setVelocity((random.nextDouble() - 0.5) * 0.3, 0.24, (random.nextDouble() - 0.5) * 0.3);
        if (i.getStack().isDamageable()) i.getStack().setDamage(i.getStack().getMaxDamage() - 1); // і лійка нічого путнього не вкраде
        i.setPickupDelayInfinite();
        getWorld().spawnEntity(i);
        Pieces.add(i, 50);
    }

    /** Уламки зникають самі. */
    static final class Pieces {
        private static final Map<ItemEntity, Integer> ALL = new HashMap<>();

        static void add(ItemEntity i, int ticks) {
            ALL.put(i, ticks);
        }

        static void tick() {
            ALL.entrySet().removeIf(e -> {
                ItemEntity i = e.getKey();
                if (i.isRemoved()) return true;
                e.setValue(e.getValue() - 1);
                if (e.getValue() > 0) return false;
                ShadowLogic.puff(i, 3);
                i.discard();
                return true;
            });
        }
    }

    // ---- Розум ----

    public void rouse(ServerPlayerEntity by) {
        rouse();
    }

    void rouse() {
        if (stage() != STANDS) return;
        dataTracker.set(STAGE, WAKES);
        wake = 24;
        playSound(SoundEvents.ITEM_ARMOR_EQUIP_CHAIN.value(), 1.4f, 0.6f);
    }

    /** Замовити прийом: для перевірки. */
    public void wish(Trick t) {
        wish = t;
        rest = Math.min(rest, 3);
        plan.clear();
        winded = false;
        lamp = null;
        lampIn = Math.max(lampIn, 200);
        if (t == Trick.SNUFF) lampIn = 0;
    }

    @Override
    protected void mobTick() {
        super.mobTick();
        ServerWorld w = (ServerWorld) getWorld();
        ALL.add(this);
        boolean light = Slant.of(w, getPos(), 1) != null;
        if (light != lit()) {
            dataTracker.set(LIT, light);
            ShadowLogic.sound(this, light ? ModSounds.FLOW_OUT : ModSounds.FLOW_IN, 0.7f);
        }
        PlayerEntity near = w.getClosestPlayer(getX(), getY(), getZ(), 32, e -> e instanceof PlayerEntity p && !p.isCreative() && !p.isSpectator() && p.isAlive());
        List<ServerPlayerEntity> all = stage() == FIGHTS ? Wits.party(this, 32) : List.of();
        mind.tick();
        boolean many = all.size() > 1 && Wits.level(this) > 0;
        if (many && windup() == 0 && doing == 0) { // лати - одному, тінь - іншому
            ServerPlayerEntity to = Wits.pick(this, 32, q -> (stray != null && q == hunted ? 3 : 0) + (q == getTarget() ? -1 : 0) + chased(q));
            if (to != null) near = to;
        } else if (many && getTarget() instanceof ServerPlayerEntity q && all.contains(q)) near = q;
        if (stage() == STANDS) {
            getNavigation().stop();
            if (near != null && near.squaredDistanceTo(this) < 13 * 13) getLookControl().lookAt(near, 1.6f, 1.6f); // голова повільно йде за тобою
            if (near != null && near.squaredDistanceTo(this) < 4.4 * 4.4 && canSee(near)) rouse();
            idle = near == null || near.squaredDistanceTo(this) > 28 * 28 ? idle + 1 : 0;
            if (idle > 20 * 40) discard();
            return;
        }
        if (stage() == WAKES) {
            if (near != null) getLookControl().lookAt(near, 20, 20);
            if (wake % 7 == 3) playSound(SoundEvents.ITEM_ARMOR_EQUIP_IRON.value(), 1, 0.7f + 0.02f * wake);
            if (--wake <= 0) dataTracker.set(STAGE, FIGHTS);
            return;
        }
        if (stray != null && strays(w, light) && !many) { // без тіні лати лише стоять
            getNavigation().stop();
            return;
        }
        if (!light && age % 20 == 0) heal(1); // удома, всередині, болить менше
        if (near == null) {
            setTarget(null);
            getNavigation().stop();
            dataTracker.set(WINDUP, 0);
            if (++idle > 160) {
                dataTracker.set(STAGE, STANDS);
                idle = 0;
            }
            return;
        }
        idle = 0;
        setTarget(near);
        setAttacking(true);
        shot(w);
        if (doing > 0) {
            charge(w);
            return;
        }
        double far = distanceTo(near);
        if (windup() > 0) {
            getNavigation().stop();
            int left = windup() - 1;
            if (trick == Trick.SNUFF && lamp != null) getLookControl().lookAt(lamp.getX() + 0.5, lamp.getY() + 0.5, lamp.getZ() + 0.5, 40, 40);
            else if (left > 5) face(near);
            if (trick == Trick.SMASH && left == 9 && feint > 0) { // меч завис: хто відскочив зарано, той і впіймався
                feint--;
                face(near);
                return;
            }
            dataTracker.set(WINDUP, left);
            if (left == 4 && trick != Trick.CHARGE) swingHand(Hand.MAIN_HAND);
            if (left == 0) {
                mind.next();
                mind.learns();
                act(w, near);
                if (!plan.isEmpty()) rest = 4;
            }
            return;
        }
        if (rest > 0) rest--;
        if (rest == 0 && !plan.isEmpty()) {
            Trick next = plan.poll();
            if (next == Trick.SHADE && (!light || stray != null)) next = Trick.SLASH;
            if (far < 7) {
                begin(next);
                dataTracker.set(WINDUP, Math.max(8, Math.round(next.warn * 0.72f)));
                return;
            }
            plan.clear(); // відбіг: далі нема кого
        }
        if (winded && rest == 0) {
            winded = false;
            mind.tires(Wits.BREATH);
            rest = 40;
            playSound(SoundEvents.ITEM_ARMOR_EQUIP_CHAIN.value(), 1, 0.5f);
        }
        if (lamps(w, near)) return;
        getLookControl().lookAt(near, 30, 30);
        Trick t = rest > 0 ? null : wish != null ? wish : pick(far);
        if (t == null && rest < 12 && Wits.level(this) > 0 && Wits.eats(near) && far > 3 && far < 10 && isOnGround()) { // їси просто в бою
            t = Trick.CHARGE;
            Wits.notes(near, "eat");
        }
        if (t != null && (wish != null || canSee(near) && Math.abs(near.getY() - getY()) < 2)) {
            boolean asked = wish != null;
            wish = null;
            begin(t);
            if (asked) feint = 0;
            if (!asked) combo(t);
            return;
        }
        if (light && rest > 5 && far < 6.5 && Wits.level(this) > 0 && stray == null) { // береже серце: стає так, щоб власна тінь лягала від тебе, а не до тебе
            float[] way = Slant.of(w, getPos(), 1);
            if (way != null) {
                Vec3d lies = new Vec3d(way[0], 0, way[1]);
                if (lies.lengthSquared() > 0.05 && lies.normalize().dotProduct(near.getPos().subtract(getPos()).multiply(1, 0, 1).normalize()) > -0.3) {
                    Vec3d to = near.getPos().add(lies.normalize().multiply(3.3));
                    if (age % 5 == 0) getNavigation().startMovingTo(to.x, near.getY(), to.z, 1.15);
                    return;
                }
            }
        }
        if (far > 2.2 && age % 5 == 0) getNavigation().startMovingTo(near, light ? 1 : 1.35);
        else if (far <= 2.2) getNavigation().stop();
    }

    private Trick pick(double far) {
        if (lit() && stray == null && far > Trick.SHADE.near && far < Trick.SHADE.far && getWorld().getTime() - loosed > (Wits.level(this) > 1 ? 180 : 300) && Wits.level(this) > 0 && random.nextInt(22) == 0) return Trick.SHADE;
        if (far < Trick.SLASH.far) return Sense.taste(mind, getTarget() != null && Wits.level(this) > 0 && Wits.hides(getTarget()) ? List.of(Trick.SMASH, Trick.SMASH, Trick.SLASH) : Wits.level(this) > 0 ? List.of(Trick.SMASH, Trick.SMASH, Trick.THRUST, Trick.SLASH, Trick.SLASH, Trick.SLASH, Trick.STOMP) : List.of(Trick.SMASH, Trick.SMASH, Trick.THRUST, Trick.SLASH, Trick.SLASH, Trick.SLASH), random);
        if (far < Trick.THRUST.far && random.nextInt(9) == 0) return Trick.THRUST;
        if (Wits.level(this) > 0 && far > Trick.HURL.near && far < Trick.HURL.far && flung.isEmpty() && getTarget() != null && canSee(getTarget()) && random.nextInt(24) == 0) return Trick.HURL;
        return far > Trick.CHARGE.near && far < Trick.CHARGE.far && random.nextInt(14) == 0 && isOnGround() ? Trick.CHARGE : null;
    }

    private int chased(ServerPlayerEntity q) {
        int n = 0;
        for (Hollow h : ALL) if (h != this && h.isAlive() && h.getWorld() == getWorld() && h.getTarget() == q) n++;
        return n;
    }

    private void combo(Trick first) {
        if (random.nextFloat() > Wits.eager(this, 0)) return;
        List<Trick[]> can = new java.util.ArrayList<>();
        for (Trick[] c : COMBOS) if (c[0] == first) can.add(c);
        if (!can.isEmpty()) plays(can.get(random.nextInt(can.size())));
    }

    private void plays(Trick[] c) {
        plan.clear();
        mind.opens(c.length);
        for (int i = 1; i < c.length; i++) plan.add(c[i]);
        winded = true;
    }

    /** Замовити зв'язку: для перевірки. */
    public void combo(int i) {
        lamp = null;
        lampIn = Math.max(lampIn, 400);
        Trick[] c = COMBOS[i % COMBOS.length];
        begin(c[0]);
        plays(c);
    }

    /** За ким біжить тінь: для перевірки. */
    public ServerPlayerEntity hunted() {
        return hunted;
    }

    public boolean gasps() {
        return mind.spent();
    }

    /** Тінь зірвалася з-під ніг: біжить підлогою, підкрадається й б'є знизу. Поки вона там, по ній і бий. true - лати стоять. */
    private boolean strays(ServerWorld w, boolean light) {
        boolean home = --strayFor <= 0 || !light || hunted == null || !hunted.isAlive() || hunted.getWorld() != w || hunted.isSpectator() || hunted.isCreative();
        Vec3d to = (home ? getPos() : hunted.getPos()).subtract(stray).multiply(1, 0, 1);
        double far = to.length(), fast = home ? 0.62 : 0.235 + 0.03 * Wits.level(this);
        if (pounce > 0) {
            pounce--;
        } else if (home && far < 0.7) {
            stray = null;
            hunted = null;
            dataTracker.set(AWAY, new org.joml.Vector3f());
            ShadowLogic.sound(this, ModSounds.FLOW_IN, 0.8f);
            rest = Math.max(rest, 14);
            return false;
        } else {
            if (!home && far < 0.8) {
                Vec3d at = stray;
                pounce = 24;
                Blows.burst(this, at, 1.35f, 13, 0, e -> {
                    if (!e.damage(getDamageSources().mobAttack(this), (float) getAttributeValue(EntityAttributes.GENERIC_ATTACK_DAMAGE) * Trick.SHADE.power)) return;
                    e.addVelocity(0, 0.4, 0);
                    e.velocityModified = true;
                });
                ShadowLogic.sound(this, ModSounds.HEARTBEAT, 0.9f);
                if (++bites > Wits.level(this)) strayFor = Math.min(strayFor, 26);
            } else {
                Vec3d on = stray.add(to.normalize().multiply(Math.min(fast, far)));
                double y = Slant.top(w, new BlockPos.Mutable(), MathHelper.floor(on.x), MathHelper.floor(stray.y + 0.01), MathHelper.floor(on.z), 2, 4);
                if (!Double.isNaN(y)) stray = new Vec3d(on.x, y, on.z);
                else if (home) stray = new Vec3d(on.x, getY(), on.z);
                else strayFor -= 8; // стіна: тінь по ній не лізе
                if (age % 5 == 0) w.spawnParticles(ModParticles.DROP, stray.x, stray.y + 0.08, stray.z, 3, 0.2, 0.02, 0.2, 0.06);
                if (age % 9 == 0) ShadowLogic.sound(this, ModSounds.SPLAT, 1.4f);
            }
        }
        Vec3d d = stray.subtract(getPos());
        dataTracker.set(AWAY, d.toVector3f());
        return true;
    }

    private void begin(Trick t) {
        mind.eyes(getTarget() == null ? this : getTarget());
        mind.tries(t);
        feint = t == Trick.SMASH && random.nextFloat() < 0.28f * Wits.level(this) ? 7 + random.nextInt(8) : 0;
        trick = t;
        touched = false;
        dataTracker.set(TRICK, t.ordinal());
        dataTracker.set(WINDUP, t.warn);
        getNavigation().stop();
        playSound(t == Trick.SMASH ? SoundEvents.ITEM_ARMOR_EQUIP_NETHERITE.value() : SoundEvents.ITEM_ARMOR_EQUIP_IRON.value(), 1, t == Trick.SMASH ? 0.6f : 0.8f);
    }

    private ItemStack flung = ItemStack.EMPTY;

    /** Збереглося, поки меч летів: у світ іде вже з мечем у руці. */
    @Override
    public net.minecraft.nbt.NbtCompound writeNbt(net.minecraft.nbt.NbtCompound n) {
        if (flung.isEmpty()) return super.writeNbt(n);
        equipStack(EquipmentSlot.MAINHAND, flung);
        super.writeNbt(n);
        equipStack(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
        return n;
    }

    /** Кидає меча млином: летить туди й назад. Поки його нема в руці, битися нічим. */
    private void hurl(ServerWorld w, LivingEntity t) {
        if (getMainHandStack().isEmpty()) return;
        flung = getMainHandStack().copy();
        equipStack(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
        Vec3d from = getPos().add(0, 1.15, 0), to = mind.aim(t, 9).subtract(getPos()).multiply(1, 0, 1), way = to.lengthSquared() < 0.1 ? Vec3d.fromPolar(0, bodyYaw) : to.normalize();
        double far = Math.min(13, to.length() + 3.5);
        int out = 15;
        ShadowBolt b = new ShadowBolt(this, w, 0, 0);
        b.becomeBlade(flung);
        b.setPosition(from);
        w.spawnEntity(b);
        playSound(SoundEvents.ITEM_TRIDENT_THROW.value(), 1, 0.6f);
        rest = Math.max(rest, 44);
        java.util.Set<LivingEntity> there = new java.util.HashSet<>(), back = new java.util.HashSet<>();
        ShadowTasks.run(i -> {
            if (b.isRemoved() || isRemoved() || !isAlive()) {
                b.discard();
                return false;
            }
            boolean away = i < out;
            Vec3d hand = getPos().add(0, 1.15, 0), at = away ? from.add(way.multiply(far * MathHelper.sin((i + 1f) / out * MathHelper.HALF_PI))) : b.getPos().add(hand.subtract(b.getPos()).normalize().multiply(Math.min(0.95, 0.3 + (i - out) * 0.06)));
            b.setVelocity(at.subtract(b.getPos()));
            if (i % 5 == 0) w.playSound(null, at.x, at.y, at.z, SoundEvents.ENTITY_PLAYER_ATTACK_SWEEP, net.minecraft.sound.SoundCategory.HOSTILE, 0.5f, 0.6f);
            for (ServerPlayerEntity p : Blows.prey(w, at.add(0, -1, 0), 2.6)) {
                java.util.Set<LivingEntity> done = away ? there : back;
                if (done.contains(p) || p.getPos().subtract(at).horizontalLength() > 1.15 || Math.abs(p.getY() + 0.9 - at.y) > 1.25) continue;
                done.add(p);
                if (p.damage(getDamageSources().mobAttack(this), (float) getAttributeValue(EntityAttributes.GENERIC_ATTACK_DAMAGE) * (away ? 1 : 0.7f) * Trick.HURL.power)) p.takeKnockback(0.4, -(away ? way.x : -way.x), -(away ? way.z : -way.z));
            }
            if (!away && hand.squaredDistanceTo(at) < 1.3 || i > 80) {
                equipStack(EquipmentSlot.MAINHAND, flung);
                flung = ItemStack.EMPTY;
                b.discard();
                playSound(SoundEvents.ITEM_ARMOR_EQUIP_IRON.value(), 1, 0.9f);
                return false;
            }
            return true;
        });
    }

    private void face(LivingEntity t) {
        float yaw = (float) Math.toDegrees(MathHelper.atan2(-(t.getX() - getX()), t.getZ() - getZ()));
        setYaw(yaw);
        setBodyYaw(yaw);
        getLookControl().lookAt(t, 40, 40);
    }

    private void act(ServerWorld w, LivingEntity t) {
        rest = Wits.rest(this, trick.rest);
        switch (trick) {
            case SLASH -> {
                playSound(SoundEvents.ENTITY_PLAYER_ATTACK_SWEEP, 1, 0.75f);
                hurt(w, 3.1, 0.25, trick.power);
            }
            case SMASH -> { // меч застрягає, і поки він його висмикує, тінь лежить нерухомо
                Vec3d at = getPos().add(Vec3d.fromPolar(0, bodyYaw).multiply(1.9));
                hurt(w, 3.8, 0.72, trick.power);
                ShadowLogic.fx(this, Net.Fx.at(Net.FX_RING, at.add(0, 0.05, 0), 2.2f, 0, 10));
                w.spawnParticles(new net.minecraft.particle.BlockStateParticleEffect(net.minecraft.particle.ParticleTypes.BLOCK, w.getBlockState(BlockPos.ofFloored(at).down())), at.x, at.y + 0.1, at.z, 22, 0.4, 0.05, 0.4, 0.1);
                playSound(SoundEvents.BLOCK_ANVIL_LAND, 0.6f, 0.7f);
            }
            case CHARGE -> {
                doing = 16;
                Vec3d to = mind.aim(t, 7).subtract(getPos()).multiply(1, 0, 1).normalize();
                course = to.multiply(0.52);
                playSound(SoundEvents.ENTITY_RAVAGER_STEP, 1, 0.9f);
            }
            case SNUFF -> snuff(w);
            case STOMP -> { // порожні лати важкі: хвилю перестрибнути
                Vec3d at = getPos().add(Vec3d.fromPolar(0, bodyYaw).multiply(0.5));
                playSound(SoundEvents.BLOCK_ANVIL_LAND, 0.8f, 0.5f);
                Blows.quake(this, at, 7.5f, 19, 0, e -> {
                    if (e.damage(getDamageSources().mobAttack(this), (float) getAttributeValue(EntityAttributes.GENERIC_ATTACK_DAMAGE) * trick.power)) e.takeKnockback(0.7, at.x - e.getX(), at.z - e.getZ());
                });
            }
            case HURL -> hurl(w, t);
            case THRUST -> { // довгий випад: дістає далі, ніж здається, зате вузько
                Vec3d to = mind.aim(t, 3).subtract(getPos()).multiply(1, 0, 1);
                float yaw = (float) Math.toDegrees(MathHelper.atan2(-to.x, to.z));
                if (Math.abs(MathHelper.wrapDegrees(yaw - bodyYaw)) < 50) {
                    setYaw(yaw);
                    setBodyYaw(yaw);
                }
                Vec3d by = Vec3d.fromPolar(0, bodyYaw).multiply(0.5);
                setVelocity(by.x, getVelocity().y, by.z);
                velocityModified = true;
                playSound(SoundEvents.ENTITY_PLAYER_ATTACK_CRIT, 1, 0.7f);
                hurt(w, 4.1, 0.93, trick.power);
            }
            case SHADE -> {
                if (!lit() || !(t instanceof ServerPlayerEntity p)) return;
                List<ServerPlayerEntity> all = Wits.party(this, 24);
                hunted = p;
                if (all.size() > 1) for (ServerPlayerEntity q : all) if (q != p) hunted = q; // найдальшому від лат
                stray = getPos();
                strayFor = 110 + 30 * Wits.level(this);
                bites = pounce = 0;
                loosed = w.getTime();
                playSound(SoundEvents.BLOCK_ANVIL_LAND, 0.5f, 0.6f);
                ShadowLogic.sound(this, ModSounds.FLOW_OUT, 0.6f);
                ShadowLogic.fx(this, Net.Fx.at(Net.FX_RING, getPos().add(0, 0.05, 0), 1.8f, 0, 10));
                ShadowLogic.say(hunted, all.size() > 1 ? "hollow_split" : "hollow_loose");
            }
        }
    }

    private void hurt(ServerWorld w, double reach, double dot, float power) {
        Vec3d look = Vec3d.fromPolar(0, bodyYaw);
        for (PlayerEntity p : w.getEntitiesByClass(PlayerEntity.class, getBoundingBox().expand(reach), e -> e.isAlive() && !e.isSpectator())) {
            Vec3d to = p.getPos().subtract(getPos()).multiply(1, 0, 1);
            if (to.length() > reach + 0.3 || Math.abs(p.getY() - getY()) > 1.9 || to.length() > 0.9 && to.normalize().dotProduct(look) < dot) continue;
            if (p.damage(getDamageSources().mobAttack(this), (float) getAttributeValue(EntityAttributes.GENERIC_ATTACK_DAMAGE) * power)) p.takeKnockback(0.5 * power, -to.x, -to.z);
        }
    }

    private void charge(ServerWorld w) {
        doing--;
        setVelocity(course.x, getVelocity().y, course.z);
        velocityModified = true;
        float yaw = (float) Math.toDegrees(MathHelper.atan2(-course.x, course.z));
        setYaw(yaw);
        setBodyYaw(yaw);
        setHeadYaw(yaw);
        if (doing % 3 == 0) playSound(SoundEvents.ITEM_ARMOR_EQUIP_CHAIN.value(), 0.9f, 0.8f);
        if (!touched) for (PlayerEntity p : w.getEntitiesByClass(PlayerEntity.class, getBoundingBox().expand(0.7), e -> e.isAlive() && !e.isSpectator())) {
            touched = true;
            if (p.damage(getDamageSources().mobAttack(this), (float) getAttributeValue(EntityAttributes.GENERIC_ATTACK_DAMAGE) * trick.power)) {
                p.takeKnockback(1.3, -course.x, -course.z);
                p.velocityModified = true;
            }
            doing = Math.min(doing, 3);
        }
        if (horizontalCollision && doing > 0) { // у стіну з розгону: довго збирається докупи
            doing = 0;
            rest = 64;
            playSound(SoundEvents.ENTITY_ZOMBIE_ATTACK_IRON_DOOR, 1, 0.7f);
        }
        if (doing == 0) setVelocity(0, getVelocity().y, 0);
    }

    /** Стріла, що впала в тінь, болить так само, як і лезо. */
    private void shot(ServerWorld w) {
        if (age % 2 != 0 || !lit()) return;
        for (PersistentProjectileEntity a : w.getEntitiesByClass(PersistentProjectileEntity.class, getBoundingBox().expand(9, 2.5, 9), a -> a.getOwner() instanceof ServerPlayerEntity && a.age < 1200)) {
            if (a.getVelocity().lengthSquared() > 0.02 || arrows.contains(a.getId()) || a.age < 2) continue;
            arrows.add(a.getId());
            float k = Slant.along(this, a.getPos(), 0.25);
            if (k >= 0) strike((ServerPlayerEntity) a.getOwner(), 8, k > 0.5f && k < 0.82f, a.getPos());
            if (!isAlive()) return;
        }
        for (PlayerEntity p : w.getPlayers()) if (age % 10 == 0 && p instanceof ServerPlayerEntity s && s.squaredDistanceTo(this) < 100) { // калюжа й сама тінь: досить підпливти
            ShadowData d = ShadowData.get(s);
            if (d.has(ShadowData.PUDDLE) && Slant.along(this, s.getPos(), 0.2) >= 0) strike(s, 3 + d.level * 0.12f, false, s.getPos());
            if (!isAlive()) return;
        }
    }

    // ---- Світло йому заважає ----

    static boolean lamp(BlockState s) {
        return s.getBlock() instanceof TorchBlock || s.getBlock() instanceof LanternBlock || s.getBlock() instanceof AbstractCandleBlock && s.get(Properties.LIT) || s.getBlock() instanceof CampfireBlock && s.get(Properties.LIT);
    }

    private boolean lamps(ServerWorld w, LivingEntity t) {
        if (lamp != null) {
            if (!lamp(w.getBlockState(lamp)) || --lampFor <= 0) {
                lamp = null;
                lampIn = 120 + random.nextInt(80);
                return false;
            }
            double far = getEyePos().distanceTo(Vec3d.ofCenter(lamp));
            if (far < 2.7) {
                begin(Trick.SNUFF);
                return true;
            }
            if (age % 6 == 0 && !getNavigation().startMovingTo(lamp.getX() + 0.5, lamp.getY(), lamp.getZ() + 0.5, 1.15)) lampFor -= 20;
            getLookControl().lookAt(lamp.getX() + 0.5, lamp.getY() + 0.5, lamp.getZ() + 0.5, 30, 30);
            return true;
        }
        if (!lit() || --lampIn > 0 || !w.getGameRules().getBoolean(GameRules.DO_MOB_GRIEFING)) return false;
        lampIn = 60;
        double best = 1e9;
        for (BlockPos b : BlockPos.iterate(getBlockPos().add(-8, -2, -8), getBlockPos().add(8, 3, 8))) {
            if (!lamp(w.getBlockState(b)) || b.getSquaredDistance(getPos()) >= best) continue;
            best = b.getSquaredDistance(getPos());
            lamp = b.toImmutable();
        }
        lampFor = 110;
        return lamp != null;
    }

    private void snuff(ServerWorld w) {
        BlockPos b = lamp;
        lamp = null;
        lampIn = 170 + random.nextInt(120);
        if (b == null || !lamp(w.getBlockState(b)) || getEyePos().distanceTo(Vec3d.ofCenter(b)) > 3.4) return;
        BlockState s = w.getBlockState(b);
        if (s.getBlock() instanceof TorchBlock || s.getBlock() instanceof LanternBlock) w.breakBlock(b, true, this);
        else w.setBlockState(b, s.with(Properties.LIT, false));
        w.playSound(null, b, SoundEvents.BLOCK_FIRE_EXTINGUISH, net.minecraft.sound.SoundCategory.HOSTILE, 0.6f, 0.8f);
        w.spawnParticles(ModParticles.WISP, b.getX() + 0.5, b.getY() + 0.6, b.getZ() + 0.5, 10, 0.15, 0.2, 0.15, 0.02);
    }

    // ---- Дрібниці ----

    @Override
    public void onDeath(DamageSource source) {
        super.onDeath(source);
        if (!(getWorld() instanceof ServerWorld w)) return;
        gone = Math.min(gone, 4);
        while (gone < 4) {
            EquipmentSlot s = FALLS[gone++];
            ItemStack had = getEquippedStack(s);
            equipStack(s, ItemStack.EMPTY);
            if (!had.isEmpty()) scatter(had, 1);
        }
        scatter(getMainHandStack(), 1);
        equipStack(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
        Vec3d at = heartAt();
        ShadowLogic.fx(this, Net.Fx.at(Net.FX_PUDDLE, at == null ? getPos() : at, 1.1f, 0, 40));
        playSound(SoundEvents.ENTITY_IRON_GOLEM_DAMAGE, 1, 0.7f);
        ShadowLogic.puff(this, 12);
        if (!(source.getAttacker() instanceof ServerPlayerEntity p)) return;
        ShadowLogic.say(p, "hollow_dead");
        ShadowLogic.task(p, "hollow", 0.12f);
    }

    @Override
    protected void dropEquipment(ServerWorld world, DamageSource source, boolean causedByPlayer) {
        if (!causedByPlayer) return;
        int i = random.nextInt(4);
        ItemStack s = new ItemStack(SETS[set][i]);
        s.setDamage(random.nextInt(Math.max(1, s.getMaxDamage() / 3)));
        var all = world.getRegistryManager().get(net.minecraft.registry.RegistryKeys.ENCHANTMENT);
        all.getEntry(random.nextBoolean() ? net.minecraft.enchantment.Enchantments.PROTECTION : net.minecraft.enchantment.Enchantments.UNBREAKING).ifPresent(e -> s.addEnchantment(e, 2 + random.nextInt(2)));
        dropStack(s);
        dropStack(new ItemStack(ModItems.ESSENCE, 3 + random.nextInt(3)));
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return SoundEvents.ENTITY_IRON_GOLEM_HURT;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SoundEvents.ENTITY_ITEM_BREAK;
    }

    @Override
    protected void playStepSound(BlockPos pos, BlockState state) {
        playSound(SoundEvents.ITEM_ARMOR_EQUIP_CHAIN.value(), 0.45f, 0.7f + random.nextFloat() * 0.2f);
    }

    @Override
    public boolean isPushable() {
        return stage() != STANDS && super.isPushable();
    }

    @Override
    public boolean canHaveStatusEffect(net.minecraft.entity.effect.StatusEffectInstance effect) {
        return effect.getEffectType() == ModEffects.BOUND; // отрути й вогню порожнеча не помічає
    }

    /** Залізо береже лати, а не тінь. */
    @Override
    public int getArmor() {
        return 0;
    }
}
