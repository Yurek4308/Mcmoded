package ua.shadowself.client;

import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.BufferRenderer;
import net.minecraft.client.render.BuiltBuffer;
import net.minecraft.client.render.GameRenderer;
import net.minecraft.client.render.Tessellator;
import net.minecraft.client.render.VertexFormat;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.util.Identifier;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.slf4j.LoggerFactory;
import ua.shadowself.ShadowSelf;

import java.io.BufferedReader;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Книжковий набір: гладкі літери з атласів замість піксельних. Довжини - у тих самих одиницях, що й увесь екран.
 * Якщо в тексті є знак, якого немає в атласі (чужа мова), рядок малюється звичайним шрифтом гри того ж розміру.
 */
final class Type {
    static final Type BODY = new Type("lora"), SLANT = new Type("lora_italic"), HEAD = new Type("arsenal");

    /** Літера: ширина кроку і для кожного з двох атласів - кути на аркуші та навколо точки набору. */
    private record Glyph(float step, float[][] at) {
    }

    private final String name;
    private final Map<Integer, Glyph> all = new HashMap<>();
    private final Map<Integer, Float> close = new HashMap<>();
    private final float[] em = {44, 20};
    private float space = 0.26f;
    private boolean ready;

    private Type(String name) {
        this.name = name;
    }

    private void load() {
        if (ready) return;
        ready = true;
        Identifier id = ShadowSelf.id("textures/gui/type/" + name + ".txt");
        try (BufferedReader in = MinecraftClient.getInstance().getResourceManager().getResourceOrThrow(id).getReader()) {
            for (String line; (line = in.readLine()) != null; ) {
                String[] w = line.split(" ");
                if (w[0].equals("s")) {
                    em[0] = Float.parseFloat(w[1]);
                    em[1] = Float.parseFloat(w[2]);
                    space = Float.parseFloat(w[3]);
                } else if (w[0].equals("k")) close.put(Integer.parseInt(w[1]) << 16 | Integer.parseInt(w[2]), Float.parseFloat(w[3]));
                else {
                    float[][] at = new float[2][8];
                    for (int i = 0; i < 16; i++) at[i / 8][i % 8] = Float.parseFloat(w[2 + i]);
                    all.put(Integer.parseInt(w[0]), new Glyph(Float.parseFloat(w[1]), at));
                }
            }
        } catch (IOException | RuntimeException e) {
            LoggerFactory.getLogger("shadowself").warn("No letters of {}", name, e);
            all.clear();
        }
    }

    private boolean knows(String s) {
        load();
        for (int i = 0; i < s.length(); i++) if (s.charAt(i) != ' ' && s.charAt(i) != '\u00a0' && !all.containsKey((int) s.charAt(i))) return false;
        return true;
    }

    private float step(String s, int i) {
        char c = s.charAt(i);
        Glyph g = all.get((int) c);
        return (g == null ? space : g.step) + (i + 1 < s.length() ? close.getOrDefault((int) c << 16 | s.charAt(i + 1), 0f) : 0);
    }

    float width(String s, float size) {
        if (!knows(s)) return MinecraftClient.getInstance().textRenderer.getWidth(s) * size / 10;
        float w = 0;
        for (int i = 0; i < s.length(); i++) w += step(s, i);
        return w * size;
    }

    /** Найбільший розмір, за якого рядок ще влазить. */
    float fit(String s, float size, float room) {
        float w = width(s, size);
        return w <= room ? size : size * room / w;
    }

    /** Рядок від x; y - лінія, на якій стоять літери. */
    void draw(DrawContext ctx, String s, float x, float y, float size, int color) {
        draw(ctx, s, x, y, size, color, null);
    }

    void centered(DrawContext ctx, String s, float x, float y, float size, int color) {
        draw(ctx, s, x - width(s, size) / 2, y, size, color, null);
    }

    /** Те саме, але з темним ореолом: читається й поверх світу. */
    void shaded(DrawContext ctx, String s, float x, float y, float size, int color) {
        int dark = Math.round((color >>> 24) * 0.8f) << 24 | 0x08040F;
        draw(ctx, s, x + size * 0.06f, y + size * 0.07f, size, dark, null);
        draw(ctx, s, x, y, size, color, null);
    }

