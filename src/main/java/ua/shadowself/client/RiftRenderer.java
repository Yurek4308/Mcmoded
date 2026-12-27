package ua.shadowself.client;

import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.EntityRenderer;
import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;
import net.minecraft.util.math.Vec3d;
import org.joml.Vector3f;
import ua.shadowself.RiftEntity;

/** Розлом: рвана рана в повітрі. Усередині - шари темряви із зорями, краї світяться, уламки світу висять довкола. */
public class RiftRenderer extends EntityRenderer<RiftEntity> {
    private static final int N = 26;
    private static final int GLOW = 0x1FE0A8, EDGE = 0x8CFFE0, CORE = 0xE8FFF8;

    public RiftRenderer(EntityRendererFactory.Context ctx) {
        super(ctx);
    }

    @Override
    public Identifier getTexture(RiftEntity entity) {
        return ShadowEntityRenderer.SILHOUETTE;
    }

    private static float sin(float a) {
        return MathHelper.sin(a);
    }

    private static float ease(float t) {
        t = MathHelper.clamp(t, 0, 1);
        return t * t * (3 - 2 * t);
    }

    /** Точка краю: side -1 або 1, t від низу до верху. */
    private static float[] rim(int side, float t, float open, float shrink, float time, float depth) {
        int i = Math.round(t * N);
        float jag = i == 0 || i == N ? 0 : 0.13f * sin(i * 2.7f + side * 1.3f) + 0.09f * sin(i * 5.3f + side * 4);
        float wide = 0.72f * (float) Math.pow(Math.max(0, sin(t * MathHelper.PI)), 0.75) * (1 + jag * 1.6f) * (1 + 0.05f * sin(time * 0.11f + i * 0.8f));
        float bend = 0.16f * sin(t * 4.2f + 0.6f) + 0.05f * sin(time * 0.05f + t * 6);
        return new float[]{(bend + side * wide * open) * shrink, 1.75f + (t - 0.5f) * 3.3f * (0.25f + 0.75f * Math.min(1, open * 1.6f)) * shrink, depth};
    }

