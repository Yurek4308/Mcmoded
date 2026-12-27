package ua.shadowself.mixin.client;

import net.minecraft.client.model.ModelPart;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Arm;
import ua.shadowself.client.Bones;
import net.minecraft.client.render.entity.model.BipedEntityModel;
import net.minecraft.entity.LivingEntity;
import net.minecraft.util.math.MathHelper;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ua.shadowself.client.ShadowPose;

/** Скелет гравця, тіней і боса веде мод, див. {@link ShadowPose}. */
@Mixin(BipedEntityModel.class)
public abstract class BipedEntityModelMixin {
    @Shadow @Final public ModelPart head;
    @Shadow @Final public ModelPart hat;
    @Shadow @Final public ModelPart body;
    @Shadow @Final public ModelPart rightArm;
    @Shadow @Final public ModelPart leftArm;
    @Shadow @Final public ModelPart rightLeg;
    @Shadow @Final public ModelPart leftLeg;

    @Inject(method = "setAngles(Lnet/minecraft/entity/LivingEntity;FFFFF)V", at = @At("HEAD"))
    private void shadowself$straight(LivingEntity e, float limbAngle, float limbDistance, float age, float headYaw, float headPitch, CallbackInfo ci) {
        Bones.upright(body);
        Bones.straighten(rightArm, leftArm, rightLeg, leftLeg);
    }

    /** Предмет у руці йде за передпліччям. */
    @Inject(method = "setArmAngle", at = @At("TAIL"))
    private void shadowself$elbow(Arm arm, MatrixStack matrices, CallbackInfo ci) {
        Bones.joint(arm == Arm.LEFT ? leftArm : rightArm, matrices);
    }

    @Inject(method = "setAngles(Lnet/minecraft/entity/LivingEntity;FFFFF)V", at = @At("TAIL"))
    private void shadowself$pose(LivingEntity e, float limbAngle, float limbDistance, float age, float headYaw, float headPitch, CallbackInfo ci) {
        if (ShadowPose.tracks(e)) ShadowPose.apply((BipedEntityModel<?>) (Object) this, e, age, MathHelper.clamp(age - e.age, 0, 1));
    }
}
