package io.github.yurek4308.livingseasons;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.block.state.BlockState;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Picks weather that fits the season, changes it as time goes by and lets it act on the world. */
public final class WeatherSystem {
	public static final ResourceKey<DamageType> HAIL_DAMAGE = ResourceKey.create(Registries.DAMAGE_TYPE, LivingSeasons.id("hail"));
	private static final int HAIL_RADIUS = 48;
	private static final int GROUND_RADIUS = 28;
	/** Vanilla keeps its own timer. It gets extra time, so that this one always decides first. */
	private static final int VANILLA_MARGIN = 2400;
	/** The forecast reaches to the end of the next day. */
	private static final int PLANNED_TICKS = 50000;
	private static final int MOST_PLANNED = 40;

	private WeatherSystem() {
	}

	static void tick(ServerLevel level, SeasonData data) {
		Weather before = data.weather();
		boolean vanillaRain = level.getLevelData().isRaining();
		boolean vanillaThunder = level.getLevelData().isThundering();
		if (!SeasonConfig.get().weather) {
			follow(data, vanillaRain, vanillaThunder);
		} else if (vanillaRain != data.weather().wet) {
			// Somebody used /weather, or slept until the sky cleared up.
			Weather told = !vanillaRain ? Weather.CLEAR : isWinter(data) ? Weather.SNOWFALL
					: vanillaThunder ? Weather.THUNDERSTORM : Weather.RAIN;
			start(level, data, told, 0.4F, lasting(told.shortest));
		} else if (level.getGameRules().getBoolean(GameRules.RULE_WEATHER_CYCLE)) {
			int left = data.weatherTicks() - 1;
			data.setWeatherTicks(left);
			if (left <= 0) {
				change(level, data);
			}
		}
		endWinterWeather(level, data);
		RandomSource random = level.getRandom();
		if (level.getGameTime() % 6000L == 0L && random.nextInt(2) == 0) {
			data.setWind(Direction.Plane.HORIZONTAL.getRandomDirection(random));
		}
		if (data.weather() == Weather.HAIL) {
			if (SeasonConfig.get().hailHurts) {
				hail(level, data.severity());
			}
			whiten(level, data.severity());
			if (data.severity() >= 0.55F) {
				// The worst hail falls out of thunderclouds.
				flash(level, data.severity() * 0.7F);
			}
		} else if (data.weather().thunders()) {
			flash(level, data.severity());
		}
		if (data.weather() == Weather.TORNADO) {
			TornadoEntity.keepOneNear(level, data);
		}
		if (level.getGameTime() % 20L == 0L) {
			data.setWetness(data.wetness()
					+ Mud.change(data.weather(), data.severity(), data.year(), data.windStrength(), level.isDay()));
			data.setCoating(data.grime() + Windows.grimeChange(data.weather(), data.severity(), data.windStrength()),
					data.plaster() + Windows.plasterChange(data.weather(), data.severity(), data.windStrength(), isWinter(data)));
		}
		if (SeasonConfig.get().weather) {
			plan(data, random);
		} else {
			data.forecast().clear();
		}
		SkyShow.tick(level, data, before);
	}

	/** Snowstorms end with the winter, also when a command skips it. */
	static void endWinterWeather(ServerLevel level, SeasonData data) {
		if (data.weather().needsWinter() && !isWinter(data)) {
			start(level, data, Weather.CLEAR, 0.0F, lasting(Weather.CLEAR.shortest));
		}
	}

	static boolean isWinter(SeasonData data) {
		return SeasonClock.cooling(data.year()) > 0.6F;
	}

	/** With the weather system switched off, vanilla weather sets the tone. */
	private static void follow(SeasonData data, boolean rain, boolean thunder) {
		Weather weather = !rain ? Weather.CLEAR
				: isWinter(data) ? (thunder ? Weather.BLIZZARD : Weather.SNOWFALL)
				: thunder ? Weather.THUNDERSTORM : Weather.RAIN;
		if (weather != data.weather()) {
			data.setWeather(weather, 0.5F, weather.shortest);
		}
	}

	/** Moves on to the next weather of the season. */
	static void change(ServerLevel level, SeasonData data) {
		plan(data, level.getRandom());
		Forecast next = data.forecast().removeFirst();
		start(level, data, next.weather(), next.severity(), next.ticks());
	}

