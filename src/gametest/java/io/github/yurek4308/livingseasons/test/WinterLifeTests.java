package io.github.yurek4308.livingseasons.test;

import io.github.yurek4308.livingseasons.CaveFrost;
import io.github.yurek4308.livingseasons.Clothes;
import io.github.yurek4308.livingseasons.ColdThings;
import io.github.yurek4308.livingseasons.FallenBranchBlock;
import io.github.yurek4308.livingseasons.FrozenFallBlock;
import io.github.yurek4308.livingseasons.FrozenFalls;
import io.github.yurek4308.livingseasons.Gales;
import io.github.yurek4308.livingseasons.LivingSeasons;
import io.github.yurek4308.livingseasons.SeasonBlocks;
import io.github.yurek4308.livingseasons.SeasonClock;
import io.github.yurek4308.livingseasons.SeasonEntities;
import io.github.yurek4308.livingseasons.SeasonTicker;
import io.github.yurek4308.livingseasons.Skates;
import io.github.yurek4308.livingseasons.Skis;
import io.github.yurek4308.livingseasons.SledEntity;
import io.github.yurek4308.livingseasons.Snow;
import io.github.yurek4308.livingseasons.VillageChores;
import io.github.yurek4308.livingseasons.Wardrobe;
import io.github.yurek4308.livingseasons.Weather;
import io.github.yurek4308.livingseasons.WinterThings;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.Wolf;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.PowderSnowBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/** What came with 1.10: rinks, frozen waterfalls, ice in caves, gales, skis, dog sleds, village chores and sleet. */
final class WinterLifeTests {
	private static final float SUMMER = 1.5F;
	private static final float WINTER = 3.5F;

	private WinterLifeTests() {
	}

	static void all(GameTestHelper helper, ServerLevel level) {
		rinksFreezeOnShallowWaterOnly(helper, level);
		waterfallsFreezeIntoColumnsAndSheets(helper, level);
		cavesFreezeAndThawOnlyTheirOwnIce(helper, level);
		galesBreakBranchesAndFellOneTree(helper, level);
		skisAreFastOnSnowOnly(helper, level);
		wolvesPullTheSled(helper, level);
		villagersSweepButStackNoFirewoodOutsideAVillage(helper, level);
		sleetFallsAsRainEvenInWinter(helper, level);
		newChunksGetTheSnowOfTheLandAround(helper, level);
		LivingSeasons.changeYear(level.getServer(), SUMMER);
		SeasonTests.clear(helper, Blocks.GRASS_BLOCK);
	}

	private static void rinksFreezeOnShallowWaterOnly(GameTestHelper helper, ServerLevel level) {
		LivingSeasons.changeYear(level.getServer(), WINTER);
		SeasonTests.clear(helper, Blocks.GRASS_BLOCK);
		for (int x = 0; x < 8; x++) {
			for (int z = 0; z < 8; z++) {
				helper.setBlock(new BlockPos(x, 0, z), Blocks.DIRT);
			}
		}
		List<BlockPos> pool = new ArrayList<>();
		for (int x = 2; x <= 5; x++) {
			for (int z = 2; z <= 5; z++) {
				pool.add(new BlockPos(x, 1, z));
				helper.setBlock(new BlockPos(x, 1, z), Blocks.WATER);
			}
		}
		SeasonTests.run(helper, level, pool.toArray(BlockPos[]::new));
		for (BlockPos water : pool) {
			SeasonTests.expect(helper, water, ColdThings.RINK_ICE);
		}
		LivingSeasons.changeYear(level.getServer(), SUMMER);
		SeasonTests.run(helper, level, pool.toArray(BlockPos[]::new));
		for (BlockPos water : pool) {
			SeasonTests.expect(helper, water, Blocks.WATER);
		}
		// With deep water in the middle it is a pond, and freezes like a lake.
		for (int x = 3; x <= 4; x++) {
			for (int z = 3; z <= 4; z++) {
				helper.setBlock(new BlockPos(x, 0, z), Blocks.WATER);
			}
		}
		LivingSeasons.changeYear(level.getServer(), WINTER);
		SeasonTests.run(helper, level, pool.toArray(BlockPos[]::new));
		SeasonTests.expect(helper, new BlockPos(2, 1, 2), SeasonBlocks.RIVER_ICE);
		SeasonTests.expect(helper, new BlockPos(3, 1, 3), SeasonBlocks.RIVER_ICE);
		for (int x = 0; x < 8; x++) {
			for (int z = 0; z < 8; z++) {
				helper.setBlock(new BlockPos(x, 0, z), Blocks.DIRT);
			}
		}
		SeasonTests.clear(helper, Blocks.GRASS_BLOCK);
	}

