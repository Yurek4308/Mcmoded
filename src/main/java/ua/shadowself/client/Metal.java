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
 * Кузня в самій грі. Спершу лягає непрозорий метал, луска чи кристал, у них проступають світні прожилки,
 * тоді темний дим, а пруги й плями світла додаються зверху. Форму, однакову для кількох власників, відливають раз на тік.
 */
final class Metal {
    private static final RenderLayer[] BODY = {body("forge_steel"), body("forge_hide"), body("forge_crystal")};
    /** Найсвітліша точка кожної текстури: звідти беруть колір те, що світиться саме. */
    private static final float[][] PLAIN = {{202.5f / 256, 38.5f / 256}, {139.5f / 256, 243.5f / 256}, {205.5f / 256, 0.5f / 256}};
    private static final float[] GLOSS = {1, 0.55f, 0.8f};
    /** Світло додається до того, що за ним, і не пише глибину, тому не лишає темних рамок. */
    private static final RenderLayer VEINS = RenderLayer.getEyes(ShadowSelf.id("textures/entity/forge_veins.png")), GLOW = RenderLayer.getEyes(ShadowSelf.id("textures/entity/gleam.png"));
    private static final int FACE = 26, LIGHT = 9, SMOKE = 11, INK = 19;

    private Metal() {
    }

    private static RenderLayer body(String name) {
        return RenderLayer.getEntityCutoutNoCull(ShadowSelf.id("textures/entity/" + name + ".png"));
    }

    /** Виливок: грані, світло й дим, записані в масиви. */
    static final class Mold implements Forge.Out {
        private float[] faces = new float[FACE * 600], lights = new float[LIGHT * 200], smokes = new float[SMOKE * 60], inks = new float[INK * 60];
        private int faceCount, lightCount, smokeCount, inkCount, materials, glow;
        private boolean veins;

        private Mold reset() {
            faceCount = lightCount = smokeCount = inkCount = materials = 0;
            veins = false;
            return this;
        }

        /** {@code FACE}: 12 координат, 8 координат текстури, 4 кольори, світіння з прожилками, матеріал. */
        @Override
        public void face(float[] a, float[] b, float[] c, float[] d, int ca, int cb, int cc, int cd, float lit, float vein, int material, float[] uv) {
            int i = faceCount++ * FACE;
            if (i + FACE > faces.length) faces = Arrays.copyOf(faces, faces.length * 2);
            float[] f = faces;
            put(f, i, a);
            put(f, i + 3, b);
            put(f, i + 6, c);
            put(f, i + 9, d);
            if (uv != null) System.arraycopy(uv, 0, f, i + 12, 8);
            else for (int k = 0; k < 4; k++) {
                f[i + 12 + k * 2] = f[i + k * 3];
                f[i + 13 + k * 2] = f[i + k * 3 + 1] + f[i + k * 3 + 2];
            }
            f[i + 20] = ca;
            f[i + 21] = cb;
            f[i + 22] = cc;
            f[i + 23] = cd;
            f[i + 24] = lit;
            f[i + 25] = material + Math.min(0.99f, vein);
            materials |= 1 << material;
            veins |= vein > 0;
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
            int i = lightCount++ * LIGHT;
            if (i + LIGHT > lights.length) lights = Arrays.copyOf(lights, lights.length * 2);
            put(lights, i, a);
            put(lights, i + 3, b);
            lights[i + 6] = size;
            lights[i + 7] = color;
            lights[i + 8] = power;
        }

        @Override
        public void smoke(float[] a, float[] b, float wideA, float wideB, int color, float alphaA, float alphaB) {
            if (Math.max(alphaA, alphaB) < 0.004f) return;
            int i = smokeCount++ * SMOKE;
            if (i + SMOKE > smokes.length) smokes = Arrays.copyOf(smokes, smokes.length * 2);
            put(smokes, i, a);
            put(smokes, i + 3, b);
            smokes[i + 6] = wideA;
            smokes[i + 7] = wideB;
            smokes[i + 8] = color;
            smokes[i + 9] = alphaA;
            smokes[i + 10] = alphaB;
        }

        @Override
        public void ink(float[] a, float[] b, float[] c, float[] d, float u0, float u1, float v0, float v1, int color, float alpha0, float alpha1) {
            if (Math.max(alpha0, alpha1) < 0.004f) return;
            int i = inkCount++ * INK;
            if (i + INK > inks.length) inks = Arrays.copyOf(inks, inks.length * 2);
            put(inks, i, a);
            put(inks, i + 3, b);
            put(inks, i + 6, c);
            put(inks, i + 9, d);
            inks[i + 12] = u0;
            inks[i + 13] = u1;
            inks[i + 14] = v0;
            inks[i + 15] = v1;
            inks[i + 16] = color;
            inks[i + 17] = alpha0;
            inks[i + 18] = alpha1;
        }

