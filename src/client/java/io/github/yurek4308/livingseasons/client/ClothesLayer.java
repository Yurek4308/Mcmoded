package io.github.yurek4308.livingseasons.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import io.github.yurek4308.livingseasons.Clothes;
import io.github.yurek4308.livingseasons.SeasonClock;
import io.github.yurek4308.livingseasons.SeasonConfig;
import io.github.yurek4308.livingseasons.Wardrobe;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.VillagerModel;
import net.minecraft.client.model.geom.EntityModelSet;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.DyedItemColor;

/** Shows warm clothes on players, and puts hats and scarves on villagers in winter. */
public final class ClothesLayer {
	private static final int[] VILLAGE_WOOL = {0xB5473C, 0x3F7FA6, 0x5E8C4A, 0xC99A3A, 0x7A5A96, 0x9A6B45, 0xD6D0C4, 0x48505A};
	/** Not too much at once: a scarf that flies straight up looks odd. */
	private static final float MOST_SWING = 1.1F;

	private static ClothesModel model;

	private ClothesLayer() {
	}

	static void bake(EntityModelSet models) {
		model = new ClothesModel(models.bakeLayer(ClothesModel.LAYER));
	}

	private static int colorOf(ItemStack stack, Clothes kind) {
		return DyedItemColor.getOrDefault(stack, kind.color);
	}

	private static void hang(float swing, float swingAmount, float age, float lean) {
		float run = Math.min(1.0F, swingAmount);
		model.tail.xRot = Mth.clamp(0.15F - lean - run * 0.55F + Mth.sin(swing * 0.66F) * 0.12F * run + Mth.sin(age * 0.07F) * 0.03F, -MOST_SWING, 0.2F);
		model.tail.zRot = Mth.cos(age * 0.05F) * 0.03F + Mth.sin(swing * 0.5F) * 0.1F * run;
	}

	static final class OnPlayer extends RenderLayer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> {
		OnPlayer(RenderLayerParent<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> parent) {
			super(parent);
		}

		@Override
		public void render(PoseStack poses, MultiBufferSource buffers, int light, AbstractClientPlayer player, float swing, float swingAmount,
				float partialTick, float age, float headYaw, float headPitch) {
			if (!SeasonConfig.get().showClothes || player.isInvisible()) {
				return;
			}
			int overlay = LivingEntityRenderer.getOverlayCoords(player, 0.0F);
			PlayerModel<AbstractClientPlayer> body = getParentModel();
			boolean slim = player.getSkin().model() == PlayerSkin.Model.SLIM;
			for (Clothes kind : Clothes.values()) {
				ItemStack stack = Wardrobe.worn(player, kind);
				if (stack.isEmpty()) {
					continue;
				}
				VertexConsumer buffer = buffers.getBuffer(ClothesModel.TYPE);
				int color = colorOf(stack, kind);
				switch (kind) {
					case HAT -> {
						// Over a helmet it has to be a little larger.
						float size = player.getItemBySlot(EquipmentSlot.HEAD).isEmpty() ? 1.0F : 1.15F;
						on(poses, body.head, size, model.hat, buffer, light, overlay, color);
						float snow = SnowCover.on(player);
						if (snow > 0.03F) {
							on(poses, body.head, size * 1.01F, model.hat, SnowCover.settling(buffers, snow), light, OverlayTexture.NO_OVERLAY, 0xFFFFFF);
						}
					}
					case SCARF -> {
						hang(swing, swingAmount, age, body.crouching ? 0.45F : 0.0F);
						on(poses, body.body, player.getItemBySlot(EquipmentSlot.CHEST).isEmpty() ? 1.0F : 1.06F, model.scarf, buffer, light, overlay, color);
					}
					case MITTENS -> {
						on(poses, body.rightArm, 1.0F, model.mitten(true, slim), buffer, light, overlay, color);
						on(poses, body.leftArm, 1.0F, model.mitten(false, slim), buffer, light, overlay, color);
					}
					case BOOTS -> {
						on(poses, body.rightLeg, 1.0F, model.boot, buffer, light, overlay, color);
						on(poses, body.leftLeg, 1.0F, model.boot, buffer, light, overlay, color);
					}
				}
			}
		}
	}

