package ua.shadowself.client;

import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.render.WorldRenderer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;
import net.minecraft.util.math.Vec3d;
import ua.shadowself.Net;

import java.util.ArrayList;
import java.util.List;

/** Усе, що лишає по собі Назирець: босі відбитки, замкнений слід, кліпання і холодні долоні на твоїх очах. */
public final class Gaze {
    private static final class Mark {
        final Net.Fx m;
        int age;

        Mark(Net.Fx m) {
            this.m = m;
        }
    }

    private static final List<Mark> PRINTS = new ArrayList<>(), LOOP = new ArrayList<>();
    private static int blink = -1, blinks, hands = -1, clock;
    private static float cover, lastCover;
    private static boolean lets;
    /** Скільки відбитків намальовано в останньому кадрі: для перевірки. */
    public static int drawn;

    private Gaze() {
    }

    static void add(Net.Fx m) {
        switch (m.kind()) {
            case Net.FX_PRINT -> {
                if (PRINTS.size() > 90) PRINTS.remove(0);
                PRINTS.add(new Mark(m));
            }
            case Net.FX_LOOP -> LOOP.add(new Mark(m));
            case Net.FX_BLINK -> {
                blink = 0;
                blinks = m.ticks();
            }
            case Net.FX_HANDS -> {
                hands = m.a() > 0 ? -1 : m.ticks();
                lets = m.a() > 0;
            }
            default -> {
            }
        }
    }

    static void clear() {
        PRINTS.clear();
        LOOP.clear();
        blink = hands = -1;
        cover = lastCover = 0;
    }

    public static float cover() {
        return cover;
    }

    public static boolean blinking() {
        return blink >= 0;
    }

    public static int loop() {
        return LOOP.size();
    }

    static void tick(MinecraftClient mc) {
        clock++;
        PRINTS.removeIf(p -> ++p.age > p.m.ticks());
        LOOP.removeIf(p -> ++p.age > p.m.ticks());
        if (blink >= 0 && ++blink > blinks) blink = -1;
        lastCover = cover;
        if (hands > 0) hands--;
        cover = MathHelper.clamp(cover + (hands > 0 ? 0.078f : lets ? -0.3f : -0.12f), 0, 1);
        if (hands == 0) hands = -1;
    }

    // ---- На землі ----

