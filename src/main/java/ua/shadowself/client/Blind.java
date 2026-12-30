package ua.shadowself.client;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.resource.language.I18n;
import net.minecraft.util.math.MathHelper;
import ua.shadowself.Net;

/** Хованки на екрані: спершу очі заплющено й лічиш, а тоді вгорі видно, скількох уже знайдено й скільки ще часу. */
public final class Blind {
    private static Net.Seek now = new Net.Seek(0, 0, 0, 0);
    private static int age;
    private static float dark, lastDark, show, lastShow, pop;

    private Blind() {
    }

    static void clear() {
        now = new Net.Seek(0, 0, 0, 0);
        dark = lastDark = show = lastShow = 0;
    }

    static void receive(Net.Seek m) {
        if (m.found() > now.found() && m.stage() == now.stage()) pop = 1;
        now = m.stage() == 0 && now.stage() != 0 ? new Net.Seek(0, m.found(), Math.max(m.all(), 1), 0) : m;
        age = 0;
    }

    public static int stage() {
        return now.stage();
    }

    static void tick() {
        age++;
        lastDark = dark;
        lastShow = show;
        dark = MathHelper.clamp(dark + (now.stage() == 1 ? 0.12f : -0.1f), 0, 1);
        show = MathHelper.clamp(show + (now.stage() == 2 ? 0.1f : -0.06f), 0, 1);
        pop = Math.max(0, pop - 0.08f);
    }

    static void render(DrawContext ctx, float delta) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.player == null) return;
        int w = ctx.getScaledWindowWidth(), h = ctx.getScaledWindowHeight();
        float shut = MathHelper.lerp(delta, lastDark, dark), time = mc.player.age + delta;
        if (shut > 0.01f) {
            lids(ctx, w, h, shut, 0x05030A);
            int left = MathHelper.ceil(Math.max(1, now.ticks() - age) / 20f);
            float beat = 1 - (Math.max(0, now.ticks() - age - delta) % 20) / 20f;
            if (now.stage() == 1 && shut > 0.8f) {
                int veil = MathHelper.clamp((int) (255 * Math.min(1, (1 - beat) * 1.6f)), 5, 255) << 24;
                Type.HEAD.centered(ctx, String.valueOf(left), w / 2f, h / 2f + 14, 44 + 10 * beat, veil | 0xFFE3A0);
                Type.SLANT.centered(ctx, I18n.translate("hide.shadowself.count"), w / 2f, h / 2f + 38, 12, 0xFFBFA8E0);
                ctx.draw();
            }
        }
        float a = MathHelper.lerp(delta, lastShow, show);
        if (a < 0.02f || mc.options.hudHidden) return;
        a = a * a * (3 - 2 * a);
        String title = I18n.translate("hide.shadowself.title");
        int sec = Math.max(0, now.ticks() - age) / 20, n = Math.max(1, now.all());
        String left = sec / 60 + ":" + (sec % 60 < 10 ? "0" : "") + sec % 60;
        float wide = Math.max(Type.BODY.width(title, 11) + Type.HEAD.width(left, 11) + 34, 30 + n * 14), x = w / 2f - wide / 2, y = 6 - 40 * (1 - a);
        Shapes.pane(ctx, x, y, wide, 32, time);
        ctx.draw();
        Type.BODY.draw(ctx, title, x + 12, y + 14, 11, 0xFFF0E4FF);
        Type.HEAD.draw(ctx, left, x + wide - 12 - Type.HEAD.width(left, 11), y + 14, 11, sec < 20 && time % 10 < 5 ? 0xFFFF9AA8 : 0xFFFFD98A);
        for (int i = 0; i < n; i++) { // пари очей: чиї знайдено, ті розплющені
            float px = w / 2f + (i - (n - 1) / 2f) * 14;
            boolean got = i < now.found();
            float r = got ? 2.2f + (i == now.found() - 1 ? 2 * pop : 0) : 1;
            for (int s = -1; s <= 1; s += 2) if (got) Shapes.ring(ctx, px + s * 3, y + 23, 0, r, 0xFFFFE3A0);
            else ctx.fill((int) (px + s * 3 - 2), (int) y + 23, (int) (px + s * 3 + 2), (int) y + 24, 0xFF7A68A0);
        }
        ctx.draw();
    }

    /** Повіки: сходяться згори й знизу дугою. */
    static void lids(DrawContext ctx, int w, int h, float shut, int color) {
        if (shut >= 0.995f) {
            ctx.fill(0, 0, w, h, 0xFF000000 | color);
            return;
        }
        float k = shut * shut * (3 - 2 * shut);
        int step = 4;
        for (int x = 0; x < w; x += step) {
            float u = (x + step / 2f) / w * 2 - 1, arc = 1 - 0.55f * (1 - u * u) * (1 - k);
            int d = Math.round(h * 0.53f * k * arc);
            ctx.fill(x, 0, x + step, d, 0xFF000000 | color);
            ctx.fill(x, h - d, x + step, h, 0xFF000000 | color);
            int soft = Math.round(26 * Math.min(1, k * 4));
            ctx.fillGradient(x, d, x + step, d + soft, 0xE0000000 | color, color);
            ctx.fillGradient(x, h - d - soft, x + step, h - d, color, 0xE0000000 | color);
        }
    }
}
