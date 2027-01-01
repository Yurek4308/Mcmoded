package ua.shadowself.mixin.client;

import net.minecraft.client.render.Camera;
import net.minecraft.client.render.WorldRenderer;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.entity.Entity;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import ua.shadowself.Still;
import ua.shadowself.client.EclipseSky;
import ua.shadowself.client.Halt;

/** Чорне сонце лягає поверх звичайного неба. */
@Mixin(WorldRenderer.class)
public class WorldRendererMixin {
    @Inject(method = "renderSky(Lorg/joml/Matrix4f;Lorg/joml/Matrix4f;FLnet/minecraft/client/render/Camera;ZLjava/lang/Runnable;)V", at = @At("TAIL"))
    private void shadowself$eclipse(Matrix4f view, Matrix4f projection, float delta, Camera camera, boolean thick, Runnable fog, CallbackInfo ci) {
        if (thick) return;
        EclipseSky.render(view, delta);
        ua.shadowself.client.Heavens.sky(view, delta);
    }

    /** Зупинена мить: дощ не падає, хмари не пливуть. */
    @Inject(method = "tick", at = @At("HEAD"), cancellable = true)
    private void shadowself$still(CallbackInfo ci) {
        if (Halt.on()) ci.cancel();
    }

    @ModifyVariable(method = "renderWeather", at = @At("HEAD"), argsOnly = true)
    private float shadowself$rain(float delta) {
        return Halt.on() ? 1 : delta;
    }

    @ModifyVariable(method = "renderEntity", at = @At("HEAD"), argsOnly = true)
    private float shadowself$frozen(float delta, @Local(argsOnly = true) Entity e) {
        return Still.seen != null && Still.holds(e) ? 1 : delta;
    }
}
