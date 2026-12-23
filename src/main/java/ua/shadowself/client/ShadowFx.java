package ua.shadowself.client;

import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.WorldRenderer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.sound.SoundCategory;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import org.joml.Vector3f;
import ua.shadowself.ModSounds;
import ua.shadowself.Net;
import ua.shadowself.RebelShadow;
import ua.shadowself.ShadowWeapon;
import ua.shadowself.ShadowWeaponItem;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Ефекти у світі: калюжі, щупальця на скованих мобах, хвилі від удару, помах коси. */
public class ShadowFx {
    private static class Fx {
        final Net.Fx data;
        int age;
        /** Шлях сутності для сліду. */
        final List<Vec3d> path = new ArrayList<>();

        Fx(Net.Fx data) {
            this.data = data;
        }
    }

    private static final List<Fx> LIST = new ArrayList<>();
    /** Останній заблокований удар кожного гравця: {час, напрям}. */
    private static final Map<Integer, float[]> BLOCKS = new HashMap<>();
    private static int clock;
    private static float shake, lastShake;

    public static void add(Net.Fx m) {
        if (m.kind() == Net.FX_BLOCK) {
            BLOCKS.put(m.entity(), new float[]{clock, m.a()});
            return;
        }
        if (m.kind() == Net.FX_BIND) LIST.removeIf(f -> f.data.kind() == Net.FX_BIND && f.data.entity() == m.entity());
        if (LIST.size() < 160) LIST.add(new Fx(m));
        // Важкі удари поруч злегка трусять камеру
        MinecraftClient mc = MinecraftClient.getInstance();
        float weight = m.kind() == Net.FX_RING ? 0.9f : m.kind() == Net.FX_BURST && m.a() > 2 ? 0.8f : m.kind() == Net.FX_SPIKES ? 0.55f : 0;
        if (weight > 0 && mc.player != null) {
            float near = 1 - (float) mc.player.getPos().distanceTo(new Vec3d(m.x(), m.y(), m.z())) / 14;
            if (near > 0) shake = Math.max(shake, weight * near);
        }
    }

    public static void puddle(Vec3d pos, float radius, int ticks) {
        add(new Net.Fx(Net.FX_PUDDLE, 0, pos.x, pos.y, pos.z, radius, 0, ticks));
    }

    public static void clear() {
        LIST.clear();
        shake = lastShake = 0;
        BLOCKS.clear();
    }

    public static void tick(ClientWorld world) {
        clock++;
        lastShake = shake;
        shake = shake < 0.02f ? 0 : shake * 0.8f;
        for (Entity e : world.getEntities()) {
            // Кожен удар зброєю з тіні лишає в повітрі мазок рідини
            if (e instanceof LivingEntity l && l.handSwinging && l.handSwingTicks == 0 && l.getMainHandStack().getItem() instanceof ShadowWeaponItem w) {
                int chain = ShadowPose.swing(l, w.weapon);
                world.playSound(l.getX(), l.getY() + 1, l.getZ(), ModSounds.SWING, SoundCategory.PLAYERS, 0.45f, (w.weapon == ShadowWeapon.SCYTHE ? 0.7f : w.weapon == ShadowWeapon.DAGGER ? 1.3f : 1) + chain * 0.05f, false);
                add(new Net.Fx(Net.FX_SWING, l.getId(), chain, 0, 0, w.weapon.ordinal(), l instanceof RebelShadow ? 1 : 0, chain == 3 ? 9 : 7));
            }
        }
        for (Fx f : LIST) {
            if (f.data.kind() != Net.FX_TRAIL) continue;
            Entity e = world.getEntityById(f.data.entity());
            if (e != null && f.age < f.data.ticks()) f.path.add(e.getPos());
            else if (!f.path.isEmpty()) f.path.remove(0);
        }
        LIST.removeIf(f -> ++f.age > f.data.ticks() + (f.data.kind() == Net.FX_TRAIL ? 9 : 0) || f.data.kind() == Net.FX_BIND && (world.getEntityById(f.data.entity()) == null || !world.getEntityById(f.data.entity()).isAlive()));
    }

