package ua.shadowself.client;

import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.BufferRenderer;
import net.minecraft.client.render.GameRenderer;
import net.minecraft.client.render.Tessellator;
import net.minecraft.client.render.VertexFormat;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.client.sound.PositionedSoundInstance;
import net.minecraft.client.toast.Toast;
import net.minecraft.client.toast.ToastManager;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import org.joml.Matrix4f;
import org.lwjgl.glfw.GLFW;
import ua.shadowself.Lore;
import ua.shadowself.Net;
import ua.shadowself.Saga;
import ua.shadowself.ShadowSelf;

import java.util.ArrayList;
import java.util.List;

/**
 * Літопис - розгорнута книга: ліворуч картина, праворуч оповідь; або зміст, де кожна сторінка - маленька картина.
 * Усе намальовано на аркуші 420 на 232, а потім цілий аркуш підганяється під екран.
 */
public final class Chronicle {
    private static final Lore.Page[] ALL = Lore.Page.values();
    private static final float W = 420, H = 232, MID = 210;
    private static final Identifier BOOK = ShadowSelf.id("textures/gui/book/open.png"), BITS = ShadowSelf.id("textures/gui/book/bits.png");
    private static final int INK = 0xE9DDF6, PALE = 0xA893C8, GOLD = 0xF2CF8E, DIM = 0x75628F;
    private static final float TURN = 13;

    /** Розворот: сторінка або, якщо page немає, зміст цієї частини. */
    private record Spread(Lore.Part part, Leaf page, int sheet) {
        Spread(Lore.Part part, Leaf page) {
            this(part, page, 0);
        }

        int order() {
            return page == null ? -10000 + part.ordinal() * 100 + sheet : part.ordinal() * 1000 + (page.page == null ? page.mine : page.page.ordinal());
        }
    }

    /** Сторінка літопису або сторінка про самого гравця (тоді mine - її номер). */
    private record Leaf(Lore.Page page, int mine) {
        Leaf(Lore.Page page) {
            this(page, -1);
        }

        Leaf(Saga.Entry e) {
            this(null, e.id());
        }

        Saga.Entry entry() {
            for (Saga.Entry e : Album.pages()) if (e.id() == mine) return e;
            return null;
        }

        Lore.Part part() {
            return page == null ? Lore.Part.MINE : page.part;
        }

        boolean known() {
            return page == null ? entry() != null : page.in(open, openMore);
        }

        boolean seen() {
            Saga.Entry e = page == null ? entry() : null;
            return page == null ? e == null || e.read() : page.in(read, readMore);
        }

        String title() {
            Saga.Entry e = page == null ? entry() : null;
            return (page != null ? page.title() : e == null ? Text.empty() : e.title()).getString();
        }

        String text() {
            Saga.Entry e = page == null ? entry() : null;
            return (page != null ? page.text() : e == null ? Text.empty() : e.text()).getString();
        }

        /** null - картина ще читається. */
        Identifier art() {
            Saga.Entry e = page == null ? entry() : null;
            return page != null ? ShadowSelf.id("textures/gui/lore/" + page.id() + ".png") : e == null ? null : Album.art(e);
        }
    }

    private static long open, read, openMore, readMore;
    private static Spread now = new Spread(Lore.Part.ABYSS, new Leaf(Lore.Page.DROP)), was = now;
    /** Коли почали гортати й коли сторінка лягла; чи вона тоді була ще не прочитана - тоді чорнило проступає поволі. */
    private static float turned = -1, since = -1;
    private static boolean slow, flip;

    private Chronicle() {
    }

    static void receive(MinecraftClient client, Net.Chronicle m) {
        open = m.open();
        openMore = m.openMore();
        read = m.read() | read & open;
        readMore = m.readMore() | readMore & openMore;
        if (m.fresh() < 0) {
            read = m.read();
            readMore = m.readMore();
            return;
        }
        Lore.Page fresh = ALL[m.fresh() % ALL.length];
        announce(client, new Leaf(fresh));
    }

    /** Записано про самого гравця, і картина вже висохла. */
    static void fresh(Saga.Entry e) {
        announce(MinecraftClient.getInstance(), new Leaf(e));
    }

    private static final java.util.ArrayDeque<Leaf> LATER = new java.util.ArrayDeque<>();

    static void tick(MinecraftClient client) {
        if (Rise.left() <= 0) while (!LATER.isEmpty()) announce(client, LATER.poll());
    }

    private static void announce(MinecraftClient client, Leaf fresh) {
        now = was = new Spread(fresh.part(), fresh); // меню одразу відкриється на новій сторінці
        since = turned = -1;
        if (Rise.left() > 0) { // картка нового рівня саме на цьому місці: сторінка почекає
            LATER.add(fresh);
            return;
        }
        News old = client.getToastManager().getToast(News.class, News.KEY);
        if (old != null) old.add(fresh);
        else client.getToastManager().add(new News(fresh));
    }

    static void clear() {
        LATER.clear();
        open = read = openMore = readMore = 0;
        now = was = new Spread(Lore.Part.ABYSS, new Leaf(Lore.Page.DROP));
        since = turned = -1;
    }

    public static boolean isOpen(Lore.Page g) {
        return g.in(open, openMore);
    }

