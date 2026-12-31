package io.github.yurek4308.livingseasons;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.BiomeTags;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.animal.PolarBear;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import org.jetbrains.annotations.Nullable;

/**
 * A brown bear of the forests. It goes about its business and leaves people alone, unless it is hurt or its cubs are near.
 * In winter it lies down in its den and sleeps till spring; whoever comes too close, or hits it, wakes it, and a bear woken
 * in the middle of winter is very angry.
 */
public class BrownBear extends PolarBear {
	private static final EntityDataAccessor<Boolean> HIBERNATING = SynchedEntityData.defineId(BrownBear.class, EntityDataSerializers.BOOLEAN);
	/** Closer than this, a sleeping bear wakes up, unless one creeps. */
	public static final double WAKES = 3.0;

	public BrownBear(EntityType<? extends PolarBear> type, Level level) {
		super(type, level);
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		super.defineSynchedData(builder);
		builder.define(HIBERNATING, false);
	}

	public boolean isHibernating() {
		return entityData.get(HIBERNATING);
	}

	public void setHibernating(boolean hibernating) {
		entityData.set(HIBERNATING, hibernating);
	}

	@Override
	public void addAdditionalSaveData(CompoundTag tag) {
		super.addAdditionalSaveData(tag);
		tag.putBoolean("Hibernating", isHibernating());
	}

	@Override
	public void readAdditionalSaveData(CompoundTag tag) {
		super.readAdditionalSaveData(tag);
		setHibernating(tag.getBoolean("Hibernating"));
	}

	/** A sleeping bear does not move. */
	@Override
	protected boolean isImmobile() {
		return super.isImmobile() || isHibernating();
	}

	@Nullable
	@Override
	public AgeableMob getBreedOffspring(ServerLevel level, AgeableMob other) {
		return WildLife.BROWN_BEAR.create(level);
	}

	/** Bears that came by themselves wander off again when nobody is near, as wild animals do. */
	@Override
	public boolean removeWhenFarAway(double distance) {
		return !hasCustomName() && !isLeashed();
	}

	@Nullable
	@Override
	protected SoundEvent getAmbientSound() {
		return isHibernating() ? null : super.getAmbientSound();
	}

	/** The winter sleep: from the first deep snow to the thaw. */
	public static boolean isSleepingTime(float year) {
		return year >= 3.0F && year < 3.85F;
	}

	@Override
	public void aiStep() {
		super.aiStep();
		if (level().isClientSide || tickCount % 20 != 0) {
			return;
		}
		boolean winter = SeasonConfig.get().bears && SeasonClock.isRunning() && isSleepingTime(SeasonClock.year());
		if (isHibernating()) {
			if (!winter) {
				wake(null);
				return;
			}
			Player near = level().getNearestPlayer(this, WAKES);
			if (disturbs(near)) {
				wake(near);
			}
		} else if (winter && getTarget() == null && !isAngry() && onGround() && !isInWater() && getRandom().nextInt(10) == 0) {
			setHibernating(true);
			getNavigation().stop();
			setStanding(false);
		}
	}

	@Override
	public boolean hurt(DamageSource source, float amount) {
		boolean hurt = super.hurt(source, amount);
		if (hurt && isHibernating() && !level().isClientSide) {
			wake(source.getEntity() instanceof Player player ? player : null);
		}
		return hurt;
	}

	/** Whether someone close by wakes a sleeping bear: anyone who does not creep, unless in creative mode. */
	public static boolean disturbs(@Nullable Player near) {
		return near != null && !near.isShiftKeyDown() && !near.isCreative() && !near.isSpectator();
	}

	/** Up from its sleep; if someone woke it, it goes for them. */
	public void wake(@Nullable Player by) {
		setHibernating(false);
		if (by != null && !by.isSpectator()) {
			setTarget(by);
			setPersistentAngerTarget(by.getUUID());
			startPersistentAngerTimer();
			setStanding(true);
			playSound(SoundEvents.POLAR_BEAR_WARNING, 1.4F, 0.75F);
			if (by instanceof ServerPlayer player) {
				SeasonTriggers.happened(player, "woke_bear");
			}
		}
	}

	/** Now and then a bear comes by in the woods where a player is; in winter one is found asleep. */
	static void visit(ServerPlayer player) {
		ServerLevel level = player.serverLevel();
		RandomSource random = level.getRandom();
		if (!SeasonConfig.get().bears || level.dimension() != Level.OVERWORLD || random.nextInt(10) != 0) {
			return;
		}
		BlockPos here = player.blockPosition();
		if (!level.getBiome(here).is(BiomeTags.IS_FOREST) && !level.getBiome(here).is(BiomeTags.IS_TAIGA)
				|| !level.getEntitiesOfClass(BrownBear.class, new AABB(here).inflate(96.0, 48.0, 96.0)).isEmpty()) {
			return;
		}
		for (int tries = 0; tries < 8; tries++) {
			double angle = random.nextDouble() * Math.PI * 2.0;
			double away = 28.0 + random.nextDouble() * 20.0;
			int x = here.getX() + (int) Math.round(Math.cos(angle) * away);
			int z = here.getZ() + (int) Math.round(Math.sin(angle) * away);
			if (!level.hasChunkAt(new BlockPos(x, here.getY(), z))) {
				continue;
			}
			BlockPos spot = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, new BlockPos(x, 0, z));
			BlockState ground = level.getBlockState(spot.below());
			BlockState there = level.getBlockState(spot);
			if (!(ground.is(BlockTags.DIRT) || ground.is(Blocks.SNOW_BLOCK)) || !(there.isAir() || Snow.isSnow(there))
					|| !level.getBiome(spot).is(BiomeTags.IS_FOREST) && !level.getBiome(spot).is(BiomeTags.IS_TAIGA)) {
				continue;
			}
			BrownBear bear = WildLife.BROWN_BEAR.spawn(level, spot, MobSpawnType.NATURAL);
			if (bear != null && SeasonClock.isRunning() && isSleepingTime(SeasonClock.year())) {
				bear.setHibernating(true);
			}
			return;
		}
	}
}
