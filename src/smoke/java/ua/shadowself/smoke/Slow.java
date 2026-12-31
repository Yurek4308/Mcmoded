package ua.shadowself.smoke;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;

import java.util.Comparator;
import java.util.HashMap;
import java.util.Map;
import java.util.stream.Collectors;

/** Довгі тіки: хто саме тримав сервер. Поки тік триває понад міру, сусідня нитка раз у раз дивиться, чим він зайнятий. */
final class Slow {
    private static final long LONG = 90_000_000L;
    private static volatile long started;
    private static volatile Thread server;
    private static final Map<String, Integer> SEEN = new HashMap<>();
    static String during = "";
    static double worst;

    private Slow() {
    }

    static void watch() {
        ServerTickEvents.START_SERVER_TICK.register(s -> {
            server = Thread.currentThread();
            started = System.nanoTime();
        });
        ServerTickEvents.END_SERVER_TICK.register(s -> {
            long took = started == 0 ? 0 : System.nanoTime() - started;
            started = 0;
            worst = Math.max(worst, took / 1e6);
            String who;
            synchronized (SEEN) {
                who = SEEN.entrySet().stream().sorted(Map.Entry.comparingByValue(Comparator.reverseOrder())).limit(5).map(e -> e.getValue() + "x " + e.getKey()).collect(Collectors.joining(" | "));
                SEEN.clear();
            }
            if (took > LONG) SmokeRun.LOG.info("SMOKE slow tick {} ms during {}: {}", Math.round(took / 1e6), during, who);
        });
        Thread t = new Thread(() -> {
            while (true) {
                try {
                    Thread.sleep(8);
                } catch (InterruptedException e) {
                    return;
                }
                long s = started;
                Thread on = server;
                if (s == 0 || on == null || System.nanoTime() - s < LONG / 2) continue;
                StackTraceElement[] all = on.getStackTrace();
                if (all.length == 0) continue;
                String top = brief(all[0]), ours = "";
                for (StackTraceElement f : all) if (f.getClassName().startsWith("ua.shadowself.") && !f.getClassName().contains(".smoke.")) {
                    ours = " < " + brief(f);
                    break;
                }
                synchronized (SEEN) {
                    SEEN.merge(top + ours, 1, Integer::sum);
                }
            }
        }, "slow-tick-watch");
        t.setDaemon(true);
        t.start();
    }

    private static String brief(StackTraceElement f) {
        return f.getClassName().substring(f.getClassName().lastIndexOf('.') + 1) + "." + f.getMethodName() + ":" + f.getLineNumber();
    }
}
