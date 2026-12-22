package io.github.yurek4308.livingseasons;

import io.github.yurek4308.livingseasons.mixin.MobAccessor;
import net.fabricmc.fabric.api.entity.event.v1.EntitySleepEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.SpawnPlacements;
import net.minecraft.world.entity.ai.goal.GoalSelector;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.levelgen.Heightmap;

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
	/** Without monsters it stays light enough for the land to be safe, but daylight sensors and bees notice. */
	private static final int DIMMED = 4;
	/** Darker than a night, so that monsters come out more readily than they do at night. */
	private static final int DARK = 13;
	/** Every so many ticks of the darkest part more monsters crawl out near everybody, up to a crowd. */
	private static final int HORDE_TICKS = 30;
	private static final int CROWD = 16;
	private static final int NEAREST = 18;
	private static final int FARTHEST = 40;
	private static final EntityType<?>[] HORDE = {EntityType.ZOMBIE, EntityType.ZOMBIE, EntityType.SKELETON, EntityType.SPIDER, EntityType.CREEPER, EntityType.HUSK};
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
			if (SeasonConfig.get().eclipseMonsters && level.getGameTime() % HORDE_TICKS == 0 && darkness(level, 0.0F) > 0.8F) {
				summonMonsters(level);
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

	/** In the dark of an eclipse monsters crawl out on the open land, but never where a lamp burns. */
	static void summonMonsters(ServerLevel level) {
		if (level.getDifficulty() == Difficulty.PEACEFUL || !level.getGameRules().getBoolean(GameRules.RULE_DOMOBSPAWNING)) {
			return;
		}
		for (ServerPlayer player : level.players()) {
			if (!player.isSpectator() && !player.isCreative()) {
				summonNear(level, player);
			}
		}
	}

	/** Tries a few places around somebody, unless enough monsters are about already. */
	public static boolean summonNear(ServerLevel level, ServerPlayer player) {
		if (level.getEntitiesOfClass(Monster.class, player.getBoundingBox().inflate(FARTHEST + 8.0)).size() >= CROWD) {
			return false;
		}
		RandomSource random = level.getRandom();
		for (int attempt = 0; attempt < 4; attempt++) {
			double angle = random.nextDouble() * Math.PI * 2.0;
			int distance = NEAREST + random.nextInt(FARTHEST - NEAREST);
			int x = Mth.floor(player.getX() + Math.cos(angle) * distance);
			int z = Mth.floor(player.getZ() + Math.sin(angle) * distance);
			if (level.getChunkSource().getChunkNow(x >> 4, z >> 4) == null) {
				continue;
			}
			BlockPos pos = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, new BlockPos(x, 0, z));
			EntityType<?> type = HORDE[random.nextInt(HORDE.length)];
			if (level.getBrightness(LightLayer.BLOCK, pos) > 0 || !level.getFluidState(pos).isEmpty() || !level.getFluidState(pos.below()).isEmpty()
					|| !SpawnPlacements.isSpawnPositionOk(type, level, pos) || !level.noCollision(type.getSpawnAABB(x + 0.5, pos.getY(), z + 0.5))) {
				continue;
			}
			if (type.create(level) instanceof Mob mob) {
				mob.moveTo(x + 0.5, pos.getY(), z + 0.5, random.nextFloat() * 360.0F, 0.0F);
				mob.finalizeSpawn(level, level.getCurrentDifficultyAt(pos), MobSpawnType.EVENT, null);
				level.addFreshEntityWithPassengers(mob);
				return true;
			}
		}
		return false;
	}

	static void begin(ServerLevel level) {
		SeasonData weather = SeasonData.get(level);
		int length = Happening.ECLIPSE.rise + TOTALITY + Happening.ECLIPSE.fall;
		// No cloud may spoil it.
		weather.setWeatherTicks(Math.max(weather.weatherTicks(), length + 200));
		Happenings.start(level.getServer(), Happening.ECLIPSE, TOTALITY);
	}
}
