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
import ua.shadowself.LairLand;
import ua.shadowself.Net;

import java.util.List;

/** Пристань очима гравця: назви криниць над озерцями, вогні над арками пройдених спогадів і рідина, що змикається над очима. */
public final class Shore {
    private static List<Abyss.Well> wells = List.of();
    private static int memories, bottom, friends, lair = -1, stage, depth;
    private static boolean paid;
    /** Занурення: скільки тіків змикатись, скільки вже минуло; -1 - немає. */
    private static int closing = 1, dive = -1;

    private Shore() {
    }

    static void receive(Net.Shore m) {
        wells = m.wells();
        memories = m.memories();
        bottom = m.bottom();
        friends = m.friends();
        lair = m.lair();
        stage = m.stage();
        depth = m.depth();
        paid = m.paid();
    }

    public static int lair() {
        return lair;
    }

    public static boolean friend(ua.shadowself.Fauna.Species s) {
        return (friends >> s.ordinal() & 1) != 0;
    }

    static void clear() {
        wells = List.of();
        memories = bottom = friends = stage = depth = 0;
        lair = -1;
        paid = false;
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

    private static final int GREAT = AbyssWorks.POOLS, LAIR = GREAT + 1, PIT = GREAT + 2, HOME = GREAT + 3;
    /** Поверхні десяти озерець, великого озера, обох входів і озерця в самому Лігві. */
    private static final Pool[] WATER = new Pool[HOME + 1];
    private static boolean near;

    /** Де ця поверхня: {x, y блока, z}, або null, якщо її ще немає. */
    private static int[] place(int i) {
        if (i == GREAT) return new int[]{0, AbyssLand.DOCK, 0};
        if (i == HOME) {
            if (lair < 0) return null;
            int[] o = LairLand.origin(lair), p = LairLand.pool();
            return new int[]{o[0] + p[0], LairLand.TOP, o[1] + p[1]};
        }
        int[] p = i == LAIR ? AbyssWorks.lair() : i == PIT ? AbyssWorks.pit() : AbyssWorks.pool(i);
        return new int[]{p[0], AbyssLand.DOCK, p[1]};
    }

    private static boolean live(int i) {
        return i >= GREAT ? i != PIT || bottom > 0 : i < wells.size();
    }

    private static boolean gold(int i) {
        return i == GREAT && bottom > 0 || i == LAIR;
    }

    static void tick(MinecraftClient client) {
        if (dive >= 0 && ++dive > closing + 34) dive = -1;
        near = AbyssSea.here(client.world) && client.player != null && (Math.hypot(client.player.getX(), client.player.getZ()) < 70 || client.player.getX() > AbyssLand.FAR);
        if (!near) return;
        float time = client.world.getTime() % 100000;
        for (int i = 0; i < WATER.length; i++) {
            if (WATER[i] == null) {
                WATER[i] = new Pool();
                WATER[i].tiles = i == GREAT ? 3.2f : 1.2f;
            }
            Pool w = WATER[i];
            int[] at = place(i);
            if (at == null || far(i, at, client.player.getX(), client.player.getZ())) continue;
            boolean live = live(i);
            float power = live ? 1 : 0.35f, big = i == GREAT ? 6.7f : 2.1f;
            for (int k = 0; k < 3; k++) w.touch(0.8f * MathHelper.sin(time * 0.041f + k * 2.1f + i), 0.8f * MathHelper.cos(time * 0.035f + k * 2.1f + i), 0.006f * power * MathHelper.sin(time * 0.3f + k), 0.22f);
            if (live && client.world.random.nextInt(26) == 0) w.touch(client.world.random.nextFloat() * 1.6f - 0.8f, client.world.random.nextFloat() * 1.6f - 0.8f, -0.05f, 0.13f);
            if (i == PIT && live) for (int k = 0; k < 2; k++) { // вир: глибина тягне до себе
                float a = time * 0.11f + k * MathHelper.PI;
                w.touch(0.55f * MathHelper.cos(a), 0.55f * MathHelper.sin(a), -0.03f, 0.16f);
            }
            float px = (float) (client.player.getX() - at[0] - 0.5) / big * WIDE, pz = (float) (client.player.getZ() - at[2] - 0.5) / big * WIDE;
            if (px * px + pz * pz < 1.6f && client.player.getY() < at[1] + 1.1 && client.player.getVelocity().horizontalLengthSquared() > 0.001 && client.player.age % 4 == 0) w.touch(px, pz, -0.05f, 0.16f);
            w.tick(time, 0, 0.004f, WIDE);
        }
    }

    /** Радіус, на якому рахуються хвилі; далі поверхня розтягується до справжнього. */
    private static final float WIDE = 1.3f;

    /** Далеке озерце лишається просто живим блоком: хвиль звідти однаково не видно. */
    private static boolean far(int i, int[] p, double x, double z) {
        double r = i == GREAT ? 55 : 27;
        return (x - p[0]) * (x - p[0]) + (z - p[2]) * (z - p[2]) > r * r;
    }

    private static void water(WorldRenderContext ctx, MatrixStack m, Vec3d cam, float time, float delta) {
        for (int i = 0; i < WATER.length; i++) {
            int[] p = place(i);
            if (WATER[i] == null || p == null || far(i, p, cam.x, cam.z)) continue;
            boolean great = i == GREAT;
            float scale = (great ? 7.3f : i == LAIR || i == PIT ? 2.5f : 2.2f) / WIDE;
            Pool w = WATER[i];
            m.push();
            m.translate(p[0] + 0.5 - cam.x, p[1] + 0.84 - cam.y, p[2] + 0.5 - cam.z);
            m.scale(scale, great ? 1.7f : 1.2f, scale);
            Liquid.draw(m, ctx.consumers(), LightmapTextureManager.MAX_LIGHT_COORDINATE, time, live(i) ? great && Integer.bitCount(memories) < 5 ? 0.6f : 1.1f : 0.25f, gold(i) ? Liquid.GOLD : Liquid.VIOLET, 1, q -> q.pool(w, 0, time, delta, 0.98f));
            m.pop();
        }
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
        MatrixStack m = ctx.matrixStack();
        TextRenderer font = MinecraftClient.getInstance().textRenderer;
        float time = ctx.world().getTime() % 100000 + ctx.tickCounter().getTickDelta(false);
        if (near) water(ctx, m, cam, time, ctx.tickCounter().getTickDelta(false));
        if (cam.horizontalLengthSquared() > 90 * 90 || Math.abs(cam.y - AbyssLand.DOCK) > 50) return;
        for (int i = LAIR; i <= PIT; i++) { // обидва входи підписані над самою криницею
            int[] p = place(i);
            float show = MathHelper.clamp((float) (22 - Math.hypot(p[0] + 0.5 - cam.x, p[2] + 0.5 - cam.z)) / 6, 0, 1);
            if (show <= 0.05f) continue;
            m.push();
            m.translate(p[0] + 0.5 - cam.x, AbyssLand.DOCK + 3.1 + 0.06 * MathHelper.sin(time * 0.06f + i) - cam.y, p[2] + 0.5 - cam.z);
            m.multiply(ctx.camera().getRotation());
            m.scale(0.03f, -0.03f, 0.03f);
            int a = (int) (255 * show) << 24;
            line(font, Text.translatable(i == LAIR ? "shore.shadowself.lair" : "shore.shadowself.depth"), 0, a | (i == LAIR ? 0xFFD98A : live(i) ? 0xE8B0FF : 0x9C86C6), m, ctx);
            Text under = i == LAIR ? lair < 0 ? Text.translatable("shore.shadowself.lair.new") : Text.translatable("shore.shadowself.lair.stage", stage) : bottom == 0 ? Text.translatable("shore.shadowself.depth.shut") : paid ? Text.translatable("shore.shadowself.depth.paid", depth) : Text.translatable("shore.shadowself.depth.best", depth);
            line(font, under, 11, a | 0xA88AD8, m, ctx);
            m.pop();
        }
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
        for (int i = 0; i < 5; i++) { // куди веде кожна арка
            int[] c = AbyssWorks.arch(i);
            double far = Math.hypot(c[0] + 0.5 - cam.x, c[1] + 0.5 - cam.z);
            float show = MathHelper.clamp((float) (17 - far) / 5, 0, 1);
            if (show <= 0.05f) continue;
            m.push();
            m.translate(c[0] + 0.5 - cam.x, AbyssLand.DOCK + 4.2 - cam.y, c[1] + 0.5 - cam.z);
            m.multiply(ctx.camera().getRotation());
            m.scale(0.03f, -0.03f, 0.03f);
            int a = (int) (255 * show) << 24;
            line(font, Text.translatable("memory.shadowself." + Recall.NAMES[i]), 0, a | (has(i) ? 0xFFD98A : 0xF0E4FF), m, ctx);
            line(font, Text.translatable("voice.shadowself.who." + Recall.NAMES[i]), 11, a | 0xA88AD8, m, ctx);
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
