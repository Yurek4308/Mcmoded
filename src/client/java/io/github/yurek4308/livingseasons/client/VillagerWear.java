package io.github.yurek4308.livingseasons.client;

import com.mojang.blaze3d.vertex.PoseStack;
import io.github.yurek4308.livingseasons.LivingSeasons;
import net.minecraft.client.model.VillagerModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;

/**
 * More for villagers to wear through the year, besides their winter hats, scarves and summer straw hats: mittens over their crossed
 * arms in the cold, a sheepskin vest in a hard frost, a hood of oilcloth in the rain and a kerchief on hot days.
 */
final class VillagerWear {
	static final ModelLayerLocation LAYER = new ModelLayerLocation(LivingSeasons.id("villager_wear"), "main");
	private static final ResourceLocation TEXTURE = LivingSeasons.id("textures/entity/villager_wear.png");
	private static final RenderType TYPE = RenderType.entityCutoutNoCull(TEXTURE);

	private final ModelPart mittens;
	private final ModelPart vest;
	private final ModelPart vestFur;
	private final ModelPart hood;
	private final ModelPart kerchief;

	VillagerWear(ModelPart root) {
		mittens = root.getChild("mittens");
		vest = root.getChild("vest");
		vestFur = root.getChild("vest_fur");
		hood = root.getChild("hood");
		kerchief = root.getChild("kerchief");
	}

	/** In the space of each part of the villager it goes on. The arms keep the pose of the crossed arms of a villager. */
	static LayerDefinition createLayer() {
		MeshDefinition mesh = new MeshDefinition();
		PartDefinition root = mesh.getRoot();
		root.addOrReplaceChild("mittens", CubeListBuilder.create()
				.texOffs(0, 0).addBox(-4.6F, 1.6F, -2.4F, 2.6F, 4.8F, 4.8F)
				.texOffs(0, 0).mirror().addBox(2.0F, 1.6F, -2.4F, 2.6F, 4.8F, 4.8F).mirror(false), PartPose.ZERO);
		root.addOrReplaceChild("vest", CubeListBuilder.create()
				.texOffs(0, 12).addBox(-4.0F, 0.0F, -3.0F, 8.0F, 11.0F, 6.0F, new CubeDeformation(0.7F)), PartPose.ZERO);
		root.addOrReplaceChild("vest_fur", CubeListBuilder.create()
				.texOffs(28, 12).addBox(-4.0F, -0.4F, -3.0F, 8.0F, 2.0F, 6.0F, new CubeDeformation(1.05F))
				.texOffs(28, 20).addBox(-4.0F, 10.0F, -3.0F, 8.0F, 1.0F, 6.0F, new CubeDeformation(0.95F)), PartPose.ZERO);
		root.addOrReplaceChild("hood", CubeListBuilder.create()
				.texOffs(0, 30).addBox(-4.0F, -10.0F, -4.0F, 8.0F, 10.0F, 8.0F, new CubeDeformation(0.75F)), PartPose.ZERO);
		root.addOrReplaceChild("kerchief", CubeListBuilder.create()
				.texOffs(32, 30).addBox(-4.0F, -10.0F, -4.0F, 8.0F, 6.0F, 8.0F, new CubeDeformation(0.6F)), PartPose.ZERO);
		return LayerDefinition.create(mesh, 64, 64);
	}

	void mittens(PoseStack poses, MultiBufferSource buffers, int light, int overlay, VillagerModel<?> body, int color) {
		ModelPart arms = part(body, "arms");
		if (arms == null) {
			return;
		}
		poses.pushPose();
		arms.translateAndRotate(poses);
		mittens.render(poses, buffers.getBuffer(TYPE), light, overlay, 0xFF000000 | color);
		poses.popPose();
	}

	void vest(PoseStack poses, MultiBufferSource buffers, int light, int overlay, VillagerModel<?> body) {
		ModelPart torso = part(body, "body");
		if (torso == null) {
			return;
		}
		poses.pushPose();
		torso.translateAndRotate(poses);
		vest.render(poses, buffers.getBuffer(TYPE), light, overlay, 0xFFFFFFFF);
		vestFur.render(poses, buffers.getBuffer(TYPE), light, overlay, 0xFFFFFFFF);
		poses.popPose();
	}

	void hood(PoseStack poses, MultiBufferSource buffers, int light, int overlay, VillagerModel<?> body, int color) {
		poses.pushPose();
		body.getHead().translateAndRotate(poses);
		hood.render(poses, buffers.getBuffer(TYPE), light, overlay, 0xFF000000 | color);
		poses.popPose();
	}

	void kerchief(PoseStack poses, MultiBufferSource buffers, int light, int overlay, VillagerModel<?> body, int color) {
		poses.pushPose();
		body.getHead().translateAndRotate(poses);
		kerchief.render(poses, buffers.getBuffer(TYPE), light, overlay, 0xFF000000 | color);
		poses.popPose();
	}

	/** A part of the villager's model, or null where another mod or a resource pack has made the villager of other parts. */
	private static ModelPart part(VillagerModel<?> body, String name) {
		ModelPart root = body.root();
		return root.hasChild(name) ? root.getChild(name) : null;
	}
}
