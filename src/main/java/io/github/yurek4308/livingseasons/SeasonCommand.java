package io.github.yurek4308.livingseasons;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;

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
				.then(set));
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

	private static Component describe(float year) {
		int percent = (int) ((year - Math.floor(year)) * 100.0 + 0.5);
		return Component.translatable("livingseasons.command.season", Season.at(year).displayName(), percent);
	}
}
