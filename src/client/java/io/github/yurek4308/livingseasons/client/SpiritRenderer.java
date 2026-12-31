package io.github.yurek4308.livingseasons.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import io.github.yurek4308.livingseasons.LivingSeasons;
import io.github.yurek4308.livingseasons.SpiritEntity;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;

/** A spirit is only a glow: cold blue-white for the frost spirit, a sickly green-gold for the wisp, swelling and fading as it drifts. */
final class SpiritRenderer extends EntityRenderer<SpiritEntity> {
	private static final ResourceLocation TEXTURE = LivingSeasons.id("textures/entity/spirit.png");
	private static final RenderType GLOW = RenderType.eyes(TEXTURE);

	SpiritRenderer(EntityRendererProvider.Context context) {
		super(context);
		shadowRadius = 0.0F;
	}

	@Override
	public ResourceLocation getTextureLocation(SpiritEntity spirit) {
		return TEXTURE;
	}

	@Override
	public void render(SpiritEntity spirit, float yaw, float partialTick, PoseStack pose, MultiBufferSource buffers, int light) {
		float time = spirit.tickCount + partialTick;
		float size = 0.55F + 0.08F * Mth.sin(time * 0.15F) + 0.04F * Mth.sin(time * 0.43F);
		boolean frost = spirit.kind() == SpiritEntity.FROST;
		int red = frost ? 200 : 190;
		int green = frost ? 225 : 230;
		int blue = frost ? 255 : 120;
		pose.pushPose();
		pose.translate(0.0, 0.35, 0.0);
		pose.mulPose(entityRenderDispatcher.cameraOrientation());
		pose.scale(size, size, size);
		Matrix4f matrix = pose.last().pose();
		VertexConsumer buffer = buffers.getBuffer(GLOW);
		corner(buffer, matrix, -1.0F, -1.0F, 0.0F, 1.0F, red, green, blue);
		corner(buffer, matrix, 1.0F, -1.0F, 1.0F, 1.0F, red, green, blue);
		corner(buffer, matrix, 1.0F, 1.0F, 1.0F, 0.0F, red, green, blue);
		corner(buffer, matrix, -1.0F, 1.0F, 0.0F, 0.0F, red, green, blue);
		pose.popPose();
		super.render(spirit, yaw, partialTick, pose, buffers, light);
	}

	private static void corner(VertexConsumer buffer, Matrix4f matrix, float x, float y, float u, float v, int red, int green, int blue) {
		buffer.addVertex(matrix, x, y, 0.0F).setColor(red, green, blue, 255).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY)
				.setLight(0xF000F0).setNormal(0.0F, 1.0F, 0.0F);
	}
}