    public static boolean isRead(Lore.Page g) {
        return g.in(read, readMore);
    }

    /** Яка сторінка зараз розгорнута; null - зміст або сторінка про самого гравця. */
    public static Lore.Page shown() {
        return now.page == null ? null : now.page.page;
    }

    /** Номер розгорнутої сторінки про гравця або -1. */
    public static int mine() {
        return now.page == null ? -1 : now.page.mine;
    }

    static int unread() {
        return Long.bitCount(open & ~read) + Long.bitCount(openMore & ~readMore) + (int) Album.pages().stream().filter(e -> !e.read()).count();
    }

    /** Розгорнути на сторінці; закрита веде до змісту своєї частини. */
    public static void show(Lore.Page g) {
        go(new Spread(g.part, g.in(open, openMore) ? new Leaf(g) : null));
    }

    /** Розгорнути сторінку про самого гравця. */
    public static void show(Saga.Entry e) {
        go(new Spread(Lore.Part.MINE, new Leaf(e)));
    }

    /** Розгорнути зміст частини. */
    public static void show(Lore.Part part) {
        go(new Spread(part, null));
    }

    private static void go(Spread to) {
        if (to.equals(now)) return;
        was = now;
        now = to;
        flip = to.order() > was.order();
        turned = -2; // від наступного кадру
        since = -1;
    }

    private static List<Leaf> of(Lore.Part part) {
        List<Leaf> list = new ArrayList<>();
        if (part == Lore.Part.MINE) for (Saga.Entry e : Album.pages()) list.add(new Leaf(e));
        else for (Lore.Page g : ALL) if (g.part == part) list.add(new Leaf(g));
        return list;
    }

    /** Мініатюри одного аркуша змісту. У своїй частині після останньої стоїть чистий аркуш: null. */
    private static List<Leaf> sheet(Spread s) {
        List<Leaf> all = of(s.part);
        if (s.part == Lore.Part.MINE) all.add(null);
        return all.subList(Math.min(all.size(), s.sheet * 9), Math.min(all.size(), s.sheet * 9 + 9));
    }

    private static int sheets(Lore.Part part) {
        return part == Lore.Part.MINE ? Album.pages().size() / 9 + 1 : Math.max(1, (of(part).size() + 8) / 9);
    }

    /** Сусідня відкрита сторінка в порядку книги, або null. */
    private static Leaf next(int step) {
        List<Leaf> all = new ArrayList<>();
        for (Lore.Part p : Lore.Part.values()) for (Leaf g : of(p)) if (g.known()) all.add(g);
        if (all.isEmpty()) return null;
        if (now.page == null) { // зі змісту - на першу сторінку цієї частини або на останню попередньої
            for (int i = 0; i < all.size(); i++) if (all.get(i).part().ordinal() >= now.part.ordinal()) return step > 0 ? all.get(i) : i > 0 ? all.get(i - 1) : null;
            return step > 0 ? null : all.get(all.size() - 1);
        }
        int i = all.indexOf(now.page) + step;
        return i >= 0 && i < all.size() ? all.get(i) : null;
    }

    private static boolean leaf(int step) {
        Leaf to = next(step);
        if (to == null) return false;
        go(new Spread(to.part(), to));
        rustle();
        return true;
    }

    private static void rustle() {
        MinecraftClient.getInstance().getSoundManager().play(PositionedSoundInstance.master(SoundEvents.ITEM_BOOK_PAGE_TURN, 0.92f + (float) Math.random() * 0.12f));
    }

    // ---- Де що лежить ----

    private static float[] fit(int width, int height) {
        float k = Math.min(2.4f, Math.min((width - 8) / W, (height - 28) / H));
        return new float[]{(width - W * k) / 2, 22 + (height - 25 - H * k) / 2, k};
    }

    private static final String VOICE = "voice", BACK = "back", FORTH = "forth", LIST = "list", TEXT = "text", BLANK = "blank", NEWER = "newer", OLDER = "older", TEAR = "tear";
    /** Рядки змісту: де перший і який між ними крок. */
    private static final float TOP = 67, STEP = 20.5f;
    /** Чию сторінку вже раз попросили вирвати: другий клік вириває. */
    private static int torn = -1;

    /** Що під курсором: частина, сторінка або мітка кнопки. */
    private static Object at(double mx, double my, int width, int height) {
        float[] f = fit(width, height);
        double x = (mx - f[0]) / f[2], y = (my - f[1]) / f[2];
        if (x < 0 || x > W || y < 0 || y > H) return null;
        if (now.page != null && y > 200 && x > 362 && next(1) != null) return FORTH;
        if (now.page != null && y > 200 && x < 58 && next(-1) != null) return BACK;
        if (now.page != null && y > 196 && y < 207 && Math.abs(x - 310) < 52 && moment(now.page)) return TEAR;
        if (now.page != null) return x > 376 && x < 398 && y < 34 ? LIST : x > MID && slow ? TEXT : null;
        if (x < MID) {
            int i = (int) Math.floor((y - TOP + 14) / STEP);
            if (i >= 0 && i < Lore.Part.values().length && x > 22 && x < 198) return Lore.Part.values()[i];
            return y > 197 && y < 213 && x > 50 && x < 170 ? VOICE : null;
        }
        if (sheets(now.part) > 1 && y > 18 && y < 36 && (x < 246 || x > 374)) return x > 374 ? NEWER : OLDER;
        List<Leaf> list = sheet(now);
        for (int i = 0; i < list.size(); i++) {
            float[] c = cell(i, list.size());
            if (Math.abs(x - c[0]) < 27 && y > c[1] - 2 && y < c[1] + 56) return list.get(i) == null ? BLANK : list.get(i);
        }
        return null;
    }

