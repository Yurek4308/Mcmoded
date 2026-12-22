package io.github.yurek4308.livingseasons.client;

import com.mojang.blaze3d.vertex.PoseStack;
import io.github.yurek4308.livingseasons.SeasonClock;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.Fox;
import net.minecraft.world.entity.animal.Rabbit;

/**
 * Hares and foxes of the north put on a white coat for the winter. Their summer coat pales bit by bit in late autumn, white all through
 * the deep winter, and darkens again in spring. Only where there are seasons, and only the brown ones.
 */
final class WinterCoat<T extends LivingEntity, M extends EntityModel<T>> extends RenderLayer<T, M> {
	private static final ResourceLocation WHITE_RABBIT = ResourceLocation.withDefaultNamespace("textures/entity/rabbit/white.png");
	private static final ResourceLocation SNOW_FOX = ResourceLocation.withDefaultNamespace("textures/entity/fox/snow_fox.png");
	private static final ResourceLocation SNOW_FOX_SLEEPING = ResourceLocation.withDefaultNamespace("textures/entity/fox/snow_fox_sleep.png");

	WinterCoat(RenderLayerParent<T, M> parent) {
		super(parent);
	}

	/** Whether this renderer draws something that changes its coat. */
	static boolean fits(LivingEntityRenderer<?, ?> renderer, net.minecraft.world.entity.EntityType<?> type) {
		return type == net.minecraft.world.entity.EntityType.RABBIT || type == net.minecraft.world.entity.EntityType.FOX;
	}

	/** How white the coat is at this time of the year, 0 to 1. */
	static float whiteness(float year) {
		if (year < 0.0F) {
			return 0.0F;
		}
		float autumn = Mth.clamp((year - 2.75F) / 0.35F, 0.0F, 1.0F);
		float spring = 1.0F - Mth.clamp((year - 0.05F) / 0.35F, 0.0F, 1.0F);
		float coat = year >= 2.0F ? autumn : spring;
		return coat * coat * (3.0F - 2.0F * coat);
	}

	@Override
	public void render(PoseStack poses, MultiBufferSource buffers, int light, T entity, float limbSwing, float limbSwingAmount, float partialTick,
			float age, float headYaw, float headPitch) {
		if (!SeasonClock.isRunning() || entity.isInvisible() || !SeasonClock.hasSeasons(entity.level().getBiome(entity.blockPosition()).value())) {
			return;
		}
		ResourceLocation coat;
		if (entity instanceof Rabbit rabbit && rabbit.getVariant() == Rabbit.Variant.BROWN) {
			coat = WHITE_RABBIT;
		} else if (entity instanceof Fox fox && fox.getVariant() == Fox.Type.RED) {
			coat = fox.isSleeping() ? SNOW_FOX_SLEEPING : SNOW_FOX;
		} else {
			return;
		}
		float white = whiteness(SeasonClock.year());
		if (white <= 0.02F) {
			return;
		}
		int color = Math.round(white * 255.0F) << 24 | 0xFFFFFF;
		getParentModel().renderToBuffer(poses, buffers.getBuffer(RenderType.entityTranslucent(coat)), light,
				LivingEntityRenderer.getOverlayCoords(entity, 0.0F), color);
	}
}
