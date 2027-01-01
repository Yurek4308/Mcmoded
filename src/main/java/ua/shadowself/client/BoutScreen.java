package ua.shadowself.client;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.resource.language.I18n;
import net.minecraft.client.sound.PositionedSoundInstance;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.math.MathHelper;
import org.lwjgl.glfw.GLFW;
import ua.shadowself.Bout;
import ua.shadowself.Fighter;
import ua.shadowself.Net;

import java.util.ArrayList;
import java.util.List;

/** Кого випустити: ліворуч усі, кого здолав, праворуч команда й скільки ще лишилось на неї сили. */
public class BoutScreen extends Screen {
    private static final int COLS = 5, CELL = 44, SIDE = 150;
    private static final Fighter[] ALL = Fighter.values();
    private final List<Integer> team = new ArrayList<>();
    private int over = -1;
    private boolean sent;
    boolean done;

    public BoutScreen() {
        super(Text.translatable("bout.shadowself.title"));
    }

    @Override
    public boolean shouldPause() {
        return false;
    }

    private int x0() {
        return (width - COLS * CELL - 10 - SIDE) / 2;
    }

    private int y0() {
        return Math.max(26, (height - 3 * CELL) / 2 - 8);
    }

    private int spent() {
        int n = 0;
        for (int i : team) n += ALL[i].cost;
        return n;
    }

    private static boolean owned(int i) {
        return ALL[i].owned(Bestiary.kills());
    }

    private int at(double mx, double my) {
        int x = (int) Math.floor((mx - x0()) / CELL), y = (int) Math.floor((my - y0()) / CELL), i = y * COLS + x;
        return x < 0 || x >= COLS || y < 0 || i >= ALL.length ? -1 : i;
    }

    @Override
    public void renderBackground(DrawContext ctx, int mouseX, int mouseY, float delta) {
        ctx.fillGradient(0, 0, width, height, 0xB0080412, 0xD0100820);
    }

    @Override
    public void render(DrawContext ctx, int mouseX, int mouseY, float delta) {
        super.render(ctx, mouseX, mouseY, delta);
        MinecraftClient mc = MinecraftClient.getInstance();
        float time = mc.player == null ? 0 : mc.player.age + delta;
        Net.Bout b = Ring.state();
        int x = x0(), y = y0(), hover = at(mouseX, mouseY);
        if (hover >= 0) over = hover;
        Type.HEAD.centered(ctx, title.getString(), x + COLS * CELL / 2f, y - 9, 14, 0xFFFFE9C4);
        Shapes.pane(ctx, x - 6, y - 4, COLS * CELL + 8, 3 * CELL + 8, time);
        ctx.draw();
        for (int i = 0; i < ALL.length; i++) {
            Fighter f = ALL[i];
            int cx = x + i % COLS * CELL, cy = y + i / COLS * CELL;
            boolean open = owned(i), on = team.contains(i), fits = open && !on && team.size() < Bout.MOST && spent() + f.cost <= Bout.BUDGET;
            ctx.fill(cx, cy, cx + CELL - 3, cy + CELL - 3, on ? 0xA0346A58 : i == hover ? 0x80583A98 : fits ? 0x602A1C50 : 0x50140C24);
            if (on) {
                ctx.fill(cx, cy, cx + CELL - 3, cy + 1, 0xFF9BE8B0);
                ctx.fill(cx, cy + CELL - 4, cx + CELL - 3, cy + CELL - 3, 0xFF9BE8B0);
            }
            ctx.enableScissor(cx + 1, cy + 1, cx + CELL - 4, cy + CELL - 4);
            Bestiary.draw(ctx, f.beast, cx + CELL / 2f - 1.5f, cy + CELL / 2f - 3.5f, 34, 38, i == hover || on ? time * 2.2f : 28, open);
            ctx.disableScissor();
            ctx.draw();
            ctx.getMatrices().push();
            ctx.getMatrices().translate(0, 0, 260);
            for (int k = 0; k < f.cost; k++) Shapes.ring(ctx, cx + 5 + k * 5.4f, cy + CELL - 8, 0, 2, open ? 0xFFB98CFF : 0xFF4A4058);
            Ring.role(ctx, f.role, cx + CELL - 10, cy + 7, 3, open);
            ctx.getMatrices().pop();
        }
        int px = x + COLS * CELL + 10;
        Shapes.pane(ctx, px, y - 4, SIDE, 3 * CELL + 8, time + 30);
        ctx.draw();
        if (over >= 0) about(ctx, ALL[over], owned(over), px, y);
        else {
            float ty = y + 12;
            for (Type.Row r : Type.BODY.wrap(I18n.translate("bout.shadowself.help"), 9.5f, SIDE - 20, 0, 0, 0)) {
                Type.BODY.draw(ctx, r.text(), px + 11, ty, 9.5f, 0xFFEDE2FA);
                ty += 11.5f;
            }
        }
        // Скільки ще можна набрати й кого вже взято
        float by = y + 3 * CELL - 40;
        for (int i = 0; i < Bout.BUDGET; i++) {
            Shapes.ring(ctx, px + 14 + i * 9, by, 0, 3.4f, 0xFF1C1034);
            if (i < Bout.BUDGET - spent()) Shapes.ring(ctx, px + 14 + i * 9, by, 0, 2.8f, 0xFFB98CFF);
        }
        if (b != null) {
            String sec = String.valueOf(MathHelper.ceil(b.left() / 20f));
            Type.HEAD.draw(ctx, sec, px + SIDE - 12 - Type.HEAD.width(sec, 12), by + 4, 12, b.left() < 200 ? 0xFFFF9AA6 : 0xFFFFD98A);
            Net.Bout.Side he = b.side() < 0 ? null : b.sides().get(b.side() ^ 1);
            if (he != null) {
                String s = I18n.translate(he.ready() ? "bout.shadowself.rival_ready" : "bout.shadowself.rival_picks", he.name().getString());
                Type.SLANT.draw(ctx, s, px + 11, by + 14, Type.SLANT.fit(s, 9, SIDE - 20), he.ready() ? 0xFFFFD98A : 0xFFBFA8E0);
            }
        }
        boolean ok = !team.isEmpty() && !sent, on = ok && button(mouseX, mouseY);
        ctx.fill(px + 8, y + 3 * CELL - 19, px + SIDE - 8, y + 3 * CELL - 1, on ? 0xE07A4CC8 : ok ? 0xD0482A80 : 0x80241A38);
        Type.HEAD.centered(ctx, I18n.translate(sent ? "bout.shadowself.waits" : "bout.shadowself.ready"), px + SIDE / 2f, y + 3 * CELL - 6, 11, ok || sent ? 0xFFFFE9C4 : 0xFF8A7AA8);
    }

