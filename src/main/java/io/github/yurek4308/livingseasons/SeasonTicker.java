package io.github.yurek4308.livingseasons;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BiomeTags;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.SaplingBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;

/** Brings one column of the world in line with the season, a small step at a time. */
public final class SeasonTicker {
	/** Snow that settles in winter even without snowfall. */
	private static final int CLEAR_WEATHER_LAYERS = 2;
	private static final int SHADOW_DISTANCE = 32;

	private SeasonTicker() {
	}

	/**
	 * @param settled false while a chunk is still catching up with the season; the wind waits for that
	 * @return how many blocks changed
	 */
	public static int tickColumn(ServerLevel level, int x, int z, RandomSource random, boolean settled) {
		BlockPos ground = Snow.ground(level, x, z);
		Holder<Biome> holder = level.getBiome(ground);
		Biome biome = holder.value();
		// Places that vanilla keeps snowy all year are left alone.
		if (!SeasonClock.hasSeasons(biome) || biome.coldEnoughToSnow(ground)) {
			return 0;
		}
		if (level.getBlockState(ground.below()).is(SeasonBlocks.FLOOD_WATER)) {
			return Floods.tickColumn(level, ground, holder, random);
		}
		int changes = 0;
		if (SeasonConfig.get().fallingLeaves) {
			changes += Trees.tickColumn(level, x, z, random, settled);
			if (changes > 0) {
				// The crown changed, so the ground may be somewhere else now.
				ground = Snow.ground(level, x, z);
			}
		}
		changes += rot(level, ground);
		changes += Icicles.tickColumn(level, ground, random, SeasonClock.isCold(biome, ground));
		int floor = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
		changes += Forage.tickColumn(level, new BlockPos(x, floor, z), holder, random);
		if (floor < ground.getY()) {
			changes += tickUnderLeaves(level, new BlockPos(x, floor, z), holder, random);
		}
		return changes + (SeasonClock.isCold(biome, ground)
				? freeze(level, ground, holder, random, settled)
				: thaw(level, ground, holder, random));
	}

	/** Below a crown that has turned green again, the last snow, hail and water still have to go. */
	private static int tickUnderLeaves(ServerLevel level, BlockPos floor, Holder<Biome> biome, RandomSource random) {
		int rotten = rot(level, floor);
		if (rotten > 0 || SeasonClock.isCold(biome.value(), floor)) {
			return rotten;
		}
		BlockState state = level.getBlockState(floor);
		if (Snow.isSnow(state)) {
			return random.nextFloat() < meltChance(level, floor) ? Snow.meltAt(level, floor) : 0;
		}
		if (state.is(SeasonBlocks.HAILSTONES) && SeasonClock.weather() != Weather.HAIL) {
			level.removeBlock(floor, false);
			return 1;
		}
		BlockState below = level.getBlockState(floor.below());
		return below.is(SeasonBlocks.FLOOD_WATER) ? Floods.tickColumn(level, floor, biome, random)
				: state.is(SeasonBlocks.MUD_PUDDLE) ? Mud.tickColumn(level, floor, state, below, random) : 0;
	}

	private static int rot(ServerLevel level, BlockPos pos) {
		if (level.getBlockState(pos).is(SeasonBlocks.LEAF_PILE) && Trees.rots(SeasonClock.year(), pos)) {
			level.removeBlock(pos, false);
			return 1;
		}
		return 0;
	}

