package io.github.yurek4308.livingseasons;

import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import org.jetbrains.annotations.Nullable;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;

/**
 * One entry of {@link SeasonConfig} that can be changed while the game runs. Those of the world count for everybody on
 * a server, so only operators may change them there. The others only change what one player sees and hears.
 */
public final class Setting {
	/** A page of the settings screen. */
	public enum Page {
		SEASONS, SNOW, DISASTERS, BODY, LOOKS, WINDOWS, SOUNDS, WONDERS
	}

	private static final List<Setting> ALL = new ArrayList<>();
	private static final SeasonConfig DEFAULTS = new SeasonConfig();

	static {
		number(Page.SEASONS, true, "daysPerSeason", 1, 40, 1);
		toggle(Page.SEASONS, true, "weather");
		number(Page.SEASONS, true, "weatherLength", 0.5, 5, 0.25);
		toggle(Page.SEASONS, true, "fallingLeaves");
		toggle(Page.SEASONS, true, "winterStopsGrowth");
		toggle(Page.SEASONS, true, "dayLength");
		toggle(Page.SEASONS, true, "seasonalYoung");
		toggle(Page.SEASONS, true, "cropSeasons");
		toggle(Page.SEASONS, true, "hayForHerds");
		toggle(Page.SEASONS, true, "skyShows");
		toggle(Page.SEASONS, true, "mud");
		toggle(Page.SEASONS, true, "birchSap");
		toggle(Page.SEASONS, true, "forage");
		toggle(Page.SEASONS, true, "kindsOfHoney");
		toggle(Page.SEASONS, true, "morningMist");
		toggle(Page.SEASONS, true, "appleTrees");
		toggle(Page.SEASONS, true, "freezingRain");
		toggle(Page.SEASONS, true, "thawStreams");
		toggle(Page.SEASONS, true, "caveIce");
		toggle(Page.SEASONS, true, "frozenFalls");
		toggle(Page.SEASONS, true, "rinks");
		toggle(Page.SEASONS, true, "stormDamage");
		toggle(Page.SEASONS, true, "villageChores");
		toggle(Page.SEASONS, true, "festive");
		toggle(Page.SEASONS, true, "seasonalPrices");
		toggle(Page.WONDERS, true, "adventures");
		toggle(Page.SEASONS, true, "giveGuide");
		number(Page.SNOW, true, "maxSnowLayers", 1, 8, 1);
		number(Page.SNOW, true, "changeSpeed", 0, 5, 0.25);
		toggle(Page.SNOW, true, "distantSnow");
		number(Page.SNOW, false, "snowfallDistance", 10, 64, 2);
		toggle(Page.SNOW, true, "freezeWater");
		toggle(Page.SNOW, true, "wind");
		toggle(Page.SNOW, true, "snowPaths");
		toggle(Page.SNOW, true, "thinIce");
		toggle(Page.SNOW, true, "icicles");
		toggle(Page.SNOW, true, "iciclesHurt");
		toggle(Page.DISASTERS, true, "avalanches");
		toggle(Page.DISASTERS, true, "floods");
		toggle(Page.DISASTERS, true, "tornadoes");
		toggle(Page.DISASTERS, true, "tornadoBreaksBlocks");
		toggle(Page.DISASTERS, true, "wildfires");
		number(Page.DISASTERS, true, "wildfireSize", 0, 10000, 250);
		toggle(Page.DISASTERS, true, "hailHurts");
		toggle(Page.DISASTERS, true, "hailBreaksGlass");
		toggle(Page.BODY, true, "freezingPlayers");
		toggle(Page.BODY, true, "roomHeat");
		toggle(Page.BODY, false, "lensFog");
		number(Page.BODY, true, "coldStrength", 0.25, 3, 0.25);
		toggle(Page.BODY, true, "overheatingPlayers");
		toggle(Page.BODY, true, "netherHeat");
		number(Page.BODY, true, "heatStrength", 0.25, 3, 0.25);
		choice(Page.BODY, true, "thirst", 0, 1, 2);
		toggle(Page.BODY, true, "hardening");
		toggle(Page.BODY, true, "animalsSeekShade");
		toggle(Page.BODY, true, "winterWolves");
		toggle(Page.BODY, true, "winterCoats");
		toggle(Page.BODY, true, "migratingBirds");
		toggle(Page.BODY, true, "spawningFish");
		toggle(Page.BODY, true, "mosquitoes");
		toggle(Page.BODY, true, "bears");
		toggle(Page.BODY, true, "colds");
		toggle(Page.BODY, false, "snowGlare");
		toggle(Page.BODY, true, "foodSpoils");
		toggle(Page.BODY, true, "splashes");
		toggle(Page.BODY, true, "hammockNaps");
		toggle(Page.BODY, false, "bodyIcon");
		toggle(Page.BODY, false, "showClothes");
		toggle(Page.BODY, false, "dressedVillagers");
		toggle(Page.BODY, false, "snowOnBodies");
		toggle(Page.BODY, false, "breath");
		toggle(Page.BODY, false, "dripping");
		choice(Page.LOOKS, false, "textureDetail", 0, 16, 32, 64);
		toggle(Page.LOOKS, false, "bushyLeaves");
		toggle(Page.LOOKS, false, "weatherClouds");
		toggle(Page.LOOKS, false, "lightsInMist");
		toggle(Page.LOOKS, false, "fireflies");
		toggle(Page.LOOKS, false, "butterflies");
		toggle(Page.LOOKS, false, "footprints");
		choice(Page.LOOKS, false, "footprintStyle", 0, 1);
		toggle(Page.LOOKS, false, "bareFeet");
		toggle(Page.LOOKS, false, "dirtyFeet");
		toggle(Page.LOOKS, false, "lightPillars");
		toggle(Page.LOOKS, false, "winterStars");
		number(Page.LOOKS, false, "particles", 0.25, 1, 0.25);
		toggle(Page.LOOKS, false, "autoParticles");
		toggle(Page.WINDOWS, false, "windowEffects");
		choice(Page.WINDOWS, false, "windowDetail", 0, 16, 32, 64, 128);
		toggle(Page.WINDOWS, true, "drawing");
		toggle(Page.SOUNDS, false, "weatherSounds");
		toggle(Page.SOUNDS, false, "crickets");
		toggle(Page.SOUNDS, false, "seasonalMusic");
		number(Page.SOUNDS, false, "weatherVolume", 0, 2, 0.1);
		number(Page.SOUNDS, false, "stepVolume", 0, 2, 0.1);
		number(Page.WONDERS, true, "rareEvents", 0, 5, 0.25);
		toggle(Page.WONDERS, true, "eclipses");
		toggle(Page.WONDERS, true, "eclipseMonsters");
		toggle(Page.WONDERS, true, "meteorites");
		toggle(Page.WONDERS, true, "ballLightning");
		toggle(Page.WONDERS, true, "netherSeasons");
		toggle(Page.WONDERS, true, "ashStorms");
		toggle(Page.WONDERS, true, "endSeasons");
		toggle(Page.WONDERS, true, "starStorms");
	}

