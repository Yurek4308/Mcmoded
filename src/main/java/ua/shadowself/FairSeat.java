package ua.shadowself;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.data.DataTracker;
import net.minecraft.entity.data.TrackedData;
import net.minecraft.entity.data.TrackedDataHandlerRegistry;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

/** Місце на каруселі чи в гойдалці колеса. Де воно зараз, кожен рахує сам із часу світу, тож їдеться рівно. */
public class FairSeat extends Entity {
    /** Скакун каруселі або гойдалка колеса. */
    public static final int MOUNT = 0, CABIN = 1;
    /** Висота сідла над місцем скакуна: сарна, кит, лис, журавель, гонча, сарна, лис, кит. */
    private static final double[] SADDLE = {0.98, 0.62, 0.78, 0.95, 0.86, 0.98, 0.78, 0.62};
    private static final TrackedData<Integer> KIND = DataTracker.registerData(FairSeat.class, TrackedDataHandlerRegistry.INTEGER), NUMBER = DataTracker.registerData(FairSeat.class, TrackedDataHandlerRegistry.INTEGER);
    private double clock = Double.NaN;
    private float turned;
    int ridden;

    public FairSeat(EntityType<? extends FairSeat> type, World world) {
        super(type, world);
        noClip = true;
        setNoGravity(true);
    }

    FairSeat of(int kind, int number) {
        dataTracker.set(KIND, kind);
        dataTracker.set(NUMBER, number);
        return this;
    }

    public int kind() {
        return dataTracker.get(KIND);
    }

    public int number() {
        return dataTracker.get(NUMBER);
    }

    @Override
    protected void initDataTracker(DataTracker.Builder b) {
        b.add(KIND, 0);
        b.add(NUMBER, 0);
    }

    void place() {
        double t = Double.isNaN(clock) ? getWorld().getTime() : clock;
        double[] p = kind() == MOUNT ? FairPlan.mount(number(), t) : FairPlan.cabin(number(), t);
        setPosition(p[0], AbyssLand.DOCK + 1 + p[1] - (kind() == MOUNT ? 0.35 : 0), p[2]);
        setYaw(kind() == MOUNT ? (float) MathHelper.wrapDegrees(p[3]) : FairPlan.inward(FairPlan.WHEEL_ANGLE));
    }

    @Override
    public void tick() {
        double now = getWorld().getTime();
        clock = Double.isNaN(clock) || Math.abs(now - clock) > 30 ? now : clock + 1 + (now - clock - 1) * 0.05;
        float before = getYaw();
        baseTick();
        place();
        turned = MathHelper.wrapDegrees(getYaw() - before);
        if (getWorld().isClient) return;
        if (getFirstPassenger() instanceof ServerPlayerEntity p) {
            FairGames.riding(p, this, ++ridden);
        } else ridden = 0;
    }

    @Override
    public void updateTrackedPositionAndAngles(double x, double y, double z, float yaw, float pitch, int steps) {
        // Місце рахує кожен сам
    }

    @Override
    public boolean canHit() {
        return !(getFirstPassenger() instanceof PlayerEntity);
    }

    @Override
    public ActionResult interact(PlayerEntity player, Hand hand) {
        if (player.hasVehicle() || player.isSneaking() || getFirstPassenger() instanceof PlayerEntity) return ActionResult.PASS;
        if (kind() == CABIN && getY() > AbyssLand.DOCK + 5) return ActionResult.PASS;
        if (player instanceof ServerPlayerEntity p) {
            Entity was = getFirstPassenger();
            if (was != null) { // гість чемно поступиться місцем
                was.stopRiding();
                Fair.off(was);
            }
            if (!p.startRiding(this)) return ActionResult.PASS;
            ridden = 0;
            ShadowLogic.sound(p, ModSounds.COIN, 0.8f);
            return ActionResult.CONSUME;
        }
        return ActionResult.SUCCESS;
    }

    @Override
    protected boolean canAddPassenger(Entity passenger) {
        return getPassengerList().isEmpty();
    }

    @Override
    protected void updatePassengerPosition(Entity passenger, PositionUpdater updater) {
        double high = kind() == MOUNT ? 0.35 + SADDLE[number() % SADDLE.length] : 0.42;
        Vec3d back = Vec3d.fromPolar(0, getYaw()).multiply(kind() == MOUNT ? -0.1 : -0.12);
        // Тінь сидить, опустивши модель, а гравець - ні
        updater.accept(passenger, getX() + back.x, getY() + high - (passenger instanceof AbyssEcho e ? 0.02 : 0.6), getZ() + back.z);
        if (passenger instanceof AbyssEcho e) {
            e.setYaw(getYaw());
            e.bodyYaw = e.headYaw = getYaw();
            return;
        }
        if (passenger instanceof PlayerEntity p && p.isMainPlayer()) { // погляд повертає разом із каруселлю
            passenger.setYaw(passenger.getYaw() + turned);
            passenger.setHeadYaw(passenger.getHeadYaw() + turned);
        }
        if (passenger instanceof LivingEntity l) l.bodyYaw = getYaw();
    }

    @Override
    public Vec3d updatePassengerForDismount(LivingEntity passenger) {
        if (kind() == MOUNT) { // на берег, а не в озеро
            double x = getX() - 0.5, z = getZ() - 0.5, d = Math.hypot(x, z);
            return new Vec3d(0.5 + x / d * 7.1, AbyssLand.DOCK + 1, 0.5 + z / d * 7.1);
        }
        double[] in = FairPlan.polar(FairPlan.WHEEL_ANGLE, FairPlan.WHEEL_FAR - 1.7);
        if (getY() < AbyssLand.DOCK + 4) return new Vec3d(in[0], AbyssLand.DOCK + 1, in[1]);
        return new Vec3d(getX() + (in[0] - getX()) * 0.5, getY(), getZ() + (in[1] - getZ()) * 0.5);
    }

    @Override
    protected void removePassenger(Entity passenger) {
        super.removePassenger(passenger);
        if (kind() == CABIN && passenger instanceof ServerPlayerEntity p && getY() > AbyssLand.DOCK + 4) p.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOW_FALLING, 140, 0, true, false, false));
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
        return false; // карусель і колесо малюють свої місця самі
    }

    @Override
    protected void readCustomDataFromNbt(NbtCompound nbt) {
    }

    @Override
    protected void writeCustomDataToNbt(NbtCompound nbt) {
    }
}
