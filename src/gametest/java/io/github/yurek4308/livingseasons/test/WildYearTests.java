package io.github.yurek4308.livingseasons.test;

import io.github.yurek4308.livingseasons.BrownBear;
import io.github.yurek4308.livingseasons.Climate;
import io.github.yurek4308.livingseasons.DayLength;
import io.github.yurek4308.livingseasons.Forage;
import io.github.yurek4308.livingseasons.Herds;
import io.github.yurek4308.livingseasons.LivingSeasons;
import io.github.yurek4308.livingseasons.Mosquitoes;
import io.github.yurek4308.livingseasons.NatureData;
import io.github.yurek4308.livingseasons.NestBlock;
import io.github.yurek4308.livingseasons.SeasonClock;
import io.github.yurek4308.livingseasons.Spawning;
import io.github.yurek4308.livingseasons.Weather;
import io.github.yurek4308.livingseasons.WildLife;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.entity.animal.Fox;
import net.minecraft.world.entity.animal.Rabbit;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/** What came with 1.13: day length, birds' nests, young in spring, winter coats, spawning fish, mushroom rain, midges and bears. */
final class WildYearTests {
	private static final float SPRING = 0.5F;
	private static final float SUMMER = 1.5F;
	private static final float AUTUMN = 2.5F;
	private static final float WINTER = 3.5F;

	private WildYearTests() {
	}

	static void all(GameTestHelper helper, ServerLevel level) {
		daysGrowAndShrink(helper);
		herdsHaveTheirYoungInSpring(helper, level);
		coatsTurnWhite(helper, level);
		nestsHoldEggsInSpring(helper, level);
		fishFollowTheSeason(helper);
		warmRainBringsMushrooms(helper, level);
		midgesKeepAwayFromSmoke(helper, level);
		bearsSleepThroughTheWinter(helper, level);
		LivingSeasons.changeYear(level.getServer(), SUMMER);
		SeasonTests.clear(helper, Blocks.GRASS_BLOCK);
	}

	/** Ticks of the real world that it takes the clock to go round a day, and how many of them the sun is up. */
	private static int[] day(float year) {
		DayLength.Counter clock = new DayLength.Counter();
		long time = 0L;
		int ticks = 0;
		int sunny = 0;
		while (time < 24000L && ticks < 60000) {
			if (DayLength.isDay(time)) {
				sunny++;
			}
			time += 1L + clock.step(time, year);
			ticks++;
		}
		return new int[] {ticks, sunny};
	}

	private static void daysGrowAndShrink(GameTestHelper helper) {
		helper.assertTrue(DayLength.daylight(SUMMER) > 0.7F && DayLength.daylight(WINTER) < 0.45F,
				"summer days should be long and winter days short, but the sun is up " + DayLength.daylight(SUMMER) + " and " + DayLength.daylight(WINTER));
		int[] summer = day(SUMMER);
		int[] winter = day(WINTER);
		helper.assertTrue(Math.abs(summer[0] - 24000) < 60 && Math.abs(winter[0] - 24000) < 60,
				"a whole day should last as long as before, but lasted " + summer[0] + " and " + winter[0] + " ticks");
		helper.assertTrue(summer[1] > 16500 && winter[1] < 11000, "the sun should be up longer in summer: " + summer[1] + " ticks against " + winter[1]);
	}

	private static Cow cow(GameTestHelper helper, BlockPos pos) {
		Cow cow = helper.spawn(EntityType.COW, pos);
		cow.setNoAi(true);
		return cow;
	}

