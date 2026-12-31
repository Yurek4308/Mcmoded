package io.github.yurek4308.livingseasons.smoke;

import io.github.yurek4308.livingseasons.Climate;
import io.github.yurek4308.livingseasons.FireplaceBlock;
import io.github.yurek4308.livingseasons.GarlandLeavesBlock;
import io.github.yurek4308.livingseasons.HomeThings;
import io.github.yurek4308.livingseasons.LivingSeasons;
import io.github.yurek4308.livingseasons.Rooms;
import io.github.yurek4308.livingseasons.SeasonConfig;
import io.github.yurek4308.livingseasons.SnowmanBlock;
import io.github.yurek4308.livingseasons.StringLightsBlock;
import io.github.yurek4308.livingseasons.client.FarSnowfall;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.BushBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.levelgen.Heightmap;

import java.util.List;

import static io.github.yurek4308.livingseasons.smoke.OutdoorScenes.calm;
import static io.github.yurek4308.livingseasons.smoke.OutdoorScenes.set;

/** 1.12: a fireplace in a room lined with wool, the smoke from its chimney, the New Year winter in a village, and far snowfall. */
final class HomeScenes {
	private HomeScenes() {
	}

	static List<Extra> all() {
		return List.of(
				new Extra("63-fireplace", 80).at(0, 1, -29, 0.0F, 12.0F).withShaders().start(stage -> {
					calm(stage, 3.45F, 12800);
					cottage(stage);
				}).check(client -> {
					ServerLevel server = client.getSingleplayerServer().overworld();
					BlockPos here = BlockPos.containing(client.player.getX(), client.player.getY() + 1.0, client.player.getZ());
					float[] seen = client.getSingleplayerServer().submit(() -> {
						Rooms.forget();
						Rooms.Room room = Rooms.around(server, here);
						return new float[] {Climate.temperature(server, here), Climate.outdoorTemperature(server, here),
								room == null ? -1.0F : room.lining(), room == null ? -1.0F : room.heating()};
					}).join();
					LivingSeasons.LOGGER.info("SMOKE fireplace: {} degrees in the lined room, {} outside, lining {}, heating {}", seen[0], seen[1], seen[2], seen[3]);
				}),
				new Extra("63-chimney", 120).at(0, 4, -42, 0.0F, -8.0F).start(stage -> {
					calm(stage, 3.45F, 6000);
					cottage(stage);
				}).check(client -> LivingSeasons.LOGGER.info("SMOKE chimney: {} fireplaces smoking",
						io.github.yurek4308.livingseasons.client.Hearths.smoking())),
				new Extra("64-new-year", 100).at(0, 2, -24, 180.0F, 4.0F).withShaders().start(stage -> {
					calm(stage, 3.5F, 14200);
					village(stage);
				}).check(client -> {
					ServerLevel server = client.getSingleplayerServer().overworld();
					int[] found = client.getSingleplayerServer().submit(() -> {
						int garland = 0;
						int lights = 0;
						int snowmen = 0;
						BlockPos from = client.player.blockPosition().offset(-16, -4, -24);
						for (BlockPos pos : BlockPos.betweenClosed(from, from.offset(32, 14, 26))) {
							BlockState state = server.getBlockState(pos);
							garland += state.is(HomeThings.GARLAND) ? 1 : 0;
							lights += state.is(HomeThings.STRING_LIGHTS) ? 1 : 0;
							snowmen += state.is(HomeThings.SNOWMAN) ? 1 : 0;
						}
						return new int[] {garland, lights, snowmen};
					}).join();
					LivingSeasons.LOGGER.info("SMOKE new year: {} lit needles, {} lights over the door, {} snowmen", found[0], found[1], found[2]);
				}),
				new Extra("65-snowfall-15", 160).at(0, 6, -22, 180.0F, 4.0F).start(stage -> {
					calm(stage, 3.5F, 6000);
					SeasonConfig.get().snowfallDistance = 15;
					stage.command("season weather snowfall severe 10");
				}).check(client -> LivingSeasons.LOGGER.info("SMOKE snowfall 15: {} far curtains", FarSnowfall.drawn())),
				new Extra("65-snowfall-64", 160).at(0, 6, -22, 180.0F, 4.0F).withShaders().start(stage -> {
					calm(stage, 3.5F, 6000);
					SeasonConfig.get().snowfallDistance = 64;
					stage.command("season weather snowfall severe 10");
				}).everyTick((client, step) -> {
					if (step == 150) {
						LivingSeasons.LOGGER.info("SMOKE snowfall 64: {} far curtains out to {} blocks, rain level {}", FarSnowfall.drawn(),
								FarSnowfall.reach(client), client.level.getRainLevel(1.0F));
					}
				}));
	}

