package ua.shadowself.smoke;

import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.world.GameMode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.List;

/** Перевірки на двох: другий гравець - справжня окрема гра, {@link Second}. */
public class Company extends Gloom {
    private static final Logger LOG = LoggerFactory.getLogger("shadowself-smoke");

    /** Сказати другій грі, що робити. */
    static void tell(String... lines) {
        try {
            Files.write(Second.HERE.resolve("say"), List.of(lines), StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        } catch (Exception ex) {
            throw new IllegalStateException(ex);
        }
    }

    /** Другий гравець на сервері, або null. */
    static ServerPlayerEntity other(ServerPlayerEntity p) {
        for (ServerPlayerEntity o : p.getServer().getPlayerManager().getPlayerList()) if (o != p) return o;
        return null;
    }

    /** Відчинити двері й дочекатися другого. */
    void doors() {
        step("the doors are open").ticks(20 * 240).server(p -> {
            p.getServer().setOnlineMode(false);
            boolean open = p.getServer().openToLan(GameMode.SURVIVAL, true, Second.PORT);
            LOG.info("SMOKE open to LAN: {}", open);
            try {
                Files.createDirectories(Second.HERE);
                Files.writeString(Second.HERE.resolve("say"), "");
                Files.writeString(Second.HERE.resolve("open"), "yes");
            } catch (Exception ex) {
                throw new IllegalStateException(ex);
            }
        }).until(p -> other(p) != null && other(p).age > 60).check(p -> {
            LOG.info("SMOKE second player: {}", other(p));
            return other(p) != null;
        });
    }

    void duo() {
        doors();
        step("face to face").ticks(60).server(p -> {
            go(p, FX, GROUND, FZ, 0, 0);
            go(other(p), FX, GROUND, FZ + 4, 180, 0);
            tell("look 180 0", "view 0");
        }).check(p -> p.distanceTo(other(p)) < 6 && other(p).isAlive()).photo();
        step("he sees me too").ticks(20).server(p -> tell("shot face")).check(p -> true);
        step("he goes").ticks(60).server(p -> tell("quit")).until(p -> other(p) == null).check(p -> other(p) == null);
    }

    void duoFilms() {
    }
}
