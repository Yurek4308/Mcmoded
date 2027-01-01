package ua.shadowself.client;

import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import ua.shadowself.Net;
import ua.shadowself.Rime;
import ua.shadowself.Slant;

import java.util.ArrayList;
import java.util.List;

/** Тріщини на кризі: біжать від середини, замикаються в коло, а тоді коло злітає скалками. Ще борозна від плавця й промінь над ополонкою для того, хто під льодом. */
public final class Frost {
    /** Відрізок тріщини: два кінці відносно середини, коли з'являється (частка замаху) і який завширшки. */
    private record Seg(float x0, float y0, float z0, float x1, float y1, float z1, float born, float wide) {
    }

    /** Скалка криги. */
    private record Chip(float x, float z, float vx, float vy, float vz, float size, float spin, float seed) {
    }

    private static final class Mark {
        final Net.Crack m;
        final List<Seg> segs = new ArrayList<>();
        final List<Chip> chips = new ArrayList<>();
        int age;

        Mark(Net.Crack m) {
            this.m = m;
        }

        int life() {
            return m.kind() == Rime.BREAK ? 34 : m.kind() == Rime.LIGHT ? m.ticks() : m.kind() == Rime.KNOCK ? m.ticks() + 24 : m.kind() == Rime.LOOP ? m.ticks() : m.ticks() + 8;
        }
    }

    private static final List<Mark> ALL = new ArrayList<>();
    /** Скільки тріщин намальовано в останньому кадрі: для перевірки. */
    public static int drawn;

    private Frost() {
    }

    static void clear() {
        ALL.clear();
    }

    static void tick(MinecraftClient mc) {
        if (!mc.isPaused()) ALL.removeIf(k -> ++k.age >= k.life());
    }

    private static float h(int a, int b, int c) {
        return Brush.hash(a, b, c);
    }

    static void add(Net.Crack m) {
        ClientWorld w = MinecraftClient.getInstance().world;
        if (w == null) return;
        if (ALL.size() > 90) ALL.remove(0);
        Mark k = new Mark(m);
        switch (m.kind()) {
            case Rime.BREAK -> {
                // Тріщини під ним своє відслужили
                ALL.removeIf(o -> (o.m.kind() == Rime.SPOT || o.m.kind() == Rime.FALSE) && m.r() > 0.9f && Math.hypot(o.m.x() - m.x(), o.m.z() - m.z()) < m.r() * 0.7);
                int n = Math.round(Quality.cut(Math.round(7 + 11 * m.r()), 5));
                for (int i = 0; i < n; i++) {
                    float a = h(i, 1, m.seed()) * MathHelper.TAU, d = MathHelper.sqrt(h(i, 2, m.seed())) * m.r(), out = 0.03f + 0.11f * h(i, 3, m.seed());
                    k.chips.add(new Chip(MathHelper.cos(a) * d, MathHelper.sin(a) * d, MathHelper.cos(a) * out, (0.24f + 0.34f * h(i, 4, m.seed())) * (0.7f + 0.2f * Math.min(2.2f, m.r())), MathHelper.sin(a) * out, (0.1f + 0.2f * h(i, 5, m.seed())) * (0.75f + 0.25f * Math.min(2.2f, m.r())), 0.15f + 0.35f * h(i, 6, m.seed()), h(i, 7, m.seed()) * 6));
                }
                if (m.r() > 0.9f) {
                    Ripples.add(new Net.Ripple(m.x(), m.y(), m.z(), m.r() * 0.6f, m.r() + 2.4f, 0, 180, 15, 0xF2FCFF));
                    Ripples.add(new Net.Ripple(m.x(), m.y(), m.z(), m.r() * 0.3f, m.r() + 1.2f, 0, 180, 21, Rime.HUE));
                }
            }
            case Rime.LINE -> line(k, w);
            case Rime.LOOP -> loop(k, w);
            case Rime.LIGHT -> {
            }
            default -> star(k, w);
        }
        ALL.add(k);
    }

    private static float up(ClientWorld w, Net.Crack m, float x, float z) {
        double y = Slant.top(w, new BlockPos.Mutable(), MathHelper.floor(m.x() + x), MathHelper.floor(m.y() + 0.4), MathHelper.floor(m.z() + z), 1, 2);
        return Double.isNaN(y) || Math.abs(y - m.y()) > 1.4 ? 0.02f : (float) (y - m.y()) + 0.02f;
    }