    private boolean button(double mx, double my) {
        int px = x0() + COLS * CELL + 10, y = y0() + 3 * CELL;
        return mx >= px + 8 && mx < px + SIDE - 8 && my >= y - 19 && my < y - 1;
    }

    private void about(DrawContext ctx, Fighter f, boolean open, int x, int y) {
        String name = open ? f.beast.type().getName().getString() : "???";
        Ring.role(ctx, f.role, x + 14, y + 9, 3.6f, open);
        Type.HEAD.draw(ctx, name, x + 23, y + 13, Type.HEAD.fit(name, 12, SIDE - 34), open ? 0xFFFFB9C2 : 0xFF9A86BC);
        float ty = y + 25;
        List<String> say = new ArrayList<>();
        if (!open) say.add(I18n.translate("bout.shadowself.locked"));
        else {
            say.add(I18n.translate("bout.shadowself.role." + f.role));
            say.add(I18n.translate("bout.shadowself.stats", Math.round(f.health()), Math.round(f.harm())));
            say.add(I18n.translate("bout.shadowself.crown.is", I18n.translate("bout.shadowself.crown." + f.id())));
        }
        for (int i = 0; i < say.size(); i++) for (Type.Row r : Type.BODY.wrap(say.get(i), 9, SIDE - 22, 0, 0, 0)) {
            Type.BODY.draw(ctx, r.text(), x + 11, ty, 9, i == 0 ? 0xFFEDE2FA : i == 1 ? 0xFFCDBBE8 : 0xFFFFE08A);
            ty += 10.6f;
        }
    }

    private void click(float pitch) {
        MinecraftClient.getInstance().getSoundManager().play(PositionedSoundInstance.master(SoundEvents.UI_BUTTON_CLICK, pitch));
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        int i = at(mx, my);
        if (i >= 0 && !sent) {
            toggle(i);
            return true;
        }
        if (button(mx, my)) {
            ready();
            return true;
        }
        return super.mouseClicked(mx, my, button);
    }

    public void toggle(int i) {
        if (team.remove((Integer) i)) {
            click(0.6f);
            return;
        }
        if (!owned(i) || team.size() >= Bout.MOST || spent() + ALL[i].cost > Bout.BUDGET) {
            click(0.4f);
            return;
        }
        team.add(i);
        click(0.9f);
    }

    public void ready() {
        if (team.isEmpty() || sent) return;
        sent = true;
        click(1.1f);
        Ring.send(2, team.toArray(new Integer[0]));
    }

    @Override
    public boolean keyPressed(int key, int scan, int modifiers) {
        if (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) {
            ready();
            return true;
        }
        return super.keyPressed(key, scan, modifiers);
    }

    /** Закрив, не обравши, - передумав. */
    @Override
    public void close() {
        if (!done && !sent) Ring.send(4);
        super.close();
    }
}
