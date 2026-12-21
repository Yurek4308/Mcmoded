package io.github.yurek4308.livingseasons;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;

/** Lets rare events begin and end, and tells everybody about them. */
public final class Happenings {
	/** The first days belong to the player alone. */
	private static final long QUIET_BEGINNING = 48000L;

	private Happenings() {
	}

	static void init() {
		PayloadTypeRegistry.playS2C().register(HappeningPayload.TYPE, HappeningPayload.CODEC);
		// Loading the data sets the times again.
		ServerLifecycleEvents.SERVER_STARTED.register(server -> HappeningData.get(server.overworld()));
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> forget());
		ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> tell(handler.player));
		ServerTickEvents.END_SERVER_TICK.register(Speed.timed(Happenings::tick));
		Eclipse.init();
		Meteors.init();
		NetherLife.init();
		EndLife.init();
	}

	private static void tick(MinecraftServer server) {
		if (!server.tickRateManager().runsNormally() || !SeasonClock.isRunning()) {
			return;
		}
		ServerLevel overworld = server.overworld();
		Eclipse.tick(overworld, HappeningData.get(overworld));
		Meteors.tick(overworld, HappeningData.get(overworld));
		BallLightning.tick(overworld);
		NetherLife.tick(server.getLevel(Level.NETHER));
		EndLife.tick(server.getLevel(Level.END));
	}

	/** Back to a world where nothing happens. */
	public static void forget() {
		for (Happening happening : Happening.values()) {
			happening.clear();
		}
	}

	/** @param ticks how long it keeps its full strength */
	static void start(MinecraftServer server, Happening happening, int ticks) {
		long now = server.overworld().getGameTime();
		happening.set(now, now + happening.rise + ticks + happening.fall);
		changed(server);
		announce(server, happening, "begins");
	}

	/** Ends it soon, but not from one moment to the next. */
	static boolean stop(MinecraftServer server, Happening happening) {
		long now = server.overworld().getGameTime();
		if (happening.end() <= now) {
			return false;
		}
		float strength = Math.min(1.0F, (now - happening.begin()) / (float) happening.rise);
		happening.set(Math.min(happening.begin(), now - happening.rise), Math.min(happening.end(), now + Math.round(happening.fall * strength)));
		changed(server);
		return true;
	}

	/** Ends it at once. */
	static void cancel(MinecraftServer server, Happening happening) {
		happening.clear();
		changed(server);
	}

	private static void changed(MinecraftServer server) {
		HappeningData.get(server.overworld()).setDirty();
		for (ServerPlayer player : server.getPlayerList().getPlayers()) {
			tell(player);
		}
	}

	private static void tell(ServerPlayer player) {
		if (ServerPlayNetworking.canSend(player, HappeningPayload.TYPE)) {
			ServerPlayNetworking.send(player, HappeningPayload.now());
		}
	}

	/** A line above the hotbar for everybody in that world. */
	static void announce(MinecraftServer server, Happening happening, String what) {
		for (ServerPlayer player : server.getPlayerList().getPlayers()) {
			if (player.level().dimension() == happening.world) {
				player.displayClientMessage(Component.translatable("livingseasons.message." + happening.id + "." + what), true);
			}
		}
	}

	/** Rolls the dice for something that should come once in so many rolls, if the settings leave it at that. */
	static boolean comesNow(ServerLevel level, float rolls) {
		return level.getGameTime() > QUIET_BEGINNING && roll(level.getRandom(), rolls);
	}

	static boolean roll(RandomSource random, float rolls) {
		return random.nextFloat() * rolls < SeasonConfig.get().rareEvents;
	}
}
