package io.github.yurek4308.livingseasons.smoke;

import com.mojang.datafixers.util.Pair;
import io.github.yurek4308.livingseasons.LivingSeasons;
import io.github.yurek4308.livingseasons.SeasonConfig;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.event.Event;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;

import java.lang.management.ManagementFactory;
import java.util.function.Predicate;

/** Starts a world by itself, photographs every season and quits. Used only by the automatic build. */
public final class SmokeRun implements ClientModInitializer {
	private static final String[] NAMES = {"summer", "autumn-early", "autumn", "winter", "spring"};
	private static final float[] YEARS = {1.2F, 2.3F, 2.8F, 3.5F, 0.25F};
	private static final int LOADING_TICKS = 600;
	private static final int SEASON_TICKS = 900;
	private static final int NORMAL_SPEED_TICKS = 200;

	private boolean started;
	private int ticks;
	private int lastServerTick = -1;
	private long worstTickMillis;
	private long seasonStart;
	private volatile long seasonMicros;
	private volatile long seasonWorstMicros;
	private volatile int seasonSamples;
	private int summerLeaves;
	private volatile BlockPos wide = BlockPos.ZERO;
	private volatile BlockPos close = BlockPos.ZERO;
	private volatile float yaw;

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
		if (!started) {
			if (client.screen instanceof TitleScreen) {
				started = true;
				SeasonConfig.get().changeSpeed = 4.0;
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
		int now = ticks++;
		if (now >= LOADING_TICKS) {
			worstTickMillis = Math.max(worstTickMillis, server.getAverageTickTimeNanos() / 1_000_000L);
		}
		if (now == 20) {
			client.options.hideGui = true;
			server.execute(() -> goToRiver(server));
		}
		if (now < LOADING_TICKS) {
			return;
		}
		int season = (now - LOADING_TICKS) / SEASON_TICKS;
		int step = (now - LOADING_TICKS) % SEASON_TICKS;
		if (season >= NAMES.length) {
			LivingSeasons.LOGGER.info("SMOKE OK");
			client.stop();
			return;
		}
		if (step == 0) {
			server.execute(() -> {
				look(server, wide, 28.0F);
				LivingSeasons.changeYear(server, YEARS[season]);
			});
			// Start every season at normal speed, to see what it costs a player's computer.
			SeasonConfig.get().changeSpeed = 1.0;
			worstTickMillis = 0;
			seasonMicros = 0;
			seasonWorstMicros = 0;
			seasonSamples = 0;
		} else if (step == NORMAL_SPEED_TICKS) {
			LivingSeasons.LOGGER.info("SMOKE {} leaves at normal speed: seasons use {} us per tick, worst {} us, whole tick {} ms", NAMES[season],
					seasonMicros / Math.max(1, seasonSamples), seasonWorstMicros, worstTickMillis);
			SeasonConfig.get().changeSpeed = 4.0;
		} else if (step == SEASON_TICKS - 200) {
			server.execute(() -> server.overworld().setWeatherParameters(12000, 0, false, false));
		} else if (step == SEASON_TICKS - 60) {
			checkSeason(client, NAMES[season]);
			photograph(client, (season + 1) + "-" + NAMES[season]);
			server.execute(() -> look(server, close, 15.0F));
		} else if (step == SEASON_TICKS - 5) {
			photograph(client, (season + 1) + "-" + NAMES[season] + "-close");
		}
	}

	private static void photograph(Minecraft client, String name) {
		Screenshot.grab(client.gameDirectory, name + ".png", client.getMainRenderTarget(),
				message -> LivingSeasons.LOGGER.info(message.getString()));
	}

	private void goToRiver(IntegratedServer server) {
		ServerLevel level = server.overworld();
		GameRules rules = level.getGameRules();
		rules.getRule(GameRules.RULE_DAYLIGHT).set(false, server);
		level.setDayTime(3500L);
		ServerPlayer player = server.getPlayerList().getPlayers().get(0);
		player.setGameMode(GameType.SPECTATOR);
		BlockPos forest = find(level, player.blockPosition(), biome -> biome.is(Biomes.FOREST));
		BlockPos river = find(level, forest, biome -> biome.is(Biomes.RIVER));
		BlockPos bank = find(level, river, biome -> biome.is(Biomes.FOREST));
		yaw = (float) Math.toDegrees(Math.atan2(-(bank.getX() - river.getX()), bank.getZ() - river.getZ()));
		wide = above(level, river, 24);
		close = above(level, clearing(level, bank), 3);
		look(server, wide, 28.0F);
	}

	/** A spot near the given one without trees overhead or right in front of the camera. */
	private static BlockPos clearing(ServerLevel level, BlockPos around) {
		for (int radius = 0; radius <= 40; radius++) {
			for (int x = -radius; x <= radius; x++) {
				for (int z = -radius; z <= radius; z++) {
					if (Math.max(Math.abs(x), Math.abs(z)) == radius && isClear(level, around.offset(x, 0, z))) {
						return around.offset(x, 0, z);
					}
				}
			}
		}
		return around;
	}

	private static boolean isClear(ServerLevel level, BlockPos pos) {
		int ground = level.getHeight(Heightmap.Types.MOTION_BLOCKING, pos.getX(), pos.getZ());
		if (!level.getBlockState(new BlockPos(pos.getX(), ground - 1, pos.getZ())).is(Blocks.GRASS_BLOCK)) {
			return false;
		}
		for (int x = -4; x <= 4; x++) {
			for (int z = -4; z <= 4; z++) {
				if (level.getHeight(Heightmap.Types.MOTION_BLOCKING, pos.getX() + x, pos.getZ() + z) > ground + 1) {
					return false;
				}
			}
		}
		return true;
	}

	private static BlockPos above(ServerLevel level, BlockPos pos, int height) {
		level.getChunk(pos);
		int ground = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, pos.getX(), pos.getZ());
		return new BlockPos(pos.getX(), Math.max(63, ground) + height, pos.getZ());
	}

