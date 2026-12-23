package io.github.yurek4308.livingseasons;

import net.fabricmc.fabric.api.biome.v1.BiomeModifications;
import net.fabricmc.fabric.api.biome.v1.BiomeSelectors;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.BiomeTags;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.GenerationStep;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;
import net.minecraft.world.level.levelgen.placement.PlacedFeature;

/**
 * Hot springs high in the mountains: small pools of warm water in a rim of pale stone, steaming in the cold. A bath there warms
 * one through even in deep winter, and the water never freezes. The stone can be taken home for a warm pool of one's own.
 */
public final class HotSprings {
	public static final Feature<NoneFeatureConfiguration> FEATURE = Registry.register(BuiltInRegistries.FEATURE, LivingSeasons.id("hot_spring"),
			new Spring());
	private static final ResourceKey<PlacedFeature> PLACED = ResourceKey.create(Registries.PLACED_FEATURE, LivingSeasons.id("hot_spring"));
	/** Warmth of the water from this much heat nearby on. */
	private static final float HOT = 5.0F;

	private HotSprings() {
	}

	static void init() {
		BiomeModifications.addFeature(BiomeSelectors.tag(BiomeTags.IS_MOUNTAIN).or(BiomeSelectors.tag(BiomeTags.IS_HILL)),
				GenerationStep.Decoration.LAKES, PLACED);
	}

	/** Whether the water here is warm from a spring or anything else hot beside it. */
	public static boolean isHotWater(Level level, BlockPos pos) {
		return !level.getFluidState(pos).isEmpty() && Climate.warmth(level, pos) >= HOT;
	}

	/** The ways a hot spring comes out of the ground. */
	public enum Kind {
		/** One round pool in a rim of stone. */
		POOL(5),
		/** Pools one below the other, each held up by the stone its water left behind, like steps. */
		TERRACES(12),
		/** A handful of small pools close together. */
		POOLS(7),
		/** A mound with a hole at the top that every few minutes throws up a column of water and steam, in a pool of its own. */
		GEYSER(6);

		final int reach;

		Kind(int reach) {
			this.reach = reach;
		}
	}

	/** Builds a hot spring of this kind with its water level with the ground block {@code top}. */
	public static void build(Placer world, BlockPos top, Kind kind, RandomSource random) {
		switch (kind) {
			case POOL -> pool(world, top, 2.0F + random.nextFloat() * 1.2F, 1 + random.nextInt(2), random);
			case TERRACES -> terraces(world, top, Direction.Plane.HORIZONTAL.getRandomDirection(random), random);
			case POOLS -> {
				int count = 3 + random.nextInt(3);
				for (int i = 0; i < count; i++) {
					double angle = random.nextDouble() * Math.PI * 2.0;
					double away = i == 0 ? 0.0 : 2.5 + random.nextDouble() * 2.5;
					pool(world, top.offset((int) Math.round(Math.cos(angle) * away), 0, (int) Math.round(Math.sin(angle) * away)), 1.0F + random.nextFloat() * 0.7F, 1, random);
				}
			}
			case GEYSER -> {
				pool(world, top, 3.6F, 1, random);
				// A cone of stone in the middle of the pool, with the vent at its top.
				for (int dx = -2; dx <= 2; dx++) {
					for (int dz = -2; dz <= 2; dz++) {
						double far = Math.sqrt(dx * dx + dz * dz);
						// High enough all round the vent to hold its water.
						int high = far < 1.6 ? 2 : 1;
						if (far <= 2.3) {
							for (int y = 0; y <= high; y++) {
								world.set(top.offset(dx, y, dz), rim(random));
							}
						}
					}
				}
				world.set(top.above(2), Blocks.WATER.defaultBlockState());
				world.set(top.above(1), WinterThings.HOT_SPRING_STONE.defaultBlockState());
				world.set(top.above(3), Blocks.AIR.defaultBlockState());
			}
		}
	}

	/** Three pools one below the other, going down towards {@code down}, each held up by its own stone. */
	public static void terraces(Placer world, BlockPos top, Direction down, RandomSource random) {
		// From the lowest up, so that each higher pool stands on the rim of the one below.
		for (int i = 2; i >= 0; i--) {
			BlockPos middle = top.relative(down, i * 4).relative(down.getClockWise(), random.nextInt(3) - 1).above(2 - i);
			raised(world, middle, top.getY(), 2.3F - 0.35F * i, random);
		}
	}

	/** A pool sunk into the ground, its water level with it. */
	private static void pool(Placer world, BlockPos top, float across, int deep, RandomSource random) {
		float stretch = 0.75F + random.nextFloat() * 0.5F;
		int reach = (int) Math.ceil(across + 1.3F);
		for (int dx = -reach; dx <= reach; dx++) {
			for (int dz = -reach; dz <= reach; dz++) {
				double far = Math.sqrt(dx * dx * stretch + dz * dz / stretch) + random.nextFloat() * 0.4;
				BlockPos column = top.offset(dx, 0, dz);
				if (far <= across) {
					for (int down = 0; down < deep; down++) {
						world.set(column.below(down), Blocks.WATER.defaultBlockState());
					}
					world.set(column.below(deep), WinterThings.HOT_SPRING_STONE.defaultBlockState());
					clear(world, column);
				} else if (far <= across + 1.2 && !world.get(column).is(Blocks.WATER)) {
					world.set(column, rim(random));
					clear(world, column);
				}
			}
		}
	}

