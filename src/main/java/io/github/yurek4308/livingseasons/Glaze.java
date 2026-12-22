package io.github.yurek4308.livingseasons;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * Freezing rain. Now and then, just before the winter comes or just after it has gone, rain falls on frozen ground. Every drop
 * freezes where it lands: a glassy crust covers the ground, roofs and treetops, the trees tinkle in the wind, and a branch
 * snaps under the weight of its ice now and then.
 */
public final class Glaze {
	private static final int REACH = 32;
	private static final int TRIES = 24;
	/** How near the winter must be, as a part of the year. */
	private static final float NEAR = 0.12F;

	private Glaze() {
	}

	/** Whether the rain freezes today. Not every rainy day of those weeks, only about one in three. */
	public static boolean isIcyDay(Level level) {
		if (!SeasonClock.isRunning() || !SeasonConfig.get().freezingRain || level.dimension() != Level.OVERWORLD) {
			return false;
		}
		Weather weather = SeasonClock.weather();
		if (weather != Weather.DRIZZLE && weather != Weather.RAIN && weather != Weather.DOWNPOUR) {
			return false;
		}
		long day = Math.floorDiv(level.getDayTime(), 24000L);
		return Math.floorMod(day * 0x9E3779B97F4A7C15L >>> 40, 3L) == 0L;
	}

	/** Whether rain falling here freezes as it lands: it is still rain, but the winter is only days away, or has just left. */
	public static boolean isIcyRain(Level level, BlockPos pos) {
		return isIcyDay(level) && isIcyRain(level.getBiome(pos).value(), pos);
	}

	static boolean isIcyRain(Biome biome, BlockPos pos) {
		float year = SeasonClock.year();
		if (!SeasonClock.hasSeasons(biome) || SeasonClock.isCold(biome, pos.getY(), year)) {
			return false;
		}
		return SeasonClock.isCold(biome, pos.getY(), (year + NEAR) % 4.0F) || SeasonClock.isCold(biome, pos.getY(), (year + 4.0F - NEAR) % 4.0F);
	}

	static void tick(ServerLevel level) {
		if (level.getGameTime() % 10L != 0L || !level.isRaining() || !isIcyDay(level)) {
			return;
		}
		RandomSource random = level.getRandom();
		for (ServerPlayer player : level.players()) {
			for (int i = 0; i < TRIES; i++) {
				int x = player.getBlockX() + random.nextInt(REACH * 2 + 1) - REACH;
				int z = player.getBlockZ() + random.nextInt(REACH * 2 + 1) - REACH;
				if (Snow.isLoaded(level, x, z)) {
					glaze(level, level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING, new BlockPos(x, 0, z)));
				}
			}
			if (random.nextInt(60) == 0 && SeasonClock.windStrength() > 0.2F) {
				snap(level, player.blockPosition(), random);
			}
		}
	}

	private static void glaze(ServerLevel level, BlockPos top) {
		if (!level.getBlockState(top).isAir() || !level.isRainingAt(top) || !isIcyRain(level, top)) {
			return;
		}
		BlockState glaze = WinterThings.GLAZE.defaultBlockState();
		if (glaze.canSurvive(level, top)) {
			level.setBlockAndUpdate(top, glaze);
		}
	}

	/** A branch breaks off under its ice somewhere in the crown of a nearby tree. */
	private static void snap(ServerLevel level, BlockPos around, RandomSource random) {
		for (int i = 0; i < 12; i++) {
			BlockPos pos = around.offset(random.nextInt(17) - 8, random.nextInt(9) + 1, random.nextInt(17) - 8);
			BlockState state = level.getBlockState(pos);
			if (state.is(BlockTags.LEAVES) && level.getBlockState(pos.below()).isAir() && level.canSeeSky(pos.above())) {
				// The breaking of ice shows, and the branch falls.
				level.levelEvent(2001, pos.below(), Block.getId(Blocks.ICE.defaultBlockState()));
				level.playSound(null, pos, SoundEvents.WOOD_BREAK, SoundSource.BLOCKS, 0.9F, 0.7F + random.nextFloat() * 0.3F);
				Block.popResource(level, pos.below(), new ItemStack(Items.STICK, 1 + random.nextInt(2)));
				return;
			}
		}
	}
}
