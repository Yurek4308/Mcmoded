package ua.shadowself;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.data.DataTracker;
import net.minecraft.entity.data.TrackedData;
import net.minecraft.entity.data.TrackedDataHandlerRegistry;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.world.World;

/**
 * Стара черепаха, на спині якої лежить Лігво. Сама вона нерухома, ворушаться лише голова й ласти.
 * Несе з собою все, що клієнтові треба знати про це Лігво: чиї тіні тут стоять і яка зброя на плінтах.
 */
public class AbyssTurtle extends Entity implements Calm {
    private static final TrackedData<Integer> STAGE = DataTracker.registerData(AbyssTurtle.class, TrackedDataHandlerRegistry.INTEGER);
    private static final TrackedData<Integer> SHADES = DataTracker.registerData(AbyssTurtle.class, TrackedDataHandlerRegistry.INTEGER);
    private static final TrackedData<Integer> LEVEL = DataTracker.registerData(AbyssTurtle.class, TrackedDataHandlerRegistry.INTEGER);
    private static final TrackedData<Integer> AWAKE = DataTracker.registerData(AbyssTurtle.class, TrackedDataHandlerRegistry.INTEGER);
    private static final TrackedData<Integer> FRIENDS = DataTracker.registerData(AbyssTurtle.class, TrackedDataHandlerRegistry.INTEGER);

    /** Лише на екрані: куди дивиться голова, наскільки прокинулась і який край панцира. */
    public float yaw, lastYaw, pitch, lastPitch, wake, lastWake, rim, lastRim;

    public AbyssTurtle(EntityType<? extends AbyssTurtle> type, World world) {
        super(type, world);
        noClip = true;
        setNoGravity(true);
    }

    @Override
    protected void initDataTracker(DataTracker.Builder b) {
        b.add(STAGE, 0);
        b.add(SHADES, 0);
        b.add(LEVEL, 0);
        b.add(AWAKE, 0);
        b.add(FRIENDS, 0);
    }

    void tell(int stage, int shades, int level, int awakened, int friends) {
        dataTracker.set(STAGE, stage);
        dataTracker.set(SHADES, shades);
        dataTracker.set(LEVEL, level);
        dataTracker.set(AWAKE, awakened);
        dataTracker.set(FRIENDS, friends);
    }

    public int stage() {
        return dataTracker.get(STAGE);
    }

    public boolean shade(int i) {
        return (dataTracker.get(SHADES) >> i & 1) != 0;
    }

    public int level() {
        return dataTracker.get(LEVEL);
    }

    public int awakened() {
        return dataTracker.get(AWAKE);
    }

    public boolean friend(Fauna.Species s) {
        return (dataTracker.get(FRIENDS) >> s.ordinal() & 1) != 0;
    }

    @Override
    public void tick() {
        super.tick();
        if (getWorld() instanceof ServerWorld w) {
            if (age % 60 == 0 && w.getPlayers(p -> p.squaredDistanceTo(this) < 180 * 180).isEmpty()) discard();
            return;
        }
        lastYaw = yaw;
        lastPitch = pitch;
        lastWake = wake;
        lastRim = rim;
        float to = LairLand.rim(stage()) + 1.2f;
        rim = rim == 0 ? to : rim + (to - rim) * 0.04f;
        if (rim == to || lastRim == 0) lastRim = rim;
        wake += ((0.35f + 0.65f * Math.min(1, stage() / 3f)) - wake) * 0.02f;
        // Голова на півночі: повертається до найближчого гостя, наскільки дозволяє шия
        PlayerEntity p = getWorld().getClosestPlayer(getX(), getY(), getZ(), 70, false);
        float want = 0, tilt = 0;
        if (p != null) {
            double hz = getZ() - rim - 9;
            // Гість майже завжди за головою, на панцирі: тоді вона повертає до нього бік із оком, а час від часу дивиться вперед
            want = p.getZ() < hz ? MathHelper.clamp((float) Math.atan2(getX() - p.getX(), hz - p.getZ()), -1.4f, 1.4f)
                    : getWorld().getTime() % 900 < 240 ? 0.25f * MathHelper.sin(age * 0.01f) : p.getX() > getX() - (yaw < 0 ? 4 : -4) ? -1.4f : 1.4f;
            tilt = MathHelper.clamp((float) (getY() + 4 - p.getY()) * 0.02f, -0.3f, 0.3f);
        }
        yaw += (want - yaw) * 0.025f;
        pitch += (tilt - pitch) * 0.025f;
        if (random.nextInt(700) == 0) getWorld().playSound(getX(), getY(), getZ() - rim - 6, ModSounds.TURTLE, net.minecraft.sound.SoundCategory.AMBIENT, 1.6f, 0.9f + 0.2f * random.nextFloat(), false);
    }

    @Override
    public boolean damage(DamageSource source, float amount) {
        return false;
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    public boolean shouldRender(double distance) {
        return distance < 220 * 220;
    }

    @Override
    public Box getVisibilityBoundingBox() {
        return new Box(getX() - 60, getY() - 24, getZ() - 60, getX() + 60, getY() + 30, getZ() + 60);
    }

    @Override
    protected void readCustomDataFromNbt(NbtCompound nbt) {
    }

    @Override
    protected void writeCustomDataToNbt(NbtCompound nbt) {
    }
}
