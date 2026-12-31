package io.github.yurek4308.livingseasons;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.StemBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * Each crop in its season. Wheat grows best from spring to midsummer and slowly after, so that winter wheat sown in autumn comes up
 * in spring; carrots and potatoes go on into autumn; beetroot likes the cool of spring and autumn; pumpkins and melons need the
 * summer and set their fruit only from late summer. In winter a roof keeps the frost off, but only roots grow under it; wheat,
 * pumpkins and melons need the sun of their season.
 */
public final class Fields {
	private Fields() {
	}

	/** How fast this crop grows at this time of the year, from 0 to 1. @param roofed whether it grows under a roof */
	public static float pace(Block block, float year, boolean roofed) {
		int season = Math.min(3, (int) year);
		if (season == 3) {
			// In the open nothing grows in winter anyway; under a roof roots and greens do, slowly.
			if (block == Blocks.CARROTS || block == Blocks.POTATOES || block == Blocks.BEETROOTS) {
				return 0.6F;
			}
			return block == Blocks.WHEAT ? 0.15F : block instanceof StemBlock ? 0.05F : 0.5F;
		}
		if (block == Blocks.WHEAT) {
			return season == 2 ? 0.5F : 1.0F;
		}
		if (block == Blocks.CARROTS || block == Blocks.POTATOES) {
			return season == 2 ? 0.8F : 1.0F;
		}
		if (block == Blocks.BEETROOTS) {
			return season == 1 ? 0.6F : 1.0F;
		}
		if (block instanceof StemBlock) {
			return season == 0 ? 0.3F : season == 2 ? 0.8F : 1.0F;
		}
		if (block == Blocks.SWEET_BERRY_BUSH) {
			return season == 0 ? 0.5F : season == 2 ? 0.6F : 1.0F;
		}
		return 1.0F;
	}

	/** Whether a pumpkin or a melon stem may set its fruit now: from late summer through the autumn. */
	public static boolean setsFruit(float year) {
		return year >= 1.6F && year < 2.95F;
	}

	/** Whether this growth tick of a crop is skipped because it is not its season. */
	public static boolean skips(ServerLevel level, BlockPos pos, BlockState state, RandomSource random) {
		if (!SeasonConfig.get().cropSeasons || !SeasonClock.isRunning() || level.dimension() != Level.OVERWORLD
				|| !SeasonClock.hasSeasons(level.getBiome(pos).value())) {
			return false;
		}
		float year = SeasonClock.year();
		Block block = state.getBlock();
		if (block instanceof StemBlock && state.getValue(StemBlock.AGE) >= StemBlock.MAX_AGE && !setsFruit(year)) {
			return true;
		}
		boolean roofed = level.getHeight(Heightmap.Types.MOTION_BLOCKING, pos.getX(), pos.getZ()) > pos.getY() + 1;
		return random.nextFloat() >= pace(block, year, roofed);
	}
}
