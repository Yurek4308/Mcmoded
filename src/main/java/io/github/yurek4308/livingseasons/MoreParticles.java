package io.github.yurek4308.livingseasons;

import net.fabricmc.fabric.api.particle.v1.FabricParticleTypes;
import net.minecraft.core.Registry;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.core.registries.BuiltInRegistries;

/** Particles of 1.9: leaves in a whirl, fish that leap at dusk, shimmering hot air, steam over hot springs. */
public final class MoreParticles {
	/** Its speed is not a speed: x and z are the middle of the whirl it turns around, y how fast it climbs. */
	public static final SimpleParticleType WHIRL_LEAF = particle("whirl_leaf");
	public static final SimpleParticleType LEAPING_FISH = particle("leaping_fish");
	public static final SimpleParticleType SHIMMER = particle("shimmer");
	/** Steam rising off a hot spring in the cold. */
	public static final SimpleParticleType STEAM = particle("steam");
	/** Wet snowflakes in sleet. */
	public static final SimpleParticleType SLEET = particle("sleet");

	private MoreParticles() {
	}

	static void init() {
	}

	private static SimpleParticleType particle(String name) {
		return Registry.register(BuiltInRegistries.PARTICLE_TYPE, LivingSeasons.id(name), FabricParticleTypes.simple());
	}
}
