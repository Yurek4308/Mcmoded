package ua.shadowself.mixin.client;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.item.HeldItemRenderer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Arm;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ua.shadowself.Net;
import ua.shadowself.ShadowData;
import ua.shadowself.ShadowEntity;
import ua.shadowself.ShadowWeaponItem;
import ua.shadowself.client.ShadowArms;
import ua.shadowself.client.ShadowPose;

/** Очима тіні власних рук не видно, а у воді замість них рідкі руки. */
@Mixin(HeldItemRenderer.class)
public abstract class HeldItemRendererMixin {
    @Inject(method = "renderItem(FLnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/VertexConsumerProvider$Immediate;Lnet/minecraft/client/network/ClientPlayerEntity;I)V",
            at = @At("HEAD"), cancellable = true)
    private void shadowself$hands(float tickDelta, MatrixStack matrices, VertexConsumerProvider.Immediate buffers, ClientPlayerEntity player, int light, CallbackInfo ci) {
        if (MinecraftClient.getInstance().getCameraEntity() instanceof ShadowEntity || (Net.flags(player) & ShadowData.PUDDLE) != 0) {
            ci.cancel();
        } else if (ShadowArms.render(tickDelta, matrices, buffers, player, light)) {
            buffers.draw();
            ci.cancel();
        }
    }

    @Inject(method = "applySwingOffset", at = @At("HEAD"), cancellable = true)
    private void shadowself$swing(MatrixStack matrices, Arm arm, float swing, CallbackInfo ci) {
        ClientPlayerEntity p = MinecraftClient.getInstance().player;
        if (p == null || arm != p.getMainArm() || !(p.getMainHandStack().getItem() instanceof ShadowWeaponItem w)) return;
        ShadowArms.swing(matrices, arm, swing, ShadowPose.chain(p.getId()), w.weapon);
        ci.cancel();
    }
}
