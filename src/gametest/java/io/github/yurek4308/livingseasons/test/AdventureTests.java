package io.github.yurek4308.livingseasons.test;

import io.github.yurek4308.livingseasons.AdventureData;
import io.github.yurek4308.livingseasons.Adventures;
import io.github.yurek4308.livingseasons.Camps;
import io.github.yurek4308.livingseasons.Drought;
import io.github.yurek4308.livingseasons.FrostCrystalBlock;
import io.github.yurek4308.livingseasons.JournalItem;
import io.github.yurek4308.livingseasons.LivingSeasons;
import io.github.yurek4308.livingseasons.RaceFlagBlock;
import io.github.yurek4308.livingseasons.Records;
import io.github.yurek4308.livingseasons.SpiritEntity;
import io.github.yurek4308.livingseasons.VillageSeasons;
import io.github.yurek4308.livingseasons.Weather;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.projectile.Snowball;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.trading.ItemCost;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.phys.AABB;

/** What came with 1.15: prices and storms in the village, snowball fights, the contest, records, race flags, frost crystals, camps, drought, spirits and the journal. */
final class AdventureTests {
	private static final float SPRING = 0.5F;
	private static final float SUMMER = 1.5F;
	private static final float WINTER = 3.5F;

	private AdventureTests() {
	}

	static void all(GameTestHelper helper, ServerLevel level) {
		pricesFollowTheSeason(helper, level);
		villagersSitOutStorms(helper, level);
		childrenThrowBack(helper, level);
		contestsComeInSummer(helper);
		recordsKeepTheBest(helper);
		flagsTimeARace(helper);
		crystalsMeltInTheThaw(helper, level);
		campsAreSnowedIn(helper, level);
		droughtBaresTheShore(helper, level);
		spiritsPutOutFires(helper, level);
		journalKnowsItsEntries(helper, level);
		LivingSeasons.changeYear(level.getServer(), SUMMER);
		SeasonTests.clear(helper, Blocks.GRASS_BLOCK);
	}

	private static void pricesFollowTheSeason(GameTestHelper helper, ServerLevel level) {
		MerchantOffer bread = new MerchantOffer(new ItemCost(Items.EMERALD, 1), new ItemStack(Items.BREAD, 6), 16, 2, 0.05F);
		MerchantOffer carrots = new MerchantOffer(new ItemCost(Items.CARROT, 22), new ItemStack(Items.EMERALD), 16, 2, 0.05F);
		MerchantOffer tools = new MerchantOffer(new ItemCost(Items.EMERALD, 3), new ItemStack(Items.IRON_AXE), 3, 5, 0.2F);
		LivingSeasons.changeYear(level.getServer(), WINTER);
		helper.assertTrue(VillageSeasons.seasonalPrice(bread) > 0, "food should cost more in winter");
		helper.assertTrue(VillageSeasons.seasonalPrice(carrots) < 0, "a villager should want less food for an emerald in winter");
		helper.assertTrue(VillageSeasons.seasonalPrice(tools) == 0, "tools should cost the same all year");
		LivingSeasons.changeYear(level.getServer(), SUMMER);
		helper.assertTrue(VillageSeasons.seasonalPrice(carrots) > 0, "a villager should want more food for an emerald in summer");
		LivingSeasons.changeYear(level.getServer(), SPRING);
		helper.assertTrue(VillageSeasons.seasonalPrice(bread) == 0 && VillageSeasons.seasonalPrice(carrots) == 0, "spring prices should be the usual ones");
	}

	private static void villagersSitOutStorms(GameTestHelper helper, ServerLevel level) {
		helper.assertTrue(VillageSeasons.isStorm(Weather.BLIZZARD) && VillageSeasons.isStorm(Weather.THUNDERSTORM) && !VillageSeasons.isStorm(Weather.CLEAR)
				&& !VillageSeasons.isStorm(Weather.DRIZZLE), "storms, and only storms, should send villagers home");
		SeasonTests.clear(helper, Blocks.GRASS_BLOCK);
		Villager villager = helper.spawn(EntityType.VILLAGER, new BlockPos(3, 2, 3));
		VillageSeasons.hide(level, villager);
		helper.assertTrue(villager.getBrain().getMemory(MemoryModuleType.HEARD_BELL_TIME).isPresent(), "a villager should hurry home in a storm");
		villager.discard();
	}

