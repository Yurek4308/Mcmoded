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

/** Шкура скакуна в грі: живі текстури, які перемальовуються, поки він на очах, і саме малювання коробок та крапель. */
final class SteedCoat {
    private static final int STEP = 2;
    private static final SteedCoat[] ALL = new SteedCoat[3];

    private final SteedSkin skin;
    private final NativeImageBackedTexture coat, glow;
    private final RenderLayer body, shine, drops;
    private long drawn;

    private SteedCoat(int stage) {
        skin = new SteedSkin(stage);
        coat = new NativeImageBackedTexture(SteedSkin.SIZE, SteedSkin.SIZE, false);
        glow = new NativeImageBackedTexture(SteedSkin.SIZE, SteedSkin.SIZE, false);
        NativeImageBackedTexture sheet = new NativeImageBackedTexture(SteedSkin.DROP * 4, SteedSkin.DROP, false);
        fill(sheet, SteedSkin.drops(stage), SteedSkin.DROP * 4);
        upload();
        body = RenderLayer.getEntityCutoutNoCull(register("steed_coat_" + stage, coat));
        shine = RenderLayer.getEyes(register("steed_glow_" + stage, glow));
        drops = RenderLayer.getEntityCutoutNoCull(register("steed_drops_" + stage, sheet));
    }

    private static Identifier register(String name, NativeImageBackedTexture t) {
        Identifier id = ShadowSelf.id("dynamic/" + name);
        MinecraftClient.getInstance().getTextureManager().registerTexture(id, t);
        return id;
    }

    /** Шкура покоління на цю мить; time - у тіках світу. */
    static SteedCoat of(int stage, long time) {
        SteedCoat c = ALL[stage];
        if (c == null) c = ALL[stage] = new SteedCoat(stage);
        if (c.drawn != time / STEP) {
            c.drawn = time / STEP;
            c.skin.flow(c.drawn % 40000 * STEP);
            c.upload();
        }
        return c;
    }

    private void upload() {
        fill(coat, skin.coat, SteedSkin.SIZE);
        fill(glow, skin.glow, SteedSkin.SIZE);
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
    void boxes(Steed.Cast c, MatrixStack matrices, VertexConsumerProvider buffers, int light, int overlay, float power) {
        Matrix4f at = matrices.peek().getPositionMatrix();
        VertexConsumer out = buffers.getBuffer(body);
        int sky = LightmapTextureManager.getSkyLightCoordinates(light), bright = LightmapTextureManager.pack(15, sky);
        if (seen.length < c.count * 12) seen = new float[c.count * 24];
        float[] p = seen;
        for (int q = 0; q < c.count; q++) {
            int kind = c.kind[q], i = q * Steed.Cast.QUAD, o = q * 12;
            if ((kind & Steed.GONE) != 0) continue;
            for (int k = 0; k < 4; k++) {
                float x = c.v[i + k * 3], y = c.v[i + k * 3 + 1], z = c.v[i + k * 3 + 2];
                p[o + k * 3] = at.m00() * x + at.m10() * y + at.m20() * z + at.m30();
                p[o + k * 3 + 1] = at.m01() * x + at.m11() * y + at.m21() * z + at.m31();
                p[o + k * 3 + 2] = at.m02() * x + at.m12() * y + at.m22() * z + at.m32();
            }
            float ax = p[o + 6] - p[o], ay = p[o + 7] - p[o + 1], az = p[o + 8] - p[o + 2], bx = p[o + 9] - p[o + 3], by = p[o + 10] - p[o + 4], bz = p[o + 11] - p[o + 5];
            float nx = ay * bz - az * by, ny = az * bx - ax * bz, nz = ax * by - ay * bx, l = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
            if (l < 1e-9f) {
                c.kind[q] = Steed.GONE;
                continue;
            }
            boolean back = nx * p[o] + ny * p[o + 1] + nz * p[o + 2] > 0;
            if (back) {
                c.kind[q] &= ~Steed.VEINS;
                if ((kind & Steed.THIN) == 0) continue;
                l = -l;
            }
            boolean self = (kind & Steed.BRIGHT) != 0;
            for (int k = 0; k < 4; k++) out.vertex(p[o + k * 3], p[o + k * 3 + 1], p[o + k * 3 + 2], -1, c.v[i + 12 + k * 2], c.v[i + 13 + k * 2], overlay, self ? bright : light, self ? 0 : nx / l, self ? 1 : ny / l, self ? 0 : nz / l);
        }
        int w = Math.max(0, Math.min(255, Math.round(255 * power))), color = 0xFF000000 | w << 16 | w << 8 | w;
        if (w == 0) return;
        out = buffers.getBuffer(shine);
        for (int q = 0; q < c.count; q++) {
            if ((c.kind[q] & Steed.VEINS) == 0 || (c.kind[q] & Steed.GONE) != 0) continue;
            int i = q * Steed.Cast.QUAD, o = q * 12;
            for (int k = 0; k < 4; k++) out.vertex(p[o + k * 3], p[o + k * 3 + 1], p[o + k * 3 + 2], color, c.v[i + 12 + k * 2], c.v[i + 13 + k * 2], OverlayTexture.DEFAULT_UV, LightmapTextureManager.MAX_LIGHT_COORDINATE, 0, 1, 0);
        }
    }

    void drops(Steed.Drops d, MatrixStack matrices, VertexConsumerProvider buffers, int light) {
        if (d.count == 0) return;
        Matrix4f at = matrices.peek().getPositionMatrix();
        float[] m = {at.m00(), at.m10(), at.m20(), at.m30(), at.m01(), at.m11(), at.m21(), at.m31(), at.m02(), at.m12(), at.m22(), at.m32()};
        VertexConsumer out = buffers.getBuffer(drops);
        int bright = LightmapTextureManager.pack(15, LightmapTextureManager.getSkyLightCoordinates(light));
        for (int i = 0; i < d.count; i++) {
            float[] q = Steed.sprite(d, i, m);
            if (q == null) continue;
            int lit = d.v[i * Steed.Drops.SIZE + 7] > 0 ? bright : light;
            for (int k = 0; k < 4; k++) out.vertex(q[k * 3], q[k * 3 + 1], q[k * 3 + 2], -1, q[12] + (k == 1 || k == 2 ? 0.2495f : 0.0005f), k >= 2 ? 0.999f : 0.001f, OverlayTexture.DEFAULT_UV, lit, 0, 1, 0);
        }
    }
}
