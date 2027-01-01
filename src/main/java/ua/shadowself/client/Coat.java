package ua.shadowself.client;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;
import org.joml.Matrix4f;
import ua.shadowself.ShadowSelf;

import java.util.HashMap;
import java.util.Map;
import java.util.function.Supplier;

/** Шкура істот із рідкої тіні в грі: живі текстури, які перемальовуються, поки їх видно, і саме малювання коробок та крапель. */
final class Coat {
    private static final int STEP = 2;
    private static final Map<String, Coat> ALL = new HashMap<>();

    private final Hide skin;
    private final NativeImageBackedTexture coat, glow;
    private final RenderLayer body, shine, drops;
    private long drawn;

    private Coat(String name, int kind, Hide skin) {
        this.skin = skin;
        coat = new NativeImageBackedTexture(Hide.SIZE, Hide.SIZE, false);
        glow = new NativeImageBackedTexture(Hide.SIZE, Hide.SIZE, false);
        NativeImageBackedTexture sheet = new NativeImageBackedTexture(Hide.DROP * 4, Hide.DROP, false);
        fill(sheet, Hide.drops(skin.fur, skin.light), Hide.DROP * 4);
        upload();
        body = RenderLayer.getEntityCutoutNoCull(register(name + "_coat", coat));
        shine = RenderLayer.getEyes(register(name + "_glow", glow));
        drops = RenderLayer.getEntityCutoutNoCull(register(name + "_drops", sheet));
    }

    private static Identifier register(String name, NativeImageBackedTexture t) {
        Identifier id = ShadowSelf.id("dynamic/" + name);
        MinecraftClient.getInstance().getTextureManager().registerTexture(id, t);
        return id;
    }

    /** Шкура скакуна цього покоління. */
    static Coat steed(int stage, long time) {
        return of("steed_" + stage, stage, () -> new SteedSkin(stage), time);
    }

    /** Чужі тіні з розломів. */
    static Coat shades(long time) {
        return of("shades", Hide.RIFT, ShadeSkin::new, time);
    }

    /** time - у тіках світу: за ним малюнок тече. */
    static Coat of(String name, int kind, Supplier<Hide> skin, long time) {
        Coat c = ALL.computeIfAbsent(name, k -> new Coat(name, kind, skin.get()));
        if (c.drawn != time / STEP) {
            c.drawn = time / STEP;
            c.skin.flow(c.drawn % 40000 * STEP);
            c.upload();
        }
        return c;
    }

    private void upload() {
        fill(coat, skin.coat, Hide.SIZE);
        fill(glow, skin.glow, Hide.SIZE);
    }

    private static void fill(NativeImageBackedTexture t, int[] argb, int wide) {
        NativeImage image = t.getImage();
        if (image == null) return;
        for (int i = 0; i < argb.length; i++) {
            int c = argb[i];
            image.setColor(i % wide, i / wide, c & 0xFF00FF00 | (c & 255) << 16 | c >> 16 & 255); // гра тримає ABGR
        }
        t.upload();
    }

    private static float[] seen = new float[0];

    /** Коробки: грані, відвернуті від ока, пропускаються, а жилки лягають другим шаром і світяться в темряві. */
    void boxes(Brush.Cast c, MatrixStack matrices, VertexConsumerProvider buffers, int light, int overlay, float power) {
        boxes(c, matrices, buffers, light, overlay, power, -1);
    }

    /** Те, що має власний колір: шарф із чиєїсь вовни. */
    void tinted(Brush.Cast c, MatrixStack matrices, VertexConsumerProvider buffers, int light, int rgb) {
        boxes(c, matrices, buffers, light, OverlayTexture.DEFAULT_UV, 0, 0xFF000000 | rgb);
    }

