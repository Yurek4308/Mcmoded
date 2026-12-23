package io.github.yurek4308.livingseasons;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * A floe of river ice, broken off in the spring thaw. It drifts with the wind, turns slowly, grinds against the banks and the other
 * floes, and melts away within a day. One can jump on it and ride along, if one keeps one's balance.
 */
public final class IceFloeEntity extends Entity {
	private static final EntityDataAccessor<Float> SIZE = SynchedEntityData.defineId(IceFloeEntity.class, EntityDataSerializers.FLOAT);
	private static final EntityDataAccessor<Integer> SEED = SynchedEntityData.defineId(IceFloeEntity.class, EntityDataSerializers.INT);
	private static final float SMALLEST = 0.6F;
	/** How much smaller it gets every second while it melts, in blocks. */
	private static final float MELTING = 0.0005F;
	private static final double WIND = 0.0022;
	private static final double DRIFT = 0.0012;
	private static final double DRAUGHT = 0.22;
	private static final double LOUD = 0.03;

	private float spin;
	private int quiet;
	private int ashore;

	public IceFloeEntity(EntityType<? extends IceFloeEntity> type, Level level) {
		super(type, level);
		blocksBuilding = true;
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		builder.define(SIZE, 1.6F);
		builder.define(SEED, 0);
	}

	public float size() {
		return entityData.get(SIZE);
	}

	public int seed() {
		return entityData.get(SEED);
	}

	public void setShape(float size, int seed) {
		entityData.set(SIZE, size);
		entityData.set(SEED, seed);
		refreshDimensions();
	}

