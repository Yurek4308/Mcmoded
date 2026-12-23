package io.github.yurek4308.livingseasons.client;

import com.mojang.blaze3d.systems.RenderSystem;
import io.github.yurek4308.livingseasons.Climate;
import io.github.yurek4308.livingseasons.LivingSeasons;
import io.github.yurek4308.livingseasons.SeasonConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

/**
 * Whoever comes in from a hard frost into a warm room sees the world through mist for a few seconds, as if the eyes were glasses
 * that fog up. It clears by itself, and only comes again after another while out in the cold.
 */
final class LensFog {
	private static final ResourceLocation PICTURE = LivingSeasons.id("textures/misc/lens_fog.png");
	private static final int SIZE = 256;
	/** Seconds of mist after the biggest jump in warmth. */
	private static final float LASTS = 9.0F * 20.0F;

	/** The coldest of the last half minute, forgotten slowly. */
	private static float coldest = 20.0F;
	private static float fog;
	private static float before;
	private static int countdown;

	private LensFog() {
	}

	static void reset() {
		coldest = 20.0F;
		fog = 0.0F;
		before = 0.0F;
	}

	static void tick(Minecraft client, ClientLevel level, BlockPos eye) {
		before = fog;
		fog = Math.max(0.0F, fog - 1.0F / LASTS);
		if (countdown-- > 0 || client.player == null || client.player.isInWater()) {
			return;
		}
		countdown = 10;
		float now = Climate.temperature(level, eye);
		// After half a minute in the warmth the cold is forgotten.
		coldest = Math.min(Mth.lerp(0.04F, coldest, now), now);
		// Only on coming in under a roof: the weather or the season turning warm outside does not fog the eyes.
		if (SeasonConfig.get().breath && now >= 10.0F && coldest <= -4.0F && now - coldest >= 15.0F && !Climate.isOutside(level, eye)) {
			fog = Math.max(fog, Mth.clamp((now - coldest - 12.0F) / 14.0F, 0.5F, 1.0F));
			coldest = now;
		}
	}

	static void render(GuiGraphics graphics, float partialTick) {
		Minecraft client = Minecraft.getInstance();
		float shown = Mth.lerp(partialTick, before, fog);
		if (shown <= 0.01F || !client.options.getCameraType().isFirstPerson()) {
			return;
		}
		// Thick at first, then clearing from the middle out.
		float alpha = Mth.clamp(shown * 1.25F, 0.0F, 1.0F);
		alpha = alpha * alpha * (3.0F - 2.0F * alpha);
		RenderSystem.enableBlend();
		graphics.setColor(1.0F, 1.0F, 1.0F, alpha * 0.9F);
		graphics.blit(PICTURE, 0, 0, graphics.guiWidth(), graphics.guiHeight(), 0.0F, 0.0F, SIZE, SIZE, SIZE, SIZE);
		graphics.setColor(1.0F, 1.0F, 1.0F, 1.0F);
		RenderSystem.disableBlend();
	}
}
