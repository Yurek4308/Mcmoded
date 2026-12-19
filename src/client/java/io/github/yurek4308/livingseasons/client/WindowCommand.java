package io.github.yurek4308.livingseasons.client;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import io.github.yurek4308.livingseasons.SeasonConfig;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandManager;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.minecraft.network.chat.Component;

/** /windows changes how the glass looks for this player only: /windows detail 64, /windows off. */
final class WindowCommand {
	private WindowCommand() {
	}

	static void register(CommandDispatcher<FabricClientCommandSource> dispatcher) {
		LiteralArgumentBuilder<FabricClientCommandSource> detail = ClientCommandManager.literal("detail")
				.then(ClientCommandManager.literal("auto").executes(context -> setDetail(context.getSource(), 0)));
		for (int dots : new int[] {16, 32, 64, 128}) {
			detail.then(ClientCommandManager.literal(String.valueOf(dots)).executes(context -> setDetail(context.getSource(), dots)));
		}
		dispatcher.register(ClientCommandManager.literal("windows").then(detail)
				.then(ClientCommandManager.literal("on").executes(context -> toggle(context.getSource(), true)))
				.then(ClientCommandManager.literal("off").executes(context -> toggle(context.getSource(), false))));
	}

	private static int setDetail(FabricClientCommandSource source, int dots) {
		SeasonConfig.get().windowDetail = dots;
		SeasonConfig.save();
		WindowPanes.repaint();
		Footprints.repaint();
		source.sendFeedback(Component.translatable("livingseasons.command.detail", Overlays.detail()));
		return 1;
	}

	private static int toggle(FabricClientCommandSource source, boolean on) {
		SeasonConfig.get().windowEffects = on;
		SeasonConfig.save();
		source.sendFeedback(Component.translatable(on ? "livingseasons.command.windows_on" : "livingseasons.command.windows_off"));
		return 1;
	}
}