	/**
	 * A cottage of spruce planks lined inside with white wool, a red carpet on the floor, and a burning fireplace by the far
	 * wall with a chimney of stone bricks through the roof.
	 */
	private static void cottage(Stage stage) {
		for (int x = -3; x <= 3; x++) {
			for (int z = -31; z <= -24; z++) {
				for (int y = 0; y <= 5; y++) {
					boolean shell = x == -3 || x == 3 || z == -31 || z == -24 || y == 0 || y == 4;
					// The side walls are lined with wool inside.
					boolean lining = !shell && (x == -2 || x == 2) && y >= 1 && y <= 3;
					BlockState state = y == 5 ? Blocks.AIR.defaultBlockState()
							: shell ? (y == 0 ? Blocks.STONE_BRICKS : Blocks.SPRUCE_PLANKS).defaultBlockState()
							: lining ? Blocks.WHITE_WOOL.defaultBlockState()
							: Blocks.AIR.defaultBlockState();
					set(stage, stage.at(x, y, z), state);
				}
			}
		}
		for (int x = -1; x <= 1; x++) {
			for (int z = -29; z <= -26; z++) {
				set(stage, stage.at(x, 1, z), Blocks.RED_CARPET.defaultBlockState());
			}
		}
		set(stage, stage.at(0, 1, -25), HomeThings.FIREPLACE.defaultBlockState().setValue(FireplaceBlock.FACING, Direction.NORTH)
				.setValue(FireplaceBlock.FUEL, FireplaceBlock.MOST_FUEL).setValue(FireplaceBlock.LIT, true));
		for (int y = 2; y <= 6; y++) {
			set(stage, stage.at(0, y, -25), Blocks.STONE_BRICKS.defaultBlockState());
		}
		set(stage, stage.at(0, 7, -25), Blocks.AIR.defaultBlockState());
		awayWithThePigs(stage);
	}

	/** The animals of the valley wander off somewhere else for the picture, and the line of the fishing scene is reeled in. */
	private static void awayWithThePigs(Stage stage) {
		BlockPos here = stage.at(0, 1, -30);
		BlockPos away = stage.at(70, 6, -27);
		stage.command("execute positioned %d %d %d run tp @e[type=!minecraft:player,type=!minecraft:villager,distance=..40] %d %d %d".formatted(here.getX(),
				here.getY(), here.getZ(), away.getX(), away.getY(), away.getZ()));
		stage.command("kill @e[type=minecraft:fishing_bobber]");
	}

	/** A house front with a door and lights over it, a fir with lights in it, snowmen, and snow on the ground. */
	private static void village(Stage stage) {
		ServerLevel level = stage.level();
		// Snow on the ground first, so that what stands on it stands in it.
		for (int x = -14; x <= 14; x++) {
			for (int z = -44; z <= -24; z++) {
				BlockPos top = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, stage.at(x, 0, z));
				BlockState there = level.getBlockState(top);
				if ((there.isAir() || there.getBlock() instanceof BushBlock) && level.getBlockState(top.below()).isFaceSturdy(level, top.below(), Direction.UP)) {
					set(stage, top, Blocks.SNOW.defaultBlockState().setValue(SnowLayerBlock.LAYERS, 2));
				}
			}
		}
		// The front of a house.
		for (int x = 2; x <= 8; x++) {
			for (int y = 1; y <= 5; y++) {
				for (int z = -40; z <= -37; z++) {
					boolean front = z == -37;
					set(stage, stage.at(x, y, z), front || y == 5 || x == 2 || x == 8 ? (y == 5 ? Blocks.SPRUCE_PLANKS : Blocks.OAK_PLANKS).defaultBlockState()
							: Blocks.AIR.defaultBlockState());
				}
			}
		}
		BlockState door = Blocks.SPRUCE_DOOR.defaultBlockState().setValue(DoorBlock.FACING, Direction.SOUTH);
		set(stage, stage.at(5, 1, -37), door.setValue(DoorBlock.HALF, DoubleBlockHalf.LOWER));
		set(stage, stage.at(5, 2, -37), door.setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER));
		for (int x = 4; x <= 6; x++) {
			set(stage, stage.at(x, 3, -36), StringLightsBlock.hungFor(Direction.SOUTH));
		}
		set(stage, stage.at(3, 2, -37), Blocks.GLASS_PANE.defaultBlockState());
		set(stage, stage.at(7, 2, -37), Blocks.GLASS_PANE.defaultBlockState());
		// A fir: a cone of needles round a trunk, with lights wound through the outer ones.
		BlockPos root = stage.at(-5, 1, -35);
		for (int y = 0; y < 9; y++) {
			set(stage, root.above(y), Blocks.SPRUCE_LOG.defaultBlockState());
		}
		BlockState needles = Blocks.SPRUCE_LEAVES.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true);
		int lit = 0;
		for (int y = 2; y <= 10; y++) {
			int spread = y >= 9 ? (y == 10 ? 0 : 1) : 3 - (y - 2) / 3;
			for (int x = -spread; x <= spread; x++) {
				for (int z = -spread; z <= spread; z++) {
					if (x == 0 && z == 0 && y < 9 || Math.abs(x) + Math.abs(z) > spread + 1) {
						continue;
					}
					boolean outer = Math.abs(x) == spread || Math.abs(z) == spread || y == 10;
					BlockState state = outer && (x * 7 + y * 3 + z * 5 + lit) % 3 == 0 ? GarlandLeavesBlock.decorated(needles) : needles;
					lit++;
					set(stage, root.offset(x, y, z), state);
				}
			}
		}
		// Two snowmen looking towards the camera, standing on the ground wherever it is, in place of the snow there.
		for (BlockPos at : new BlockPos[] {stage.at(-1, 0, -31), stage.at(2, 0, -33)}) {
			BlockPos top = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, at);
			if (level.getBlockState(top.below()).is(Blocks.SNOW)) {
				top = top.below();
			}
			set(stage, top, HomeThings.SNOWMAN.defaultBlockState().setValue(SnowmanBlock.FACING, Direction.SOUTH));
			set(stage, top.above(), Blocks.AIR.defaultBlockState());
		}
		awayWithThePigs(stage);
		BlockPos villager = stage.at(4, 1, -34);
		stage.command("summon minecraft:villager %d %d %d {Tags:[\"outdoor\"],NoAI:1b,Rotation:[160f,0f],VillagerData:{type:\"minecraft:snow\",profession:\"minecraft:none\",level:1}}"
				.formatted(villager.getX(), villager.getY(), villager.getZ()));
	}
}
