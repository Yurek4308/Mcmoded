package ua.shadowself.mixin.client;

import net.minecraft.client.render.block.entity.SignBlockEntityRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ua.shadowself.client.Erase;

/** І таблички порожні. */
@Mixin(SignBlockEntityRenderer.class)
public abstract class SignLabelMixin {
    @Inject(method = "renderText", at = @At("HEAD"), cancellable = true)
    private void shadowself$nameless(CallbackInfo ci) {
        if (Erase.hides()) ci.cancel();
    }
}
