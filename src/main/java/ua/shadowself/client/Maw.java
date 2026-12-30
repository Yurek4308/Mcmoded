package ua.shadowself.client;

import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import org.joml.Vector3f;
import ua.shadowself.Net;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Черево тіні: проковтнуті вогники летять до ніг, плавають у розпухлій калюжі, а тоді вилітають одним спалахом. */
public final class Maw {
    private static final int WARM = 0xFFB45E, SOUL = 0x6FE8FF;

    private static final class Bite {
        final Net.Fx m;
        int age;

        Bite(Net.Fx m) {
            this.m = m;
        }
    }

    private static final class Paunch {
        int lights;
        float size, last;
    }

    private static final List<Bite> BITES = new ArrayList<>(), FLARES = new ArrayList<>();
    private static final Map<Integer, Paunch> ALL = new HashMap<>();
    private static float blind, lastBlind;

    private Maw() {
    }

    static void clear() {
        BITES.clear();
        FLARES.clear();
        ALL.clear();
        blind = lastBlind = 0;
    }

    static void receive(Net.Belly m) {
        ALL.computeIfAbsent(m.owner(), k -> new Paunch()).lights = m.lights();
    }

    /** Скільки вогнів у животі цієї тіні: для перевірки. */
    public static int lights(int owner) {
        Paunch p = ALL.get(owner);
        return p == null ? 0 : p.lights;
    }

    static void bite(Net.Fx m) {
        if (BITES.size() < 80) BITES.add(new Bite(m));
    }

