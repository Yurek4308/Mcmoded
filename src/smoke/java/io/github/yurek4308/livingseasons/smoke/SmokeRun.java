package io.github.yurek4308.livingseasons.smoke;

import io.github.yurek4308.livingseasons.Avalanche;
import io.github.yurek4308.livingseasons.BareBranchesBlock;
import io.github.yurek4308.livingseasons.LivingSeasons;
import io.github.yurek4308.livingseasons.SeasonBlocks;
import io.github.yurek4308.livingseasons.SeasonConfig;
import io.github.yurek4308.livingseasons.Snow;
import io.github.yurek4308.livingseasons.Wildfires;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.event.Event;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;

import java.lang.management.ManagementFactory;
import java.util.List;
import java.util.function.Consumer;

/** Starts a world by itself, plays through the year, photographs it and quits. Used only by the automatic build. */
public final class SmokeRun implements ClientModInitializer {
	private record View(int x, int y, int z, float yaw, float pitch) {
	}

	private record Scene(String name, int ticks, View view, boolean photo, Consumer<ServerLevel> start) {
	}

	private static final View VALLEY = new View(-4, 22, -34, 0.0F, 30.0F);
	private static final View HOUSE = new View(-13, 8, -9, -42.0F, 22.0F);
	private static final View BEHIND = new View(19, 9, -4, 62.0F, 24.0F);
	private static final View FARM = new View(6, 8, -19, -35.0F, 32.0F);
	private static final View DOORSTEP = new View(0, 2, -8, 0.0F, 4.0F);
	private static final View LAWN = new View(-9, 1, -6, -35.0F, 24.0F);
	private static final View SLOPE = new View(300, 24, 34, 180.0F, 14.0F);

	private volatile BlockPos valley = BlockPos.ZERO;

	private final List<Scene> scenes = List.of(
			new Scene("loading", 500, VALLEY, false, level -> {
				Site.buildValley(level, valley);
				Site.buildMountain(level, valley.offset(300, 0, 0));
				year(level, 1.2F);
			}),
			new Scene("01-summer", 120, VALLEY, true, level -> { }),
			new Scene("02-autumn", 260, VALLEY, true, level -> year(level, 2.5F)),
			new Scene("03-leaf-fall", 700, HOUSE, true, level -> year(level, 2.78F)),
			new Scene("winter-at-normal-speed", 200, VALLEY, false, level -> {
				SeasonConfig.get().changeSpeed = 1.0;
				year(level, 3.2F);
			}),
			new Scene("04-winter", 1500, VALLEY, true, level -> {
				SeasonConfig.get().changeSpeed = 10.0;
				Site.command(level.getServer(), "season weather snowfall extreme 60");
			}),
			new Scene("05-drifts", 60, BEHIND, true, level -> { }),
			new Scene("06-snowy-house", 60, HOUSE, true, level -> { }),
			new Scene("07-blizzard", 420, DOORSTEP, true, level -> {
				SeasonConfig.get().changeSpeed = 4.0;
				player(level).setGameMode(GameType.SURVIVAL);
				Site.command(level.getServer(), "season weather blizzard severe 20");
			}),
			new Scene("08-slope", 400, SLOPE, true, level -> {
				player(level).setGameMode(GameType.SPECTATOR);
				Site.command(level.getServer(), "weather clear");
				BlockPos foot = valley.offset(300, 0, 0);
				for (int x = -32; x <= 32; x++) {
					for (int z = -56; z < 0; z++) {
						int missing = 7 - Snow.depth(level, foot.getX() + x, foot.getZ() + z);
						Snow.add(level, foot.getX() + x, foot.getZ() + z, missing, 8, false);
					}
				}
			}),
			new Scene("09-avalanche", 45, SLOPE, true, level -> {
				BlockPos high = Snow.top(level, valley.getX() + 300, valley.getZ() - 40);
				check(Avalanche.trigger(level, high), "The avalanche did not start");
			}),
			new Scene("10-buried", 300, SLOPE, true, level -> { }),
			new Scene("11-melting", 260, VALLEY, true, level -> {
				SeasonConfig.get().changeSpeed = 10.0;
				year(level, 0.12F);
			}),
			new Scene("12-flood", 900, FARM, true, level -> year(level, 0.5F)),
			new Scene("summer-sun", 900, VALLEY, false, level -> year(level, 1.1F)),
			new Scene("16-hail", 700, HOUSE, true, level -> Site.command(level.getServer(), "season weather hail extreme 20")),
			new Scene("16-hailstones", 60, LAWN, true, level -> { }),
			new Scene("17-thunderstorm", 200, HOUSE, true, level -> Site.command(level.getServer(), "season weather thunderstorm extreme 20")),
			new Scene("18-fog", 260, VALLEY, true, level -> Site.command(level.getServer(), "season weather fog severe 20")),
			new Scene("13-dry-summer", 400, VALLEY, true, level -> {
				Site.command(level.getServer(), "season weather clear");
				year(level, 1.85F);
			}),
			new Scene("14-grass-fire", 130, VALLEY, true, level ->
					check(Wildfires.strike(level, Snow.ground(level, valley.getX() - 24, valley.getZ() + 20)), "No fire")),
			new Scene("15-burnt", 500, VALLEY, true, level -> { }));

