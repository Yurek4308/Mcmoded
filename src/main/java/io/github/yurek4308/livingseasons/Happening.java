package io.github.yurek4308.livingseasons;

import net.minecraft.resources.ResourceKey;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;

/**
 * Something rare that takes hold of a whole world for some minutes. Server and clients know when it begins and ends,
 * so everybody sees the same at the same moment without further messages.
 */
public enum Happening {
	ECLIPSE("eclipse", Level.OVERWORLD, 1500, 1500),
	ASH_STORM("ash_storm", Level.NETHER, 900, 500),
	STAR_STORM("star_storm", Level.END, 500, 500);

	private static final long NEVER = -1L;

	public final String id;
	final ResourceKey<Level> world;
	/** How long it takes to reach its full strength, and to fade, in ticks. */
	final int rise;
	final int fall;
	private volatile long begin = NEVER;
	private volatile long end = NEVER;

	Happening(String id, ResourceKey<Level> world, int rise, int fall) {
		this.id = id;
		this.world = world;
		this.rise = rise;
		this.fall = fall;
	}

	long begin() {
		return begin;
	}

	long end() {
		return end;
	}

	/** Both in game time. Outside of tests, only {@link Happenings} and the news from a server call this. */
	public void set(long beginNow, long endNow) {
		begin = beginNow;
		end = endNow;
	}

	void clear() {
		set(NEVER, NEVER);
	}

	public boolean isOn(Level level) {
		long now = level.getGameTime();
		return end > 0L && now >= begin && now < end && level.dimension() == world;
	}

	/** Ticks since it began, or -1. */
	public long age(Level level) {
		return isOn(level) ? level.getGameTime() - begin : -1L;
	}

	/** From 0 to 1 while it comes, 1 for a while, and back to 0. */
	public float strength(Level level, float partialTick) {
		if (!isOn(level)) {
			return 0.0F;
		}
		float now = level.getGameTime() - begin + partialTick;
		return Mth.clamp(Math.min(now / rise, (end - begin - now) / fall), 0.0F, 1.0F);
	}

	/** Whether the middle of it has passed. */
	public boolean isPassing(Level level) {
		return isOn(level) && level.getGameTime() - begin > end - fall - begin;
	}
}
