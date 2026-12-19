package io.github.yurek4308.livingseasons.client;

import io.github.yurek4308.livingseasons.Climate;
import io.github.yurek4308.livingseasons.Forecast;
import io.github.yurek4308.livingseasons.LivingSeasons;
import io.github.yurek4308.livingseasons.Season;
import io.github.yurek4308.livingseasons.SeasonClock;
import io.github.yurek4308.livingseasons.SeasonItems;
import io.github.yurek4308.livingseasons.Weather;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.item.ItemProperties;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;

import java.util.ArrayList;
import java.util.List;

/** A small panel with the readings of the instrument in hand, and instruments that show them on their own face too. */
final class InstrumentHud {
	private static final ResourceLocation ICONS = LivingSeasons.id("textures/gui/weather.png");
	private static final int ICON = 16;
	private static final int PAPER = 0xF0EFE2C4;
	private static final int EDGE = 0xFF5A4127;
	private static final int INK = 0xFF3A2A1A;
	private static final int FAINT = 0xFF80694C;
	private static final int[] SEASON_COLORS = {0xFF6FB53C, 0xFFE0B62C, 0xFFD0641E, 0xFF7FB2E0};
	private static final int PADDING = 6;
	private static final int LINE = 11;

	/** Readings are worked out twice a second, because looking for fires nearby takes time. */
	private static float temperature;
	private static float felt;
	private static float pressure = 1013.0F;

	private InstrumentHud() {
	}

	static void register() {
		ItemProperties.register(SeasonItems.CALENDAR, LivingSeasons.id("season"),
				(stack, level, entity, seed) -> SeasonClock.isRunning() ? SeasonClock.season().ordinal() / 4.0F : 0.25F);
		ItemProperties.register(SeasonItems.THERMOMETER, LivingSeasons.id("temperature"),
				(stack, level, entity, seed) -> Mth.clamp((temperature + 15.0F) / 50.0F, 0.0F, 1.0F));
		ItemProperties.register(SeasonItems.BAROMETER, LivingSeasons.id("pressure"),
				(stack, level, entity, seed) -> Mth.clamp((pressure - 965.0F) / 65.0F, 0.0F, 1.0F));
	}

	static void tick(LocalPlayer player) {
		if (player.tickCount % 10 == 0) {
			BlockPos pos = BlockPos.containing(player.getEyePosition());
			temperature = Climate.temperature(player.level(), pos);
			felt = Climate.feltTemperature(player.level(), pos);
			pressure = Climate.pressure();
		}
	}

	static void render(Minecraft client, GuiGraphics graphics) {
		LocalPlayer player = client.player;
		if (player == null || client.options.hideGui || client.getDebugOverlay().showDebugScreen()) {
			return;
		}
		int y = 8;
		List<Item> held = new ArrayList<>(List.of(player.getMainHandItem().getItem()));
		if (!held.contains(player.getOffhandItem().getItem())) {
			held.add(player.getOffhandItem().getItem());
		}
		for (Item item : held) {
			if (item == SeasonItems.CALENDAR) {
				y = calendar(client.font, graphics, 8, y) + 4;
			} else if (item == SeasonItems.THERMOMETER) {
				y = thermometer(client.font, graphics, 8, y) + 4;
			} else if (item == SeasonItems.BAROMETER) {
				y = barometer(client.font, graphics, player, 8, y) + 4;
			}
		}
	}

	private static void paper(GuiGraphics graphics, int x, int y, int width, int height) {
		graphics.fill(x - 1, y, x + width + 1, y + height, EDGE);
		graphics.fill(x, y - 1, x + width, y + height + 1, EDGE);
		graphics.fill(x, y, x + width, y + height, PAPER);
	}

	private static int widest(Font font, int least, List<Component> lines) {
		int width = least;
		for (Component line : lines) {
			width = Math.max(width, font.width(line));
		}
		return width + PADDING * 2;
	}

	private static int calendar(Font font, GuiGraphics graphics, int x, int y) {
		if (!SeasonClock.isRunning()) {
			return nothing(font, graphics, x, y);
		}
		float year = SeasonClock.year();
		Season season = Season.at(year);
		float days = SeasonClock.daysPerSeason();
		float passed = (year - season.ordinal()) * days;
		int left = Math.max(1, Mth.ceil(days - passed));
		Season next = Season.values()[(season.ordinal() + 1) % Season.values().length];
		Component title = Component.translatable("livingseasons.season." + season.id);
		List<Component> lines = List.of(
				Component.translatable("livingseasons.calendar.day", Mth.floor(passed) + 1, Math.max(1, Mth.ceil(days))),
				Component.translatable("livingseasons.calendar.next." + next.id, left));
		int width = widest(font, 104, lines);
		int height = PADDING * 2 + LINE * 3 + 12;
		paper(graphics, x, y, width, height);
		graphics.fill(x, y, x + width, y + 3, SEASON_COLORS[season.ordinal()]);
		int line = y + PADDING + 1;
		graphics.drawString(font, title, x + PADDING, line, INK, false);
		// The whole year as a ribbon, with a mark for today.
		int from = x + PADDING;
		int length = width - PADDING * 2;
		int ribbon = line + LINE + 1;
		for (int i = 0; i < 4; i++) {
			graphics.fill(from + length * i / 4, ribbon, from + length * (i + 1) / 4, ribbon + 6, SEASON_COLORS[i]);
		}
		int today = from + Math.round(length * year / 4.0F);
		graphics.fill(today - 1, ribbon - 2, today + 1, ribbon + 8, INK);
		line = ribbon + 11;
		graphics.drawString(font, lines.get(0), x + PADDING, line, INK, false);
		graphics.drawString(font, lines.get(1), x + PADDING, line + LINE, FAINT, false);
		return y + height;
	}

