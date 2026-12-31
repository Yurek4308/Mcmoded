package io.github.yurek4308.livingseasons;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import net.fabricmc.loader.api.FabricLoader;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Settings from config/livingseasons.json. */
public final class SeasonConfig {
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static SeasonConfig instance = new SeasonConfig();
	/** The player's own settings of the world, put aside while playing on somebody else's server. */
	@Nullable
	private static JsonObject own;

	/** Length of one season in Minecraft days. */
	public double daysPerSeason = 8.0;
	/** Deepest snow that builds up during snowfall, 1 to 8 layers. */
	public int maxSnowLayers = 8;
	/** How fast snow and ice appear and melt. 2 is twice as fast; lower it if the game lags. */
	public double changeSpeed = 1.0;
	public boolean freezeWater = true;
	/** Newly loaded land, and land too far away for the weather to be worked out, gets the snow of the land around. */
	public boolean distantSnow = true;
	/**
	 * How far around falling snow and rain are drawn, in blocks: 10 as in the game itself, up to 64. The game itself draws
	 * them up to 15 blocks around; the mod draws them further. It had another name while 15 was as far as it went.
	 */
	public int snowfallDistance = 64;
	/** How long the weather lasts: 1 is as short as before 1.11, 2.5 two and a half times as long. */
	public double weatherLength = 2.5;
	/** Heat fills a closed room and stays in it, instead of only warming the blocks next to a fire. */
	public boolean roomHeat = true;
	/** The eyes mist over for a moment on coming in from a hard frost into the warmth. */
	public boolean lensFog = true;
	/** Crops and saplings under the open sky stop growing in the cold. */
	public boolean winterStopsGrowth = true;
	/** Short days and long nights in winter, long days in summer. */
	public boolean dayLength = true;
	/** Herds have their young in spring, and hardly any in winter. */
	public boolean seasonalYoung = true;
	/** Each crop grows in its own season, and pumpkins and melons set fruit only from late summer. */
	public boolean cropSeasons = true;
	/** In winter herds need hay: cows give no milk and shorn sheep grow no wool without it. */
	public boolean hayForHerds = true;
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
	/** Icicles grow under eaves in winter. When it thaws they drip and fall. */
	public boolean icicles = true;
	/** Falling icicles hurt. */
	public boolean iciclesHurt = true;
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
	/** How often eclipses, meteorites and the like come. 1 is every few weeks of the game, 0 is never. */
	public double rareEvents = 1.0;
	/** Now and then the moon covers the sun at noon. */
	public boolean eclipses = true;
	/** Monsters come out in the darkness of an eclipse. */
	public boolean eclipseMonsters = true;
	/** Rocks fall from the evening sky, far from anything that somebody has built. */
	public boolean meteorites = true;
	/** Strong thunderstorms bring ball lightning now and then. */
	public boolean ballLightning = true;
	/** The Nether has seasons too: spores, great heat, ash and cool days. */
	public boolean netherSeasons = true;
	/** Storms of ash in the Nether, most of them in autumn. */
	public boolean ashStorms = true;
	/** The End has its times too: quiet, and the bloom of the chorus trees. */
	public boolean endSeasons = true;
	/** Stars fall in the End, most of them in autumn and winter. */
	public boolean starStorms = true;
	/** Tornadoes, the rarest and worst weather. */
	public boolean tornadoes = true;
	/** Drops, dust, frost, snow and leaves on windows. */
	public boolean windowEffects = true;
	/** Dots per block for what is on the windows: 16, 32, 64 or 128. 0 follows the resource pack. */
	public int windowDetail = 0;
	/** Drawing with snow and mud, and the blots that thrown balls leave. */
	public boolean drawing = true;
	/** Footprints in snow, mud and sand. */
	public boolean footprints = true;
	/** Own sounds for rain and for steps in snow, mud, water and leaves. */
	public boolean weatherSounds = true;
	/** Dots per block for the pictures of this mod: 16, 32 or 64. 0 follows the resource pack. */
	public int textureDetail = 0;
	/** Bushier trees, with leaves that stick out of their blocks. Switch off if the game lags in forests. */
	public boolean bushyLeaves = true;
	/** Clouds that follow the weather. */
	public boolean weatherClouds = true;
	/** Snow that settles on players and animals, and melts in the warmth. */
	public boolean snowOnBodies = true;
	/** Breath in the cold, steam and smoke from anything hot. */
	public boolean breath = true;
	/** Fireflies on summer nights, butterflies by day, moths around lights, and the sound of crickets. */
	public boolean fireflies = true;
	public boolean butterflies = true;
	public boolean crickets = true;
	/** How hard the frost is on players. 2 freezes them twice as fast. */
	public double coldStrength = 1.0;
	/** The blazing sun gives a heatstroke to players who stay in it too long. */
	public boolean overheatingPlayers = true;
	/** The nether is hot too. */
	public boolean netherHeat = true;
	/** Players slowly get used to frost and heat, up to six degrees. */
	public boolean hardening = true;
	/** How hard the heat is on players. 2 is twice as hard. */
	public double heatStrength = 1.0;
	/** 0 for no thirst, 1 for thirst in the heat only, 2 for thirst all year. Another mod with thirst of its own goes first. */
	public int thirst = FabricLoader.getInstance().isModLoaded("dehydration") || FabricLoader.getInstance().isModLoaded("toughasnails") ? 0 : 1;
	/** Animals walk into the shade on hot days. */
	public boolean animalsSeekShade = true;
	/** On winter nights hungry wolves come in packs to the edge of villages. */
	public boolean winterWolves = true;
	/** Hares and foxes turn white for the winter. */
	public boolean winterCoats = true;
	/** Cranes fly south in autumn and come back in spring, and birds nest in the trees. */
	public boolean migratingBirds = true;
	/** In spring fish come into the shallows to spawn and bite better; in autumn they go deep. */
	public boolean spawningFish = true;
	/** Midges by marshes on summer evenings, which smoke keeps away. */
	public boolean mosquitoes = true;
	/** Brown bears in the forests, which sleep through the winter in their dens. */
	public boolean bears = true;
	/** Wet through in the frost one catches a cold. */
	public boolean colds = true;
	/** On a sunny day the snow dazzles whoever wears no snow goggles. */
	public boolean snowGlare = true;
	/** Camps snowed in, droughts with sunken chests, frost spirits and will-o'-the-wisps. */
	public boolean adventures = true;
	/** Food dearer in winter and cheaper in summer, and the wandering trader brings wares of the season. */
	public boolean seasonalPrices = true;
	/** Columns of light above far lamps and fires on still nights of hard frost. */
	public boolean lightPillars = true;
	/** More stars and the Milky Way on clear frosty nights. */
	public boolean winterStars = true;
	/** Now and then a quiet piece of the season instead of the usual music. */
	public boolean seasonalMusic = true;
	/** In the heat raw meat and fish in the inventory go off, unless ice keeps them cool. Off by default, for those who like it harder. */
	public boolean foodSpoils = false;
	/** Freezing rain now and then, before and after the winter: slippery glaze on everything. */
	public boolean freezingRain = true;
	/** Meltwater runs down sunny slopes in the thaw, and river ice breaks into floes that drift away. */
	public boolean thawStreams = true;
	/** Apple trees blossom in spring, bear in summer and drop their apples in autumn. */
	public boolean appleTrees = true;
	/** Icicles and ice in the mouths of caves in a frost, dripping in the thaw. */
	public boolean caveIce = true;
	/** In a hard frost falling water freezes into columns of ice. */
	public boolean frozenFalls = true;
	/** A gale breaks branches off and now and then fells an old tree. */
	public boolean stormDamage = true;
	/** Villagers sweep the snow off their paths and stack firewood by their houses. */
	public boolean villageChores = true;
	/** In the New Year winter villagers hang lights on fir trees and over doors, and build snowmen by the bell. */
	public boolean festive = true;
	/** Still, shallow water on flat ground freezes into a smooth rink. */
	public boolean rinks = true;
	/** A small picture beside the hotbar that shows how warm one is. */
	public boolean bodyIcon = true;
	/** Whether hats, scarves, mittens and felt boots can be seen on players. */
	public boolean showClothes = true;
	/** Villagers put on hats and scarves in winter and straw hats in summer. */
	public boolean dressedVillagers = true;
	/** Walking the same way again and again treads a path through the snow. */
	public boolean snowPaths = true;
	/** Muddy and wet feet leave prints on clean floors. */
	public boolean dirtyFeet = true;
	/** 0 presses footprints into snow, sand and mud, 1 only paints them, which is easier on slow computers. */
	public int footprintStyle = 0;
	/** Players without boots leave the prints of bare feet. */
	public boolean bareFeet = true;
	/** Loudness of wind, rain and the like, and of steps. 1 is normal. */
	public double weatherVolume = 1.0;
	public double stepVolume = 1.0;
	/** Splashes of everybody who falls into water. A cannonball pushes boats and swimmers away. */
	public boolean splashes = true;
	/** Whoever comes out of the water drips for a while. */
	public boolean dripping = true;
	/** A nap in a hammock by day moves time on to the late afternoon. */
	public boolean hammockNaps = true;

