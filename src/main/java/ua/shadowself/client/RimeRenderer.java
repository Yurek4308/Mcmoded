package ua.shadowself.client;

import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.client.render.entity.LivingEntityRenderer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import ua.shadowself.Ice;
import ua.shadowself.Rime;

/** Підлідник: тіло йде тим шляхом, яким пропливла голова, а поки воно під кригою, на її поверхні лежить велика темна тінь. */
final class RimeRenderer extends PreyRenderer.Of<Rime> {
    private static final Brush.Cast BOXES = new Brush.Cast();
    private static final Brush.Drops DROPS = new Brush.Drops();
    private static final float UP = 0.45f;

    RimeRenderer(EntityRendererFactory.Context ctx) {
        super(ctx, 0);
    }

    @Override
    public boolean shouldRender(Rime e, net.minecraft.client.render.Frustum frustum, double x, double y, double z) {
        return true;
    }

    @Override
    protected int getBlockLight(Rime e, BlockPos pos) {
        return Math.max(7, super.getBlockLight(e, pos));
    }

    @Override
    protected int getSkyLight(Rime e, BlockPos pos) {
        return Math.max(e.exposed() ? 9 : 4, super.getSkyLight(e, pos));
    }

    @Override
    public void render(Rime e, float yaw, float delta, MatrixStack m, VertexConsumerProvider buffers, int light) {
        Vec3d now = e.getLerpedPos(delta);
        int n = e.trail.size();
        float[][] p = new float[n + 2][];
        float[] far = new float[n + 2];
        Vec3d last = now;
        p[0] = new float[]{0, UP, 0};
        int c = 1;
        for (int i = 0; i < n; i++) {
            Vec3d at = e.trail.get(i);
            double d = at.distanceTo(last);
            if (d < 1e-4) continue;
            far[c] = far[c - 1] + (float) d;
            p[c++] = new float[]{(float) (at.x - now.x), (float) (at.y - now.y) + UP, (float) (at.z - now.z)};
            last = at;
        }
        int count = c;
        float head = MathHelper.lerpAngleDegrees(delta, e.prevYaw, e.getYaw()) * MathHelper.RADIANS_PER_DEGREE, tilt = MathHelper.lerp(delta, e.prevPitch, e.getPitch()) * MathHelper.RADIANS_PER_DEGREE, flat = MathHelper.cos(tilt);
        float time = e.age + delta, dim = MathHelper.lerp(delta, e.lastDim, e.dim);
        Pike.Spine spine = s -> {
            int i = 1;
            while (i < count && far[i] < s) i++;
            float[] r;
            if (i >= count) {
                float[] a = p[count - 1];
                float over = s - far[count - 1];
                r = new float[]{a[0] + MathHelper.sin(head) * flat * over, a[1] + MathHelper.sin(tilt) * over, a[2] - MathHelper.cos(head) * flat * over};
            } else {
                float k = (s - far[i - 1]) / Math.max(1e-5f, far[i] - far[i - 1]);
                float[] a = p[i - 1], b = p[i];
                r = new float[]{a[0] + (b[0] - a[0]) * k, a[1] + (b[1] - a[1]) * k, a[2] + (b[2] - a[2]) * k};
            }
            if (dim > 0.02f) { // лежить на кризі й б'ється: хвиля йде всім тілом
                float w = 0.34f * dim * MathHelper.sin(time * 0.5f - s * 1.1f) * Math.min(1, s * 0.5f);
                r[0] += MathHelper.cos(head) * w;
                r[2] += MathHelper.sin(head) * w;
                r[1] += 0.12f * dim * Math.max(0, MathHelper.sin(time * 0.5f - s * 0.9f));
            }
            return r;
        };
        float gone = e.deathTime > 0 ? Math.min(1, (e.deathTime + delta) / 19) : 0;
        boolean umbra = buffers instanceof Umbra;
        Pike b = new Pike(spine, time);
        b.gape = MathHelper.lerp(delta, e.lastGape, e.gape);
        b.dim = dim;
        b.fin = MathHelper.lerp(delta, e.lastFin, e.fin);
        b.wet = e.exposed() ? 1 : 0;
        b.yaw = -head;
        b.pitch = tilt;
        BOXES.clear();
        DROPS.clear();
        b.draw(BOXES, DROPS);
        m.push();
        m.scale(1 + 0.3f * gone, 1 - 0.95f * gone, 1 + 0.3f * gone);
        Coat coat = Coat.of("rime", Hide.RIME, Pike.Skin::new, e.getWorld().getTime());
        coat.boxes(BOXES, m, buffers, light, LivingEntityRenderer.getOverlay(e, 0), 0.97f);
        if (!umbra) coat.drops(DROPS, m, buffers, light);
        m.pop();
        if (!umbra && gone == 0) {
            Metal.draw(m, buffers, Liquid.BRIGHT, 1, o -> {
                float hot = Math.max(0, b.gape - 0.3f) / 0.7f;
                o.spot(b.eyeA, 0.55f, Rime.HUE, 0.6f);
                o.spot(b.eyeB, 0.55f, Rime.HUE, 0.6f);
                if (hot > 0.02f) {
                    o.spot(b.mouth, 1.9f, 0x3FA8E8, 0.5f * hot);
                    o.spot(b.mouth, 0.6f, 0xE8FAFF, 0.7f * hot);
                }
            });
            if (!e.isAiDisabled()) shade(e, now, spine, time, m, buffers, light);
        }
        super.render(e, yaw, delta, m, buffers, light);
    }

