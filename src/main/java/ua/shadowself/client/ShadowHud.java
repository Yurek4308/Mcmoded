package ua.shadowself.client;

import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import ua.shadowself.Net;
import ua.shadowself.ShadowData;
import ua.shadowself.ShadowSelf;

/** Посудина з рідкою тінню в лівому нижньому куті та іконки того, що зараз увімкнено. */
public class ShadowHud {
    private static final int WIDTH = 84;
    private static final Identifier FLUID = ShadowSelf.id("textures/gui/fluid.png");
    private static final Object[][] MODES = {{ShadowData.FORM, "form"}, {ShadowData.ARMOR, "armor"}, {ShadowData.WINGS, "wings"},
            {ShadowData.SHIELD, "shield"}, {ShadowData.MEDITATE, "meditate"}, {ShadowData.SWIM, "swim"}};
    private static float shown = -1;

    public static void render(DrawContext ctx, boolean controlling, float delta) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null || client.options.hudHidden) return;
        Net.Sync s = Net.CLIENT.get(client.player.getId());
        if (s == null) return;
        TextRenderer font = client.textRenderer;
        float time = client.player.age + delta;
        float calm = ShadowAnim.get(client.player.getId(), ShadowData.MEDITATE, delta);
        if (calm > 0 && client.options.getPerspective().isFirstPerson()) vignette(ctx, calm * (0.75f + 0.25f * MathHelper.sin(time * 0.07f)));

        boolean max = s.level() >= ShadowData.MAX_LEVEL;
        float full = ShadowData.maxEnergy(s.level()), part = max ? 1 : Math.min(1, s.energy() / full);
        shown = shown < 0 ? part : MathHelper.lerp(Math.min(1, delta * 0.15f), shown, part);

        int x = 8, y = ctx.getScaledWindowHeight() - 23;
        ctx.drawText(font, Text.translatable("hud.shadowself.level", s.level()), x, y - 11, 0xFFC9A6FF, true);
        if (s.shadows() > 0) {
            String out = "×" + s.shadows();
            ctx.drawText(font, out, x + WIDTH - font.getWidth(out), y - 11, 0xFFFFFFFF, true);
        }
        // Заокруглена посудина
        ctx.fill(x, y - 1, x + WIDTH, y + 12, 0xFF6B4A9C);
        ctx.fill(x - 1, y, x + WIDTH + 1, y + 11, 0xFF6B4A9C);
        ctx.fill(x, y, x + WIDTH, y + 11, 0xFF0D0915);
        int fill = Math.round(WIDTH * shown);
        if (fill > 0) {
            RenderSystem.enableBlend();
            ctx.drawTexture(FLUID, x, y, time * 0.35f, 0, fill, 11, 64, 11);
            ctx.fill(x, y, x + fill, y + 1, 0x60D9BCFF);
            if (fill < WIDTH) { // край рідини хлюпає
                for (int i = 0; i < 11; i++) {
                    int w = Math.round(1.5f + 1.5f * MathHelper.sin(time * 0.2f + i * 0.7f));
                    ctx.fill(x + fill, y + i, Math.min(x + WIDTH, x + fill + w), y + i + 1, 0xFF3C2166);
                }
            }
        }
        String text = max ? "∞" : Math.round(s.energy()) + " / " + Math.round(full);
        ctx.drawText(font, text, x + (WIDTH - font.getWidth(text)) / 2, y + 2, 0xFFFFFFFF, true);
        ctx.fill(x, y + 14, x + WIDTH, y + 16, 0xFF1E1826);
        int xp = max ? WIDTH : WIDTH * s.xp() / ShadowData.xpNeeded(s.level());
        ctx.fill(x, y + 14, x + Math.min(WIDTH, xp), y + 16, 0xFFB070FF);

        int ix = x;
        for (Object[] mode : MODES) {
            if ((s.flags() & (int) mode[0]) == 0) continue;
            ctx.drawTexture(ShadowSelf.id("textures/gui/" + mode[1] + ".png"), ix, y - 28, 16, 16, 0, 0, 32, 32, 32, 32);
            ix += 17;
        }

        SkillBar.render(ctx, s, controlling, delta);
        if (controlling) {
            Text t = Text.translatable("hud.shadowself.controlling", Text.keybind("key.shadowself.control"));
            int w = font.getWidth(t), cx = ctx.getScaledWindowWidth() / 2, ty = ctx.getScaledWindowHeight() - 48;
            ctx.fill(cx - w / 2 - 5, ty - 4, cx + w / 2 + 5, ty + 12, 0xA00B0614);
            ctx.drawText(font, t, cx - w / 2, ty, 0xFFC9A6FF, true);
            vignette(ctx, 0.8f);
        }
    }

    /** Темні краї екрана, що дихають. */
    private static void vignette(DrawContext ctx, float power) {
        int w = ctx.getScaledWindowWidth(), h = ctx.getScaledWindowHeight(), color = (int) (power * 170) << 24 | 0x0C0518;
        ctx.fillGradient(0, 0, w, h / 3, color, 0x000C0518);
        ctx.fillGradient(0, h - h / 3, w, h, 0x000C0518, color);
        int strips = 18, side = w / 6;
        for (int i = 0; i < strips; i++) {
            int a = (int) (power * 150 * (1 - i / (float) strips)) << 24 | 0x0C0518, x0 = side * i / strips, x1 = side * (i + 1) / strips;
            ctx.fill(x0, 0, x1, h, a);
            ctx.fill(w - x1, 0, w - x0, h, a);
        }
    }
}
