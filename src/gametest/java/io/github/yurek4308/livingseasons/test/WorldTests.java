package io.github.yurek4308.livingseasons.test;

import io.github.yurek4308.livingseasons.AshBlock;
import io.github.yurek4308.livingseasons.BallLightning;
import io.github.yurek4308.livingseasons.BallLightningEntity;
import io.github.yurek4308.livingseasons.Body;
import io.github.yurek4308.livingseasons.Climate;
import io.github.yurek4308.livingseasons.Crater;
import io.github.yurek4308.livingseasons.Eclipse;
import io.github.yurek4308.livingseasons.FallingStarEntity;
import io.github.yurek4308.livingseasons.Happening;
import io.github.yurek4308.livingseasons.Happenings;
import io.github.yurek4308.livingseasons.HotMeteoriteBlock;
import io.github.yurek4308.livingseasons.LivingSeasons;
import io.github.yurek4308.livingseasons.NetherLife;
import io.github.yurek4308.livingseasons.SeasonConfig;
import io.github.yurek4308.livingseasons.WonderBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.SpawnPlacements;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;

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
		SeasonConfig.get().eclipseMonsters = false;
		level.updateSkyBrightness();
		helper.assertTrue(!level.isDay(), "a covered sun should not count as day, but " + level.getSkyDarken());
		float cool = Climate.outdoorTemperature(level, open);
		helper.assertTrue(cool < warm - 5.0F, "an eclipse should cool the air, but it went from " + warm + " to " + cool);
		helper.assertTrue(countDark(level, open) == 0, "monsters should stay away from an eclipse");
		SeasonConfig.get().eclipseMonsters = true;
		level.updateSkyBrightness();
		helper.assertTrue(level.getSkyDarken() >= 12, "with monsters it should be darker than a night, but " + level.getSkyDarken());
		ServerPlayer player = helper.makeMockServerPlayerInLevel();
		player.setGameMode(GameType.SURVIVAL);
		// Far out on open land, with the ground around it loaded.
		BlockPos land = SeasonTests.openGround(helper, level, 1600);
		for (int x = -3; x <= 3; x++) {
			for (int z = -3; z <= 3; z++) {
				level.getChunk(land.offset(x * 16, 0, z * 16));
			}
		}
		player.moveTo(land.getX() + 0.5, land.getY(), land.getZ() + 0.5);
		// The test server keeps mobs from spawning, and the eclipse respects that rule.
		GameRules.BooleanValue spawning = level.getGameRules().getRule(GameRules.RULE_DOMOBSPAWNING);
		boolean was = spawning.get();
		spawning.set(true, level.getServer());
		int summoned = 0;
		for (int i = 0; i < 20 && summoned == 0; i++) {
			summoned += Eclipse.summonMonsters(level);
		}
		spawning.set(was, level.getServer());
		BlockPos probe = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, land.offset(25, 0, 0));
		helper.assertTrue(summoned > 0 || level.getDifficulty() == Difficulty.PEACEFUL, "monsters should crawl out in the dark of an eclipse; "
				+ level.getDifficulty() + ", players " + level.players().size() + ", chunk " + (level.getChunkSource().getChunkNow(probe.getX() >> 4, probe.getZ() >> 4) != null)
				+ ", at " + probe + " " + level.getBlockState(probe) + " on " + level.getBlockState(probe.below()) + ", light " + level.getBrightness(LightLayer.BLOCK, probe)
				+ ", placement " + SpawnPlacements.isSpawnPositionOk(EntityType.ZOMBIE, level, probe) + ", monsters " + level.getEntitiesOfClass(Monster.class, player.getBoundingBox().inflate(48.0)).size()
				+ ", creative " + player.isCreative() + " spectator " + player.isSpectator() + ", darkness " + Eclipse.darkness(level, 0.0F));
		level.getEntitiesOfClass(Monster.class, player.getBoundingBox().inflate(64.0)).forEach(Entity::discard);
		level.getServer().getPlayerList().remove(player);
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

	static void ashComesAndGoes(GameTestHelper helper, ServerLevel overworld) {
		ServerLevel nether = overworld.getServer().getLevel(Level.NETHER);
		BlockPos corner = new BlockPos(1600, 60, 1600);
		// Open ground on one side, a fortress floor in the middle, and a low ceiling over the other side.
		for (BlockPos pos : BlockPos.betweenClosed(corner, corner.offset(15, 24, 15))) {
			int x = pos.getX() - corner.getX();
			int y = pos.getY() - corner.getY();
			boolean solid = y == 0 || y == 5 && x > 10;
			nether.setBlock(pos, (!solid ? Blocks.AIR : x > 5 && x < 9 ? Blocks.NETHER_BRICKS : Blocks.NETHERRACK).defaultBlockState(), Block.UPDATE_CLIENTS);
		}
		BlockPos open = corner.offset(3, 1, 3);
		LivingSeasons.changeYear(overworld.getServer(), 1.5F);
		float hot = Climate.temperature(nether, open);
		LivingSeasons.changeYear(overworld.getServer(), 3.5F);
		float cool = Climate.temperature(nether, open);
		helper.assertTrue(cool < hot - 12.0F, "the Nether should be milder in winter, but it went from " + hot + " to " + cool);
		LivingSeasons.changeYear(overworld.getServer(), 2.5F);
		long now = nether.getGameTime();
		Happening.ASH_STORM.set(now - 2000L, now + 4000L);
		for (int i = 0; i < 2600; i++) {
			NetherLife.settle(nether, corner.offset(nether.getRandom().nextInt(16), 18, nether.getRandom().nextInt(16)), nether.getRandom());
		}
		int[] ash = new int[16];
		for (BlockPos pos : BlockPos.betweenClosed(corner, corner.offset(15, 24, 15))) {
			ash[pos.getX() - corner.getX()] += nether.getBlockState(pos).is(WonderBlocks.ASH) ? 1 : 0;
		}
		helper.assertTrue(ash[3] > 8, "ash should settle in the open, but only " + ash[3] + " of 16 places have any");
		helper.assertTrue(ash[7] == 0, "ash should not lie on a fortress");
		int below = 0;
		for (int x = 12; x < 16; x++) {
			for (int z = 0; z < 16; z++) {
				below += nether.getBlockState(corner.offset(x, 1, z)).is(WonderBlocks.ASH) ? 1 : 0;
			}
		}
		helper.assertTrue(below == 0, "ash should not fall through a ceiling");
		BlockPos own = corner.offset(1, 1, 1);
		nether.setBlockAndUpdate(own, WonderBlocks.ASH.defaultBlockState().setValue(AshBlock.LAYERS, 3));
		Happenings.forget();
		int left = 0;
		for (BlockPos pos : BlockPos.betweenClosed(corner, corner.offset(15, 24, 15))) {
			for (int i = 0; i < AshBlock.MOST && nether.getBlockState(pos).is(WonderBlocks.ASH); i++) {
				if (nether.getBlockState(pos).isRandomlyTicking()) {
					nether.getBlockState(pos).randomTick(nether, pos.immutable(), nether.getRandom());
				}
			}
			left += nether.getBlockState(pos).is(WonderBlocks.ASH) ? 1 : 0;
		}
		helper.assertTrue(left == 1 && nether.getBlockState(own).is(WonderBlocks.ASH), "ash should blow away, except where a player has put it, but " + left + " are left");
		int given = Block.getDrops(nether.getBlockState(own), nether, own, null).stream().mapToInt(ItemStack::getCount).sum();
		helper.assertTrue(given == 3, "three layers should give three handfuls back, not " + given);
		ItemStack dye = SeasonTests.craft(helper, overworld, CraftingInput.of(3, 1, List.of(new ItemStack(WonderBlocks.ASH_ITEM), new ItemStack(WonderBlocks.ASH_ITEM), new ItemStack(WonderBlocks.ASH_ITEM))));
		helper.assertTrue(dye.is(Items.GRAY_DYE) && dye.getCount() == 1, "ash should make grey dye, not " + dye);
		LivingSeasons.changeYear(overworld.getServer(), SUMMER);
	}

	static void starsLeaveShards(GameTestHelper helper, ServerLevel level) {
		SeasonTests.clear(helper, Blocks.END_STONE);
		BlockPos wild = helper.absolutePos(new BlockPos(2, 2, 2));
		BlockPos roof = helper.absolutePos(new BlockPos(5, 2, 5));
		level.setBlockAndUpdate(roof.below(), Blocks.OAK_PLANKS.defaultBlockState());
		FallingStarEntity.strike(level, wild, level.getRandom());
		FallingStarEntity.strike(level, roof, level.getRandom());
		helper.assertTrue(level.getBlockState(wild).is(WonderBlocks.STAR_SHARD_BLOCK), "a star should leave a shard on end stone");
		helper.assertTrue(level.getBlockState(roof).isAir() && level.getBlockState(roof.below()).is(Blocks.OAK_PLANKS), "a star should leave a roof alone");
		List<ItemStack> picked = Block.getDrops(level.getBlockState(wild), level, wild, null);
		helper.assertTrue(picked.size() == 1 && picked.get(0).is(WonderBlocks.STAR_SHARD) && picked.get(0).getCount() == 1, "a shard should be picked up once, not " + picked);
		for (int i = 0; i < 400 && !level.getBlockState(wild).isAir(); i++) {
			level.getBlockState(wild).randomTick(level, wild, level.getRandom());
		}
		helper.assertTrue(level.getBlockState(wild).isAir(), "a shard should fade");
		ItemStack shard = new ItemStack(WonderBlocks.STAR_SHARD);
		ItemStack nugget = new ItemStack(Items.IRON_NUGGET);
		ItemStack lantern = SeasonTests.craft(helper, level, CraftingInput.of(3, 3, List.of(nugget, shard, nugget, shard, new ItemStack(Items.GLASS), shard, nugget, shard, nugget)));
		helper.assertTrue(lantern.is(WonderBlocks.STAR_LANTERN_ITEM) && Climate.heatOf(WonderBlocks.STAR_LANTERN.defaultBlockState()) == 0.0F, "four shards should make a cold lantern, not " + lantern);
		ServerPlayer player = helper.makeMockServerPlayerInLevel();
		ItemStack held = new ItemStack(WonderBlocks.STAR_SHARD, 3);
		player.setGameMode(GameType.SURVIVAL);
		player.setItemInHand(InteractionHand.MAIN_HAND, held);
		held.use(level, player, InteractionHand.MAIN_HAND);
		helper.assertTrue(player.hasEffect(MobEffects.SLOW_FALLING) && held.getCount() == 2, "a crushed shard should be gone and make light, but there are " + held.getCount());
		player.discard();
		SeasonTests.clear(helper, Blocks.STONE);
	}

	static void ballLightningIsTame(GameTestHelper helper, ServerLevel level) {
		SeasonTests.clear(helper, Blocks.STONE);
		for (int x = 0; x < 8; x++) {
			for (int y = 2; y < 6; y++) {
				helper.setBlock(new BlockPos(x, y, 4), x == 3 ? Blocks.GLASS : Blocks.OAK_PLANKS);
			}
		}
		BallLightningEntity ball = BallLightning.formAt(level, helper.absolutePos(new BlockPos(5, 2, 2)));
		for (int i = 0; i < 300 && ball.isAlive(); i++) {
			ball.tick();
			BlockState around = level.getBlockState(BlockPos.containing(ball.getX(), ball.getY() + 0.35, ball.getZ()));
			helper.assertFalse(around.is(Blocks.OAK_PLANKS) || around.is(Blocks.STONE), "ball lightning should not go through walls");
		}
		ball.discard();

		Creeper creeper = helper.spawnWithNoFreeWill(EntityType.CREEPER, new BlockPos(2, 2, 2));
		float health = creeper.getHealth();
		ball = BallLightning.formAt(level, creeper.blockPosition().above());
		ball.burst(level);
		helper.assertTrue(creeper.isPowered() && creeper.getHealth() == health, "ball lightning should charge a creeper");
		creeper.discard();
		for (int x = 0; x < 8; x++) {
			for (int y = 2; y < 6; y++) {
				SeasonTests.expect(helper, new BlockPos(x, y, 4), x == 3 ? Blocks.GLASS : Blocks.OAK_PLANKS);
			}
		}

		ServerPlayer player = helper.makeMockServerPlayerInLevel();
		player.setGameMode(GameType.SURVIVAL);
		player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.GLASS_BOTTLE, 2));
		ball = BallLightning.formAt(level, helper.absolutePos(new BlockPos(5, 2, 2)));
		ball.interact(player, InteractionHand.MAIN_HAND);
		boolean caught = player.getInventory().contains(new ItemStack(WonderBlocks.BOTTLED_LIGHTNING));
		helper.assertTrue(caught && !ball.isAlive() && player.getMainHandItem().getCount() == 1, "a calm ball should fit into one bottle");
		ball.interact(player, InteractionHand.MAIN_HAND);
		helper.assertTrue(player.getMainHandItem().getCount() == 1, "nobody should catch the same ball twice");
		player.discard();
		SeasonTests.clear(helper, Blocks.STONE);
	}

	private static int countDark(ServerLevel level, BlockPos pos) {
		int dark = 0;
		for (int i = 0; i < 200; i++) {
			dark += Monster.isDarkEnoughToSpawn(level, pos, level.getRandom()) ? 1 : 0;
		}
		return dark;
	}
}