    static void flare(Net.Fx m) {
        FLARES.add(new Bite(m));
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.player == null) return;
        float near = 1 - (float) mc.player.getPos().distanceTo(new Vec3d(m.x(), m.y(), m.z())) / (m.a() * 1.6f);
        if (near > 0) blind = Math.max(blind, Math.min(0.85f, near * (0.3f + 0.025f * m.b()) * (mc.player.getId() == m.entity() ? 0.75f : 1)));
    }

    static void tick(MinecraftClient mc) {
        if (mc.isPaused()) return;
        lastBlind = blind;
        blind = Math.max(0, blind - 0.045f - blind * 0.06f);
        BITES.removeIf(b -> ++b.age > b.m.ticks());
        FLARES.removeIf(b -> ++b.age > b.m.ticks());
        ALL.entrySet().removeIf(e -> {
            Paunch p = e.getValue();
            p.last = p.size;
            p.size += ((float) Math.sqrt(p.lights) - p.size) * (p.lights == 0 ? 0.34f : 0.16f);
            return p.lights == 0 && p.size < 0.05f || mc.world == null || mc.world.getEntityById(e.getKey()) == null;
        });
    }

    private static float ease(float t) {
        t = MathHelper.clamp(t, 0, 1);
        return t * t * (3 - 2 * t);
    }

    static void render(WorldRenderContext ctx) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.world == null || ctx.consumers() == null || ALL.isEmpty() && BITES.isEmpty() && FLARES.isEmpty()) return;
        float delta = ctx.tickCounter().getTickDelta(false), time = mc.world.getTime() % 100000 + delta;
        Vec3d cam = ctx.camera().getPos();
        VertexConsumerProvider buffers = ctx.consumers();
        for (Map.Entry<Integer, Paunch> en : ALL.entrySet()) if (mc.world.getEntityById(en.getKey()) instanceof LivingEntity e) belly(e, en.getValue(), delta, time, cam, buffers);
        for (Bite b : BITES) bite(mc, b, delta, time, cam, buffers);
        for (Bite b : FLARES) flare(b, delta, time, cam, buffers);
    }

    /** Калюжа під ногами росте з кожним вогником, а вони світяться крізь неї. */
    private static void belly(LivingEntity e, Paunch p, float delta, float time, Vec3d cam, VertexConsumerProvider buffers) {
        float size = MathHelper.lerp(delta, p.last, p.size), r = 0.55f + 0.42f * size;
        if (size < 0.05f) return;
        Vec3d at = e.getLerpedPos(delta).subtract(cam);
        MatrixStack m = new MatrixStack();
        m.translate(at.x, at.y, at.z);
        float swell = r * (1 + 0.045f * MathHelper.sin(time * 0.16f));
        Liquid.draw(m, buffers, Liquid.BRIGHT, time, 1.1f, 1, q -> {
            q.puddle(0, 0.035f, 0, swell, 0.97f);
            // Ситі боки здіймаються й опадають
            for (int i = 0; i < 9; i++) {
                float w = i * MathHelper.TAU / 9 + time * 0.012f, tall = 0.10f + 0.12f * size * (0.6f + 0.4f * MathHelper.sin(time * 0.11f + i * 2.1f)), far = swell * 0.82f;
                Vector3f[] c = new Vector3f[7];
                float[] k = new float[7];
                for (int j = 0; j < 7; j++) {
                    float t = j / 6f, a = w + (t - 0.5f) * 0.75f;
                    c[j] = new Vector3f(MathHelper.cos(a) * far, 0.02f + tall * MathHelper.sin(t * MathHelper.PI), MathHelper.sin(a) * far);
                    k[j] = (0.05f + 0.022f * size) * (0.35f + 0.65f * MathHelper.sin(t * MathHelper.PI));
                }
                q.tube(c, k, 7, 0.97f, 0.97f, 0.03f);
            }
        });
        int n = Math.min(28, p.lights);
        Metal.draw(m, buffers, Liquid.BRIGHT, 1, o -> {
            for (int i = 0; i < n; i++) {
                float a = i * 2.39996f + time * (0.015f + 0.004f * (i % 3)), d = swell * 0.8f * MathHelper.sqrt((i + 0.6f) / n), beat = 0.55f + 0.45f * MathHelper.sin(time * 0.21f + i * 1.7f);
                float[] c = {MathHelper.cos(a) * d, 0.09f + 0.04f * beat, MathHelper.sin(a) * d};
                o.spot(c, 0.42f, WARM, 0.55f * beat);
                o.spot(c, 0.13f, 0xFFF0C8, 0.95f);
            }
        });
    }

    /** Вогник, обплетений темрявою: летить до рота або назад додому. */
    private static void bite(MinecraftClient mc, Bite b, float delta, float time, Vec3d cam, VertexConsumerProvider buffers) {
        Entity e = mc.world.getEntityById(b.m.entity());
        if (e == null) return;
        float k = MathHelper.clamp((b.age + delta) / b.m.ticks(), 0, 1);
        boolean home = b.m.b() > 0.5f;
        Vec3d light = new Vec3d(b.m.x(), b.m.y(), b.m.z()), mouth = e.getLerpedPos(delta).add(0, 0.12, 0), from = home ? mouth : light, to = home ? light : mouth;
        float u = home ? 1 - (1 - k) * (1 - k) : k * k;
        double far = from.distanceTo(to), side = MathHelper.sin(k * MathHelper.PI) * Math.min(0.9, far * 0.1);
        Vec3d at = from.lerp(to, u).add(0, side * (home ? 1.6 : 0.5), 0), zero = at.subtract(cam);
        int color = b.m.a() > 0.5f ? SOUL : WARM;
        MatrixStack m = new MatrixStack();
        m.translate(zero.x, zero.y, zero.z);
        float shown = home ? 1 - ease((k - 0.8f) / 0.2f) * 0.6f : Math.min(1, k * 6);
        Metal.draw(m, buffers, Liquid.BRIGHT, 1, o -> {
            o.spot(new float[]{0, 0, 0}, 0.75f * shown, color, 0.8f);
            o.spot(new float[]{0, 0, 0}, 0.24f * shown, 0xFFF6DC, 1);
        });
        if (home) return;
        Vector3f back = to.subtract(from).normalize().toVector3f();
        Liquid.draw(m, buffers, Liquid.BRIGHT, time, 1.2f, 1, q -> {
            for (int s = 0; s < 3; s++) { // три пальці тримають здобич і тягнуть
                Vector3f[] c = new Vector3f[9];
                float[] r = new float[9];
                for (int i = 0; i < 9; i++) {
                    float t = i / 8f, a = s * 2.094f + t * 4 + time * 0.5f, wide = 0.15f * (1 - t * 0.6f);
                    c[i] = new Vector3f(back).mul(t * 0.95f - 0.1f).add(MathHelper.cos(a) * wide, MathHelper.sin(a) * wide, MathHelper.sin(a + 1) * wide * 0.7f);
                    r[i] = 0.034f * (0.3f + 0.7f * t);
                }
                q.tube(c, r, 5, 0.98f, 0.9f, 0.06f);
            }
        });
    }

    /** Спалах: промені, куля світла, кільце землею й обірвані клапті темряви. */
    private static void flare(Bite b, float delta, float time, Vec3d cam, VertexConsumerProvider buffers) {
        float k = MathHelper.clamp((b.age + delta) / b.m.ticks(), 0, 1), fade = (1 - k) * (1 - k), out = 1 - (1 - k) * (1 - k) * (1 - k), R = b.m.a();
        MatrixStack m = new MatrixStack();
        m.translate(b.m.x() - cam.x, b.m.y() - cam.y, b.m.z() - cam.z);
        int rays = 16 + Math.min(20, Math.round(b.m.b()));
        Metal.draw(m, buffers, Liquid.BRIGHT, 1, o -> {
            o.spot(new float[]{0, 1, 0}, R * 0.55f * (0.35f + out), 0xFFD08A, fade);
            o.spot(new float[]{0, 1, 0}, R * 0.26f * (0.5f + out), 0xFFFBEA, fade);
            for (int i = 0; i < rays; i++) {
                float a = i * 2.39996f, up = MathHelper.sin(i * 1.7f) * 0.62f + 0.25f, flat = MathHelper.sqrt(Math.max(0.05f, 1 - up * up)), far = R * out * (0.6f + 0.4f * ((i * 37 % 10) / 10f)), in = far * (0.25f + 0.6f * k);
                float[] c = {MathHelper.cos(a) * flat, up, MathHelper.sin(a) * flat};
                o.beam(new float[]{c[0] * in, 1 + c[1] * in, c[2] * in}, new float[]{c[0] * far, 1 + c[1] * far, c[2] * far}, 0.5f * fade + 0.05f, i % 3 == 0 ? 0xFFF1CC : 0xFFB45E, fade);
            }
            for (int i = 0; i < 40; i++) {
                float a = i * MathHelper.TAU / 40, z = a + MathHelper.TAU / 40, r = R * out;
                o.beam(new float[]{MathHelper.cos(a) * r, 0.12f, MathHelper.sin(a) * r}, new float[]{MathHelper.cos(z) * r, 0.12f, MathHelper.sin(z) * r}, 0.55f * fade + 0.05f, 0xFFDFA0, fade);
            }
        });
        Liquid.draw(m, buffers, Liquid.BRIGHT, time, 0.8f, 1, q -> {
            for (int i = 0; i < 12; i++) {
                float a = i * 2.4f, far = R * 0.62f * out, h = 1.2f * MathHelper.sin(k * MathHelper.PI) * (0.4f + (i % 4) * 0.22f), s = 0.13f * fade + 0.004f;
                Vector3f[] c = new Vector3f[5];
                float[] r = new float[5];
                for (int j = 0; j < 5; j++) {
                    float t = j / 4f, d = far * (1 - 0.24f * t);
                    c[j] = new Vector3f(MathHelper.cos(a + t * 0.2f) * d, 0.1f + h * (1 - 0.3f * t), MathHelper.sin(a + t * 0.2f) * d);
                    r[j] = s * (1 - t) + 0.003f;
                }
                q.tube(c, r, 5, 0.95f, 0.3f, 0.03f);
            }
        });
    }

    /** Хто стояв поруч, той на мить осліп. */
    static void overlay(DrawContext ctx, float delta) {
        float a = MathHelper.lerp(delta, lastBlind, blind);
        if (a > 0.01f) ctx.fill(0, 0, ctx.getScaledWindowWidth(), ctx.getScaledWindowHeight(), (int) (255 * a) << 24 | 0xFFF4DA);
    }
}
