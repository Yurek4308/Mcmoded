package ua.shadowself.client;

import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.text.Text;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import org.joml.Matrix4f;
import ua.shadowself.Abyss;
import ua.shadowself.AbyssLand;
import ua.shadowself.AbyssWorks;
import ua.shadowself.Net;

import java.util.List;

/** Пристань очима гравця: назви криниць над озерцями, вогні над арками пройдених спогадів і рідина, що змикається над очима. */
public final class Shore {
    private static List<Abyss.Well> wells = List.of();
    private static int memories, bottom;
    /** Занурення: скільки тіків змикатись, скільки вже минуло; -1 - немає. */
    private static int closing = 1, dive = -1;

    private Shore() {
    }

    static void receive(Net.Shore m) {
        wells = m.wells();
        memories = m.memories();
        bottom = m.bottom();
    }

    static void clear() {
        wells = List.of();
        memories = bottom = 0;
        dive = -1;
    }

    public static int wells() {
        return wells.size();
    }

    public static boolean has(int memory) {
        return (memories >> memory & 1) != 0;
    }

    static int bottom() {
        return bottom;
    }

    static void dive(Net.Dive m) {
        closing = Math.max(1, m.ticks());
        dive = 0;
    }

    static void tick() {
        if (dive >= 0 && ++dive > closing + 34) dive = -1;
    }

    /** Наскільки рідина закрила очі: 0 - ні, 1 - зовсім. */
    static float drowned(float delta) {
        if (dive < 0) return 0;
        float t = dive + delta;
        return t < closing ? MathHelper.clamp(t / (closing - 2f), 0, 1) : MathHelper.clamp(1 - (t - closing - 8) / 22, 0, 1);
    }

    /** Поверхня піднімається знизу, а потім сходить угору: виринаєш під нею. */
    static void overlay(DrawContext ctx, float delta) {
        float k = drowned(delta);
        if (k <= 0) return;
        int w = ctx.getScaledWindowWidth(), h = ctx.getScaledWindowHeight();
        boolean opening = dive + delta >= closing;
        float time = dive + delta, e = k * k * (3 - 2 * k), edge = (h + 30) * e;
        for (int x = 0; x < w; x += 2) {
            float wave = 7 * MathHelper.sin(x * 0.045f + time * 0.5f) + 4 * MathHelper.sin(x * 0.11f - time * 0.8f) + 3 * MathHelper.sin(x * 0.021f + time * 0.23f);
            int line = Math.round(edge + wave * Math.min(1, 3 * (1 - e)) + (e >= 1 ? 40 : 0));
            int y0 = opening ? 0 : Math.max(0, h - line), y1 = opening ? Math.min(h, line) : h;
            if (y1 <= y0) continue;
            ctx.fill(x, y0, x + 2, y1, 0xFF08040F);
            int rim = opening ? y1 : y0;
            if (rim > 0 && rim < h) { // світний край і відблиск під ним
                int s = opening ? -1 : 1;
                ctx.fill(x, Math.min(rim, rim + s * 2), x + 2, Math.max(rim, rim + s * 2), 0xFFC9A0FF);
                ctx.fill(x, Math.min(rim + s * 2, rim + s * 5), x + 2, Math.max(rim + s * 2, rim + s * 5), 0xFF5A2FAE);
                ctx.fill(x, Math.min(rim + s * 5, rim + s * 11), x + 2, Math.max(rim + s * 5, rim + s * 11), 0xFF22103F);
            }
        }
    }

    private static Text name(Abyss.Well w) {
        return w.biome().isEmpty() ? Text.translatable("shore.shadowself.back") : Text.translatable(w.biome());
    }

    static void render(WorldRenderContext ctx) {
        if (!AbyssSea.here(ctx.world()) || ctx.matrixStack() == null || ctx.consumers() == null) return;
        Vec3d cam = ctx.camera().getPos();
        if (cam.horizontalLengthSquared() > 90 * 90 || Math.abs(cam.y - AbyssLand.DOCK) > 50) return;
        MatrixStack m = ctx.matrixStack();
        TextRenderer font = MinecraftClient.getInstance().textRenderer;
        float time = ctx.world().getTime() % 100000 + ctx.tickCounter().getTickDelta(false);
        for (int i = 0; i < wells.size() && i < AbyssWorks.POOLS; i++) {
            int[] p = AbyssWorks.pool(i);
            Abyss.Well w = wells.get(i);
            double far = Math.hypot(p[0] + 0.5 - cam.x, p[1] + 0.5 - cam.z);
            float show = MathHelper.clamp((float) (20 - far) / 6, 0, 1);
            if (show <= 0.05f) continue;
            m.push();
            m.translate(p[0] + 0.5 - cam.x, AbyssLand.DOCK + 2.75 + 0.06 * MathHelper.sin(time * 0.06f + i) - cam.y, p[1] + 0.5 - cam.z);
            m.multiply(ctx.camera().getRotation());
            m.scale(0.026f, -0.026f, 0.026f);
            int a = (int) (255 * show) << 24;
            line(font, name(w), 0, a | 0xF0E4FF, m, ctx);
            line(font, Text.literal(w.pos().getX() + "  " + w.pos().getY() + "  " + w.pos().getZ()), 11, a | 0xA88AD8, m, ctx);
            if (!w.world().equals(World.OVERWORLD.getValue())) line(font, Text.literal(w.world().getPath()), -11, a | 0xFFC88A, m, ctx);
            m.pop();
        }
        for (int i = 0; i < 5; i++) { // над аркою пройденого спогаду висить тепла крапля
            if (!has(i)) continue;
            int[] c = AbyssWorks.arch(i);
            m.push();
            m.translate(c[0] + 0.5 - cam.x, AbyssLand.DOCK + 5.4 + 0.12 * MathHelper.sin(time * 0.07f + i * 2) - cam.y, c[1] + 0.5 - cam.z);
            Liquid.draw(m, ctx.consumers(), LightmapTextureManager.MAX_LIGHT_COORDINATE, time, 1, Liquid.GOLD, 1, q -> q.orb(0, 0, 0, 0.42f, 1));
            m.pop();
        }
    }

    private static void line(TextRenderer font, Text t, int y, int color, MatrixStack m, WorldRenderContext ctx) {
        Matrix4f at = m.peek().getPositionMatrix();
        font.draw(t, -font.getWidth(t) / 2f, y, color, false, at, ctx.consumers(), TextRenderer.TextLayerType.NORMAL, 0, LightmapTextureManager.MAX_LIGHT_COORDINATE);
    }
}
