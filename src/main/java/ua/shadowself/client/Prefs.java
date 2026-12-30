package ua.shadowself.client;

import net.fabricmc.loader.api.FabricLoader;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

/** Дрібні вподобання цього компʼютера: підказки шляху й голос тіні, решта сторінки налаштувань. */
final class Prefs {
    private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("shadowself.properties");
    private static final Properties ALL = new Properties();

    static {
        try (var in = Files.newBufferedReader(FILE)) {
            ALL.load(in);
        } catch (IOException ignored) { // ще не зберігали
        }
    }

    private Prefs() {
    }

    static boolean on(String name) {
        return !"false".equals(ALL.getProperty(name));
    }

    static int number(String name, int usual) {
        try {
            return Integer.parseInt(ALL.getProperty(name, String.valueOf(usual)));
        } catch (NumberFormatException e) {
            return usual;
        }
    }

    static String text(String name, String usual) {
        return ALL.getProperty(name, usual);
    }

    static void text(String name, String value, boolean later) {
        ALL.setProperty(name, value);
        if (!later) save();
    }

    static void set(String name, int value) {
        ALL.setProperty(name, String.valueOf(value));
        save();
    }

    static void set(String name, boolean on) {
        ALL.setProperty(name, String.valueOf(on));
        save();
    }

    private static void save() {
        try (var out = Files.newBufferedWriter(FILE)) {
            ALL.store(out, "Shadow Self");
        } catch (IOException e) {
            LoggerFactory.getLogger("shadowself").warn("Could not save {}", FILE, e);
        }
    }
}
