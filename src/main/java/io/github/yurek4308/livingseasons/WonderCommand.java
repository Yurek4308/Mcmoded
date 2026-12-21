package io.github.yurek4308.livingseasons;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;

/** The parts of /season that call rare events and the storms of the Nether and the End. */
final class WonderCommand {
	private static final int OPERATOR = 2;

	private WonderCommand() {
	}

	/** /season event eclipse|meteor|ball_lightning|stop */
	static LiteralArgumentBuilder<CommandSourceStack> event() {
		return Commands.literal("event").requires(source -> source.hasPermission(OPERATOR))
				.then(Commands.literal("eclipse").executes(context -> eclipse(context.getSource())))
				.then(Commands.literal("meteor").executes(context -> meteor(context.getSource())))
				.then(Commands.literal("ball_lightning").executes(context -> ballLightning(context.getSource())))
				.then(Commands.literal("stop").executes(context -> stop(context.getSource(), Happening.ECLIPSE)));
	}

	/** /season nether ash_storm|stop */
	static LiteralArgumentBuilder<CommandSourceStack> nether() {
		return Commands.literal("nether").requires(source -> source.hasPermission(OPERATOR))
				.then(Commands.literal("ash_storm").executes(context -> {
					ServerLevel nether = context.getSource().getServer().getLevel(Level.NETHER);
					if (nether == null || !NetherTime.isHere(nether)) {
						return fail(context.getSource(), "nether_off");
					}
					NetherLife.startStorm(nether);
					return tell(context.getSource(), "ash_storm");
				}))
				.then(Commands.literal("stop").executes(context -> stop(context.getSource(), Happening.ASH_STORM)));
	}

	/** /season end star_storm|stop */
	static LiteralArgumentBuilder<CommandSourceStack> end() {
		return Commands.literal("end").requires(source -> source.hasPermission(OPERATOR))
				.then(Commands.literal("star_storm").executes(context -> {
					ServerLevel end = context.getSource().getServer().getLevel(Level.END);
					if (end == null || !EndTime.isHere(end)) {
						return fail(context.getSource(), "end_off");
					}
					EndLife.startStorm(end);
					return tell(context.getSource(), "star_storm");
				}))
				.then(Commands.literal("stop").executes(context -> stop(context.getSource(), Happening.STAR_STORM)));
	}

	private static int eclipse(CommandSourceStack source) {
		ServerLevel level = source.getServer().overworld();
		if (!Eclipse.isDaytime(level)) {
			return fail(source, "no_eclipse");
		}
		if (!SeasonClock.weather().wet) {
			Eclipse.begin(level);
			return tell(source, "eclipse");
		}
		return fail(source, "eclipse_clouds");
	}

	private static int meteor(CommandSourceStack source) throws CommandSyntaxException {
		ServerPlayer witness = source.getPlayerOrException();
		if (witness.level().dimension() != Level.OVERWORLD) {
			return fail(source, "overworld");
		}
		return tell(source, Meteors.fall(witness.serverLevel(), witness) ? "meteor" : "meteor_burns");
	}

	private static int ballLightning(CommandSourceStack source) {
		if (source.getLevel().dimension() != Level.OVERWORLD) {
			return fail(source, "overworld");
		}
		return BallLightning.form(source.getLevel(), BlockPos.containing(source.getPosition())) == null ? fail(source, "nothing") : tell(source, "ball_lightning");
	}

	private static int stop(CommandSourceStack source, Happening happening) {
		return Happenings.stop(source.getServer(), happening) ? tell(source, "stop") : fail(source, "nothing");
	}

	private static int tell(CommandSourceStack source, String what) {
		source.sendSuccess(() -> Component.translatable("livingseasons.command.event." + what), true);
		return 1;
	}

	private static int fail(CommandSourceStack source, String why) {
		source.sendFailure(Component.translatable("livingseasons.command.event." + why));
		return 0;
	}
}
