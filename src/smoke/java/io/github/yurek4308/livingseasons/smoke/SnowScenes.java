package io.github.yurek4308.livingseasons.smoke;

import io.github.yurek4308.livingseasons.Snow;
import io.github.yurek4308.livingseasons.client.SnowCover;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.BushBlock;
import net.minecraft.world.level.block.Blocks;

import java.util.List;

/** Everybody who stands out in the snow, up close. */
final class SnowScenes {
	private static final String[] HERD = {"cow", "horse", "wolf", "chicken", "pig", "sheep"};
	private static final String[] CROWD = {"villager", "fox", "donkey", "iron_golem", "cat", "llama"};

	private SnowScenes() {
	}

	static List<Extra> all() {
		return List.of(
				new Extra("56-snow-herd", 60).at(0, 3, -25, 180.0F, 30.0F).withShaders().start(stage -> {
					stage.year(3.3F);
					stage.command("time set 6500");
					stage.command("season weather clear");
					for (int x = -14; x <= 14; x++) {
						for (int z = -42; z <= -20; z++) {
							BlockPos ground = stage.at(x, 1, z);
							if (stage.level().getBlockState(ground).getBlock() instanceof BushBlock) {
								stage.level().setBlockAndUpdate(ground, Blocks.AIR.defaultBlockState());
							}
							Snow.add(stage.level(), ground.getX(), ground.getZ(), 3, 8, false);
						}
					}
					line(stage, HERD, -29, 330);
				}).everyTick((client, step) -> cover(client, 1.0F)),
				new Extra("56-snow-herd-begins", 40).at(0, 3, -25, 180.0F, 30.0F).everyTick((client, step) -> cover(client, 0.25F)),
				new Extra("56-snow-herd-half", 40).at(0, 3, -25, 180.0F, 30.0F).everyTick((client, step) -> cover(client, 0.5F)),
				new Extra("56-snow-crowd", 60).at(0, 4, -33, 0.0F, 30.0F).withShaders().start(stage -> {
					stage.command("tp @e[tag=snowy] 0 -200 0");
					line(stage, CROWD, -29, 200);
				}).everyTick((client, step) -> cover(client, 1.0F)),
				new Extra("56-snow-player", 40).at(0, 2, -34, 20.0F, 8.0F).withShaders().posing().start(stage -> {
					stage.command("tp @e[tag=snowy] 0 -200 0");
					stage.player().getInventory().clearContent();
					stage.player().setGameMode(GameType.CREATIVE);
				}).everyTick((client, step) -> cover(client, 1.0F)),
				new Extra("56-snow-player-from-behind", 40).at(0, 2, -34, 20.0F, 24.0F).withShaders().fromBehind()
						.start(stage -> stage.player().setGameMode(GameType.CREATIVE)).everyTick((client, step) -> cover(client, 1.0F)),
				// Melted snow leaves the coat wet and dark; in a hard frost wet fur turns to rime, and wool grows icicles.
				new Extra("56-snow-wet", 40).at(0, 3, -25, 180.0F, 30.0F).withShaders().start(stage -> {
					stage.command("tp @e[tag=snowy] 0 -200 0");
					line(stage, HERD, -29, 330);
				}).everyTick((client, step) -> soak(client, 1.0F, 0.0F)),
				new Extra("56-snow-rime", 40).at(0, 3, -25, 180.0F, 30.0F).withShaders().everyTick((client, step) -> soak(client, 0.0F, 1.0F)),
				// Brushed patches, the same seed every time.
				new Extra("56-snow-brushed", 40).at(0, 3, -25, 180.0F, 30.0F).everyTick((client, step) -> {
					cover(client, 1.0F);
					if (step == 20) {
						for (Entity entity : client.level.entitiesForRendering()) {
							if (entity instanceof LivingEntity) {
								SnowCover.brushForPictures(entity, 3);
							}
						}
					}
				}),
				// A boat, two minecarts, one with a chest, and a few things lying in the snow, with snow along all their upper edges.
				new Extra("56-snow-things", 60).at(0, 3, -25, 180.0F, 34.0F).withShaders().start(stage -> {
					stage.command("tp @e[tag=snowy] 0 -200 0");
					BlockPos boat = stage.at(-3, 2, -29);
					stage.command("summon minecraft:oak_boat %d %d %d {Tags:[\"snowy\"],Rotation:[30f,0f]}".formatted(boat.getX(), boat.getY(), boat.getZ()));
					for (int i = 0; i < 2; i++) {
						BlockPos cart = stage.at(2 + i * 2, 2, -29);
						stage.level().setBlockAndUpdate(cart, Blocks.RAIL.defaultBlockState());
						stage.command("summon minecraft:%s %d %d %d {Tags:[\"snowy\"]}".formatted(i == 0 ? "minecart" : "chest_minecart", cart.getX(), cart.getY(), cart.getZ()));
					}
					String[] things = {"apple", "iron_sword", "oak_log", "bone", "bread", "lantern"};
					for (int i = 0; i < things.length; i++) {
						BlockPos item = stage.at(-2 + i, 2, -26);
						stage.command("summon minecraft:item %d %d %d {Tags:[\"snowy\"],Item:{id:\"minecraft:%s\",count:1},PickupDelay:32767,Age:-32768}"
								.formatted(item.getX(), item.getY(), item.getZ(), things[i]));
					}
				}).everyTick((client, step) -> {
					for (Entity entity : client.level.entitiesForRendering()) {
						SnowCover.bury(entity, 1.0F);
					}
				}),
				// The same, up close, half as much snow: only the rims and edges are white yet.
				new Extra("56-snow-things-close", 40).at(0, 3, -24, 180.0F, 50.0F).withShaders().everyTick((client, step) -> {
					for (Entity entity : client.level.entitiesForRendering()) {
						SnowCover.bury(entity, 0.45F);
					}
				}),
				new Extra("56-snow-things-close-full", 40).at(0, 3, -24, 180.0F, 50.0F).everyTick((client, step) -> {
					for (Entity entity : client.level.entitiesForRendering()) {
						SnowCover.bury(entity, 1.0F);
					}
				}),
				// Breath on a cold morning, out of every mouth the way the head is turned.
				new Extra("56-breath", 50).at(0, 3, -24, 180.0F, 18.0F).withShaders().start(stage -> {
					stage.command("tp @e[tag=snowy] 0 -200 0");
					stage.command("time set 23500");
					line(stage, HERD, -29, 330);
				}).everyTick((client, step) -> cover(client, 0.3F)));
	}

	private static void line(Stage stage, String[] kinds, int z, int turn) {
		for (int i = 0; i < kinds.length; i++) {
			BlockPos pos = stage.at(-5 + i * 2, 2, z);
			stage.command("summon minecraft:%s %d %d %d {Tags:[\"snowy\"],NoAI:1b,Silent:1b,PersistenceRequired:1b,Rotation:[%df,0f]}"
					.formatted(kinds[i], pos.getX(), pos.getY(), pos.getZ(), turn));
		}
	}

	private static void soak(Minecraft client, float wet, float frost) {
		for (Entity entity : client.level.entitiesForRendering()) {
			if (entity instanceof LivingEntity) {
				SnowCover.bury(entity, 0.0F);
				SnowCover.soak(entity, wet, frost);
			}
		}
	}

	private static void cover(Minecraft client, float amount) {
		for (Entity entity : client.level.entitiesForRendering()) {
			if (entity instanceof LivingEntity) {
				SnowCover.bury(entity, amount);
			}
		}
	}
}
