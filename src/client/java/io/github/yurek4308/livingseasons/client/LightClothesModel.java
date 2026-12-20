package io.github.yurek4308.livingseasons.client;

import io.github.yurek4308.livingseasons.LivingSeasons;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.renderer.RenderType;

/** Straw hat, embroidered linen shirt and sandals. */
final class LightClothesModel {
	static final ModelLayerLocation LAYER = new ModelLayerLocation(LivingSeasons.id("light_clothes"), "main");
	static final RenderType TYPE = RenderType.entityCutoutNoCull(LivingSeasons.id("textures/entity/light_clothes.png"));

	final ClothesModel.Piece hat;
	final ClothesModel.Piece shirt;
	final ClothesModel.Piece sandal;
	private final ClothesModel.Piece rightSleeve;
	private final ClothesModel.Piece leftSleeve;
	private final ClothesModel.Piece slimRightSleeve;
	private final ClothesModel.Piece slimLeftSleeve;

	LightClothesModel(ModelPart root) {
		hat = ClothesModel.piece(root, "hat");
		shirt = ClothesModel.piece(root, "shirt");
		sandal = ClothesModel.piece(root, "sandal");
		rightSleeve = ClothesModel.piece(root, "right_sleeve");
		leftSleeve = ClothesModel.piece(root, "left_sleeve");
		slimRightSleeve = ClothesModel.piece(root, "slim_right_sleeve");
		slimLeftSleeve = ClothesModel.piece(root, "slim_left_sleeve");
	}

	ClothesModel.Piece sleeve(boolean right, boolean slim) {
		return slim ? right ? slimRightSleeve : slimLeftSleeve : right ? rightSleeve : leftSleeve;
	}

	static LayerDefinition createLayer() {
		MeshDefinition mesh = new MeshDefinition();
		PartDefinition root = mesh.getRoot();
		root.addOrReplaceChild("hat", CubeListBuilder.create()
				.texOffs(0, 0).addBox(-4.0F, -9.8F, -4.0F, 8.0F, 3.0F, 8.0F, new CubeDeformation(0.6F, 0.0F, 0.6F))
				.texOffs(0, 11).addBox(-7.0F, -6.8F, -7.0F, 14.0F, 1.0F, 14.0F, new CubeDeformation(0.0F, -0.2F, 0.0F)), PartPose.ZERO);
		root.addOrReplaceChild("hat_trim", CubeListBuilder.create()
				.texOffs(0, 26).addBox(-4.0F, -7.7F, -4.0F, 8.0F, 1.0F, 8.0F, new CubeDeformation(0.72F, 0.0F, 0.72F)), PartPose.ZERO);
		root.addOrReplaceChild("shirt", CubeListBuilder.create()
				.texOffs(0, 35).addBox(-4.0F, 0.0F, -2.0F, 8.0F, 12.0F, 4.0F, new CubeDeformation(0.3F)), PartPose.ZERO);
		root.addOrReplaceChild("shirt_trim", CubeListBuilder.create()
				.texOffs(24, 35).addBox(-4.0F, 0.0F, -2.0F, 8.0F, 12.0F, 4.0F, new CubeDeformation(0.34F)), PartPose.ZERO);
		sleeve(root, "right_sleeve", -3.0F, 4, 35, 0);
		sleeve(root, "left_sleeve", -1.0F, 4, 35, 0);
		sleeve(root, "slim_right_sleeve", -2.0F, 3, 45, 16);
		sleeve(root, "slim_left_sleeve", -1.0F, 3, 45, 16);
		root.addOrReplaceChild("sandal", CubeListBuilder.create()
				.texOffs(32, 0).addBox(-2.0F, 11.4F, -2.5F, 4.0F, 1.0F, 5.0F, new CubeDeformation(0.35F, 0.0F, 0.35F))
				.texOffs(32, 51).addBox(-2.0F, 9.4F, -2.0F, 4.0F, 2.0F, 4.0F, new CubeDeformation(0.3F, 0.0F, 0.3F)), PartPose.ZERO);
		root.addOrReplaceChild("sandal_trim", CubeListBuilder.create(), PartPose.ZERO);
		return LayerDefinition.create(mesh, 64, 64);
	}

	private static void sleeve(PartDefinition root, String name, float x, int wide, int v, int cuff) {
		root.addOrReplaceChild(name, CubeListBuilder.create()
				.texOffs(48, v).addBox(x, -2.0F, -2.0F, wide, 6.0F, 4.0F, new CubeDeformation(0.32F)), PartPose.ZERO);
		root.addOrReplaceChild(name + "_trim", CubeListBuilder.create()
				.texOffs(cuff, 51).addBox(x, 3.4F, -2.0F, wide, 1.0F, 4.0F, new CubeDeformation(0.4F, 0.0F, 0.4F)), PartPose.ZERO);
	}
}
