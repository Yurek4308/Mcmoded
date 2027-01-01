package ua.shadowself;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.attribute.DefaultAttributeContainer;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.Arm;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

import java.util.List;

/** Ти на ходулях: вищий на два з половиною блоки, переступаєш паркани, воду й хати по вікна. Присів, зістрибнув. */
public class StiltRide extends LivingEntity {
    public static final float HIGH = 2.6f;
    private double walked;
    private Vec3d before;
    private int alone;

    public StiltRide(EntityType<? extends StiltRide> type, World world) {
        super(type, world);
    }

    public static DefaultAttributeContainer.Builder createAttributes() {
        return LivingEntity.createLivingAttributes().add(EntityAttributes.GENERIC_MAX_HEALTH, 14).add(EntityAttributes.GENERIC_MOVEMENT_SPEED, 0.3).add(EntityAttributes.GENERIC_STEP_HEIGHT, 2.6).add(EntityAttributes.GENERIC_SAFE_FALL_DISTANCE, 9).add(EntityAttributes.GENERIC_KNOCKBACK_RESISTANCE, 0.6);
    }

    static boolean mount(ServerPlayerEntity p) {
        if (p.getVehicle() instanceof StiltRide r) {
            p.stopRiding();
            r.discard();
            return true;
        }
        ServerWorld w = p.getServerWorld();
        if (p.hasVehicle() || !p.isOnGround()) return false;
        Box room = new Box(p.getX() - 0.35, p.getY() + 0.1, p.getZ() - 0.35, p.getX() + 0.35, p.getY() + HIGH + 1.85, p.getZ() + 0.35);
        if (!w.isSpaceEmpty(p, room)) {
            ShadowLogic.say(p, "stilts_low");
            return false;
        }
        StiltRide r = new StiltRide(ModEntities.STILT_RIDE, w);
        r.refreshPositionAndAngles(p.getX(), p.getY(), p.getZ(), p.getYaw(), 0);
        r.bodyYaw = r.headYaw = p.getYaw();
        w.spawnEntity(r);
        p.startRiding(r, true);
        w.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.BLOCK_WOOD_PLACE, SoundCategory.PLAYERS, 1, 0.8f);
        ShadowLogic.say(p, "stilts_up");
        return true;
    }

    @Override
    public LivingEntity getControllingPassenger() {
        return getFirstPassenger() instanceof PlayerEntity p ? p : null;
    }

    @Override
    protected void tickControlled(PlayerEntity p, Vec3d input) {
        super.tickControlled(p, input);
        setRotation(p.getYaw(), 0);
        prevYaw = bodyYaw = headYaw = getYaw();
    }

    @Override
    protected Vec3d getControlledMovementInput(PlayerEntity p, Vec3d input) {
        float f = p.forwardSpeed, s = p.sidewaysSpeed * 0.6f;
        return new Vec3d(s, 0, f < 0 ? f * 0.5f : f);
    }

    @Override
    protected float getSaddledSpeed(PlayerEntity p) {
        return (float) getAttributeValue(EntityAttributes.GENERIC_MOVEMENT_SPEED) * (p.isSprinting() ? 1.15f : 0.85f);
    }

    @Override
    protected void updatePassengerPosition(Entity passenger, PositionUpdater updater) {
        updater.accept(passenger, getX(), getY() + HIGH, getZ());
    }

    @Override
    public Vec3d updatePassengerForDismount(LivingEntity passenger) {
        return getPos();
    }

    @Override
    public boolean shouldDismountUnderwater() {
        return false;
    }

    @Override
    public void tick() {
        super.tick();
        if (getWorld().isClient) return;
        if (!(getFirstPassenger() instanceof ServerPlayerEntity p)) {
            if (++alone > 2) discard();
            return;
        }
        alone = 0;
        p.fallDistance = 0;
        if (before != null) {
            double go = getPos().subtract(before).horizontalLength();
            if (go < 2) walked += go;
            if (walked > 150) Path.done(p, Path.STILTS);
        }
        before = getPos();
        if (age % 7 == 0 && getVelocity().horizontalLengthSquared() > 0.001 && isOnGround()) playSound(SoundEvents.BLOCK_WOOD_STEP, 0.7f, 0.7f);
    }

    /** Ударили по ходулі, і лежиш. */
    @Override
    public boolean damage(DamageSource source, float amount) {
        if (getWorld().isClient) return false;
        if (source.isOf(net.minecraft.entity.damage.DamageTypes.DROWN) || source.isOf(net.minecraft.entity.damage.DamageTypes.IN_WALL) || source.getAttacker() == getFirstPassenger() && getFirstPassenger() != null) return false;
        boolean hit = super.damage(source, amount);
        if (hit && getHealth() <= 0) {
            playSound(SoundEvents.ENTITY_ZOMBIE_BREAK_WOODEN_DOOR, 0.8f, 1.2f);
            removeAllPassengers();
            discard();
        }
        return hit;
    }

    @Override
    public boolean canHit() {
        return !isRemoved();
    }

    @Override
    public boolean shouldSave() {
        return false;
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    public Iterable<ItemStack> getArmorItems() {
        return List.of();
    }

    @Override
    public ItemStack getEquippedStack(EquipmentSlot slot) {
        return ItemStack.EMPTY;
    }

    @Override
    public void equipStack(EquipmentSlot slot, ItemStack stack) {
    }

    @Override
    public Arm getMainArm() {
        return Arm.RIGHT;
    }
}
