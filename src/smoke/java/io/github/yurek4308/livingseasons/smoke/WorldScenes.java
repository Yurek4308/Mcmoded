package io.github.yurek4308.livingseasons.smoke;

import io.github.yurek4308.livingseasons.BallLightning;
import io.github.yurek4308.livingseasons.FallingStarEntity;
import io.github.yurek4308.livingseasons.Happening;
import io.github.yurek4308.livingseasons.Happenings;
import io.github.yurek4308.livingseasons.Meteors;
import io.github.yurek4308.livingseasons.SeasonConfig;
import io.github.yurek4308.livingseasons.WonderBlocks;
import io.github.yurek4308.livingseasons.WonderEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LanternBlock;

import java.util.List;

/** Pictures of rare events, and of the seasons of the Nether and the End. */
final class WorldScenes {
	private static final float EARLY_SUMMER = 1.3F;
	private static final int PHOTO = 80;

	private WorldScenes() {
	}

	static List<Extra> all() {
		return List.of(
				eclipse("53-eclipse-1-begins", 800),
				eclipse("53-eclipse-2-nearly", 1400),
				eclipse("53-eclipse-3-corona", 1700),
				new Extra("53-meteor-1-sky", 104).at(22, 4, -25, 132.0F, -24.0F).withShaders().start(stage -> {
					Happenings.forget();
					stage.year(EARLY_SUMMER);
					stage.command("season weather clear");
					stage.command("time set 14500");
					Meteors.fallTo(stage.level(), stage.at(-20, 1, -32), -Mth.HALF_PI);
				}),
				new Extra("53-meteor-2-crater-night", 130).at(-33, 7, -22, -130.0F, 30.0F).withShaders(),
				new Extra("53-meteor-3-smoke", 300).at(24, 5, -22, 104.0F, -14.0F).start(stage -> stage.command("time set 3000")),
				new Extra("53-meteor-4-crater-day", 40).at(-29, 6, -23, -135.0F, 33.0F),
				ball("53-ball-1-room").at(-3, 1, 4, -122.0F, -4.0F).withShaders(),
				ball("53-ball-2-window").at(5, 1, -5, 24.0F, 0.0F),
				nether("52-nether-0-none", 130, 0.5F, 0L, 0L).start(stage -> {
					OtherWorldSites.buildNether(stage.level().getServer());
					SeasonConfig.get().netherSeasons = false;
					inNether(stage, 0.5F, 0L, 0L);
				}),
				new Extra("52-nether-1-spores", 200).start(stage -> {
					SeasonConfig.get().netherSeasons = true;
					inNether(stage, 0.5F, 0L, 0L);
				}),
				nether("52-nether-2-heat", 140, 1.5F, 0L, 0L),
				nether("52-nether-3-ash", 140, 2.5F, 0L, 0L),
				nether("52-storm-1-coming", 60, 2.5F, 330L, 4000L).withShaders(),
				nether("52-storm-2-rages", 160, 2.5F, 2000L, 4000L).withShaders(),
				nether("52-storm-3-after", 260, 2.5F, 0L, 0L).start(stage -> {
					OtherWorldSites.scatterAsh(stage.level().getServer());
					inNether(stage, 2.5F, 0L, 0L);
				}),
				nether("52-nether-4-cool", 140, 3.5F, 0L, 0L).withShaders(),
				new Extra("52-end-1-bloom", 220).start(stage -> {
					OtherWorldSites.buildEnd(stage.level().getServer());
					inEnd(stage, 0.95F, 0L, 10.0F);
				}),
				new Extra("52-end-2-star-storm", 330).withShaders().start(stage -> inEnd(stage, 2.6F, 3000L, -14.0F)).everyTick((client, step) -> {
					if (step % 13 == 0) {
						MinecraftServer server = client.getSingleplayerServer();
						server.execute(() -> FallingStarEntity.drop(server.getLevel(Level.END), OtherWorldSites.END.offset(step * 7 % 33 - 16, 1, 4 - step * 5 % 27)));
					}
				}),
				new Extra("52-end-3-shards", 10).start(stage -> {
					OtherWorldSites.scatterStars(stage.level().getServer());
					inEnd(stage, 2.6F, 3000L, 24.0F);
				}),
				new Extra("52-lantern", 60).at(-11, 1, -1, -8.0F, -4.0F).withShaders().start(stage -> {
					Happenings.forget();
					stage.command("time set 17500");
					BlockPos pavilion = stage.at(-10, 1, 6);
					stage.level().setBlockAndUpdate(pavilion.above(3), WonderBlocks.STAR_LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true));
					stage.level().setBlockAndUpdate(pavilion.above(4), Blocks.CHAIN.defaultBlockState());
					stage.level().setBlockAndUpdate(pavilion.above(5), Blocks.CHAIN.defaultBlockState());
					stage.level().setBlockAndUpdate(pavilion.offset(-2, 0, -3), WonderBlocks.STAR_LANTERN.defaultBlockState());
					stage.level().setBlockAndUpdate(pavilion.offset(2, 0, -3), WonderBlocks.STAR_LANTERN.defaultBlockState());
				}));
	}

	/** The sun stands low in the east, so that the valley is in the picture too. */
	private static Extra eclipse(String name, int age) {
		return new Extra(name, PHOTO).at(-30, 5, -14, -90.0F, -16.0F).withShaders().start(stage -> {
			stage.year(EARLY_SUMMER);
			stage.command("season weather clear");
			stage.command("time set 1000");
			long begin = stage.level().getGameTime() - age;
			Happening.ECLIPSE.set(begin, begin + 3900L);
		});
	}

	/** Always the same place in the Nether, with a storm that began some ticks ago and lasts some more. */
	private static Extra nether(String name, int ticks, float year, long began, long lasts) {
		return new Extra(name, ticks).start(stage -> inNether(stage, year, began, lasts));
	}

	/** A ball of lightning in the house by the river, which stays where it is for the picture. */
	private static Extra ball(String name) {
		return new Extra(name, 70).start(stage -> {
			stage.year(EARLY_SUMMER);
			stage.command("time set 13200");
			stage.command("season weather thunderstorm severe");
			stage.level().getEntities(WonderEntities.BALL_LIGHTNING, each -> true).forEach(Entity::discard);
			BallLightning.formAt(stage.level(), stage.at(1, 2, 2));
		}).everyTick((client, step) -> {
			MinecraftServer server = client.getSingleplayerServer();
			server.execute(() -> server.overworld().getEntities(WonderEntities.BALL_LIGHTNING, each -> true)
					.forEach(each -> each.setPos(Mth.floor(each.getX()) + 0.5, Mth.floor(each.getY()) + 0.3, Mth.floor(each.getZ()) + 0.5)));
		});
	}

	private static void inEnd(Stage stage, float year, long storm, float pitch) {
		stage.year(year);
		long now = stage.level().getGameTime();
		Happenings.forget();
		if (storm > 0L) {
			Happening.STAR_STORM.set(now - 900L, now + storm);
		}
		ServerLevel end = stage.level().getServer().getLevel(Level.END);
		stage.player().teleportTo(end, OtherWorldSites.END.getX() + 0.5, OtherWorldSites.END.getY() + 6, OtherWorldSites.END.getZ() + 24.5, 180.0F, pitch);
	}

	private static void inNether(Stage stage, float year, long began, long lasts) {
		stage.year(year);
		long now = stage.level().getGameTime();
		if (lasts > 0L) {
			Happening.ASH_STORM.set(now - began, now + lasts);
		} else {
			Happenings.forget();
		}
		ServerLevel nether = stage.level().getServer().getLevel(Level.NETHER);
		stage.player().teleportTo(nether, OtherWorldSites.NETHER.getX() + 0.5, OtherWorldSites.NETHER.getY() + 7, OtherWorldSites.NETHER.getZ() + 27.5, 180.0F, 6.0F);
	}
}
