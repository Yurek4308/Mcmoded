package io.github.yurek4308.livingseasons.test;

import io.github.yurek4308.livingseasons.BerryBushBlock;
import io.github.yurek4308.livingseasons.BirchSap;
import io.github.yurek4308.livingseasons.Forage;
import io.github.yurek4308.livingseasons.GrowsWild;
import io.github.yurek4308.livingseasons.Honey;
import io.github.yurek4308.livingseasons.LivingSeasons;
import io.github.yurek4308.livingseasons.MorningMist;
import io.github.yurek4308.livingseasons.NatureData;
import io.github.yurek4308.livingseasons.Phase;
import io.github.yurek4308.livingseasons.SapTapBlock;
import io.github.yurek4308.livingseasons.Season;
import io.github.yurek4308.livingseasons.Wild;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.BeehiveBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DispenserBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.entity.DispenserBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/** Birch sap, mushrooms and berries, morning mist and honey. */
final class NatureTests {
	private static final BlockPos TRUNK = new BlockPos(3, 2, 3);
	private static final float SAP_SEASON = 0.5F;
	private static final float SUMMER = 1.5F;

	private NatureTests() {
	}

	private static void plantBirch(GameTestHelper helper) {
		SeasonTests.clear(helper, Blocks.GRASS_BLOCK);
		for (int y = 0; y < 5; y++) {
			helper.setBlock(TRUNK.above(y), Blocks.BIRCH_LOG);
			if (y >= 3) {
				for (Direction side : Direction.Plane.HORIZONTAL) {
					helper.setBlock(TRUNK.above(y).relative(side), Blocks.BIRCH_LEAVES.defaultBlockState().setValue(LeavesBlock.DISTANCE, 1));
				}
			}
		}
	}

	private static BlockPos tap(GameTestHelper helper, Direction side) {
		BlockPos pos = TRUNK.above().relative(side);
		helper.setBlock(pos, BirchSap.SAP_TAP.defaultBlockState().setValue(SapTapBlock.FACING, side));
		return pos;
	}

	private static int wait(GameTestHelper helper, ServerLevel level, BlockPos tap, int ticks) {
		for (int i = 0; i < ticks; i++) {
			helper.getBlockState(tap).randomTick(level, helper.absolutePos(tap), level.getRandom());
		}
		return helper.getBlockState(tap).getValue(SapTapBlock.LEVEL);
	}

