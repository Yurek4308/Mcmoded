package io.github.yurek4308.livingseasons.test;

import io.github.yurek4308.livingseasons.Climate;
import io.github.yurek4308.livingseasons.Festive;
import io.github.yurek4308.livingseasons.FireplaceBlock;
import io.github.yurek4308.livingseasons.GarlandLeavesBlock;
import io.github.yurek4308.livingseasons.HomeThings;
import io.github.yurek4308.livingseasons.LivingSeasons;
import io.github.yurek4308.livingseasons.Rooms;
import io.github.yurek4308.livingseasons.SeasonConfig;
import io.github.yurek4308.livingseasons.SnowmanBlock;
import io.github.yurek4308.livingseasons.StringLightsBlock;
import io.github.yurek4308.livingseasons.VillageChores;
import java.time.LocalDate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/** What came with 1.12: the fireplace, lined rooms, the New Year winter in the villages, and snowfall drawn far. */
final class CozyHomeTests {
	private static final float SUMMER = 1.5F;
	private static final float WINTER = 3.5F;

	private CozyHomeTests() {
	}

	static void all(GameTestHelper helper, ServerLevel level) {
		fireplaceBurnsTheWoodPutIn(helper, level);
		liningKeepsTheHeatIn(helper, level);
		newYearComesInTheDepthOfWinter(helper);
		villagersDressTheirTrees(helper, level);
		villagersHangLightsOverDoors(helper, level);
		villagersBuildSnowmenByTheBell(helper, level);
		snowfallIsDrawnFar(helper);
		LivingSeasons.changeYear(level.getServer(), SUMMER);
		SeasonTests.clear(helper, Blocks.GRASS_BLOCK);
	}

	/** A closed room of five by five by three inside, of the given block all round. */
	private static void room(GameTestHelper helper, Block walls) {
		for (int x = 0; x <= 6; x++) {
			for (int z = 0; z <= 6; z++) {
				for (int y = 1; y <= 5; y++) {
					boolean wall = x == 0 || x == 6 || z == 0 || z == 6 || y == 5 || y == 1;
					helper.setBlock(new BlockPos(x, y, z), wall ? walls.defaultBlockState() : Blocks.AIR.defaultBlockState());
				}
			}
		}
	}

	private static float measured(ServerLevel level, BlockPos pos) {
		Rooms.forget();
		return Climate.temperature(level, pos);
	}

	private static Rooms.Room roomAt(ServerLevel level, BlockPos pos) {
		Rooms.forget();
		return Rooms.around(level, pos);
	}