    static void render(WorldRenderContext ctx) {
        drawn = 0;
        MinecraftClient mc = MinecraftClient.getInstance();
        if (PRINTS.isEmpty() && LOOP.isEmpty() || mc.world == null || ctx.matrixStack() == null || ctx.consumers() == null) return;
        Vec3d cam = ctx.camera().getPos();
        MatrixStack m = ctx.matrixStack();
        float delta = ctx.tickCounter().getTickDelta(false), time = clock + delta;
        for (Mark p : PRINTS) {
            Net.Fx f = p.m;
            if (cam.squaredDistanceTo(f.x(), f.y(), f.z()) > 40 * 40) continue;
            float a = Math.min(1, (p.age + delta) / 4) * MathHelper.clamp((f.ticks() - p.age - delta) / 60, 0, 1);
            if (a < 0.03f) continue;
            m.push();
            m.translate(f.x() - cam.x, f.y() + 0.012 + 0.0008 * (Math.floorMod(Float.floatToIntBits((float) (f.x() * 7 + f.z() * 13)), 7)) - cam.y, f.z() - cam.z);
            m.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(-f.a()));
            float s = f.b();
            Metal.draw(m, ctx.consumers(), WorldRenderer.getLightmapCoordinates(mc.world, BlockPos.ofFloored(f.x(), f.y() + 0.3, f.z())), 0, o -> foot(o, s, a));
            m.pop();
            drawn++;
        }
        for (Mark p : LOOP) {
            Net.Fx f = p.m;
            float in = Math.min(1, (p.age + delta) / 10), out = MathHelper.clamp((f.ticks() - p.age - delta) / 30, 0, 1), k = in * out;
            m.push();
            m.translate(f.x() - cam.x, f.y() - cam.y, f.z() - cam.z);
            Metal.draw(m, ctx.consumers(), LightmapTextureManager.MAX_LIGHT_COORDINATE, 1, o -> { // слід натягнувся, як линва, і тремтить, коли він об нього б'ється
                float w = (float) (f.x() + f.z());
                float[] a = {0, 0.07f + 0.03f * MathHelper.sin(time * 0.3f + w * 3), 0}, b = {f.a(), 0.07f + 0.03f * MathHelper.sin(time * 0.3f + (w + f.a() + f.b()) * 3), f.b()};
                o.beam(a, b, 0.1f * k, 0xB88CFF, k);
                float up = 0.9f + 0.25f * MathHelper.sin(time * 0.11f + w * 2);
                o.beam(a, new float[]{f.a() * 0.2f, up * k, f.b() * 0.2f}, 0.035f * k, 0x7A4FD0, 0.55f * k);
            });
            m.pop();
        }
    }

    /** Боса ступня, задовга для людини: п'ята, вузьке склепіння, подушечки й п'ять пальців. */
    private static void foot(Forge.Out o, float side, float a) {
        int c = (int) (255 * 0.82f * a) << 24 | 0x07050A;
        float[][] sole = {{-0.045f, -0.19f, 0.045f}, {-0.05f, -0.12f, 0.055f}, {-0.012f, -0.01f, 0.05f}, {-0.05f, 0.1f, 0.062f}, {-0.05f, 0.16f, 0.055f}};
        for (int i = 0; i + 1 < sole.length; i++) {
            float[] p = sole[i], q = sole[i + 1];
            flat(o, p[0] * side, p[1], p[2] * side, q[0] * side, q[1], q[2] * side, c);
        }
        for (int i = 0; i < 5; i++) {
            float x = (-0.048f + 0.025f * i) * side, z = 0.2f + 0.018f * (2 - i), r = i == 0 ? 0.014f : 0.009f, l = i == 0 ? 0.03f : 0.045f;
            flat(o, x - r, z, x + r, x - r, z + l, x + r, c);
        }
    }

    private static void flat(Forge.Out o, float x0, float z0, float x1, float x2, float z1, float x3, int c) {
        float[] a = {x0, 0, z0}, b = {x1, 0, z0}, d = {x3, 0, z1}, e = {x2, 0, z1};
        o.smoke(new float[]{(x0 + x1) / 2, 0, z0}, new float[]{(x2 + x3) / 2, 0, z1}, Math.abs(x1 - x0) / 2, Math.abs(x3 - x2) / 2, c & 0xFFFFFF, (c >>> 24) / 255f, (c >>> 24) / 255f);
        o.face(a, b, d, e, 0xFF000000 | c & 0xFFFFFF, 0);
        o.face(e, d, b, a, 0xFF000000 | c & 0xFFFFFF, 0);
    }

    // ---- На очах ----

    static void overlay(DrawContext ctx, float delta) {
        int w = ctx.getScaledWindowWidth(), h = ctx.getScaledWindowHeight();
        if (blink >= 0) {
            float t = (blink + delta) / Math.max(1, blinks), shut = MathHelper.clamp(Math.min(t / 0.28f, (1 - t) / 0.35f), 0, 1);
            int y = Math.round(h * 0.52f * shut);
            ctx.fill(0, 0, w, y, 0xFF000000);
            ctx.fill(0, h - y, w, h, 0xFF000000);
            for (int i = 1; i < 6; i++) { // повіки м'які по краю
                int a = 150 - 26 * i;
                ctx.fill(0, y + (i - 1) * 4, w, y + i * 4, a << 24);
                ctx.fill(0, h - y - i * 4, w, h - y - (i - 1) * 4, a << 24);
            }
        }
        float k = MathHelper.lerp(delta, lastCover, cover);
        if (k <= 0.01f) return;
        float in = k * k * (3 - 2 * k), time = clock + delta;
        ctx.fill(0, 0, w, h, (int) (235 * MathHelper.clamp((k - 0.35f) / 0.65f, 0, 1)) << 24);
        for (int i = 0; i < 2; i++) hand(ctx, w, h, i == 0 ? 1 : -1, in, time);
    }

    /** Довгі бліді пальці заходять із-за скронь і стуляються. */
    private static void hand(DrawContext ctx, int w, int h, int side, float in, float time) {
        var m = ctx.getMatrices();
        float u = h / 100f;
        for (int i = 0; i < 4; i++) {
            float late = MathHelper.clamp(in * 1.35f - 0.09f * i, 0, 1), len = (w * 0.40f + 4 * u) / 3, y = h * (0.18f + 0.2f * i), x = side > 0 ? -len * 3.1f * (1 - late) - 3 * u : w + len * 3.1f * (1 - late) + 3 * u;
            m.push();
            m.translate(x, y, 0);
            if (side < 0) m.multiply(RotationAxis.POSITIVE_Z.rotation(MathHelper.PI)); // не дзеркалом, бо вивернуту грань гра не малює
            float curl = 0.05f * MathHelper.sin(time * 0.22f + i);
            m.multiply(RotationAxis.POSITIVE_Z.rotation(side * (0.16f - 0.10f * i) + curl));
            for (int j = 0; j < 3; j++) {
                float thick = (8.6f - 1.7f * j) * u;
                bone(ctx, len, thick, j, u);
                m.translate(len, 0, 0);
                m.multiply(RotationAxis.POSITIVE_Z.rotation(side * 0.10f + curl * 2));
            }
            m.pop();
        }
    }

    private static void bone(DrawContext ctx, float len, float thick, int j, float u) {
        int l = Math.round(len), t = Math.round(thick / 2), px = Math.max(1, Math.round(u * 1.1f));
        ctx.fill(-px, -t - px, l + px, t + px, 0xFF0A0709);
        ctx.fill(0, -t, l, t, 0xFFA79A8A);
        ctx.fill(0, -t, l, -t + Math.max(1, t / 2), 0xFFD6CAB6);
        ctx.fill(0, t - Math.max(1, t / 2), l, t, 0xFF6A5E55);
        for (int i = 0; i < 3; i++) ctx.fill(l - px * (4 + i * 3), -t, l - px * (3 + i * 3), t / 3, 0xFF7E7165); // зморшки на суглобі
        if (j == 2) { // ніготь
            ctx.fill(l - px * 9, -t + px, l + px * 4, t - px, 0xFF1A1214);
            ctx.fill(l - px * 9, -t + px, l + px * 2, -t + px * 2, 0xFF4A3A3C);
        }
    }
}
