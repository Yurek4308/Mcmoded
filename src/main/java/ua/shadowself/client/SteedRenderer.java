package ua.shadowself.client;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.EntityRenderer;
import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.resource.Resource;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;
import net.minecraft.util.math.Vec3d;
import org.joml.Vector3f;
import ua.shadowself.ShadowSelf;
import ua.shadowself.ShadowSteed;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;

/** Скакун у грі: тіло, обладунок, грива й світло; здіймається з калюжі й тане назад у неї. */
public class SteedRenderer extends EntityRenderer<ShadowSteed> {
    private static SteedMesh mesh;
    private static final Steed.Cast CAST = new Steed.Cast();

    public SteedRenderer(EntityRendererFactory.Context ctx) {
        super(ctx);
        mesh = null; // ресурси могли змінитися
    }

    private static SteedMesh mesh() {
        if (mesh == null) {
            try {
                Resource r = MinecraftClient.getInstance().getResourceManager().getResourceOrThrow(ShadowSelf.id("steed.bin"));
                try (InputStream in = r.getInputStream()) {
                    mesh = SteedMesh.read(in);
                }
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        }
        return mesh;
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
        m.translate(0, (grown - 1) * 2.25f - gone * 0.25f, 0);
        if (gone > 0) m.scale(1 + 0.55f * gone, Math.max(0.02f, 1 - gone), 1 + 0.35f * gone);
        SteedMesh mesh = mesh();
        CAST.clear();
        s.body(mesh, CAST);
        Metal.skin(CAST, m, buffers, light, 0.85f);
        float bow = life.rush(delta);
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
        CAST.clear();
        float[][][] mane = life.local(life.mane, s.maneRest(), e, delta), tail = life.local(life.tail, s.tailRest(), e, delta);
        Metal.draw(m, buffers, light, 1 - gone, o -> {
            s.plates(mesh, CAST, o);
            s.feathers(CAST, o);
            s.lines(mesh, o);
            s.face(o);
            s.crown(o);
        });
        s.hair(CAST, mane, false);
        s.hair(CAST, tail, true);
        s.reins(CAST, e.hasPassengers());
        Metal.skin(CAST, m, buffers, light, 0.7f);
        m.pop();
    }
}
