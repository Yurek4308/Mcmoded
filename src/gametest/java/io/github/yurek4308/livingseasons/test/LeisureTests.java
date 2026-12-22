package io.github.yurek4308.livingseasons.test;

import io.github.yurek4308.livingseasons.Body;
import io.github.yurek4308.livingseasons.Clothes;
import io.github.yurek4308.livingseasons.HammockSeat;
import io.github.yurek4308.livingseasons.Leisure;
import io.github.yurek4308.livingseasons.RingDesign;
import io.github.yurek4308.livingseasons.SeasonData;
import io.github.yurek4308.livingseasons.SeasonItems;
import io.github.yurek4308.livingseasons.Splashes;
import io.github.yurek4308.livingseasons.SwimRingEntity;
import io.github.yurek4308.livingseasons.Swimwear;
import io.github.yurek4308.livingseasons.Wardrobe;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.entity.vehicle.Boat;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.DyedItemColor;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/** Bathing and resting. */
final class LeisureTests {
	private static final int BLUE = 0x3355DD;

	private LeisureTests() {
	}

	static void all(GameTestHelper helper, ServerLevel level) {
		cannonballsMakeWaves(helper, level);
		hammocksHangBetweenPosts(helper, level);
		napsTakeTheHeatAway(helper, level);
		swimwearHelpsInTheWater(helper, level);
		ringsFloatAndBurst(helper, level);
	}

	/** Puts a ring on the pool with the item in the hand. */
	private static SwimRingEntity ring(GameTestHelper helper, ServerLevel level, ServerPlayer player, Vec3 middle, Item item) {
		player.setPos(middle.x, middle.y + 2.0, middle.z);
		player.setXRot(90.0F);
		ItemStack held = new ItemStack(item);
		player.setItemInHand(InteractionHand.MAIN_HAND, held);
		held.use(level, player, InteractionHand.MAIN_HAND);
		helper.assertTrue(held.isEmpty(), "putting a ring on the water should use it up");
		List<SwimRingEntity> found = level.getEntitiesOfClass(SwimRingEntity.class, AABB.ofSize(middle, 8.0, 4.0, 8.0));
		helper.assertTrue(found.size() == 1 && found.get(0).design().item() == item, "there should be one ring on the water, not " + found);
		return found.get(0);
	}

	private static void tick(Entity entity, int ticks) {
		for (int i = 0; i < ticks && !entity.isRemoved(); i++) {
			entity.setOldPosAndRot();
			entity.tickCount++;
			entity.tick();
		}
	}

	private static void ringsFloatAndBurst(GameTestHelper helper, ServerLevel level) {
		Vec3 middle = pool(helper);
		dropped(helper, level);
		ServerPlayer player = helper.makeMockServerPlayerInLevel();
		player.setGameMode(GameType.SURVIVAL);
		for (Item item : Leisure.SWIM_RINGS) {
			SwimRingEntity ring = ring(helper, level, player, middle, item);
			helper.assertTrue(ring.hurt(level.damageSources().playerAttack(player), 1.0F) && ring.isRemoved(), "a hit should pick a ring up");
			ring.hurt(level.damageSources().playerAttack(player), 1.0F);
			List<ItemStack> drops = dropped(helper, level);
			helper.assertTrue(drops.size() == 1 && drops.get(0).is(item) && drops.get(0).getCount() == 1, "one ring should drop, not " + drops);
		}
		SwimRingEntity ring = ring(helper, level, player, middle, Leisure.SWIM_RINGS.get(1));
		tick(ring, 100);
		double surface = middle.y + 0.889;
		helper.assertTrue(ring.getY() < surface && ring.getY() > surface - 0.3, "a ring should lie on the water at " + surface + " but is at " + ring.getY());
		ring.setDeltaMovement(0.5, 0.0, 0.0);
		tick(ring, 12);
		helper.assertTrue(ring.getDeltaMovement().x < 0.0, "a ring should spring back from the shore, but moves by " + ring.getDeltaMovement().x);
		tick(ring, 120);
		helper.assertTrue(Math.abs(ring.getX() - middle.x) < 3.0, "a ring should not leave its pool");
		// Somebody who swims or walks into a ring shoves it away, as with a boat.
		Vec3 before = ring.position();
		player.moveTo(ring.getX() - 0.45, ring.getY(), ring.getZ());
		for (int i = 0; i < 6; i++) {
			ring.push(player);
			tick(ring, 1);
		}
		tick(ring, 10);
		helper.assertTrue(ring.getX() - before.x > 0.3, "a body should push a ring away, but it moved by " + (ring.getX() - before.x));
		player.moveTo(middle.x, middle.y + 3.0, middle.z);
		ring.hurt(level.damageSources().drown(), 1.0F);
		helper.assertTrue(ring.burstTicks() == 0, "water should not burst a ring");
		helper.assertTrue(player.startRiding(ring), "a player should fit into a ring");
		ring.positionRider(player);
		helper.assertFalse(player.isEyeInFluid(FluidTags.WATER), "the head should stay above the water");
		Arrow arrow = new Arrow(level, middle.x, middle.y + 2.0, middle.z, new ItemStack(Items.ARROW), null);
		ring.hurt(level.damageSources().arrow(arrow, null), 2.0F);
		helper.assertTrue(ring.burstTicks() > 0 && !player.isPassenger(), "an arrow should burst the ring and throw its rider off");
		helper.assertFalse(ring.hurt(level.damageSources().playerAttack(player), 1.0F), "a burst ring should not be picked up");
		tick(ring, SwimRingEntity.WHIZZING + 5);
		List<ItemStack> drops = dropped(helper, level);
		helper.assertTrue(ring.isRemoved() && (drops.isEmpty() || drops.size() == 1 && drops.get(0).is(Leisure.RUBBER_PATCH)), "only a patch may be left of a burst ring, not " + drops);
		ItemStack rubber = new ItemStack(Leisure.RUBBER_PATCH);
		ItemStack made = SeasonTests.craft(helper, level, CraftingInput.of(3, 3, List.of(rubber, new ItemStack(Items.MELON_SLICE), rubber, rubber, ItemStack.EMPTY, rubber, rubber, rubber, rubber)));
		helper.assertTrue(made.is(RingDesign.WATERMELON.item()), "rubber and a melon slice should make a watermelon ring, not " + made);
		level.getServer().getPlayerList().remove(player);
		SeasonTests.clear(helper, Blocks.GRASS_BLOCK);
	}

