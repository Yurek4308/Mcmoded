package io.github.yurek4308.livingseasons.test;

import io.github.yurek4308.livingseasons.BirchSap;
import io.github.yurek4308.livingseasons.LivingSeasons;
import io.github.yurek4308.livingseasons.SapTapBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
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
}
