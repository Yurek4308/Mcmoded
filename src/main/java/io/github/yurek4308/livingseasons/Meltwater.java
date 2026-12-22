package io.github.yurek4308.livingseasons;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * On sunny days of the thaw, meltwater runs down the slopes below the snow: little streams that find their way downhill, the steepest
 * way, until they reach flat ground or water. They dry up in the evening, or as soon as the snow is gone.
 */
public final class Meltwater {
	private static final int REACH = 28;
	private static final int TRIES = 3;
	private static final int LONGEST = 14;

	private Meltwater() {
	}

	/** Whether meltwater runs at this place now: in a thaw, by day, while it is above freezing and dry. */
	public static boolean isRunning(Level level, BlockPos pos) {
		if (!SeasonClock.isRunning() || !SeasonConfig.get().thawStreams || level.dimension() != Level.OVERWORLD || !level.isDay() || level.isRaining()) {
			return false;
		}
		Phase phase = SeasonClock.phase();
		return (phase == Phase.FIRST_THAW || phase == Phase.WINTER_THAW || phase == Phase.SPRING && SeasonClock.year() < 0.5F)
				&& Climate.outdoorTemperature(level, pos) > 1.0F;
	}

	static void tick(ServerLevel level) {
		if (level.getGameTime() % 40L != 0L) {
			return;
		}
		RandomSource random = level.getRandom();
		for (ServerPlayer player : level.players()) {
			if (!isRunning(level, player.blockPosition())) {
				continue;
			}
			for (int i = 0; i < TRIES; i++) {
				int x = player.getBlockX() + random.nextInt(REACH * 2 + 1) - REACH;
				int z = player.getBlockZ() + random.nextInt(REACH * 2 + 1) - REACH;
				if (Snow.isLoaded(level, x, z) && Snow.depth(level, x, z) > 0 && SeasonTicker.isSunlit(level, Snow.top(level, x, z))) {
					run(level, x, z);
				}
			}
		}
	}

	/** From the foot of the snow downhill, a block at a time, always where the ground falls most. */
	private static void run(ServerLevel level, int x, int z) {
		BlockPos at = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, new BlockPos(x, 0, z));
		for (int step = 0; step < LONGEST; step++) {
			Direction down = null;
			BlockPos next = null;
			for (Direction side : Direction.Plane.HORIZONTAL) {
				BlockPos there = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, at.relative(side));
				if (there.getY() < at.getY() && (next == null || there.getY() < next.getY())) {
					down = side;
					next = there;
				}
			}
			if (down == null || at.getY() - next.getY() > 3) {
				// Flat ground, or a cliff it would fall down.
				return;
			}
			if (Snow.depth(level, next.getX(), next.getZ()) == 0) {
				place(level, next, down);
			}
			if (!level.getFluidState(next.below()).isEmpty()) {
				return;
			}
			at = next;
		}
	}

	private static void place(ServerLevel level, BlockPos pos, Direction down) {
		BlockState here = level.getBlockState(pos);
		BlockState stream = WinterThings.MELTWATER.defaultBlockState().setValue(MeltwaterBlock.FACING, down);
		if (here.isAir() && stream.canSurvive(level, pos)) {
			level.setBlockAndUpdate(pos, stream);
		}
	}
}
