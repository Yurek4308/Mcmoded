package io.github.yurek4308.livingseasons.client;

import io.github.yurek4308.livingseasons.HammockSeat;
import io.github.yurek4308.livingseasons.Naps;
import io.github.yurek4308.livingseasons.SeasonConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.util.Mth;
import net.minecraft.world.level.GameRules;

/** The view gets dark while one falls asleep in a hammock by day, as it does in bed, and opens again afterwards. */
final class NapVeil {
	/** Ticks of just lying there first. */
	private static final float AWAKE = 45.0F;
	private static final float DARKEST = 0.86F;
	private static final float OPENING = 0.09F;
	private static final int NIGHT = 0x101020;

	private static float dark;
	private static float darkBefore;

	private NapVeil() {
	}

	static void tick(Minecraft client) {
		darkBefore = dark;
		boolean napping = client.player != null && client.player.getVehicle() instanceof HammockSeat && SeasonConfig.get().hammockNaps && client.level.isDay()
				&& Naps.wakeUpTime(client.level.getDayTime()) >= 0L && client.level.getGameRules().getInt(GameRules.RULE_PLAYERS_SLEEPING_PERCENTAGE) <= 100;
		dark = napping ? Math.max(dark, Mth.clamp((client.player.getVehicle().tickCount - AWAKE) / (Naps.NAP - AWAKE), 0.0F, 1.0F)) : Math.max(0.0F, dark - OPENING);
	}

	static void render(GuiGraphics graphics, float partialTick) {
		float now = Mth.lerp(partialTick, darkBefore, dark) * DARKEST;
		if (now > 0.01F) {
			graphics.fill(RenderType.guiOverlay(), 0, 0, graphics.guiWidth(), graphics.guiHeight(), Math.round(now * 255.0F) << 24 | NIGHT);
		}
	}
}
