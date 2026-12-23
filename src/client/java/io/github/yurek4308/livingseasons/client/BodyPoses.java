package io.github.yurek4308.livingseasons.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import io.github.yurek4308.livingseasons.HammockBlock;
import io.github.yurek4308.livingseasons.HammockBlockEntity;
import io.github.yurek4308.livingseasons.HammockShape;
import io.github.yurek4308.livingseasons.Skis;
import io.github.yurek4308.livingseasons.Naps;
import io.github.yurek4308.livingseasons.SwimRingEntity;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/** How players lie in a hammock and in a swim ring, and how they curl up for a jump into the water. */
public final class BodyPoses {
	/** Height of the hip of a standing player, in blocks. */
	private static final float HIP = 0.704F;
	/** The game moves sleepers this much further than from their feet to their eyes. */
	private static final float BED_SHIFT = 0.1F;
	private static final float LEANING = 0.32F;
	/** Blocks per tick from which on somebody who falls and sneaks curls up. */
	private static final double CURLING = 0.36;

	private BodyPoses() {
	}

	@Nullable
	private static HammockShape shapeBelow(AbstractClientPlayer player) {
		BlockPos first = player.hasPose(Pose.SLEEPING) ? Naps.hammockOf(player) : null;
		return first == null ? null : new HammockShape(HammockBlock.length(player.level().getBlockState(first)), 1.0F);
	}

	/** Lays somebody on the back along the hammock, with the upper body raised a little. */
	public static boolean lay(AbstractClientPlayer player, PoseStack poses, float partialTick, float scale) {
		HammockShape shape = shapeBelow(player);
		if (shape == null) {
			return false;
		}
		BlockPos first = Naps.hammockOf(player);
		BlockState state = player.level().getBlockState(first);
		Direction head = Naps.headOf(player);
		Vec3 shift = HammockBlock.middle(state, first).subtract(player.getPosition(partialTick));
		Direction bed = player.getBedOrientation();
		if (bed != null) {
			// The game has moved the player for a bed already.
			float moved = player.getEyeHeight(Pose.STANDING) - BED_SHIFT;
			shift = shift.add(bed.getStepX() * moved, 0.0, bed.getStepZ() * moved);
		}
		poses.translate(shift.x / scale, shift.y / scale, shift.z / scale);
		poses.mulPose(Axis.YP.rotationDegrees(-head.toYRot()));
		float swing = player.level().getBlockEntity(first) instanceof HammockBlockEntity hammock ? hammock.angle(partialTick) : 0.0F;
		poses.translate(0.0F, HammockShape.TIED, 0.0F);
		poses.mulPose(Axis.ZP.rotationDegrees(head == state.getValue(HammockBlock.FACING) ? swing : -swing));
		poses.translate(0.0F, shape.hip() - HammockShape.TIED, -HammockShape.HIP);
		poses.mulPose(Axis.XP.rotation(Mth.HALF_PI - shape.back()));
		poses.translate(0.0F, -HIP, 0.0F);
		return true;
	}

	/** Somebody in a swim ring leans back, which lifts the legs over the ring. */
	public static boolean lean(AbstractClientPlayer player, PoseStack poses, float bodyYaw) {
		if (!(player.getVehicle() instanceof SwimRingEntity)) {
			return false;
		}
		poses.mulPose(Axis.YP.rotationDegrees(180.0F - bodyYaw));
		poses.translate(0.0F, HIP, 0.0F);
		poses.mulPose(Axis.XP.rotation(LEANING));
		poses.translate(0.0F, -HIP, 0.0F);
		return true;
	}

	/** Places arms, legs and head after the game has done so. */
	public static void pose(PlayerModel<?> model, AbstractClientPlayer player, float headYaw, float headPitch) {
		HammockShape shape = shapeBelow(player);
		if (shape != null) {
			rest(model, shape, headYaw, headPitch, player.isSleeping());
		} else if (player.getVehicle() instanceof SwimRingEntity) {
			lounge(model, player);
		} else if (isCurledUp(player)) {
			curl(model);
		} else if (Skis.wears(player) && player.onGround() && !player.isPassenger() && !player.isInWater()) {
			glide(model);
		} else {
			return;
		}
		model.hat.copyFrom(model.head);
		model.jacket.copyFrom(model.body);
		model.leftSleeve.copyFrom(model.leftArm);
		model.rightSleeve.copyFrom(model.rightArm);
		model.leftPants.copyFrom(model.leftLeg);
		model.rightPants.copyFrom(model.rightLeg);
	}