	static void birchesGiveSap(GameTestHelper helper, ServerLevel level) {
		plantBirch(helper);
		BlockPos tap = tap(helper, Direction.NORTH);
		LivingSeasons.changeYear(level.getServer(), SUMMER);
		helper.assertTrue(wait(helper, level, tap, 400) == 0, "a birch should rest in summer");
		LivingSeasons.changeYear(level.getServer(), SAP_SEASON);
		helper.assertTrue(wait(helper, level, tap, 3000) == SapTapBlock.MOST, "a birch should fill the bucket in spring");
		BlockPos pos = helper.absolutePos(tap);
		helper.assertTrue(level.getBlockState(pos).getAnalogOutputSignal(level, pos) == 15, "a comparator should see a full bucket");

		ServerPlayer player = helper.makeMockServerPlayerInLevel();
		player.setGameMode(GameType.SURVIVAL);
		player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.GLASS_BOTTLE, 16));
		int bottles = 0;
		for (int round = 0; round < 5; round++) {
			while (helper.getBlockState(tap).getValue(SapTapBlock.LEVEL) > 0) {
				level.getBlockState(pos).useItemOn(player.getMainHandItem(), level, player, InteractionHand.MAIN_HAND,
						new BlockHitResult(Vec3.atCenterOf(pos), Direction.NORTH, pos, false));
				bottles++;
			}
			wait(helper, level, tap, 2000);
		}
		helper.assertTrue(bottles == BirchSap.PER_TREE && player.getInventory().countItem(BirchSap.SAP) == bottles
				&& player.getInventory().countItem(Items.GLASS_BOTTLE) == 16 - bottles, "a birch should give " + BirchSap.PER_TREE + " bottles and not " + bottles);

		// A new tap on another side does not make a dry tree give more.
		helper.assertTrue(wait(helper, level, tap(helper, Direction.SOUTH), 2000) == 0, "a dry birch should stay dry");
		LivingSeasons.changeYear(level.getServer(), SUMMER);

		helper.setBlock(TRUNK.above(), Blocks.AIR);
		helper.assertTrue(helper.getBlockState(tap).isAir(), "a tap should come off with the log");
		List<ItemEntity> dropped = level.getEntitiesOfClass(ItemEntity.class, new AABB(pos).inflate(3.0), item -> item.getItem().is(BirchSap.SAP_TAP_ITEM));
		helper.assertTrue(dropped.stream().mapToInt(item -> item.getItem().getCount()).sum() == 2, "both taps should drop, found " + dropped.size());
		dropped.forEach(ItemEntity::discard);

		BlockState loose = BirchSap.SAP_TAP.defaultBlockState();
		helper.setBlock(new BlockPos(6, 3, 6), Blocks.OAK_LOG);
		helper.assertFalse(loose.canSurvive(level, helper.absolutePos(new BlockPos(6, 3, 5))), "a tap should not hang on an oak");

		ItemStack sap = new ItemStack(BirchSap.SAP);
		ItemStack kvass = SeasonTests.craft(helper, level, CraftingInput.of(3, 2, List.of(sap, sap, sap, new ItemStack(Items.BREAD), new ItemStack(Items.SUGAR), ItemStack.EMPTY)));
		helper.assertTrue(kvass.is(BirchSap.KVASS) && kvass.getCount() == 3, "sap should become kvass, got " + kvass);
		level.getServer().getPlayerList().remove(player);
	}

	/** Takes honey out of a full hive, with bottles in the hand. */
	private static ItemStack takeHoney(GameTestHelper helper, ServerLevel level, BlockPos hive) {
		helper.setBlock(hive, Blocks.BEEHIVE.defaultBlockState().setValue(BeehiveBlock.HONEY_LEVEL, 5));
		BlockPos pos = helper.absolutePos(hive);
		ServerPlayer player = helper.makeMockServerPlayerInLevel();
		player.setGameMode(GameType.SURVIVAL);
		player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.GLASS_BOTTLE, 2));
		level.getBlockState(pos).useItemOn(player.getMainHandItem(), level, player, InteractionHand.MAIN_HAND,
				new BlockHitResult(Vec3.atCenterOf(pos), Direction.NORTH, pos, false));
		ItemStack found = ItemStack.EMPTY;
		for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) {
			if (player.getInventory().getItem(slot).is(Items.HONEY_BOTTLE)) {
				found = player.getInventory().getItem(slot).copy();
			}
		}
		level.getServer().getPlayerList().remove(player);
		helper.assertTrue(found.getCount() == 1 && helper.getBlockState(hive).getValue(BeehiveBlock.HONEY_LEVEL) == 0, "a hive should give one bottle of honey");
		return found;
	}

	static void honeyTastesOfWhatBlooms(GameTestHelper helper, ServerLevel level) {
		BlockPos hive = new BlockPos(3, 3, 3);
		SeasonTests.clear(helper, Blocks.GRASS_BLOCK);
		LivingSeasons.changeYear(level.getServer(), SUMMER);
		ItemStack plain = takeHoney(helper, level, hive);
		helper.assertTrue(Honey.in(plain) == null && ItemStack.isSameItemSameComponents(plain, new ItemStack(Items.HONEY_BOTTLE)),
				"honey should be plain where nothing blooms, got " + plain);
		Block[] flowers = {Blocks.POPPY, Blocks.DANDELION, Blocks.CORNFLOWER, Blocks.ALLIUM, Blocks.OXEYE_DAISY};
		for (int i = 0; i < 10; i++) {
			helper.setBlock(new BlockPos(i % 5, 2, 5 + i / 5), flowers[i % flowers.length]);
		}
		ItemStack meadow = takeHoney(helper, level, hive);
		helper.assertTrue(Honey.in(meadow) == Honey.MEADOW, "a meadow should give meadow honey, got " + meadow);
		for (int x = 0; x < 8; x++) {
			for (int z = 0; z < 2; z++) {
				helper.setBlock(new BlockPos(x, 5, z), Blocks.CHERRY_LEAVES.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true));
			}
		}
		helper.assertTrue(Honey.in(takeHoney(helper, level, hive)) == Honey.MEADOW, "cherries should not bloom in summer");
		LivingSeasons.changeYear(level.getServer(), 0.8F);
		ItemStack may = takeHoney(helper, level, hive);
		helper.assertTrue(Honey.in(may) == Honey.MAY, "cherry blossom should give May honey, got " + may);
		helper.assertFalse(ItemStack.isSameItemSameComponents(may, meadow), "kinds of honey should not stack");

		// A dispenser does the same.
		BlockPos box = new BlockPos(3, 3, 5);
		helper.setBlock(new BlockPos(3, 3, 4), Blocks.BEEHIVE.defaultBlockState().setValue(BeehiveBlock.HONEY_LEVEL, 5));
		helper.setBlock(box, Blocks.DISPENSER.defaultBlockState().setValue(DispenserBlock.FACING, Direction.NORTH));
		DispenserBlockEntity dispenser = (DispenserBlockEntity) level.getBlockEntity(helper.absolutePos(box));
		dispenser.setItem(0, new ItemStack(Items.GLASS_BOTTLE));
		helper.getBlockState(box).tick(level, helper.absolutePos(box), level.getRandom());
		helper.assertTrue(Honey.in(dispenser.getItem(0)) == Honey.MAY, "a dispenser should take May honey, it has " + dispenser.getItem(0));

		ItemStack block = SeasonTests.craft(helper, level, CraftingInput.of(2, 2, List.of(may, meadow, Honey.LINDEN.bottle(), plain)));
		helper.assertTrue(block.is(Items.HONEY_BLOCK), "any honey should make a honey block, got " + block);
		ServerPlayer player = helper.makeMockServerPlayerInLevel();
		for (Honey kind : Honey.values()) {
			player.removeAllEffects();
			kind.bottle().finishUsingItem(level, player);
			helper.assertTrue(player.getActiveEffects().size() == 1, kind.id + " honey should do something good");
		}
		level.getServer().getPlayerList().remove(player);
		SeasonTests.clear(helper, Blocks.GRASS_BLOCK);
	}

	static void someMorningsAreMisty(GameTestHelper helper, ServerLevel level) {
		for (Phase phase : Phase.values()) {
			float chance = MorningMist.chance(phase, 0.4F);
			Season season = Season.at(phase.begins());
			if (season == Season.SPRING || season == Season.AUTUMN) {
				helper.assertTrue(chance > 0.2F && chance < 0.5F, "about one morning of three should be misty in " + phase.id + ", not " + chance);
			} else if (season == Season.SUMMER) {
				helper.assertTrue(chance > 0.0F && chance < 0.25F, "mist should be rare in " + phase.id + ", not " + chance);
			}
		}
		helper.assertTrue(MorningMist.chance(Phase.SPRING, 1.0F) > MorningMist.chance(Phase.SPRING, 0.0F), "rain should bring mist");
		helper.assertTrue(MorningMist.curve(6000L) == 0.0F && MorningMist.curve(18000L) == 0.0F && MorningMist.curve(24000L * 5 + 23500L) == 1.0F
				&& MorningMist.curve(24000L * 5 + 200L) == 1.0F, "mist should lie at sunrise and nowhere near noon or midnight");
		float before = 0.0F;
		for (long time = 13000L; time < 37000L; time += 20L) {
			float now = MorningMist.curve(time);
			helper.assertTrue(Math.abs(now - before) < 0.02F, "mist should come and go smoothly");
			before = now;
		}
		level.getServer().getCommands().performPrefixedCommand(level.getServer().createCommandSourceStack().withSuppressedOutput(), "season mist");
		helper.assertTrue(MorningMist.now() == 1.0F, "the command should bring mist at once");
		level.getServer().getCommands().performPrefixedCommand(level.getServer().createCommandSourceStack().withSuppressedOutput(), "season mist off");
		helper.assertTrue(MorningMist.now() == 0.0F, "the command should take the mist away");
	}

	static void woodsGiveMushroomsAndBerries(GameTestHelper helper, ServerLevel level) {
		LivingSeasons.changeYear(level.getServer(), 2.0F);
		NatureData data = NatureData.get(level);
		BlockPos ground = new BlockPos(5, 2, 5);
		for (Wild wild : Wild.values()) {
			plantBirch(helper);
			BlockPos pos = helper.absolutePos(ground);
			Block plant = Forage.plant(wild);
			LivingSeasons.changeYear(level.getServer(), (wild.begins + wild.ends) / 2.0F);
			data.setRain(30000L, 1);
			helper.setBlock(ground, plant.defaultBlockState().setValue(GrowsWild.WILD, true));
			if (wild.berries) {
				for (int harvest = 0; harvest < 2; harvest++) {
					grow(helper, level, ground, 400);
					BlockState ripe = helper.getBlockState(ground);
					helper.assertTrue(ripe.is(plant) && ripe.getValue(BerryBushBlock.AGE) == BerryBushBlock.RIPE, wild.id + " should bear in its season, not " + ripe);
					ServerPlayer player = helper.makeMockServerPlayerInLevel();
					ripe.useWithoutItem(level, player, new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false));
					level.getServer().getPlayerList().remove(player);
					helper.assertTrue(collect(level, pos, Forage.fruit(wild)) >= 2, wild.id + " should give berries");
					helper.assertTrue(helper.getBlockState(ground).is(plant), "a " + wild.id + " bush should stay after picking");
				}
			} else {
				ServerPlayer player = helper.makeMockServerPlayerInLevel();
				helper.getBlockState(ground).useWithoutItem(level, player, new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false));
				level.getServer().getPlayerList().remove(player);
				helper.assertTrue(collect(level, pos, Forage.fruit(wild)) == 1 && helper.getBlockState(ground).isAir(), wild.id + " should be picked by hand once");
				helper.setBlock(ground, plant.defaultBlockState().setValue(GrowsWild.WILD, true));
				grow(helper, level, ground, 600);
				helper.assertTrue(helper.getBlockState(ground).isAir(), "an old " + wild.id + " should fall apart");
			}
			// What a player has planted stays through drought and winter. What grew by itself goes.
			data.setRain(200000L, 1);
			helper.setBlock(ground, plant.defaultBlockState());
			grow(helper, level, ground, 400);
			helper.assertTrue(helper.getBlockState(ground).is(plant), "a planted " + wild.id + " should stay");
			helper.setBlock(ground, plant.defaultBlockState().setValue(GrowsWild.WILD, true));
			grow(helper, level, ground, 50);
			helper.assertTrue(helper.getBlockState(ground).isAir(), "a drought should take " + wild.id);
			collect(level, pos, Forage.fruit(wild));
		}
		comeUpAfterRainOnly(helper, level, data);

		ItemStack porcini = new ItemStack(Forage.fruit(Wild.PORCINI));
		ItemStack stick = new ItemStack(Items.STICK);
		ItemStack skewer = SeasonTests.craft(helper, level, CraftingInput.of(2, 2, List.of(porcini, new ItemStack(Forage.fruit(Wild.CHANTERELLE)), porcini, stick)));
		helper.assertTrue(skewer.is(Forage.MUSHROOM_SKEWER), "mushrooms and a stick should make a skewer, got " + skewer);
		ItemStack bad = SeasonTests.craft(helper, level, CraftingInput.of(2, 2, List.of(porcini, new ItemStack(Forage.fruit(Wild.DEATH_CAP)), porcini, stick)));
		helper.assertTrue(bad.isEmpty(), "a death cap should not go on a skewer");
		ItemStack soup = SeasonTests.craft(helper, level, CraftingInput.of(3, 2, List.of(porcini, porcini, porcini, new ItemStack(Items.POTATO), new ItemStack(Items.CARROT), new ItemStack(Items.BOWL))));
		helper.assertTrue(soup.is(Forage.MUSHROOM_SOUP), "there should be mushroom soup, got " + soup);
	}

	/** In a birch wood of its own: nothing grows before the rain, something after it, and nothing beside a torch. */
	private static void comeUpAfterRainOnly(GameTestHelper helper, ServerLevel level, NatureData data) {
		LivingSeasons.changeYear(level.getServer(), 2.0F);
		Holder<Biome> wood = level.registryAccess().registryOrThrow(Registries.BIOME).getHolderOrThrow(Biomes.BIRCH_FOREST);
		plantBirch(helper);
		data.setRain(200000L, 3);
		helper.assertTrue(sprouts(helper, level, wood) == 0, "nothing should come up in a drought");
		data.setRain(1000L, 3);
		helper.assertTrue(sprouts(helper, level, wood) == 0, "nothing should come up while it still drips");
		int after = 0;
		for (int rain = 0; rain < 60; rain++) {
			data.setRain(30000L, rain);
			after += sprouts(helper, level, wood);
		}
		int spots = 0;
		for (int x = 0; x < 256; x++) {
			for (int z = 0; z < 256; z++) {
				spots += Forage.choose(wood, x, z, 1) != null ? 1 : 0;
			}
		}
		LivingSeasons.LOGGER.info("SMOKE {} mushrooms and berries came up on 64 blocks after 60 rains, {} in each chunk after one", after, spots / 256.0F);
		helper.assertTrue(spots > 256 && spots < 256 * 12, "there should be a few mushrooms in a chunk, not " + spots / 256.0F);
		helper.setBlock(new BlockPos(1, 2, 1), Blocks.TORCH);
		for (int rain = 0; rain < 60; rain++) {
			data.setRain(30000L, rain);
			helper.assertTrue(sprouts(helper, level, wood, 5) == 0, "nothing should come up near people");
		}
		data.setRain(96000L, 0);
	}

	private static int sprouts(GameTestHelper helper, ServerLevel level, Holder<Biome> biome) {
		return sprouts(helper, level, biome, 8);
	}

	private static int sprouts(GameTestHelper helper, ServerLevel level, Holder<Biome> biome, int size) {
		int found = 0;
		for (int x = 0; x < size; x++) {
			for (int z = 0; z < size; z++) {
				BlockPos pos = new BlockPos(x, 2, z);
				for (int i = 0; i < 60 && helper.getBlockState(pos).isAir(); i++) {
					found += Forage.tickColumn(level, helper.absolutePos(pos), biome, level.getRandom());
				}
				if (helper.getBlockState(pos).getBlock() instanceof GrowsWild) {
					helper.setBlock(pos, Blocks.AIR);
				}
			}
		}
		return found;
	}

	private static void grow(GameTestHelper helper, ServerLevel level, BlockPos pos, int ticks) {
		for (int i = 0; i < ticks && !helper.getBlockState(pos).isAir(); i++) {
			helper.getBlockState(pos).randomTick(level, helper.absolutePos(pos), level.getRandom());
		}
	}

	/** Takes everything of a kind that lies around. */
	private static int collect(ServerLevel level, BlockPos pos, Item item) {
		int count = 0;
		for (ItemEntity entity : level.getEntitiesOfClass(ItemEntity.class, new AABB(pos).inflate(3.0), found -> found.getItem().is(item))) {
			count += entity.getItem().getCount();
			entity.discard();
		}
		return count;
	}
}
