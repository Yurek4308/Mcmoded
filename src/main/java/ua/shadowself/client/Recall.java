package ua.shadowself.client;

import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.text.Text;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;
import ua.shadowself.AbyssLand;
import ua.shadowself.AbyssWorks;
import ua.shadowself.Net;

import java.util.List;

/** Спогади очима гравця: краплі, з яких вони починаються, сліди на траві, дзвін, що чекає, полум'я лампи й числа на плитах. */
public final class Recall {
    static final String[] NAMES = {"yar", "vilha", "hlod", "tur", "veres"};
    private static final int WARM = 0xFFD28A, PALE = 0xFFF0CC;
    private static int memory = -1, a, b;
    /** Плавний хід того, що сервер надсилає ривками, і тепло всього екрана. */
    private static float run, lastRun, warm, lastWarm;
    private static final float[] HUSH = new float[AbyssWorks.STONES];

    private static final RenderLayer STEP = RenderLayer.getEntityTranslucentEmissive(ua.shadowself.ShadowSelf.id("textures/entity/footprint.png"));

    private Recall() {
    }

    /** Спалах: скільки він ще сліпить і чи вдалося сховатись. */
    private static float blind, glare;
    private static boolean hidden;

    static void receive(Net.Trial m) {
        if (m.memory() == ua.shadowself.Depths.FLASH) {
            hidden = m.a() <= 0;
            blind = 1;
            return;
        }
        if (m.memory() != memory) {
            run = lastRun = m.a() / 10f;
            java.util.Arrays.fill(HUSH, 0);
        }
        memory = m.memory();
        a = m.a();
        b = m.b();
        Twin.busy = memory >= 0;
    }

    static void clear() {
        memory = -1;
        warm = lastWarm = blind = glare = 0;
    }

    /** Котрий спогад триває: для перевірки в грі. */
    public static int current() {
        return memory;
    }

    static void tick(MinecraftClient client) {
        if (memory >= 0 && !AbyssSea.here(client.world)) memory = -1;
        lastWarm = warm;
        warm += ((memory >= 0 ? 1 : 0) - warm) * 0.06f;
        lastRun = run;
        blind = Math.max(0, blind - (hidden ? 0.07f : 0.032f));
        float want = 0;
        if (AbyssSea.here(client.world) && client.player != null && client.player.getY() < AbyssLand.DOME_TOP) for (ua.shadowself.FirstLight e : client.world.getEntitiesByClass(ua.shadowself.FirstLight.class, client.player.getBoundingBox().expand(60), e -> true))
            if (e.windup() > 0 && e.doing() == ua.shadowself.FirstLight.Trick.FLASH) want = 1 - e.windup() / (float) e.doing().warn;
        glare += (want * want - glare) * 0.3f;
        if (memory == AbyssLand.YAR) run += MathHelper.clamp(a / 10f - run, -2, 2) * 0.25f;
        if (memory == AbyssLand.VERES) for (int i = 0; i < HUSH.length; i++) HUSH[i] += ((i < a ? 1 : 0) - HUSH[i]) * 0.2f;
    }

    /** Чужа мить тепліша за Безодню: краї екрана беруться старим золотом, а коли біда - жаром. */
    static float warmth(float delta) {
        return MathHelper.lerp(delta, lastWarm, warm);
    }

    static boolean alarm() {
        return memory == AbyssLand.VERES && b == 1 || memory == AbyssLand.YAR && b < 35 || memory == AbyssLand.TUR && a <= 2;
    }

