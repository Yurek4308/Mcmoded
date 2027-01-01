package ua.shadowself;

import com.mojang.serialization.Codec;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.LightningRodBlock;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.LightningEntity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.attribute.DefaultAttributeContainer;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.boss.BossBar;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.data.DataTracker;
import net.minecraft.entity.data.TrackedData;
import net.minecraft.entity.data.TrackedDataHandlerRegistry;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.mob.HostileEntity;
import net.minecraft.entity.mob.Monster;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ArmorItem;
import net.minecraft.item.ArmorMaterials;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.registry.tag.DamageTypeTags;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvent;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.Rarity;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.Difficulty;
import net.minecraft.world.Heightmap;
import net.minecraft.world.World;

import java.util.ArrayList;
import java.util.List;

/**
 * Грозова медуза. Живе в хмарі, щупальця волочить по землі, і блискавки збігають ними вниз. Здолати її мечем годі, але можна вистояти:
 * хто стерпить під нею хвилину, на тому вона спустить щупальця вже лагідно, і її можна осідлати.
 */
public class Squall extends Brute {
    /** Блискавки туди, де ти будеш; волочить щупальця навпростець; клітка; хвиля по мокрій землі. */
    public static final int BOLTS = 0, DRAG = 1, CAGE = 2, PULSE = 3;
    /** Гримить; сумирна й чекає; несе; відпливає. */
    public static final int STORMS = 0, MEEK = 1, CARRIES = 2, LEAVES = 3;
    private static final int[] WARN = {22, 26, 24, 22};
    /** Скільки тіків терпіти; на якій висоті пливе. */
    public static final int NEED = 1100;
    public static final double HIGH = 11;
    private static final int HUE = 0x9FD8FF;
    private static final TrackedData<Integer> CHARGE = DataTracker.registerData(Squall.class, TrackedDataHandlerRegistry.INTEGER);
    private static final TrackedData<Float> ROOM = DataTracker.registerData(Squall.class, TrackedDataHandlerRegistry.FLOAT);
    private static AttachmentType<Long> last;

    /** Громовиця: скручене щупальце, у якому ще тріщить. */
    public static final Item WHIP = Curios.item("thunder_lash", new Item.Settings().maxDamage(60).rarity(Rarity.EPIC), 20 * 9, (p, s) -> {
        ServerWorld w = p.getServerWorld();
        Vec3d at = aimed(p, 28);
        bolt(w, at, p, 9, 2.4, false);
        s.damage(1, p, EquipmentSlot.MAINHAND);
        Path.done(p, Path.LASH);
        return true;
    });

    private int calm, gone, carried, drags, struck;
    private Vec3d course = Vec3d.ZERO;

    public Squall(EntityType<? extends Squall> type, World world) {
        super(type, world, "squall", BossBar.Color.BLUE, 3);
        setNoGravity(true);
        noClip = true;
        ignoreCameraFrustum = true;
        experiencePoints = 60;
    }

    public static DefaultAttributeContainer.Builder createAttributes() {
        return HostileEntity.createHostileAttributes().add(EntityAttributes.GENERIC_MAX_HEALTH, 220).add(EntityAttributes.GENERIC_ATTACK_DAMAGE, 7).add(EntityAttributes.GENERIC_MOVEMENT_SPEED, 0.25).add(EntityAttributes.GENERIC_FOLLOW_RANGE, 64).add(EntityAttributes.GENERIC_KNOCKBACK_RESISTANCE, 1);
    }

    static void init() {
        last = AttachmentRegistry.create(ShadowSelf.id("squall_day"), a -> a.persistent(Codec.LONG).copyOnDeath());
    }

    static void tick(ServerPlayerEntity p, ShadowData d) {
        if (p.age % 100 != 11 || !p.getServerWorld().isThundering() || !time(p, d, 9, 0, 24000, 5, last, 9)) return;
        p.setAttached(last, p.getServerWorld().getServer().getOverworld().getTimeOfDay() / 24000);
        double a = p.getRandom().nextDouble() * MathHelper.TAU;
        create(p.getServerWorld(), p.getPos().add(Math.cos(a) * 24, 0, Math.sin(a) * 24), d.level);
    }

