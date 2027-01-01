package ua.shadowself.client;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.resource.language.I18n;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.Entity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import ua.shadowself.Bout;
import ua.shadowself.Fighter;
import ua.shadowself.Net;

import java.util.ArrayList;
import java.util.List;

/** Бій бестіаріїв на екрані: коло на землі, хто проти кого, скільки в кого сили й чотири накази на кнопках навичок. */
public final class Ring {
    private static final int[] HUES = {0x5FC8FF, 0xFF7890}, ROLES = {0xFFB36B, 0x9BE8B0, 0xC79CFF};
    private static final String[] ORDERS = {"strike", "guard", "swap", "crown"};
    private static Net.Bout now, last;
    private static float shown, lastShown;
    private static final float[] PRESSED = new float[4];
    /** Здоров'я, що наздоганяє справжнє: за ним видно, скільки щойно зняли. */
    private static final float[][] BARS = {{1, 1}, {1, 1}};
    private static final int[] SEEN = {-1, -1};
    /** Скільки разів намальовано коло: для перевірки. */
    public static int drawn;

    private Ring() {
    }

    static void receive(MinecraftClient mc, Net.Bout m) {
        boolean fresh = now == null || now.stage() == Bout.OVER;
        now = last = m;
        if (m.stage() == Bout.DRAFT && m.side() >= 0 && fresh) mc.setScreen(new BoutScreen());
        if (m.stage() != Bout.DRAFT && mc.currentScreen instanceof BoutScreen s) {
            s.done = true;
            mc.setScreen(null);
        }
        if (m.stage() == Bout.OVER && m.left() <= 3) now = null;
        idle = 0;
    }

    private static int idle;

    static void clear() {
        now = last = null;
        shown = lastShown = 0;
    }

    static Net.Bout state() {
        return now;
    }

    public static void send(int what, Integer... list) {
        if (ClientPlayNetworking.canSend(Net.Corner.ID)) ClientPlayNetworking.send(new Net.Corner(what, List.of(list)));
    }

    /** Чи мої клавіші навичок зараз наказують істоті. */
    public static boolean coaching() {
        return now != null && now.stage() == Bout.FIGHT && now.side() >= 0;
    }

    static void press(int slot) {
        if (slot >= 4) return;
        PRESSED[slot] = 1;
        send(3, slot);
    }

    static void tick(MinecraftClient mc) {
        lastShown = shown;
        if (now != null && ++idle > 70) now = null;
        shown = MathHelper.clamp(shown + (now != null && now.stage() != Bout.DRAFT ? 0.1f : -0.1f), 0, 1);
        for (int i = 0; i < 4; i++) PRESSED[i] = Math.max(0, PRESSED[i] - 0.14f);
        if (last == null) return;
        for (int i = 0; i < 2; i++) {
            Net.Bout.Side s = last.sides().get(i);
            if (s.team().isEmpty()) continue;
            float want = s.hp().get(Math.min(s.on(), s.hp().size() - 1)) / 100f;
            if (SEEN[i] != s.on()) {
                SEEN[i] = s.on();
                BARS[i][0] = BARS[i][1] = want;
            }
            BARS[i][0] += (want - BARS[i][0]) * 0.4f;
            BARS[i][1] += (want - BARS[i][1]) * 0.07f;
        }
    }

    // ---- У світі ----

