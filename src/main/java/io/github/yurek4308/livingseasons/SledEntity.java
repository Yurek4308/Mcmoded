package io.github.yurek4308.livingseasons;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.animal.Wolf;
import net.minecraft.world.item.Items;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * A wooden sled for two. It runs by itself down snowy slopes, and the rider steers, pushes off and brakes.
 * The player in front moves it on their own computer, as with a boat, so steering answers at once.
 */
public class SledEntity extends Entity {
	private static final EntityDataAccessor<Integer> HURT_TIME = SynchedEntityData.defineId(SledEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Integer> HURT_SIDE = SynchedEntityData.defineId(SledEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Float> DAMAGE = SynchedEntityData.defineId(SledEntity.class, EntityDataSerializers.FLOAT);
	/** The wolves in harness, by their numbers in the world, so that the ropes can be drawn. -1 where there is none. */
	@SuppressWarnings("unchecked")
	private static final EntityDataAccessor<Integer>[] DOGS = new EntityDataAccessor[] {
		SynchedEntityData.defineId(SledEntity.class, EntityDataSerializers.INT), SynchedEntityData.defineId(SledEntity.class, EntityDataSerializers.INT),
		SynchedEntityData.defineId(SledEntity.class, EntityDataSerializers.INT), SynchedEntityData.defineId(SledEntity.class, EntityDataSerializers.INT)};
	/** A team of up to four. */
	public static final int TEAM = 4;
	/** Further than this from the sled a wolf slips out of the harness. */
	private static final double LOST = 12.0;
	private static final float TOUGHNESS = 40.0F;
	private static final double TOP_SPEED = 1.5;
	private static final double SLOPE_PULL = 0.06;
	private static final int SEATS = 2;

	private int lerpSteps;
	private double lerpX;
	private double lerpY;
	private double lerpZ;
	private double lerpYRot;
	private double lerpXRot;
	private float turn;
	/** How far the nose points down, smoothed for drawing. */
	private float tilt;
	private float previousTilt;

	public SledEntity(EntityType<? extends SledEntity> type, Level level) {
		super(type, level);
		blocksBuilding = true;
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		builder.define(HURT_TIME, 0);
		builder.define(HURT_SIDE, 1);
		builder.define(DAMAGE, 0.0F);
		for (EntityDataAccessor<Integer> dog : DOGS) {
			builder.define(dog, -1);
		}
	}

	// The team

	private final List<UUID> team = new ArrayList<>();
	private Vec3 lastPlace;

	/** How many wolves pull the sled. */
	public int dogs() {
		int count = 0;
		for (EntityDataAccessor<Integer> dog : DOGS) {
			count += entityData.get(dog) >= 0 ? 1 : 0;
		}
		return count;
	}

	/** The number in the world of the wolf in this place of the harness, or -1. */
	public int dog(int place) {
		return entityData.get(DOGS[place]);
	}

	/** Where a wolf runs in harness: in pairs in front of the sled, a little apart. */
	public Vec3 placeOf(int place, int count) {
		Vec3 forward = Vec3.directionFromRotation(0.0F, getYRot());
		Vec3 side = new Vec3(-forward.z, 0.0, forward.x);
		double across = count == 1 || count == 3 && place == 2 ? 0.0 : place % 2 == 0 ? -0.6 : 0.6;
		double ahead = 1.9 + place / 2 * 1.35;
		return position().add(forward.scale(ahead)).add(side.scale(across));
	}

	/** The owner leads tame wolves to the sled on a lead: they go into the harness, and the leads back into the pocket. */
	private boolean harness(Player player) {
		List<Wolf> led = level().getEntitiesOfClass(Wolf.class, getBoundingBox().inflate(10.0),
				wolf -> wolf.isTame() && wolf.isOwnedBy(player) && wolf.getLeashHolder() == player && !team.contains(wolf.getUUID()));
		boolean any = false;
		for (Wolf wolf : led) {
			if (team.size() >= TEAM) {
				break;
			}
			wolf.dropLeash(true, false);
			if (!player.getAbilities().instabuild) {
				player.getInventory().add(new ItemStack(Items.LEAD));
			}
			any |= harness(wolf);
		}
		if (any) {
			level().playSound(null, blockPosition(), SoundEvents.LEASH_KNOT_PLACE, SoundSource.NEUTRAL, 1.0F, 1.0F);
			if (player instanceof ServerPlayer server) {
				SeasonTriggers.happened(server, "dog_sled");
			}
			syncTeam();
		}
		return any;
	}

	/** Puts this wolf into the harness, if there is room for it. */
	public boolean harness(Wolf wolf) {
		if (team.size() >= TEAM || team.contains(wolf.getUUID())) {
			return false;
		}
		wolf.setOrderedToSit(false);
		wolf.setInSittingPose(false);
		team.add(wolf.getUUID());
		syncTeam();
		return true;
	}

	private void release() {
		team.clear();
		syncTeam();
		level().playSound(null, blockPosition(), SoundEvents.LEASH_KNOT_BREAK, SoundSource.NEUTRAL, 1.0F, 1.0F);
	}

	private void syncTeam() {
		for (int place = 0; place < TEAM; place++) {
			Entity wolf = place < team.size() && level() instanceof ServerLevel server ? server.getEntity(team.get(place)) : null;
			entityData.set(DOGS[place], wolf != null ? wolf.getId() : -1);
		}
	}

	/** Keeps the wolves in their places in front, running along with the sled. */
	private void leadTeam() {
		if (team.isEmpty() || !(level() instanceof ServerLevel server)) {
			return;
		}
		boolean changed = false;
		// The rider moves the sled between the ticks of the server, so the way it went is measured from the last tick.
		Vec3 moving = lastPlace == null ? Vec3.ZERO : new Vec3(getX() - lastPlace.x, 0.0, getZ() - lastPlace.z);
		lastPlace = position();
		for (int place = 0; place < team.size(); place++) {
			Entity found = server.getEntity(team.get(place));
			if (!(found instanceof Wolf wolf) || !wolf.isAlive() || wolf.distanceToSqr(this) > LOST * LOST || wolf.isOrderedToSit()) {
				team.remove(place--);
				changed = true;
				continue;
			}
			Vec3 at = placeOf(place, team.size());
			wolf.getNavigation().stop();
			wolf.setPos(at.x, getY(), at.z);
			wolf.setDeltaMovement(moving);
			float yaw = moving.horizontalDistanceSqr() > 1.0E-4 ? (float) (Mth.atan2(moving.z, moving.x) * Mth.RAD_TO_DEG) - 90.0F : getYRot();
			wolf.setYRot(yaw);
			wolf.setYBodyRot(yaw);
			wolf.setYHeadRot(yaw);
			if (wolf.getId() != entityData.get(DOGS[place])) {
				changed = true;
			}
		}
		if (changed || tickCount % 40 == 0) {
			syncTeam();
		}
	}

	/** Ticks left of the wobble after a hit. */
	public int hurtTime() {
		return entityData.get(HURT_TIME);
	}

	public int hurtSide() {
		return entityData.get(HURT_SIDE);
	}

	public float damage() {
		return entityData.get(DAMAGE);
	}

	/** A few quick hits take it apart, as with a boat. */
	@Override
	public boolean hurt(DamageSource source, float amount) {
		if (level().isClientSide || isRemoved()) {
			return true;
		}
		if (isInvulnerableTo(source)) {
			return false;
		}
		entityData.set(HURT_SIDE, -hurtSide());
		entityData.set(HURT_TIME, 10);
		entityData.set(DAMAGE, damage() + amount * 10.0F);
		markHurt();
		boolean creative = source.getEntity() instanceof Player player && player.getAbilities().instabuild;
		if (creative || damage() > TOUGHNESS) {
			ejectPassengers();
			if (!creative && level().getGameRules().getBoolean(GameRules.RULE_DOENTITYDROPS)) {
				spawnAtLocation(SeasonItems.SLED);
			}
			discard();
		}
		return true;
	}

	@Override
	public ItemStack getPickResult() {
		return new ItemStack(SeasonItems.SLED);
	}

	@Override
	protected MovementEmission getMovementEmission() {
		return MovementEmission.EVENTS;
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
	public float maxUpStep() {
		return 1.0F;
	}

	@Override
	protected double getDefaultGravity() {
		return 0.08;
	}

	@Override
	protected void readAdditionalSaveData(CompoundTag tag) {
		team.clear();
		for (Tag dog : tag.getList("Dogs", Tag.TAG_INT_ARRAY)) {
			if (team.size() < TEAM) {
				team.add(NbtUtils.loadUUID(dog));
			}
		}
	}

	@Override
	protected void addAdditionalSaveData(CompoundTag tag) {
		ListTag dogs = new ListTag();
		for (UUID dog : team) {
			dogs.add(NbtUtils.createUUID(dog));
		}
		tag.put("Dogs", dogs);
	}

	// Riders

	@Override
	public InteractionResult interact(Player player, InteractionHand hand) {
		if (!level().isClientSide) {
			if (harness(player)) {
				return InteractionResult.CONSUME;
			}
			if (player.isSecondaryUseActive() && !team.isEmpty() && player.getItemInHand(hand).isEmpty()) {
				release();
				return InteractionResult.CONSUME;
			}
		}
		if (player.isSecondaryUseActive()) {
			return InteractionResult.PASS;
		}
		if (level().isClientSide) {
			return InteractionResult.SUCCESS;
		}
		return player.startRiding(this) ? InteractionResult.CONSUME : InteractionResult.PASS;
	}

	@Override
	protected boolean canAddPassenger(Entity passenger) {
		return getPassengers().size() < SEATS;
	}

	@Override
	public LivingEntity getControllingPassenger() {
		return getFirstPassenger() instanceof LivingEntity rider ? rider : null;
	}

	@Override
	protected Vec3 getPassengerAttachmentPoint(Entity passenger, EntityDimensions dimensions, float scale) {
		double along = getPassengers().size() < 2 ? -0.1 : getPassengers().indexOf(passenger) == 0 ? 0.3 : -0.5;
		// Seats go up and down with the nose.
		double height = 0.32 - Math.sin(tilt * Mth.DEG_TO_RAD) * along;
		return new Vec3(0.0, height, along).yRot(-getYRot() * Mth.DEG_TO_RAD);
	}

	@Override
	protected void positionRider(Entity passenger, MoveFunction callback) {
		super.positionRider(passenger, callback);
		if (passenger instanceof Player) {
			passenger.setYRot(passenger.getYRot() + turn);
			passenger.setYHeadRot(passenger.getYHeadRot() + turn);
		} else {
			passenger.setYRot(getYRot());
		}
		passenger.setYBodyRot(getYRot());
		float difference = Mth.wrapDegrees(passenger.getYRot() - getYRot());
		float allowed = Mth.clamp(difference, -105.0F, 105.0F);
		passenger.yRotO += allowed - difference;
		passenger.setYRot(passenger.getYRot() + allowed - difference);
		passenger.setYHeadRot(passenger.getYRot());
	}

	@Override
	public void onPassengerTurned(Entity passenger) {
		passenger.setYBodyRot(getYRot());
	}

	/** Snow is soft. Nobody gets hurt by a jump on a sled. */
	@Override
	public boolean causeFallDamage(float distance, float multiplier, DamageSource source) {
		return false;
	}

	// Movement

	@Override
	public void lerpTo(double x, double y, double z, float yRot, float xRot, int steps) {
		lerpX = x;
		lerpY = y;
		lerpZ = z;
		lerpYRot = yRot;
		lerpXRot = xRot;
		lerpSteps = 10;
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

	@Override
	public float lerpTargetXRot() {
		return lerpSteps > 0 ? (float) lerpXRot : getXRot();
	}

	@Override
	public void tick() {
		if (hurtTime() > 0) {
			entityData.set(HURT_TIME, hurtTime() - 1);
		}
		if (damage() > 0.0F) {
			entityData.set(DAMAGE, damage() - 1.0F);
		}
		Vec3 before = position();
		super.tick();
		turn = 0.0F;
		if (isControlledByLocalInstance()) {
			lerpSteps = 0;
			syncPacketPositionCodec(getX(), getY(), getZ());
			glide(getControllingPassenger());
			move(MoverType.SELF, getDeltaMovement());
			if (horizontalCollision) {
				setDeltaMovement(getDeltaMovement().multiply(0.3, 1.0, 0.3));
			}
		} else {
			if (lerpSteps > 0) {
				lerpPositionAndRotationStep(lerpSteps, lerpX, lerpY, lerpZ, lerpYRot, lerpXRot);
				lerpSteps--;
			}
			setDeltaMovement(Vec3.ZERO);
			if (!level().isClientSide) {
				// The server repeats every move of the rider. It only climbs small steps if it knows that the sled stands.
				setOnGround(getY() - groundBelow(getX(), getZ()) < 0.2);
			}
		}
		if (!level().isClientSide) {
			leadTeam();
		}
		checkInsideBlocks();
		tiltWithTheGround();
		if (level().isClientSide) {
			spray(position().subtract(before));
		}
	}

	/** One tick of sliding. */
	private void glide(LivingEntity rider) {
		Vec3 motion = getDeltaMovement();
		Vec3 forward = Vec3.directionFromRotation(0.0F, getYRot());
		double along = motion.x * forward.x + motion.z * forward.z;
		double ground = groundBelow(getX(), getZ());
		boolean grounded = onGround() || getY() - ground < 0.15;
		// On a steep slope of blocks the sled skims over the edges, and the slope still pulls.
		boolean skimming = grounded || getY() - ground < 1.6 && motion.y < 0.1;
		float ease = isInWater() ? 0.85F : grounded ? easeOf(groundState(ground)) : 0.998F;

		double push = 0.0;
		if (rider != null) {
			float steering = -rider.xxa;
			// A fast sled answers slower to the rider's weight.
			turn = (float) (steering * Mth.clamp(4.5 - Math.abs(along) * 1.6, 1.8, 4.5));
			if (along < -0.02) {
				turn = -turn;
			}
			setYRot(getYRot() + turn);
			int dogs = dogs();
			if (dogs > 0 && grounded && rider.zza > 0.0F && along < 0.36 + 0.07 * dogs) {
				// The team pulls: on the flat and even uphill, faster with every wolf.
				push = 0.03 + 0.012 * dogs;
			} else if (grounded && rider.zza > 0.0F && along < 0.28) {
				push = ease > 0.95F ? 0.03 : 0.045;
			} else if (grounded && rider.zza < 0.0F) {
				push = along > 0.05 ? -Math.min(along, 0.035) : along > -0.1 ? -0.015 : 0.0;
			}
			if (skimming && easeOf(groundState(ground)) > 0.95F) {
				push += SLOPE_PULL * slope(forward);
			}
		} else {
			// Nobody on it: the runners dig in.
			ease = Math.min(ease, 0.7F);
		}
		forward = Vec3.directionFromRotation(0.0F, getYRot());
		Vec3 side = new Vec3(-forward.z, 0.0, forward.x);
		double sideways = motion.x * side.x + motion.z * side.z;
		along = Mth.clamp(along * (ease - 0.012 * Math.abs(along)) + push, -0.2, TOP_SPEED);
		// The runners bite into the snow, so the sled swings into the new direction instead of drifting off.
		double bite = grounded ? 0.12 : 0.0;
		along += Math.signum(along) * Math.abs(sideways) * bite * 0.6;
		sideways *= (1.0 - bite) * ease;

		double fall = motion.y - getGravity();
		if (!grounded && getY() - ground < 1.6 && fall < 0.05) {
			// Over the small steps of a slope the sled stays on the snow.
			fall = Math.max(fall - 0.25, ground - getY() - 0.05);
		}
		setDeltaMovement(forward.x * along + side.x * sideways, onGround() && fall < 0.0 ? -0.08 : fall,
				forward.z * along + side.z * sideways);
	}

	/** How easily the sled runs on a block: the share of speed it keeps each tick. */
	static float easeOf(BlockState state) {
		if (state.is(BlockTags.ICE)) {
			return 0.994F;
		}
		if (Snow.isSnow(state) || state.is(Blocks.SNOW_BLOCK) || state.is(Blocks.POWDER_SNOW)) {
			return 0.988F;
		}
		return state.is(SeasonBlocks.MUD_PUDDLE) ? 0.7F : state.is(BlockTags.DIRT) ? 0.86F : 0.78F;
	}

	/** What the runners stand on, where the ground is this high. */
	private BlockState groundState(double ground) {
		// Snow lies a little deeper than it carries, so look just above the ground first.
		BlockState state = level().getBlockState(BlockPos.containing(getX(), ground + 0.1, getZ()));
		return Snow.isSnow(state) || state.is(SeasonBlocks.MUD_PUDDLE) ? state
				: level().getBlockState(BlockPos.containing(getX(), ground - 0.1, getZ()));
	}

	/** Height of the ground at a place a little ahead or behind. */
	private double groundBelow(double x, double z) {
		BlockPos.MutableBlockPos pos = BlockPos.containing(x, getY() + 1.3, z).mutable();
		for (int i = 0; i < 5; i++) {
			VoxelShape shape = level().getBlockState(pos).getCollisionShape(level(), pos);
			if (!shape.isEmpty()) {
				return pos.getY() + shape.max(Direction.Axis.Y);
			}
			pos.move(0, -1, 0);
		}
		return pos.getY() + 1.0;
	}

	/** Positive downhill, 1 for a slope of 45 degrees. */
	private double slope(Vec3 forward) {
		double ahead = groundBelow(getX() + forward.x * 1.8, getZ() + forward.z * 1.8);
		double behind = groundBelow(getX() - forward.x * 1.2, getZ() - forward.z * 1.2);
		return Mth.clamp((behind - ahead) / 3.0, -1.2, 1.2);
	}

	private void tiltWithTheGround() {
		previousTilt = tilt;
		double angle = Math.atan(slope(Vec3.directionFromRotation(0.0F, getYRot()))) * Mth.RAD_TO_DEG;
		tilt += (float) (Mth.clamp(angle, -45.0, 45.0) - tilt) * 0.25F;
	}

	public float tilt(float partialTick) {
		return Mth.lerp(partialTick, previousTilt, tilt);
	}

	/** Blocks per tick, as seen on this side. */
	public double speed() {
		return isControlledByLocalInstance() ? getDeltaMovement().horizontalDistance()
				: Math.sqrt(Mth.square(getX() - xo) + Mth.square(getZ() - zo));
	}

	public boolean isGliding() {
		return speed() > 0.06 && (onGround() || getY() - groundBelow(getX(), getZ()) < 1.2) && easeOf(groundState(groundBelow(getX(), getZ()))) > 0.95F;
	}

	private void spray(Vec3 moved) {
		double speed = moved.horizontalDistance();
		if (speed < 0.25 || !isGliding()) {
			return;
		}
		Vec3 forward = Vec3.directionFromRotation(0.0F, getYRot());
		int count = Mth.ceil(speed * 4.0);
		for (int i = 0; i < count; i++) {
			double side = random.nextBoolean() ? 0.45 : -0.45;
			double back = random.nextDouble() * 1.2 - 0.2;
			double x = getX() - forward.x * back - forward.z * side;
			double z = getZ() - forward.z * back + forward.x * side;
			level().addParticle(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.SNOW_BLOCK.defaultBlockState()), x, getY() + 0.1, z,
					-forward.z * side * 2.0, 1.2 + speed, forward.x * side * 2.0);
			if (random.nextInt(3) == 0) {
				level().addParticle(ParticleTypes.SNOWFLAKE, x, getY() + 0.15, z, -forward.z * side * 0.2, 0.06 * speed + 0.03,
						forward.x * side * 0.2);
			}
		}
	}
}
