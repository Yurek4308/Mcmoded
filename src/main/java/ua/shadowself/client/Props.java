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

/** Столярка й шиття для ярмарку: дошки, жердини, полотна, конуси наметів і кулі. Розміри в блоках, малюнок на дошках не тягнеться. */
final class Props {
    static final Identifier PLANK = tex("plank"), GILT = tex("gilt"), LINEN = tex("linen"), NIGHT = tex("night"), TARGETS = tex("targets"), PAPER = tex("paper");
    static final int RUBY = 0xB8384A, IVORY = 0xF2E4C8, TEAL = 0x2F8A8C, PLUM = 0x6A3C8E, GOLD = 0xE8B04C, NAVY = 0x3A4A8C, ROSE = 0xD87C8C, MOSS = 0x6E9A54, WHITE = 0xFFFFFF;
    static final int FULL = LightmapTextureManager.MAX_LIGHT_COORDINATE;

    final MatrixStack m;
    final VertexConsumerProvider buffers;
    int light;
    private VertexConsumer out;

    Props(MatrixStack m, VertexConsumerProvider buffers, int light) {
        this.m = m;
        this.buffers = buffers;
        this.light = light;
    }

    private static Identifier tex(String name) {
        return ShadowSelf.id("textures/entity/fair/" + name + ".png");
    }

    /** Далі все з цього матеріалу. */
    Props of(Identifier texture) {
        out = buffers.getBuffer(RenderLayer.getEntityCutoutNoCull(texture));
        return this;
    }

    Props glow(boolean on, int around) {
        light = on ? FULL : around;
        return this;
    }

    private void put(float[] p, float u, float v, float nx, float ny, float nz, int c) {
        MatrixStack.Entry at = m.peek();
        out.vertex(at.getPositionMatrix(), p[0], p[1], p[2]).color(c >> 16 & 255, c >> 8 & 255, c & 255, 255).texture(u, v).overlay(OverlayTexture.DEFAULT_UV).light(light).normal(at, nx, ny, nz);
    }

    static float[] v(double x, double y, double z) {
        return new float[]{(float) x, (float) y, (float) z};
    }

    /** Чотирикутник; кутам - місця на малюнку в блоках. */
    void quad(float[] a, float[] b, float[] c, float[] d, float u0, float v0, float u1, float v1, int color) {
        float ax = c[0] - a[0], ay = c[1] - a[1], az = c[2] - a[2], bx = d[0] - b[0], by = d[1] - b[1], bz = d[2] - b[2];
        float nx = ay * bz - az * by, ny = az * bx - ax * bz, nz = ax * by - ay * bx, l = MathHelper.sqrt(nx * nx + ny * ny + nz * nz) + 1e-6f;
        nx /= l;
        ny /= l;
        nz /= l;
        if (ny < -0.2f) { // знизу полотно не темніше, ніж згори
            nx = -nx;
            ny = -ny;
            nz = -nz;
        }
        put(a, u0, v0, nx, ny, nz, color);
        put(b, u1, v0, nx, ny, nz, color);
        put(c, u1, v1, nx, ny, nz, color);
        put(d, u0, v1, nx, ny, nz, color);
    }

    /** Коробка. */
    void box(double x0, double y0, double z0, double x1, double y1, double z1, int color) {
        float w = (float) (x1 - x0), h = (float) (y1 - y0), d = (float) (z1 - z0);
        quad(v(x0, y1, z1), v(x1, y1, z1), v(x1, y0, z1), v(x0, y0, z1), 0, 0, w, h, color);
        quad(v(x1, y1, z0), v(x0, y1, z0), v(x0, y0, z0), v(x1, y0, z0), 0, 0, w, h, color);
        quad(v(x1, y1, z1), v(x1, y1, z0), v(x1, y0, z0), v(x1, y0, z1), 0, 0, d, h, color);
        quad(v(x0, y1, z0), v(x0, y1, z1), v(x0, y0, z1), v(x0, y0, z0), 0, 0, d, h, color);
        quad(v(x0, y1, z0), v(x1, y1, z0), v(x1, y1, z1), v(x0, y1, z1), 0, 0, w, d, color);
        quad(v(x0, y0, z1), v(x1, y0, z1), v(x1, y0, z0), v(x0, y0, z0), 0, 0, w, d, color);
    }