	private static void childrenThrowBack(GameTestHelper helper, ServerLevel level) {
		SeasonTests.clear(helper, Blocks.SNOW_BLOCK);
		Villager child = helper.spawn(EntityType.VILLAGER, new BlockPos(2, 2, 2));
		child.setAge(-24000);
		ServerPlayer player = helper.makeMockServerPlayerInLevel();
		player.moveTo(helper.absoluteVec(new net.minecraft.world.phys.Vec3(6.5, 2.0, 6.5)));
		VillageSeasons.hitChild(child, player);
		VillageSeasons.throwAt(level, child, player);
		AABB around = new AABB(helper.absolutePos(BlockPos.ZERO)).inflate(12.0);
		helper.assertTrue(!level.getEntitiesOfClass(Snowball.class, around).isEmpty(), "a child should throw a snowball back");
		level.getEntitiesOfClass(Snowball.class, around).forEach(Snowball::discard);
		child.discard();
		SeasonTests.clear(helper, Blocks.GRASS_BLOCK);
	}

	private static void contestsComeInSummer(GameTestHelper helper) {
		helper.assertTrue(VillageSeasons.isContestDay(4L, SUMMER) && !VillageSeasons.isContestDay(5L, SUMMER) && !VillageSeasons.isContestDay(4L, WINTER),
				"a fishing contest should be held every third day of summer");
	}

	private static void recordsKeepTheBest(GameTestHelper helper) {
		ServerPlayer player = helper.makeMockServerPlayerInLevel();
		helper.assertTrue(Records.offer(player, Records.COLDEST, -10.0F, true, false), "the first cold should be a record");
		helper.assertTrue(!Records.offer(player, Records.COLDEST, -5.0F, true, false), "a milder cold should not beat it");
		helper.assertTrue(Records.offer(player, Records.COLDEST, -22.0F, true, false), "a harder frost should beat it");
		helper.assertTrue(Records.offer(player, Records.CATCH, 3.0F, false, false) && !Records.offer(player, Records.CATCH, 2.0F, false, false),
				"more fish should beat fewer");
		helper.assertTrue(Records.of(player).get(Records.COLDEST) == -22.0F && "-22°C".equals(Records.format(Records.COLDEST, -22.0F)),
				"the coldest should be kept and written in degrees");
	}

	private static void flagsTimeARace(GameTestHelper helper) {
		ServerPlayer player = helper.makeMockServerPlayerInLevel();
		BlockPos start = helper.absolutePos(new BlockPos(1, 2, 1));
		BlockPos near = start.offset(0, 0, 5);
		BlockPos finish = start.offset(20, 0, 0);
		helper.assertTrue(RaceFlagBlock.pass(player, start, 1000L) < 0.0F, "the first flag should start the clock");
		helper.assertTrue(RaceFlagBlock.pass(player, start, 1040L) < 0.0F, "staying at the start should not stop it");
		helper.assertTrue(RaceFlagBlock.pass(player, near, 1100L) < 0.0F, "a flag too near should not count, only start again");
		float seconds = RaceFlagBlock.pass(player, finish, 1300L);
		helper.assertTrue(Math.abs(seconds - 10.0F) < 0.01F, "from flag to flag should be timed, but was " + seconds);
		helper.assertTrue(Records.of(player).get(Records.RACE) == 10.0F, "the race time should be kept as a record");
	}

	private static void crystalsMeltInTheThaw(GameTestHelper helper, ServerLevel level) {
		SeasonTests.clear(helper, Blocks.STONE);
		BlockPos roof = new BlockPos(3, 4, 3);
		BlockPos crystal = roof.below();
		helper.setBlock(roof, Blocks.STONE);
		helper.setBlock(crystal, Adventures.FROST_CRYSTAL);
		helper.assertTrue(helper.getBlockState(crystal).canSurvive(level, helper.absolutePos(crystal)), "crystals should hang from a roof");
		LivingSeasons.changeYear(level.getServer(), SUMMER);
		helper.getBlockState(crystal).randomTick(level, helper.absolutePos(crystal), level.getRandom());
		helper.assertTrue(helper.getBlockState(crystal).isAir(), "crystals should melt in the warm");
		helper.assertTrue(FrostCrystalBlock.GROWS < 0.0F, "crystals should grow only in a frost");
		helper.setBlock(crystal, Adventures.FROST_CRYSTAL);
		helper.setBlock(roof, Blocks.AIR);
		helper.assertTrue(helper.getBlockState(crystal).isAir(), "crystals should fall when the roof is gone");
		SeasonTests.clear(helper, Blocks.GRASS_BLOCK);
	}

