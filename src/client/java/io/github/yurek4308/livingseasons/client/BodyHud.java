package io.github.yurek4308.livingseasons.client;

import com.mojang.blaze3d.systems.RenderSystem;
import io.github.yurek4308.livingseasons.Body;
import io.github.yurek4308.livingseasons.BodyPayload;
import io.github.yurek4308.livingseasons.DrinkPayload;
import io.github.yurek4308.livingseasons.Drinking;
import io.github.yurek4308.livingseasons.LivingSeasons;
import io.github.yurek4308.livingseasons.SeasonConfig;
import io.github.yurek4308.livingseasons.SeasonSounds;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;

import java.util.Arrays;

/**
 * What the body feels: a small picture beside the hotbar for frost and heat, drops of water above the food, and a hot
 * glow around the view. Each of them only appears when it matters.
 */
final class BodyHud {
	private static final ResourceLocation ICONS = LivingSeasons.id("textures/gui/body.png");
	private static final ResourceLocation DROPS = LivingSeasons.id("textures/gui/water.png");
	private static final ResourceLocation GLOW = LivingSeasons.id("textures/gui/heat.png");
	private static final int ICON = 16;
	/** Flame, embers, pale, frost and snowflake, then a drop, then three suns, side by side. */
	private static final int ICONS_WIDE = 9 * ICON;
	private static final int FROSTS = 5;
	private static final int DROP = 5;
	private static final int SUN = 6;
	private static final int DROP_SIZE = 9;
	private static final int DROP_COUNT = 10;
	private static final float SHIVERING = 0.6F;
	private static final float EXHAUSTED = 0.45F;
	private static final float PARCHED = 0.25F;
	private static final long ADVICE_TICKS = 6000L;
	private static final int SIP_TICKS = 10;

	private static BodyPayload body = BodyPayload.FINE;
	private static float shown;
	private static float shownWater;
	private static float glow;
	private static int sip;
	/** When somebody was last told what to do about frost, heat and thirst. */
	private static final long[] ADVISED = {-ADVICE_TICKS, -ADVICE_TICKS, -ADVICE_TICKS};

	private BodyHud() {
	}

	static void reset() {
		body = BodyPayload.FINE;
		shown = 0.0F;
		shownWater = 0.0F;
		glow = 0.0F;
		Arrays.fill(ADVISED, -ADVICE_TICKS);
	}

	static BodyPayload body() {
		return body;
	}

	static void receive(Minecraft client, BodyPayload news) {
		BodyPayload before = body;
		body = news;
		if (client.level == null) {
			return;
		}
		if (news.heat() < SHIVERING && before.heat() >= SHIVERING) {
			advise(client, 0, "livingseasons.message.freezing");
		} else if (news.swelter() > EXHAUSTED && before.swelter() <= EXHAUSTED) {
			advise(client, 1, client.level.dimension() == Level.NETHER ? "livingseasons.message.nether" : "livingseasons.message.overheating");
		} else if (news.water() < PARCHED && before.water() >= PARCHED) {
			advise(client, 2, "livingseasons.message.thirsty");
		}
	}

	private static void advise(Minecraft client, int about, String message) {
		long now = client.level.getGameTime();
		if (now - ADVISED[about] > ADVICE_TICKS || now < ADVISED[about]) {
			ADVISED[about] = now;
			client.gui.setOverlayMessage(Component.translatable(message), false);
		}
	}

	static void tick(Minecraft client, ClientLevel level, LocalPlayer player) {
		glow = Mth.approach(glow, player.isCreative() || player.isSpectator() ? 0.0F : body.swelter(), 0.02F);
		if (glow > 0.4F && player.tickCount % 7 == 0 && level.getRandom().nextInt(2) == 0 && !client.options.getCameraType().isFirstPerson()) {
			// Sweat. From inside of the own head it would only be in the way.
			level.addParticle(ParticleTypes.FALLING_WATER, player.getRandomX(0.6), player.getEyeY() + 0.1, player.getRandomZ(0.6), 0.0, 0.0, 0.0);
		}
		int beat = glow > 0.85F ? 18 : 28;
		if (glow > 0.65F && player.tickCount % beat == 0) {
			level.playLocalSound(player.getX(), player.getY(), player.getZ(), SeasonSounds.HEARTBEAT, SoundSource.PLAYERS, 0.35F * glow, 1.1F, false);
		}
		sip--;
		if (client.options.keyUse.isDown() && client.screen == null && sip <= 0 && SeasonConfig.get().thirst > 0 && body.water() < 0.98F
				&& Drinking.waterBefore(player) != null && ClientPlayNetworking.canSend(DrinkPayload.TYPE)) {
			sip = SIP_TICKS;
			ClientPlayNetworking.send(new DrinkPayload());
		}
	}

	static void render(Minecraft client, GuiGraphics graphics) {
		LocalPlayer player = client.player;
		if (player == null || client.options.hideGui || player.isSpectator()) {
			return;
		}
		if (glow > 0.15F) {
			glow(graphics, player);
		}
		boolean mortal = !player.isCreative();
		if (SeasonConfig.get().bodyIcon) {
			icon(graphics, player, mortal);
		}
		drops(graphics, player, mortal);
	}

