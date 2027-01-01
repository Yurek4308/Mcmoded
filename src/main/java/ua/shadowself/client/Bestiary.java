package ua.shadowself.client;

import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import it.unimi.dsi.fastutil.floats.FloatArrayList;
import net.minecraft.client.render.DiffuseLighting;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.resource.language.I18n;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;
import org.lwjgl.glfw.GLFW;
import ua.shadowself.Beast;
import ua.shadowself.Net;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Бестіарій: ліворуч усі, кого можна зустріти, праворуч - жива постать, хто це, чого боїться і як з ним бути. */
public final class Bestiary {
    private static final int COLS = 5, CELL = 40, TOP = 27;
    private static final Beast[] ALL = Beast.values();
    private static long seen;
    private static int chosen;
    private static List<Integer> kills = List.of();
    private static final Map<Beast, Entity> BODIES = new HashMap<>();
    private static final Set<Beast> BROKEN = new HashSet<>();
    private static Object world;

    private Bestiary() {
    }

    static void receive(Net.Beasts m) {
        seen = m.seen();
        kills = m.kills();
    }

    static void clear() {
        seen = 0;
        kills = List.of();
        BODIES.clear();
        BROKEN.clear();
        world = null;
    }

    private static boolean known(Beast b) {
        return (seen >> b.ordinal() & 1) != 0;
    }

    /** Для перевірки: скільки сторінок відкрито, кого показано і чи всі постаті малюються. */
    public static int open() {
        return Long.bitCount(seen);
    }

    public static int broken() {
        return BROKEN.size();
    }

    public static void choose(int i) {
        chosen = Math.floorMod(i, ALL.length);
    }

