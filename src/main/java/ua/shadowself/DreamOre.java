package ua.shadowself;

import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.ai.goal.FleeEntityGoal;
import net.minecraft.entity.ai.goal.LookAtEntityGoal;
import net.minecraft.entity.ai.goal.WanderAroundGoal;
import net.minecraft.entity.attribute.DefaultAttributeContainer;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.data.DataTracker;
import net.minecraft.entity.data.TrackedData;
import net.minecraft.entity.data.TrackedDataHandlerRegistry;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.mob.PathAwareEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.sound.SoundEvent;
import net.minecraft.world.World;

/** Руда, якій наснилося, що в неї є ноги. Живе лише уві сні й тікає від того, хто її вдень копав. */
public class DreamOre extends PathAwareEntity {
    private static final TrackedData<Integer> BLOCK = DataTracker.registerData(DreamOre.class, TrackedDataHandlerRegistry.INTEGER);

    public DreamOre(EntityType<? extends DreamOre> type, World world) {
        super(type, world);
        setPersistent();
    }

    public static DefaultAttributeContainer.Builder createAttributes() {
        return MobEntity.createMobAttributes().add(EntityAttributes.GENERIC_MAX_HEALTH, 4).add(EntityAttributes.GENERIC_MOVEMENT_SPEED, 0.3).add(EntityAttributes.GENERIC_FOLLOW_RANGE, 18);
    }

    @Override
    protected void initDataTracker(DataTracker.Builder b) {
        super.initDataTracker(b);
        b.add(BLOCK, Block.getRawIdFromState(Blocks.DIAMOND_ORE.getDefaultState()));
    }

    void block(Block b) {
        dataTracker.set(BLOCK, Block.getRawIdFromState(b.getDefaultState()));
    }

    public BlockState block() {
        return Block.getStateFromRawId(dataTracker.get(BLOCK));
    }

    @Override
    protected void initGoals() {
        goalSelector.add(1, new FleeEntityGoal<>(this, PlayerEntity.class, 7, 1.0, 1.22));
        goalSelector.add(4, new WanderAroundGoal(this, 0.75, 20));
        goalSelector.add(5, new LookAtEntityGoal(this, PlayerEntity.class, 10));
    }

    @Override
    public boolean damage(DamageSource source, float amount) {
        if (getWorld().isClient) return false;
        if (source.isOf(net.minecraft.entity.damage.DamageTypes.GENERIC_KILL)) {
            discard();
            return true;
        }
        return source.getAttacker() instanceof net.minecraft.server.network.ServerPlayerEntity p && Dreams.caught(p, this);
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return null;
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
