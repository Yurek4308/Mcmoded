package io.github.yurek4308.livingseasons.client;

import com.mojang.blaze3d.vertex.PoseStack;
import io.github.yurek4308.livingseasons.BrownBear;
import io.github.yurek4308.livingseasons.LivingSeasons;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.PolarBearRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.animal.PolarBear;

/** A brown bear: the shape of the game's bear in a coat of its own, lying low and flat while it sleeps through the winter. */
final class BrownBearRenderer extends PolarBearRenderer {
	private static final ResourceLocation TEXTURE = LivingSeasons.id("textures/entity/brown_bear.png");

	BrownBearRenderer(EntityRendererProvider.Context context) {
		super(context);
	}

	@Override
	public ResourceLocation getTextureLocation(PolarBear bear) {
		return TEXTURE;
	}

	@Override
	protected void scale(PolarBear bear, PoseStack pose, float partialTick) {
		super.scale(bear, pose, partialTick);
		if (bear instanceof BrownBear brown && brown.isHibernating()) {
			pose.scale(1.1F, 0.6F, 1.1F);
		}
	}
}
