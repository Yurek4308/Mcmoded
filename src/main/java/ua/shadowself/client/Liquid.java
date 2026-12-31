package ua.shadowself.client;

import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import org.joml.Vector3f;
import ua.shadowself.ShadowSelf;

import java.util.function.Consumer;

/**
 * Рідка тінь: трубки, плівки й калюжі, які щокадру обчислюються заново й тому течуть.
 * Кожна форма малюється двічі: темне тіло і поверх нього фіолетові відблиски, що світяться.
 */
public final class Liquid {
    private static final Identifier TEXTURE = ShadowSelf.id("textures/entity/liquid.png");
    private static final Identifier GLOW = ShadowSelf.id("textures/entity/liquid_glow.png");
    private static final RenderLayer BODY_LAYER = RenderLayer.getEntityTranslucent(TEXTURE);
    private static final RenderLayer GLOW_LAYER = RenderLayer.getEnergySwirl(GLOW, 0, 0);
    public static final int BRIGHT = LightmapTextureManager.MAX_LIGHT_COORDINATE;

    public final float time;
    private final MatrixStack.Entry at;
    private final VertexConsumer out;
    private final boolean glowing;
    private final float glow, up;
    private final int light, color;
    public static final int VIOLET = 0xA555FF, GOLD = 0xFFC04A;

    private Liquid(MatrixStack.Entry at, VertexConsumer out, boolean glowing, float glow, float up, int light, float time, int color) {
        this.color = color;
        this.at = at;
        this.out = out;
        this.glowing = glowing;
        this.glow = glow;
        this.up = up;
        this.light = light;
        this.time = time;
    }

    /** up: 1 у світі, -1 у просторі моделі, де вісь Y дивиться вниз. */
    public static void draw(MatrixStack matrices, VertexConsumerProvider buffers, int light, float time, float glow, float up, Consumer<Liquid> shape) {
        draw(matrices, buffers, light, time, glow, VIOLET, up, shape);
    }

    public static void draw(MatrixStack matrices, VertexConsumerProvider buffers, int light, float time, float glow, int color, float up, Consumer<Liquid> shape) {
        shape.accept(new Liquid(matrices.peek(), buffers.getBuffer(BODY_LAYER), false, glow, up, light, time, color));
        if (glow > 0) shape.accept(new Liquid(matrices.peek(), buffers.getBuffer(GLOW_LAYER), true, glow, up, BRIGHT, time, color));
    }

    private static final Vector3f LIGHT = new Vector3f(0.35f, 0.88f, 0.3f).normalize();
    private final Vector3f eye = new Vector3f(), turned = new Vector3f(), half = new Vector3f();

    /**
     * Колір точки залежить від погляду: край форми світиться тонким фіолетовим обідком,
     * а там, де світло відбивається просто в око, лежить білий мокрий відблиск.
     */
    private void vertex(Vector3f p, float u, float v, Vector3f n, float alpha) {
        Quality.drawn++;
        at.getPositionMatrix().transformPosition(p, eye);
        at.getNormalMatrix().transform(n, turned);
        int c = shine(eye, turned, half, alpha, glowing, glow, color);
        out.vertex(at.getPositionMatrix(), p.x, p.y, p.z).color(c)
                .texture(u, v).overlay(OverlayTexture.DEFAULT_UV).light(light).normal(at, n.x, n.y, n.z);
    }

