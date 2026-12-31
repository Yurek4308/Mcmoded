package io.github.yurek4308.livingseasons;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BiomeTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.animal.AbstractFish;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.AABB;

/**
 * The year of the fish. In spring they come into the shallows in shoals to spawn, and bite well there; in autumn they leave
 * the shallows for deep water, where a line does better than near the shore.
 */
public final class Spawning {
	/** Deep enough to call deep, and shallow enough to call shallow, in blocks of water. */
	public static final int DEEP = 5;
	public static final int SHALLOW = 3;
	private static final int MOST_FISH = 10;

	private Spawning() {
	}

	public static boolean isSpawningTime(float year) {
		return year >= 0.1F && year < 1.0F;
	}

	public static boolean isAutumn(float year) {
		return year >= 2.0F && year < 2.95F;
	}

	/** How many blocks of water there are from here down. */
	public static int depth(ServerLevel level, BlockPos pos) {
		int depth = 0;
		BlockPos.MutableBlockPos at = pos.mutable();
		while (depth < 12 && level.getFluidState(at).is(Fluids.WATER)) {
			depth++;
			at.move(0, -1, 0);
		}
		return depth;
	}

	/**
	 * How much faster than usual the fish come to a hook in water this deep at this time of the year: 2 is twice as fast, 0.6
	 * a good deal slower.
	 */
	public static float bites(float year, int depth) {
		if (!SeasonConfig.get().spawningFish || !SeasonClock.isRunning()) {
			return 1.0F;
		}
		if (isSpawningTime(year)) {
			return depth <= SHALLOW ? 2.0F : 1.0F;
		}
		if (isAutumn(year)) {
			return depth >= DEEP ? 1.5F : depth <= SHALLOW ? 0.6F : 1.0F;
		}
		return 1.0F;
	}

	/** In spring a shoal of salmon swims into the shallows of a river near a player. */
	static void shoal(ServerPlayer player) {
		ServerLevel level = player.serverLevel();
		if (!SeasonConfig.get().spawningFish || !SeasonClock.isRunning() || !isSpawningTime(SeasonClock.year())) {
			return;
		}
		RandomSource random = level.getRandom();
		if (random.nextInt(3) != 0) {
			return;
		}
		AABB around = new AABB(player.blockPosition()).inflate(32.0, 12.0, 32.0);
		if (level.getEntitiesOfClass(AbstractFish.class, around).size() >= MOST_FISH) {
			return;
		}
		for (int tries = 0; tries < 12; tries++) {
			BlockPos pos = player.blockPosition().offset(random.nextInt(41) - 20, random.nextInt(9) - 6, random.nextInt(41) - 20);
			if (!level.getFluidState(pos).is(Fluids.WATER) || !level.getFluidState(pos.above()).isEmpty() && !level.getFluidState(pos.above()).is(Fluids.WATER)
					|| depth(level, pos) > SHALLOW || !level.getBiome(pos).is(BiomeTags.IS_RIVER) && !isNearRiverShore(level, pos)
					|| !level.canSeeSky(pos.above()) || pos.distSqr(player.blockPosition()) < 64.0) {
				continue;
			}
			int count = 3 + random.nextInt(3);
			for (int i = 0; i < count; i++) {
				BlockPos at = pos.offset(random.nextInt(3) - 1, 0, random.nextInt(3) - 1);
				if (level.getFluidState(at).is(Fluids.WATER)) {
					EntityType.SALMON.spawn(level, at, MobSpawnType.NATURAL);
				}
			}
			return;
		}
	}

	/** Shallow water at the edge of a lake or a pond counts too, in the woods and plains where salmon would come. */
	private static boolean isNearRiverShore(ServerLevel level, BlockPos pos) {
		return !level.getBiome(pos).is(BiomeTags.IS_OCEAN) && SeasonClock.hasSeasons(level.getBiome(pos).value())
				&& level.getBiome(pos).value().getBaseTemperature() < 0.9F;
	}
}