	/** The air seems to glow, stronger with every heartbeat. */
	private static void glow(GuiGraphics graphics, LocalPlayer player) {
		float pulse = glow > 0.65F ? 0.12F * Mth.sin(player.tickCount * 0.35F) : 0.0F;
		float strength = Mth.clamp((glow - 0.15F) / 0.85F * 0.75F + pulse, 0.0F, 0.9F);
		RenderSystem.enableBlend();
		graphics.setColor(1.0F, 1.0F, 1.0F, strength);
		graphics.blit(GLOW, 0, 0, -90, 0.0F, 0.0F, graphics.guiWidth(), graphics.guiHeight(), graphics.guiWidth(), graphics.guiHeight());
		graphics.setColor(1.0F, 1.0F, 1.0F, 1.0F);
	}

	private static void icon(GuiGraphics graphics, LocalPlayer player, boolean mortal) {
		boolean hot = body.swelter() > 0.03F || body.felt() > body.hottest() - 2.0F;
		boolean matters = hot || body.heat() < 0.97F || body.soaked() > 0.15F || body.felt() < body.comfort() + 3.0F;
		shown = Mth.approach(shown, matters && mortal ? 1.0F : 0.0F, 0.08F);
		if (shown <= 0.02F) {
			return;
		}
		boolean besideHand = !player.getOffhandItem().isEmpty() && player.getMainArm() == HumanoidArm.RIGHT;
		int x = graphics.guiWidth() / 2 - 91 - (besideHand ? 29 : 0) - 26;
		int y = graphics.guiHeight() - 19 + Math.round((1.0F - shown) * 22.0F);
		// Frost empties the bar, heat fills it.
		float level = hot ? body.swelter() : body.heat();
		boolean serious = hot ? level > 0.7F : level < 0.3F;
		int picture = hot ? SUN + (level > 0.75F ? 2 : level > 0.35F ? 1 : 0) : Mth.clamp((int) ((1.0F - level) * FROSTS), 0, FROSTS - 1);
		graphics.fill(x - 2, y - 2, x + ICON + 7, y + ICON + 2, 0x90101820);
		int tremble = serious && player.tickCount % 4 < 2 ? 1 : 0;
		graphics.blit(ICONS, x + tremble, y, picture * ICON, 0.0F, ICON, ICON, ICONS_WIDE, ICON);
		if (body.soaked() > 0.15F) {
			graphics.blit(ICONS, x + 5, y + 4, DROP * ICON, 0.0F, ICON, ICON, ICONS_WIDE, ICON);
		}
		int full = Math.round(level * ICON);
		graphics.fill(x + ICON + 1, y, x + ICON + 5, y + ICON, 0xFF0A0E12);
		int color = hot ? level > 0.7F ? 0xFFE03020 : level > 0.35F ? 0xFFF07020 : 0xFFF0B030
				: level > SHIVERING ? 0xFFF0A030 : level > 0.3F ? 0xFF8CC4F0 : 0xFF4C8CE0;
		graphics.fill(x + ICON + 2, y + ICON - full, x + ICON + 4, y + ICON, color);
	}

	/** Ten drops above the food. They make room for the bubbles of a diver and the hearts of a horse. */
	private static void drops(GuiGraphics graphics, LocalPlayer player, boolean mortal) {
		int mode = SeasonConfig.get().thirst;
		boolean matters = mode == Body.THIRST_ALWAYS || mode == Body.THIRST_IN_HEAT && (body.water() < 0.97F || body.felt() > 28.0F);
		shownWater = Mth.approach(shownWater, matters && mortal ? 1.0F : 0.0F, 0.08F);
		if (shownWater <= 0.02F) {
			return;
		}
		int y = graphics.guiHeight() - 49;
		if (player.getVehicle() instanceof LivingEntity mount) {
			y -= (Mth.ceil(Math.min(30, Mth.ceil(mount.getMaxHealth() / 2.0F)) / 10.0F) - 1) * 10;
		}
		if (player.isEyeInFluid(FluidTags.WATER) || player.getAirSupply() < player.getMaxAirSupply()) {
			y -= 10;
		}
		int right = graphics.guiWidth() / 2 + 91;
		int halves = Mth.ceil(body.water() * DROP_COUNT * 2.0F);
		RenderSystem.enableBlend();
		graphics.setColor(1.0F, 1.0F, 1.0F, shownWater);
		for (int i = 0; i < DROP_COUNT; i++) {
			int x = right - i * 8 - DROP_SIZE;
			int lift = body.water() < PARCHED && (player.tickCount + i * 3) % 12 < 3 ? 1 : 0;
			graphics.blit(DROPS, x, y - lift, 2 * DROP_SIZE, 0.0F, DROP_SIZE, DROP_SIZE, 3 * DROP_SIZE, DROP_SIZE);
			if (halves > i * 2) {
				graphics.blit(DROPS, x, y - lift, (halves == i * 2 + 1 ? 1 : 0) * DROP_SIZE, 0.0F, DROP_SIZE, DROP_SIZE, 3 * DROP_SIZE, DROP_SIZE);
			}
		}
		graphics.setColor(1.0F, 1.0F, 1.0F, 1.0F);
	}
}
