package io.github.yurek4308.livingseasons.client;

import io.github.yurek4308.livingseasons.Eclipse;
import io.github.yurek4308.livingseasons.EndTime;
import io.github.yurek4308.livingseasons.Happening;
import io.github.yurek4308.livingseasons.NetherTime;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.util.Mth;

/** The colour of the air in the distance while something special goes on. */
public final class Air {
	private static final float[] DARK_NOON = {0.075F, 0.085F, 0.17F};

	private static final float[] BLUE_HAZE = {0.105F, 0.165F, 0.265F};
	private static final float[] GREAT_HEAT = {0.43F, 0.15F, 0.035F};
	private static final float[] SPORE_HAZE = {0.21F, 0.20F, 0.25F};
	private static final float[] ASHEN = {0.235F, 0.205F, 0.190F};
	private static final float[] STARLIT = {0.085F, 0.075F, 0.165F};
	private static final float[] BLOOMING = {0.175F, 0.095F, 0.165F};
	private static final float[] STORM = {0.325F, 0.290F, 0.265F};

	private Air() {
	}

	/** Changes red, green and blue of the fog. */
	public static void tint(ClientLevel level, float partialTick, float[] color) {
		if (Happening.ECLIPSE.isOn(level)) {
			blend(color, DARK_NOON, 0.94F * Eclipse.darkness(level, partialTick));
		}
		if (NetherTime.isHere(level)) {
			blend(color, SPORE_HAZE, 0.30F * NetherTime.SPORES.strength());
			blend(color, GREAT_HEAT, 0.60F * NetherTime.HEAT.strength());
			blend(color, ASHEN, 0.60F * NetherTime.ASH.strength());
			blend(color, BLUE_HAZE, 0.72F * NetherTime.COOL.strength());
			blend(color, STORM, 0.95F * NetherAir.ash(level, partialTick));
		}
		if (EndTime.isHere(level)) {
			blend(color, STARLIT, 0.8F * Happening.STAR_STORM.strength(level, partialTick));
			blend(color, BLOOMING, 0.45F * EndTime.bloom());
		}
	}

	/** Moves the fog closer during a storm of ash. The first number is where it begins, the second where nothing is left to see. */
	public static void closeIn(ClientLevel level, float partialTick, float[] reach) {
		if (!NetherTime.isHere(level)) {
			return;
		}
		float ash = NetherAir.ash(level, partialTick);
		reach[0] = Mth.lerp(ash, reach[0], 0.5F);
		reach[1] = Mth.lerp(Mth.sqrt(ash), reach[1], Math.min(reach[1], NetherAir.sight()));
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
			veil(graphics, 0x060A1C, 0.68F * darkness);
			EclipseSky.renderOnScreen(graphics, level, partialTick);
		}
		float ash = NetherTime.isHere(level) ? NetherAir.ash(level, partialTick) : 0.0F;
		if (ash > 0.0F) {
			veil(graphics, 0x5A504A, 0.5F * ash);
		}
	}

	private static void veil(GuiGraphics graphics, int color, float strength) {
		graphics.fill(0, 0, graphics.guiWidth(), graphics.guiHeight(), Math.round(Mth.clamp(strength, 0.0F, 1.0F) * 255.0F) << 24 | color);
	}
}
