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
import ua.shadowself.client.ShadowPose;
import ua.shadowself.client.Pools;
import ua.shadowself.client.ShadowPuddle;

/** У медитації гравець парить над калюжею тіні. */
@Mixin(PlayerEntityRenderer.class)
public abstract class PlayerEntityRendererMixin {
    @Inject(method = "render(Lnet/minecraft/client/network/AbstractClientPlayerEntity;FFLnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/VertexConsumerProvider;I)V",
            at = @At("HEAD"), cancellable = true)
    private void shadowself$puddle(AbstractClientPlayerEntity player, float yaw, float tickDelta, MatrixStack matrices, VertexConsumerProvider buffers, int light, CallbackInfo ci) {
        if ((ua.shadowself.Net.flags(player) & ShadowData.INSIDE) != 0) ci.cancel(); // він зараз у картині
        else if (ua.shadowself.client.Mask.render(player, tickDelta, matrices, buffers, light)) ci.cancel();
        else if (ShadowPuddle.render(player, tickDelta, matrices, buffers, light)) ci.cancel();
        else Pools.player(player, tickDelta, matrices, buffers, light);
    }

    @Inject(method = "setupTransforms(Lnet/minecraft/client/network/AbstractClientPlayerEntity;Lnet/minecraft/client/util/math/MatrixStack;FFFF)V", at = @At("TAIL"))
    private void shadowself$lean(AbstractClientPlayerEntity player, MatrixStack matrices, float age, float bodyYaw, float tickDelta, float scale, CallbackInfo ci) {
        if (!player.isSwimming() && !player.isFallFlying() && !player.isSleeping()) ShadowPose.root(player, matrices, tickDelta);
    }

    /** Перед калюжею тіло осідає й розпливається, а назад виростає з неї. */
    @Inject(method = "scale(Lnet/minecraft/client/network/AbstractClientPlayerEntity;Lnet/minecraft/client/util/math/MatrixStack;F)V", at = @At("TAIL"))
    private void shadowself$melt(AbstractClientPlayerEntity player, MatrixStack matrices, float tickDelta, CallbackInfo ci) {
        float k = ShadowAnim.get(player.getId(), ShadowData.PUDDLE, tickDelta) / 0.35f;
        if (k > 0) matrices.scale(1 + 0.75f * k, 1 - 0.86f * Math.min(1, k), 1 + 0.75f * k);
    }

    @Inject(method = "getPositionOffset(Lnet/minecraft/client/network/AbstractClientPlayerEntity;F)Lnet/minecraft/util/math/Vec3d;", at = @At("RETURN"), cancellable = true)
    private void shadowself$hover(AbstractClientPlayerEntity player, float tickDelta, CallbackInfoReturnable<Vec3d> cir) {
        // Гра опускає присілого гравця цілком, а в нас сідає саме тіло на зігнутих колінах; калюжа ж мусить лежати на землі, а не під нею
        if (player.isInSneakingPose()) cir.setReturnValue(cir.getReturnValue().multiply(1, ShadowAnim.get(player.getId(), ShadowData.PUDDLE, tickDelta) > 0 ? 0 : 1 - ShadowPose.own(player.getId(), tickDelta), 1));
        float k = ShadowAnim.get(player.getId(), ShadowData.MEDITATE, tickDelta);
        if (k > 0) cir.setReturnValue(cir.getReturnValue().add(0, k * ShadowGearFeature.meditationOffset(player.age + tickDelta), 0));
    }
}
