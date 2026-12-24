package ua.shadowself.mixin;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Hand;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ua.shadowself.ShadowWeapon;
import ua.shadowself.ShadowWeaponItem;

/** Кожен замах зброєю з тіні - це дуга, а не точка під прицілом. */
@Mixin(ServerPlayerEntity.class)
public abstract class ServerPlayerEntityMixin {
    @Inject(method = "swingHand", at = @At("HEAD"))
    private void shadowself$arc(Hand hand, CallbackInfo ci) {
        if (hand == Hand.MAIN_HAND) ShadowWeaponItem.swung((ServerPlayerEntity) (Object) this);
    }

    /**
     * Гра вважає, що замах іде слідом за влучанням, і скидає силу удару. У нас навпаки: спершу замах, а влучання
     * за кілька тіків, тож без цього кожен удар бив би втричі слабше. Саме влучання силу скидає як завжди.
     */
    @WrapWithCondition(method = "swingHand", at = @At(value = "INVOKE", target = "Lnet/minecraft/server/network/ServerPlayerEntity;resetLastAttackedTicks()V"))
    private boolean shadowself$keepStrength(ServerPlayerEntity p, Hand hand) {
        return hand != Hand.MAIN_HAND || !(p.getMainHandStack().getItem() instanceof ShadowWeaponItem w) || w.weapon == ShadowWeapon.BOW;
    }
}
