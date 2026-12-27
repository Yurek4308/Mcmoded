package ua.shadowself.client;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.BufferRenderer;
import net.minecraft.client.render.BuiltBuffer;
import net.minecraft.client.render.DimensionEffects;
import net.minecraft.client.render.GameRenderer;
import net.minecraft.client.render.Tessellator;
import net.minecraft.client.gl.VertexBuffer;
import net.minecraft.client.render.VertexFormat;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;

/**
 * Небо Безодні: зсередини видно поверхню, крізь яку сюди стікають. Замість зірок криниці верхнього світу,
 * від кожної розходяться кола, а поміж ними повільно перетікає світло.
 */
final class AbyssSky extends DimensionEffects {
    private static final float ROOF = 100;
    private static final int WELLS = 230;
    /** Криниці: x, z на стелі, розмір, фаза, яскравість, скільки світла падає вниз. */
    private static final float[][] STARS = new float[WELLS][];

    private static final Matrix4f STILL = new Matrix4f();
    private static VertexBuffer glow;
    private static long drawn = -1;

    static {
        for (int i = 0; i < WELLS; i++) {
            float a = i * 2.399963f + rnd(i, 1) * 0.9f, far = 26 + 620 * (float) Math.pow(rnd(i, 2), 1.7);
            STARS[i] = new float[]{MathHelper.cos(a) * far, MathHelper.sin(a) * far, 2.4f + 6.5f * rnd(i, 3) * rnd(i, 4), rnd(i, 5), 0.6f + 0.4f * rnd(i, 6), rnd(i, 7) < 0.13f ? 1 : 0};
        }
    }

    AbyssSky() {
        super(Float.NaN, false, SkyType.NONE, false, true);
    }

    private static float rnd(int i, int k) {
        float s = MathHelper.sin(i * 12.9898f + k * 78.233f) * 43758.547f;
        return s - (float) Math.floor(s);
    }

    @Override
    public Vec3d adjustFogColor(Vec3d color, float sunHeight) {
        return new Vec3d((Realms.far() >> 16 & 255) / 255.0, (Realms.far() >> 8 & 255) / 255.0, (Realms.far() & 255) / 255.0);
    }

    @Override
    public boolean useThickFog(int camX, int camY) {
        return false;
    }

    static void render(WorldRenderContext ctx) {
        if (ctx.world() == null) return;
        Matrix4f m = new Matrix4f(ctx.positionMatrix());
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShader(GameRenderer::getPositionColorProgram);
        dome(m);
        if (Depth.here(ctx.camera().getPos())) { // у шахті неба немає
            RenderSystem.disableBlend();
            RenderSystem.enableCull();
            RenderSystem.depthMask(true);
            return;
        }
        RenderSystem.blendFunc(GlStateManager.SrcFactor.SRC_ALPHA, GlStateManager.DstFactor.ONE);
        // Кола й розводи пливуть поволі: досить перемалювати їх раз на тік, а не щокадру
        long tick = ctx.world().getTime();
        if (glow == null) glow = new VertexBuffer(VertexBuffer.Usage.DYNAMIC);
        if (tick != drawn) {
            drawn = tick;
            BufferBuilder b = Tessellator.getInstance().begin(VertexFormat.DrawMode.QUADS, VertexFormats.POSITION_COLOR);
            marble(b, STILL, tick % 720000);
            wells(b, STILL, tick % 720000);
            BuiltBuffer done = b.endNullable();
            if (done != null) {
                glow.bind();
                glow.upload(done);
                VertexBuffer.unbind();
            }
        }
        glow.bind();
        glow.draw(new Matrix4f(RenderSystem.getModelViewMatrix()).mul(m), RenderSystem.getProjectionMatrix(), GameRenderer.getPositionColorProgram());
        VertexBuffer.unbind();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableBlend();
        RenderSystem.enableCull();
        RenderSystem.depthMask(true);
    }

    private static void draw(BufferBuilder b) {
        BuiltBuffer done = b.endNullable();
        if (done != null) BufferRenderer.drawWithGlobalProgram(done);
    }

    private static int mix(int a, int b, float t) {
        int c = 0xFF000000;
        for (int k = 0; k <= 16; k += 8) c |= Math.round(MathHelper.lerp(MathHelper.clamp(t, 0, 1), a >> k & 255, b >> k & 255)) << k;
        return c;
    }

    private static void dome(Matrix4f m) {
        int rows = 14, cols = 24, far = Realms.far(), sky = Realms.sky(), top = Realms.top();
        BufferBuilder b = Tessellator.getInstance().begin(VertexFormat.DrawMode.QUADS, VertexFormats.POSITION_COLOR);
        for (int i = 0; i < rows; i++) for (int j = 0; j < cols; j++) for (int k = 0; k < 4; k++) {
            float up = -0.6f + (i + (k == 1 || k == 2 ? 1 : 0)) / (float) rows * 1.6f, w = (j + (k >= 2 ? 1 : 0)) * MathHelper.TAU / cols, r = MathHelper.sqrt(Math.max(0, 1 - up * up));
            // Під обрієм те саме, що й далеке море в тумані: інакше там, де світ ще не довантажився, зяяла б яма
            int color = up < 0.02f ? 0xFF000000 | far : up < 0.2f ? mix(far, sky, (up - 0.02f) / 0.18f) : mix(sky, top, (float) Math.pow((up - 0.2f) / 0.8f, 0.6));
            b.vertex(m, MathHelper.cos(w) * r * 90, up * 90, MathHelper.sin(w) * r * 90).color(color);
        }
        draw(b);
    }

