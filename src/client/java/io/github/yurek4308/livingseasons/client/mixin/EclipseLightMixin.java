package io.github.yurek4308.livingseasons.client.mixin;

import io.github.yurek4308.livingseasons.Eclipse;
import io.github.yurek4308.livingseasons.Happening;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** A dark blue sky with stars in the middle of the day. */
@Mixin(ClientLevel.class)
abstract class EclipseLightMixin {
	@Unique
	private static final Vec3 DEEP_BLUE = new Vec3(0.030, 0.045, 0.125);

	@Unique
	private float livingseasons$darkness(float partialTick) {
		ClientLevel level = (ClientLevel) (Object) this;
		return Happening.ECLIPSE.isOn(level) ? Eclipse.darkness(level, partialTick) : 0.0F;
	}

	@Inject(method = "getSkyColor", at = @At("RETURN"), cancellable = true)
	private void livingseasons$darkSky(Vec3 position, float partialTick, CallbackInfoReturnable<Vec3> cir) {
		float darkness = livingseasons$darkness(partialTick);
		if (darkness > 0.0F) {
			cir.setReturnValue(cir.getReturnValue().lerp(DEEP_BLUE, 0.97 * darkness));
		}
	}

	@Inject(method = "getSkyDarken(F)F", at = @At("RETURN"), cancellable = true)
	private void livingseasons$darkLand(float partialTick, CallbackInfoReturnable<Float> cir) {
		float darkness = livingseasons$darkness(partialTick);
		if (darkness > 0.0F) {
			cir.setReturnValue(Mth.lerp(darkness, cir.getReturnValueF(), Math.min(cir.getReturnValueF(), 0.3F)));
		}
	}

	@Inject(method = "getStarBrightness", at = @At("RETURN"), cancellable = true)
	private void livingseasons$starsAtNoon(float partialTick, CallbackInfoReturnable<Float> cir) {
		float darkness = livingseasons$darkness(partialTick);
		if (darkness > 0.5F) {
			cir.setReturnValue(Math.max(cir.getReturnValueF(), (darkness - 0.5F) * 1.1F));
		}
	}

	@Inject(method = "getCloudColor", at = @At("RETURN"), cancellable = true)
	private void livingseasons$darkClouds(float partialTick, CallbackInfoReturnable<Vec3> cir) {
		float darkness = livingseasons$darkness(partialTick);
		if (darkness > 0.0F) {
			Vec3 color = cir.getReturnValue();
			cir.setReturnValue(color.lerp(new Vec3(color.x * 0.13, color.y * 0.14, color.z * 0.22), darkness));
		}
	}
}
