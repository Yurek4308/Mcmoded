package io.github.yurek4308.livingseasons;

import it.unimi.dsi.fastutil.longs.LongIterator;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.material.Fluids;

/**
 * A drought in a summer heatwave: ponds and lakes shrink back from their shores into mud, and now and then the drying bottom shows a chest
 * that sank long ago. When the rains come, the water comes back.
 */
public final class Drought {
	/** Water a drought may take away, at most, all over the world. */
	private static final int MOST = 1200;
	/** One drying shore in so many shows a sunken chest, and not more than this many all told. */
	private static final int CHEST_CHANCE = 250;
	private static final int MOST_CHESTS = 8;

	private Drought() {
	}

	public static boolean isDrought(float year, Weather weather) {
		return year >= 1.0F && year < 2.2F && weather == Weather.HEATWAVE;
	}

	/** Water at the very edge of a shore, one block deep, under the open sky. */
	public static boolean isShallowEdge(ServerLevel level, BlockPos pos) {
		if (!level.getFluidState(pos).is(Fluids.WATER) || !level.getFluidState(pos).isSource() || !level.getBlockState(pos).is(Blocks.WATER)
				|| !level.getFluidState(pos.below()).isEmpty() || !level.getBlockState(pos.above()).isAir() || !level.canSeeSky(pos.above())) {
			return false;
		}
		for (Direction side : Direction.Plane.HORIZONTAL) {
			if (level.getFluidState(pos.relative(side)).isEmpty() && level.getBlockState(pos.relative(side)).isFaceSturdy(level, pos.relative(side), Direction.UP)) {
				return true;
			}
		}
		return false;
	}

	/** Looked at every few seconds near each player: in a drought shores dry, in rain they fill again. */
	static void tick(ServerPlayer player) {
		ServerLevel level = player.serverLevel();
		if (!SeasonConfig.get().adventures || !SeasonClock.isRunning()) {
			return;
		}
		AdventureData data = AdventureData.get(level);
		RandomSource random = level.getRandom();
		if (isDrought(SeasonClock.year(), SeasonClock.weather())) {
			for (int tries = 0; tries < 10 && data.dried().size() < MOST; tries++) {
				BlockPos pos = player.blockPosition().offset(random.nextInt(49) - 24, random.nextInt(13) - 8, random.nextInt(49) - 24);
				if (isShallowEdge(level, pos)) {
					dry(level, data, pos, random);
				}
			}
		} else if (SeasonClock.weather().wet && !data.dried().isEmpty()) {
			int filled = 0;
			LongIterator it = data.dried().iterator();
			while (it.hasNext() && filled < 24) {
				long packed = it.nextLong();
				BlockPos pos = BlockPos.of(packed);
				if (!level.isLoaded(pos)) {
					continue;
				}
				if (level.getBlockState(pos).is(Blocks.MUD)) {
					level.setBlockAndUpdate(pos, Blocks.WATER.defaultBlockState());
				}
				it.remove();
				data.setDirty();
				filled++;
			}
		}
	}

	/** The water here dries up into mud; the bottom may show a chest. */
	public static void dry(ServerLevel level, AdventureData data, BlockPos pos, RandomSource random) {
		level.setBlockAndUpdate(pos, Blocks.MUD.defaultBlockState());
		data.dry(pos);
		level.sendParticles(ParticleTypes.CLOUD, pos.getX() + 0.5, pos.getY() + 0.3, pos.getZ() + 0.5, 2, 0.3, 0.1, 0.3, 0.01);
		if (data.chests() < MOST_CHESTS && random.nextInt(CHEST_CHANCE) == 0) {
			level.setBlockAndUpdate(pos, Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, Direction.Plane.HORIZONTAL.getRandomDirection(random)));
			if (level.getBlockEntity(pos) instanceof ChestBlockEntity chest) {
				chest.setLootTable(Adventures.SUNKEN_LOOT, random.nextLong());
			}
			data.chestFound();
		}
	}
}
