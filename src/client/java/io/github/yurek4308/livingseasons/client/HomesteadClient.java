package io.github.yurek4308.livingseasons.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.systems.RenderSystem;
import io.github.yurek4308.livingseasons.Homestead;
import io.github.yurek4308.livingseasons.LivingSeasons;
import io.github.yurek4308.livingseasons.SeasonConfig;
import io.github.yurek4308.livingseasons.SeasonSounds;
import io.github.yurek4308.livingseasons.Snow;
import io.github.yurek4308.livingseasons.SnowGogglesItem;
import net.fabricmc.fabric.api.blockrenderlayer.v1.BlockRenderLayerMap;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.levelgen.Heightmap;
import org.lwjgl.glfw.GLFW;

/**
 * What the game window does for 1.14: the glare of snow on a sunny day, the narrow view through snow goggles, the snow that
 * sticks to their glass in a snowfall and is wiped off with a key.
 */
public final class HomesteadClient {
	private static final ResourceLocation LENS_SNOW = LivingSeasons.id("textures/misc/lens_snow.png");
	private static final KeyMapping WIPE = KeyBindingHelper.registerKeyBinding(
			new KeyMapping("key.livingseasons.wipe", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_B, "key.categories.livingseasons"));
	private static float glare;
	private static float lensSnow;
	private static boolean toldGlare;
	private static int toldWipe;

	private HomesteadClient() {
	}

	/** How much the snow dazzles now, and how much snow covers the goggles, for the photographs to tell. */
	public static float glare() {
		return glare;
	}

	public static float lensSnow() {
		return lensSnow;
	}

	/** Snow on the goggles, for the photographs. */
	public static void snowOnGoggles(float share) {
		lensSnow = share;
	}

	/** The glare of the snow, for the photographs. */
	public static void dazzle(float share) {
		glare = share;
	}

	static void init() {
		BlockRenderLayerMap.INSTANCE.putBlock(Homestead.DRYING_RACK, RenderType.cutout());
		BlockRenderLayerMap.INSTANCE.putBlock(Homestead.SAUNA_STOVE, RenderType.cutout());
		ClientTickEvents.END_CLIENT_TICK.register(HomesteadClient::tick);
		HudRenderCallback.EVENT.register((graphics, delta) -> render(graphics));
		ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> client.execute(() -> {
			glare = 0.0F;
			lensSnow = 0.0F;
			toldGlare = false;
		}));
	}

	private static void tick(Minecraft client) {
		LocalPlayer player = client.player;
		ClientLevel level = client.level;
		if (player == null || level == null || client.isPaused()) {
			return;
		}
		boolean goggles = SnowGogglesItem.isWorn(player);
		float target = SeasonConfig.get().snowGlare && !goggles && !player.isCreative() && !player.isSpectator() && isDazzling(level, player.blockPosition()) ? 1.0F : 0.0F;
		glare = target > glare ? Math.min(target, glare + 1.0F / 900.0F) : Math.max(target, glare - 1.0F / 120.0F);
		if (glare > 0.6F && !toldGlare) {
			toldGlare = true;
			player.displayClientMessage(Component.translatable("livingseasons.message.snow_glare"), true);
		}
		if (glare <= 0.0F) {
			toldGlare = false;
		}
		// Snow sticks to the glass of the goggles in a snowfall, and slowly thaws off indoors.
		if (goggles && isSnowingOn(level, BlockPos.containing(player.getEyePosition()))) {
			lensSnow = Math.min(0.9F, lensSnow + (io.github.yurek4308.livingseasons.SeasonClock.weather() == io.github.yurek4308.livingseasons.Weather.BLIZZARD
					? 1.0F / 300.0F : 1.0F / 1200.0F));
		} else {
			lensSnow = Math.max(0.0F, lensSnow - (goggles ? 1.0F / 2400.0F : 1.0F));
		}
		if (lensSnow > 0.3F && ++toldWipe % 200 == 1) {
			player.displayClientMessage(Component.translatable("livingseasons.message.wipe_goggles", WIPE.getTranslatedKeyMessage()), true);
		}
		while (WIPE.consumeClick()) {
			if (goggles && lensSnow > 0.0F) {
				lensSnow = 0.0F;
				toldWipe = 0;
				player.swing(InteractionHand.MAIN_HAND);
				level.playLocalSound(player.getX(), player.getEyeY(), player.getZ(), SeasonSounds.WIPE, SoundSource.PLAYERS, 0.6F, 1.2F, false);
			}
		}
	}

	/** A sunny day out on the snow: the sun high and the ground white all around. */
	public static boolean isDazzling(Level level, BlockPos feet) {
		if (level.dimension() != Level.OVERWORLD || level.isRaining() || Mth.cos(level.getSunAngle(1.0F)) < 0.35F
				|| level.getBrightness(LightLayer.SKY, feet.above()) < 14) {
			return false;
		}
		int white = 0;
		for (int dx = -4; dx <= 4; dx += 4) {
			for (int dz = -4; dz <= 4; dz += 4) {
				BlockPos top = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING, feet.offset(dx, 0, dz));
				if (Snow.isSnow(level.getBlockState(top)) || Snow.isSnow(level.getBlockState(top.below()))
						|| level.getBlockState(top.below()).is(net.minecraft.world.level.block.Blocks.SNOW_BLOCK)) {
					white++;
				}
			}
		}
		return white >= 6;
	}

	private static boolean isSnowingOn(Level level, BlockPos eye) {
		return level.isRaining() && level.canSeeSky(eye) && level.getBiome(eye).value().getPrecipitationAt(eye) == Biome.Precipitation.SNOW;
	}

	private static void render(GuiGraphics graphics) {
		Minecraft client = Minecraft.getInstance();
		if (client.player == null || client.options.hideGui) {
			return;
		}
		int width = graphics.guiWidth();
		int height = graphics.guiHeight();
		if (glare > 0.01F) {
			int alpha = Math.round(Mth.clamp(glare * 0.55F, 0.0F, 0.6F) * 255.0F);
			graphics.fill(0, 0, width, height, alpha << 24 | 0xFFFDF4);
		}
		if (SnowGogglesItem.isWorn(client.player) && client.options.getCameraType().isFirstPerson()) {
			// The view through two narrow slits: dark above and below, a band of light in the middle.
			int band = height * 30 / 100;
			graphics.fillGradient(0, 0, width, band, 0xE0100C08, 0xC0100C08);
			graphics.fillGradient(0, band, width, band + height / 14, 0xC0100C08, 0x00100C08);
			graphics.fillGradient(0, height - band - height / 14, width, height - band, 0x00100C08, 0xC0100C08);
			graphics.fillGradient(0, height - band, width, height, 0xC0100C08, 0xE0100C08);
			if (lensSnow > 0.01F) {
				RenderSystem.enableBlend();
				graphics.setColor(1.0F, 1.0F, 1.0F, Math.min(1.0F, lensSnow * 1.2F));
				graphics.blit(LENS_SNOW, 0, 0, 0.0F, 0.0F, width, height, width, height);
				graphics.setColor(1.0F, 1.0F, 1.0F, 1.0F);
				RenderSystem.disableBlend();
			}
		}
	}
}
