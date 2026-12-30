package ua.shadowself.client;

import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.resource.language.I18n;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.Entity;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;
import ua.shadowself.Net;
import ua.shadowself.OddShadow;

/** Справа, що триває: табличка вгорі з часом і рахунком, стрілка й промінь туди, куди треба. */
public final class Beam {
    private static Net.Quest now = Net.Quest.NONE, was = Net.Quest.NONE;
    private static float shown, lastShown, pop;
    private static int left;

    private Beam() {
    }

    static void receive(Net.Quest m) {
        if (m.got() > now.got() && m.kind() == now.kind()) pop = 1;
        now = m;
        left = m.left();
        if (m.kind() != 0) was = m;
    }

    static void clear() {
        now = was = Net.Quest.NONE;
        shown = lastShown = 0;
    }

    /** Котра справа зараз на екрані: для перевірки. */
    public static int kind() {
        return now.kind();
    }

    /** Чи лежить поруч чужа тінь, якої ще не торкалися. */
    static boolean odd(ClientPlayerEntity p) {
        return !p.getWorld().getEntitiesByClass(OddShadow.class, p.getBoundingBox().expand(30), s -> s.state() == OddShadow.CAST).isEmpty();
    }

    private static boolean carries() {
        return was.kind() >= Net.Quest.CARRY_BED && was.kind() <= Net.Quest.CARRY_RAY;
    }

    static void tick(MinecraftClient client) {
        lastShown = shown;
        shown = MathHelper.clamp(shown + (now.kind() != 0 ? 0.1f : -0.1f), 0, 1);
        pop = Math.max(0, pop - 0.09f);
        if (now.kind() != 0 && left > 0 && !client.isPaused()) left--;
    }

    // ---- У світі ----

    static void render(WorldRenderContext ctx) {
        float a = MathHelper.lerp(ctx.tickCounter().getTickDelta(false), lastShown, shown);
        if (a <= 0.01f || !was.aims() || ctx.matrixStack() == null || ctx.consumers() == null || was.kind() == Net.Quest.GIANT || was.kind() == Net.Quest.CHILD || was.kind() == Net.Quest.NIGHTMARE) return;
        Vec3d cam = ctx.camera().getPos(), at = new Vec3d(was.x(), was.y(), was.z());
        float time = (ctx.world().getTime() % 100000) + ctx.tickCounter().getTickDelta(false);
        MatrixStack m = ctx.matrixStack();
        m.push();
        m.translate(at.x - cam.x, at.y - cam.y, at.z - cam.z);
        boolean orb = was.kind() == Net.Quest.DRAGON, small = was.kind() == Net.Quest.ORES || was.kind() == Net.Quest.WOLF || was.kind() == Net.Quest.RINGS;
        if (orb) {
            m.multiply(ctx.camera().getRotation());
            for (int i = 0; i < 2; i++) {
                float s = (i == 0 ? 2.1f : 1.2f) * (1 + 0.12f * MathHelper.sin(time * 0.2f + i));
                m.multiply(net.minecraft.util.math.RotationAxis.POSITIVE_Z.rotation(time * (i == 0 ? 0.03f : -0.05f)));
                card(m, ctx, "star", s, (int) (230 * a) << 24 | (i == 0 ? 0xC79CFF : 0xFFE9B0));
            }
        } else if (!small) {
            float far = (float) Math.sqrt(at.squaredDistanceTo(cam)), wide = 0.55f + far * 0.012f, tall = 26 + far * 0.35f;
            float yaw = (float) Math.atan2(cam.x - at.x, cam.z - at.z);
            m.multiply(net.minecraft.util.math.RotationAxis.POSITIVE_Y.rotation(yaw));
            int color = carries() ? 0xFFE2A8 : 0xCFA8FF;
            for (int i = 0; i < 3; i++) {
                float w = wide * (i == 0 ? 2.6f : i == 1 ? 1.1f : 0.4f) * (1 + 0.1f * MathHelper.sin(time * 0.1f + i * 2));
                int c = MathHelper.clamp((int) (255 * a * (i == 0 ? 0.28f : i == 1 ? 0.5f : 0.8f)), 0, 255) << 24 | (i == 2 ? 0xFFFFFF : color);
                VertexConsumer v = ctx.consumers().getBuffer(Layers.decal("beam"));
                Matrix4f p = m.peek().getPositionMatrix();
                v.vertex(p, -w, 0, 0).texture(0, 1).color(c);
                v.vertex(p, w, 0, 0).texture(1, 1).color(c);
                v.vertex(p, w, tall, 0).texture(1, 0).color(c);
                v.vertex(p, -w, tall, 0).texture(0, 0).color(c);
            }
            m.multiply(net.minecraft.util.math.RotationAxis.POSITIVE_Y.rotation(-yaw + time * 0.02f));
            float s = 1.5f + 0.25f * MathHelper.sin(time * 0.12f);
            m.translate(0, 0.05, 0);
            BobberRenderer.flat(m, ctx.consumers(), "ring", s, s, (int) (200 * a) << 24 | color, 0);
        }
        m.pop();
    }

