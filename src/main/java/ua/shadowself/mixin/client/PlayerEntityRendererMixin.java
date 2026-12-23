package ua.shadowself.mixin.client;

import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.PlayerEntityRenderer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.Vec3d;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import ua.shadowself.ShadowData;
import ua.shadowself.client.ShadowAnim;
import ua.shadowself.client.ShadowGearFeature;
import ua.shadowself.client.ShadowPuddle;

/** У медитації гравець парить над калюжею тіні. */
@Mixin(PlayerEntityRenderer.class)
public abstract class PlayerEntityRendererMixin {
    @Inject(method = "render(Lnet/minecraft/client/network/AbstractClientPlayerEntity;FFLnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/VertexConsumerProvider;I)V",
            at = @At("HEAD"), cancellable = true)
    private void shadowself$puddle(AbstractClientPlayerEntity player, float yaw, float tickDelta, MatrixStack matrices, VertexConsumerProvider buffers, int light, CallbackInfo ci) {
        if (ShadowPuddle.render(player, tickDelta, matrices, buffers, light)) ci.cancel();
    }

    @Inject(method = "getPositionOffset(Lnet/minecraft/client/network/AbstractClientPlayerEntity;F)Lnet/minecraft/util/math/Vec3d;", at = @At("RETURN"), cancellable = true)
    private void shadowself$hover(AbstractClientPlayerEntity player, float tickDelta, CallbackInfoReturnable<Vec3d> cir) {
        float k = ShadowAnim.get(player.getId(), ShadowData.MEDITATE, tickDelta);
        if (k > 0) cir.setReturnValue(cir.getReturnValue().add(0, k * ShadowGearFeature.meditationOffset(player.age + tickDelta), 0));
    }
}