	private static void waterfallsFreezeIntoColumnsAndSheets(GameTestHelper helper, ServerLevel level) {
		LivingSeasons.changeYear(level.getServer(), WINTER);
		SeasonTests.clear(helper, Blocks.GRASS_BLOCK);
		// A cliff along the north side with a spring in its top, the water running over the edge, down, and over the ground.
		for (int x = 1; x <= 5; x++) {
			for (int z = 0; z <= 1; z++) {
				for (int y = 2; y <= 5; y++) {
					helper.setBlock(new BlockPos(x, y, z), Blocks.STONE);
				}
			}
		}
		BlockPos spring = new BlockPos(3, 5, 1);
		BlockPos lip = new BlockPos(3, 5, 2);
		helper.setBlock(spring, Blocks.WATER);
		helper.setBlock(lip, Blocks.WATER.defaultBlockState().setValue(LiquidBlock.LEVEL, 1));
		for (int y = 2; y <= 4; y++) {
			helper.setBlock(new BlockPos(3, y, 2), Blocks.WATER.defaultBlockState().setValue(LiquidBlock.LEVEL, 8));
		}
		List<BlockPos> ground = List.of(new BlockPos(2, 2, 2), new BlockPos(4, 2, 2), new BlockPos(3, 2, 3), new BlockPos(3, 2, 4), new BlockPos(2, 2, 3),
				new BlockPos(4, 2, 3));
		for (BlockPos pos : ground) {
			int far = Math.abs(pos.getX() - 3) + Math.abs(pos.getZ() - 2);
			helper.setBlock(pos, Blocks.WATER.defaultBlockState().setValue(LiquidBlock.LEVEL, far));
		}
		int frozen = FrozenFalls.freeze(level, helper.absolutePos(new BlockPos(3, 3, 2)));
		helper.assertTrue(frozen == 4 + ground.size(), "the whole fall should freeze at once, but " + frozen + " places froze");
		for (int y = 2; y <= 4; y++) {
			expectFall(helper, new BlockPos(3, y, 2), true);
		}
		expectFall(helper, lip, true);
		for (BlockPos pos : ground) {
			expectFall(helper, pos, false);
		}
		helper.assertTrue(helper.getBlockState(new BlockPos(3, 2, 4)).blocksMotion(), "a frozen sheet should keep running water out");
		helper.assertTrue(helper.getBlockState(spring).is(Blocks.WATER), "the spring itself should not freeze");

		LivingSeasons.changeYear(level.getServer(), SUMMER);
		List<BlockPos> all = new ArrayList<>(ground);
		all.add(lip);
		for (int y = 2; y <= 4; y++) {
			all.add(new BlockPos(3, y, 2));
		}
		for (BlockPos pos : all) {
			BlockState state = helper.getBlockState(pos);
			state.randomTick(level, helper.absolutePos(pos), level.getRandom());
			helper.assertTrue(!helper.getBlockState(pos).is(ColdThings.FROZEN_FALL), "a frozen waterfall should melt in the summer, but not at " + pos);
		}
		SeasonTests.clear(helper, Blocks.GRASS_BLOCK);
		for (int x = 1; x <= 5; x++) {
			for (int z = 0; z <= 1; z++) {
				helper.setBlock(new BlockPos(x, 1, z), Blocks.GRASS_BLOCK);
			}
		}
	}

