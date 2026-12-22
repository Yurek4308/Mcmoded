package io.github.yurek4308.livingseasons.client.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import io.github.yurek4308.livingseasons.client.SnowCover;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.ItemEntityRenderer;
import net.minecraft.world.entity.item.ItemEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** What lies on the snow in a snowfall slowly sinks into it, as if the snow were covering it. */
@Mixin(ItemEntityRenderer.class)
abstract class ItemSnowMixin {
	@Inject(method = "render(Lnet/minecraft/world/entity/item/ItemEntity;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
			require = 0, at = @At("HEAD"))
	private void livingseasons$sink(ItemEntity item, float yaw, float partialTick, PoseStack poses, MultiBufferSource buffers, int light, CallbackInfo info) {
		poses.translate(0.0F, -SnowCover.buried(item), 0.0F);
	}

	@Inject(method = "render(Lnet/minecraft/world/entity/item/ItemEntity;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
			require = 0, at = @At("RETURN"))
	private void livingseasons$rise(ItemEntity item, float yaw, float partialTick, PoseStack poses, MultiBufferSource buffers, int light, CallbackInfo info) {
		poses.translate(0.0F, SnowCover.buried(item), 0.0F);
	}
}