	private boolean started;
	private int scene = -1;
	private int step;
	private int lastServerTick = -1;
	private long worstTickMillis;
	private long seasonStart;
	private volatile long seasonMicros;
	private volatile long seasonWorstMicros;
	private volatile int seasonSamples;
	private volatile RuntimeException failure;

	@Override
	public void onInitializeClient() {
		// Time the seasons alone, between a listener that runs before them and one that runs after.
		ResourceLocation before = LivingSeasons.id("smoke_before");
		ResourceLocation after = LivingSeasons.id("smoke_after");
		ServerTickEvents.END_WORLD_TICK.addPhaseOrdering(before, Event.DEFAULT_PHASE);
		ServerTickEvents.END_WORLD_TICK.addPhaseOrdering(Event.DEFAULT_PHASE, after);
		ServerTickEvents.END_WORLD_TICK.register(before, level -> seasonStart = cpuTime());
		ServerTickEvents.END_WORLD_TICK.register(after, level -> {
			if (level.dimension() == Level.OVERWORLD) {
				long micros = (cpuTime() - seasonStart) / 1000L;
				seasonMicros += micros;
				seasonWorstMicros = Math.max(seasonWorstMicros, micros);
				seasonSamples++;
			}
		});
		ClientTickEvents.END_CLIENT_TICK.register(this::tick);
	}

	private static long cpuTime() {
		return ManagementFactory.getThreadMXBean().getCurrentThreadCpuTime();
	}

	private void tick(Minecraft client) {
		if (failure != null) {
			throw failure;
		}
		if (!started) {
			if (client.screen instanceof TitleScreen) {
				started = true;
				SeasonConfig.get().changeSpeed = 10.0;
				client.createWorldOpenFlows().createFreshLevel("smoke",
						new LevelSettings("smoke", GameType.CREATIVE, false, Difficulty.PEACEFUL, true,
								new GameRules(), WorldDataConfiguration.DEFAULT),
						new WorldOptions(20261219L, true, false),
						WorldPresets::createNormalWorldDimensions, client.screen);
			}
			return;
		}
		IntegratedServer server = client.getSingleplayerServer();
		if (client.level == null || client.player == null || server == null) {
			return;
		}
		// Follow the server, which may be slower than the client on a build machine.
		int serverTick = server.getTickCount();
		if (serverTick == lastServerTick) {
			return;
		}
		lastServerTick = serverTick;
		worstTickMillis = Math.max(worstTickMillis, server.getAverageTickTimeNanos() / 1_000_000L);

		if (scene < 0) {
			client.options.hideGui = true;
			BlockPos spawn = client.player.blockPosition();
			valley = new BlockPos(spawn.getX(), Site.GROUND, spawn.getZ());
			server.execute(() -> {
				ServerLevel level = server.overworld();
				level.getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(false, server);
				level.getGameRules().getRule(GameRules.RULE_DOMOBSPAWNING).set(false, server);
				level.getGameRules().getRule(GameRules.RULE_WEATHER_CYCLE).set(false, server);
				level.setDayTime(4000L);
				player(level).setGameMode(GameType.SPECTATOR);
			});
			begin(client, server, 0);
			return;
		}
		Scene current = scenes.get(scene);
		step++;
		if (step < current.ticks()) {
			if (step == current.ticks() - 150 && current.name().equals("04-winter")) {
				// A clear sky for the winter photographs, and time for the picture to catch up.
				SeasonConfig.get().changeSpeed = 0.0;
				server.execute(() -> Site.command(server, "weather clear"));
			}
			return;
		}
		report(client, current);
		if (scene + 1 == scenes.size()) {
			LivingSeasons.LOGGER.info("SMOKE OK");
			client.stop();
		} else {
			begin(client, server, scene + 1);
		}
	}

