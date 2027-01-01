package ua.shadowself.client;

import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.Entity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import org.joml.Matrix4f;
import ua.shadowself.Hush;
import ua.shadowself.Net;
import ua.shadowself.ShadowSelf;
import ua.shadowself.Slant;

import java.util.ArrayList;
import java.util.List;

/** Кола, що розходяться по землі, наче по воді: кроки Німоти, її замахи й кожен звук, який вона втягує в себе. */
public final class Ripples {
    private static final class Ring {
        final Net.Ripple m;
        /** Хто його втягує: коло біжить до нього й меншає. */
        final Entity to;
        int age;

        Ring(Net.Ripple m, Entity to) {
            this.m = m;
            this.to = to;
        }
    }

    private static final List<Ring> ALL = new ArrayList<>();
    /** Скільки кіл намальовано в останньому кадрі: для перевірки. */
    public static int drawn;

    private Ripples() {
    }

    static void init() {
        Hush.rings = Ripples::add;
    }

    static void add(Net.Ripple m) {
        if (ALL.size() > 160) ALL.remove(0);
        ALL.add(new Ring(m, null));
    }

    /** Звук, що мав би пролунати тут, тече до неї. */
    static void gulp(Vec3d at, Entity to, float size) {
        ALL.add(new Ring(new Net.Ripple(at.x, at.y, at.z, size, 0.15f, 0, 180, 9 + Math.min(14, (int) (at.distanceTo(to.getPos()) * 1.3)), 0xFFE3B0), to));
    }

    static void clear() {
        ALL.clear();
    }

    public static int count() {
        return ALL.size();
    }

    static void tick(MinecraftClient mc) {
        if (!mc.isPaused()) ALL.removeIf(r -> ++r.age >= r.m.life() || r.to != null && r.to.isRemoved());
    }

    static void render(WorldRenderContext ctx) {
        drawn = 0;
        MinecraftClient mc = MinecraftClient.getInstance();
        if (ALL.isEmpty() || mc.world == null || ctx.matrixStack() == null || ctx.consumers() == null) return;
        Vec3d cam = ctx.camera().getPos();
        MatrixStack m = ctx.matrixStack();
        float delta = ctx.tickCounter().getTickDelta(false);
        BlockPos.Mutable b = new BlockPos.Mutable();
        for (Ring r : ALL) {
            Net.Ripple f = r.m;
            float t = (r.age + delta) / f.life();
            if (t >= 1) continue;
            float ease = r.to != null || f.to() == 0 ? t : 1 - (1 - t) * (1 - t), size = f.from() + (f.to() - f.from()) * ease;
            Vec3d at = new Vec3d(f.x(), f.y(), f.z());
            if (r.to != null) at = at.lerp(r.to.getLerpedPos(delta), t * t * (3 - 2 * t));
            if (at.squaredDistanceTo(cam) > 56 * 56) continue;
            boolean shrinks = f.to() < f.from();
            float a = Math.min(1, t * 6) * (shrinks ? 0.35f + 0.65f * t : 1 - t * t) * (r.to != null ? 0.8f * (1 - 0.6f * t) : 1);
            if (a < 0.03f) continue;
            VertexConsumer out = ctx.consumers().getBuffer(GLOW);
            circle(out, m, mc.world, b, at, cam, size, f.yaw(), f.arc(), f.hue(), a, 0.11f + 0.03f * Math.min(4, size));
            if (size > 0.5f) circle(out, m, mc.world, b, at, cam, size * 0.8f, f.yaw(), f.arc(), f.hue(), a * 0.34f, 0.08f + 0.02f * Math.min(4, size));
            drawn++;
        }
    }

    static final RenderLayer GLOW = RenderLayer.getEyes(ShadowSelf.id("textures/entity/gleam.png"));

    /** Коло чи його частина лежить на землі: кожна точка на своїй висоті, а смуга суцільна, без стиків, і завжди розвернута до ока. */
    static void circle(VertexConsumer out, MatrixStack matrices, World w, BlockPos.Mutable b, Vec3d at, Vec3d cam, float r, float yaw, float arc, int hue, float a, float wide) {
        boolean whole = arc >= 179;
        int n = MathHelper.clamp(Math.round((whole ? 1 : arc / 180) * (16 + r * 7)), 6, 72);
        float a0 = (float) Math.toRadians(yaw - arc), step = (float) Math.toRadians(2 * arc / n);
        float ox = (float) (at.x - cam.x), oy = (float) (at.y - cam.y), oz = (float) (at.z - cam.z), high = 0;
        boolean was = false;
        float px = 0, py = 0, pz = 0, qx = 0, qy = 0, qz = 0;
        int last = 0;
        Matrix4f m = matrices.peek().getPositionMatrix();
        for (int i = 0; i <= n; i++) {
            float q = a0 + step * i, x = -MathHelper.sin(q) * r, z = MathHelper.cos(q) * r;
            double y = Slant.top(w, b, MathHelper.floor(at.x + x), MathHelper.floor(at.y + 0.4), MathHelper.floor(at.z + z), 1, 3);
            if (Double.isNaN(y) || Math.abs(y - at.y) > 2.2) {
                was = false;
                continue;
            }
            float up = (float) (y - at.y) + 0.035f, vx = x + ox, vy = up + oy, vz = z + oz, far = MathHelper.sqrt(vx * vx + vy * vy + vz * vz) + 1e-4f;
            if (was && Math.abs(up - high) > 1.3f) was = false;
            // Упоперек: до ока перпендикулярно й до кола теж
            float tx = -MathHelper.cos(q), tz = -MathHelper.sin(q), sx = -tz * vy, sy = tz * vx - tx * vz, sz = tx * vy, len = MathHelper.sqrt(sx * sx + sy * sy + sz * sz) + 1e-5f, half = wide / 2 / len, lift = Math.min(0.03f, far * 0.2f) / far;
            vx -= vx * lift;
            vy -= vy * lift;
            vz -= vz * lift;
            float edge = a * (whole ? 1 : MathHelper.clamp(Math.min(i, n - i) / (n * 0.22f), 0, 1));
            int c = 0xFF000000 | (int) (Math.min(1, edge) * (hue >> 16 & 255)) << 16 | (int) (Math.min(1, edge) * (hue >> 8 & 255)) << 8 | (int) (Math.min(1, edge) * (hue & 255));
            float ax = vx - sx * half, ay = vy - sy * half, az = vz - sz * half, bx = vx + sx * half, by = vy + sy * half, bz = vz + sz * half;
            if (was) {
                // Лицем до ока: шар світіння зворотного боку не малює
                point(out, m, px, py, pz, last, 0);
                point(out, m, ax, ay, az, c, 0);
                point(out, m, bx, by, bz, c, 0.5f);
                point(out, m, qx, qy, qz, last, 0.5f);
            }
            px = ax;
            py = ay;
            pz = az;
            qx = bx;
            qy = by;
            qz = bz;
            last = c;
            high = up;
            was = true;
        }
    }

    private static void point(VertexConsumer out, Matrix4f m, float x, float y, float z, int c, float u) {
        out.vertex(m, x, y, z).color(c).texture(u, 0.5f).overlay(OverlayTexture.DEFAULT_UV).light(LightmapTextureManager.MAX_LIGHT_COORDINATE).normal(0, 1, 0);
    }
}
