package ua.shadowself.client;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.BufferRenderer;
import net.minecraft.client.render.BuiltBuffer;
import net.minecraft.client.render.GameRenderer;
import net.minecraft.client.render.Tessellator;
import net.minecraft.client.render.VertexFormat;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;
import ua.shadowself.Eclipse;

/**
 * Чорне сонце: на нього напливає крапля темряви, край її хлюпає, з-під неї б'є корона, а чорні струмені розтікаються небом.
 * Довкола всього обрію стоїть захід.
 */
public final class EclipseSky {
    private static final float FAR = 99, R = 12;
    private static final int N = 96;

    private EclipseSky() {
    }

    // ---- Скільки темряви просто зараз: для кольорів неба, хмар, туману й світла ----

    public static float depth(float delta) {
        ClientWorld w = MinecraftClient.getInstance().world;
        return w == null ? 0 : Eclipse.depth(w, delta);
    }

    /** Колір неба чи туману крізь темряву. */
    public static Vec3d dim(Vec3d c, float k, int to) {
        if (k <= 0) return c;
        float t = k * k * (3 - 2 * k) * 0.93f;
        return new Vec3d(MathHelper.lerp(t, c.x, (to >> 16 & 255) / 255.0), MathHelper.lerp(t, c.y, (to >> 8 & 255) / 255.0), MathHelper.lerp(t, c.z, (to & 255) / 255.0));
    }

    // ---- Малюнок ----

    public static void render(Matrix4f view, float delta) {
        MinecraftClient client = MinecraftClient.getInstance();
        ClientWorld w = client.world;
        float k = depth(delta);
        if (w == null || k <= 0) return;
        float clear = 1 - w.getRainGradient(delta), time = w.getTime() % 720000 + delta, side = Eclipse.side(w, delta);
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShaderColor(1, 1, 1, 1);
        RenderSystem.setShader(GameRenderer::getPositionColorProgram);
        float full = MathHelper.clamp((k - 0.55f) / 0.45f, 0, 1);
        full = full * full * (3 - 2 * full);
        horizon(new Matrix4f(view), full * (0.35f + 0.65f * clear), time);
        if (clear > 0.02f) {
            Matrix4f sun = new Matrix4f(view).rotate(RotationAxis.POSITIVE_Y.rotationDegrees(-90)).rotate(RotationAxis.POSITIVE_X.rotationDegrees(w.getSkyAngle(delta) * 360));
            RenderSystem.blendFunc(GlStateManager.SrcFactor.SRC_ALPHA, GlStateManager.DstFactor.ONE);
            corona(sun, full * clear, time);
            round(sun, Math.min(1, k * 7) * (1 - full) * clear);
            RenderSystem.defaultBlendFunc();
            tendrils(sun, full * clear, time);
            float slide = side * R * 2.15f;
            disc(sun, 0, slide, Math.min(1, k * 14) * clear, time);
            RenderSystem.blendFunc(GlStateManager.SrcFactor.SRC_ALPHA, GlStateManager.DstFactor.ONE);
            rim(sun, slide, full * clear, time);
            float ring = MathHelper.clamp(1 - Math.abs(k - 0.93f) / 0.055f, 0, 1);
            if (ring > 0) diamond(sun, slide - Math.signum(side) * R * 0.97f, ring * clear, time);
        }
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableBlend();
        RenderSystem.enableCull();
        RenderSystem.depthMask(true);
    }

    private static BufferBuilder begin() {
        return Tessellator.getInstance().begin(VertexFormat.DrawMode.QUADS, VertexFormats.POSITION_COLOR);
    }

    private static void end(BufferBuilder b) {
        BuiltBuffer done = b.endNullable();
        if (done != null) BufferRenderer.drawWithGlobalProgram(done);
    }

    private static void put(BufferBuilder b, Matrix4f m, float x, float z, int color, float a) {
        b.vertex(m, x, FAR, z).color(color >> 16 & 255, color >> 8 & 255, color & 255, MathHelper.clamp((int) (255 * a), 0, 255));
    }