	/** Everybody gets the Book of Seasons the first time they come into the world. */
	public boolean giveGuide = true;
	/** Whether a severe tornado may tear thatch, fences, glass and the like out of buildings. */
	public boolean tornadoBreaksBlocks = false;

	/** Birches give sap in spring. */
	public boolean birchSap = true;
	/** Mushrooms and berries come up in the woods after rain. */
	public boolean forage = true;
	/** What blooms around a hive decides which kind of honey it gives. */
	public boolean kindsOfHoney = true;
	/** Mist on some mornings. */
	public boolean morningMist = true;
	/** Lamps and fires shine through mist and fog as soft glows. */
	public boolean lightsInMist = true;

	/** How many of the mod's particles there are, from a quarter to all of them. */
	public double particles = 1.0;
	/** While the game draws only a few frames per second, the mod shows fewer particles by itself. */
	public boolean autoParticles = true;
	/** The step of the light mode: 0 is everything as the player set it, 1 is balanced, 2 is light. */
	public int lightMode = 0;
	/** What the player had set before the light mode, so that it can be given back exactly. */
	public Map<String, Double> beforeLightMode = new LinkedHashMap<>();
	/** The light mode is suggested only once on a slow computer. */
	public boolean lightModeSuggested = false;

	public static SeasonConfig get() {
		return instance;
	}