	private static int freeze(ServerLevel level, BlockPos pos, Holder<Biome> biome, RandomSource random, boolean settled) {
		int x = pos.getX();
		int z = pos.getZ();
		BlockState below = level.getBlockState(pos.below());
		if (below.is(SeasonBlocks.RIVER_ICE)) {
			int cracks = below.getValue(RiverIceBlock.CRACKS);
			if (cracks > 0) {
				level.setBlockAndUpdate(pos.below(), below.setValue(RiverIceBlock.CRACKS, cracks - 1));
				return 1;
			}
			return 0;
		}
		BlockPos top = Snow.top(level, pos);
		if (Climate.warmth(level, top) >= Climate.MELTING) {
			return Snow.remove(level, x, z, 1);
		}
		if (below.is(Blocks.WATER)) {
			if (SeasonConfig.get().freezeWater && below.getFluidState().isSource()
					&& level.getBlockState(pos).isAir()
					&& !biome.is(BiomeTags.IS_OCEAN) && !biome.is(BiomeTags.IS_DEEP_OCEAN)
					&& touchesShore(level, pos.below())) {
				// Shallow water on firm ground freezes into a smooth rink, a lake or a river into ice that can crack.
				level.setBlockAndUpdate(pos.below(), RinkIceBlock.wouldBeRink(level, pos.below()) ? ColdThings.RINK_ICE.defaultBlockState()
						: SeasonBlocks.RIVER_ICE.defaultBlockState());
				return 1;
			}
			return 0;
		}
		if (!biome.value().hasPrecipitation()) {
			return 0;
		}
		boolean snowing = level.isRaining();
		if (Roofs.isSteep(below)) {
			return snowing && random.nextInt(2) == 0 ? Roofs.addLayer(level, pos) : 0;
		}
		if (settled && SeasonConfig.get().wind && random.nextFloat() < SeasonClock.windStrength() * 0.6F) {
			int moved = Wind.drift(level, x, z);
			if (moved > 0) {
				return moved;
			}
		}
		int depth = Snow.depth(level, pos, top);
		if (depth == 0) {
			return Snow.add(level, x, z, 1, 1, false);
		}
		int max = SeasonConfig.get().maxSnowLayers;
		// Light snow leaves a dusting, heavy snow buries everything.
		float heaviness = SeasonClock.weather() == Weather.BLIZZARD ? 1.0F : 0.3F + 0.7F * SeasonClock.severity();
		int limit = snowing ? Math.max(CLEAR_WEATHER_LAYERS, Math.round(max * heaviness)) : CLEAR_WEATHER_LAYERS;
		if (depth < Math.min(limit, max) && random.nextFloat() < 0.15F + 0.35F * heaviness) {
			BlockPos target = Snow.settle(level, x, z);
			return Snow.add(level, target.getX(), target.getZ(), 1, max, false);
		}
		return 0;
	}

	private static int thaw(ServerLevel level, BlockPos pos, Holder<Biome> biome, RandomSource random) {
		int x = pos.getX();
		int z = pos.getZ();
		if (Snow.depth(level, x, z) > 0) {
			if (Climate.isChilled(level.getBlockState(pos.below()))) {
				return 0;
			}
			if (random.nextFloat() >= meltChance(level, Snow.top(level, x, z))) {
				return 0;
			}
			int melted = Snow.remove(level, x, z, 1);
			if (SeasonClock.year() < 0.7F && random.nextInt(22) == 0 && Snow.depth(level, x, z) == 0
					&& level.getBlockState(pos).isAir() && level.getBlockState(pos.below()).is(Blocks.GRASS_BLOCK)) {
				// Where the last snow has gone, the first flower comes up.
				level.setBlockAndUpdate(pos, SeasonBlocks.SNOWDROP.defaultBlockState());
			}
			return melted;
		}
		BlockState state = level.getBlockState(pos);
		if (state.is(SeasonBlocks.HAILSTONES) && SeasonClock.weather() != Weather.HAIL) {
			int amount = state.getValue(HailstonesBlock.AMOUNT);
			if (amount > 1) {
				level.setBlockAndUpdate(pos, state.setValue(HailstonesBlock.AMOUNT, amount - 1));
			} else {
				level.removeBlock(pos, false);
			}
			return 1;
		}
		BlockState below = level.getBlockState(pos.below());
		if (below.is(SeasonBlocks.RIVER_ICE)) {
			level.setBlockAndUpdate(pos.below(), Blocks.WATER.defaultBlockState());
			// In the spring some of it breaks off and drifts away.
			IceFloeEntity.thawed(level, pos.below());
			return 1;
		}
		if (below.is(ColdThings.RINK_ICE)) {
			level.setBlockAndUpdate(pos.below(), Blocks.WATER.defaultBlockState());
			return 1;
		}
		if (below.is(SeasonBlocks.SCORCHED_EARTH)) {
			return regrow(level, pos, state, random);
		}
		if (SeasonClock.weather() == Weather.HAIL && level.isRaining() && SeasonClock.severity() >= 0.5F) {
			int broken = batter(level, pos, state, below, random);
			if (broken > 0) {
				return broken;
			}
		}
		int mud = Mud.tickColumn(level, pos, state, below, random);
		return mud > 0 ? mud : Floods.tickColumn(level, pos, biome, random);
	}