    /** ARGB точки: eye - де вона відносно ока, turned - її нормаль у світі; обидва вектори зіпсуються. */
    static int shine(Vector3f eye, Vector3f turned, Vector3f half, float alpha, boolean glowing, float glow, int color) {
        float len = eye.length();
        if (len > 1e-4f) eye.div(-len);
        if (turned.lengthSquared() > 1e-8f) turned.normalize();
        float facing = turned.dot(eye);
        if (facing < 0) turned.negate();
        float rim = 1 - Math.min(1, Math.abs(facing));
        rim = rim * rim * rim;

        int r, g, b, a;
        if (glowing) {
            float k = glow * alpha * (0.6f + 1.5f * rim);
            r = (int) ((color >> 16 & 255) * k);
            g = (int) ((color >> 8 & 255) * k);
            b = (int) ((color & 255) * k);
            a = 255;
        } else {
            half.set(eye).add(LIGHT).normalize();
            float shine = Math.max(0, turned.dot(half));
            shine *= shine;
            shine *= shine;
            shine *= shine;
            shine *= shine; // ^16
            shine = shine * (0.45f + 0.55f * shine);
            float up = Math.max(0, turned.y), k = 0.13f + 0.2f * up * up + 0.55f * rim;
            boolean other = color != VIOLET;
            if (color == GOLD) { // темне тіло, золоті край і жили
                k = 0.1f + 0.9f * rim + 0.15f * up;
                shine *= 0.7f;
            }
            r = (int) ((other ? (color >> 16 & 255) * 0.8f : 118) * k + 235 * shine);
            g = (int) ((other ? (color >> 8 & 255) * 0.8f : 70) * k + (color == RebelRenderer.RED ? 170 : 215) * shine);
            b = (int) ((other ? (color & 255) * 0.8f : 205) * k + 255 * shine);
            a = (int) (255 * Math.min(1, alpha + 0.4f * shine + 0.2f * rim));
        }
        return MathHelper.clamp(a, 0, 255) << 24 | MathHelper.clamp(r, 0, 255) << 16 | MathHelper.clamp(g, 0, 255) << 8 | MathHelper.clamp(b, 0, 255);
    }

    /** Те, що малює чужа модель, вкривається живою рідиною: текстура тече світом, а не прибита до коробок. */
    static VertexConsumer soak(VertexConsumerProvider buffers, boolean glowing, int light, float time, float glow, int color, net.minecraft.util.math.Vec3d cam, float alpha, double floor) {
        return new Soak(buffers.getBuffer(glowing ? GLOW_LAYER : BODY_LAYER), glowing, glowing ? BRIGHT : light, time, glow, color, (float) (cam.x % 64), (float) cam.y, (float) (cam.z % 64), alpha, (float) floor);
    }

    private record Soak(VertexConsumer out, boolean glowing, int light, float time, float glow, int color, float cx, float cy, float cz, float alpha, float floor) implements VertexConsumer {
        private static final Vector3f EYE = new Vector3f(), NORMAL = new Vector3f(), HALF = new Vector3f();

        @Override
        public void vertex(float x, float y, float z, int tint, float u, float v, int overlay, int ignored, float nx, float ny, float nz) {
            float wx = x + cx, wy = y + cy, wz = z + cz, ax = Math.abs(nx), ay = Math.abs(ny), az = Math.abs(nz);
            float s = ay >= ax && ay >= az ? wx : ax >= az ? wz : wx, t = ay >= ax && ay >= az ? wz : wy;
            s = s * 0.42f + 0.05f * MathHelper.sin(t * 2.3f + time * 0.09f);
            t = t * 0.42f + 0.05f * MathHelper.sin(s * 5.1f - time * 0.07f) + time * 0.006f;
            // Унизу тіло тане в калюжі
            float solid = alpha * MathHelper.clamp((wy - floor) / 0.7f + 0.15f, 0, 1);
            int c = Liquid.shine(EYE.set(x, y, z), NORMAL.set(nx, ny, nz), HALF, solid, glowing, glow, color);
            out.vertex(x, y, z, c, s, t, OverlayTexture.DEFAULT_UV, light, nx, ny, nz);
        }