	private void begin(Minecraft client, IntegratedServer server, int number) {
		scene = number;
		step = 0;
		worstTickMillis = 0;
		seasonMicros = 0;
		seasonWorstMicros = 0;
		seasonSamples = 0;
		Scene next = scenes.get(number);
		client.options.hideGui = !next.name().contains("blizzard");
		server.execute(() -> {
			try {
				next.start().accept(server.overworld());
			} catch (RuntimeException e) {
				failure = e;
			}
			View view = next.view();
			player(server.overworld()).teleportTo(server.overworld(), valley.getX() + view.x() + 0.5, Site.GROUND + view.y(),
					valley.getZ() + view.z() + 0.5, view.yaw(), view.pitch());
		});
	}

	private void report(Minecraft client, Scene current) {
		int snow = 0;
		int piles = 0;
		int bare = 0;
		int flood = 0;
		int burnt = 0;
		for (BlockPos pos : BlockPos.betweenClosed(valley.offset(-40, 0, -40), valley.offset(40, 16, 40))) {
			BlockState state = client.level.getBlockState(pos);
			snow += state.getBlock() instanceof SnowLayerBlock ? 1 : 0;
			piles += state.is(SeasonBlocks.LEAF_PILE) ? 1 : 0;
			bare += state.getBlock() instanceof BareBranchesBlock ? 1 : 0;
			flood += state.is(SeasonBlocks.FLOOD_WATER) ? 1 : 0;
			burnt += state.is(SeasonBlocks.SCORCHED_EARTH) ? 1 : 0;
		}
		LivingSeasons.LOGGER.info("SMOKE {}: snow {} piles {} bare {} flood {} burnt {} frozen {} | mod {} us, worst {} us, tick {} ms",
				current.name(), snow, piles, bare, flood, burnt, client.player.getTicksFrozen(),
				seasonMicros / Math.max(1, seasonSamples), seasonWorstMicros, worstTickMillis);
		if (current.photo()) {
			Screenshot.grab(client.gameDirectory, current.name() + ".png", client.getMainRenderTarget(),
					message -> LivingSeasons.LOGGER.info(message.getString()));
		}
		switch (current.name()) {
			case "01-summer" -> check(snow == 0 && bare == 0, "Summer should be green");
			case "03-leaf-fall" -> check(piles > 0 && bare > 0, "Leaves should fall in autumn");
			case "04-winter" -> check(snow > 4000 && bare > 0, "Winter should be white");
			case "07-blizzard" -> check(client.player.getTicksFrozen() > 0, "A blizzard should freeze players");
			case "12-flood" -> check(flood > 0, "Rivers should rise in spring");
			case "15-burnt" -> check(burnt > 100, "Dry grass should burn");
			default -> { }
		}
	}

	private static void check(boolean condition, String message) {
		if (!condition) {
			throw new IllegalStateException(message);
		}
	}

	private static void year(ServerLevel level, float year) {
		LivingSeasons.changeYear(level.getServer(), year);
	}

	private static ServerPlayer player(ServerLevel level) {
		return level.getServer().getPlayerList().getPlayers().get(0);
	}
}