    /** Тінь на кризі над тим, хто під нею: широка спереду, гостра до хвоста, і хвіст ходить. */
    private static void shade(Rime e, Vec3d now, Pike.Spine spine, float time, MatrixStack m, VertexConsumerProvider buffers, int light) {
        World w = e.getWorld();
        BlockPos.Mutable at = new BlockPos.Mutable();
        int rows = 18;
        float[][] line = new float[rows + 1][];
        float[] show = new float[rows + 1];
        boolean any = false;
        float long1 = (float) Rime.LONG + 0.6f;
        for (int i = 0; i <= rows; i++) {
            float s = -0.9f + (long1 + 0.9f) * i / rows;
            float[] q = spine.at(Math.max(0, s));
            if (s < 0) { // перед самою головою
                float[] q1 = spine.at(0.4f);
                q = new float[]{q[0] + (q[0] - q1[0]) * -s * 2.5f, q[1], q[2] + (q[2] - q1[2]) * -s * 2.5f};
            }
            double x = now.x + q[0], z = now.z + q[2], top = Ice.top(w, at, x, z, now.y + q[1] + 1);
            boolean under = !Double.isNaN(top) && now.y + q[1] < top - 0.35 && !Ice.hole(w, at, x, z, top);
            line[i] = new float[]{q[0], under ? (float) (top - now.y) + 0.022f : q[1], q[2]};
            show[i] = under ? MathHelper.clamp(1.25f - 0.16f * (float) (top - now.y - q[1]), 0.25f, 1) : 0;
            any |= under;
        }
        if (!any) return;
        Liquid.draw(m, buffers, light, time, 0.12f, Rime.HUE, 1, o -> o.sheet(rows, 8, 2, 3, 0.02f, (s, t, out) -> {
            float f = s * rows;
            int i = Math.min(rows - 1, (int) f);
            float k = f - i, x = MathHelper.lerp(k, line[i][0], line[i + 1][0]), y = MathHelper.lerp(k, line[i][1], line[i + 1][1]), z = MathHelper.lerp(k, line[i][2], line[i + 1][2]);
            int a = Math.max(0, i - 1), b = Math.min(rows, i + 2);
            float dx = line[b][0] - line[a][0], dz = line[b][2] - line[a][2], l = MathHelper.sqrt(dx * dx + dz * dz) + 1e-4f;
            float body = s < 0.16f ? 0.95f * MathHelper.sqrt(MathHelper.clamp(s / 0.1f, 0, 1)) : 0.95f * (1 - 0.86f * (float) Math.pow((s - 0.16f) / 0.84f, 1.2)), fins = s > 0.24f && s < 0.36f ? 0.85f * MathHelper.sin((s - 0.24f) / 0.12f * MathHelper.PI) : 0, tail = s > 0.9f ? 0.55f * (s - 0.9f) / 0.1f : 0;
            float side = (t * 2 - 1) * (body + fins + tail);
            out.set(x - dz / l * side, y, z + dx / l * side);
        }, (s, t) -> {
            int i = Math.min(rows, Math.round(s * rows));
            float edge = 1 - Math.abs(t * 2 - 1);
            return show[i] * 0.72f * MathHelper.clamp(edge * 3.2f, 0, 1) * (s < 0.02f || s > 0.98f ? 0 : 1);
        }));
    }
}
