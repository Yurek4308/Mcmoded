package io.github.yurek4308.livingseasons;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseTorchBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.phys.BlockHitResult;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class LivingSeasons implements ModInitializer {
	public static final String MOD_ID = "livingseasons";
	public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

	private static final int SYNC_INTERVAL = 40;
	private static final int FIRST_SNOWFALL_TICKS = 12000;

	public static ResourceLocation id(String path) {
		return ResourceLocation.fromNamespaceAndPath(MOD_ID, path);
	}

	@Override
	public void onInitialize() {
		SeasonConfig.load();
		SeasonSounds.init();
		SeasonBlocks.init();
		SeasonItems.init();
		SeasonEntities.init();
		SeasonChunks.init();
		PayloadTypeRegistry.playS2C().register(SeasonPayload.TYPE, SeasonPayload.CODEC);

		CommandRegistrationCallback.EVENT.register(
				(dispatcher, registryAccess, environment) -> SeasonCommand.register(dispatcher));
		ServerLifecycleEvents.SERVER_STARTED.register(
				server -> publish(SeasonData.get(server.overworld())));
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
			SeasonClock.stop();
			SeasonChunks.clear();
			Avalanche.clear();
		});
		ServerTickEvents.END_SERVER_TICK.register(LivingSeasons::tick);
		ServerPlayConnectionEvents.JOIN.register(
				(handler, sender, server) -> sync(handler.player));
		UseBlockCallback.EVENT.register(LivingSeasons::placeTorchInSnow);
	}

	private static void tick(MinecraftServer server) {
		ServerLevel overworld = server.overworld();
		SeasonData data = SeasonData.get(overworld);
		Season before = Season.at(data.year());
		long passed = data.advance(overworld.getDayTime(), SeasonConfig.get().daysPerSeason);
		Weather weatherBefore = data.weather();
		if (passed > 100L) {
			WeatherSystem.fastForward(overworld, data, (int) passed);
		}
		SkyShow skyBefore = data.sky();
		if (overworld.tickRateManager().runsNormally()) {
			WeatherSystem.tick(overworld, data);
			Climate.tick(overworld);
			Wildfires.tick(overworld);
			Avalanche.tickAll(overworld);
		}
		publish(data);

		if (Season.at(data.year()) != before) {
			startSeason(server, Season.at(data.year()));
		} else if (weatherBefore != data.weather() || skyBefore != data.sky() || server.getTickCount() % SYNC_INTERVAL == 0) {
			syncAll(server);
		}
	}

	/** Moves the world to another point of the year. */
	public static void changeYear(MinecraftServer server, float year) {
		SeasonData data = SeasonData.get(server.overworld());
		Season before = Season.at(data.year());
		data.setYear(year);
		data.forecast().clear();
		SeasonChunks.catchUpAll();
		WeatherSystem.endWinterWeather(server.overworld(), data);
		publish(data);
		if (Season.at(data.year()) != before) {
			startSeason(server, Season.at(data.year()));
		} else {
			syncAll(server);
		}
	}

	static void publish(SeasonData data) {
		SeasonClock.setYear(data.year());
		SeasonClock.setWeather(data.weather(), data.severity(), data.wind(), data.windStrength());
		SeasonClock.setWetness(data.wetness());
		SeasonClock.setOutlook(data.sky(), data.weatherTicks(), (float) SeasonConfig.get().daysPerSeason, data.forecast());
	}

	/** A torch, lantern or campfire melts its own place into the snow. */
	private static InteractionResult placeTorchInSnow(Player player, Level level, InteractionHand hand, BlockHitResult hit) {
		BlockPos pos = hit.getBlockPos();
		if (!player.isSpectator() && player.mayBuild()
				&& player.getItemInHand(hand).getItem() instanceof BlockItem item
				&& (item.getBlock() instanceof BaseTorchBlock || item.getBlock() instanceof LanternBlock
						|| item.getBlock() instanceof CampfireBlock)
				&& level.getBlockState(pos).getBlock() instanceof SnowLayerBlock) {
			level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
		}
		return InteractionResult.PASS;
	}

	private static void startSeason(MinecraftServer server, Season season) {
		if (season == Season.WINTER) {
			if (SeasonConfig.get().weather) {
				WeatherSystem.start(server.overworld(), SeasonData.get(server.overworld()), Weather.SNOWFALL, 0.5F, FIRST_SNOWFALL_TICKS);
				publish(SeasonData.get(server.overworld()));
			} else {
				server.overworld().setWeatherParameters(0, FIRST_SNOWFALL_TICKS, true, false);
			}
		}
		syncAll(server);
		for (ServerPlayer player : server.getPlayerList().getPlayers()) {
			player.displayClientMessage(
					Component.translatable("livingseasons.message.begins." + season.id).withStyle(season.displayName().getStyle()),
					true);
		}
	}

	static void syncAll(MinecraftServer server) {
		for (ServerPlayer player : server.getPlayerList().getPlayers()) {
			sync(player);
		}
	}

	private static void sync(ServerPlayer player) {
		if (ServerPlayNetworking.canSend(player, SeasonPayload.TYPE)) {
			ServerPlayNetworking.send(player, new SeasonPayload(SeasonClock.year(), SeasonClock.daysPerSeason(),
					SeasonClock.weather(), SeasonClock.severity(), SeasonClock.weatherTicks(),
					SeasonClock.wind().get2DDataValue(), SeasonClock.windStrength(), SeasonClock.wetness(),
					SeasonClock.sky(), SeasonClock.forecast()));
		}
	}
}
