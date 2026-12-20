package io.github.yurek4308.livingseasons.smoke;

import io.github.yurek4308.livingseasons.Splashes;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.GameType;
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
		scenes.add(new Extra("51-splash-jump", 46).at(0, 10, -14, 200, 35).fromBehind().start(stage -> stage.player().setGameMode(GameType.SURVIVAL)));
		return scenes;
	}

	/** A splash in the river as seen from the bank, some ticks after it began. */
	private static Extra splash(String name, float size, int after) {
		Stage[] here = new Stage[1];
		return new Extra(name, READY + after).at(0, 3, -7, 180, 22).start(stage -> here[0] = stage).everyTick((client, step) -> {
			if (step == READY) {
				client.getSingleplayerServer().execute(() -> {
					BlockPos water = here[0].at(0, 0, -13);
					Splashes.splash(here[0].level(), here[0].player(), new Vec3(water.getX() + 0.5, water.getY() + 0.889, water.getZ() + 0.5), size, size > 1.5F);
				});
			}
		});
	}
}
