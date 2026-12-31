package io.github.yurek4308.livingseasons.smoke;

import io.github.yurek4308.livingseasons.DayLength;
import io.github.yurek4308.livingseasons.LivingSeasons;
import io.github.yurek4308.livingseasons.Mosquitoes;
import io.github.yurek4308.livingseasons.NestBlock;
import io.github.yurek4308.livingseasons.WildLife;
import io.github.yurek4308.livingseasons.client.Flocks;
import io.github.yurek4308.livingseasons.client.WildLifeClient;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.BushBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;

import java.util.List;

import static io.github.yurek4308.livingseasons.smoke.OutdoorScenes.calm;
import static io.github.yurek4308.livingseasons.smoke.OutdoorScenes.set;

/** 1.13: cranes overhead, a nest with eggs, young in spring, white hares and foxes, a bear, a bear asleep in its den, and midges. */
final class WildScenes {
	private WildScenes() {
	}

	static List<Extra> all() {
		return List.of(
				new Extra("66-cranes", 70).at(0, 2, -24, 180.0F, -55.0F).withShaders().start(stage -> {
					calm(stage, 2.5F, 5000);
					away(stage);
				}).everyTick((client, step) -> {
					if (step == 2) {
						Flocks.sendOverhead(client.player.getEyePosition(), 2.5F, client.level.getGameTime(), client.level.getRandom());
					}
					if (step == 60) {
						LivingSeasons.LOGGER.info("SMOKE cranes: {} flocks in the sky; the sun is up {} of a summer day and {} of a winter one",
								Flocks.flying(), DayLength.daylight(1.5F), DayLength.daylight(3.5F));
					}
				}),
				new Extra("66-nest", 60).at(0, 6, -26, 180.0F, 45.0F).start(stage -> {
					calm(stage, 0.6F, 6000);
					away(stage);
					BlockPos root = ground(stage, 0, -30);
					for (int y = 0; y < 3; y++) {
						set(stage, root.above(y), Blocks.OAK_LOG.defaultBlockState());
					}
					for (int x = -1; x <= 1; x++) {
						for (int z = -1; z <= 1; z++) {
							set(stage, root.offset(x, 3, z), Blocks.OAK_LEAVES.defaultBlockState().setValue(LeavesBlock.DISTANCE, 1));
							set(stage, root.offset(x, 4, z), Blocks.AIR.defaultBlockState());
						}
					}
					set(stage, root.above(4), WildLife.NEST.defaultBlockState().setValue(NestBlock.EGGS, 3));
				}),
				new Extra("66-spring-young", 60).at(0, 2, -22, 180.0F, 12.0F).withShaders().start(stage -> {
					calm(stage, 0.6F, 6000);
					away(stage);
					summon(stage, "cow", 2, -29, "");
					summon(stage, "cow", 3, -31, "Age:-24000,");
					summon(stage, "sheep", -2, -28, "");
					summon(stage, "sheep", -1, -29, "Age:-24000,");
					summon(stage, "pig", -4, -31, "");
					summon(stage, "pig", -3, -30, "Age:-24000,");
					summon(stage, "chicken", 0, -27, "Age:-24000,");
				}),
				new Extra("66-winter-coats", 80).at(0, 2, -22, 180.0F, 14.0F).withShaders().start(stage -> {
					calm(stage, 3.45F, 6000);
					away(stage);
					summon(stage, "rabbit", -1, -28, "RabbitType:1,");
					summon(stage, "rabbit", 1, -27, "RabbitType:1,");
					summon(stage, "fox", 2, -30, "Type:\"snow\",");
				}),
				new Extra("66-bear", 60).at(0, 2, -22, 180.0F, 10.0F).withShaders().start(stage -> {
					calm(stage, 1.5F, 6000);
					away(stage);
					summon(stage, "livingseasons:brown_bear", 0, -29, "Rotation:[150f,0f],");
					summon(stage, "livingseasons:brown_bear", 2, -28, "Age:-24000,Rotation:[120f,0f],");
				}),
				new Extra("66-bear-den", 80).at(0, 2, -23, 180.0F, 16.0F).withShaders().start(stage -> {
					calm(stage, 3.45F, 6000);
					away(stage);
					summon(stage, "livingseasons:brown_bear", 0, -28, "Hibernating:1b,Rotation:[160f,0f],");
				}),
				new Extra("66-midges", 80).at(0, 2, -23, 180.0F, 10.0F).start(stage -> {
					calm(stage, 1.5F, 13200);
					away(stage);
					// A pond in front of the camera.
					for (int x = -4; x <= 4; x++) {
						for (int z = -30; z <= -25; z++) {
							BlockPos top = ground(stage, x, z);
							set(stage, top.below(), Blocks.WATER.defaultBlockState());
						}
					}
				}).check(client -> LivingSeasons.LOGGER.info("SMOKE midges: swarm {} on the client, {} on the server", WildLifeClient.swarm(),
						client.getSingleplayerServer().submit(() -> Mosquitoes.swarm(client.getSingleplayerServer().overworld(),
								client.player.blockPosition())).join())));
	}

	/** The top of the ground here, with any grass or flowers on it taken away. */
	private static BlockPos ground(Stage stage, int x, int z) {
		ServerLevel level = stage.level();
		BlockPos top = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, stage.at(x, 0, z));
		BlockState there = level.getBlockState(top);
		if (there.getBlock() instanceof BushBlock || there.is(Blocks.SNOW)) {
			set(stage, top, Blocks.AIR.defaultBlockState());
		}
		return top;
	}

	private static void summon(Stage stage, String type, int x, int z, String more) {
		BlockPos at = ground(stage, x, z);
		stage.command("summon %s %d %d %d {%sTags:[\"outdoor\"],NoAI:1b,PersistenceRequired:1b}".formatted(type.contains(":") ? type : "minecraft:" + type,
				at.getX(), at.getY(), at.getZ(), more));
	}

	/** The animals of the valley wander off somewhere else for the picture, and the line of the fishing scene is reeled in. */
	private static void away(Stage stage) {
		BlockPos here = stage.at(0, 1, -28);
		BlockPos away = stage.at(70, 6, -27);
		stage.command("execute positioned %d %d %d run tp @e[type=!minecraft:player,type=!minecraft:villager,distance=..40] %d %d %d".formatted(here.getX(),
				here.getY(), here.getZ(), away.getX(), away.getY(), away.getZ()));
		stage.command("kill @e[type=minecraft:fishing_bobber]");
	}
}