	private static void expectFall(GameTestHelper helper, BlockPos pos, boolean falling) {
		BlockState state = helper.getBlockState(pos);
		helper.assertTrue(state.is(ColdThings.FROZEN_FALL) && state.getValue(FrozenFallBlock.FALLING) == falling,
				"expected " + (falling ? "a column" : "a sheet") + " of ice at " + pos + " but found " + state);
	}

	private static void cavesFreezeAndThawOnlyTheirOwnIce(GameTestHelper helper, ServerLevel level) {
		SeasonTests.clear(helper, Blocks.STONE);
		for (int x = 1; x <= 6; x++) {
			for (int z = 1; z <= 6; z++) {
				helper.setBlock(new BlockPos(x, 4, z), Blocks.STONE);
			}
		}
		RandomSource random = RandomSource.create(42);
		BlockPos roof = new BlockPos(3, 3, 3);
		BlockPos floor = new BlockPos(5, 2, 5);
		BlockPos pool = new BlockPos(2, 2, 5);
		BlockPos players = new BlockPos(5, 2, 2);
		helper.setBlock(pool, Blocks.WATER);
		helper.setBlock(players, Blocks.ICE);
		for (int i = 0; i < 60; i++) {
			for (BlockPos pos : List.of(roof, floor, pool)) {
				CaveFrost.freeze(level, helper.absolutePos(pos), helper.getBlockState(pos), random);
			}
		}
		SeasonTests.expect(helper, roof, SeasonBlocks.ICICLE);
		SeasonTests.expect(helper, floor, WinterThings.GLAZE);
		SeasonTests.expect(helper, pool, SeasonBlocks.RIVER_ICE);
		for (int i = 0; i < 200; i++) {
			for (BlockPos pos : List.of(roof, floor, pool, players)) {
				CaveFrost.thaw(level, helper.absolutePos(pos), helper.getBlockState(pos), random);
			}
		}
		helper.assertTrue(!helper.getBlockState(roof).is(SeasonBlocks.ICICLE), "icicles in a cave should melt in the thaw");
		SeasonTests.expect(helper, floor, Blocks.AIR);
		SeasonTests.expect(helper, pool, Blocks.WATER);
		SeasonTests.expect(helper, players, Blocks.ICE);
		SeasonTests.clear(helper, Blocks.GRASS_BLOCK);
	}

