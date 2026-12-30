package ua.shadowself.client;

import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import org.joml.Vector3f;
import ua.shadowself.ModSounds;
import ua.shadowself.Net;
import ua.shadowself.ShadowSelf;
import ua.shadowself.Still;
import ua.shadowself.mixin.client.GameRendererAccessor;

import java.util.HashSet;
import java.util.Set;

/** Зупинена мить на екрані: світ блякне, звуки глухнуть, стрілки годинника завмирають, а хвиля біжить від тебе й назад. */
public final class Halt {
    private static final Identifier SHADE = ShadowSelf.id("shaders/post/still.json");
    private static final Set<Integer> HELD = new HashSet<>();
    private static float gray, lastGray;
    private static int age = -1;
    private static boolean shaded, hushed, blind;

    private Halt() {
    }

    static void clear() {
        Still.seen = null;
        HELD.clear();
        gray = lastGray = 0;
        age = -1;
        shaded = hushed = false;
    }

    static void receive(MinecraftClient mc, Net.Stop m) {
        if (mc.world == null) return;
        Still.seen = new Still.Moment(mc.world, m.at(), m.owner(), mc.world.getTime() + m.ticks());
        age = 0;
        HELD.clear();
        mc.getSoundManager().pauseAll();
        hushed = true;
        if (mc.player != null) mc.player.playSound(ModSounds.FLOW_IN, 1, 0.5f);
    }

    /** Чи стоїть мить просто зараз. */
    public static boolean on() {
        MinecraftClient mc = MinecraftClient.getInstance();
        return Still.seen != null && mc.world == Still.seen.w() && mc.world.getTime() < Still.seen.until();
    }

    static void tick(MinecraftClient mc) {
        lastGray = gray;
        if (Still.seen == null && gray <= 0) return;
        boolean on = on();
        gray = MathHelper.clamp(gray + (on ? 0.14f : -0.12f), 0, 1);
        if (age >= 0) age++;
        if (on) {
            for (Entity e : mc.world.getEntities()) if (Still.holds(e)) {
                if (HELD.add(e.getId())) settle(e);
                if (e instanceof LivingEntity l && l.hurtTime > 0) l.hurtTime--; // червоніє від удару, але не назавжди
            }
            if (age % 20 == 10 && mc.player != null) mc.player.playSound(ModSounds.HEARTBEAT, 0.9f, 0.7f);
        } else {
            if (hushed) {
                mc.getSoundManager().resumeAll();
                hushed = false;
                if (mc.player != null) mc.player.playSound(ModSounds.BURST, 0.6f, 1.5f);
                age = 0;
            }
            if (gray <= 0) {
                Still.seen = null;
                age = -1;
            }
        }
        shade(mc);
    }

    /** Завмер там, де стоїть: без цього тіло тремтіло б між двома останніми тіками. */
    private static void settle(Entity e) {
        e.resetPosition();
        if (e instanceof LivingEntity l) {
            l.prevBodyYaw = l.bodyYaw;
            l.prevHeadYaw = l.headYaw;
            l.lastHandSwingProgress = l.handSwingProgress;
        }
    }

    private static void shade(MinecraftClient mc) {
        GameRendererAccessor r = (GameRendererAccessor) mc.gameRenderer;
        if (gray > 0 && mc.gameRenderer.getPostProcessor() == null) {
            if (blind) return;
            r.shadowself$post(SHADE);
            shaded = mc.gameRenderer.getPostProcessor() != null;
            blind = !shaded; // не завантажився: мить стане й так, лише без сірості
        }
        if (!shaded) return;
        if (gray <= 0) {
            mc.gameRenderer.disablePostProcessor();
            shaded = false;
        } else if (mc.gameRenderer.getPostProcessor() != null) mc.gameRenderer.getPostProcessor().setUniforms("Saturation", 1 - 0.88f * gray);
    }

    // ---- Хвиля й годинник ----

    static void render(WorldRenderContext ctx) {
        if (Still.seen == null || age < 0 || ctx.consumers() == null) return;
        MinecraftClient mc = MinecraftClient.getInstance();
        float delta = ctx.tickCounter().getTickDelta(false), t = age + delta;
        if (t > 22) return;
        boolean out = on();
        float k = t / 22, far = (out ? 1 - (1 - k) * (1 - k) : (1 - k) * (1 - k)) * 34, fade = out ? 1 - k : k < 0.15f ? k / 0.15f : 1 - k * 0.6f;
        Vec3d cam = ctx.camera().getPos(), at = Still.seen.at();
        MatrixStack m = new MatrixStack();
        m.translate(at.x - cam.x, at.y - cam.y, at.z - cam.z);
        float time = mc.world.getTime() % 100000 + delta;
        Liquid.draw(m, ctx.consumers(), Liquid.BRIGHT, time, 1.4f, 0xCDB2FF, 1, q -> {
            for (int ring = 0; ring < 2; ring++) {
                int n = 47;
                Vector3f[] c = new Vector3f[n];
                float[] r = new float[n];
                float d = Math.max(0.1f, far * (ring == 0 ? 1 : 0.82f));
                for (int i = 0; i < n; i++) {
                    float a = i * MathHelper.TAU / (n - 1);
                    c[i] = new Vector3f(MathHelper.cos(a) * d, 0.35f + 0.2f * MathHelper.sin(a * 7 + time * 0.4f) + ring * 0.5f, MathHelper.sin(a) * d);
                    r[i] = (ring == 0 ? 0.24f : 0.1f) * fade + 0.004f;
                }
                q.tube(c, r, 6, 0.96f, 0.96f, 0.04f);
            }
        });
    }

    /** Циферблат угорі: одна стрілка стоїть, друга відраховує, скільки ще. */
    static void overlay(DrawContext ctx, float delta) {
        float a = MathHelper.lerp(delta, lastGray, gray);
        if (a < 0.01f || Still.seen == null) return;
        MinecraftClient mc = MinecraftClient.getInstance();
        int w = ctx.getScaledWindowWidth(), h = ctx.getScaledWindowHeight(), edge = (int) (120 * a) << 24 | 0x080414;
        ctx.fillGradient(0, 0, w, h / 4, edge, 0x00080414);
        ctx.fillGradient(0, h - h / 4, w, h, 0x00080414, edge);
        if (mc.options.hudHidden || !on()) return;
        float left = Math.min(1, (Still.seen.until() - mc.world.getTime() - delta) / Still.LASTS), x = w / 2f, y = 34;
        ctx.draw();
        int veil = (int) (255 * a) << 24;
        Shapes.ring(ctx, x, y, 0, 15, (int) (150 * a) << 24 | 0x120A22);
        Shapes.arc(ctx, x, y, 15, 17.5f, MathHelper.clamp(left, 0, 1), veil | 0xE2CCFF);
        for (int i = 0; i < 12; i++) {
            float t = i * MathHelper.TAU / 12, r = i % 3 == 0 ? 1.3f : 0.7f;
            Shapes.ring(ctx, x + MathHelper.sin(t) * 11.5f, y - MathHelper.cos(t) * 11.5f, 0, r, veil | 0xB58CF0);
        }
        float hand = -MathHelper.clamp(left, 0, 1) * MathHelper.TAU;
        Shapes.stream(ctx, x, y, x + MathHelper.sin(hand) * 10.5f, y - MathHelper.cos(hand) * 10.5f, 0, 1.1f, veil | 0xFFE9C4, 0, 0);
        Shapes.stream(ctx, x, y, x + 4.5f, y - 4.5f, 0, 1.3f, veil | 0xCFA8FF, 0, 0);
    }
}
