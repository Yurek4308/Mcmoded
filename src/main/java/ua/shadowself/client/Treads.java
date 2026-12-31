package ua.shadowself.client;

import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.WorldRenderer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;
import net.minecraft.util.math.Vec3d;
import ua.shadowself.Net;
import ua.shadowself.Slant;
import ua.shadowself.Veiled;

import java.util.ArrayList;
import java.util.List;

/** Те, що лежить на землі: сліди, які читає Слідопит, і тінь-палець, що показує другові, куди бити. */
public final class Treads {
    private static final class Mark {
        final Net.Tread m;
        int age, gone = -1;

        Mark(Net.Tread m) {
            this.m = m;
        }
    }

    private static final List<Mark> ALL = new ArrayList<>();
    private static Net.Way way;
    private static int wayAge, clock;
    /** Скільки слідів і пальців намальовано в останньому кадрі: для перевірки. */
    public static int drawn, fingers;

    private Treads() {
    }

    static void receive(Net.Tread m) {
        if (m.life() > 0) {
            if (ALL.size() > 500) ALL.remove(0);
            ALL.add(new Mark(m));
            return;
        }
        for (Mark p : ALL) if (p.gone < 0 && p.m.at().squaredDistanceTo(m.at()) < m.depth() * m.depth()) p.gone = 0; // замело
    }

    static void receive(Net.Way m) {
        way = m;
        wayAge = 0;
    }

    static void clear() {
        ALL.clear();
        way = null;
    }

    public static int count() {
        return ALL.size();
    }

    static void tick(MinecraftClient mc) {
        if (mc.isPaused()) return;
        clock++;
        ALL.removeIf(p -> ++p.age > p.m.life() || p.gone >= 0 && ++p.gone > 14);
        if (way != null && ++wayAge > way.ticks()) way = null;
    }

