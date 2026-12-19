package io.github.yurek4308.livingseasons;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/** In late summer the grass is dry, and a single lightning strike sets it alight. The fire stops at water. */
public final class Wildfires {
	private static final int CHECK_INTERVAL = 200;
	private static final int STRIKE_ODDS = 200;

	/** Blocks the current fire may still burn. */
	private static int fuel;

	private Wildfires() {
	}

	public static boolean isDrySeason() {
		float year = SeasonClock.year();
		return year >= 1.55F && year < 2.1F;
	}

	static boolean isBurningWeather(ServerLevel level) {
		return isDrySeason() && !level.isRaining();
	}

	static void tick(ServerLevel level) {
		if (level.getGameTime() % CHECK_INTERVAL != 0L || !SeasonConfig.get().wildfires || !isBurningWeather(level)
				|| level.players().isEmpty() || level.getRandom().nextInt(SeasonClock.weather() == Weather.HEATWAVE ? STRIKE_ODDS / 4 : STRIKE_ODDS) != 0) {
			return;
		}
		ServerPlayer player = level.players().get(level.getRandom().nextInt(level.players().size()));
		strikeNear(level, player.blockPosition(), 40, 90);
	}

	/** Looks for dry grass around a point and strikes it. */
	public static boolean strikeNear(ServerLevel level, BlockPos around, int nearest, int farthest) {
		RandomSource random = level.getRandom();
		for (int i = 0; i < 40; i++) {
			double angle = random.nextDouble() * Math.PI * 2.0;
			double distance = nearest + random.nextDouble() * (farthest - nearest);
			int x = around.getX() + (int) (Math.cos(angle) * distance);
			int z = around.getZ() + (int) (Math.sin(angle) * distance);
			if (Snow.isLoaded(level, x, z) && strike(level, Snow.ground(level, x, z))) {
				return true;
			}
		}
		return false;
	}

	public static boolean strike(ServerLevel level, BlockPos pos) {
		fuel = SeasonConfig.get().wildfireSize;
		if (!spreadTo(level, pos)) {
			return false;
		}
		LightningBolt bolt = EntityType.LIGHTNING_BOLT.create(level);
		if (bolt != null) {
			bolt.moveTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
			bolt.setVisualOnly(true);
			level.addFreshEntity(bolt);
		}
		return true;
	}

	static boolean spreadTo(ServerLevel level, BlockPos pos) {
		if (fuel <= 0 || !level.isLoaded(pos) || !level.getBlockState(pos.below()).is(Blocks.GRASS_BLOCK)
				|| !SeasonClock.hasSeasons(level.getBiome(pos).value())) {
			return false;
		}
		BlockState state = level.getBlockState(pos);
		if (state.is(SeasonBlocks.GRASS_FIRE) || !state.getFluidState().isEmpty()
				|| !state.isAir() && !state.canBeReplaced() && !state.is(BlockTags.SMALL_FLOWERS) && !state.is(BlockTags.TALL_FLOWERS)) {
			return false;
		}
		fuel--;
		level.setBlockAndUpdate(pos, SeasonBlocks.GRASS_FIRE.defaultBlockState());
		return true;
	}
}
