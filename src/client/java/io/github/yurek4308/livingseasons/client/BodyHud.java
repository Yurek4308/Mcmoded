package io.github.yurek4308.livingseasons.client;

import io.github.yurek4308.livingseasons.BodyPayload;
import io.github.yurek4308.livingseasons.LivingSeasons;
import io.github.yurek4308.livingseasons.SeasonConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;

/** A small picture beside the hotbar, from a flame to a snowflake, that appears as soon as it gets cold. */
final class BodyHud {
	private static final ResourceLocation ICONS = LivingSeasons.id("textures/gui/body.png");
	private static final int ICON = 16;
	/** Flame, embers, pale, frost, snowflake and drop, side by side. */
	private static final int ICONS_WIDE = 6 * ICON;
	private static final int STATES = 5;
	private static final float SHIVERING = 0.6F;
	private static final long ADVICE_TICKS = 6000L;

	private static BodyPayload body = BodyPayload.FINE;
	private static float shown;
	private static long advised = -ADVICE_TICKS;

	private BodyHud() {
	}

	static void reset() {
		body = BodyPayload.FINE;
		shown = 0.0F;
		advised = -ADVICE_TICKS;
	}

	static BodyPayload body() {
		return body;
	}

	static void receive(Minecraft client, BodyPayload news) {
		boolean begins = news.heat() < SHIVERING && body.heat() >= SHIVERING;
		body = news;
		if (begins && client.level != null && client.level.getGameTime() - advised > ADVICE_TICKS) {
			advised = client.level.getGameTime();
			client.gui.setOverlayMessage(Component.translatable("livingseasons.message.freezing"), false);
		}
	}

	static void render(Minecraft client, GuiGraphics graphics) {
		LocalPlayer player = client.player;
		if (player == null || client.options.hideGui || player.isSpectator() || !SeasonConfig.get().bodyIcon) {
			return;
		}
		boolean matters = body.heat() < 0.97F || body.soaked() > 0.15F || body.felt() < body.comfort() + 3.0F;
		shown = Mth.approach(shown, matters && !player.isCreative() ? 1.0F : 0.0F, 0.08F);
		if (shown <= 0.02F) {
			return;
		}
		boolean besideHand = !player.getOffhandItem().isEmpty() && player.getMainArm() == HumanoidArm.RIGHT;
		int x = graphics.guiWidth() / 2 - 91 - (besideHand ? 29 : 0) - 26;
		int y = graphics.guiHeight() - 19 + Math.round((1.0F - shown) * 22.0F);
		int state = Mth.clamp((int) ((1.0F - body.heat()) * STATES), 0, STATES - 1);
		graphics.fill(x - 2, y - 2, x + ICON + 7, y + ICON + 2, 0x90101820);
		// Trembles when it gets serious.
		int tremble = body.heat() < 0.3F && player.tickCount % 4 < 2 ? 1 : 0;
		graphics.blit(ICONS, x + tremble, y, state * ICON, 0.0F, ICON, ICON, ICONS_WIDE, ICON);
		if (body.soaked() > 0.15F) {
			graphics.blit(ICONS, x + 5, y + 4, STATES * ICON, 0.0F, ICON, ICON, ICONS_WIDE, ICON);
		}
		int full = Math.round(body.heat() * ICON);
		graphics.fill(x + ICON + 1, y, x + ICON + 5, y + ICON, 0xFF0A0E12);
		int color = body.heat() > SHIVERING ? 0xFFF0A030 : body.heat() > 0.3F ? 0xFF8CC4F0 : 0xFF4C8CE0;
		graphics.fill(x + ICON + 2, y + ICON - full, x + ICON + 4, y + ICON, color);
	}
}
