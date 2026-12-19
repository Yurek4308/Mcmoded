package io.github.yurek4308.livingseasons;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.levelgen.Heightmap;

/** Blizzards, the changing wind, and how the cold treats players. */
public final class Storms {
	private static final int CHECK_INTERVAL = 200;
	private static final int BLIZZARD_ODDS = 50;
	private static final int SHORTEST = 2400;
	private static final int EXTRA = 3600;
	/** Light from torches and fires this bright keeps snow away and people warm. */
	static final int WARM_LIGHT = 10;
	private static final int MELT_RADIUS = 8;
	private static final int MELT_TRIES = 12;

	private Storms() {
	}

	static void tick(ServerLevel level, SeasonData data) {
		RandomSource random = level.getRandom();
		long time = level.getGameTime();
		if (time % 6000L == 0L && random.nextInt(2) == 0) {
			data.setWind(Direction.Plane.HORIZONTAL.getRandomDirection(random));
		}
		boolean deepWinter = SeasonClock.cooling(data.year()) > 0.7F;
		if (data.blizzard() > 0) {
			// The level data knows about the snowfall at once, isRaining() only after it has built up.
			data.setBlizzard(deepWinter && level.getLevelData().isRaining() ? data.blizzard() - 1 : 0);
		} else if (time % CHECK_INTERVAL == 0L && deepWinter && SeasonConfig.get().blizzards
				&& level.isRaining() && random.nextInt(BLIZZARD_ODDS) == 0) {
			data.setBlizzard(SHORTEST + random.nextInt(EXTRA));
		}
		for (ServerPlayer player : level.players()) {
			if (!player.isSpectator() && !player.isCreative() && isInBlizzard(player)) {
				freeze(player);
			}
			meltAroundTorches(level, player.blockPosition(), random);
		}
	}

	static void start(ServerLevel level, SeasonData data) {
		int length = SHORTEST + EXTRA;
		level.setWeatherParameters(0, length + 200, true, false);
		data.setBlizzard(length);
	}

	/** Out in the open during a blizzard, with no fire close by. */
	public static boolean isInBlizzard(Player player) {
		Level level = player.level();
		if (!SeasonClock.isBlizzard() || level.dimension() != Level.OVERWORLD) {
			return false;
		}
		BlockPos pos = BlockPos.containing(player.getEyePosition());
		return level.getHeight(Heightmap.Types.MOTION_BLOCKING, pos.getX(), pos.getZ()) <= pos.getY() + 1
				&& SeasonClock.isCold(level.getBiome(pos).value(), pos)
				&& level.getBrightness(LightLayer.BLOCK, pos) < WARM_LIGHT;
	}

	/** Vanilla thaws a player by two every tick. This adds a little more, so it takes half a minute to freeze. */
	private static void freeze(ServerPlayer player) {
		if (!player.canFreeze()) {
			return;
		}
		int gain = player.tickCount % 4 == 0 ? 3 : 2;
		player.setTicksFrozen(Math.min(player.getTicksRequiredToFreeze() + 2, player.getTicksFrozen() + gain));
	}

	/** Snow near a torch melts while you watch, so a row of torches clears a path. */
	private static void meltAroundTorches(ServerLevel level, BlockPos around, RandomSource random) {
		for (int i = 0; i < MELT_TRIES; i++) {
			int x = around.getX() + random.nextInt(MELT_RADIUS * 2 + 1) - MELT_RADIUS;
			int z = around.getZ() + random.nextInt(MELT_RADIUS * 2 + 1) - MELT_RADIUS;
			if (Snow.isLoaded(level, x, z) && Snow.depth(level, x, z) > 0
					&& level.getBrightness(LightLayer.BLOCK, Snow.top(level, x, z)) >= WARM_LIGHT) {
				Snow.remove(level, x, z, 1);
			}
		}
	}
}
