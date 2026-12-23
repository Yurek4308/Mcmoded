package io.github.yurek4308.livingseasons.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import io.github.yurek4308.livingseasons.LivingSeasons;
import io.github.yurek4308.livingseasons.SledEntity;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

/** A wooden sled: four boards on two runners that curl up at the front. */
final class SledRenderer extends EntityRenderer<SledEntity> {
	static final ModelLayerLocation LAYER = new ModelLayerLocation(LivingSeasons.id("sled"), "main");
	private static final ResourceLocation TEXTURE = LivingSeasons.id("textures/entity/sled.png");

	private final ModelPart model;

	SledRenderer(EntityRendererProvider.Context context) {
		super(context);
		model = context.bakeLayer(LAYER);
		shadowRadius = 0.55F;
	}

	/** Up is up here and the front points to positive z. */
	static LayerDefinition createLayer() {
		MeshDefinition mesh = new MeshDefinition();
		PartDefinition root = mesh.getRoot();
		CubeListBuilder boards = CubeListBuilder.create();
		for (int i = 0; i < 4; i++) {
			boards.texOffs(0, 0).addBox(-7.0F + i * 3.67F, 4.0F, -11.0F, 3.0F, 1.0F, 22.0F);
		}
		root.addOrReplaceChild("boards", boards, PartPose.ZERO);
		CubeListBuilder frame = CubeListBuilder.create();
		for (float x : new float[] {-6.5F, 5.5F}) {
			frame.texOffs(0, 24).addBox(x, 0.0F, -12.0F, 1.0F, 1.0F, 24.0F);
			frame.texOffs(52, 0).addBox(x, 0.6F, 11.6F, 1.0F, 1.0F, 2.0F);
			frame.texOffs(52, 0).addBox(x, 1.4F, 13.0F, 1.0F, 2.0F, 1.0F);
			frame.texOffs(52, 0).addBox(x, 3.2F, 13.4F, 1.0F, 2.0F, 1.0F);
			for (float z : new float[] {-9.0F, -0.5F, 8.0F}) {
				frame.texOffs(52, 0).addBox(x, 1.0F, z, 1.0F, 3.0F, 1.0F);
			}
		}
		for (float z : new float[] {-9.0F, 8.0F}) {
			frame.texOffs(52, 8).addBox(-6.5F, 3.2F, z, 13.0F, 0.8F, 1.0F);
		}
		frame.texOffs(52, 8).addBox(-6.5F, 5.0F, 13.4F, 13.0F, 1.0F, 1.0F);
		root.addOrReplaceChild("frame", frame, PartPose.ZERO);
		return LayerDefinition.create(mesh, 128, 64);
	}

	@Override
	public ResourceLocation getTextureLocation(SledEntity sled) {
		return TEXTURE;
	}

	@Override
	public void render(SledEntity sled, float yaw, float partialTick, PoseStack poses, MultiBufferSource buffers, int light) {
		poses.pushPose();
		poses.mulPose(Axis.YP.rotationDegrees(-yaw));
		poses.mulPose(Axis.XP.rotationDegrees(sled.tilt(partialTick)));
		float hurt = sled.hurtTime() - partialTick;
		if (hurt > 0.0F) {
			poses.mulPose(Axis.ZP.rotationDegrees(Mth.sin(hurt) * hurt * Math.max(0.0F, sled.damage() - partialTick) / 10.0F * sled.hurtSide()));
		}
		VertexConsumer buffer = buffers.getBuffer(RenderType.entityCutoutNoCull(TEXTURE));
		model.render(poses, buffer, light, OverlayTexture.NO_OVERLAY);
		poses.popPose();
		ropes(sled, partialTick, poses, buffers, light);
		super.render(sled, yaw, partialTick, poses, buffers, light);
	}

	/** The traces of the team: a rope from the front of the sled to the harness of each wolf, sagging a little. */
	private static void ropes(SledEntity sled, float partialTick, PoseStack poses, MultiBufferSource buffers, int light) {
		Vec3 here = sled.getPosition(partialTick);
		float yaw = Mth.lerp(partialTick, sled.yRotO, sled.getYRot());
		Vec3 front = new Vec3(0.0, 0.42, 1.05).yRot(-yaw * Mth.DEG_TO_RAD);
		for (int place = 0; place < SledEntity.TEAM; place++) {
			int id = sled.dog(place);
			Entity wolf = id < 0 ? null : sled.level().getEntity(id);
			if (wolf == null) {
				continue;
			}
			Vec3 harness = wolf.getPosition(partialTick).add(0.0, 0.55, 0.0).subtract(here);
			Vec3 across = harness.subtract(front).cross(new Vec3(0.0, 1.0, 0.0)).normalize().scale(0.025);
			Matrix4f matrix = poses.last().pose();
			VertexConsumer rope = buffers.getBuffer(RenderType.leash());
			for (int step = 0; step <= 12; step++) {
				float t = step / 12.0F;
				Vec3 at = front.lerp(harness, t).add(0.0, -0.18 * Mth.sin(Mth.PI * t), 0.0);
				int shade = step % 2 == 0 ? 0x4A3420 : 0x5E4428;
				float r = (shade >> 16 & 255) / 255.0F;
				float g = (shade >> 8 & 255) / 255.0F;
				float b = (shade & 255) / 255.0F;
				rope.addVertex(matrix, (float) (at.x - across.x), (float) (at.y + 0.025), (float) (at.z - across.z)).setColor(r, g, b, 1.0F).setLight(light);
				rope.addVertex(matrix, (float) (at.x + across.x), (float) (at.y - 0.025), (float) (at.z + across.z)).setColor(r, g, b, 1.0F).setLight(light);
			}
		}
	}

	@Override
	public boolean shouldRender(SledEntity sled, net.minecraft.client.renderer.culling.Frustum frustum, double x, double y, double z) {
		// The ropes reach out to the wolves, so the sled is drawn while any of its team is in view.
		return super.shouldRender(sled, frustum, x, y, z) || sled.dogs() > 0;
	}
}
