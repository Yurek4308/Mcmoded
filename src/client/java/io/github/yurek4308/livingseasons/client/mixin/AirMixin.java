package io.github.yurek4308.livingseasons.client.mixin;

import com.mojang.blaze3d.systems.RenderSystem;
import io.github.yurek4308.livingseasons.client.Air;
import net.minecraft.client.Camera;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.FogRenderer;
import net.minecraft.world.level.material.FogType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Gives the air the colour of an eclipse or of a season in the Nether. */
@Mixin(FogRenderer.class)
abstract class AirMixin {
	@Shadow
	private static float fogRed;
	@Shadow
	private static float fogGreen;
	@Shadow
	private static float fogBlue;

	@Inject(method = "setupColor", at = @At("TAIL"))
	private static void livingseasons$tintAir(Camera camera, float partialTick, ClientLevel level, int renderDistance, float darken, CallbackInfo ci) {
		if (camera.getFluidInCamera() != FogType.NONE) {
			return;
		}
		float[] color = {fogRed, fogGreen, fogBlue};
		Air.tint(level, partialTick, color);
		if (color[0] != fogRed || color[1] != fogGreen || color[2] != fogBlue) {
			fogRed = color[0];
			fogGreen = color[1];
			fogBlue = color[2];
			RenderSystem.clearColor(fogRed, fogGreen, fogBlue, 0.0F);
		}
	}
}
