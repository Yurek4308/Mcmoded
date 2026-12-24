package ua.shadowself.mixin.client;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.client.network.ClientPlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import ua.shadowself.ShadowWeaponItem;

/** Накопичувати удар і натягувати тіньовий лук можна на бігу: гра не сповільнює крок. */
@Mixin(ClientPlayerEntity.class)
public abstract class ClientPlayerEntityMixin {
    @ModifyExpressionValue(method = "tickMovement", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/network/ClientPlayerEntity;isUsingItem()Z"))
    private boolean shadowself$fullSpeed(boolean using) {
        ClientPlayerEntity p = (ClientPlayerEntity) (Object) this;
        return using && !(p.getActiveItem().getItem() instanceof ShadowWeaponItem);
    }
}
