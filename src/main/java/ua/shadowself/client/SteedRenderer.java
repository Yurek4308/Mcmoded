package ua.shadowself.client;

import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.EntityRenderer;
import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.client.render.entity.LivingEntityRenderer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;
import net.minecraft.util.math.Vec3d;
import org.joml.Vector3f;
import ua.shadowself.ShadowSteed;

/** Скакун у грі: коробки ванільного коня, рідина, що з них стікає, і світло; здіймається з калюжі й тане назад у неї. */
public class SteedRenderer extends EntityRenderer<ShadowSteed> {
    private static final Steed.Cast BOXES = new Steed.Cast();
    private static final Steed.Ink INK = new Steed.Ink();
    private static final Steed.Drops DROPS = new Steed.Drops();

    public SteedRenderer(EntityRendererFactory.Context ctx) {
        super(ctx);
    }

    @Override
    public Identifier getTexture(ShadowSteed entity) {
        return ShadowEntityRenderer.SILHOUETTE;
    }

    @Override
    public void render(ShadowSteed e, float yaw, float delta, MatrixStack m, VertexConsumerProvider buffers, int light) {
        SteedLife life = SteedLife.of(e.getId());
        Steed.Pose p = life.pose(delta);
        float grown = e.grown(delta), melt = life.melt(delta), gone = melt * melt * (3 - 2 * melt);
        Steed s = new Steed(p);
        Vec3d shift = e.shift(delta);
        int color = SteedLife.color(p.stage);
        m.push();
        m.translate(shift.x, shift.y, shift.z);
        m.multiply(SteedLife.turn(e, delta));
        // Калюжа, з якої він виріс, іде під копитами
        float pool = ShadowSteed.SIZE * (1 - p.air) * (0.55f + 0.35f * (1 - Math.min(1, p.speed * 2.5f)) + 1.1f * (1 - grown) + 0.8f * gone) * Math.min(1, (e.age + delta) / 5);
        if (pool > 0.05f) Liquid.draw(m, buffers, light, p.time, 0.5f, color, 1, q -> {
            q.puddle(0, 0.018f, 0, pool, 0.95f);
            if (grown < 1) q.tendrils(0, 0, 0, 1.15f, 1.9f, 9, 2.6f, 0.07f, MathHelper.sin(grown * MathHelper.PI));
        });
        m.multiply(RotationAxis.POSITIVE_Z.rotation(-p.lean * 0.55f));
        m.scale(ShadowSteed.SIZE, ShadowSteed.SIZE, ShadowSteed.SIZE);
        float sink = (1 - grown) * 2.25f + gone * 2.3f, melted = 0.8f * gone;
        BOXES.clear();
        INK.clear();
        DROPS.clear();
        s.draw(BOXES, INK, DROPS, life.local(life.mane, s.maneRest(), e, delta), life.local(life.tail, s.tailRest(), e, delta));
        s.reins(BOXES, e.hasPassengers());
        Steed.melt(BOXES, INK, DROPS, sink, melted);
        SteedCoat coat = SteedCoat.of(p.stage, e.getWorld().getTime());
        // Удар серця: жилки спалахують і пригасають, на чвалі частіше
        float pulse = 0.72f + 0.14f * MathHelper.sin(p.time * (0.09f + 0.16f * Math.min(1, p.speed))) + 0.2f * p.rush + 0.2f * p.land;
        coat.boxes(BOXES, m, buffers, light, LivingEntityRenderer.getOverlay(e, 0), Math.min(1, pulse) * (1 - 0.5f * gone));
        Metal.skin(INK, m, buffers, light, 0.55f);
        coat.drops(DROPS, m, buffers, light);
        Metal.draw(m, buffers, light, 1 - gone, o -> {
            Forge.Out to = sink > 0 || melted > 0 ? new Steed.Thaw(o, sink, melted) : o;
            s.ice(to);
            s.halo(to);
        });
        float bow = p.rush;
        if (bow > 0.02f) Liquid.draw(m, buffers, light, p.time, 1.1f * bow, color, 1, q -> { // грудьми розтинає повітря, і воно збігає з боків струменями
            for (int j = 0; j < 12; j++) {
                int k = j % 2 == 0 ? 1 : -1, row = j / 2, bits = 12;
                Vector3f[] line = new Vector3f[bits];
                float[] r = new float[bits];
                float y = 0.5f + 0.21f * row, late = MathHelper.fractionalPart(p.time * 0.11f + j * 0.37f);
                for (int i = 0; i < bits; i++) {
                    float u = i / (bits - 1f), w = u * 6 - p.time * 0.9f + j * 1.7f, open = 0.07f + 0.62f * (float) Math.sqrt(u) + 0.16f * u;
                    line[i] = new Vector3f(k * (open + 0.05f * u * MathHelper.sin(w)), y - 0.18f * u * (row - 1.5f) * 0.4f + 0.05f * u * MathHelper.cos(w), 1.66f - 0.3f * Math.abs(row - 2.4f) * 0.4f - 2.6f * u * bow);
                    float flow = 1 - Math.min(1, Math.abs(u - late) * 2.6f);
                    r[i] = 0.034f * bow * MathHelper.sin(MathHelper.PI * Math.min(1, u * 1.02f + 0.02f)) * (0.45f + 0.9f * flow) + 0.002f;
                }
                q.tube(line, r, 5, 0.95f, 0.35f, 0.16f);
            }
        });
        m.pop();
    }
}
