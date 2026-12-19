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
				.then(weather())
				.then(wind())
				.then(Commands.literal("wildfire").requires(source -> source.hasPermission(2))
						.executes(context -> wildfire(context.getSource()))));
	}

	private static int show(CommandSourceStack source) {
		float year = SeasonData.get(source.getServer().overworld()).year();
		source.sendSuccess(() -> describe(year), false);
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
		if (weather.needsWinter() && !WeatherSystem.isWinter(data)) {
			source.sendFailure(Component.translatable("livingseasons.command.not_winter"));
			return 0;
		}
		WeatherSystem.start(level, data, weather, severity.value, minutes * 1200);
		return showWeather(source);
	}

	private static int setWind(CommandSourceStack source, Direction direction, int strength) {
		SeasonData data = SeasonData.get(source.getServer().overworld());
		data.setWind(direction);
		if (strength >= 0) {
			data.setWindStrength(strength / 100.0F);
		}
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
		return Component.translatable("livingseasons.command.season", Season.at(year).displayName(), percent);
	}
}
