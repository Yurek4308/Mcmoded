package io.github.yurek4308.livingseasons;

import com.mojang.serialization.Codec;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentTarget;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Watches players for the advancements that no single moment decides: a whole deep winter, a whole year, ten minutes
 * in the nether, a sled faster than a horse, a look at the aurora. Everything but the sled is checked once a second.
 * What takes long is remembered with the player, so that it survives leaving the game.
 */
public final class Feats {
	private static final int INTERVAL = 20;
	/** The fastest horses run about 14 blocks a second. */
	private static final double HORSE = 0.71;
	/** Ticks in a row a sled has to be that fast, so that a single jolt does not count. */
	private static final int FAST_TICKS = 10;
	private static final int NETHER_SECONDS = 600;
	/** Above this share of heat {@link Body} begins to slow a player down. */
	private static final float OVERHEATED = 0.45F;
	/** Pitch of somebody who looks up at the sky; negative is up. */
	private static final float LOOKING_UP = -20.0F;
	private static final double TORNADO_SEEN = 64.0;
	private static final double TORNADO_GONE = 128.0;
	private static final float SANDSTORM = 0.45F;
	/** A whole year in the units of {@link SeasonData#year}. */
	private static final float YEAR = 4.0F;
	/** Days. Away for longer, or the year jumped further, and it no longer counts as having been there. */
	private static final float ABSENCE = 0.75F;

	/** When the present unbroken stay in the deep winter began, and when the player was last seen in it. Lost on death. */
	@SuppressWarnings("deprecation")
	private static final AttachmentType<List<Float>> WINTER = AttachmentRegistry.<List<Float>>builder().persistent(Codec.FLOAT.listOf())
			.buildAndRegister(LivingSeasons.id("deep_winter_stay"));
	/** Where in the year the player was last seen, and how much of a year they have been there. */
	@SuppressWarnings("deprecation")
	private static final AttachmentType<List<Float>> LIVED = AttachmentRegistry.<List<Float>>builder().persistent(Codec.FLOAT.listOf()).copyOnDeath()
			.buildAndRegister(LivingSeasons.id("year_lived"));
	/** Seconds in the nether since the heat last got too much. Lost on death. */
	@SuppressWarnings("deprecation")
	private static final AttachmentType<Integer> NETHER = AttachmentRegistry.<Integer>builder().persistent(Codec.INT)
			.buildAndRegister(LivingSeasons.id("cool_nether_seconds"));

	/** Players an avalanche has swept along and who have yet to come out of it alive. */
	private static final Set<UUID> SWEPT = new HashSet<>();
	private static final Set<UUID> SAW_TORNADO = new HashSet<>();
	private static final Map<UUID, Integer> FAST = new HashMap<>();

	private Feats() {
	}

