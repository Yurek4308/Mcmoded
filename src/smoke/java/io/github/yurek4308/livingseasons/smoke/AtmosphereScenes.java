package io.github.yurek4308.livingseasons.smoke;

import io.github.yurek4308.livingseasons.FireplaceBlock;
import io.github.yurek4308.livingseasons.LivingSeasons;
import io.github.yurek4308.livingseasons.SeasonClock;
import io.github.yurek4308.livingseasons.client.AmbientSounds;
import io.github.yurek4308.livingseasons.client.LightPillars;
import io.github.yurek4308.livingseasons.client.SeasonMusic;
import io.github.yurek4308.livingseasons.client.WinterStars;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.BushBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;

import static io.github.yurek4308.livingseasons.smoke.OutdoorScenes.calm;
import static io.github.yurek4308.livingseasons.smoke.OutdoorScenes.set;

/** 1.16: light pillars over far lanterns, the winter stars and the Milky Way, the wind in a chimney, and the sounds and music being there. */
final class AtmosphereScenes {
	private AtmosphereScenes() {
	}

	static List<Extra> all() {
		return List.of(
				new Extra("69-light-pillars", 160).at(0, 2, -21, 180.0F, -6.0F).start(stage -> {
					calm(stage, 3.45F, 17000);
					clearSky(stage);
					// Lanterns on posts further and further away, like the lights of a village across a field.
					int[][] lamps = {{-6, -42}, {5, -50}, {-2, -58}, {9, -66}, {-10, -72}, {3, -82}, {-5, -94}, {12, -100}};
					for (int[] lamp : lamps) {
						BlockPos foot = ground(stage, lamp[0], lamp[1]);
						set(stage, foot, Blocks.SPRUCE_FENCE.defaultBlockState());
						set(stage, foot.above(), Blocks.SPRUCE_FENCE.defaultBlockState());
						set(stage, foot.above(2), Blocks.LANTERN.defaultBlockState());
					}
				}).everyTick((client, step) -> {
					if (step == 150) {
						LivingSeasons.LOGGER.info("SMOKE light pillars: {} standing, {} degrees", LightPillars.standing(),
								io.github.yurek4308.livingseasons.Climate.outdoorTemperature(client.level, client.player.blockPosition()));
					}
				}),
				new Extra("69-winter-stars", 140).at(0, 2, -21, 150.0F, -55.0F).start(stage -> {
					calm(stage, 3.45F, 18000);
					clearSky(stage);
				})
						.everyTick((client, step) -> {
							if (step == 130) {
								LivingSeasons.LOGGER.info("SMOKE winter stars: shown {}", WinterStars.strength());
							}
						}),
				new Extra("69-chimney", 100).at(0, 1, -28, 0.0F, 8.0F).noPhoto().start(stage -> {
					calm(stage, 3.45F, 6000);
					stage.command("season weather blizzard severe");
					for (int x = -3; x <= 3; x++) {
						for (int z = -31; z <= -24; z++) {
							for (int y = 0; y <= 4; y++) {
								boolean shell = x == -3 || x == 3 || z == -31 || z == -24 || y == 0 || y == 4;
								set(stage, stage.at(x, y, z), shell ? Blocks.SPRUCE_PLANKS.defaultBlockState() : Blocks.AIR.defaultBlockState());
							}
						}
					}
					set(stage, stage.at(0, 1, -30), io.github.yurek4308.livingseasons.HomeThings.FIREPLACE.defaultBlockState()
							.setValue(FireplaceBlock.FACING, Direction.SOUTH));
				}).everyTick((client, step) -> {
					if (step == 90) {
						LivingSeasons.LOGGER.info("SMOKE chimney: wind {} in the chimney, {}", AmbientSounds.chimney(), SeasonClock.weather().id);
					}
				}),
				new Extra("69-sounds", 20).noPhoto().start(stage -> calm(stage, 0.5F, 6000)).check(client -> {
					int found = 0;
					for (String name : new String[] {"music.spring", "music.summer", "music.autumn", "music.winter", "weather.drip", "weather.chimney"}) {
						found += client.getSoundManager().getSoundEvent(LivingSeasons.id(name)) != null ? 1 : 0;
					}
					ResourceLocation now = SeasonMusic.of(SeasonClock.year()).getEvent().value().getLocation();
					LivingSeasons.LOGGER.info("SMOKE sounds: {} of 6 new sounds known, music now {}", found, now);
				}));
	}

	/** Clear weather now and then comes with a grey sky; asks again until it is a clear one, as these scenes need. */
	private static void clearSky(Stage stage) {
		for (int i = 0; i < 12 && SeasonClock.cloudiness() > 0.3F; i++) {
			stage.command("season weather clear");
		}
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
