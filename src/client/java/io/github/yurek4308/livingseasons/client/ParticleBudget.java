package io.github.yurek4308.livingseasons.client;

import io.github.yurek4308.livingseasons.SeasonConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;

/**
 * How many of its particles the mod shows: as many as the player chose, and fewer by itself while the game draws only
 * a few frames per second. The number changes slowly and only for new particles, so nothing flickers or vanishes.
 */
public final class ParticleBudget {
	/** Frames per second that are fine, and so few that the least particles are shown. */
	private static final float SMOOTH_FPS = 30.0F;
	private static final float SLUGGISH_FPS = 15.0F;
	private static final float LEAST = 0.3F;
	/** Change per tick: from all to the least in about nine seconds. */
	private static final float STEP = 0.004F;
	/** A frame rate limit of this means none. */
	private static final int UNLIMITED = 260;

	private static float automatic = 1.0F;

	private ParticleBudget() {
	}

	static void tick(Minecraft client) {
		if (!SeasonConfig.get().autoParticles) {
			automatic = 1.0F;
			return;
		}
		// A menu, a pause or another window in front slows the frames on purpose.
		if (client.level == null || client.isPaused() || client.screen != null || !client.isWindowActive()) {
			return;
		}
		int limit = client.options.framerateLimit().get();
		float smooth = limit >= UNLIMITED ? SMOOTH_FPS : Math.min(SMOOTH_FPS, limit * 0.8F);
		float sluggish = smooth * SLUGGISH_FPS / SMOOTH_FPS;
		float wanted = Mth.clampedMap(client.getFps(), sluggish, smooth, LEAST, 1.0F);
		automatic = Mth.approach(automatic, wanted, STEP);
	}

	/** The part of the usual particles to show, 0 to 1. */
	public static float share() {
		return (float) SeasonConfig.get().particles * automatic;
	}

	/** Fewer by itself, 0.3 to 1, for the pictures and for tests. */
	public static float automatic() {
		return automatic;
	}

	/** How many of a number of particles to show. It rounds by chance, so that one or two are not always lost. */
	public static int of(int count, RandomSource random) {
		float wanted = count * share();
		int whole = (int) wanted;
		return whole + (random.nextFloat() < wanted - whole ? 1 : 0);
	}

	/** Whether to show one particle of those that come one by one. */
	public static boolean allows(RandomSource random) {
		float share = share();
		return share >= 1.0F || random.nextFloat() < share;
	}
}
