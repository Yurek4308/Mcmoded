package io.github.yurek4308.livingseasons;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.tags.BiomeTags;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;

/** In deserts it does not rain. When a storm passes elsewhere, the wind lifts the sand here. */
public final class Sandstorm {
	private static final float HOT = 1.5F;

	private Sandstorm() {
	}

	public static boolean isDusty(Holder<Biome> biome) {
		return !biome.value().hasPrecipitation() && biome.value().getBaseTemperature() >= HOT && !biome.is(BiomeTags.IS_SAVANNA)
				&& !biome.is(BiomeTags.IS_NETHER);
	}

	/** How bad it is at this place, from 0 for clear air to 1 for a wall of sand. */
	public static float strengthAt(Level level, BlockPos pos) {
		if (level.dimension() != Level.OVERWORLD || !SeasonClock.isRunning() || !isDusty(level.getBiome(pos))) {
			return 0.0F;
		}
		float severity = SeasonClock.severity();
		return switch (SeasonClock.weather()) {
			case SANDSTORM -> 0.45F + 0.55F * severity;
			case TORNADO, BLIZZARD -> 0.5F + 0.4F * severity;
			case THUNDERSTORM, HAIL -> 0.25F + 0.45F * severity;
			case WINDY -> Math.max(0.0F, severity - 0.35F) * 0.9F;
			default -> 0.0F;
		};
	}
}
