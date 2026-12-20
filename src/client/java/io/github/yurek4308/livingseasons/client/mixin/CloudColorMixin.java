package io.github.yurek4308.livingseasons.client.mixin;

import io.github.yurek4308.livingseasons.client.Clouds;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Storm clouds are darker. */
@Mixin(ClientLevel.class)
abstract class CloudColorMixin {
	/** A little lighter than the sky behind, so that one can see them drift. */
	@Unique
	private static final Vec3 STORM = new Vec3(0.42, 0.44, 0.50);

	@Inject(method = "getCloudColor", at = @At("RETURN"), cancellable = true)
	private void livingseasons$darkClouds(float partialTick, CallbackInfoReturnable<Vec3> cir) {
		float gloom = Clouds.gloom(partialTick);
		if (gloom > 0.0F) {
			float sun = Mth.clamp(Mth.cos(((ClientLevel) (Object) this).getTimeOfDay(partialTick) * Mth.TWO_PI) * 2.0F + 0.5F, 0.0F, 1.0F);
			cir.setReturnValue(cir.getReturnValue().lerp(STORM.scale(0.08 + 0.92 * sun), gloom));
		}
	}
}
