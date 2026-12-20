package io.github.yurek4308.livingseasons;

import io.github.yurek4308.livingseasons.mixin.MobAccessor;
import net.fabricmc.fabric.api.entity.event.v1.EntitySleepEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.ai.goal.GoalSelector;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.level.Level;

/** Around noon the moon slides over the sun. It gets dark and cool, animals stand still and crickets sing, then it passes. */
public final class Eclipse {
	/** How long the sun is hidden completely. */
	static final int TOTALITY = 900;
	/** On average once in so many days. */
	private static final float DAYS_BETWEEN = 26.0F;
	private static final int DAY_LENGTH = 24000;
	private static final int NOON = 6000;
	/** When the moon touches the sun, so that the middle falls on noon. */
	private static final int FIRST_CONTACT = NOON - Happening.ECLIPSE.rise - TOTALITY / 2;
	private static final int MORNING = 1000;
	private static final int TOO_EARLY = 500;
	private static final int TOO_LATE = 10500;
	/** Monsters need darkness below 8, so the land stays safe, but daylight sensors and bees notice. */
	private static final int DIMMED = 4;
	private static final int DARK = 11;
	private static final float COOLING = 8.0F;
	private static final float CLOUDY = 0.6F;

	private Eclipse() {
	}

	static void init() {
		// Nobody should sleep through it, or skip a whole day because of it.
		EntitySleepEvents.ALLOW_SLEEP_TIME.register((player, pos, vanilla) ->
				Happening.ECLIPSE.isOn(player.level()) ? InteractionResult.FAIL : InteractionResult.PASS);
		ServerEntityEvents.ENTITY_LOAD.register((entity, level) -> {
			if (entity instanceof Animal animal && level.dimension() == Level.OVERWORLD) {
				GoalSelector goals = ((MobAccessor) animal).livingseasons$goals();
				if (!goals.getAvailableGoals().isEmpty() && goals.getAvailableGoals().stream().noneMatch(goal -> goal.getGoal() instanceof HushGoal)) {
					goals.addGoal(3, new HushGoal(animal));
				}
			}
		});
	}

	/** How much of the sun is covered, 0 to 1. */
	public static float covered(Level level, float partialTick) {
		return Happening.ECLIPSE.strength(level, partialTick);
	}

	/** How dark it is. The last sliver of the sun still lights the land, so most of the change comes at the end. */
	public static float darkness(Level level, float partialTick) {
		float covered = covered(level, partialTick);
		if (covered <= 0.0F) {
			return 0.0F;
		}
		float late = Mth.clamp((covered - 0.78F) / 0.22F, 0.0F, 1.0F);
		return 0.35F * covered * covered + 0.65F * late * late * (3.0F - 2.0F * late);
	}

	/** Steps that take light away from the sky, out of 15. */
	public static int skyDarkness(Level level) {
		return Math.round(darkness(level, 0.0F) * (SeasonConfig.get().eclipseMonsters ? DARK : DIMMED));
	}

	/** The air cools down, but water does not freeze from it. */
	static float cool(Level level, float temperature) {
		float darkness = darkness(level, 0.0F);
		return darkness <= 0.0F ? temperature : Math.max(Math.min(temperature, 1.0F), temperature - COOLING * darkness);
	}

	private static int time(ServerLevel level) {
		return Math.floorMod(level.getDayTime(), DAY_LENGTH);
	}

	static boolean isDaytime(ServerLevel level) {
		return time(level) >= TOO_EARLY && time(level) <= TOO_LATE;
	}

	private static boolean isSkyClear(ServerLevel level) {
		SeasonData weather = SeasonData.get(level);
		return !weather.weather().wet && weather.weather() != Weather.FOG && weather.cloudiness() < CLOUDY;
	}

	static void tick(ServerLevel level, HappeningData data) {
		int time = time(level);
		if (Happening.ECLIPSE.isOn(level)) {
			if (!isDaytime(level)) {
				// Somebody has turned the clock.
				Happenings.cancel(level.getServer(), Happening.ECLIPSE);
			} else if (Happening.ECLIPSE.age(level) == Happening.ECLIPSE.rise) {
				Happenings.announce(level.getServer(), Happening.ECLIPSE, "total");
			}
			return;
		}
		if (!SeasonConfig.get().eclipses) {
			return;
		}
		if (time == MORNING) {
			if (!data.isEclipseDue() && Happenings.comesNow(level, DAYS_BETWEEN)) {
				data.setEclipseDue(true);
			}
			if (data.isEclipseDue() && isSkyClear(level)) {
				for (ServerPlayer player : level.players()) {
					player.displayClientMessage(Component.translatable("livingseasons.message.eclipse.today"), false);
				}
			}
		} else if (time == FIRST_CONTACT && data.isEclipseDue() && isSkyClear(level)) {
			data.setEclipseDue(false);
			begin(level);
		}
	}

	static void begin(ServerLevel level) {
		SeasonData weather = SeasonData.get(level);
		int length = Happening.ECLIPSE.rise + TOTALITY + Happening.ECLIPSE.fall;
		// No cloud may spoil it.
		weather.setWeatherTicks(Math.max(weather.weatherTicks(), length + 200));
		Happenings.start(level.getServer(), Happening.ECLIPSE, TOTALITY);
	}
}
