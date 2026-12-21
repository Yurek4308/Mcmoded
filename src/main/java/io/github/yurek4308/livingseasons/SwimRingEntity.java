package io.github.yurek4308.livingseasons;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntitySelector;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.animal.Pufferfish;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * An inflatable ring for one. It bobs on the water, goes with the stream and the wind and turns slowly, and its rider
 * can paddle a little. Anything sharp bursts it. As with a boat, the computer of the rider moves it.
 */
public final class SwimRingEntity extends Entity {
	private static final EntityDataAccessor<Integer> DESIGN = SynchedEntityData.defineId(SwimRingEntity.class, EntityDataSerializers.INT);
	/** Ticks since it has burst, or 0 while it is whole. */
	private static final EntityDataAccessor<Integer> BURST = SynchedEntityData.defineId(SwimRingEntity.class, EntityDataSerializers.INT);
	/** How long a burst ring whizzes about. */
	public static final int WHIZZING = 22;
	private static final float PATCH_CHANCE = 0.65F;
	/** How deep it lies in the water, and how much deeper with somebody in it. */
	private static final double DRAUGHT = 0.1;
	private static final double LOADED = 0.08;
	private static final double STREAM = 0.0055;
	private static final double WIND = 0.0024;
	private static final double PADDLING = 0.0055;
	private static final float MOST_SPIN = 2.4F;
	/** The share of speed that is left after it bumps into something. */
	private static final double BOUNCE = 0.45;
	private static final double LOUD_BUMP = 0.05;

	private int lerpSteps;
	private double lerpX;
	private double lerpY;
	private double lerpZ;
	private double lerpYRot;
	private float spin;
	private boolean windy;
	private int quiet;

	public SwimRingEntity(EntityType<? extends SwimRingEntity> type, Level level) {
		super(type, level);
		blocksBuilding = true;
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		builder.define(DESIGN, 0);
		builder.define(BURST, 0);
	}

	public RingDesign design() {
		return RingDesign.at(entityData.get(DESIGN));
	}

	public void setDesign(RingDesign design) {
		entityData.set(DESIGN, design.ordinal());
	}

	public int burstTicks() {
		return entityData.get(BURST);
	}

	@Override
	protected void readAdditionalSaveData(CompoundTag tag) {
		setDesign(RingDesign.byName(tag.getString("Design")));
	}

	@Override
	protected void addAdditionalSaveData(CompoundTag tag) {
		tag.putString("Design", design().id);
	}

	// Getting hurt

	/** A player who hits it takes it along. Anything sharp or hot bursts it, and the rest just bounces off. */
	@Override
	public boolean hurt(DamageSource source, float amount) {
		if (level().isClientSide || isRemoved() || burstTicks() > 0 || isInvulnerableTo(source)) {
			return false;
		}
		if (source.getDirectEntity() instanceof Player player) {
			ejectPassengers();
			if (!player.hasInfiniteMaterials() && level().getGameRules().getBoolean(GameRules.RULE_DOENTITYDROPS)) {
				spawnAtLocation(design().item());
			}
			level().playSound(null, getX(), getY(), getZ(), LeisureSounds.RING_SQUEAK, SoundSource.NEUTRAL, 0.6F, 1.1F);
			discard();
			return true;
		}
		if (isSharp(source)) {
			burst();
			return true;
		}
		return false;
	}

	private static boolean isSharp(DamageSource source) {
		return source.getDirectEntity() instanceof AbstractArrow || source.is(DamageTypes.CACTUS) || source.is(DamageTypes.SWEET_BERRY_BUSH)
				|| source.is(DamageTypes.STALAGMITE) || source.is(DamageTypes.MOB_ATTACK) || source.is(DamageTypeTags.IS_EXPLOSION) || source.is(DamageTypeTags.IS_FIRE);
	}

	private void burst() {
		ejectPassengers();
		entityData.set(BURST, 1);
		level().playSound(null, getX(), getY(), getZ(), LeisureSounds.RING_POP, SoundSource.NEUTRAL, 1.0F, 0.95F + 0.1F * random.nextFloat());
	}

	/** The air rushes out and drives it about, until only a rag is left. */
	private void whizz() {
		int ticks = burstTicks();
		if (level().isClientSide) {
			level().addParticle(ticks < 3 ? ParticleTypes.POOF : ParticleTypes.CLOUD, getX(), getY() + 0.2, getZ(), -getDeltaMovement().x * 0.2, 0.02, -getDeltaMovement().z * 0.2);
			lerp();
			return;
		}
		setYRot(getYRot() + 28.0F + 30.0F * random.nextFloat());
		double speed = 0.5 * (1.0 - (double) ticks / WHIZZING);
		Vec3 ahead = Vec3.directionFromRotation(0.0F, getYRot());
		setDeltaMovement(ahead.x * speed, ticks < 8 ? 0.2 : getDeltaMovement().y * 0.9 - 0.03, ahead.z * speed);
		move(MoverType.SELF, getDeltaMovement());
		entityData.set(BURST, ticks + 1);
		if (ticks >= WHIZZING) {
			if (random.nextFloat() < PATCH_CHANCE && level().getGameRules().getBoolean(GameRules.RULE_DOENTITYDROPS)) {
				spawnAtLocation(Leisure.RUBBER_PATCH);
			}
			discard();
		}
	}

