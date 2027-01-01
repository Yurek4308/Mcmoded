package ua.shadowself.client;

import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.resource.language.I18n;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.Entity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import ua.shadowself.Dice;
import ua.shadowself.Net;
import ua.shadowself.Slant;

import java.util.ArrayList;
import java.util.List;

/** Кості котяться по землі, стукають, завмирають гранню догори, а на екрані з'являється нове правило й скільки йому ще лишилось. */
public final class Roll {
    private static final int LIES = 78;

    private static final class Cast {
        final Net.Roll m;
        Vec3d from;
        int age;

        Cast(Net.Roll m, Vec3d from) {
            this.m = m;
            this.from = from;
        }
    }

    private static final List<Cast> ALL = new ArrayList<>();
    private static int rule = -1, twist = -1, left, whole;
    private static float shown, lastShown;
    private static int keep = -1, keepDark;
    /** Що зараз на екрані: для перевірки. */
    public static int drawn;

    private Roll() {
    }

    public static int rule() {
        return rule;
    }

    public static int twist() {
        return twist;
    }

    static void clear() {
        ALL.clear();
        rule = twist = keep = -1;
        shown = lastShown = 0;
    }

    static void add(Net.Roll m) {
        MinecraftClient mc = MinecraftClient.getInstance();
        Entity e = mc.world == null ? null : mc.world.getEntityById(m.who());
        Vec3d at = new Vec3d(m.x(), m.y(), m.z());
        ALL.add(new Cast(m, e == null ? at.add(0, 1, 0) : e.getPos().add(Vec3d.fromPolar(0, e.getYaw() + 28).multiply(0.45)).add(0, e.getStandingEyeHeight() - 0.45, 0)));
    }

    static void set(Net.Rule m) {
        rule = m.rule();
        twist = m.twist();
        if (twist >= 0) keepDark = twist;
        left = whole = m.ticks();
        if (rule >= 0) keep = rule;
    }

    static void tick(MinecraftClient mc) {
        if (mc.isPaused()) return;
        ALL.removeIf(c -> ++c.age > LIES);
        if (left > 0) left--;
        lastShown = shown;
        shown += ((rule >= 0 ? 1 : 0) - shown) * 0.2f;
    }

    // ---- На землі ----

    private static final Vector3f[] FACES = {new Vector3f(0, 1, 0), new Vector3f(0, 0, 1), new Vector3f(1, 0, 0), new Vector3f(-1, 0, 0), new Vector3f(0, 0, -1), new Vector3f(0, -1, 0)};
    /** Де на грані вічка: пари від -1 до 1. */
    private static final float[][] PIPS = {{0, 0}, {-0.5f, -0.5f, 0.5f, 0.5f}, {-0.55f, -0.55f, 0, 0, 0.55f, 0.55f}, {-0.5f, -0.5f, 0.5f, 0.5f, -0.5f, 0.5f, 0.5f, -0.5f}, {-0.55f, -0.55f, 0.55f, 0.55f, -0.55f, 0.55f, 0.55f, -0.55f, 0, 0}, {-0.5f, -0.58f, -0.5f, 0, -0.5f, 0.58f, 0.5f, -0.58f, 0.5f, 0, 0.5f, 0.58f}};

    static void render(WorldRenderContext ctx) {
        drawn = 0;
        MinecraftClient mc = MinecraftClient.getInstance();
        if (ALL.isEmpty() || mc.world == null || ctx.matrixStack() == null || ctx.consumers() == null) return;
        Vec3d cam = ctx.camera().getPos();
        MatrixStack m = ctx.matrixStack();
        float delta = ctx.tickCounter().getTickDelta(false);
        for (Cast c : ALL) {
            float age = c.age + delta;
            int light = net.minecraft.client.render.WorldRenderer.getLightmapCoordinates(mc.world, BlockPos.ofFloored(c.m.x(), c.m.y() + 0.6, c.m.z()));
            for (int i = 0; i < 2; i++) die(c, i, age, m, ctx, cam, light);
            drawn += 2;
        }
    }