    private static boolean moment(Leaf g) {
        Saga.Entry e = g.page == null ? g.entry() : null;
        return e != null && e.kind() == Saga.Deed.MOMENT;
    }

    private static void turn(int by) {
        int to = MathHelper.clamp(now.sheet + by, 0, sheets(now.part) - 1);
        if (to == now.sheet) return;
        go(new Spread(now.part, null, to));
        rustle();
    }

    /** Середина й верх мініатюри. */
    private static float[] cell(int i, int n) {
        int row = i / 3, in = Math.min(3, n - row * 3);
        return new float[]{310 + (i % 3 - (in - 1) / 2f) * 57, 39 + row * 59};
    }

    static boolean click(double mx, double my, int width, int height) {
        Object o = at(mx, my, width, height);
        if (o instanceof Lore.Part p) {
            if (p != now.part) go(new Spread(p, null));
            return true;
        }
        if (o != TEAR) torn = -1;
        if (o instanceof Leaf g) {
            if (!g.known()) return false;
            go(new Spread(g.part(), g));
            rustle();
            return false;
        }
        if (o == NEWER || o == OLDER) {
            turn(o == NEWER ? 1 : -1);
            return false;
        }
        if (o == BLANK) { // записати те, що довкола: меню закривається, а камера вже знає, де стати
            MinecraftClient.getInstance().setScreen(null);
            Album.send(0, 2);
            return true;
        }
        if (o == TEAR) {
            if (torn != now.page.mine) torn = now.page.mine;
            else {
                Saga.Entry e = now.page.entry();
                go(new Spread(Lore.Part.MINE, null, Math.max(0, (Album.pages().size() - 2) / 9)));
                if (e != null) Album.tear(e);
                torn = -1;
                rustle();
            }
            return true;
        }
        if (o == FORTH || o == BACK) leaf(o == FORTH ? 1 : -1);
        else if (o == LIST) {
            contents();
            rustle();
        } else if (o == TEXT) slow = false; // не чекати, доки чорнило проступить
        else if (o == VOICE) {
            Voice.toggle();
            return true;
        }
        return false;
    }

    /** Зміст на тому аркуші, де лежить ця сторінка. */
    private static void contents() {
        go(new Spread(now.part, null, Math.max(0, of(now.part).indexOf(now.page)) / 9));
    }

    static boolean key(int key) {
        if (key == GLFW.GLFW_KEY_RIGHT || key == GLFW.GLFW_KEY_LEFT) {
            leaf(key == GLFW.GLFW_KEY_RIGHT ? 1 : -1);
            return true;
        }
        if (key != GLFW.GLFW_KEY_UP && key != GLFW.GLFW_KEY_DOWN) return false;
        if (now.page != null) contents(); // угору й униз - зміст і його частини
        else go(new Spread(Lore.Part.values()[Math.floorMod(now.part.ordinal() + (key == GLFW.GLFW_KEY_DOWN ? 1 : -1), Lore.Part.values().length)], null));
        rustle();
        return true;
    }

    /** Коліщатко гортає; скінчились сторінки - хай перемикає вкладки. */
    static boolean wheel(double mx, double dy, int width) {
        if (now.page == null && sheets(now.part) > 1 && now.sheet + (dy < 0 ? 1 : -1) >= 0 && now.sheet + (dy < 0 ? 1 : -1) < sheets(now.part)) {
            turn(dy < 0 ? 1 : -1);
            return true;
        }
        return leaf(dy < 0 ? 1 : -1);
    }

    // ---- Книга ----

    static void page(DrawContext ctx, TextRenderer font, int width, int height, int mouseX, int mouseY, float time) {
        float[] f = fit(width, height);
        if (turned > time || since > time) turned = since = -1; // новий світ: лік часу почався спочатку
        if (now.page != null && !now.page.known()) now = was = new Spread(now.part, null); // сторінку вирвано
        if (turned == -2) turned = time;
        float t = turned < 0 ? 1 : MathHelper.clamp((time - turned) / TURN, 0, 1);
        if (t >= 1) turned = -1;
        Object over = t < 1 ? null : at(mouseX, mouseY, width, height);
        ctx.getMatrices().push();
        ctx.getMatrices().translate(f[0], f[1], 0);
        ctx.getMatrices().scale(f[2], f[2], 1);
        for (int i = 0; i < 5; i++) soft(ctx, -4 - i * 3, 3 + i * 1.5f, W + 8 + i * 6, H + 1 + i * 2, 0x20000000);
        quad(ctx, BOOK, 0, 0, W, H, 0, 0, 1, 1, 0xFFFFFFFF);
        if (t >= 1) {
            if (since < 0) settle(time);
            left(ctx, now, time, over, time - since);
            right(ctx, now, time, over, time - since);
        } else turning(ctx, t, time);
        ctx.getMatrices().pop();
        if (over instanceof Leaf g && !g.known()) hint(ctx, g.page.hint(), mouseX, mouseY, width, height, f[2], time);
        if (over == BLANK) hint(ctx, Text.translatable("menu.shadowself.book.moment", Text.keybind("key.shadowself.moment")), mouseX, mouseY, width, height, f[2], time);
    }

