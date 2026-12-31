package io.github.yurek4308.livingseasons.smoke;

import io.github.yurek4308.livingseasons.Climate;
import io.github.yurek4308.livingseasons.DryingRackBlock;
import io.github.yurek4308.livingseasons.FireplaceBlock;
import io.github.yurek4308.livingseasons.Homestead;
import io.github.yurek4308.livingseasons.LivingSeasons;
import io.github.yurek4308.livingseasons.Rooms;
import io.github.yurek4308.livingseasons.SaunaStoveBlock;
import io.github.yurek4308.livingseasons.TileStoveBlock;
import io.github.yurek4308.livingseasons.client.HomesteadClient;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.BushBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;

import java.util.List;

import static io.github.yurek4308.livingseasons.smoke.OutdoorScenes.calm;
import static io.github.yurek4308.livingseasons.smoke.OutdoorScenes.set;

/** 1.14: a tiled stove, a bath house in steam, a drying rack, snow glare, and the view through snow goggles with snow on them. */
final class HomesteadScenes {
	private HomesteadScenes() {
	}

	static List<Extra> all() {
		return List.of(
				new Extra("67-tile-stove", 60).at(0, 1, -29, 0.0F, 8.0F).withShaders().start(stage -> {
					calm(stage, 3.45F, 13000);
					room(stage, Blocks.SPRUCE_PLANKS.defaultBlockState());
					set(stage, stage.at(0, 1, -25), Homestead.TILE_STOVE.defaultBlockState().setValue(FireplaceBlock.FACING, Direction.NORTH)
							.setValue(FireplaceBlock.FUEL, 10).setValue(FireplaceBlock.LIT, true).setValue(TileStoveBlock.WARMTH, 8));
					set(stage, stage.at(0, 2, -25), Homestead.TILE_STOVE.defaultBlockState().setValue(FireplaceBlock.FACING, Direction.NORTH));
				}),
				new Extra("67-sauna", 80).at(0, 1, -29, 0.0F, 10.0F).start(stage -> {
					calm(stage, 3.45F, 13000);
					room(stage, Blocks.SPRUCE_PLANKS.defaultBlockState());
					BlockPos stove = stage.at(0, 1, -25);
					set(stage, stove, Homestead.SAUNA_STOVE.defaultBlockState().setValue(FireplaceBlock.FACING, Direction.NORTH)
							.setValue(FireplaceBlock.FUEL, 10).setValue(FireplaceBlock.LIT, true));
					SaunaStoveBlock.steam(stage.level(), stove, 2);
				}).check(client -> {
					ServerLevel server = client.getSingleplayerServer().overworld();
					BlockPos here = client.player.blockPosition();
					float[] seen = client.getSingleplayerServer().submit(() -> {
						Rooms.forget();
						return new float[] {Climate.temperature(server, here.above()), Homestead.steamingStove(server.getPlayers(p -> true).get(0)) != null ? 1.0F : 0.0F};
					}).join();
					LivingSeasons.LOGGER.info("SMOKE sauna: {} degrees in the bath house, steaming {}", seen[0], seen[1]);
				}),
				new Extra("67-drying-rack", 60).at(0, 2, -24, 180.0F, 16.0F).withShaders().start(stage -> {
					calm(stage, 2.2F, 6000);
					for (int x = -2; x <= 2; x += 2) {
						BlockPos top = ground(stage, x, -29);
						set(stage, top, Homestead.DRYING_RACK.defaultBlockState().setValue(DryingRackBlock.HANGING, x == 0 ? DryingRackBlock.Hanging.MUSHROOMS
								: DryingRackBlock.Hanging.FISH).setValue(DryingRackBlock.COUNT, 4).setValue(DryingRackBlock.DRY, x > 0));
					}
				}),
				new Extra("67-snow-glare", 50).at(0, 2, -24, 180.0F, 6.0F).withGui().start(stage -> calm(stage, 3.45F, 6000))
						.everyTick((client, step) -> {
							HomesteadClient.dazzle(0.9F);
							if (step == 40) {
								LivingSeasons.LOGGER.info("SMOKE snow glare: dazzling here {}", HomesteadClient.isDazzling(client.level, client.player.blockPosition()));
							}
						}),
				new Extra("67-goggles", 60).at(0, 2, -24, 180.0F, 6.0F).withGui().start(stage -> {
					calm(stage, 3.45F, 6000);
					stage.command("item replace entity @a armor.head with livingseasons:snow_goggles");
				}).everyTick((client, step) -> {
					HomesteadClient.dazzle(0.0F);
					HomesteadClient.snowOnGoggles(0.55F);
				}).check(client -> client.getSingleplayerServer().submit(() -> client.getSingleplayerServer().getCommands().performPrefixedCommand(
						client.getSingleplayerServer().createCommandSourceStack().withSuppressedOutput(), "item replace entity @a armor.head with air")).join()));
	}

	/** A small closed room of these walls, five by six inside, with the camera at one end. */
	private static void room(Stage stage, BlockState walls) {
		for (int x = -3; x <= 3; x++) {
			for (int z = -31; z <= -24; z++) {
				for (int y = 0; y <= 4; y++) {
					boolean shell = x == -3 || x == 3 || z == -31 || z == -24 || y == 0 || y == 4;
					set(stage, stage.at(x, y, z), shell ? walls : Blocks.AIR.defaultBlockState());
				}
			}
		}
		set(stage, stage.at(-1, 1, -24), Blocks.AIR.defaultBlockState());
		set(stage, stage.at(-1, 2, -24), Blocks.AIR.defaultBlockState());
		BlockPos here = stage.at(0, 1, -28);
		BlockPos away = stage.at(70, 6, -27);
		stage.command("execute positioned %d %d %d run tp @e[type=!minecraft:player,distance=..20] %d %d %d".formatted(here.getX(), here.getY(), here.getZ(),
				away.getX(), away.getY(), away.getZ()));
		stage.command("kill @e[type=minecraft:fishing_bobber]");
	}

	private static BlockPos ground(Stage stage, int x, int z) {
		ServerLevel level = stage.level();
		BlockPos top = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, stage.at(x, 0, z));
		BlockState there = level.getBlockState(top);
		if (there.getBlock() instanceof BushBlock || there.is(Blocks.SNOW)) {
			set(stage, top, Blocks.AIR.defaultBlockState());
		}
		return top;
	}
}
