package io.github.yurek4308.livingseasons.client;

import io.github.yurek4308.livingseasons.SeasonClock;
import io.github.yurek4308.livingseasons.SeasonConfig;
import io.github.yurek4308.livingseasons.SeasonSounds;
import net.minecraft.client.Minecraft;
import net.minecraft.sounds.Music;
import net.minecraft.sounds.Musics;
import net.minecraft.world.level.Level;

/**
 * The music of the seasons: out in the world, now and then the next piece to play is the quiet piece of the season instead of the
 * usual one. Which it is changes every five minutes of the game, so a piece that has begun is never cut short.
 */
public final class SeasonMusic {
	private static final Music SPRING = new Music(SeasonSounds.MUSIC_SPRING, 12000, 24000, false);
	private static final Music SUMMER = new Music(SeasonSounds.MUSIC_SUMMER, 12000, 24000, false);
	private static final Music AUTUMN = new Music(SeasonSounds.MUSIC_AUTUMN, 12000, 24000, false);
	private static final Music WINTER = new Music(SeasonSounds.MUSIC_WINTER, 12000, 24000, false);

	private SeasonMusic() {
	}

	/** The piece of this part of the year. */
	public static Music of(float year) {
		return year < 1.0F ? SPRING : year < 2.0F ? SUMMER : year < 2.95F ? AUTUMN : WINTER;
	}

	/** What to play next instead of the usual music, or the usual music. */
	public static Music choose(Minecraft client, Music usual) {
		if (!SeasonConfig.get().seasonalMusic || client.level == null || client.player == null || client.level.dimension() != Level.OVERWORLD
				|| !SeasonClock.isRunning() || usual == Musics.UNDER_WATER || usual == Musics.MENU || usual == Musics.CREDITS) {
			return usual;
		}
		long stretch = client.level.getGameTime() / 6000L;
		// One stretch in three, mixed so that it does not go by turns.
		long mixed = stretch * 0x9E3779B97F4A7C15L;
		return Long.remainderUnsigned(mixed >>> 17, 3L) == 0L ? of(SeasonClock.year()) : usual;
	}
}
