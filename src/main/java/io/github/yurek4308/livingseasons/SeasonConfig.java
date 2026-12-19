package io.github.yurek4308.livingseasons;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonParseException;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/** Settings from config/livingseasons.json. */
public final class SeasonConfig {
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static SeasonConfig instance = new SeasonConfig();

	/** Length of one season in Minecraft days. */
	public double daysPerSeason = 8.0;
	/** Deepest snow that builds up during snowfall, 1 to 8 layers. */
	public int maxSnowLayers = 8;
	/** How fast snow and ice appear and melt. 2 is twice as fast; lower it if the game lags. */
	public double changeSpeed = 1.0;
	public boolean freezeWater = true;
	/** Crops and saplings under the open sky stop growing in the cold. */
	public boolean winterStopsGrowth = true;

	public static SeasonConfig get() {
		return instance;
	}

	static void load() {
		Path file = FabricLoader.getInstance().getConfigDir().resolve(LivingSeasons.MOD_ID + ".json");
		try {
			if (Files.exists(file)) {
				SeasonConfig loaded = GSON.fromJson(Files.readString(file), SeasonConfig.class);
				if (loaded != null) {
					instance = loaded;
				}
			} else {
				Files.createDirectories(file.getParent());
				Files.writeString(file, GSON.toJson(instance));
			}
		} catch (IOException | JsonParseException e) {
			LivingSeasons.LOGGER.error("Could not read {}, using default settings", file, e);
		}
		instance.daysPerSeason = Math.clamp(instance.daysPerSeason, 0.05, 1000.0);
		instance.maxSnowLayers = Math.clamp(instance.maxSnowLayers, 1, 8);
		instance.changeSpeed = Math.clamp(instance.changeSpeed, 0.0, 20.0);
	}
}