	private static void on(PoseStack poses, ModelPart limb, float size, ClothesModel.Piece piece, VertexConsumer buffer, int light, int overlay, int color) {
		poses.pushPose();
		limb.translateAndRotate(poses);
		poses.scale(size, size, size);
		piece.render(poses, buffer, light, overlay, color);
		poses.popPose();
	}

	/** The own arm as one sees it oneself. */
	public static void renderHand(PoseStack poses, MultiBufferSource buffers, int light, AbstractClientPlayer player, ModelPart arm, boolean right) {
		ItemStack mittens = Wardrobe.worn(player, Clothes.MITTENS);
		if (model != null && !mittens.isEmpty() && SeasonConfig.get().showClothes) {
			on(poses, arm, 1.0F, model.mitten(right, player.getSkin().model() == PlayerSkin.Model.SLIM), buffers.getBuffer(ClothesModel.TYPE), light,
					OverlayTexture.NO_OVERLAY, colorOf(mittens, Clothes.MITTENS));
		}
	}

	static final class OnVillager<T extends LivingEntity, M extends VillagerModel<T>> extends RenderLayer<T, M> {
		OnVillager(RenderLayerParent<T, M> parent) {
			super(parent);
		}

		@Override
		public void render(PoseStack poses, MultiBufferSource buffers, int light, T villager, float swing, float swingAmount, float partialTick,
				float age, float headYaw, float headPitch) {
			if (!SeasonConfig.get().dressedVillagers || villager.isInvisible() || !isWinterFor(villager)) {
				return;
			}
			int overlay = LivingEntityRenderer.getOverlayCoords(villager, 0.0F);
			int taste = Math.floorMod(villager.getUUID().hashCode(), 4096);
			VertexConsumer buffer = buffers.getBuffer(ClothesModel.TYPE);
			poses.pushPose();
			getParentModel().getHead().translateAndRotate(poses);
			// Their heads are two dots higher, and the hat of their trade has to fit below.
			poses.translate(0.0F, -2.0F / 16.0F, 0.0F);
			poses.scale(1.06F, 1.0F, 1.06F);
			model.hat.render(poses, buffer, light, overlay, VILLAGE_WOOL[taste % 8]);
			float snow = SnowCover.on(villager);
			if (snow > 0.03F) {
				model.hat.render(poses, SnowCover.settling(buffers, snow), light, OverlayTexture.NO_OVERLAY, 0xFFFFFF);
			}
			poses.popPose();
			if (taste / 8 % 4 != 0) {
				hang(swing, swingAmount, age, 0.0F);
				poses.pushPose();
				poses.translate(0.0F, 0.02F, 0.0F);
				poses.scale(1.02F, 1.05F, 1.06F);
				model.scarf.render(poses, buffers.getBuffer(ClothesModel.TYPE), light, overlay, VILLAGE_WOOL[taste / 32 % 8]);
				poses.popPose();
			}
		}
	}

	private static boolean isWinterFor(Entity entity) {
		return SeasonClock.isRunning() && SeasonClock.isCold(entity.level().getBiome(entity.blockPosition()).value(), entity.blockPosition());
	}

	/** Whether this renderer draws somebody who could wear something. */
	@SuppressWarnings({"unchecked", "rawtypes"})
	static RenderLayer<?, ?> layerFor(LivingEntityRenderer<?, ?> renderer) {
		// Witches have the same body, but a hat of their own.
		if (renderer.getModel() != null && renderer.getModel().getClass() == VillagerModel.class) {
			return new OnVillager((RenderLayerParent) renderer);
		}
		if (renderer.getModel() instanceof PlayerModel<?> && renderer instanceof PlayerRenderer player) {
			return new OnPlayer(player);
		}
		return null;
	}

	/** What boots somebody leaves prints with. */
	static boolean hasFeltBoots(Entity entity) {
		return entity instanceof Player && Wardrobe.wears(entity, Clothes.BOOTS);
	}

}