	/** On skis the feet slide along instead of stepping, so that the skis stay on the snow. */
	private static void glide(PlayerModel<?> model) {
		model.rightLeg.xRot *= 0.25F;
		model.leftLeg.xRot *= 0.25F;
		model.rightLeg.zRot = 0.0F;
		model.leftLeg.zRot = 0.0F;
	}

	/** One hand below the head, the other one on the belly, and the ankles crossed. */
	private static void rest(PlayerModel<?> model, HammockShape shape, float headYaw, float headPitch, boolean asleep) {
		straighten(model);
		float bend = shape.back() + shape.legs();
		model.leftLeg.xRot = -bend;
		model.leftLeg.zRot = -0.03F;
		model.rightLeg.xRot = -bend - 0.2F;
		model.rightLeg.zRot = -0.17F;
		model.rightArm.xRot = -3.35F;
		model.rightArm.zRot = 0.6F;
		model.leftArm.xRot = -0.62F;
		model.leftArm.yRot = 0.6F;
		if (asleep) {
			model.head.xRot = 0.12F;
			model.head.yRot = 0.35F;
			return;
		}
		// Where the eyes look, split into towards the feet, up and to the side of the body.
		float pitch = headPitch * Mth.DEG_TO_RAD;
		float yaw = headYaw * Mth.DEG_TO_RAD;
		float level = Mth.cos(pitch) * Mth.cos(yaw);
		float up = -Mth.sin(pitch);
		float feet = level * Mth.cos(shape.back()) - up * Mth.sin(shape.back());
		float front = level * Mth.sin(shape.back()) + up * Mth.cos(shape.back());
		float side = Mth.cos(pitch) * Mth.sin(yaw);
		model.head.xRot = Mth.clamp((float) Math.asin(Mth.clamp(feet, -1.0F, 1.0F)), -0.25F, 0.75F);
		model.head.yRot = Mth.clamp((float) Mth.atan2(side, Math.max(0.35F, front)), -1.1F, 1.1F);
	}

	/** Arms over the ring, legs apart and the head up. */
	private static void lounge(PlayerModel<?> model, AbstractClientPlayer player) {
		float sway = 0.06F * Mth.sin(player.tickCount * 0.09F);
		model.rightArm.xRot = -0.25F;
		model.leftArm.xRot = -0.25F;
		model.rightArm.yRot = 0.0F;
		model.leftArm.yRot = 0.0F;
		model.rightArm.zRot = 0.85F + sway;
		model.leftArm.zRot = -0.85F + sway;
		model.rightLeg.xRot = -1.43F + sway;
		model.leftLeg.xRot = -1.43F - sway;
		model.rightLeg.yRot = 0.3F;
		model.leftLeg.yRot = -0.3F;
		model.head.xRot += LEANING * 0.8F * Mth.cos(model.head.yRot);
	}

	/** Knees to the chest and arms around them. */
	private static void curl(PlayerModel<?> model) {
		straighten(model);
		model.body.xRot = 0.35F;
		model.leftLeg.xRot = -2.25F;
		model.rightLeg.xRot = -2.25F;
		model.leftLeg.z = -1.0F;
		model.rightLeg.z = -1.0F;
		model.leftLeg.y = 11.0F;
		model.rightLeg.y = 11.0F;
		model.leftArm.xRot = -1.15F;
		model.rightArm.xRot = -1.15F;
		model.leftArm.yRot = 0.4F;
		model.rightArm.yRot = -0.4F;
		model.head.xRot = 0.45F;
		model.head.yRot = 0.0F;
	}

	private static void straighten(PlayerModel<?> model) {
		model.body.setRotation(0.0F, 0.0F, 0.0F);
		model.body.y = 0.0F;
		model.head.setRotation(0.0F, 0.0F, 0.0F);
		model.head.y = 0.0F;
		model.leftArm.setPos(5.0F, 2.0F, 0.0F);
		model.rightArm.setPos(-5.0F, 2.0F, 0.0F);
		model.leftArm.setRotation(0.0F, 0.0F, 0.0F);
		model.rightArm.setRotation(0.0F, 0.0F, 0.0F);
		model.leftLeg.setPos(1.9F, 12.0F, 0.0F);
		model.rightLeg.setPos(-1.9F, 12.0F, 0.0F);
		model.leftLeg.setRotation(0.0F, 0.0F, 0.0F);
		model.rightLeg.setRotation(0.0F, 0.0F, 0.0F);
	}

	private static boolean isCurledUp(AbstractClientPlayer player) {
		return player.isCrouching() && !player.onGround() && !player.isPassenger() && !player.getAbilities().flying && !player.isInWater()
				&& player.yo - player.getY() > CURLING;
	}
}
