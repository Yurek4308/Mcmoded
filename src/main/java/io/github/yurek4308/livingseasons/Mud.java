package io.github.yurek4308.livingseasons;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/** Rain and melting snow soak the ground, and patches of it turn to mud. Sun, wind and heat dry it again. */
public final class Mud {
	/** Dryer than this, there is no mud anywhere. */
	private static final float DAMP = 0.25F;
	private static final int PATCH = 5;

	private Mud() {
	}

	/** How much wetter the ground gets in one second, or dryer if negative. */
	static float change(Weather weather, float severity, float year, float wind, boolean day) {
		if (SeasonClock.cooling(year) > 0.6F) {
			// Frozen ground keeps its water until spring.
			return 0.0F;
		}
		float change = switch (weather) {
			case DRIZZLE -> 0.0012F;
			case RAIN -> 0.0025F + 0.003F * severity;
			case DOWNPOUR, THUNDERSTORM, TORNADO -> 0.005F + 0.005F * severity;
			case HAIL -> 0.004F;
			default -> 0.0F;
		};
		if (year < 0.45F) {
			// The thaw.
			change += 0.003F;
		}
		if (!weather.wet && year >= 0.35F) {
			float drying = weather == Weather.FOG ? 0.0003F : weather == Weather.HEATWAVE ? 0.006F : 0.0012F;
			change -= drying * (day ? 1.0F : 0.4F) * (1.0F + wind) * (year >= 1.0F && year < 2.0F ? 2.0F : 1.0F);
		}
		return change;
	}

	static boolean getsMuddy(BlockState ground) {
		return ground.is(BlockTags.DIRT) && !ground.is(Blocks.MOSS_BLOCK) && !ground.is(SeasonBlocks.SCORCHED_EARTH);
	}

	/** How muddy a place is when the ground is this wet, 0 to 3. Low spots always get wet first. */
	public static int sizeAt(int x, int z, float wetness) {
		if (wetness < DAMP) {
			return 0;
		}
		float spot = 0.82F * patch(x, z) + 0.18F * Noise.at(x, 7, z);
		float depth = spot - (1.0F - 0.5F * wetness);
		return depth <= 0.0F ? 0 : depth < 0.07F ? 1 : depth < 0.15F ? 2 : 3;
	}

	/** Soft noise, so that the mud lies in patches and not in single spots. */
	private static float patch(int x, int z) {
		int cx = Math.floorDiv(x, PATCH);
		int cz = Math.floorDiv(z, PATCH);
		float tx = (float) Mth.smoothstep(Math.floorMod(x, PATCH) / (double) PATCH);
		float tz = (float) Mth.smoothstep(Math.floorMod(z, PATCH) / (double) PATCH);
		float near = Mth.lerp(tx, Noise.at(cx, 3, cz), Noise.at(cx + 1, 3, cz));
		float far = Mth.lerp(tx, Noise.at(cx, 3, cz + 1), Noise.at(cx + 1, 3, cz + 1));
		return Mth.lerp(tz, near, far);
	}

	static int tickColumn(ServerLevel level, BlockPos pos, BlockState state, BlockState below, RandomSource random) {
		boolean muddy = state.is(SeasonBlocks.MUD_PUDDLE);
		float wetness = SeasonConfig.get().mud ? SeasonClock.wetness() : 0.0F;
		if (!muddy && (wetness < DAMP || !state.isAir() || !getsMuddy(below))) {
			return 0;
		}
		int wanted = sizeAt(pos.getX(), pos.getZ(), wetness);
		int size = muddy ? state.getValue(MudPuddleBlock.SIZE) : 0;
		if (wanted == size || wanted < size && random.nextInt(3) != 0) {
			return 0;
		}
		size += wanted > size ? 1 : -1;
		if (size == 0) {
			level.removeBlock(pos, false);
		} else {
			level.setBlockAndUpdate(pos, SeasonBlocks.MUD_PUDDLE.defaultBlockState().setValue(MudPuddleBlock.SIZE, size));
		}
		return 1;
	}
}