	/** Plays by the rules of a server. */
	public static void borrow(JsonObject rules) {
		if (own == null) {
			own = Setting.write(instance);
		}
		Setting.read(rules, instance);
	}

	/** Back to the player's own settings. */
	public static void giveBack() {
		if (own != null) {
			Setting.read(own, instance);
			own = null;
		}
	}

	private static Path file() {
		return FabricLoader.getInstance().getConfigDir().resolve(LivingSeasons.MOD_ID + ".json");
	}

	public static void save() {
		try {
			Files.createDirectories(file().getParent());
			SeasonConfig written = instance;
			if (own != null) {
				written = GSON.fromJson(GSON.toJson(instance), SeasonConfig.class);
				Setting.read(own, written);
			}
			Files.writeString(file(), GSON.toJson(written));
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
		instance.coldStrength = Math.clamp(instance.coldStrength, 0.0, 20.0);
		instance.heatStrength = Math.clamp(instance.heatStrength, 0.0, 20.0);
		instance.rareEvents = Math.clamp(instance.rareEvents, 0.0, 5.0);
		instance.thirst = Math.clamp(instance.thirst, 0, 2);
		instance.textureDetail = instance.textureDetail <= 0 ? 0 : instance.textureDetail < 32 ? 16 : instance.textureDetail < 64 ? 32 : 64;
		instance.weatherVolume = Math.clamp(instance.weatherVolume, 0.0, 2.0);
		instance.snowfallDistance = Math.clamp(instance.snowfallDistance, 5, 64);
		instance.weatherLength = Math.clamp(instance.weatherLength, 0.25, 10.0);
		instance.stepVolume = Math.clamp(instance.stepVolume, 0.0, 2.0);
		instance.particles = Math.clamp(instance.particles, 0.25, 1.0);
		instance.lightMode = Math.clamp(instance.lightMode, 0, 2);
		if (instance.beforeLightMode == null) {
			instance.beforeLightMode = new LinkedHashMap<>();
		}
	}
}
