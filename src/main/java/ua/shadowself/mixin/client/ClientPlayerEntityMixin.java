package ua.shadowself.mixin.client;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.client.network.ClientPlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ua.shadowself.client.Movement;
import ua.shadowself.ShadowWeaponItem;

/** Накопичувати удар і натягувати тіньовий лук можна на бігу: гра не сповільнює крок. */
@Mixin(ClientPlayerEntity.class)
public abstract class ClientPlayerEntityMixin {
    /** Клавіші вже прочитано, а тіло ще не рушило: тут перекат, ривок і підкат беруть його собі. */
    @Inject(method = "tickMovement", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/network/AbstractClientPlayerEntity;tickMovement()V"))
    private void shadowself$steer(CallbackInfo ci) {
        Movement.steer((ClientPlayerEntity) (Object) this);
    }

    @ModifyExpressionValue(method = "tickMovement", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/network/ClientPlayerEntity;isUsingItem()Z"))
    private boolean shadowself$fullSpeed(boolean using) {
        ClientPlayerEntity p = (ClientPlayerEntity) (Object) this;
        return using && !(p.getActiveItem().getItem() instanceof ShadowWeaponItem);
    }
}
