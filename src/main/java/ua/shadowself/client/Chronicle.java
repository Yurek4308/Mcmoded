package ua.shadowself.client;

import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.sound.PositionedSoundInstance;
import net.minecraft.client.toast.Toast;
import net.minecraft.client.toast.ToastManager;
import net.minecraft.item.ItemStack;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.OrderedText;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import org.lwjgl.glfw.GLFW;
import ua.shadowself.Lore;
import ua.shadowself.ModItems;
import ua.shadowself.Net;
import ua.shadowself.ShadowSelf;

import java.util.ArrayList;
import java.util.List;

/** Вкладка «Літопис»: ліворуч частини й сторінки, праворуч сама сторінка з малюнком тушшю. */
public final class Chronicle {
    private static final Lore.Page[] ALL = Lore.Page.values();
    private static final int LIST = 142, HEAD = 16, ROW = 13, ART_W = 192, ART_H = 72;

    private static long open, read;
    private static Lore.Page page = Lore.Page.DROP;
    private static Lore.Part part = Lore.Part.ABYSS;
    /** Коли сторінку розгорнули й чи вона тоді була ще не прочитана: від цього залежить, як швидко проступає чорнило. */
    private static float since = -1;
    private static boolean slow, held;
    private static float scroll, wanted, most;

    private Chronicle() {
    }

    static void receive(MinecraftClient client, Net.Chronicle m) {
        open = m.open();
        read = m.read() | read & open;
        if (m.fresh() < 0) {
            read = m.read();
            return;
        }
        Lore.Page fresh = ALL[m.fresh() % ALL.length];
        page = fresh; // меню одразу відкриється на новій сторінці
        part = fresh.part;
        since = -1;
        News old = client.getToastManager().getToast(News.class, News.KEY);
        if (old != null) old.add(fresh);
        else client.getToastManager().add(new News(fresh));
    }

    static void clear() {
        open = read = 0;
        page = Lore.Page.DROP;
        part = Lore.Part.ABYSS;
        since = -1;
    }

    public static boolean isOpen(Lore.Page g) {
        return g.in(open);
    }

    public static boolean isRead(Lore.Page g) {
        return g.in(read);
    }

    static int unread() {
        return Long.bitCount(open & ~read);
    }

    public static void show(Lore.Page g) {
        page = g;
        part = g.part;
        since = -1;
    }

    private static List<Lore.Page> of(Lore.Part part) {
        List<Lore.Page> list = new ArrayList<>();
        for (Lore.Page g : ALL) if (g.part == part) list.add(g);
        return list;
    }

    private static int left(int width) {
        return Math.max(4, width / 2 - 212);
    }

    /** Що під курсором: сторінка, частина або кнопка голосу (сама ця мітка). */
    private static Object at(double mx, double my, int width, int height) {
        int x = left(width), y = 24;
        if (mx < x || mx >= x + LIST) return null;
        for (Lore.Part p : Lore.Part.values()) {
            if (my >= y && my < y + HEAD) return p;
            y += HEAD + 1;
            if (p != part) continue;
            for (Lore.Page g : of(p)) {
                if (my >= y && my < y + ROW) return g;
                y += ROW;
            }
            y += 2;
        }
        return my >= height - 17 && my < height - 3 ? "voice" : null;
    }

    static boolean click(double mx, double my, int width, int height) {
        Object o = at(mx, my, width, height);
        if (o instanceof Lore.Part p) {
            part = p;
            Lore.Page best = null; // розгорнули частину: одразу показати в ній найсвіжіше
            for (Lore.Page g : of(p)) if (g.in(open) && (best == null || !g.in(read) && best.in(read))) best = g;
            show(best == null ? of(p).get(0) : best);
        } else if (o instanceof Lore.Page g) show(g);
        else if (o != null) Voice.toggle();
        return o != null;
    }

    static boolean key(int key) {
        int step = key == GLFW.GLFW_KEY_DOWN || key == GLFW.GLFW_KEY_RIGHT ? 1 : key == GLFW.GLFW_KEY_UP || key == GLFW.GLFW_KEY_LEFT ? -1 : 0;
        if (step == 0) return false;
        // Стрілки гортають лише те, що вже можна читати
        for (int i = page.ordinal() + step; i >= 0 && i < ALL.length; i += step) if (ALL[i].in(open)) {
            show(ALL[i]);
            MinecraftClient.getInstance().getSoundManager().play(PositionedSoundInstance.master(SoundEvents.ITEM_BOOK_PAGE_TURN, 0.9f));
            break;
        }
        return true;
    }

