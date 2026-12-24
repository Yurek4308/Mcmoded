package ua.shadowself.client;

import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Consumer;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.util.math.MatrixStack;
import org.joml.Matrix4f;
import ua.shadowself.ShadowSelf;
import ua.shadowself.ShadowWeapon;

/**
 * Кузня в самій грі: грані лягають непрозорим металом, а пруги й плями світла додаються зверху.
 * Форму, однакову для кількох власників, відливають раз на тік.
 */
final class Metal {
    private static final RenderLayer BODY = RenderLayer.getEntityCutoutNoCull(ShadowSelf.id("textures/entity/metal.png"));
    /** Світло додається до того, що за ним, і не пише глибину, тому не лишає темних рамок. */
    private static final RenderLayer GLOW = RenderLayer.getEyes(ShadowSelf.id("textures/entity/gleam.png"));

    private Metal() {
    }

    /** Виливок: грані й світло, записані в масиви. */
    static final class Mold implements Forge.Out {
        private float[] faces = new float[14 * 400], lights = new float[9 * 200];
        private int faceCount, lightCount;

        private Mold reset() {
            faceCount = lightCount = 0;
            return this;
        }

        @Override
        public void face(float[] a, float[] b, float[] c, float[] d, int color, float lit) {
            int i = faceCount++ * 14;
            if (i + 14 > faces.length) faces = Arrays.copyOf(faces, faces.length * 2);
            put(faces, i, a);
            put(faces, i + 3, b);
            put(faces, i + 6, c);
            put(faces, i + 9, d);
            faces[i + 12] = color;
            faces[i + 13] = lit;
        }

        @Override
        public void beam(float[] a, float[] b, float wide, int color, float power) {
            if (wide > 0.0005f && power > 0.01f) light(a, b, wide, color, power);
        }

        @Override
        public void spot(float[] at, float size, int color, float power) {
            if (size > 0.0005f && power > 0.01f) light(at, at, -size, color, power);
        }

        private void light(float[] a, float[] b, float size, int color, float power) {
            int i = lightCount++ * 9;
            if (i + 9 > lights.length) lights = Arrays.copyOf(lights, lights.length * 2);
            put(lights, i, a);
            put(lights, i + 3, b);
            lights[i + 6] = size;
            lights[i + 7] = color;
            lights[i + 8] = power;
        }

        private static void put(float[] to, int i, float[] v) {
            to[i] = v[0];
            to[i + 1] = v[1];
            to[i + 2] = v[2];
        }
    }

    private static final Mold SCRATCH = new Mold();
    private static final Map<Long, Mold> SHARED = new HashMap<>();

    /** Щотіка форми остигають: наступна мить виливає нові. */
    static void tick() {
        SHARED.clear();
    }

    /** shared - зброя чужої руки: її форма міняється лише раз на тік. Матриця - осі кузні. */
    static void weapon(ShadowWeapon w, int stage, Forge.State s, boolean shared, MatrixStack matrices, VertexConsumerProvider buffers, int light) {
        boolean calm = shared && s.grow() >= 1 && s.spread() < 0.01f && s.pull() < 0.01f && s.charge() < 0.01f;
        if (!calm) {
            Mold m = SCRATCH.reset();
            Forge.weapon(m, w, stage, s);
            draw(m, matrices, buffers, light, 1);
            return;
        }
        int a = Math.round(s.gazeA()), b = Math.round(s.gazeB()), lids = Math.round(s.lids() * 2);
        long key = ((((w.ordinal() * 4L + stage) * 4 + s.rank()) * 3 + a + 1) * 3 + b + 1) * 3 + lids;
        Mold m = SHARED.get(key);
        if (m == null) {
            m = new Mold();
            Forge.weapon(m, w, stage, new Forge.State((float) Math.floor(s.time()), 1, 0, 0, 0, a, b, lids / 2f, s.rank()));
            SHARED.put(key, m);
        }
        draw(m, matrices, buffers, light, 1);
    }

    /** arm - малювати й темну руку під пластинами. */
    static void gauntlet(int stage, Forge.State s, boolean arm, boolean shared, MatrixStack matrices, VertexConsumerProvider buffers, int light) {
        boolean calm = shared && s.grow() >= 1 && s.spread() < 0.01f && s.charge() < 0.01f;
        Mold m;
        if (calm) {
            long key = -1 - ((stage * 4L + s.rank()) * 2 + (arm ? 1 : 0));
            m = SHARED.get(key);
            if (m == null) {
                m = new Mold();
                Forge.gauntlet(m, stage, new Forge.State((float) Math.floor(s.time()), 1, 0, 0, 0, Math.round(s.gazeA() * 2) / 2f, Math.round(s.gazeB() * 2) / 2f, s.lids(), s.rank()), arm);
                SHARED.put(key, m);
            }
        } else Forge.gauntlet(m = SCRATCH.reset(), stage, s, arm);
        draw(m, matrices, buffers, light, 1);
    }

    static void draw(MatrixStack matrices, VertexConsumerProvider buffers, int light, float glow, Consumer<Forge.Out> shape) {
        Mold m = SCRATCH.reset();
        shape.accept(m);
        draw(m, matrices, buffers, light, glow);
    }

    private static final float[] A = new float[3], B = new float[3], C = new float[3], E = new float[3];

