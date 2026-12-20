package io.github.yurek4308.livingseasons;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Holds somebody who lies in a hammock and is still awake, so that they can look around and get up by sneaking. It
 * cannot be seen, looks towards the feet, and goes as soon as nobody needs it.
 */
public final class HammockSeat extends Entity {
	/** From the hip to the eyes, along the body. */
	private static final float TO_EYES = 0.95F;
	/** The eyes of somebody who lies are this far above their place. */
	private static final float EYE_HEIGHT = 0.2F;
	private static final float MOST_TURN = 110.0F;

	/** The player has been told why there is no sleep tonight. */
	boolean told;

	public HammockSeat(EntityType<? extends HammockSeat> type, Level level) {
		super(type, level);
		noPhysics = true;
	}

	/** Where the head is. */
	public Direction head() {
		return Direction.fromYRot(getYRot()).getOpposite();
	}

	@Override
	public void tick() {
		if (level().isClientSide) {
			return;
		}
		BlockState state = level().getBlockState(blockPosition());
		if (!(state.getBlock() instanceof HammockBlock) || getPassengers().isEmpty()) {
			ejectPassengers();
			discard();
		} else if (getFirstPassenger() instanceof ServerPlayer player) {
			Naps.rest(this, player, state);
		}
	}

	@Override
	protected void positionRider(Entity passenger, MoveFunction callback) {
		BlockState state = level().getBlockState(blockPosition());
		if (!(state.getBlock() instanceof HammockBlock)) {
			super.positionRider(passenger, callback);
			return;
		}
		HammockShape shape = new HammockShape(HammockBlock.length(state), 1.0F);
		Vec3 middle = HammockBlock.middle(state, blockPosition());
		Direction head = head();
		double along = Math.cos(shape.back()) * TO_EYES - HammockShape.HIP;
		double eyes = shape.hip() + Math.sin(shape.back()) * TO_EYES + 0.2;
		callback.accept(passenger, middle.x + head.getStepX() * along, middle.y + eyes - EYE_HEIGHT, middle.z + head.getStepZ() * along);
		turn(passenger);
	}

	@Override
	public void onPassengerTurned(Entity passenger) {
		turn(passenger);
	}

	/** Nobody can turn the head right round. */
	private void turn(Entity passenger) {
		passenger.setYBodyRot(getYRot());
		float difference = Mth.wrapDegrees(passenger.getYRot() - getYRot());
		float allowed = Mth.clamp(difference, -MOST_TURN, MOST_TURN);
		passenger.yRotO += allowed - difference;
		passenger.setYRot(passenger.getYRot() + allowed - difference);
		passenger.setYHeadRot(passenger.getYRot());
	}

	@Override
	public Vec3 getDismountLocationForPassenger(LivingEntity passenger) {
		BlockState state = level().getBlockState(blockPosition());
		Vec3 middle = state.getBlock() instanceof HammockBlock ? HammockBlock.middle(state, blockPosition()) : position();
		return beside(passenger, middle, head());
	}

	/** A place to stand next to the hammock, or below it if there is none. */
	static Vec3 beside(LivingEntity who, Vec3 middle, Direction head) {
		for (Direction side : new Direction[] {head.getClockWise(), head.getCounterClockWise()}) {
			for (int down = 0; down <= 2; down++) {
				Vec3 spot = middle.add(side.getStepX() * 0.9, -down, side.getStepZ() * 0.9);
				BlockPos pos = BlockPos.containing(spot);
				double floor = who.level().getBlockFloorHeight(pos);
				Vec3 feet = new Vec3(spot.x, pos.getY() + floor, spot.z);
				AABB body = who.getDimensions(Pose.STANDING).makeBoundingBox(feet);
				if (floor > Double.NEGATIVE_INFINITY && floor <= 1.0 && who.level().noCollision(who, body)) {
					return feet;
				}
			}
		}
		return middle;
	}

	@Override
	public boolean hurt(DamageSource source, float amount) {
		return false;
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
	}

	@Override
	protected void readAdditionalSaveData(CompoundTag tag) {
	}

	@Override
	protected void addAdditionalSaveData(CompoundTag tag) {
	}
}