        private static void put(float[] to, int i, float[] v) {
            to[i] = v[0];
            to[i + 1] = v[1];
            to[i + 2] = v[2];
        }
    }

    private static final Mold SCRATCH = new Mold();
    private static final Map<Long, Mold> SHARED = new HashMap<>();
    /** Далі цих відстаней не видно ні дрібних деталей, ні різниці між кутами однієї грані. */
    /** На повній якості; див. {@link Quality}. */
    static float RICH = 9, NEAR = 14, SMOKY = 24;

    /** Щотіка форми остигають: наступна мить виливає нові. */
    static void tick() {
        SHARED.clear();
    }

    /** Форму поруч виливають щокадру, далекій вистачає одного разу на тік. */
    static boolean distant(MatrixStack matrices) {
        return far(matrices) > 7;
    }

    /** В інвентарі немає камери: усе малюється пласко, з осями екрана, де y дивиться вниз. */
    private static boolean flat;

    /** Як далеко від ока початок матриці. */
    static float far(MatrixStack matrices) {
        Matrix4f m = matrices.peek().getPositionMatrix();
        return (float) Math.sqrt(m.m30() * m.m30() + m.m31() * m.m31() + m.m32() * m.m32());
    }

    private static boolean calm(Forge.State s) {
        return s.drift() == null && s.grow() >= 1 && s.spread() < 0.01f && s.pull() < 0.01f && s.charge() < 0.01f;
    }

    /** shared - зброя чужої руки: її форма міняється лише раз на тік. Матриця - осі кузні. */
    static void weapon(ShadowWeapon w, int stage, Forge.State s, boolean shared, MatrixStack matrices, VertexConsumerProvider buffers, int light) {
        Mold m;
        if (shared && calm(s)) {
            int a = Math.round(s.gazeA()), b = Math.round(s.gazeB()), lids = Math.round(s.lids() * 2);
            long key = (((((w.ordinal() * 4L + stage) * 4 + s.rank()) * 3 + a + 1) * 3 + b + 1) * 3 + lids) * 2 + (s.rich() ? 1 : 0);
            m = SHARED.get(key);
            if (m == null) {
                m = new Mold();
                Forge.weapon(m, w, stage, new Forge.State((float) Math.floor(s.time()), 1, 0, 0, 0, a, b, lids / 2f, s.rank(), s.rich(), null));
                SHARED.put(key, m);
            }
        } else Forge.weapon(m = SCRATCH.reset(), w, stage, s);
        m.glow = Forge.skin(stage).glow();
        draw(m, matrices, buffers, light, 1, s.time());
    }

    /** arm - малювати й темну руку під пластинами. */
    static void gauntlet(int stage, Forge.State s, boolean arm, boolean shared, MatrixStack matrices, VertexConsumerProvider buffers, int light) {
        Mold m;
        if (shared && calm(s)) {
            long key = -1 - (((stage * 4L + s.rank()) * 2 + (arm ? 1 : 0)) * 2 + (s.rich() ? 1 : 0));
            m = SHARED.get(key);
            if (m == null) {
                m = new Mold();
                Forge.gauntlet(m, stage, new Forge.State((float) Math.floor(s.time()), 1, 0, 0, 0, Math.round(s.gazeA() * 2) / 2f, Math.round(s.gazeB() * 2) / 2f, s.lids(), s.rank(), s.rich(), null), arm);
                SHARED.put(key, m);
            }
        } else Forge.gauntlet(m = SCRATCH.reset(), stage, s, arm);
        m.glow = Forge.skin(stage).glow();
        draw(m, matrices, buffers, light, 1, s.time());
    }

    static void draw(MatrixStack matrices, VertexConsumerProvider buffers, int light, float glow, Consumer<Forge.Out> shape) {
        draw(matrices, buffers, light, glow, 0, 0, shape);
    }

    /** vein - колір прожилок, time - щоб вони текли. */
    static void draw(MatrixStack matrices, VertexConsumerProvider buffers, int light, float glow, int vein, float time, Consumer<Forge.Out> shape) {
        Mold m = SCRATCH.reset();
        shape.accept(m);
        m.glow = vein;
        draw(m, matrices, buffers, light, glow, time);
    }

    private static final float[] A = new float[3], B = new float[3], C = new float[3], E = new float[3], COLOR = new float[3];
    private static final float[][] P = {A, B, C, E};
    private static float nx, ny, nz;

