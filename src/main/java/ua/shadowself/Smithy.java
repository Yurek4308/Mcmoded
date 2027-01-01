package ua.shadowself;

import com.mojang.serialization.Codec;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.ItemEnchantmentsComponent;
import net.minecraft.component.type.NbtComponent;
import net.minecraft.enchantment.Enchantment;
import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.enchantment.Enchantments;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.attribute.DefaultAttributeContainer;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.boss.BossBar;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.data.DataTracker;
import net.minecraft.entity.data.TrackedData;
import net.minecraft.entity.data.TrackedDataHandlerRegistry;
import net.minecraft.entity.mob.HostileEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.registry.tag.FluidTags;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvent;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.Rarity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Кузня на ногах. Кує собі зброю просто в бою: стане, вдарить тричі, і щоразу виходить інша. Збий їй кування, і залізо трісне.
 * Кинеш у горно своє, вона перекує його на краще, але доти битиметься ним же проти тебе. А відро води її глушить.
 */
public class Smithy extends Brute {
    /** Меч навідліг; спис уперед; ланцюг із гаком довкола; молот; без зброї: вугілля; міхи. */
    public static final int SLASH = 0, THRUST = 1, SPIN = 2, MAUL = 3, COALS = 4, BELLOWS = 5;
    /** Ходить; кує; залита водою. */
    public static final int WALKS = 0, FORGES = 1, DOUSED = 2;
    /** Що в руці: нічого, меч, спис, ланцюг, молот. */
    public static final int NONE = 0, SWORD = 1, SPEAR = 2, CHAIN = 3, HAMMER = 4;
    private static final int[] WARN = {17, 18, 20, 21, 18, 18};
    static final int WORK = 66;
    private static final TrackedData<Integer> WEAPON = DataTracker.registerData(Smithy.class, TrackedDataHandlerRegistry.INTEGER), STRIKES = DataTracker.registerData(Smithy.class, TrackedDataHandlerRegistry.INTEGER);
    private static final TrackedData<ItemStack> FED = DataTracker.registerData(Smithy.class, TrackedDataHandlerRegistry.ITEM_STACK);
    private static AttachmentType<Long> last;

    /** Мандрівний молот: лагодить те, що в іншій руці, а присівши - те, що на друзях. */
    public static final Item MALLET = Curios.item("traveling_hammer", new Item.Settings().maxDamage(220).rarity(Rarity.EPIC), 50, Smithy::mends);

    private ItemStack gear = ItemStack.EMPTY;
    private UUID whose;
    private int used, forged, doused, held, blown;
    private float hurt, yaw0;
    private boolean once;

    public Smithy(EntityType<? extends Smithy> type, World world) {
        super(type, world, "smithy", BossBar.Color.YELLOW, 3);
        experiencePoints = 50;
        setPathfindingPenalty(net.minecraft.entity.ai.pathing.PathNodeType.LAVA, 0);
        setPathfindingPenalty(net.minecraft.entity.ai.pathing.PathNodeType.DAMAGE_FIRE, 0);
        setPathfindingPenalty(net.minecraft.entity.ai.pathing.PathNodeType.DANGER_FIRE, 0);
    }

    public static DefaultAttributeContainer.Builder createAttributes() {
        return HostileEntity.createHostileAttributes().add(EntityAttributes.GENERIC_MAX_HEALTH, 110).add(EntityAttributes.GENERIC_ATTACK_DAMAGE, 7.5).add(EntityAttributes.GENERIC_MOVEMENT_SPEED, 0.24).add(EntityAttributes.GENERIC_FOLLOW_RANGE, 44)
                .add(EntityAttributes.GENERIC_KNOCKBACK_RESISTANCE, 1).add(EntityAttributes.GENERIC_STEP_HEIGHT, 1.1).add(EntityAttributes.GENERIC_ARMOR, 8).add(EntityAttributes.GENERIC_SAFE_FALL_DISTANCE, 20);
    }

    static void init() {
        last = AttachmentRegistry.create(ShadowSelf.id("smithy_day"), a -> a.persistent(Codec.LONG).copyOnDeath());
    }

