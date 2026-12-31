package ua.shadowself;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.data.DataTracker;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

/** Місце на лаві: є, поки хтось сидить. */
public class Perch extends Entity {
    public Perch(EntityType<? extends Perch> type, World world) {
        super(type, world);
        noClip = true;
        setNoGravity(true);
    }

    @Override
    public void tick() {
        if (getWorld().isClient) return;
        if (!hasPassengers() || getWorld().getBlockState(BlockPos.ofFloored(getX(), getY() + 0.2, getZ())).isAir()) discard();
    }

    @Override
    public Vec3d updatePassengerForDismount(LivingEntity passenger) {
        return getPos().add(0, 0.55, 0);
    }

    @Override
    public boolean canHit() {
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
    protected void initDataTracker(DataTracker.Builder b) {
    }

    @Override
    protected void readCustomDataFromNbt(NbtCompound nbt) {
    }

    @Override
    protected void writeCustomDataToNbt(NbtCompound nbt) {
    }
}
