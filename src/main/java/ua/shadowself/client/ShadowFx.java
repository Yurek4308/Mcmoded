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
        add(new Net.Fx(Net.FX_PUDDLE, 0, pos.x, pos.y, pos.z, radius, 0, ticks));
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
            Entity e = d.entity() == 0 || d.kind() == Net.FX_BEAM ? null : mc.world.getEntityById(d.entity());
            boolean follows = d.kind() == Net.FX_BIND || d.kind() == Net.FX_SLASH || d.kind() == Net.FX_DOME || d.kind() == Net.FX_TORNADO && d.entity() != 0;
            if (follows && e == null) continue;
            if (follows) pos = e.getLerpedPos(delta);
            // Зсередини власний купол лише заважав би дивитись
            if (d.kind() == Net.FX_DOME && e == mc.getCameraEntity() && mc.options.getPerspective().isFirstPerson()) continue;
            int color = d.b() == 1 && d.kind() != Net.FX_DOME ? RebelRenderer.RED : Liquid.VIOLET;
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
                    Liquid.draw(m, buffers, light, time, 1 - k, color, 1, q -> q.sheet(3, 36, 6, 0.5f, 0.02f, (s, t, o) -> {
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
                case Net.FX_SPIKES -> Liquid.draw(m, buffers, light, time, 0.8f, color, 1, q -> {
                    int n = 6 + (int) (d.a() * d.a() * 1.6f);
                    q.puddle(0, 0.02f, 0, d.a() * ease(Math.min(1, age / 4) * Math.min(1, left / 8)), 0.9f);
                    for (int i = 0; i < n; i++) {
                        float dist = MathHelper.sqrt((i + 0.5f) / n), w = i * 2.39996f + (float) (d.x() * 7 + d.z() * 3);
                        float grow = ease(Math.min(1, (age - dist * d.a() * 0.7f) / 3) * Math.min(1, left / 7));
                        if (grow <= 0) continue;
                        float h = (1.0f + 0.9f * Math.abs(MathHelper.sin(i * 12.99f))) * (1.15f - 0.4f * dist) * grow, lean = 0.45f * dist;
                        float cx = MathHelper.cos(w), cz = MathHelper.sin(w), at = dist * d.a() * 0.92f;
                        Vector3f[] p = new Vector3f[5];
                        float[] r = new float[5];
                        for (int j = 0; j < 5; j++) {
                            float t = j / 4f;
                            p[j] = new Vector3f(cx * (at + lean * t * t), t * h, cz * (at + lean * t * t));
                            r[j] = 0.15f * (1 - t) * (0.6f + 0.4f * grow) + 0.004f;
                        }
                        q.tube(p, r, 5, 0.98f, 0.98f, 0.03f);
                    }
                });
                case Net.FX_WAVE -> {
                    float yaw = (float) Math.toRadians(d.a()), size = d.b(), go = age * (float) ua.shadowself.Skills.WAVE_SPEED;
                    float fade = Math.min(1, age / 2) * Math.min(1, left / 5), fx = -MathHelper.sin(yaw), fz = MathHelper.cos(yaw);
                    Liquid.draw(m, buffers, light, time, 1.3f * fade, 1, q -> {
                        for (int k = -1; k <= 1; k += 2) {
                            int tilt = k;
                            q.sheet(4, 20, 3, 0.7f, 0.05f, (s, t, o) -> {
                                float w = (t - 0.5f) * 2.5f, thin = MathHelper.cos(w * 0.62f);
                                float side = MathHelper.sin(w) * size, ahead = go + MathHelper.cos(w) * size * 0.75f - s * size * 0.55f * thin;
                                o.set(fx * ahead + fz * side, tilt * MathHelper.sin(w) * size * 0.28f + (0.5f - s) * 0.35f * thin, fz * ahead - fx * side);
                            }, (s, t) -> fade * (1 - s * 0.55f));
                        }
                    });
                }
                case Net.FX_BEAM -> {
                    float yaw = (float) Math.toRadians(d.a()), pitch = (float) Math.toRadians(d.b()), len = d.entity();
                    Vector3f dir = new Vector3f(-MathHelper.sin(yaw) * MathHelper.cos(pitch), -MathHelper.sin(pitch), MathHelper.cos(yaw) * MathHelper.cos(pitch));
                    Vector3f a = dir.cross(new Vector3f(0, 1, 0), new Vector3f()).normalize(), b = dir.cross(a, new Vector3f());
                    float k = Math.min(1, age / 3), thick = ease(Math.min(1, left / 9));
                    Liquid.draw(m, buffers, Liquid.BRIGHT, time, 1.5f, 1, q -> {
                        for (int strand = 0; strand < 4; strand++) {
                            int n = 22;
                            Vector3f[] p = new Vector3f[n];
                            float[] r = new float[n];
                            for (int i = 0; i < n; i++) {
                                float t = i / (n - 1f), w = t * 14 - time * 0.9f + strand * 2.09f, off = strand == 0 ? 0 : 0.34f * thick * Math.min(1, t * 5);
                                p[i] = new Vector3f(dir).mul(0.9f + t * len * k).add(new Vector3f(a).mul(MathHelper.cos(w) * off)).add(new Vector3f(b).mul(MathHelper.sin(w) * off));
                                r[i] = (strand == 0 ? 0.24f : 0.075f) * thick * (1 + 0.25f * MathHelper.sin(t * 30 - time * 1.4f));
                            }
                            q.tube(p, r, 6, 0.98f, 0.9f, 0.25f);
                        }
                    });
                }
                case Net.FX_BURST -> {
                    float k = age / d.ticks(), reach = d.a() * (1 - (1 - k) * (1 - k)), fade = 1 - k * k;
                    Liquid.draw(m, buffers, light, time, 1.3f * fade, color, 1, q -> {
                        for (int i = 0; i < 34; i++) {
                            float y = 1 - 2 * (i + 0.5f) / 34, ring = MathHelper.sqrt(1 - y * y), w = i * 2.39996f;
                            Vector3f dir = new Vector3f(MathHelper.cos(w) * ring, y * 0.8f, MathHelper.sin(w) * ring);
                            Vector3f[] p = new Vector3f[6];
                            float[] r = new float[6];
                            for (int j = 0; j < 6; j++) {
                                float t = j / 5f;
                                p[j] = new Vector3f(dir).mul(reach * (0.35f + 0.65f * t)).add(0, -k * k * t * 0.8f, 0);
                                r[j] = 0.17f * fade * MathHelper.sin(0.25f + t * 2.7f) * (0.7f + 0.3f * MathHelper.sin(i * 5f));
                            }
                            q.tube(p, r, 5, fade, fade, 0.1f);
                        }
                    });
                }
                case Net.FX_TORNADO -> {
                    float grow = ease(Math.min(1, age / 10) * Math.min(1, left / 10)), size = d.a();
                    Liquid.draw(m, buffers, light, time, 0.9f, 1, q -> {
                        q.puddle(0, 0.02f, 0, size * 0.9f * grow, 0.95f);
                        for (int j = 0; j < 8; j++) {
                            int n = 16;
                            Vector3f[] p = new Vector3f[n];
                            float[] r = new float[n];
                            for (int i = 0; i < n; i++) {
                                float t = i / (n - 1f), w = j * 0.785f + t * 5.5f + time * 0.32f;
                                float wide = size * (0.18f + 0.62f * t * t + 0.06f * MathHelper.sin(time * 0.2f + t * 7 + j)) * grow;
                                p[i] = new Vector3f(MathHelper.cos(w) * wide, t * size * 2.1f * grow, MathHelper.sin(w) * wide);
                                r[i] = size * 0.055f * MathHelper.sin(0.3f + t * 2.6f) * grow;
                            }
                            q.tube(p, r, 5, 0.96f, 0.6f, 0.08f);
                        }
                    });
                }
                case Net.FX_DOME -> {
                    float grow = ease(Math.min(1, age / 7) * Math.min(1, left / 8)), size = d.a();
                    Liquid.draw(m, buffers, light, time, (d.b() == 1 ? 1.6f : 0.8f) * grow, 1, q -> q.sheet(12, 22, 3, 2, 0.012f, (s, t, o) -> {
                        float v = s * MathHelper.PI, w = t * MathHelper.TAU + time * 0.01f;
                        float r = size * grow * (1 + 0.05f * MathHelper.sin(w * 3 + time * 0.15f) * MathHelper.sin(v) + 0.035f * MathHelper.sin(v * 5 - time * 0.2f));
                        o.set(MathHelper.sin(v) * MathHelper.cos(w) * r, e.getHeight() * 0.52f + MathHelper.cos(v) * r * 1.05f, MathHelper.sin(v) * MathHelper.sin(w) * r);
                    }, (s, t) -> grow * (d.b() == 1 ? 0.3f : 0.5f)));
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