    private static void draw(Mold m, MatrixStack matrices, VertexConsumerProvider buffers, int light, float glow, float time) {
        Matrix4f at = matrices.peek().getPositionMatrix();
        flat = scale(at) > 6;
        float far = flat ? 1 : far(matrices);
        if (m.faceCount > 0) {
            for (int k = 0; k < 3; k++) if ((m.materials >> k & 1) != 0) body(m, k, at, buffers.getBuffer(BODY[k]), light, far);
            if (m.veins && far < NEAR && glow > 0) veins(m, at, buffers.getBuffer(VEINS), time);
        }
        if (m.inkCount > 0) ink(m, at, buffers.getBuffer(Layers.INK), Math.min(1, glow));
        if (m.smokeCount > 0 && far < SMOKY) smoke(m, at, buffers.getBuffer(Layers.SMOKE), Math.min(1, glow) * Math.min(1, (SMOKY - far) / 6));
        if (m.lightCount > 0 && glow > 0) lights(m, at, buffers.getBuffer(GLOW), glow);
    }

    private static float[] seen = new float[0];
    private static int[] tone = new int[0];

    /** Гладка рідина: у кожної точки власна нормаль, тож світло перетікає, а не ламається на гранях. */
    static void skin(Brush.Ink c, MatrixStack matrices, VertexConsumerProvider buffers, int light, float gloss) {
        Matrix4f at = matrices.peek().getPositionMatrix();
        org.joml.Matrix3f turn = matrices.peek().getNormalMatrix();
        VertexConsumer out = buffers.getBuffer(BODY[0]);
        int n = c.points, block = LightmapTextureManager.getBlockLightCoordinates(light), sky = LightmapTextureManager.getSkyLightCoordinates(light);
        if (tone.length < n) {
            tone = new int[n * 2];
            seen = new float[n * 12];
        }
        org.joml.Vector3f v = new org.joml.Vector3f();
        for (int i = 0; i < n; i++) {
            move(at, c.pos, i * 3, A);
            turn.transform(v.set(c.nor[i * 3], c.nor[i * 3 + 1], c.nor[i * 3 + 2]));
            if (v.lengthSquared() > 1e-10f) v.normalize();
            Steel.shade(v.x, v.y, v.z, A[0], A[1], A[2], c.color[i], c.lit[i], gloss, COLOR);
            float gain = c.lit[i] > 0.5f ? 1.1f : 1.25f;
            tone[i] = 0xFF000000 | mul(255, COLOR[0] * gain) << 16 | mul(255, COLOR[1] * gain) << 8 | mul(255, COLOR[2] * gain);
            System.arraycopy(A, 0, seen, i * 6, 3);
            seen[i * 6 + 3] = v.x;
            seen[i * 6 + 4] = v.y;
            seen[i * 6 + 5] = v.z;
        }
        float u = PLAIN[0][0], w = PLAIN[0][1];
        for (int q = 0; q < c.count * 4; q++) {
            int i = c.quads[q], k = i * 6;
            float lit = c.lit[i];
            int bright = lit <= 0.05f ? light : LightmapTextureManager.pack(Math.max(block, Math.round(3 + 12 * lit)), sky);
            if (lit > 0.5f) out.vertex(seen[k], seen[k + 1], seen[k + 2], tone[i], u, w, OverlayTexture.DEFAULT_UV, bright, 0, 1, 0);
            else out.vertex(seen[k], seen[k + 1], seen[k + 2], tone[i], u, w, OverlayTexture.DEFAULT_UV, bright, seen[k + 3], seen[k + 4], seen[k + 5]);
        }
    }

    private static void place(Matrix4f at, float[] v, int i) {
        move(at, v, i, A);
        move(at, v, i + 3, B);
        move(at, v, i + 6, C);
        move(at, v, i + 9, E);
        if (!normal(A, B, C)) normal(A, C, E);
    }

    private static boolean normal(float[] a, float[] b, float[] c) {
        float ux = b[0] - a[0], uy = b[1] - a[1], uz = b[2] - a[2], vx = c[0] - a[0], vy = c[1] - a[1], vz = c[2] - a[2];
        nx = uy * vz - uz * vy;
        ny = uz * vx - ux * vz;
        nz = ux * vy - uy * vx;
        float l = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
        if (l < 1e-8f) return false;
        nx /= l;
        ny /= l;
        nz /= l;
        return true;
    }