    static void tick(ServerPlayerEntity p, ShadowData d) {
        if (p.age % 100 != 83 || !time(p, d, 8, 12600, 21500, 8, last, 32)) return;
        Vec3d at = spot(p, 28, 12, (w, b) -> w.isAir(b.up(2)));
        if (at == null) return;
        p.setAttached(last, p.getServerWorld().getServer().getOverworld().getTimeOfDay() / 24000);
        create(p.getServerWorld(), at, d.level);
    }

    public static Smithy create(ServerWorld w, Vec3d at, int level) {
        return place(new Smithy(ModEntities.SMITHY, w), w, at, 62 + level * 2.6, 5.6 + level * 0.14, w.random.nextInt(360));
    }

    @Override
    protected void initDataTracker(DataTracker.Builder b) {
        super.initDataTracker(b);
        b.add(WEAPON, 0);
        b.add(STRIKES, 0);
        b.add(FED, ItemStack.EMPTY);
    }

    public int weapon() {
        return dataTracker.get(WEAPON);
    }

    /** Котрий удар по ковадлу: для екрана. */
    public int strikes() {
        return dataTracker.get(STRIKES);
    }

    /** Що лежить у горні: видно всім. */
    public ItemStack fed() {
        return dataTracker.get(FED);
    }

    @Override
    public String plot() {
        return super.plot() + " weapon " + weapon() + " used " + used + " gear " + gear + " once " + once;
    }

    // ---- Кує ----

