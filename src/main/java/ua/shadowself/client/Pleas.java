package ua.shadowself.client;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.resource.language.I18n;
import net.minecraft.util.math.MathHelper;
import org.lwjgl.glfw.GLFW;
import ua.shadowself.Net;

import java.util.List;

/** Картка з чужим запитанням: хто й чого хоче, скільки ще чекає і дві клавіші, щоб відповісти. */
public final class Pleas {
    private static KeyBinding yes, no;
    private static Net.Ask now;
    private static int left, total;
    private static float shown, lastShown;

    private Pleas() {
    }

    static void init() {
        yes = ShadowSelfClient.key("agree", GLFW.GLFW_KEY_ENTER);
        no = ShadowSelfClient.key("refuse", GLFW.GLFW_KEY_BACKSPACE);
    }

    static void clear() {
        now = null;
        left = 0;
        shown = lastShown = 0;
    }

    static void receive(Net.Ask m) {
        left = m.ticks();
        if (m.ticks() <= 0) return;
        now = m;
        total = m.ticks();
    }

    /** Чи питають зараз: для перевірки. */
    public static boolean asking() {
        return left > 0 && now != null;
    }

    static void tick(MinecraftClient mc) {
        lastShown = shown;
        shown = MathHelper.clamp(shown + (left > 0 ? 0.12f : -0.12f), 0, 1);
        if (left > 0) left--;
        boolean a = false, b = false;
        while (yes.wasPressed()) a = true;
        while (no.wasPressed()) b = true;
        if (left <= 0 || !a && !b) return;
        ShadowSelfClient.send(a ? Net.YES : Net.NO);
        left = 0;
    }

    static void hud(DrawContext ctx, float delta) {
        MinecraftClient mc = MinecraftClient.getInstance();
        float a = MathHelper.lerp(delta, lastShown, shown);
        if (now == null || a <= 0.02f || mc.player == null || mc.options.hudHidden) return;
        a = a * a * (3 - 2 * a);
        float time = mc.player.age + delta;
        List<Type.Row> rows = Type.BODY.wrap(now.words().getString(), 10.5f, 190, 0, 0, 0);
        String y = yes.getBoundKeyLocalizedText().getString() + " · " + I18n.translate("commune.shadowself.button.yes"), n = no.getBoundKeyLocalizedText().getString() + " · " + I18n.translate("commune.shadowself.button.no");
        float wide = 236, high = 34 + rows.size() * 13, x = ctx.getScaledWindowWidth() / 2f - wide / 2, top = 44 - 70 * (1 - a);
        Shapes.pane(ctx, x, top, wide, high, time);
        ctx.draw();
        float part = MathHelper.clamp((left - delta) / Math.max(1, total), 0, 1);
        Shapes.ring(ctx, x + 18, top + high / 2, 7, 10, 0xFF2A1848);
        Shapes.arc(ctx, x + 18, top + high / 2, 7, 10, part, part < 0.25f ? 0xFFFF9AA6 : 0xFFFFD98A);
        Shapes.ring(ctx, x + 18, top + high / 2, 0, 3.2f + 0.7f * MathHelper.sin(time * 0.2f), 0xFFFFC060);
        for (int i = 0; i < rows.size(); i++) Type.BODY.draw(ctx, rows.get(i).text(), x + 36, top + 17 + i * 13, 10.5f, 0xFFF0E4FF);
        float half = (wide - 48) / 2;
        key(ctx, y, x + 36, top + high - 15, half - 3, 0xFF245A44, 0xFFB8FFD6);
        key(ctx, n, x + 36 + half + 1, top + high - 15, half - 3, 0xFF5A2433, 0xFFFFC2CA);
    }

    private static void key(DrawContext ctx, String s, float x, float y, float w, int back, int front) {
        float size = Type.BODY.fit(s, 9, w - 8);
        ctx.fill(Math.round(x), Math.round(y - 1), Math.round(x + w), Math.round(y + 11), back);
        ctx.fill(Math.round(x), Math.round(y + 10), Math.round(x + w), Math.round(y + 11), front);
        Type.BODY.centered(ctx, s, x + w / 2, y + 8, size, front);
    }
}
