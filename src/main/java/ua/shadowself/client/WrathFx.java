package ua.shadowself.client;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import ua.shadowself.Net;

import java.util.HashMap;
import java.util.Map;

/** Те, що зброя третього покоління випускає на волю: ікла, паща й чорний вогонь на ворогах. */
final class WrathFx {
    /** Де ціль бачили востаннє: ікло долітає й до того, хто щойно зник. */
    private static final Map<Integer, Vec3d> LAST = new HashMap<>();

    private WrathFx() {
    }

    static void clear() {
        LAST.clear();
    }

    private static float ease(float t) {
        t = MathHelper.clamp(t, 0, 1);
        return t * t * (3 - 2 * t);
    }

    private static float[] target(Net.Fx d, Entity e, Vec3d from, float delta, float high) {
        if (LAST.size() > 200) LAST.clear();
        if (e != null) LAST.put(d.entity(), e.getLerpedPos(delta).add(0, e.getHeight() * high, 0));
        Vec3d to = LAST.getOrDefault(d.entity(), from).subtract(from);
        return new float[]{(float) to.x, (float) to.y, (float) to.z};
    }

    /** Осі, у яких a дивиться вздовж dir, а b - угору, наскільки можна. */
    private static float[] axes(float[] at, float[] dir, float size, float roll) {
        float[] x = dir.clone();
        Forge.norm(x);
        float[] y = Math.abs(x[1]) < 0.96f ? new float[]{0, 1, 0} : new float[]{1, 0, 0};
        float p = x[0] * y[0] + x[1] * y[1] + x[2] * y[2];
        for (int i = 0; i < 3; i++) y[i] -= x[i] * p;
        Forge.norm(y);
        float[] z = Forge.cross(x, y);
        float c = MathHelper.cos(roll) * size, s = MathHelper.sin(roll) * size;
        float[] m = new float[16];
        for (int i = 0; i < 3; i++) {
            m[i * 4] = x[i] * size;
            m[i * 4 + 1] = y[i] * c + z[i] * s;
            m[i * 4 + 2] = z[i] * c - y[i] * s;
            m[i * 4 + 3] = at[i];
        }
        m[15] = 1;
        return m;
    }

    private static float[] arc(float[] to, float t, float side, float high) {
        float l = (float) Math.sqrt(to[0] * to[0] + to[2] * to[2]) + 1e-4f, bow = MathHelper.sin(t * MathHelper.PI), nx = -to[2] / l, nz = to[0] / l;
        return new float[]{to[0] * t + nx * side * bow, to[1] * t + high * bow, to[2] * t + nz * side * bow};
    }

    /** Ікло зривається зі зброї, летить дугою, встромляється й за мить згорає. */
    static void fang(Net.Fx d, Entity e, Vec3d from, float age, float time, float delta, MatrixStack m, VertexConsumerProvider buffers, int light) {
        float fly = d.a(), t = MathHelper.clamp(age / fly, 0, 1), seed = d.b(), side = (1.1f + 0.5f * MathHelper.sin(seed * 3)) * (Math.round(seed) % 2 == 0 ? 1 : -1), high = 0.5f + 0.5f * MathHelper.sin(seed * 5);
        float[] to = target(d, e, from, delta, 0.6f), at = arc(to, ease(t) * 0.5f + t * 0.5f, side, high), next = arc(to, Math.min(1, t + 0.06f), side, high), before = arc(to, Math.max(0, Math.min(1, t + 0.06f) - 0.08f), side, high);
        float gone = MathHelper.clamp((age - fly - 5) / 7, 0, 1), size = 0.95f * ease(age / 1.5f) * (1 - gone);
        if (size < 0.03f) return;
        float[] dir = Forge.sub(next, before);
        Forge.norm(dir);
        float[] tip = {at[0] - dir[0] * size * 0.42f, at[1] - dir[1] * size * 0.42f, at[2] - dir[2] * size * 0.42f};
        float roll = t < 1 ? age * 0.9f : fly * 0.9f;
        int n = Math.round(seed);
        Metal.draw(m, buffers, light, 1, WeaponRenderer.COLORS[2], time, o -> {
            Forge.fang(o, new Forge.State(time, 1, 0, 0, 0, 0, 0, 0, 0, true, null), axes(tip, dir, size, roll), n);
            if (t < 1) for (int i = 0; i < 7; i++) { // слід, що згасає за ним
                float a = Math.max(0, t - i * 0.05f), b = Math.max(0, t - (i + 1) * 0.05f);
                o.smoke(arc(to, a, side, high), arc(to, b, side, high), 0.2f * (1 - i / 7f), 0.2f * (1 - (i + 1) / 7f), Forge.BLACK, 0.8f * (1 - i / 7f), 0.8f * (1 - (i + 1) / 7f));
                o.beam(arc(to, a, side, high), arc(to, b, side, high), 0.09f * (1 - i / 7f), Forge.skin(2).glow(), 0.8f * (1 - i / 7f));
            }
            else if (age < fly + 5) {
                float k = 1 - (age - fly) / 5;
                o.spot(to, 0.9f * k, Forge.skin(2).edge(), k);
            }
        });
    }

