package io.github.yurek4308.livingseasons;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonParseException;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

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
	/** Leaves fall in autumn and grow back in spring. */
	public boolean fallingLeaves = true;
	/** Seasonal weather with fog, hail, heat waves and blizzards. Switch off to keep vanilla weather. */
	public boolean weather = true;
	/** Blizzards and icy water freeze players who are far from a fire. */
	public boolean freezingPlayers = true;
	/** Hail hurts everyone without a roof. */
	public boolean hailHurts = true;
	/** Heavy hail also smashes glass. */
	public boolean hailBreaksGlass = false;
	/** Leaves that should never fall, such as "somemod:strange_leaves". */
	public List<String> evergreenLeaves = new ArrayList<>();
	/** Leaves that should fall in autumn even though the mod thinks otherwise. */
	public List<String> deciduousLeaves = new ArrayList<>();
	/** Wind moves snow into drifts behind houses and hills. */
	public boolean wind = true;
	/** A snowball or an explosion can bring down a snowy slope. */
	public boolean avalanches = true;
	/** River ice breaks under sprinting players. */
	public boolean thinIce = true;
	/** Rivers rise in spring and flood low fields. */
	public boolean floods = true;
	/** Lightning sets dry grass on fire in late summer. Trees and buildings never burn from it. */
	public boolean wildfires = true;
	/** How many blocks of grass one fire can burn. */
	public int wildfireSize = 4000;
	/** Rain and melting snow leave patches of mud that slow everybody down. */
	public boolean mud = true;
	/** Rainbows after rain and northern lights on cold clear nights. */
	public boolean skyShows = true;
	/** Tornadoes, the rarest and worst weather. */
	public boolean tornadoes = true;
	/** Whether a severe tornado may tear thatch, fences, glass and the like out of buildings. */
	public boolean tornadoBreaksBlocks = false;

	public static SeasonConfig get() {
		return instance;
	}

	private static Path file() {
		return FabricLoader.getInstance().getConfigDir().resolve(LivingSeasons.MOD_ID + ".json");
	}

	static void save() {
		try {
			Files.createDirectories(file().getParent());
			Files.writeString(file(), GSON.toJson(instance));
		} catch (IOException e) {
			LivingSeasons.LOGGER.error("Could not write {}", file(), e);
		}
	}

	static void load() {
		Path file = file();
		try {
			if (Files.exists(file)) {
				SeasonConfig loaded = GSON.fromJson(Files.readString(file), SeasonConfig.class);
				if (loaded != null) {
					instance = loaded;
				}
			}
			// Written back every time, so that settings added by an update show up too.
			save();
		} catch (IOException | JsonParseException e) {
			LivingSeasons.LOGGER.error("Could not read {}, using default settings", file, e);
		}
		instance.daysPerSeason = Math.clamp(instance.daysPerSeason, 0.05, 1000.0);
		instance.maxSnowLayers = Math.clamp(instance.maxSnowLayers, 1, 8);
		if (instance.evergreenLeaves == null) {
			instance.evergreenLeaves = new ArrayList<>();
		}
		if (instance.deciduousLeaves == null) {
			instance.deciduousLeaves = new ArrayList<>();
		}
		instance.wildfireSize = Math.clamp(instance.wildfireSize, 0, 100000);
		instance.changeSpeed = Math.clamp(instance.changeSpeed, 0.0, 20.0);
	}
}
