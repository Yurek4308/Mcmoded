package io.github.yurek4308.livingseasons.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import io.github.yurek4308.livingseasons.LivingSeasons;
import io.github.yurek4308.livingseasons.TornadoEntity;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

/** A spinning, swaying funnel made of shells that turn at different speeds. */
final class TornadoRenderer extends EntityRenderer<TornadoEntity> {
	private static final ResourceLocation TEXTURE = LivingSeasons.id("textures/entity/tornado.png");
	private static final int SIDES = 28;
	private static final int RINGS = 26;
	private static final int LIGHT = LightTexture.pack(0, 15);

	TornadoRenderer(EntityRendererProvider.Context context) {
		super(context);
	}

	@Override
	public ResourceLocation getTextureLocation(TornadoEntity tornado) {
		return TEXTURE;
	}

	@Override
	public boolean shouldRender(TornadoEntity tornado, Frustum frustum, double x, double y, double z) {
		return true;
	}

	@Override
	public void render(TornadoEntity tornado, float yaw, float partialTick, PoseStack poses, MultiBufferSource buffers, int light) {
		float power = tornado.power(partialTick);
		if (power <= 0.0F) {
			return;
		}
		float time = tornado.tickCount + partialTick;
		VertexConsumer buffer = buffers.getBuffer(RenderType.entityTranslucent(TEXTURE));
		PoseStack.Pose pose = poses.last();
		shell(buffer, pose, tornado, time, power, 0.62F, 0.055F, 0x3E3A36, 0.95F);
		shell(buffer, pose, tornado, time, power, 1.0F, 0.04F, 0x6A645C, 0.75F);
		shell(buffer, pose, tornado, time, power, 1.45F, 0.026F, 0x8A8378, 0.38F);
	}

	private static void shell(VertexConsumer buffer, PoseStack.Pose pose, TornadoEntity tornado, float time, float power,
			float width, float spin, int color, float opacity) {
		float foot = tornado.footRadius() * width;
		// It grows downwards from the cloud.
		float bottom = tornado.height() * (1.0F - power) * 0.9F;
		float height = tornado.height();
		for (int ring = 0; ring < RINGS; ring++) {
			float low = Mth.lerp(ring / (float) RINGS, bottom, height);
			float high = Mth.lerp((ring + 1) / (float) RINGS, bottom, height);
			for (int side = 0; side < SIDES; side++) {
				point(buffer, pose, time, low, height, foot, side, spin, color, opacity);
				point(buffer, pose, time, high, height, foot, side, spin, color, opacity);
				point(buffer, pose, time, high, height, foot, side + 1, spin, color, opacity);
				point(buffer, pose, time, low, height, foot, side + 1, spin, color, opacity);
			}
		}
	}

	private static void point(VertexConsumer buffer, PoseStack.Pose pose, float time, float y, float height, float foot, int side,
			float spin, int color, float opacity) {
		float part = y / height;
		float angle = side / (float) SIDES * Mth.TWO_PI;
		float turn = time * spin;
		// Narrow at the ground and wide open under the cloud, with a ragged outline.
		float radius = foot * (0.75F + 0.6F * part + 5.5F * part * part * part)
				* (1.0F + 0.09F * Mth.sin(angle * 3.0F + turn * 5.0F + y * 0.3F) + 0.05F * Mth.sin(angle * 7.0F - turn * 3.0F + y * 0.7F));
		float sway = y * 0.085F;
		float x = Mth.cos(angle) * radius + Mth.sin(time * 0.045F + y * 0.07F) * sway;
		float z = Mth.sin(angle) * radius + Mth.cos(time * 0.038F + y * 0.06F) * sway;
		float fade = opacity * Mth.clamp((1.0F - part) * 3.2F, 0.0F, 1.0F) * Mth.clamp(0.55F + y * 0.25F, 0.0F, 1.0F);
		buffer.addVertex(pose, x, y, z)
				.setColor((color >> 16 & 255) / 255.0F, (color >> 8 & 255) / 255.0F, (color & 255) / 255.0F, fade)
				.setUv(side / (float) SIDES * 2.0F + turn + part * 1.6F, part * 4.0F - time * 0.004F)
				.setOverlay(OverlayTexture.NO_OVERLAY).setLight(LIGHT).setNormal(pose, 0.0F, 1.0F, 0.0F);
	}
}
