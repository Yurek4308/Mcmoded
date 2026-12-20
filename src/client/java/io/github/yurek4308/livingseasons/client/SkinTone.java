package io.github.yurek4308.livingseasons.client;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.resources.ResourceLocation;
import org.lwjgl.opengl.GL11;

import java.util.HashMap;
import java.util.Map;

/** The colour of somebody's bare skin, taken from the hands in the picture of the player. */
final class SkinTone {
	/** The tips of the fingers of the right hand, in a picture that is 64 dots wide. */
	private static final int HAND_X = 44;
	private static final int HAND_Y = 29;
	private static final int HAND_WIDE = 4;
	private static final int HAND_HIGH = 3;
	private static final int USUAL = 0xB4846D;
	/** Pictures come from the internet a little later, so look again after a while. */
	private static final long LOOK_AGAIN = 10_000L;

	private record Found(int color, long time) {
	}

	private static final Map<ResourceLocation, Found> FOUND = new HashMap<>();

	private SkinTone() {
	}

	static int of(AbstractClientPlayer player) {
		ResourceLocation skin = player.getSkin().texture();
		Found found = FOUND.get(skin);
		long now = System.currentTimeMillis();
		if (found == null || now - found.time > LOOK_AGAIN) {
			if (FOUND.size() > 200) {
				FOUND.clear();
			}
			found = new Found(look(skin), now);
			FOUND.put(skin, found);
		}
		return found.color;
	}

	private static int look(ResourceLocation skin) {
		Minecraft.getInstance().getTextureManager().getTexture(skin).bind();
		int wide = GlStateManager._getTexLevelParameter(GL11.GL_TEXTURE_2D, 0, GL11.GL_TEXTURE_WIDTH);
		int high = GlStateManager._getTexLevelParameter(GL11.GL_TEXTURE_2D, 0, GL11.GL_TEXTURE_HEIGHT);
		int scale = wide / 64;
		if (scale < 1 || high < 32 * scale) {
			return USUAL;
		}
		try (NativeImage picture = new NativeImage(wide, high, false)) {
			picture.downloadTexture(0, false);
			int red = 0;
			int green = 0;
			int blue = 0;
			int count = 0;
			for (int x = HAND_X * scale; x < (HAND_X + HAND_WIDE) * scale; x++) {
				for (int y = HAND_Y * scale; y < (HAND_Y + HAND_HIGH) * scale; y++) {
					int dot = picture.getPixelRGBA(x, y);
					if (dot >>> 24 > 127) {
						red += dot & 255;
						green += dot >> 8 & 255;
						blue += dot >> 16 & 255;
						count++;
					}
				}
			}
			return count == 0 ? USUAL : red / count << 16 | green / count << 8 | blue / count;
		}
	}
}