	private static BlockState use(GameTestHelper helper, ServerLevel level, ServerPlayer player, BlockPos pos, ItemStack stack) {
		player.setItemInHand(InteractionHand.MAIN_HAND, stack);
		BlockPos at = helper.absolutePos(pos);
		helper.getBlockState(pos).useItemOn(stack, level, player, InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(at), Direction.SOUTH, at, false));
		return helper.getBlockState(pos);
	}

	private static void fireplaceBurnsTheWoodPutIn(GameTestHelper helper, ServerLevel level) {
		LivingSeasons.changeYear(level.getServer(), WINTER);
		SeasonTests.clear(helper, Blocks.STONE);
		room(helper, Blocks.STONE);
		BlockPos hearth = new BlockPos(1, 2, 3);
		helper.setBlock(hearth, HomeThings.FIREPLACE.defaultBlockState().setValue(FireplaceBlock.FACING, Direction.EAST));
		ServerPlayer player = helper.makeMockServerPlayerInLevel();
		player.setGameMode(GameType.SURVIVAL);

		// Without wood it does not light.
		BlockState state = use(helper, level, player, hearth, new ItemStack(Items.FLINT_AND_STEEL));
		helper.assertTrue(!state.getValue(FireplaceBlock.LIT), "an empty fireplace should not light");

		ItemStack logs = new ItemStack(Items.OAK_LOG, 2);
		state = use(helper, level, player, hearth, logs);
		helper.assertTrue(state.getValue(FireplaceBlock.FUEL) == FireplaceBlock.LOG && logs.getCount() == 1,
				"a log should go into the fireplace, but it holds " + state.getValue(FireplaceBlock.FUEL) + " and " + logs.getCount() + " logs are left");
		helper.assertTrue(Climate.heat(state) == 0.0F, "a fireplace that is not lit should give no heat");
		state = use(helper, level, player, hearth, new ItemStack(Items.FLINT_AND_STEEL));
		helper.assertTrue(state.getValue(FireplaceBlock.LIT), "flint and steel should light a fireplace with wood in it");
		float campfire = Climate.heat(Blocks.CAMPFIRE.defaultBlockState());
		helper.assertTrue(Climate.heat(state) > campfire, "a fireplace should give more heat than a campfire, but gives " + Climate.heat(state));

		// It warms its room more than a campfire in the same place.
		BlockPos corner = helper.absolutePos(new BlockPos(5, 3, 5));
		float byFireplace = roomAt(level, corner).heating();
		helper.setBlock(hearth, Blocks.CAMPFIRE.defaultBlockState().setValue(CampfireBlock.LIT, true));
		float byCampfire = roomAt(level, corner).heating();
		helper.assertTrue(byFireplace > byCampfire * 1.3F, "a fireplace should warm the room more than a campfire: " + byFireplace + " against " + byCampfire);
		helper.setBlock(hearth, state);

		// The wood burns down share by share, and then the fire goes out.
		BlockPos at = helper.absolutePos(hearth);
		for (int i = 0; i < FireplaceBlock.LOG; i++) {
			helper.getBlockState(hearth).tick(level, at, level.getRandom());
		}
		state = helper.getBlockState(hearth);
		helper.assertTrue(!state.getValue(FireplaceBlock.LIT) && state.getValue(FireplaceBlock.FUEL) == 0,
				"a burnt out fireplace should go out, but it is " + state);

		// It holds only so much, and a shovel puts it out with the wood left in.
		ItemStack coal = new ItemStack(Items.COAL, 5);
		use(helper, level, player, hearth, coal);
		use(helper, level, player, hearth, coal);
		state = use(helper, level, player, hearth, coal);
		helper.assertTrue(state.getValue(FireplaceBlock.FUEL) == 2 * FireplaceBlock.COAL && coal.getCount() == 3,
				"a full fireplace should take no more coal, but holds " + state.getValue(FireplaceBlock.FUEL) + " with " + coal.getCount() + " coal left");
		use(helper, level, player, hearth, new ItemStack(Items.FIRE_CHARGE));
		state = use(helper, level, player, hearth, new ItemStack(Items.IRON_SHOVEL));
		helper.assertTrue(!state.getValue(FireplaceBlock.LIT) && state.getValue(FireplaceBlock.FUEL) == 2 * FireplaceBlock.COAL,
				"a shovel should put the fire out and leave the wood, but it is " + state);
		SeasonTests.clear(helper, Blocks.GRASS_BLOCK);
	}

	private static void liningKeepsTheHeatIn(GameTestHelper helper, ServerLevel level) {
		LivingSeasons.changeYear(level.getServer(), WINTER);
		BlockPos corner = helper.absolutePos(new BlockPos(5, 3, 5));
		BlockPos candle = new BlockPos(1, 2, 1);

		room(helper, Blocks.STONE);
		helper.setBlock(candle, Blocks.TORCH);
		Rooms.Room stone = roomAt(level, corner);
		float bare = measured(level, corner);
		room(helper, Blocks.WHITE_WOOL);
		helper.setBlock(candle, Blocks.TORCH);
		Rooms.Room wool = roomAt(level, corner);
		float lined = measured(level, corner);
		helper.assertTrue(stone.lining() < 0.05F && wool.lining() > 0.9F, "a stone room should be bare and a wool one lined, but they are "
				+ stone.lining() + " and " + wool.lining());
		helper.assertTrue(wool.heating() > stone.heating() && wool.shelter() > stone.shelter(),
				"wool should keep in the heat of a torch and keep out the frost better than stone");
		helper.assertTrue(lined - bare >= 3.0F, "a room lined with wool should be warmer, but it is " + lined + " against " + bare + " in stone");
		helper.assertTrue(Rooms.lining(Blocks.OAK_PLANKS.defaultBlockState()) > 0.0F && Rooms.lining(Blocks.HAY_BLOCK.defaultBlockState()) == 1.0F
				&& Rooms.lining(Blocks.GLASS.defaultBlockState()) == 0.0F, "planks should line a room a little, hay well and glass not at all");

		// However many fires burn in it, a lined room does not grow unbearably hot.
		for (int x = 1; x <= 5; x++) {
			helper.setBlock(new BlockPos(x, 2, 1), HomeThings.FIREPLACE.defaultBlockState().setValue(FireplaceBlock.FUEL, 5).setValue(FireplaceBlock.LIT, true));
		}
		float hot = measured(level, corner);
		helper.assertTrue(hot < 36.0F && hot > Climate.ROOM_WARM, "a room full of fires should be hot but bearable, but it is " + hot);
		SeasonTests.clear(helper, Blocks.GRASS_BLOCK);
	}

	private static void newYearComesInTheDepthOfWinter(GameTestHelper helper) {
		LocalDate summer = LocalDate.of(2026, 7, 1);
		LocalDate eve = LocalDate.of(2026, 12, 31);
		helper.assertTrue(Festive.isWinter(3.5F, summer), "the depth of winter should be festive in any month");
		helper.assertTrue(!Festive.isWinter(3.05F, summer) && Festive.isWinter(3.05F, eve),
				"the first days of winter should be festive only when New Year is near outside the game too");
		helper.assertTrue(!Festive.isWinter(1.5F, eve) && !Festive.isWinter(3.8F, LocalDate.of(2027, 1, 1)),
				"summer and the thaw should not be festive, whatever the date");
	}

	private static Villager villager(GameTestHelper helper, BlockPos pos) {
		Villager villager = helper.spawn(EntityType.VILLAGER, pos);
		villager.setNoAi(true);
		return villager;
	}

	private static int count(GameTestHelper helper, Block block, int high) {
		int found = 0;
		for (BlockPos pos : BlockPos.betweenClosed(BlockPos.ZERO, new BlockPos(7, high, 7))) {
			if (helper.getBlockState(pos).is(block)) {
				found++;
			}
		}
		return found;
	}

	private static void villagersDressTheirTrees(GameTestHelper helper, ServerLevel level) {
		LivingSeasons.changeYear(level.getServer(), WINTER);
		SeasonTests.clear(helper, Blocks.GRASS_BLOCK);
		// A little fir: a trunk with needles round it.
		for (int y = 2; y <= 7; y++) {
			helper.setBlock(new BlockPos(4, y, 4), Blocks.SPRUCE_LOG);
		}
		BlockState needles = Blocks.SPRUCE_LEAVES.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true);
		for (int y = 4; y <= 7; y++) {
			for (int x = 3; x <= 5; x++) {
				for (int z = 3; z <= 5; z++) {
					if (x != 4 || z != 4) {
						helper.setBlock(new BlockPos(x, y, z), needles);
					}
				}
			}
		}
		Villager villager = villager(helper, new BlockPos(1, 2, 1));
		for (int i = 0; i < 150 && count(helper, HomeThings.GARLAND, 7) < 3; i++) {
			VillageChores.dressTree(level, villager, level.getRandom());
		}
		int dressed = count(helper, HomeThings.GARLAND, 7);
		helper.assertTrue(dressed >= 3, "a villager should wind lights through the fir, but lit only " + dressed + " needles");
		BlockPos lit = null;
		for (BlockPos pos : BlockPos.betweenClosed(BlockPos.ZERO, new BlockPos(7, 7, 7))) {
			if (helper.getBlockState(pos).is(HomeThings.GARLAND)) {
				lit = pos.immutable();
				break;
			}
		}
		helper.assertTrue(helper.getBlockState(lit).getValue(LeavesBlock.PERSISTENT), "lit needles should stay what they were");
		// After the holidays they are plain needles again.
		LivingSeasons.changeYear(level.getServer(), SUMMER);
		helper.getBlockState(lit).randomTick(level, helper.absolutePos(lit), level.getRandom());
		helper.assertTrue(helper.getBlockState(lit).is(Blocks.SPRUCE_LEAVES), "the lights should come off the fir after the holidays");
		helper.assertTrue(GarlandLeavesBlock.undecorated(GarlandLeavesBlock.decorated(needles)).equals(needles), "needles should keep all they were through the holidays");
		villager.discard();
		SeasonTests.clear(helper, Blocks.GRASS_BLOCK);
	}

	private static void villagersHangLightsOverDoors(GameTestHelper helper, ServerLevel level) {
		LivingSeasons.changeYear(level.getServer(), WINTER);
		SeasonTests.clear(helper, Blocks.GRASS_BLOCK);
		// A wall with a door in it, under the open sky on both sides.
		for (int x = 1; x <= 5; x++) {
			for (int y = 2; y <= 4; y++) {
				helper.setBlock(new BlockPos(x, y, 4), Blocks.OAK_PLANKS);
			}
		}
		BlockState door = Blocks.OAK_DOOR.defaultBlockState().setValue(DoorBlock.FACING, Direction.NORTH);
		helper.setBlock(new BlockPos(3, 2, 4), door.setValue(DoorBlock.HALF, DoubleBlockHalf.LOWER));
		helper.setBlock(new BlockPos(3, 3, 4), door.setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER));
		Villager villager = villager(helper, new BlockPos(3, 2, 1));
		boolean hung = VillageChores.hangLights(level, villager, level.getRandom());
		int lights = count(helper, HomeThings.STRING_LIGHTS, 7);
		helper.assertTrue(hung && lights == 3, "a villager should hang a string of three lights over the door, but hung " + lights);
		BlockPos over = helper.getBlockState(new BlockPos(3, 4, 3)).is(HomeThings.STRING_LIGHTS) ? new BlockPos(3, 4, 3) : new BlockPos(3, 4, 5);
		BlockState string = helper.getBlockState(over);
		helper.assertTrue(string.getValue(StringLightsBlock.FESTIVE) && string.canSurvive(level, helper.absolutePos(over)), "the lights should hang on the wall for the holidays");
		helper.assertTrue(!VillageChores.hangLights(level, villager, level.getRandom()) || count(helper, HomeThings.STRING_LIGHTS, 7) == 3,
				"a door with lights over it should get no more");
		// After the holidays they come down; lights a player hung stay.
		helper.setBlock(new BlockPos(1, 4, 3), HomeThings.STRING_LIGHTS.defaultBlockState().setValue(StringLightsBlock.FACING, Direction.NORTH));
		LivingSeasons.changeYear(level.getServer(), SUMMER);
		helper.getBlockState(over).randomTick(level, helper.absolutePos(over), level.getRandom());
		helper.getBlockState(new BlockPos(1, 4, 3)).randomTick(level, helper.absolutePos(new BlockPos(1, 4, 3)), level.getRandom());
		helper.assertTrue(helper.getBlockState(over).isAir(), "the villagers' lights should come down after the holidays");
		helper.assertTrue(helper.getBlockState(new BlockPos(1, 4, 3)).is(HomeThings.STRING_LIGHTS), "lights a player hung should stay");
		villager.discard();
		SeasonTests.clear(helper, Blocks.GRASS_BLOCK);
	}

	private static void villagersBuildSnowmenByTheBell(GameTestHelper helper, ServerLevel level) {
		LivingSeasons.changeYear(level.getServer(), WINTER);
		// Untouched land, flattened and covered with snow, with a bell in the middle.
		BlockPos bell = SeasonTests.openGround(helper, level, 960);
		for (int dx = -8; dx <= 8; dx++) {
			for (int dz = -8; dz <= 8; dz++) {
				level.setBlockAndUpdate(bell.offset(dx, -1, dz), Blocks.SNOW_BLOCK.defaultBlockState());
				for (int dy = 0; dy <= 8; dy++) {
					level.setBlockAndUpdate(bell.offset(dx, dy, dz), Blocks.AIR.defaultBlockState());
				}
			}
		}
		level.setBlockAndUpdate(bell, Blocks.BELL.defaultBlockState());
		Villager villager = EntityType.VILLAGER.create(level);
		villager.setNoAi(true);
		villager.moveTo(bell.getX() - 1.5, bell.getY(), bell.getZ() + 4.5);
		level.addFreshEntity(villager);
		for (int i = 0; i < 30; i++) {
			VillageChores.buildSnowman(level, villager, level.getRandom());
		}
		int snowmen = 0;
		BlockPos one = null;
		for (BlockPos pos : BlockPos.betweenClosed(bell.offset(-9, -3, -9), bell.offset(9, 3, 9))) {
			if (level.getBlockState(pos).is(HomeThings.SNOWMAN)) {
				snowmen++;
				one = pos.immutable();
			}
		}
		helper.assertTrue(snowmen >= 1 && snowmen <= VillageChores.MOST_SNOWMEN, "villagers should build one or two snowmen by the bell, but built " + snowmen
				+ "; it is " + Climate.temperature(level, bell.north(4)) + " degrees there");
		helper.assertTrue(level.getBlockState(one).getValue(SnowmanBlock.FACING).getAxis().isHorizontal(), "a snowman should stand upright");
		// When the warmth comes it melts. (By a fire too, but the light of a fire, by which its warmth is found, comes only in the
		// next tick of the game, and the whole test runs in one.)
		helper.assertTrue(!SnowmanBlock.isTooWarm(level, one), "in the depth of winter a snowman should keep");
		LivingSeasons.changeYear(level.getServer(), SUMMER);
		helper.assertTrue(SnowmanBlock.isTooWarm(level, one), "in summer it should be too warm for a snowman");
		level.getBlockState(one).randomTick(level, one, level.getRandom());
		helper.assertTrue(!level.getBlockState(one).is(HomeThings.SNOWMAN), "a snowman should melt in the warmth");
		for (BlockPos pos : BlockPos.betweenClosed(bell.offset(-9, -1, -9), bell.offset(9, 3, 9))) {
			BlockState state = level.getBlockState(pos);
			if (state.is(HomeThings.SNOWMAN) || state.is(Blocks.CAMPFIRE) || state.is(Blocks.BELL)) {
				level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
			}
		}
		villager.discard();
	}

	private static void snowfallIsDrawnFar(GameTestHelper helper) {
		helper.assertTrue(new SeasonConfig().snowfallDistance == 64, "falling snow should be drawn 64 blocks around by default");
	}
}
