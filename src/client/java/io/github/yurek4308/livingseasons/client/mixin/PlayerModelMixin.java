package io.github.yurek4308.livingseasons.client.mixin;

import io.github.yurek4308.livingseasons.client.BodyPoses;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Arms and legs of players who lie in a hammock, sit in a swim ring or jump like a cannonball. */
@Mixin(PlayerModel.class)
abstract class PlayerModelMixin {
	@Inject(method = "setupAnim(Lnet/minecraft/world/entity/LivingEntity;FFFFF)V", at = @At("TAIL"))
	private void livingseasons$pose(LivingEntity entity, float swing, float swingAmount, float age, float headYaw, float headPitch, CallbackInfo info) {
		if (entity instanceof AbstractClientPlayer player) {
			BodyPoses.pose((PlayerModel<?>) (Object) this, player, headYaw, headPitch);
		}
	}
}