    /** at - точка на землі, над якою вона висітиме. */
    public static Squall create(ServerWorld w, Vec3d at, int level) {
        Squall s = new Squall(ModEntities.SQUALL, w);
        return place(s, w, new Vec3d(at.x, ground(w, at.x, at.z) + HIGH + 14, at.z), 140 + level * 5, 5 + level * 0.13, w.random.nextInt(360));
    }

    private static double ground(World w, double x, double z) {
        return w.getTopY(Heightmap.Type.MOTION_BLOCKING, MathHelper.floor(x), MathHelper.floor(z));
    }

    @Override
    protected void initDataTracker(DataTracker.Builder b) {
        super.initDataTracker(b);
        b.add(CHARGE, 0);
        b.add(ROOM, (float) HIGH);
    }

    /** Котрий уже розряд: за ним екран пускає блискавку щупальцями. */
    public int charge() {
        return dataTracker.get(CHARGE);
    }

    /** Скільки блоків від дзвона до землі: така й довжина щупалець. */
    public float room() {
        return dataTracker.get(ROOM);
    }

    public int calm() {
        return calm;
    }

    @Override
    public String plot() {
        return super.plot() + " calm " + calm + " room " + Math.round(room() * 10) / 10f;
    }

    public void endured(int ticks) {
        calm = Math.max(calm, ticks);
    }

    // ---- Пливе ----

    @Override
    protected boolean level(ServerPlayerEntity p) {
        return p.getY() < getY() + 4;
    }

    @Override
    protected boolean nocturnal() {
        return false;
    }

    @Override
    protected float shown() {
        return state() == STORMS ? 1 - calm / (float) NEED : 1;
    }

    private void drifts(Vec3d to, double high, double speed) {
        double low = ground(getWorld(), getX(), getZ()), y = low + high;
        Vec3d v = new Vec3d(to.x - getX(), 0, to.z - getZ());
        double far = v.length();
        v = far < 0.4 ? Vec3d.ZERO : v.multiply(Math.min(speed, far * 0.06) / far);
        setVelocity(getVelocity().multiply(0.86).add(v.multiply(0.14)).multiply(1, 0, 1).add(0, MathHelper.clamp((y - getY()) * 0.06, -0.3, 0.3), 0));
        setPosition(getPos().add(getVelocity()));
        dataTracker.set(ROOM, (float) Math.min(26, Math.max(1, getY() - low)));
        setYaw(getYaw() + 0.3f);
        bodyYaw = headYaw = getYaw();
    }

    @Override
    protected boolean busy(ServerWorld w, List<ServerPlayerEntity> all) {
        switch (state()) {
            case MEEK -> {
                ServerPlayerEntity p = prey;
                drifts(p == null ? getPos() : p.getPos().add(new Vec3d(getX() - p.getX(), 0, getZ() - p.getZ()).normalize().multiply(2.6)), 2.6, 0.2);
                if (inState > 20 * 60) leaves(w, all);
                return true;
            }
            case CARRIES -> {
                flies(w);
                return true;
            }
            case LEAVES -> {
                setPosition(getX(), getY() + 0.35 + inState * 0.01, getZ());
                dataTracker.set(ROOM, 12f);
                if (inState > 120) discard();
                return true;
            }
            default -> {
            }
        }
        boolean under = false;
        for (ServerPlayerEntity p : all) if (fought.contains(p.getUuid()) && p.getPos().subtract(getPos()).horizontalLength() < 15) under = true;
        if (under && ++calm >= NEED) {
            tames(w, all);
            return true;
        }
        if (calm == NEED / 2 && under) for (ServerPlayerEntity p : all) ShadowLogic.say(p, "squall_half");
        if (!w.isThundering() && !Wonder.off && age % 20 == 0 && ++gone > 20) {
            leaves(w, all);
            return true;
        }
        if (drags > 0) { // щупальця орють землю
            drags--;
            setVelocity(course.multiply(0.5));
            setPosition(getPos().add(getVelocity()));
            double low = ground(w, getX(), getZ());
            setPosition(getX(), MathHelper.lerp(0.1, getY(), low + HIGH - 3), getZ());
            dataTracker.set(ROOM, (float) (getY() - low));
            if (drags % 3 == 0) {
                Vec3d at = new Vec3d(getX(), low, getZ());
                ShadowLogic.fx(this, Net.Fx.at(Net.FX_PUDDLE, at, 2.4f, 5, 12));
                Hush.send(w, new Net.Ripple(at.x, at.y + 0.05, at.z, 0.6f, 3, 0, 180, 9, HUE));
                w.playSound(null, at.x, at.y, at.z, SoundEvents.ENTITY_BEE_LOOP_AGGRESSIVE, SoundCategory.HOSTILE, 1, 0.5f);
                for (ServerPlayerEntity p : Blows.prey(w, at, 5)) if (p.getPos().subtract(at).horizontalLength() < 2.8 && p.getY() - at.y < 4) shocks(p, 0.8f);
            }
            return true;
        }
        return false;
    }

