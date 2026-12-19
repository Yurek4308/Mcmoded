package io.github.yurek4308.livingseasons;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerChunkEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.LevelChunk;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;

/**
 * Runs the season in every active overworld chunk.
 * Vanilla weather only reaches 128 blocks from a player, which would leave distant hills green in winter.
 */
final class SeasonChunks {
	/** Columns tried per chunk per tick at normal speed. */
	private static final double COLUMNS_PER_TICK = 0.25;
	/** Chunks that just loaded catch up with the season in about ten seconds. */
	private static final int CATCH_UP_TICKS = 200;
	private static final double CATCH_UP_COLUMNS_PER_TICK = 4.0;

	private static final Map<Long, Entry> CHUNKS = new HashMap<>();

	private SeasonChunks() {
	}

	private static final class Entry {
		final LevelChunk chunk;
		int catchUp = CATCH_UP_TICKS;

		Entry(LevelChunk chunk) {
			this.chunk = chunk;
		}
	}

	static void init() {
		ServerChunkEvents.CHUNK_LOAD.register((level, chunk) -> {
			if (level.dimension() == Level.OVERWORLD) {
				CHUNKS.put(chunk.getPos().toLong(), new Entry(chunk));
			}
		});
		ServerChunkEvents.CHUNK_UNLOAD.register((level, chunk) -> {
			if (level.dimension() == Level.OVERWORLD) {
				CHUNKS.remove(chunk.getPos().toLong());
			}
		});
		ServerTickEvents.END_WORLD_TICK.register(SeasonChunks::tick);
	}

	static void clear() {
		CHUNKS.clear();
	}

	/** After a jump in time, lets every loaded chunk catch up again. */
	static void catchUpAll() {
		for (Entry entry : CHUNKS.values()) {
			entry.catchUp = CATCH_UP_TICKS;
		}
	}

	private static void tick(ServerLevel level) {
		double speed = SeasonConfig.get().changeSpeed;
		if (level.dimension() != Level.OVERWORLD || !SeasonClock.isRunning() || speed <= 0.0
				|| !level.tickRateManager().runsNormally()
				|| level.getGameRules().getInt(GameRules.RULE_RANDOMTICKING) <= 0) {
			return;
		}
		RandomSource random = level.getRandom();
		for (Entry entry : new ArrayList<>(CHUNKS.values())) {
			if (!level.shouldTickBlocksAt(entry.chunk.getPos().toLong())) {
				continue;
			}
			double columns = COLUMNS_PER_TICK * speed;
			if (entry.catchUp > 0) {
				entry.catchUp--;
				columns = Math.max(columns, CATCH_UP_COLUMNS_PER_TICK);
			}
			int count = (int) columns;
			if (random.nextDouble() < columns - count) {
				count++;
			}
			for (int i = 0; i < count; i++) {
				SeasonTicker.tickColumn(level,
						entry.chunk.getPos().getMinBlockX() + random.nextInt(16),
						entry.chunk.getPos().getMinBlockZ() + random.nextInt(16), random);
			}
		}
	}
}
