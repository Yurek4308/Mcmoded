package ua.shadowself.client;

import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.Entity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import ua.shadowself.Hush;
import ua.shadowself.Net;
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
            float ease = r.to != null ? t : 1 - (1 - t) * (1 - t), size = f.from() + (f.to() - f.from()) * ease;
            Vec3d at = new Vec3d(f.x(), f.y(), f.z());
            if (r.to != null) at = at.lerp(r.to.getLerpedPos(delta), t * t * (3 - 2 * t));
            if (at.squaredDistanceTo(cam) > 56 * 56) continue;
            boolean shrinks = f.to() < f.from();
            float a = Math.min(1, t * 6) * (shrinks ? 0.35f + 0.65f * t : 1 - t * t) * (r.to != null ? 0.8f * (1 - 0.6f * t) : 1);
            if (a < 0.03f) continue;
            Vec3d from = at;
            m.push();
            m.translate(at.x - cam.x, at.y - cam.y, at.z - cam.z);
            int hue = f.hue();
            Metal.draw(m, ctx.consumers(), LightmapTextureManager.MAX_LIGHT_COORDINATE, 1, o -> {
                circle(o, mc.world, b, from, size, f.yaw(), f.arc(), hue, a, 0.075f + 0.02f * Math.min(4, size));
                if (size > 0.5f) circle(o, mc.world, b, from, size * 0.8f, f.yaw(), f.arc(), hue, a * 0.34f, 0.05f + 0.012f * Math.min(4, size));
            });
            m.pop();
            drawn++;
        }
    }

    /** Коло чи його частина лежить на землі: кожна точка на своїй висоті. */
    private static void circle(Forge.Out o, World w, BlockPos.Mutable b, Vec3d at, float r, float yaw, float arc, int hue, float a, float wide) {
        boolean whole = arc >= 179;
        int n = MathHelper.clamp(Math.round((whole ? 1 : arc / 180) * (14 + r * 5)), 6, 56);
        float a0 = (float) Math.toRadians(yaw - arc), step = (float) Math.toRadians(2 * arc / n);
        float[] last = null;
        for (int i = 0; i <= n; i++) {
            float q = a0 + step * i, x = -MathHelper.sin(q) * r, z = MathHelper.cos(q) * r;
            double y = Slant.top(w, b, MathHelper.floor(at.x + x), MathHelper.floor(at.y + 0.4), MathHelper.floor(at.z + z), 1, 3);
            boolean off = Double.isNaN(y) || Math.abs(y - at.y) > 2.2;
            float[] p = off ? null : new float[]{x, (float) (y - at.y) + 0.035f, z};
            if (p != null && last != null && Math.abs(p[1] - last[1]) < 1.3f) {
                float edge = whole ? 1 : MathHelper.clamp(Math.min(i, n - i) / (n * 0.22f), 0.15f, 1);
                o.beam(last, p, wide, hue, a * edge);
            }
            last = p;
        }
    }
}