	private static void galesBreakBranchesAndFellOneTree(GameTestHelper helper, ServerLevel level) {
		LivingSeasons.changeYear(level.getServer(), 2.6F);
		SeasonClock.setWeather(Weather.THUNDERSTORM, 1.0F, Direction.EAST, 1.0F);
		// Out in the open, away from the frame of the test: a meadow with two old birches.
		BlockPos foot = SeasonTests.openGround(helper, level, 704);
		for (int x = -5; x <= 14; x++) {
			for (int z = -5; z <= 10; z++) {
				level.setBlock(foot.offset(x, -1, z), Blocks.GRASS_BLOCK.defaultBlockState(), Block.UPDATE_CLIENTS);
				for (int y = 0; y < 12; y++) {
					level.setBlock(foot.offset(x, y, z), Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
				}
			}
		}
		BlockPos old = foot;
		BlockPos other = foot.offset(0, 0, 4);
		birch(level, old, 6);
		birch(level, other, 5);
		RandomSource random = RandomSource.create(5);
		helper.assertTrue(Gales.fell(level, old, random), "an old birch with room to fall should come down in a gale");
		for (int x = 1; x <= 5; x++) {
			BlockState log = level.getBlockState(old.east(x));
			helper.assertTrue(log.is(Blocks.BIRCH_LOG) && log.getValue(RotatedPillarBlock.AXIS) == Direction.Axis.X,
					"the trunk should lie along the wind, but " + x + " blocks from the stump there is " + log);
		}
		helper.assertTrue(level.getBlockState(old).is(Blocks.BIRCH_LOG) && level.getBlockState(old.above()).isAir(), "the stump should be left");
		helper.assertTrue(level.getBlockState(old.east(6)).is(Blocks.BIRCH_LEAVES), "the crown should lie at the end of the trunk");
		for (int y = 0; y < 5; y++) {
			helper.assertTrue(level.getBlockState(other.above(y)).is(Blocks.BIRCH_LOG), "the birch beside it should keep its trunk");
		}
		// Next to a fence the gale leaves a tree alone.
		birch(level, foot.offset(0, 0, -4).above(0), 6);
		level.setBlock(foot.offset(2, 0, -6), Blocks.OAK_FENCE.defaultBlockState(), Block.UPDATE_CLIENTS);
		helper.assertTrue(!Gales.fell(level, foot.offset(0, 0, -4), random), "a tree by a fence should be left standing");

		// A branch comes down under a crown.
		SeasonTests.clear(helper, Blocks.GRASS_BLOCK);
		helper.setBlock(new BlockPos(6, 5, 6), Blocks.OAK_LEAVES.defaultBlockState().setValue(LeavesBlock.DISTANCE, 1));
		for (int i = 0; i < 20 && !helper.getBlockState(new BlockPos(6, 2, 6)).is(ColdThings.FALLEN_BRANCH); i++) {
			Gales.breakBranch(level, helper.absolutePos(new BlockPos(6, 2, 6)), random);
		}
		SeasonTests.expect(helper, new BlockPos(6, 2, 6), ColdThings.FALLEN_BRANCH);
		BlockState branch = helper.getBlockState(new BlockPos(6, 2, 6));
		helper.assertTrue(branch.hasProperty(FallenBranchBlock.FACING), "a fallen branch should lie some way");
		List<ItemStack> drops = Block.getDrops(branch, level, helper.absolutePos(new BlockPos(6, 2, 6)), null);
		helper.assertTrue(!drops.isEmpty() && drops.stream().allMatch(stack -> stack.is(Items.STICK)), "a fallen branch should give sticks, not " + drops);
		SeasonClock.setWeather(Weather.CLEAR, 0.0F, Direction.EAST, 0.1F);
		SeasonTests.clear(helper, Blocks.GRASS_BLOCK);
	}

	/** A birch that grew by itself: its leaves are not placed by a player. */
	private static void birch(ServerLevel level, BlockPos root, int high) {
		for (int y = 0; y < high; y++) {
			level.setBlock(root.above(y), Blocks.BIRCH_LOG.defaultBlockState(), Block.UPDATE_CLIENTS);
		}
		BlockState leaves = Blocks.BIRCH_LEAVES.defaultBlockState().setValue(LeavesBlock.DISTANCE, 1);
		for (int x = -2; x <= 2; x++) {
			for (int y = high - 2; y <= high; y++) {
				for (int z = -2; z <= 2; z++) {
					int spread = y == high ? 1 : 2;
					if (Math.abs(x) <= spread && Math.abs(z) <= spread && !(x == 0 && z == 0 && y < high)) {
						level.setBlock(root.offset(x, y, z), leaves, Block.UPDATE_CLIENTS);
					}
				}
			}
		}
	}

	private static void skisAreFastOnSnowOnly(GameTestHelper helper, ServerLevel level) {
		SeasonTests.clear(helper, Blocks.SNOW_BLOCK);
		ServerPlayer player = helper.makeMockServerPlayerInLevel();
		player.setGameMode(GameType.SURVIVAL);
		Vec3 middle = Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(3, 2, 3)));
		player.setPos(middle.x, middle.y, middle.z);
		player.setOnGround(true);
		double walking = player.getAttributeValue(Attributes.MOVEMENT_SPEED);
		Wardrobe.wear(player, Clothes.BOOTS, new ItemStack(ColdThings.SKIS));
		helper.assertTrue(Skis.wears(player), "the skis should be on");
		Skis.tick(player);
		double onSnow = player.getAttributeValue(Attributes.MOVEMENT_SPEED);
		helper.assertTrue(onSnow > walking * 1.9, "skis should be twice as fast over snow, but the speed went from " + walking + " to " + onSnow);
		helper.assertTrue(PowderSnowBlock.canEntityWalkOnPowderSnow(player), "skis should carry one over powder snow");
		SeasonTests.clear(helper, Blocks.GRASS_BLOCK);
		Skis.tick(player);
		double onGrass = player.getAttributeValue(Attributes.MOVEMENT_SPEED);
		helper.assertTrue(onGrass < walking * 0.7, "skis should be slow on bare ground, but the speed is " + onGrass + " of " + walking);
		Wardrobe.wear(player, Clothes.BOOTS, ItemStack.EMPTY);
		Skis.tick(player);
		helper.assertTrue(Math.abs(player.getAttributeValue(Attributes.MOVEMENT_SPEED) - walking) < 1.0E-6, "taking the skis off should give the old speed back");
		// Skates fly over a rink faster than over any other ice.
		Wardrobe.wear(player, Clothes.BOOTS, new ItemStack(WinterThings.SKATES));
		SeasonTests.clear(helper, Blocks.ICE);
		player.setOnGround(true);
		Skates.tick(player);
		double onIce = player.getAttributeValue(Attributes.MOVEMENT_SPEED);
		SeasonTests.clear(helper, ColdThings.RINK_ICE);
		player.setOnGround(true);
		Skates.tick(player);
		double onRink = player.getAttributeValue(Attributes.MOVEMENT_SPEED);
		helper.assertTrue(onIce > walking && onRink > onIce * 1.05, "skates should be fast on ice and faster on a rink, but they went " + onIce + " and " + onRink);
		Wardrobe.wear(player, Clothes.BOOTS, ItemStack.EMPTY);
		Skates.tick(player);
		SeasonTests.clear(helper, Blocks.GRASS_BLOCK);
	}

	private static void wolvesPullTheSled(GameTestHelper helper, ServerLevel level) {
		LivingSeasons.changeYear(level.getServer(), WINTER);
		BlockPos foot = SeasonTests.openGround(helper, level, 640);
		// The whole way loaded, as it is around a player who drives: a wolf that runs into a chunk that is not loaded is lost.
		for (int z = -1; z <= 5; z++) {
			level.getChunk(foot.offset(0, 0, z * 16));
		}
		for (int x = -3; x <= 3; x++) {
			for (int z = -4; z <= 44; z++) {
				level.setBlock(foot.offset(x, -1, z), Blocks.SNOW_BLOCK.defaultBlockState(), Block.UPDATE_CLIENTS);
				for (int y = 0; y < 4; y++) {
					level.setBlock(foot.offset(x, y, z), Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
				}
			}
		}
		SledEntity sled = new SledEntity(SeasonEntities.SLED, level);
		sled.moveTo(foot.getX() + 0.5, foot.getY(), foot.getZ() + 0.5, 0.0F, 0.0F);
		level.addFreshEntity(sled);
		ServerPlayer owner = helper.makeMockServerPlayerInLevel();
		owner.setGameMode(GameType.SURVIVAL);
		owner.setPos(foot.getX() + 2.5, foot.getY(), foot.getZ() + 0.5);
		List<Wolf> wolves = new ArrayList<>();
		for (int i = 0; i < 3; i++) {
			Wolf wolf = EntityType.WOLF.create(level);
			wolf.moveTo(foot.getX() - 1.5 + i, foot.getY(), foot.getZ() + 3.5, 0.0F, 0.0F);
			wolf.tame(owner);
			level.addFreshEntity(wolf);
			wolf.setLeashedTo(owner, true);
			wolves.add(wolf);
		}
		owner.getInventory().selected = 8;
		sled.interact(owner, InteractionHand.MAIN_HAND);
		helper.assertTrue(sled.dogs() == 3, "three wolves led to the sled should go into the harness, but " + sled.dogs() + " did");
		helper.assertTrue(wolves.stream().noneMatch(Wolf::isLeashed), "the wolves in harness should be off their leads");
		helper.assertTrue(owner.getInventory().countItem(Items.LEAD) == 3, "the leads should come back to the owner");

		for (int i = 0; i < 20; i++) {
			sled.tick();
		}
		helper.assertTrue(Math.abs(sled.getZ() - foot.getZ() - 0.5) < 0.5, "a sled with nobody on it should stay where it is, even with a team");
		for (Wolf wolf : wolves) {
			double ahead = wolf.getZ() - sled.getZ();
			helper.assertTrue(ahead > 1.0 && ahead < 5.0 && Math.abs(wolf.getX() - sled.getX()) < 1.0, "a wolf in harness should run in front of the sled");
		}

		Zombie rider = EntityType.ZOMBIE.create(level);
		rider.setNoAi(true);
		rider.moveTo(sled.position());
		level.addFreshEntity(rider);
		helper.assertTrue(rider.startRiding(sled, true), "the sled should take a driver");
		double fastest = 0.0;
		for (int i = 0; i < 80; i++) {
			rider.zza = 1.0F;
			sled.tick();
			fastest = Math.max(fastest, sled.speed());
		}
		double way = sled.getZ() - foot.getZ() - 0.5;
		helper.assertTrue(way > 15.0, "the team should pull the sled over flat snow, but it went " + way + " blocks");
		helper.assertTrue(fastest > 0.4, "three wolves should pull faster than a driver can push, but the sled only reached " + fastest);
		for (Wolf wolf : wolves) {
			helper.assertTrue(wolf.distanceTo(sled) < 5.0, "the wolves should keep up with the sled, but with " + sled.dogs() + " in harness one is at "
					+ wolf.position() + ", alive " + wolf.isAlive() + ", sitting " + wolf.isOrderedToSit() + ", and the sled at " + sled.position()
					+ " after " + way + " blocks");
		}
		rider.stopRiding();
		owner.setShiftKeyDown(true);
		owner.getInventory().clearContent();
		sled.interact(owner, InteractionHand.MAIN_HAND);
		helper.assertTrue(sled.dogs() == 0, "using the sled crouching with an empty hand should let the wolves go");
		rider.discard();
		sled.discard();
		wolves.forEach(Wolf::discard);
	}

	private static void villagersSweepButStackNoFirewoodOutsideAVillage(GameTestHelper helper, ServerLevel level) {
		LivingSeasons.changeYear(level.getServer(), 2.6F);
		SeasonTests.clear(helper, Blocks.GRAVEL);
		for (int x = 2; x <= 4; x++) {
			for (int z = 2; z <= 4; z++) {
				helper.setBlock(new BlockPos(x, 2, z), Blocks.SNOW);
			}
		}
		for (int z = 0; z < 8; z++) {
			for (int y = 2; y <= 3; y++) {
				helper.setBlock(new BlockPos(6, y, z), Blocks.OAK_PLANKS);
			}
		}
		Villager villager = EntityType.VILLAGER.create(level);
		Vec3 middle = Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(3, 2, 3)));
		villager.moveTo(middle.x, middle.y, middle.z, 0.0F, 0.0F);
		villager.setNoAi(true);
		level.addFreshEntity(villager);
		RandomSource random = RandomSource.create(8);
		for (int i = 0; i < 300; i++) {
			VillageChores.sweep(level, villager, random);
		}
		SeasonTests.expect(helper, new BlockPos(3, 2, 3), Blocks.AIR);
		for (int i = 0; i < 100; i++) {
			VillageChores.stack(level, villager, random);
		}
		for (int x = 0; x < 8; x++) {
			for (int z = 0; z < 8; z++) {
				for (int y = 2; y <= 4; y++) {
					helper.assertTrue(!helper.getBlockState(new BlockPos(x, y, z)).is(Blocks.OAK_LOG) && !helper.getBlockState(new BlockPos(x, y, z)).is(Blocks.SPRUCE_LOG),
							"a villager outside a village should not stack firewood");
				}
			}
		}
		villager.discard();
		SeasonTests.clear(helper, Blocks.GRASS_BLOCK);
	}

	private static void newChunksGetTheSnowOfTheLandAround(GameTestHelper helper, ServerLevel level) {
		LivingSeasons.changeYear(level.getServer(), WINTER);
		SeasonClock.setWeather(Weather.CLEAR, 0.0F, Direction.EAST, 0.1F);
		SeasonTests.clear(helper, Blocks.GRASS_BLOCK);
		SeasonTicker.rememberTypicalSnow(level, 3.0, 1000);
		helper.assertTrue(SeasonTicker.knowsTypicalSnow(level), "the snow of the settled land should be known");
		BlockPos bare = helper.absolutePos(new BlockPos(3, 2, 3));
		SeasonTicker.settleColumn(level, bare.getX(), bare.getZ());
		int depth = Snow.depth(level, bare.getX(), bare.getZ());
		helper.assertTrue(depth >= 2 && depth <= 4, "a newly loaded column should get about as much snow as the land around, 3 layers, but got " + depth);
		helper.setBlock(new BlockPos(5, 2, 5), Blocks.SNOW.defaultBlockState().setValue(net.minecraft.world.level.block.SnowLayerBlock.LAYERS, 7));
		BlockPos deep = helper.absolutePos(new BlockPos(5, 2, 5));
		SeasonTicker.settleColumn(level, deep.getX(), deep.getZ());
		helper.assertTrue(Snow.depth(level, deep.getX(), deep.getZ()) == 7, "a drift deeper than the land around should be left as it is");
		LivingSeasons.changeYear(level.getServer(), SUMMER);
		SeasonTests.clear(helper, Blocks.GRASS_BLOCK);
		helper.assertTrue(SeasonTicker.settleColumn(level, bare.getX(), bare.getZ()) == 0 && Snow.depth(level, bare.getX(), bare.getZ()) == 0,
				"in the summer no snow should be laid on new land");
		SeasonTicker.rememberTypicalSnow(level, 0.0, 0);
	}

	private static void sleetFallsAsRainEvenInWinter(GameTestHelper helper, ServerLevel level) {
		LivingSeasons.changeYear(level.getServer(), WINTER);
		BlockPos sky = helper.absolutePos(new BlockPos(2, 2, 2));
		Biome biome = level.getBiome(sky).value();
		level.getServer().getCommands().performPrefixedCommand(level.getServer().createCommandSourceStack().withSuppressedOutput(),
				"season weather sleet moderate 5");
		helper.assertTrue(SeasonClock.weather() == Weather.SLEET, "the command should bring sleet, not " + SeasonClock.weather());
		helper.assertTrue(biome.getPrecipitationAt(sky) == Biome.Precipitation.RAIN, "sleet should fall as rain with wet flakes, even in winter");
		SeasonClock.setWeather(Weather.SNOWFALL, 0.5F, Direction.EAST, 0.3F);
		helper.assertTrue(biome.getPrecipitationAt(sky) == Biome.Precipitation.SNOW, "plain winter weather should still snow");
		SeasonClock.setWeather(Weather.CLEAR, 0.0F, Direction.EAST, 0.1F);
	}
}
