package io.github.yurek4308.livingseasons;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BiomeTags;
import net.minecraft.core.Holder;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;

/** Builds up and melts snow and ice, one random column at a time. */
public final class SeasonTicker {
	/** Columns tried per chunk per tick at normal speed. */
	private static final double COLUMNS_PER_TICK = 0.25;
	/** Snow that settles in winter even without snowfall. */
	private static final int CLEAR_WEATHER_LAYERS = 2;
	private static final int SHADOW_DISTANCE = 32;

	private SeasonTicker() {
	}

	public static void tickChunk(ServerLevel level, LevelChunk chunk) {
		if (level.dimension() != Level.OVERWORLD || !SeasonClock.isRunning()) {
			return;
		}
		RandomSource random = level.getRandom();
		double columns = COLUMNS_PER_TICK * SeasonConfig.get().changeSpeed;
		int count = (int) columns;
		if (random.nextDouble() < columns - count) {
			count++;
		}
		for (int i = 0; i < count; i++) {
			int x = chunk.getPos().getMinBlockX() + random.nextInt(16);
			int z = chunk.getPos().getMinBlockZ() + random.nextInt(16);
			tickColumn(level, x, z, random);
		}
	}

	public static void tickColumn(ServerLevel level, int x, int z, RandomSource random) {
		// First block above the ground or water. Snow layers do not count as ground.
		BlockPos top = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING, new BlockPos(x, 0, z));
		Holder<Biome> holder = level.getBiome(top);
		Biome biome = holder.value();
		// Places that vanilla keeps snowy all year are left alone.
		if (!SeasonClock.hasSeasons(biome) || biome.coldEnoughToSnow(top)) {
			return;
		}
		if (SeasonClock.isCold(biome, top)) {
			freeze(level, top, holder, random);
		} else {
			thaw(level, top, random);
		}
	}

	private static void freeze(ServerLevel level, BlockPos top, Holder<Biome> biome, RandomSource random) {
		BlockPos ground = top.below();
		BlockState groundState = level.getBlockState(ground);
		if (level.getBrightness(LightLayer.BLOCK, top) > 9) {
			return;
		}
		if (groundState.is(Blocks.WATER)) {
			if (SeasonConfig.get().freezeWater && groundState.getFluidState().isSource()
					&& level.getBlockState(top).isAir()
					&& !biome.is(BiomeTags.IS_OCEAN) && !biome.is(BiomeTags.IS_DEEP_OCEAN)
					&& touchesShore(level, ground)) {
				level.setBlockAndUpdate(ground, SeasonBlocks.RIVER_ICE.defaultBlockState());
			}
			return;
		}
		if (!biome.value().hasPrecipitation()) {
			return;
		}

		BlockState state = level.getBlockState(top);
		if (state.getBlock() instanceof SnowLayerBlock) {
			int layers = state.getValue(SnowLayerBlock.LAYERS);
			int max = SeasonConfig.get().maxSnowLayers;
			int limit = level.isRaining() ? max : Math.min(CLEAR_WEATHER_LAYERS, max);
			if (layers < limit && random.nextInt(4) == 0 && !towersOverNeighbours(level, top, layers + 1)) {
				BlockState deeper = state.setValue(SnowLayerBlock.LAYERS, layers + 1);
				Block.pushEntitiesUp(state, deeper, level, top);
				level.setBlockAndUpdate(top, deeper);
			}
			return;
		}

		BlockState snow = null;
		if (state.isAir()) {
			snow = Blocks.SNOW.defaultBlockState();
		} else {
			SnowyPlantBlock snowy = SeasonBlocks.snowyPlants().get(state.getBlock());
			if (snowy != null) {
				snow = snowy.defaultBlockState();
			}
		}
		if (snow != null && snow.canSurvive(level, top)) {
			level.setBlockAndUpdate(top, snow);
		}
	}

	private static void thaw(ServerLevel level, BlockPos top, RandomSource random) {
		BlockState state = level.getBlockState(top);
		if (state.is(Blocks.SNOW) || state.getBlock() instanceof SnowyPlantBlock) {
			if (random.nextFloat() < meltChance(level, top)) {
				melt(level, top, state);
			}
			return;
		}
		BlockPos ground = top.below();
		if (level.getBlockState(ground).is(SeasonBlocks.RIVER_ICE)) {
			level.setBlockAndUpdate(ground, Blocks.WATER.defaultBlockState());
		}
	}

	private static void melt(ServerLevel level, BlockPos pos, BlockState state) {
		int layers = state.getValue(SnowLayerBlock.LAYERS);
		if (layers > 1) {
			level.setBlockAndUpdate(pos, state.setValue(SnowLayerBlock.LAYERS, layers - 1));
		} else if (state.getBlock() instanceof SnowyPlantBlock snowy) {
			level.setBlockAndUpdate(pos, snowy.plant().defaultBlockState());
		} else {
			level.removeBlock(pos, false);
		}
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
			if (!level.hasChunkAt(cursor)) {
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

	/** Keeps the snow cover smooth: no pile grows more than two layers above the snow beside it. */
	private static boolean towersOverNeighbours(ServerLevel level, BlockPos pos, int layers) {
		for (Direction side : Direction.Plane.HORIZONTAL) {
			BlockState neighbour = level.getBlockState(pos.relative(side));
			if (neighbour.getBlock() instanceof SnowLayerBlock
					&& layers - neighbour.getValue(SnowLayerBlock.LAYERS) > 2) {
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