    private static void die(Cast c, int i, float age, MatrixStack m, WorldRenderContext ctx, Vec3d cam, int light) {
        float t = MathHelper.clamp((age - i * 2) / (Dice.ROLL - 3), 0, 1), ease = 1 - (1 - t) * (1 - t), size = 0.15f, seed = c.m.seed() % 97 + i * 31;
        int face = i == 0 ? c.m.a() : c.m.b();
        float yaw = c.m.yaw() * MathHelper.RADIANS_PER_DEGREE, rx = MathHelper.cos(yaw), rz = MathHelper.sin(yaw), off = (i == 0 ? -1 : 1) * (0.3f + 0.1f * MathHelper.sin(seed)), on = 0.25f * MathHelper.sin(seed * 2);
        double x = c.m.x() + rx * off - rz * on, z = c.m.z() + rz * off + rx * on;
        double floor = Slant.top(ctx.world(), new BlockPos.Mutable(), MathHelper.floor(x), MathHelper.floor(c.m.y() + 0.4), MathHelper.floor(z), 1, 3);
        if (Double.isNaN(floor)) floor = c.m.y();
        // Летить із руки, тоді тричі підскакує, щоразу нижче
        float hop = t < 0.34f ? 0 : Math.abs(MathHelper.sin((t - 0.34f) / 0.66f * 3 * MathHelper.PI)) * 0.42f * (float) Math.pow(1 - (t - 0.34f) / 0.66f, 1.3);
        double y = t < 0.34f ? MathHelper.lerp(t / 0.34f, c.from.y, floor + size) + 0.35 * MathHelper.sin(t / 0.34f * MathHelper.PI) : floor + size + hop;
        double px = MathHelper.lerp(ease, c.from.x, x), pz = MathHelper.lerp(ease, c.from.z, z);
        float gone = MathHelper.clamp((age - LIES + 14) / 13, 0, 1);
        Quaternionf q = new Quaternionf().rotationY(seed).mul(new Quaternionf().rotationTo(FACES[face], FACES[0]));
        float spin = (1 - ease) * (13 + 3 * MathHelper.sin(seed * 3));
        q.premul(new Quaternionf().rotationAxis(spin, new Vector3f(rx, 0.35f * MathHelper.sin(seed), rz).normalize()));
        boolean done = t >= 1;
        int hue = i == 0 ? Dice.Rule.values()[c.m.a()].hue : Dice.Twist.values()[c.m.b()].hue;
        m.push();
        m.translate(px - cam.x, y - cam.y - gone * 0.34f, pz - cam.z);
        body(ctx.consumers().getBuffer(BONE), m, light, q, size, i == 1);
        Metal.draw(m, ctx.consumers(), light, 1, o -> {
            for (int f = 0; f < 6; f++) pips(o, q, size, f, done && f == face ? hue : i == 0 ? 0x1A1220 : 0xEDE2FF, done && f == face);
        });
        if (done && gone < 1) { // правило світиться з грані
            float k = MathHelper.clamp((age - Dice.ROLL) / 6, 0, 1) * (1 - gone);
            Metal.draw(m, ctx.consumers(), Liquid.BRIGHT, 1, o -> {
                o.spot(new float[]{0, size, 0}, 0.9f, hue, 0.5f * k);
                o.beam(new float[]{0, size, 0}, new float[]{0, size + 1.1f * k, 0}, 0.24f, hue, 0.4f * k);
            });
        }
        if (age > 8) Liquid.draw(m, ctx.consumers(), light, age, 0.3f, hue, 1, l -> l.puddle(0, (float) -size + 0.012f, 0, 0.26f * MathHelper.clamp((age - 20) / 10, 0, 1) * (1 - gone) + 0.5f * gone * (1 - gone), 0.8f));
        m.pop();
    }

    private static float[] at(Quaternionf q, float x, float y, float z) {
        Vector3f v = q.transform(new Vector3f(x, y, z));
        return new float[]{v.x, v.y, v.z};
    }

    private static final net.minecraft.client.render.RenderLayer BONE = net.minecraft.client.render.RenderLayer.getEntityCutoutNoCull(ua.shadowself.ShadowSelf.id("textures/entity/bone.png"));

    private static void side(net.minecraft.client.render.VertexConsumer out, MatrixStack m, int light, float[] a, float[] b, float[] c, float[] d, int tone) {
        float ux = b[0] - a[0], uy = b[1] - a[1], uz = b[2] - a[2], vx = c[0] - a[0], vy = c[1] - a[1], vz = c[2] - a[2];
        Vector3f n = new Vector3f(uy * vz - uz * vy, uz * vx - ux * vz, ux * vy - uy * vx);
        if (n.x * a[0] + n.y * a[1] + n.z * a[2] < 0) n.negate();
        n.normalize();
        float[][] p = {a, b, c, d};
        for (int i = 0; i < 4; i++) out.vertex(m.peek().getPositionMatrix(), p[i][0], p[i][1], p[i][2]).color(0xFF000000 | tone).texture(i == 1 || i == 2 ? 0.5f : 0, i > 1 ? 0.5f : 0).overlay(net.minecraft.client.render.OverlayTexture.DEFAULT_UV).light(light).normal(m.peek(), n.x, n.y, n.z);
    }

    /** Кістяний кубик зі стертими ребрами: шість граней, дванадцять фасок і вісім кутиків. */
    private static void body(net.minecraft.client.render.VertexConsumer o, MatrixStack m, int light, Quaternionf q, float s, boolean dark) {
        float n = s * 0.78f;
        int bone = dark ? 0x2E2440 : 0xF6EBD2, edge = dark ? 0x57456F : 0xFFFAEC;
        for (Vector3f f : FACES) {
            Vector3f u = new Vector3f(f.y, f.z, f.x), v = new Vector3f(f.z, f.x, f.y);
            float[][] p = new float[4][];
            for (int k = 0; k < 4; k++) {
                float a = (k == 0 || k == 3 ? -1 : 1) * n, b = (k < 2 ? -1 : 1) * n;
                p[k] = at(q, f.x * s + u.x * a + v.x * b, f.y * s + u.y * a + v.y * b, f.z * s + u.z * a + v.z * b);
            }
            side(o, m, light, p[0], p[1], p[2], p[3], bone);
        }
        for (int axis = 0; axis < 3; axis++) for (int k = 0; k < 4; k++) {
            float a = k % 2 == 0 ? 1 : -1, b = k < 2 ? 1 : -1;
            side(o, m, light, edge(q, axis, n, a * s, b * n), edge(q, axis, -n, a * s, b * n), edge(q, axis, -n, a * n, b * s), edge(q, axis, n, a * n, b * s), edge);
        }
        for (int k = 0; k < 8; k++) {
            float a = (k & 1) == 0 ? 1 : -1, b = (k & 2) == 0 ? 1 : -1, c = (k & 4) == 0 ? 1 : -1;
            float[] x = at(q, a * s, b * n, c * n), y = at(q, a * n, b * s, c * n), z = at(q, a * n, b * n, c * s);
            side(o, m, light, x, y, z, z, edge);
        }
    }

