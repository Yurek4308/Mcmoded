package io.github.yurek4308.livingseasons.test;

import io.github.yurek4308.livingseasons.Climate;
import io.github.yurek4308.livingseasons.DryingRackBlock;
import io.github.yurek4308.livingseasons.Fields;
import io.github.yurek4308.livingseasons.FireplaceBlock;
import io.github.yurek4308.livingseasons.Homestead;
import io.github.yurek4308.livingseasons.IceSawItem;
import io.github.yurek4308.livingseasons.LivingSeasons;
import io.github.yurek4308.livingseasons.Rooms;
import io.github.yurek4308.livingseasons.SaunaStoveBlock;
import io.github.yurek4308.livingseasons.SeasonClock;
import io.github.yurek4308.livingseasons.SnowGogglesItem;
import io.github.yurek4308.livingseasons.TileStoveBlock;
import io.github.yurek4308.livingseasons.Weather;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.entity.animal.Sheep;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/** What came with 1.14: snowballs by hand, the tiled stove, the bath house, colds, drying, the ice house, crop seasons and hay. */
final class HomesteadTests {
	private static final float SPRING = 0.5F;
	private static final float SUMMER = 1.5F;
	private static final float WINTER = 3.5F;

	private HomesteadTests() {
	}

	static void all(GameTestHelper helper, ServerLevel level) {
		snowIsGatheredByHand(helper, level);
		tilesKeepTheirHeat(helper, level);
		steamSeesAColdOff(helper, level);
		racksDryMushrooms(helper, level);
		iceCoolsACellar(helper, level);
		cropsKeepTheirSeasons(helper);
		herdsNeedHayInWinter(helper, level);
		gogglesAreWorn(helper);
		LivingSeasons.changeYear(level.getServer(), SUMMER);
		SeasonTests.clear(helper, Blocks.GRASS_BLOCK);
	}

	private static BlockHitResult hit(BlockPos at) {
		return new BlockHitResult(Vec3.atCenterOf(at), Direction.UP, at, false);
	}

	private static void snowIsGatheredByHand(GameTestHelper helper, ServerLevel level) {
		SeasonTests.clear(helper, Blocks.GRASS_BLOCK);
		ServerPlayer player = helper.makeMockServerPlayerInLevel();
		player.getInventory().clearContent();
		BlockPos layer = new BlockPos(2, 2, 2);
		helper.setBlock(layer, Blocks.SNOW.defaultBlockState().setValue(SnowLayerBlock.LAYERS, 3));
		Homestead.gatherSnow(player, level, InteractionHand.MAIN_HAND, hit(helper.absolutePos(layer)));
		helper.assertTrue(helper.getBlockState(layer).getValue(SnowLayerBlock.LAYERS) == 2 && player.getInventory().countItem(Items.SNOWBALL) == 1,
				"an empty hand should gather a snowball from the snow");
		BlockPos block = new BlockPos(4, 2, 2);
		helper.setBlock(block, Blocks.SNOW_BLOCK);
		Homestead.gatherSnow(player, level, InteractionHand.MAIN_HAND, hit(helper.absolutePos(block)));
		helper.assertTrue(helper.getBlockState(block).is(Blocks.SNOW) && player.getInventory().countItem(Items.SNOWBALL) == 2,
				"a block of snow should give a snowball and become a little lower");
		SeasonTests.clear(helper, Blocks.GRASS_BLOCK);
	}