    /** Брус від точки до точки, sides граней. */
    void bar(float[] a, float[] b, float r0, float r1, int sides, int color) {
        Vector3f d = new Vector3f(b[0] - a[0], b[1] - a[1], b[2] - a[2]);
        float len = d.length();
        if (len < 1e-4f) return;
        d.normalize();
        Vector3f x = Math.abs(d.y) > 0.8f ? new Vector3f(1, 0, 0) : new Vector3f(0, 1, 0), y = new Vector3f(d).cross(x).normalize();
        x = new Vector3f(y).cross(d).normalize();
        float turn = sides == 4 ? MathHelper.PI / 4 : 0;
        for (int i = 0; i < sides; i++) {
            float p = i * MathHelper.TAU / sides + turn, q = (i + 1) * MathHelper.TAU / sides + turn, cp = MathHelper.cos(p), sp = MathHelper.sin(p), cq = MathHelper.cos(q), sq = MathHelper.sin(q);
            float[] e = {a[0] + (x.x * cp + y.x * sp) * r0, a[1] + (x.y * cp + y.y * sp) * r0, a[2] + (x.z * cp + y.z * sp) * r0}, f = {a[0] + (x.x * cq + y.x * sq) * r0, a[1] + (x.y * cq + y.y * sq) * r0, a[2] + (x.z * cq + y.z * sq) * r0};
            float[] g = {b[0] + (x.x * cq + y.x * sq) * r1, b[1] + (x.y * cq + y.y * sq) * r1, b[2] + (x.z * cq + y.z * sq) * r1}, h = {b[0] + (x.x * cp + y.x * sp) * r1, b[1] + (x.y * cp + y.y * sp) * r1, b[2] + (x.z * cp + y.z * sp) * r1};
            float wide = Math.max(0.12f, Math.max(r0, r1) * MathHelper.TAU / sides);
            quad(h, g, f, e, i * wide, 0, (i + 1) * wide, len, color);
        }
    }

    void bar(float[] a, float[] b, float r, int color) {
        bar(a, b, r, r, 4, color);
    }

    /** Кругова стрічка між двома колами: дах намету, підзор, диск. Кольори чергуються по клинах. */
    void cone(double y0, double r0, double y1, double r1, int parts, double turn, int... colors) {
        for (int i = 0; i < parts; i++) {
            double a = turn + i * Math.PI * 2 / parts, b = turn + (i + 1) * Math.PI * 2 / parts;
            float high = (float) Math.hypot(y1 - y0, r1 - r0), w0 = (float) (r0 * Math.PI * 2 / parts);
            quad(v(Math.cos(a) * r1, y1, Math.sin(a) * r1), v(Math.cos(b) * r1, y1, Math.sin(b) * r1), v(Math.cos(b) * r0, y0, Math.sin(b) * r0), v(Math.cos(a) * r0, y0, Math.sin(a) * r0), 0, 0, w0, high, colors[i % colors.length]);
        }
    }

    /** Підзор із круглими зубцями, що тріпоче. */
    void valance(double y, double r, double drop, int parts, double turn, float time, int... colors) {
        for (int i = 0; i < parts; i++) for (int k = 0; k < 4; k++) {
            double a = turn + (i + k / 4.0) * Math.PI * 2 / parts, b = turn + (i + (k + 1) / 4.0) * Math.PI * 2 / parts;
            double da = drop * (0.45 + 0.55 * Math.sin(Math.PI * k / 4.0)), db = drop * (0.45 + 0.55 * Math.sin(Math.PI * (k + 1) / 4.0));
            double ra = r + 0.05 * Math.sin(time * 0.09 + a * 7), rb = r + 0.05 * Math.sin(time * 0.09 + b * 7);
            quad(v(Math.cos(a) * r, y, Math.sin(a) * r), v(Math.cos(b) * r, y, Math.sin(b) * r), v(Math.cos(b) * rb, y - db, Math.sin(b) * rb), v(Math.cos(a) * ra, y - da, Math.sin(a) * ra), k / 4f, 0, (k + 1) / 4f, (float) drop, colors[i % colors.length]);
        }
    }

