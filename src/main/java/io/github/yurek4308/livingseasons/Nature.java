package io.github.yurek4308.livingseasons;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.server.MinecraftServer;

/** What the woods and meadows give through the year: birch sap, mushrooms and berries and honey, and misty mornings. */
public final class Nature {
	private static final int INTERVAL = 20;
	private static final long DAY = 24000L;

	private static long lastTime = -1L;

	private Nature() {
	}

	static void init() {
		BirchSap.init();
		Forage.init();
		MorningMist.init();
		Honey.init();
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
			lastTime = -1L;
			MorningMist.forget();
		});
		ServerTickEvents.END_SERVER_TICK.register(Speed.timed(Nature::tick));
	}

	private static void tick(MinecraftServer server) {
		if (server.getTickCount() % INTERVAL != 0 || !server.overworld().tickRateManager().runsNormally()) {
			return;
		}
		NatureData data = NatureData.get(server.overworld());
		if (!BirchSap.isSeason(SeasonClock.year())) {
			data.forgetSap();
		}
		long now = server.overworld().getDayTime();
		long passed = now - lastTime;
		if (lastTime >= 0L && passed > 0L) {
			Forage.watchTheRain(data, Math.min(passed, DAY));
		}
		lastTime = now;
		MorningMist.tick(server.overworld(), data, INTERVAL);
	}
}