	public final Page page;
	public final String name;
	/** Whether this counts for the whole world. */
	public final boolean world;
	public final double least;
	public final double most;
	public final double step;
	/** The only values allowed, or null. */
	@Nullable
	public final int[] choices;
	private final Field field;

	private Setting(Page page, boolean world, String name, double least, double most, double step, @Nullable int[] choices) {
		this.page = page;
		this.world = world;
		this.name = name;
		this.least = least;
		this.most = most;
		this.step = step;
		this.choices = choices;
		try {
			field = SeasonConfig.class.getField(name);
		} catch (NoSuchFieldException e) {
			throw new IllegalStateException(e);
		}
		ALL.add(this);
	}

	private static void toggle(Page page, boolean world, String name) {
		new Setting(page, world, name, 0.0, 1.0, 1.0, null);
	}

	private static void number(Page page, boolean world, String name, double least, double most, double step) {
		new Setting(page, world, name, least, most, step, null);
	}

	private static void choice(Page page, boolean world, String name, int... choices) {
		new Setting(page, world, name, choices[0], choices[choices.length - 1], 1.0, choices);
	}

	public static List<Setting> all() {
		return ALL;
	}

	public boolean isToggle() {
		return field.getType() == boolean.class;
	}

	/** Switches count as 1 and 0. */
	public double get(SeasonConfig config) {
		try {
			Object value = field.get(config);
			return value instanceof Boolean on ? on ? 1.0 : 0.0 : ((Number) value).doubleValue();
		} catch (IllegalAccessException e) {
			throw new IllegalStateException(e);
		}
	}

	public double standard() {
		return get(DEFAULTS);
	}

	public void set(SeasonConfig config, double value) {
		if (Double.isNaN(value)) {
			return;
		}
		double allowed = Math.clamp(value, least, most);
		try {
			if (field.getType() == boolean.class) {
				field.setBoolean(config, allowed > 0.5);
			} else if (field.getType() == int.class) {
				field.setInt(config, (int) Math.round(allowed));
			} else {
				field.setDouble(config, allowed);
			}
		} catch (IllegalAccessException e) {
			throw new IllegalStateException(e);
		}
	}

	/** The settings that count for the whole world, to send them to somebody. */
	public static JsonObject write(SeasonConfig config) {
		JsonObject values = new JsonObject();
		for (Setting setting : ALL) {
			if (setting.world) {
				values.add(setting.name, new JsonPrimitive(setting.get(config)));
			}
		}
		return values;
	}

	/** Takes over settings of the world. Anything else in there is left out. */
	public static void read(JsonObject values, SeasonConfig config) {
		for (Setting setting : ALL) {
			if (setting.world && values.get(setting.name) instanceof JsonPrimitive value && value.isNumber()) {
				setting.set(config, value.getAsDouble());
			}
		}
	}
}
