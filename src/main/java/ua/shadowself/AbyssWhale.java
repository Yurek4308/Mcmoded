package ua.shadowself;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.data.DataTracker;
import net.minecraft.entity.data.TrackedData;
import net.minecraft.entity.data.TrackedDataHandlerRegistry;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

/**
 * Кит-тінь: плаває довкола пристані й возить на спині всіх, хто на нього зійде.
 * Його місце цілком визначає час світу, тому рух плавний у кожного гравця, хоч би який був звʼязок.
 */
public class AbyssWhale extends Entity {
    private static final TrackedData<Integer> WHICH = DataTracker.registerData(AbyssWhale.class, TrackedDataHandlerRegistry.INTEGER);
    /** Верх спини над серединою і місця на ній уздовж хребта. */
    public static final double BACK = 1.62;
    private static final double[] SEATS = {2.6, 0.9, -0.8, -2.5, -4.1};
    private static final AbyssWhale[] POD = new AbyssWhale[WhalePath.WHALES];
    private static final int[] SEEN = new int[WhalePath.WHALES];

    private static long checked = -100;

    private double clock = Double.NaN;
    private float turned;
    private int song;

    public AbyssWhale(EntityType<? extends AbyssWhale> type, World world) {
        super(type, world);
        noClip = true;
        setNoGravity(true);
        song = 200 + random.nextInt(400);
    }

    @Override
    protected void initDataTracker(DataTracker.Builder builder) {
        builder.add(WHICH, 0);
    }

    // ---- Дорога ----

    /** Де кит зараз на своїй дорозі. */
    public double along(float delta) {
        double t = Double.isNaN(clock) ? getWorld().getTime() : clock;
        return WhalePath.along(dataTracker.get(WHICH), t - 1 + delta);
    }

    @Override
    public void tick() {
        double now = getWorld().getTime();
        // Гра раз на секунду звіряє час із сервером: кит не має від того смикатися
        clock = Double.isNaN(clock) || Math.abs(now - clock) > 30 ? now : clock + 1 + (now - clock - 1) * 0.05;
        float before = getYaw();
        baseTick();
        follow();
        turned = MathHelper.wrapDegrees(getYaw() - before);
        if (getWorld() instanceof ServerWorld w) {
            catchRiders(w);
            if (--song < 0) {
                song = 500 + random.nextInt(500);
                w.playSound(null, getX(), getY(), getZ(), ModSounds.WHALE, SoundCategory.NEUTRAL, 5, 0.9f + 0.2f * random.nextFloat());
            }
            if (age % 40 == 0 && !hasPassengers() && w.getClosestPlayer(getX(), getY(), getZ(), 170, false) == null) discard();
        } else if (random.nextInt(3) == 0) {
            Vec3d at = back(random.nextFloat() * 11 - 7).add((random.nextFloat() - 0.5) * 2.4, 0, (random.nextFloat() - 0.5) * 2.4);
            getWorld().addParticle(ModParticles.RISE, at.x, at.y, at.z, 0, 0.02, 0);
        }
    }

    private void follow() {
        double s = WhalePath.along(dataTracker.get(WHICH), clock);
        double[] p = WhalePath.at(s), a = WhalePath.at(s - 1.5), b = WhalePath.at(s + 1.5);
        double dx = b[0] - a[0], dy = b[1] - a[1], dz = b[2] - a[2];
        setYaw((float) Math.toDegrees(Math.atan2(-dx, dz)));
        setPitch((float) -Math.toDegrees(Math.atan2(dy, Math.sqrt(dx * dx + dz * dz))));
        setPosition(p[0], p[1], p[2]);
    }

    /** Точка на хребті, z блоків уперед від середини. */
    public Vec3d back(double z) {
        double s = WhalePath.along(dataTracker.get(WHICH), Double.isNaN(clock) ? getWorld().getTime() : clock) + z;
        double[] p = WhalePath.at(s), a = WhalePath.at(s - 1), b = WhalePath.at(s + 1);
        double flat = Math.hypot(b[0] - a[0], b[2] - a[2]), lean = (b[1] - a[1]) / Math.max(0.01, flat);
        return new Vec3d(p[0], p[1] + (z < -2 ? BACK - 0.37 : BACK) * Math.sqrt(1 + lean * lean) * 0.98, p[2]);
    }

    @Override
    public void updateTrackedPositionAndAngles(double x, double y, double z, float yaw, float pitch, int steps) {
        // Місце рахує кожен сам
    }

    // ---- Їхати ----

    /** Хто опинився на спині, того кит уже везе: чіплятися не треба. */
    private void catchRiders(ServerWorld w) {
        for (ServerPlayerEntity p : w.getPlayers()) {
            if (p.hasVehicle() || p.isSneaking() || p.isSpectator() || p.getAbilities().flying || p.squaredDistanceTo(this) > 170) continue;
            Abyss.Data a = Abyss.get(p);
            if (w.getTime() < a.offWhale || p.isOnGround()) continue;
            Vec3d to = p.getPos().subtract(getPos());
            Vec3d f = Vec3d.fromPolar(0, getYaw());
            double ahead = to.dotProduct(f), side = Math.abs(to.x * f.z - to.z * f.x);
            if (ahead < -7.5 || ahead > 5.5 || side > 2.2) continue;
            double high = p.getY() - back(ahead).y;
            if (high < 0.45 && high > -1.7) mount(p);
        }
    }

