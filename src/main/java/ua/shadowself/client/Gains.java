package ua.shadowself.client;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.resource.language.I18n;
import net.minecraft.util.math.MathHelper;
import ua.shadowself.Net;

import java.util.ArrayList;
import java.util.List;

/** Досвід за завдання: рядок виринає з посудини сили, каже, за що й скільки, і стікає назад. */
public final class Gains {
    private static final int LASTS = 70;

    private static final class Row {
        final String what;
        final int xp;
        int age;

        Row(String what, int xp) {
            this.what = what;
            this.xp = xp;
        }
    }

    private static final List<Row> ROWS = new ArrayList<>();

    private Gains() {
    }

    static void clear() {
        ROWS.clear();
    }

    static void receive(Net.Gain m) {
        ROWS.add(new Row(m.what(), m.xp()));
        while (ROWS.size() > 4) ROWS.remove(0);
    }

    public static int rows() {
        return ROWS.size();
    }

    static void tick() {
        ROWS.removeIf(r -> ++r.age > LASTS);
    }

    static void render(DrawContext ctx, float delta) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (ROWS.isEmpty() || mc.player == null || mc.options.hudHidden) return;
        float y = ctx.getScaledWindowHeight() - Math.max(58, 23 + ShadowHud.roof);
        for (int i = ROWS.size() - 1; i >= 0; i--) {
            Row r = ROWS.get(i);
            float t = r.age + delta, a = MathHelper.clamp(Math.min(t / 7, (LASTS - t) / 14), 0, 1);
            if (a < 0.03f) continue;
            a = a * a * (3 - 2 * a);
            int veil = MathHelper.clamp((int) (255 * a), 4, 255) << 24;
            String many = r.xp > 0 ? "+" + r.xp : "✦", what = I18n.translate("task.shadowself." + r.what);
            float w = Type.HEAD.width(many, 11), x = 10 - 10 * (1 - a);
            Shapes.ring(ctx, x + w / 2, y - 3.5f, 0, 5 + 5 * MathHelper.clamp(1 - t / 12, 0, 1), (int) (90 * a) << 24 | 0xA06CFF, 0x00A06CFF);
            Type.HEAD.shaded(ctx, many, x, y, 11, veil | 0xFFE3A0);
            Type.BODY.shaded(ctx, what, x + w + 5, y, 10, veil | 0xD8C2F6);
            y -= 13 * MathHelper.clamp(t / 7, 0, 1); // рядок, що гасне, місця сусідам не віддає
        }
        ctx.draw();
    }
}
