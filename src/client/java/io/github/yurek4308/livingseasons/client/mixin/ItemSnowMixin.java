package io.github.yurek4308.livingseasons.client.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.vertex.PoseStack;
import io.github.yurek4308.livingseasons.client.SnowCover;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.ItemEntityRenderer;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * What lies on the snow in a snowfall slowly sinks into it, as if the snow were covering it, and snow settles along its upper edges.
 * Left out quietly where the game draws things on the ground in another way.
 */
@Mixin(ItemEntityRenderer.class)
abstract class ItemSnowMixin {
	@Inject(method = "render(Lnet/minecraft/world/entity/item/ItemEntity;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
			require = 0, at = @At("HEAD"))
	private void livingseasons$sink(ItemEntity item, float yaw, float partialTick, PoseStack poses, MultiBufferSource buffers, int light, CallbackInfo info) {
		poses.translate(0.0F, -SnowCover.buried(item), 0.0F);
		SnowCover.itemStarts(item);
	}

	@Inject(method = "render(Lnet/minecraft/world/entity/item/ItemEntity;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
			require = 0, at = @At("RETURN"))
	private void livingseasons$rise(ItemEntity item, float yaw, float partialTick, PoseStack poses, MultiBufferSource buffers, int light, CallbackInfo info) {
		SnowCover.itemEnds();
		poses.translate(0.0F, SnowCover.buried(item), 0.0F);
	}

	/** Each copy of a stack, where it lies, once as it is and once more in snow. */
	@WrapOperation(method = "renderMultipleFromCount", require = 0, at = @At(value = "INVOKE",
			target = "Lnet/minecraft/client/renderer/entity/ItemRenderer;render(Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/item/ItemDisplayContext;ZLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;IILnet/minecraft/client/resources/model/BakedModel;)V"))
	private static void livingseasons$snowOnThing(ItemRenderer renderer, ItemStack stack, ItemDisplayContext context, boolean leftHand, PoseStack poses,
			MultiBufferSource buffers, int light, int overlay, BakedModel model, Operation<Void> draw) {
		draw.call(renderer, stack, context, leftHand, poses, buffers, light, overlay, model);
		SnowCover.item(poses, buffers, light, model.getTransforms().getTransform(context).scale.x(), out -> draw.call(renderer, stack, context, leftHand, poses, SnowCover.only(out), light, overlay, model));
	}
}
