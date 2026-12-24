package ua.shadowself.mixin.client;

import net.minecraft.client.model.ModelPart;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Arm;
import ua.shadowself.client.Bones;
import net.minecraft.client.render.entity.model.BipedEntityModel;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.math.MathHelper;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ua.shadowself.ShadowData;
import ua.shadowself.client.ShadowAnim;
import ua.shadowself.client.ShadowPose;

/** Поза лотоса: схрещені ноги, руки на колінах, голова трохи схилена. */
@Mixin(BipedEntityModel.class)
public abstract class BipedEntityModelMixin {
    @Shadow @Final public ModelPart head;
    @Shadow @Final public ModelPart hat;
    @Shadow @Final public ModelPart rightArm;
    @Shadow @Final public ModelPart leftArm;
    @Shadow @Final public ModelPart rightLeg;
    @Shadow @Final public ModelPart leftLeg;

    @Inject(method = "setAngles(Lnet/minecraft/entity/LivingEntity;FFFFF)V", at = @At("HEAD"))
    private void shadowself$straight(LivingEntity e, float limbAngle, float limbDistance, float age, float headYaw, float headPitch, CallbackInfo ci) {
        Bones.straighten(rightArm, leftArm, rightLeg, leftLeg);
    }

    /** Предмет у руці йде за передпліччям. */
    @Inject(method = "setArmAngle", at = @At("TAIL"))
    private void shadowself$elbow(Arm arm, MatrixStack matrices, CallbackInfo ci) {
        Bones.joint(arm == Arm.LEFT ? leftArm : rightArm, matrices);
    }

    @Inject(method = "setAngles(Lnet/minecraft/entity/LivingEntity;FFFFF)V", at = @At("TAIL"))
    private void shadowself$lotus(LivingEntity e, float limbAngle, float limbDistance, float age, float headYaw, float headPitch, CallbackInfo ci) {
        if (ShadowPose.tracks(e)) ShadowPose.apply((BipedEntityModel<?>) (Object) this, e, age, MathHelper.clamp(age - e.age, 0, 1));
        if (!(e instanceof PlayerEntity)) return;
        float k = ShadowAnim.get(e.getId(), ShadowData.MEDITATE, 1);
        if (k <= 0) return;
        Bones.straighten(rightArm, leftArm, rightLeg, leftLeg);
        float breath = MathHelper.sin(age * 0.07f) * 0.04f;
        shadowself$pose(rightLeg, k, -1.5f, -0.82f, 0.06f);
        shadowself$pose(leftLeg, k, -1.34f, 0.82f, -0.06f);
        shadowself$pose(rightArm, k, -0.62f + breath, 0.12f, 0.3f + breath);
        shadowself$pose(leftArm, k, -0.62f + breath, -0.12f, -0.3f - breath);
        head.pitch = MathHelper.lerp(k, head.pitch, 0.28f + breath);
        head.yaw *= 1 - k;
        hat.copyTransform(head);
    }

    @org.spongepowered.asm.mixin.Unique
    private static void shadowself$pose(ModelPart part, float k, float pitch, float yaw, float roll) {
        part.pitch = MathHelper.lerp(k, part.pitch, pitch);
        part.yaw = MathHelper.lerp(k, part.yaw, yaw);
        part.roll = MathHelper.lerp(k, part.roll, roll);
    }
}
