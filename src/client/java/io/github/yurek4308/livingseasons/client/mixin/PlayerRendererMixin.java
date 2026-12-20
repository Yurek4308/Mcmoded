package io.github.yurek4308.livingseasons.client.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import io.github.yurek4308.livingseasons.client.ClothesLayer;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Mittens on one's own hands. */
@Mixin(PlayerRenderer.class)
abstract class PlayerRendererMixin extends LivingEntityRenderer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> {
	private PlayerRendererMixin(EntityRendererProvider.Context context, PlayerModel<AbstractClientPlayer> model, float shadow) {
		super(context, model, shadow);
	}

	@Inject(method = "renderRightHand", at = @At("TAIL"))
	private void livingseasons$rightMitten(PoseStack poses, MultiBufferSource buffers, int light, AbstractClientPlayer player, CallbackInfo info) {
		ClothesLayer.renderHand(poses, buffers, light, player, getModel().rightArm, true);
	}

	@Inject(method = "renderLeftHand", at = @At("TAIL"))
	private void livingseasons$leftMitten(PoseStack poses, MultiBufferSource buffers, int light, AbstractClientPlayer player, CallbackInfo info) {
		ClothesLayer.renderHand(poses, buffers, light, player, getModel().leftArm, false);
	}
}