    private static void body(Mold m, int material, Matrix4f at, VertexConsumer out, int light, float far) {
        int block = LightmapTextureManager.getBlockLightCoordinates(light), sky = LightmapTextureManager.getSkyLightCoordinates(light);
        float[] v = m.faces;
        for (int f = 0; f < m.faceCount; f++) {
            int i = f * FACE;
            if ((int) v[i + 25] != material) continue;
            place(at, v, i);
            // Нормаль завжди до ока: з обох боків грань освітлена однаково
            if (flat ? nz < 0 : nx * A[0] + ny * A[1] + nz * A[2] > 0) {
                nx = -nx;
                ny = -ny;
                nz = -nz;
            }
            float lit = v[i + 24];
            boolean plain = lit > 0.5f;
            int bright = LightmapTextureManager.pack(Math.max(block, Math.round(3 + 12 * lit)), sky), first = 0;
            for (int k = 0; k < 4; k++) {
                float[] p = P[k];
                int color = first;
                if (k == 0 || far < NEAR || v[i + 20 + k] != v[i + 20]) {
                    if (flat) Steel.shade(nx, -ny, nz, 0, 0, -1, (int) v[i + 20 + k], lit, GLOSS[material], COLOR);
                    else Steel.shade(nx, ny, nz, p[0], p[1], p[2], (int) v[i + 20 + k], lit, GLOSS[material], COLOR);
                    float gain = plain ? 1.1f : 1.25f;
                    color = 0xFF000000 | mul(255, COLOR[0] * gain) << 16 | mul(255, COLOR[1] * gain) << 8 | mul(255, COLOR[2] * gain);
                    if (k == 0) first = color;
                }
                // Те, що світиться саме, не темніє від напрямку світла
                if (plain) out.vertex(p[0], p[1], p[2], color, PLAIN[material][0], PLAIN[material][1], OverlayTexture.DEFAULT_UV, bright, 0, 1, 0);
                else out.vertex(p[0], p[1], p[2], color, v[i + 12 + k * 2], v[i + 13 + k * 2], OverlayTexture.DEFAULT_UV, bright, nx, ny, nz);
            }
        }
    }

    /** Світло під поверхнею тече до вістря. */
    private static void veins(Mold m, Matrix4f at, VertexConsumer out, float time) {
        float[] v = m.faces;
        int r = m.glow >> 16 & 255, g = m.glow >> 8 & 255, b = m.glow & 255;
        for (int f = 0; f < m.faceCount; f++) {
            int i = f * FACE;
            float vein = v[i + 25] - (int) v[i + 25];
            if (vein <= 0.01f) continue;
            place(at, v, i);
            boolean front = flat ? nz < 0 : nx * A[0] + ny * A[1] + nz * A[2] < 0;
            for (int j = 0; j < 4; j++) {
                int k = front ? j : 3 - j;
                float u = v[i + 12 + k * 2], power = vein * (0.45f + 0.35f * (float) Math.sin(time * 0.07f - u * 9));
                glow(out, P[k][0], P[k][1], P[k][2], 0xFF000000 | mul(r, power) << 16 | mul(g, power) << 8 | mul(b, power), u * 0.8f - time * 0.0025f, v[i + 13 + k * 2] * 0.8f);
            }
        }
    }

    private static void ink(Mold m, Matrix4f at, VertexConsumer out, float strength) {
        float[] v = m.inks;
        for (int f = 0; f < m.inkCount; f++) {
            int i = f * INK, rgb = (int) v[i + 16], c0 = mul(255, v[i + 17] * strength) << 24 | rgb, c1 = mul(255, v[i + 18] * strength) << 24 | rgb;
            for (int k = 0; k < 4; k++) {
                move(at, v, i + k * 3, A);
                boolean next = k >= 2, inner = k == 1 || k == 2;
                ink(out, A[0], A[1], A[2], next ? c1 : c0, v[i + (next ? 13 : 12)], v[i + (inner ? 15 : 14)]);
            }
        }
    }

    private static void smoke(Mold m, Matrix4f at, VertexConsumer out, float strength) {
        float[] v = m.smokes;
        float scale = scale(at);
        for (int f = 0; f < m.smokeCount; f++) {
            int i = f * SMOKE;
            float wa = v[i + 6] * scale / 2, wb = v[i + 7] * scale / 2;
            int rgb = (int) v[i + 8], ca = mul(255, v[i + 9] * strength) << 24 | rgb, cb = mul(255, v[i + 10] * strength) << 24 | rgb;
            boolean puff = v[i] == v[i + 3] && v[i + 1] == v[i + 4] && v[i + 2] == v[i + 5];
            if (!strip(at, v, i, puff ? -wa : wa, scale)) continue;
            float u0 = puff ? 0.5f : 0, k = puff || wa <= 0 ? 1 : wb / wa;
            if (puff) cb = ca;
            ink(out, A[0] - sx, A[1] - sy, A[2] - sz, ca, u0, 0);
            ink(out, A[0] + sx, A[1] + sy, A[2] + sz, ca, u0 + 0.5f, 0);
            ink(out, B[0] + sx * k, B[1] + sy * k, B[2] + sz * k, cb, u0 + 0.5f, 1);
            ink(out, B[0] - sx * k, B[1] - sy * k, B[2] - sz * k, cb, u0, 1);
        }
    }