    /** Колесо гортає довгий текст; якщо все й так видно - хай перемикає вкладки. */
    static boolean wheel(double mx, double dy, int width) {
        if (most <= 0 || mx < left(width) + LIST) return false;
        held = true;
        wanted = MathHelper.clamp(wanted - (float) dy * 24, 0, most);
        return true;
    }

    static void page(DrawContext ctx, TextRenderer font, int width, int height, int mouseX, int mouseY, float time) {
        int x = left(width), y = 24;
        Object over = at(mouseX, mouseY, width, height);
        for (Lore.Part p : Lore.Part.values()) {
            boolean on = p == part, hot = over == p;
            int known = 0, all = 0, news = 0;
            for (Lore.Page g : of(p)) {
                all++;
                if (g.in(open)) known++;
                if (g.in(open) && !g.in(read)) news++;
            }
            ctx.fill(x, y, x + LIST, y + HEAD, on ? 0xE0301556 : hot ? 0xD0241440 : 0xC0120920);
            ctx.fill(x, y, x + 2, y + HEAD, on ? 0xFFC9A0FF : 0xFF5B3C8C);
            ctx.drawText(font, p.title(), x + 8, y + 4, on ? 0xFFFFFFFF : 0xFFCDBBE8, true);
            String count = known + "/" + all;
            ctx.drawText(font, count, x + LIST - 5 - font.getWidth(count), y + 4, news > 0 ? 0xFFFFD98A : 0xFF8E7AB0, true);
            y += HEAD + 1;
            if (!on) continue;
            for (Lore.Page g : of(p)) {
                boolean got = g.in(open), here = g == page;
                if (here || over == g) ctx.fill(x + 4, y, x + LIST, y + ROW - 1, here ? 0xC0482080 : 0x90301850);
                Text name = got ? g.title() : Text.literal("· · ·");
                int room = LIST - 22, w = font.getWidth(name);
                float k = Math.min(1, room / (float) Math.max(1, w));
                ctx.getMatrices().push();
                ctx.getMatrices().translate(x + 14, y + 2 + 4 * (1 - k), 0);
                ctx.getMatrices().scale(k, k, 1);
                ctx.drawText(font, name, 0, 0, here ? 0xFFFFFFFF : got ? 0xFFD9CBEF : 0xFF6E6480, true);
                ctx.getMatrices().pop();
                if (got && !g.in(read)) Shapes.ring(ctx, x + 8.5f, y + 6, 0, 2.2f + 0.4f * MathHelper.sin(time * 0.2f), 0xFFFFE3A0, 0xFFFFC04A);
                y += ROW;
            }
            y += 2;
        }
        boolean hot = "voice".equals(over);
        int by = height - 17;
        ctx.fill(x, by, x + LIST, by + 14, hot ? 0xE0341A5C : 0xC0140A22);
        ctx.fill(x, by + 13, x + LIST, by + 14, Voice.on() ? 0xFFB98CFF : 0xFF3A2358);
        ctx.drawCenteredTextWithShadow(font, Text.translatable("menu.shadowself.voice." + (Voice.on() ? "on" : "off")), x + LIST / 2, by + 3, Voice.on() ? 0xE4D6FF : 0xA596BC);
        leaf(ctx, font, x + LIST + 6, 24, Math.min(width - 4, width / 2 + 212), height - 3, time);
    }