	@Override
	public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
		super.onSyncedDataUpdated(key);
		if (SIZE.equals(key)) {
			refreshDimensions();
		}
	}

	@Override
	public EntityDimensions getDimensions(Pose pose) {
		return EntityDimensions.scalable(size(), 0.35F);
	}

	@Override
	protected void readAdditionalSaveData(CompoundTag tag) {
		// A floe summoned by a command comes without a size: it gets one of its own, instead of the smallest that melts away at once.
		float size = tag.contains("Size") ? tag.getFloat("Size") : 1.2F + random.nextFloat() * 1.4F;
		setShape(Math.max(SMALLEST, size), tag.contains("Seed") ? tag.getInt("Seed") : random.nextInt());
	}

	@Override
	protected void addAdditionalSaveData(CompoundTag tag) {
		tag.putFloat("Size", size());
		tag.putInt("Seed", seed());
	}

	/** Others stand on it as on a boat. */
	@Override
	public boolean canBeCollidedWith() {
		return true;
	}

	@Override
	public boolean isPickable() {
		return !isRemoved();
	}

	@Override
	public boolean isPushable() {
		return true;
	}

	@Override
	public boolean isPushedByFluid() {
		return false;
	}

	@Override
	protected double getDefaultGravity() {
		return 0.04;
	}

	/** A blow breaks a small floe into pieces; a big one only cracks and gets smaller. */
	@Override
	public boolean hurt(DamageSource source, float amount) {
		if (level().isClientSide || isRemoved() || isInvulnerableTo(source)) {
			return false;
		}
		if (source.getDirectEntity() instanceof Player) {
			crack(1.0F);
			float left = size() - 0.5F;
			if (left < SMALLEST) {
				shatter();
			} else {
				setShape(left, seed());
			}
			return true;
		}
		return false;
	}

	private void shatter() {
		if (level() instanceof ServerLevel server) {
			server.levelEvent(2001, blockPosition(), Block.getId(Blocks.ICE.defaultBlockState()));
		}
		discard();
	}

	private void crack(float volume) {
		if (tickCount > quiet) {
			quiet = tickCount + 20;
			level().playSound(null, getX(), getY(), getZ(), SeasonSounds.ICE_CRACK, SoundSource.BLOCKS, volume, 0.7F + random.nextFloat() * 0.3F);
		}
	}

	@Override
	public void tick() {
		super.tick();
		if (level().isClientSide) {
			return;
		}
		drift();
		Vec3 wanted = getDeltaMovement();
		move(MoverType.SELF, wanted);
		if (horizontalCollision) {
			setDeltaMovement(-wanted.x * 0.3, getDeltaMovement().y, -wanted.z * 0.3);
			spin += (random.nextBoolean() ? 1.0F : -1.0F) * 0.6F;
			if (wanted.horizontalDistance() > LOUD * 0.4) {
				crack((float) Math.min(0.8, wanted.horizontalDistance() * 12.0));
			}
		}
		meet();
		if (tickCount % 20 == 0) {
			melt();
		}
	}

	private void drift() {
		Vec3 motion = getDeltaMovement();
		double surface = Splashes.surfaceAt(level(), getX(), getY() + 0.1, getZ());
		boolean afloat = !Double.isNaN(surface) && getY() < surface + 0.05;
		double x = motion.x * (afloat ? 0.97 : 0.5);
		double z = motion.z * (afloat ? 0.97 : 0.5);
		double up = motion.y - getGravity();
		if (afloat) {
			up = motion.y * 0.8 + Mth.clamp(surface - DRAUGHT + 0.015 * Math.sin(tickCount * 0.05 + seed()) - getY(), -0.2, 0.6) * 0.08;
			if (SeasonClock.isRunning()) {
				Direction wind = SeasonClock.wind();
				// Big floes catch less wind for their weight.
				double push = (DRIFT + WIND * SeasonClock.windStrength()) / Math.max(1.0, size() * 0.7);
				x += wind.getStepX() * push;
				z += wind.getStepZ() * push;
			}
			spin += (random.nextFloat() - 0.5F) * 0.02F;
		}
		spin = afloat ? Mth.clamp(spin * 0.97F, -0.8F, 0.8F) : 0.0F;
		setYRot(getYRot() + spin);
		setDeltaMovement(x, up, z);
	}

	/** Grinds against the floes around it. */
	private void meet() {
		for (Entity other : level().getEntities(this, getBoundingBox().inflate(0.05, 0.0, 0.05), entity -> entity instanceof IceFloeEntity)) {
			Vec3 apart = position().subtract(other.position());
			double distance = Math.max(0.1, apart.horizontalDistance());
			Vec3 push = new Vec3(apart.x / distance, 0.0, apart.z / distance).scale(0.004);
			setDeltaMovement(getDeltaMovement().add(push));
			if (getDeltaMovement().subtract(other.getDeltaMovement()).horizontalDistance() > LOUD * 0.3 && random.nextInt(4) == 0) {
				crack(0.4F);
			}
		}
	}

	/** Shrinks in the thaw, all the faster in the warmth; stranded on land, it breaks up soon. */
	private void melt() {
		float warm = Math.max(0.0F, Climate.outdoorTemperature(level(), blockPosition()));
		ashore = Double.isNaN(Splashes.surfaceAt(level(), getX(), getY() + 0.1, getZ())) ? ashore + 1 : 0;
		float left = size() - MELTING * (1.0F + warm * 0.4F);
		if (left < SMALLEST || ashore > 30) {
			shatter();
		} else {
			entityData.set(SIZE, left);
		}
	}

	@Override
	public boolean shouldRenderAtSqrDistance(double distance) {
		return distance < 128.0 * 128.0;
	}

	/** Whether the river ice that melted here breaks into a floe. */
	static void thawed(ServerLevel level, BlockPos water) {
		if (!SeasonConfig.get().thawStreams || SeasonClock.phase() != Phase.FIRST_THAW || level.getRandom().nextInt(5) != 0 || !level.getFluidState(water.below()).isSource()) {
			return;
		}
		int open = 0;
		for (Direction side : Direction.Plane.HORIZONTAL) {
			open += level.getFluidState(water.relative(side)).isEmpty() ? 0 : 1;
		}
		if (open < 3 || level.getEntitiesOfClass(IceFloeEntity.class, new AABB(water).inflate(24.0)).size() >= 6) {
			return;
		}
		IceFloeEntity floe = WinterThings.ICE_FLOE.create(level);
		if (floe != null) {
			floe.setShape(1.0F + level.getRandom().nextFloat() * 1.8F, level.getRandom().nextInt());
			floe.moveTo(water.getX() + 0.5, water.getY() + 0.7, water.getZ() + 0.5, level.getRandom().nextFloat() * 360.0F, 0.0F);
			level.addFreshEntity(floe);
		}
	}
}
