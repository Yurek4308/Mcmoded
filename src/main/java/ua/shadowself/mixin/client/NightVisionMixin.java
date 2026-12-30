package ua.shadowself.mixin.client;

import net.minecraft.client.render.GameRenderer;
import net.minecraft.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import ua.shadowself.client.NightEyes;

/** Очі тіні розплющуються, а не вмикаються лампочкою. */
@Mixin(GameRenderer.class)
public abstract class NightVisionMixin {
    @Inject(method = "getNightVisionStrength", at = @At("RETURN"), cancellable = true)
    private static void shadowself$open(LivingEntity e, float delta, CallbackInfoReturnable<Float> cir) {
        cir.setReturnValue(NightEyes.strength(e, delta, cir.getReturnValue()));
    }
}