    private static void seg(Mark k, ClientWorld w, float x0, float z0, float x1, float z1, float born, float wide) {
        k.segs.add(new Seg(x0, up(w, k.m, x0, z0), z0, x1, up(w, k.m, x1, z1), z1, born, wide));
    }

    /** Промені від удару, гілки на них, дві неповні дуги й зовнішнє коло, яке замикається останнім. */
    private static void star(Mark k, ClientWorld w) {
        float r = k.m.r();
        int s = k.m.seed(), rays = r > 1.5f ? 9 : 6;
        for (int i = 0; i < rays; i++) {
            float a = (i + 0.7f * h(i, 1, s)) * MathHelper.TAU / rays, px = MathHelper.cos(a) * 0.08f * r, pz = MathHelper.sin(a) * 0.08f * r, whole = r * (k.m.kind() == Rime.KNOCK ? 0.6f + 0.5f * h(i, 2, s) : 0.94f);
            int n = r > 1.5f ? 5 : 3;
            for (int j = 1; j <= n; j++) {
                float t = j / (float) n, b = a + (h(i, j, s + 3) - 0.5f) * 0.42f * (1 - 0.3f * t), x = MathHelper.cos(b) * whole * t, z = MathHelper.sin(b) * whole * t;
                seg(k, w, px, pz, x, z, 0.55f * (t - 1f / n), 0.085f * (1 - 0.5f * t) + 0.02f);
                if (j < n && h(i, j, s + 5) > 0.35f) {
                    float c = b + (h(i, j, s + 7) > 0.5f ? 0.75f : -0.75f), l = whole * (0.14f + 0.17f * h(i, j, s + 9));
                    seg(k, w, x, z, x + MathHelper.cos(c) * l, z + MathHelper.sin(c) * l, 0.55f * t, 0.04f);
                }
                px = x;
                pz = z;
            }
        }
        if (k.m.kind() == Rime.KNOCK) return;
        arc(k, w, r * 0.48f, h(0, 1, s) * 6, 0.75f, 0.3f, 0.5f, 0.045f);
        arc(k, w, r, h(0, 2, s) * 6, 1, 0.38f, 0.84f, 0.1f);
    }

    private static void arc(Mark k, ClientWorld w, float r, float from, float part, float born, float end, float wide) {
        int n = Math.round((10 + r * 6) * part);
        float px = 0, pz = 0;
        for (int i = 0; i <= n; i++) {
            float t = i / (float) n, a = from + t * part * MathHelper.TAU, d = r * (1 + 0.07f * (h(i % Math.max(1, Math.round(n / part)), 9, k.m.seed()) - 0.5f)), x = MathHelper.cos(a) * d, z = MathHelper.sin(a) * d;
            // Замикається з двох боків назустріч
            if (i > 0) seg(k, w, px, pz, x, z, born + (end - born) * (t < 0.5f ? t * 2 : 2 - 2 * t), wide);
            px = x;
            pz = z;
        }
    }

    private static void line(Mark k, ClientWorld w) {
        float yaw = k.m.yaw() * MathHelper.RADIANS_PER_DEGREE, fx = -MathHelper.sin(yaw), fz = MathHelper.cos(yaw), l = k.m.r(), px = 0, pz = 0;
        int n = Math.max(3, Math.round(l / 0.8f)), s = k.m.seed();
        for (int i = 1; i <= n; i++) {
            float t = i / (float) n, off = (h(i, 1, s) - 0.5f) * 0.5f, x = fx * l * t - fz * off, z = fz * l * t + fx * off;
            seg(k, w, px, pz, x, z, 0.7f * t, 0.11f);
            if (h(i, 2, s) > 0.3f) {
                float sd = h(i, 3, s) > 0.5f ? 1 : -1, d = 0.35f + 0.6f * h(i, 4, s);
                seg(k, w, x, z, x + (fx * 0.6f - fz * sd) * d, z + (fz * 0.6f + fx * sd) * d, 0.7f * t + 0.1f, 0.045f);
            }
            px = x;
            pz = z;
        }
    }

    /** Коло майбутньої крижини: спершу тонке, а плавець стирає його, прорізаючи наскрізь. */
    private static void loop(Mark k, ClientWorld w) {
        boolean back = k.m.yaw() > 500;
        float from = (back ? k.m.yaw() - 1000 : k.m.yaw()) * MathHelper.RADIANS_PER_DEGREE, px = 0, pz = 0;
        int n = 44;
        for (int i = 0; i <= n; i++) {
            float t = i / (float) n, a = from + (back ? -1 : 1) * t * MathHelper.TAU, d = k.m.r() * (1 + 0.05f * (h(i % n, 9, k.m.seed()) - 0.5f)), x = MathHelper.cos(a) * d, z = MathHelper.sin(a) * d;
            if (i > 0) seg(k, w, px, pz, x, z, t, 0.08f);
            px = x;
            pz = z;
        }
    }

