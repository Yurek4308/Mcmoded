package io.github.yurek4308.livingseasons;

import io.github.yurek4308.livingseasons.mixin.FishingHookAccessor;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.projectile.FishingHook;

/**
 * The outdoors of 1.9: freezing rain, igloos, skates, ice fishing, hot springs, meltwater and drifting ice, apple trees, the animals
 * through the year, a thermos, a sleeping bag, a weather vane, an ice house and food that goes off in the heat.
 */
public final class OutdoorLife {
	private OutdoorLife() {
	}

	static void init() {
		WinterThings.init();
		MoreParticles.init();
		IceFishing.init();
		HotSprings.init();
		Igloos.init();
		Gear.init();
		Orchard.init();
		ColdThings.init();
		HomeThings.init();
		UseBlockCallback.EVENT.register(SnowBricks::cut);
		ServerTickEvents.END_SERVER_TICK.register(Speed.timed(OutdoorLife::tick));
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
			Skates.forget();
			Gales.forget();
			Rooms.forget();
		});
	}

	private static void tick(MinecraftServer server) {
		ServerLevel overworld = server.overworld();
		if (!overworld.tickRateManager().runsNormally()) {
			return;
		}
		Glaze.tick(overworld);
		Meltwater.tick(overworld);
		Orchard.tick(overworld);
		Animals.tick(overworld);
		if (overworld.getGameTime() % 40L == 21L) {
			VillageChores.tick(overworld);
		}
		for (ServerPlayer player : server.getPlayerList().getPlayers()) {
			Skates.tick(player);
			Skis.tick(player);
			int beat = player.tickCount + player.getId();
			if (beat % 20 == 0) {
				Gales.tick(player);
			}
			if (beat % 40 == 7) {
				CaveFrost.tick(player);
			}
			if (beat % 60 == 13) {
				FrozenFalls.tick(player);
			}
			if (player.tickCount % 10 == 0) {
				bite(player);
			}
			if (player.tickCount % 40 == 0 && player.isInWater() && HotSprings.isHotWater(player.level(), player.blockPosition())
					&& Climate.outdoorTemperature(player.level(), player.blockPosition()) < 0.0F) {
				SeasonTriggers.happened(player, "hot_spring");
			}
			if (player.tickCount % 400 == 0) {
				Gear.coolDown(player);
				Spoiling.tick(player);
			}
		}
	}

	/**
	 * Fish bite best at dawn and at dusk: the wait for them is half as long. In spring they bite well in the shallows, where
	 * they come to spawn; in autumn they have gone deep, and near the shore one waits longer.
	 */
	private static void bite(ServerPlayer player) {
		FishingHook hook = player.fishing;
		if (hook == null || !hook.isInWater()) {
			return;
		}
		long time = player.level().getDayTime() % 24000L;
		float faster = time > 11500L && time < 13600L || time > 22600L || time < 900L || IceFishing.isHole(player.serverLevel(), hook.blockPosition()) ? 2.0F : 1.0F;
		faster *= Spawning.bites(SeasonClock.year(), Spawning.depth(player.serverLevel(), hook.blockPosition()));
		FishingHookAccessor waiting = (FishingHookAccessor) hook;
		int left = waiting.livingseasons$timeUntilLured();
		// The game counts the wait down by one each tick: ten ticks have passed since the last look.
		int more = Math.round(10.0F * (faster - 1.0F));
		if (more > 0 && left > 20) {
			waiting.livingseasons$setTimeUntilLured(Math.max(20, left - more));
		} else if (more < 0 && left > 0) {
			waiting.livingseasons$setTimeUntilLured(left - more);
		}
	}
}