    /** Аркуш праворуч. */
    private static void leaf(DrawContext ctx, TextRenderer font, int x, int y, int right, int bottom, float time) {
        int w = right - x, h = bottom - y;
        Shapes.pane(ctx, x, y, w - 2, h, time);
        boolean got = page.in(open);
        if (since < 0 || since > time) {
            since = time;
            slow = got && !page.in(read);
            scroll = wanted = 0;
            held = false;
            if (slow) {
                read |= 1L << page.ordinal();
                ShadowSelfClient.send(Net.READ + page.ordinal());
            }
        }
        float t = time - since;
        if (!got) {
            float beat = 0.5f + 0.5f * MathHelper.sin(time * 0.08f);
            Shapes.ring(ctx, x + w / 2f, y + h / 2f - 14, 0, 15 + 2 * beat, 0xF0050209, 0x30301850);
            Shapes.ring(ctx, x + w / 2f, y + h / 2f - 14, 15 + 2 * beat, 24 + 3 * beat, 0x50301850, 0x00301850);
            List<OrderedText> lines = font.wrapLines(page.hint(), w - 40);
            for (int i = 0; i < lines.size(); i++) ctx.drawCenteredTextWithShadow(font, lines.get(i), x + w / 2, y + h / 2 + 18 + i * 10, 0x9C86C6);
            most = 0;
            return;
        }
        List<OrderedText> lines = font.wrapLines(page.text(), w - 30);
        int aw = Math.min(ART_W, w - 24), ah = aw * ART_H / ART_W, tall = ah + 26 + lines.size() * 10 + 8, room = h - 12;
        most = Math.max(0, tall - room);
        // Поки чорнило проступає, аркуш сам іде слідом за рядком; коліщатко це спиняє
        if (slow && !held && most > 0) wanted = Math.max(wanted, 8 + ah + 22 + Math.min(lines.size(), (t - 14) / 5) * 10 + 18 - room);
        wanted = MathHelper.clamp(wanted, 0, most);
        scroll += (wanted - scroll) * (held ? 0.35f : 0.06f);
        ctx.enableScissor(x + 3, y + 6, right - 4, bottom - 6);
        ctx.getMatrices().push();
        ctx.getMatrices().translate(0, -scroll + Math.max(0, (room - tall) / 3f), 0);
        // Малюнок проступає, як туш на вологому папері
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        ctx.setShaderColor(1, 1, 1, MathHelper.clamp(t / (slow ? 24 : 6), 0, 1));
        Identifier art = ShadowSelf.id("textures/gui/lore/" + page.id() + ".png");
        ctx.drawTexture(art, x + (w - aw) / 2, y + 8, aw, ah, 0, 0, ART_W * 2, ART_H * 2, ART_W * 2, ART_H * 2);
        ctx.setShaderColor(1, 1, 1, 1);
        int ty = y + 8 + ah + 7;
        int a = MathHelper.clamp((int) (255 * t / 6), 9, 255) << 24;
        Text name = page.title();
        ctx.drawText(font, name, x + (w - font.getWidth(name)) / 2, ty, a | 0xFFE3A0, true);
        ty += 15;
        for (int i = 0; i < lines.size(); i++) {
            float in = MathHelper.clamp((t - (slow ? 14 + i * 5 : 2 + i * 0.6f)) / (slow ? 12 : 5), 0, 1);
            if (in <= 0.04f) break;
            ctx.drawText(font, lines.get(i), x + 14, Math.round(ty + i * 10 + 2 * (1 - in)), (int) (255 * in) << 24 | 0xDDD0F2, true);
        }
        ctx.getMatrices().pop();
        ctx.disableScissor();
        if (most > 0) { // повзунок: далі ще є текст
            int track = h - 24, bar = Math.max(12, track * room / tall), at = Math.round((track - bar) * scroll / most);
            ctx.fill(right - 9, y + 12, right - 7, y + 12 + track, 0x60301850);
            ctx.fill(right - 9, y + 12 + at, right - 7, y + 12 + at + bar, 0xC0B98CFF);
        }
    }

    /** Сповіщення «нова сторінка»: кілька поспіль складаються в одне. */
    private static final class News implements Toast {
        static final Object KEY = new Object();
        private final List<Lore.Page> pages = new ArrayList<>();
        private boolean changed;
        private long start;

        News(Lore.Page g) {
            pages.add(g);
        }

        void add(Lore.Page g) {
            pages.add(g);
            changed = true;
        }

        @Override
        public Object getType() {
            return KEY;
        }

        @Override
        public Visibility draw(DrawContext ctx, ToastManager manager, long now) {
            if (changed) {
                start = now;
                changed = false;
            }
            TextRenderer font = manager.getClient().textRenderer;
            Shapes.pane(ctx, 2, 2, getWidth() - 5, getHeight() - 4, now / 50f);
            ctx.drawItem(new ItemStack(ModItems.PAGE), 9, 8);
            Text head = pages.size() == 1 ? Text.translatable("toast.shadowself.page") : Text.translatable("toast.shadowself.pages", pages.size());
            fit(ctx, font, head, 7, 0xFFB98CFF);
            fit(ctx, font, pages.get(pages.size() - 1).title(), 18, 0xFFFFE3A0);
            return now - start < 5200 ? Visibility.SHOW : Visibility.HIDE;
        }

        @Override
        public int getWidth() {
            return 178;
        }

        private void fit(DrawContext ctx, TextRenderer font, Text text, int y, int color) {
            float k = Math.min(1, (getWidth() - 42f) / Math.max(1, font.getWidth(text)));
            ctx.getMatrices().push();
            ctx.getMatrices().translate(31, y + 4 * (1 - k), 0);
            ctx.getMatrices().scale(k, k, 1);
            ctx.drawText(font, text, 0, 0, color, true);
            ctx.getMatrices().pop();
        }
    }
}