	private static void tilesKeepTheirHeat(GameTestHelper helper, ServerLevel level) {
		SeasonTests.clear(helper, Blocks.STONE);
		BlockPos at = new BlockPos(3, 2, 3);
		helper.setBlock(at, Homestead.TILE_STOVE.defaultBlockState().setValue(FireplaceBlock.FUEL, 2).setValue(FireplaceBlock.LIT, true));
		BlockPos abs = helper.absolutePos(at);
		helper.assertTrue(Climate.heat(helper.getBlockState(at)) == TileStoveBlock.BURNING, "a burning tiled stove should warm");
		helper.getBlockState(at).tick(level, abs, level.getRandom());
		helper.getBlockState(at).tick(level, abs, level.getRandom());
		BlockState out = helper.getBlockState(at);
		helper.assertTrue(!out.getValue(FireplaceBlock.LIT) && out.getValue(TileStoveBlock.WARMTH) > 0 && Climate.heat(out) > 6.0F,
				"the tiles of a stove should still give heat after the fire is out, but it is " + out);
		int warmth = out.getValue(TileStoveBlock.WARMTH);
		out.tick(level, abs, level.getRandom());
		helper.assertTrue(helper.getBlockState(at).getValue(TileStoveBlock.WARMTH) == warmth - 1, "the tiles should cool down slowly");
		SeasonTests.clear(helper, Blocks.GRASS_BLOCK);
	}

