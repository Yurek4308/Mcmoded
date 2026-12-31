package ua.shadowself;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.data.DataTracker;
import net.minecraft.entity.data.TrackedData;
import net.minecraft.entity.data.TrackedDataHandlerRegistry;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

/** Кінець ланцюга, на якому один гравець розкручує другого. Де він зараз, кожен рахує сам, тож летиться рівно. */
public class Swing extends Entity {
    /** Скільки тіків крутить, скільки це градусів і на якій відстані. */
    public static final int LASTS = 36;
    private static final float TURNS = 790, FAR = 4.6f;
    private static final TrackedData<Integer> HOLDER = DataTracker.registerData(Swing.class, TrackedDataHandlerRegistry.INTEGER);
    private static final TrackedData<Float> FROM = DataTracker.registerData(Swing.class, TrackedDataHandlerRegistry.FLOAT), NEAR = DataTracker.registerData(Swing.class, TrackedDataHandlerRegistry.FLOAT);
    /** Стеля чи стіна не дають розкрутитися на всю довжину. */
    private float tight = 1;

    public Swing(EntityType<? extends Swing> type, World world) {
        super(type, world);
        noClip = true;
        setNoGravity(true);
    }

    static Swing of(ServerWorld w, LivingEntity holder, LivingEntity rider) {
        Swing s = new Swing(ModEntities.SWING, w);
        Vec3d to = rider.getPos().subtract(holder.getPos());
        s.dataTracker.set(HOLDER, holder.getId());
        s.dataTracker.set(FROM, (float) Math.atan2(to.z, to.x));
        s.dataTracker.set(NEAR, (float) MathHelper.clamp(to.horizontalLength(), 1.2, 9));
        s.setPosition(rider.getPos());
        w.spawnEntity(s);
        return s;
    }

    @Override
    protected void initDataTracker(DataTracker.Builder b) {
        b.add(HOLDER, 0);
        b.add(FROM, 0f);
        b.add(NEAR, 2f);
    }

    public Entity holder() {
        return getWorld().getEntityById(dataTracker.get(HOLDER));
    }

    /** Кут довкола того, хто крутить: рушає поволі, а тоді летить. */
    private float angle(float t) {
        float s = MathHelper.clamp(t / LASTS, 0, 1);
        return dataTracker.get(FROM) + (float) Math.toRadians(TURNS) * s * s * (1.6f - 0.6f * s);
    }

    private Vec3d spot(float t) {
        Entity h = holder();
        if (h == null) return getPos();
        float k = MathHelper.clamp(t / 9, 0, 1), far = MathHelper.lerp(k * k * (3 - 2 * k), dataTracker.get(NEAR), FAR) * tight, a = angle(t);
        return new Vec3d(h.getX() + Math.cos(a) * far, h.getY() + 0.85 + 0.9 * k + 0.35 * MathHelper.sin(t * 0.4f), h.getZ() + Math.sin(a) * far);
    }

    @Override
    public void tick() {
        baseTick();
        if (!getWorld().isClient && (age > LASTS || holder() == null)) return; // далі вирішує Duet
        if (!getWorld().isClient) {
            Vec3d to = spot(age);
            boolean free = getWorld().isSpaceEmpty(this, new net.minecraft.util.math.Box(to.x - 0.3, to.y - 0.6, to.z - 0.3, to.x + 0.3, to.y + 1.2, to.z + 0.3));
            tight = MathHelper.clamp(tight + (free ? 0.04f : -0.14f), 0.25f, 1);
        }
        setPosition(spot(age));
    }

    /** Напрям, куди його несе просто зараз. */
    Vec3d along() {
        float a = angle(age);
        return new Vec3d(-Math.sin(a), 0, Math.cos(a));
    }

    @Override
    public void updateTrackedPositionAndAngles(double x, double y, double z, float yaw, float pitch, int steps) {
        if (squaredDistanceTo(x, y, z) > 9) setPosition(x, y, z); // розійшлися надто далеко
    }

    @Override
    public Vec3d updatePassengerForDismount(LivingEntity passenger) {
        return getPos().add(0, -0.4, 0);
    }

    @Override
    public boolean canHit() {
        return false;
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
        return false;
    }

    @Override
    protected void readCustomDataFromNbt(NbtCompound nbt) {
    }

    @Override
    protected void writeCustomDataToNbt(NbtCompound nbt) {
    }
}
