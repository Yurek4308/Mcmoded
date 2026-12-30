package io.github.yurek4308.livingseasons.test;

import io.github.yurek4308.livingseasons.Climate;
import io.github.yurek4308.livingseasons.ColdThings;
import io.github.yurek4308.livingseasons.FishingNetBlock;
import io.github.yurek4308.livingseasons.LivingSeasons;
import io.github.yurek4308.livingseasons.Rooms;
import io.github.yurek4308.livingseasons.SeasonConfig;
import io.github.yurek4308.livingseasons.SeasonTicker;
import io.github.yurek4308.livingseasons.Snow;
import io.github.yurek4308.livingseasons.WeatherSystem;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/** What came with 1.11: warm rooms, the fishing net, longer weather, and distant land that thaws with the season. */
final class WarmHomeTests {
	private static final float SUMMER = 1.5F;
	private static final float WINTER = 3.5F;

	private WarmHomeTests() {
	}

	static void all(GameTestHelper helper, ServerLevel level) {
		roomsHoldTheHeatOfTheirFire(helper, level);
		netsCatchFishInOpenWater(helper, level);
		weatherLastsLonger(helper);
		distantLandThaws(helper, level);
		LivingSeasons.changeYear(level.getServer(), SUMMER);
		SeasonTests.clear(helper, Blocks.GRASS_BLOCK);
	}

	private static void roomsHoldTheHeatOfTheirFire(GameTestHelper helper, ServerLevel level) {
		LivingSeasons.changeYear(level.getServer(), WINTER);
		SeasonTests.clear(helper, Blocks.STONE);
		// A stone room of five by five by three inside, with a campfire in one corner.
		for (int x = 0; x <= 6; x++) {
			for (int z = 0; z <= 6; z++) {
				for (int y = 2; y <= 5; y++) {
					boolean wall = x == 0 || x == 6 || z == 0 || z == 6 || y == 5;
					helper.setBlock(new BlockPos(x, y, z), wall ? Blocks.STONE.defaultBlockState() : Blocks.AIR.defaultBlockState());
				}
			}
		}
		BlockPos fire = new BlockPos(1, 2, 1);
		BlockPos corner = helper.absolutePos(new BlockPos(5, 3, 5));
		helper.setBlock(fire, Blocks.CAMPFIRE);
		float warm = measured(level, corner);
		SeasonConfig.get().roomHeat = false;
		float before = measured(level, corner);
		SeasonConfig.get().roomHeat = true;
		helper.assertTrue(warm >= 15.0F && warm - before >= 8.0F,
				"a campfire should warm all of a small closed room, but the far corner is " + warm + " degrees, and was " + before + " before");

		// The heat leaks out of an open doorway.
		helper.setBlock(new BlockPos(6, 2, 3), Blocks.AIR);
		helper.setBlock(new BlockPos(6, 3, 3), Blocks.AIR);
		float open = measured(level, corner);
		helper.assertTrue(open < warm - 2.0F, "an open doorway should let the heat out, but the room stays at " + open);
		helper.setBlock(new BlockPos(6, 2, 3), Blocks.STONE);
		helper.setBlock(new BlockPos(6, 3, 3), Blocks.STONE);

		// A fire on the other side of the wall does not warm the room.
		helper.setBlock(fire, Blocks.AIR);
		float cold = measured(level, helper.absolutePos(new BlockPos(5, 3, 3)));
		helper.setBlock(new BlockPos(7, 2, 3), Blocks.CAMPFIRE);
		float through = measured(level, helper.absolutePos(new BlockPos(5, 3, 3)));
		helper.assertTrue(through - cold < 3.0F, "a fire outside should not warm the room through the wall, but it went from " + cold + " to " + through);
		SeasonTests.clear(helper, Blocks.GRASS_BLOCK);
	}

	private static float measured(ServerLevel level, BlockPos pos) {
		Rooms.forget();
		return Climate.temperature(level, pos);
	}

