package io.github.yurek4308.livingseasons.client;

import io.github.yurek4308.livingseasons.SeasonClock;
import io.github.yurek4308.livingseasons.SeasonConfig;
import io.github.yurek4308.livingseasons.Weather;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * How much snow hushes the world. Falling flakes and a fresh, deep cover swallow sound, so steps, voices and animals are softer
 * in a quiet snowfall. Music, the weather itself and the menus stay as they are. A blizzard roars too loud for any of it.
 */
public final class Muffle {
	private static volatile float hush;

	private Muffle() {
	}

	static void reset() {
		hush = 0.0F;
	}

	static void tick(ClientLevel level, BlockPos eye, boolean outside) {
		float wanted = 0.0F;
		if (SeasonConfig.get().weatherSounds && SeasonClock.isRunning()) {
			Weather weather = SeasonClock.weather();
			if (weather == Weather.SNOWFALL && outside && level.isRaining()) {
				wanted = 0.25F + 0.2F * SeasonClock.severity();
			}
			BlockPos ground = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, eye);
			BlockState snow = level.getBlockState(ground);
			if (!snow.is(net.minecraft.world.level.block.Blocks.SNOW)) {
				snow = level.getBlockState(ground.below());
			}
			if (snow.getBlock() instanceof SnowLayerBlock && weather != Weather.BLIZZARD) {
				wanted = Math.max(wanted, 0.04F * snow.getValue(SnowLayerBlock.LAYERS));
			} else if (snow.is(net.minecraft.world.level.block.Blocks.SNOW_BLOCK) && weather != Weather.BLIZZARD) {
				wanted = Math.max(wanted, 0.25F);
			}
			if (!outside) {
				wanted *= 0.4F;
			}
		}
		hush = Mth.approach(hush, wanted, 0.01F);
	}

	/** What part of its loudness a sound keeps. */
	public static float of(SoundSource source) {
		float now = hush;
		if (now <= 0.0F) {
			return 1.0F;
		}
		return switch (source) {
			case BLOCKS, HOSTILE, NEUTRAL, PLAYERS, AMBIENT, RECORDS -> 1.0F - now;
			default -> 1.0F;
		};
	}
}
