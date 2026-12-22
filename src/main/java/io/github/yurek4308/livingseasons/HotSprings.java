package io.github.yurek4308.livingseasons;

import net.fabricmc.fabric.api.biome.v1.BiomeModifications;
import net.fabricmc.fabric.api.biome.v1.BiomeSelectors;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.BiomeTags;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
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

	private static final class Spring extends Feature<NoneFeatureConfiguration> {
		Spring() {
			super(NoneFeatureConfiguration.CODEC);
		}

		@Override
		public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> context) {
			WorldGenLevel level = context.level();
			RandomSource random = context.random();
			BlockPos origin = context.origin();
			int across = 2 + random.nextInt(2);
			int deep = 1 + random.nextInt(2);
			int ground = level.getHeight(Heightmap.Types.OCEAN_FLOOR_WG, origin.getX(), origin.getZ());
			// Only where the ground is nearly flat, or the water would run out over the rim.
			for (int dx = -across - 1; dx <= across + 1; dx++) {
				for (int dz = -across - 1; dz <= across + 1; dz++) {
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
			float stretch = 0.75F + random.nextFloat() * 0.5F;
			for (int dx = -across - 1; dx <= across + 1; dx++) {
				for (int dz = -across - 1; dz <= across + 1; dz++) {
					double far = Math.sqrt(dx * dx * stretch + dz * dz / stretch) + random.nextFloat() * 0.4;
					BlockPos column = top.offset(dx, 0, dz);
					if (far <= across) {
						for (int down = 0; down < deep; down++) {
							level.setBlock(column.below(down), Blocks.WATER.defaultBlockState(), 2);
						}
						level.setBlock(column.below(deep), WinterThings.HOT_SPRING_STONE.defaultBlockState(), 2);
						// Nothing grows or lies over the water.
						for (int up = 1; up <= 2; up++) {
							if (!level.getBlockState(column.above(up)).isAir()) {
								level.setBlock(column.above(up), Blocks.AIR.defaultBlockState(), 2);
							}
						}
					} else if (far <= across + 1.2) {
						level.setBlock(column, WinterThings.HOT_SPRING_STONE.defaultBlockState(), 2);
						if (level.getBlockState(column.above()).is(Blocks.SNOW) || level.getBlockState(column.above()).canBeReplaced()) {
							level.setBlock(column.above(), Blocks.AIR.defaultBlockState(), 2);
						}
					}
				}
			}
			return true;
		}

		private static boolean isGround(BlockState state) {
			return state.is(BlockTags.BASE_STONE_OVERWORLD) || state.is(BlockTags.DIRT) || state.is(Blocks.SNOW_BLOCK) || state.is(Blocks.GRAVEL)
					|| state.is(Blocks.CALCITE);
		}
	}
}
