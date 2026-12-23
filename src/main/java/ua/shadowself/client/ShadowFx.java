package ua.shadowself.client;

import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.WorldRenderer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.Entity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import org.joml.Vector3f;
import ua.shadowself.Net;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Ефекти у світі: калюжі, щупальця на скованих мобах, хвилі від удару, помах коси. */
public class ShadowFx {
    private static class Fx {
        final Net.Fx data;
        int age;

        Fx(Net.Fx data) {
            this.data = data;
        }
    }

    private static final List<Fx> LIST = new ArrayList<>();
    /** Останній заблокований удар кожного гравця: {час, напрям}. */
    private static final Map<Integer, float[]> BLOCKS = new HashMap<>();
    private static int clock;

    public static void add(Net.Fx m) {
        if (m.kind() == Net.FX_BLOCK) {
            BLOCKS.put(m.entity(), new float[]{clock, m.a()});
            return;
        }
        if (m.kind() == Net.FX_BIND) LIST.removeIf(f -> f.data.kind() == Net.FX_BIND && f.data.entity() == m.entity());
        if (LIST.size() < 120) LIST.add(new Fx(m));
    }

    public static void puddle(Vec3d pos, float radius, int ticks) {
        add(new Net.Fx(Net.FX_PUDDLE, 0, pos.x, pos.y, pos.z, radius, ticks));
    }

    public static void clear() {
        LIST.clear();
        BLOCKS.clear();
    }

    public static void tick(ClientWorld world) {
        clock++;
        LIST.removeIf(f -> ++f.age > f.data.ticks() || f.data.kind() == Net.FX_BIND && (world.getEntityById(f.data.entity()) == null || !world.getEntityById(f.data.entity()).isAlive()));
    }

    /** {сила 0..1, скільки тіків минуло, напрям} або null. */
    public static float[] block(int entity, float tickDelta) {
        float[] b = BLOCKS.get(entity);
        if (b == null) return null;
        float t = clock + tickDelta - b[0];
        return t > 18 ? null : new float[]{1 - t / 18, t, b[1]};
    }

    public static void render(WorldRenderContext ctx) {
        MatrixStack m = ctx.matrixStack();
        VertexConsumerProvider buffers = ctx.consumers();
        if (LIST.isEmpty() || m == null || buffers == null) return;
        MinecraftClient mc = MinecraftClient.getInstance();
        float delta = ctx.tickCounter().getTickDelta(false);
        Vec3d cam = ctx.camera().getPos();
        for (Fx f : LIST) {
            Net.Fx d = f.data;
            float age = f.age + delta, left = d.ticks() - age;
            Vec3d pos = new Vec3d(d.x(), d.y(), d.z());
            Entity e = d.entity() == 0 ? null : mc.world.getEntityById(d.entity());
            if (d.kind() != Net.FX_PUDDLE && d.kind() != Net.FX_RING && e == null) continue;
            if (d.kind() == Net.FX_BIND || d.kind() == Net.FX_SLASH) pos = e.getLerpedPos(delta);
            int light = WorldRenderer.getLightmapCoordinates(mc.world, BlockPos.ofFloored(pos.x, pos.y + 0.5, pos.z));
            float time = clock + delta;
            m.push();
            m.translate(pos.x - cam.x, pos.y - cam.y, pos.z - cam.z);
            Vec3d base = pos;
            switch (d.kind()) {
                case Net.FX_PUDDLE -> {
                    float k = Math.min(1, age / 6) * Math.min(1, left / 10);
                    Liquid.draw(m, buffers, light, time, 0.5f, 1, q -> q.puddle(0, 0.02f, 0, d.a() * ease(k), 0.95f));
                }
                case Net.FX_BIND -> {
                    float k = ease(Math.min(1, age / 9) * Math.min(1, left / 7));
                    float w = e.getWidth(), h = e.getHeight();
                    Liquid.draw(m, buffers, light, time, 0.75f, 1, q -> {
                        q.puddle(0, 0.02f, 0, (w * 0.8f + 0.35f) * k, 0.95f);
                        q.tendrils(0, 0, 0, w * 0.72f + 0.12f, h * 0.95f, 6, 4.2f, 0.075f, k);
                        // Перші миті по землі мчить струмінь від того, хто сковує
                        if (age < 14) stream(q, new Vec3d(d.x(), d.y(), d.z()).subtract(base), age);
                    });
                }
                case Net.FX_RING -> {
                    float k = age / d.ticks(), r = 0.4f + d.a() * (1 - (1 - k) * (1 - k));
                    Liquid.draw(m, buffers, light, time, 1 - k, 1, q -> q.sheet(3, 36, 6, 0.5f, 0.02f, (s, t, o) -> {
                        float w = t * MathHelper.TAU, wave = MathHelper.sin(s * MathHelper.PI) * 0.7f * (1 - k) * (1 + 0.3f * MathHelper.sin(w * 9 + time * 0.4f));
                        float dist = r + (s - 0.5f) * 0.7f;
                        o.set(MathHelper.cos(w) * dist, 0.03f + wave, MathHelper.sin(w) * dist);
                    }, (s, t) -> (1 - k) * 0.95f));
                }
                case Net.FX_SLASH -> {
                    float k = age / d.ticks(), head = d.a() + k * MathHelper.TAU * 1.05f;
                    float r = 3.0f, y = e.getHeight() * 0.55f;
                    Liquid.draw(m, buffers, light, time, 1.2f * (1 - k * k), 1, q -> q.sheet(3, 24, 3, 0.6f, 0.03f, (s, t, o) -> {
                        // t = 1 - вістря леза, позаду слід, що тоншає
                        float w = head - (1 - t) * 2.6f, wide = 0.95f * t * (1 - 0.3f * k);
                        float dist = r - s * wide * 0.7f + 0.05f * MathHelper.sin(w * 7 + time);
                        o.set(MathHelper.cos(w) * dist, y + 0.45f * MathHelper.sin(w - d.a()) + (0.5f - s) * 1.05f * t, MathHelper.sin(w) * dist);
                    }, (s, t) -> t * (1 - k * k)));
                }
                default -> {
                }
            }
            m.pop();
        }
    }

    private static void stream(Liquid q, Vec3d from, float age) {
        float head = Math.min(1, age / 5), tail = MathHelper.clamp((age - 5) / 9, 0, 1);
        if (tail >= head) return;
        int n = 14;
        Vector3f[] p = new Vector3f[n];
        float[] r = new float[n];
        for (int i = 0; i < n; i++) {
            float k = i / (n - 1f), t = MathHelper.lerp(k, tail, head);
            float side = MathHelper.sin(t * 9 + age) * 0.12f;
            p[i] = new Vector3f((float) from.x * (1 - t) + side, (float) from.y * (1 - t) + 0.04f, (float) from.z * (1 - t) - side);
            r[i] = 0.09f * MathHelper.sin(k * MathHelper.PI) + 0.015f;
        }
        q.tube(p, r, 5, 0.9f, 0.95f, 0.08f);
    }

    private static float ease(float t) {
        t = MathHelper.clamp(t, 0, 1);
        return t * t * (3 - 2 * t);
    }
}