    /** Паща на полумʼяній шиї: роззявлена летить, на сьомий тік змикається й розвіюється. */
    static void bite(Net.Fx d, Entity e, Vec3d from, float age, float time, float delta, MatrixStack m, VertexConsumerProvider buffers, int light) {
        float[] to = target(d, e, from, delta, 0.55f);
        float t = ease(age / 6.5f), shut = ease((age - 5.5f) / 1.6f), gone = ease((age - 11) / 8), high = 0.75f, side = 0.7f, size = 2.3f * d.b() * (0.35f + 0.65f * t);
        float[] at = arc(to, t, side, high), dir = Forge.sub(arc(to, Math.min(1, t + 0.05f), side, high), arc(to, Math.max(0, Math.min(1, t + 0.05f) - 0.1f), side, high));
        Forge.norm(dir);
        if (gone >= 1) return;
        float reach = 0.24f * size;
        float[] head = {at[0] - dir[0] * reach, at[1] - dir[1] * reach, at[2] - dir[2] * reach};
        // Своїми очима: шия здіймається знизу, а не стоїть стовпом просто перед обличчям
        float low = Metal.far(m) < 1.7f ? 0.75f : 0;
        int n = 12;
        float[][] neck = new float[n][];
        for (int i = 0; i < n; i++) {
            float u = i / (n - 1f), v = gone * 0.9f + (1 - gone * 0.9f) * u; // шия тане від зброї до голови
            float[] p = arc(to, t * v, side, high);
            float w = 0.11f * MathHelper.sin(u * 9 - time * 0.5f) * MathHelper.sin(u * MathHelper.PI);
            neck[i] = new float[]{p[0] + (head[0] - at[0]) * u + w * dir[2], p[1] + (head[1] - at[1]) * u + w * 0.6f - low * (1 - u) * (1 - u), p[2] + (head[2] - at[2]) * u - w * dir[0]};
        }
        Metal.draw(m, buffers, light, 1 - gone, WeaponRenderer.COLORS[2], time, o -> {
            Forge.bite(o, new Forge.State(time, Math.max(0.05f, 1 - gone), 1.75f * (1 - shut) - 0.3f * shut, 0, 0, 0.6f, 0, 0, 0, true, null), axes(head, dir, size * (1 - gone), MathHelper.HALF_PI * 0.12f), neck);
            if (shut > 0 && age < 12) {
                float k = 1 - (age - 5.5f) / 6.5f;
                o.spot(to, 2.2f * d.b() * k, Forge.skin(2).glow(), k);
                for (int i = 0; i < 10; i++) {
                    float a = i * 2.4f, far = (1 - k) * 1.7f * d.b(), y = MathHelper.sin(i * 1.7f);
                    float[] p = {to[0] + MathHelper.cos(a) * far, to[1] + y * far * 0.7f, to[2] + MathHelper.sin(a) * far}, q = {to[0] + MathHelper.cos(a) * far * 0.6f, to[1] + y * far * 0.42f, to[2] + MathHelper.sin(a) * far * 0.6f};
                    o.beam(p, q, 0.08f * k, Forge.skin(2).edge(), k);
                }
            }
        });
    }

    static void blaze(Net.Fx d, Entity e, float age, float left, float time, float delta, MatrixStack m, VertexConsumerProvider buffers, int light) {
        if (!(e instanceof LivingEntity l) || l == MinecraftClient.getInstance().getCameraEntity() && MinecraftClient.getInstance().options.getPerspective().isFirstPerson()) return;
        float grow = ease(age / 5) * ease(left / 10) * (l.isAlive() ? 1 : 0.4f);
        if (grow < 0.05f) return;
        boolean near = Metal.far(m) < Metal.RICH + 3;
        Metal.draw(m, buffers, Liquid.BRIGHT, 1, WeaponRenderer.COLORS[2], time + e.getId() * 13, o -> Forge.blaze(o, new Forge.State(time + e.getId() * 13, 0.4f + 0.6f * grow, 0, 0, 0, 0, 0, 0, 0, near, null), l.getWidth(), l.getHeight(), d.a()));
    }
}
