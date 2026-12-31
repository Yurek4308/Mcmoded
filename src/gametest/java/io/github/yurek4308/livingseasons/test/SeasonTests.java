package io.github.yurek4308.livingseasons.test;

import io.github.yurek4308.livingseasons.Avalanche;
import io.github.yurek4308.livingseasons.BareTrees;
import io.github.yurek4308.livingseasons.Body;
import io.github.yurek4308.livingseasons.Canvas;
import io.github.yurek4308.livingseasons.Climate;
import io.github.yurek4308.livingseasons.Clothes;
import io.github.yurek4308.livingseasons.FlaskItem;
import io.github.yurek4308.livingseasons.Floods;
import io.github.yurek4308.livingseasons.HailstonesBlock;
import io.github.yurek4308.livingseasons.IcicleBlock;
import io.github.yurek4308.livingseasons.LeafKind;
import io.github.yurek4308.livingseasons.Lining;
import io.github.yurek4308.livingseasons.LivingSeasons;
import io.github.yurek4308.livingseasons.Mud;
import io.github.yurek4308.livingseasons.Paintings;
import io.github.yurek4308.livingseasons.Phase;
import io.github.yurek4308.livingseasons.RiverIceBlock;
import io.github.yurek4308.livingseasons.RoofSnowBlock;
import io.github.yurek4308.livingseasons.Roofs;
import io.github.yurek4308.livingseasons.Sandstorm;
import io.github.yurek4308.livingseasons.SeasonBlocks;
import io.github.yurek4308.livingseasons.SeasonClock;
import io.github.yurek4308.livingseasons.SeasonConfig;
import io.github.yurek4308.livingseasons.SeasonData;
import io.github.yurek4308.livingseasons.SeasonEnchantments;
import io.github.yurek4308.livingseasons.SeasonEntities;
import io.github.yurek4308.livingseasons.SeasonItems;
import io.github.yurek4308.livingseasons.SeasonTicker;
import io.github.yurek4308.livingseasons.Setting;
import io.github.yurek4308.livingseasons.SettingsPayload;
import io.github.yurek4308.livingseasons.SledEntity;
import io.github.yurek4308.livingseasons.Snow;
import io.github.yurek4308.livingseasons.StrokePayload;
import io.github.yurek4308.livingseasons.TornadoEntity;
import io.github.yurek4308.livingseasons.Wardrobe;
import io.github.yurek4308.livingseasons.WardrobeMenu;
import io.github.yurek4308.livingseasons.Weather;
import io.github.yurek4308.livingseasons.WeatherSystem;
import io.github.yurek4308.livingseasons.Wildfires;
import io.github.yurek4308.livingseasons.Wind;
import io.github.yurek4308.livingseasons.Windows;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.EnchantmentTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.item.component.DyedItemColor;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.DoublePlantBlock;
import net.minecraft.world.level.block.LayeredCauldronBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.StairsShape;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import java.util.List;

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
		fieldsSleepUnderSnow(helper, level);
		snowFitsEveryRoof(helper, level);
		avalancheBuriesAHouse(helper, level);
		lakesRiseWithoutAStep(helper, level);
		rainTurnsGroundToMud(helper, level);
		instrumentsTellTheTruth(helper, level);
		sledRunsDownhill(helper, level);
		windowsAreFound(helper, level);
		drawingsStayUntilTheWeatherTakesThem(helper, level);
		seasonsHaveParts(helper, level);
		warmClothesKeepOutTheCold(helper, level);
		lightClothesAndDrinksHelpInTheHeat(helper, level);
		suitsGoBelowTheArmour(helper, level);
		clothesAreNeitherLostNorCopied(helper, level);
		thereAreManyWaysToCoolDown(helper, level);
		flasksFillAndPour(helper, level);
		iciclesGrowAndFall(helper, level);
		NatureTests.birchesGiveSap(helper, level);
		NatureTests.someMorningsAreMisty(helper, level);
		NatureTests.honeyTastesOfWhatBlooms(helper, level);
		NatureTests.woodsGiveMushroomsAndBerries(helper, level);
		settingsTravel(helper, level);
		WorldTests.theSunGoesDarkAndComesBack(helper, level);
		WorldTests.meteoritesSpareWhatIsBuilt(helper, level);
		WorldTests.ashComesAndGoes(helper, level);
		WorldTests.starsLeaveShards(helper, level);
		WorldTests.ballLightningIsTame(helper, level);
		LeisureTests.all(helper, level);
		weatherFollowsCommands(helper, level);
		tornadoPullsAndStrips(helper, level);
		GuideTests.advancementsLoad(helper, level);
		GuideTests.fireflyCatcherNeedsAllSix(helper, level);
		GuideTests.deepWinterAndAWholeYear(helper, level);
		GuideTests.avalancheSurvivorsAreNoticed(helper, level);
		GuideTests.bookIsGivenOnce(helper, level);
		GuideTests.bookNamesWhatExists(helper, level);
		WinterLifeTests.all(helper, level);
		WarmHomeTests.all(helper, level);
		CozyHomeTests.all(helper, level);
		WildYearTests.all(helper, level);
		HomesteadTests.all(helper, level);
		AdventureTests.all(helper, level);
		level.getServer().getCommands().performPrefixedCommand(
				level.getServer().createCommandSourceStack().withSuppressedOutput(), "season weather clear");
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
	static BlockPos openGround(GameTestHelper helper, ServerLevel level, int distance) {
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

	private static void fieldsSleepUnderSnow(GameTestHelper helper, ServerLevel level) {
		clear(helper, Blocks.GRASS_BLOCK);
		BlockPos crop = new BlockPos(2, 2, 2);
		BlockPos field = new BlockPos(4, 2, 2);
		BlockPos tall = new BlockPos(6, 2, 5);
		BlockPos sapling = new BlockPos(2, 2, 5);
		helper.setBlock(crop.below(), Blocks.FARMLAND);
		helper.setBlock(field.below(), Blocks.FARMLAND);
		helper.setBlock(crop, Blocks.WHEAT.defaultBlockState().setValue(CropBlock.AGE, 5));
		helper.setBlock(sapling, Blocks.OAK_SAPLING);
		DoublePlantBlock.placeAt(level, Blocks.TALL_GRASS.defaultBlockState(), helper.absolutePos(tall), Block.UPDATE_ALL);
		LivingSeasons.changeYear(level.getServer(), WINTER);
		run(helper, level, crop, field, tall, sapling);
		expect(helper, crop, SeasonBlocks.snowyPlants().get(Blocks.WHEAT));
		expect(helper, field, SeasonBlocks.LOW_SNOW);
		expect(helper, tall, SeasonBlocks.snowyPlants().get(Blocks.TALL_GRASS));
		expect(helper, tall.above(), Blocks.AIR);
		expect(helper, sapling, SeasonBlocks.snowyPlants().get(Blocks.OAK_SAPLING));
		for (int i = 0; i < 500; i++) {
			for (BlockPos pos : new BlockPos[] {crop.below(), field.below()}) {
				helper.getBlockState(pos).randomTick(level, helper.absolutePos(pos), level.getRandom());
			}
		}
		expect(helper, crop.below(), Blocks.FARMLAND);
		expect(helper, field.below(), Blocks.FARMLAND);
		LivingSeasons.changeYear(level.getServer(), SUMMER);
		run(helper, level, crop, field, tall, sapling);
		expect(helper, crop, Blocks.WHEAT);
		helper.assertTrue(helper.getBlockState(crop).getValue(CropBlock.AGE) == 5, "wheat should be as tall as before the winter");
		expect(helper, field, Blocks.AIR);
		expect(helper, tall, Blocks.TALL_GRASS);
		expect(helper, tall.above(), Blocks.TALL_GRASS);
		expect(helper, sapling, Blocks.OAK_SAPLING);
	}

	private static void snowFitsEveryRoof(GameTestHelper helper, ServerLevel level) {
		clear(helper, Blocks.STONE);
		BlockState stairs = Blocks.OAK_STAIRS.defaultBlockState();
		BlockPos slab = new BlockPos(1, 3, 1);
		helper.setBlock(slab, Blocks.OAK_SLAB);
		helper.setBlock(new BlockPos(4, 3, 1), stairs.setValue(StairBlock.SHAPE, StairsShape.OUTER_LEFT));
		helper.setBlock(new BlockPos(1, 3, 5), stairs.setValue(StairBlock.SHAPE, StairsShape.INNER_RIGHT));
		for (BlockPos pos : new BlockPos[] {slab, new BlockPos(4, 3, 1), new BlockPos(1, 3, 5)}) {
			BlockPos roof = helper.absolutePos(pos);
			helper.assertTrue(Snow.add(level, roof.getX(), roof.getZ(), 20, 48, false) == 4, "a roof should hold four layers");
			expect(helper, pos.above(), SeasonBlocks.ROOF_SNOW);
		}
		helper.assertTrue(helper.getBlockState(slab.above()).getValue(RoofSnowBlock.FORM) == RoofSnowBlock.Form.SLAB,
				"snow on a slab should lie low");
		helper.assertTrue(Snow.remove(level, helper.absolutePos(slab).getX(), helper.absolutePos(slab).getZ(), 99) == 4,
				"snow should come off a slab");
	}

	/** Builds a slope of 30 blocks that falls towards the north, with loose snow on it. */
	private static BlockPos bigSlope(GameTestHelper helper, ServerLevel level, int distance) {
		BlockPos foot = openGround(helper, level, distance);
		for (int x = -14; x <= 14; x++) {
			for (int z = -24; z <= 30; z++) {
				for (int y = 0; y < Math.max(z, 0); y++) {
					level.setBlock(foot.offset(x, y, z), Blocks.STONE.defaultBlockState(), Block.UPDATE_CLIENTS);
				}
				for (int y = Math.max(z, 0); y < 34; y++) {
					level.setBlock(foot.offset(x, y, z), Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
				}
				level.setBlock(foot.offset(x, -1, z), Blocks.STONE.defaultBlockState(), Block.UPDATE_CLIENTS);
				if (z > 0) {
					Snow.add(level, foot.getX() + x, foot.getZ() + z, 8, 8, false);
				}
			}
		}
		return foot;
	}

	private static void avalancheBuriesAHouse(GameTestHelper helper, ServerLevel level) {
		BlockPos foot = bigSlope(helper, level, 320);
		for (int x = -3; x <= 3; x++) {
			for (int z = -10; z <= -4; z++) {
				for (int y = 0; y < 4; y++) {
					level.setBlock(foot.offset(x, y, z), Blocks.OAK_PLANKS.defaultBlockState(), Block.UPDATE_CLIENTS);
				}
				level.setBlock(foot.offset(x, 4, z), Blocks.OAK_STAIRS.defaultBlockState().setValue(StairBlock.FACING,
						z < -7 ? Direction.SOUTH : Direction.NORTH), Block.UPDATE_CLIENTS);
			}
		}
		helper.assertTrue(Avalanche.trigger(level, foot.offset(0, 25, 25)), "the big slope should come loose");
		Avalanche.finishAll();
		int beside = 0;
		for (int x = -3; x <= 3; x++) {
			beside += Snow.depth(level, foot.getX() + x, foot.getZ() - 2);
		}
		helper.assertTrue(beside / 7 >= 12, "snow should pile up against the house, found " + beside / 7 + " layers");
	}

	private static void sledRunsDownhill(GameTestHelper helper, ServerLevel level) {
		BlockPos foot = bigSlope(helper, level, 480);
		SledEntity sled = new SledEntity(SeasonEntities.SLED, level);
		sled.moveTo(foot.getX() + 0.5, foot.getY() + 29.0, foot.getZ() + 27.5, 180.0F, 0.0F);
		level.addFreshEntity(sled);
		Zombie rider = EntityType.ZOMBIE.create(level);
		rider.setNoAi(true);
		rider.moveTo(sled.position());
		level.addFreshEntity(rider);
		for (int i = 0; i < 20; i++) {
			sled.tick();
		}
		helper.assertTrue(Math.abs(sled.getZ() - foot.getZ() - 27.5) < 1.0, "an empty sled should stay where it is");
		helper.assertTrue(rider.startRiding(sled, true), "the sled should take a passenger");
		double fastest = 0.0;
		for (int i = 0; i < 140; i++) {
			sled.tick();
			fastest = Math.max(fastest, sled.speed());
		}
		double way = foot.getZ() + 27.5 - sled.getZ();
		helper.assertTrue(way > 20.0, "the sled should run down the slope, but it went " + way + " blocks");
		helper.assertTrue(fastest > 0.4, "the sled should be fast, but it only reached " + fastest);
		rider.discard();
		sled.discard();
	}

	private static void lakesRiseWithoutAStep(GameTestHelper helper, ServerLevel level) {
		BlockPos shore = openGround(helper, level, 640);
		for (int x = -20; x <= 20; x++) {
			for (int z = -20; z <= 20; z++) {
				boolean water = Math.abs(x) <= 5 && Math.abs(z) <= 5;
				level.setBlock(shore.offset(x, 10, z), (water ? Blocks.WATER : Blocks.GRASS_BLOCK).defaultBlockState(), Block.UPDATE_CLIENTS);
				level.setBlock(shore.offset(x, 9, z), Blocks.STONE.defaultBlockState(), Block.UPDATE_CLIENTS);
				for (int y = 11; y < 20; y++) {
					level.setBlock(shore.offset(x, y, z), Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
				}
			}
		}
		LivingSeasons.changeYear(level.getServer(), 0.5F);
		for (int round = 0; round < 40; round++) {
			for (int x = -20; x <= 20; x++) {
				for (int z = -20; z <= 20; z++) {
					SeasonTicker.tickColumn(level, shore.getX() + x, shore.getZ() + z, level.getRandom(), true);
				}
			}
		}
		helper.assertTrue(level.getBlockState(shore.above(11)).is(SeasonBlocks.FLOOD_WATER), "a mountain lake should rise in spring");
		int wet = 0;
		int steepest = 0;
		for (int x = -19; x <= 19; x++) {
			for (int z = -19; z <= 19; z++) {
				int height = waterHeight(level, shore.offset(x, 11, z));
				wet += height > 0 ? 1 : 0;
				for (Direction side : Direction.Plane.HORIZONTAL) {
					steepest = Math.max(steepest, height - waterHeight(level, shore.offset(x, 11, z).relative(side)));
				}
			}
		}
		helper.assertTrue(wet > 180, "the water should come over the shore, found " + wet + " blocks");
		helper.assertTrue(steepest <= 2, "the edge of the flood should be flat, found a step of " + steepest);
		LivingSeasons.changeYear(level.getServer(), SUMMER);
	}

	private static int waterHeight(ServerLevel level, BlockPos pos) {
		return level.getFluidState(pos).getAmount();
	}

	private static void rainTurnsGroundToMud(GameTestHelper helper, ServerLevel level) {
		int muddy = 0;
		for (int x = 0; x < 100; x++) {
			for (int z = 0; z < 100; z++) {
				muddy += Mud.sizeAt(x, z, 1.0F) > 0 ? 1 : 0;
				helper.assertTrue(Mud.sizeAt(x, z, 0.1F) == 0, "dry ground should not be muddy");
			}
		}
		helper.assertTrue(muddy > 1000 && muddy < 5000, "mud should lie in patches, found " + muddy + " of 10000 blocks");
		clear(helper, Blocks.GRASS_BLOCK);
		BlockPos spot = null;
		for (int x = 0; x < 8; x++) {
			for (int z = 0; z < 8; z++) {
				BlockPos pos = helper.absolutePos(new BlockPos(x, 2, z));
				if (Mud.sizeAt(pos.getX(), pos.getZ(), 1.0F) > 0) {
					spot = new BlockPos(x, 2, z);
				}
			}
		}
		if (spot != null) {
			SeasonData.get(level).setWetness(1.0F);
			LivingSeasons.changeYear(level.getServer(), SUMMER);
			run(helper, level, spot);
			expect(helper, spot, SeasonBlocks.MUD_PUDDLE);
			SeasonData.get(level).setWetness(0.0F);
			LivingSeasons.changeYear(level.getServer(), SUMMER);
			run(helper, level, spot);
			expect(helper, spot, Blocks.AIR);
		}
	}

	private static void instrumentsTellTheTruth(GameTestHelper helper, ServerLevel level) {
		clear(helper, Blocks.STONE);
		BlockPos here = helper.absolutePos(new BlockPos(3, 2, 3));
		LivingSeasons.changeYear(level.getServer(), WINTER);
		float winter = Climate.temperature(level, here);
		LivingSeasons.changeYear(level.getServer(), SUMMER);
		float summer = Climate.temperature(level, here);
		helper.assertTrue(winter < 0.0F, "winter should be below zero, found " + winter);
		helper.assertTrue(summer > 10.0F, "summer should be warm, found " + summer);
		helper.setBlock(new BlockPos(4, 2, 3), Blocks.CAMPFIRE);
		helper.assertTrue(Climate.heatOf(helper.getBlockState(new BlockPos(4, 2, 3))) > 0.0F, "a campfire should warm");
		SeasonData data = SeasonData.get(level);
		CommandSourceStack source = level.getServer().createCommandSourceStack().withSuppressedOutput();
		level.getServer().getCommands().performPrefixedCommand(source, "season weather next");
		LivingSeasons.changeYear(level.getServer(), SUMMER);
		level.getServer().getCommands().performPrefixedCommand(source, "season weather next");
		helper.assertTrue(SeasonClock.forecast().isEmpty() || SeasonClock.forecast().stream().noneMatch(next -> next.weather().needsWinter()),
				"a summer forecast should not promise snow");
		helper.assertTrue(data.weather() != Weather.BLIZZARD, "the weather should fit the season");
		helper.assertTrue(LeafKind.of(Blocks.BIRCH_LEAVES) == LeafKind.YELLOW && LeafKind.of(OtherMod.MAPLE_LEAVES) == LeafKind.RED,
				"trees should know the colour of their leaves");
	}

	private static void seasonsHaveParts(GameTestHelper helper, ServerLevel level) {
		float before = -1.0F;
		for (Phase phase : Phase.values()) {
			helper.assertTrue(phase.begins() > before, phase + " should come after the phase before it");
			helper.assertTrue(Phase.at(phase.begins() + 0.01F) == phase, phase + " should be found by its time");
			before = phase.begins();
		}
		clear(helper, Blocks.GRASS_BLOCK);
		BlockPos here = helper.absolutePos(new BlockPos(3, 2, 3));
		LivingSeasons.changeYear(level.getServer(), 3.83F);
		helper.assertFalse(SeasonClock.isCold(level.getBiome(here).value(), here), "the thaw should interrupt the frost");
		LivingSeasons.changeYear(level.getServer(), 3.97F);
		helper.assertTrue(SeasonClock.isCold(level.getBiome(here).value(), here), "the frost should come back after the thaw");
		LivingSeasons.changeYear(level.getServer(), SUMMER);
		SeasonClock.setWeather(Weather.SANDSTORM, 1.0F, Direction.EAST, 1.0F);
		boolean dusty = Sandstorm.isDusty(level.getBiome(here));
		helper.assertTrue(Sandstorm.strengthAt(level, here) > 0.0F == dusty, "sandstorms should stay in the desert");
	}

	private static void windowsAreFound(GameTestHelper helper, ServerLevel level) {
		for (Block glass : new Block[] {Blocks.GLASS, Blocks.GLASS_PANE, Blocks.TINTED_GLASS, Blocks.RED_STAINED_GLASS, Blocks.RED_STAINED_GLASS_PANE}) {
			helper.assertTrue(Windows.isWindow(glass.defaultBlockState()), glass + " should count as a window");
		}
		for (Block other : new Block[] {Blocks.GLOWSTONE, Blocks.SEA_LANTERN, Blocks.ICE, Blocks.IRON_BARS, Blocks.STONE, Blocks.AIR, Blocks.BEACON}) {
			helper.assertFalse(Windows.isWindow(other.defaultBlockState()), other + " should not count as a window");
		}
		clear(helper, Blocks.STONE);
		BlockPos glass = new BlockPos(3, 2, 3);
		helper.setBlock(glass, Blocks.GLASS);
		helper.setBlock(glass.east(), Blocks.STONE);
		BlockPos pos = helper.absolutePos(glass);
		helper.assertTrue(Windows.panes(level, pos, level.getBlockState(pos)).size() == 3, "three sides of the glass should be free");
		helper.assertTrue(Windows.isExposed(level, pos, Direction.WEST), "rain should reach the glass");
		helper.assertFalse(Windows.isExposed(level, pos, Direction.EAST), "a wall should keep the rain off");
	}

	private static void drawingsStayUntilTheWeatherTakesThem(GameTestHelper helper, ServerLevel level) {
		clear(helper, Blocks.STONE);
		LivingSeasons.changeYear(level.getServer(), SUMMER);
		BlockPos wall = helper.absolutePos(new BlockPos(3, 2, 3));
		level.setBlockAndUpdate(wall, Blocks.OAK_PLANKS.defaultBlockState());
		Canvas.Key side = new Canvas.Key(wall, Direction.WEST, 0);
		Paintings paintings = Paintings.get(level);
		StrokePayload line = new StrokePayload(side, 0.1F, 0.5F, 0.9F, 0.5F);
		helper.assertTrue(paintings.draw(level, line, Canvas.MUD) > 40, "a line of mud should stick to the wall");
		helper.assertTrue(paintings.canvas(side).at(16, 16) == Canvas.MUD, "the line should go through the middle");
		for (int i = 0; i < 400; i++) {
			paintings.tick(level);
		}
		helper.assertTrue(paintings.canvas(side) != null && paintings.canvas(side).at(16, 16) == Canvas.MUD, "mud should stay in dry weather");
		paintings.draw(level, line, Canvas.CLEAN);
		helper.assertTrue(paintings.canvas(side).isEmpty(), "a hand should wipe the mud off");
		paintings.draw(level, line, Canvas.SNOW);
		for (int i = 0; i < 4000; i++) {
			paintings.tick(level);
		}
		helper.assertTrue(paintings.canvas(side) == null, "snow should melt off the wall in summer");
		paintings.draw(level, line, Canvas.MUD);
		level.setBlockAndUpdate(wall, Blocks.AIR.defaultBlockState());
		for (int i = 0; i < 100; i++) {
			paintings.tick(level);
		}
		helper.assertTrue(paintings.canvas(side) == null, "a drawing should go with its wall");
	}

	private static void warmClothesKeepOutTheCold(GameTestHelper helper, ServerLevel level) {
		ServerPlayer player = helper.makeMockServerPlayerInLevel();
		float bare = Body.comfortOf(player, 0.0F);
		Wardrobe.wear(player, Clothes.HAT, new ItemStack(SeasonItems.WARM_HAT));
		float hat = Body.comfortOf(player, 0.0F);
		Wardrobe.wear(player, Clothes.SCARF, new ItemStack(SeasonItems.SCARF));
		Wardrobe.wear(player, Clothes.MITTENS, new ItemStack(SeasonItems.MITTENS));
		Wardrobe.wear(player, Clothes.BOOTS, new ItemStack(SeasonItems.FELT_BOOTS));
		float dressed = Body.comfortOf(player, 0.0F);
		helper.assertTrue(hat < bare && dressed < hat - 5.0F, "every piece should help, but it was " + bare + ", " + hat + " and " + dressed);
		helper.assertTrue(Body.comfortOf(player, 1.0F) > dressed + 8.0F, "wet clothes should hardly help");
		player.addEffect(new MobEffectInstance(SeasonItems.WARMED, 200));
		helper.assertTrue(Body.comfortOf(player, 0.0F) < dressed, "hot tea should help too");
		helper.assertTrue(Clothes.of(Wardrobe.worn(player, Clothes.SCARF)) == Clothes.SCARF, "the scarf should be worn");
		for (String recipe : new String[] {"warm_hat", "scarf", "mittens", "felt_boots", "cold_herb_tea", "herb_tea", "herb_tea_from_campfire_cooking",
				"cold_berry_tea", "berry_tea"}) {
			helper.assertTrue(level.getRecipeManager().byKey(LivingSeasons.id(recipe)).isPresent(), "no recipe for " + recipe);
		}
		helper.assertTrue(new ItemStack(SeasonItems.SCARF).is(ItemTags.DYEABLE), "a scarf should take dye");
		level.getServer().getPlayerList().remove(player);
	}

	private static void lightClothesAndDrinksHelpInTheHeat(GameTestHelper helper, ServerLevel level) {
		ServerPlayer player = helper.makeMockServerPlayerInLevel();
		float bare = Body.hottestOf(player, 0.0F);
		Wardrobe.wear(player, Clothes.HAT, new ItemStack(SeasonItems.STRAW_HAT));
		Wardrobe.wear(player, Clothes.SCARF, new ItemStack(SeasonItems.LINEN_SHIRT));
		Wardrobe.wear(player, Clothes.BOOTS, new ItemStack(SeasonItems.SANDALS));
		float light = Body.hottestOf(player, 0.0F);
		helper.assertTrue(light > bare + 5.0F, "light clothes should help in the heat, but it was " + bare + " and " + light);
		helper.assertTrue(Body.comfortOf(player, 0.0F) == -7.0F, "light clothes should not help against the frost");
		helper.assertTrue(Body.hottestOf(player, 1.0F) > light + 5.0F, "wet clothes should cool");
		Wardrobe.wear(player, Clothes.HAT, new ItemStack(SeasonItems.WARM_HAT));
		helper.assertTrue(Body.hottestOf(player, 0.0F) < light, "a warm hat should be too warm in summer");
		player.setGameMode(GameType.SURVIVAL);
		Body.set(player, 0.8F, 0.1F);
		ItemStack left = new ItemStack(SeasonItems.ICED_TEA).finishUsingItem(level, player);
		helper.assertTrue(left.is(Items.GLASS_BOTTLE), "the bottle should be left over");
		helper.assertTrue(Body.swelter(player) < 0.2F && Body.water(player) > 0.4F && player.hasEffect(SeasonItems.REFRESHED), "iced tea should cool and quench thirst");
		helper.assertTrue(Body.waterIn(new ItemStack(Items.POTION)) > 0.3F && Body.waterIn(new ItemStack(Items.MELON_SLICE)) > 0.0F
				&& Body.waterIn(new ItemStack(Items.BREAD)) == 0.0F, "only drinks and juicy food should quench thirst");
		for (String recipe : new String[] {"straw_hat", "linen_shirt", "sandals", "iced_tea"}) {
			helper.assertTrue(level.getRecipeManager().byKey(LivingSeasons.id(recipe)).isPresent(), "no recipe for " + recipe);
		}
		for (String type : new String[] {"heatstroke", "thirst"}) {
			helper.assertTrue(level.registryAccess().registryOrThrow(Registries.DAMAGE_TYPE).containsKey(LivingSeasons.id(type)), "no damage type " + type);
		}
		level.getServer().getPlayerList().remove(player);
	}

	static ItemStack craft(GameTestHelper helper, ServerLevel level, CraftingInput grid) {
		return level.getRecipeManager().getRecipeFor(RecipeType.CRAFTING, grid, level).map(found -> found.value().assemble(grid, level.registryAccess())).orElse(ItemStack.EMPTY);
	}

	private static void suitsGoBelowTheArmour(GameTestHelper helper, ServerLevel level) {
		ItemStack none = ItemStack.EMPTY;
		ItemStack wool = new ItemStack(Items.RED_WOOL);
		ItemStack suit = craft(helper, level, CraftingInput.of(3, 3, List.of(wool, none, wool, wool, wool, wool, wool, none, wool)));
		helper.assertTrue(suit.is(SeasonItems.WOOL_UNDERSUIT), "wool should become a suit, found " + suit);
		for (String recipe : new String[] {"fur_undersuit", "linen_undersuit", "ice_undersuit", "all_season_undersuit", "flask", "fan", "warped_juice"}) {
			helper.assertTrue(level.getRecipeManager().byKey(LivingSeasons.id(recipe)).isPresent(), "no recipe for " + recipe);
		}
		ItemStack string = new ItemStack(Items.STRING);
		ItemStack linen = craft(helper, level, CraftingInput.of(3, 3, List.of(string, none, string, string, string, string, string, none, string)));
		linen.enchant(level.registryAccess().registryOrThrow(Registries.ENCHANTMENT).getHolderOrThrow(SeasonEnchantments.THERMOREGULATION), 2);
		linen.set(DataComponents.DYED_COLOR, new DyedItemColor(0x123456, true));
		ItemStack ice = new ItemStack(Items.PACKED_ICE);
		ItemStack better = craft(helper, level, CraftingInput.of(3, 3, List.of(ice, none, ice, none, linen, none, ice, none, ice)));
		helper.assertTrue(better.is(SeasonItems.ICE_UNDERSUIT) && better.isEnchanted() && DyedItemColor.getOrDefault(better, 0) == DyedItemColor.getOrDefault(linen, 1),
				"a better suit should keep its enchantments and its dye, found " + better);
		List<ItemStack> old = List.of(new ItemStack(SeasonItems.WARM_HAT), none, none, new ItemStack(SeasonItems.FELT_BOOTS));
		helper.assertTrue(Wardrobe.padded(old).size() == Clothes.values().length && Wardrobe.padded(old).get(3).is(SeasonItems.FELT_BOOTS), "clothes from old worlds should stay");
		ServerPlayer player = helper.makeMockServerPlayerInLevel();
		float cold = Body.comfortOf(player, 0.0F);
		float hot = Body.hottestOf(player, 0.0F);
		Wardrobe.wear(player, Clothes.UNDER, suit);
		player.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.DIAMOND_CHESTPLATE));
		helper.assertTrue(Body.comfortOf(player, 0.0F) < cold - 10.0F, "a wool suit should warm below armour");
		Wardrobe.wear(player, Clothes.UNDER, new ItemStack(SeasonItems.ALL_SEASON_UNDERSUIT));
		helper.assertTrue(Body.comfortOf(player, 0.0F) < cold - 8.0F && Body.hottestOf(player, 0.0F) > hot + 5.0F, "the all-season suit should help in both");
		Wardrobe.wear(player, Clothes.UNDER, ItemStack.EMPTY);
		player.setItemSlot(EquipmentSlot.CHEST, ItemStack.EMPTY);
		Registry<Enchantment> enchantments = level.registryAccess().registryOrThrow(Registries.ENCHANTMENT);
		Holder<Enchantment> regulates = enchantments.getHolderOrThrow(SeasonEnchantments.THERMOREGULATION);
		ItemStack boots = new ItemStack(Items.IRON_BOOTS);
		player.setItemSlot(EquipmentSlot.FEET, boots);
		float plain = Body.hottestOf(player, 0.0F);
		boots.enchant(regulates, 3);
		boots.enchant(enchantments.getHolderOrThrow(Enchantments.FIRE_PROTECTION), 4);
		helper.assertTrue(Math.abs(Body.hottestOf(player, 0.0F) - plain - 7.0F) < 0.01F && Math.abs(Body.comfortOf(player, 0.0F) - cold + 3.0F) < 0.01F,
				"enchantments should regulate the temperature");
		helper.assertTrue(regulates.value().canEnchant(new ItemStack(SeasonItems.SCARF)) && new ItemStack(SeasonItems.SCARF).isEnchantable(), "clothes should take enchantments");
		helper.assertTrue(regulates.is(EnchantmentTags.IN_ENCHANTING_TABLE), "the enchanting table should know the new enchantment");
		ItemStack lined = new ItemStack(Items.IRON_CHESTPLATE);
		lined.set(Lining.TYPE, new Lining(Lining.Kind.WOOL, ResourceLocation.withDefaultNamespace("red_wool")));
		CraftingInput open = CraftingInput.of(2, 1, List.of(lined, new ItemStack(Items.SHEARS)));
		RecipeHolder<CraftingRecipe> taking = level.getRecipeManager().getRecipeFor(RecipeType.CRAFTING, open, level).orElseThrow();
		helper.assertTrue(Lining.in(taking.value().assemble(open, level.registryAccess())) == null && taking.value().getRemainingItems(open).get(0).getCount() == 4,
				"shears should still take old linings out");
		level.getServer().getPlayerList().remove(player);
	}

	private static void thereAreManyWaysToCoolDown(GameTestHelper helper, ServerLevel level) {
		ServerPlayer player = helper.makeMockServerPlayerInLevel();
		player.setGameMode(GameType.SURVIVAL);
		Body.set(player, 0.8F, 0.2F);
		ItemStack flask = new ItemStack(SeasonItems.FLASK);
		flask.set(FlaskItem.SIPS, 3);
		flask.finishUsingItem(level, player);
		helper.assertTrue(FlaskItem.sips(flask) == 2 && Body.water(player) > 0.4F && Body.swelter(player) < 0.7F, "a sip from the flask should help");
		Body.set(player, 0.8F, 0.2F);
		new ItemStack(SeasonItems.WARPED_JUICE).finishUsingItem(level, player);
		helper.assertTrue(Body.swelter(player) < 0.3F, "warped juice should cool");
		player.removeAllEffects();
		Body.set(player, 0.8F, 0.2F);
		new ItemStack(SeasonBlocks.ICICLE_ITEM).finishUsingItem(level, player);
		helper.assertTrue(Body.swelter(player) < 0.55F && player.hasEffect(SeasonItems.REFRESHED), "an icicle should cool");
		player.removeAllEffects();
		float plain = Body.hottestOf(player, 0.0F);
		player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.SOUL_LANTERN));
		helper.assertTrue(Body.hottestOf(player, 0.0F) > plain, "a soul lantern in the hand should cool");
		player.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
		Body.set(player, 0.8F, 0.2F);
		player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(SeasonItems.FAN));
		player.startUsingItem(InteractionHand.MAIN_HAND);
		for (int left = 200; left > 0; left--) {
			player.getMainHandItem().onUseTick(level, player, left);
		}
		helper.assertTrue(Body.swelter(player) < 0.6F && player.getMainHandItem().getDamageValue() > 0, "a fan should cool slowly and wear out");
		helper.assertTrue(level.potionBrewing().hasMix(PotionContents.createItemStack(Items.POTION, Potions.AWKWARD), new ItemStack(Items.WARPED_FUNGUS)),
				"a warped fungus should brew coolness");
		level.getServer().getPlayerList().remove(player);
		LivingSeasons.changeYear(level.getServer(), SUMMER);
		clear(helper, Blocks.STONE);
		long time = level.getDayTime();
		level.setDayTime(6000L);
		SeasonClock.setWeather(Weather.CLEAR, 0.0F, Direction.NORTH, 0.0F);
		BlockPos here = helper.absolutePos(new BlockPos(3, 2, 3));
		helper.setBlock(new BlockPos(4, 2, 3), Blocks.BLUE_ICE);
		// Whether the day itself is hot enough for that to be felt depends on the weather of the year.
		helper.assertTrue(Climate.chill(level, here) > 3.0F, "blue ice nearby should cool, but it only takes " + Climate.chill(level, here));
		level.setDayTime(time);
		helper.assertTrue(Climate.heatOf(Blocks.SOUL_CAMPFIRE.defaultBlockState()) == 0.0F && Climate.coldOf(Blocks.SOUL_CAMPFIRE.defaultBlockState()) > 10.0F
				&& Climate.heatOf(Blocks.CAMPFIRE.defaultBlockState()) > 10.0F, "the fire of souls should be cold");
	}

	private static void clothesAreNeitherLostNorCopied(GameTestHelper helper, ServerLevel level) {
		ServerPlayer player = helper.makeMockServerPlayerInLevel();
		player.setGameMode(GameType.SURVIVAL);
		player.getInventory().clearContent();
		Wardrobe.wear(player, Clothes.HAT, new ItemStack(SeasonItems.WARM_HAT));
		player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(SeasonItems.STRAW_HAT));
		WardrobeMenu.open(player);
		helper.assertTrue(player.containerMenu instanceof WardrobeMenu, "the wardrobe should open");
		player.getMainHandItem().use(level, player, InteractionHand.MAIN_HAND);
		hats(helper, player, SeasonItems.WARM_HAT, "using a hat while the wardrobe is open");
		int hand = Clothes.values().length + 27;
		player.containerMenu.quickMoveStack(player, 0);
		hats(helper, player, null, "taking a hat out of the wardrobe");
		player.containerMenu.quickMoveStack(player, hand);
		hats(helper, player, SeasonItems.STRAW_HAT, "putting a hat into the wardrobe");
		player.closeContainer();
		hats(helper, player, SeasonItems.STRAW_HAT, "closing the wardrobe");
		player.getInventory().clearContent();
		player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(SeasonItems.WARM_HAT));
		player.setItemInHand(InteractionHand.MAIN_HAND, player.getMainHandItem().use(level, player, InteractionHand.MAIN_HAND).getObject());
		hats(helper, player, SeasonItems.WARM_HAT, "changing hats from the hand");
		level.getServer().getPlayerList().remove(player);
	}

	/** There must always be one warm hat and one of straw, worn or not. */
	private static void hats(GameTestHelper helper, ServerPlayer player, Item worn, String when) {
		ItemStack head = Wardrobe.worn(player, Clothes.HAT);
		helper.assertTrue(worn == null ? head.isEmpty() : head.is(worn), "after " + when + " the player wears " + head);
		for (Item hat : new Item[] {SeasonItems.WARM_HAT, SeasonItems.STRAW_HAT}) {
			int count = player.getInventory().countItem(hat) + (head.is(hat) ? head.getCount() : 0);
			helper.assertTrue(count == 1, "after " + when + " there are " + count + " of " + hat);
		}
	}

	private static void flasksFillAndPour(GameTestHelper helper, ServerLevel level) {
		clear(helper, Blocks.STONE);
		ServerPlayer player = helper.makeMockServerPlayerInLevel();
		player.setGameMode(GameType.SURVIVAL);
		ItemStack flask = new ItemStack(SeasonItems.FLASK);
		player.setItemInHand(InteractionHand.MAIN_HAND, flask);
		BlockPos cauldron = new BlockPos(5, 2, 5);
		helper.setBlock(cauldron, Blocks.WATER_CAULDRON.defaultBlockState().setValue(LayeredCauldronBlock.LEVEL, 3));
		BlockPos pot = helper.absolutePos(cauldron);
		flask.useOn(new UseOnContext(player, InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(pot), Direction.UP, pot, false)));
		helper.assertTrue(FlaskItem.sips(flask) == 3 && helper.getBlockState(cauldron).getValue(LayeredCauldronBlock.LEVEL) == 2,
				"a cauldron should fill a flask, it holds " + FlaskItem.sips(flask));
		helper.setBlock(new BlockPos(3, 1, 3), Blocks.WATER);
		BlockPos river = helper.absolutePos(new BlockPos(3, 1, 3));
		player.moveTo(river.getX() + 0.5, river.getY() + 1.0, river.getZ() + 0.5, 0.0F, 90.0F);
		flask.use(level, player, InteractionHand.MAIN_HAND);
		helper.assertTrue(FlaskItem.sips(flask) == FlaskItem.MOST, "a river should fill a flask, it holds " + FlaskItem.sips(flask));
		player.setXRot(-60.0F);
		player.setShiftKeyDown(true);
		Body.set(player, 0.8F, 0.5F);
		flask.use(level, player, InteractionHand.MAIN_HAND);
		helper.assertTrue(FlaskItem.sips(flask) == FlaskItem.MOST - 2 && Body.swelter(player) < 0.7F, "pouring water over the head should cool");
		level.getServer().getPlayerList().remove(player);
		clear(helper, Blocks.STONE);
	}

	private static void iciclesGrowAndFall(GameTestHelper helper, ServerLevel level) {
		LivingSeasons.changeYear(level.getServer(), WINTER);
		clear(helper, Blocks.STONE);
		for (int x = 0; x < 8; x++) {
			helper.setBlock(new BlockPos(x, 6, 3), Blocks.OAK_PLANKS);
		}
		int hanging = 0;
		int longest = 0;
		for (int x = 0; x < 8; x++) {
			BlockPos column = helper.absolutePos(new BlockPos(x, 6, 3));
			for (int i = 0; i < 80; i++) {
				SeasonTicker.tickColumn(level, column.getX(), column.getZ(), level.getRandom(), true);
			}
			BlockState state = helper.getBlockState(new BlockPos(x, 5, 3));
			hanging += state.is(SeasonBlocks.ICICLE) ? 1 : 0;
			longest = Math.max(longest, state.is(SeasonBlocks.ICICLE) ? state.getValue(IcicleBlock.LENGTH) : 0);
		}
		helper.assertTrue(hanging >= 2 && longest >= 2, "icicles should grow under an eave, found " + hanging + " of length " + longest);
		Zombie below = helper.spawnWithNoFreeWill(EntityType.ZOMBIE, new BlockPos(3, 2, 3));
		float health = below.getHealth();
		BlockPos place = new BlockPos(3, 5, 3);
		helper.setBlock(place, SeasonBlocks.ICICLE.defaultBlockState().setValue(IcicleBlock.LENGTH, IcicleBlock.LONG));
		helper.getBlockState(place).tick(level, helper.absolutePos(place), level.getRandom());
		expect(helper, place, Blocks.AIR);
		List<FallingBlockEntity> falling = level.getEntitiesOfClass(FallingBlockEntity.class, new AABB(helper.absolutePos(place)).inflate(2.0));
		helper.assertTrue(!falling.isEmpty(), "a loose icicle should fall");
		for (int i = 0; i < 60; i++) {
			falling.stream().filter(Entity::isAlive).forEach(Entity::tick);
		}
		helper.assertTrue(below.getHealth() < health - 2.0F, "a falling icicle should hurt, but the zombie has " + below.getHealth() + " of " + health);
		below.discard();
		LivingSeasons.changeYear(level.getServer(), SUMMER);
		for (int x = 0; x < 8; x++) {
			BlockPos column = helper.absolutePos(new BlockPos(x, 6, 3));
			for (int i = 0; i < 80; i++) {
				SeasonTicker.tickColumn(level, column.getX(), column.getZ(), level.getRandom(), true);
			}
			expect(helper, new BlockPos(x, 5, 3), Blocks.AIR);
			helper.setBlock(new BlockPos(x, 6, 3), Blocks.AIR);
		}
	}

	private static void settingsTravel(GameTestHelper helper, ServerLevel level) {
		SeasonConfig server = new SeasonConfig();
		server.floods = false;
		server.daysPerSeason = 12.0;
		server.footprints = false;
		SeasonConfig client = new SeasonConfig();
		Setting.read(SettingsPayload.of(server).values(), client);
		helper.assertTrue(!client.floods && client.daysPerSeason == 12.0, "the settings of the world should arrive");
		helper.assertTrue(client.footprints, "what only one player sees should stay at home");
		Setting.read(new SettingsPayload("{\"maxSnowLayers\": 900, \"nonsense\": 1, \"mud\": \"yes\"}").values(), client);
		helper.assertTrue(client.maxSnowLayers == 8 && client.mud, "odd values should do no harm");
		helper.assertTrue(new SettingsPayload("not json").values().isEmpty(), "rubbish should be ignored");
		for (Setting setting : Setting.all()) {
			helper.assertTrue(setting.standard() >= setting.least && setting.standard() <= setting.most, setting.name + " starts outside of its limits");
		}
	}

	private static void tornadoPullsAndStrips(GameTestHelper helper, ServerLevel level) {
		BlockPos center = openGround(helper, level, 800);
		LivingSeasons.changeYear(level.getServer(), SUMMER);
		SeasonClock.setWeather(Weather.TORNADO, 1.0F, Direction.EAST, 1.0F);
		for (int x = -4; x <= 4; x++) {
			for (int z = -4; z <= 4; z++) {
				level.setBlock(center.offset(x, 5, z), Blocks.OAK_LEAVES.defaultBlockState().setValue(LeavesBlock.DISTANCE, 1), Block.UPDATE_CLIENTS);
			}
		}
		Zombie victim = EntityType.ZOMBIE.create(level);
		victim.setNoAi(true);
		victim.moveTo(center.getX() + 6.5, center.getY(), center.getZ() + 0.5);
		level.addFreshEntity(victim);
		TornadoEntity tornado = TornadoEntity.spawnNear(level, center, 1.0F);
		for (int i = 0; i < 160; i++) {
			tornado.moveTo(center.getX() + 0.5, center.getY(), center.getZ() + 0.5);
			tornado.tick();
		}
		helper.assertTrue(victim.getDeltaMovement().length() > 0.1, "a tornado should drag everything along");
		int leaves = 0;
		for (BlockPos pos : BlockPos.betweenClosed(center.offset(-4, 5, -4), center.offset(4, 5, 4))) {
			leaves += level.getBlockState(pos).is(Blocks.OAK_LEAVES) ? 1 : 0;
		}
		helper.assertTrue(leaves < 40, "a tornado should strip the trees, but " + leaves + " leaves were left");
		victim.discard();
		tornado.discard();
	}

	static void clear(GameTestHelper helper, Block floor) {
		for (int x = 0; x < 8; x++) {
			for (int z = 0; z < 8; z++) {
				for (int y = 7; y >= 2; y--) {
					helper.setBlock(new BlockPos(x, y, z), Blocks.AIR);
				}
				helper.setBlock(new BlockPos(x, 1, z), floor);
			}
		}
	}

	static void run(GameTestHelper helper, ServerLevel level, BlockPos... columns) {
		for (BlockPos column : columns) {
			BlockPos pos = helper.absolutePos(column);
			for (int i = 0; i < 200; i++) {
				SeasonTicker.tickColumn(level, pos.getX(), pos.getZ(), level.getRandom(), true);
			}
		}
	}

	static void expect(GameTestHelper helper, BlockPos pos, Block block) {
		BlockState state = helper.getBlockState(pos);
		helper.assertTrue(state.is(block), "expected " + block + " at " + pos + " but found " + state);
	}
}