    @Override
    public void render(RiftEntity e, float yaw, float tickDelta, MatrixStack matrices, VertexConsumerProvider buffers, int light) {
        float age = e.age + tickDelta, time = age, beat = 0.85f + 0.15f * sin(time * 0.17f);
        float shut = e.isClosing() ? ease((e.closing + tickDelta) / RiftEntity.CLOSE) : 0, born = ease(age / 34), pulse = Math.max(0, 1 - (e.pulse + tickDelta) / 24f);
        float open = born * (1 - shut) * (0.72f + (e.wave() > 0 ? 0.28f : 0)) + 0.25f * pulse + 0.35f * sin(shut * MathHelper.PI) * (shut < 0.4f ? 1 : 0);
        if (open < 0.004f) return;
        // Глибокий розлом синіший, і краї в нього золоті
        boolean deep = e.isDeep();
        int glow = deep ? 0x2A78E0 : GLOW, edge = deep ? 0x8FE9FF : EDGE, core = deep ? 0xFFE9A6 : CORE, hue = deep ? LordRenderer.COLOR : ShadeRenderer.TEAL;
        // Завжди розвернутий до ока, але стоїть сторчма
        Vec3d cam = dispatcher.camera.getPos(), at = e.getLerpedPos(tickDelta);
        float face = (float) Math.atan2(cam.x - at.x, cam.z - at.z);
        Pools.draw(e, matrices, buffers, light, hue, 0.9f, 0.02f, Math.min(1, open * 1.5f) * (1 + 0.25f * pulse), Pools.RIFT, tickDelta);
        Liquid.draw(matrices, buffers, light, time, 0.9f, hue, 1, q -> {
            q.tendrils(0, 0.02f, 0, 1.5f, 1.5f + pulse, 7, 2.2f, 0.07f, Math.min(1, open * 1.4f));
        });
        matrices.push();
        matrices.multiply(RotationAxis.POSITIVE_Y.rotation(face));
        if (deep) matrices.scale(1.3f, 1.25f, 1.3f);
        Metal.draw(matrices, buffers, Liquid.BRIGHT, 1, o -> {
            for (int layer = 0; layer < 4; layer++) { // шари темряви, що йдуть углиб
                float shrink = 1 - layer * 0.17f, depth = 0.04f + layer * 0.012f, wide = open * (1 - 0.12f * layer);
                int color = new int[]{0x0B3B36, 0x06211F, 0x031110, 0x010606}[layer];
                float[] pl = null, pr = null;
                for (int i = 0; i <= N; i++) {
                    float t = i / (float) N;
                    float[] l = rim(-1, t, wide, shrink, time, depth), r = rim(1, t, wide, shrink, time, depth);
                    l[1] += 1.75f * (1 - shrink);
                    r[1] += 1.75f * (1 - shrink);
                    if (pl != null) {
                        o.face(pl, pr, r, l, color, 1);
                        if (layer == 0) {
                            for (float[][] s : new float[][][]{{pl, l}, {pr, r}}) {
                                o.beam(s[0], s[1], 0.62f + 0.5f * pulse, glow, 0.75f * beat);
                                o.beam(s[0], s[1], 0.13f, edge, 1);
                                o.beam(s[0], s[1], 0.05f, core, 1);
                            }
                        } else {
                            o.beam(pl, l, 0.07f, glow, 0.5f - 0.1f * layer);
                            o.beam(pr, r, 0.07f, glow, 0.5f - 0.1f * layer);
                        }
                    }
                    pl = l;
                    pr = r;
                }
            }
            for (int i = 0; i < 16; i++) { // зорі по той бік
                float t = 0.14f + 0.72f * (i * 0.618f % 1), k = (i * 0.755f % 1) * 2 - 1, wink = 0.5f + 0.5f * sin(time * 0.13f + i * 2.2f);
                float[] a = rim(-1, t, open * 0.7f, 0.82f, time, 0), b = rim(1, t, open * 0.7f, 0.82f, time, 0);
                float x = MathHelper.lerp(0.5f + 0.5f * k, a[0], b[0]);
                o.spot(new float[]{x, a[1] + 0.3f, 0.09f}, 0.1f + 0.05f * wink, i % 3 == 0 ? core : edge, wink);
            }
            for (int i = 0; i < 9; i++) { // тріщини б'ють із країв
                float seed = i * 3.7f + (int) (time / 7 + i * 0.4f) * 1.9f, t = 0.1f + 0.8f * Math.abs(sin(seed * 1.3f)), flash = 1 - (time / 7 + i * 0.4f) % 1;
                int side = i % 2 == 0 ? 1 : -1;
                float[] p = rim(side, t, open, 1, time, 0.05f);
                float dx = side * (0.18f + 0.12f * sin(seed)), dy = 0.2f * sin(seed * 2.1f);
                for (int j = 0; j < 4; j++) {
                    float[] q = {p[0] + dx * (0.7f + 0.6f * sin(seed + j * 2)), p[1] + dy + 0.16f * sin(seed * 1.7f + j * 3), 0.05f + 0.1f * sin(seed + j)};
                    o.beam(p, q, 0.11f * (1 - j * 0.2f) * flash, edge, flash * Math.min(1, open * 2));
                    p = q;
                }
            }
            for (int i = 0; i < 14; i++) { // уламки світу повільно обертаються навколо
                float a = i * 2.4f + time * 0.012f * (i % 2 == 0 ? 1 : -1), r = (1.15f + 0.6f * Math.abs(sin(i * 5.1f))) * (0.4f + 0.6f * Math.min(1, open * 1.3f)) + pulse * 0.6f, y = 0.35f + 2.9f * (i * 0.618f % 1) + 0.12f * sin(time * 0.05f + i);
                float size = 0.07f + 0.08f * Math.abs(sin(i * 3.3f)), tw = time * 0.03f + i, cx = MathHelper.cos(a) * r, cz = sin(a) * r * 0.7f, c = MathHelper.cos(tw) * size, s = sin(tw) * size;
                float[] top = {cx, y + size * 1.7f, cz}, low = {cx, y - size * 1.5f, cz}, p = {cx + c, y, cz + s}, q = {cx - c, y + size * 0.3f, cz - s}, u = {cx - s, y, cz + c}, w = {cx + s, y, cz - c};
                float[][] ring = {p, u, q, w};
                for (int j = 0; j < 4; j++) {
                    o.face(ring[j], ring[(j + 1) % 4], top, top, j % 2 == 0 ? 0x12403C : 0x0A2624, 0.1f);
                    o.face(ring[j], ring[(j + 1) % 4], low, low, j % 2 == 0 ? 0x0A2624 : 0x12403C, 0.1f);
                }
                o.beam(p, top, 0.05f, edge, 0.7f);
                o.beam(q, low, 0.05f, edge, 0.7f);
            }
            for (int i = 0; i < 18; i++) { // пил зтягується всередину
                float t = (time * 0.011f + i * 0.137f) % 1, a = i * 2.4f + t * 5, r = (1 - t) * 2.6f + 0.15f;
                o.spot(new float[]{MathHelper.cos(a) * r, 1.75f + sin(a * 0.7f + i) * 1.3f * (1 - t), sin(a) * r * 0.8f}, 0.1f * t + 0.03f, edge, t * Math.min(1, open * 1.5f));
            }
            o.spot(new float[]{0, 1.75f, 0.1f}, 4.6f * open, glow, 0.32f * beat + 0.5f * pulse);
        });
        matrices.pop();
    }
}
