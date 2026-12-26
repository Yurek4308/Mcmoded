package ua.shadowself.client;

import net.fabricmc.loader.api.FabricLoader;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

/** Дрібні вподобання цього компʼютера: підказки шляху й голос тіні. */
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

    static void set(String name, boolean on) {
        ALL.setProperty(name, String.valueOf(on));
        try (var out = Files.newBufferedWriter(FILE)) {
            ALL.store(out, "Shadow Self");
        } catch (IOException e) {
            LoggerFactory.getLogger("shadowself").warn("Could not save {}", FILE, e);
        }
    }
}
