package io.github.yurek4308.livingseasons.client;

import com.mojang.blaze3d.vertex.PoseStack;
import io.github.yurek4308.livingseasons.LivingSeasons;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;

/** A ski under each foot: a long board with its tip bent up, and the binding that holds the boot. Drawn in the space of the leg. */
final class SkiModel {
	static final ModelLayerLocation LAYER = new ModelLayerLocation(LivingSeasons.id("skis"), "main");
	private static final ResourceLocation TEXTURE = LivingSeasons.id("textures/entity/skis.png");
	private static final RenderType TYPE = RenderType.entityCutoutNoCull(TEXTURE);

	private final ModelPart ski;

	SkiModel(ModelPart root) {
		ski = root.getChild("ski");
	}

	static LayerDefinition createLayer() {
		MeshDefinition mesh = new MeshDefinition();
		PartDefinition root = mesh.getRoot();
		PartDefinition ski = root.addOrReplaceChild("ski", CubeListBuilder.create()
				.texOffs(0, 0).addBox(-1.5F, 11.7F, -11.0F, 3.0F, 0.6F, 19.0F)
				.texOffs(0, 20).addBox(-2.1F, 10.6F, -2.6F, 4.2F, 1.2F, 5.0F), PartPose.ZERO);
		// The tip, bent upwards: in the space of a model y grows downwards, so it turns by a negative angle.
		ski.addOrReplaceChild("tip", CubeListBuilder.create().texOffs(20, 20).addBox(-1.5F, -0.6F, -3.0F, 3.0F, 0.6F, 3.0F),
				PartPose.offsetAndRotation(0.0F, 12.3F, -11.0F, -0.55F, 0.0F, 0.0F));
		return LayerDefinition.create(mesh, 64, 32);
	}

	void render(PoseStack poses, MultiBufferSource buffers, int light, int overlay, ModelPart leg) {
		poses.pushPose();
		leg.translateAndRotate(poses);
		ski.render(poses, buffers.getBuffer(TYPE), light, overlay);
		poses.popPose();
	}
}
