package io.github.yurek4308.livingseasons.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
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
import net.minecraft.resources.ResourceLocation;

/** Hat, scarf, mittens and felt boots. Every piece is drawn in the space of the limb that wears it. */
final class ClothesModel {
	static final ModelLayerLocation LAYER = new ModelLayerLocation(LivingSeasons.id("clothes"), "main");
	static final ResourceLocation TEXTURE = LivingSeasons.id("textures/entity/clothes.png");
	static final RenderType TYPE = RenderType.entityCutoutNoCull(TEXTURE);
	private static final int WHITE = -1;

	/** A piece: the part in the colour of the wool, and the white fur on it. */
	record Piece(ModelPart dyed, ModelPart trim) {
		void render(PoseStack poses, VertexConsumer buffer, int light, int overlay, int color) {
			dyed.render(poses, buffer, light, overlay, 0xFF000000 | color);
			trim.render(poses, buffer, light, overlay, WHITE);
		}
	}

	final Piece hat;
	final Piece scarf;
	/** The end of the scarf that hangs down and swings. */
	final ModelPart tail;
	final Piece boot;
	private final Piece rightMitten;
	private final Piece leftMitten;
	private final Piece slimRightMitten;
	private final Piece slimLeftMitten;

	ClothesModel(ModelPart root) {
		hat = piece(root, "hat");
		scarf = piece(root, "scarf");
		tail = scarf.dyed.getChild("tail");
		boot = piece(root, "boot");
		rightMitten = piece(root, "right_mitten");
		leftMitten = piece(root, "left_mitten");
		slimRightMitten = piece(root, "slim_right_mitten");
		slimLeftMitten = piece(root, "slim_left_mitten");
	}

	private static Piece piece(ModelPart root, String name) {
		return new Piece(root.getChild(name), root.getChild(name + "_trim"));
	}

	Piece mitten(boolean right, boolean slim) {
		return slim ? right ? slimRightMitten : slimLeftMitten : right ? rightMitten : leftMitten;
	}

	static LayerDefinition createLayer() {
		MeshDefinition mesh = new MeshDefinition();
		PartDefinition root = mesh.getRoot();
		root.addOrReplaceChild("hat", CubeListBuilder.create()
				.texOffs(0, 0).addBox(-4.0F, -9.3F, -4.0F, 8.0F, 4.0F, 8.0F, new CubeDeformation(0.65F, 0.0F, 0.65F)), PartPose.ZERO);
		root.addOrReplaceChild("hat_trim", CubeListBuilder.create()
				.texOffs(0, 12).addBox(-4.0F, -7.0F, -4.0F, 8.0F, 2.0F, 8.0F, new CubeDeformation(1.1F, 0.0F, 1.1F))
				.texOffs(32, 0).addBox(-1.5F, -12.0F, -1.5F, 3.0F, 3.0F, 3.0F)
				.texOffs(44, 0).addBox(-5.5F, -5.2F, -1.6F, 1.0F, 4.0F, 4.0F)
				.texOffs(44, 0).mirror().addBox(4.5F, -5.2F, -1.6F, 1.0F, 4.0F, 4.0F).mirror(false), PartPose.ZERO);
		PartDefinition scarf = root.addOrReplaceChild("scarf", CubeListBuilder.create()
				.texOffs(0, 22).addBox(-4.0F, -1.6F, -4.0F, 8.0F, 3.0F, 8.0F, new CubeDeformation(0.7F, 0.0F, 0.7F)), PartPose.ZERO);
		scarf.addOrReplaceChild("tail", CubeListBuilder.create()
				.texOffs(32, 8).addBox(0.0F, 0.0F, -0.5F, 3.0F, 9.0F, 1.0F), PartPose.offset(0.4F, 0.2F, -4.6F));
		root.addOrReplaceChild("scarf_trim", CubeListBuilder.create(), PartPose.ZERO);
		mitten(root, "right_mitten", -3.0F, 4, 0);
		mitten(root, "left_mitten", -1.0F, 4, 0);
		mitten(root, "slim_right_mitten", -2.0F, 3, 16);
		mitten(root, "slim_left_mitten", -1.0F, 3, 16);
		root.addOrReplaceChild("boot", CubeListBuilder.create()
				.texOffs(32, 33).addBox(-2.0F, 6.2F, -2.0F, 4.0F, 6.0F, 4.0F, new CubeDeformation(0.5F))
				.texOffs(46, 8).addBox(-2.0F, 10.2F, -3.3F, 4.0F, 2.0F, 1.0F, new CubeDeformation(0.45F)), PartPose.ZERO);
		root.addOrReplaceChild("boot_trim", CubeListBuilder.create()
				.texOffs(32, 43).addBox(-2.0F, 5.2F, -2.0F, 4.0F, 1.0F, 4.0F, new CubeDeformation(0.8F)), PartPose.ZERO);
		return LayerDefinition.create(mesh, 64, 64);
	}

	private static void mitten(PartDefinition root, String name, float x, int wide, int u) {
		root.addOrReplaceChild(name, CubeListBuilder.create()
				.texOffs(u, 33).addBox(x, 5.2F, -2.0F, wide, 5.0F, 4.0F, new CubeDeformation(0.45F))
				.texOffs(40, 8).addBox(x + wide / 2.0F - 0.5F, 5.9F, -3.4F, 1.0F, 2.0F, 2.0F, new CubeDeformation(0.25F)), PartPose.ZERO);
		root.addOrReplaceChild(name + "_trim", CubeListBuilder.create()
				.texOffs(u, 42).addBox(x, 4.3F, -2.0F, wide, 1.0F, 4.0F, new CubeDeformation(0.75F)), PartPose.ZERO);
	}
}
