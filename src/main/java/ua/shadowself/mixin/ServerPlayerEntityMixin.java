package ua.shadowself.mixin;

import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Hand;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ua.shadowself.ShadowWeaponItem;

/** Кожен замах зброєю з тіні - це дуга, а не точка під прицілом. */
@Mixin(ServerPlayerEntity.class)
public abstract class ServerPlayerEntityMixin {
    @Inject(method = "swingHand", at = @At("HEAD"))
    private void shadowself$arc(Hand hand, CallbackInfo ci) {
        if (hand == Hand.MAIN_HAND) ShadowWeaponItem.swung((ServerPlayerEntity) (Object) this);
    }
}