    private static void settle(float time) {
        since = time;
        slow = now.page != null && !now.page.seen();
        if (!slow) return;
        if (now.page.page == null) {
            Album.read(now.page.entry());
            return;
        }
        if (now.page.page.ordinal() < 64) read |= 1L << now.page.page.ordinal();
        else readMore |= 1L << now.page.page.ordinal() - 64;
        ShadowSelfClient.send(Net.READ + now.page.page.ordinal());
    }

    /** Аркуш піднімається, стає на ребро й лягає на другий бік. */
    private static void turning(DrawContext ctx, float t, float time) {
        float e = t * t * (3 - 2 * t), turn = MathHelper.cos(e * MathHelper.PI) * (flip ? 1 : -1);
        left(ctx, flip ? was : now, time, null, flip ? 1000 : -1);
        right(ctx, flip ? now : was, time, null, flip ? -1 : 1000);
        boolean onRight = turn > 0;
        float wide = Math.abs(turn), lift = MathHelper.sin(e * MathHelper.PI);
        // Тінь від піднятого аркуша
        float reach = 200 * Math.min(1, wide + 0.18f * lift);
        if (onRight) fade(ctx, MID, 8, MID + reach, 224, (int) (120 * lift) << 24, 0);
        else fade(ctx, MID - reach, 8, MID, 224, 0, (int) (120 * lift) << 24);
        ctx.getMatrices().push();
        ctx.getMatrices().translate(MID, -5 * lift, 0);
        ctx.getMatrices().scale(Math.max(0.004f, wide), 1 + 0.045f * lift, 1);
        ctx.getMatrices().translate(-MID, 0, 0);
        float u0 = onRight ? 0.5f : 9.4f / W, u1 = onRight ? 410.6f / W : 0.5f;
        quad(ctx, BOOK, u0 * W, 7, u1 * W, 225.4f, u0, 7 / H, u1, 225.4f / H, 0xFFFFFFFF);
        Spread on = onRight == flip ? was : now;
        if (onRight) right(ctx, on, time, null, on == was ? 1000 : -1);
        else left(ctx, on, time, null, on == was ? 1000 : -1);
        int dark = (int) (110 * lift) << 24, shine = (int) (34 * lift) << 24 | 0xE8D8FF;
        if (onRight) {
            fade(ctx, MID, 7, 410, 225, dark, dark & 0x30FFFFFF);
            fade(ctx, 350, 7, 410, 225, 0x00E8D8FF, shine);
        } else {
            fade(ctx, 10, 7, MID, 225, dark & 0x30FFFFFF, dark);
            fade(ctx, 10, 7, 70, 225, shine, 0x00E8D8FF);
        }
        ctx.getMatrices().pop();
    }

    /** t - скільки тіків сторінка вже лежить; -1 - ще летить, і чорнила на ній нема. */
    private static void left(DrawContext ctx, Spread s, float time, Object over, float t) {
        if (s.page == null) contents(ctx, s, time, over);
        else {
            float a = t < 0 ? slowly(s) ? 0 : 1 : slow && s == now ? MathHelper.clamp(t / 34, 0, 1) : 1;
            painting(ctx, s.page, 26, 17, 168, 196, a, time);
        }
        if (s.page != null) arrow(ctx, 39, 209.5f, -1, next(-1) == null ? 0 : over == BACK ? 1 : 0.5f, time);
    }

    private static boolean slowly(Spread s) {
        return s.page != null && !s.page.seen();
    }

    private static void right(DrawContext ctx, Spread s, float time, Object over, float t) {
        if (s.page == null) gallery(ctx, s, time, over);
        else {
            if (t >= 0 || !slowly(s)) story(ctx, s.page, t < 0 || !slow || s != now ? 1000 : t, over);
            ribbon(ctx, time, over == LIST);
        }
        if (s.page != null) arrow(ctx, 381, 209.5f, 1, next(1) == null ? 0 : over == FORTH ? 1 : 0.5f, time);
    }

    /** Картина, а над нею - краплі, що течуть угору. */
    private static void painting(DrawContext ctx, Leaf g, float x, float y, float w, float h, float a, float time) {
        if (g.art() != null) quad(ctx, g.art(), x, y, x + w, y + h, 0, 0, 1, 1, (int) (255 * a) << 24 | 0xFFFFFF);
        for (int i = 0; i < 9; i++) {
            float seed = i * 0.618034f % 1, go = (time * (0.0035f + 0.003f * seed) + seed * 7) % 1, fade = MathHelper.sin(go * MathHelper.PI) * a;
            float px = x + w * (0.12f + 0.76f * (i * 0.37f + 0.11f) % 0.88f) + 2.4f * MathHelper.sin(time * 0.03f + i), py = y + h * (0.93f - 0.86f * go), r = 0.7f + 0.8f * seed;
            Shapes.ring(ctx, px, py, 0, r * 2.6f, (int) (70 * fade) << 24 | 0xC9A0FF, 0x00C9A0FF);
            Shapes.ring(ctx, px, py, 0, r, (int) (190 * fade) << 24 | 0x1A0E2C, (int) (120 * fade) << 24 | 0x6A48A0);
        }
    }

