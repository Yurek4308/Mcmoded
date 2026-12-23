package ua.shadowself.mixin;

import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import ua.shadowself.Net;
import ua.shadowself.ShadowData;

/** У формі тіні можна повзти по стінах. */
@Mixin(LivingEntity.class)
public abstract class LivingEntityMixin {
    @Inject(method = "isClimbing", at = @At("RETURN"), cancellable = true)
    private void shadowself$climbWalls(CallbackInfoReturnable<Boolean> cir) {
        if (!cir.getReturnValue() && (Object) this instanceof PlayerEntity p && p.horizontalCollision
                && !p.isSpectator() && (Net.flags(p) & (ShadowData.FORM | ShadowData.PUDDLE)) == ShadowData.FORM) {
            cir.setReturnValue(true);
        }
    }
}