    /** Край краплі: хлюпає повільно й нерівно. */
    private static float wave(float a, float t) {
        return R * (1 + 0.018f * MathHelper.sin(a * 3 + t * 0.045f) + 0.014f * MathHelper.sin(a * 5 - t * 0.062f) + 0.009f * MathHelper.sin(a * 9 + t * 0.09f));
    }

    /** Доки місяць насувається, сонце кругле: сяйво ховає кути. */
    private static void round(Matrix4f m, float a) {
        if (a < 0.01f) return;
        BufferBuilder b = begin();
        for (int i = 0; i < N; i++) {
            float p = i * MathHelper.TAU / N, q = (i + 1) * MathHelper.TAU / N;
            band(b, m, 0, 0, p, q, 0, 0, R * 0.95f, R * 0.95f, 0xFFFDF2, a, 0xFFF6DA, a);
            band(b, m, 0, 0, p, q, R * 0.95f, R * 0.95f, R * 1.02f, R * 1.02f, 0xFFF6DA, a, 0xFFEBC0, 0.55f * a);
            band(b, m, 0, 0, p, q, R * 1.02f, R * 1.02f, R * 2.6f, R * 2.6f, 0xFFEBC0, 0.55f * a, 0xFFD890, 0);
        }
        end(b);
    }

    private static void disc(Matrix4f m, float x, float z, float a, float t) {
        BufferBuilder b = begin();
        for (int i = 0; i < N; i++) {
            float p = i * MathHelper.TAU / N, q = (i + 1) * MathHelper.TAU / N, rp = wave(p, t), rq = wave(q, t);
            band(b, m, x, z, p, q, 0, 0, rp * 0.9f, rq * 0.9f, 0x05030B, a, 0x05030B, a);
            band(b, m, x, z, p, q, rp * 0.9f, rq * 0.9f, rp, rq, 0x05030B, a, 0x0B0618, a);
            band(b, m, x, z, p, q, rp, rq, rp * 1.035f, rq * 1.035f, 0x0B0618, a, 0x0B0618, 0);
        }
        // Полиск на краплі: вона мокра
        for (int i = 0; i < 26; i++) {
            float p = 3.5f + i * 0.045f, q = p + 0.045f, u = MathHelper.sin(i / 26f * MathHelper.PI), v = MathHelper.sin((i + 1) / 26f * MathHelper.PI), s = 0.8f + 0.02f * MathHelper.sin(t * 0.05f);
            band(b, m, x, z, p, q, R * (s - 0.05f * u), R * (s - 0.05f * v), R * s, R * s, 0x6B4AA8, 0, 0x8E6AD0, 0.34f * a * u);
            band(b, m, x, z, p, q, R * s, R * s, R * (s + 0.03f * u), R * (s + 0.03f * v), 0x8E6AD0, 0.34f * a * u, 0x6B4AA8, 0);
        }
        end(b);
    }

    private static void band(BufferBuilder b, Matrix4f m, float x, float z, float p, float q, float p0, float q0, float p1, float q1, int in, float a0, int out, float a1) {
        float cp = MathHelper.cos(p), sp = MathHelper.sin(p), cq = MathHelper.cos(q), sq = MathHelper.sin(q);
        put(b, m, x + cp * p0, z + sp * p0, in, a0);
        put(b, m, x + cp * p1, z + sp * p1, out, a1);
        put(b, m, x + cq * q1, z + sq * q1, out, a1);
        put(b, m, x + cq * q0, z + sq * q0, in, a0);
    }

    /** Довжина променя корони в цей бік: кілька довгих пасом, решта коротка. */
    private static float ray(float a, float t) {
        float s = 0.5f + 0.5f * MathHelper.sin(a * 2 + 0.7f + 0.25f * MathHelper.sin(t * 0.004f)), l = 0.5f + 0.5f * MathHelper.sin(a * 5 - t * 0.006f), f = 0.5f + 0.5f * MathHelper.sin(a * 13 + t * 0.011f), g = 0.5f + 0.5f * MathHelper.sin(a * 29 - t * 0.017f);
        return 1.5f + 1.5f * s * s + 0.9f * l * l * l + 0.45f * f + 0.22f * g;
    }

