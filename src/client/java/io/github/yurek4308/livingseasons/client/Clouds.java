package io.github.yurek4308.livingseasons.client;

import com.mojang.blaze3d.platform.NativeImage;
import io.github.yurek4308.livingseasons.SeasonClock;
import io.github.yurek4308.livingseasons.SeasonConfig;
import io.github.yurek4308.livingseasons.Weather;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;

/** Clouds gather before and during bad weather and scatter again afterwards. Storm clouds hang lower and darker. */
public final class Clouds {
	private static final ResourceLocation SHEET = ResourceLocation.withDefaultNamespace("textures/environment/clouds.png");
	private static final int REPAINT_TICKS = 10;
	private static final float REACH = 400.0F;

	private static CloudArt art;
	private static DynamicTexture texture;
	private static float cover = 0.15F;
	private static float painted = -1.0F;
	private static float gloom;
	private static float previousGloom;
	/** Whether the sky of this world has been seen before. A new one starts with the clouds of now. */
	private static boolean settled;
	private static float reach;

	private Clouds() {
	}

	/** Gives the sky back to the game. */
	static void reset() {
		if (texture != null) {
			Minecraft.getInstance().getTextureManager().release(SHEET);
			texture = null;
		}
		painted = -1.0F;
		gloom = 0.0F;
		previousGloom = 0.0F;
		settled = false;
	}

	/**
	 * How far clouds can be seen, in blocks, or 0 to leave that to the game. The haze of heavy rain would swallow
	 * the sky that brings it, but mist, driving snow and sand should.
	 */
	public static float reach() {
		return reach;
	}

	/** How dark and low the clouds are, 0 to 1. */
	public static float gloom(float partialTick) {
		return Mth.lerp(partialTick, previousGloom, gloom);
	}

	static float cover() {
		return cover;
	}

	static void tick(ClientLevel level) {
		previousGloom = gloom;
		boolean here = level.dimension() == Level.OVERWORLD && SeasonClock.isRunning() && SeasonConfig.get().weatherClouds;
		if (!here) {
			if (texture != null) {
				reset();
			}
			reach = 0.0F;
			return;
		}
		float wanted = SeasonClock.cloudiness();
		if (!settled) {
			settled = true;
			cover = wanted;
		}
		reach = Mth.approach(reach, ClientWeather.isClosedIn() ? 0.0F : REACH, 5.0F);
		if (!SeasonClock.forecast().isEmpty() && SeasonClock.weatherTicks() < 1200) {
			// The sky closes before the first drop falls.
			float next = SeasonClock.forecast().getFirst().weather().wet ? 0.7F : 0.2F;
			wanted = Mth.lerp(0.6F * (1.0F - SeasonClock.weatherTicks() / 1200.0F), wanted, next);
		}
		cover = Mth.approach(cover, wanted, 0.0012F);
		Weather weather = SeasonClock.weather();
		float dark = switch (weather) {
			case THUNDERSTORM, TORNADO -> 0.75F + 0.25F * SeasonClock.severity();
			case DOWNPOUR, HAIL, BLIZZARD -> 0.6F;
			case RAIN -> 0.3F + 0.2F * SeasonClock.severity();
			case SNOWFALL -> 0.2F;
			default -> 0.0F;
		};
		gloom = Mth.approach(gloom, dark * Mth.clamp(cover * 1.4F - 0.3F, 0.0F, 1.0F), 0.006F);
		if (level.getGameTime() % REPAINT_TICKS == 0L && Math.abs(cover - painted) > 0.004F) {
			paint();
		}
	}

	private static void paint() {
		if (art == null) {
			art = new CloudArt();
		}
		if (texture == null) {
			texture = new DynamicTexture(CloudArt.SIZE, CloudArt.SIZE, false);
			Minecraft.getInstance().getTextureManager().register(SHEET, texture);
		}
		NativeImage image = texture.getPixels();
		if (image == null) {
			return;
		}
		painted = cover;
		int[] pixels = art.paint(cover);
		for (int y = 0; y < CloudArt.SIZE; y++) {
			for (int x = 0; x < CloudArt.SIZE; x++) {
				image.setPixelRGBA(x, y, pixels[y * CloudArt.SIZE + x]);
			}
		}
		texture.upload();
	}
}