	/** Keeps the next few changes of the weather ready, so that a barometer can tell them. */
	private static void plan(SeasonData data, RandomSource random) {
		List<Forecast> forecast = data.forecast();
		double ticksPerYear = 4.0 * 24000.0 * SeasonConfig.get().daysPerSeason;
		double start = Math.max(0, data.weatherTicks());
		int before = forecast.size();
		for (int i = 0; i < before || start < PLANNED_TICKS && i < MOST_PLANNED; i++) {
			float year = (float) ((data.year() + 4.0 * start / ticksPerYear) % 4.0);
			if (i >= forecast.size()) {
				forecast.add(invent(year, random));
			} else if (!forecast.get(i).weather().fits(year)) {
				forecast.set(i, invent(year, random));
			}
			start += forecast.get(i).ticks();
		}
		if (forecast.size() != before) {
			data.setDirty();
		}
	}

	/** Lets the weather go on during a slept-through night, so that the forecast for tomorrow stays true. */
	static void fastForward(ServerLevel level, SeasonData data, int ticks) {
		if (!SeasonConfig.get().weather || !level.getGameRules().getBoolean(GameRules.RULE_WEATHER_CYCLE)) {
			return;
		}
		data.setWetness(data.wetness() + ticks / 20.0F
				* Mud.change(data.weather(), data.severity(), data.year(), data.windStrength(), false));
		Forecast now = new Forecast(data.weather(), data.severity(), data.weatherTicks());
		int left = data.weatherTicks() - ticks;
		while (left <= 0) {
			plan(data, level.getRandom());
			now = data.forecast().removeFirst();
			left += now.ticks();
		}
		start(level, data, now.weather(), now.severity(), left);
	}

	/** How long a spell of weather lasts, stretched as the settings say. */
	public static int lasting(int ticks) {
		return (int) Math.max(200, Math.min(Integer.MAX_VALUE / 4, Math.round(ticks * SeasonConfig.get().weatherLength)));
	}

	private static Forecast invent(float year, RandomSource random) {
		Weather weather = pick(year, random);
		// Mild weather is common and dreadful weather is rare.
		float severity = random.nextFloat() * random.nextFloat();
		if (random.nextInt(8) == 0) {
			severity = 0.6F + 0.4F * random.nextFloat();
		}
		return new Forecast(weather, severity, lasting(weather.shortest + random.nextInt(weather.longest - weather.shortest)));
	}

	private static Weather pick(float year, RandomSource random) {
		if (SeasonConfig.get().tornadoes && Weather.TORNADO.fits(year)
				&& random.nextInt(Season.at(year) == Season.SUMMER ? 70 : 140) == 0) {
			return Weather.TORNADO;
		}
		if (random.nextInt(Season.at(year) == Season.SUMMER ? 22 : 45) == 0 && Weather.SANDSTORM.fits(year)) {
			return Weather.SANDSTORM;
		}
		Object[] odds = SeasonClock.cooling(year) > 0.6F
				? new Object[] {Weather.CLEAR, 36, Weather.WINDY, 10, Weather.FOG, 8, Weather.SNOWFALL, 36, Weather.BLIZZARD, 10}
				: switch (Season.at(year)) {
					case SPRING, WINTER -> new Object[] {Weather.CLEAR, 40, Weather.WINDY, 12, Weather.FOG, 8, Weather.DRIZZLE, 14,
							Weather.RAIN, 14, Weather.DOWNPOUR, 4, Weather.THUNDERSTORM, 5, Weather.HAIL, 3, Weather.SLEET, 6};
					case SUMMER -> new Object[] {Weather.CLEAR, 52, Weather.WINDY, 7, Weather.FOG, 2, Weather.DRIZZLE, 6,
							Weather.RAIN, 8, Weather.DOWNPOUR, 4, Weather.THUNDERSTORM, 9, Weather.HAIL, 4, Weather.HEATWAVE, 8};
					case AUTUMN -> new Object[] {Weather.CLEAR, 28, Weather.WINDY, 18, Weather.FOG, 14, Weather.DRIZZLE, 16,
							Weather.RAIN, 16, Weather.DOWNPOUR, 5, Weather.THUNDERSTORM, 3, Weather.SLEET, 5};
				};
		Phase phase = Phase.at(year);
		int total = 0;
		for (int i = 1; i < odds.length; i += 2) {
			odds[i] = Math.round(10.0F * (Integer) odds[i] * phase.favours((Weather) odds[i - 1]));
			total += (Integer) odds[i];
		}
		int roll = random.nextInt(total);
		for (int i = 0; i < odds.length; i += 2) {
			roll -= (Integer) odds[i + 1];
			if (roll < 0) {
				return (Weather) odds[i];
			}
		}
		return Weather.CLEAR;
	}

