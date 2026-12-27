package ua.shadowself.mixin.client;

import net.minecraft.client.model.ModelPart;
import net.minecraft.client.render.entity.model.IllagerEntityModel;
import net.minecraft.entity.mob.IllagerEntity;
import net.minecraft.util.math.MathHelper;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ua.shadowself.Limbs;
import ua.shadowself.client.Stumps;

/** Розбійник без руки вже не схрестить їх на грудях, а без ніг повзе на них. */
@Mixin(IllagerEntityModel.class)
public abstract class IllagerEntityModelMixin {
    @Shadow
    @Final
    private ModelPart arms;
    @Shadow
    @Final
    private ModelPart leftArm;
    @Shadow
    @Final
    private ModelPart rightArm;

    @Inject(method = "setAngles(Lnet/minecraft/entity/mob/IllagerEntity;FFFFF)V", at = @At("TAIL"))
    private void shadowself$uncross(IllagerEntity e, float limb, float speed, float age, float headYaw, float headPitch, CallbackInfo ci) {
        int lost = Limbs.mask(e);
        boolean crawls = Limbs.crawls(e);
        if ((lost & Limbs.ARMS) == 0 && !crawls) return;
        arms.visible = false;
        leftArm.visible = rightArm.visible = true;
        if (!crawls) return;
        float p = MathHelper.sin(limb * 0.6662f) * 0.55f * Math.min(1, speed * 1.5f);
        Stumps.reach(rightArm, -2.65f + p, 0.22f);
        Stumps.reach(leftArm, -2.65f - p, -0.22f);
    }
}
