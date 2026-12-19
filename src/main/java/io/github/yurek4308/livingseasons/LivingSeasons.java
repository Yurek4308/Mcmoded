package io.github.yurek4308.livingseasons;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class LivingSeasons implements ModInitializer {
	public static final String MOD_ID = "livingseasons";
	public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

	private static final int SYNC_INTERVAL = 100;
	private static final int FIRST_SNOWFALL_TICKS = 12000;

	public static ResourceLocation id(String path) {
		return ResourceLocation.fromNamespaceAndPath(MOD_ID, path);
	}

	@Override
	public void onInitialize() {
		SeasonConfig.load();
		SeasonBlocks.init();
		SeasonChunks.init();
		PayloadTypeRegistry.playS2C().register(SeasonPayload.TYPE, SeasonPayload.CODEC);

		CommandRegistrationCallback.EVENT.register(
				(dispatcher, registryAccess, environment) -> SeasonCommand.register(dispatcher));
		ServerLifecycleEvents.SERVER_STARTED.register(
				server -> SeasonClock.setYear(SeasonData.get(server.overworld()).year()));
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
			SeasonClock.setYear(SeasonClock.OFF);
			SeasonChunks.clear();
		});
		ServerTickEvents.END_SERVER_TICK.register(LivingSeasons::tick);
		ServerPlayConnectionEvents.JOIN.register(
				(handler, sender, server) -> sync(handler.player, SeasonData.get(server.overworld()).year()));
	}

	private static void tick(MinecraftServer server) {
		ServerLevel overworld = server.overworld();
		SeasonData data = SeasonData.get(overworld);
		Season before = Season.at(data.year());
		data.advance(overworld.getDayTime(), SeasonConfig.get().daysPerSeason);
		SeasonClock.setYear(data.year());

		if (Season.at(data.year()) != before) {
			startSeason(server, Season.at(data.year()));
		} else if (server.getTickCount() % SYNC_INTERVAL == 0) {
			syncAll(server);
		}
	}

	/** Moves the world to another point of the year. */
	public static void changeYear(MinecraftServer server, float year) {
		SeasonData data = SeasonData.get(server.overworld());
		Season before = Season.at(data.year());
		data.setYear(year);
		SeasonChunks.catchUpAll();
		SeasonClock.setYear(data.year());
		if (Season.at(data.year()) != before) {
			startSeason(server, Season.at(data.year()));
		} else {
			syncAll(server);
		}
	}

	private static void startSeason(MinecraftServer server, Season season) {
		if (season == Season.WINTER) {
			server.overworld().setWeatherParameters(0, FIRST_SNOWFALL_TICKS, true, false);
		}
		syncAll(server);
		for (ServerPlayer player : server.getPlayerList().getPlayers()) {
			player.displayClientMessage(
					Component.translatable("livingseasons.message.begins." + season.id).withStyle(season.displayName().getStyle()),
					true);
		}
	}

	private static void syncAll(MinecraftServer server) {
		for (ServerPlayer player : server.getPlayerList().getPlayers()) {
			sync(player, SeasonClock.year());
		}
	}

	private static void sync(ServerPlayer player, float year) {
		if (ServerPlayNetworking.canSend(player, SeasonPayload.TYPE)) {
			ServerPlayNetworking.send(player, new SeasonPayload(year));
		}
	}
}