	@Override
	public ItemStack getPickResult() {
		return new ItemStack(design().item());
	}

	@Override
	protected MovementEmission getMovementEmission() {
		return MovementEmission.EVENTS;
	}

	@Override
	public boolean isPickable() {
		return !isRemoved() && burstTicks() == 0;
	}

	@Override
	public boolean isPushable() {
		return burstTicks() == 0;
	}

	/** It goes with the stream in a way of its own, slower than the game would push it. */
	@Override
	public boolean isPushedByFluid() {
		return false;
	}

	@Override
	public boolean causeFallDamage(float distance, float multiplier, DamageSource source) {
		return false;
	}

	@Override
	protected double getDefaultGravity() {
		return 0.04;
	}

	// The rider

	@Override
	public InteractionResult interact(Player player, InteractionHand hand) {
		if (player.isSecondaryUseActive() || burstTicks() > 0) {
			return InteractionResult.PASS;
		}
		if (level().isClientSide) {
			return InteractionResult.SUCCESS;
		}
		return player.startRiding(this) ? InteractionResult.CONSUME : InteractionResult.PASS;
	}

	@Override
	protected boolean canAddPassenger(Entity passenger) {
		return getPassengers().isEmpty() && passenger instanceof Player && burstTicks() == 0;
	}

	@Override
	public LivingEntity getControllingPassenger() {
		return getFirstPassenger() instanceof Player rider ? rider : null;
	}

	/** The hip hangs in the hole. */
	@Override
	protected Vec3 getPassengerAttachmentPoint(Entity passenger, EntityDimensions dimensions, float scale) {
		return new Vec3(0.0, 0.27, 0.0);
	}

	@Override
	protected void positionRider(Entity passenger, MoveFunction callback) {
		super.positionRider(passenger, callback);
		passenger.setYRot(passenger.getYRot() + spin);
		passenger.setYHeadRot(passenger.getYHeadRot() + spin);
		turnHead(passenger);
	}

	@Override
	public void onPassengerTurned(Entity passenger) {
		turnHead(passenger);
	}

	private void turnHead(Entity passenger) {
		passenger.setYBodyRot(getYRot());
		float difference = Mth.wrapDegrees(passenger.getYRot() - getYRot());
		float allowed = Mth.clamp(difference, -120.0F, 120.0F);
		passenger.yRotO += allowed - difference;
		passenger.setYRot(passenger.getYRot() + allowed - difference);
		passenger.setYHeadRot(passenger.getYRot());
	}

	/** To the shore if it is near, first where the rider looks. */
	@Override
	public Vec3 getDismountLocationForPassenger(LivingEntity passenger) {
		for (int i = 0; i < 8; i++) {
			Vec3 side = Vec3.directionFromRotation(0.0F, passenger.getYRot() + (i % 2 == 0 ? i : -i - 1) * 22.5F).scale(1.1);
			for (int up = 1; up >= 0; up--) {
				BlockPos pos = BlockPos.containing(getX() + side.x, getY() + 0.2 + up, getZ() + side.z);
				double floor = level().getBlockFloorHeight(pos);
				Vec3 feet = new Vec3(getX() + side.x, pos.getY() + floor, getZ() + side.z);
				if (floor > Double.NEGATIVE_INFINITY && level().noCollision(passenger, passenger.getDimensions(Pose.STANDING).makeBoundingBox(feet))) {
					return feet;
				}
			}
		}
		return new Vec3(getX(), getY() + 0.1, getZ());
	}

	// Movement

	@Override
	public void lerpTo(double x, double y, double z, float yRot, float xRot, int steps) {
		lerpX = x;
		lerpY = y;
		lerpZ = z;
		lerpYRot = yRot;
		lerpSteps = burstTicks() > 0 ? 2 : 10;
	}

	@Override
	public double lerpTargetX() {
		return lerpSteps > 0 ? lerpX : getX();
	}

	@Override
	public double lerpTargetY() {
		return lerpSteps > 0 ? lerpY : getY();
	}

	@Override
	public double lerpTargetZ() {
		return lerpSteps > 0 ? lerpZ : getZ();
	}

	@Override
	public float lerpTargetYRot() {
		return lerpSteps > 0 ? (float) lerpYRot : getYRot();
	}

	private void lerp() {
		if (lerpSteps > 0) {
			lerpPositionAndRotationStep(lerpSteps, lerpX, lerpY, lerpZ, lerpYRot, 0.0);
			lerpSteps--;
		}
	}