	private static void swimwearHelpsInTheWater(GameTestHelper helper, ServerLevel level) {
		ServerPlayer player = helper.makeMockServerPlayerInLevel();
		double usual = player.getAttributeValue(Attributes.WATER_MOVEMENT_EFFICIENCY);
		float dry = Body.hottestOf(player, 0.0F);
		float wet = Body.hottestOf(player, 1.0F);
		for (Item item : new Item[] {SeasonItems.SWIM_TRUNKS, SeasonItems.SWIMSUIT}) {
			Wardrobe.wear(player, Clothes.UNDER, new ItemStack(item));
			Swimwear.swimEasily(player);
			helper.assertTrue(player.getAttributeValue(Attributes.WATER_MOVEMENT_EFFICIENCY) > usual + 0.3, item + " should make swimming easier");
			helper.assertTrue(Body.hottestOf(player, 0.0F) < dry + 2.0F, item + " should hardly help out of the water");
			helper.assertTrue(Body.hottestOf(player, 1.0F) > wet + 3.0F, item + " should cool well when wet");
		}
		Wardrobe.wear(player, Clothes.UNDER, ItemStack.EMPTY);
		Swimwear.swimEasily(player);
		helper.assertTrue(player.getAttributeValue(Attributes.WATER_MOVEMENT_EFFICIENCY) == usual, "without swimwear swimming should be as before");
		ItemStack wool = new ItemStack(Items.BLUE_WOOL);
		ItemStack string = new ItemStack(Items.STRING);
		ItemStack trunks = SeasonTests.craft(helper, level, CraftingInput.of(3, 2, List.of(string, wool, string, wool, ItemStack.EMPTY, wool)));
		helper.assertTrue(trunks.is(SeasonItems.SWIM_TRUNKS), "two threads and three wool should make trunks, not " + trunks);
		ItemStack dyed = SeasonTests.craft(helper, level, CraftingInput.of(2, 1, List.of(trunks, new ItemStack(Items.YELLOW_DYE))));
		helper.assertTrue(dyed.is(SeasonItems.SWIM_TRUNKS) && dyed.has(DataComponents.DYED_COLOR), "trunks should take a dye");
		level.getServer().getPlayerList().remove(player);
	}

	/** Two posts with room for a hammock that is this long. Returns the first block between them. */
	private static BlockPos posts(GameTestHelper helper, int length, Block post) {
		SeasonTests.clear(helper, Blocks.GRASS_BLOCK);
		helper.setBlock(new BlockPos(1, 2, 3), post);
		helper.setBlock(new BlockPos(2 + length, 2, 3), post);
		return new BlockPos(2, 2, 3);
	}