    /** Кожна літера може мати власний зсув униз і колір. */
    interface Each {
        /** Повертає колір літери; у move[0], move[1] кладе її зсув. */
        int of(int i, float[] move);
    }

    void draw(DrawContext ctx, String s, float x, float y, float size, int color, Each each) {
        if (s.isEmpty() || each == null && color >>> 24 < 4) return;
        if (!knows(s)) {
            plain(ctx, s, x, y, size, each == null ? color : each.of(0, new float[2]));
            return;
        }
        ctx.draw();
        Matrix4f m = ctx.getMatrices().peek().getPositionMatrix();
        float real = size * m.getScale(new Vector3f()).y * (float) MinecraftClient.getInstance().getWindow().getScaleFactor();
        int k = real > em[1] * 1.15f ? 0 : 1; // дрібний рядок беремо з дрібного атласу, щоб не рябів
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableCull();
        RenderSystem.setShader(GameRenderer::getPositionTexColorProgram);
        RenderSystem.setShaderTexture(0, ShadowSelf.id("textures/gui/type/" + name + "_" + k + ".png"));
        BufferBuilder buf = Tessellator.getInstance().begin(VertexFormat.DrawMode.QUADS, VertexFormats.POSITION_TEXTURE_COLOR);
        float[] move = new float[2];
        for (int i = 0; i < s.length(); x += step(s, i) * size, i++) {
            Glyph g = all.get((int) s.charAt(i));
            if (g == null) continue;
            int c = color;
            move[0] = move[1] = 0;
            if (each != null) c = each.of(i, move);
            if (c >>> 24 < 4) continue;
            float[] q = g.at[k];
            float x0 = x + move[0] + q[4] * size, x1 = x + move[0] + q[6] * size, y0 = y + move[1] + q[5] * size, y1 = y + move[1] + q[7] * size;
            buf.vertex(m, x0, y0, 0).texture(q[0], q[1]).color(c);
            buf.vertex(m, x0, y1, 0).texture(q[0], q[3]).color(c);
            buf.vertex(m, x1, y1, 0).texture(q[2], q[3]).color(c);
            buf.vertex(m, x1, y0, 0).texture(q[2], q[1]).color(c);
        }
        BuiltBuffer built = buf.endNullable();
        if (built != null) BufferRenderer.drawWithGlobalProgram(built);
        RenderSystem.enableCull();
    }

    private static void plain(DrawContext ctx, String s, float x, float y, float size, int color) {
        if (color >>> 24 < 9) return;
        float k = size / 10;
        ctx.getMatrices().push();
        ctx.getMatrices().translate(x, y - 7 * k, 0);
        ctx.getMatrices().scale(k, k, 1);
        ctx.drawText(MinecraftClient.getInstance().textRenderer, s, 0, 0, color, false);
        ctx.getMatrices().pop();
    }

    /** Рядок абзацу: сам текст, відступ і чи з нього починається абзац. */
    record Row(String text, float indent, boolean opens) {
    }

    /** Розбити на рядки. Перші deep рядків коротші на cap - там стоїть буквиця; кожен новий абзац має відступ para. */
    List<Row> wrap(String text, float size, float wide, float cap, int deep, float para) {
        List<Row> rows = new ArrayList<>();
        boolean first = true;
        for (String part : text.split("\n+")) {
            StringBuilder row = new StringBuilder();
            boolean opens = true;
            for (String word : part.strip().split(" ")) {
                float in = (rows.size() < deep ? cap : 0) + (opens && !first ? para : 0);
                if (row.length() > 0 && width(row + " " + word, size) > wide - in) {
                    rows.add(new Row(row.toString(), in, opens));
                    opens = false;
                    row.setLength(0);
                }
                row.append(row.length() > 0 ? " " : "").append(word);
            }
            rows.add(new Row(row.toString(), (rows.size() < deep ? cap : 0) + (opens && !first ? para : 0), opens));
            first = false;
        }
        return rows;
    }
}
