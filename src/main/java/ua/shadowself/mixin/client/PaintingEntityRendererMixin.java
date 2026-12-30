package ua.shadowself.mixin.client;

import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.PaintingEntityRenderer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.decoration.painting.PaintingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ua.shadowself.client.Easel;

/** У пройденій картині лишається крихітна тінь. */
@Mixin(PaintingEntityRenderer.class)
public abstract class PaintingEntityRendererMixin {
    @Inject(method = "render(Lnet/minecraft/entity/decoration/painting/PaintingEntity;FFLnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/VertexConsumerProvider;I)V", at = @At("TAIL"))
    private void shadowself$trace(PaintingEntity e, float yaw, float delta, MatrixStack matrices, VertexConsumerProvider buffers, int light, CallbackInfo ci) {
        Easel.trace(e, delta, matrices, buffers, light);
    }
}