	/** Uses a hammock on the side of the first post. */
	private static void hang(GameTestHelper helper, ServerPlayer player, ItemStack hammock) {
		BlockPos post = helper.absolutePos(new BlockPos(1, 2, 3));
		player.setPos(Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(3, 2, 1))));
		player.setItemInHand(InteractionHand.MAIN_HAND, hammock);
		hammock.useOn(new UseOnContext(player, InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(post).add(0.5, 0.0, 0.0), Direction.EAST, post, false)));
	}

	/** Everything that lies around, which is taken away. */
	private static List<ItemStack> dropped(GameTestHelper helper, ServerLevel level) {
		List<ItemEntity> found = level.getEntitiesOfClass(ItemEntity.class, new AABB(helper.absolutePos(new BlockPos(3, 3, 3))).inflate(6.0));
		List<ItemStack> stacks = found.stream().map(ItemEntity::getItem).toList();
		found.forEach(ItemEntity::discard);
		return stacks;
	}

	private static void expectOneHammock(GameTestHelper helper, ServerLevel level, String when) {
		List<ItemStack> drops = dropped(helper, level);
		helper.assertTrue(drops.size() == 1 && drops.get(0).is(Leisure.HAMMOCK_ITEM) && drops.get(0).getCount() == 1, when + " one hammock should drop, not " + drops + ", and there is still "
				+ List.of(2, 3, 4).stream().map(x -> helper.getBlockState(new BlockPos(x, 2, 3))).toList());
		helper.assertTrue((DyedItemColor.getOrDefault(drops.get(0), 0) & 0xFFFFFF) == BLUE, when + " a hammock should keep its colour");
		for (int x = 2; x <= 4; x++) {
			helper.assertFalse(helper.getBlockState(new BlockPos(x, 2, 3)).is(Leisure.HAMMOCK), when + " nothing should be left of the hammock");
		}
	}

	private static void hammocksHangBetweenPosts(GameTestHelper helper, ServerLevel level) {
		ServerPlayer player = helper.makeMockServerPlayerInLevel();
		player.setGameMode(GameType.SURVIVAL);
		ItemStack blue = new ItemStack(Leisure.HAMMOCK_ITEM, 2);
		blue.set(DataComponents.DYED_COLOR, new DyedItemColor(BLUE, true));
		dropped(helper, level);
		for (int length : new int[] {1, 4}) {
			BlockPos first = posts(helper, length, Blocks.OAK_LOG);
			hang(helper, player, blue);
			SeasonTests.expect(helper, first, Blocks.AIR);
		}
		posts(helper, 3, Blocks.OAK_LOG);
		helper.setBlock(new BlockPos(5, 2, 3), Blocks.AIR);
		hang(helper, player, blue);
		helper.assertTrue(blue.getCount() == 2, "a hammock that does not fit should stay in the hand");
		for (int part = 0; part < 3; part++) {
			BlockPos first = posts(helper, 3, part == 0 ? Blocks.OAK_FENCE : part == 1 ? Blocks.OAK_LOG : Blocks.COBBLESTONE_WALL);
			ItemStack one = blue.copyWithCount(1);
			hang(helper, player, one);
			helper.assertTrue(one.isEmpty(), "hanging up a hammock should use it up");
			for (int i = 0; i < 3; i++) {
				SeasonTests.expect(helper, first.offset(i, 0, 0), Leisure.HAMMOCK);
			}
			player.gameMode.destroyBlock(helper.absolutePos(first.offset(part, 0, 0)));
			expectOneHammock(helper, level, "Broken at part " + part);
		}
		for (int post : new int[] {1, 4}) {
			posts(helper, 2, Blocks.OAK_LOG);
			hang(helper, player, blue.copyWithCount(1));
			SeasonTests.expect(helper, new BlockPos(3, 2, 3), Leisure.HAMMOCK);
			level.setBlockAndUpdate(helper.absolutePos(new BlockPos(post, 2, 3)), Blocks.AIR.defaultBlockState());
			expectOneHammock(helper, level, "Without post " + post);
		}
		level.getServer().getPlayerList().remove(player);
	}

	/** Lets somebody lie in the hammock for some ticks. */
	private static void lie(GameTestHelper helper, ServerLevel level, ServerPlayer player, BlockPos part, int ticks) {
		BlockPos pos = helper.absolutePos(part);
		level.getBlockState(pos).useWithoutItem(level, player, new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false));
		Entity seat = player.getVehicle();
		helper.assertTrue(seat instanceof HammockSeat, "a click should lay the player into the hammock");
		for (int i = 0; i < ticks && player.getVehicle() == seat; i++) {
			seat.tickCount++;
			seat.tick();
		}
	}

	private static void napsTakeTheHeatAway(GameTestHelper helper, ServerLevel level) {
		long before = level.getDayTime();
		ServerPlayer player = helper.makeMockServerPlayerInLevel();
		player.setGameMode(GameType.SURVIVAL);
		BlockPos first = posts(helper, 3, Blocks.OAK_LOG);
		hang(helper, player, new ItemStack(Leisure.HAMMOCK_ITEM));
		long noon = before - Math.floorMod(before, 24000L) + 24000L + 6000L;
		level.setDayTime(noon);
		SeasonData data = SeasonData.get(level);
		data.advance(noon, 8.0);
		Body.set(player, 0.9F, 1.0F);

		ServerPlayer awake = helper.makeMockServerPlayerInLevel();
		awake.setGameMode(GameType.SURVIVAL);
		lie(helper, level, player, first.east(), 130);
		helper.assertTrue(level.getDayTime() == noon && player.isPassenger(), "time should wait while others are awake");
		level.getServer().getPlayerList().remove(awake);
		Entity seat = player.getVehicle();
		for (int i = 0; i < 20 && player.isPassenger(); i++) {
			seat.tickCount++;
			seat.tick();
		}
		helper.assertTrue(level.getDayTime() == noon + 4000L, "a nap at noon should last until late afternoon, but it is " + Math.floorMod(level.getDayTime(), 24000L));
		helper.assertTrue(!player.isPassenger() && Body.swelter(player) == 0.0F && Body.water(player) > 0.8F, "the heat should be gone after a nap");
		helper.assertTrue(data.advance(level.getDayTime(), 8.0) == 4000L, "the year should move on by the length of the nap");

		level.setDayTime(noon + 12000L);
		for (int i = 0; i < 40; i++) {
			level.updateSkyBrightness();
		}
		lie(helper, level, player, first, 60);
		helper.assertTrue(player.isSleeping(), "at night the hammock should be slept in");
		helper.assertTrue(player.getRespawnPosition() == null, "a hammock should not become the place to come back to");
		player.stopSleeping();
		level.setDayTime(before);
		level.updateSkyBrightness();
		level.getServer().getPlayerList().remove(player);
		SeasonTests.clear(helper, Blocks.GRASS_BLOCK);
	}

	/** A pool two blocks deep with a stone rim. */
	private static Vec3 pool(GameTestHelper helper) {
		SeasonTests.clear(helper, Blocks.STONE);
		for (int x = 0; x < 8; x++) {
			for (int z = 0; z < 8; z++) {
				boolean rim = x == 0 || z == 0 || x == 7 || z == 7;
				for (int y = 2; y <= 3; y++) {
					helper.setBlock(new BlockPos(x, y, z), rim ? Blocks.STONE : Blocks.WATER);
				}
			}
		}
		return Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(3, 3, 3)));
	}

	private static void cannonballsMakeWaves(GameTestHelper helper, ServerLevel level) {
		Vec3 middle = pool(helper);
		double surface = Splashes.surfaceAt(level, middle.x, middle.y - 0.5, middle.z);
		helper.assertTrue(Math.abs(surface - middle.y - 0.889) < 0.01, "the water should stand at " + middle.y + " and 8/9 but stands at " + surface);
		helper.assertTrue(Double.isNaN(Splashes.surfaceAt(level, middle.x, middle.y + 3.0, middle.z)), "there is no water in the air");
		Boat boat = new Boat(level, middle.x + 2.0, surface, middle.z);
		level.addFreshEntity(boat);
		ServerPlayer player = helper.makeMockServerPlayerInLevel();
		player.setGameMode(GameType.SURVIVAL);
		helper.assertTrue(jump(player, boat, middle, 6.0F, false) < 0.01, "an ordinary jump should not rock a boat");
		level.getServer().getPlayerList().remove(player);
		// Somebody else, because everybody rests a second between two splashes.
		player = helper.makeMockServerPlayerInLevel();
		player.setGameMode(GameType.SURVIVAL);
		double pushed = jump(player, boat, middle, 6.0F, true);
		helper.assertTrue(pushed > 0.05, "a cannonball should push the boat away, but it moves by " + pushed);
		helper.assertTrue(jump(player, boat, middle, 6.0F, true) < 0.01, "who bobs up and down should splash only once");

		Body.set(player, 0.8F, 1.0F);
		Splashes.splash(level, boat, new Vec3(player.getX(), surface, player.getZ()), 1.5F, true);
		helper.assertTrue(Body.swelter(player) < 0.75F, "a wave should cool those who stand beside it");
		boat.discard();
		level.getServer().getPlayerList().remove(player);
		SeasonTests.clear(helper, Blocks.GRASS_BLOCK);
	}

	/** How fast the boat floats away after the player has fallen into the water. */
	private static double jump(ServerPlayer player, Boat boat, Vec3 water, float from, boolean curled) {
		boat.setDeltaMovement(Vec3.ZERO);
		player.setShiftKeyDown(false);
		player.setPos(water.add(0.0, 4.0, 0.0));
		player.doTick();
		player.setPos(water.add(0.0, 1.3, 0.0));
		player.setShiftKeyDown(curled);
		player.fallDistance = from;
		// More than a block at once, which is when the game forgets how high the fall was.
		player.move(MoverType.PLAYER, new Vec3(0.0, -1.2, 0.0));
		player.doTick();
		player.setShiftKeyDown(false);
		return boat.getDeltaMovement().horizontalDistance();
	}
}