	private static void netsCatchFishInOpenWater(GameTestHelper helper, ServerLevel level) {
		LivingSeasons.changeYear(level.getServer(), SUMMER);
		SeasonTests.clear(helper, Blocks.GRASS_BLOCK);
		for (int x = 0; x < 8; x++) {
			for (int z = 0; z < 8; z++) {
				helper.setBlock(new BlockPos(x, 0, z), Blocks.DIRT);
			}
		}
		for (int x = 1; x <= 6; x++) {
			for (int z = 1; z <= 6; z++) {
				helper.setBlock(new BlockPos(x, 1, z), Blocks.WATER);
			}
		}
		BlockPos net = new BlockPos(3, 1, 3);
		helper.setBlock(net, ColdThings.FISHING_NET.defaultBlockState());
		BlockPos at = helper.absolutePos(net);
		helper.assertTrue(FishingNetBlock.chance(level, at) > 0.0F, "a net in a pond should catch fish");
		for (int i = 0; i < 400 && helper.getBlockState(net).getValue(FishingNetBlock.CATCH) < FishingNetBlock.MOST_CATCH; i++) {
			helper.getBlockState(net).randomTick(level, at, level.getRandom());
		}
		helper.assertTrue(helper.getBlockState(net).getValue(FishingNetBlock.CATCH) == FishingNetBlock.MOST_CATCH, "a net should fill up with fish in time");
		ServerPlayer player = helper.makeMockServerPlayerInLevel();
		player.setGameMode(GameType.SURVIVAL);
		player.getInventory().clearContent();
		BlockState full = helper.getBlockState(net);
		full.useWithoutItem(level, player, new BlockHitResult(Vec3.atCenterOf(at), Direction.UP, at, false));
		int fish = 0;
		for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) {
			if (player.getInventory().getItem(slot).is(ItemTags.FISHES)) {
				fish += player.getInventory().getItem(slot).getCount();
			}
		}
		helper.assertTrue(fish == FishingNetBlock.MOST_CATCH, "taking the catch should give the three fish, but gave " + fish);
		helper.assertTrue(helper.getBlockState(net).getValue(FishingNetBlock.CATCH) == 0, "an emptied net should be empty");

		// In a puddle no fish comes.
		SeasonTests.clear(helper, Blocks.GRASS_BLOCK);
		helper.setBlock(new BlockPos(3, 1, 3), ColdThings.FISHING_NET.defaultBlockState());
		helper.assertTrue(FishingNetBlock.chance(level, helper.absolutePos(new BlockPos(3, 1, 3))) == 0.0F, "a net in a puddle should catch nothing");
		for (int x = 0; x < 8; x++) {
			for (int z = 0; z < 8; z++) {
				helper.setBlock(new BlockPos(x, 0, z), Blocks.DIRT);
			}
		}
		SeasonTests.clear(helper, Blocks.GRASS_BLOCK);
	}

	private static void weatherLastsLonger(GameTestHelper helper) {
		double length = SeasonConfig.get().weatherLength;
		helper.assertTrue(length >= 2.0, "the weather should last longer than before by default, but the setting is " + length);
		helper.assertTrue(WeatherSystem.lasting(4000) == Math.round(4000 * length), "a spell of weather should be stretched by the setting");
	}

	private static void distantLandThaws(GameTestHelper helper, ServerLevel level) {
		LivingSeasons.changeYear(level.getServer(), SUMMER);
		SeasonTests.clear(helper, Blocks.GRASS_BLOCK);
		helper.setBlock(new BlockPos(4, 2, 4), Blocks.SNOW.defaultBlockState().setValue(SnowLayerBlock.LAYERS, 5));
		BlockPos column = helper.absolutePos(new BlockPos(4, 2, 4));
		SeasonTicker.settleColumn(level, column.getX(), column.getZ(), false);
		helper.assertTrue(Snow.depth(level, column.getX(), column.getZ()) == 5, "land near the player should only lose its snow to the thaw itself");
		SeasonTicker.settleColumn(level, column.getX(), column.getZ(), true);
		helper.assertTrue(Snow.depth(level, column.getX(), column.getZ()) == 3,
				"distant land should thaw with the season, two layers at a time, but has " + Snow.depth(level, column.getX(), column.getZ()));
		SeasonTests.clear(helper, Blocks.GRASS_BLOCK);
	}
}
