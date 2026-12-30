package ua.shadowself.client;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.EnderDragonEntityRenderer;
import net.minecraft.client.render.entity.model.EntityModelLayers;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.boss.dragon.EnderDragonEntity;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;
import net.minecraft.util.math.Vec3d;
import ua.shadowself.ModParticles;
import ua.shadowself.OddShadow;

import java.util.HashMap;
import java.util.Map;

/**
 * Дракон із курячої тіні: ванільна постать, вилита з рідини. Підводиться із землі, шия й хвіст тягнуться слідом за польотом,
 * на поворотах він лягає на крило, а падаючи - ширяє.
 */
final class Drake {
    private static final float SIZE = 0.62f;
    /** Спина під вершником: на стільки пікселів моделі позаду крил. */
    private static final float SEAT = 13;

    private static final class Body {
        EnderDragonEntity d;
        int age = -1;
        float bank, lastBank;
    }

    private static final Map<Integer, Body> ALL = new HashMap<>();
    private static EnderDragonEntityRenderer.DragonEntityModel model;

    private Drake() {
    }

    /** Перетинки крил у моделі - прямокутні клапті, з яких обрис вирізає лише прозорість малюнка. Рідина малюнка не бачить, тож клапоть ділиться на клітинки, і порожні пропускаються. */
    private static final class Web implements VertexConsumer {
        private static final int CELLS = 28;
        private static boolean[] solid;
        private final VertexConsumer out;
        private final float[][] v = new float[4][];
        private int n;

        Web(VertexConsumer out) {
            this.out = out;
            if (solid == null) read();
        }

        private static void read() {
            solid = new boolean[256 * 256];
            java.util.Arrays.fill(solid, true);
            try (var in = MinecraftClient.getInstance().getResourceManager().getResourceOrThrow(Identifier.ofVanilla("textures/entity/enderdragon/dragon.png")).getInputStream(); NativeImage i = NativeImage.read(in)) {
                for (int y = 0; y < 256; y++) for (int x = 0; x < 256; x++) solid[y * 256 + x] = (i.getColor(x * i.getWidth() / 256, y * i.getHeight() / 256) >>> 24) > 25;
            } catch (Exception ex) {
                org.slf4j.LoggerFactory.getLogger("shadowself").warn("No dragon skin", ex);
            }
        }

        @Override
        public void vertex(float x, float y, float z, int color, float u, float w, int overlay, int light, float nx, float ny, float nz) {
            v[n++] = new float[]{x, y, z, u, w, nx, ny, nz};
            if (n < 4) return;
            n = 0;
            float u0 = 9, u1 = -9, w0 = 9, w1 = -9;
            for (float[] p : v) {
                u0 = Math.min(u0, p[3]);
                u1 = Math.max(u1, p[3]);
                w0 = Math.min(w0, p[4]);
                w1 = Math.max(w1, p[4]);
            }
            boolean web = w0 > 86 / 256f && w1 < 202 / 256f && u1 < 114 / 256f && (u1 - u0) * 256 > 50 && (w1 - w0) * 256 > 50;
            if (!web) {
                for (float[] p : v) out.vertex(p[0], p[1], p[2], color, p[3], p[4], overlay, light, p[5], p[6], p[7]);
                return;
            }
            if (u1 > 58 / 256f) return; // спід того самого клаптя: верх видно з обох боків
            for (int j = 0; j < CELLS; j++) for (int i = 0; i < CELLS; i++) {
                float[] mid = at((i + 0.5f) / CELLS, (j + 0.5f) / CELLS);
                int tx = Math.max(0, Math.min(255, (int) (mid[3] * 256))), ty = Math.max(0, Math.min(255, (int) (mid[4] * 256)));
                if (!solid[ty * 256 + tx]) continue;
                for (int k = 0; k < 4; k++) {
                    float[] p = at((i + (k == 1 || k == 2 ? 1 : 0)) / (float) CELLS, (j + (k >= 2 ? 1 : 0)) / (float) CELLS);
                    out.vertex(p[0], p[1], p[2], color, p[3], p[4], overlay, light, p[5], p[6], p[7]);
                }
            }
        }

        private float[] at(float a, float b) {
            float[] r = new float[8];
            for (int i = 0; i < 8; i++) r[i] = (v[0][i] * (1 - a) + v[1][i] * a) * (1 - b) + (v[3][i] * (1 - a) + v[2][i] * a) * b;
            return r;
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
        public VertexConsumer texture(float u, float w) {
            return this;
        }

        @Override
        public VertexConsumer overlay(int u, int w) {
            return this;
        }

        @Override
        public VertexConsumer light(int u, int w) {
            return this;
        }

        @Override
        public VertexConsumer normal(float x, float y, float z) {
            return this;
        }
    }

