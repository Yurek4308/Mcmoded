package ua.shadowself.client;

import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.resource.language.I18n;
import net.minecraft.client.sound.PositionedSoundInstance;
import net.minecraft.item.ItemStack;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import ua.shadowself.Net;
import ua.shadowself.ShadowSelf;

import java.util.List;

/** Ранкова записка від зграї: клаптик паперу, на якому дописується, що зібрано за ніч. */
public final class Tally {
    private static final Identifier PAPER = ShadowSelf.id("textures/gui/tally.png");
    private static final int WIDE = 148, TOP = 30, ROW = 17, LASTS = 20 * 13;
    private static Net.Tally note;
    private static int age;

    private Tally() {
    }

    static void receive(Net.Tally m) {
        note = m;
        age = 0;
        MinecraftClient.getInstance().getSoundManager().play(PositionedSoundInstance.master(SoundEvents.ITEM_BOOK_PAGE_TURN, 0.9f, 0.9f));
    }

    static void clear() {
        note = null;
    }

    /** Скільки рядків у записці, що зараз на екрані. */
    public static int rows() {
        return note == null ? 0 : note.list().size();
    }

    static void tick(MinecraftClient client) {
        if (note != null && client.currentScreen == null && ++age > LASTS) note = null;
    }

    static void render(DrawContext ctx, float delta) {
        if (note == null) return;
        MinecraftClient client = MinecraftClient.getInstance();
        float t = age + delta, in = 1 - (float) Math.pow(1 - MathHelper.clamp(t / 14, 0, 1), 3), out = MathHelper.clamp((t - LASTS + 14) / 14, 0, 1);
        List<ItemStack> list = note.list();
        boolean two = list.size() > 6;
        int lines = two ? (list.size() + 1) / 2 : list.size(), w = two ? WIDE + 62 : WIDE, h = TOP + lines * ROW + (note.lost() > 0 ? 26 : 14);
        float x = 8 - (w + 20) * (1 - in) - (w + 20) * out * out, y = Math.max(26, Math.min(62, ctx.getScaledWindowHeight() - 104 - h)); // під підказкою шляху, але над голосом тіні
        ctx.getMatrices().push();
        ctx.getMatrices().translate(x + w / 2f, y + h / 2f, 0);
        ctx.getMatrices().multiply(net.minecraft.util.math.RotationAxis.POSITIVE_Z.rotationDegrees(-1.6f + 6 * (1 - in) + 0.35f * MathHelper.sin(t * 0.05f)));
        ctx.getMatrices().translate(-w / 2f, -h / 2f, 0);
        RenderSystem.enableBlend();
        ctx.setShaderColor(0, 0, 0, 0.35f);
        paper(ctx, 3, 4, w, h);
        ctx.setShaderColor(1, 1, 1, 1);
        paper(ctx, 0, 0, w, h);
        String title = I18n.translate("hud.shadowself.tally");
        write(ctx, Type.HEAD, title, w / 2f - Type.HEAD.width(title, 14) / 2, 20, 14, 0x3A2238, t - 8);
        for (int i = 0; i < list.size(); i++) {
            int col = two ? i % 2 : 0, row = two ? i / 2 : i;
            float at = t - 16 - i * 7, cw = two ? w / 2f - 8 : w - 16, rx = 9 + col * (cw + 2), ry = TOP + row * ROW;
            if (at <= 0) break;
            float pop = 1 + 0.35f * MathHelper.clamp(1 - at / 6, 0, 1);
            ctx.getMatrices().push();
            ctx.getMatrices().translate(rx + 8, ry + 5, 0);
            ctx.getMatrices().scale(pop * 0.86f, pop * 0.86f, 1);
            ctx.drawItem(list.get(i), -8, -8);
            ctx.getMatrices().pop();
            String many = "×" + note.many().get(i), name = list.get(i).getName().getString();
            float mw = Type.HEAD.width(many, 11);
            write(ctx, Type.SLANT, name, rx + 20, ry + 9, Type.SLANT.fit(name, 10.5f, cw - 28 - mw), 0x4A3050, at);
            write(ctx, Type.HEAD, many, rx + cw - mw - 2, ry + 9, 11, 0x7A2F4A, at - 4);
        }
        if (note.lost() > 0) {
            String full = I18n.translate("hud.shadowself.tally.full");
            write(ctx, Type.SLANT, full, 12, h - 12, Type.SLANT.fit(full, 9.5f, w - 24), 0x9A3A3A, t - 24 - list.size() * 7);
        }
        ctx.getMatrices().pop();
    }

    /** Літери лягають одна за одною. */
    private static void write(DrawContext ctx, Type font, String s, float x, float y, float size, int color, float t) {
        if (t <= 0) return;
        font.draw(ctx, s, x, y, size, 0, (i, move) -> MathHelper.clamp((int) (255 * (t * 1.6f - i) / 4), 0, 255) << 24 | color);
    }

    /** Папір із рваними краями: кути свої, середина тягнеться. */
    private static void paper(DrawContext ctx, int x, int y, int w, int h) {
        int c = 24, s = 128;
        int[] xs = {x, x + c, x + w - c, x + w}, ys = {y, y + c, y + h - c, y + h}, us = {0, c * 2, s * 2 - c * 2, s * 2};
        for (int i = 0; i < 3; i++) for (int j = 0; j < 3; j++) if (xs[i + 1] > xs[i] && ys[j + 1] > ys[j]) ctx.drawTexture(PAPER, xs[i], ys[j], xs[i + 1] - xs[i], ys[j + 1] - ys[j], us[i], us[j], us[i + 1] - us[i], us[j + 1] - us[j], s * 2, s * 2);
    }
}
