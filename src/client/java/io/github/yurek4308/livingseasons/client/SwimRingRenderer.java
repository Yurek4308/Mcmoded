package io.github.yurek4308.livingseasons.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import io.github.yurek4308.livingseasons.LivingSeasons;
import io.github.yurek4308.livingseasons.SwimRingEntity;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

/** A round ring with a hole. The picture goes once around it, with the top of the tube at its upper and lower edge. */
final class SwimRingRenderer extends EntityRenderer<SwimRingEntity> {
	private static final int SIDES = 20;
	private static final int TUBE_SIDES = 10;
	/** From the middle of the ring to the middle of the tube, and from there to the rubber. */
	private static final float RING = 0.43F;
	private static final float TUBE = 0.185F;

	SwimRingRenderer(EntityRendererProvider.Context context) {
		super(context);
		shadowRadius = 0.45F;
		shadowStrength = 0.5F;
	}

	@Override
	public ResourceLocation getTextureLocation(SwimRingEntity ring) {
		return LivingSeasons.id("textures/entity/" + ring.design().id + ".png");
	}

	@Override
	public void render(SwimRingEntity ring, float yaw, float partialTick, PoseStack poses, MultiBufferSource buffers, int light) {
		poses.pushPose();
		float tube = TUBE;
		int burst = ring.burstTicks();
		if (burst > 0) {
			// It shrinks and flaps while the air rushes out.
			float left = 1.0F - Math.min(1.0F, (burst + partialTick) / SwimRingEntity.WHIZZING);
			tube *= 0.25F + 0.75F * left;
			float flap = Mth.sin((burst + partialTick) * 2.4F);
			poses.translate(0.0F, 0.2F, 0.0F);
			poses.mulPose(Axis.XP.rotationDegrees(flap * 35.0F));
			poses.scale(0.6F + 0.4F * left, 1.0F, (0.6F + 0.4F * left) * (1.0F + 0.2F * flap));
		} else if (ring.isInWater()) {
			float time = ring.tickCount + partialTick + ring.getId() * 13.0F;
			poses.mulPose(Axis.XP.rotationDegrees(2.6F * Mth.sin(time * 0.061F)));
			poses.mulPose(Axis.ZP.rotationDegrees(2.6F * Mth.sin(time * 0.047F + 1.3F)));
		}
		poses.mulPose(Axis.YP.rotationDegrees(-yaw));
		VertexConsumer buffer = buffers.getBuffer(RenderType.entityCutoutNoCull(getTextureLocation(ring)));
		PoseStack.Pose pose = poses.last();
		for (int side = 0; side < SIDES; side++) {
			for (int part = 0; part < TUBE_SIDES; part++) {
				corner(pose, buffer, side, part, tube, light);
				corner(pose, buffer, side + 1, part, tube, light);
				corner(pose, buffer, side + 1, part + 1, tube, light);
				corner(pose, buffer, side, part + 1, tube, light);
			}
		}
		poses.popPose();
		super.render(ring, yaw, partialTick, poses, buffers, light);
	}

	/** The tube begins at the top and goes outwards first. */
	private static void corner(PoseStack.Pose pose, VertexConsumer buffer, int side, int part, float tube, int light) {
		float around = side * Mth.TWO_PI / SIDES;
		float over = part * Mth.TWO_PI / TUBE_SIDES;
		float out = Mth.sin(over);
		float up = Mth.cos(over);
		float x = Mth.cos(around);
		float z = Mth.sin(around);
		float radius = RING + tube * out;
		buffer.addVertex(pose, x * radius, TUBE + tube * up, z * radius).setColor(-1).setUv((float) side / SIDES, (float) part / TUBE_SIDES)
				.setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, x * out, up, z * out);
	}
}
