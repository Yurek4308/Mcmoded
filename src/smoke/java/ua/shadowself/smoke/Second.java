package ua.shadowself.smoke;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.TitleScreen;
import net.minecraft.client.gui.screen.multiplayer.ConnectScreen;
import net.minecraft.client.network.ServerAddress;
import net.minecraft.client.network.ServerInfo;
import net.minecraft.client.option.Perspective;
import net.minecraft.client.util.ScreenshotRecorder;
import net.minecraft.entity.Entity;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import ua.shadowself.Net;
import ua.shadowself.client.ShadowSelfClient;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/**
 * Другий справжній гравець: окрема гра, що заходить до першої й робить те, що перша їй напише у файл.
 * Рядок - одна дія: «look 90 0», «hold wr», «act 5», «skill 1», «click 1», «chat привіт», «shot назва», «quit».
 */
final class Second {
    static final int PORT = 25599;
    static final Path HERE = Path.of("..", "duo");
    private static final Logger LOG = LoggerFactory.getLogger("shadowself-smoke");

    private final MinecraftClient mc = MinecraftClient.getInstance();
    private final Motion hands = new Motion();
    private int read, waits, asked;
    private long size = -1;
    private String stare;
    private int shots;

    void start() {
        ua.shadowself.client.Apart.off = true;
        ClientTickEvents.END_CLIENT_TICK.register(c -> {
            try {
                tick();
            } catch (Exception ex) {
                LOG.error("GUEST broke", ex);
            }
        });
    }

    private void tick() throws Exception {
        if (mc.world == null) {
            if (mc.currentScreen instanceof TitleScreen && Files.exists(HERE.resolve("open")) && ++waits > 0 && waits % 60 == 0) {
                LOG.info("GUEST knocks, try {}", ++asked);
                String at = "localhost:" + PORT;
                ConnectScreen.connect(mc.currentScreen, mc, ServerAddress.parse(at), new ServerInfo("duo", at, ServerInfo.ServerType.OTHER), false, null);
            } else if (mc.currentScreen != null && !(mc.currentScreen instanceof TitleScreen) && !(mc.currentScreen instanceof ConnectScreen) && ++waits % 100 == 0) {
                LOG.info("GUEST sees {}", mc.currentScreen);
                mc.setScreen(new TitleScreen());
            }
            return;
        }
        if (mc.player == null) return;
        if (stare != null) for (Entity e : mc.world.getEntities()) if (e != mc.player && e.getName().getString().equals(stare)) look(e.getEyePos());
        Path say = HERE.resolve("say");
        if (!Files.exists(say) || Files.size(say) == size) return;
        size = Files.size(say);
        List<String> all = Files.readAllLines(say);
        while (read < all.size()) {
            String line = all.get(read++).strip();
            if (line.isEmpty()) continue;
            LOG.info("GUEST does: {}", line);
            act(line);
        }
    }

    private void look(Vec3d at) {
        Vec3d to = at.subtract(mc.player.getEyePos());
        mc.player.setYaw((float) Math.toDegrees(MathHelper.atan2(-to.x, to.z)));
        mc.player.setPitch((float) -Math.toDegrees(MathHelper.atan2(to.y, to.horizontalLength())));
    }

    private void act(String line) {
        int cut = line.indexOf(' ');
        String what = cut < 0 ? line : line.substring(0, cut), rest = cut < 0 ? "" : line.substring(cut + 1);
        String[] a = rest.split(" ");
        switch (what) {
            case "look" -> {
                stare = null;
                mc.player.setYaw(Float.parseFloat(a[0]));
                mc.player.setPitch(Float.parseFloat(a[1]));
            }
            case "stare" -> stare = rest.isEmpty() ? null : rest;
            case "hold" -> hands.hold(rest);
            case "act" -> ShadowSelfClient.send(Integer.parseInt(a[0]));
            case "skill" -> ShadowSelfClient.send(Net.SKILL + Integer.parseInt(a[0]));
            case "click" -> Motion.click(Integer.parseInt(a[0]));
            case "press" -> Motion.press(Integer.parseInt(a[0]));
            case "chat" -> mc.player.networkHandler.sendChatMessage(rest);
            case "command" -> mc.player.networkHandler.sendChatCommand(rest);
            case "view" -> mc.options.setPerspective(Perspective.values()[Integer.parseInt(a[0])]);
            case "shot" -> ScreenshotRecorder.saveScreenshot(mc.runDirectory, (900 + shots++) + "-guest-" + rest + ".png", mc.getFramebuffer(), t -> {
            });
            case "leave" -> {
                waits = -Integer.parseInt(a[0]);
                mc.world.disconnect();
                mc.disconnect(new TitleScreen());
            }
            case "quit" -> mc.scheduleStop();
            default -> LOG.warn("GUEST does not know {}", what);
        }
    }
}
