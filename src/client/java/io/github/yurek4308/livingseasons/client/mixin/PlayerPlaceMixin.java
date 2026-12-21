package io.github.yurek4308.livingseasons.client.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import io.github.yurek4308.livingseasons.client.BodyPoses;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Lays players down in hammocks, and lets them lean back in swim rings. */
@Mixin(PlayerRenderer.class)
abstract class PlayerPlaceMixin {
	@Inject(method = "setupRotations(Lnet/minecraft/client/player/AbstractClientPlayer;Lcom/mojang/blaze3d/vertex/PoseStack;FFFF)V", at = @At("HEAD"), cancellable = true)
	private void livingseasons$lie(AbstractClientPlayer player, PoseStack poses, float age, float bodyYaw, float partialTick, float scale, CallbackInfo info) {
		if (BodyPoses.lay(player, poses, partialTick, scale) || BodyPoses.lean(player, poses, bodyYaw)) {
			info.cancel();
		}
	}
}