	private void look(IntegratedServer server, BlockPos from, float pitch) {
		server.getPlayerList().getPlayers().get(0).teleportTo(server.overworld(),
				from.getX() + 0.5, from.getY(), from.getZ() + 0.5, yaw, pitch);
	}

	private static BlockPos find(ServerLevel level, BlockPos from, Predicate<Holder<Biome>> wanted) {
		Pair<BlockPos, Holder<Biome>> found = level.findClosestBiome3d(wanted, from, 6400, 32, 64);
		return found == null ? from : found.getFirst();
	}

	/** Counts snow-covered columns around the player. */
	private static int countSnow(Minecraft client) {
		int snow = 0;
		BlockPos center = client.player.blockPosition();
		for (int x = -48; x < 48; x++) {
			for (int z = -48; z < 48; z++) {
				BlockPos top = client.level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING, center.offset(x, 0, z));
				if (client.level.getBlockState(top).getBlock() instanceof SnowLayerBlock) {
					snow++;
				}
			}
		}
		return snow;
	}

	private void checkSeason(Minecraft client, String season) {
		int snow = countSnow(client);
		int color = client.getBlockColors().getColor(Blocks.OAK_LEAVES.defaultBlockState(), client.level,
				client.player.blockPosition(), 0);
		LivingSeasons.LOGGER.info("SMOKE {} leaves {} snow {} tick {} ms", season, Integer.toHexString(color), snow, worstTickMillis);
		worstTickMillis = 0;
		if (season.equals("winter") && snow < 2000 || season.equals("summer") && snow > 0) {
			throw new IllegalStateException("Unexpected snow cover in " + season + ": " + snow);
		}
		if (season.equals("summer")) {
			summerLeaves = color;
		} else if (season.equals("autumn") && color == summerLeaves) {
			throw new IllegalStateException("Leaves did not change colour in autumn");
		}
	}
}