	private static void herdsHaveTheirYoungInSpring(GameTestHelper helper, ServerLevel level) {
		LivingSeasons.changeYear(level.getServer(), SPRING);
		SeasonTests.clear(helper, Blocks.GRASS_BLOCK);
		Cow mother = cow(helper, new BlockPos(2, 2, 2));
		Cow father = cow(helper, new BlockPos(4, 2, 2));
		AgeableMob calf = Herds.haveYoung(level, mother);
		helper.assertTrue(calf != null && calf.isBaby() && mother.getAge() > 0, "a cow with another close by should have a calf in spring");
		helper.assertTrue(Herds.haveYoung(level, mother) == null, "a cow that just had a calf rests");
		List<Cow> cows = new ArrayList<>(List.of(mother, father));
		cows.add((Cow) calf);

		// In winter most of them will not have it, however they are fed.
		LivingSeasons.changeYear(level.getServer(), WINTER);
		for (int i = 0; i < 20; i++) {
			cows.add(cow(helper, new BlockPos(1 + i % 6, 2, 4 + i / 6)));
		}
		int refuse = 0;
		Cow stubborn = null;
		for (Cow cow : cows.subList(3, cows.size())) {
			if (Herds.refusesInWinter(cow)) {
				refuse++;
				stubborn = cow;
			}
		}
		helper.assertTrue(refuse >= 10, "most cows should want no calf in winter, but only " + refuse + " of 20 refuse");
		ServerPlayer player = helper.makeMockServerPlayerInLevel();
		player.setGameMode(GameType.SURVIVAL);
		player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.WHEAT, 4));
		stubborn.mobInteract(player, InteractionHand.MAIN_HAND);
		helper.assertTrue(!stubborn.isInLove() && player.getMainHandItem().getCount() == 4, "a cow in winter should turn the wheat away");
		LivingSeasons.changeYear(level.getServer(), SUMMER);
		helper.assertTrue(!Herds.refusesInWinter(stubborn), "in summer a cow should be glad of wheat");
		cows.forEach(Cow::discard);
	}

	private static void coatsTurnWhite(GameTestHelper helper, ServerLevel level) {
		Rabbit hare = helper.spawn(EntityType.RABBIT, new BlockPos(2, 2, 2));
		hare.setVariant(Rabbit.Variant.BROWN);
		Herds.change(hare, true);
		helper.assertTrue(hare.getVariant() == Rabbit.Variant.WHITE && Herds.inWinterCoat(hare), "a brown hare should turn white for the winter");
		Herds.change(hare, false);
		helper.assertTrue(hare.getVariant() == Rabbit.Variant.BROWN && !Herds.inWinterCoat(hare), "it should be brown again in spring");
		Rabbit snowy = helper.spawn(EntityType.RABBIT, new BlockPos(4, 2, 2));
		snowy.setVariant(Rabbit.Variant.WHITE_SPLOTCHED);
		Herds.change(snowy, true);
		Herds.change(snowy, false);
		helper.assertTrue(snowy.getVariant() == Rabbit.Variant.WHITE_SPLOTCHED, "a hare that is white all year should stay so");
		Fox fox = helper.spawn(EntityType.FOX, new BlockPos(6, 2, 2));
		fox.setVariant(Fox.Type.RED);
		Herds.change(fox, true);
		helper.assertTrue(fox.getVariant() == Fox.Type.SNOW, "a red fox should turn white for the winter");
		Herds.change(fox, false);
		helper.assertTrue(fox.getVariant() == Fox.Type.RED, "and red again in spring");
		hare.discard();
		snowy.discard();
		fox.discard();
	}

	private static void nestsHoldEggsInSpring(GameTestHelper helper, ServerLevel level) {
		LivingSeasons.changeYear(level.getServer(), SPRING);
		SeasonTests.clear(helper, Blocks.GRASS_BLOCK);
		BlockPos top = new BlockPos(3, 3, 3);
		helper.setBlock(top.below(), Blocks.OAK_LEAVES.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true));
		helper.setBlock(top, WildLife.NEST.defaultBlockState());
		BlockPos at = helper.absolutePos(top);
		for (int i = 0; i < 60 && helper.getBlockState(top).getValue(NestBlock.EGGS) < NestBlock.MOST_EGGS; i++) {
			helper.getBlockState(top).randomTick(level, at, level.getRandom());
		}
		helper.assertTrue(helper.getBlockState(top).getValue(NestBlock.EGGS) == NestBlock.MOST_EGGS, "birds should lay three eggs in spring");
		ServerPlayer player = helper.makeMockServerPlayerInLevel();
		player.getInventory().clearContent();
		helper.getBlockState(top).useWithoutItem(level, player, new BlockHitResult(Vec3.atCenterOf(at), Direction.UP, at, false));
		helper.assertTrue(player.getInventory().countItem(Items.EGG) == NestBlock.MOST_EGGS && helper.getBlockState(top).getValue(NestBlock.EGGS) == 0,
				"the eggs should be taken from the nest");
		LivingSeasons.changeYear(level.getServer(), AUTUMN);
		for (int i = 0; i < 40 && helper.getBlockState(top).is(WildLife.NEST); i++) {
			helper.getBlockState(top).randomTick(level, at, level.getRandom());
		}
		helper.assertTrue(!helper.getBlockState(top).is(WildLife.NEST), "an empty nest should fall apart in autumn");
		SeasonTests.clear(helper, Blocks.GRASS_BLOCK);
	}

	private static void fishFollowTheSeason(GameTestHelper helper) {
		helper.assertTrue(Spawning.bites(SPRING, 2) >= 2.0F && Spawning.bites(SUMMER, 2) == 1.0F, "fish should bite best in the shallows in spring");
		helper.assertTrue(Spawning.bites(AUTUMN, 2) < 1.0F && Spawning.bites(AUTUMN, 7) > 1.0F, "in autumn fish should have gone deep");
	}

	private static void warmRainBringsMushrooms(GameTestHelper helper, ServerLevel level) {
		helper.assertTrue(Forage.isWarmRain(Weather.RAIN, 2.2F) && !Forage.isWarmRain(Weather.SNOWFALL, 2.2F) && !Forage.isWarmRain(Weather.RAIN, 3.3F),
				"only rain at the end of summer and in early autumn is warm");
		NatureData data = NatureData.get(level);
		long since = data.sinceRain();
		int rains = data.rains();
		boolean warm = data.warmRain();
		data.setWarmRain(true);
		data.setRain(10000L, rains);
		helper.assertTrue(Forage.isFlush(data), "a day after a warm rain mushrooms should come up in a flush");
		data.setRain(60000L, rains);
		helper.assertTrue(!Forage.isFlush(data), "after three days the flush should be over");
		data.setWarmRain(warm);
		data.setRain(since, rains);
	}

	private static void midgesKeepAwayFromSmoke(GameTestHelper helper, ServerLevel level) {
		LivingSeasons.changeYear(level.getServer(), SUMMER);
		SeasonTests.clear(helper, Blocks.GRASS_BLOCK);
		SeasonClock.setWeather(Weather.CLEAR, 0.0F, Direction.NORTH, 0.0F);
		long time = level.getDayTime();
		level.setDayTime(time - Math.floorMod(time, 24000L) + 14000L);
		for (int x = 0; x < 8; x++) {
			for (int z = 0; z < 8; z++) {
				if (x < 3 || x > 5 || z < 3 || z > 5) {
					helper.setBlock(new BlockPos(x, 1, z), Blocks.WATER);
				}
			}
		}
		BlockPos here = helper.absolutePos(new BlockPos(4, 2, 4));
		float swarm = Mosquitoes.swarm(level, here);
		if (Climate.outdoorTemperature(level, here) >= 14.0F) {
			helper.assertTrue(swarm > 0.0F, "midges should dance over still water on a warm summer night");
		}
		helper.setBlock(new BlockPos(4, 2, 4), Blocks.CAMPFIRE.defaultBlockState().setValue(CampfireBlock.LIT, true));
		helper.assertTrue(Mosquitoes.isSmoky(level, here.north()) && Mosquitoes.swarm(level, here.north()) == 0.0F, "the smoke of a campfire should keep midges off");
		LivingSeasons.changeYear(level.getServer(), WINTER);
		helper.assertTrue(Mosquitoes.swarm(level, here.north(2)) == 0.0F, "there are no midges in winter");
		level.setDayTime(time);
		SeasonTests.clear(helper, Blocks.GRASS_BLOCK);
	}

	private static void bearsSleepThroughTheWinter(GameTestHelper helper, ServerLevel level) {
		LivingSeasons.changeYear(level.getServer(), WINTER);
		SeasonTests.clear(helper, Blocks.GRASS_BLOCK);
		BrownBear bear = helper.spawn(WildLife.BROWN_BEAR, new BlockPos(2, 2, 2));
		helper.assertTrue(bear.getBreedOffspring(level, bear) instanceof BrownBear, "a bear's cub should be a bear");
		bear.setHibernating(true);
		ServerPlayer player = helper.makeMockServerPlayerInLevel();
		player.setGameMode(GameType.SURVIVAL);
		BlockPos at = helper.absolutePos(new BlockPos(2, 2, 4));
		player.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5);
		player.setShiftKeyDown(true);
		bear.tickCount = 20;
		bear.aiStep();
		helper.assertTrue(bear.isHibernating() && !BrownBear.disturbs(player), "a bear should sleep on while one creeps past");
		// The test player is always in creative mode, which never wakes a bear by walking by; a blow does.
		player.setShiftKeyDown(false);
		bear.hurt(level.damageSources().playerAttack(player), 1.0F);
		helper.assertTrue(!bear.isHibernating() && bear.getTarget() == player, "a bear woken in winter should go for whoever woke it");
		bear.setTarget(null);
		bear.stopBeingAngry();
		player.moveTo(at.getX() + 20.5, at.getY(), at.getZ() + 0.5);
		bear.setHibernating(true);
		LivingSeasons.changeYear(level.getServer(), SPRING);
		bear.tickCount = 60;
		bear.aiStep();
		helper.assertTrue(!bear.isHibernating(), "a bear should wake by itself in spring");
		helper.assertTrue(bear.removeWhenFarAway(200.0), "a wild bear should wander off when nobody is near");
		bear.discard();
		SeasonTests.clear(helper, Blocks.GRASS_BLOCK);
	}
}