	/** Heavy hail beats down crops, and glass where the settings allow it. */
	private static int batter(ServerLevel level, BlockPos pos, BlockState state, BlockState below, RandomSource random) {
		if (state.getBlock() instanceof CropBlock crop && random.nextFloat() < SeasonClock.severity() * 0.5F) {
			int age = crop.getAge(state);
			if (age == 0) {
				return 0;
			}
			level.setBlockAndUpdate(pos, crop.getStateForAge(age - 1));
			return 1;
		}
		if (SeasonConfig.get().hailBreaksGlass && SeasonClock.severity() >= 0.8F && random.nextInt(20) == 0
				&& below.getSoundType() == SoundType.GLASS && !below.is(BlockTags.ICE)) {
			level.destroyBlock(pos.below(), false);
			return 1;
		}
		return 0;
	}

	/** Burnt ground turns green again in spring, and now and then a tree takes root in the ashes. */
	private static int regrow(ServerLevel level, BlockPos pos, BlockState above, RandomSource random) {
		if (SeasonClock.season() != Season.SPRING && SeasonClock.season() != Season.SUMMER
				|| Wildfires.isDrySeason() || above.getBlock() instanceof SaplingBlock || Meteors.smokesNear(level, pos)) {
			return 0;
		}
		if (above.isAir() && random.nextInt(60) == 0) {
			level.setBlockAndUpdate(pos, (random.nextInt(3) == 0 ? Blocks.BIRCH_SAPLING : Blocks.OAK_SAPLING).defaultBlockState());
			return 1;
		}
		if (random.nextInt(3) == 0) {
			level.setBlockAndUpdate(pos.below(), Blocks.GRASS_BLOCK.defaultBlockState());
			return 1;
		}
		return 0;
	}

	/** Sunlit snow goes first. In spring, snow in the shade lasts much longer. */
	private static float meltChance(ServerLevel level, BlockPos pos) {
		if (SeasonClock.season() != Season.SPRING || level.isRaining()) {
			return 1.0F;
		}
		return level.isDay() && isSunlit(level, pos) ? 1.0F : 0.06F;
	}

	/** Walks from the snow towards the sun and looks for anything that casts a shadow. */
	static boolean isSunlit(ServerLevel level, BlockPos pos) {
		float angle = level.getSunAngle(1.0F);
		double dx = -Math.sin(angle);
		double dy = Math.cos(angle);
		if (dy <= 0.05) {
			return false;
		}
		BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
		for (int step = 1; step <= SHADOW_DISTANCE; step++) {
			cursor.set(pos.getX() + 0.5 + dx * step, pos.getY() + 0.5 + dy * step, pos.getZ() + 0.5);
			if (cursor.equals(pos)) {
				continue;
			}
			if (!Snow.isLoaded(level, cursor.getX(), cursor.getZ())) {
				return true;
			}
			if (level.getHeight(Heightmap.Types.MOTION_BLOCKING, cursor.getX(), cursor.getZ()) > cursor.getY()
					&& level.getBlockState(cursor).blocksMotion()) {
				return false;
			}
		}
		return true;
	}

	/** Water freezes from the banks inwards. */
	private static boolean touchesShore(ServerLevel level, BlockPos water) {
		for (Direction side : Direction.Plane.HORIZONTAL) {
			if (!level.getBlockState(water.relative(side)).is(Blocks.WATER)) {
				return true;
			}
		}
		return false;
	}

	/** Whether the cold stops a plant from growing here. A roof, even a glass one, protects it. */
	public static boolean stopsGrowth(ServerLevel level, BlockPos pos) {
		return SeasonConfig.get().winterStopsGrowth
				&& level.dimension() == Level.OVERWORLD
				&& SeasonClock.isRunning()
				&& level.getHeight(Heightmap.Types.MOTION_BLOCKING, pos.getX(), pos.getZ()) <= pos.getY()
				&& SeasonClock.isCold(level.getBiome(pos).value(), pos);
	}
}
