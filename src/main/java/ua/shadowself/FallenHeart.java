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

/** Серце розлому поза розломом: лежить, б'ється в чиїхось руках, летить від друга до друга або вростає в землю. Веде його {@link Burden}. */
public class FallenHeart extends Entity {
    public static final int LIES = 0, CARRIED = 1, FLIES = 2, BEDDED = 3, DONE = 4, BURST = 5;
    private static final TrackedData<Integer> STATE = DataTracker.registerData(FallenHeart.class, TrackedDataHandlerRegistry.INTEGER), BEARER = DataTracker.registerData(FallenHeart.class, TrackedDataHandlerRegistry.INTEGER);
    private static final TrackedData<Float> HEALTH = DataTracker.registerData(FallenHeart.class, TrackedDataHandlerRegistry.FLOAT), HEAVY = DataTracker.registerData(FallenHeart.class, TrackedDataHandlerRegistry.FLOAT);

    Burden run;
    /** Для екрана: усе плавно; beat - де зараз удар. */
    public float beat, lastBeat, whole = 1, lastWhole = 1, held, lastHeld, hurt, lastHurt, deep, lastDeep;
    private float seen = 1;
    public int since;

    public FallenHeart(EntityType<? extends FallenHeart> type, World world) {
        super(type, world);
        noClip = true;
        setNoGravity(true);
    }

    static FallenHeart fall(ServerWorld w, Vec3d at) {
        FallenHeart h = new FallenHeart(ModEntities.FALLEN_HEART, w);
        h.refreshPositionAndAngles(at.x, at.y, at.z, 0, 0);
        w.spawnEntity(h);
        return h;
    }

    @Override
    protected void initDataTracker(DataTracker.Builder b) {
        b.add(STATE, LIES);
        b.add(BEARER, 0);
        b.add(HEALTH, 1f);
        b.add(HEAVY, 0f);
    }

    public int state() {
        return dataTracker.get(STATE);
    }

    /** Хто несе: номер сутності або 0. */
    public int bearer() {
        return dataTracker.get(BEARER);
    }

    public float health() {
        return dataTracker.get(HEALTH);
    }

    public float heavy() {
        return dataTracker.get(HEAVY);
    }

    void state(int s, Entity by) {
        dataTracker.set(STATE, s);
        dataTracker.set(BEARER, by == null ? 0 : by.getId());
    }

    void health(float v) {
        v = MathHelper.clamp(v, 0, 1);
        if (Math.abs(v - health()) > 0.004f || v == 0 || v == 1) dataTracker.set(HEALTH, v);
    }

    void heavy(float v) {
        if (Math.abs(v - heavy()) > 0.02f || v == 0) dataTracker.set(HEAVY, v);
    }

    @Override
    public void onTrackedDataSet(TrackedData<?> data) {
        super.onTrackedDataSet(data);
        if (STATE.equals(data)) since = 0;
    }

    @Override
    public void tick() {
        super.tick();
        since++;
        if (!getWorld().isClient) {
            if (run == null && age > 2) discard(); // без того, хто веде, воно ніщо
            return;
        }
        lastBeat = beat;
        lastWhole = whole;
        lastHeld = held;
        lastHurt = hurt;
        lastDeep = deep;
        beat += 0.085f + 0.11f * (1 - health()) + (state() == CARRIED ? 0.03f : 0);
        whole += (health() - whole) * 0.2f;
        held += ((state() == CARRIED ? 1 : 0) - held) * 0.35f;
        deep += ((state() >= BEDDED ? 1 : 0) - deep) * 0.08f;
        if (health() < seen - 0.008f) hurt = 1;
        seen = health();
        hurt *= 0.84f;
    }

    /** Стук: 0 - спокій, 1 - саме вдарило. Двічі поспіль, як і має бути. */
    public static float thump(float beat) {
        float t = beat - MathHelper.floor(beat);
        return bump(t, 0.1f) + 0.55f * bump(t, 0.34f);
    }

    private static float bump(float t, float at) {
        float d = (t - at) / 0.085f;
        return (float) Math.exp(-d * d);
    }

    @Override
    public boolean shouldSave() {
        return false;
    }

    @Override
    protected void readCustomDataFromNbt(NbtCompound nbt) {
    }

    @Override
    protected void writeCustomDataToNbt(NbtCompound nbt) {
    }
}