    /** Набір тексту: підібраний розмір, рядки, буквиця. */
    private record Set(Leaf page, String text, float size, Type face, List<Type.Row> rows, String cap, boolean verse) {
    }

    private static Set set;

    private static Set set(Leaf g) {
        String text = g.text();
        if (set != null && set.page.equals(g) && set.text.equals(text)) return set;
        boolean verse = g.page == Lore.Page.RHYME, hand = g.part() == Lore.Part.DIARY;
        Type face = hand ? Type.SLANT : Type.BODY;
        String cap = !hand && !text.isEmpty() && Character.isLetter(text.charAt(0)) ? text.substring(0, 1).toUpperCase() : "";
        String rest = text.substring(cap.length());
        for (float size = verse ? 11.5f : 10.5f; ; size -= 0.25f) {
            float lh = size * 1.27f, wide = cap.isEmpty() ? 0 : Type.HEAD.width(cap, big(size)) + 3.4f;
            List<Type.Row> rows = face.wrap(rest, size, 170, wide, cap.isEmpty() ? 0 : 3, verse ? 0 : 9);
            if (rows.size() * lh <= (g.page == null ? 134 : 146) || size < 6.5f) return set = new Set(g, text, size, face, rows, cap, verse);
        }
    }

    /** Розмір буквиці, щоб вона стояла рівно на третьому рядку. */
    private static float big(float size) {
        return (2 * size * 1.27f + size * 0.68f) / 0.665f;
    }

    private static void story(DrawContext ctx, Leaf g, float t, Object over) {
        int a = MathHelper.clamp((int) (255 * (t - 4) / 14), 0, 255) << 24;
        String title = g.title();
        float size = Type.HEAD.fit(title, 17, 142);
        Type.HEAD.centered(ctx, title, 307, 33, size, a | GOLD);
        quad(ctx, BITS, 280, 37, 340, 45, 0, 0, 480 / 512f, 64 / 256f, a | 0x9A78C8);
        Set s = set(g);
        Saga.Entry mine = g.page == null ? g.entry() : null;
        if (mine != null) { // день, місце й погода: рядок під прикрасою
            String when = mine.when().getString();
            Type.SLANT.centered(ctx, when, 310, 54.5f, Type.SLANT.fit(when, 8.6f, 168), a | PALE);
        }
        float lh = s.size * 1.27f, y = (mine != null ? 58 : 50) + Math.max(0, 146 - s.rows.size() * lh) * (s.verse ? 0.5f : 0.22f) + s.size * 0.95f;
        if (!s.cap.isEmpty()) {
            float in = MathHelper.clamp((t - 12) / 16, 0, 1);
            Type.HEAD.draw(ctx, s.cap, 225, y + 2 * lh + 1.2f * (1 - in), big(s.size), (int) (255 * in) << 24 | GOLD);
        }
        int count = 0;
        for (int i = 0; i < s.rows.size(); i++) {
            Type.Row r = s.rows.get(i);
            float x = s.verse ? 310 - s.face.width(r.text(), s.size) / 2 : 225 + r.indent(), ry = y + i * lh;
            int from = count;
            count += r.text().length();
            if (t >= 999) s.face.draw(ctx, r.text(), x, ry, s.size, 0xFF000000 | INK);
            else { // чорнило проступає літера за літерою: спершу світле, тоді осідає
                float ink = (t - 18) * 1.9f;
                if (ink < from) break;
                s.face.draw(ctx, r.text(), x, ry, s.size, 0, (k, move) -> {
                    float in = MathHelper.clamp((ink - from - k) / 14, 0, 1), dry = MathHelper.clamp((ink - from - k) / 46, 0, 1);
                    move[1] = 0.9f * (1 - in) * (1 - in);
                    return (int) (255 * in) << 24 | mix(0xFFE6B0, INK, dry);
                });
            }
        }
        if (mine != null && mine.kind() == Saga.Deed.MOMENT) Type.SLANT.centered(ctx, Text.translatable("menu.shadowself.book.tear" + (torn == mine.id() ? ".sure" : "")).getString(), 310, 204, 8, a | (torn == mine.id() ? 0xE07080 : over == TEAR ? 0xFFFFFF : DIM));
        List<Leaf> all = of(g.part());
        String foot = g.part().title().getString() + "  ·  " + (all.indexOf(g) + 1);
        Type.SLANT.centered(ctx, foot, 310, 213, 7.6f, a | DIM);
    }

