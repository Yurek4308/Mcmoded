package io.github.yurek4308.livingseasons;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.server.MinecraftServer;

/** What the woods and meadows give through the year: birch sap. */
public final class Nature {
	private static final int INTERVAL = 100;

	private Nature() {
	}

	static void init() {
		BirchSap.init();
		ServerTickEvents.END_SERVER_TICK.register(Nature::tick);
	}

	private static void tick(MinecraftServer server) {
		if (server.getTickCount() % INTERVAL == 0 && !BirchSap.isSeason(SeasonClock.year())) {
			NatureData.get(server.overworld()).forgetSap();
		}
	}
}
