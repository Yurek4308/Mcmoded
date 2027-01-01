package ua.shadowself.mixin.client;

import net.minecraft.client.world.ClientWorld;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import ua.shadowself.Eclipse;
import ua.shadowself.client.EclipseSky;

/** Під час затемнення темніє все: небо, хмари й саме світло, а зорі видно вдень. */
@Mixin(ClientWorld.class)
public class ClientWorldMixin {
    @Inject(method = "getSkyBrightness", at = @At("RETURN"), cancellable = true)
    private void shadowself$light(float delta, CallbackInfoReturnable<Float> cir) {
        float k = Eclipse.depth((ClientWorld) (Object) this, delta);
        if (k > 0) cir.setReturnValue(Math.min(cir.getReturnValueF(), MathHelper.lerp(k, cir.getReturnValueF(), 0.3f)));
    }

    @Inject(method = "getSkyColor", at = @At("RETURN"), cancellable = true)
    private void shadowself$sky(Vec3d at, float delta, CallbackInfoReturnable<Vec3d> cir) {
        float k = Eclipse.depth((ClientWorld) (Object) this, delta);
        if (k > 0) cir.setReturnValue(EclipseSky.dim(cir.getReturnValue(), k, 0x140A33));
        cir.setReturnValue(ua.shadowself.client.Heavens.tone((ClientWorld) (Object) this, cir.getReturnValue(), delta, 0));
    }

    @Inject(method = "getCloudsColor", at = @At("RETURN"), cancellable = true)
    private void shadowself$clouds(float delta, CallbackInfoReturnable<Vec3d> cir) {
        float k = Eclipse.depth((ClientWorld) (Object) this, delta);
        if (k > 0) cir.setReturnValue(EclipseSky.dim(cir.getReturnValue(), k, 0x3A2450));
        cir.setReturnValue(ua.shadowself.client.Heavens.tone((ClientWorld) (Object) this, cir.getReturnValue(), delta, 1));
    }

    @Inject(method = "method_23787", at = @At("RETURN"), cancellable = true)
    private void shadowself$stars(float delta, CallbackInfoReturnable<Float> cir) {
        float k = Eclipse.depth((ClientWorld) (Object) this, delta);
        if (k > 0) cir.setReturnValue(Math.max(cir.getReturnValueF(), 0.5f * k * k));
    }
}
