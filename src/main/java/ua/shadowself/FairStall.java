package ua.shadowself;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.data.DataTracker;
import net.minecraft.entity.data.TrackedData;
import net.minecraft.entity.data.TrackedDataHandlerRegistry;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.world.World;

/** Ятка на ярмарку: килим, навіс на двох жердинах і ліхтар. Лише видовище. */
public class FairStall extends Entity {
    private static final TrackedData<Integer> WHOSE = DataTracker.registerData(FairStall.class, TrackedDataHandlerRegistry.INTEGER);
    private static final TrackedData<Boolean> GOING = DataTracker.registerData(FairStall.class, TrackedDataHandlerRegistry.BOOLEAN);
    private int left = -1;
    /** Лише на екрані. */
    public int shown, fading;

    public FairStall(EntityType<? extends FairStall> type, World world) {
        super(type, world);
        noClip = true;
        setNoGravity(true);
        ignoreCameraFrustum = true; // гірлянди тягнуться далеко від самої ятки
    }

    FairStall of(int whose) {
        dataTracker.set(WHOSE, whose);
        return this;
    }

    public int whose() {
        return dataTracker.get(WHOSE);
    }

    void fold() {
        if (left >= 0) return;
        dataTracker.set(GOING, true);
        left = 26;
    }

    @Override
    protected void initDataTracker(DataTracker.Builder b) {
        b.add(WHOSE, 0);
        b.add(GOING, false);
    }

    @Override
    public void tick() {
        super.tick();
        if (getWorld().isClient) {
            shown++;
            if (dataTracker.get(GOING)) fading++;
        } else if (left > 0 && --left == 0) discard();
    }

    @Override
    public boolean shouldRender(double distance) {
        return distance < 90 * 90;
    }

    @Override
    public boolean damage(DamageSource source, float amount) {
        return false;
    }

    @Override
    protected void readCustomDataFromNbt(NbtCompound nbt) {
    }

    @Override
    protected void writeCustomDataToNbt(NbtCompound nbt) {
    }
}
