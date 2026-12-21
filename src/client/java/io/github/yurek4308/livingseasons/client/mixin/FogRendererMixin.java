package io.github.yurek4308.livingseasons.client.mixin;

import com.mojang.blaze3d.systems.RenderSystem;
import io.github.yurek4308.livingseasons.client.ClientWeather;
import io.github.yurek4308.livingseasons.client.MistView;
import net.minecraft.client.Camera;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.FogRenderer;
import net.minecraft.util.Mth;
import net.minecraft.world.level.material.FogType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Driving snow, mist, heavy rain and sand close in on the view. */
@Mixin(FogRenderer.class)
abstract class FogRendererMixin {
	@Shadow
	private static float fogRed;
	@Shadow
	private static float fogGreen;
	@Shadow
	private static float fogBlue;

	@Inject(method = "setupFog", at = @At("TAIL"))
	private static void livingseasons$weatherFog(Camera camera, FogRenderer.FogMode mode, float farPlane,
			boolean thick, float partialTick, CallbackInfo ci) {
		float strength = ClientWeather.fog(partialTick);
		if (strength > 0.0F && camera.getFluidInCamera() == FogType.NONE) {
			RenderSystem.setShaderFogStart(Mth.lerp(strength, RenderSystem.getShaderFogStart(), 2.0F));
			RenderSystem.setShaderFogEnd(Mth.lerp(strength, RenderSystem.getShaderFogEnd(), ClientWeather.fogDistance()));
		}
	}

	/** Mist is pale, so it takes the colour out of the air. */
	@Inject(method = "setupColor", at = @At("TAIL"))
	private static void livingseasons$paleAir(Camera camera, float partialTick, ClientLevel level, int renderDistance,
			float darken, CallbackInfo ci) {
		float mist = 0.6F * MistView.thickness();
		if (mist > 0.0F && camera.getFluidInCamera() == FogType.NONE) {
			float light = Math.max(0.09F, 0.5F * Math.max(fogRed, Math.max(fogGreen, fogBlue)) + 0.5F * (fogRed + fogGreen + fogBlue) / 3.0F);
			fogRed = Mth.lerp(mist, fogRed, 0.95F * light);
			fogGreen = Mth.lerp(mist, fogGreen, 0.99F * light);
			fogBlue = Mth.lerp(mist, fogBlue, 1.04F * light);
			RenderSystem.clearColor(fogRed, fogGreen, fogBlue, 0.0F);
		}
	}

	/** A sandstorm turns the air yellow, darker at night. */
	@Inject(method = "setupColor", at = @At("TAIL"))
	private static void livingseasons$sandyAir(Camera camera, float partialTick, ClientLevel level, int renderDistance,
			float darken, CallbackInfo ci) {
		float sand = ClientWeather.sandiness();
		if (sand > 0.0F && camera.getFluidInCamera() == FogType.NONE) {
			float light = Math.max(0.12F, Math.max(fogRed, Math.max(fogGreen, fogBlue)));
			fogRed = Mth.lerp(sand, fogRed, 0.86F * light);
			fogGreen = Mth.lerp(sand, fogGreen, 0.71F * light);
			fogBlue = Mth.lerp(sand, fogBlue, 0.47F * light);
			RenderSystem.clearColor(fogRed, fogGreen, fogBlue, 0.0F);
		}
	}
}
