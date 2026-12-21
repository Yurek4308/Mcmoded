package io.github.yurek4308.livingseasons.client;

import com.mojang.blaze3d.vertex.PoseStack;
import io.github.yurek4308.livingseasons.LivingSeasons;
import io.github.yurek4308.livingseasons.SeasonItems;
import io.github.yurek4308.livingseasons.Swimwear;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.EntityModelSet;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

/** The suits below the armour. They lie on the body like a second skin and use the same picture layout. */
final class SuitModel {
	static final ModelLayerLocation WIDE = new ModelLayerLocation(LivingSeasons.id("undersuit"), "main");
	static final ModelLayerLocation SLIM = new ModelLayerLocation(LivingSeasons.id("undersuit"), "slim");
	/** Just over the jacket and the trousers of a skin. */
	private static final CubeDeformation FIT = new CubeDeformation(0.27F);
	private static final int WHITE = -1;
	/** Grey for the tone of the skin. Whoever wears swimwear has bare arms and legs, whatever the picture of the player wears. */
	private static final RenderType BARE = RenderType.entityCutoutNoCull(LivingSeasons.id("textures/entity/bare_skin.png"));

	private static PlayerModel<AbstractClientPlayer> wide;
	private static PlayerModel<AbstractClientPlayer> slim;

	private SuitModel() {
	}

	static LayerDefinition createLayer(boolean slim) {
		return LayerDefinition.create(PlayerModel.createMesh(FIT, slim), 64, 64);
	}

	static void bake(EntityModelSet models) {
		wide = new PlayerModel<>(models.bakeLayer(WIDE), false);
		slim = new PlayerModel<>(models.bakeLayer(SLIM), true);
	}

	private static RenderType type(ItemStack suit, String end) {
		ResourceLocation id = BuiltInRegistries.ITEM.getKey(suit.getItem());
		return RenderType.entityCutoutNoCull(id.withPath("textures/entity/" + id.getPath() + end + ".png"));
	}

	static void render(AbstractClientPlayer player, PlayerModel<AbstractClientPlayer> body, boolean thin, PoseStack poses, MultiBufferSource buffers, int light, int overlay, ItemStack suit, int color) {
		PlayerModel<AbstractClientPlayer> model = thin ? slim : wide;
		body.copyPropertiesTo(model);
		model.setAllVisible(false);
		model.body.visible = body.body.visible;
		model.rightArm.visible = body.rightArm.visible;
		model.leftArm.visible = body.leftArm.visible;
		model.rightLeg.visible = body.rightLeg.visible;
		model.leftLeg.visible = body.leftLeg.visible;
		if (Swimwear.is(suit)) {
			// The shirt stays on with trunks.
			model.body.visible &= suit.is(SeasonItems.SWIMSUIT);
			model.renderToBuffer(poses, buffers.getBuffer(BARE), light, overlay, 0xFF000000 | SkinTone.of(player));
			model.body.visible = body.body.visible;
		}
		model.renderToBuffer(poses, buffers.getBuffer(type(suit, "")), light, overlay, 0xFF000000 | color);
		model.renderToBuffer(poses, buffers.getBuffer(type(suit, "_trim")), light, overlay, WHITE);
	}

	/** The own arm as one sees it oneself. */
	static void renderArm(AbstractClientPlayer player, ModelPart arm, boolean right, boolean thin, PoseStack poses, MultiBufferSource buffers, int light, ItemStack suit, int color) {
		PlayerModel<AbstractClientPlayer> model = thin ? slim : wide;
		ModelPart sleeve = right ? model.rightArm : model.leftArm;
		sleeve.copyFrom(arm);
		sleeve.visible = true;
		if (Swimwear.is(suit)) {
			sleeve.render(poses, buffers.getBuffer(BARE), light, OverlayTexture.NO_OVERLAY, 0xFF000000 | SkinTone.of(player));
			return;
		}
		sleeve.render(poses, buffers.getBuffer(type(suit, "")), light, OverlayTexture.NO_OVERLAY, 0xFF000000 | color);
		sleeve.render(poses, buffers.getBuffer(type(suit, "_trim")), light, OverlayTexture.NO_OVERLAY, WHITE);
	}
}
