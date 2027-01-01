package ua.shadowself.client;

import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.client.render.entity.LivingEntityRenderer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.LivingEntity;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;
import ua.shadowself.Limner;
import ua.shadowself.PaintedDoor;
import ua.shadowself.Reckoner;

import java.util.HashMap;
import java.util.Map;

/** Лічильник, Нічний маляр і двері, які він намалював. */
public final class Scribes {
    private static final Brush.Cast BOXES = new Brush.Cast();
    private static final Brush.Drops DROPS = new Brush.Drops();
    /** Скільки дверей намальовано в останньому кадрі: для перевірки. */
    public static int doors;

    private Scribes() {
    }

    private static void turn(LivingEntity e, float delta, MatrixStack m) {
        float gone = e.deathTime > 0 ? Math.min(1, (e.deathTime + delta) / 19) : 0;
        m.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(-MathHelper.lerpAngleDegrees(delta, e.prevBodyYaw, e.bodyYaw)));
        m.scale(1 + 0.6f * gone, 1 - gone * gone, 1 + 0.6f * gone);
    }

    private static float yaw(LivingEntity e, float delta, float most) {
        float body = MathHelper.lerpAngleDegrees(delta, e.prevBodyYaw, e.bodyYaw), head = MathHelper.lerpAngleDegrees(delta, e.prevHeadYaw, e.headYaw);
        return -MathHelper.clamp(MathHelper.wrapDegrees(head - body), -most, most) * MathHelper.RADIANS_PER_DEGREE;
    }

    static final class OfReckoner extends PreyRenderer.Of<Reckoner> {
        /** Що було написано й відколи: нове число дописується на очах. */
        private static final Map<Integer, String> TEXT = new HashMap<>();
        private static final Map<Integer, Integer> SINCE = new HashMap<>();

        OfReckoner(EntityRendererFactory.Context ctx) {
            super(ctx, 0.45f);
        }

        @Override
        public void render(Reckoner e, float yaw, float delta, MatrixStack m, VertexConsumerProvider buffers, int light) {
            boolean umbra = buffers instanceof Umbra;
            float time = e.age + delta, zero = e.mood(2, delta);
            Clerk s = new Clerk(time);
            s.seed = Math.floorMod(e.getId(), 90);
            s.kind = e.trick();
            s.wind = e.mood(0, delta);
            s.cut = e.mood(1, delta);
            s.zero = zero;
            s.whole = e.whole();
            s.slid = e.getId() < 0 ? 4 : MathHelper.lerp(delta, e.lastSlid, e.slid);
            s.stride = Math.min(1, e.limbAnimator.getSpeed(delta) * 1.7f);
            s.step = e.limbAnimator.getPos(delta) * 0.85f;
            s.yaw = yaw(e, delta, 60);
            s.pitch = MathHelper.lerp(delta, e.prevPitch, e.getPitch()) * 0.5f * MathHelper.RADIANS_PER_DEGREE;
            BOXES.clear();
            DROPS.clear();
            s.draw(BOXES, DROPS);
            m.push();
            turn(e, delta, m);
            m.scale(0.86f, 0.86f, 0.86f);
            Coat coat = Coat.of("clerk", Hide.CLERK, Clerk.Skin::new, e.getWorld().getTime());
            coat.boxes(BOXES, m, buffers, light, LivingEntityRenderer.getOverlay(e, 0), 0.97f);
            if (!umbra) {
                coat.drops(DROPS, m, buffers, light);
                if (e.deathTime == 0) Metal.draw(m, buffers, Liquid.BRIGHT, 1, o -> {
                    o.spot(s.eyes, 0.5f, 0xFFC94A, 0.45f);
                    o.spot(s.chest, 0.9f + 0.5f * zero, 0xFFC94A, 0.3f + 0.4f * zero * (0.6f + 0.4f * MathHelper.sin(time * 0.45f)));
                    o.spot(s.nib, 0.28f + 0.5f * Math.max(s.wind, s.cut), 0xFFE08A, 0.5f);
                });
            }
            m.pop();
            if (!umbra && e.deathTime == 0) {
                String t = e.text();
                if (!t.equals(TEXT.put(e.getId(), t))) SINCE.put(e.getId(), e.age);
                float since = time - SINCE.getOrDefault(e.getId(), 0), pop = 1 + 0.5f * (float) Math.exp(-since * 0.25f);
                float beat = zero > 0.3f ? 0.75f + 0.25f * MathHelper.sin(time * 0.45f) : 1;
                m.push();
                m.translate(0, e.getHeight() + 1 - 0.35 * Math.max(e.mood(0, delta), e.mood(1, delta)) + 0.04 * MathHelper.sin(time * 0.06f), 0);
                Figures.write(m, buffers, t, 0.62f * pop, zero > 0.3f ? 0xFF6A4A : 0xE89A2A, 0xFFF8E0, beat, time, Math.min(1, since / 7));
                m.pop();
                Figures.drawn++;
            }
            super.render(e, yaw, delta, m, buffers, light);
        }
    }

    static final class OfLimner extends PreyRenderer.Of<Limner> {
        OfLimner(EntityRendererFactory.Context ctx) {
            super(ctx, 0.4f);
        }

        @Override
        public void render(Limner e, float yaw, float delta, MatrixStack m, VertexConsumerProvider buffers, int light) {
            boolean umbra = buffers instanceof Umbra, card = e.state() == Limner.CARD;
            float time = card ? 40 : e.age + delta, wet = e.mood(3, delta);
            Dauber s = new Dauber(time);
            s.seed = Math.floorMod(card ? 7 : e.getId(), 90);
            s.card = card ? 1 : 0;
            s.kind = e.trick();
            s.wind = e.mood(0, delta);
            s.cut = e.mood(1, delta);
            s.paint = e.mood(2, delta);
            s.wet = wet;
            s.stride = card ? 0 : Math.min(1, e.limbAnimator.getSpeed(delta) * 1.7f);
            s.step = e.limbAnimator.getPos(delta) * 0.85f;
            s.yaw = card ? 0 : yaw(e, delta, 65) * (1 - s.paint);
            BOXES.clear();
            DROPS.clear();
            s.draw(BOXES, DROPS);
            m.push();
            turn(e, delta, m);
            if (card) { // пласка подоба: збоку її майже не видно
                m.translate(0, 0.02, 0);
                m.multiply(RotationAxis.POSITIVE_Z.rotation(0.035f * MathHelper.sin((e.age + delta) * 0.11f)));
                m.scale(1, 1, 0.045f);
            }
            int hue = e.hue(), i = 0;
            for (int k = 0; k < Limner.HUES.length; k++) if (Limner.HUES[k] == hue) i = k;
            Dauber.Skin skin = Dauber.skin(i);
            skin.anger = Math.max(s.wind, s.cut);
            skin.tears = wet;
            Coat coat = Coat.of("dauber_" + i, Hide.DAUB, () -> skin, e.getWorld().getTime());
            coat.boxes(BOXES, m, buffers, light, LivingEntityRenderer.getOverlay(e, 0), 0.9f);
            if (!umbra) {
                coat.drops(DROPS, m, buffers, light);
                if (e.deathTime == 0 && !card) Metal.draw(m, buffers, Liquid.BRIGHT, 1, o -> {
                    o.spot(s.tip, 0.5f + 0.5f * Math.max(s.paint, Math.max(s.wind, s.cut)), hue, 0.5f);
                    o.spot(s.can, 0.35f, hue, 0.35f);
                });
            }
            m.pop();
            super.render(e, yaw, delta, m, buffers, light);
        }
    }

    // ---- Двері ----

    static final class OfDoor extends PreyRenderer.Of<PaintedDoor> {
        private static final net.minecraft.client.render.RenderLayer PAINT = net.minecraft.client.render.RenderLayer.getEntityTranslucent(ua.shadowself.ShadowSelf.id("textures/entity/plain.png"));
        private static final float W = 0.44f, H = 1.9f;

        OfDoor(EntityRendererFactory.Context ctx) {
            super(ctx, 0);
        }

        /** Мазок: ламана з нерівними краями. У стулки своя площина, що повертається на завісах. */
        private final class Hand {
            final net.minecraft.client.render.VertexConsumer out;
            final org.joml.Matrix4f at;
            final MatrixStack.Entry entry;
            final int light, seed;
            final float alpha, run, drawn;
            float open;

            Hand(net.minecraft.client.render.VertexConsumer out, MatrixStack m, int light, int seed, float alpha, float run, float drawn) {
                this.out = out;
                entry = m.peek();
                at = entry.getPositionMatrix();
                this.light = light;
                this.seed = seed;
                this.alpha = alpha;
                this.run = run;
                this.drawn = drawn;
            }

            void point(float x, float y, float z, int rgb, float a) {
                if (run > 0) y = Math.max(-0.02f, y - run * run * (0.5f + 1.6f * Hide.hash(Math.round(x * 14), 3, seed)) * (0.4f + y / H)); // тече вниз патьоками
                float px = x, pz = z;
                if (open > 0) { // завіси ліворуч
                    float q = open * 1.75f, d = x + W;
                    px = -W + d * MathHelper.cos(q) + z * MathHelper.sin(q);
                    pz = d * MathHelper.sin(q) + z * MathHelper.cos(q);
                }
                out.vertex(at, px, y, pz).color((int) (255 * MathHelper.clamp(a * alpha, 0, 1)) << 24 | rgb).texture(0.5f, 0.5f).overlay(net.minecraft.client.render.OverlayTexture.DEFAULT_UV).light(light).normal(entry, 0, 0, 1);
            }

            void quad(float x0, float y0, float x1, float y1, float z, int low, int high, float a) {
                int n = run > 0 ? 9 : 1;
                for (int i = 0; i < n; i++) {
                    float u = MathHelper.lerp(i / (float) n, x0, x1), v = MathHelper.lerp((i + 1f) / n, x0, x1);
                    point(u, y0, z, low, a);
                    point(v, y0, z, low, a);
                    point(v, y1, z, high, a);
                    point(u, y1, z, high, a);
                }
            }

            /** Від p до q пензлем завширшки w; part - з якої миті малювання. */
            void line(float x0, float y0, float x1, float y1, float w, float z, int rgb, float from, float to) {
                float seen = MathHelper.clamp((drawn - from) / (to - from), 0, 1);
                if (seen <= 0) return;
                float dx = x1 - x0, dy = y1 - y0, l = MathHelper.sqrt(dx * dx + dy * dy) + 1e-4f, nx = -dy / l, ny = dx / l;
                int n = Math.max(2, Math.round(l / 0.09f));
                float pa = 0, pb = 0, px = 0, py = 0;
                for (int i = 0; i <= n; i++) {
                    float t = Math.min(seen, i / (float) n), a = w * (0.42f + 0.22f * Hide.hash(i, Math.round(x0 * 90 + y0 * 30), seed)), b = w * (0.42f + 0.22f * Hide.hash(i, Math.round(x1 * 70 + y1 * 40), seed + 4)), off = 0.012f * (Hide.hash(i / 2, Math.round(y0 * 50), seed + 9) - 0.5f);
                    float x = x0 + dx * t + nx * off, y = y0 + dy * t + ny * off;
                    if (i > 0) {
                        point(px - nx * pb, py - ny * pb, z, rgb, 0.96f);
                        point(x - nx * b, y - ny * b, z, rgb, 0.96f);
                        point(x + nx * a, y + ny * a, z, rgb, 0.96f);
                        point(px + nx * pa, py + ny * pa, z, rgb, 0.96f);
                    }
                    pa = a;
                    pb = b;
                    px = x;
                    py = y;
                    if (t >= seen) break;
                }
            }
        }

        @Override
        public boolean shouldRender(PaintedDoor e, net.minecraft.client.render.Frustum frustum, double x, double y, double z) {
            return e.squaredDistanceTo(x, y, z) < 64 * 64;
        }

        @Override
        public void render(PaintedDoor e, float yaw, float delta, MatrixStack m, VertexConsumerProvider buffers, int light) {
            if (buffers instanceof Umbra) return;
            doors++;
            float open = MathHelper.lerp(delta, e.lastOpen, e.open), wet = e.wet() == 0 ? 0 : Math.min(1, (e.wet() + delta) / 24), drawn = MathHelper.lerp(delta, e.lastDrawn, e.drawn), time = e.age + delta;
            int seed = e.getId() % 500, hue = e.hue(), dark = Brush.mixed(hue, 0x140C2C, 0.72f), mid = Brush.mixed(hue, 0x140C2C, 0.5f), pale = Brush.mixed(hue, 0xFFFFFF, 0.45f);
            light = Math.max(light & 0xFFFF, 0x70) | light & 0xFFFF0000;
            m.push();
            m.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(-e.getYaw()));
            m.translate(0, 0, -0.018);
            Hand h = new Hand(buffers.getBuffer(PAINT), m, light, seed, 1 - wet * wet, wet, drawn);
            float fill = MathHelper.clamp((drawn - 0.25f) / 0.5f, 0, 1);
            if (open > 0.02f) { // за ними ніч
                h.quad(-W, 0.02f, W, H, 0.001f, 0x0A0A2A, 0x04030F, 1);
            }
            // Одвірок
            h.line(-W - 0.03f, 0.0f, -W - 0.02f, H + 0.05f, 0.1f, 0.003f, pale, 0, 0.35f);
            h.line(-W - 0.06f, H + 0.04f, W + 0.06f, H + 0.05f, 0.1f, 0.0035f, pale, 0.3f, 0.5f);
            h.line(W + 0.03f, H + 0.05f, W + 0.02f, 0.0f, 0.1f, 0.003f, pale, 0.45f, 0.8f);
            h.line(-0.16f, H + 0.13f, 0, H + 0.2f, 0.05f, 0.003f, hue, 0.8f, 0.9f); // дашок
            h.line(0, H + 0.2f, 0.17f, H + 0.12f, 0.05f, 0.003f, hue, 0.9f, 1);
            h.open = open;
            float z = 0.006f;
            h.quad(-W, 0.02f, W, 0.02f + (H - 0.02f) * fill, z, dark, mid, 0.97f);
            if (open > 0.02f) h.quad(-W, 0.02f, W, H, z - 0.003f, dark, dark, 1);
            for (int i = 0; i < 5; i++) { // дошки: видно, куди водили пензлем
                float x = -W + 0.09f + i * 0.175f;
                h.line(x, 0.06f, x + 0.01f, H - 0.05f, 0.045f, z + 0.001f, Brush.mixed(mid, hue, 0.25f + 0.2f * (i % 2)), 0.3f + 0.1f * i, 0.45f + 0.1f * i);
            }
            float[][] panels = {{-0.32f, 1.08f, 0.32f, 1.74f}, {-0.32f, 0.2f, 0.32f, 0.9f}};
            for (float[] p : panels) {
                h.line(p[0], p[1], p[0], p[3], 0.045f, z + 0.002f, hue, 0.6f, 0.75f);
                h.line(p[0], p[3], p[2], p[3], 0.045f, z + 0.002f, hue, 0.7f, 0.8f);
                h.line(p[2], p[3], p[2], p[1], 0.045f, z + 0.002f, hue, 0.75f, 0.88f);
                h.line(p[2], p[1], p[0], p[1], 0.045f, z + 0.002f, hue, 0.85f, 0.95f);
            }
            if (drawn > 0.9f) {
                h.line(0.27f, 0.94f, 0.36f, 1.03f, 0.1f, z + 0.003f, 0xFFD06A, 0.9f, 1); // клямка
                h.line(0.36f, 0.94f, 0.27f, 1.03f, 0.1f, z + 0.003f, 0xFFD06A, 0.9f, 1);
                if (e.linked()) { // хто має пару, на тому намальовано око
                    h.line(-0.18f, 1.4f, 0, 1.52f, 0.05f, z + 0.003f, pale, 0.9f, 1);
                    h.line(0, 1.52f, 0.18f, 1.4f, 0.05f, z + 0.003f, pale, 0.9f, 1);
                    h.line(0.18f, 1.4f, 0, 1.3f, 0.05f, z + 0.003f, pale, 0.9f, 1);
                    h.line(0, 1.3f, -0.18f, 1.4f, 0.05f, z + 0.003f, pale, 0.9f, 1);
                    h.line(-0.03f, 1.41f, 0.03f, 1.41f, 0.11f, z + 0.004f, 0xFFF6DA, 0.9f, 1);
                }
            }
            if (open > 0.05f) Metal.draw(m, buffers, Liquid.BRIGHT, 1, o -> {
                for (int i = 0; i < 18; i++) { // зорі по той бік
                    float x = (Hide.hash(i, 1, seed) - 0.5f) * 1.6f * W, y = 0.15f + 1.6f * Hide.hash(i, 2, seed);
                    o.spot(new float[]{x, y, 0.006f}, 0.05f + 0.07f * Hide.hash(i, 3, seed), i % 4 == 0 ? hue : 0xFFFFFF, open * (0.5f + 0.5f * MathHelper.sin(time * 0.12f + i * 2)));
                }
                o.spot(new float[]{0, 0.95f, 0.1f}, 2.2f, hue, 0.35f * open);
            });
            if (e.linked() && wet == 0) Metal.draw(m, buffers, Liquid.BRIGHT, 1, o -> o.spot(new float[]{0, 1.41f, 0.05f}, 0.5f, hue, (1 - open) * (0.18f + 0.1f * MathHelper.sin(time * 0.08f + seed))));
            m.pop();
            super.render(e, yaw, delta, m, buffers, light);
        }
    }
}
