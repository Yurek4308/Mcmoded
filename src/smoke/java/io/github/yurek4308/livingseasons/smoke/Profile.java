package io.github.yurek4308.livingseasons.smoke;

import io.github.yurek4308.livingseasons.LivingSeasons;
import jdk.jfr.Recording;
import jdk.jfr.consumer.RecordedEvent;
import jdk.jfr.consumer.RecordedFrame;
import jdk.jfr.consumer.RecordedStackTrace;
import jdk.jfr.consumer.RecordedThread;
import jdk.jfr.consumer.RecordingFile;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Looks over the shoulder of the game for a while with the flight recorder of Java, and tells which methods of the mod
 * the threads were busy with, and which of them make the most garbage.
 */
final class Profile {
	private static final String MOD = "io.github.yurek4308.livingseasons.";
	private static final String SMOKE = MOD + "smoke.";
	/** Mixins of the mod are merged into the classes of the game under names like this. */
	private static final String MIXED_IN = "$livingseasons$";
	private static final int SHOWN = 9;

	@Nullable
	private static Recording recording;
	private static long started;

	private Profile() {
	}

	static void start() {
		stop(null);
		recording = new Recording();
		recording.enable("jdk.ExecutionSample").withPeriod(Duration.ofMillis(10));
		recording.enable("jdk.ObjectAllocationSample").with("throttle", "300/s");
		recording.setToDisk(true);
		recording.start();
		started = System.nanoTime();
	}

	/** Stops and prints what was found, with the name of the scene, or only stops without a name. */
	static void stop(@Nullable String scene) {
		if (recording == null) {
			return;
		}
		Recording done = recording;
		recording = null;
		double seconds = (System.nanoTime() - started) / 1.0E9;
		try {
			done.stop();
			if (scene != null) {
				Path file = Files.createTempFile("speed", ".jfr");
				done.dump(file);
				report(scene, RecordingFile.readAllEvents(file), seconds);
				Files.deleteIfExists(file);
			}
		} catch (IOException | RuntimeException e) {
			LivingSeasons.LOGGER.info("SMOKE {} profile failed: {}", scene, e.toString());
		} finally {
			done.close();
		}
	}

	private static String group(RecordedThread thread) {
		String name = thread == null || thread.getJavaName() == null ? "?" : thread.getJavaName();
		return name.startsWith("Worker-Main") || name.contains("Chunk") || name.contains("Section") ? "workers" : name;
	}

	private static void report(String scene, List<RecordedEvent> events, double seconds) {
		Map<String, Integer> samples = new HashMap<>();
		Map<String, Integer> withMod = new HashMap<>();
		Map<String, Map<String, Integer>> inner = new HashMap<>();
		Map<String, Map<String, Integer>> outer = new HashMap<>();
		Map<String, Long> garbage = new HashMap<>();
		long allGarbage = 0L;
		for (RecordedEvent event : events) {
			String type = event.getEventType().getName();
			RecordedStackTrace stack = event.getStackTrace();
			if (stack == null) {
				continue;
			}
			if (type.equals("jdk.ExecutionSample")) {
				String thread = group(event.getThread("sampledThread"));
				samples.merge(thread, 1, Integer::sum);
				String first = null;
				String last = null;
				for (RecordedFrame frame : stack.getFrames()) {
					String name = modName(frame);
					if (name != null) {
						first = first == null ? name : first;
						last = name;
					}
				}
				if (first != null) {
					withMod.merge(thread, 1, Integer::sum);
					inner.computeIfAbsent(thread, key -> new HashMap<>()).merge(first, 1, Integer::sum);
					outer.computeIfAbsent(thread, key -> new HashMap<>()).merge(last, 1, Integer::sum);
				}
			} else if (type.equals("jdk.ObjectAllocationSample")) {
				long weight = event.getLong("weight");
				allGarbage += weight;
				for (RecordedFrame frame : stack.getFrames()) {
					String name = modName(frame);
					if (name != null) {
						garbage.merge(name, weight, Long::sum);
						break;
					}
				}
			}
		}
		for (String thread : List.of("Server thread", "Render thread", "workers")) {
			int all = samples.getOrDefault(thread, 0);
			if (all == 0) {
				continue;
			}
			LivingSeasons.LOGGER.info("SMOKE {} profile {}: {} samples, mod {}% | inside {} | from {}", scene, thread, all,
					Math.round(withMod.getOrDefault(thread, 0) * 100.0 / all), top(inner.get(thread), all), top(outer.get(thread), all));
		}
		long modGarbage = garbage.values().stream().mapToLong(Long::longValue).sum();
		LivingSeasons.LOGGER.info("SMOKE {} garbage: all {} MB/s, mod {} MB/s | {}", scene, megabytes(allGarbage, seconds), megabytes(modGarbage, seconds),
				garbage.entrySet().stream().sorted(Map.Entry.<String, Long>comparingByValue().reversed()).limit(SHOWN)
						.map(entry -> entry.getKey() + " " + megabytes(entry.getValue(), seconds)).collect(Collectors.joining(", ")));
	}

	private static String megabytes(long bytes, double seconds) {
		return String.format(Locale.ROOT, "%.1f", bytes / 1.0E6 / Math.max(0.1, seconds));
	}

	private static String top(@Nullable Map<String, Integer> counts, int all) {
		if (counts == null) {
			return "-";
		}
		return counts.entrySet().stream().sorted(Map.Entry.<String, Integer>comparingByValue().reversed()).limit(SHOWN)
				.map(entry -> entry.getKey() + " " + Math.round(entry.getValue() * 1000.0 / all) / 10.0 + "%").collect(Collectors.joining(", "));
	}

	/** The short name of a method of the mod, or null for a method of the game, Java or of the pictures themselves. */
	@Nullable
	private static String modName(RecordedFrame frame) {
		if (frame.getMethod() == null || frame.getMethod().getType() == null) {
			return null;
		}
		String type = frame.getMethod().getType().getName();
		String method = frame.getMethod().getName();
		if (type.startsWith(MOD) && !type.startsWith(SMOKE)) {
			return type.substring(type.lastIndexOf('.') + 1) + "." + method;
		}
		if (method.contains(MIXED_IN)) {
			return type.substring(type.lastIndexOf('.') + 1) + "." + method.substring(method.lastIndexOf('$') + 1);
		}
		return null;
	}
}