	@Override
	public void tick() {
		super.tick();
		if (burstTicks() > 0) {
			whizz();
			return;
		}
		if (isControlledByLocalInstance()) {
			lerpSteps = 0;
			syncPacketPositionCodec(getX(), getY(), getZ());
			drift(getControllingPassenger());
			Vec3 wanted = getDeltaMovement();
			move(MoverType.SELF, wanted);
			if (horizontalCollision) {
				bump(wanted);
			}
		} else {
			spin = 0.0F;
			lerp();
			setDeltaMovement(Vec3.ZERO);
		}
		checkInsideBlocks();
		meet();
	}

	private void drift(LivingEntity rider) {
		Vec3 motion = getDeltaMovement();
		BlockPos pos = blockPosition();
		if (tickCount % 20 == 1) {
			windy = level().canSeeSky(pos.above());
		}
		double surface = surface();
		boolean afloat = !Double.isNaN(surface) && getY() < surface + 0.05;
		double ease = afloat ? 0.945 : onGround() ? 0.6 : 0.985;
		double x = motion.x * ease;
		double z = motion.z * ease;
		double up = motion.y - getGravity();
		if (afloat) {
			double deep = surface - DRAUGHT - (rider == null ? 0.0 : LOADED) + 0.025 * Math.sin(tickCount * 0.09) - getY();
			up = motion.y * 0.82 + Mth.clamp(deep, -0.2, 0.8) * 0.1;
			Vec3 stream = level().getFluidState(BlockPos.containing(getX(), surface - 0.1, getZ())).getFlow(level(), BlockPos.containing(getX(), surface - 0.1, getZ()));
			x += stream.x * STREAM;
			z += stream.z * STREAM;
			if (windy && SeasonClock.isRunning()) {
				Direction wind = SeasonClock.wind();
				x += wind.getStepX() * WIND * SeasonClock.windStrength();
				z += wind.getStepZ() * WIND * SeasonClock.windStrength();
			}
			spin += (random.nextFloat() - 0.5F) * 0.05F;
			if (rider != null && (rider.zza != 0.0F || rider.xxa != 0.0F)) {
				Vec3 ahead = Vec3.directionFromRotation(0.0F, rider.getYRot()).scale(rider.zza > 0.0F ? PADDLING : rider.zza < 0.0F ? -PADDLING * 0.6 : 0.0);
				x += ahead.x;
				z += ahead.z;
				spin += -rider.xxa * 0.2F;
				if (tickCount % 16 == 0 && level().isClientSide) {
					level().playLocalSound(getX(), getY(), getZ(), SoundEvents.BOAT_PADDLE_WATER, SoundSource.NEUTRAL, 0.35F, 1.1F + 0.2F * random.nextFloat(), false);
				}
			}
		}
		spin = afloat ? Mth.clamp(spin * 0.95F, -MOST_SPIN, MOST_SPIN) : 0.0F;
		setYRot(getYRot() + spin);
		setDeltaMovement(x, up, z);
	}

	/** Height of the water below the ring, or not a number on dry land. */
	private double surface() {
		double middle = Splashes.surfaceAt(level(), getX(), getY() + 0.1, getZ());
		if (!Double.isNaN(middle)) {
			return middle;
		}
		// At the shore or in front of a waterfall one side may still float.
		for (Direction side : Direction.Plane.HORIZONTAL) {
			double there = Splashes.surfaceAt(level(), getX() + side.getStepX() * 0.45, getY() + 0.1, getZ() + side.getStepZ() * 0.45);
			if (!Double.isNaN(there)) {
				return there;
			}
		}
		return Double.NaN;
	}

	/** Rubber is soft: it springs back and turns a little. */
	private void bump(Vec3 wanted) {
		Vec3 left = getDeltaMovement();
		setDeltaMovement(left.x == wanted.x ? left.x : -wanted.x * BOUNCE, left.y, left.z == wanted.z ? left.z : -wanted.z * BOUNCE);
		spin += (random.nextBoolean() ? 1.0F : -1.0F) * (float) Math.min(1.5, wanted.horizontalDistance() * 12.0);
		squeak(wanted.horizontalDistance());
	}

	private void squeak(double speed) {
		if (speed > LOUD_BUMP && tickCount > quiet) {
			quiet = tickCount + 15;
			float volume = (float) Math.min(0.6, speed * 3.0);
			if (level().isClientSide) {
				level().playLocalSound(getX(), getY(), getZ(), LeisureSounds.RING_SQUEAK, SoundSource.NEUTRAL, volume, 0.9F + 0.3F * random.nextFloat(), false);
			} else {
				level().playSound(null, getX(), getY(), getZ(), LeisureSounds.RING_SQUEAK, SoundSource.NEUTRAL, volume, 0.9F + 0.3F * random.nextFloat());
			}
		}
	}

	/** Pushes softly against boats, swimmers and other rings. A pufferfish is too much for it. */
	private void meet() {
		for (Entity other : level().getEntities(this, getBoundingBox().inflate(0.05, 0.0, 0.05), EntitySelector.pushableBy(this))) {
			if (other.hasPassenger(this) || hasPassenger(other)) {
				continue;
			}
			if (!level().isClientSide && other instanceof Pufferfish fish && fish.getPuffState() > 0) {
				burst();
				return;
			}
			push(other);
		}
	}
}
