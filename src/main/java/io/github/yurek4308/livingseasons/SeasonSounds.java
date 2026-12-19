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
	public static final SoundEvent CICADAS = register("ambient.cicadas");
	public static final SoundEvent AURORA = register("ambient.aurora");
	// Loops that come from a place.
	public static final SoundEvent TORNADO = register("weather.tornado", 160.0F);
	public static final SoundEvent SLED = register("entity.sled.glide");
	// Single sounds.
	public static final SoundEvent AVALANCHE = register("weather.avalanche", 128.0F);
	public static final SoundEvent ROOF_SLIDE = register("block.roof_snow.slide", 32.0F);
	public static final SoundEvent ICE_CRACK = register("block.river_ice.crack", 24.0F);
	public static final SoundEvent ICE_BREAK = register("block.river_ice.break", 24.0F);
	public static final SoundEvent LEAVES = register("block.leaf_pile.rustle");

	private SeasonSounds() {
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
