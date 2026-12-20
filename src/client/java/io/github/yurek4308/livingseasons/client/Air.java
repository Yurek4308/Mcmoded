package io.github.yurek4308.livingseasons.client;

import io.github.yurek4308.livingseasons.Eclipse;
import io.github.yurek4308.livingseasons.Happening;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.util.Mth;

/** The colour of the air in the distance while something special goes on. */
public final class Air {
	private static final float[] DARK_NOON = {0.075F, 0.085F, 0.17F};

	private Air() {
	}

	/** Changes red, green and blue of the fog. */
	public static void tint(ClientLevel level, float partialTick, float[] color) {
		if (Happening.ECLIPSE.isOn(level)) {
			blend(color, DARK_NOON, 0.94F * Eclipse.darkness(level, partialTick));
		}
	}

	static void blend(float[] color, float[] other, float amount) {
		for (int i = 0; i < 3; i++) {
			color[i] = Mth.lerp(amount, color[i], other[i]);
		}
	}

	/** Shader packs light the world by the hour alone, so for them the darkness lies over the picture. */
	static void renderVeil(GuiGraphics graphics, float partialTick) {
		ClientLevel level = Minecraft.getInstance().level;
		if (level == null || !ShaderSupport.isActive()) {
			return;
		}
		float darkness = Eclipse.darkness(level, partialTick);
		if (darkness > 0.0F) {
			veil(graphics, 0x060A1C, 0.66F * darkness);
		}
	}

	private static void veil(GuiGraphics graphics, int color, float strength) {
		graphics.fill(0, 0, graphics.guiWidth(), graphics.guiHeight(), Math.round(Mth.clamp(strength, 0.0F, 1.0F) * 255.0F) << 24 | color);
	}
}
