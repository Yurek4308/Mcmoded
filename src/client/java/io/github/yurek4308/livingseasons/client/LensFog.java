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
 * Whoever comes in from a long while in a hard frost into a warm room sees the world through a light mist for a few seconds, as if
 * the eyes were glasses that fog up. It comes over slowly, clears by itself, and not again for a few minutes.
 */
final class LensFog {
	private static final ResourceLocation PICTURE = LivingSeasons.id("textures/misc/lens_fog.png");
	private static final int SIZE = 256;
	/** Ticks the mist takes to come over the eyes, so that it does not snap on. */
	private static final float COMES = 30.0F;
	/** Ticks it takes to clear again. */
	private static final float CLEARS = 8.0F * 20.0F;
	/** Seconds out in a hard frost before coming in mists the eyes at all. */
	private static final int COLD_FIRST = 90;
	/** Ticks after a misting before the next one. */
	private static final int AGAIN_AFTER = 6000;

	private static float fog;
	private static float before;
	private static float peak;
	private static boolean rising;
	private static int coldSeconds;
	private static int sinceLast = AGAIN_AFTER;
	private static int countdown;

	private LensFog() {
	}

	static void reset() {
		fog = 0.0F;
		before = 0.0F;
		peak = 0.0F;
		rising = false;
		coldSeconds = 0;
		sinceLast = AGAIN_AFTER;
	}

	static void tick(Minecraft client, ClientLevel level, BlockPos eye) {
		before = fog;
		sinceLast++;
		if (rising) {
			fog = Math.min(peak, fog + peak / COMES);
			rising = fog < peak;
		} else {
			fog = Math.max(0.0F, fog - Math.max(peak, 0.1F) / CLEARS);
		}
		if (countdown-- > 0 || client.player == null || client.player.isInWater()) {
			return;
		}
		countdown = 20;
		float now = Climate.temperature(level, eye);
		boolean outside = Climate.isOutside(level, eye);
		if (outside && now <= -6.0F) {
			coldSeconds = Math.min(coldSeconds + 1, 600);
		} else if (outside) {
			coldSeconds = Math.max(0, coldSeconds - 2);
		}
		// Only on coming in under a roof after a good while in a hard frost, and not again for a few minutes.
		if (SeasonConfig.get().lensFog && !outside && now >= 12.0F && coldSeconds >= COLD_FIRST && sinceLast >= AGAIN_AFTER) {
			peak = Mth.clamp(0.3F + coldSeconds / 1200.0F, 0.3F, 0.6F);
			rising = true;
			sinceLast = 0;
			coldSeconds = 0;
		}
		if (!outside && now >= 12.0F) {
			coldSeconds = 0;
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
		graphics.setColor(1.0F, 1.0F, 1.0F, alpha * 0.75F);
		graphics.blit(PICTURE, 0, 0, graphics.guiWidth(), graphics.guiHeight(), 0.0F, 0.0F, SIZE, SIZE, SIZE, SIZE);
		graphics.setColor(1.0F, 1.0F, 1.0F, 1.0F);
		RenderSystem.disableBlend();
	}
}
