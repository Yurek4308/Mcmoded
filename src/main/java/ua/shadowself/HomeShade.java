package ua.shadowself;

import net.minecraft.block.BlockState;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.ai.pathing.PathNodeType;
import net.minecraft.entity.attribute.DefaultAttributeContainer;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.data.DataTracker;
import net.minecraft.entity.data.TrackedData;
import net.minecraft.entity.data.TrackedDataHandlerRegistry;
import net.minecraft.entity.mob.HostileEntity;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.mob.PathAwareEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundEvent;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

import java.util.UUID;

/** Тінь того, хто вийшов із гри: сидить біля хати, стереже, махає своїм і передає, що їй сказано. Усе решта знає {@link Keeper}. */
public class HomeShade extends PathAwareEntity implements Calm {
    private static final TrackedData<NbtCompound> WHO = DataTracker.registerData(HomeShade.class, TrackedDataHandlerRegistry.NBT_COMPOUND);
    private static final TrackedData<Boolean> SITS = DataTracker.registerData(HomeShade.class, TrackedDataHandlerRegistry.BOOLEAN), ALERT = DataTracker.registerData(HomeShade.class, TrackedDataHandlerRegistry.BOOLEAN), GOES = DataTracker.registerData(HomeShade.class, TrackedDataHandlerRegistry.BOOLEAN);
    private static final TrackedData<Integer> WAVED = DataTracker.registerData(HomeShade.class, TrackedDataHandlerRegistry.INTEGER), BLOWS = DataTracker.registerData(HomeShade.class, TrackedDataHandlerRegistry.INTEGER);
    public UUID owner;
    Vec3d home;
    float homeYaw;
    int level = 1, rest, lost, gone;
    LivingEntity foe;
    /** Лише на екрані: наскільки виросла з калюжі, сидить, насторожена; коли махала й била. */
    public float shown, lastShown, sit = 1, lastSit = 1, alert, lastAlert;
    public int wavedAt = -100, blowAt = -100;
    private int seenWave = -1, seenBlow = -1;

    public HomeShade(EntityType<? extends HomeShade> type, World world) {
        super(type, world);
        setPathfindingPenalty(PathNodeType.WATER, -1);
    }

    public static DefaultAttributeContainer.Builder createAttributes() {
        return MobEntity.createMobAttributes().add(EntityAttributes.GENERIC_MAX_HEALTH, 40).add(EntityAttributes.GENERIC_MOVEMENT_SPEED, 0.3).add(EntityAttributes.GENERIC_FOLLOW_RANGE, 24).add(EntityAttributes.GENERIC_STEP_HEIGHT, 1);
    }

    @Override
    protected void initDataTracker(DataTracker.Builder b) {
        super.initDataTracker(b);
        b.add(WHO, new NbtCompound());
        b.add(SITS, true);
        b.add(ALERT, false);
        b.add(GOES, false);
        b.add(WAVED, 0);
        b.add(BLOWS, 0);
    }

    void who(NbtCompound n) {
        dataTracker.set(WHO, n);
    }

    public NbtCompound who() {
        return dataTracker.get(WHO);
    }

    public boolean sits() {
        return dataTracker.get(SITS);
    }

    public boolean alerted() {
        return dataTracker.get(ALERT);
    }

    void wave() {
        dataTracker.set(WAVED, dataTracker.get(WAVED) + 1);
    }

    public int waves() {
        return dataTracker.get(WAVED);
    }

    /** Господар повернувся: стікає в землю й іде до нього. */
    void leave() {
        dataTracker.set(GOES, true);
        gone = 1;
        getNavigation().stop();
    }

