package io.github.yurek4308.livingseasons.smoke;

import io.github.yurek4308.livingseasons.Clothes;
import io.github.yurek4308.livingseasons.Leisure;
import io.github.yurek4308.livingseasons.RingDesign;
import io.github.yurek4308.livingseasons.SeasonItems;
import io.github.yurek4308.livingseasons.Splashes;
import io.github.yurek4308.livingseasons.SwimRingEntity;
import io.github.yurek4308.livingseasons.Wardrobe;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.DyedItemColor;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.BushBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/** Pictures of bathing and resting. */
final class LeisureScenes {
	private static final float SUMMER = 1.4F;
	/** The client needs a moment to come to rest before anything quick happens. */
	private static final int READY = 40;

	private LeisureScenes() {
	}

	static List<Extra> all() {
		List<Extra> scenes = new ArrayList<>();
		scenes.add(new Extra("51-leisure", 60).at(0, 4, -4, 180, 25).noPhoto().start(stage -> {
			stage.command("season weather clear");
			stage.year(SUMMER);
			stage.level().setDayTime(5000L);
		}));
		scenes.add(splash("51-splash-a", 1.0F, 6));
		scenes.add(splash("51-splash-b", 1.0F, 12));
		scenes.add(splash("51-splash-c", 1.0F, 24));
		scenes.add(splash("51-splash-ball-a", 2.2F, 8).withShaders());
		scenes.add(splash("51-splash-ball-b", 2.2F, 16).withShaders());
		scenes.add(splash("51-splash-ball-c", 2.2F, 32));
		scenes.add(splash("51-splash-small", 0.45F, 6));
		scenes.add(jump("51-splash-curl", 14, 15).posing());
		scenes.add(jump("51-splash-jump-a", 10, 24).fromBehind().withShaders());
		scenes.add(jump("51-splash-jump-b", 10, 34).fromBehind());
		scenes.add(new Extra("51-hammock", 60).at(-8, 3, -12, 0, 16).start(LeisureScenes::grove).withShaders());
		scenes.add(lying("51-hammock-side", 0.0F, 28.0F, 60).fromBehind());
		scenes.add(lying("51-hammock-other-side", 180.0F, 12.0F, 60).fromBehind());
		scenes.add(lying("51-hammock-front", -90.0F, -22.0F, 60).posing());
		scenes.add(lying("51-hammock-first", -80.0F, -5.0F, 60).withGui());
		scenes.add(dressed("51-swim-trunks", SeasonItems.SWIM_TRUNKS, -1));
		scenes.add(dressed("51-swimsuit", SeasonItems.SWIMSUIT, -1));
		scenes.add(dressed("51-swim-trunks-dyed", SeasonItems.SWIM_TRUNKS, 0xF2B632));
		scenes.add(riding("51-ring-side", 1, 100.0F, 24.0F).fromBehind().withShaders());
		scenes.add(riding("51-ring-front", 2, 190.0F, 12.0F).posing());
		scenes.add(riding("51-ring-first", 0, 190.0F, 38.0F));
		scenes.add(new Extra("51-rings", 60).at(0, 3, -9, 180, 35).start(stage -> {
			for (int i = 0; i < 5; i++) {
				ring(stage, i, i - 2.0 + 0.5 * (i - 2), i % 2 == 0 ? -12.0 : -13.2);
			}
		}).withShaders());
		scenes.add(new Extra("51-hammock-asleep", 75).start(stage -> {
			stage.level().setDayTime(13500L);
			lie(stage, 0.0F, 28.0F);
		}).fromBehind());
		scenes.add(new Extra("51-leisure-end", 10).noPhoto().start(stage -> {
			stage.player().stopSleeping();
			stage.level().setDayTime(5000L);
		}));
		return scenes;
	}

	/** A splash in the river as seen from the bank, some ticks after it began. */
	private static Extra splash(String name, float size, int after) {
		Stage[] here = new Stage[1];
		return new Extra(name, READY + after).at(0, 4, -6, 180, 30).start(stage -> here[0] = stage).everyTick((client, step) -> {
			if (step == READY) {
				client.getSingleplayerServer().execute(() -> {
					BlockPos water = here[0].at(0, 0, -13);
					Splashes.splash(here[0].level(), here[0].player(), new Vec3(water.getX() + 0.5, water.getY() + 0.889, water.getZ() + 0.5), size, size > 1.5F);
				});
			}
		});
	}

	/** A real jump into the river, curled up like a cannonball. */
	private static Extra jump(String name, int from, int ticks) {
		return new Extra(name, ticks).at(0, from, -14, 200, 30).start(stage -> stage.player().setGameMode(GameType.SURVIVAL))
				.everyTick((client, step) -> client.options.keyShift.setDown(true)).check(client -> client.options.keyShift.setDown(false));
	}

