package io.github.yurek4308.livingseasons;

import io.github.yurek4308.livingseasons.mixin.MobAccessor;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.CommonLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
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
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.ai.goal.GoalSelector;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.animal.FlyingAnimal;
import net.minecraft.world.entity.animal.Turtle;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseTorchBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.state.BlockState;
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
		WonderBlocks.init();
		WonderEntities.init();
		SeasonEntities.init();
		WardrobeMenu.init();
		Wardrobe.init();
		Body.init();
		Lining.init();
		Nature.init();
		SeasonChunks.init();
		Speed.init();
		Happenings.init();
		Leisure.init();
		Climate.init();
		Feats.init();
		GuideBook.init();
		PayloadTypeRegistry.playS2C().register(SeasonPayload.TYPE, SeasonPayload.CODEC);
		PayloadTypeRegistry.playS2C().register(CanvasPayload.TYPE, CanvasPayload.CODEC);
		PayloadTypeRegistry.playC2S().register(StrokePayload.TYPE, StrokePayload.CODEC);
		PayloadTypeRegistry.playS2C().register(WardrobePayload.TYPE, WardrobePayload.CODEC);
		PayloadTypeRegistry.playC2S().register(WardrobeRequest.TYPE, WardrobeRequest.CODEC);
		PayloadTypeRegistry.playS2C().register(BodyPayload.TYPE, BodyPayload.CODEC);
		PayloadTypeRegistry.playC2S().register(DrinkPayload.TYPE, DrinkPayload.CODEC);
		ServerPlayNetworking.registerGlobalReceiver(DrinkPayload.TYPE, (sip, context) -> Drinking.sip(context.player()));
		PayloadTypeRegistry.playC2S().register(SnowPayload.TYPE, SnowPayload.CODEC);
		ServerPlayNetworking.registerGlobalReceiver(SnowPayload.TYPE, (brushed, context) -> Body.touchSnow(context.player()));
		PayloadTypeRegistry.playC2S().register(CatchPayload.TYPE, CatchPayload.CODEC);
		ServerPlayNetworking.registerGlobalReceiver(CatchPayload.TYPE, (caught, context) -> Fireflies.catchOne(context.player(), caught.kind()));
		PayloadTypeRegistry.playS2C().register(SettingsPayload.TYPE, SettingsPayload.CODEC);
		PayloadTypeRegistry.playC2S().register(SettingsPayload.TYPE, SettingsPayload.CODEC);
		ServerPlayNetworking.registerGlobalReceiver(WardrobeRequest.TYPE, (request, context) -> WardrobeMenu.open(context.player()));
		ServerPlayNetworking.registerGlobalReceiver(SettingsPayload.TYPE, (wanted, context) -> SettingsPayload.receive(context.player(), wanted));
		ServerPlayNetworking.registerGlobalReceiver(StrokePayload.TYPE, (stroke, context) -> Paintings.receive(context.player(), stroke));
		ServerTickEvents.END_WORLD_TICK.register(Speed.timedWorld(level -> Paintings.get(level).tick(level)));
		CommonLifecycleEvents.TAGS_LOADED.register((registries, client) -> Windows.forget());

		CommandRegistrationCallback.EVENT.register(
				(dispatcher, registryAccess, environment) -> SeasonCommand.register(dispatcher));
		ServerLifecycleEvents.SERVER_STARTED.register(
				server -> publish(SeasonData.get(server.overworld())));
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
			SeasonClock.stop();
			SeasonChunks.clear();
			Avalanche.clear();
			Body.clear();
			Trails.clear();
			Drinking.clear();
		});
		ServerTickEvents.END_SERVER_TICK.register(Speed.timed(LivingSeasons::tick));
		ServerPlayConnectionEvents.JOIN.register(
				(handler, sender, server) -> {
					Paintings.forget(handler.player);
					Body.forget(handler.player);
					sync(handler.player);
					Wardrobe.tell(handler.player, handler.player);
					SettingsPayload.tell(handler.player);
				});
		UseBlockCallback.EVENT.register(LivingSeasons::placeTorchInSnow);
		UseBlockCallback.EVENT.register(LivingSeasons::drawOrDig);
		UseBlockCallback.EVENT.register(Drinking::fromCauldron);
		ServerEntityEvents.ENTITY_LOAD.register((entity, level) -> {
			if (entity instanceof Animal animal && !(entity instanceof FlyingAnimal) && !(entity instanceof Turtle)) {
				GoalSelector goals = ((MobAccessor) animal).livingseasons$goals();
				// Some animals think in another way and have no goals at all.
				if (!goals.getAvailableGoals().isEmpty() && goals.getAvailableGoals().stream().noneMatch(goal -> goal.getGoal() instanceof SeekShadeGoal)) {
					goals.addGoal(5, new SeekShadeGoal(animal));
				}
			}
		});
	}

	private static void tick(MinecraftServer server) {
		ServerLevel overworld = server.overworld();
		SeasonData data = SeasonData.get(overworld);
		Season before = Season.at(data.year());
		Phase phaseBefore = Phase.at(data.year());
		long passed = data.advance(overworld.getDayTime(), SeasonConfig.get().daysPerSeason);
		Weather weatherBefore = data.weather();
		if (passed > 100L) {
			WeatherSystem.fastForward(overworld, data, (int) passed);
		}
		SkyShow skyBefore = data.sky();
		if (overworld.tickRateManager().runsNormally()) {
			WeatherSystem.tick(overworld, data);
			Climate.tick(overworld);
			Body.tick(server);
			Trails.tick(overworld);
			Wildfires.tick(overworld);
			Avalanche.tickAll(overworld);
		}
		publish(data);

		if (Season.at(data.year()) != before) {
			startSeason(server, Season.at(data.year()));
		} else if (Phase.at(data.year()) != phaseBefore) {
			syncAll(server);
			announce(server, Phase.at(data.year()));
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
		SeasonClock.setCoating(data.grime(), data.plaster());
		SeasonClock.setCloudiness(data.cloudiness());
		SeasonClock.setOutlook(data.sky(), data.weatherTicks(), (float) SeasonConfig.get().daysPerSeason, data.forecast());
	}

	/** A torch, lantern or campfire melts its own place into the snow. */
	private static InteractionResult placeTorchInSnow(Player player, Level level, InteractionHand hand, BlockHitResult hit) {
		BlockPos pos = hit.getBlockPos();
		if (!player.isSpectator() && player.mayBuild()
				&& player.getItemInHand(hand).getItem() instanceof BlockItem item
				&& (item.getBlock() instanceof BaseTorchBlock || item.getBlock() instanceof LanternBlock && !(item.getBlock() instanceof FireflyJarBlock)
						|| item.getBlock() instanceof CampfireBlock)
				&& level.getBlockState(pos).getBlock() instanceof SnowLayerBlock) {
			level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
		}
		return InteractionResult.PASS;
	}

	/**
	 * Sneaking with a ball draws instead of throwing. The lines themselves come from the client, which knows every
	 * movement of the mouse. A bare hand scoops mud out of a puddle.
	 */
	private static InteractionResult drawOrDig(Player player, Level level, InteractionHand hand, BlockHitResult hit) {
		if (hand != InteractionHand.MAIN_HAND || player.isSpectator()) {
			return InteractionResult.PASS;
		}
		BlockPos pos = hit.getBlockPos();
		BlockState state = level.getBlockState(pos);
		ItemStack stack = player.getMainHandItem();
		if (stack.isEmpty() && state.is(SeasonBlocks.MUD_PUDDLE) && player.mayBuild()) {
			if (!level.isClientSide) {
				int size = state.getValue(MudPuddleBlock.SIZE);
				if (size > 1) {
					level.setBlockAndUpdate(pos, state.setValue(MudPuddleBlock.SIZE, size - 1));
				} else {
					level.removeBlock(pos, false);
				}
				player.getInventory().placeItemBackInInventory(new ItemStack(SeasonItems.MUD_BALL, 2));
				level.playSound(null, pos, SeasonSounds.STEP_MUD, SoundSource.PLAYERS, 0.8F, 1.0F);
			}
			return InteractionResult.sidedSuccess(level.isClientSide);
		}
		if (!stack.isEmpty() && Paintings.isDrawing(player)) {
			return InteractionResult.CONSUME;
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

	/** Tells everybody that the season enters a new part, such as the first frosts. */
	private static void announce(MinecraftServer server, Phase phase) {
		Component message = Component.translatable("livingseasons.message.phase." + phase.id)
				.withStyle(Season.at(phase.begins()).displayName().getStyle());
		for (ServerPlayer player : server.getPlayerList().getPlayers()) {
			player.displayClientMessage(message, true);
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
					SeasonClock.grime(), SeasonClock.plaster(), SeasonClock.cloudiness(), SeasonClock.sky(), SeasonClock.forecast()));
		}
	}
}