	static void init() {
		SeasonTriggers.init();
		ServerTickEvents.END_SERVER_TICK.register(Feats::tick);
		ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> forget(entity.getUUID()));
		ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> forget(handler.player.getUUID()));
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
			SWEPT.clear();
			SAW_TORNADO.clear();
			FAST.clear();
		});
	}

	/** An avalanche caught this player. Whether they come out of it alive is seen once it has stopped. */
	public static void sweptAway(ServerPlayer player) {
		SWEPT.add(player.getUUID());
	}

	private static void forget(UUID player) {
		SWEPT.remove(player);
		SAW_TORNADO.remove(player);
		FAST.remove(player);
	}

	private static void tick(MinecraftServer server) {
		for (ServerPlayer player : server.getPlayerList().getPlayers()) {
			sled(player);
		}
		if (server.getTickCount() % INTERVAL == 0) {
			for (ServerPlayer player : server.getPlayerList().getPlayers()) {
				check(player);
			}
		}
	}

	/** What is looked at once a second. Public for the tests. */
	public static void check(ServerPlayer player) {
		if (!player.isAlive() || player.isSpectator()) {
			return;
		}
		SeasonData data = SeasonData.get(player.server.overworld());
		float year = data.year();
		float day = 1.0F / (float) Math.max(SeasonConfig.get().daysPerSeason, 1.0);
		winter(player, year, day);
		year(player, year, day);
		nether(player);
		body(player);
		if (player.level().dimension() == Level.OVERWORLD) {
			outside(player, data);
		}
	}

	private static void sled(ServerPlayer player) {
		if (player.getVehicle() instanceof SledEntity sled && sled.speed() > HORSE) {
			if (FAST.merge(player.getUUID(), 1, Integer::sum) >= FAST_TICKS) {
				SeasonTriggers.happened(player, "faster_than_a_horse");
			}
		} else if (!FAST.isEmpty()) {
			FAST.remove(player.getUUID());
		}
	}

	/** Whoever is there, alive, from the first day of the deep winter to the thaw has lived through it. */
	private static void winter(ServerPlayer player, float year, float day) {
		AttachmentTarget target = (AttachmentTarget) player;
		List<Float> stay = target.getAttached(WINTER);
		boolean known = stay != null && stay.size() == 2;
		Phase phase = Phase.at(year);
		if (phase == Phase.DEEP_WINTER) {
			boolean fresh = !known || year < stay.get(1) || year - stay.get(1) > ABSENCE * day;
			target.setAttached(WINTER, List.of(fresh ? year : stay.get(0), year));
		} else if (stay != null) {
			target.removeAttached(WINTER);
			if (known && phase == Phase.WINTER_THAW && stay.get(0) <= Phase.DEEP_WINTER.begins() + ABSENCE * day
					&& Phase.WINTER_THAW.begins() - stay.get(1) <= ABSENCE * day) {
				SeasonTriggers.happened(player, "deep_winter");
			}
		}
	}

	/** Adds up the time a player is in the world, as the year goes on. Jumps of the calendar do not count. */
	private static void year(ServerPlayer player, float year, float day) {
		AttachmentTarget target = (AttachmentTarget) player;
		List<Float> lived = target.getAttached(LIVED);
		float total = 0.0F;
		if (lived != null && lived.size() == 2) {
			float passed = Mth.positiveModulo(year - lived.get(0), YEAR);
			total = lived.get(1) + (passed <= ABSENCE * day ? passed : 0.0F);
		}
		total = Math.min(total, YEAR);
		target.setAttached(LIVED, List.of(year, total));
		if (total >= YEAR) {
			SeasonTriggers.happened(player, "whole_year");
		}
	}

	private static void nether(ServerPlayer player) {
		if (player.level().dimension() != Level.NETHER) {
			return;
		}
		AttachmentTarget target = (AttachmentTarget) player;
		Integer before = target.getAttached(NETHER);
		int seconds = Body.swelter(player) < OVERHEATED ? (before == null ? 0 : before) + 1 : 0;
		target.setAttached(NETHER, seconds);
		if (seconds >= NETHER_SECONDS) {
			SeasonTriggers.happened(player, "cool_head_in_the_nether");
		}
	}

	private static void body(ServerPlayer player) {
		if (Clothes.FROM_HEAD_TO_FOOT.stream().allMatch(kind -> Wardrobe.wears(player, kind))) {
			SeasonTriggers.happened(player, "dressed_from_head_to_foot");
		}
		if (Wardrobe.wears(player, Clothes.UNDER)) {
			SeasonTriggers.happened(player, "undersuit");
		}
		if (Wardrobe.worn(player, Clothes.HAT).is(SeasonItems.STRAW_HAT) && Wardrobe.worn(player, Clothes.SCARF).is(SeasonItems.LINEN_SHIRT)
				&& Wardrobe.worn(player, Clothes.BOOTS).is(SeasonItems.SANDALS)) {
			SeasonTriggers.happened(player, "summer_clothes");
		}
		if (Body.isHardened(player)) {
			SeasonTriggers.happened(player, "hardened");
		}
		if (SWEPT.contains(player.getUUID()) && !Avalanche.isAnyRunning()) {
			SWEPT.remove(player.getUUID());
			SeasonTriggers.happened(player, "avalanche");
		}
	}

	/** What the weather and the sky do to somebody in the open. */
	private static void outside(ServerPlayer player, SeasonData data) {
		ServerLevel level = player.serverLevel();
		BlockPos eye = BlockPos.containing(player.getEyePosition());
		boolean outside = Climate.isOutside(level, eye);
		Biome.Precipitation falling = level.getBiome(eye).value().getPrecipitationAt(eye);
		Weather weather = data.weather();
		if (outside && (weather == Weather.SNOWFALL || weather == Weather.BLIZZARD) && falling == Biome.Precipitation.SNOW) {
			SeasonTriggers.happened(player, "first_snow");
		}
		if (outside && data.sky() != SkyShow.NONE && player.getXRot() < LOOKING_UP) {
			SeasonTriggers.happened(player, data.sky() == SkyShow.RAINBOW ? "rainbow" : "aurora");
		}
		if (weather == Weather.HAIL && !outside && falling == Biome.Precipitation.RAIN && nearTheOpen(level, eye)) {
			SeasonTriggers.happened(player, "hid_from_hail");
		}
		if (outside && weather == Weather.SANDSTORM && Sandstorm.strengthAt(level, eye) >= SANDSTORM) {
			SeasonTriggers.happened(player, "sandstorm");
		}
		if (level.getBlockState(player.blockPosition()).is(SeasonBlocks.FLOOD_WATER)) {
			SeasonTriggers.happened(player, "flood");
		}
		tornado(player, level, weather);
	}

	/** Under a roof, but with the open sky a few steps away: in a doorway, under a tree, below a balcony. */
	private static boolean nearTheOpen(ServerLevel level, BlockPos eye) {
		for (Direction side : Direction.Plane.HORIZONTAL) {
			if (Climate.isOutside(level, eye.relative(side, 3))) {
				return true;
			}
		}
		return false;
	}

	/** Whoever has seen a tornado close by and is still alive when it is gone has lived through it. */
	private static void tornado(ServerPlayer player, ServerLevel level, Weather weather) {
		boolean seen = SAW_TORNADO.contains(player.getUUID());
		if (weather != Weather.TORNADO && !seen) {
			return;
		}
		double reach = seen ? TORNADO_GONE : TORNADO_SEEN;
		List<TornadoEntity> near = level.getEntities(SeasonEntities.TORNADO, player.getBoundingBox().inflate(reach), tornado -> true);
		if (!seen && near.stream().anyMatch(player::hasLineOfSight)) {
			SAW_TORNADO.add(player.getUUID());
		} else if (seen && near.isEmpty()) {
			SAW_TORNADO.remove(player.getUUID());
			SeasonTriggers.happened(player, "lived_through_a_tornado");
		}
	}
}