    private static void corona(Matrix4f m, float a, float t) {
        if (a < 0.01f) return;
        BufferBuilder b = begin();
        float beat = 0.93f + 0.07f * MathHelper.sin(t * 0.05f);
        int n = N * 2;
        for (int i = 0; i < n; i++) {
            float p = i * MathHelper.TAU / n, q = (i + 1) * MathHelper.TAU / n, rp = ray(p, t), rq = ray(q, t);
            float sp = 0.55f + 0.45f * MathHelper.sin(p * 17 + t * 0.02f) * MathHelper.sin(p * 7 - t * 0.013f);
            band(b, m, 0, 0, p, q, R * 0.8f, R * 0.8f, R * 1.16f, R * 1.16f, 0xFFF4DC, 0.95f * a * beat, 0xFFE3B8, 0.7f * a * beat);
            band(b, m, 0, 0, p, q, R * 1.16f, R * 1.16f, R * (1 + 0.42f * (rp - 1)), R * (1 + 0.42f * (rq - 1)), 0xFFE3B8, 0.7f * a * beat, 0xC79CFF, 0.34f * a * (0.6f + 0.4f * sp));
            band(b, m, 0, 0, p, q, R * (1 + 0.42f * (rp - 1)), R * (1 + 0.42f * (rq - 1)), R * rp * 1.12f, R * rq * 1.12f, 0xC79CFF, 0.34f * a * (0.6f + 0.4f * sp), 0x6A35C8, 0);
        }
        for (int i = 0; i < N; i++) band(b, m, 0, 0, i * MathHelper.TAU / N, (i + 1) * MathHelper.TAU / N, R, R, R * 6.5f, R * 6.5f, 0x7A4AE0, 0.26f * a, 0x3A1A90, 0); // сяйво довкола
        end(b);
    }

    /** Тонкий жар на самому краї й кілька язиків. */
    private static void rim(Matrix4f m, float z, float a, float t) {
        if (a < 0.01f) return;
        BufferBuilder b = begin();
        for (int i = 0; i < N; i++) {
            float p = i * MathHelper.TAU / N, q = (i + 1) * MathHelper.TAU / N, rp = wave(p, t), rq = wave(q, t), u = flame(p, t), v = flame(q, t);
            band(b, m, 0, z, p, q, rp * 0.985f, rq * 0.985f, rp * 1.012f, rq * 1.012f, 0xFF7A5A, 0, 0xFFC09A, 0.85f * a);
            band(b, m, 0, z, p, q, rp * 1.012f, rq * 1.012f, rp * (1.03f + u), rq * (1.03f + v), 0xFFC09A, 0.85f * a, 0xE04A6A, 0);
        }
        end(b);
    }

    private static float flame(float a, float t) {
        float s = Math.max(0, MathHelper.sin(a * 3 + 1.1f + t * 0.003f) * MathHelper.sin(a * 7 - t * 0.008f));
        return 0.02f + 0.13f * s * s * (0.75f + 0.25f * MathHelper.sin(t * 0.08f + a * 11));
    }

    /** Останній промінь на краю: спалахує, коли темрява от-от зімкнеться або щойно відпустила. */
    private static void diamond(Matrix4f m, float z, float a, float t) {
        BufferBuilder b = begin();
        for (int i = 0; i < 40; i++) {
            float p = i * MathHelper.TAU / 40, q = (i + 1) * MathHelper.TAU / 40;
            band(b, m, 0, z, p, q, 0, 0, R * 0.22f, R * 0.22f, 0xFFFFFF, a, 0xFFF6DF, 0.85f * a);
            band(b, m, 0, z, p, q, R * 0.22f, R * 0.22f, R * 1.1f, R * 1.1f, 0xFFF0CC, 0.6f * a, 0xFFC890, 0);
        }
        for (int i = 0; i < 6; i++) { // проміння, що сходить нанівець
            float p = i * MathHelper.PI / 3 + 0.3f + 0.05f * MathHelper.sin(t * 0.1f), len = R * (i % 3 == 0 ? 4.2f : 2.4f) * a, c = MathHelper.cos(p), s = MathHelper.sin(p), w = R * 0.07f;
            for (int o = -1; o <= 1; o += 2) {
                put(b, m, 0, z, 0xFFFFFF, 0.9f * a);
                put(b, m, -s * w * o + c * len * 0.12f, z + c * w * o + s * len * 0.12f, 0xFFE8C0, 0);
                put(b, m, c * len, z + s * len, 0xFFD8A0, 0);
                put(b, m, c * len * 0.5f, z + s * len * 0.5f, 0xFFF0D8, 0.4f * a);
            }
        }
        end(b);
    }

