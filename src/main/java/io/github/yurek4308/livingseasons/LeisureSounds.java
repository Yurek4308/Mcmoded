package io.github.yurek4308.livingseasons;

import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;

/** Sounds of bathing and resting. They are made by tools/sounds_leisure.py. */
public final class LeisureSounds {
	public static final SoundEvent SPLASH_SMALL = register("entity.splash.small");
	public static final SoundEvent SPLASH_BIG = register("entity.splash.big");

	/** Ropes that take a weight. */
	public static final SoundEvent HAMMOCK = register("block.hammock.creak");
	public static final SoundEvent RING_POP = register("entity.swim_ring.pop");
	/** Wet rubber that rubs against something. */
	public static final SoundEvent RING_SQUEAK = register("entity.swim_ring.squeak");

	private LeisureSounds() {
	}

	private static SoundEvent register(String name) {
		ResourceLocation id = LivingSeasons.id(name);
		return Registry.register(BuiltInRegistries.SOUND_EVENT, id, SoundEvent.createVariableRangeEvent(id));
	}

	static void init() {
	}
}
