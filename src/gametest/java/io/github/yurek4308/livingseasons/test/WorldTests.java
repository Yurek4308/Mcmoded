package io.github.yurek4308.livingseasons.test;

import io.github.yurek4308.livingseasons.Climate;
import io.github.yurek4308.livingseasons.Happening;
import io.github.yurek4308.livingseasons.Happenings;
import io.github.yurek4308.livingseasons.LivingSeasons;
import io.github.yurek4308.livingseasons.SeasonConfig;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.level.block.Blocks;

/** Rare events, and the seasons of the Nether and the End. */
final class WorldTests {
	private static final float SUMMER = 1.5F;

	private WorldTests() {
	}

	static void theSunGoesDarkAndComesBack(GameTestHelper helper, ServerLevel level) {
		LivingSeasons.changeYear(level.getServer(), SUMMER);
		SeasonTests.clear(helper, Blocks.GRASS_BLOCK);
		level.setDayTime(6000L);
		level.setWeatherParameters(100000, 0, false, false);
		BlockPos open = helper.absolutePos(new BlockPos(3, 2, 3));
		float warm = Climate.outdoorTemperature(level, open);
		long now = level.getGameTime();
		Happening.ECLIPSE.set(now - 1600L, now + 2000L);
		level.updateSkyBrightness();
		helper.assertTrue(!level.isDay(), "a covered sun should not count as day, but " + level.getSkyDarken());
		float cool = Climate.outdoorTemperature(level, open);
		helper.assertTrue(cool < warm - 5.0F, "an eclipse should cool the air, but it went from " + warm + " to " + cool);
		helper.assertTrue(countDark(level, open) == 0, "monsters should stay away from an eclipse");
		SeasonConfig.get().eclipseMonsters = true;
		level.updateSkyBrightness();
		helper.assertTrue(level.getSkyDarken() >= 10, "with monsters allowed it should be as dark as night");
		SeasonConfig.get().eclipseMonsters = false;
		Happening.ECLIPSE.set(now - 4000L, now);
		level.updateSkyBrightness();
		helper.assertTrue(level.isDay() && Climate.outdoorTemperature(level, open) > warm - 0.5F, "the sun should come back");
		Happenings.forget();
	}

	private static int countDark(ServerLevel level, BlockPos pos) {
		int dark = 0;
		for (int i = 0; i < 200; i++) {
			dark += Monster.isDarkEnoughToSpawn(level, pos, level.getRandom()) ? 1 : 0;
		}
		return dark;
	}
}