    /** Чорні струмені, що розтікаються від сонця, мов туш у воді. */
    private static void tendrils(Matrix4f m, float a, float t) {
        if (a < 0.01f) return;
        BufferBuilder b = begin();
        int parts = 26;
        for (int i = 0; i < 11; i++) {
            float from = i * 2.399963f, len = (2.6f + 2.4f * (0.5f + 0.5f * MathHelper.sin(i * 7.3f))) * R * a, wide = R * (0.13f + 0.09f * (0.5f + 0.5f * MathHelper.sin(i * 3.1f))), px = 0, pz = 0, pn = 0, pm = 0, pw = 0, pa = 0;
            for (int s = 0; s <= parts; s++) {
                float u = s / (float) parts, r = R * 0.8f + len * u, bend = from + 0.55f * u * u * MathHelper.sin(t * 0.006f + i * 1.7f) + 0.13f * u * MathHelper.sin(u * 7 - t * 0.025f + i);
                float x = MathHelper.cos(bend) * r, z = MathHelper.sin(bend) * r, nx = -MathHelper.sin(bend), nz = MathHelper.cos(bend);
                float w = wide * (1 - 0.8f * u) * (1 + 0.45f * MathHelper.sin(u * 13 - t * 0.05f + i * 2)), alpha = 0.8f * a * (1 - u) * (1 - u * 0.4f);
                if (s > 0) for (int o = -1; o <= 1; o += 2) {
                    put(b, m, px, pz, 0x0A0516, pa);
                    put(b, m, px + pn * pw * o, pz + pm * pw * o, 0x1A0D38, 0);
                    put(b, m, x + nx * w * o, z + nz * w * o, 0x1A0D38, 0);
                    put(b, m, x, z, 0x0A0516, alpha);
                }
                px = x;
                pz = z;
                pn = nx;
                pm = nz;
                pw = w;
                pa = alpha;
            }
        }
        end(b);
    }

    /** Захід одразу з усіх боків. */
    private static void horizon(Matrix4f m, float a, float t) {
        if (a < 0.01f) return;
        BufferBuilder b = begin();
        int cols = 48;
        float[] up = {-0.14f, 0.0f, 0.055f, 0.13f, 0.26f, 0.45f};
        int[] color = {0xE8703A, 0xF08A48, 0xE06A50, 0x9A3F7A, 0x4A2478, 0x1E1048};
        float[] show = {0.75f, 0.8f, 0.62f, 0.42f, 0.2f, 0};
        for (int i = 0; i + 1 < up.length; i++) for (int j = 0; j < cols; j++) for (int c = 0; c < 4; c++) {
            int row = i + (c == 1 || c == 2 ? 1 : 0);
            float w = (j + (c >= 2 ? 1 : 0)) * MathHelper.TAU / cols, y = up[row], r = MathHelper.sqrt(1 - y * y), glow = 0.86f + 0.14f * MathHelper.sin(w * 3 + t * 0.003f);
            b.vertex(m, MathHelper.cos(w) * r * 95, y * 95, MathHelper.sin(w) * r * 95).color(color[row] >> 16 & 255, color[row] >> 8 & 255, color[row] & 255, MathHelper.clamp((int) (255 * show[row] * glow * a), 0, 255));
        }
        end(b);
    }
}
