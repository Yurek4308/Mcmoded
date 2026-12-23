package ua.shadowself.client;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.text.Text;
import ua.shadowself.Net;
import ua.shadowself.ShadowData;

/** Темна шкала енергії в лівому нижньому куті. */
public class ShadowHud {
    private static final int WIDTH = 84;

    public static void render(DrawContext ctx, boolean controlling) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null || client.options.hudHidden) return;
        Net.Sync s = Net.CLIENT.get(client.player.getId());
        if (s == null) return;
        TextRenderer font = client.textRenderer;
        boolean max = s.level() >= ShadowData.MAX_LEVEL;
        float full = ShadowData.maxEnergy(s.level());

        int x = 8, y = ctx.getScaledWindowHeight() - 22;
        ctx.drawText(font, Text.translatable("hud.shadowself.level", s.level()), x, y - 11, 0xFFC9A6FF, true);
        if (s.shadows() > 0) {
            String out = "×" + s.shadows();
            ctx.drawText(font, out, x + WIDTH - font.getWidth(out), y - 11, 0xFFFFFFFF, true);
        }

        // Рамка, фон, енергія
        ctx.fill(x - 1, y - 1, x + WIDTH + 1, y + 10, 0xFF5B3A86);
        ctx.fill(x, y, x + WIDTH, y + 9, 0xFF1E1826);
        int fill = max ? WIDTH : Math.round(WIDTH * Math.min(1, s.energy() / full));
        ctx.fillGradient(x, y, x + fill, y + 9, 0xFF3D1C6B, 0xFF0A0510);
        String text = max ? "∞" : Math.round(s.energy()) + " / " + Math.round(full);
        ctx.drawText(font, text, x + (WIDTH - font.getWidth(text)) / 2, y + 1, 0xFFFFFFFF, true);

        // Досвід тіні
        ctx.fill(x, y + 12, x + WIDTH, y + 14, 0xFF1E1826);
        int xp = max ? WIDTH : WIDTH * s.xp() / ShadowData.xpNeeded(s.level());
        ctx.fill(x, y + 12, x + Math.min(WIDTH, xp), y + 14, 0xFFB070FF);

        if (controlling) {
            Text t = Text.translatable("hud.shadowself.controlling", Text.keybind("key.shadowself.bind"), Text.keybind("key.shadowself.control"));
            ctx.drawText(font, t, (ctx.getScaledWindowWidth() - font.getWidth(t)) / 2, 12, 0xFFC9A6FF, true);
        }
    }
}