    static void render(WorldRenderContext ctx) {
        drawn = 0;
        MinecraftClient mc = MinecraftClient.getInstance();
        Net.Bout b = now;
        if (b == null || b.stage() == Bout.DRAFT || mc.world == null || ctx.matrixStack() == null || ctx.consumers() == null) return;
        float delta = ctx.tickCounter().getTickDelta(false), a = MathHelper.lerp(delta, lastShown, shown), time = mc.world.getTime() % 100000 + delta;
        Vec3d cam = ctx.camera().getPos(), at = new Vec3d(b.x(), b.y(), b.z());
        if (a <= 0.02f || cam.squaredDistanceTo(at) > 64 * 64) return;
        drawn++;
        MatrixStack m = ctx.matrixStack();
        BlockPos.Mutable p = new BlockPos.Mutable();
        float beat = 0.75f + 0.25f * MathHelper.sin(time * 0.12f), wide = (float) Bout.R * a;
        for (int i = 0; i < 2; i++) { // половина кола моя, половина чужа
            Ripples.circle(ctx.consumers().getBuffer(Ripples.GLOW), m, mc.world, p, at, cam, wide, b.yaw() + 180 * i, 88, HUES[i], 0.85f * beat * a, 0.24f);
            Ripples.circle(ctx.consumers().getBuffer(Ripples.GLOW), m, mc.world, p, at, cam, wide - 0.35f, b.yaw() + 180 * i, 86, HUES[i], 0.3f * a, 0.12f);
        }
        for (int i = 0; i < 2; i++) {
            Net.Bout.Side s = b.sides().get(i);
            Entity e = s.body() == 0 ? null : mc.world.getEntityById(s.body());
            if (e == null || !e.isAlive()) continue;
            Vec3d feet = e.getLerpedPos(delta);
            int hue = HUES[i];
            Ripples.circle(ctx.consumers().getBuffer(Ripples.GLOW), m, mc.world, p, feet, cam, 0.55f + e.getWidth() * 0.5f, 0, 180, hue, 0.6f * a, 0.14f);
            m.push();
            m.translate(feet.x - cam.x, feet.y - cam.y, feet.z - cam.z);
            Metal.draw(m, ctx.consumers(), LightmapTextureManager.MAX_LIGHT_COORDINATE, 1, o -> {
                float r = 0.55f + e.getWidth() * 0.5f;
                if (s.rage() >= 100) for (int k = 0; k < 3; k++) { // коронний готовий: кільце здіймається
                    float up = MathHelper.fractionalPart(time * 0.03f + k / 3f);
                    for (int q = 0; q < 14; q++) {
                        float w0 = q * MathHelper.TAU / 14, w1 = (q + 1) * MathHelper.TAU / 14, y = up * 2.2f;
                        o.beam(new float[]{MathHelper.cos(w0) * r, y, MathHelper.sin(w0) * r}, new float[]{MathHelper.cos(w1) * r, y, MathHelper.sin(w1) * r}, 0.06f, 0xFFE08A, 0.6f * (1 - up) * a);
                    }
                }
                if (s.stun()) for (int k = 0; k < 3; k++) {
                    float w = time * 0.16f + k * MathHelper.TAU / 3;
                    o.spot(new float[]{MathHelper.cos(w) * 0.5f, e.getHeight() + 0.25f, MathHelper.sin(w) * 0.5f}, 0.22f, 0xFFE9B0, 0.9f);
                }
            });
            m.pop();
        }
    }

    // ---- На екрані ----

    /** Хто кого б'є: значок роду й колір. */
    static void role(DrawContext ctx, int role, float x, float y, float s, boolean live) {
        int c = live ? 0xFF000000 | ROLES[role] : 0xFF4A4058;
        if (role == Fighter.MIGHT) Shapes.stream(ctx, x - s, y, x + s, y, 0, s * 0.8f, c, 0, 0);
        else if (role == Fighter.SWIFT) {
            Shapes.stream(ctx, x - s, y + s, x + s * 0.3f, y - s, 0, s * 0.35f, c, 0, 0);
            Shapes.stream(ctx, x, y + s, x + s, y - s * 0.6f, 0, s * 0.3f, c, 0, 0);
        } else {
            Shapes.ring(ctx, x, y, s * 0.55f, s * 1.1f, c);
            Shapes.ring(ctx, x, y, 0, s * 0.25f, c);
        }
    }

