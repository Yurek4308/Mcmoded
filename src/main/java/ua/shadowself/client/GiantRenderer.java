package ua.shadowself.client;

import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.client.render.entity.LivingEntityRenderer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;
import ua.shadowself.Boulder;
import ua.shadowself.Sightless;

/** Сліпий у грі: з настрою сутності складає позу. */
final class GiantRenderer extends PreyRenderer.Of<Sightless> {
    private static final Brush.Cast BOXES = new Brush.Cast();
    private static final Brush.Drops DROPS = new Brush.Drops();
    static final float SIZE = 1.12f;
    /** Скільки разів намальовано: для перевірки. */
    static int drawn;
    private static Giant.Skin skin;

    GiantRenderer(EntityRendererFactory.Context ctx) {
        super(ctx, 1.15f);
    }

    private static float ease(float t) {
        t = MathHelper.clamp(t, 0, 1);
        return t * t * (3 - 2 * t);
    }

    static Coat coat(long time, float hear) {
        if (skin != null) skin.hear = hear;
        return Coat.of("sightless", Hide.BLIND, () -> skin = new Giant.Skin(), time);
    }

    @Override
    public void render(Sightless e, float yaw, float delta, MatrixStack m, VertexConsumerProvider buffers, int light) {
        float time = e.age + delta, body = MathHelper.lerpAngleDegrees(delta, e.prevBodyYaw, e.bodyYaw), gone = e.deathTime > 0 ? Math.min(1, (e.deathTime + delta) / 19) : 0;
        Giant g = new Giant(time);
        g.seed = e.getId() % 100;
        g.sit = ease(e.mood(0, delta));
        g.left = e.mood(1, delta);
        g.right = e.mood(2, delta);
        g.hear = e.mood(3, delta);
        g.run = e.mood(4, delta);
        g.grope = ease(e.mood(5, delta));
        g.deaf = ease(e.mood(6, delta));
        g.hold = ease(e.mood(7, delta));
        g.gape = Math.max(e.mood(8, delta), gone);
        g.flat = 0.8f * e.mood(9, delta);
        g.yaw = -e.mood(10, delta) * MathHelper.RADIANS_PER_DEGREE;
        g.step = e.limbAnimator.getPos(delta) * 0.42f;
        g.stride = Math.min(1, e.limbAnimator.getSpeed(delta) * 1.7f);
        Sightless.Trick t = e.trick();
        float left = e.windup() - delta, since = e.since + delta;
        boolean warn = e.windup() > 0;
        if (t == Sightless.Trick.SLAM || t == Sightless.Trick.PELT || t == Sightless.Trick.RAKE) {
            g.rear = warn ? ease((t.warn - left) / (t.warn * 0.65f)) : since < 30 ? 1 - ease((since - 18) / 10) : 0;
            g.slam = warn ? ease((2.2f - left) / 2.2f) : since < 30 ? 1 - ease((since - 16) / 12) : 0;
        } else if (t == Sightless.Trick.SWEEP && (warn || since < 22)) {
            g.swing = warn ? ease((t.warn - left) / 6) : 1 - ease((since - 12) / 10);
            g.sweep = warn ? -1 : -1 + 2 * ease(since / 6);
        } else if (t == Sightless.Trick.GRAB && (warn || since < 12) && e.stage() != Sightless.HOLDS) {
            g.swing = warn ? ease((t.warn - left) / 7) : 1 - ease((since - 4) / 8);
            g.sweep = warn ? -0.75f : -0.75f + 0.75f * ease(since / 3);
        } else if (t == Sightless.Trick.ROCK && (warn || since < 20)) {
            // Спершу нахиляється видерти брилу, тоді заносить її над головою
            float have = warn ? ease((t.warn - left - 9) / 11) : 1;
            g.grope = warn ? Math.max(g.grope, ease((t.warn - left) / 6) * (1 - have)) : 0;
            g.rear = have * (warn ? 1 : 1 - ease(since / 14));
            g.slam = warn ? 0 : 0.7f * ease(since / 3) * (1 - ease((since - 5) / 12));
        }
        BOXES.clear();
        DROPS.clear();
        g.draw(BOXES, DROPS);
        drawn++;
        float k = SIZE * e.getScale();
        m.push();
        m.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(-body));
        m.scale(k * (1 + 0.5f * gone), k * (1 - gone * gone), k * (1 + 0.5f * gone)); // падає й розтікається
        Coat coat = coat(e.getWorld().getTime(), g.hear);
        coat.boxes(BOXES, m, buffers, light, LivingEntityRenderer.getOverlay(e, 0), 0.55f + 0.45f * g.hear);
        coat.drops(DROPS, m, buffers, light);
        if (t == Sightless.Trick.ROCK && warn && left < 17) { // брила вже в руках
            float up = ease((17 - left) / 9);
            BOXES.clear();
            new Rock(time).draw(BOXES);
            m.push();
            m.translate(0, MathHelper.lerp(up, 0.5f, 3.95f), MathHelper.lerp(up, 1.7f, 0.5f));
            coat.boxes(BOXES, m, buffers, light, OverlayTexture.DEFAULT_UV, 0.4f);
            m.pop();
        }
        m.pop();
        super.render(e, yaw, delta, m, buffers, light);
    }

    /** Кілька злиплих каменів. */
    static final class Rock extends Brush {
        Rock(float time) {
            super(Hide.FUR[Hide.BLIND], Hide.LIGHT[Hide.BLIND], Hide.STEEL[Hide.BLIND], Giant.Skin.SLAB);
            this.time = time;
        }

        void draw(Cast cast) {
            c = cast;
            slab(place(0, 0, 0, 0.2f, 0.3f, 0.1f), -5, -5, -5, 5, 4, 5, 3);
            slab(place(0.12f, 0.1f, -0.1f, 0.7f, 0.5f, 0.2f), -4, -4, -4, 4, 4, 4, 5);
            slab(place(-0.14f, -0.08f, 0.12f, -0.5f, 0.2f, 0.9f), -4, -3, -4, 3, 4, 4, 8);
            slab(place(0, 0.22f, 0.08f, 0.1f, 0.9f, -0.4f), -3, -2, -3, 3, 3, 3, 12);
        }
    }

    static final class OfRock extends PreyRenderer.Of<Boulder> {
        OfRock(EntityRendererFactory.Context ctx) {
            super(ctx, 0.5f);
        }

        @Override
        public void render(Boulder e, float yaw, float delta, MatrixStack m, VertexConsumerProvider buffers, int light) {
            float time = e.age + delta;
            BOXES.clear();
            new Rock(time).draw(BOXES);
            m.push();
            m.translate(0, 0.45f, 0);
            m.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(-e.getYaw()));
            m.multiply(RotationAxis.POSITIVE_X.rotationDegrees(time * 17));
            m.scale(SIZE, SIZE, SIZE);
            coat(e.getWorld().getTime(), 0).boxes(BOXES, m, buffers, light, OverlayTexture.DEFAULT_UV, 0.4f);
            m.pop();
        }
    }
}
