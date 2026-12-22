package io.github.yurek4308.livingseasons.client.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import io.github.yurek4308.livingseasons.client.SnowCover;
import net.minecraft.client.model.ListModel;
import net.minecraft.client.model.Model;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.BoatRenderer;
import net.minecraft.world.entity.vehicle.Boat;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Snow settles in boats as it does on everybody, drawn on the boat itself. Left out quietly where the game draws boats in another way. */
@Mixin(BoatRenderer.class)
abstract class BoatSnowMixin {
	@WrapOperation(method = "render", require = 0, at = @At(value = "INVOKE",
			target = "Lnet/minecraft/client/model/ListModel;renderToBuffer(Lcom/mojang/blaze3d/vertex/PoseStack;Lcom/mojang/blaze3d/vertex/VertexConsumer;II)V"))
	private void livingseasons$snowInBoat(ListModel<?> model, PoseStack poses, VertexConsumer buffer, int light, int overlay, Operation<Void> draw,
			@Local(argsOnly = true) Boat boat, @Local(argsOnly = true) MultiBufferSource buffers) {
		draw.call(model, poses, buffer, light, overlay);
		SnowCover.vehicle(boat, poses, buffers, light, out -> model.renderToBuffer(poses, out, light, overlay, -1));
	}

	@WrapOperation(method = "render", require = 0, at = @At(value = "INVOKE",
			target = "Lnet/minecraft/client/model/Model;renderToBuffer(Lcom/mojang/blaze3d/vertex/PoseStack;Lcom/mojang/blaze3d/vertex/VertexConsumer;II)V"))
	private void livingseasons$snowInBoatModel(Model model, PoseStack poses, VertexConsumer buffer, int light, int overlay, Operation<Void> draw,
			@Local(argsOnly = true) Boat boat, @Local(argsOnly = true) MultiBufferSource buffers) {
		draw.call(model, poses, buffer, light, overlay);
		SnowCover.vehicle(boat, poses, buffers, light, out -> model.renderToBuffer(poses, out, light, overlay, -1));
	}
}