    static void clear() {
        ALL.clear();
    }

    private static Body tick(OddShadow e) {
        Body b = ALL.computeIfAbsent(e.getId(), k -> new Body());
        if (b.d == null || b.d.getWorld() != e.getWorld()) {
            b.d = EntityType.ENDER_DRAGON.create(e.getWorld());
            b.age = -1;
        }
        if (b.d == null) return b;
        if (b.age < 0) {
            for (double[] s : b.d.segmentCircularBuffer) {
                s[0] = e.getYaw();
                s[1] = e.getY();
            }
            b.d.latestSegment = 0;
            b.age = e.age - 1;
        }
        if (e.age - b.age > 6) b.age = e.age - 1;
        while (b.age < e.age) {
            b.age++;
            b.d.latestSegment = b.d.latestSegment + 1 & 63;
            double[] s = b.d.segmentCircularBuffer[b.d.latestSegment];
            double dy = e.getY() - e.prevY;
            s[0] = e.getYaw();
            s[1] = e.getY();
            b.lastBank = b.bank;
            b.bank += (MathHelper.clamp(MathHelper.wrapDegrees(e.getYaw() - e.prevYaw) * 6.5f, -42, 42) - b.bank) * 0.18f;
            b.d.prevWingPosition = b.d.wingPosition;
            // Угору б'є крилами частіше, вниз ширяє
            b.d.wingPosition += MathHelper.clamp(0.072f + (float) dy * 0.05f, 0.026f, 0.105f);
            var r = e.getRandom();
            if (e.up > 0.5f && r.nextInt(2) == 0) e.getWorld().addParticle(r.nextInt(5) == 0 ? ModParticles.WISP : ModParticles.DROP, e.getX() + (r.nextFloat() - 0.5f) * 7, e.getY() + 0.4, e.getZ() + (r.nextFloat() - 0.5f) * 7, 0, -0.03, 0);
        }
        if (ALL.size() > 4) ALL.keySet().removeIf(k -> k != e.getId());
        return b;
    }

    static void draw(OddShadow e, float delta, float up, float shown, MatrixStack m, VertexConsumerProvider buffers, int light, Vec3d cam) {
        Body b = tick(e);
        if (b.d == null) return;
        if (model == null) model = new EnderDragonEntityRenderer.DragonEntityModel(MinecraftClient.getInstance().getEntityModelLoader().getModelPart(EntityModelLayers.ENDER_DRAGON));
        float time = e.age + delta, grown = up * up * (3 - 2 * up), wide = 1 + 0.45f * (1 - grown);
        float beat = MathHelper.lerp(delta, b.d.prevWingPosition, b.d.wingPosition), g = MathHelper.sin(beat * MathHelper.TAU - 1) + 1;
        g = (g * g + g * 2) * 0.05f;
        m.push();
        m.multiply(RotationAxis.NEGATIVE_Y.rotationDegrees(MathHelper.lerpAngleDegrees(delta, e.prevYaw, e.getYaw())));
        m.multiply(RotationAxis.POSITIVE_X.rotationDegrees(MathHelper.lerp(delta, e.prevPitch, e.getPitch()) * grown));
        m.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(MathHelper.lerp(delta, b.lastBank, b.bank)));
        m.scale(wide, Math.max(0.04f, grown), wide);
        m.translate(0, 0.62f, 0); // спина рівно під вершником
        m.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(180)); // модель дракона дивиться назад відносно решти істот
        m.scale(-SIZE, -SIZE, SIZE);
        m.translate(0, 2 - g - 4 / 16f, 3 - SEAT / 16f); // модель сама підстрибує на g, а вершник - ні
        model.animateModel(b.d, 0, 0, delta);
        float alpha = 0.97f * Math.min(1, shown * 1.4f);
        model.render(m, buffers.getBuffer(Apparition.DRAGON.layer()), light, OverlayTexture.DEFAULT_UV, Math.round(255 * Math.min(1, alpha * 1.03f)) << 24 | Apparition.DRAGON.tint());
        for (int pass = 0; pass < 2; pass++) model.render(m, new Web(Liquid.soak(buffers, pass == 1, light, time, 0.7f, Liquid.VIOLET, cam, pass == 1 ? alpha : alpha * 0.42f, -1e6)), light, OverlayTexture.DEFAULT_UV, -1);
        if (grown > 0.6f) model.render(m, buffers.getBuffer(Apparition.DRAGON_EYES), Liquid.BRIGHT, OverlayTexture.DEFAULT_UV, -1);
        m.pop();
    }
}