	static void start(ServerLevel level, SeasonData data, Weather weather, float severity, int ticks) {
		data.setWeather(weather, severity, ticks);
		float clouds = weather.cloudiness(severity);
		if (level.getRandom().nextInt(8) == 0 && !weather.isDangerous(severity)) {
			// Now and then it rains while the sun shines, or the sky stays grey without a drop.
			clouds = weather.wet ? 0.35F : 0.85F;
		}
		data.setCloudiness(clouds);
		int time = ticks + VANILLA_MARGIN;
		level.setWeatherParameters(weather.wet ? 0 : time, time, weather.wet, weather.thunders());
		if (weather.isDangerous(severity)) {
			for (ServerPlayer player : level.players()) {
				player.displayClientMessage(Component.translatable("livingseasons.message.warning", weather.describe(severity)), true);
			}
		}
	}

	/** Hailstones hurt everyone without a roof. Peas only rattle, stones the size of eggs are deadly. */
	private static void hail(ServerLevel level, float severity) {
		if (severity < 0.25F || level.getGameTime() % Math.round(70.0F - 40.0F * severity) != 0L) {
			return;
		}
		Set<LivingEntity> hit = new HashSet<>();
		for (ServerPlayer player : level.players()) {
			hit.addAll(level.getEntitiesOfClass(LivingEntity.class, player.getBoundingBox().inflate(HAIL_RADIUS)));
		}
		for (LivingEntity entity : hit) {
			if (level.getRandom().nextInt(3) != 0) {
				strike(level, entity, severity);
			}
		}
	}

	/** Covers the ground around players with hailstones. */
	private static void whiten(ServerLevel level, float severity) {
		// Wait until the cloud is overhead.
		if (!level.isRaining()) {
			return;
		}
		RandomSource random = level.getRandom();
		int tries = 4 + Math.round(24.0F * severity);
		for (ServerPlayer player : level.players()) {
			for (int i = 0; i < tries; i++) {
				int x = player.getBlockX() + random.nextInt(GROUND_RADIUS * 2 + 1) - GROUND_RADIUS;
				int z = player.getBlockZ() + random.nextInt(GROUND_RADIUS * 2 + 1) - GROUND_RADIUS;
				if (random.nextInt(3) == 0 && Snow.isLoaded(level, x, z)) {
					scatter(level, x, z, severity);
				}
			}
		}
	}

	/** Drops a few hailstones on a column. Light hail leaves single stones, dreadful hail a white cover. */
	public static boolean scatter(ServerLevel level, int x, int z, float severity) {
		BlockPos pos = Snow.ground(level, x, z);
		BlockState state = level.getBlockState(pos);
		int most = 1 + Math.round((HailstonesBlock.MOST - 1) * severity);
		if (state.is(SeasonBlocks.HAILSTONES)) {
			int amount = state.getValue(HailstonesBlock.AMOUNT);
			if (amount >= most) {
				return false;
			}
			level.setBlockAndUpdate(pos, state.setValue(HailstonesBlock.AMOUNT, amount + 1));
			return true;
		}
		BlockState stones = SeasonBlocks.HAILSTONES.defaultBlockState();
		if (!state.isAir() || !stones.canSurvive(level, pos) || Climate.warmth(level, pos) >= Climate.MELTING) {
			return false;
		}
		level.setBlockAndUpdate(pos, stones);
		return true;
	}

	/** @return whether the hailstone hurt */
	public static boolean strike(ServerLevel level, LivingEntity entity, float severity) {
		BlockPos pos = BlockPos.containing(entity.getEyePosition());
		if (!Climate.isOutside(level, pos) || entity.isInWater()
				// Animals get bruised, but a herd should not die in a storm.
				|| !(entity instanceof Player) && entity.getHealth() <= entity.getMaxHealth() * 0.4F) {
			return false;
		}
		float damage = 0.5F + 4.0F * severity * severity;
		ItemStack helmet = entity.getItemBySlot(EquipmentSlot.HEAD);
		if (!helmet.isEmpty()) {
			helmet.hurtAndBreak(1 + Math.round(severity * 2.0F), entity, EquipmentSlot.HEAD);
			damage *= 0.25F;
		}
		return entity.hurt(level.damageSources().source(HAIL_DAMAGE), damage);
	}

	/** A bad thunderstorm flashes all around, on top of the lightning that vanilla sends. */
	private static void flash(ServerLevel level, float severity) {
		RandomSource random = level.getRandom();
		if (level.players().isEmpty() || random.nextInt(Math.round(700.0F - 580.0F * severity)) != 0) {
			return;
		}
		BlockPos near = level.players().get(random.nextInt(level.players().size())).blockPosition();
		int x = near.getX() + random.nextInt(161) - 80;
		int z = near.getZ() + random.nextInt(161) - 80;
		LightningBolt bolt = Snow.isLoaded(level, x, z) ? EntityType.LIGHTNING_BOLT.create(level) : null;
		if (bolt != null) {
			bolt.moveTo(x + 0.5, Snow.ground(level, x, z).getY(), z + 0.5);
			bolt.setVisualOnly(true);
			level.addFreshEntity(bolt);
		}
	}
}
