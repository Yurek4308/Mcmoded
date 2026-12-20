package io.github.yurek4308.livingseasons.client.mixin;

import io.github.yurek4308.livingseasons.client.Clouds;
import net.minecraft.client.renderer.DimensionSpecialEffects;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Storm clouds hang lower. */
@Mixin(DimensionSpecialEffects.class)
abstract class CloudHeightMixin {
	@Inject(method = "getCloudHeight", at = @At("RETURN"), cancellable = true)
	private void livingseasons$lowClouds(CallbackInfoReturnable<Float> cir) {
		if ((Object) this instanceof DimensionSpecialEffects.OverworldEffects) {
			cir.setReturnValue(cir.getReturnValueF() - 34.0F * Clouds.gloom(1.0F));
		}
	}
}
