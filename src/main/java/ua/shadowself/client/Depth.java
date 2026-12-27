package ua.shadowself.client;

import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.text.Text;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;
import ua.shadowself.ModItems;
import ua.shadowself.Net;
import ua.shadowself.Pit;
import ua.shadowself.PitLand;

/** Щоденна глибина очима гравця: стіни шахти, що темніють і міняють барву, очі в темряві й напис, скільки вже зібрано. */
public final class Depth {
    private static Net.Depth now = new Net.Depth(0, 0, 0, 0, 0, 0, 0);
    private static float shown, last;
    /** Скільки ще тіків посеред екрана стоїть назва поверху: доти табличка не заважає. */
    private static int hush;

    private Depth() {
    }

    static void receive(Net.Depth m) {
        if (m.floor() > 0 && m.floor() != now.floor()) hush = 70;
        now = m;
    }

    static void clear() {
        now = new Net.Depth(0, 0, 0, 0, 0, 0, 0);
        shown = last = 0;
    }

    public static int floor() {
        return now.floor();
    }

    /** Чи око зараз у шахті: там немає ні моря, ні неба з криницями. */
    static boolean here(Vec3d cam) {
        return Pit.inside(cam.x, cam.z) || ua.shadowself.Dreams.inside(cam.x, cam.z);
    }

    static boolean here() {
        MinecraftClient mc = MinecraftClient.getInstance();
        return mc.player != null && AbyssSea.here(mc.world) && here(mc.player.getPos());
    }

    /** Докуди видно, або 0, якщо як завжди. */
    public static float sight() {
        return !here() ? 0 : (now.rules() & 1 << Pit.Rule.FOG.ordinal()) != 0 ? 15 : 96;
    }

    static void tick(MinecraftClient client) {
        last = shown;
        if (hush > 0) hush--;
        shown = MathHelper.clamp(shown + (now.floor() > 0 && hush == 0 ? 0.08f : -0.12f), 0, 1);
    }

    /** Барва поверху: що п'ять поверхів інша. */
    static int tone(int floor) {
        int[] all = {0x8F5CF0, 0x3C8CFF, 0x24D0A8, 0xE8A030, 0xE84060, 0xD060FF};
        return all[Math.max(0, (floor - 1) / 5) % all.length];
    }

    static void render(WorldRenderContext ctx) {
        Vec3d cam = ctx.camera().getPos();
        if (!AbyssSea.here(ctx.world()) || ctx.matrixStack() == null || ctx.consumers() == null || !Pit.inside(cam.x, cam.z)) return;
        int[] o = PitLand.origin(Math.max(0, (int) Math.round((-cam.x - ua.shadowself.AbyssLand.FAR - 400) / 320)));
        float time = ctx.world().getTime() % 100000 + ctx.tickCounter().getTickDelta(false);
        MatrixStack m = ctx.matrixStack();
        m.push();
        m.translate(o[0] + 0.5 - cam.x, -cam.y, o[1] + 0.5 - cam.z);
        Matrix4f at = m.peek().getPositionMatrix();
        VertexConsumer out = ctx.consumers().getBuffer(RenderLayer.getLightning());
        int c = tone(now.floor());
        float r = (c >> 16 & 255) / 255f, g = (c >> 8 & 255) / 255f, b = (c & 255) / 255f;
        int from = MathHelper.floor((cam.y - 70) / 13), to = MathHelper.floor((cam.y + 70) / 13);
        for (int k = from; k <= to; k++) { // кільця на стінах: за ними видно, як швидко падаєш
            float y = k * 13 + 1.5f * MathHelper.sin(time * 0.02f + k), fade = 1 - Math.min(1, Math.abs((float) (y - cam.y)) / 72), wide = 29 + 2.5f * MathHelper.sin(k * 1.9f + time * 0.011f);
            float a = 0.34f * fade * (0.6f + 0.4f * MathHelper.sin(time * 0.05f + k * 2.3f));
            int n = 40;
            for (int i = 0; i < n; i++) {
                float w0 = i * MathHelper.TAU / n, w1 = (i + 1) * MathHelper.TAU / n, h0 = 0.9f * MathHelper.sin(w0 * 5 + k + time * 0.03f), h1 = 0.9f * MathHelper.sin(w1 * 5 + k + time * 0.03f);
                float x0 = MathHelper.cos(w0) * wide, z0 = MathHelper.sin(w0) * wide, x1 = MathHelper.cos(w1) * wide, z1 = MathHelper.sin(w1) * wide;
                quad(out, at, x0, y + h0, z0, x1, y + h1, z1, 0.22f, 1.5f, r, g, b, a);
            }
        }
        for (int i = 0; i < 26; i++) { // очі, що розплющуються у стінах
            float seed = Hide.hash(i, 5, 77), slot = MathHelper.floor(time / 160 + seed), t = (time / 160 + seed) % 1, open = MathHelper.sin(t * MathHelper.PI);
            float w = MathHelper.TAU * Hide.hash(i, (int) slot, 3), y = (float) cam.y - 34 + 60 * Hide.hash(i, (int) slot, 9), big = 0.35f + 0.5f * Hide.hash(i, (int) slot, 4);
            if (open < 0.1f || Hide.hash(i, (int) slot, 6) > 0.55f) continue;
            float x = MathHelper.cos(w) * 27, z = MathHelper.sin(w) * 27, sx = -MathHelper.sin(w), sz = MathHelper.cos(w);
            for (int side = -1; side <= 1; side += 2) {
                float cx = x + sx * big * 1.3f * side, cz = z + sz * big * 1.3f * side, high = big * 0.34f * Math.min(1, open * 1.8f);
                int n = 12;
                for (int k = 0; k < n; k++) {
                    float u0 = k * MathHelper.TAU / n, u1 = (k + 1) * MathHelper.TAU / n;
                    float[][] p = {{cx, y, cz, 0.95f}, {cx + sx * big * MathHelper.cos(u0), y + high * MathHelper.sin(u0), cz + sz * big * MathHelper.cos(u0), 0.35f}, {cx + sx * big * MathHelper.cos(u1), y + high * MathHelper.sin(u1), cz + sz * big * MathHelper.cos(u1), 0.35f}, {cx, y, cz, 0.95f}};
                    for (int q = 0; q < 4; q++) out.vertex(at, p[q][0], p[q][1], p[q][2]).color(q == 0 || q == 3 ? 1 : r, q == 0 || q == 3 ? 0.95f : g, q == 0 || q == 3 ? 0.9f : b, p[q][3] * Math.min(1, open * 1.5f));
                    for (int q = 3; q >= 0; q--) out.vertex(at, p[q][0], p[q][1], p[q][2]).color(q == 0 || q == 3 ? 1 : r, q == 0 || q == 3 ? 0.95f : g, q == 0 || q == 3 ? 0.9f : b, p[q][3] * Math.min(1, open * 1.5f));
                }
            }
        }
        m.pop();
    }

