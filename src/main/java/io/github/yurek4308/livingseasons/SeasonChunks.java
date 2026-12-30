package io.github.yurek4308.livingseasons;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerChunkEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.LevelChunk;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Runs the season in every active overworld chunk.
 * Vanilla weather only reaches 128 blocks from a player, which would leave distant hills green in winter.
 */
final class SeasonChunks {
	/** Columns tried per chunk per tick at normal speed. */
	private static final double COLUMNS_PER_TICK = 0.25;
	/** Chunks that just loaded catch up with the season within a few minutes. */
	private static final int CATCH_UP_TICKS = 200;
	private static final double CATCH_UP_COLUMNS_PER_TICK = 4.0;

	/** Time a tick may spend covering newly loaded chunks with the snow of the land around. */
	private static final long SETTLE_NANOS = 2_000_000L;
	private static final long DISTANT_EVERY = 600L;

	/** Most blocks changed in one tick, so that a sudden winter does not freeze the game too. */
	private static final int MAX_CHANGES_PER_TICK = 80;

	private static final Map<Long, Entry> CHUNKS = new HashMap<>();
	/** Chunks waiting to be covered with snow like the land around them. */
	private static final ArrayDeque<Entry> SETTLING = new ArrayDeque<>();
	/** Chunks out of the reach of random ticks, waiting to catch up with the season. */
	private static final ArrayDeque<Entry> DISTANT = new ArrayDeque<>();

	private SeasonChunks() {
	}

	private static final class Entry {
		final LevelChunk chunk;
		int catchUp = CATCH_UP_TICKS;
		/** How many of its 256 columns have been covered like the land around. */
		int settledColumns;
		boolean queued;
		/** Waiting as land out of the reach of random ticks, which only this keeps up with the season. */
		boolean distant;
		int distantColumns;

		Entry(LevelChunk chunk) {
			this.chunk = chunk;
		}
	}

	static void init() {
		ServerChunkEvents.CHUNK_LOAD.register((level, chunk) -> {
			if (level.dimension() == Level.OVERWORLD) {
				Entry entry = new Entry(chunk);
				CHUNKS.put(chunk.getPos().toLong(), entry);
				settleLater(entry);
			}
		});
		ServerChunkEvents.CHUNK_UNLOAD.register((level, chunk) -> {
			if (level.dimension() == Level.OVERWORLD) {
				CHUNKS.remove(chunk.getPos().toLong());
			}
		});
		ServerTickEvents.END_WORLD_TICK.register(Speed.timedWorld(SeasonChunks::tick));
	}

	static void clear() {
		CHUNKS.clear();
		SETTLING.clear();
		DISTANT.clear();
	}

	private static void settleLater(Entry entry) {
		entry.settledColumns = 0;
		if (!entry.queued) {
			entry.queued = true;
			SETTLING.add(entry);
		}
	}

	/** After a jump in time, lets every loaded chunk catch up again. */
	static void catchUpAll() {
		for (Entry entry : CHUNKS.values()) {
			entry.catchUp = CATCH_UP_TICKS;
			settleLater(entry);
		}
	}

	private static void tick(ServerLevel level) {
		double speed = SeasonConfig.get().changeSpeed;
		if (level.dimension() != Level.OVERWORLD || !SeasonClock.isRunning() || speed <= 0.0
				|| !level.tickRateManager().runsNormally()
				|| level.getGameRules().getInt(GameRules.RULE_RANDOMTICKING) <= 0) {
			return;
		}
		long began = System.nanoTime();
		int tried = 0;
		int changes = 0;
		RandomSource random = level.getRandom();
		// Less while the server is behind, and more afterwards, to make up for it.
		double share = Speed.share();
		int changesLeft = (int) Math.max(1.0, MAX_CHANGES_PER_TICK * Math.max(1.0, speed));
		changes += settle(level, began, share);
		changesLeft -= changes;
		List<Entry> entries = new ArrayList<>(CHUNKS.values());
		// Start somewhere else every tick, so that the limit treats all chunks alike.
		int start = entries.isEmpty() ? 0 : random.nextInt(entries.size());
		for (int n = 0; n < entries.size() && changesLeft > 0; n++) {
			Entry entry = entries.get((start + n) % entries.size());
			if (!level.shouldTickBlocksAt(entry.chunk.getPos().toLong())) {
				continue;
			}
			double columns = COLUMNS_PER_TICK * speed;
			if (entry.catchUp > 0) {
				entry.catchUp--;
				columns = Math.max(columns, CATCH_UP_COLUMNS_PER_TICK);
			}
			columns *= share;
			int count = (int) columns;
			if (random.nextDouble() < columns - count) {
				count++;
			}
			for (int i = 0; i < count; i++) {
				int changed = SeasonTicker.tickColumn(level,
						entry.chunk.getPos().getMinBlockX() + random.nextInt(16),
						entry.chunk.getPos().getMinBlockZ() + random.nextInt(16), random, entry.catchUp <= 0);
				changesLeft -= changed;
				changes += changed;
			}
			tried += count;
		}
		Speed.columnsDone(tried, changes, System.nanoTime() - began);
	}

	/**
	 * Covers chunks that have just loaded with the snow of the land around, a few columns a tick as time allows. Also chunks out of
	 * the reach of random ticks, so that the land seen in the distance is white too.
	 */
	private static int settle(ServerLevel level, long began, double share) {
		if (!SeasonConfig.get().distantSnow) {
			SETTLING.forEach(entry -> entry.queued = false);
			SETTLING.clear();
			DISTANT.forEach(entry -> entry.distant = false);
			DISTANT.clear();
			return 0;
		}
		// Every half a minute the land beyond the reach of random ticks catches up with the season: snow in the winter, thaw in the spring.
		if (level.getGameTime() % DISTANT_EVERY == 0L) {
			for (Entry entry : CHUNKS.values()) {
				if (!entry.distant && !level.shouldTickBlocksAt(entry.chunk.getPos().toLong())) {
					entry.distant = true;
					entry.distantColumns = 0;
					DISTANT.add(entry);
				}
			}
		}
		long budget = (long) (SETTLE_NANOS * share);
		int changes = 0;
		// What has just loaded waits until the snow of the land around is known; the distant land can thaw before that.
		if (SeasonTicker.knowsTypicalSnow(level)) {
			changes += work(level, SETTLING, began, budget, false);
		}
		changes += work(level, DISTANT, began, budget, true);
		return changes;
	}

	private static int work(ServerLevel level, ArrayDeque<Entry> queue, long began, long budget, boolean distant) {
		int changes = 0;
		while (!queue.isEmpty() && System.nanoTime() - began < budget) {
			Entry entry = queue.peek();
			if (CHUNKS.get(entry.chunk.getPos().toLong()) != entry) {
				queue.poll();
				finish(entry, distant);
				continue;
			}
			int x = entry.chunk.getPos().getMinBlockX();
			int z = entry.chunk.getPos().getMinBlockZ();
			while ((distant ? entry.distantColumns : entry.settledColumns) < 256 && System.nanoTime() - began < budget) {
				int column = distant ? entry.distantColumns++ : entry.settledColumns++;
				changes += SeasonTicker.settleColumn(level, x + (column & 15), z + (column >> 4), distant);
			}
			if ((distant ? entry.distantColumns : entry.settledColumns) >= 256) {
				queue.poll();
				finish(entry, distant);
			}
		}
		return changes;
	}

	private static void finish(Entry entry, boolean distant) {
		if (distant) {
			entry.distant = false;
		} else {
			entry.queued = false;
		}
	}
}