	/** Four small trees in a row with three hammocks between them, and a short one between fences. */
	private static void grove(Stage stage) {
		// Spectators may not hang anything up.
		stage.player().setGameMode(GameType.SURVIVAL);
		// Flowers would stand between the camera and whoever lies in a hammock.
		for (BlockPos pos : BlockPos.betweenClosed(stage.at(-17, 1, -12), stage.at(0, 2, -1))) {
			if (stage.level().getBlockState(pos).getBlock() instanceof BushBlock) {
				stage.level().setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
			}
		}
		for (int i = 0; i < 4; i++) {
			BlockPos foot = stage.at(-14 + i * 4, 1, -5);
			for (int y = 0; y < 5; y++) {
				stage.level().setBlockAndUpdate(foot.above(y), (i % 2 == 0 ? Blocks.OAK_LOG : Blocks.BIRCH_LOG).defaultBlockState());
			}
			for (BlockPos pos : BlockPos.betweenClosed(foot.offset(-1, 4, -1), foot.offset(1, 6, 1))) {
				if (stage.level().isEmptyBlock(pos) && (pos.getY() < foot.getY() + 6 || pos.getX() == foot.getX() || pos.getZ() == foot.getZ())) {
					stage.level().setBlockAndUpdate(pos, (i % 2 == 0 ? Blocks.OAK_LEAVES : Blocks.BIRCH_LEAVES).defaultBlockState().setValue(LeavesBlock.PERSISTENT, true));
				}
			}
		}
		for (int i = 0; i < 3; i++) {
			hang(stage, stage.at(-14 + i * 4, 1, -5), new int[] {-1, 0x3C6FC4, 0x5FA04A}[i]);
		}
		stage.level().setBlockAndUpdate(stage.at(-8, 1, -8), Blocks.OAK_FENCE.defaultBlockState());
		stage.level().setBlockAndUpdate(stage.at(-5, 1, -8), Blocks.OAK_FENCE.defaultBlockState());
		hang(stage, stage.at(-8, 1, -8), 0xD86A9A);
		stage.player().setGameMode(GameType.SPECTATOR);
	}

	private static void hang(Stage stage, BlockPos post, int color) {
		ItemStack hammock = new ItemStack(Leisure.HAMMOCK_ITEM);
		if (color >= 0) {
			hammock.set(DataComponents.DYED_COLOR, new DyedItemColor(color, true));
		}
		hammock.useOn(new UseOnContext(stage.level(), stage.player(), InteractionHand.MAIN_HAND, hammock,
				new BlockHitResult(Vec3.atCenterOf(post).add(0.5, 0.0, 0.0), Direction.EAST, post, false)));
	}

	/** The player lies in the second hammock and looks this way. */
	private static Extra lying(String name, float yaw, float pitch, int ticks) {
		return new Extra(name, ticks).start(stage -> lie(stage, yaw, pitch));
	}

	private static void lie(Stage stage, float yaw, float pitch) {
		BlockPos hammock = stage.at(-8, 1, -5);
		ServerPlayer player = stage.player();
		player.setGameMode(GameType.SURVIVAL);
		player.teleportTo(stage.level(), hammock.getX() + 0.5, hammock.getY() + 1.0, hammock.getZ() + 0.5, yaw, pitch);
		stage.level().getBlockState(hammock).useWithoutItem(stage.level(), player, new BlockHitResult(Vec3.atCenterOf(hammock), Direction.UP, hammock, false));
	}

	/** The player on the bank, in nothing but this. */
	private static Extra dressed(String name, Item suit, int color) {
		return new Extra(name, 50).at(0, 1, -8, 160, 8).posing().start(stage -> {
			stage.player().setGameMode(GameType.SURVIVAL);
			stage.level().setDayTime(5000L);
			ItemStack worn = new ItemStack(suit);
			if (color >= 0) {
				worn.set(DataComponents.DYED_COLOR, new DyedItemColor(color, true));
			}
			Wardrobe.wear(stage.player(), Clothes.UNDER, worn);
		});
	}

	private static SwimRingEntity ring(Stage stage, int design, double x, double z) {
		stage.level().getEntitiesOfClass(SwimRingEntity.class, new AABB(stage.at(0, 0, -14)).inflate(design == 0 ? 20.0 : 0.0)).forEach(Entity::discard);
		SwimRingEntity ring = new SwimRingEntity(Leisure.SWIM_RING, stage.level());
		ring.setDesign(RingDesign.values()[design]);
		BlockPos river = stage.at(0, 0, 0);
		ring.setPos(river.getX() + 0.5 + x, river.getY() + 0.8, river.getZ() + 0.5 + z);
		ring.setYRot(190.0F);
		stage.level().addFreshEntity(ring);
		return ring;
	}

	/** The player floats on the river and looks this way. */
	private static Extra riding(String name, int design, float yaw, float pitch) {
		return new Extra(name, 60).start(stage -> {
			stage.player().setGameMode(GameType.SURVIVAL);
			Wardrobe.wear(stage.player(), Clothes.UNDER, new ItemStack(SeasonItems.SWIM_TRUNKS));
			BlockPos river = stage.at(0, 0, -14);
			stage.player().teleportTo(stage.level(), river.getX() + 0.5, river.getY() + 1.0, river.getZ() + 0.5, yaw, pitch);
			stage.player().startRiding(ring(stage, design, 0.0, -14.0), true);
		});
	}
}