    @Override
    protected void winds(ServerWorld w, int left) {
        drifts(getPos(), HIGH, 0);
    }

    @Override
    protected void walks(ServerWorld w, double far) {
        Vec3d off = Vec3d.fromPolar(0, age * 1.1f).multiply(3.4);
        drifts(prey.getPos().add(off), HIGH, far > 20 ? 0.55 : 0.3);
    }

    // ---- Гримить ----

    @Override
    protected int[] warn() {
        return WARN;
    }

    @Override
    protected double reach() {
        return 13;
    }

    @Override
    protected void can(ServerWorld w, List<Integer> can, double far) {
        can.add(BOLTS);
        can.add(PULSE);
        if (far < 10) can.add(DRAG);
        if (Wits.level(this) > 0 || calm > NEED / 2) can.add(CAGE);
    }

    @Override
    protected void start(int t) {
        super.start(t);
        dataTracker.set(CHARGE, charge() + 1);
        getWorld().playSound(null, getX(), getY(), getZ(), SoundEvents.ENTITY_LIGHTNING_BOLT_THUNDER, SoundCategory.HOSTILE, 1.4f, 1.6f);
        if (t == DRAG && prey != null) { // по цій смузі й пройде
            course = prey.getPos().subtract(getPos()).multiply(1, 0, 1);
            course = course.length() < 0.5 ? Vec3d.fromPolar(0, random.nextInt(360)) : course.normalize();
            ServerWorld w = (ServerWorld) getWorld();
            for (int i = 1; i <= 7; i++) {
                Vec3d at = getPos().add(course.multiply(i * 2.4));
                ShadowLogic.fx(this, Net.Fx.at(Net.FX_PUDDLE, new Vec3d(at.x, ground(w, at.x, at.z), at.z), 1.7f, 5, WARN[DRAG] + i * 3));
            }
        }
    }

