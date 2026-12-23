package io.github.yurek4308.livingseasons.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import io.github.yurek4308.livingseasons.Clothes;
import io.github.yurek4308.livingseasons.Climate;
import io.github.yurek4308.livingseasons.ColdThings;
import io.github.yurek4308.livingseasons.ClothesItem;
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
import net.minecraft.world.entity.npc.AbstractVillager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.DyedItemColor;

/** Shows clothes on players, and dresses villagers for winter and summer. */
public final class ClothesLayer {
	private static final int[] VILLAGE_WOOL = {0xB5473C, 0x3F7FA6, 0x5E8C4A, 0xC99A3A, 0x7A5A96, 0x9A6B45, 0xD6D0C4, 0x48505A};
	/** Not too much at once: a scarf that flies straight up looks odd. */
	private static final float MOST_SWING = 1.1F;
	/** The narrowest part of a hat that carries a heap of snow, in dots. */
	private static final float HAT_BROAD = 4.7F;
	/** Less snow stays on a hat, so that one still sees which hat it is. */
	private static final float ON_HATS = 0.6F;

	private static ClothesModel model;
	private static LightClothesModel summer;
	private static VillagerWear wear;
	private static SkiModel skis;
	/** Oilcloth for hoods in the rain, and cotton prints for kerchiefs. */
	private static final int[] OILCLOTH = {0x5E6B3A, 0x8A6A2E, 0x3E5560, 0x6E3A2E};
	private static final int[] PRINTS = {0xC8382E, 0x2E5CA8, 0xE8E0D0, 0xD8A030, 0x3E8A4E};

	private ClothesLayer() {
	}

	static void bake(EntityModelSet models) {
		model = new ClothesModel(models.bakeLayer(ClothesModel.LAYER));
		summer = new LightClothesModel(models.bakeLayer(LightClothesModel.LAYER));
		wear = new VillagerWear(models.bakeLayer(VillagerWear.LAYER));
		skis = new SkiModel(models.bakeLayer(SkiModel.LAYER));
	}

