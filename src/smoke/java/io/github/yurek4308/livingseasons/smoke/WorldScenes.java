package io.github.yurek4308.livingseasons.smoke;

import io.github.yurek4308.livingseasons.Happening;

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
				eclipse("53-eclipse-3-corona", 1700));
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