    private boolean mount(ServerPlayerEntity p) {
        if (!p.startRiding(this)) return false;
        p.fallDistance = 0;
        ShadowLogic.sound(p, ModSounds.FLOW_IN, 0.7f);
        Lore.say(p, Lore.Line.WHALE);
        return true;
    }

    @Override
    public ActionResult interact(PlayerEntity player, Hand hand) {
        if (player.hasVehicle() || player.isSneaking() || !canAddPassenger(player)) return ActionResult.PASS;
        if (player instanceof ServerPlayerEntity p) return mount(p) ? ActionResult.CONSUME : ActionResult.PASS;
        return ActionResult.SUCCESS;
    }

    @Override
    protected boolean canAddPassenger(Entity passenger) {
        return passenger instanceof PlayerEntity && getPassengerList().size() < SEATS.length;
    }

    @Override
    protected void updatePassengerPosition(Entity passenger, PositionUpdater updater) {
        int i = Math.max(0, getPassengerList().indexOf(passenger));
        Vec3d at = back(SEATS[Math.min(i, SEATS.length - 1)]);
        updater.accept(passenger, at.x, at.y - 0.55, at.z);
        if (passenger instanceof PlayerEntity p && p.isMainPlayer()) { // погляд повертає разом із китом
            passenger.setYaw(passenger.getYaw() + turned);
            passenger.setHeadYaw(passenger.getHeadYaw() + turned);
        }
        if (passenger instanceof LivingEntity l) l.bodyYaw = MathHelper.lerpAngleDegrees(0.2f, l.bodyYaw, l.getYaw());
    }

    @Override
    public Vec3d updatePassengerForDismount(LivingEntity passenger) {
        return new Vec3d(passenger.getX(), Math.max(passenger.getY(), getY() + BACK) + 0.35, passenger.getZ());
    }

    @Override
    protected void removePassenger(Entity passenger) {
        super.removePassenger(passenger);
        if (!(passenger instanceof ServerPlayerEntity p) || !Abyss.within(p)) return;
        Abyss.get(p).offWhale = p.getWorld().getTime() + 40;
        // Зіскок: у бік погляду, з розгону кита
        Vec3d look = Vec3d.fromPolar(0, p.getYaw()), go = Vec3d.fromPolar(0, getYaw()).multiply(WhalePath.SPEED * 0.7);
        ShadowTasks.run(t -> {
            if (t < 1) return true;
            if (p.hasVehicle() || p.isRemoved()) return false;
            p.setVelocity(look.x * 0.5 + go.x, 0.5, look.z * 0.5 + go.z);
            p.velocityModified = true;
            p.fallDistance = 0;
            return false;
        });
    }

    // ---- Табун ----

    /** Де є гравці, там є й кити. Викликається щосекунди для кожного гравця внизу. */
    static void shepherd(ServerWorld w) {
        if (Math.abs(w.getTime() - checked) < 20) return;
        checked = w.getTime();
        for (int i = 0; i < POD.length; i++) {
            AbyssWhale k = POD[i];
            double[] at = WhalePath.at(WhalePath.along(i, w.getTime()));
            if (!w.shouldTickEntity(BlockPos.ofFloored(at[0], at[1], at[2]))) continue;
            if (k != null && !k.isRemoved() && k.getWorld() == w && k.age != SEEN[i]) {
                SEEN[i] = k.age;
                continue;
            }
            if (k != null && !k.isRemoved()) {
                if (k.getWorld() == w && k.age < 5) continue;
                k.discard();
            }
            k = new AbyssWhale(ModEntities.WHALE, w);
            k.dataTracker.set(WHICH, i);
            k.clock = w.getTime();
            k.follow();
            k.resetPosition();
            w.spawnEntity(k);
            POD[i] = k;
            SEEN[i] = -1;
        }
    }

    static void forget() {
        java.util.Arrays.fill(POD, null);
        checked = -100;
    }

    public static AbyssWhale whale(int i) {
        return POD[i];
    }

    // ---- Дрібниці ----

    @Override
    public boolean canHit() {
        return !isRemoved();
    }

    /** Місце кита - його середина, а не черево. */
    @Override
    protected net.minecraft.util.math.Box calculateBoundingBox() {
        return super.calculateBoundingBox().offset(0, -1.6, 0);
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    public boolean damage(DamageSource source, float amount) {
        return false;
    }

    @Override
    public boolean shouldRender(double distance) {
        return distance < 200 * 200;
    }

    @Override
    public net.minecraft.util.math.Box getVisibilityBoundingBox() {
        return getBoundingBox().expand(11, 4, 11);
    }

    @Override
    protected void readCustomDataFromNbt(NbtCompound nbt) {
    }

    @Override
    protected void writeCustomDataToNbt(NbtCompound nbt) {
    }
}
