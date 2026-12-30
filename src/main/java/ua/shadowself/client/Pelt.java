package ua.shadowself.client;

import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.texture.AbstractTexture;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.util.Identifier;
import org.lwjgl.opengl.GL11;

import java.io.InputStream;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Де на чужій шкурі є піксель, а де порожньо. Рідина заливає лише те, що справді намальовано. */
final class Pelt {
    /** Що це за шар: очі, які світяться самі, речі з атласу чи звичайна шкура з файлу. */
    record Kind(boolean eyes, boolean atlas, boolean armor, Identifier file) {
    }

    private static final Pattern NAME = Pattern.compile("Optional\\[([a-z0-9_.-]+:[a-zA-Z0-9/._-]+)]");
    private static final Map<RenderLayer, Kind> KINDS = new IdentityHashMap<>();
    private static final Map<Identifier, Pelt> ALL = new HashMap<>();

    final int w, h;
    /** Уся шкура ціла: різати нічого. */
    final boolean full;
    /** Скільки повних пікселів лівіше й вище: так будь-який прямокутник рахується одразу. */
    private final int[] sum;
    private final boolean file;
    private long until;
    private int wait = 60;

    private Pelt(int w, int h, int[] sum, boolean full, boolean file) {
        this.w = w;
        this.h = h;
        this.sum = sum;
        this.full = full;
        this.file = file;
    }

    static Kind kind(RenderLayer layer) {
        Kind k = KINDS.get(layer);
        if (k != null) return k;
        if (KINDS.size() > 600) KINDS.clear();
        String s = layer.toString();
        Matcher m = NAME.matcher(s);
        Identifier id = m.find() ? Identifier.tryParse(m.group(1)) : null;
        k = new Kind(s.contains("eyes"), id != null && (id.getPath().contains("atlas/blocks") || id.getPath().contains("atlas/armor")), id != null && id.getPath().contains("models/armor"), id);
        KINDS.put(layer, k);
        return k;
    }

    static void forget() {
        ALL.clear();
        KINDS.clear();
    }

    /** null - про цю шкуру нічого не відомо, тоді вона вважається цілою. */
    static Pelt of(RenderLayer layer) {
        Identifier id = kind(layer).file;
        if (id == null) return null;
        Pelt p = ALL.get(id);
        long now = MinecraftClient.getInstance().world == null ? 0 : MinecraftClient.getInstance().world.getTime();
        // Скіни гравців приходять з мережі пізніше за перший кадр, тож їх варто перечитати
        if (p != null && (p.file || now < p.until && now >= p.until - p.wait)) return p;
        int wait = p == null ? 60 : Math.min(2400, p.wait * 3);
        p = read(id);
        p.wait = wait;
        p.until = now + wait;
        ALL.put(id, p);
        return p;
    }

    private static Pelt read(Identifier id) {
        MinecraftClient mc = MinecraftClient.getInstance();
        var res = mc.getResourceManager().getResource(id);
        try {
            if (res.isPresent()) try (InputStream in = res.get().getInputStream(); NativeImage i = NativeImage.read(in)) {
                return count(i, true);
            }
            AbstractTexture t = mc.getTextureManager().getOrDefault(id, null);
            if (t != null && t.getGlId() > 0) {
                RenderSystem.bindTexture(t.getGlId());
                int w = GL11.glGetTexLevelParameteri(GL11.GL_TEXTURE_2D, 0, GL11.GL_TEXTURE_WIDTH), h = GL11.glGetTexLevelParameteri(GL11.GL_TEXTURE_2D, 0, GL11.GL_TEXTURE_HEIGHT);
                if (w > 0 && h > 0 && w <= 512 && h <= 512) try (NativeImage i = new NativeImage(w, h, false)) {
                    i.loadFromTextureImage(0, false);
                    return count(i, false);
                }
            }
        } catch (Exception ex) {
            org.slf4j.LoggerFactory.getLogger("shadowself").warn("Cannot read the skin {}", id, ex);
            return new Pelt(1, 1, null, true, true);
        }
        return new Pelt(1, 1, null, true, false);
    }

    private static Pelt count(NativeImage i, boolean file) {
        int w = i.getWidth(), h = i.getHeight();
        int[] sum = new int[(w + 1) * (h + 1)];
        for (int y = 0; y < h; y++) for (int x = 0, row = 0; x < w; x++) {
            if (i.getColor(x, y) >>> 24 > 25) row++;
            sum[(y + 1) * (w + 1) + x + 1] = sum[y * (w + 1) + x + 1] + row;
        }
        return new Pelt(w, h, sum, sum[sum.length - 1] == w * h, file);
    }

    boolean solid(float u, float v) {
        int x = Math.max(0, Math.min(w - 1, (int) (u * w))), y = Math.max(0, Math.min(h - 1, (int) (v * h))), k = w + 1;
        return sum[(y + 1) * k + x + 1] - sum[y * k + x + 1] - sum[(y + 1) * k + x] + sum[y * k + x] > 0;
    }

    /** Яка частка прямокутника намальована: його кути - три будь-які з чотирьох. */
    float share(float u0, float v0, float u1, float v1, float u2, float v2) {
        float left = Math.min(u0, Math.min(u1, u2)), right = Math.max(u0, Math.max(u1, u2)), top = Math.min(v0, Math.min(v1, v2)), low = Math.max(v0, Math.max(v1, v2));
        if (full || left < -0.001f || top < -0.001f || right > 1.001f || low > 1.001f) return 1;
        int x0 = Math.min(w - 1, (int) (left * w + 0.02f)), y0 = Math.min(h - 1, (int) (top * h + 0.02f)), x1 = Math.max(x0 + 1, Math.min(w, (int) Math.ceil(right * w - 0.02f))), y1 = Math.max(y0 + 1, Math.min(h, (int) Math.ceil(low * h - 0.02f))), k = w + 1;
        return (sum[y1 * k + x1] - sum[y0 * k + x1] - sum[y1 * k + x0] + sum[y0 * k + x0]) / (float) ((x1 - x0) * (y1 - y0));
    }
}
