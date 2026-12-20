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
	private static final String[] CROWD = {"villager", "creeper", "husk", "iron_golem", "skeleton", "llama"};

	private SnowScenes() {
	}

	static List<Extra> all() {
		return List.of(
				new Extra("56-snow-herd", 60).at(0, 4, -33, 0.0F, 34.0F).withShaders().start(stage -> {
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
					line(stage, HERD, -29, 150);
				}).everyTick((client, step) -> cover(client, 1.0F)),
				new Extra("56-snow-herd-begins", 40).at(0, 4, -33, 0.0F, 34.0F).everyTick((client, step) -> cover(client, 0.25F)),
				new Extra("56-snow-herd-half", 40).at(0, 4, -33, 0.0F, 34.0F).everyTick((client, step) -> cover(client, 0.5F)),
				new Extra("56-snow-crowd", 60).at(0, 4, -33, 0.0F, 30.0F).withShaders().start(stage -> {
					stage.command("tp @e[tag=snowy] 0 -200 0");
					line(stage, CROWD, -29, 200);
				}).everyTick((client, step) -> cover(client, 1.0F)),
				new Extra("56-snow-player", 40).at(0, 2, -34, 180.0F, 8.0F).withShaders().posing().start(stage -> {
					stage.command("tp @e[tag=snowy] 0 -200 0");
					stage.player().getInventory().clearContent();
					stage.player().setGameMode(GameType.CREATIVE);
				}).everyTick((client, step) -> cover(client, 1.0F)),
				new Extra("56-snow-player-from-behind", 40).at(0, 2, -34, 180.0F, 42.0F).withShaders().fromBehind()
						.start(stage -> stage.player().setGameMode(GameType.CREATIVE)).everyTick((client, step) -> cover(client, 1.0F)));
	}

	private static void line(Stage stage, String[] kinds, int z, int turn) {
		for (int i = 0; i < kinds.length; i++) {
			BlockPos pos = stage.at(-5 + i * 2, 2, z);
			stage.command("summon minecraft:%s %d %d %d {Tags:[\"snowy\"],NoAI:1b,Silent:1b,PersistenceRequired:1b,Rotation:[%df,0f]}"
					.formatted(kinds[i], pos.getX(), pos.getY(), pos.getZ(), turn));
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
