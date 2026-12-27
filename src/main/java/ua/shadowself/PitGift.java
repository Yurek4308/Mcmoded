package ua.shadowself;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.data.DataTracker;
import net.minecraft.entity.data.TrackedData;
import net.minecraft.entity.data.TrackedDataHandlerRegistry;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.world.World;

/** Крапля-дарунок між поверхами щоденної глибини: торкнувся - обрав. Остання з них веде додому. */
public class PitGift extends Entity implements Calm {
    private static final TrackedData<Integer> KIND = DataTracker.registerData(PitGift.class, TrackedDataHandlerRegistry.INTEGER);

    public PitGift(EntityType<? extends PitGift> type, World world) {
        super(type, world);
        noClip = true;
        setNoGravity(true);
    }

    PitGift of(int kind) {
        dataTracker.set(KIND, kind);
        return this;
    }

    @Override
    protected void initDataTracker(DataTracker.Builder b) {
        b.add(KIND, 0);
    }

    public Pit.Gift kind() {
        return Pit.Gift.values()[Math.floorMod(dataTracker.get(KIND), Pit.Gift.values().length)];
    }

    @Override
    public void tick() {
        super.tick();
        if (getWorld().isClient && random.nextInt(3) == 0) getWorld().addParticle(ModParticles.RISE, getX() + (random.nextDouble() - 0.5) * 0.8, getY() + 0.3, getZ() + (random.nextDouble() - 0.5) * 0.8, 0, 0.02, 0);
        if (!getWorld().isClient && age > 20 * 600) discard();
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