    static void render(WorldRenderContext ctx) {
        drawn = fingers = 0;
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.world == null || ctx.matrixStack() == null || ctx.consumers() == null) return;
        Vec3d cam = ctx.camera().getPos();
        MatrixStack m = ctx.matrixStack();
        float delta = ctx.tickCounter().getTickDelta(false), time = clock + delta;
        for (Mark p : ALL) {
            Net.Tread f = p.m;
            if (cam.squaredDistanceTo(f.at()) > 44 * 44) continue;
            float a = Math.min(1, (p.age + delta) / 3) * MathHelper.clamp((f.life() - p.age - delta) / 80, 0, 1) * (p.gone < 0 ? 1 : 1 - (p.gone + delta) / 15);
            if (a < 0.03f) continue;
            float fresh = MathHelper.clamp(1 - (p.age + delta) / 70, 0, 1);
            m.push();
            m.translate(f.x() - cam.x, f.y() + 0.014 + 0.0007 * Math.floorMod(Float.floatToIntBits((float) (f.x() * 7 + f.z() * 13)), 9) - cam.y, f.z() - cam.z);
            m.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(-f.yaw()));
            Metal.draw(m, ctx.consumers(), WorldRenderer.getLightmapCoordinates(mc.world, BlockPos.ofFloored(f.x(), f.y() + 0.3, f.z())), 1, o -> sole(o, f.side(), a, f.depth(), fresh));
            m.pop();
            drawn++;
        }
        for (Entity e : mc.world.getEntities()) if (e instanceof Veiled v && v.isAlive() && v.seer() != null && mc.world.getPlayerByUuid(v.seer()) instanceof PlayerEntity p && p.isAlive() && p.squaredDistanceTo(cam) < 48 * 48) {
            Vec3d from = p.getLerpedPos(delta), to = Veiled.finger(p, delta);
            finger(mc, m, ctx.consumers(), cam, from, to, time, 0x9CD0FF, v.held(), 1);
            fingers++;
        }
        if (way != null && mc.player != null) {
            Vec3d from = mc.player.getLerpedPos(delta), to = new Vec3d(way.x(), way.y(), way.z()).subtract(from).multiply(1, 0, 1);
            double far = to.length();
            if (far > 1.5) {
                float k = Math.min(1, Math.min(wayAge + 6, way.ticks() - wayAge + 1) / 6f);
                finger(mc, m, ctx.consumers(), cam, from, from.add(to.normalize().multiply(Math.min(far, 4.2))), time, 0xB98CFF, 0, k);
                fingers++;
            }
        }
    }

    /** Підошва й підбор. Свіжий слід жевріє бурштином: саме так його бачить він. */
    private static void sole(Forge.Out o, float side, float a, float depth, float fresh) {
        int c = 0xFF05040A;
        float dark = 0.8f * a * Math.min(1, 0.45f + 0.5f * depth), s = 0.9f + 0.12f * depth;
        float[][] row = {{-0.052f, -0.155f, 0.05f}, {-0.058f, -0.075f, 0.055f}, {-0.05f, -0.03f, 0.044f}, {-0.066f, 0.05f, 0.062f}, {-0.064f, 0.13f, 0.066f}, {-0.03f, 0.185f, 0.04f}};
        for (int i = 0; i + 1 < row.length; i++) {
            if (i == 1) continue; // проміжок між підбором і підошвою
            float[] p = row[i], q = row[i + 1];
            float x0 = p[0] * side * s, x1 = p[2] * side * s, x2 = q[0] * side * s, x3 = q[2] * side * s, z0 = p[1] * s, z1 = q[1] * s;
            o.smoke(new float[]{(x0 + x1) / 2, 0, z0}, new float[]{(x2 + x3) / 2, 0, z1}, Math.abs(x1 - x0) * 0.62f, Math.abs(x3 - x2) * 0.62f, c & 0xFFFFFF, dark, dark);
        }
        if (fresh > 0.02f) {
            o.beam(new float[]{0, 0.012f, -0.13f * s}, new float[]{0, 0.012f, 0.16f * s}, 0.16f, 0xF2B344, 0.5f * fresh * a);
            o.spot(new float[]{0, 0.03f, 0.17f * s}, 0.16f, 0xFFE2A0, 0.6f * fresh * a);
        }
    }

    /** Тінь руки, що витяглася землею: передпліччя, долоня й один випростаний палець. */
    private static void finger(MinecraftClient mc, MatrixStack m, VertexConsumerProvider buffers, Vec3d cam, Vec3d from, Vec3d to, float time, int hue, float held, float k) {
        Vec3d way = to.subtract(from).multiply(1, 0, 1);
        double far = way.length();
        if (far < 0.6) return;
        way = way.multiply(1 / far);
        Vec3d side = new Vec3d(-way.z, 0, way.x);
        int n = 22;
        float[][] mid = new float[n + 1][];
        BlockPos.Mutable b = new BlockPos.Mutable();
        double y = from.y;
        for (int i = 0; i <= n; i++) {
            float t = i / (float) n;
            double sway = 0.16 * MathHelper.sin(time * 0.09f - t * 5) * t * (1 - t) * 2.4, x = from.x + way.x * far * t + side.x * sway, z = from.z + way.z * far * t + side.z * sway;
            double top = Slant.top(mc.world, b, MathHelper.floor(x), MathHelper.floor(y + 0.6), MathHelper.floor(z), 1, 4);
            if (!Double.isNaN(top) && Math.abs(top - y) < 3) y = top;
            mid[i] = new float[]{(float) (x - from.x), (float) (y - from.y) + 0.03f, (float) (z - from.z)};
        }
        float sx = (float) side.x, sz = (float) side.z, wx = (float) way.x, wz = (float) way.z;
        m.push();
        m.translate(from.x - cam.x, from.y - cam.y, from.z - cam.z);
        Metal.draw(m, buffers, LightmapTextureManager.MAX_LIGHT_COORDINATE, 1, o -> {
            for (int i = 0; i < n; i++) {
                float t = i / (float) n, u = (i + 1) / (float) n;
                o.smoke(mid[i], mid[i + 1], wide(t), wide(u), 0x07060F, 0.86f * k, 0.86f * k);
                if (i % 2 == 0) for (int s = -1; s <= 1; s += 2) o.beam(off(mid[i], sx, sz, wide(t) * 0.52f * s), off(mid[i + 1], sx, sz, wide(u) * 0.52f * s), 0.075f, hue, (0.5f + 0.3f * MathHelper.sin(time * 0.2f - i * 0.7f)) * k);
            }
            float[] tip = mid[n], palm = mid[n - 3];
            for (int i = -1; i <= 2; i++) { // решта пальців підібгані
                if (i == 0) continue;
                float w = i * 0.2f;
                float[] a = off(palm, sx, sz, w), e = {a[0] + wx * 0.34f + sx * w * 0.3f, a[1], a[2] + wz * 0.34f + sz * w * 0.3f};
                o.smoke(a, e, 0.12f, 0.08f, 0x07060F, 0.86f * k, 0.8f * k);
                o.beam(a, e, 0.06f, hue, 0.3f * k);
            }
            o.spot(tip, 0.5f + 0.14f * MathHelper.sin(time * 0.3f), hue, 0.75f * k);
            for (int q = 0; q < 5; q++) o.beam(new float[]{tip[0], tip[1] + q * 0.34f, tip[2]}, new float[]{tip[0], tip[1] + (q + 1) * 0.34f, tip[2]}, 0.16f - q * 0.022f, hue, (0.42f - q * 0.08f) * k); // видно й здалеку, крізь траву
            float ring = (time * 0.045f) % 1;
            for (int q = 0; q < 20; q++) { // по землі розходиться кільце: бий сюди
                float a = q * MathHelper.TAU / 20, e = a + MathHelper.TAU / 20, r = 0.3f + 0.9f * ring;
                o.beam(new float[]{tip[0] + MathHelper.cos(a) * r, tip[1] + 0.01f, tip[2] + MathHelper.sin(a) * r}, new float[]{tip[0] + MathHelper.cos(e) * r, tip[1] + 0.01f, tip[2] + MathHelper.sin(e) * r}, 0.07f, hue, 0.55f * (1 - ring) * k);
            }
            if (held > 0) for (int q = 0; q < 24; q++) { // коло стискається: ще трохи, і спійманий
                float a = q * MathHelper.TAU / 24, e = a + MathHelper.TAU / 24, r = 1.9f - 1.1f * held;
                if (q / 24f > held) break;
                o.beam(new float[]{tip[0] + MathHelper.cos(a) * r, tip[1] + 0.02f, tip[2] + MathHelper.sin(a) * r}, new float[]{tip[0] + MathHelper.cos(e) * r, tip[1] + 0.02f, tip[2] + MathHelper.sin(e) * r}, 0.11f, 0xE6F4FF, 0.9f);
            }
        });
        m.pop();
    }

    private static float wide(float t) {
        return t < 0.72f ? MathHelper.lerp(t / 0.72f, 0.4f, 0.19f) : t < 0.86f ? 0.19f + 0.17f * MathHelper.sin((t - 0.72f) / 0.14f * MathHelper.PI * 0.5f) : MathHelper.lerp((t - 0.86f) / 0.14f, 0.13f, 0.06f);
    }

    private static float[] off(float[] p, float x, float z, float by) {
        return new float[]{p[0] + x * by, p[1], p[2] + z * by};
    }
}
