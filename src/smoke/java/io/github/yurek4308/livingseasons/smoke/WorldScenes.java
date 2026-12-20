package io.github.yurek4308.livingseasons.smoke;

import io.github.yurek4308.livingseasons.Happening;
import io.github.yurek4308.livingseasons.Happenings;
import io.github.yurek4308.livingseasons.Meteors;
import net.minecraft.util.Mth;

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
				new Extra("53-meteor-1-sky", 104).at(20, 4, 10, 118.0F, -24.0F).withShaders().start(stage -> {
					Happenings.forget();
					stage.year(EARLY_SUMMER);
					stage.command("season weather clear");
					stage.command("time set 14500");
					Meteors.fallTo(stage.level(), stage.at(-20, 1, -32), Mth.PI);
				}),
				new Extra("53-meteor-2-crater-night", 130).at(-33, 7, -22, -130.0F, 30.0F).withShaders(),
				new Extra("53-meteor-3-smoke", 300).at(12, 9, 14, 145.0F, -8.0F).start(stage -> stage.command("time set 3000")),
				new Extra("53-meteor-4-crater-day", 40).at(-29, 6, -23, -135.0F, 33.0F));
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
}
