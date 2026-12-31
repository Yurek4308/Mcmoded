package io.github.yurek4308.livingseasons;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;

/** /season shows the season, /season set &lt;season&gt; [percent] changes it. */
final class SeasonCommand {
	private SeasonCommand() {
	}

	static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
		LiteralArgumentBuilder<CommandSourceStack> set = Commands.literal("set")
				.requires(source -> source.hasPermission(2));
		for (Season season : Season.values()) {
			set.then(Commands.literal(season.id)
					.executes(context -> change(context.getSource(), season, 50))
					.then(Commands.argument("percent", IntegerArgumentType.integer(0, 99))
							.executes(context -> change(context.getSource(), season,
									IntegerArgumentType.getInteger(context, "percent")))));
		}
		dispatcher.register(Commands.literal("season")
				.executes(context -> show(context.getSource()))
				.then(set)
				.then(Commands.literal("length").requires(source -> source.hasPermission(2))
						.then(Commands.argument("days", IntegerArgumentType.integer(1, 365))
								.executes(context -> setLength(context.getSource(), IntegerArgumentType.getInteger(context, "days")))))
				.then(weather())
				.then(wind())
				.then(sky())
				.then(WonderCommand.event())
				.then(WonderCommand.nether())
				.then(WonderCommand.end())
				.then(MorningMist.command())
				.then(Speed.command())
				.then(Commands.literal("windows").requires(source -> source.hasPermission(2))
						.then(Commands.literal("dust").then(Commands.argument("percent", IntegerArgumentType.integer(0, 100))
								.executes(context -> setCoating(context.getSource(), IntegerArgumentType.getInteger(context, "percent"), -1))))
						.then(Commands.literal("snow").then(Commands.argument("percent", IntegerArgumentType.integer(0, 100))
								.executes(context -> setCoating(context.getSource(), -1, IntegerArgumentType.getInteger(context, "percent"))))))
				.then(Commands.literal("forecast").executes(context -> showForecast(context.getSource())))
				.then(Records.command())
				.then(Commands.literal("temperature").executes(context -> showTemperature(context.getSource())))
				.then(Commands.literal("mud").requires(source -> source.hasPermission(2))
						.then(Commands.argument("wetness", IntegerArgumentType.integer(0, 100))
								.executes(context -> setWetness(context.getSource(), IntegerArgumentType.getInteger(context, "wetness")))))
				.then(Commands.literal("wildfire").requires(source -> source.hasPermission(2))
						.executes(context -> wildfire(context.getSource()))));
	}

	private static int show(CommandSourceStack source) {
		float year = SeasonData.get(source.getServer().overworld()).year();
		source.sendSuccess(() -> describe(year), false);
		return 1;
	}

	/** /season length &lt;days&gt; */
	private static int setLength(CommandSourceStack source, int days) {
		SeasonConfig.get().daysPerSeason = days;
		SeasonConfig.save();
		// One day of the game lasts 20 minutes.
		source.sendSuccess(() -> Component.translatable("livingseasons.command.length", days, days / 3, days * 20 % 60), true);
		return 1;
	}

	private static int change(CommandSourceStack source, Season season, int percent) {
		float year = season.ordinal() + percent / 100.0F;
		LivingSeasons.changeYear(source.getServer(), year);
		source.sendSuccess(() -> describe(year), true);
		return 1;
	}

	/** /season weather [type] [strength] [minutes] */
	private static LiteralArgumentBuilder<CommandSourceStack> weather() {
		LiteralArgumentBuilder<CommandSourceStack> command = Commands.literal("weather")
				.executes(context -> showWeather(context.getSource()));
		for (Weather weather : Weather.values()) {
			LiteralArgumentBuilder<CommandSourceStack> type = Commands.literal(weather.id)
					.requires(source -> source.hasPermission(2))
					.executes(context -> startWeather(context.getSource(), weather, Weather.Severity.MODERATE, 8));
			for (Weather.Severity severity : Weather.Severity.values()) {
				type.then(Commands.literal(severity.id)
						.executes(context -> startWeather(context.getSource(), weather, severity, 8))
						.then(Commands.argument("minutes", IntegerArgumentType.integer(1, 600))
								.executes(context -> startWeather(context.getSource(), weather, severity,
										IntegerArgumentType.getInteger(context, "minutes")))));
			}
			command.then(type);
		}
		command.then(Commands.literal("next").requires(source -> source.hasPermission(2)).executes(context -> {
			ServerLevel level = context.getSource().getServer().overworld();
			WeatherSystem.change(level, SeasonData.get(level));
			return showWeather(context.getSource());
		}));
		return command;
	}

	/** /season wind &lt;where it blows to&gt; [strength in percent] */
	private static LiteralArgumentBuilder<CommandSourceStack> wind() {
		LiteralArgumentBuilder<CommandSourceStack> command = Commands.literal("wind").requires(source -> source.hasPermission(2));
		for (Direction direction : Direction.Plane.HORIZONTAL) {
			command.then(Commands.literal(direction.getName())
					.executes(context -> setWind(context.getSource(), direction, -1))
					.then(Commands.argument("strength", IntegerArgumentType.integer(0, 100))
							.executes(context -> setWind(context.getSource(), direction,
									IntegerArgumentType.getInteger(context, "strength")))));
		}
		return command;
	}

	/** /season sky [rainbow|aurora|none] */
	private static LiteralArgumentBuilder<CommandSourceStack> sky() {
		LiteralArgumentBuilder<CommandSourceStack> command = Commands.literal("sky").requires(source -> source.hasPermission(2));
		for (SkyShow show : SkyShow.values()) {
			command.then(Commands.literal(show.id).executes(context -> startShow(context.getSource(), show)));
		}
		return command;
	}

	private static int startShow(CommandSourceStack source, SkyShow show) {
		ServerLevel level = source.getServer().overworld();
		SeasonData data = SeasonData.get(level);
		if (!show.isPossible(level, data)) {
			source.sendFailure(Component.translatable("livingseasons.command.no_" + show.id));
			return 0;
		}
		data.setSky(show, show == SkyShow.NONE ? 0 : 6000);
		source.sendSuccess(() -> Component.translatable("livingseasons.command.sky", show.describe()), true);
		return 1;
	}

	private static int setCoating(CommandSourceStack source, int dust, int snow) {
		SeasonData data = SeasonData.get(source.getServer().overworld());
		data.setCoating(dust < 0 ? data.grime() : dust / 100.0F, snow < 0 ? data.plaster() : snow / 100.0F);
		LivingSeasons.publish(data);
		source.sendSuccess(() -> Component.translatable(dust < 0 ? "livingseasons.command.window_snow" : "livingseasons.command.window_dust",
				Math.max(dust, snow)), true);
		return 1;
	}

	private static int setWetness(CommandSourceStack source, int percent) {
		SeasonData.get(source.getServer().overworld()).setWetness(percent / 100.0F);
		source.sendSuccess(() -> Component.translatable("livingseasons.command.wetness", percent), true);
		return 1;
	}

	private static int showForecast(CommandSourceStack source) {
		SeasonData data = SeasonData.get(source.getServer().overworld());
		if (!SeasonConfig.get().weather) {
			source.sendFailure(Component.translatable("livingseasons.command.weather_off"));
			return 0;
		}
		showWeather(source);
		int ticks = data.weatherTicks();
		for (Forecast next : data.forecast()) {
			int minutes = Math.max(1, ticks / 1200);
			source.sendSuccess(() -> Component.translatable("livingseasons.command.forecast", minutes,
					next.weather().describe(next.severity())), false);
			ticks += next.ticks();
			if (ticks > 24000) {
				break;
			}
		}
		Component mist = MorningMist.outlook();
		if (mist != null) {
			source.sendSuccess(() -> mist, false);
		}
		ServerLevel level = source.getServer().overworld();
		BlockPos pos = BlockPos.containing(source.getPosition());
		for (Outlook.Part part : Outlook.Part.values()) {
			int ahead = part.ticksUntilTomorrow(level);
			Forecast then = Outlook.in(ahead);
			int degrees = Math.round(Climate.temperatureIn(level, pos, ahead));
			source.sendSuccess(() -> Component.translatable("livingseasons.command.tomorrow." + part.id,
					then.weather().describe(then.severity()), degrees), false);
		}
		return 1;
	}

	private static int showTemperature(CommandSourceStack source) {
		int degrees = Math.round(Climate.temperature(source.getLevel(), BlockPos.containing(source.getPosition())));
		source.sendSuccess(() -> Component.translatable("livingseasons.command.temperature", degrees), false);
		return degrees;
	}

	private static int showWeather(CommandSourceStack source) {
		SeasonData data = SeasonData.get(source.getServer().overworld());
		source.sendSuccess(() -> Component.translatable("livingseasons.command.weather", data.weather().describe(data.severity()),
				Component.translatable("livingseasons.direction." + data.wind().getName()),
				Math.round(data.windStrength() * 100.0F), Math.max(1, data.weatherTicks() / 1200)), false);
		return 1;
	}

	private static int startWeather(CommandSourceStack source, Weather weather, Weather.Severity severity, int minutes) {
		ServerLevel level = source.getServer().overworld();
		SeasonData data = SeasonData.get(level);
		if (!SeasonConfig.get().weather) {
			source.sendFailure(Component.translatable("livingseasons.command.weather_off"));
			return 0;
		}
		if (weather == Weather.TORNADO && WeatherSystem.isWinter(data)) {
			source.sendFailure(Component.translatable("livingseasons.command.no_tornado"));
			return 0;
		}
		if (weather.needsWinter() && !WeatherSystem.isWinter(data)) {
			source.sendFailure(Component.translatable("livingseasons.command.not_winter"));
			return 0;
		}
		WeatherSystem.start(level, data, weather, severity.value, minutes * 1200);
		LivingSeasons.publish(data);
		if (weather == Weather.TORNADO) {
			TornadoEntity.spawnNear(level, BlockPos.containing(source.getPosition()), severity.value);
		}
		return showWeather(source);
	}

	private static int setWind(CommandSourceStack source, Direction direction, int strength) {
		SeasonData data = SeasonData.get(source.getServer().overworld());
		data.setWind(direction);
		if (strength >= 0) {
			data.setWindStrength(strength / 100.0F);
		}
		LivingSeasons.publish(data);
		return showWeather(source);
	}

	private static int wildfire(CommandSourceStack source) {
		ServerLevel level = source.getServer().overworld();
		if (!Wildfires.isBurningWeather(level)) {
			source.sendFailure(Component.translatable("livingseasons.command.not_dry"));
			return 0;
		}
		if (!Wildfires.strikeNear(level, BlockPos.containing(source.getPosition()), 12, 40)) {
			source.sendFailure(Component.translatable("livingseasons.command.no_grass"));
			return 0;
		}
		source.sendSuccess(() -> Component.translatable("livingseasons.command.wildfire"), true);
		return 1;
	}

	private static Component describe(float year) {
		int percent = (int) ((year - Math.floor(year)) * 100.0 + 0.5);
		return Component.translatable("livingseasons.command.season_phase", Season.at(year).displayName(), percent, Phase.at(year).displayName());
	}
}