    static void render(WorldRenderContext ctx) {
        drawn = 0;
        if (ALL.isEmpty() && LATER.isEmpty() || ctx.matrixStack() == null || MinecraftClient.getInstance().world == null) {
            LATER.clear();
            return;
        }
        Vec3d cam = ctx.camera().getPos();
        MatrixStack m = ctx.matrixStack();
        var own = MinecraftClient.getInstance().getBufferBuilders().getEntityVertexConsumers();
        ink = own;
        for (Later k : LATER) {
            m.push();
            m.translate(k.at.x - cam.x, k.at.y - cam.y, k.at.z - cam.z);
            k.draw.accept(m, own);
            m.pop();
        }
        LATER.clear();
        float delta = ctx.tickCounter().getTickDelta(false);
        for (Mark k : ALL) {
            if (cam.squaredDistanceTo(k.m.x(), k.m.y(), k.m.z()) > 60 * 60) continue;
            float age = k.age + delta;
            m.push();
            m.translate(k.m.x() - cam.x, k.m.y() - cam.y, k.m.z() - cam.z);
            if (k.m.kind() == Rime.BREAK) chips(k, age, m, ctx);
            else if (k.m.kind() == Rime.LIGHT) shaft(k, age, m, ctx);
            else cracks(k, age, m, ctx);
            m.pop();
            drawn++;
        }
        own.draw();
    }

    /** Те, що лежить на самій кризі, малюється вже після неї: інакше крізь темну пляму видно дно, а не лід. */
    private record Later(Vec3d at, java.util.function.BiConsumer<MatrixStack, net.minecraft.client.render.VertexConsumerProvider> draw) {
    }

    private static final List<Later> LATER = new ArrayList<>();
    private static net.minecraft.client.render.VertexConsumerProvider ink;

    static void later(Vec3d at, java.util.function.BiConsumer<MatrixStack, net.minecraft.client.render.VertexConsumerProvider> draw) {
        if (LATER.size() < 40) LATER.add(new Later(at, draw));
    }

    private static void cracks(Mark k, float age, MatrixStack m, WorldRenderContext ctx) {
        boolean loop = k.m.kind() == Rime.LOOP, knock = k.m.kind() == Rime.KNOCK, fake = k.m.kind() == Rime.FALSE;
        float p = loop ? (age - 20) / (k.m.ticks() - 20) : knock ? Math.min(1, age / 5) * 1.2f : age / k.m.ticks(), gone = knock ? MathHelper.clamp((age - 5) / (k.life() - 5), 0, 1) : MathHelper.clamp((age - k.m.ticks()) / 8, 0, 1);
        float live = (1 - gone) * (loop ? Math.min(1, age / 8) : 1), warm = loop || knock ? 0.35f : smooth(MathHelper.clamp((p - 0.55f) / 0.45f, 0, 1)), flash = warm * (0.75f + 0.25f * MathHelper.sin(age * 1.7f));
        if (fake) {
            p = Math.min(p, 0.62f); // несправжнє так і не замикається
            flash *= 0.25f;
        }
        float q = p, blaze = flash;
        if (!knock && !loop && !fake && k.m.kind() == Rime.SPOT) { // під справжнім темніє: там уже хтось є
            float dark = smooth(MathHelper.clamp(p * 1.25f, 0, 1));
            float wide = k.m.r() * (0.25f + 0.7f * dark), deep = 0.8f * dark * live;
            dark(m, ink, 0xF000F0, 6, 28, (s, t, out) -> {
                float a = t * MathHelper.TAU, r = wide * s * (1 + 0.05f * MathHelper.sin(a * 3 + age * 0.09f) + 0.04f * MathHelper.sin(a * 5 - age * 0.07f));
                out.set(MathHelper.cos(a) * r, 0.016f, MathHelper.sin(a) * r);
            }, (s, t) -> deep * MathHelper.clamp((1 - s) * 2.6f, 0, 1));
        }
        int from = Quality.light() ? 2 : 1;
        Metal.draw(m, ink, Liquid.BRIGHT, 1, o -> {
            for (int i = 0; i < k.segs.size(); i++) {
                Seg s = k.segs.get(i);
                float seen = loop ? q > s.born ? 0 : 1 : MathHelper.clamp((q - s.born) / 0.1f, 0, 1);
                if (seen <= 0 || from > 1 && s.wide < 0.05f && i % 2 == 0) continue;
                float[] a = {s.x0, s.y0, s.z0}, b = {s.x0 + (s.x1 - s.x0) * seen, s.y0 + (s.y1 - s.y0) * seen, s.z0 + (s.z1 - s.z0) * seen};
                float near = loop ? MathHelper.clamp(1 - (s.born - Math.max(0, q)) * 7, 0, 1) : 0;
                o.smoke(a, b, s.wide * 2.6f, s.wide * 2.6f, 0x061426, 0.85f * live, 0.85f * live);
                o.beam(a, b, s.wide * (1.25f + 0.9f * blaze + near), blaze > 0.5f || near > 0.3f ? 0xE6FAFF : 0x8AD4FA, live * (0.42f + 0.58f * Math.max(blaze, near)));
            }
        });
    }

