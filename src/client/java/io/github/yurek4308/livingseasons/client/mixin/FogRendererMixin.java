package io.github.yurek4308.livingseasons.client.mixin;

import com.mojang.blaze3d.systems.RenderSystem;
import io.github.yurek4308.livingseasons.client.ClientWeather;
import net.minecraft.client.Camera;
import net.minecraft.client.renderer.FogRenderer;
import net.minecraft.util.Mth;
import net.minecraft.world.level.material.FogType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Driving snow, mist and heavy rain close in on the view. */
@Mixin(FogRenderer.class)
abstract class FogRendererMixin {
	@Inject(method = "setupFog", at = @At("TAIL"))
	private static void livingseasons$weatherFog(Camera camera, FogRenderer.FogMode mode, float farPlane,
			boolean thick, float partialTick, CallbackInfo ci) {
		float strength = ClientWeather.fog(partialTick);
		if (strength > 0.0F && camera.getFluidInCamera() == FogType.NONE) {
			RenderSystem.setShaderFogStart(Mth.lerp(strength, RenderSystem.getShaderFogStart(), 2.0F));
			RenderSystem.setShaderFogEnd(Mth.lerp(strength, RenderSystem.getShaderFogEnd(), ClientWeather.fogDistance()));
		}
	}
}
