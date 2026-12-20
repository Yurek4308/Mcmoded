package io.github.yurek4308.livingseasons.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import io.github.yurek4308.livingseasons.Clothes;
import io.github.yurek4308.livingseasons.Lining;
import io.github.yurek4308.livingseasons.LivingSeasons;
import io.github.yurek4308.livingseasons.SeasonConfig;
import io.github.yurek4308.livingseasons.SeasonItems;
import io.github.yurek4308.livingseasons.Wardrobe;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.EntityModelSet;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;

/** Wool or fur below the armour looks out at the edges: around the face, at the collar, the cuffs and the boots. */
final class LiningLayer<T extends LivingEntity, M extends HumanoidModel<T>> extends RenderLayer<T, M> {
	static final ModelLayerLocation LAYER = new ModelLayerLocation(LivingSeasons.id("lining"), "main");
	private static final RenderType TYPE = RenderType.entityCutoutNoCull(LivingSeasons.id("textures/entity/lining.png"));

	private static ModelPart root;

	LiningLayer(RenderLayerParent<T, M> parent) {
		super(parent);
	}

	static void bake(EntityModelSet models) {
		root = models.bakeLayer(LAYER);
	}

	static LayerDefinition createLayer() {
		MeshDefinition mesh = new MeshDefinition();
		PartDefinition parts = mesh.getRoot();
		parts.addOrReplaceChild("cap", CubeListBuilder.create()
				.texOffs(0, 0).addBox(-4.0F, -7.2F, -4.0F, 8.0F, 2.0F, 8.0F, new CubeDeformation(1.35F, 0.0F, 1.35F))
				.texOffs(0, 10).addBox(-5.4F, -5.2F, -2.5F, 1.0F, 5.0F, 5.0F)
				.texOffs(12, 10).addBox(4.4F, -5.2F, -2.5F, 1.0F, 5.0F, 5.0F), PartPose.ZERO);
		parts.addOrReplaceChild("coat", CubeListBuilder.create()
				.texOffs(0, 20).addBox(-4.0F, -0.9F, -2.0F, 8.0F, 2.0F, 4.0F, new CubeDeformation(1.3F, 0.0F, 1.5F))
				.texOffs(0, 28).addBox(-4.0F, 11.2F, -2.0F, 8.0F, 2.0F, 4.0F, new CubeDeformation(1.14F, -0.2F, 1.14F))
				.texOffs(28, 20).addBox(-1.0F, 1.1F, -3.4F, 2.0F, 10.0F, 1.0F), PartPose.ZERO);
		parts.addOrReplaceChild("right_cuff", cuff(-3.0F, 4), PartPose.ZERO);
		parts.addOrReplaceChild("left_cuff", cuff(-1.0F, 4), PartPose.ZERO);
		parts.addOrReplaceChild("slim_right_cuff", cuff(-2.0F, 3), PartPose.ZERO);
		parts.addOrReplaceChild("slim_left_cuff", cuff(-1.0F, 3), PartPose.ZERO);
		parts.addOrReplaceChild("boot", CubeListBuilder.create()
				.texOffs(0, 36).addBox(-2.0F, 5.2F, -2.0F, 4.0F, 2.0F, 4.0F, new CubeDeformation(1.25F, 0.0F, 1.25F)), PartPose.ZERO);
		return LayerDefinition.create(mesh, 64, 64);
	}

	private static CubeListBuilder cuff(float x, int wide) {
		return CubeListBuilder.create().texOffs(20, 36).addBox(x, 3.2F, -2.0F, wide, 2.0F, 4.0F, new CubeDeformation(1.16F, -0.15F, 1.16F));
	}

	@Override
	public void render(PoseStack poses, MultiBufferSource buffers, int light, T wearer, float swing, float swingAmount, float partialTick, float age,
			float headYaw, float headPitch) {
		if (root == null || !SeasonConfig.get().showClothes || wearer.isInvisible() || getParentModel().young) {
			return;
		}
		M body = getParentModel();
		int cap = colorIn(wearer, EquipmentSlot.HEAD);
		if (cap >= 0 && Wardrobe.worn(wearer, Clothes.HAT).isEmpty()) {
			draw(poses, buffers, light, body.head, "cap", cap);
		}
		int coat = colorIn(wearer, EquipmentSlot.CHEST);
		if (coat >= 0) {
			String slim = wearer instanceof AbstractClientPlayer player && player.getSkin().model() == PlayerSkin.Model.SLIM ? "slim_" : "";
			draw(poses, buffers, light, body.body, "coat", coat);
			draw(poses, buffers, light, body.rightArm, slim + "right_cuff", coat);
			draw(poses, buffers, light, body.leftArm, slim + "left_cuff", coat);
		}
		int boots = colorIn(wearer, EquipmentSlot.FEET);
		if (boots >= 0) {
			draw(poses, buffers, light, body.rightLeg, "boot", boots);
			draw(poses, buffers, light, body.leftLeg, "boot", boots);
		}
	}

	private static int colorIn(LivingEntity wearer, EquipmentSlot slot) {
		ItemStack armor = wearer.getItemBySlot(slot);
		Lining lining = Lining.in(armor);
		if (lining != null) {
			return lining.color() & 0xFFFFFF;
		}
		ItemStack suit = Wardrobe.worn(wearer, Clothes.UNDER);
		int fur = suit.is(SeasonItems.WOOL_UNDERSUIT) ? 0xF4EEE2 : suit.is(SeasonItems.FUR_UNDERSUIT) ? 0xE4D2B4 : suit.is(SeasonItems.ICE_UNDERSUIT) ? 0xA9D4F8 : -1;
		return fur < 0 || Lining.needed(armor) == 0 ? -1 : fur;
	}

	private static void draw(PoseStack poses, MultiBufferSource buffers, int light, ModelPart limb, String part, int color) {
		VertexConsumer buffer = buffers.getBuffer(TYPE);
		poses.pushPose();
		limb.translateAndRotate(poses);
		root.getChild(part).render(poses, buffer, light, OverlayTexture.NO_OVERLAY, 0xFF000000 | color);
		poses.popPose();
	}
}