    private static float smooth(float t) {
        return t * t * (3 - 2 * t);
    }

    private static void chips(Mark k, float age, MatrixStack m, WorldRenderContext ctx) {
        int light = net.minecraft.client.render.WorldRenderer.getLightmapCoordinates(ctx.world(), BlockPos.ofFloored(k.m.x(), k.m.y() + 1, k.m.z()));
        float fade = MathHelper.clamp((k.life() - age) / 8, 0, 1);
        Metal.draw(m, ink, light, 1, o -> {
            for (Chip c : k.chips) {
                float fall = 0.036f, y = 0.05f + c.vy * age - fall * age * age / 2, x = c.x + c.vx * age, z = c.z + c.vz * age;
                float floor = y < 0.06f && c.vy - fall * age < 0 ? 1 : 0; // упала й тане
                if (floor > 0) y = 0.05f;
                float size = c.size * fade * (floor > 0 ? 0.8f : 1);
                if (size < 0.01f) continue;
                shard(o, x, y, z, size, c.seed + (floor > 0 ? 9 : c.spin * age), c.seed);
            }
            if (age < 7 && k.m.r() > 0.9f) {
                float t = age / 7;
                o.spot(new float[]{0, 0.5f, 0}, k.m.r() * (1.4f + 1.6f * t), 0xC8F0FF, 0.85f * (1 - t));
                for (int i = 0; i < 9; i++) { // стовпчики бризок по колу
                    float a = (i + h(i, 1, k.m.seed())) * MathHelper.TAU / 9, r = k.m.r() * (0.55f + 0.4f * t), up = (1.2f + 1.3f * h(i, 2, k.m.seed())) * MathHelper.sin(t * 2.6f);
                    o.beam(new float[]{MathHelper.cos(a) * r, 0, MathHelper.sin(a) * r}, new float[]{MathHelper.cos(a) * r * 1.35f, up, MathHelper.sin(a) * r * 1.35f}, 0.28f * (1 - 0.5f * t), 0xBFE9FF, 0.6f * (1 - t));
                }
            }
        });
    }

    /** Гостра крижина: п'ять граней до вістря в кожен бік, жодної коробки. */
    static void shard(Forge.Out o, float x, float y, float z, float r, float turn, float seed) {
        float a = turn, b = seed * 1.7f + turn * 0.6f, dx = MathHelper.cos(a) * MathHelper.cos(b), dy = MathHelper.sin(b), dz = MathHelper.sin(a) * MathHelper.cos(b), ux = -MathHelper.sin(a), uz = MathHelper.cos(a);
        float vx = dy * uz, vy = dz * ux - dx * uz, vz = -dy * ux;
        float[] tip = {x + dx * r * 1.5f, y + dy * r * 1.5f, z + dz * r * 1.5f}, end = {x - dx * r * 0.9f, y - dy * r * 0.9f, z - dz * r * 0.9f};
        float[] last = null;
        for (int i = 0; i <= 5; i++) {
            float w = i * MathHelper.TAU / 5, c = MathHelper.cos(w) * r * 0.55f * (1 + 0.3f * MathHelper.sin(seed * 5 + i % 5 * 2)), s = MathHelper.sin(w) * r * 0.55f;
            float[] p = {x + ux * c + vx * s, y + vy * s, z + uz * c + vz * s};
            if (last != null) {
                int tone = i % 2 == 0 ? 0x9AD4EE : 0xC6ECFA;
                o.face(last, p, tip, tip, tone, tone, 0xF4FDFF, 0xF4FDFF, 0.25f, 0, Forge.CRYSTAL, null);
                o.face(p, last, end, end, tone, tone, 0x5C9CC0, 0x5C9CC0, 0.15f, 0, Forge.CRYSTAL, null);
            }
            last = p;
        }
    }