	private static void campsAreSnowedIn(GameTestHelper helper, ServerLevel level) {
		SeasonTests.clear(helper, Blocks.GRASS_BLOCK);
		BlockPos ground = new BlockPos(2, 2, 3);
		helper.assertTrue(Camps.pitch(level, helper.absolutePos(ground), level.getRandom()), "a camp should be pitched on flat ground");
		helper.assertBlockPresent(Blocks.WHITE_WOOL, ground.offset(0, 2, 0));
		helper.assertBlockPresent(Blocks.CAMPFIRE, ground.offset(0, 0, 3));
		helper.assertTrue(!helper.getBlockState(ground.offset(0, 0, 3)).getValue(CampfireBlock.LIT), "the camp's fire should be dead");
		ChestBlockEntity chest = (ChestBlockEntity) level.getBlockEntity(helper.absolutePos(ground.offset(0, 0, -1)));
		helper.assertTrue(chest != null && Adventures.CAMP_LOOT.equals(chest.getLootTable()), "the camp should have a chest of what was left");
		chest.unpackLootTable(null);
		int things = 0;
		for (int slot = 0; slot < chest.getContainerSize(); slot++) {
			things += chest.getItem(slot).isEmpty() ? 0 : 1;
		}
		helper.assertTrue(chest.getItem(13).is(Items.WRITTEN_BOOK) && things > 2, "the chest should hold a note and some things, but held " + things);
		chest.clearContent();
		SeasonTests.clear(helper, Blocks.GRASS_BLOCK);
	}

	private static void droughtBaresTheShore(GameTestHelper helper, ServerLevel level) {
		helper.assertTrue(Drought.isDrought(SUMMER, Weather.HEATWAVE) && !Drought.isDrought(SUMMER, Weather.RAIN) && !Drought.isDrought(WINTER, Weather.HEATWAVE),
				"only a summer heatwave should be a drought");
		SeasonTests.clear(helper, Blocks.STONE);
		BlockPos water = new BlockPos(3, 2, 3);
		helper.setBlock(water, Blocks.WATER);
		AdventureData data = AdventureData.get(level);
		Drought.dry(level, data, helper.absolutePos(water), level.getRandom());
		helper.assertTrue((helper.getBlockState(water).is(Blocks.MUD) || helper.getBlockState(water).is(Blocks.CHEST))
				&& data.dried().contains(helper.absolutePos(water).asLong()), "the water should dry to mud and be remembered");
		data.wet(helper.absolutePos(water).asLong());
		SeasonTests.clear(helper, Blocks.GRASS_BLOCK);
	}

	private static void spiritsPutOutFires(GameTestHelper helper, ServerLevel level) {
		SeasonTests.clear(helper, Blocks.STONE);
		BlockPos fire = new BlockPos(3, 2, 3);
		helper.setBlock(fire, Blocks.CAMPFIRE);
		helper.assertTrue(SpiritEntity.isFire(helper.getBlockState(fire)), "a lit campfire should be a fire to the frost");
		SpiritEntity.douse(level, helper.absolutePos(fire));
		helper.assertTrue(!helper.getBlockState(fire).getValue(CampfireBlock.LIT), "the frost spirit should put out a fire");
		SpiritEntity wisp = Adventures.SPIRIT.spawn(level, helper.absolutePos(new BlockPos(5, 3, 5)), MobSpawnType.EVENT);
		helper.assertTrue(wisp != null, "a spirit should come out");
		wisp.setKind(SpiritEntity.WISP);
		helper.assertTrue(!wisp.hurt(level.damageSources().generic(), 2.0F), "a wisp should not be hurt");
		wisp.discard();
		SeasonTests.clear(helper, Blocks.GRASS_BLOCK);
	}

	private static void journalKnowsItsEntries(GameTestHelper helper, ServerLevel level) {
		for (String entry : JournalItem.ENTRIES) {
			helper.assertTrue(level.getServer().getAdvancements().get(LivingSeasons.id("seasons/" + entry)) != null, "the journal's entry " + entry + " should be an advancement");
		}
		for (String feat : new String[] {"snowball_fight", "fishing_contest", "race", "frost_crystal", "naturalist"}) {
			helper.assertTrue(level.getServer().getAdvancements().get(LivingSeasons.id("seasons/" + feat)) != null, "the advancement " + feat + " should load");
		}
		ServerPlayer player = helper.makeMockServerPlayerInLevel();
		helper.assertTrue(JournalItem.seen(player).size() < JournalItem.ENTRIES.size(), "a newcomer should not have seen the whole year");
	}
}
