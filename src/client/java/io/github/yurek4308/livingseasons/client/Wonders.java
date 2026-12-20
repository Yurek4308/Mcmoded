package io.github.yurek4308.livingseasons.client;

import io.github.yurek4308.livingseasons.HappeningPayload;
import io.github.yurek4308.livingseasons.Happenings;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;

/** Everything a player sees and hears of rare events, and of the seasons of the Nether and the End. */
final class Wonders {
	private Wonders() {
	}

	static void register() {
		ClientPlayNetworking.registerGlobalReceiver(HappeningPayload.TYPE, (payload, context) -> context.client().execute(() -> {
			// In a world of one's own the server runs in the same game and has set the times already.
			if (context.client().getSingleplayerServer() == null) {
				payload.apply();
			}
		}));
		ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> client.execute(() -> {
			if (client.getSingleplayerServer() == null) {
				Happenings.forget();
			}
			EclipseSky.reset();
		}));
		WorldRenderEvents.AFTER_TRANSLUCENT.register(context -> {
			float partialTick = context.tickCounter().getGameTimeDeltaPartialTick(false);
			EclipseSky.render(Minecraft.getInstance(), context.world(), partialTick);
		});
		HudRenderCallback.EVENT.register((graphics, tickCounter) -> Air.renderVeil(graphics, tickCounter.getGameTimeDeltaPartialTick(false)));
		ClientTickEvents.END_CLIENT_TICK.register(Wonders::tick);
	}

	private static void tick(Minecraft client) {
		ClientLevel level = client.level;
		if (level == null || client.player == null || client.isPaused()) {
			return;
		}
		EclipseSky.tick(client, level);
	}
}