    @Override
    protected void strike(ServerWorld w, int trick, double far) {
        Vec3d low = new Vec3d(getX(), ground(w, getX(), getZ()), getZ());
        switch (trick) {
            case BOLTS -> {
                int n = 3 + Wits.level(this) + (calm > NEED / 2 ? 1 : 0);
                ShadowTasks.run(t -> {
                    if (isRemoved() || !isAlive() || prey == null || state() != STORMS) return false;
                    if (t % 9 != 0) return true;
                    Vec3d at = Skills.ground(w, (t % 18 == 0 ? mind.aim(prey, 16) : prey.getPos().add((random.nextDouble() - 0.5) * 7, 0, (random.nextDouble() - 0.5) * 7)).add(0, 0.6, 0));
                    BlockPos rod = rod(w, at);
                    Vec3d to = rod == null ? at : Vec3d.ofBottomCenter(rod.up());
                    ShadowLogic.fx(this, Net.Fx.at(Net.FX_PUDDLE, rod == null ? at : Vec3d.ofBottomCenter(rod), 1.9f, 5, 18));
                    ShadowTasks.run(k -> {
                        if (k < 16) return true;
                        if (isRemoved()) return false;
                        dataTracker.set(CHARGE, charge() + 1);
                        bolt(w, to, this, 0, 0, true);
                        if (rod == null) for (ServerPlayerEntity p : Blows.prey(w, at, 4)) if (p.getPos().subtract(at).horizontalLength() < 2.1 && Math.abs(p.getY() - at.y) < 3) shocks(p, 1.1f);
                        if (rod != null) for (ServerPlayerEntity p : Wits.party(this, 30)) Path.done(p, Path.SQUALL_ROD);
                        return false;
                    });
                    return t / 9 + 1 < n;
                });
            }
            case DRAG -> drags = 34;
            case CAGE -> Blows.noose(this, prey.getPos(), 6.5f, random.nextInt(360), Wits.level(this) > 1 ? 165 : 150, 20, 24, HUE, e -> shocks((ServerPlayerEntity) e, 1));
            default -> {
                int n = calm > NEED / 2 ? 3 : 2;
                ShadowTasks.run(t -> {
                    if (isRemoved() || !isAlive() || state() != STORMS) return false;
                    if (t % 16 != 0) return true;
                    dataTracker.set(CHARGE, charge() + 1);
                    Hush.send(w, new Net.Ripple(low.x, low.y + 0.06, low.z, 0.4f, 13, 0, 180, 22, HUE));
                    Blows.quake(this, low, 13, 22, 5, e -> shocks((ServerPlayerEntity) e, 0.8f));
                    return t / 16 + 1 < n;
                });
            }
        }
    }

