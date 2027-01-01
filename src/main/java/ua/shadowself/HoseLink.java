package ua.shadowself;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.data.DataTracker;
import net.minecraft.entity.data.TrackedData;
import net.minecraft.entity.data.TrackedDataHandlerRegistry;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

/** Петля шланга Водолаза: лежить на землі, і її можна рубати. */
public class HoseLink extends Entity {
    private static final TrackedData<Integer> OWNER = DataTracker.registerData(HoseLink.class, TrackedDataHandlerRegistry.INTEGER), INDEX = DataTracker.registerData(HoseLink.class, TrackedDataHandlerRegistry.INTEGER), SHOOK = DataTracker.registerData(HoseLink.class, TrackedDataHandlerRegistry.INTEGER);

    private Diver owner;
    /** Для екрана: як сильно смикнулась. */
    public float shake, lastShake;
    private int seen;

    public HoseLink(EntityType<? extends HoseLink> type, World world) {
        super(type, world);
        noClip = true;
        setNoGravity(true);
    }

    static HoseLink of(Diver d, int index, Vec3d at) {
        HoseLink l = new HoseLink(ModEntities.HOSE_LINK, d.getWorld());
        l.owner = d;
        l.dataTracker.set(OWNER, d.getId());
        l.dataTracker.set(INDEX, index);
        l.refreshPositionAndAngles(at.x, at.y, at.z, 0, 0);
        d.getWorld().spawnEntity(l);
        return l;
    }

    public int index() {
        return dataTracker.get(INDEX);
    }

    public boolean of(Diver d) {
        return dataTracker.get(OWNER) == d.getId();
    }

    void shook() {
        dataTracker.set(SHOOK, dataTracker.get(SHOOK) + 1);
    }

    @Override
    protected void initDataTracker(DataTracker.Builder b) {
        b.add(OWNER, 0);
        b.add(INDEX, 0);
        b.add(SHOOK, 0);
    }

    @Override
    public void tick() {
        super.tick();
        if (getWorld().isClient) {
            lastShake = shake;
            shake *= 0.82f;
            if (dataTracker.get(SHOOK) != seen) {
                seen = dataTracker.get(SHOOK);
                shake = 1;
            }
            return;
        }
        if (owner == null || owner.isRemoved() || !owner.isAlive()) discard();
    }

    @Override
    public boolean canHit() {
        return true;
    }

    @Override
    public boolean damage(DamageSource source, float amount) {
        if (getWorld().isClient || owner == null || source.getAttacker() == owner) return false;
        if (source.isIn(net.minecraft.registry.tag.DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            discard();
            return true;
        }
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