    private static float[] edge(Quaternionf q, int axis, float along, float a, float b) {
        return axis == 0 ? at(q, along, a, b) : axis == 1 ? at(q, b, along, a) : at(q, a, b, along);
    }

    private static void pips(Forge.Out o, Quaternionf q, float s, int face, int color, boolean lit) {
        Vector3f f = FACES[face], u = new Vector3f(f.y, f.z, f.x), v = new Vector3f(f.z, f.x, f.y);
        float[] p = PIPS[face];
        float r = s * 0.17f, up = s * 1.012f;
        for (int i = 0; i < p.length; i += 2) {
            float a = p[i] * s, b = p[i + 1] * s;
            float[] mid = at(q, f.x * up + u.x * a + v.x * b, f.y * up + u.y * a + v.y * b, f.z * up + u.z * a + v.z * b), last = null;
            for (int k = 0; k <= 8; k++) {
                float w = k * MathHelper.TAU / 8, c = a + MathHelper.cos(w) * r, d = b + MathHelper.sin(w) * r;
                float[] n = at(q, f.x * up + u.x * c + v.x * d, f.y * up + u.y * c + v.y * d, f.z * up + u.z * c + v.z * d);
                if (last != null) o.face(mid, last, n, n, color, color, color, color, lit ? 1 : 0, 0, Forge.STEEL, null);
                last = n;
            }
        }
    }

    // ---- На екрані ----

    static void hud(DrawContext ctx, float delta) {
        MinecraftClient mc = MinecraftClient.getInstance();
        float a = MathHelper.lerp(delta, lastShown, shown);
        if (a < 0.02f || keep < 0 || mc.player == null || mc.options.hudHidden) return;
        a = a * a * (3 - 2 * a);
        float part = whole == 0 ? 0 : MathHelper.clamp((left - delta) / whole, 0, 1);
        boolean late = left < 200 && rule >= 0 && mc.player.age % 10 < 5;
        Dice.Rule r = Dice.Rule.values()[keep];
        Dice.Twist u = Dice.Twist.values()[MathHelper.clamp(keepDark, 0, 5)];
        face(ctx, mc.player.age + delta, 74, a, r.hue, r.id(), keep, part, late, false);
        face(ctx, mc.player.age + delta, 106, Math.max(0, a * 1.25f - 0.25f), u.hue, u.id(), keepDark, part, late, true);
    }

    /** Грань, назва правила й коло, що спливає. */
    private static void face(DrawContext ctx, float time, float y, float a, int hue, String id, int face, float part, boolean late, boolean dark) {
        if (a < 0.02f) return;
        String name = I18n.translate("dice.shadowself." + id);
        float x = ctx.getScaledWindowWidth() - 24 + 90 * (1 - a), wide = Type.BODY.width(name, 10);
        int field = dark ? 0xFF2E2440 : 0xFFF1E7CF;
        ctx.draw();
        Shapes.pane(ctx, x - 24 - wide, y - 12, wide + 20, 24, time);
        Type.BODY.draw(ctx, name, x - 17 - wide, y + 3.4f, 10, 0xFF000000 | hue);
        Shapes.ring(ctx, x, y, 0, 18, 0xC0100820, 0x00100820);
        Shapes.ring(ctx, x, y, 12.6f, 15, 0xFF1C1034);
        Shapes.arc(ctx, x, y, 12.6f, 15, part, late ? 0xFFFFFFFF : 0xFF000000 | hue);
        for (int i = 0; i < 4; i++) Shapes.ring(ctx, x + (i % 2 == 0 ? -4.6f : 4.6f), y + (i < 2 ? -4.6f : 4.6f), 0, 3.4f, field);
        ctx.fill(Math.round(x - 8), Math.round(y - 5), Math.round(x + 8), Math.round(y + 5), field);
        ctx.fill(Math.round(x - 5), Math.round(y - 8), Math.round(x + 5), Math.round(y + 8), field);
        ctx.draw();
        float[] p = PIPS[face];
        for (int i = 0; i < p.length; i += 2) Shapes.ring(ctx, x + p[i] * 8.4f, y + p[i + 1] * 8.4f, 0, 1.75f, dark ? 0xFFF3EAFF : 0xFF2A1830);
    }
}