    /** Метал на тобі притягує: кожна залізна, золота чи кольчужна річ додає болю. */
    private void shocks(ServerPlayerEntity p, float part) {
        int metal = 0;
        for (ItemStack s : p.getArmorItems()) if (s.getItem() instanceof ArmorItem a && (a.getMaterial() == ArmorMaterials.IRON || a.getMaterial() == ArmorMaterials.GOLD || a.getMaterial() == ArmorMaterials.CHAIN || a.getMaterial() == ArmorMaterials.NETHERITE)) metal++;
        if (!p.damage(getDamageSources().create(net.minecraft.entity.damage.DamageTypes.LIGHTNING_BOLT, this), power() * part * (1 + 0.1f * metal))) return;
        p.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOWNESS, 16, 2, false, false));
        p.getWorld().playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.ENTITY_LIGHTNING_BOLT_IMPACT, SoundCategory.HOSTILE, 0.7f, 1.7f);
        if (metal > 1 && ++struck % 4 == 1) ShadowLogic.say(p, "squall_metal");
    }

    /** Громовідвід поруч забирає удар на себе. */
    static BlockPos rod(ServerWorld w, Vec3d at) {
        BlockPos c = BlockPos.ofFloored(at), best = null;
        for (BlockPos b : BlockPos.iterate(c.add(-8, -4, -8), c.add(8, 7, 8))) if (w.getBlockState(b).isOf(Blocks.LIGHTNING_ROD) && (best == null || b.getSquaredDistance(c) < best.getSquaredDistance(c))) best = b.toImmutable();
        return best;
    }

    /** Блискавка без пожежі. by - хто її пустив: своїх не зачепить. */
    static void bolt(ServerWorld w, Vec3d at, LivingEntity by, float damage, double r, boolean show) {
        LightningEntity l = EntityType.LIGHTNING_BOLT.create(w);
        if (l != null) {
            l.refreshPositionAfterTeleport(at);
            l.setCosmetic(true);
            w.spawnEntity(l);
        }
        BlockPos b = BlockPos.ofFloored(at.x, at.y - 0.5, at.z);
        BlockState s = w.getBlockState(b);
        if (s.getBlock() instanceof LightningRodBlock rod) rod.setPowered(s, w, b);
        ShadowLogic.fx(by, Net.Fx.at(Net.FX_RING, at, 2.6f, 5, 9));
        if (show) return;
        for (LivingEntity e : w.getEntitiesByClass(LivingEntity.class, new net.minecraft.util.math.Box(at, at).expand(r, 2.5, r), e -> e != by && e.isAlive() && !(e instanceof PlayerEntity) && !Pals.ours(e) && !e.isTeammate(by))) {
            e.timeUntilRegen = 0;
            e.damage(w.getDamageSources().create(net.minecraft.entity.damage.DamageTypes.LIGHTNING_BOLT, by), damage + (by instanceof ServerPlayerEntity p ? ShadowData.get(p).level * 0.25f : 0));
        }
    }

    /** Куди дивиться: земля, стіна чи той, хто на шляху. */
    private static Vec3d aimed(ServerPlayerEntity p, double far) {
        HitResult hit = p.raycast(far, 1, false);
        Vec3d end = hit.getPos(), eye = p.getEyePos(), look = p.getRotationVec(1);
        double best = eye.distanceTo(end);
        Vec3d at = null;
        for (LivingEntity m : p.getServerWorld().getEntitiesByClass(LivingEntity.class, p.getBoundingBox().expand(far), m -> m != p && m.isAlive() && m != p.getVehicle() && !(m instanceof PlayerEntity))) {
            Vec3d t = m.getBoundingBox().getCenter().subtract(eye);
            double along = t.dotProduct(look);
            if (along < 1 || along > best || t.subtract(look.multiply(along)).length() > 1 + m.getWidth() * 0.5) continue;
            best = along;
            at = m.getPos();
        }
        return at != null ? at : Skills.ground(p.getServerWorld(), end.add(0, 0.6, 0));
    }

    // ---- Сумирна ----

    private void tames(ServerWorld w, List<ServerPlayerEntity> all) {
        breaks();
        drags = 0;
        state(MEEK);
        bars(BossBar.Color.WHITE);
        w.playSound(null, getX(), getY(), getZ(), SoundEvents.BLOCK_BEACON_ACTIVATE, SoundCategory.NEUTRAL, 3, 0.7f);
        for (ServerPlayerEntity p : all) {
            if (!fought.contains(p.getUuid())) continue;
            Path.done(p, Path.SQUALL);
            ShadowLogic.task(p, "squall", 0.3f);
            ShadowLogic.say(p, "squall_meek");
        }
    }

    private void leaves(ServerWorld w, List<ServerPlayerEntity> all) {
        boolean friend = state() != STORMS;
        removeAllPassengers();
        state(LEAVES);
        for (ServerPlayerEntity p : all) ShadowLogic.say(p, friend ? "squall_bye" : "squall_gone");
        if (!friend) return;
        ServerPlayerEntity p = prey != null ? prey : all.isEmpty() ? null : all.get(0);
        if (p == null) return;
        ItemStack s = new ItemStack(WHIP);
        if (!p.getInventory().insertStack(s)) p.dropItem(s, false);
        w.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.ITEM_TRIDENT_THUNDER.value(), SoundCategory.PLAYERS, 0.5f, 1.8f);
    }

    @Override
    public ActionResult interactMob(PlayerEntity player, Hand hand) {
        if (state() != MEEK && state() != CARRIES || getPassengerList().size() >= 2) return ActionResult.PASS;
        if (player instanceof ServerPlayerEntity p && p.startRiding(this, true)) {
            if (state() == MEEK) {
                state(CARRIES);
                carried = 0;
            }
            Path.done(p, Path.SQUALL_RIDE);
            ShadowLogic.say(p, "squall_ride");
        }
        return ActionResult.success(getWorld().isClient);
    }

    /** Летить туди, куди дивиться верхи перший; махнеш рукою, і вдарить блискавкою. */
    private void flies(ServerWorld w) {
        if (!(getFirstPassenger() instanceof ServerPlayerEntity p)) {
            setVelocity(getVelocity().multiply(0.9));
            drifts(getPos(), 2.6, 0);
            if (++gone > 200) leaves(w, Wits.party(this, 44));
            return;
        }
        gone = 0;
        prey = p;
        Vec3d look = p.getRotationVec(1), side = Vec3d.fromPolar(0, p.getYaw() - 90), v = look.multiply(p.forwardSpeed > 0 ? 0.62 : p.forwardSpeed < 0 ? -0.25 : 0).add(side.multiply(Math.signum(p.sidewaysSpeed) * 0.3)).add(0, 0.03 * MathHelper.sin(age * 0.1f), 0);
        setVelocity(getVelocity().multiply(0.9).add(v.multiply(0.1)));
        double low = ground(w, getX(), getZ()), y = MathHelper.clamp(getY() + getVelocity().y, low + 2, Math.min(low + 70, w.getTopY() - 8));
        setPosition(getX() + getVelocity().x, y, getZ() + getVelocity().z);
        dataTracker.set(ROOM, (float) Math.min(9, Math.max(1.6, getY() - low)));
        setYaw(MathHelper.lerpAngleDegrees(0.12f, getYaw(), p.getYaw()));
        bodyYaw = headYaw = getYaw();
        for (Entity e : getPassengerList()) e.fallDistance = 0;
        if (struck > 0) struck--;
        if (p.handSwinging && p.handSwingTicks <= 1 && struck == 0) {
            struck = 16;
            dataTracker.set(CHARGE, charge() + 1);
            bolt(w, aimed(p, 48), p, 10, 3, false);
            Path.done(p, Path.SQUALL_BOLT);
        }
        if (++carried == 20 * 150) ShadowLogic.say(p, "squall_tired");
        if (carried > 20 * 180) leaves(w, Wits.party(this, 44));
    }

    @Override
    protected void updatePassengerPosition(Entity passenger, PositionUpdater updater) {
        int i = getPassengerList().indexOf(passenger);
        Vec3d back = Vec3d.fromPolar(0, getYaw()).multiply(i == 0 ? 0.5 : -0.8);
        updater.accept(passenger, getX() + back.x, getY() + 2.85, getZ() + back.z);
    }

    @Override
    protected void removePassenger(Entity passenger) {
        super.removePassenger(passenger);
        if (!getWorld().isClient && passenger instanceof LivingEntity e) e.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOW_FALLING, 20 * 14, 0, false, false));
    }

    @Override
    protected boolean canAddPassenger(Entity passenger) {
        return getPassengerList().size() < 2;
    }

    @Override
    public LivingEntity getControllingPassenger() {
        return null; // кермує сервер
    }

    @Override
    public boolean shouldDismountUnderwater() {
        return false;
    }

    // ---- Дрібниці ----

    @Override
    protected float took(DamageSource source, float amount) {
        if (source.isIn(DamageTypeTags.IS_LIGHTNING) || state() != STORMS) return 0;
        return source.isIn(DamageTypeTags.IS_PROJECTILE) ? amount * 0.8f : amount * 0.5f;
    }

    @Override
    protected void meets(ServerPlayerEntity p) {
        ShadowLogic.say(p, "squall_near");
        Lore.open(p, Lore.Page.SQUALL);
        Lore.say(p, Lore.Line.SQUALL);
    }

    @Override
    protected void falls(ServerPlayerEntity p) {
        ShadowLogic.say(p, "squall_dead");
    }

    @Override
    protected void gives() {
        super.gives();
        dropStack(new ItemStack(Items.SLIME_BALL, 3 + random.nextInt(4)));
        dropStack(new ItemStack(Items.LIGHTNING_ROD));
    }

    @Override
    public boolean handleFallDamage(float fallDistance, float damageMultiplier, DamageSource source) {
        return false;
    }

    @Override
    public void travel(Vec3d input) {
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return SoundEvents.ENTITY_GLOW_SQUID_AMBIENT;
    }

    @Override
    public int getMinAmbientSoundDelay() {
        return 90;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return SoundEvents.ENTITY_SLIME_HURT;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SoundEvents.ENTITY_GHAST_DEATH;
    }

    /** Гнів; сумирна; несе. */
    @Override
    protected float goal(int i) {
        return i == 0 ? state() == STORMS ? 1 : 0 : i == 1 ? state() == MEEK ? 1 : 0 : state() == CARRIES ? 1 : 0;
    }

    /** Для екрана: блискавка біжить щупальцями, від нуля вгорі до одиниці внизу; 9 - не біжить. */
    public float run = 9, lastRun = 9;
    private int seen;

    @Override
    public void tick() {
        super.tick();
        if (!getWorld().isClient) return;
        lastRun = run;
        if (charge() != seen) {
            seen = charge();
            run = lastRun = 0;
        } else if (run < 3) run += 0.09f;
    }
}
