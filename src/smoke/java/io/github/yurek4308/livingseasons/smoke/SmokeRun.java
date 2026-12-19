package io.github.yurek4308.livingseasons.smoke;

import com.mojang.datafixers.util.Pair;
import io.github.yurek4308.livingseasons.LivingSeasons;
import io.github.yurek4308.livingseasons.SeasonConfig;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BiomeTags;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;

/** Starts a world by itself, photographs every season and quits. Used only by the automatic build. */
public final class SmokeRun implements ClientModInitializer {
	private static final String[] NAMES = {"summer", "autumn-early", "autumn", "winter", "spring"};
	private static final float[] YEARS = {1.2F, 2.3F, 2.8F, 3.5F, 0.25F};
	private static final int LOADING_TICKS = 600;
	private static final int SEASON_TICKS = 500;

	private boolean started;
	private int ticks;
	private int summerLeaves;

	@Override
	public void onInitializeClient() {
		ClientTickEvents.END_CLIENT_TICK.register(this::tick);
	}

	private void tick(Minecraft client) {
		if (!started) {
			if (client.screen instanceof TitleScreen) {
				started = true;
				SeasonConfig.get().changeSpeed = 20.0;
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
		int now = ticks++;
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
			server.execute(() -> LivingSeasons.changeYear(server, YEARS[season]));
		} else if (step == SEASON_TICKS - 20) {
			checkLeaves(client, NAMES[season]);
			Screenshot.grab(client.gameDirectory, (season + 1) + "-" + NAMES[season] + ".png",
					client.getMainRenderTarget(), message -> LivingSeasons.LOGGER.info(message.getString()));
		}
	}

	private static void goToRiver(IntegratedServer server) {
		ServerLevel level = server.overworld();
		GameRules rules = level.getGameRules();
		rules.getRule(GameRules.RULE_DAYLIGHT).set(false, server);
		level.setDayTime(3500L);
		ServerPlayer player = server.getPlayerList().getPlayers().get(0);
		player.setGameMode(GameType.SPECTATOR);
		Pair<BlockPos, Holder<Biome>> river = level.findClosestBiome3d(
				biome -> biome.is(BiomeTags.IS_RIVER) && biome.value().getBaseTemperature() > 0.2F,
				player.blockPosition(), 6400, 32, 64);
		BlockPos pos = river == null ? player.blockPosition() : river.getFirst();
		level.getChunk(pos);
		int y = Math.max(63, level.getHeight(Heightmap.Types.MOTION_BLOCKING, pos.getX(), pos.getZ())) + 18;
		player.teleportTo(level, pos.getX() + 0.5, y, pos.getZ() + 0.5, 45.0F, 28.0F);
	}

	private void checkLeaves(Minecraft client, String season) {
		int color = client.getBlockColors().getColor(Blocks.OAK_LEAVES.defaultBlockState(), client.level,
				client.player.blockPosition(), 0);
		LivingSeasons.LOGGER.info("SMOKE {} leaves {}", season, Integer.toHexString(color));
		if (season.equals("summer")) {
			summerLeaves = color;
		} else if (season.equals("autumn") && color == summerLeaves) {
			throw new IllegalStateException("Leaves did not change colour in autumn");
		}
	}
}
