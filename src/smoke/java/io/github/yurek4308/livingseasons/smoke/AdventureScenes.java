package io.github.yurek4308.livingseasons.smoke;

import io.github.yurek4308.livingseasons.Adventures;
import io.github.yurek4308.livingseasons.Camps;
import io.github.yurek4308.livingseasons.JournalItem;
import io.github.yurek4308.livingseasons.LivingSeasons;
import io.github.yurek4308.livingseasons.SpiritEntity;
import io.github.yurek4308.livingseasons.VillageSeasons;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.BushBlock;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;

import static io.github.yurek4308.livingseasons.smoke.OutdoorScenes.calm;
import static io.github.yurek4308.livingseasons.smoke.OutdoorScenes.set;

/** 1.15: a camp snowed in, frost crystals, a frost spirit and a wisp, race flags, a snowball fight, a sunken chest bared by drought, the journal. */
final class AdventureScenes {
	private AdventureScenes() {
	}

	static List<Extra> all() {
		return List.of(
				new Extra("68-camp", 60).at(0, 2, -21, 180.0F, 14.0F).withShaders().start(stage -> {
					calm(stage, 3.4F, 6000);
					away(stage);
					BlockPos ground = flat(stage, 0, -29, 3, 5);
					LivingSeasons.LOGGER.info("SMOKE camp: pitched {}", Camps.pitch(stage.level(), ground, stage.level().getRandom()));
				}),
				new Extra("68-frost-crystals", 60).at(0, 2, -22, 180.0F, -8.0F).start(stage -> {
					calm(stage, 3.45F, 13400);
					away(stage);
					// A low overhang of rock with crystals hanging from it.
					for (int x = -4; x <= 4; x++) {
						for (int z = -30; z <= -26; z++) {
							set(stage, stage.at(x, 4, z), Blocks.STONE.defaultBlockState());
							if (z == -30 || Math.abs(x) == 4) {
								for (int y = 0; y <= 3; y++) {
									set(stage, stage.at(x, y, z), Blocks.STONE.defaultBlockState());
								}
							} else if ((x + z) % 2 == 0) {
								set(stage, stage.at(x, 3, z), Adventures.FROST_CRYSTAL.defaultBlockState());
							}
						}
					}
				}),
				new Extra("68-frost-spirit", 80).at(0, 2, -21, 180.0F, 8.0F).start(stage -> {
					calm(stage, 3.45F, 16000);
					away(stage);
					stage.command("season weather blizzard light");
					set(stage, ground(stage, 0, -26), Blocks.CAMPFIRE.defaultBlockState());
					spirit(stage, 0, -34, 2, SpiritEntity.FROST);
				}).check(client -> client.getSingleplayerServer().submit(() -> {
					ServerLevel level = client.getSingleplayerServer().overworld();
					LivingSeasons.LOGGER.info("SMOKE frost spirit: spirits {}, frost night {}",
							level.getEntitiesOfClass(SpiritEntity.class, new AABB(client.player.blockPosition()).inflate(40.0)).size(), SpiritEntity.isFrostNight(level));
				}).join()),
				new Extra("68-wisp", 60).at(0, 2, -21, 180.0F, 6.0F).withShaders().start(stage -> {
					calm(stage, 2.5F, 18000);
					away(stage);
					spirit(stage, -2, -33, 1, SpiritEntity.WISP);
					spirit(stage, 3, -38, 2, SpiritEntity.WISP);
				}),
				new Extra("68-race-flags", 50).at(0, 2, -21, 180.0F, 10.0F).withShaders().start(stage -> {
					calm(stage, 3.45F, 6000);
					away(stage);
					for (int z = -26; z >= -46; z -= 20) {
						set(stage, ground(stage, -3, z), Adventures.RACE_FLAG.defaultBlockState());
						set(stage, ground(stage, 3, z), Adventures.RACE_FLAG.defaultBlockState());
					}
				}),
				new Extra("68-snowball-fight", 70).at(0, 2, -21, 180.0F, 12.0F).start(stage -> {
					calm(stage, 3.45F, 6000);
					away(stage);
					for (int x = -3; x <= 3; x++) {
						set(stage, ground(stage, x, -31), Blocks.SNOW_BLOCK.defaultBlockState());
					}
					for (int[] at : new int[][] {{-3, -27}, {2, -26}, {-1, -33}, {3, -34}}) {
						BlockPos foot = ground(stage, at[0], at[1]);
						stage.command("summon minecraft:villager %d %d %d {Age:-24000,NoAI:1b,PersistenceRequired:1b,Tags:[\"outdoor\"],Rotation:[%df,0f]}"
								.formatted(foot.getX(), foot.getY(), foot.getZ(), at[1] > -30 ? 180 : 0));
					}
				}).everyTick((client, step) -> {
					if (step % 10 == 5) {
						client.getSingleplayerServer().execute(() -> {
							ServerLevel level = client.getSingleplayerServer().overworld();
							List<Villager> children = level.getEntitiesOfClass(Villager.class, new AABB(client.getSingleplayerServer().getPlayerList().getPlayers().get(0).blockPosition()).inflate(30.0),
									villager -> villager.isBaby() && villager.getTags().contains("outdoor"));
							for (int i = 0; i < children.size(); i++) {
								VillageSeasons.throwAt(level, children.get(i), children.get((i + 1 + step / 10) % children.size()));
							}
						});
					}
				}),
				new Extra("68-sunken-chest", 60).at(0, 2, -21, 180.0F, 18.0F).withShaders().start(stage -> {
					calm(stage, 1.6F, 6000);
					away(stage);
					stage.command("season weather heatwave");
					// A pond shrunk in the heat, its dried edge of mud, and a chest the mud gave up.
					for (int x = -5; x <= 5; x++) {
						for (int z = -33; z <= -25; z++) {
							int edge = Math.max(Math.abs(x) - 3, Math.abs(z + 29) - 2);
							BlockPos top = stage.at(x, 0, z);
							set(stage, top.above(), Blocks.AIR.defaultBlockState());
							set(stage, top, edge > 0 ? Blocks.MUD.defaultBlockState() : Blocks.WATER.defaultBlockState());
							set(stage, top.below(), edge > 0 ? Blocks.MUD.defaultBlockState() : Blocks.WATER.defaultBlockState());
						}
					}
					set(stage, stage.at(2, 0, -25), Blocks.MUD.defaultBlockState());
					set(stage, stage.at(2, 1, -25), Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, Direction.SOUTH));
				}),
				new Extra("68-journal", 40).at(0, 2, -21, 180.0F, 6.0F).withGui().start(stage -> {
					calm(stage, 2.2F, 6000);
					JournalItem.open(stage.player());
				}).check(client -> client.execute(() -> client.setScreen(null))));
	}

	private static void spirit(Stage stage, int x, int z, int up, int kind) {
		SpiritEntity spirit = Adventures.SPIRIT.spawn(stage.level(), ground(stage, x, z).above(up), MobSpawnType.COMMAND);
		if (spirit != null) {
			spirit.setKind(kind);
			spirit.addTag("outdoor");
		}
	}

	/** The animals of the valley go somewhere else for the picture. */
	private static void away(Stage stage) {
		BlockPos here = stage.at(0, 1, -28);
		BlockPos away = stage.at(70, 6, -27);
		stage.command("execute positioned %d %d %d run tp @e[type=!minecraft:player,distance=..40] %d %d %d".formatted(here.getX(), here.getY(), here.getZ(),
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

	/** Levels the ground around a place, so a tent stands on it. */
	private static BlockPos flat(Stage stage, int x0, int z0, int across, int along) {
		BlockPos centre = stage.at(x0, 1, z0);
		for (int x = -across; x <= across; x++) {
			for (int z = -along; z <= along; z++) {
				BlockPos pos = centre.offset(x, 0, z);
				for (int y = 0; y <= 4; y++) {
					set(stage, pos.above(y), Blocks.AIR.defaultBlockState());
				}
				set(stage, pos.below(), Blocks.GRASS_BLOCK.defaultBlockState());
			}
		}
		return centre;
	}
}