    private static void lights(Mold m, Matrix4f at, VertexConsumer out, float glow) {
        float[] v = m.lights;
        float scale = scale(at);
        for (int f = 0; f < m.lightCount; f++) {
            int i = f * LIGHT;
            float size = v[i + 6] * scale / 2, power = v[i + 8] * glow;
            int rgb = (int) v[i + 7], color = 0xFF000000 | mul(rgb >> 16 & 255, power) << 16 | mul(rgb >> 8 & 255, power) << 8 | mul(rgb & 255, power);
            if (!strip(at, v, i, size, scale)) continue;
            float u0 = size < 0 ? 0.5f : 0, u1 = u0 + 0.5f;
            glow(out, A[0] - sx, A[1] - sy, A[2] - sz, color, u0, 0);
            glow(out, A[0] + sx, A[1] + sy, A[2] + sz, color, u1, 0);
            glow(out, B[0] + sx, B[1] + sy, B[2] + sz, color, u1, 1);
            glow(out, B[0] - sx, B[1] - sy, B[2] - sz, color, u0, 1);
        }
    }

    private static float sx, sy, sz;

    /** Пасок від A до B, розвернутий до ока; від'ємний розмір - квадрат довкола точки. Півширина лишається в sx, sy, sz. */
    private static boolean strip(Matrix4f at, float[] v, int i, float size, float scale) {
        move(at, v, i, A);
        move(at, v, i + 3, B);
        boolean spot = size < 0;
        size = Math.abs(size);
        // Світло трохи ближче до ока за метал, щоб той не різав його навпіл
        float ex = -(A[0] + B[0]) / 2, ey = -(A[1] + B[1]) / 2, ez = -(A[2] + B[2]) / 2, far = (float) Math.sqrt(ex * ex + ey * ey + ez * ez);
        if (far < 1e-4f) return false;
        ex /= far;
        ey /= far;
        ez /= far;
        if (flat) {
            ex = ey = 0;
            ez = 1;
            far = 1000;
        }
        float lift = Math.min(0.035f * scale, far * 0.2f), lx = ex * lift, ly = ey * lift, lz = ez * lift;
        A[0] += lx;
        A[1] += ly;
        A[2] += lz;
        B[0] += lx;
        B[1] += ly;
        B[2] += lz;
        float dx = B[0] - A[0], dy = B[1] - A[1], dz = B[2] - A[2];
        if (spot) { // квадрат, розвернутий до ока
            float h = (float) Math.sqrt(ex * ex + ez * ez);
            dx = h < 1e-3f ? 1 : -ex * ey / h;
            dy = h;
            dz = h < 1e-3f ? 0 : -ez * ey / h;
            float l = size / Math.max(1e-6f, (float) Math.sqrt(dx * dx + dy * dy + dz * dz));
            dx *= l;
            dy *= l;
            dz *= l;
            A[0] -= dx;
            A[1] -= dy;
            A[2] -= dz;
            B[0] += dx;
            B[1] += dy;
            B[2] += dz;
        }
        sx = dy * ez - dz * ey;
        sy = dz * ex - dx * ez;
        sz = dx * ey - dy * ex;
        float l = (float) Math.sqrt(sx * sx + sy * sy + sz * sz);
        if (l < 1e-7f) return false;
        if (flat) l = -l;
        sx *= size / l;
        sy *= size / l;
        sz *= size / l;
        return true;
    }

    private static float scale(Matrix4f at) {
        return (float) Math.sqrt(at.m00() * at.m00() + at.m01() * at.m01() + at.m02() * at.m02());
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

    private static void ink(VertexConsumer out, float x, float y, float z, int color, float u, float v) {
        out.vertex(x, y, z).texture(u, v).color(color);
    }

    private static void glow(VertexConsumer out, float x, float y, float z, int color, float u, float v) {
        out.vertex(x, y, z, color, u, v, OverlayTexture.DEFAULT_UV, Liquid.BRIGHT, 0, 1, 0);
    }
}