    /** Стрічка на стіні: яскрава посередині, згори й знизу тане. Видно зсередини. */
    private static void quad(VertexConsumer out, Matrix4f at, float x0, float y0, float z0, float x1, float y1, float z1, float core, float halo, float r, float g, float b, float a) {
        for (int side = -1; side <= 1; side += 2) {
            float[][] v = {{x0, y0, z0, a}, {x1, y1, z1, a}, {x1, y1 + side * halo, z1, 0}, {x0, y0 + side * halo, z0, 0}};
            for (int k = 0; k < 4; k++) {
                float[] q = v[side > 0 ? k : 3 - k];
                out.vertex(at, q[0], q[1], q[2]).color(r, g, b, q[3]);
            }
            for (int k = 0; k < 4; k++) {
                float[] q = v[side > 0 ? 3 - k : k];
                out.vertex(at, q[0], q[1], q[2]).color(r, g, b, q[3]);
            }
        }
    }

    static void overlay(DrawContext ctx, float delta) {
        float k = MathHelper.lerp(delta, last, shown);
        if (k <= 0.02f || now.floor() == 0) return;
        TextRenderer font = MinecraftClient.getInstance().textRenderer;
        int y = ctx.getScaledWindowHeight() / 2 - 62, rules = Integer.bitCount(now.rules()), h = 46 + rules * 10, wide = 104;
        float x = 6 - (1 - k) * 120;
        ctx.getMatrices().push();
        ctx.getMatrices().translate(x, y, 0);
        Shapes.pane(ctx, 0, 0, wide, h, MinecraftClient.getInstance().world.getTime() % 100000 + delta);
        ctx.drawText(font, Text.translatable("depth.shadowself.floor", now.floor()), 8, 7, 0xFF000000 | mix(tone(now.floor())), true);
        String best = "▼ " + now.best();
        ctx.drawText(font, best, wide - 8 - font.getWidth(best), 7, now.floor() >= now.best() ? 0xFFFFD98A : 0xFF8E7AB0, true);
        int row = 19;
        for (Pit.Rule r : Pit.Rule.values()) if ((now.rules() >> r.ordinal() & 1) != 0) {
            Text t = r.title();
            float s = Math.min(1, (wide - 22f) / font.getWidth(t));
            Shapes.ring(ctx, 10.5f, row + 4, 0, 1.8f, 0xFFE0C8FF, 0xFF8F5CF0);
            ctx.getMatrices().push();
            ctx.getMatrices().translate(16, row + 4 * (1 - s), 0);
            ctx.getMatrices().scale(s, s, 1);
            ctx.drawText(font, t, 0, 0, 0xFFCDBBE8, true);
            ctx.getMatrices().pop();
            row += 10;
        }
        Item[] items = {ModItems.ESSENCE, ModItems.DARK_MATTER, ModItems.CORE, ModItems.HEART};
        int[] n = {now.essence(), now.matter(), now.cores(), now.hearts()};
        for (int i = 0, at = 6; i < 4; i++) if (n[i] > 0 || i == 0) {
            ctx.drawItem(new ItemStack(items[i]), at, row + 3);
            ctx.drawText(font, String.valueOf(n[i]), at + 15, row + 11, 0xFFF0E4FF, true);
            at += 24;
        }
        ctx.getMatrices().pop();
    }

    /** Світліший варіант барви для літер. */
    private static int mix(int c) {
        int r = 0;
        for (int i = 0; i < 24; i += 8) r |= Math.round(MathHelper.lerp(0.55f, c >> i & 255, 255)) << i;
        return r;
    }
}
