package ua.shadowself;

import net.minecraft.entity.EntityType;
import net.minecraft.entity.MovementType;
import net.minecraft.entity.attribute.DefaultAttributeContainer;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.data.DataTracker;
import net.minecraft.entity.data.TrackedData;
import net.minecraft.entity.data.TrackedDataHandlerRegistry;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

import java.util.Optional;
import java.util.UUID;

/** Тіло гравця, поки тінь тягне його до світла. Само нічого не робить: лежить, їде за линвою, і його бʼють. */
public class FallenBody extends MobEntity {
    private static final TrackedData<Optional<UUID>> OWNER = DataTracker.registerData(FallenBody.class, TrackedDataHandlerRegistry.OPTIONAL_UUID);
    private static final TrackedData<Integer> BEARER = DataTracker.registerData(FallenBody.class, TrackedDataHandlerRegistry.INTEGER);
    private int stuck;

    public FallenBody(EntityType<? extends FallenBody> type, World world) {
        super(type, world);
        setPersistent();
    }

    public static DefaultAttributeContainer.Builder createAttributes() {
        return MobEntity.createMobAttributes().add(EntityAttributes.GENERIC_MAX_HEALTH, 20).add(EntityAttributes.GENERIC_STEP_HEIGHT, 1.1).add(EntityAttributes.GENERIC_KNOCKBACK_RESISTANCE, 1);
    }

    static FallenBody of(ServerWorld w, ServerPlayerEntity p) {
        FallenBody b = new FallenBody(ModEntities.BODY, w);
        b.dataTracker.set(OWNER, Optional.of(p.getUuid()));
        b.dataTracker.set(BEARER, p.getId());
        b.refreshPositionAndAngles(p.getX(), p.getY(), p.getZ(), p.getYaw(), 0);
        b.bodyYaw = b.headYaw = b.prevBodyYaw = p.getYaw();
        w.spawnEntity(b);
        return b;
    }

    @Override
    protected void initDataTracker(DataTracker.Builder b) {
        super.initDataTracker(b);
        b.add(OWNER, Optional.empty());
        b.add(BEARER, 0);
    }

    /** Чиє це обличчя. */
    public UUID owner() {
        return dataTracker.get(OWNER).orElse(null);
    }

    /** Номер того, хто тягне: до його руки йде линва. */
    public int bearer() {
        return dataTracker.get(BEARER);
    }

    @Override
    protected void initGoals() {
    }

    @Override
    public void tick() {
        super.tick();
        if (getWorld().isClient) return;
        fallDistance = 0;
        setHealth(getMaxHealth());
        if (!(getWorld().getEntityById(bearer()) instanceof ServerPlayerEntity p) || Carry.of(p) == null || Carry.of(p).body != this) discard();
    }

    /** Один тік за линвою: відстало - їде, застрягло - перетікає. */
    void follow(ServerPlayerEntity p) {
        Vec3d to = p.getPos().subtract(getPos());
        double flat = to.horizontalLength(), far = to.length(), pull = MathHelper.clamp((flat - 1.7) * 0.32, 0, 0.85);
        Vec3d way = flat < 0.01 ? Vec3d.ZERO : new Vec3d(to.x / flat, 0, to.z / flat), was = getPos();
        double vy = isTouchingWater() ? Math.min(0.12, getVelocity().y + 0.05) : isOnGround() ? -0.08 : getVelocity().y * 0.98 - 0.08;
        if (to.y > 1.3 && flat < 4 || to.y > 3) vy = Math.min(0.42, 0.12 + to.y * 0.09); // господар вище: линва тягне вгору
        setVelocity(way.x * pull, vy, way.z * pull);
        move(MovementType.SELF, getVelocity());
        velocityDirty = true;
        double moved = getPos().subtract(was).horizontalLength();
        stuck = pull > 0.15 && moved < pull * 0.25 ? stuck + 1 : Math.max(0, stuck - 1);
        if (flat > 0.6 && moved > 0.01) { // голова до того, хто тягне
            float want = (float) Math.toDegrees(Math.atan2(-way.x, way.z));
            setYaw(getYaw() + MathHelper.wrapDegrees(want - getYaw()) * 0.22f);
            bodyYaw = headYaw = getYaw();
        }
        if (stuck > 14 || far > 9) {
            stuck = 0;
            ShadowLogic.puddle(this, 1.1f, 20);
            Vec3d at = p.getPos().subtract(way.multiply(1.2));
            if (!getWorld().isSpaceEmpty(this, getDimensions(getPose()).getBoxAt(at.add(0, 0.1, 0)))) at = p.getPos();
            setPosition(at.x, at.y + 0.05, at.z);
            setVelocity(Vec3d.ZERO);
            ShadowLogic.puddle(this, 1.1f, 20);
        }
        if (moved > 0.09 && age % 7 == 0) getWorld().playSound(null, getX(), getY(), getZ(), SoundEvents.BLOCK_ROOTED_DIRT_STEP, net.minecraft.sound.SoundCategory.PLAYERS, 0.35f, 0.7f);
    }

    @Override
    public void travel(Vec3d movement) {
        // рухає лише линва
    }

    @Override
    public boolean damage(DamageSource source, float amount) {
        if (!(getWorld() instanceof ServerWorld w)) return false;
        if (source.isOf(net.minecraft.entity.damage.DamageTypes.GENERIC_KILL)) {
            discard();
            return true;
        }
        if (!(source.getAttacker() instanceof net.minecraft.entity.LivingEntity e) || e.getId() == bearer() || hurtTime > 0) return false;
        Carry.struck(this, amount);
        hurtTime = maxHurtTime = 10;
        w.sendEntityDamage(this, source);
        playSound(SoundEvents.ENTITY_PLAYER_HURT, 0.8f, 0.8f);
        return true;
    }

    @Override
    public boolean isInvisible() {
        return false;
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    protected void pushAway(net.minecraft.entity.Entity entity) {
    }

    @Override
    public boolean canHit() {
        return false;
    }

    @Override
    public boolean isFireImmune() {
        return true;
    }

    @Override
    public boolean canImmediatelyDespawn(double distance) {
        return false;
    }

    @Override
    public boolean shouldSave() {
        return false;
    }
}
