package io.github.yurek4308.livingseasons.test;

import io.github.yurek4308.livingseasons.Body;
import io.github.yurek4308.livingseasons.Climate;
import io.github.yurek4308.livingseasons.Crater;
import io.github.yurek4308.livingseasons.Happening;
import io.github.yurek4308.livingseasons.Happenings;
import io.github.yurek4308.livingseasons.HotMeteoriteBlock;
import io.github.yurek4308.livingseasons.LivingSeasons;
import io.github.yurek4308.livingseasons.SeasonConfig;
import io.github.yurek4308.livingseasons.WonderBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import java.util.List;

/** Rare events, and the seasons of the Nether and the End. */
final class WorldTests {
	private static final float SUMMER = 1.5F;

	private WorldTests() {
	}

	static void theSunGoesDarkAndComesBack(GameTestHelper helper, ServerLevel level) {
		LivingSeasons.changeYear(level.getServer(), SUMMER);
		SeasonTests.clear(helper, Blocks.GRASS_BLOCK);
		level.setDayTime(6000L);
		level.setWeatherParameters(100000, 0, false, false);
		BlockPos open = helper.absolutePos(new BlockPos(3, 2, 3));
		float warm = Climate.outdoorTemperature(level, open);
		long now = level.getGameTime();
		Happening.ECLIPSE.set(now - 1600L, now + 2000L);
		level.updateSkyBrightness();
		helper.assertTrue(!level.isDay(), "a covered sun should not count as day, but " + level.getSkyDarken());
		float cool = Climate.outdoorTemperature(level, open);
		helper.assertTrue(cool < warm - 5.0F, "an eclipse should cool the air, but it went from " + warm + " to " + cool);
		helper.assertTrue(countDark(level, open) == 0, "monsters should stay away from an eclipse");
		SeasonConfig.get().eclipseMonsters = true;
		level.updateSkyBrightness();
		helper.assertTrue(level.getSkyDarken() >= 10, "with monsters allowed it should be as dark as night");
		SeasonConfig.get().eclipseMonsters = false;
		Happening.ECLIPSE.set(now - 4000L, now);
		level.updateSkyBrightness();
		helper.assertTrue(level.isDay() && Climate.outdoorTemperature(level, open) > warm - 0.5F, "the sun should come back");
		Happenings.forget();
	}