    interface Spread {
        void at(float s, float t, org.joml.Vector3f out);
    }

    interface Depth {
        float at(float s, float t);
    }

    private static final net.minecraft.client.render.RenderLayer DARK = net.minecraft.client.render.RenderLayer.getEntityTranslucent(ua.shadowself.ShadowSelf.id("textures/entity/plain.png"));
    private static final int NAVY = 0x071A30;

    /** Темна пляма на кризі: рівна, без блиску й прожилок, з м'яким краєм. Саме так видно велике крізь лід. */
    static void dark(MatrixStack m, net.minecraft.client.render.VertexConsumerProvider buffers, int light, int rows, int cols, Spread shape, Depth deep) {
        var out = buffers.getBuffer(DARK);
        org.joml.Matrix4f at = m.peek().getPositionMatrix();
        org.joml.Vector3f v = new org.joml.Vector3f();
        float[][] p = new float[(rows + 1) * (cols + 1)][];
        for (int i = 0; i <= rows; i++) for (int k = 0; k <= cols; k++) {
            float s = i / (float) rows, t = k / (float) cols;
            shape.at(s, t, v);
            p[i * (cols + 1) + k] = new float[]{v.x, v.y, v.z, MathHelper.clamp(deep.at(s, t), 0, 1)};
        }
        for (int i = 0; i < rows; i++) for (int k = 0; k < cols; k++) {
            int a = i * (cols + 1) + k, b = a + cols + 1;
            float[][] q = {p[a], p[a + 1], p[b + 1], p[b]};
            if (q[0][3] + q[1][3] + q[2][3] + q[3][3] < 0.02f) continue;
            for (float[] c : q) out.vertex(at, c[0], c[1], c[2]).color((int) (c[3] * 255) << 24 | NAVY).texture(0.5f, 0.5f).overlay(net.minecraft.client.render.OverlayTexture.DEFAULT_UV).light(light).normal(m.peek(), 0, 1, 0);
        }
    }

    /** Брила криги в польоті: кілька кристалів, що обертаються гуртом. */
    static void chunk(Forge.Out o, float time) {
        for (int i = 0; i < 9; i++) {
            float a = i * 2.4f + time * 0.34f, h = 0.3f * MathHelper.sin(i * 1.9f), r = i == 0 ? 0 : 0.24f + 0.08f * MathHelper.sin(i * 3.1f);
            shard(o, MathHelper.cos(a) * r, h, MathHelper.sin(a) * r, i == 0 ? 0.42f : 0.26f + 0.06f * MathHelper.sin(i * 5), i * 1.3f + time * 0.34f, i);
        }
        o.spot(new float[]{0, 0, 0}, 1.5f, 0x9FDCFF, 0.5f);
    }

    /** Промінь крізь ополонку: хто під льодом, той бачить, куди випливати. */
    private static void shaft(Mark k, float age, MatrixStack m, WorldRenderContext ctx) {
        float live = Math.min(1, age / 10) * MathHelper.clamp((k.life() - age) / 20, 0, 1), beat = 0.85f + 0.15f * MathHelper.sin(age * 0.2f);
        Metal.draw(m, ink, Liquid.BRIGHT, 1, o -> {
            o.beam(new float[]{0, -7, 0}, new float[]{0, 0.4f, 0}, 1.9f * beat, 0xBDEBFF, 0.5f * live);
            o.beam(new float[]{0, -6, 0}, new float[]{0, 0.4f, 0}, 0.6f, 0xFFFFFF, 0.55f * live);
            o.spot(new float[]{0, -0.1f, 0}, 2.6f * beat, 0xD8F6FF, 0.7f * live);
        });
        if (k.age % 20 == 0 && age - k.age < 0.5f && !MinecraftClient.getInstance().isPaused() && k.chips.size() < k.age / 20 + 1) {
            k.chips.add(null);
            Ripples.add(new Net.Ripple(k.m.x(), k.m.y(), k.m.z(), 0.3f, 2.2f, 0, 180, 22, 0xD8F6FF));
        }
    }
}
