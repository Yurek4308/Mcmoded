package ua.shadowself.mixin.client;

import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import ua.shadowself.client.ShadowPose;

/** Лежачи на землі, гравець лягає так, як каже {@link ShadowPose#root}, а не як плавець. */
@Mixin(LivingEntity.class)
public abstract class LeaningMixin {
    @Inject(method = "getLeaningPitch", at = @At("RETURN"), cancellable = true)
    private void shadowself$lie(float tickDelta, CallbackInfoReturnable<Float> cir) {
        if (cir.getReturnValueF() > 0 && (Object) this instanceof PlayerEntity p && p.getWorld().isClient) cir.setReturnValue(cir.getReturnValueF() * (1 - ShadowPose.own(p.getId(), tickDelta)));
    }
}