    /** Ліва сторінка змісту: частини книги. */
    private static void contents(DrawContext ctx, Spread s, float time, Object over) {
        Type.HEAD.centered(ctx, Text.translatable("menu.shadowself.tab.lore").getString(), 110, 38, 22, 0xFF000000 | GOLD);
        quad(ctx, BITS, 74, 42, 146, 51.6f, 0, 0, 480 / 512f, 64 / 256f, 0xFF9A78C8);
        int i = 0;
        for (Lore.Part p : Lore.Part.values()) {
            float y = TOP + i++ * STEP;
            boolean on = p == s.part, hot = over == p;
            int known = 0, all = 0, news = 0;
            for (Leaf g : of(p)) {
                all++;
                if (g.known()) known++;
                if (g.known() && !g.seen()) news++;
            }
            int color = 0xFF000000 | (on ? GOLD : hot ? 0xFFFFFF : known == 0 ? DIM : INK);
            if (on || hot) fade(ctx, 26, y - 12, 194, y + 6, on ? 0x46A070E0 : 0x246A48A0, 0x00A070E0);
            if (on) drop(ctx, 32, y - 3.4f, 2.3f + 0.2f * MathHelper.sin(time * 0.12f), 0xFFC9A0FF);
            String name = p.title().getString(), count = p == Lore.Part.MINE ? String.valueOf(known) : known + " / " + all;
            float w = Type.BODY.width(name, 12), c = Type.BODY.width(count, 9);
            Type.BODY.draw(ctx, name, 39, y, 12, color);
            Type.BODY.draw(ctx, count, 190 - c, y, 9, news > 0 ? 0xFF000000 | GOLD : 0xFF000000 | PALE);
            for (float x = 39 + w + 5; x < 190 - c - 5; x += 4) Shapes.ring(ctx, x, y - 0.6f, 0, 0.42f, 0xFF000000 | DIM);
            if (news > 0) glow(ctx, 194.5f, y - 3, time);
        }
        boolean hot = over == VOICE;
        String voice = Text.translatable("menu.shadowself.voice." + (Voice.on() ? "on" : "off")).getString();
        float w = Type.SLANT.width(voice, 9.2f);
        drop(ctx, 110 - w / 2 - 6, 206, 1.9f, Voice.on() ? 0xFFC9A0FF : 0xFF4A3A60);
        Type.SLANT.centered(ctx, voice, 110, 209, 9.2f, 0xFF000000 | (hot ? 0xFFFFFF : Voice.on() ? INK : DIM));
    }

    /** Права сторінка змісту: картини цієї частини, а замість закритих - плями. */
    private static void gallery(DrawContext ctx, Spread s, float time, Object over) {
        Type.HEAD.centered(ctx, s.part.title().getString(), 310, 31, 14.5f, 0xFF000000 | GOLD);
        List<Leaf> list = sheet(s);
        if (sheets(s.part) > 1) {
            arrow(ctx, 236, 27, -1, s.sheet == 0 ? 0 : over == OLDER ? 1 : 0.5f, time);
            arrow(ctx, 384, 27, 1, s.sheet >= sheets(s.part) - 1 ? 0 : over == NEWER ? 1 : 0.5f, time);
        }
        for (int i = 0; i < list.size(); i++) {
            Leaf g = list.get(i);
            float[] c = cell(i, list.size());
            if (g == null) {
                blank(ctx, c[0], c[1] + 21.7f, over == BLANK, time);
                continue;
            }
            boolean got = g.known(), hot = g.equals(over), fresh = got && !g.seen();
            float k = hot ? 1.06f : 1, hw = 18.6f * k, hh = 21.7f * k, cy = c[1] + 21.7f;
            if (got) {
                Shapes.ring(ctx, c[0], cy, hw * 0.6f, hw * 1.55f, hot ? 0x60C9A0FF : fresh ? 0x50F2CF8E : 0x00000000, 0x00C9A0FF);
                if (g.art() != null) quad(ctx, g.art(), c[0] - hw, cy - hh, c[0] + hw, cy + hh, 0, 0, 1, 1, hot || fresh ? 0xFFFFFFFF : 0xFFE4DCEE);
                String name = g.title();
                List<Type.Row> rows = Type.BODY.wrap(name, 6.8f, 56, 0, 0, 0);
                for (int r = 0; r < rows.size(); r++) Type.BODY.centered(ctx, rows.get(r).text(), c[0], c[1] + 50 + r * 6.8f, 6.8f, 0xFF000000 | (hot ? 0xFFFFFF : fresh ? GOLD : INK));
                if (fresh) glow(ctx, c[0] + 16, c[1] + 4, time);
            } else {
                float beat = 1 + 0.03f * MathHelper.sin(time * 0.07f + i * 1.3f);
                quad(ctx, BITS, c[0] - 17 * beat, cy - 19.5f * beat, c[0] + 17 * beat, cy + 19.5f * beat, 0, 64 / 256f, 168 / 512f, 1, hot ? 0xD0180E28 : 0xB0140B22);
                Type.BODY.centered(ctx, "· · ·", c[0], c[1] + 50, 7, 0xFF000000 | DIM);
            }
        }
    }