    private void boxes(Brush.Cast c, MatrixStack matrices, VertexConsumerProvider buffers, int light, int overlay, float power, int tint) {
        Matrix4f at = matrices.peek().getPositionMatrix();
        VertexConsumer out = buffers.getBuffer(body);
        int sky = LightmapTextureManager.getSkyLightCoordinates(light), bright = LightmapTextureManager.pack(15, sky);
        if (seen.length < c.count * 12) seen = new float[c.count * 24];
        float[] p = seen;
        for (int q = 0; q < c.count; q++) {
            int kind = c.kind[q], i = q * Brush.Cast.QUAD, o = q * 12;
            if ((kind & Brush.GONE) != 0) continue;
            for (int k = 0; k < 4; k++) {
                float x = c.v[i + k * 3], y = c.v[i + k * 3 + 1], z = c.v[i + k * 3 + 2];
                p[o + k * 3] = at.m00() * x + at.m10() * y + at.m20() * z + at.m30();
                p[o + k * 3 + 1] = at.m01() * x + at.m11() * y + at.m21() * z + at.m31();
                p[o + k * 3 + 2] = at.m02() * x + at.m12() * y + at.m22() * z + at.m32();
            }
            float ax = p[o + 6] - p[o], ay = p[o + 7] - p[o + 1], az = p[o + 8] - p[o + 2], bx = p[o + 9] - p[o + 3], by = p[o + 10] - p[o + 4], bz = p[o + 11] - p[o + 5];
            float nx = ay * bz - az * by, ny = az * bx - ax * bz, nz = ax * by - ay * bx, l = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
            if (l < 1e-9f) {
                c.kind[q] = Brush.GONE;
                continue;
            }
            boolean back = nx * p[o] + ny * p[o + 1] + nz * p[o + 2] > 0;
            if (back) {
                c.kind[q] &= ~Brush.VEINS;
                if ((kind & Brush.THIN) == 0) continue;
                l = -l;
            }
            boolean self = (kind & Brush.BRIGHT) != 0;
            for (int k = 0; k < 4; k++) out.vertex(p[o + k * 3], p[o + k * 3 + 1], p[o + k * 3 + 2], tint, c.v[i + 12 + k * 2], c.v[i + 13 + k * 2], overlay, self ? bright : light, self ? 0 : nx / l, self ? 1 : ny / l, self ? 0 : nz / l);
        }
        int w = Math.max(0, Math.min(255, Math.round(255 * power))), color = 0xFF000000 | w << 16 | w << 8 | w;
        if (w == 0) return;
        out = buffers.getBuffer(shine);
        for (int q = 0; q < c.count; q++) {
            if ((c.kind[q] & Brush.VEINS) == 0 || (c.kind[q] & Brush.GONE) != 0) continue;
            int i = q * Brush.Cast.QUAD, o = q * 12;
            for (int k = 0; k < 4; k++) out.vertex(p[o + k * 3], p[o + k * 3 + 1], p[o + k * 3 + 2], color, c.v[i + 12 + k * 2], c.v[i + 13 + k * 2], OverlayTexture.DEFAULT_UV, LightmapTextureManager.MAX_LIGHT_COORDINATE, 0, 1, 0);
        }
    }

    void drops(Brush.Drops d, MatrixStack matrices, VertexConsumerProvider buffers, int light) {
        if (d.count == 0) return;
        Matrix4f at = matrices.peek().getPositionMatrix();
        float[] m = {at.m00(), at.m10(), at.m20(), at.m30(), at.m01(), at.m11(), at.m21(), at.m31(), at.m02(), at.m12(), at.m22(), at.m32()};
        VertexConsumer out = buffers.getBuffer(drops);
        int bright = LightmapTextureManager.pack(15, LightmapTextureManager.getSkyLightCoordinates(light));
        for (int i = 0; i < d.count; i++) {
            float[] q = Brush.sprite(d, i, m);
            if (q == null) continue;
            int lit = d.v[i * Brush.Drops.SIZE + 7] > 0 ? bright : light;
            for (int k = 0; k < 4; k++) out.vertex(q[k * 3], q[k * 3 + 1], q[k * 3 + 2], -1, q[12] + (k == 1 || k == 2 ? 0.2495f : 0.0005f), k >= 2 ? 0.999f : 0.001f, OverlayTexture.DEFAULT_UV, lit, 0, 1, 0);
        }
    }
}
