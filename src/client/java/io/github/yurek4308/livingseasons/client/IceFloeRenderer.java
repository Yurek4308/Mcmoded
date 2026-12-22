package io.github.yurek4308.livingseasons.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import io.github.yurek4308.livingseasons.IceFloeEntity;
import io.github.yurek4308.livingseasons.Noise;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

/** A floe: a flat, ragged slab of ice with a few patches of old snow on it. */
final class IceFloeRenderer extends EntityRenderer<IceFloeEntity> {
	private static final ResourceLocation ICE = ResourceLocation.withDefaultNamespace("textures/block/ice.png");
	private static final ResourceLocation SNOW = ResourceLocation.withDefaultNamespace("textures/block/snow.png");
	private static final int CORNERS = 11;
	private static final float TOP = 0.33F;

	IceFloeRenderer(EntityRendererProvider.Context context) {
		super(context);
		shadowRadius = 0.0F;
	}

	@Override
	public ResourceLocation getTextureLocation(IceFloeEntity floe) {
		return ICE;
	}

	@Override
	public void render(IceFloeEntity floe, float yaw, float partialTick, PoseStack poses, MultiBufferSource buffers, int light) {
		poses.pushPose();
		poses.mulPose(Axis.YP.rotationDegrees(-Mth.rotLerp(partialTick, floe.yRotO, floe.getYRot())));
		float[] xs = new float[CORNERS];
		float[] zs = new float[CORNERS];
		int seed = floe.seed();
		float half = floe.size() * 0.5F;
		for (int i = 0; i < CORNERS; i++) {
			float angle = Mth.TWO_PI * (i + 0.3F * Noise.at(seed, i, 1)) / CORNERS;
			float reach = half * (0.72F + 0.28F * Noise.at(seed, i, 2));
			xs[i] = Mth.cos(angle) * reach;
			zs[i] = Mth.sin(angle) * reach;
		}
		PoseStack.Pose pose = poses.last();
		VertexConsumer ice = buffers.getBuffer(RenderType.entityTranslucent(ICE));
		for (int i = 0; i < CORNERS; i++) {
			int j = (i + 1) % CORNERS;
			// The top, as a fan around the middle.
			corner(ice, pose, 0.0F, TOP, 0.0F, 0.5F, 0.5F, 0xE8FFFFFF, light, 0.0F, 1.0F, 0.0F);
			corner(ice, pose, xs[j], TOP, zs[j], xs[j] + 0.5F, zs[j] + 0.5F, 0xE8FFFFFF, light, 0.0F, 1.0F, 0.0F);
			corner(ice, pose, xs[i], TOP, zs[i], xs[i] + 0.5F, zs[i] + 0.5F, 0xE8FFFFFF, light, 0.0F, 1.0F, 0.0F);
			corner(ice, pose, xs[i], TOP, zs[i], xs[i] + 0.5F, zs[i] + 0.5F, 0xE8FFFFFF, light, 0.0F, 1.0F, 0.0F);
			// The rim, down to below the water.
			float nx = zs[j] - zs[i];
			float nz = xs[i] - xs[j];
			float length = Math.max(0.001F, Mth.sqrt(nx * nx + nz * nz));
			corner(ice, pose, xs[i], TOP, zs[i], 0.0F, 0.0F, 0xD8E8F4FF, light, nx / length, 0.0F, nz / length);
			corner(ice, pose, xs[i], -0.1F, zs[i], 0.0F, 0.4F, 0xD8E8F4FF, light, nx / length, 0.0F, nz / length);
			corner(ice, pose, xs[j], -0.1F, zs[j], length, 0.4F, 0xD8E8F4FF, light, nx / length, 0.0F, nz / length);
			corner(ice, pose, xs[j], TOP, zs[j], length, 0.0F, 0xD8E8F4FF, light, nx / length, 0.0F, nz / length);
		}
		// Old snow lies in a patch or two.
		VertexConsumer snow = buffers.getBuffer(RenderType.entityTranslucent(SNOW));
		float shrink = 0.45F + 0.25F * Noise.at(seed, 5, 3);
		float ox = (Noise.at(seed, 6, 3) - 0.5F) * half * 0.4F;
		float oz = (Noise.at(seed, 7, 3) - 0.5F) * half * 0.4F;
		for (int i = 0; i < CORNERS; i++) {
			int j = (i + 1) % CORNERS;
			float ax = ox + xs[i] * shrink;
			float az = oz + zs[i] * shrink;
			float bx = ox + xs[j] * shrink;
			float bz = oz + zs[j] * shrink;
			corner(snow, pose, ox, TOP + 0.01F, oz, 0.5F, 0.5F, 0xF0FFFFFF, light, 0.0F, 1.0F, 0.0F);
			corner(snow, pose, bx, TOP + 0.01F, bz, bx + 0.5F, bz + 0.5F, 0xF0FFFFFF, light, 0.0F, 1.0F, 0.0F);
			corner(snow, pose, ax, TOP + 0.01F, az, ax + 0.5F, az + 0.5F, 0xF0FFFFFF, light, 0.0F, 1.0F, 0.0F);
			corner(snow, pose, ax, TOP + 0.01F, az, ax + 0.5F, az + 0.5F, 0xF0FFFFFF, light, 0.0F, 1.0F, 0.0F);
		}
		poses.popPose();
		super.render(floe, yaw, partialTick, poses, buffers, light);
	}

	private static void corner(VertexConsumer out, PoseStack.Pose pose, float x, float y, float z, float u, float v, int color, int light, float nx, float ny,
			float nz) {
		out.addVertex(pose, x, y, z).setColor(color).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, nx, ny, nz);
	}
}
