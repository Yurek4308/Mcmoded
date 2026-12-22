package io.github.yurek4308.livingseasons.client.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import io.github.yurek4308.livingseasons.client.SnowCover;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.Model;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.MinecartRenderer;
import net.minecraft.world.entity.vehicle.AbstractMinecart;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Snow fills a minecart that stands out in it, drawn on the cart itself. Left out quietly where the game draws carts in another way. */
@Mixin(MinecartRenderer.class)
abstract class MinecartSnowMixin {
	@WrapOperation(method = "render", require = 0, at = @At(value = "INVOKE",
			target = "Lnet/minecraft/client/model/EntityModel;renderToBuffer(Lcom/mojang/blaze3d/vertex/PoseStack;Lcom/mojang/blaze3d/vertex/VertexConsumer;II)V"))
	private void livingseasons$snowInCart(EntityModel<?> model, PoseStack poses, VertexConsumer buffer, int light, int overlay, Operation<Void> draw,
			@Local(argsOnly = true) AbstractMinecart cart, @Local(argsOnly = true) MultiBufferSource buffers) {
		draw.call(model, poses, buffer, light, overlay);
		SnowCover.vehicle(cart, poses, buffers, light, out -> model.renderToBuffer(poses, out, light, overlay, -1));
	}

	@WrapOperation(method = "render", require = 0, at = @At(value = "INVOKE",
			target = "Lnet/minecraft/client/model/Model;renderToBuffer(Lcom/mojang/blaze3d/vertex/PoseStack;Lcom/mojang/blaze3d/vertex/VertexConsumer;II)V"))
	private void livingseasons$snowInCartModel(Model model, PoseStack poses, VertexConsumer buffer, int light, int overlay, Operation<Void> draw,
			@Local(argsOnly = true) AbstractMinecart cart, @Local(argsOnly = true) MultiBufferSource buffers) {
		draw.call(model, poses, buffer, light, overlay);
		SnowCover.vehicle(cart, poses, buffers, light, out -> model.renderToBuffer(poses, out, light, overlay, -1));
	}
}