    static void hud(DrawContext ctx, float delta) {
        MinecraftClient mc = MinecraftClient.getInstance();
        float a = MathHelper.lerp(delta, lastShown, shown);
        Net.Bout b = last;
        if (a <= 0.02f || b == null || mc.player == null || mc.options.hudHidden) return;
        a = a * a * (3 - 2 * a);
        float time = mc.player.age + delta, mid = ctx.getScaledWindowWidth() / 2f, wide = Math.min(150, mid - 30), y = 5 - 50 * (1 - a);
        for (int i = 0; i < 2; i++) {
            int dir = i == 0 ? -1 : 1, which = b.side() == 1 ? i ^ 1 : i; // свій завжди ліворуч
            Net.Bout.Side s = b.sides().get(which);
            float x = i == 0 ? mid - 20 - wide : mid + 20;
            Shapes.pane(ctx, x, y, wide, 38, time + 20 * i);
            ctx.draw();
            if (s.team().isEmpty()) continue;
            Fighter f = Fighter.values()[s.team().get(s.on())];
            String name = f.beast.type().getName().getString();
            float from = i == 0 ? x + wide - 10 : x + 10, size = Type.HEAD.fit(name, 11.5f, wide - 42), nx = i == 0 ? from - 14 - Type.HEAD.width(name, size) : from + 14;
            role(ctx, f.role, from + dir * 2, y + 10, 3.6f, true);
            Type.HEAD.draw(ctx, name, nx, y + 14, size, 0xFF000000 | (b.stage() == Bout.OVER && b.won() == which ? 0xFFE9B0 : 0xF4EAFF));
            float bar = wide - 20, x0 = from, x1 = from + dir * bar;
            Shapes.stream(ctx, x0, y + 21, x1, y + 21, 0, 3.4f, 0xFF1C1034, time, 0);
            if (BARS[which][1] > 0.01f) Shapes.stream(ctx, x0, y + 21, MathHelper.lerp(BARS[which][1], x0, x1), y + 21, 0, 2.6f, 0xFFFFE9B0, time, 0);
            if (BARS[which][0] > 0.01f) Shapes.stream(ctx, x0, y + 21, MathHelper.lerp(BARS[which][0], x0, x1), y + 21, 0, 2.7f, 0xFF000000 | HUES[which], time, 0.6f);
            for (int j = 0; j < s.team().size(); j++) { // решта команди крапками
                boolean live = s.hp().get(j) > 0;
                float px = from + dir * (3 + j * 11);
                Shapes.ring(ctx, px, y + 30.5f, 0, j == s.on() ? 3.6f : 2.6f, live ? 0xFF000000 | ROLES[Fighter.values()[s.team().get(j)].role] : 0xFF3A2C52);
            }
            String who = s.name().getString();
            float ws = Type.SLANT.fit(who, 9, wide - 58);
            Type.SLANT.draw(ctx, who, i == 0 ? x + 9 : x + wide - 9 - Type.SLANT.width(who, ws), y + 33.5f, ws, 0xFFBFA8E0);
        }
        int left = b.stage() == Bout.FIGHT ? b.left() : 0;
        Shapes.ring(ctx, mid, y + 19, 0, 15, 0xE0120A22);
        Shapes.ring(ctx, mid, y + 19, 13.5f, 15, 0xFF2A1848);
        Shapes.arc(ctx, mid, y + 19, 13.5f, 15, MathHelper.clamp(left / (20f * 150), 0, 1), left < 600 ? 0xFFFF9AA6 : 0xFFFFD98A);
        Type.HEAD.centered(ctx, b.stage() == Bout.OVER ? "!" : String.valueOf(MathHelper.ceil(left / 20f)), mid, y + 23.5f, 12, left < 600 ? 0xFFFF9AA6 : 0xFFFFE9C4);
        if (b.side() >= 0 && b.sides().get(0).team().size() > 0 && b.sides().get(1).team().size() > 0 && b.stage() == Bout.FIGHT) { // чия зараз перевага роду
            Net.Bout.Side me = b.sides().get(b.side()), he = b.sides().get(b.side() ^ 1);
            int mine = Fighter.values()[me.team().get(me.on())].role, his = Fighter.values()[he.team().get(he.on())].role;
            float k = Fighter.against(mine, his), q = Fighter.against(his, mine);
            if (k > 1 || q > 1) {
                String tip = I18n.translate(k > 1 ? "bout.shadowself.good" : "bout.shadowself.bad");
                float half = Type.BODY.width(tip, 9) / 2 + 3;
                Shapes.stream(ctx, mid - half, y + 45, mid + half, y + 45, 0, 7, 0xFF160D28, 0, 0);
                Type.BODY.centered(ctx, tip, mid, y + 48, 9, k > 1 ? 0xFF9BE8B0 : 0xFFFFA9C0);
            }
        }
    }

