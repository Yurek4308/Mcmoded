package ua.shadowself;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.data.DataTracker;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

/** Шматок довгого тіла мурени чи Підлідника: сам невидимий, але по ньому можна влучити. */
public class EelLink extends Entity {
    private net.minecraft.entity.LivingEntity eel;
    private java.util.function.DoubleFunction<Vec3d> body;
    private double far;

    public EelLink(EntityType<? extends EelLink> type, World world) {
        super(type, world);
        noClip = true;
        setNoGravity(true);
    }

    EelLink of(net.minecraft.entity.LivingEntity eel, java.util.function.DoubleFunction<Vec3d> body, double far) {
        this.body = body;
        this.eel = eel;
        this.far = far;
        return this;
    }

    @Override
    public void tick() {
        super.tick();
        if (getWorld().isClient) return;
        if (eel == null || eel.isRemoved() || !eel.isAlive()) {
            discard();
            return;
        }
        Vec3d at = body.apply(far);
        setPosition(at.x, at.y - 0.45, at.z);
    }

    @Override
    public boolean canHit() {
        return true;
    }

    /** Удар по тілу слабший, ніж по голові. */
    @Override
    public boolean damage(DamageSource source, float amount) {
        return eel != null && eel.damage(source, source.isOf(net.minecraft.entity.damage.DamageTypes.GENERIC_KILL) ? amount : amount * 0.75f);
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
