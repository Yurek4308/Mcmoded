package ua.shadowself.mixin.client;

import net.minecraft.client.render.Camera;
import net.minecraft.client.render.WorldRenderer;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ua.shadowself.client.EclipseSky;

/** Чорне сонце лягає поверх звичайного неба. */
@Mixin(WorldRenderer.class)
public class WorldRendererMixin {
    @Inject(method = "renderSky(Lorg/joml/Matrix4f;Lorg/joml/Matrix4f;FLnet/minecraft/client/render/Camera;ZLjava/lang/Runnable;)V", at = @At("TAIL"))
    private void shadowself$eclipse(Matrix4f view, Matrix4f projection, float delta, Camera camera, boolean thick, Runnable fog, CallbackInfo ci) {
        if (!thick) EclipseSky.render(view, delta);
    }
}