    /** Відхилення камери в градусах: {вбік, вгору}. */
    public static float[] shake(float tickDelta) {
        float power = MathHelper.lerp(tickDelta, lastShake, shake) * 1.7f, t = clock + tickDelta;
        return power < 0.01f ? null : new float[]{MathHelper.sin(t * 2.3f) * power, MathHelper.cos(t * 2.9f) * power};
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
            boolean follows = d.kind() == Net.FX_BIND || d.kind() == Net.FX_SLASH || d.kind() == Net.FX_DOME || d.kind() == Net.FX_SWING || d.kind() == Net.FX_COMBO || d.kind() == Net.FX_TORNADO && d.entity() != 0;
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
                        float w = t * MathHelper.TAU, wave = MathHelper.sin(s * MathHelper.PI) * 0.5f * (1 - k) * (1 + 0.3f * MathHelper.sin(w * 9 + time * 0.4f));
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
                case Net.FX_TRAIL -> {
                    int n = f.path.size();
                    if (n >= 2) {
                        Vec3d from = pos;
                        float tall = 1.7f * Math.min(1.2f, d.a());
                        Liquid.draw(m, buffers, light, time, 1.0f, color, 1, q -> {
                            for (int band = 0; band < 4; band++) {
                                Vector3f[] p = new Vector3f[n];
                                float[] r = new float[n];
                                for (int i = 0; i < n; i++) {
                                    float t = i / (n - 1f); // 0 - старий кінець, 1 - біля гравця
                                    Vec3d at = f.path.get(i).subtract(from);
                                    float sway = 0.16f * (1 - t) * MathHelper.sin(i * 0.9f + time * 0.25f + band * 1.9f);
                                    p[i] = new Vector3f((float) at.x + sway, (float) at.y + tall * (0.12f + 0.27f * band) + sway * 0.6f, (float) at.z - sway);
                                    r[i] = 0.14f * d.a() * t * (1 + 0.3f * MathHelper.sin(i * 1.7f - time * 0.5f + band)) + 0.004f;
                                }
                                q.tube(p, r, 6, 0.1f, 0.95f, 0.12f);
                            }
                            q.sheet(n - 1, 5, 1.2f, n * 0.3f, 0.06f, (s, t, o) -> {
                                Vec3d at = f.path.get(Math.min(n - 1, Math.round(s * (n - 1)))).subtract(from);
                                o.set((float) at.x, (float) at.y + tall * (0.1f + 0.85f * t) * (0.45f + 0.55f * s) + 0.08f * MathHelper.sin(s * 9 - time * 0.4f), (float) at.z);
                            }, (s, t) -> 0.6f * s * s);
                        });
                    }
                }
                case Net.FX_SWING -> {
                    float k = age / d.ticks(), yaw = (float) Math.toRadians(e.getYaw(delta)), pitch = (float) Math.toRadians(e.getPitch(delta));
                    Vector3f fwd = new Vector3f(-MathHelper.sin(yaw) * MathHelper.cos(pitch), -MathHelper.sin(pitch), MathHelper.cos(yaw) * MathHelper.cos(pitch));
                    Vector3f right = new Vector3f(-MathHelper.cos(yaw), 0, -MathHelper.sin(yaw)), up = right.cross(fwd, new Vector3f());
                    float eye = e.getStandingEyeHeight() - 0.22f;
                    int chain = (int) d.x();
                    swing(m, buffers, light, time, color, ShadowWeapon.values()[(int) d.a()], fwd, right, up, eye, chain, k);
                }
                case Net.FX_CLAWS -> {
                    float k = age / d.ticks(), yaw = (float) Math.toRadians(d.a()), size = d.b();
                    Vector3f right = new Vector3f(-MathHelper.cos(yaw), 0, -MathHelper.sin(yaw)), fwd = new Vector3f(-MathHelper.sin(yaw), 0, MathHelper.cos(yaw));
                    Liquid.draw(m, buffers, Liquid.BRIGHT, time, 1.6f * (1 - k), color, 1, q -> {
                        for (int c = -1; c <= 1; c++) {
                            int n = 12;
                            Vector3f[] p = new Vector3f[n];
                            float[] r = new float[n];
                            float open = Math.min(1, age / 3);
                            for (int i = 0; i < n; i++) {
                                float t = i / (n - 1f) * open, along = (t - 0.5f) * 2;
                                p[i] = new Vector3f(right).mul((along * 0.65f + c * 0.42f) * size)
                                        .add(new Vector3f(fwd).mul(-0.55f * (1 - along * along) * size)).add(0, -along * 0.85f * size, 0);
                                r[i] = 0.1f * size * MathHelper.sin(i / (n - 1f) * MathHelper.PI) * (1 - k * k) + 0.003f;
                            }
                            q.tube(p, r, 5, 0.98f, 0.98f, 0.1f);
                        }
                    });
                }
                case Net.FX_COMBO -> {
                    float k = age / d.ticks(), open = ease(Math.min(1, k * 2.4f)), fade = 1 - k * k;
                    // Золота зірка на землі й промені, що здіймаються навколо
                    Liquid.draw(m, buffers, Liquid.BRIGHT, time, 1.1f * fade, Liquid.GOLD, 1, q -> {
                        for (int i = 0; i < 8; i++) {
                            float w = i * MathHelper.TAU / 8 + k * 0.9f, c = MathHelper.cos(w), z = MathHelper.sin(w);
                            Vector3f[] p = new Vector3f[7];
                            float[] r = new float[7];
                            for (int j = 0; j < 7; j++) {
                                float t = j / 6f, out = 0.55f + 1.25f * open * t;
                                p[j] = new Vector3f(c * out, 0.06f + 1.5f * t * t * open, z * out);
                                r[j] = 0.1f * (1 - t) * fade + 0.003f;
                            }
                            q.tube(p, r, 5, fade, 0.6f * fade, 0.15f);
                        }
                        int n = 33;
                        Vector3f[] p = new Vector3f[n];
                        float[] r = new float[n];
                        for (int i = 0; i < n; i++) {
                            float w = i * MathHelper.TAU / (n - 1);
                            p[i] = new Vector3f(MathHelper.cos(w) * 1.6f * open, 0.06f, MathHelper.sin(w) * 1.6f * open);
                            r[i] = 0.07f * fade + 0.002f;
                        }
                        q.tube(p, r, 5, fade, fade, 0.1f);
                    });
                }
                case Net.FX_JAWS -> {
                    float rise = ease(Math.min(1, age / 6)), shut = ease(MathHelper.clamp((age - 7) / 6, 0, 1)), sink = ease(MathHelper.clamp((age - 20) / 16, 0, 1));
                    float wide = d.a(), tall = d.b() + 0.75f;
                    Liquid.draw(m, buffers, light, time, 1.0f, 1, q -> {
                        q.puddle(0, 0.025f, 0, wide * 1.7f * rise * (1 - 0.6f * sink), 0.97f);
                        for (int i = 0; i < 16; i++) {
                            float w = i * MathHelper.TAU / 16, big = i % 2 == 0 ? 1 : 0.68f, c = MathHelper.cos(w), z = MathHelper.sin(w);
                            Vector3f[] p = new Vector3f[7];
                            float[] r = new float[7];
                            for (int j = 0; j < 7; j++) {
                                float t = j / 6f;
                                // Розкрита паща відхилена назовні, закрита змикається над головою
                                float out = MathHelper.lerp(shut, wide * (1.05f + 0.75f * t * t), wide * 1.1f * (1 - t * t * 0.93f));
                                p[j] = new Vector3f(c * out, t * tall * big * rise * (1 - sink) - 0.05f, z * out);
                                r[j] = 0.17f * wide * (1 - t) * (0.5f + 0.5f * rise) + 0.004f;
                            }
                            q.tube(p, r, 6, 0.98f, 0.98f, 0.02f);
                        }
                    });
                }
                default -> {
                }
            }
            m.pop();
        }
    }

    /** Слід від удару: дуга леза, укол списа чи кільце від кулака. */
    private static void swing(MatrixStack m, VertexConsumerProvider buffers, int light, float time, int color, ShadowWeapon weapon,
                              Vector3f fwd, Vector3f right, Vector3f up, float eye, int chain, float k) {
        float fade = 1 - k * k;
        int side = chain == 1 ? -1 : 1;
        boolean spin = chain == 3, chop = chain == 2 && weapon != ShadowWeapon.DAGGER;
        ShadowWeapon look = (weapon == ShadowWeapon.SPEAR || weapon == ShadowWeapon.JAVELIN) && chain >= 2 ? ShadowWeapon.SWORD : weapon == ShadowWeapon.DAGGER && chain == 2 ? ShadowWeapon.SPEAR : weapon;
        if (chop && look == ShadowWeapon.SWORD && weapon != ShadowWeapon.SWORD) chop = false;
        boolean down = chop;
        switch (look) {
            case SPEAR, JAVELIN -> Liquid.draw(m, buffers, light, time, 1.3f * fade, color, 1, q -> {
                float reach = 1.2f + 3.2f * ease(Math.min(1, k * 2.2f));
                for (int s = 0; s < 3; s++) {
                    int n = 12;
                    Vector3f[] p = new Vector3f[n];
                    float[] r = new float[n];
                    for (int i = 0; i < n; i++) {
                        float t = i / (n - 1f), w = t * 8 + s * 2.09f - time, off = s == 0 ? 0 : 0.16f * (1 - t);
                        p[i] = new Vector3f(fwd).mul(0.8f + t * (reach - 0.8f)).add(new Vector3f(right).mul(MathHelper.cos(w) * off + 0.2f * (1 - t))).add(new Vector3f(up).mul(MathHelper.sin(w) * off)).add(0, eye, 0);
                        r[i] = (s == 0 ? 0.1f : 0.035f) * MathHelper.sin(0.15f + t * 2.8f) * fade + 0.003f;
                    }
                    q.tube(p, r, 5, 0.7f * fade, fade, 0.2f);
                }
            });
            case GAUNTLETS -> Liquid.draw(m, buffers, light, time, 1.4f * fade, color, 1, q -> {
                float at = 1.0f + 1.1f * ease(Math.min(1, k * 2)), ring = 0.1f + 0.42f * ease(k);
                int n = 33;
                Vector3f[] p = new Vector3f[n];
                float[] r = new float[n];
                for (int i = 0; i < n; i++) {
                    float w = i * MathHelper.TAU / (n - 1), bump = ring * (1 + 0.05f * MathHelper.sin(w * 6 + time));
                    p[i] = new Vector3f(fwd).mul(at).add(new Vector3f(right).mul(MathHelper.cos(w) * bump + 0.22f * side)).add(new Vector3f(up).mul(MathHelper.sin(w) * bump)).add(0, eye, 0);
                    r[i] = 0.022f * fade + 0.002f;
                }
                q.tube(p, r, 5, fade, fade, 0.1f);
                for (int j = 0; j < 11; j++) { // бризки від кулака
                    float w = j * 2.4f, out = 0.12f + 0.5f * k * (0.6f + 0.4f * MathHelper.sin(j * 5f)), len = 0.45f * fade;
                    Vector3f dir = new Vector3f(right).mul(MathHelper.cos(w)).add(new Vector3f(up).mul(MathHelper.sin(w))), from = new Vector3f(fwd).mul(at).add(new Vector3f(right).mul(0.22f * side)).add(0, eye, 0);
                    Vector3f[] c = new Vector3f[5];
                    float[] cr = new float[5];
                    for (int i = 0; i < 5; i++) {
                        float t = i / 4f;
                        c[i] = new Vector3f(from).add(new Vector3f(dir).mul(out + len * 0.6f * t)).add(new Vector3f(fwd).mul(0.5f * t * fade));
                        cr[i] = 0.05f * MathHelper.sin(0.2f + t * 2.7f) * fade;
                    }
                    q.tube(c, cr, 5, fade, fade, 0.1f);
                }
            });
            case BOW -> {
            }
            default -> {
                float reach = look == ShadowWeapon.SCYTHE ? 3.1f : look == ShadowWeapon.SWORD ? 2.4f : 1.7f;
                float wide = look == ShadowWeapon.SCYTHE ? 1.35f : look == ShadowWeapon.SWORD ? 0.95f : 0.55f, tilt = spin ? 0.05f : look == ShadowWeapon.SCYTHE ? 0.2f : 0.5f;
                float start = -1.35f, head = start + (spin ? MathHelper.TAU : 2.9f) * ease(Math.min(1, k * 1.5f)), tail = Math.max(start, head - (spin ? 3.6f : 2.2f)) + 0.6f * k;
                Arc arc = (w, dist, across, o) -> {
                    w *= side;
                    if (down) { // удар згори: дуга у вертикальній площині
                        o.set(fwd).mul(MathHelper.cos(w) * dist).add(up.x * -MathHelper.sin(w) * dist, up.y * -MathHelper.sin(w) * dist, up.z * -MathHelper.sin(w) * dist)
                                .add(right.x * across, 0, right.z * across).add(0, eye, 0);
                    } else {
                        float lift = MathHelper.sin(w) * tilt * dist * -side + across;
                        o.set(fwd).mul(MathHelper.cos(w) * dist).add(right.x * MathHelper.sin(w) * dist, 0, right.z * MathHelper.sin(w) * dist).add(up.x * lift, eye + up.y * lift, up.z * lift);
                    }
                };
                // Півмісяць: зовнішнє вістря щільне, досередини рідина тоншає до нічого
                Liquid.draw(m, buffers, light, time, 1.5f * fade, color, 1, q -> {
                    q.sheet(6, 26, 2.2f, 0.7f, 0.06f, (s, t, o) -> {
                        float w = MathHelper.lerp(t, tail, head), body = wide * moon(t) * (1 - 0.4f * k);
                        arc.at(w, reach + 0.14f * k - s * body * 0.85f, s * body * 0.5f + 0.02f * MathHelper.sin(w * 8 + time), o);
                    }, (s, t) -> fade * Math.min(1, t * 2.2f) * (1 - s * s * 0.95f) * 0.97f);
                    for (int strand = 0; strand < 4; strand++) { // лезо й тонкі пасма, що відстають від нього
                        int n = 24;
                        Vector3f[] p = new Vector3f[n];
                        float[] r = new float[n];
                        float lag = strand * 0.22f, off = strand == 0 ? 0 : strand * 0.17f * wide;
                        for (int i = 0; i < n; i++) {
                            float t = i / (n - 1f), w = MathHelper.lerp(t, tail, Math.max(tail, head - lag));
                            p[i] = new Vector3f();
                            arc.at(w, reach + 0.14f * k + (strand % 2 == 0 ? -off : off * 0.6f), off * 0.5f + 0.05f * strand * MathHelper.sin(w * 5 + time * 0.6f + strand), p[i]);
                            r[i] = (strand == 0 ? 0.05f : 0.022f) * moon(t) * fade + 0.002f;
                        }
                        q.tube(p, r, 5, 0.3f * fade, fade, 0.12f);
                    }
                    Vector3f at = new Vector3f();
                    for (int i = 0; i < 9; i++) { // бризки зриваються з вістря
                        float w = start + (spin ? 5.8f : 2.6f) * (i + 0.5f) / 9, wild = Math.abs(MathHelper.sin(i * 12.9f));
                        if (w > head) break;
                        arc.at(w + 0.25f * k, reach + (0.1f + 0.95f * k) * (0.4f + wild), 0.3f * (wild - 0.5f), at);
                        q.drop(at.x, at.y - 0.7f * k * k, at.z, (0.03f + 0.045f * wild) * (1 - k), 0.97f);
                    }
                });
            }
        }
    }

    private interface Arc {
        void at(float angle, float distance, float across, Vector3f out);
    }

    /** Товщина півмісяця: гострий хвіст, повне тіло ближче до голови, гострий кінець. */
    private static float moon(float t) {
        return (float) Math.pow(Math.max(0, MathHelper.sin(MathHelper.PI * (float) Math.pow(t, 1.6))), 0.75);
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
