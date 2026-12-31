package io.github.yurek4308.livingseasons;

import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;

/** The mod's own sounds. All of them are made by a small program, so nothing is borrowed. */
public final class SeasonSounds {
	// Loops that surround the player.
	public static final SoundEvent WIND = register("weather.wind");
	public static final SoundEvent BLIZZARD = register("weather.blizzard");
	public static final SoundEvent HAIL = register("weather.hail");
	public static final SoundEvent SANDSTORM = register("weather.sandstorm");
	public static final SoundEvent CICADAS = register("ambient.cicadas");
	public static final SoundEvent CRICKETS = register("ambient.crickets");
	public static final SoundEvent AURORA = register("ambient.aurora");
	// Loops that come from a place.
	public static final SoundEvent TORNADO = register("weather.tornado", 160.0F);
	public static final SoundEvent SLED = register("entity.sled.glide");
	// Rain around the listener.
	public static final SoundEvent RAIN_SOFT = register("weather.rain.soft");
	public static final SoundEvent RAIN_HEAVY = register("weather.rain.heavy");
	public static final SoundEvent RAIN_ROOF = register("weather.rain.roof");
	public static final SoundEvent RAIN_LEAVES = register("weather.rain.leaves");
	public static final SoundEvent RAIN_WINDOW = register("weather.rain.window");
	// Steps, and quieter ones for sneaking.
	public static final SoundEvent STEP_WET = register("step.wet");
	public static final SoundEvent STEP_SNOW = register("step.snow");
	public static final SoundEvent STEP_MUD = register("step.mud");
	public static final SoundEvent STEP_WET_SOFT = register("step.wet.soft");
	public static final SoundEvent STEP_SNOW_SOFT = register("step.snow.soft");
	public static final SoundEvent STEP_MUD_SOFT = register("step.mud.soft");
	public static final SoundEvent STEP_LEAVES_SOFT = register("step.leaves.soft");
	public static final SoundEvent WIPE = register("block.window.wipe");
	// Single sounds.
	public static final SoundEvent AVALANCHE = register("weather.avalanche", 128.0F);
	public static final SoundEvent ROOF_SLIDE = register("block.roof_snow.slide", 32.0F);
	public static final SoundEvent ICE_CRACK = register("block.river_ice.crack", 24.0F);
	public static final SoundEvent ICE_BREAK = register("block.river_ice.break", 24.0F);
	public static final SoundEvent LEAVES = register("block.leaf_pile.rustle");
	/** One cricket somewhere in the grass. */
	public static final SoundEvent CRICKET = register("ambient.cricket");
	public static final SoundEvent HEARTBEAT = register("player.heartbeat");

	// Rare events, and the seasons of the Nether and the End.
	public static final SoundEvent ECLIPSE = register("event.eclipse");
	public static final SoundEvent METEOR = register("event.meteor.fall");
	public static final SoundEvent METEOR_IMPACT = register("event.meteor.impact");
	public static final SoundEvent ASH_STORM = register("weather.ash_storm");
	public static final SoundEvent ASH_RUMBLE = register("weather.ash_rumble");
	public static final SoundEvent DRAUGHT = register("ambient.draught");
	public static final SoundEvent STAR_FALL = register("event.star.fall", 48.0F);
	public static final SoundEvent STAR_CHIME = register("event.star.chime", 48.0F);
	public static final SoundEvent BALL_LIGHTNING = register("entity.ball_lightning.hum");
	public static final SoundEvent BALL_LIGHTNING_BURST = register("entity.ball_lightning.burst", 32.0F);

	/** 1.13: cranes calling high up, heard far, and the whine of midges. */
	public static final SoundEvent CRANES = register("ambient.cranes", 192.0F);
	public static final SoundEvent MIDGES = register("ambient.midges");
	/** 1.14: a cold. */
	public static final SoundEvent SNEEZE = register("entity.player.sneeze");
	public static final SoundEvent COUGH = register("entity.player.cough");
	/** 1.16: the thaw dripping from the eaves, the wind in a chimney, and a piece of music for each season. */
	public static final SoundEvent DRIP = register("weather.drip");
	public static final SoundEvent CHIMNEY = register("weather.chimney");
	public static final net.minecraft.core.Holder.Reference<SoundEvent> MUSIC_SPRING = music("spring");
	public static final net.minecraft.core.Holder.Reference<SoundEvent> MUSIC_SUMMER = music("summer");
	public static final net.minecraft.core.Holder.Reference<SoundEvent> MUSIC_AUTUMN = music("autumn");
	public static final net.minecraft.core.Holder.Reference<SoundEvent> MUSIC_WINTER = music("winter");

	private SeasonSounds() {
	}

	private static net.minecraft.core.Holder.Reference<SoundEvent> music(String season) {
		ResourceLocation id = LivingSeasons.id("music." + season);
		return Registry.registerForHolder(BuiltInRegistries.SOUND_EVENT, id, SoundEvent.createVariableRangeEvent(id));
	}

	private static SoundEvent register(String name) {
		ResourceLocation id = LivingSeasons.id(name);
		return Registry.register(BuiltInRegistries.SOUND_EVENT, id, SoundEvent.createVariableRangeEvent(id));
	}

	private static SoundEvent register(String name, float range) {
		ResourceLocation id = LivingSeasons.id(name);
		return Registry.register(BuiltInRegistries.SOUND_EVENT, id, SoundEvent.createFixedRangeEvent(id, range));
	}

	static void init() {
	}
}