    static void render(WorldRenderContext ctx) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (!AbyssSea.here(ctx.world()) || ctx.matrixStack() == null || ctx.consumers() == null || mc.player == null) return;
        MatrixStack m = ctx.matrixStack();
        Vec3d cam = ctx.camera().getPos();
        float delta = ctx.tickCounter().getTickDelta(false), time = ctx.world().getTime() % 100000 + delta;
        for (int i = 0; i < 5; i++) if (memory != i) drop(ctx, m, cam, i, time);
        switch (memory) {
            case AbyssLand.YAR -> steps(ctx, m, cam, MathHelper.lerp(delta, lastRun, run), time);
            case AbyssLand.VILHA -> bell(ctx, m, cam, time);
            case AbyssLand.HLOD -> thin(ctx, m, cam, time);
            case AbyssLand.TUR -> lamp(ctx, m, cam, time);
            case AbyssLand.VERES -> stones(ctx, m, cam, time);
            default -> {
            }
        }
    }

    private static void drop(WorldRenderContext ctx, MatrixStack m, Vec3d cam, int i, float time) {
        double[] s = AbyssWorks.start(i);
        double far = cam.distanceTo(new Vec3d(s[0], s[1] + 1, s[2]));
        if (far > 110) return;
        boolean done = Shore.has(i);
        float beat = MathHelper.sin(time * 0.06f + i), big = done ? 0.42f : 0.62f;
        m.push();
        m.translate(s[0] - cam.x, s[1] + 1.35 + 0.1 * beat - cam.y, s[2] - cam.z);
        Liquid.draw(m, ctx.consumers(), LightmapTextureManager.MAX_LIGHT_COORDINATE, time + i * 90, done ? 0.7f : 1.2f, Liquid.GOLD, 1, q -> q.orb(0, 0, 0, big * (1 + 0.04f * beat), 1));
        Metal.draw(m, ctx.consumers(), Liquid.BRIGHT, 1, o -> {
            if (!done) {
                o.spot(new float[]{0, 0, 0}, 3.4f + 0.3f * beat, WARM, 0.32f);
                o.beam(new float[]{0, -1.3f, 0}, new float[]{0, 26, 0}, 0.5f, WARM, 0.16f); // здалеку видно, куди йти
            }
            for (int k = 0; k < 5; k++) { // краплі, що кружляють і стікають угору
                float t = (time * 0.012f + k * 0.2f) % 1, w = k * 2.5f + time * 0.03f, r = 0.75f * (1 - 0.6f * t);
                o.spot(new float[]{MathHelper.cos(w) * r, -1 + 2.6f * t, MathHelper.sin(w) * r}, 0.17f * MathHelper.sin(t * MathHelper.PI), PALE, 0.9f);
            }
        });
        m.pop();
        float show = MathHelper.clamp((float) (18 - far) / 6, 0, 1);
        if (show <= 0.05f || memory >= 0) return;
        TextRenderer font = MinecraftClient.getInstance().textRenderer;
        m.push();
        m.translate(s[0] - cam.x, s[1] + 2.75 - cam.y, s[2] - cam.z);
        m.multiply(ctx.camera().getRotation());
        m.scale(0.028f, -0.028f, 0.028f);
        int al = (int) (255 * show) << 24;
        text(ctx, font, m, Text.translatable("memory.shadowself." + NAMES[i]), 0, al | (done ? 0xE8D9B0 : WARM));
        text(ctx, font, m, Text.translatable(done ? "memory.shadowself.done" : "memory.shadowself." + NAMES[i] + ".goal"), 11, al | 0xC8B48C);
        m.pop();
    }

    private static void text(WorldRenderContext ctx, TextRenderer font, MatrixStack m, Text t, float y, int color) {
        font.draw(t, -font.getWidth(t) / 2f, y, color, false, m.peek().getPositionMatrix(), ctx.consumers(), TextRenderer.TextLayerType.NORMAL, 0, LightmapTextureManager.MAX_LIGHT_COORDINATE);
    }

    // ---- Яр ----

    /** Босі сліди: найсвіжіші світяться, давні холонуть і гаснуть. */
    private static void steps(WorldRenderContext ctx, MatrixStack m, Vec3d cam, float run, float time) {
        VertexConsumer out = ctx.consumers().getBuffer(STEP);
        Matrix4f at = m.peek().getPositionMatrix();
        int last = (int) (run / 0.8f);
        for (int i = Math.max(1, last - 56); i <= last; i++) {
            float s = i * 0.8f, age = (run - s) / 45, light = (1 - age) * (0.75f + 0.25f * MathHelper.sin(time * 0.2f - i * 0.7f));
            if (light <= 0.02f) continue;
            double[] p = AbyssWorks.walk(s), q = AbyssWorks.walk(s + 0.6);
            float dx = (float) (q[0] - p[0]), dz = (float) (q[2] - p[2]), l = MathHelper.sqrt(dx * dx + dz * dz);
            if (l < 0.01f) continue;
            dx /= l;
            dz /= l;
            float side = i % 2 == 0 ? 0.15f : -0.15f, x = (float) (p[0] - dz * side - cam.x), y = (float) (p[1] + 0.03 - cam.y), z = (float) (p[2] + dx * side - cam.z);
            // Колір холоне: від теплого золота до синього
            float cold = MathHelper.clamp(age * 1.3f, 0, 1);
            int color = (int) (255 * Math.min(1, light * 1.5f)) << 24 | (int) MathHelper.lerp(cold, 255, 130) << 16 | (int) MathHelper.lerp(cold, 255, 130) << 8 | 255;
            float half = 0.3f;
            for (int k = 0; k < 4; k++) {
                float u = k == 1 || k == 2 ? 1 : 0, v = k >= 2 ? 1 : 0, f = half * (1 - 2 * v), w = half * (2 * u - 1);
                out.vertex(at, x + dx * f - dz * w, y, z + dz * f + dx * w).color(color).texture(i % 2 == 0 ? u : 1 - u, v).overlay(OverlayTexture.DEFAULT_UV).light(LightmapTextureManager.MAX_LIGHT_COORDINATE).normal(0, 1, 0);
            }
        }
    }

    /** М'який овал на землі: яскравий посередині, прозорий по краю. */
    private static void sole(VertexConsumer out, Matrix4f at, float x, float y, float z, float dx, float dz, float along, float wide, float r, float g, float b, float light) {
        int n = 10;
        for (int i = 0; i < n; i++) {
            float w0 = i * MathHelper.TAU / n, w1 = (i + 1) * MathHelper.TAU / n;
            for (int k = 0; k < 4; k++) {
                float w = k < 2 ? w1 : w0, f = k == 1 || k == 2 ? 1 : 0, u = MathHelper.cos(w) * along * f, v = MathHelper.sin(w) * wide * f;
                out.vertex(at, x + dx * u - dz * v, y, z + dz * u + dx * v).color(r, g, b, f == 0 ? light : 0);
            }
        }
    }

    // ---- Вільга ----

    private static void bell(WorldRenderContext ctx, MatrixStack m, Vec3d cam, float time) {
        if (b > 0) { // натягнута нитка: золото біжить від дзвона до того, хто влучив
            List<int[]> line = AbyssWorks.thread(b - 1);
            Metal.draw(m, ctx.consumers(), Liquid.BRIGHT, 1, o -> {
                float[] last = null;
                for (int i = 0; i < line.size(); i += 4) {
                    int[] q = line.get(i);
                    float[] p = {(float) (q[0] + 0.5 - cam.x), (float) (q[1] + 1.06 - cam.y), (float) (q[2] + 0.5 - cam.z)};
                    if (last != null) {
                        float run = (float) Math.pow(0.5 + 0.5 * MathHelper.sin(i * 0.16f + time * 0.24f), 4);
                        o.beam(last, p, 0.55f, WARM, 0.3f + 0.4f * run);
                        o.beam(last, p, 0.13f, PALE, 0.8f);
                    }
                    last = p;
                }
            });
        }
        if (a < 0 || a >= AbyssLand.PADS) return;
        int[] q = AbyssWorks.bell(a);
        m.push();
        m.translate(q[0] + 0.5 - cam.x, q[1] + 0.5 - cam.y, q[2] + 0.5 - cam.z);
        float far = (float) Math.sqrt(cam.squaredDistanceTo(q[0], q[1], q[2])), wide = 0.05f + far * 0.0025f;
        Metal.draw(m, ctx.consumers(), Liquid.BRIGHT, 1, o -> {
            o.spot(new float[]{0, 0, 0}, 3.6f + 0.5f * MathHelper.sin(time * 0.15f), WARM, 0.5f);
            o.beam(new float[]{0, 1.4f, 0}, new float[]{0, 30, 0}, 0.4f, WARM, 0.2f);
            for (int k = 0; k < 2; k++) {
                float t = (time * 0.018f + k * 0.5f) % 1, r = 1 + 2.4f * t;
                ring(o, m, ctx, r, wide, WARM, 0.8f * (1 - t));
            }
        });
        m.pop();
    }

    /** Коло, завжди лицем до ока. */
    private static void ring(Forge.Out o, MatrixStack m, WorldRenderContext ctx, float r, float wide, int color, float power) {
        var turn = ctx.camera().getRotation();
        float[] last = null;
        for (int i = 0; i <= 26; i++) {
            float w = i * MathHelper.TAU / 26;
            var v = turn.transform(new org.joml.Vector3f(MathHelper.cos(w) * r, MathHelper.sin(w) * r, 0));
            float[] p = {v.x, v.y, v.z};
            if (last != null) o.beam(last, p, wide, color, power);
            last = p;
        }
    }

    // ---- Глод ----

    private static void thin(WorldRenderContext ctx, MatrixStack m, Vec3d cam, float time) {
        VertexConsumer out = ctx.consumers().getBuffer(RenderLayer.getLightning());
        int y = AbyssLand.memory(AbyssLand.HLOD).top() + 1;
        for (int i = 0; i < AbyssWorks.PLATES; i++) {
            int[] q = AbyssWorks.plate(i);
            boolean broken = (a >> i & 1) != 0;
            float t = (time * 0.02f + i * 0.17f) % 1, k = broken ? 0.5f : 0.4f + 0.2f * MathHelper.sin(time * 0.1f + i);
            for (int j = 0; j < 2; j++) {
                m.push();
                m.translate(q[0] + 0.5 - cam.x, y + 0.03 + j * 0.01 - cam.y, q[1] + 0.5 - cam.z);
                float r = j == 0 ? 2.5f : 2.5f * t;
                if (!broken || j == 1) hoop(out, m.peek().getPositionMatrix(), r, 0.16f, broken ? 0.7f : 1, broken ? 0.5f : 0.66f, broken ? 1 : 0.3f, j == 0 ? k : k * (1 - t));
                m.pop();
            }
        }
    }

    private static void hoop(VertexConsumer out, Matrix4f at, float r, float wide, float cr, float cg, float cb, float alpha) {
        int n = 32;
        for (int side = -1; side <= 1; side += 2) for (int i = 0; i < n; i++) for (int k = 0; k < 4; k++) {
            float w = (i + (k < 2 ? 0 : 1)) * MathHelper.TAU / n, q = k == 0 || k == 3 ? r : Math.max(0, r + side * wide);
            out.vertex(at, MathHelper.cos(w) * q, 0, MathHelper.sin(w) * q).color(cr, cg, cb, k == 0 || k == 3 ? alpha : 0);
        }
    }

    // ---- Тур ----

    private static void lamp(WorldRenderContext ctx, MatrixStack m, Vec3d cam, float time) {
        int[] l = AbyssWorks.lamp();
        m.push();
        m.translate(l[0] + 0.5 - cam.x, l[1] + 2.15 - cam.y, l[2] + 0.5 - cam.z);
        Metal.draw(m, ctx.consumers(), Liquid.BRIGHT, 1, o -> {
            float flick = 0.9f + 0.1f * MathHelper.sin(time * 0.9f) * MathHelper.sin(time * 0.37f);
            o.spot(new float[]{0, 0.3f, 0}, (1.6f + a * 0.8f) * flick, 0xFFB45A, 0.2f + 0.08f * a);
            for (int i = 0; i < 5; i++) {
                float w = i * MathHelper.TAU / 5 + time * 0.012f, x = MathHelper.cos(w) * 0.4f, z = MathHelper.sin(w) * 0.4f;
                if (i >= a) { // згасле: лише дим
                    float t = (time * 0.02f + i * 0.2f) % 1;
                    o.smoke(new float[]{x, 0.1f + t * 0.5f, z}, new float[]{x, 0.4f + t, z}, 0.1f, 0.22f, 0x1A1026, 0.5f * (1 - t), 0);
                    continue;
                }
                for (int k = 0; k < 5; k++) {
                    float t = k / 4f, sway = 0.07f * t * MathHelper.sin(time * 0.35f + i * 2 - t * 2.5f);
                    o.spot(new float[]{x + sway, 0.06f + 0.62f * t * flick, z + 0.05f * t * MathHelper.cos(time * 0.29f + i)}, 0.36f * (1 - 0.72f * t), k < 2 ? 0xFFF4D0 : k < 4 ? 0xFFC25A : 0xFF8630, 0.95f - 0.35f * t);
                }
            }
        });
        m.pop();
    }

    // ---- Верес ----

    private static void stones(WorldRenderContext ctx, MatrixStack m, Vec3d cam, float time) {
        TextRenderer font = MinecraftClient.getInstance().textRenderer;
        // Спершу всі кола, тоді всі числа: текст закриває буфер, у який пишуться кола
        VertexConsumer out = ctx.consumers().getBuffer(RenderLayer.getLightning());
        for (int i = 0; i < AbyssWorks.STONES; i++) {
            float h = HUSH[i], beat = 1 + 0.12f * MathHelper.sin(time * 0.18f);
            if (h <= 0.05f && !(i == a && b == 0)) continue;
            int[] q = AbyssWorks.stone(i);
            m.push();
            m.translate(q[0] + 0.5 - cam.x, AbyssWorks.stoneTop(i) + 1.03 - cam.y, q[1] + 0.5 - cam.z);
            hoop(out, m.peek().getPositionMatrix(), i == a ? 1.25f * beat : 1.3f, 0.14f, 1, 0.8f, 0.42f, i == a ? 0.7f : 0.45f * h);
            m.pop();
        }
        for (int i = 0; i < AbyssWorks.STONES; i++) {
            int[] q = AbyssWorks.stone(i);
            float y = AbyssWorks.stoneTop(i) + 1, h = HUSH[i], beat = i == a ? 1 + 0.12f * MathHelper.sin(time * 0.18f) : 1;
            m.push();
            m.translate(q[0] + 0.5 - cam.x, y - cam.y, q[1] + 0.5 - cam.z);
            m.translate(0, 1.15 + 0.08 * MathHelper.sin(time * 0.07f + i), 0);
            m.multiply(ctx.camera().getRotation());
            float s = (i == a ? 0.075f : 0.052f) * beat;
            m.scale(s, -s, s);
            int al = (int) (255 * MathHelper.lerp(h, i == a ? 1 : 0.72f, 0.28f)) << 24;
            Text t = Text.literal(String.valueOf(i + 1));
            font.draw(t, -font.getWidth(t) / 2f, 0, al | (b == 1 ? 0xFF9A7A : i == a ? PALE : 0xCDB9F0), false, m.peek().getPositionMatrix(), ctx.consumers(), TextRenderer.TextLayerType.NORMAL, 0, LightmapTextureManager.MAX_LIGHT_COORDINATE);
            m.pop();
        }
    }

    // ---- Екран ----

    static void overlay(DrawContext ctx, float delta) {
        float k = warmth(delta);
        if (k > 0.01f) ShadowHud.tint(ctx, alarm() ? 0xFF6A2A : 0xE8A850, 0.34f * k * (alarm() ? 1.35f : 1));
        if (glare > 0.01f) ShadowHud.tint(ctx, 0xFFE2A0, 0.9f * glare);
        float b = Math.max(0, blind - delta * 0.03f);
        if (b > 0.01f) ctx.fill(0, 0, ctx.getScaledWindowWidth(), ctx.getScaledWindowHeight(), (int) (255 * Math.min(1, b * b * (hidden ? 0.45f : 1.25f))) << 24 | 0xFFF6E0);
    }
}
