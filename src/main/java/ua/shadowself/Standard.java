package ua.shadowself;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.data.DataTracker;
import net.minecraft.entity.data.TrackedData;
import net.minecraft.entity.data.TrackedDataHandlerRegistry;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

/** Стяг одного боку облоги. Поки стоїть, чужі до села не пройдуть. */
public class Standard extends Entity {
    private static final TrackedData<Integer> SIDE = DataTracker.registerData(Standard.class, TrackedDataHandlerRegistry.INTEGER);
    private static final TrackedData<Float> HOLD = DataTracker.registerData(Standard.class, TrackedDataHandlerRegistry.FLOAT), RAISED = DataTracker.registerData(Standard.class, TrackedDataHandlerRegistry.FLOAT);
    private static final TrackedData<String> OWNER = DataTracker.registerData(Standard.class, TrackedDataHandlerRegistry.STRING);
    private int fades = -1;
    /** Як високо піднято полотнище й наскільки воно вціліло: на екрані плавно. */
    public float up, lastUp, whole = 1, lastWhole = 1, shake, lastShake;
    private float seen = 1;

    public Standard(EntityType<? extends Standard> type, World world) {
        super(type, world);
        noClip = true;
        setNoGravity(true);
    }

    static Standard plant(ServerWorld w, Vec3d at, int side, float yaw) {
        Standard s = new Standard(ModEntities.STANDARD, w);
        s.dataTracker.set(SIDE, side);
        s.refreshPositionAndAngles(at.x, at.y, at.z, yaw, 0);
        w.spawnEntity(s);
        ShadowLogic.fx(s, Net.Fx.at(Net.FX_PUDDLE, at, 1.5f, 0, 40));
        return s;
    }

    @Override
    protected void initDataTracker(DataTracker.Builder b) {
        b.add(SIDE, 0);
        b.add(HOLD, 1f);
        b.add(RAISED, 0f);
        b.add(OWNER, "");
    }

    public int side() {
        return dataTracker.get(SIDE);
    }

    public float hold() {
        return dataTracker.get(HOLD);
    }

    public String owner() {
        return dataTracker.get(OWNER);
    }

    void hold(float v) {
        dataTracker.set(HOLD, v);
    }

    void raise(float v) {
        if (dataTracker.get(RAISED) != v) dataTracker.set(RAISED, v);
    }

    void owned(String name) {
        dataTracker.set(OWNER, name);
    }

    /** Після перемоги ще трохи майорить. */
    void fade(boolean won) {
        fades = won ? 20 * 40 : 40;
    }

    @Override
    public void tick() {
        super.tick();
        if (!getWorld().isClient) {
            if (fades >= 0 && --fades < 0 || fades < 0 && Siege.now() == null && age > 40) {
                ShadowLogic.puff(this, 10);
                discard();
            }
            return;
        }
        lastUp = up;
        lastWhole = whole;
        lastShake = shake;
        up += ((hold() <= 0 ? 0 : dataTracker.get(RAISED)) - up) * 0.12f;
        whole += (hold() - whole) * 0.2f;
        if (hold() < seen) shake = 1;
        seen = hold();
        shake *= 0.86f;
    }

    public float part(float a, float b, float delta) {
        return MathHelper.lerp(delta, a, b);
    }

    @Override
    protected void readCustomDataFromNbt(NbtCompound nbt) {
    }

    @Override
    protected void writeCustomDataToNbt(NbtCompound nbt) {
    }
}
