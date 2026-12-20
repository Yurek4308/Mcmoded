package io.github.yurek4308.livingseasons.client.mixin;

import io.github.yurek4308.livingseasons.client.Clouds;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Storm clouds are darker. */
@Mixin(ClientLevel.class)
abstract class CloudColorMixin {
	@Inject(method = "getCloudColor", at = @At("RETURN"), cancellable = true)
	private void livingseasons$darkClouds(float partialTick, CallbackInfoReturnable<Vec3> cir) {
		float gloom = Clouds.gloom(partialTick);
		if (gloom > 0.0F) {
			cir.setReturnValue(cir.getReturnValue().scale(1.0 - 0.35 * gloom));
		}
	}
}