        @Override
        public VertexConsumer vertex(float x, float y, float z) {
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

    /** Клинок: ромб у перерізі. side - напрям леза, wide і thick - півширина й півтовщина в кожній точці. */
    public void blade(Vector3f[] c, Vector3f[] side, float[] wide, float[] thick, float alpha, float flow) {
        int n = c.length;
        Vector3f[][] ring = new Vector3f[n][5];
        Vector3f dir = new Vector3f(), flat = new Vector3f();
        Vector3f[] flats = new Vector3f[n];
        for (int i = 0; i < n; i++) {
            dir.set(c[Math.min(n - 1, i + 1)]).sub(c[Math.max(0, i - 1)]).normalize();
            dir.cross(side[i], flat).normalize();
            flats[i] = new Vector3f(flat);
            ring[i][0] = new Vector3f(side[i]).mul(wide[i]).add(c[i]);
            ring[i][1] = new Vector3f(flat).mul(thick[i]).add(c[i]);
            ring[i][2] = new Vector3f(side[i]).mul(-wide[i]).add(c[i]);
            ring[i][3] = new Vector3f(flat).mul(-thick[i]).add(c[i]);
            ring[i][4] = ring[i][0];
        }
        for (int i = 0; i < n - 1; i++) for (int f = 0; f < 4; f++) {
            float s = f == 0 || f == 3 ? 1 : -1, t = f < 2 ? 1 : -1;
            Vector3f n0 = new Vector3f(side[i]).mul(0.55f * s).add(new Vector3f(flats[i]).mul(0.85f * t)).normalize();
            Vector3f n1 = new Vector3f(side[i + 1]).mul(0.55f * s).add(new Vector3f(flats[i + 1]).mul(0.85f * t)).normalize();
            float v0 = i / (n - 1f) - time * flow, v1 = (i + 1) / (n - 1f) - time * flow, u0 = f * 0.2f, u1 = u0 + 0.2f;
            vertex(ring[i][f], u0, v0, n0, alpha);
            vertex(ring[i][f + 1], u1, v0, n0, alpha);
            vertex(ring[i + 1][f + 1], u1, v1, n1, alpha);
            vertex(ring[i + 1][f], u0, v1, n1, alpha);
        }
    }

    // Форми рахуються щокадру тисячами точок, тому сітки одні на всіх: усе малюється в одному потоці
    private static final Vector3f[][] RING = grid(64, 48), NORMAL = grid(64, 48);

    private static Vector3f[][] grid(int rows, int cols) {
        Vector3f[][] g = new Vector3f[rows][cols];
        for (Vector3f[] row : g) for (int i = 0; i < cols; i++) row[i] = new Vector3f();
        return g;
    }

    private static Vector3f[][] scratch(Vector3f[][] shared, int rows, int cols) {
        return rows <= shared.length && cols <= shared[0].length ? shared : grid(rows, cols);
    }

    /** Струмінь уздовж точок p із радіусом r у кожній точці. */
    public void tube(Vector3f[] p, float[] r, int sides, float alphaStart, float alphaEnd, float flow) {
        if (Quality.k < 1) {
            sides = Quality.cut(sides, 4);
            if (Quality.light() && p.length > 8) { // довгі пасма - через точку
                int half = p.length / 2 + 1;
                Vector3f[] q = new Vector3f[half];
                float[] w = new float[half];
                for (int i = 0; i < half; i++) {
                    int j = i == half - 1 ? p.length - 1 : i * 2;
                    q[i] = p[j];
                    w[i] = r[j];
                }
                p = q;
                r = w;
            }
        }
        int n = p.length;
        Vector3f whole = new Vector3f(p[n - 1]).sub(p[0]);
        Vector3f ref = Math.abs(whole.y) > 0.8f * whole.length() ? new Vector3f(1, 0, 0) : new Vector3f(0, 1, 0);
        Vector3f[][] ring = scratch(RING, n, sides + 1), normal = scratch(NORMAL, n, sides + 1);
        Vector3f dir = new Vector3f(), a = new Vector3f(), b = new Vector3f();
        for (int i = 0; i < n; i++) {
            dir.set(p[Math.min(n - 1, i + 1)]).sub(p[Math.max(0, i - 1)]);
            if (dir.lengthSquared() < 1e-9f) dir.set(0, 1, 0);
            dir.normalize();
            dir.cross(ref, a);
            if (a.lengthSquared() < 1e-6f) a.set(0, 0, 1);
            a.normalize();
            dir.cross(a, b).normalize();
            for (int s = 0; s <= sides; s++) {
                float w = s * MathHelper.TAU / sides, c = MathHelper.cos(w), q = MathHelper.sin(w);
                normal[i][s].set(a).mul(c).add(b.x * q, b.y * q, b.z * q);
                ring[i][s].set(normal[i][s]).mul(r[i]).add(p[i]);
            }
        }
        float length = Math.max(0.2f, whole.length());
        for (int i = 0; i < n - 1; i++) {
            float t0 = i / (n - 1f), t1 = (i + 1) / (n - 1f);
            float v0 = t0 * length - time * flow, v1 = t1 * length - time * flow;
            float a0 = MathHelper.lerp(t0, alphaStart, alphaEnd), a1 = MathHelper.lerp(t1, alphaStart, alphaEnd);
            for (int s = 0; s < sides; s++) {
                float u0 = s * 0.5f / sides, u1 = (s + 1) * 0.5f / sides;
                vertex(ring[i][s], u0, v0, normal[i][s], a0);
                vertex(ring[i][s + 1], u1, v0, normal[i][s + 1], a0);
                vertex(ring[i + 1][s + 1], u1, v1, normal[i + 1][s + 1], a1);
                vertex(ring[i + 1][s], u0, v1, normal[i + 1][s], a1);
            }
        }
    }

    public interface Surface {
        /** Точка поверхні для s, t від 0 до 1. */
        void at(float s, float t, Vector3f out);
    }

    public interface Fade {
        float at(float s, float t);
    }

    /** Плівка: сітка rows x cols, натягнута на довільну поверхню. */
    public void sheet(int rows, int cols, float uScale, float vScale, float flow, Surface surface, Fade fade) {
        rows = Quality.cut(rows, 3);
        cols = Quality.cut(cols, 5);
        Vector3f[][] p = scratch(RING, rows + 1, cols + 1);
        for (int i = 0; i <= rows; i++) for (int j = 0; j <= cols; j++) {
            surface.at(i / (float) rows, j / (float) cols, p[i][j]);
        }
        Vector3f du = new Vector3f(), dv = new Vector3f();
        Vector3f[][] n = scratch(NORMAL, rows + 1, cols + 1);
        for (int i = 0; i <= rows; i++) for (int j = 0; j <= cols; j++) {
            du.set(p[Math.min(rows, i + 1)][j]).sub(p[Math.max(0, i - 1)][j]);
            dv.set(p[i][Math.min(cols, j + 1)]).sub(p[i][Math.max(0, j - 1)]);
            Vector3f normal = du.cross(dv, n[i][j]);
            if (normal.lengthSquared() < 1e-10f) normal.set(0, up, 0);
            normal.normalize();
            if (normal.y * up < 0) normal.negate();
        }
        for (int i = 0; i < rows; i++) for (int j = 0; j < cols; j++) {
            corner(p, n, i, j, rows, cols, uScale, vScale, flow, fade);
            corner(p, n, i, j + 1, rows, cols, uScale, vScale, flow, fade);
            corner(p, n, i + 1, j + 1, rows, cols, uScale, vScale, flow, fade);
            corner(p, n, i + 1, j, rows, cols, uScale, vScale, flow, fade);
        }
    }

    private void corner(Vector3f[][] p, Vector3f[][] n, int i, int j, int rows, int cols, float us, float vs, float flow, Fade fade) {
        float s = i / (float) rows, t = j / (float) cols;
        vertex(p[i][j], t * us, s * vs - time * flow, n[i][j], fade.at(s, t));
    }

    /** Крапля. */
    public void drop(float x, float y, float z, float radius, float alpha) {
        if (radius < 0.004f) return;
        Vector3f[] p = new Vector3f[5];
        float[] r = {0.01f, radius * 0.75f, radius, radius * 0.75f, 0.01f};
        for (int i = 0; i < 5; i++) p[i] = new Vector3f(x, y + (i - 2) * radius * 0.55f, z);
        tube(p, r, 5, alpha, alpha, 0.01f);
    }

    /** Велика крапля: гладка куля з гострою маківкою, по якій перетікає поверхня. */
    public void orb(float x, float y, float z, float radius, float alpha) {
        if (radius < 0.01f) return;
        sheet(9, 14, 1.4f, 1.1f, 0.012f, (s, t, o) -> {
            float a = s * MathHelper.PI, w = t * MathHelper.TAU, r = MathHelper.sin(a), tip = s < 0.5f ? (float) Math.pow(1 - 2 * s, 2.2) * 0.55f : 0; // s = 0 - верх
            r *= 1 - 0.42f * tip + 0.05f * MathHelper.sin(w * 3 + time * 0.13f + s * 5);
            o.set(x + MathHelper.cos(w) * r * radius, y + (MathHelper.cos(a) + tip) * radius, z + MathHelper.sin(w) * r * radius);
        }, (s, t) -> alpha);
    }

    /** Калюжа з живим краєм на площині y. */
    public void puddle(float x, float y, float z, float radius, float alpha) {
        if (radius < 0.03f) return;
        boolean wide = radius > 0.55f;
        sheet(wide ? 8 : 4, wide ? 28 : 18, 2, radius * 0.8f, 0.013f, (s, t, o) -> {
            float w = t * MathHelper.TAU;
            float edge = 1 + 0.09f * MathHelper.sin(w * 3 + time * 0.09f) + 0.06f * MathHelper.sin(w * 5 - time * 0.13f);
            float q = s * radius * edge;
            // Кола від середини й друга хвиля навскіс до них: разом вони не дають поверхні завмерти
            float wave = 1 + 0.6f * MathHelper.sin(s * 11 - time * 0.26f) + 0.55f * MathHelper.sin(w * 2 + s * 6 + time * 0.19f);
            o.set(x + MathHelper.cos(w) * q, y + up * 0.014f * (1 - s * s) * Math.max(0, wave), z + MathHelper.sin(w) * q);
        }, (s, t) -> alpha * (s > 0.99f ? 0.35f : 0.95f));
    }

    /** Калюжа, у якої поверхня рахується окремо: з хвилями, власною течією й живим краєм; див. {@link Pool}. */
    void pool(Pool pool, float ground, float time, float delta, float alpha) {
        int rows = 16, cols = 46;
        Vector3f[][] p = scratch(RING, rows + 1, cols + 1), n = scratch(NORMAL, rows + 1, cols + 1);
        float[][][] at = new float[rows + 1][cols + 1][];
        for (int i = 0; i <= rows; i++) for (int j = 0; j <= cols; j++) {
            float[] q = at[i][j] = j == cols ? at[i][0] : pool.point((float) Math.pow(i / (float) rows, 0.8), j * MathHelper.TAU / cols, time, delta);
            p[i][j].set(q[0], ground + up * q[1], q[2]);
        }
        Vector3f du = new Vector3f(), dv = new Vector3f();
        for (int i = 0; i <= rows; i++) for (int j = 0; j <= cols; j++) {
            du.set(p[Math.min(rows, i + 1)][j]).sub(p[Math.max(0, i - 1)][j]);
            dv.set(p[i][(j + 1) % cols]).sub(p[i][(j + cols - 1) % cols]);
            if (du.cross(dv, n[i][j]).lengthSquared() < 1e-10f) n[i][j].set(0, up, 0);
            n[i][j].normalize();
            if (n[i][j].y * up < 0) n[i][j].negate();
        }
        for (int i = 0; i < rows; i++) for (int j = 0; j < cols; j++) for (int k = 0; k < 4; k++) {
            int a = i + (k >> 1), b = j + (k == 1 || k == 2 ? 1 : 0);
            float[] q = at[a][b];
            // Гребені хвиль світяться сильніше, край тане
            float crest = glowing ? 1 + MathHelper.clamp(q[5] * 26, -0.7f, 1.6f) : 0.97f;
            vertex(p[a][b], q[3] * pool.tiles, q[4] * pool.tiles, n[a][b], alpha * crest * (a == rows ? 0.3f : 1));
        }
    }

    /** Щупальця, що піднімаються з калюжі й закручуються навколо осі. */
    public void tendrils(float x, float ground, float z, float radius, float height, int count, float turns, float thickness, float grow) {
        if (grow <= 0.02f) return;
        for (int j = 0; j < count; j++) {
            int n = 11;
            Vector3f[] p = new Vector3f[n];
            float[] r = new float[n];
            for (int i = 0; i < n; i++) {
                float t = i / (n - 1f) * grow;
                float w = j * MathHelper.TAU / count + t * turns + MathHelper.sin(time * 0.07f + j * 1.7f) * 0.25f * t;
                float q = radius * (1 - 0.35f * t) + 0.04f * MathHelper.sin(time * 0.15f + t * 8 + j);
                p[i] = new Vector3f(x + MathHelper.cos(w) * q, ground + up * t * height * (1 + 0.12f * MathHelper.sin(j * 2.4f)), z + MathHelper.sin(w) * q);
                float k = i / (n - 1f);
                r[i] = thickness * (1 - k * 0.85f) * (1 + 0.25f * Math.max(0, MathHelper.sin(k * 10 - time * 0.3f + j)));
            }
            tube(p, r, 5, 0.97f, 0.8f, 0.02f);
        }
    }
}
