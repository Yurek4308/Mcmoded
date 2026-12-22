package io.github.yurek4308.livingseasons;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;

import java.util.Arrays;
import java.util.Locale;

/**
 * Keeps count of the time the mod takes on the server. When the server falls behind, the seasons hold back and make
 * up for it later, so that a small server never lags because of them. Operators see the numbers with /season speed.
 */
public final class Speed {
	/** Ticks the averages reach back, five seconds. */
	private static final int SPAN = 100;
	/** All the time one tick may take. */
	private static final long TICK_NANOS = 50_000_000L;
	/** A server that needs longer than this on average is behind. */
	private static final long BEHIND_NANOS = 45_000_000L;
	/** Below this the seasons make up for what they left out. */
	private static final long RELAXED_NANOS = 35_000_000L;
	/** The part of their work the seasons still do while the server is behind. */
	private static final double HELD_BACK = 0.25;
	/** How much more than usual they do while they make up for it. */
	private static final double CATCH_UP = 1.0;
	/** At most a minute of work is made up later. Anything older is simply skipped, as nobody saw it. */
	private static final double MOST_OWED = 1200.0;
	/** Mod time per tick that counts as fine, and as too much, for /season speed. */
	private static final long FINE_NANOS = 2_000_000L;
	private static final long HEAVY_NANOS = 6_000_000L;

	private static final long[] SPENT = new long[SPAN];
	private static final int[] COLUMNS = new int[SPAN];
	private static final long[] COLUMN_NANOS = new long[SPAN];
	private static final int[] CHANGES = new int[SPAN];
	private static int at;
	private static int filled;
	private static long spent;
	private static int columns;
	private static long columnNanos;
	private static int changes;
	private static double owed;
	private static double share = 1.0;
	private static long serverNanos;

	private Speed() {
	}

	static void init() {
		ServerTickEvents.START_SERVER_TICK.register(Speed::nextTick);
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> forget());
	}

	/** Lets a piece of the mod's work count towards its time. */
	static ServerTickEvents.EndTick timed(ServerTickEvents.EndTick work) {
		return server -> {
			long start = System.nanoTime();
			work.onEndTick(server);
			spent += System.nanoTime() - start;
		};
	}

	static ServerTickEvents.EndWorldTick timedWorld(ServerTickEvents.EndWorldTick work) {
		return level -> {
			long start = System.nanoTime();
			work.onEndTick(level);
			spent += System.nanoTime() - start;
		};
	}

	/** Called by the seasons after they have looked at some columns of the world. */
	static void columnsDone(int count, int changed, long nanos) {
		columns += count;
		changes += changed;
		columnNanos += nanos;
	}

	/**
	 * How much of their usual work the seasons do in this tick: less while the server is behind, more while they make
	 * up for that.
	 */
	static double share() {
		return share;
	}

	private static void nextTick(MinecraftServer server) {
		SPENT[at] = spent;
		COLUMNS[at] = columns;
		COLUMN_NANOS[at] = columnNanos;
		CHANGES[at] = changes;
		at = (at + 1) % SPAN;
		filled = Math.min(SPAN, filled + 1);
		spent = 0L;
		columns = 0;
		columnNanos = 0L;
		changes = 0;
		serverNanos = server.getAverageTickTimeNanos();
		if (serverNanos > BEHIND_NANOS) {
			share = HELD_BACK;
			owed = Math.min(MOST_OWED, owed + 1.0 - HELD_BACK);
		} else if (owed > 0.0 && serverNanos < RELAXED_NANOS) {
			double extra = Math.min(CATCH_UP, owed);
			share = 1.0 + extra;
			owed -= extra;
		} else {
			share = 1.0;
		}
	}

	static void forget() {
		Arrays.fill(SPENT, 0L);
		Arrays.fill(COLUMNS, 0);
		Arrays.fill(COLUMN_NANOS, 0L);
		Arrays.fill(CHANGES, 0);
		at = 0;
		filled = 0;
		spent = 0L;
		columns = 0;
		columnNanos = 0L;
		changes = 0;
		owed = 0.0;
		share = 1.0;
	}

	/** Average time of the mod in one tick, in microseconds, over the last five seconds. */
	public static long averageMicros() {
		return sum(SPENT) / Math.max(1, filled) / 1000L;
	}

	/** The worst tick of the last five seconds, in microseconds. */
	public static long worstMicros() {
		long worst = 0L;
		for (long each : SPENT) {
			worst = Math.max(worst, each);
		}
		return worst / 1000L;
	}

	/** Columns of the world the seasons looked at per tick. */
	public static double columnsPerTick() {
		long total = 0L;
		for (int each : COLUMNS) {
			total += each;
		}
		return (double) total / Math.max(1, filled);
	}

	/** Blocks the seasons changed per tick. Each of them has to be drawn again by every player who sees it. */
	public static double changesPerTick() {
		long total = 0L;
		for (int each : CHANGES) {
			total += each;
		}
		return (double) total / Math.max(1, filled);
	}

	/** What one column costs on average, in microseconds. */
	public static double microsPerColumn() {
		long total = 0L;
		for (int each : COLUMNS) {
			total += each;
		}
		return sum(COLUMN_NANOS) / 1000.0 / Math.max(1L, total);
	}

	/** Whether the seasons are holding back right now because the server is behind. */
	public static boolean holdsBack() {
		return share < 1.0;
	}

	/** Ticks of work still to make up for. */
	public static double owed() {
		return owed;
	}

	private static long sum(long[] values) {
		long total = 0L;
		for (long each : values) {
			total += each;
		}
		return total;
	}

	/** /season speed */
	static LiteralArgumentBuilder<CommandSourceStack> command() {
		return Commands.literal("speed").requires(source -> source.hasPermission(2)).executes(context -> {
			long mod = sum(SPENT) / Math.max(1, filled);
			String modMillis = String.format(Locale.ROOT, "%.1f", mod / 1_000_000.0);
			String serverMillis = String.format(Locale.ROOT, "%.0f", serverNanos / 1_000_000.0);
			long percent = Math.round(mod * 100.0 / TICK_NANOS);
			context.getSource().sendSuccess(() -> Component.translatable("livingseasons.command.speed.mod", modMillis, percent), false);
			context.getSource().sendSuccess(() -> Component.translatable(serverNanos > BEHIND_NANOS ? "livingseasons.command.speed.behind" : "livingseasons.command.speed.server",
					serverMillis), false);
			String verdict = mod <= FINE_NANOS ? "fine" : mod <= HEAVY_NANOS ? "busy" : "heavy";
			ChatFormatting color = mod <= FINE_NANOS ? ChatFormatting.GREEN : mod <= HEAVY_NANOS ? ChatFormatting.YELLOW : ChatFormatting.RED;
			context.getSource().sendSuccess(() -> Component.translatable("livingseasons.command.speed." + verdict).withStyle(color), false);
			return 1;
		});
	}
}