    /** Куля чи крапля: вища, ніж ширша, - це кулька або паперовий ліхтар. */
    void ball(double x, double y, double z, double wide, double high, int rings, int parts, int color) {
        for (int j = 0; j < rings; j++) {
            double p = Math.PI * j / rings - Math.PI / 2, q = Math.PI * (j + 1) / rings - Math.PI / 2;
            for (int i = 0; i < parts; i++) {
                double a = i * Math.PI * 2 / parts, b = (i + 1) * Math.PI * 2 / parts;
                int shade = mix(color, 0x000000, 0.22f * (float) (1 - (j + 0.5) / rings));
                quad(v(x + Math.cos(a) * Math.cos(q) * wide, y + Math.sin(q) * high, z + Math.sin(a) * Math.cos(q) * wide), v(x + Math.cos(b) * Math.cos(q) * wide, y + Math.sin(q) * high, z + Math.sin(b) * Math.cos(q) * wide),
                        v(x + Math.cos(b) * Math.cos(p) * wide, y + Math.sin(p) * high, z + Math.sin(b) * Math.cos(p) * wide), v(x + Math.cos(a) * Math.cos(p) * wide, y + Math.sin(p) * high, z + Math.sin(a) * Math.cos(p) * wide), i / 4f, j / 4f, (i + 1) / 4f, (j + 1) / 4f, shade);
            }
        }
    }

    /** Полотно за сіткою точок: [уздовж][поперек]. */
    void cloth(float[][][] g, float scale, int... stripes) {
        int n = g.length - 1, k = g[0].length - 1;
        for (int i = 0; i < n; i++) for (int j = 0; j < k; j++) quad(g[i][j], g[i + 1][j], g[i + 1][j + 1], g[i][j + 1], i * scale, j * scale, (i + 1) * scale, (j + 1) * scale, stripes[i % stripes.length]);
    }

    /** Прапорці на мотузці: трикутники, що гойдаються. */
    void flags(float[] a, float[] b, float sag, int count, float time, int... colors) {
        float[] last = null;
        float dx = b[0] - a[0], dz = b[2] - a[2], len = Math.max(0.01f, MathHelper.sqrt(dx * dx + dz * dz)), sx = -dz / len, sz = dx / len;
        for (int i = 0; i <= count; i++) {
            float t = i / (float) count, low = sag * 4 * t * (1 - t);
            float[] p = {a[0] + dx * t, a[1] + (b[1] - a[1]) * t - low, a[2] + dz * t};
            if (last != null) {
                float wave = 0.09f * MathHelper.sin(time * 0.11f + i * 1.3f), mx = (last[0] + p[0]) / 2 + sx * wave, my = (last[1] + p[1]) / 2 - 0.42f, mz = (last[2] + p[2]) / 2 + sz * wave;
                float[] q = {last[0] + (p[0] - last[0]) * 0.86f, last[1] + (p[1] - last[1]) * 0.86f, last[2] + (p[2] - last[2]) * 0.86f}, s = {last[0] + (p[0] - last[0]) * 0.14f, last[1] + (p[1] - last[1]) * 0.14f, last[2] + (p[2] - last[2]) * 0.14f}, tip = {mx, my, mz};
                quad(s, q, tip, tip, 0, 0, 0.5f, 0.5f, colors[i % colors.length]);
            }
            last = p;
        }
    }

    static int mix(int a, int b, float t) {
        t = MathHelper.clamp(t, 0, 1);
        int r = Math.round((a >> 16 & 255) + ((b >> 16 & 255) - (a >> 16 & 255)) * t), g = Math.round((a >> 8 & 255) + ((b >> 8 & 255) - (a >> 8 & 255)) * t), c = Math.round((a & 255) + ((b & 255) - (a & 255)) * t);
        return r << 16 | g << 8 | c;
    }
}
