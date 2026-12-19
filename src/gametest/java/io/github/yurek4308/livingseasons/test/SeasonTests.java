package io.github.yurek4308.livingseasons.test;

import io.github.yurek4308.livingseasons.Avalanche;
import io.github.yurek4308.livingseasons.BareTrees;
import io.github.yurek4308.livingseasons.Climate;
import io.github.yurek4308.livingseasons.Floods;
import io.github.yurek4308.livingseasons.HailstonesBlock;
import io.github.yurek4308.livingseasons.LivingSeasons;
import io.github.yurek4308.livingseasons.RiverIceBlock;
import io.github.yurek4308.livingseasons.Roofs;
import io.github.yurek4308.livingseasons.SeasonBlocks;
import io.github.yurek4308.livingseasons.SeasonClock;
import io.github.yurek4308.livingseasons.SeasonData;
import io.github.yurek4308.livingseasons.SeasonTicker;
import io.github.yurek4308.livingseasons.Snow;
import io.github.yurek4308.livingseasons.Weather;
import io.github.yurek4308.livingseasons.WeatherSystem;
import io.github.yurek4308.livingseasons.Wildfires;
import io.github.yurek4308.livingseasons.Wind;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.StairBlock;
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

		leavesFallAndGrowBack(helper, level);
		deepSnowStacks(helper, level);
		roofsShedSnow(helper, level);
		windBuildsDrifts(helper, level);
		oneKnockStartsAnAvalanche(helper, level);
		iceCracks(helper, level);
		floodReachesTheFarm(helper, level);
		grassFireStopsAtWater(helper, level);
		everyTreeKnowsItsSeason(helper, level);
		otherModsFitIn(helper, level);
		onlyRealFiresGiveWarmth(helper, level);
		hailHurtsWithoutARoof(helper, level);
		hailstonesLieAndMelt(helper, level);
		weatherFollowsCommands(helper, level);
		helper.succeed();
	}

	private static void leavesFallAndGrowBack(GameTestHelper helper, ServerLevel level) {
		clear(helper, Blocks.GRASS_BLOCK);
		BlockPos natural = new BlockPos(3, 4, 3);
		BlockPos hedge = new BlockPos(5, 4, 5);
		helper.setBlock(natural, Blocks.OAK_LEAVES);
		helper.setBlock(hedge, Blocks.OAK_LEAVES.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true));
		LivingSeasons.changeYear(level.getServer(), WINTER);
		run(helper, level, natural, hedge);
		expect(helper, natural, BareTrees.all().get(Blocks.OAK_LEAVES));
		expect(helper, hedge, Blocks.OAK_LEAVES);
		LivingSeasons.changeYear(level.getServer(), SUMMER);
		run(helper, level, natural, hedge);
		expect(helper, natural, Blocks.OAK_LEAVES);
	}

	private static void deepSnowStacks(GameTestHelper helper, ServerLevel level) {
		clear(helper, Blocks.GRASS_BLOCK);
		BlockPos plant = new BlockPos(3, 2, 3);
		helper.setBlock(plant, Blocks.SHORT_GRASS);
		BlockPos pos = helper.absolutePos(plant);
		helper.assertTrue(Snow.add(level, pos.getX(), pos.getZ(), 20, 48, false) == 20, "20 layers of snow should fit");
		helper.assertTrue(Snow.depth(level, pos.getX(), pos.getZ()) == 20, "snow should be 20 layers deep");
		// A neighbour changing must not make the upper blocks of snow vanish.
		helper.setBlock(plant.above().east(), Blocks.STONE);
		helper.setBlock(plant.above().east(), Blocks.AIR);
		helper.assertTrue(Snow.depth(level, pos.getX(), pos.getZ()) == 20, "deep snow should be stable");
		helper.assertTrue(Snow.remove(level, pos.getX(), pos.getZ(), 99) == 20, "all snow should come off again");
		expect(helper, plant, Blocks.SHORT_GRASS);
	}

	private static void roofsShedSnow(GameTestHelper helper, ServerLevel level) {
		clear(helper, Blocks.STONE);
		// Stairs that climb to the south, with the eaves at z = 3.
		for (int i = 0; i < 3; i++) {
			helper.setBlock(new BlockPos(3, 3 + i, 3 + i),
					Blocks.OAK_STAIRS.defaultBlockState().setValue(StairBlock.FACING, Direction.SOUTH));
		}
		Direction up = helper.getBlockState(new BlockPos(3, 3, 3)).getValue(StairBlock.FACING);
		helper.assertTrue(up == Direction.SOUTH, "the test structure should not be rotated");
		for (int layer = 0; layer < 4; layer++) {
			for (int i = 0; i < 3; i++) {
				Roofs.addLayer(level, helper.absolutePos(new BlockPos(3, 4 + i, 3 + i)));
			}
		}
		expect(helper, new BlockPos(3, 4, 3), SeasonBlocks.ROOF_SNOW);
		Roofs.addLayer(level, helper.absolutePos(new BlockPos(3, 5, 4)));
		for (int i = 0; i < 3; i++) {
			expect(helper, new BlockPos(3, 4 + i, 3 + i), Blocks.AIR);
		}
		BlockPos door = helper.absolutePos(new BlockPos(3, 2, 2));
		helper.assertTrue(Snow.depth(level, door.getX(), door.getZ()) >= 4, "the snow should land under the eaves");
	}

	/** Open ground away from the test area, which the game surrounds with high barriers. */
	private static BlockPos openGround(GameTestHelper helper, ServerLevel level, int distance) {
		BlockPos corner = helper.absolutePos(BlockPos.ZERO).offset(distance, 0, 0);
		for (int x = -1; x <= 3; x++) {
			for (int z = -1; z <= 3; z++) {
				level.getChunk(corner.offset(x * 16, 0, z * 16));
			}
		}
		return Snow.ground(level, corner.getX() + 12, corner.getZ() + 12);
	}

	private static void windBuildsDrifts(GameTestHelper helper, ServerLevel level) {
		BlockPos origin = openGround(helper, level, 64);
		for (int z = -8; z <= 8; z++) {
			for (int y = 0; y < 3; y++) {
				level.setBlockAndUpdate(origin.offset(4, y, z), Blocks.STONE.defaultBlockState());
			}
		}
		SeasonClock.setWeather(Weather.WINDY, 1.0F, Direction.EAST, 1.0F);
		BlockPos leeward = origin.offset(5, 0, 0);
		Snow.add(level, origin.getX(), origin.getZ(), 6, 8, false);
		for (int i = 0; i < 6; i++) {
			Wind.drift(level, origin.getX(), origin.getZ());
		}
		helper.assertTrue(Snow.depth(level, origin.getX(), origin.getZ()) == 0, "the wind should strip the open side");
		helper.assertTrue(Snow.depth(level, leeward.getX(), leeward.getZ()) == 6, "the snow should settle behind the wall");

		// Loose snow must slope, not stand like a pillar.
		BlockPos heap = origin.offset(12, 0, 0);
		helper.assertTrue(Snow.pour(level, heap.getX(), heap.getZ(), 60, 48) == 60, "all the snow should find a place");
		helper.assertTrue(Snow.depth(level, heap.getX(), heap.getZ()) < 24, "a heap should spread out");
	}

	private static void oneKnockStartsAnAvalanche(GameTestHelper helper, ServerLevel level) {
		BlockPos foot = openGround(helper, level, 160);
		for (int x = 0; x < 12; x++) {
			for (int z = 1; z <= 12; z++) {
				for (int y = 0; y < z; y++) {
					level.setBlockAndUpdate(foot.offset(x, y, z), Blocks.STONE.defaultBlockState());
				}
				Snow.add(level, foot.getX() + x, foot.getZ() + z, 6, 8, false);
			}
		}
		BlockPos slope = foot.offset(6, 9, 8);
		helper.assertTrue(Avalanche.trigger(level, slope), "a loaded slope should come loose");
		Avalanche.finishAll();
		helper.assertFalse(Avalanche.isAnyRunning(), "the avalanche should come to rest");
		helper.assertTrue(Snow.depth(level, slope.getX(), slope.getZ()) <= 2, "the slope should be swept clean");
		int buried = 0;
		for (int x = -8; x < 20; x++) {
			for (int z = -26; z <= 0; z++) {
				buried += Snow.depth(level, foot.getX() + x, foot.getZ() + z);
			}
		}
		helper.assertTrue(buried > 250, "the snow should pile up in the valley, found " + buried);
		helper.assertFalse(Avalanche.trigger(level, slope), "a bare slope should not slide again");
	}

	private static void iceCracks(GameTestHelper helper, ServerLevel level) {
		clear(helper, Blocks.STONE);
		BlockPos ice = new BlockPos(3, 2, 3);
		helper.setBlock(ice, SeasonBlocks.RIVER_ICE);
		for (int i = 0; i < 3; i++) {
			RiverIceBlock.crack(level, helper.absolutePos(ice), true);
		}
		expect(helper, ice, SeasonBlocks.RIVER_ICE);
		RiverIceBlock.crack(level, helper.absolutePos(ice), true);
		expect(helper, ice, Blocks.WATER);
	}

	private static void floodReachesTheFarm(GameTestHelper helper, ServerLevel level) {
		clear(helper, Blocks.FARMLAND);
		BlockPos river = new BlockPos(2, 2, 3);
		BlockPos crop = river.east();
		helper.setBlock(crop, Blocks.WHEAT);
		helper.setBlock(river, SeasonBlocks.FLOOD_WATER);
		Floods.spread(level, helper.absolutePos(crop));
		expect(helper, crop, SeasonBlocks.FLOOD_WATER);
		helper.assertTrue(helper.getBlockState(crop).getFluidState().is(FluidTags.WATER), "the flood should be water");
		LivingSeasons.changeYear(level.getServer(), SUMMER);
		run(helper, level, river, crop);
		expect(helper, river, Blocks.AIR);
		helper.assertFalse(helper.getBlockState(crop).is(SeasonBlocks.FLOOD_WATER), "summer should dry the flood");
	}

	private static void grassFireStopsAtWater(GameTestHelper helper, ServerLevel level) {
		clear(helper, Blocks.GRASS_BLOCK);
		for (int x = 0; x < 8; x++) {
			helper.setBlock(new BlockPos(x, 1, 4), Blocks.WATER);
		}
		helper.setBlock(new BlockPos(6, 2, 1), Blocks.OAK_PLANKS);
		LivingSeasons.changeYear(level.getServer(), 1.8F);
		level.setWeatherParameters(6000, 0, false, false);
		level.setRainLevel(0.0F);
		helper.assertTrue(Wildfires.strike(level, helper.absolutePos(new BlockPos(2, 2, 2))), "dry grass should catch fire");
		for (int round = 0; round < 30; round++) {
			for (int x = 0; x < 8; x++) {
				for (int z = 0; z < 8; z++) {
					BlockPos pos = new BlockPos(x, 2, z);
					if (helper.getBlockState(pos).is(SeasonBlocks.GRASS_FIRE)) {
						helper.getBlockState(pos).tick(level, helper.absolutePos(pos), level.getRandom());
					}
				}
			}
		}
		expect(helper, new BlockPos(2, 1, 2), SeasonBlocks.SCORCHED_EARTH);
		expect(helper, new BlockPos(2, 1, 6), Blocks.GRASS_BLOCK);
		expect(helper, new BlockPos(6, 2, 1), Blocks.OAK_PLANKS);
		LivingSeasons.changeYear(level.getServer(), SUMMER);
	}

	private static void everyTreeKnowsItsSeason(GameTestHelper helper, ServerLevel level) {
		clear(helper, Blocks.GRASS_BLOCK);
		for (Block leaves : new Block[] {Blocks.SPRUCE_LEAVES, Blocks.JUNGLE_LEAVES, Blocks.MANGROVE_LEAVES, Blocks.AZALEA_LEAVES}) {
			helper.assertFalse(BareTrees.sheds(leaves), leaves + " should stay green");
		}
		for (Block leaves : new Block[] {Blocks.OAK_LEAVES, Blocks.DARK_OAK_LEAVES, Blocks.BIRCH_LEAVES, Blocks.CHERRY_LEAVES, Blocks.ACACIA_LEAVES}) {
			helper.assertTrue(BareTrees.sheds(leaves), leaves + " should fall");
		}
		BlockPos spruce = new BlockPos(2, 4, 2);
		BlockPos cherry = new BlockPos(5, 4, 5);
		helper.setBlock(spruce, Blocks.SPRUCE_LEAVES);
		helper.setBlock(cherry, Blocks.CHERRY_LEAVES);
		LivingSeasons.changeYear(level.getServer(), WINTER);
		run(helper, level, spruce, cherry);
		expect(helper, spruce, Blocks.SPRUCE_LEAVES);
		expect(helper, cherry, BareTrees.all().get(Blocks.CHERRY_LEAVES));
		LivingSeasons.changeYear(level.getServer(), SUMMER);
		run(helper, level, spruce, cherry);
		expect(helper, cherry, Blocks.CHERRY_LEAVES);
	}

	private static void otherModsFitIn(GameTestHelper helper, ServerLevel level) {
		clear(helper, Blocks.GRASS_BLOCK);
		BlockPos maple = new BlockPos(2, 4, 2);
		BlockPos pine = new BlockPos(5, 4, 5);
		helper.setBlock(maple, OtherMod.MAPLE_LEAVES);
		helper.setBlock(pine, OtherMod.PINE_LEAVES);
		LivingSeasons.changeYear(level.getServer(), WINTER);
		run(helper, level, maple, pine);
		expect(helper, maple, BareTrees.all().get(OtherMod.MAPLE_LEAVES));
		expect(helper, pine, OtherMod.PINE_LEAVES);
		LivingSeasons.changeYear(level.getServer(), SUMMER);
		run(helper, level, maple, pine);
		expect(helper, maple, OtherMod.MAPLE_LEAVES);

		// Snow from another mod can be measured, deepened and taken away like any other.
		BlockPos drift = new BlockPos(3, 2, 6);
		helper.setBlock(drift, OtherMod.ASH_SNOW.defaultBlockState().setValue(SnowLayerBlock.LAYERS, 3));
		BlockPos pos = helper.absolutePos(drift);
		helper.assertTrue(Snow.depth(level, pos.getX(), pos.getZ()) == 3, "modded snow should count as snow");
		Snow.add(level, pos.getX(), pos.getZ(), 2, 8, false);
		expect(helper, drift, OtherMod.ASH_SNOW);
		helper.assertTrue(Snow.remove(level, pos.getX(), pos.getZ(), 99) == 5, "modded snow should melt");
	}

	private static void onlyRealFiresGiveWarmth(GameTestHelper helper, ServerLevel level) {
		clear(helper, Blocks.STONE);
		BlockPos here = helper.absolutePos(new BlockPos(3, 2, 3));
		BlockPos beside = new BlockPos(4, 2, 3);
		for (Block warm : new Block[] {Blocks.CAMPFIRE, Blocks.TORCH, Blocks.LANTERN, Blocks.LAVA}) {
			helper.setBlock(beside, warm);
			helper.assertTrue(heatBeside(level, beside, helper) >= 6.0F, warm + " should be warm");
		}
		for (Block cold : new Block[] {Blocks.GLOWSTONE, Blocks.SEA_LANTERN, Blocks.REDSTONE_TORCH, Blocks.FURNACE}) {
			helper.setBlock(beside, cold);
			helper.assertTrue(heatBeside(level, beside, helper) == 0.0F, cold + " should not be warm");
		}
		helper.setBlock(beside, Blocks.AIR);
		helper.assertTrue(Climate.warmth(level, here) == 0.0F, "empty space should not be warm");
	}

	private static float heatBeside(ServerLevel level, BlockPos pos, GameTestHelper helper) {
		return Climate.heatOf(helper.getBlockState(pos));
	}

	private static void hailHurtsWithoutARoof(GameTestHelper helper, ServerLevel level) {
		clear(helper, Blocks.STONE);
		Zombie outside = helper.spawnWithNoFreeWill(EntityType.ZOMBIE, new BlockPos(2, 2, 2));
		Zombie inside = helper.spawnWithNoFreeWill(EntityType.ZOMBIE, new BlockPos(5, 2, 5));
		helper.setBlock(new BlockPos(5, 5, 5), Blocks.STONE);
		float before = outside.getHealth();
		helper.assertTrue(WeatherSystem.strike(level, outside, 1.0F), "hail should hurt outside");
		helper.assertTrue(before - outside.getHealth() > 2.0F, "extreme hail should hurt badly");
		helper.assertFalse(WeatherSystem.strike(level, inside, 1.0F), "a roof should protect from hail");
		outside.discard();
		inside.discard();
	}

	private static void hailstonesLieAndMelt(GameTestHelper helper, ServerLevel level) {
		clear(helper, Blocks.GRASS_BLOCK);
		BlockPos light = new BlockPos(2, 2, 2);
		BlockPos heavy = new BlockPos(5, 2, 5);
		for (int i = 0; i < 10; i++) {
			BlockPos a = helper.absolutePos(light);
			BlockPos b = helper.absolutePos(heavy);
			WeatherSystem.scatter(level, a.getX(), a.getZ(), 0.1F);
			WeatherSystem.scatter(level, b.getX(), b.getZ(), 1.0F);
		}
		helper.assertTrue(helper.getBlockState(light).is(SeasonBlocks.HAILSTONES)
				&& helper.getBlockState(light).getValue(HailstonesBlock.AMOUNT) == 1, "light hail should leave a few stones");
		helper.assertTrue(helper.getBlockState(heavy).is(SeasonBlocks.HAILSTONES)
				&& helper.getBlockState(heavy).getValue(HailstonesBlock.AMOUNT) == 4, "extreme hail should cover the ground");
		SeasonClock.setWeather(Weather.CLEAR, 0.0F, Direction.EAST, 0.0F);
		run(helper, level, light, heavy);
		expect(helper, light, Blocks.AIR);
		expect(helper, heavy, Blocks.AIR);
	}

	private static void weatherFollowsCommands(GameTestHelper helper, ServerLevel level) {
		CommandSourceStack source = level.getServer().createCommandSourceStack().withSuppressedOutput();
		for (Weather weather : Weather.values()) {
			LivingSeasons.changeYear(level.getServer(), weather.needsWinter() ? WINTER : SUMMER);
			for (Weather.Severity severity : Weather.Severity.values()) {
				level.getServer().getCommands().performPrefixedCommand(source, "season weather " + weather.id + " " + severity.id + " 5");
				SeasonData data = SeasonData.get(level);
				helper.assertTrue(data.weather() == weather && data.severity() == severity.value, "the command should start " + weather.id);
				helper.assertTrue(level.getLevelData().isRaining() == weather.wet, weather.id + " should decide about rain");
				helper.assertTrue(weather.density(severity.value) > 0.2F, weather.id + " must count as rain in the game");
			}
		}
		LivingSeasons.changeYear(level.getServer(), SUMMER);
		level.getServer().getCommands().performPrefixedCommand(source, "season weather blizzard");
		helper.assertTrue(SeasonData.get(level).weather() != Weather.BLIZZARD, "no blizzards in summer");
		level.getServer().getCommands().performPrefixedCommand(source, "season weather clear");
	}

	private static void clear(GameTestHelper helper, Block floor) {
		for (int x = 0; x < 8; x++) {
			for (int z = 0; z < 8; z++) {
				for (int y = 7; y >= 2; y--) {
					helper.setBlock(new BlockPos(x, y, z), Blocks.AIR);
				}
				helper.setBlock(new BlockPos(x, 1, z), floor);
			}
		}
	}

	private static void run(GameTestHelper helper, ServerLevel level, BlockPos... columns) {
		for (BlockPos column : columns) {
			BlockPos pos = helper.absolutePos(column);
			for (int i = 0; i < 200; i++) {
				SeasonTicker.tickColumn(level, pos.getX(), pos.getZ(), level.getRandom(), true);
			}
		}
	}

	private static void expect(GameTestHelper helper, BlockPos pos, Block block) {
		BlockState state = helper.getBlockState(pos);
		helper.assertTrue(state.is(block), "expected " + block + " at " + pos + " but found " + state);
	}
}
