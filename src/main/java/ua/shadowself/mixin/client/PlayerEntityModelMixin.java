package ua.shadowself.mixin.client;

import net.minecraft.client.model.ModelPart;
import net.minecraft.client.render.entity.model.PlayerEntityModel;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Arm;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ua.shadowself.client.Bones;

/** Предмет у руці гравця йде за передпліччям. */
@Mixin(PlayerEntityModel.class)
public abstract class PlayerEntityModelMixin {
    @Inject(method = "setArmAngle", at = @At("TAIL"))
    private void shadowself$elbow(Arm arm, MatrixStack matrices, CallbackInfo ci) {
        PlayerEntityModel<?> m = (PlayerEntityModel<?>) (Object) this;
        ModelPart part = arm == Arm.LEFT ? m.leftArm : m.rightArm;
        Bones.joint(part, matrices);
    }
}
