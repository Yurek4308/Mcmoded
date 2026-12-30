package ua.shadowself;

import java.util.ArrayList;
import java.util.List;
import java.util.function.IntPredicate;

/** Дії, розтягнуті в часі: серії ударів, дощ копій, вихор. */
public class ShadowTasks {
    private static class Task {
        final IntPredicate step;
        /** Чия навичка це розпочала: її дари діють і за десять тіків. */
        final Mastery.Cast cast = Mastery.now;
        int tick;

        Task(IntPredicate step) {
            this.step = step;
        }
    }

    private static final List<Task> LIST = new ArrayList<>();
    private static final List<Task> NEW = new ArrayList<>();

    /** step отримує номер тіка від 0 і повертає false, коли закінчив. */
    public static void run(IntPredicate step) {
        NEW.add(new Task(step));
    }

    static void tick() {
        LIST.addAll(NEW);
        NEW.clear();
        LIST.removeIf(t -> {
            Mastery.now = t.cast;
            try {
                return !t.step.test(t.tick++);
            } finally {
                Mastery.now = null;
            }
        });
    }

    static void clear() {
        LIST.clear();
        NEW.clear();
    }
}