    @Override
    protected boolean busy(ServerWorld w, List<ServerPlayerEntity> all) {
        if (doused > 0) doused--;
        if (age % 3 == 0 && state() != DOUSED) { // дим із димаря
            Vec3d at = getPos().add(ahead().multiply(-0.5)).add(0, 3.1, 0);
            w.spawnParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE, at.x, at.y, at.z, 0, 0, 1, 0, 0.05);
        }
        if (!gear.isEmpty() && ++held > 420) spits(w);
        if (state() == DOUSED) {
            getNavigation().stop();
            if (age % 5 == 0) w.spawnParticles(ParticleTypes.CLOUD, getX(), getY() + 1.6, getZ(), 4, 0.5, 0.4, 0.5, 0.03);
            if (inState > 100) {
                state(WALKS);
                rest = 10;
            }
            return true;
        }
        if (doused == 0 && (isTouchingWater() && age % 10 == 0)) douse(null);
        if (state() == FORGES) {
            forges(w, all);
            return true;
        }
        if (age % 4 == 0) gulps(w);
        if (blown > 0) {
            blows(w);
            return true;
        }
        if (windup() == 0 && weapon() == NONE && forged <= 0 && prey != null && distanceTo(prey) < 18) {
            breaks();
            getNavigation().stop();
            hurt = 0;
            dataTracker.set(STRIKES, 0);
            state(FORGES);
            for (ServerPlayerEntity p : all) if (distanceTo(p) < 20) ShadowLogic.say(p, "smithy_forges");
            return true;
        }
        if (forged > 0) forged--;
        return false;
    }

    private void forges(ServerWorld w, List<ServerPlayerEntity> all) {
        getNavigation().stop();
        if (prey != null) face(prey.getPos(), 4);
        Vec3d at = getPos().add(ahead().multiply(1.35)).add(0, 1.0, 0);
        if (hurt > getMaxHealth() * 0.1f) { // збили: залізо тріснуло
            state(WALKS);
            forged = 130;
            mind.tires(70);
            rest = 70;
            w.playSound(null, getX(), getY(), getZ(), SoundEvents.ENTITY_ITEM_BREAK, SoundCategory.HOSTILE, 1.6f, 0.5f);
            w.spawnParticles(ParticleTypes.LAVA, at.x, at.y, at.z, 16, 0.3, 0.2, 0.3, 0);
            for (ServerPlayerEntity p : all) if (fought.contains(p.getUuid())) {
                ShadowLogic.say(p, "smithy_cracked");
                Path.done(p, Path.SMITHY_CRACK);
            }
            return;
        }
        if (inState % 20 == 16) {
            dataTracker.set(STRIKES, strikes() + 1);
            w.playSound(null, at.x, at.y, at.z, SoundEvents.BLOCK_ANVIL_USE, SoundCategory.HOSTILE, 1.4f, 0.7f + 0.1f * strikes());
            w.spawnParticles(ParticleTypes.LAVA, at.x, at.y, at.z, 8, 0.2, 0.1, 0.2, 0);
            w.spawnParticles(ParticleTypes.FLAME, at.x, at.y, at.z, 24, 0.1, 0.1, 0.1, 0.16);
            Blows.quake(this, getPos(), 5.5f, 13, 2, e -> hurts(e, 0.45f, 0.5)); // іскри кільцем: підстрибни
        }
        if (inState < WORK) return;
        int was = weapon(), next = 1 + random.nextInt(4);
        arm(next == lastWeapon ? next % 4 + 1 : next);
        lastWeapon = weapon();
        state(WALKS);
        rest = 8;
        w.playSound(null, getX(), getY(), getZ(), SoundEvents.BLOCK_LAVA_EXTINGUISH, SoundCategory.HOSTILE, 1.3f, 1.4f);
        for (ServerPlayerEntity p : all) if (distanceTo(p) < 20) ShadowLogic.say(p, "smithy_weapon" + weapon());
    }

    private int lastWeapon;
    /** Для екрана: дзвін останнього удару по ковадлу, від одиниці до нуля. */
    public float clang, lastClang;
    private int rang;

    @Override
    public void tick() {
        super.tick();
        if (!getWorld().isClient) return;
        lastClang = clang;
        clang = Math.max(0, clang - 0.09f);
        if (strikes() != rang) {
            rang = strikes();
            if (rang > 0) clang = 1;
        }
    }

    public void arm(int weapon) {
        dataTracker.set(WEAPON, weapon);
        used = 0;
    }

    /** Ковтає кинуте залізо: зброю, обладунок, знаряддя. Одне за появу. */
    private void gulps(ServerWorld w) {
        if (once || !gear.isEmpty()) return;
        for (ItemEntity i : w.getEntitiesByClass(ItemEntity.class, getBoundingBox().expand(2.4, 1, 2.4), i -> i.isAlive() && i.age > 6 && i.getOwner() instanceof ServerPlayerEntity && good(i.getStack()))) {
            gear = i.getStack().copy();
            whose = i.getOwner().getUuid();
            once = true;
            held = 0;
            dataTracker.set(FED, gear.copy());
            i.discard();
            playSound(SoundEvents.ENTITY_GENERIC_BURN, 1.6f, 0.6f);
            playSound(SoundEvents.ENTITY_RAVAGER_ROAR, 1, 0.6f);
            Vec3d at = getPos().add(ahead()).add(0, 1.5, 0);
            w.spawnParticles(ParticleTypes.FLAME, at.x, at.y, at.z, 40, 0.3, 0.3, 0.3, 0.08);
            if (w.getPlayerByUuid(whose) instanceof ServerPlayerEntity p) {
                ShadowLogic.say(p, "smithy_gulp", gear.getName());
                Path.done(p, Path.SMITHY_GEAR);
            }
            return;
        }
    }

    private static boolean good(ItemStack s) {
        return s.isDamageable() && s.getItem() != MALLET && !(s.getItem() instanceof ShadowWeaponItem) && !reforged(s);
    }

    private static boolean reforged(ItemStack s) {
        return s.getOrDefault(DataComponentTypes.CUSTOM_DATA, NbtComponent.DEFAULT).contains("shadowself_reforged");
    }

    /** Перековане: ціле, і одне з чар на щабель вище, хоч би й над звичайну межу. Вдруге вже не вийде. */
    static ItemStack better(ServerWorld w, ItemStack s) {
        ItemStack r = s.copy();
        r.setDamage(0);
        ItemEnchantmentsComponent has = EnchantmentHelper.getEnchantments(r);
        List<RegistryEntry<Enchantment>> low = new ArrayList<>(), top = new ArrayList<>();
        for (RegistryEntry<Enchantment> e : has.getEnchantments()) if (e.value().getMaxLevel() > 1) (has.getLevel(e) < e.value().getMaxLevel() ? low : top).add(e);
        EnchantmentHelper.apply(r, b -> {
            if (!low.isEmpty() || !top.isEmpty()) {
                RegistryEntry<Enchantment> e = low.isEmpty() ? top.get(w.random.nextInt(top.size())) : low.get(w.random.nextInt(low.size()));
                b.set(e, has.getLevel(e) + 1);
            } else b.add(w.getRegistryManager().get(RegistryKeys.ENCHANTMENT).entryOf(Enchantments.UNBREAKING), 2);
        });
        NbtComponent.set(DataComponentTypes.CUSTOM_DATA, r, n -> n.putBoolean("shadowself_reforged", true));
        return r;
    }

    /** Віддає перековане: летить просто до того, хто кинув. */
    private void spits(ServerWorld w) {
        if (gear.isEmpty()) return;
        ItemStack s = better(w, gear);
        Vec3d from = getPos().add(ahead()).add(0, 1.6, 0);
        ServerPlayerEntity p = whose != null && w.getPlayerByUuid(whose) instanceof ServerPlayerEntity q ? q : null;
        Vec3d to = p == null ? ahead().multiply(3) : p.getPos().subtract(from);
        ItemEntity i = new ItemEntity(w, from.x, from.y, from.z, s, MathHelper.clamp(to.x * 0.06, -0.8, 0.8), 0.36, MathHelper.clamp(to.z * 0.06, -0.8, 0.8));
        i.setPickupDelay(12);
        i.setNeverDespawn();
        i.setInvulnerable(true);
        i.setGlowing(true);
        w.spawnEntity(i);
        gear = ItemStack.EMPTY;
        dataTracker.set(FED, ItemStack.EMPTY);
        w.playSound(null, from.x, from.y, from.z, SoundEvents.BLOCK_ANVIL_USE, SoundCategory.HOSTILE, 1.2f, 1.3f);
        w.playSound(null, from.x, from.y, from.z, SoundEvents.ITEM_TOTEM_USE, SoundCategory.HOSTILE, 0.5f, 1.5f);
        w.spawnParticles(ParticleTypes.LAVA, from.x, from.y, from.z, 14, 0.2, 0.2, 0.2, 0);
        if (p != null) ShadowLogic.say(p, "smithy_back", s.getName());
    }

    /** Вода: шипить, холоне, стоїть. */
    void douse(ServerPlayerEntity p) {
        if (doused > 0 || state() == DOUSED) return;
        doused = 620;
        breaks();
        blown = 0;
        if (weapon() == NONE) forged = 120;
        state(DOUSED);
        ServerWorld w = (ServerWorld) getWorld();
        w.playSound(null, getX(), getY(), getZ(), SoundEvents.BLOCK_FIRE_EXTINGUISH, SoundCategory.HOSTILE, 2, 0.5f);
        w.spawnParticles(ParticleTypes.CLOUD, getX(), getY() + 1.6, getZ(), 50, 0.7, 0.6, 0.7, 0.08);
        for (ServerPlayerEntity q : Wits.party(this, 24)) {
            ShadowLogic.say(q, "smithy_doused");
            if (q == p || p == null) Path.done(q, Path.SMITHY_WATER);
        }
    }

    @Override
    public ActionResult interactMob(PlayerEntity player, Hand hand) {
        ItemStack s = player.getStackInHand(hand);
        if (!s.isOf(Items.WATER_BUCKET) && !s.isOf(Items.POWDER_SNOW_BUCKET)) return super.interactMob(player, hand);
        if (player instanceof ServerPlayerEntity p) {
            if (doused > 0) {
                ShadowLogic.say(p, "smithy_hot");
                return ActionResult.CONSUME;
            }
            douse(p);
            if (!p.isCreative()) p.setStackInHand(hand, new ItemStack(Items.BUCKET));
        }
        return ActionResult.success(getWorld().isClient);
    }

    // ---- Удари ----

    @Override
    protected int[] warn() {
        return WARN;
    }

    @Override
    protected void can(ServerWorld w, List<Integer> can, double far) {
        switch (weapon()) {
            case SWORD -> {
                if (far < 5.4) can.add(SLASH);
            }
            case SPEAR -> {
                if (far < 9) can.add(THRUST);
            }
            case CHAIN -> {
                if (far < 8) can.add(SPIN);
            }
            case HAMMER -> {
                if (far < 6.5) can.add(MAUL);
            }
            default -> {
            }
        }
        if (far > 4.5) can.add(COALS);
        if (far < 7.5 && (weapon() == NONE || Wits.level(this) > 0)) can.add(BELLOWS);
    }

    @Override
    protected void start(int t) {
        super.start(t);
        playSound(SoundEvents.ENTITY_IRON_GOLEM_ATTACK, 1.4f, 0.5f);
        playSound(SoundEvents.BLOCK_FURNACE_FIRE_CRACKLE, 1.6f, 0.6f);
    }

    /** Твоє залізо в горні: удари важчі. */
    private float heavy() {
        return gear.isEmpty() ? 1 : 1.2f;
    }

    @Override
    protected void strike(ServerWorld w, int trick, double far) {
        Vec3d dir = ahead();
        switch (trick) {
            case SLASH -> {
                w.playSound(null, getX(), getY(), getZ(), ModSounds.WHOOSH, SoundCategory.HOSTILE, 1.4f, 0.7f);
                arc(w, 5.2, 80, 1.05f * heavy(), 0.8);
                Blows.crescent(this, getPos().add(dir.multiply(2)), bodyYaw, 2, 11, 2, e -> hurts(e, 0.7f * heavy(), 0.4));
            }
            case THRUST -> {
                w.playSound(null, getX(), getY(), getZ(), SoundEvents.ITEM_TRIDENT_RIPTIDE_1.value(), SoundCategory.HOSTILE, 1.2f, 0.7f);
                setVelocity(dir.x * 0.9, 0.12, dir.z * 0.9);
                for (ServerPlayerEntity p : Blows.prey(w, getPos(), 10)) {
                    Vec3d t = p.getPos().subtract(getPos()).multiply(1, 0, 1);
                    double along = t.dotProduct(dir);
                    if (along < 0 || along > 8.4 || t.subtract(dir.multiply(along)).length() > 1.1 || Math.abs(p.getY() - getY()) > 2.4) continue;
                    hurts(p, 1.2f * heavy(), 0.9);
                    p.setOnFireFor(3);
                }
            }
            case SPIN -> { // два кола: зовнішнє й внутрішнє, між ними можна стояти
                w.playSound(null, getX(), getY(), getZ(), SoundEvents.BLOCK_CHAIN_BREAK, SoundCategory.HOSTILE, 1.6f, 0.6f);
                Blows.quake(this, getPos(), 8, 16, 2, e -> {
                    if (!hurts(e, 0.9f * heavy(), 0)) return;
                    Vec3d in = getPos().subtract(e.getPos()).multiply(1, 0, 1).normalize();
                    if (e instanceof ServerPlayerEntity p) fling(p, new Vec3d(in.x * 0.8, 0.3, in.z * 0.8)); // гак чіпляє й тягне
                });
                ShadowTasks.run(t -> {
                    if (isRemoved() || !isAlive() || state() == DOUSED) return false;
                    if (t < 14) return true;
                    Blows.quake(this, getPos(), 8, 16, 2, e -> hurts(e, 0.8f * heavy(), 0.6));
                    return false;
                });
            }
            case MAUL -> {
                Vec3d at = Skills.ground(w, getPos().add(dir.multiply(Math.min(4.6, Math.max(2.2, far)))).add(0, 1, 0));
                w.playSound(null, at.x, at.y, at.z, SoundEvents.BLOCK_ANVIL_LAND, SoundCategory.HOSTILE, 1.3f, 0.5f);
                w.spawnParticles(ParticleTypes.LAVA, at.x, at.y + 0.2, at.z, 14, 0.5, 0.1, 0.5, 0);
                Blows.quake(this, at, 6, 13, 2, e -> hurts(e, 0.7f * heavy(), 0.7));
                for (ServerPlayerEntity p : Blows.prey(w, at, 4)) if (p.getPos().subtract(at).horizontalLength() < 2.1 && Math.abs(p.getY() - at.y) < 2.4) hurts(p, 1.35f * heavy(), 0.4);
            }
            case COALS -> {
                int n = 3 + Wits.level(this);
                ShadowTasks.run(t -> {
                    if (isRemoved() || !isAlive() || prey == null || state() == DOUSED) return false;
                    if (t % 6 != 0) return true;
                    Vec3d at = Skills.ground(w, mind.aim(prey, 16).add((random.nextDouble() - 0.5) * 5 * (t == 0 ? 0 : 1), 0.6, (random.nextDouble() - 0.5) * 5 * (t == 0 ? 0 : 1)));
                    w.playSound(null, getX(), getY(), getZ(), SoundEvents.ENTITY_BLAZE_SHOOT, SoundCategory.HOSTILE, 1, 0.6f);
                    Blows.lump(this, at, 1.5f, 2, e -> {
                        if (hurts(e, 0.6f, 0.3)) e.setOnFireFor(3);
                    });
                    return t / 6 + 1 < n;
                });
            }
            default -> {
                blown = 28;
                yaw0 = bodyYaw;
                w.playSound(null, getX(), getY(), getZ(), SoundEvents.ENTITY_BREEZE_INHALE, SoundCategory.HOSTILE, 1.6f, 0.5f);
            }
        }
        if (trick <= MAUL && ++used >= 4) { // розбилася об бійку: треба нову
            arm(NONE);
            forged = 50;
            w.playSound(null, getX(), getY(), getZ(), SoundEvents.ENTITY_ITEM_BREAK, SoundCategory.HOSTILE, 1.4f, 0.6f);
        }
    }

    /** Міхи: вогонь віялом, повільно веде вбік. */
    private void blows(ServerWorld w) {
        getNavigation().stop();
        blown--;
        if (prey != null) yaw0 = MathHelper.stepUnwrappedAngleTowards(yaw0, Fauna.bearing(prey.getX() - getX(), prey.getZ() - getZ()), 1.7f + Wits.level(this) * 0.5f);
        setYaw(yaw0);
        bodyYaw = headYaw = yaw0;
        Vec3d dir = ahead(), from = getPos().add(0, 1.5, 0).add(dir.multiply(1.1));
        for (int i = 0; i < 7; i++) {
            Vec3d v = Vec3d.fromPolar((random.nextFloat() - 0.35f) * 16, yaw0 + (random.nextFloat() - 0.5f) * 36);
            w.spawnParticles(i == 0 ? ParticleTypes.LARGE_SMOKE : ParticleTypes.FLAME, from.x, from.y, from.z, 0, v.x, v.y, v.z, 0.42 + random.nextDouble() * 0.14);
        }
        if (blown % 4 == 0) {
            w.playSound(null, getX(), getY(), getZ(), SoundEvents.ITEM_FIRECHARGE_USE, SoundCategory.HOSTILE, 0.8f, 0.6f);
            for (ServerPlayerEntity p : Blows.prey(w, getPos(), 7.6)) {
                Vec3d t = p.getPos().subtract(getPos());
                if (t.horizontalLength() > 7 || Math.abs(t.y) > 2.6 || t.horizontalLength() > 1 && t.multiply(1, 0, 1).normalize().dotProduct(dir) < 0.9) continue;
                if (hurts(p, 0.35f, 0.15)) p.setOnFireFor(2);
            }
        }
        if (blown == 0) rest = Wits.rest(this, 44);
    }

    @Override
    protected float took(DamageSource source, float amount) {
        if (source.isIn(net.minecraft.registry.tag.DamageTypeTags.IS_FIRE)) return 0;
        if (state() == FORGES) hurt += amount;
        return state() == DOUSED ? amount * 1.5f : amount;
    }

    @Override
    public boolean isFireImmune() {
        return true;
    }

    // ---- Хто що дістане ----

    @Override
    protected void meets(ServerPlayerEntity p) {
        ShadowLogic.say(p, "smithy_near");
        Lore.open(p, Lore.Page.SMITHY);
        Lore.say(p, Lore.Line.SMITHY);
    }

    @Override
    protected void falls(ServerPlayerEntity p) {
        Path.done(p, Path.SMITHY);
        ShadowLogic.task(p, "smithy", 0.26f);
        ShadowLogic.say(p, "smithy_dead");
    }

    @Override
    protected void gives() {
        super.gives();
        spits((ServerWorld) getWorld());
        dropStack(new ItemStack(MALLET));
        dropStack(new ItemStack(Items.IRON_INGOT, 4 + random.nextInt(5)));
        dropStack(new ItemStack(Items.COAL, 3 + random.nextInt(6)));
        if (random.nextInt(3) == 0) dropStack(new ItemStack(Items.NETHERITE_SCRAP));
    }

    @Override
    public void remove(RemovalReason reason) {
        if (!getWorld().isClient && !gear.isEmpty() && reason == RemovalReason.DISCARDED) spits((ServerWorld) getWorld()); // пішла, але чужого не забрала
        super.remove(reason);
    }

    @Override
    protected String leaves() {
        return "smithy_gone";
    }

    @Override
    protected void playStepSound(BlockPos pos, net.minecraft.block.BlockState state) {
        playSound(SoundEvents.BLOCK_ANVIL_STEP, 0.8f, 0.5f);
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return SoundEvents.BLOCK_FURNACE_FIRE_CRACKLE;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return SoundEvents.ENTITY_IRON_GOLEM_HURT;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SoundEvents.ENTITY_IRON_GOLEM_DEATH;
    }

    /** Кує; залита; має чуже залізо. */
    @Override
    protected float goal(int i) {
        return i == 0 ? state() == FORGES ? 1 : 0 : i == 1 ? state() == DOUSED ? 1 : 0 : fed().isEmpty() ? 0 : 1;
    }

    @Override
    protected int hold(int trick) {
        return trick == BELLOWS ? 28 : trick == SPIN ? 26 : 9;
    }

    // ---- Мандрівний молот ----

    private static boolean mends(ServerPlayerEntity p, ItemStack hammer) {
        ServerWorld w = p.getServerWorld();
        List<ItemStack> all = new ArrayList<>();
        if (p.isSneaking()) { // присів: лагодить вбране на друзях, а як нема нікого, то на собі
            List<ServerPlayerEntity> near = new ArrayList<>(w.getEntitiesByClass(ServerPlayerEntity.class, p.getBoundingBox().expand(3.5), q -> q != p && q.isAlive() && !q.isSpectator()));
            if (near.isEmpty()) near.add(p);
            for (ServerPlayerEntity q : near) for (ItemStack s : q.getArmorItems()) if (s.isDamaged()) all.add(s);
            if (!all.isEmpty() && near.get(0) != p) Path.done(p, Path.MALLET_FRIEND);
        } else {
            ItemStack other = p.getOffHandStack() == hammer ? p.getMainHandStack() : p.getOffHandStack();
            if (other.isDamaged() && other != hammer) all.add(other);
        }
        if (all.isEmpty()) {
            ShadowLogic.say(p, "mallet_nothing");
            return false;
        }
        int slot = p.getInventory().getSlotWithStack(new ItemStack(Items.IRON_INGOT));
        if (!p.isCreative()) {
            if (slot < 0) {
                ShadowLogic.say(p, "mallet_iron");
                return false;
            }
            p.getInventory().getStack(slot).decrement(1);
        }
        for (ItemStack s : all) s.setDamage(Math.max(0, s.getDamage() - Math.max(40, Math.round(s.getMaxDamage() * (all.size() > 1 ? 0.12f : 0.3f)))));
        ShadowTasks.run(t -> {
            if (!p.isAlive() || p.isDisconnected()) return false;
            if (t % 8 == 0) {
                Vec3d at = p.getEyePos().add(p.getRotationVec(1).multiply(0.8)).add(0, -0.45, 0);
                w.playSound(null, at.x, at.y, at.z, SoundEvents.BLOCK_ANVIL_USE, SoundCategory.PLAYERS, 0.6f, 1.2f + t * 0.02f);
                w.spawnParticles(ParticleTypes.LAVA, at.x, at.y, at.z, 2, 0.1, 0.05, 0.1, 0);
                w.spawnParticles(ParticleTypes.FLAME, at.x, at.y, at.z, 8, 0.05, 0.05, 0.05, 0.05);
                p.swingHand(p.getOffHandStack() == hammer ? Hand.OFF_HAND : Hand.MAIN_HAND, true);
            }
            return t < 16;
        });
        hammer.damage(1, p, p.getOffHandStack() == hammer ? EquipmentSlot.OFFHAND : EquipmentSlot.MAINHAND);
        Path.done(p, Path.MALLET);
        return true;
    }
}
