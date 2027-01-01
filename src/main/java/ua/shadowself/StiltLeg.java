package ua.shadowself;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityDimensions;
import net.minecraft.entity.EntityPose;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.data.DataTracker;
import net.minecraft.entity.data.TrackedData;
import net.minecraft.entity.data.TrackedDataHandlerRegistry;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

/** Одна ходуля Ходульника: стоїть, ступає дугою, а коли по ній рубають, тріскає. Низ завжди там, де земля. */
public class StiltLeg extends Entity {
    private static final TrackedData<Integer> OWNER = DataTracker.registerData(StiltLeg.class, TrackedDataHandlerRegistry.INTEGER), SIDE = DataTracker.registerData(StiltLeg.class, TrackedDataHandlerRegistry.INTEGER), SHOOK = DataTracker.registerData(StiltLeg.class, TrackedDataHandlerRegistry.INTEGER);
    private static final TrackedData<Float> PART = DataTracker.registerData(StiltLeg.class, TrackedDataHandlerRegistry.FLOAT);

    private Stilter owner;
    float whole, most;
    private Vec3d from = Vec3d.ZERO, to = Vec3d.ZERO;
    private int going = -1, takes = 1;
    private boolean hard;
    /** Для екрана: як сильно тремтить. */
    public float shake, lastShake;
    private int seen;

    public StiltLeg(EntityType<? extends StiltLeg> type, World world) {
        super(type, world);
        noClip = true;
        setNoGravity(true);
        ignoreCameraFrustum = true;
    }

    static StiltLeg of(Stilter s, int side, Vec3d at, float whole) {
        StiltLeg l = new StiltLeg(ModEntities.STILT_LEG, s.getWorld());
        l.owner = s;
        l.whole = l.most = whole;
        l.dataTracker.set(OWNER, s.getId());
        l.dataTracker.set(SIDE, side);
        l.refreshPositionAndAngles(at.x, at.y, at.z, 0, 0);
        s.getWorld().spawnEntity(l);
        return l;
    }

    public int side() {
        return dataTracker.get(SIDE);
    }

    public Stilter owner() {
        return owner != null ? owner : getWorld().getEntityById(dataTracker.get(OWNER)) instanceof Stilter s ? s : null;
    }

    /** Скільки її ще лишилося: від 1 до 0. */
    public float part() {
        return dataTracker.get(PART);
    }

    boolean steps() {
        return going >= 0;
    }

    void step(Vec3d at, int ticks) {
        from = getPos();
        to = at;
        going = 0;
        takes = ticks;
        hard = false;
    }

    /** Занести високо й ударити. */
    void stab(Vec3d at, int ticks) {
        step(at, ticks);
        hard = true;
    }

    void shook() {
        dataTracker.set(SHOOK, dataTracker.get(SHOOK) + 1);
        dataTracker.set(PART, Math.max(0, whole / most));
    }

    @Override
    protected void initDataTracker(DataTracker.Builder b) {
        b.add(OWNER, 0);
        b.add(SIDE, 0);
        b.add(SHOOK, 0);
        b.add(PART, 1f);
    }

    @Override
    public void tick() {
        super.tick();
        if (getWorld().isClient) {
            lastShake = shake;
            shake *= 0.8f;
            if (dataTracker.get(SHOOK) != seen) {
                seen = dataTracker.get(SHOOK);
                shake = 1;
            }
            if (age % 10 == 0) calculateDimensions();
            return;
        }
        if (owner == null || owner.isRemoved() || !owner.isAlive()) {
            discard();
            return;
        }
        if (age % 10 == 0) calculateDimensions();
        if (going < 0) return;
        going++;
        float t = going / (float) takes, k = hard ? t < 0.6f ? t / 0.6f : 1 : t * t * (3 - 2 * t), up = hard ? t < 0.6f ? MathHelper.sin(t / 0.6f * MathHelper.HALF_PI) * 3 : 3 * (1 - (t - 0.6f) / 0.4f) * (1 - (t - 0.6f) / 0.4f) : MathHelper.sin(t * MathHelper.PI) * 1.3f;
        Vec3d at = from.lerp(to, Math.min(1, k));
        setPosition(at.x, MathHelper.lerp(Math.min(1, k), from.y, to.y) + up, at.z);
        if (going < takes) return;
        setPosition(to);
        going = -1;
        owner.landed(this, hard);
    }

    @Override
    public EntityDimensions getDimensions(EntityPose pose) {
        Stilter s = owner();
        return EntityDimensions.fixed(0.55f, s == null ? 4 : Math.max(1, Math.min(4.5f, s.tall() - 0.6f)));
    }

    @Override
    public boolean canHit() {
        return true;
    }

    /** Сокирою рубати найлегше. */
    @Override
    public boolean damage(DamageSource source, float amount) {
        if (getWorld().isClient || owner == null || source.getAttacker() == owner) return false;
        if (source.isIn(net.minecraft.registry.tag.DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            discard();
            return true;
        }
        if (source.getAttacker() instanceof PlayerEntity p && p.getMainHandStack().isIn(net.minecraft.registry.tag.ItemTags.AXES)) amount *= 1.6f;
        if (source.isIn(net.minecraft.registry.tag.DamageTypeTags.IS_PROJECTILE)) amount *= 0.5f;
        owner.chopped(this, source, amount);
        return true;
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
