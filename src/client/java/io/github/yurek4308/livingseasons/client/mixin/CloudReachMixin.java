package io.github.yurek4308.livingseasons.client.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexBuffer;
import io.github.yurek4308.livingseasons.client.Clouds;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.ShaderInstance;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Keeps storm clouds visible through the haze of the rain, and over a short view distance. */
@Mixin(LevelRenderer.class)
abstract class CloudReachMixin {
	@WrapOperation(method = "renderClouds", require = 0, at = @At(value = "INVOKE",
			target = "Lcom/mojang/blaze3d/vertex/VertexBuffer;drawWithShader(Lorg/joml/Matrix4f;Lorg/joml/Matrix4f;Lnet/minecraft/client/renderer/ShaderInstance;)V"))
	private void livingseasons$seeClouds(VertexBuffer clouds, Matrix4f view, Matrix4f projection, ShaderInstance shader, Operation<Void> draw) {
		float start = RenderSystem.getShaderFogStart();
		float end = RenderSystem.getShaderFogEnd();
		if (Clouds.reach() > end) {
			RenderSystem.setShaderFogStart(Clouds.reach() * 0.3F);
			RenderSystem.setShaderFogEnd(Clouds.reach());
		}
		draw.call(clouds, view, projection, shader);
		RenderSystem.setShaderFogStart(start);
		RenderSystem.setShaderFogEnd(end);
	}
}