	/** A pool standing above the ground on a mound of its own stone, which goes all the way down to {@code ground}. */
	private static void raised(Placer world, BlockPos middle, int ground, float across, RandomSource random) {
		int reach = (int) Math.ceil(across + 1.7F);
		for (int dx = -reach; dx <= reach; dx++) {
			for (int dz = -reach; dz <= reach; dz++) {
				double far = Math.sqrt(dx * dx + dz * dz) + random.nextFloat() * 0.35;
				BlockPos column = middle.offset(dx, 0, dz);
				// The rim reaches far enough that no water stands next to open air.
				if (far > across + 1.6) {
					continue;
				}
				for (int y = ground; y < column.getY(); y++) {
					world.set(new BlockPos(column.getX(), y, column.getZ()), WinterThings.HOT_SPRING_STONE.defaultBlockState());
				}
				if (far <= across) {
					world.set(column, Blocks.WATER.defaultBlockState());
					world.set(column.below(), WinterThings.HOT_SPRING_STONE.defaultBlockState());
				} else {
					world.set(column, rim(random));
				}
				clear(world, column);
			}
		}
	}

	/** The rim: the pale stone of the spring, and here and there white calcite where the water dried. */
	private static BlockState rim(RandomSource random) {
		return random.nextInt(4) == 0 ? Blocks.CALCITE.defaultBlockState() : WinterThings.HOT_SPRING_STONE.defaultBlockState();
	}

	/** Nothing grows or lies over the water and the rim. */
	private static void clear(Placer world, BlockPos column) {
		for (int up = 1; up <= 3; up++) {
			if (!world.get(column.above(up)).isAir() && !world.get(column.above(up)).is(Blocks.WATER) && !world.get(column.above(up)).is(WinterThings.HOT_SPRING_STONE)
					&& !world.get(column.above(up)).is(Blocks.CALCITE)) {
				world.set(column.above(up), Blocks.AIR.defaultBlockState());
			}
		}
	}

	/** Whether this water is the vent of a geyser: alone in a hole in the spring's stone, open to the sky. */
	public static boolean isVent(BlockGetter level, BlockPos water) {
		if (!level.getFluidState(water).is(FluidTags.WATER) || !level.getBlockState(water.below()).is(WinterThings.HOT_SPRING_STONE) || !level.getBlockState(water.above()).isAir()) {
			return false;
		}
		for (Direction side : Direction.Plane.HORIZONTAL) {
			BlockState beside = level.getBlockState(water.relative(side));
			if (!beside.is(WinterThings.HOT_SPRING_STONE) && !beside.is(Blocks.CALCITE)) {
				return false;
			}
		}
		return true;
	}

	/** How long a geyser waits between bursts and how long one lasts, in ticks. */
	public static final int GEYSER_PERIOD = 900;
	public static final int GEYSER_BURST = 110;

	/** How hard the geyser at this vent throws up water now: 0 most of the time, up to 1 in a burst. Each vent keeps its own time. */
	public static float eruption(BlockPos vent, long dayTime) {
		long offset = Math.floorMod(vent.asLong() * 0x9E3779B97F4A7C15L >>> 24, (long) GEYSER_PERIOD);
		long phase = Math.floorMod(dayTime + offset, (long) GEYSER_PERIOD);
		if (phase >= GEYSER_BURST) {
			return 0.0F;
		}
		float t = phase / (float) GEYSER_BURST;
		// Up at once, then sinking back slowly.
		return Math.min(1.0F, t * 8.0F) * (1.0F - t * t);
	}

	/** The time of day at which the geyser at this vent is at its strongest, for pictures. */
	public static long burstTime(BlockPos vent, long near) {
		long offset = Math.floorMod(vent.asLong() * 0x9E3779B97F4A7C15L >>> 24, (long) GEYSER_PERIOD);
		long phase = Math.floorMod(near + offset, (long) GEYSER_PERIOD);
		return near - phase + GEYSER_BURST / 4;
	}

	private static final class Spring extends Feature<NoneFeatureConfiguration> {
		Spring() {
			super(NoneFeatureConfiguration.CODEC);
		}

		@Override
		public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> context) {
			WorldGenLevel level = context.level();
			RandomSource random = context.random();
			BlockPos origin = context.origin();
			Kind kind = Kind.values()[random.nextInt(Kind.values().length)];
			int reach = kind.reach;
			int ground = level.getHeight(Heightmap.Types.OCEAN_FLOOR_WG, origin.getX(), origin.getZ());
			// Only where the ground is nearly flat, or the water would run out over the rim.
			for (int dx = -reach; dx <= reach; dx += 2) {
				for (int dz = -reach; dz <= reach; dz += 2) {
					int there = level.getHeight(Heightmap.Types.OCEAN_FLOOR_WG, origin.getX() + dx, origin.getZ() + dz);
					if (Math.abs(there - ground) > 1) {
						return false;
					}
				}
			}
			BlockPos top = new BlockPos(origin.getX(), ground - 1, origin.getZ());
			if (!isGround(level.getBlockState(top))) {
				return false;
			}
			build(Placer.of(level), top, kind, random);
			return true;
		}

		private static boolean isGround(BlockState state) {
			return state.is(BlockTags.BASE_STONE_OVERWORLD) || state.is(BlockTags.DIRT) || state.is(Blocks.SNOW_BLOCK) || state.is(Blocks.GRAVEL)
					|| state.is(Blocks.CALCITE);
		}
	}
}
