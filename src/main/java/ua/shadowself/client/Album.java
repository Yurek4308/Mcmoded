package ua.shadowself.client;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.util.Identifier;
import net.minecraft.util.Util;
import net.minecraft.util.WorldSavePath;
import org.slf4j.LoggerFactory;
import ua.shadowself.Net;
import ua.shadowself.Saga;
import ua.shadowself.ShadowSelf;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Сторінки про самого гравця: слова приходять із сервера, а картини лежать файлами в теці світу (shadowself/saga), тож їх видно й поза грою.
 * Немає файла, бо грали з іншого компʼютера, - замість знімка стає картина з самого літопису.
 */
public final class Album {
    private static final List<Saga.Entry> PAGES = new ArrayList<>();
    private static final Map<Integer, Identifier> ART = new HashMap<>();
    private static final Set<Integer> ASKED = new HashSet<>(), WET = new HashSet<>();

    private Album() {
    }

    static void clear() {
        for (Identifier id : ART.values()) if (id.getPath().startsWith("saga/")) MinecraftClient.getInstance().getTextureManager().destroyTexture(id);
        PAGES.clear();
        ART.clear();
        ASKED.clear();
        WET.clear();
    }

    static void receive(Net.Saga m) {
        if (m.fresh() < 0) {
            PAGES.clear();
            PAGES.addAll(m.pages());
            return;
        }
        for (Saga.Entry e : m.pages()) {
            PAGES.add(e);
            WET.add(e.id());
            ASKED.add(e.id());
            Snap.ask(e, m.focus(), m.two());
        }
    }

    /** Від найдавнішої. Сторінка, картина якої ще сохне, зʼявиться за мить. */
    public static List<Saga.Entry> pages() {
        List<Saga.Entry> list = new ArrayList<>();
        for (Saga.Entry e : PAGES) if (e.kind() != null && !WET.contains(e.id())) list.add(e);
        return list;
    }

    static void read(Saga.Entry e) {
        int i = PAGES.indexOf(e);
        if (i < 0 || e.read()) return;
        PAGES.set(i, new Saga.Entry(e.id(), e.deed(), e.day(), e.place(), e.air(), e.what(), e.variant(), true));
        send(e.id(), 0);
    }

    static void send(int page, int deed) {
        if (net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking.canSend(Net.Leaf.ID)) net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking.send(new Net.Leaf(page, deed));
    }

    static void tear(Saga.Entry e) {
        send(e.id(), 1);
        PAGES.remove(e);
        Path f = file(e.id());
        if (f != null) Util.getIoWorkerExecutor().execute(() -> {
            try {
                Files.deleteIfExists(f);
            } catch (IOException ignored) {
            }
        });
    }

    // ---- Картини ----

    /** Готова картина; null - не вийшло, буде запасна. */
    static void put(Saga.Entry e, int[] argb) {
        WET.remove(e.id());
        if (argb == null) ART.put(e.id(), spare(e));
        else {
            NativeImage im = new NativeImage(InkWash.W, InkWash.H, false);
            for (int y = 0; y < InkWash.H; y++) for (int x = 0; x < InkWash.W; x++) {
                int c = argb[y * InkWash.W + x];
                im.setColor(x, y, c & 0xFF00FF00 | c >> 16 & 255 | (c & 255) << 16);
            }
            Path f = file(e.id());
            if (f != null) try {
                Files.createDirectories(f.getParent());
                im.writeTo(f);
            } catch (IOException x) {
                LoggerFactory.getLogger("shadowself").warn("Could not keep the picture {}", f, x);
            }
            hang(e.id(), im);
        }
        Chronicle.fresh(e);
    }

    private static void hang(int id, NativeImage im) {
        NativeImageBackedTexture t = new NativeImageBackedTexture(im);
        t.setFilter(true, false);
        t.upload();
        t.setFilter(true, false);
        Identifier key = ShadowSelf.id("saga/" + id);
        MinecraftClient.getInstance().getTextureManager().registerTexture(key, t);
        ART.put(id, key);
    }

    /** Картина сторінки; поки читається з диска - null. */
    static Identifier art(Saga.Entry e) {
        Identifier id = ART.get(e.id());
        if (id != null || !ASKED.add(e.id())) return id;
        Path f = file(e.id());
        MinecraftClient client = MinecraftClient.getInstance();
        Util.getIoWorkerExecutor().execute(() -> {
            NativeImage im = null;
            if (f != null && Files.isRegularFile(f)) try (InputStream in = Files.newInputStream(f)) {
                im = NativeImage.read(in);
            } catch (IOException | RuntimeException x) {
                LoggerFactory.getLogger("shadowself").warn("The picture {} is spoiled", f, x);
            }
            NativeImage ready = im;
            client.execute(() -> {
                if (!PAGES.contains(e) && PAGES.stream().noneMatch(k -> k.id() == e.id())) {
                    if (ready != null) ready.close();
                } else if (ready != null) hang(e.id(), ready);
                else ART.put(e.id(), spare(e));
            });
        });
        return null;
    }

    private static Identifier spare(Saga.Entry e) {
        Saga.Deed d = e.kind();
        String art = d == null ? "drop" : switch (d) {
            case DEATH, DEATHS -> "owner";
            case NIGHT, DAYS, FAR -> "light";
            case DIAMOND, DEEP -> "essence";
            case PET, FRIEND -> "beast_deer";
            case NETHER, FALL -> "fire";
            case END, HIGH, FLIGHT -> "vilha";
            case STORM, ECLIPSE -> "whisper";
            case HAIR, HUNDRED, THOUSAND -> "hunger";
            case RIFT, RAID -> "gate";
            case REBEL, LORD, FIRST, WITHER, DRAGON, WARDEN, GUARDIAN -> d.id();
            case WHALE -> "beast_whale";
            case FAIR -> "shore";
            case CHORES -> "smith";
            case EEL -> "eel";
            case PRIZE, WHEEL -> "carousel";
            default -> "drop";
        };
        return ShadowSelf.id("textures/gui/lore/" + art + ".png");
    }

    /** У грі на самоті картини живуть у теці самого світу, а на чужому сервері - у теці гри. */
    private static Path file(int id) {
        MinecraftClient c = MinecraftClient.getInstance();
        if (c.player == null) return null;
        Path root = c.getServer() != null ? c.getServer().getSavePath(WorldSavePath.ROOT) : c.getCurrentServerEntry() == null ? null
                : c.runDirectory.toPath().resolve("shadowself").resolve(c.getCurrentServerEntry().address.replaceAll("[^A-Za-z0-9._-]", "_"));
        if (root == null) return null;
        return (c.getServer() != null ? root.resolve("shadowself") : root).resolve("saga").resolve(c.player.getUuidAsString()).resolve(id + ".png");
    }
}