    private static void card(MatrixStack m, WorldRenderContext ctx, String what, float s, int c) {
        VertexConsumer v = ctx.consumers().getBuffer(Layers.decal(what));
        Matrix4f p = m.peek().getPositionMatrix();
        v.vertex(p, -s, -s, 0).texture(0, 1).color(c);
        v.vertex(p, s, -s, 0).texture(1, 1).color(c);
        v.vertex(p, s, s, 0).texture(1, 0).color(c);
        v.vertex(p, -s, s, 0).texture(0, 0).color(c);
    }

    // ---- На екрані ----

    static void hud(DrawContext ctx, float delta) {
        MinecraftClient mc = MinecraftClient.getInstance();
        float a = MathHelper.lerp(delta, lastShown, shown);
        if (a <= 0.01f || mc.player == null || mc.options.hudHidden) return;
        a = a * a * (3 - 2 * a);
        int width = ctx.getScaledWindowWidth();
        boolean late = left < 200;
        float time = mc.player.age + delta;
        if (carries()) { // світ без тіла темніший по краях, і що менше часу, то дужче
            float dark = a * (0.3f + 0.45f * (1 - left / (float) Math.max(1, was.total())));
            int c = MathHelper.clamp((int) (255 * dark), 0, 220) << 24 | 0x0A0418, h = ctx.getScaledWindowHeight(), edge = h / 3;
            ctx.fillGradient(0, 0, width, edge, c, 0x000A0418);
            ctx.fillGradient(0, h - edge, width, h, 0x000A0418, c);
        }
        String title = I18n.translate("quest.shadowself." + was.kind());
        int wide = (int) Math.max(112, Type.BODY.width(title, 11) + 62), pips = was.need() > 1 ? was.need() : 0;
        float x = width / 2f - wide / 2f, y = 6 - 40 * (1 - a), high = pips > 0 ? 34 : 27;
        Shapes.pane(ctx, x, y, wide, high, time);
        float part = MathHelper.clamp((left - delta) / Math.max(1, was.total()), 0, 1), cx = x + 16, cy = y + high / 2;
        int ring = late ? time % 10 < 5 ? 0xFFFF7F8E : 0xFFFFB0B8 : 0xFFFFD98A;
        ctx.draw();
        Shapes.ring(ctx, cx, cy, 7, 10, 0xFF2A1848);
        Shapes.arc(ctx, cx, cy, 7, 10, part, ring);
        String sec = String.valueOf(MathHelper.ceil(left / 20f));
        Type.HEAD.centered(ctx, sec, cx, cy + 3, 8.5f, ring);
        Type.BODY.draw(ctx, title, x + 31, y + 16, 11, 0xFFF0E4FF);
        for (int i = 0; i < pips; i++) {
            boolean got = i < was.got();
            float px = x + 34 + i * Math.min(9, (wide - 46f) / pips), r = 2.6f + (i == was.got() - 1 ? 2.4f * pop : 0);
            Shapes.ring(ctx, px, y + 25.5f, 0, r, got ? 0xFFFFD98A : 0xFF3A2C52);
            if (got) Shapes.ring(ctx, px, y + 25.5f, r, r + 2, 0x60FFD98A, 0x00FFD98A);
        }
        if (was.aims() && was.kind() != Net.Quest.CHASE && was.kind() != Net.Quest.RINGS) arrow(ctx, mc, x + wide - 13, cy, delta);
    }

    private static void arrow(DrawContext ctx, MinecraftClient mc, float x, float y, float delta) {
        Entity eye = mc.getCameraEntity() == null ? mc.player : mc.getCameraEntity();
        double dx = was.x() - eye.getX(), dz = was.z() - eye.getZ();
        float turn = (float) Math.toRadians(MathHelper.wrapDegrees((float) Math.toDegrees(Math.atan2(-dx, dz)) - eye.getYaw(delta)));
        ctx.getMatrices().push();
        ctx.getMatrices().translate(x, y - 2, 0);
        ctx.getMatrices().push();
        ctx.getMatrices().multiply(net.minecraft.util.math.RotationAxis.POSITIVE_Z.rotation(turn));
        Shapes.stream(ctx, 0, 6, 0, -6, 0, 1.6f, 0xFFFFE9C4, 0, 0);
        Shapes.stream(ctx, 0, -7, -4, -1, 0, 1.5f, 0xFFFFE9C4, 0, 0);
        Shapes.stream(ctx, 0, -7, 4, -1, 0, 1.5f, 0xFFFFE9C4, 0, 0);
        ctx.getMatrices().pop();
        ctx.getMatrices().pop();
        String far = String.valueOf((int) Math.sqrt(dx * dx + dz * dz));
        Type.BODY.centered(ctx, far, x, y + 12, 7.5f, 0xFFCDBBE8);
    }
}