    /** Чистий аркуш із краплею туші, що ось-ось упаде: тут можна записати теперішню мить. */
    private static void blank(DrawContext ctx, float x, float y, boolean hot, float time) {
        float hw = hot ? 19.6f : 18.6f, hh = hot ? 22.8f : 21.7f, t = time * 0.02f % 1, fall = t < 0.62f ? 0 : (t - 0.62f) / 0.38f;
        fade(ctx, x - hw, y - hh, x + hw, y + hh, hot ? 0x50C9A0FF : 0x288A6BB8, hot ? 0x3CC9A0FF : 0x1C8A6BB8);
        for (int i = 0; i < 4; i++) {
            float x0 = i == 1 ? x + hw - 0.5f : x - hw, x1 = i == 3 ? x - hw + 0.5f : x + hw, y0 = i == 2 ? y + hh - 0.5f : y - hh, y1 = i == 0 ? y - hh + 0.5f : y + hh;
            fade(ctx, x0, y0, x1, y1, hot ? 0xC0E8D0FF : 0x708A6BB8, hot ? 0xC0E8D0FF : 0x708A6BB8);
        }
        float r = 2.6f * Math.min(1, t * 2.4f);
        Shapes.ring(ctx, x, y - 9 + 17 * fall * fall, 0, r * 2.4f, 0x50C9A0FF, 0x00C9A0FF);
        Shapes.ring(ctx, x, y - 9 + 17 * fall * fall, 0, r, 0xFF1A0E2C, 0xFF6A48A0);
        float ring = (t + 0.1f) % 1; // кола від попередньої
        Shapes.ring(ctx, x, y + 10, 9 * ring, 9 * ring + 0.7f, (int) (150 * (1 - ring)) << 24 | 0xC9A0FF, (int) (150 * (1 - ring)) << 24 | 0xC9A0FF);
        String name = Text.translatable("menu.shadowself.book.blank").getString();
        List<Type.Row> rows = Type.SLANT.wrap(name, 6.8f, 56, 0, 0, 0);
        for (int i = 0; i < rows.size(); i++) Type.SLANT.centered(ctx, rows.get(i).text(), x, y + 28.3f + i * 6.8f, 6.8f, 0xFF000000 | (hot ? 0xFFFFFF : PALE));
    }

    /** Підказка біля курсора: як відкрити закриту сторінку. */
    private static void hint(DrawContext ctx, Text words, int mx, int my, int width, int height, float k, float time) {
        float size = 9.5f * Math.max(1, k * 0.9f), lh = size * 1.25f;
        List<Type.Row> rows = Type.SLANT.wrap(words.getString(), size, 150 * Math.max(1, k * 0.9f), 0, 0, 0);
        float w = 0, h = rows.size() * lh + 9;
        for (Type.Row r : rows) w = Math.max(w, Type.SLANT.width(r.text(), size));
        w += 18;
        float x = MathHelper.clamp(mx + 10, 4, width - w - 4), y = MathHelper.clamp(my + 8, 4, height - h - 4);
        ctx.getMatrices().push();
        ctx.getMatrices().translate(0, 0, 200);
        Shapes.pane(ctx, x, y, w, h, time);
        Shapes.pane(ctx, x, y, w, h, time);
        for (int i = 0; i < rows.size(); i++) Type.SLANT.draw(ctx, rows.get(i).text(), x + 9, y + 4 + size * 0.85f + i * lh, size, 0xFF000000 | INK);
        ctx.getMatrices().pop();
    }

    // ---- Дрібниці ----

    /** Шовкова закладка: веде до змісту. */
    private static void ribbon(DrawContext ctx, float time, boolean hot) {
        ctx.draw();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableCull();
        RenderSystem.setShader(GameRenderer::getPositionColorProgram);
        Matrix4f m = ctx.getMatrices().peek().getPositionMatrix();
        BufferBuilder buf = Tessellator.getInstance().begin(VertexFormat.DrawMode.TRIANGLE_STRIP, VertexFormats.POSITION_COLOR);
        float len = hot ? 33 : 29;
        for (int i = 0; i <= 14; i++) {
            float t = i / 14f, y = -3 + len * t, x = 387 + 1.3f * t * MathHelper.sin(time * 0.06f - t * 4), fold = 0.72f + 0.28f * MathHelper.sin(t * 7 - time * 0.06f);
            int l = mix(0x2C1248, hot ? 0xB070F0 : 0x8A4CD0, fold), r = mix(0x1C0A30, hot ? 0x8A50C8 : 0x5C2E94, fold);
            buf.vertex(m, x - 5, y + (i == 14 ? 3.5f : 0), 0).color(0xFF000000 | l);
            buf.vertex(m, x, y - (i == 14 ? 1.5f : 0), 0).color(0xFF000000 | mix(l, r, 0.4f));
        }
        BufferRenderer.drawWithGlobalProgram(buf.end());
        buf = Tessellator.getInstance().begin(VertexFormat.DrawMode.TRIANGLE_STRIP, VertexFormats.POSITION_COLOR);
        for (int i = 0; i <= 14; i++) {
            float t = i / 14f, y = -3 + len * t, x = 387 + 1.3f * t * MathHelper.sin(time * 0.06f - t * 4), fold = 0.72f + 0.28f * MathHelper.sin(t * 7 - time * 0.06f);
            int l = mix(0x2C1248, hot ? 0xB070F0 : 0x8A4CD0, fold), r = mix(0x1C0A30, hot ? 0x8A50C8 : 0x5C2E94, fold);
            buf.vertex(m, x, y - (i == 14 ? 1.5f : 0), 0).color(0xFF000000 | mix(l, r, 0.4f));
            buf.vertex(m, x + 5, y + (i == 14 ? 3.5f : 0), 0).color(0xFF000000 | r);
        }
        BufferRenderer.drawWithGlobalProgram(buf.end());
        RenderSystem.enableCull();
    }