	private static int thermometer(Font font, GuiGraphics graphics, int x, int y) {
		int degrees = Math.round(temperature);
		int feels = Math.round(felt);
		List<Component> lines = new ArrayList<>();
		lines.add(Component.translatable("livingseasons.thermometer.degrees", degrees));
		if (feels != degrees) {
			lines.add(Component.translatable("livingseasons.thermometer.feels", feels));
		}
		lines.add(Component.translatable("livingseasons.thermometer." + describe(degrees)));
		int width = widest(font, 70, lines) + 14;
		int height = Math.max(PADDING * 2 + LINE * lines.size(), 46);
		paper(graphics, x, y, width, height);
		// Glass tube with a red column, from -20 to +40.
		int tube = x + PADDING + 2;
		int top = y + 5;
		int bottom = y + height - 11;
		graphics.fill(tube - 1, top - 1, tube + 5, bottom + 1, EDGE);
		graphics.fill(tube, top, tube + 4, bottom + 2, 0xFFFDFDFD);
		graphics.fill(tube - 2, bottom, tube + 6, bottom + 8, EDGE);
		graphics.fill(tube - 1, bottom + 1, tube + 5, bottom + 7, columnColor(degrees));
		int column = Math.round((bottom - top) * Mth.clamp((temperature + 20.0F) / 60.0F, 0.02F, 1.0F));
		graphics.fill(tube + 1, bottom - column, tube + 3, bottom + 2, columnColor(degrees));
		int line = y + PADDING + 1;
		for (int i = 0; i < lines.size(); i++) {
			graphics.drawString(font, lines.get(i), x + PADDING + 14, line + i * LINE, i == 0 ? INK : FAINT, false);
		}
		return y + height;
	}

	private static int columnColor(int degrees) {
		return degrees <= 0 ? 0xFF3E7CCB : 0xFFCE2F2A;
	}

	private static String describe(int degrees) {
		return degrees <= -12 ? "bitter" : degrees <= 0 ? "frost" : degrees < 12 ? "cool" : degrees < 26 ? "pleasant" : degrees < 35 ? "hot" : "scorching";
	}

	private static int barometer(Font font, GuiGraphics graphics, LocalPlayer player, int x, int y) {
		if (!SeasonClock.isRunning() || player.level().dimension() != Level.OVERWORLD) {
			return nothing(font, graphics, x, y);
		}
		float coming = SeasonClock.forecast().isEmpty() ? pressure
				: Climate.pressureOf(SeasonClock.forecast().getFirst());
		String trend = coming < pressure - 3.0F ? "falling" : coming > pressure + 3.0F ? "rising" : "steady";
		List<Component> lines = new ArrayList<>();
		lines.add(Component.translatable("livingseasons.barometer.pressure", Math.round(pressure),
				Component.translatable("livingseasons.barometer." + trend)));
		lines.add(Component.translatable("livingseasons.barometer.wind",
				Component.translatable("livingseasons.direction." + SeasonClock.wind().getName()), Math.round(SeasonClock.windStrength() * 100.0F)));
		float wetness = SeasonClock.wetness();
		lines.add(Component.translatable("livingseasons.barometer.ground." + (wetness < 0.25F ? "dry" : wetness < 0.6F ? "damp" : "muddy")));
		List<Component> weather = new ArrayList<>();
		List<Weather> icons = new ArrayList<>();
		icons.add(SeasonClock.weather());
		weather.add(Component.translatable("livingseasons.barometer.now", SeasonClock.weather().describe(SeasonClock.severity())));
		int ticks = SeasonClock.weatherTicks();
		for (Forecast next : SeasonClock.forecast()) {
			icons.add(next.weather());
			weather.add(Component.translatable("livingseasons.barometer.in", Math.max(1, Math.round(ticks / 1200.0F)),
					next.weather().describe(next.severity())));
			ticks += next.ticks();
		}
		int width = Math.max(widest(font, 100, lines), widest(font, 80, weather) + ICON + 4);
		int height = PADDING * 2 + LINE * lines.size() + 4 + weather.size() * (ICON + 2);
		paper(graphics, x, y, width, height);
		int line = y + PADDING + 1;
		for (int i = 0; i < lines.size(); i++) {
			graphics.drawString(font, lines.get(i), x + PADDING, line, i == 0 ? INK : FAINT, false);
			line += LINE;
		}
		graphics.fill(x + PADDING, line, x + width - PADDING, line + 1, 0x805A4127);
		line += 3;
		for (int i = 0; i < weather.size(); i++) {
			graphics.blit(ICONS, x + PADDING, line, icons.get(i).ordinal() * ICON, 0.0F, ICON, ICON, ICON * Weather.values().length, ICON);
			graphics.drawString(font, weather.get(i), x + PADDING + ICON + 4, line + 4, i == 0 ? INK : FAINT, false);
			line += ICON + 2;
		}
		return y + height;
	}

	private static int nothing(Font font, GuiGraphics graphics, int x, int y) {
		Component line = Component.translatable("livingseasons.instrument.nothing");
		int height = PADDING * 2 + LINE;
		paper(graphics, x, y, font.width(line) + PADDING * 2, height);
		graphics.drawString(font, line, x + PADDING, y + PADDING + 1, FAINT, false);
		return y + height;
	}
}
