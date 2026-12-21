package io.github.yurek4308.livingseasons.client;

import com.mojang.math.Axis;
import io.github.yurek4308.livingseasons.Climate;
import io.github.yurek4308.livingseasons.Forecast;
import io.github.yurek4308.livingseasons.LivingSeasons;
import io.github.yurek4308.livingseasons.MorningMist;
import io.github.yurek4308.livingseasons.Outlook;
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
	private static final ResourceLocation DIAL_FACE = LivingSeasons.id("textures/gui/season_dial.png");
	private static final int DIAL = 48;
	private static final int DAYS_PER_ROW = 8;
	private static final int DAY_WIDTH = 15;
	private static final int DAY_HEIGHT = 11;
	private static final int PART_WIDTH = 42;
	private static final int LINE = 11;

	/** Readings are worked out twice a second, because looking for fires nearby takes time. */
	private static float temperature;
	private static float felt;
	private static float pressure = 1013.0F;
	private static int coldest;
	private static int warmest;

	private InstrumentHud() {
	}

	static void register() {
		ItemProperties.register(SeasonItems.CALENDAR, LivingSeasons.id("season"),
				(stack, level, entity, seed) -> SeasonClock.isRunning() ? SeasonClock.season().ordinal() / 4.0F : 0.25F);
		ItemProperties.register(SeasonItems.SEASON_CLOCK, LivingSeasons.id("year"),
				(stack, level, entity, seed) -> SeasonClock.isRunning() ? SeasonClock.year() / 4.0F : 0.375F);
		ItemProperties.register(SeasonItems.THERMOMETER, LivingSeasons.id("temperature"),
				(stack, level, entity, seed) -> Mth.clamp((temperature + 15.0F) / 50.0F, 0.0F, 1.0F));
		ItemProperties.register(SeasonItems.BAROMETER, LivingSeasons.id("pressure"),
				(stack, level, entity, seed) -> Mth.clamp((pressure - 965.0F) / 65.0F, 0.0F, 1.0F));
	}

	static void tick(LocalPlayer player) {
		if (player.tickCount % 10 == 0) {
			BlockPos pos = BlockPos.containing(player.getEyePosition());
			// A torch in the hand warms the fingers and the thermometer a little.
			int carried = 2 * Climate.carriedWarmth(player);
			temperature = Climate.temperature(player.level(), pos) + carried;
			felt = Climate.feltTemperature(player.level(), pos) + carried;
			pressure = Climate.pressure();
			coldest = Integer.MAX_VALUE;
			warmest = Integer.MIN_VALUE;
			for (Outlook.Part part : Outlook.Part.values()) {
				int degrees = Math.round(Climate.temperatureIn(player.level(), pos, part.ticksUntilTomorrow(player.level())));
				coldest = Math.min(coldest, degrees);
				warmest = Math.max(warmest, degrees);
			}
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
			} else if (item == SeasonItems.SEASON_CLOCK) {
				y = seasonClock(client.font, graphics, player, 8, y) + 4;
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

	/** A sheet for the season: past days are crossed out and today is marked. */
	private static int calendar(Font font, GuiGraphics graphics, int x, int y) {
		if (!SeasonClock.isRunning()) {
			return nothing(font, graphics, x, y);
		}
		Season season = SeasonClock.season();
		int days = Math.max(1, Mth.ceil(SeasonClock.daysPerSeason()));
		int today = Mth.clamp(Mth.floor((SeasonClock.year() - season.ordinal()) * SeasonClock.daysPerSeason()), 0, days - 1);
		Component title = SeasonClock.phase().displayName();
		Component next = untilNextSeason(season, days - today);
		boolean sheet = days <= 40;
		int rows = sheet ? Mth.ceil(days / (float) DAYS_PER_ROW) : 1;
		int width = Math.max(DAYS_PER_ROW * DAY_WIDTH, Math.max(font.width(title), font.width(next))) + PADDING * 2;
		int height = PADDING * 2 + 4 + LINE * 2 + rows * DAY_HEIGHT + 3;
		paper(graphics, x, y, width, height);
		graphics.fill(x, y, x + width, y + 4, SEASON_COLORS[season.ordinal()]);
		int line = y + PADDING + 4;
		graphics.drawString(font, title, x + PADDING, line, INK, false);
		line += LINE + 1;
		if (sheet) {
			for (int day = 0; day < days; day++) {
				int cx = x + PADDING + day % DAYS_PER_ROW * DAY_WIDTH;
				int cy = line + day / DAYS_PER_ROW * DAY_HEIGHT;
				String number = String.valueOf(day + 1);
				if (day == today) {
					graphics.fill(cx, cy - 1, cx + DAY_WIDTH - 1, cy + DAY_HEIGHT - 2, SEASON_COLORS[season.ordinal()]);
				}
				graphics.drawString(font, number, cx + (DAY_WIDTH - font.width(number)) / 2, cy + 1, day < today ? 0xFFB9A88C : INK, false);
				if (day < today) {
					graphics.fill(cx + 2, cy + 4, cx + DAY_WIDTH - 3, cy + 5, 0xFFB0452E);
				}
			}
		} else {
			graphics.drawString(font, Component.translatable("livingseasons.calendar.day", today + 1, days), x + PADDING, line, INK, false);
		}
		line += rows * DAY_HEIGHT + 2;
		graphics.drawString(font, next, x + PADDING, line, FAINT, false);
		return y + height;
	}

	private static Component untilNextSeason(Season season, int days) {
		Season next = Season.values()[(season.ordinal() + 1) % Season.values().length];
		return Component.translatable("livingseasons.calendar.next." + next.id, days);
	}

	/** The whole year as a dial, and the weather of the next day. */
	private static int seasonClock(Font font, GuiGraphics graphics, LocalPlayer player, int x, int y) {
		if (!SeasonClock.isRunning()) {
			return nothing(font, graphics, x, y);
		}
		Season season = SeasonClock.season();
		float days = SeasonClock.daysPerSeason();
		float passed = (SeasonClock.year() - season.ordinal()) * days;
		long clock = (player.level().getDayTime() + 6000L) % 24000L;
		List<Component> lines = List.of(
				SeasonClock.phase().displayName(),
				Component.translatable("livingseasons.calendar.day", Mth.floor(passed) + 1, Math.max(1, Mth.ceil(days))),
				untilNextSeason(season, Math.max(1, Mth.ceil(days - passed))),
				Component.translatable("livingseasons.clock.time", String.format("%02d:%02d", clock / 1000L, clock % 1000L * 60L / 1000L)));
		boolean known = Outlook.isKnown() && player.level().dimension() == Level.OVERWORLD;
		int width = Math.max(DIAL + 6 + widest(font, 60, lines), known ? tomorrowWidth(font) + PADDING * 2 : 0);
		int height = PADDING * 2 + DIAL + (known ? tomorrowHeight() + 5 : 0);
		paper(graphics, x, y, width, height);
		graphics.blit(DIAL_FACE, x + PADDING, y + PADDING, 0.0F, 0.0F, DIAL, DIAL, DIAL, DIAL);
		// Winter turns into spring at the top, and the year runs clockwise.
		graphics.pose().pushPose();
		graphics.pose().translate(x + PADDING + DIAL / 2.0F, y + PADDING + DIAL / 2.0F, 0.0F);
		graphics.pose().mulPose(Axis.ZP.rotationDegrees(SeasonClock.year() * 90.0F));
		graphics.fill(-1, -DIAL / 2 + 5, 1, 4, INK);
		graphics.fill(-2, -2, 2, 2, 0xFFB0452E);
		graphics.pose().popPose();
		int line = y + PADDING + 3;
		for (int i = 0; i < lines.size(); i++) {
			graphics.drawString(font, lines.get(i), x + PADDING + DIAL + 6, line, i == 0 ? INK : FAINT, false);
			line += LINE;
		}
		if (known) {
			int below = y + PADDING + DIAL + 2;
			graphics.fill(x + PADDING, below, x + width - PADDING, below + 1, 0x805A4127);
			tomorrow(font, graphics, player, x + PADDING, below + 4);
		}
		return y + height;
	}

	private static int tomorrowWidth(Font font) {
		return Math.max(Outlook.Part.values().length * PART_WIDTH, font.width(Component.translatable("livingseasons.outlook.tomorrow", -10, 10)));
	}

	private static int tomorrowHeight() {
		return LINE + ICON + 2 + LINE;
	}

	/** The next day: how warm it gets, and the weather in the morning, at noon and in the evening. */
	private static void tomorrow(Font font, GuiGraphics graphics, LocalPlayer player, int x, int y) {
		graphics.drawString(font, Component.translatable("livingseasons.outlook.tomorrow", coldest, warmest), x, y, INK, false);
		Outlook.Part[] parts = Outlook.Part.values();
		for (int i = 0; i < parts.length; i++) {
			Forecast then = Outlook.in(parts[i].ticksUntilTomorrow(player.level()));
			int left = x + i * PART_WIDTH;
			icon(graphics, then.weather(), left + (PART_WIDTH - ICON) / 2 - 2, y + LINE);
			Component name = Component.translatable("livingseasons.outlook." + parts[i].id);
			graphics.drawString(font, name, left + (PART_WIDTH - font.width(name)) / 2 - 2, y + LINE + ICON + 2, FAINT, false);
		}
	}

	private static void icon(GuiGraphics graphics, Weather weather, int x, int y) {
		graphics.blit(ICONS, x, y, weather.ordinal() * ICON, 0.0F, ICON, ICON, ICON * Weather.values().length, ICON);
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
		if (degrees < 12) {
			lines.add(Component.translatable("livingseasons.thermometer.clothes", Math.round(BodyHud.body().comfort())));
		} else if (degrees > 25) {
			lines.add(Component.translatable("livingseasons.thermometer.light_clothes", Math.round(BodyHud.body().hottest())));
		}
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
			List<Component> report = OtherSkies.report(player.level());
			return report.isEmpty() ? nothing(font, graphics, x, y) : note(font, graphics, x, y, report, INK);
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
		if (MorningMist.outlook() != null) {
			lines.add(MorningMist.outlook());
		}
		List<Component> weather = new ArrayList<>();
		List<Weather> icons = new ArrayList<>();
		icons.add(SeasonClock.weather());
		weather.add(Component.translatable("livingseasons.barometer.now", SeasonClock.weather().describe(SeasonClock.severity())));
		int ticks = SeasonClock.weatherTicks();
		for (Forecast next : SeasonClock.forecast()) {
			if (icons.size() > 2) {
				break;
			}
			icons.add(next.weather());
			weather.add(Component.translatable("livingseasons.barometer.in", Math.max(1, Math.round(ticks / 1200.0F)),
					next.weather().describe(next.severity())));
			ticks += next.ticks();
		}
		int width = Math.max(widest(font, 100, lines), widest(font, 80, weather) + ICON + 4);
		boolean known = Outlook.isKnown();
		width = Math.max(width, known ? tomorrowWidth(font) + PADDING * 2 : 0);
		int height = PADDING * 2 + LINE * lines.size() + 4 + weather.size() * (ICON + 2) + (known ? tomorrowHeight() + 5 : 0);
		paper(graphics, x, y, width, height);
		int line = y + PADDING + 1;
		for (int i = 0; i < lines.size(); i++) {
			graphics.drawString(font, lines.get(i), x + PADDING, line, i == 0 ? INK : FAINT, false);
			line += LINE;
		}
		graphics.fill(x + PADDING, line, x + width - PADDING, line + 1, 0x805A4127);
		line += 3;
		for (int i = 0; i < weather.size(); i++) {
			icon(graphics, icons.get(i), x + PADDING, line);
			graphics.drawString(font, weather.get(i), x + PADDING + ICON + 4, line + 4, i == 0 ? INK : FAINT, false);
			line += ICON + 2;
		}
		if (known) {
			graphics.fill(x + PADDING, line + 1, x + width - PADDING, line + 2, 0x805A4127);
			tomorrow(font, graphics, player, x + PADDING, line + 5);
		}
		return y + height;
	}

	private static int nothing(Font font, GuiGraphics graphics, int x, int y) {
		return note(font, graphics, x, y, List.of(Component.translatable("livingseasons.instrument.nothing")), FAINT);
	}

	private static int note(Font font, GuiGraphics graphics, int x, int y, List<Component> lines, int color) {
		int height = PADDING * 2 + LINE * lines.size();
		paper(graphics, x, y, lines.stream().mapToInt(font::width).max().orElse(0) + PADDING * 2, height);
		for (int i = 0; i < lines.size(); i++) {
			graphics.drawString(font, lines.get(i), x + PADDING, y + PADDING + 1 + i * LINE, color, false);
		}
		return y + height;
	}
}