    /** Замість п'яти навичок чотири накази: ті самі клавіші, те саме місце. */
    static boolean orders(DrawContext ctx, float delta) {
        if (!coaching()) return false;
        MinecraftClient mc = MinecraftClient.getInstance();
        Net.Bout.Side s = now.sides().get(now.side());
        int w = ctx.getScaledWindowWidth();
        float time = mc.player.age + delta, step = MathHelper.clamp((w / 2f - 100) / 4, 27, 40), x0 = Math.min(w / 2f + 98 + step / 2, w - 3.5f * step - 2), y = ctx.getScaledWindowHeight() - 30, mid = x0 + 1.5f * step, big = Math.min(13, step * 0.37f);
        // Краплі сили
        for (int i = 0; i < Bout.ENERGY; i++) {
            float full = MathHelper.clamp(s.energy() / 10f - i, 0, 1), px = mid + (i - (Bout.ENERGY - 1) / 2f) * step * 0.36f;
            Shapes.ring(ctx, px, y - big - 16, 0, 3.4f, 0xFF1C1034);
            if (full > 0) Shapes.ring(ctx, px, y - big - 16, 0, 2.8f * full, full >= 1 ? 0xFFB98CFF : 0xFF6A4A98);
        }
        for (int i = 0; i < 4; i++) {
            boolean crown = i == 3, can = crown ? s.rage() >= 100 : s.energy() >= 10 * Bout.COST[i] && (i != 2 || s.hp().stream().filter(h -> h > 0).count() > 1);
            float x = x0 + i * step, r = big + 2 * PRESSED[i], beat = crown && can ? 0.5f + 0.5f * MathHelper.sin(time * 0.3f) : 0;
            int edge = crown ? 0xFFE08A : 0xB98CFF;
            Shapes.ring(ctx, x, y, 0, r + 4 + 2 * beat, 0xA0100820, 0x00100820);
            Shapes.ring(ctx, x, y, 0, r, can ? 0xF0241440 : 0xD0120A1C);
            Shapes.ring(ctx, x, y, r - 1.4f, r, can ? 0xFF000000 | edge : 0xFF3A2C52);
            if (crown) Shapes.arc(ctx, x, y, r, r + 2.2f, s.rage() / 100f, can && beat > 0.5f ? 0xFFFFFFFF : 0xFFFFE08A);
            glyph(ctx, i, x, y, big / 13, can ? crown ? 0xFFFFE9B0 : 0xFFE9DCFF : 0xFF6E6480);
            Type.BODY.centered(ctx, SkillBar.key(i).getString(), x, y - r - 3, 9, can ? 0xFFD9C4FF : 0xFF6E6480);
            String name = I18n.translate("bout.shadowself.order." + ORDERS[i]);
            Type.BODY.centered(ctx, name, x, y + r + 9, Type.BODY.fit(name, 8.5f, step - 1), can ? 0xFFF0E4FF : 0xFF8A7AA8);
            for (int k = 0; k < Bout.COST[i]; k++) Shapes.ring(ctx, x + (k - (Bout.COST[i] - 1) / 2f) * 5, y + r + 13.5f, 0, 1.5f, can ? 0xFFB98CFF : 0xFF4A4058);
        }
        return true;
    }

    /** Кіготь, щит, дві стрілки й вінець. */
    private static void glyph(DrawContext ctx, int i, float x, float y, float k, int c) {
        ctx.getMatrices().push();
        ctx.getMatrices().translate(x, y, 0);
        ctx.getMatrices().scale(k, k, 1);
        glyph(ctx, i, 0, 0, c);
        ctx.getMatrices().pop();
    }

    private static void glyph(DrawContext ctx, int i, float x, float y, int c) {
        switch (i) {
            case 0 -> {
                for (int k = -1; k <= 1; k++) Shapes.stream(ctx, x + k * 3.6f + 2, y - 5.5f, x + k * 3.6f - 2, y + 5.5f, 1.4f, 1.1f, c, 0, 0);
            }
            case 1 -> {
                Shapes.stream(ctx, x - 4.6f, y - 3, x, y + 6, -1.6f, 1.2f, c, 0, 0);
                Shapes.stream(ctx, x + 4.6f, y - 3, x, y + 6, 1.6f, 1.2f, c, 0, 0);
                Shapes.stream(ctx, x - 5, y - 3.6f, x + 5, y - 3.6f, 0, 1.3f, c, 0, 0);
            }
            case 2 -> {
                Shapes.stream(ctx, x - 5, y - 2.6f, x + 5, y - 2.6f, 0, 1.1f, c, 0, 0);
                Shapes.stream(ctx, x + 2, y - 5.6f, x + 5, y - 2.6f, 0, 1, c, 0, 0);
                Shapes.stream(ctx, x + 5, y + 2.6f, x - 5, y + 2.6f, 0, 1.1f, c, 0, 0);
                Shapes.stream(ctx, x - 2, y + 5.6f, x - 5, y + 2.6f, 0, 1, c, 0, 0);
            }
            default -> {
                Shapes.stream(ctx, x - 5.5f, y + 4, x + 5.5f, y + 4, 0, 1.5f, c, 0, 0);
                for (int k = -1; k <= 1; k++) {
                    Shapes.stream(ctx, x + k * 5, y + 3.5f, x + k * 5.6f, y - 4.4f + Math.abs(k), 0, 1.1f, c, 0, 0);
                    Shapes.ring(ctx, x + k * 5.6f, y - 5 + Math.abs(k), 0, 1.5f, c);
                }
            }
        }
    }

    // ---- Вибір ----

    static List<Fighter> owned() {
        List<Fighter> all = new ArrayList<>();
        for (Fighter f : Fighter.values()) if (f.owned(Bestiary.kills())) all.add(f);
        return all;
    }
}