    private static Entity body(Beast b) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.world == null || mc.player == null || BROKEN.contains(b)) return null;
        if (world != mc.world) {
            BODIES.clear();
            SIZES.clear();
            world = mc.world;
        }
        Entity e = BODIES.computeIfAbsent(b, k -> {
            Entity made = k.type().create(mc.world);
            if (made != null) made.setId(-700000 - k.ordinal());
            if (made instanceof ua.shadowself.Hollow h) h.dress(1);
            if (made instanceof ua.shadowself.Avenger a) a.dress(0, 3, 0, 2, new net.minecraft.item.ItemStack(net.minecraft.item.Items.IRON_SWORD));
            return made;
        });
        if (e == null) return null;
        double x = mc.player.getX(), y = mc.player.getY(), z = mc.player.getZ();
        e.setPos(x, y, z);
        e.prevX = e.lastRenderX = x;
        e.prevY = e.lastRenderY = y;
        e.prevZ = e.lastRenderZ = z;
        e.age = mc.player.age;
        e.setYaw(0);
        e.prevYaw = 0;
        e.setPitch(0);
        e.prevPitch = 0;
        if (e instanceof ua.shadowself.AbyssEel eel) { // лежить кільцями
            eel.trail.clear();
            for (int i = 1; i < 80; i++) {
                float a = i * 0.2f, r = 1.5f - i * 0.004f;
                eel.trail.add(new net.minecraft.util.math.Vec3d(x + r * MathHelper.sin(a), y + i * 0.028, z + r * (MathHelper.cos(a) - 1)));
            }
            e.setYaw(90);
            e.prevYaw = 90;
        }
        if (e instanceof ua.shadowself.Rime r) { // виринув дугою й озирається
            r.trail.clear();
            for (int i = 1; i < 60; i++) {
                float a = i * 0.075f;
                r.trail.add(new net.minecraft.util.math.Vec3d(x - 0.5 * MathHelper.sin(a * 1.2f), y + 1.5 * MathHelper.sin(a * 1.05f), z - 2.0 * (1 - MathHelper.cos(a * 0.8f)) - 0.02 * i));
            }
            r.gape = r.lastGape = 0.3f;
            r.fin = r.lastFin = 0.5f;
        }
        if (e instanceof LivingEntity l) l.bodyYaw = l.prevBodyYaw = l.headYaw = l.prevHeadYaw = 0;
        return e;
    }

    /** Скільки місця займає постать насправді: висота, середина й розмах. Міряється один раз по тому, що вона малює. */
    private static final Map<Beast, float[]> SIZES = new HashMap<>();

    private static final class Tape implements VertexConsumerProvider, VertexConsumer {
        final FloatArrayList up = new FloatArrayList(), out = new FloatArrayList();

        @Override
        public VertexConsumer getBuffer(RenderLayer layer) {
            return this;
        }

        @Override
        public VertexConsumer vertex(float x, float y, float z) {
            if (up.size() < 60000 && Math.abs(x) + Math.abs(y) + Math.abs(z) < 90) {
                up.add(y);
                out.add(MathHelper.sqrt(x * x + z * z));
            }
            return this;
        }

        @Override
        public VertexConsumer color(int r, int g, int b, int a) {
            return this;
        }

        @Override
        public VertexConsumer texture(float u, float v) {
            return this;
        }

        @Override
        public VertexConsumer overlay(int u, int v) {
            return this;
        }

        @Override
        public VertexConsumer light(int u, int v) {
            return this;
        }

        @Override
        public VertexConsumer normal(float x, float y, float z) {
            return this;
        }
    }

    private static float[] size(Beast b, Entity e) {
        return SIZES.computeIfAbsent(b, k -> {
            Tape tape = new Tape();
            var all = MinecraftClient.getInstance().getEntityRenderDispatcher();
            all.setRenderShadows(false);
            try {
                all.render(e, 0, 0, 0, 0, 1, new MatrixStack(), tape, 0xF000F0);
            } catch (RuntimeException ex) {
                BROKEN.add(b);
            }
            all.setRenderShadows(true);
            int n = tape.up.size();
            if (n < 8) return new float[]{2, 1, 0.5f};
            float[] y = tape.up.toFloatArray(), r = tape.out.toFloatArray();
            java.util.Arrays.sort(y);
            java.util.Arrays.sort(r);
            if (k == Beast.FIRST) { // промені й ореол довкола неї не рахуються
                float mid = y[n / 2], half = Math.max(mid - y[n / 8], y[n - 1 - n / 8] - mid) * 1.45f;
                return new float[]{1.16f * half, mid - 0.4f * half, r[n * 3 / 4] * 0.8f};
            }
            if (k == Beast.AVENGER) return new float[]{2.06f, 1.0f, 0.75f}; // пасма плаща переважують, і голова в міру не потрапляє
            float low = y[n / 80], top = y[n - 1 - n / 80];
            return new float[]{Math.max(0.3f, top - low), (top + low) / 2, r[n - 1 - n / 40]};
        });
    }

    /** Для перевірки: у кого скільки намальовано місця. */
    public static float[] size(int i) {
        return SIZES.getOrDefault(ALL[i], new float[3]);
    }

    static void draw(DrawContext ctx, Beast b, float cx, float cy, float room, float wide, float turn, boolean open) {
        Entity e = body(b);
        if (e == null) {
            Type.HEAD.centered(ctx, "?", cx, cy + 5, 16, 0xFF6A5088);
            return;
        }
        ctx.draw();
        if (!open) ctx.setShaderColor(0.05f, 0.03f, 0.09f, 1);
        float[] own = size(b, e);
        float size = Math.min(room / own[0], wide / (2 * own[2])) * 0.94f;
        MatrixStack m = ctx.getMatrices();
        m.push();
        m.translate(cx, cy, 120);
        m.scale(size, size, -size);
        m.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(180));
        m.multiply(RotationAxis.POSITIVE_X.rotationDegrees(-9));
        m.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(turn));
        m.translate(0, -own[1], 0);
        var all = MinecraftClient.getInstance().getEntityRenderDispatcher();
        DiffuseLighting.method_34742();
        all.setRenderShadows(false);
        try {
            RenderSystem.runAsFancy(() -> all.render(e, 0, 0, 0, 0, 1, m, ctx.getVertexConsumers(), 0xF000F0));
        } catch (RuntimeException ex) {
            BROKEN.add(b);
        }
        ctx.draw();
        all.setRenderShadows(true);
        m.pop();
        DiffuseLighting.enableGuiDepthLighting();
        ctx.setShaderColor(1, 1, 1, 1);
    }

    private static int side(int width) { // ширина правої сторінки
        return Math.min(210, width - COLS * CELL - 34);
    }

    private static int left(int width) {
        return (width - COLS * CELL - 14 - side(width)) / 2;
    }

    static void page(DrawContext ctx, int width, int height, int mx, int my, float time) {
        int x0 = left(width), over = at(mx, my, width), rows = (ALL.length + COLS - 1) / COLS;
        Shapes.pane(ctx, x0 - 6, TOP - 4, COLS * CELL + 8, rows * CELL + 22, time);
        for (int i = 0; i < ALL.length; i++) {
            Beast b = ALL[i];
            int x = x0 + i % COLS * CELL, y = TOP + i / COLS * CELL;
            boolean on = i == chosen, open = known(b);
            ctx.fill(x, y, x + CELL - 3, y + CELL - 3, on ? 0x90583A98 : i == over ? 0x704A3480 : b.foe ? 0x60241038 : 0x60102C38);
            if (on) {
                ctx.fill(x, y, x + CELL - 3, y + 1, 0xFFB98CFF);
                ctx.fill(x, y + CELL - 4, x + CELL - 3, y + CELL - 3, 0xFFB98CFF);
            }
            ctx.enableScissor(x + 1, y + 1, x + CELL - 4, y + CELL - 4);
            draw(ctx, b, x + CELL / 2f - 1.5f, y + CELL / 2f - 1.5f, 34, 36, i == over || on ? time * 2.2f : 28, open);
            ctx.disableScissor();
        }
        ctx.draw();
        String count = I18n.translate("beast.shadowself.count", open(), ALL.length);
        Type.SLANT.centered(ctx, count, x0 + COLS * CELL / 2f - 2, TOP + rows * CELL + 9, 9.5f, 0xFFCDBBE8);
        details(ctx, ALL[chosen], x0 + COLS * CELL + 14, side(width), height, time);
        chips(ctx, width, height, mx, my);
    }

    private static int tall(int height) {
        return Math.min(height - TOP - 22, 226);
    }

    /** Дві кнопки під сторінкою: бій із другом і бій із власною тінню. */
    private static float[] chip(int i, int width, int height) {
        float x = left(width) + COLS * CELL + 14, w = (side(width) - 4) / 2f;
        return new float[]{x + i * (w + 4), TOP + tall(height), w, 14};
    }

    private static void chips(DrawContext ctx, int width, int height, int mx, int my) {
        for (int i = 0; i < 2; i++) {
            float[] c = chip(i, width, height);
            boolean on = mx >= c[0] && mx < c[0] + c[2] && my >= c[1] && my < c[1] + c[3];
            ctx.fill(Math.round(c[0]), Math.round(c[1]), Math.round(c[0] + c[2]), Math.round(c[1] + c[3]), on ? 0xE07A4CC8 : 0xC0341A5C);
            ctx.fill(Math.round(c[0]), Math.round(c[1] + c[3] - 1), Math.round(c[0] + c[2]), Math.round(c[1] + c[3]), i == 0 ? 0xFFFFD98A : 0xFFB98CFF);
            String s = I18n.translate("bout.shadowself.ask." + i);
            Type.BODY.centered(ctx, s, c[0] + c[2] / 2, c[1] + 10, Type.BODY.fit(s, 9.5f, c[2] - 8), 0xFFF0E4FF);
        }
    }

    static List<Integer> kills() {
        return kills;
    }

    private static void details(DrawContext ctx, Beast b, int x, int w, int height, float time) {
        boolean open = known(b);
        int tall = tall(height), pic = Math.min(86, tall < 205 ? tall / 4 + 4 : tall / 3 + 8);
        Shapes.pane(ctx, x, TOP - 4, w, tall, time + 30);
        ctx.enableScissor(x + 3, TOP, x + w - 3, TOP + pic + 6);
        draw(ctx, b, x + w / 2f, TOP + pic / 2f + 2, pic - 4, w - 24, time * 1.6f, open);
        ctx.disableScissor();
        ctx.draw();
        String name = open ? b.type().getName().getString() : "???";
        float y = TOP + pic + 16;
        Type.HEAD.centered(ctx, name, x + w / 2f, y, Type.HEAD.fit(name, 14, w - 16), open ? b.foe ? 0xFFFFB9C2 : 0xFFBFF0DC : 0xFF9A86BC);
        y += 12;
        if (!open) {
            for (Type.Row r : Type.SLANT.wrap(I18n.translate("beast.shadowself.unknown"), 9.5f, w - 20, 0, 0, 0)) {
                Type.SLANT.centered(ctx, r.text(), x + w / 2f, y, 9.5f, 0xFFBFA8E0);
                y += 11;
            }
            y = part(ctx, "where", b, x, y + 4, w, 9.5f);
            return;
        }
        int n = b.ordinal() < kills.size() ? kills.get(b.ordinal()) : 0;
        if (b.foe) {
            Type.SLANT.centered(ctx, n > 0 ? I18n.translate("beast.shadowself.kills", n) : I18n.translate("beast.shadowself.none"), x + w / 2f, y, 9, 0xFFA08CC4);
            y += 11;
        }
        // Пише так дрібно, як треба, щоб усе вмістилось
        float size = 9.8f, left = TOP - 4 + tall - 8 - y;
        while (size > 7 && lines(b, w, size) * (size + 1.6f) + 12 > left) size -= 0.4f;
        for (String s : KINDS) if (told(b, s)) y = part(ctx, s, b, x, y, w, size) + 3;
    }

    private static final String[] KINDS = {"what", "fear", "win", "band"};

    /** Як б'ється проти гурту, знають лише про ворогів. */
    private static boolean told(Beast b, String s) {
        return !s.equals("band") || I18n.hasTranslation("beast.shadowself." + b.id() + ".band");
    }

    private static int lines(Beast b, int w, float size) {
        int n = 0;
        for (String s : KINDS) if (told(b, s)) n += Type.BODY.wrap(I18n.translate("beast.shadowself." + b.id() + "." + s), size, w - 34, 0, 0, 0).size();
        return n;
    }

    private static float part(DrawContext ctx, String s, Beast b, int x, float y, int w, float size) {
        int hue = switch (s) {
            case "fear" -> 0xFFFFD98A;
            case "win" -> 0xFF9BE8B0;
            case "band" -> 0xFFFFA9C0;
            default -> 0xFFCDBBE8;
        };
        Shapes.ring(ctx, x + 13, y + size * 0.3f, 0, 2.6f, hue);
        for (Type.Row r : Type.BODY.wrap(I18n.translate("beast.shadowself." + b.id() + "." + s), size, w - 34, 0, 0, 0)) {
            Type.BODY.draw(ctx, r.text(), x + 22, y + size * 0.65f, size, s.equals("what") || s.equals("where") ? 0xFFEDE2FA : hue);
            y += size + 1.6f;
        }
        return y;
    }

    private static int at(double mx, double my, int width) {
        int x = (int) Math.floor((mx - left(width)) / CELL), y = (int) Math.floor((my - TOP) / CELL), i = y * COLS + x;
        return x < 0 || x >= COLS || y < 0 || i >= ALL.length ? -1 : i;
    }

    static boolean click(double mx, double my, int width, int height) {
        for (int i = 0; i < 2; i++) {
            float[] c = chip(i, width, height);
            if (mx < c[0] || mx >= c[0] + c[2] || my < c[1] || my >= c[1] + c[3]) continue;
            Ring.send(i);
            MinecraftClient.getInstance().setScreen(null);
            return true;
        }
        int i = at(mx, my, width);
        if (i < 0) return false;
        chosen = i;
        return true;
    }

    static boolean key(int key) {
        int d = key == GLFW.GLFW_KEY_RIGHT ? 1 : key == GLFW.GLFW_KEY_LEFT ? -1 : key == GLFW.GLFW_KEY_DOWN ? COLS : key == GLFW.GLFW_KEY_UP ? -COLS : 0;
        if (d == 0) return false;
        choose(chosen + d);
        return true;
    }
}
