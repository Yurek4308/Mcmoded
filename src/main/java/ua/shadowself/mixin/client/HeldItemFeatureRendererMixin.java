package ua.shadowself.mixin.client;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.feature.HeldItemFeatureRenderer;
import net.minecraft.client.render.model.json.ModelTransformationMode;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.LivingEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Arm;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ua.shadowself.ShadowWeaponItem;
import ua.shadowself.client.ShadowPose;
import ua.shadowself.client.Stumps;
import ua.shadowself.client.WeaponRenderer;

/** Лезо повертається в кисті за ударом і лишає слід там, де справді пройшло. */
@Mixin(HeldItemFeatureRenderer.class)
public abstract class HeldItemFeatureRendererMixin {
    @Unique
    private static float shadowself$delta() {
        return MinecraftClient.getInstance().getRenderTickCounter().getTickDelta(false);
    }

    @Inject(method = "renderItem", at = @At("HEAD"), cancellable = true)
    private void shadowself$trail(LivingEntity e, ItemStack stack, ModelTransformationMode mode, Arm arm, MatrixStack matrices, VertexConsumerProvider buffers, int light, CallbackInfo ci) {
        if (Stumps.armless(e, arm)) { // тримати нічим
            ci.cancel();
            return;
        }
        if (stack.getItem() instanceof ShadowWeaponItem w && ShadowPose.tracks(e)) ShadowPose.trail(e, w.weapon, arm, matrices, buffers, light, shadowself$delta());
    }

    @Inject(method = "renderItem", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/render/item/HeldItemRenderer;renderItem(Lnet/minecraft/entity/LivingEntity;Lnet/minecraft/item/ItemStack;Lnet/minecraft/client/render/model/json/ModelTransformationMode;ZLnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/VertexConsumerProvider;I)V"))
    private void shadowself$wrist(LivingEntity e, ItemStack stack, ModelTransformationMode mode, Arm arm, MatrixStack matrices, VertexConsumerProvider buffers, int light, CallbackInfo ci) {
        if (stack.getItem() instanceof ShadowWeaponItem w && ShadowPose.tracks(e)) {
            WeaponRenderer.hold(e);
            ShadowPose.wrist(e, w.weapon, arm, matrices, shadowself$delta());
        }
    }
}