    /** Повільні розводи світла по той бік поверхні. */
    private static void marble(BufferBuilder b, Matrix4f m, float time) {
        int n = 34;
        float cell = 26, t = time * 0.0045f;
        float[][] v = new float[n + 1][n + 1];
        for (int i = 0; i <= n; i++) for (int j = 0; j <= n; j++) {
            float x = (i - n / 2f) * cell, z = (j - n / 2f) * cell, far = MathHelper.sqrt(x * x + z * z);
            float a = MathHelper.sin(x * 0.011f + t + 1.7f * MathHelper.sin(z * 0.013f - t * 0.7f)), c = MathHelper.sin(z * 0.017f - t * 1.2f + 1.9f * MathHelper.sin(x * 0.009f + t * 0.5f));
            float w = 1 - Math.abs(a + c * 0.8f);
            v[i][j] = Math.max(0, w) * Math.max(0, w) * MathHelper.clamp(1 - far / 430, 0, 1) * 0.34f;
        }
        for (int i = 0; i < n; i++) for (int j = 0; j < n; j++) for (int k = 0; k < 4; k++) {
            if (k == 0 && v[i][j] + v[i + 1][j] + v[i + 1][j + 1] + v[i][j + 1] < 0.01f) break;
            int p = i + (k == 1 || k == 2 ? 1 : 0), q = j + (k >= 2 ? 1 : 0);
            b.vertex(m, (p - n / 2f) * cell, ROOF * 1.06f, (q - n / 2f) * cell).color(0x7C, 0x4A, 0xE0, (int) (255 * v[p][q]));
        }
    }

    private static void wells(BufferBuilder b, Matrix4f m, float time) {
        for (float[] s : STARS) {
            float far = MathHelper.sqrt(s[0] * s[0] + s[1] * s[1]), dim = s[4] * MathHelper.clamp(1.25f - far / 560, 0.06f, 1), beat = 0.85f + 0.15f * MathHelper.sin(time * 0.05f + s[3] * 40);
            band(b, m, s[0], s[1], 0, s[2] * 0.55f, 0xF2E8FF, 0.95f * dim * beat, 0xC79CFF, 0.5f * dim * beat, round(14, far));
            band(b, m, s[0], s[1], s[2] * 0.55f, s[2] * 1.5f, 0xC79CFF, 0.5f * dim * beat, 0x7A46D8, 0, round(18, far));
            for (int k = 0; k < 3; k++) { // кола розходяться й тануть
                float t = (time * 0.0042f + s[3] + k / 3f) % 1, r = s[2] * (1 + 5.2f * t), w = s[2] * (0.16f + 0.2f * t), a = dim * 0.7f * (1 - t) * Math.min(1, t * 8);
                if (a < 0.025f) continue;
                band(b, m, s[0], s[1], r - w, r, 0x8F5CF0, 0, 0xD9BEFF, a, round(26, far));
                band(b, m, s[0], s[1], r, r + w * 1.6f, 0xD9BEFF, a, 0x8F5CF0, 0, round(26, far));
            }
            if (s[5] > 0) shaft(b, m, s, dim * (0.7f + 0.3f * MathHelper.sin(time * 0.017f + s[3] * 9)));
        }
    }

    /** Далеке коло маленьке: йому досить менше кутів. */
    private static int round(int n, float far) {
        return Math.max(8, Math.round(n * Math.min(1, 150 / Math.max(1, far))));
    }

    private static void band(BufferBuilder b, Matrix4f m, float x, float z, float r0, float r1, int in, float a0, int out, float a1, int n) {
        if (a0 < 0.004f && a1 < 0.004f) return;
        for (int i = 0; i < n; i++) {
            float w0 = i * MathHelper.TAU / n, w1 = (i + 1) * MathHelper.TAU / n;
            put(b, m, x + MathHelper.cos(w0) * r0, z + MathHelper.sin(w0) * r0, in, a0);
            put(b, m, x + MathHelper.cos(w0) * r1, z + MathHelper.sin(w0) * r1, out, a1);
            put(b, m, x + MathHelper.cos(w1) * r1, z + MathHelper.sin(w1) * r1, out, a1);
            put(b, m, x + MathHelper.cos(w1) * r0, z + MathHelper.sin(w1) * r0, in, a0);
        }
    }

    private static void put(BufferBuilder b, Matrix4f m, float x, float z, int color, float a) {
        b.vertex(m, x, ROOF, z).color(color >> 16 & 255, color >> 8 & 255, color & 255, MathHelper.clamp((int) (255 * a), 0, 255));
    }

    /** Стовп світла від криниці аж до моря, завжди боком до ока. */
    private static void shaft(BufferBuilder b, Matrix4f m, float[] s, float a) {
        float far = Math.max(1, MathHelper.sqrt(s[0] * s[0] + s[1] * s[1])), nx = -s[1] / far, nz = s[0] / far;
        for (int side = -1; side <= 1; side += 2) for (int k = 0; k < 2; k++) {
            float top = k == 0 ? ROOF : 20, low = k == 0 ? 20 : -70, wt = s[2] * (k == 0 ? 0.7f : 1.5f), wl = s[2] * (k == 0 ? 1.5f : 2.6f), at = 0.3f * a * (k == 0 ? 1 : 0.5f), al = 0.3f * a * (k == 0 ? 0.5f : 0);
            beam(b, m, s[0], top, s[1], at);
            beam(b, m, s[0] + nx * wt * side, top, s[1] + nz * wt * side, 0);
            beam(b, m, s[0] + nx * wl * side, low, s[1] + nz * wl * side, 0);
            beam(b, m, s[0], low, s[1], al);
        }
    }

    private static void beam(BufferBuilder b, Matrix4f m, float x, float y, float z, float a) {
        b.vertex(m, x, y, z).color(0xB4, 0x8C, 0xFF, MathHelper.clamp((int) (255 * a), 0, 255));
    }
}