    private static void draw(Mold m, MatrixStack matrices, VertexConsumerProvider buffers, int light, float glow) {
        Matrix4f at = matrices.peek().getPositionMatrix();
        if (m.faceCount > 0) {
            VertexConsumer out = buffers.getBuffer(BODY);
            int block = LightmapTextureManager.getBlockLightCoordinates(light), sky = LightmapTextureManager.getSkyLightCoordinates(light);
            for (int f = 0; f < m.faceCount; f++) {
                int i = f * 14;
                float[] v = m.faces;
                move(at, v, i, A);
                move(at, v, i + 3, B);
                move(at, v, i + 6, C);
                move(at, v, i + 9, E);
                float[] n = Forge.cross(Forge.sub(B, A), Forge.sub(C, A));
                if (n[0] * n[0] + n[1] * n[1] + n[2] * n[2] < 1e-16f) n = Forge.cross(Forge.sub(C, A), Forge.sub(E, A));
                Forge.norm(n);
                float lit = v[i + 13];
                float[] eye = {(A[0] + B[0] + C[0] + E[0]) / 4, (A[1] + B[1] + C[1] + E[1]) / 4, (A[2] + B[2] + C[2] + E[2]) / 4};
                float[] c = Steel.shade(n, eye, (int) v[i + 12], lit);
                int color = 0xFF000000 | (int) (c[0] * 255) << 16 | (int) (c[1] * 255) << 8 | (int) (c[2] * 255);
                int bright = LightmapTextureManager.pack(Math.max(block, Math.round(3 + 12 * lit)), sky);
                // Те, що світиться саме, не темніє від напрямку світла
                float nx = lit > 0.5f ? 0 : n[0], ny = lit > 0.5f ? 1 : n[1], nz = lit > 0.5f ? 0 : n[2];
                vertex(out, A, color, v[i], v[i + 1], bright, nx, ny, nz);
                vertex(out, B, color, v[i + 3], v[i + 4], bright, nx, ny, nz);
                vertex(out, C, color, v[i + 6], v[i + 7], bright, nx, ny, nz);
                vertex(out, E, color, v[i + 9], v[i + 10], bright, nx, ny, nz);
            }
        }
        if (m.lightCount == 0 || glow <= 0) return;
        VertexConsumer out = buffers.getBuffer(GLOW);
        float scale = (float) Math.sqrt(at.m00() * at.m00() + at.m01() * at.m01() + at.m02() * at.m02());
        for (int f = 0; f < m.lightCount; f++) {
            int i = f * 9;
            float[] v = m.lights;
            move(at, v, i, A);
            move(at, v, i + 3, B);
            float size = v[i + 6] * scale / 2, power = v[i + 8] * glow;
            int rgb = (int) v[i + 7], color = 0xFF000000 | mul(rgb >> 16 & 255, power) << 16 | mul(rgb >> 8 & 255, power) << 8 | mul(rgb & 255, power);
            boolean spot = size < 0;
            size = Math.abs(size);
            // Світло трохи ближче до ока за метал, щоб той не різав його навпіл
            float ex = -(A[0] + B[0]) / 2, ey = -(A[1] + B[1]) / 2, ez = -(A[2] + B[2]) / 2, far = (float) Math.sqrt(ex * ex + ey * ey + ez * ez);
            if (far < 1e-4f) continue;
            ex /= far;
            ey /= far;
            ez /= far;
            float lift = Math.min(0.035f * scale, far * 0.2f);
            for (int k = 0; k < 3; k++) {
                float e = (k == 0 ? ex : k == 1 ? ey : ez) * lift;
                A[k] += e;
                B[k] += e;
            }
            float dx = B[0] - A[0], dy = B[1] - A[1], dz = B[2] - A[2];
            if (spot) { // квадрат, розвернутий до ока
                float h = (float) Math.sqrt(ex * ex + ez * ez);
                dx = h < 1e-3f ? 1 : -ex * ey / h * size;
                dy = h * size;
                dz = h < 1e-3f ? 0 : -ez * ey / h * size;
                float l = size / Math.max(1e-6f, (float) Math.sqrt(dx * dx + dy * dy + dz * dz));
                dx *= l;
                dy *= l;
                dz *= l;
                for (int k = 0; k < 3; k++) {
                    float d = k == 0 ? dx : k == 1 ? dy : dz;
                    A[k] -= d;
                    B[k] += d;
                }
            }
            float sx = dy * ez - dz * ey, sy = dz * ex - dx * ez, sz = dx * ey - dy * ex, l = (float) Math.sqrt(sx * sx + sy * sy + sz * sz);
            if (l < 1e-7f) continue;
            sx *= size / l;
            sy *= size / l;
            sz *= size / l;
            float u0 = spot ? 0.5f : 0, u1 = u0 + 0.5f;
            glow(out, A[0] - sx, A[1] - sy, A[2] - sz, color, u0, 0);
            glow(out, A[0] + sx, A[1] + sy, A[2] + sz, color, u1, 0);
            glow(out, B[0] + sx, B[1] + sy, B[2] + sz, color, u1, 1);
            glow(out, B[0] - sx, B[1] - sy, B[2] - sz, color, u0, 1);
        }
    }

    private static int mul(int c, float k) {
        return Math.max(0, Math.min(255, (int) (c * k)));
    }

    private static void move(Matrix4f m, float[] v, int i, float[] to) {
        float x = v[i], y = v[i + 1], z = v[i + 2];
        to[0] = m.m00() * x + m.m10() * y + m.m20() * z + m.m30();
        to[1] = m.m01() * x + m.m11() * y + m.m21() * z + m.m31();
        to[2] = m.m02() * x + m.m12() * y + m.m22() * z + m.m32();
    }

    private static void vertex(VertexConsumer out, float[] p, int color, float u, float v, int light, float nx, float ny, float nz) {
        out.vertex(p[0], p[1], p[2], color, u, v, OverlayTexture.DEFAULT_UV, light, nx, ny, nz);
    }

    private static void glow(VertexConsumer out, float x, float y, float z, int color, float u, float v) {
        out.vertex(x, y, z, color, u, v, OverlayTexture.DEFAULT_UV, Liquid.BRIGHT, 0, 1, 0);
    }
}