	private static void steamSeesAColdOff(GameTestHelper helper, ServerLevel level) {
		LivingSeasons.changeYear(level.getServer(), WINTER);
		SeasonTests.clear(helper, Blocks.STONE);
		for (int x = 0; x <= 6; x++) {
			for (int z = 0; z <= 6; z++) {
				for (int y = 1; y <= 5; y++) {
					boolean wall = x == 0 || x == 6 || z == 0 || z == 6 || y == 5 || y == 1;
					helper.setBlock(new BlockPos(x, y, z), wall ? Blocks.SPRUCE_PLANKS.defaultBlockState() : Blocks.AIR.defaultBlockState());
				}
			}
		}
		BlockPos stove = new BlockPos(1, 2, 1);
		helper.setBlock(stove, Homestead.SAUNA_STOVE.defaultBlockState().setValue(FireplaceBlock.FUEL, 8).setValue(FireplaceBlock.LIT, true));
		BlockPos abs = helper.absolutePos(stove);
		ServerPlayer player = helper.makeMockServerPlayerInLevel();
		player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.WATER_BUCKET));
		helper.getBlockState(stove).useItemOn(player.getMainHandItem(), level, player, InteractionHand.MAIN_HAND, hit(abs));
		helper.assertTrue(SaunaStoveBlock.isSteaming(level, abs), "water on the hot stones should steam");
		BlockPos seat = helper.absolutePos(new BlockPos(3, 2, 3));
		player.moveTo(seat.getX() + 0.5, seat.getY(), seat.getZ() + 0.5);
		Rooms.forget();
		helper.assertTrue(Homestead.steamingStove(player) != null, "the steam should fill the room the stove is in");
		player.addEffect(new MobEffectInstance(Homestead.CHILL, Homestead.CHILL_LASTS));
		Homestead.steam(player, Homestead.STEAMED + 1.0F);
		helper.assertTrue(!player.hasEffect(Homestead.CHILL) && player.hasEffect(Homestead.VIGOR), "a steam bath should see a cold off and give strength");

		// Hot tea halves a cold, honey sees it off.
		player.removeEffect(Homestead.VIGOR);
		player.addEffect(new MobEffectInstance(Homestead.CHILL, 4000));
		Homestead.ease(player);
		helper.assertTrue(player.getEffect(Homestead.CHILL) != null && player.getEffect(Homestead.CHILL).getDuration() <= 2000, "hot tea should halve a cold");
		Homestead.cure(player);
		helper.assertTrue(!player.hasEffect(Homestead.CHILL), "honey should see a cold off");
		SeasonTests.clear(helper, Blocks.GRASS_BLOCK);
	}

	private static void racksDryMushrooms(GameTestHelper helper, ServerLevel level) {
		LivingSeasons.changeYear(level.getServer(), SUMMER);
		SeasonClock.setWeather(Weather.CLEAR, 0.0F, Direction.NORTH, 0.0F);
		long time = level.getDayTime();
		level.setDayTime(time - Math.floorMod(time, 24000L) + 6000L);
		level.updateSkyBrightness();
		level.setRainLevel(0.0F);
		level.setThunderLevel(0.0F);
		BlockPos ground = SeasonTests.openGround(helper, level, 1024);
		level.setBlockAndUpdate(ground, Homestead.DRYING_RACK.defaultBlockState());
		ServerPlayer player = helper.makeMockServerPlayerInLevel();
		player.getInventory().clearContent();
		ItemStack mushrooms = new ItemStack(Items.BROWN_MUSHROOM, 2);
		player.setItemInHand(InteractionHand.MAIN_HAND, mushrooms);
		level.getBlockState(ground).useItemOn(mushrooms, level, player, InteractionHand.MAIN_HAND, hit(ground));
		level.getBlockState(ground).useItemOn(mushrooms, level, player, InteractionHand.MAIN_HAND, hit(ground));
		BlockState rack = level.getBlockState(ground);
		helper.assertTrue(rack.getValue(DryingRackBlock.HANGING) == DryingRackBlock.Hanging.MUSHROOMS && rack.getValue(DryingRackBlock.COUNT) == 2,
				"two mushrooms should hang on the rack, but it is " + rack);
		helper.assertTrue(DryingRackBlock.dries(level, ground), "a rack in the summer sun should dry");
		for (int i = 0; i < 40 && !level.getBlockState(ground).getValue(DryingRackBlock.DRY); i++) {
			level.getBlockState(ground).randomTick(level, ground, level.getRandom());
		}
		helper.assertTrue(level.getBlockState(ground).getValue(DryingRackBlock.DRY), "the mushrooms should dry in the sun");
		player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
		level.getBlockState(ground).useWithoutItem(level, player, hit(ground));
		helper.assertTrue(player.getInventory().countItem(Homestead.DRIED_MUSHROOMS) == 2 && level.getBlockState(ground).getValue(DryingRackBlock.COUNT) == 0,
				"dried mushrooms should come off the rack");
		level.setBlockAndUpdate(ground, Blocks.AIR.defaultBlockState());
		level.setDayTime(time);
		level.updateSkyBrightness();
	}

	private static void iceCoolsACellar(GameTestHelper helper, ServerLevel level) {
		LivingSeasons.changeYear(level.getServer(), SUMMER);
		SeasonTests.clear(helper, Blocks.STONE);
		for (int x = 0; x <= 6; x++) {
			for (int z = 0; z <= 6; z++) {
				for (int y = 1; y <= 5; y++) {
					boolean wall = x == 0 || x == 6 || z == 0 || z == 6 || y == 5 || y == 1;
					helper.setBlock(new BlockPos(x, y, z), wall ? Blocks.STONE.defaultBlockState() : Blocks.AIR.defaultBlockState());
				}
			}
		}
		BlockPos middle = helper.absolutePos(new BlockPos(3, 3, 3));
		Rooms.forget();
		float warm = Climate.temperature(level, middle);
		for (int x = 1; x <= 5; x++) {
			helper.setBlock(new BlockPos(x, 2, 1), Blocks.PACKED_ICE);
		}
		Rooms.forget();
		float cold = Climate.temperature(level, middle);
		helper.assertTrue(cold < warm - 3.0F && cold >= Math.min(warm, Climate.ICE_HOUSE) - 0.01F,
				"ice in a closed cellar should cool it, but it went from " + warm + " to " + cold);
		helper.setBlock(new BlockPos(3, 2, 1), Blocks.PACKED_ICE);
		IceSawItem.cutOut(level, helper.absolutePos(new BlockPos(3, 2, 1)), Blocks.PACKED_ICE.defaultBlockState());
		helper.assertTrue(helper.getBlockState(new BlockPos(3, 2, 1)).isAir(), "a block of ice cut with the saw should leave no water");
		helper.assertTrue(!level.getEntitiesOfClass(ItemEntity.class, new AABB(helper.absolutePos(new BlockPos(3, 2, 1))).inflate(2.0),
				item -> item.getItem().is(Items.PACKED_ICE)).isEmpty(), "the saw should give the block of ice whole");
		level.getEntitiesOfClass(ItemEntity.class, new AABB(middle).inflate(8.0)).forEach(ItemEntity::discard);
		SeasonTests.clear(helper, Blocks.GRASS_BLOCK);
	}

	private static void cropsKeepTheirSeasons(GameTestHelper helper) {
		helper.assertTrue(Fields.pace(Blocks.WHEAT, SPRING, false) == 1.0F && Fields.pace(Blocks.WHEAT, 2.5F, false) < 1.0F,
				"wheat should grow best in spring and slowly in autumn");
		helper.assertTrue(Fields.pace(Blocks.PUMPKIN_STEM, SPRING, false) < Fields.pace(Blocks.PUMPKIN_STEM, SUMMER, false), "pumpkins need the summer");
		helper.assertTrue(!Fields.setsFruit(1.0F) && Fields.setsFruit(2.0F), "pumpkins set fruit only from late summer");
		helper.assertTrue(Fields.pace(Blocks.CARROTS, WINTER, true) > Fields.pace(Blocks.WHEAT, WINTER, true), "under a roof in winter roots grow, wheat hardly");
	}

	private static void herdsNeedHayInWinter(GameTestHelper helper, ServerLevel level) {
		LivingSeasons.changeYear(level.getServer(), WINTER);
		SeasonTests.clear(helper, Blocks.GRASS_BLOCK);
		Cow cow = helper.spawn(EntityType.COW, new BlockPos(2, 2, 2));
		cow.setNoAi(true);
		ServerPlayer player = helper.makeMockServerPlayerInLevel();
		player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.BUCKET));
		helper.assertTrue(Homestead.milk(player, level, InteractionHand.MAIN_HAND, cow) == InteractionResult.FAIL, "a cow without hay should give no milk in winter");
		helper.setBlock(new BlockPos(4, 2, 2), Blocks.HAY_BLOCK);
		helper.assertTrue(Homestead.milk(player, level, InteractionHand.MAIN_HAND, cow) == InteractionResult.PASS, "with hay near she should be milked");
		Sheep sheep = helper.spawn(EntityType.SHEEP, new BlockPos(5, 2, 5));
		sheep.setNoAi(true);
		helper.setBlock(new BlockPos(4, 2, 2), Blocks.AIR);
		sheep.setSheared(true);
		sheep.ate();
		helper.assertTrue(sheep.isSheared(), "in winter a shorn sheep should find nothing under the snow to grow its wool");
		helper.setBlock(new BlockPos(4, 2, 2), Blocks.HAY_BLOCK);
		sheep.ate();
		helper.assertTrue(!sheep.isSheared(), "near hay a shorn sheep should grow its wool again");
		LivingSeasons.changeYear(level.getServer(), SUMMER);
		helper.assertTrue(Homestead.milk(player, level, InteractionHand.MAIN_HAND, cow) == InteractionResult.PASS, "in summer a cow needs no hay");

		// Grass cut with shears in summer gives hay.
		player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.SHEARS));
		BlockPos grass = helper.absolutePos(new BlockPos(6, 2, 6));
		Homestead.mow(level, player, grass, Blocks.SHORT_GRASS.defaultBlockState());
		helper.assertTrue(!level.getEntitiesOfClass(ItemEntity.class, new AABB(grass).inflate(2.0), item -> item.getItem().is(Homestead.HAY)).isEmpty(),
				"grass cut with shears in summer should give hay");
		level.getEntitiesOfClass(ItemEntity.class, new AABB(grass).inflate(8.0)).forEach(ItemEntity::discard);
		cow.discard();
		sheep.discard();
		SeasonTests.clear(helper, Blocks.GRASS_BLOCK);
	}

	private static void gogglesAreWorn(GameTestHelper helper) {
		ServerPlayer player = helper.makeMockServerPlayerInLevel();
		player.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Homestead.SNOW_GOGGLES));
		helper.assertTrue(SnowGogglesItem.isWorn(player), "snow goggles should be worn on the head");
		player.setItemSlot(EquipmentSlot.HEAD, ItemStack.EMPTY);
	}
}