	private static int colorOf(ItemStack stack, ClothesItem item) {
		return DyedItemColor.getOrDefault(stack, item.color);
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
				if (!(stack.getItem() instanceof ClothesItem item)) {
					continue;
				}
				if (kind == Clothes.UNDER) {
					SuitModel.render(player, body, slim, poses, buffers, light, overlay, stack, colorOf(stack, item));
					continue;
				}
				if (item.isLight()) {
					light(poses, buffers, light, overlay, player, body, kind, slim, colorOf(stack, item));
					continue;
				}
				VertexConsumer buffer = buffers.getBuffer(ClothesModel.TYPE);
				int color = colorOf(stack, item);
				switch (kind) {
					case HAT -> {
						// Over a helmet it has to be a little larger.
						float size = player.getItemBySlot(EquipmentSlot.HEAD).isEmpty() ? 1.0F : 1.15F;
						on(poses, body.head, size, model.hat, buffer, light, overlay, color);
						float snow = SnowCover.on(player);
						if (snow > 0.03F) {
							snowOn(poses, buffers, light, body.head, size * 1.01F, model.hat, snow, player.getId());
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
						boolean onSkis = stack.is(ColdThings.SKIS);
						// Skis come with plain dark boots in their bindings.
						int boots = onSkis ? 0x4A3A30 : color;
						on(poses, body.rightLeg, 1.0F, model.boot, buffer, light, overlay, boots);
						on(poses, body.leftLeg, 1.0F, model.boot, buffer, light, overlay, boots);
						if (onSkis) {
							float lift = SkiModel.liftOverSnow(player);
							skis.render(poses, buffers, light, overlay, body.rightLeg, lift);
							skis.render(poses, buffers, light, overlay, body.leftLeg, lift);
						}
					}
					case UNDER -> { }
				}
			}
		}
	}

	private static void light(PoseStack poses, MultiBufferSource buffers, int lightmap, int overlay, AbstractClientPlayer player,
			PlayerModel<AbstractClientPlayer> body, Clothes place, boolean slim, int color) {
		VertexConsumer buffer = buffers.getBuffer(LightClothesModel.TYPE);
		switch (place) {
			case HAT -> {
				float size = player.getItemBySlot(EquipmentSlot.HEAD).isEmpty() ? 1.0F : 1.15F;
				on(poses, body.head, size, summer.hat, buffer, lightmap, overlay, color);
				float snow = SnowCover.on(player);
				if (snow > 0.03F) {
					snowOn(poses, buffers, lightmap, body.head, size * 1.01F, summer.hat, snow, player.getId());
				}
			}
			case SCARF -> {
				on(poses, body.body, 1.0F, summer.shirt, buffer, lightmap, overlay, color);
				on(poses, body.rightArm, 1.0F, summer.sleeve(true, slim), buffer, lightmap, overlay, color);
				on(poses, body.leftArm, 1.0F, summer.sleeve(false, slim), buffer, lightmap, overlay, color);
			}
			case BOOTS -> {
				on(poses, body.rightLeg, 1.0F, summer.sandal, buffer, lightmap, overlay, color);
				on(poses, body.leftLeg, 1.0F, summer.sandal, buffer, lightmap, overlay, color);
			}
			default -> { }
		}
	}

	private static void snowOn(PoseStack poses, MultiBufferSource buffers, int light, ModelPart limb, float size, ClothesModel.Piece piece, float snow, int seed) {
		SnowCover.cover(poses, buffers, light, snow * ON_HATS, 0.5F, 0.3F, 0.0F, HAT_BROAD, seed,
				out -> on(poses, limb, size, piece, out, light, OverlayTexture.NO_OVERLAY, 0xFFFFFF));
	}

	/** Whether clothes cover the head, so that snow lies on them and not on the hair. */
	static boolean wearsHat(Entity entity) {
		return entity instanceof Player player && SeasonConfig.get().showClothes && Wardrobe.wears(player, Clothes.HAT);
	}

	static boolean wearsWinterHat(LivingEntity entity) {
		return entity instanceof AbstractVillager && SeasonConfig.get().dressedVillagers && SeasonClock.isRunning() && isWinterFor(entity);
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
		if (model == null || !SeasonConfig.get().showClothes) {
			return;
		}
		boolean slim = player.getSkin().model() == PlayerSkin.Model.SLIM;
		ItemStack suit = Wardrobe.worn(player, Clothes.UNDER);
		if (suit.getItem() instanceof ClothesItem item) {
			SuitModel.renderArm(player, arm, right, slim, poses, buffers, light, suit, colorOf(suit, item));
		}
		ItemStack mittens = Wardrobe.worn(player, Clothes.MITTENS);
		if (mittens.getItem() instanceof ClothesItem item) {
			on(poses, arm, 1.0F, model.mitten(right, slim), buffers.getBuffer(ClothesModel.TYPE), light, OverlayTexture.NO_OVERLAY, colorOf(mittens, item));
		}
		ItemStack shirt = Wardrobe.worn(player, Clothes.SCARF);
		if (shirt.getItem() instanceof ClothesItem item && item.isLight()) {
			on(poses, arm, 1.0F, summer.sleeve(right, slim), buffers.getBuffer(LightClothesModel.TYPE), light, OverlayTexture.NO_OVERLAY,
					colorOf(shirt, item));
		}
	}

	static final class OnVillager<T extends LivingEntity, M extends VillagerModel<T>> extends RenderLayer<T, M> {
		OnVillager(RenderLayerParent<T, M> parent) {
			super(parent);
		}

		@Override
		public void render(PoseStack poses, MultiBufferSource buffers, int light, T villager, float swing, float swingAmount, float partialTick,
				float age, float headYaw, float headPitch) {
			if (!SeasonConfig.get().dressedVillagers || villager.isInvisible() || !SeasonClock.isRunning()) {
				return;
			}
			int overlay = LivingEntityRenderer.getOverlayCoords(villager, 0.0F);
			int taste = Math.floorMod(villager.getUUID().hashCode(), 4096);
			boolean winter = isWinterFor(villager);
			if (!winter && villager.level().isRainingAt(villager.blockPosition().above(2))) {
				// Caught out in the rain: a hood of oilcloth instead of any hat.
				wear.hood(poses, buffers, light, overlay, getParentModel(), OILCLOTH[taste / 16 % OILCLOTH.length]);
				return;
			}
			if (isSummerFor(villager) && taste % 4 == 0) {
				wear.kerchief(poses, buffers, light, overlay, getParentModel(), PRINTS[taste / 4 % PRINTS.length]);
			}
			if (isSummerFor(villager) && taste % 4 != 0) {
				poses.pushPose();
				getParentModel().getHead().translateAndRotate(poses);
				poses.translate(0.0F, -2.0F / 16.0F, 0.0F);
				poses.scale(1.06F, 1.0F, 1.06F);
				summer.hat.render(poses, buffers.getBuffer(LightClothesModel.TYPE), light, overlay, 0xE2C06A);
				poses.popPose();
			}
			if (!winter) {
				return;
			}
			if (taste % 3 != 0) {
				wear.mittens(poses, buffers, light, overlay, getParentModel(), VILLAGE_WOOL[(taste / 3 + 5) % 8]);
			}
			if (taste % 2 == 0 && Climate.outdoorTemperature(villager.level(), villager.blockPosition()) < -8.0F) {
				// In a hard frost a sheepskin vest over the robe.
				wear.vest(poses, buffers, light, overlay, getParentModel());
			}
			VertexConsumer buffer = buffers.getBuffer(ClothesModel.TYPE);
			poses.pushPose();
			getParentModel().getHead().translateAndRotate(poses);
			// Their heads are two dots higher, and the hat of their trade has to fit below.
			poses.translate(0.0F, -2.0F / 16.0F, 0.0F);
			poses.scale(1.06F, 1.0F, 1.06F);
			model.hat.render(poses, buffer, light, overlay, VILLAGE_WOOL[taste % 8]);
			float snow = SnowCover.on(villager);
			if (snow > 0.03F) {
				SnowCover.cover(poses, buffers, light, snow * ON_HATS, 0.5F, 0.3F, 0.0F, HAT_BROAD, villager.getId(),
						out -> model.hat.render(poses, out, light, OverlayTexture.NO_OVERLAY, 0xFFFFFF));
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
		return SeasonClock.isCold(entity.level().getBiome(entity.blockPosition()).value(), entity.blockPosition());
	}

	private static boolean isSummerFor(Entity entity) {
		return SeasonClock.year() > 1.1F && SeasonClock.year() < 2.1F && entity.level().getBiome(entity.blockPosition()).value().getBaseTemperature() > 0.4F;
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

	/** Felt boots and sandals leave smooth prints. */
	static boolean hasSmoothSoles(Entity entity) {
		return entity instanceof Player && Wardrobe.wears(entity, Clothes.BOOTS);
	}

}
