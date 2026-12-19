package io.github.yurek4308.livingseasons.test;

import io.github.yurek4308.livingseasons.LivingSeasons;
import io.github.yurek4308.livingseasons.SeasonBlocks;
import io.github.yurek4308.livingseasons.SeasonTicker;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/** One test, because every test in the world shares the same season. */
public final class SeasonTests implements FabricGameTest {
	private static final float SUMMER = 1.5F;
	private static final float WINTER = 3.5F;

	@GameTest(template = EMPTY_STRUCTURE, skyAccess = true)
	public void winterFreezesAndSummerThaws(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		BlockPos bare = new BlockPos(2, 1, 2);
		BlockPos plant = new BlockPos(4, 1, 2);
		BlockPos water = new BlockPos(2, 1, 5);
		BlockPos crop = new BlockPos(5, 1, 5);
		for (int x = 0; x < 8; x++) {
			for (int z = 0; z < 8; z++) {
				helper.setBlock(new BlockPos(x, 1, z), Blocks.GRASS_BLOCK);
			}
		}
		helper.setBlock(water, Blocks.WATER);
		helper.setBlock(plant.above(), Blocks.SHORT_GRASS);
		helper.setBlock(crop, Blocks.FARMLAND);
		helper.setBlock(crop.above(), Blocks.WHEAT);
		BlockPos sky = helper.absolutePos(bare.above());
		Biome biome = level.getBiome(sky).value();

		LivingSeasons.changeYear(level.getServer(), WINTER);
		run(helper, level, bare, plant, water);
		expect(helper, bare.above(), Blocks.SNOW);
		expect(helper, plant.above(), SeasonBlocks.snowyPlants().get(Blocks.SHORT_GRASS));
		expect(helper, water, SeasonBlocks.RIVER_ICE);
		helper.assertTrue(biome.getPrecipitationAt(sky) == Biome.Precipitation.SNOW, "it should snow in winter");
		helper.assertTrue(SeasonTicker.stopsGrowth(level, helper.absolutePos(crop.above())), "wheat should not grow in winter");
		for (int i = 0; i < 500; i++) {
			BlockState grass = helper.getBlockState(bare);
			grass.randomTick(level, helper.absolutePos(bare), level.getRandom());
		}
		expect(helper, bare, Blocks.GRASS_BLOCK);

		LivingSeasons.changeYear(level.getServer(), SUMMER);
		run(helper, level, bare, plant, water);
		expect(helper, bare.above(), Blocks.AIR);
		expect(helper, plant.above(), Blocks.SHORT_GRASS);
		expect(helper, water, Blocks.WATER);
		helper.assertTrue(biome.getPrecipitationAt(sky) == Biome.Precipitation.RAIN, "it should rain in summer");
		helper.assertFalse(SeasonTicker.stopsGrowth(level, helper.absolutePos(crop.above())), "wheat should grow in summer");
		helper.succeed();
	}

	private static void run(GameTestHelper helper, ServerLevel level, BlockPos... columns) {
		for (BlockPos column : columns) {
			BlockPos pos = helper.absolutePos(column);
			for (int i = 0; i < 200; i++) {
				SeasonTicker.tickColumn(level, pos.getX(), pos.getZ(), level.getRandom());
			}
		}
	}

	private static void expect(GameTestHelper helper, BlockPos pos, Block block) {
		BlockState state = helper.getBlockState(pos);
		helper.assertTrue(state.is(block), "expected " + block + " at " + pos + " but found " + state);
	}
}