	static void meteoritesSpareWhatIsBuilt(GameTestHelper helper, ServerLevel level) {
		BlockPos land = SeasonTests.openGround(helper, level, 1200);
		for (int x = -2; x <= 2; x++) {
			for (int z = -2; z <= 2; z++) {
				level.getChunk(land.offset(x * 16, 0, z * 16));
			}
		}
		// The world for tests is thin, so there has to be a hill.
		BlockPos place = land.above(6);
		for (BlockPos pos : BlockPos.betweenClosed(land.offset(-12, 0, -12), land.offset(12, 5, 12))) {
			level.setBlock(pos, Blocks.DIRT.defaultBlockState(), Block.UPDATE_CLIENTS);
		}
		helper.assertTrue(Crater.fits(level, place), "wild land should do for a meteorite");
		BlockPos house = place.offset(14, -6, 14);
		level.setBlockAndUpdate(house, Blocks.OAK_PLANKS.defaultBlockState());
		level.setBlockAndUpdate(house.east(), Blocks.OAK_PLANKS.defaultBlockState());
		helper.assertFalse(Crater.fits(level, place), "a wall close by should keep meteorites away");
		level.removeBlock(house, false);
		level.removeBlock(house.east(), false);
		BlockPos cellar = place.offset(-18, -8, 5);
		BlockState earth = level.getBlockState(cellar);
		level.setBlockAndUpdate(cellar, Blocks.CHEST.defaultBlockState());
		helper.assertFalse(Crater.fits(level, place), "a chest below the ground should keep meteorites away");
		level.setBlockAndUpdate(cellar, earth);
		level.setBlockAndUpdate(place.offset(4, -1, 2), Blocks.FARMLAND.defaultBlockState());
		helper.assertFalse(Crater.fits(level, place), "a field should keep meteorites away");
		level.setBlockAndUpdate(place.offset(4, -1, 2), Blocks.DIRT.defaultBlockState());
		helper.assertTrue(Crater.fits(level, place), "wild land should be wild again");

		// Even if somebody builds while it is already falling, the work stays.
		List<BlockPos> built = List.of(place.offset(3, -1, 0), place.offset(3, 0, 0), place.offset(3, 1, 0), place.offset(-2, -2, 1));
		built.forEach(pos -> level.setBlockAndUpdate(pos, Blocks.OAK_PLANKS.defaultBlockState()));
		BlockPos rock = Crater.dig(level, place, level.getRandom());
		built.forEach(pos -> helper.assertTrue(level.getBlockState(pos).is(Blocks.OAK_PLANKS), "a crater should leave what is built, but planks are gone at " + pos));
		int ore = 0;
		int hot = 0;
		for (BlockPos pos : BlockPos.betweenClosed(place.offset(-10, -6, -10), place.offset(10, 3, 10))) {
			ore += level.getBlockState(pos).is(WonderBlocks.METEORIC_ORE) ? 1 : 0;
			hot += level.getBlockState(pos).is(WonderBlocks.HOT_METEORITE) ? 1 : 0;
		}
		helper.assertTrue(ore == 3 && hot > 5 && rock.getY() < place.getY(), "expected a hole with three ores in hot rock, found " + ore + " in " + hot);
		meteoriteGivesFairThings(helper, level, place.above(4));
		for (BlockPos pos : BlockPos.betweenClosed(land.offset(-14, 0, -14), land.offset(14, 12, 14))) {
			level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
		}
	}

	private static void meteoriteGivesFairThings(GameTestHelper helper, ServerLevel level, BlockPos pos) {
		BlockState ore = WonderBlocks.METEORIC_ORE.defaultBlockState();
		ItemStack tool = new ItemStack(Items.IRON_PICKAXE);
		int stars = 0;
		int diamonds = 0;
		for (int i = 0; i < 300; i++) {
			for (ItemStack drop : Block.getDrops(ore, level, pos, null, null, tool)) {
				stars += drop.is(WonderBlocks.METEORIC_IRON) ? drop.getCount() : 0;
				diamonds += drop.is(Items.DIAMOND) ? drop.getCount() : 0;
			}
		}
		helper.assertTrue(stars == 300 && diamonds > 4 && diamonds < 60, "every ore should give one meteoric iron and rarely a diamond, found " + stars + " and " + diamonds);
		helper.assertFalse(new ItemStack(Items.STONE_PICKAXE).isCorrectToolForDrops(ore), "a stone pickaxe should be too weak");
		level.setBlockAndUpdate(pos, WonderBlocks.HOT_METEORITE.defaultBlockState());
		for (int i = 0; i < HotMeteoriteBlock.HOTTEST; i++) {
			level.getBlockState(pos).tick(level, pos, level.getRandom());
		}
		helper.assertTrue(level.getBlockState(pos).is(WonderBlocks.METEORITE), "a hot rock should cool down");
		ServerPlayer player = helper.makeMockServerPlayerInLevel();
		float before = Body.comfortOf(player, 0.0F);
		player.getInventory().setItem(20, new ItemStack(WonderBlocks.EMBER_STONE));
		helper.assertTrue(Body.comfortOf(player, 0.0F) < before - 1.0F, "an ember stone should warm from inside the bag");
		player.discard();
	}

	private static int countDark(ServerLevel level, BlockPos pos) {
		int dark = 0;
		for (int i = 0; i < 200; i++) {
			dark += Monster.isDarkEnoughToSpawn(level, pos, level.getRandom()) ? 1 : 0;
		}
		return dark;
	}
}