    private static void arrow(DrawContext ctx, float x, float y, int side, float a, float time) {
        if (a <= 0) return;
        float push = a >= 1 ? 1.2f * MathHelper.sin(time * 0.25f) * side : 0, u0 = 176 / 512f, u1 = 272 / 512f;
        quad(ctx, BITS, x - 9 + push, y - 9, x + 9 + push, y + 9, side > 0 ? u0 : u1, 64 / 256f, side > 0 ? u1 : u0, 160 / 256f, (int) (255 * a) << 24 | (a >= 1 ? GOLD : PALE));
    }

    private static void drop(DrawContext ctx, float x, float y, float r, int color) {
        Shapes.ring(ctx, x, y, 0, r * 2.2f, color & 0x50FFFFFF, color & 0xFFFFFF);
        Shapes.ring(ctx, x, y, 0, r, color);
    }

    private static void glow(DrawContext ctx, float x, float y, float time) {
        float beat = 1 + 0.18f * MathHelper.sin(time * 0.2f);
        Shapes.ring(ctx, x, y, 0, 4.2f * beat, 0x80FFC04A, 0x00FFC04A);
        Shapes.ring(ctx, x, y, 0, 1.5f, 0xFFFFE9B8, 0xFFFFC860);
    }

    private static void quad(DrawContext ctx, Identifier id, float x0, float y0, float x1, float y1, float u0, float v0, float u1, float v1, int color) {
        if (color >>> 24 < 3) return;
        ctx.draw();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableCull();
        RenderSystem.setShader(GameRenderer::getPositionTexColorProgram);
        RenderSystem.setShaderTexture(0, id);
        Matrix4f m = ctx.getMatrices().peek().getPositionMatrix();
        BufferBuilder buf = Tessellator.getInstance().begin(VertexFormat.DrawMode.QUADS, VertexFormats.POSITION_TEXTURE_COLOR);
        buf.vertex(m, x0, y0, 0).texture(u0, v0).color(color);
        buf.vertex(m, x0, y1, 0).texture(u0, v1).color(color);
        buf.vertex(m, x1, y1, 0).texture(u1, v1).color(color);
        buf.vertex(m, x1, y0, 0).texture(u1, v0).color(color);
        BufferRenderer.drawWithGlobalProgram(buf.end());
        RenderSystem.enableCull();
    }

    /** Перехід кольору зліва направо. */
    private static void fade(DrawContext ctx, float x0, float y0, float x1, float y1, int a, int b) {
        ctx.draw();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableCull();
        RenderSystem.setShader(GameRenderer::getPositionColorProgram);
        Matrix4f m = ctx.getMatrices().peek().getPositionMatrix();
        BufferBuilder buf = Tessellator.getInstance().begin(VertexFormat.DrawMode.QUADS, VertexFormats.POSITION_COLOR);
        buf.vertex(m, x0, y0, 0).color(a);
        buf.vertex(m, x0, y1, 0).color(a);
        buf.vertex(m, x1, y1, 0).color(b);
        buf.vertex(m, x1, y0, 0).color(b);
        BufferRenderer.drawWithGlobalProgram(buf.end());
        RenderSystem.enableCull();
    }

    private static void soft(DrawContext ctx, float x, float y, float w, float h, int color) {
        fade(ctx, x, y, x + w, y + h, color, color);
    }

    private static int mix(int a, int b, float t) {
        int r = 0;
        for (int i = 0; i < 24; i += 8) r |= Math.round(MathHelper.lerp(t, a >> i & 255, b >> i & 255)) << i;
        return r;
    }

    /** Звідки можна починати панелі праворуч, щоб не лягти на сповіщення. */
    static int top() {
        ToastManager t = MinecraftClient.getInstance().getToastManager();
        return t.getToast(News.class, News.KEY) != null || t.getToast(net.minecraft.client.toast.AdvancementToast.class, Toast.TYPE) != null ? 70 : 5;
    }

    /** Сповіщення «нова сторінка»: кілька поспіль складаються в одне. */
    private static final class News implements Toast {
        static final Object KEY = new Object();
        private final List<Leaf> pages = new ArrayList<>();
        private boolean changed;
        private long start;

        News(Leaf g) {
            pages.add(g);
        }

        void add(Leaf g) {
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
            float time = now / 50f, in = MathHelper.clamp(now / 500f, 0, 1);
            Leaf g = pages.get(pages.size() - 1);
            Shapes.pane(ctx, 2, 2, getWidth() - 5, getHeight() - 4, time);
            if (g.art() != null) quad(ctx, g.art(), 7, 4, 37, 39, 0, 0, 1, 1, (int) (255 * in) << 24 | 0xFFFFFF);
            String head = (pages.size() == 1 ? Text.translatable("toast.shadowself.page") : Text.translatable("toast.shadowself.pages", pages.size())).getString(), name = g.title();
            Type.SLANT.draw(ctx, head, 43, 17, Type.SLANT.fit(head, 10, getWidth() - 54), 0xFFC6A6F2);
            Type.HEAD.draw(ctx, name, 43, 32, Type.HEAD.fit(name, 13.5f, getWidth() - 54), 0xFFFFE3A0);
            return now - start < 5200 ? Visibility.SHOW : Visibility.HIDE;
        }

        @Override
        public int getWidth() {
            return 190;
        }

        @Override
        public int getHeight() {
            return 44;
        }
    }
}