    @Override
    protected void mobTick() {
        if (gone > 0) {
            if (++gone > 24) discard();
            return;
        }
        ServerWorld w = (ServerWorld) getWorld();
        if (home == null || owner == null) {
            discard();
            return;
        }
        if (age % 10 == 0) foe = threat(w);
        if (foe != null && (!foe.isAlive() || foe.squaredDistanceTo(home) > 15 * 15)) foe = null;
        if (rest > 0) rest--;
        if (foe != null) {
            dataTracker.set(SITS, false);
            dataTracker.set(ALERT, true);
            getLookControl().lookAt(foe, 40, 40);
            if (age % 5 == 0) getNavigation().startMovingTo(foe, 1.35);
            if (squaredDistanceTo(foe) < 2.4 * 2.4 && rest == 0 && canSee(foe)) {
                rest = 18;
                dataTracker.set(BLOWS, dataTracker.get(BLOWS) + 1);
                LivingEntity t = foe;
                ShadowTasks.run(i -> {
                    if (i < 5) return true;
                    if (!isAlive() || !t.isAlive() || squaredDistanceTo(t) > 9) return false;
                    t.damage(getDamageSources().mobAttack(this), 5 + level * 0.32f);
                    t.takeKnockback(0.6, getX() - t.getX(), getZ() - t.getZ());
                    ShadowLogic.fx(t, Net.Fx.on(Net.FX_SLASH, t, age * 0.7f, 0, 8));
                    playSound(ModSounds.CUT, 0.6f, 0.8f);
                    if (!t.isAlive()) Keeper.drove(this);
                    return false;
                });
            }
            return;
        }
        double far = getPos().subtract(home).horizontalLength();
        if (far > 1.1) {
            dataTracker.set(SITS, false);
            dataTracker.set(ALERT, false);
            if (age % 10 == 0) getNavigation().startMovingTo(home.x, home.y, home.z, 1);
            lost = getNavigation().isIdle() ? lost + 1 : 0;
            if (lost > 100) back();
            return;
        }
        lost = 0;
        getNavigation().stop();
        PlayerEntity near = w.getClosestPlayer(getX(), getY(), getZ(), 9, p -> !p.isSpectator() && canSee(p));
        boolean stranger = near instanceof ServerPlayerEntity p && Keeper.wary(this, p);
        dataTracker.set(ALERT, stranger);
        dataTracker.set(SITS, !stranger);
        if (near != null) {
            getLookControl().lookAt(near, 25, 30);
            if (stranger) setBodyYaw(getHeadYaw());
        } else if (age % 50 == 0) getLookControl().lookAt(getEyePos().add(Vec3d.fromPolar(6 * random.nextFloat(), homeYaw + 60 * (random.nextFloat() - 0.5f)).multiply(5)));
        if (!stranger) {
            if (squaredDistanceTo(home) > 0.01) setPosition(getPos().lerp(home, 0.2));
            bodyYaw = MathHelper.lerpAngleDegrees(0.15f, bodyYaw, homeYaw);
        }
    }

    private LivingEntity threat(ServerWorld w) {
        if (level < 1) return null;
        LivingEntity best = null;
        for (HostileEntity e : w.getEntitiesByClass(HostileEntity.class, getBoundingBox().expand(11, 4, 11), e -> e.isAlive() && !(e instanceof Calm) && e.squaredDistanceTo(home) < 11 * 11 && e.getMaxHealth() < 100)) {
            if (e instanceof net.minecraft.entity.mob.CreeperEntity && e.squaredDistanceTo(home) < 9) continue; // вибух хаті ні до чого
            if ((best == null || squaredDistanceTo(e) < squaredDistanceTo(best)) && canSee(e)) best = e;
        }
        return best;
    }

    /** Не дійшла пішки: розтікається й виринає на своєму місці. */
    private void back() {
        lost = 0;
        ShadowLogic.fx(this, Net.Fx.at(Net.FX_PUDDLE, getPos(), 1, 0, 24));
        refreshPositionAndAngles(home.x, home.y, home.z, homeYaw, 0);
        ShadowLogic.fx(this, Net.Fx.at(Net.FX_PUDDLE, home, 1, 0, 24));
    }

    @Override
    public void tick() {
        super.tick();
        if (!getWorld().isClient) return;
        lastShown = shown;
        lastSit = sit;
        lastAlert = alert;
        shown = MathHelper.clamp(shown + (dataTracker.get(GOES) ? -0.06f : 0.05f), 0, 1);
        sit = MathHelper.clamp(sit + (sits() ? 0.09f : -0.14f), 0, 1);
        alert = MathHelper.clamp(alert + (alerted() ? 0.12f : -0.09f), 0, 1);
        if (waves() != seenWave) {
            if (seenWave >= 0 || waves() > 0) wavedAt = age;
            seenWave = waves();
        }
        if (dataTracker.get(BLOWS) != seenBlow) {
            if (seenBlow >= 0) blowAt = age;
            seenBlow = dataTracker.get(BLOWS);
        }
    }

    @Override
    protected ActionResult interactMob(PlayerEntity player, Hand hand) {
        if (hand != Hand.MAIN_HAND) return ActionResult.PASS;
        if (player instanceof ServerPlayerEntity p && gone == 0) Keeper.touch(this, p, player.getStackInHand(hand));
        return ActionResult.success(getWorld().isClient);
    }

    /** Тіні не зробиш нічого, лише хлюпне. */
    @Override
    public boolean damage(DamageSource source, float amount) {
        if (source.isIn(net.minecraft.registry.tag.DamageTypeTags.BYPASSES_INVULNERABILITY)) return super.damage(source, amount);
        if (!getWorld().isClient && source.getAttacker() instanceof ServerPlayerEntity p) Keeper.struck(this, p);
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
    public boolean canImmediatelyDespawn(double distanceSquared) {
        return false;
    }

    @Override
    public boolean canBeLeashed() {
        return false;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return null;
    }

    @Override
    protected void playStepSound(BlockPos pos, BlockState state) {
    }

    @Override
    public ItemStack getPickBlockStack() {
        return ItemStack.EMPTY;
    }
}
