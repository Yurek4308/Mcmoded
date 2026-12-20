package io.github.yurek4308.livingseasons;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Whoever walks the same way through deep snow again and again treads a path. New snow covers it. */
final class Trails {
	/** A path keeps this many layers, so that footprints stay visible in it. */
	private static final int TRODDEN = 2;
	private static final float CHANCE = 0.4F;

	private static final Map<UUID, BlockPos> LAST = new HashMap<>();

	private Trails() {
	}

	static void clear() {
		LAST.clear();
	}

	static void tick(ServerLevel level) {
		if (!SeasonConfig.get().snowPaths) {
			return;
		}
		for (ServerPlayer player : level.players()) {
			if (!player.onGround() || player.isSpectator() || player.isPassenger()) {
				continue;
			}
			BlockPos here = player.blockPosition();
			BlockPos before = LAST.put(player.getUUID(), here);
			if (before == null || before.equals(here) || before.distSqr(here) > 16.0 || level.getRandom().nextFloat() > CHANCE
					|| !Snow.isLoaded(level, before.getX(), before.getZ())) {
				continue;
			}
			// Only snow that the feet have touched, not the snow on a roof above.
			BlockPos top = Snow.top(level, before.getX(), before.getZ());
			if (Math.abs(top.getY() - before.getY()) <= 1 && Snow.depth(level, before.getX(), before.getZ()) > TRODDEN) {
				Snow.remove(level, before.getX(), before.getZ(), 1);
			}
		}
	}
}
