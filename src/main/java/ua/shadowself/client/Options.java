package ua.shadowself.client;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.resource.language.I18n;
import net.minecraft.util.math.MathHelper;
import ua.shadowself.Net;
import ua.shadowself.Rules;

import java.util.List;

/** Сторінка налаштувань у меню: ліворуч те, що лише для цього компʼютера, праворуч правила світу. */
public final class Options {
    /** Своє: назва й можливі значення; 0 і 100 читаються як «ні» й «так». */
    private enum Mine {
        VOICE(100, 0, 100), HINTS(100, 0, 100), SHAKE(100, 0, 50, 100), FALLS(100, 0, 50, 100), TWIN(100, 0, 100), MOTHS(100, 0, 100), BAR(100, 75, 100, 125), SOUND(100, 0, 50, 100, 150), DANCE(100, 0, 100), QUALITY(100, 40, 70, 100), SCARE(100, 0, 50, 100);

        final int usual;
        final int[] choices;

        Mine(int usual, int... choices) {
            this.usual = usual;
            this.choices = choices;
        }

        String id() {
            return name().toLowerCase(java.util.Locale.ROOT);
        }

        int get() {
            return this == VOICE ? Voice.on() ? 100 : 0 : this == HINTS ? Guide.shown() ? 100 : 0 : Prefs.number(id(), usual);
        }

        void set(int v) {
            if (v == get()) return;
            if (this == VOICE) Voice.toggle();
            else if (this == HINTS) Guide.toggle();
            else Prefs.set(id(), v);
            if (this == SCARE) tell();
        }
    }

    private static List<Integer> laws = List.of();
    private static boolean may;

    private Options() {
    }

    static void receive(Net.Laws m) {
        laws = m.values();
        may = m.may();
    }

    static float shake() {
        return Mine.SHAKE.get() / 100f;
    }

    static float falls() {
        return Mine.FALLS.get() / 100f;
    }

    /** Якість ефектів: 40, 70 або 100. */
    static int quality() {
        return Mine.QUALITY.get();
    }

    /** Наскільки моторошно можна: 0 - зовсім ні. */
    static int scare() {
        return Mine.SCARE.get();
    }

    /** Сервер має знати, чи можна тебе лякати. */
    static void tell() {
        if (ClientPlayNetworking.canSend(Net.Nerve.ID)) ClientPlayNetworking.send(new Net.Nerve(scare()));
    }

    static boolean twin() {
        return Mine.TWIN.get() > 0;
    }

    static boolean dance() {
        return Mine.DANCE.get() > 0;
    }

    static boolean moths() {
        return Mine.MOTHS.get() > 0;
    }

    /** Гучність звуків мода поверх гучності самої гри. */
    public static float sound() {
        return Mine.SOUND.get() / 100f;
    }

    static float bar() {
        return Mine.BAR.get() / 100f;
    }

    // ---- Малюнок ----

    private static final int TOP = 26;

    private static int wide(int width) {
        return Math.min(206, (width - 20) / 2);
    }

    private static int left(int width, int column) {
        return width / 2 + (column == 0 ? -wide(width) - 4 : 4);
    }

    private static final int ROWS = 13;

    private static float step(int height) {
        return Math.min(25, (height - TOP - 54) / (float) ROWS);
    }

    private static int rows(int column) {
        return column == 0 ? Mine.values().length : Rules.Rule.values().length;
    }

    private static int[] choices(int column, int row) {
        return column == 0 ? Mine.values()[row].choices : Rules.Rule.values()[row].choices;
    }

    private static int value(int column, int row) {
        return column == 0 ? Mine.values()[row].get() : row < laws.size() ? laws.get(row) : Rules.Rule.values()[row].usual;
    }

    private static String key(int column, int row) {
        return "options.shadowself." + (column == 0 ? "mine." + Mine.values()[row].id() : "world." + Rules.Rule.values()[row].id());
    }

    private static String word(int column, int row, int v) {
        int[] all = choices(column, row);
        String own = key(column, row) + "." + v;
        if (I18n.hasTranslation(own)) return I18n.translate(own);
        if (all.length == 2) return I18n.translate(v > 0 ? "options.shadowself.yes" : "options.shadowself.no");
        return v == 0 ? I18n.translate("options.shadowself.none") : v + "%";
    }

    /** Де лежить кнопка: x, y, ширина. */
    private static float[] pill(int width, int height, int column, int row, int i) {
        int n = choices(column, row).length;
        float room = wide(width) * 0.5f, w = room / Math.max(3, n) - 2, x = left(width, column) + wide(width) - 6 - (n - i) * (w + 2);
        return new float[]{x, TOP + 24 + row * step(height), w};
    }

    static void page(DrawContext ctx, int width, int height, int mx, int my, float time) {
        String about = null;
        float step = step(height), tall = Math.min(15, step - 4);
        for (int c = 0; c < 2; c++) {
            int x = left(width, c), w = wide(width);
            Shapes.pane(ctx, x, TOP, w, 28 + ROWS * step, time + c * 40);
            Type.HEAD.shaded(ctx, I18n.translate(c == 0 ? "options.shadowself.mine" : "options.shadowself.world"), x + 10, TOP + 16, 13, 0xFFFFE9C4);
            boolean free = c == 0 || may;
            for (int r = 0; r < rows(c); r++) {
                float y = TOP + 24 + r * step;
                boolean over = mx >= x && mx < x + w && my >= y - 2 && my < y - 2 + step;
                if (over) about = I18n.translate(key(c, r) + ".about");
                String name = I18n.translate(key(c, r));
                Type.BODY.draw(ctx, name, x + 10, y + tall * 0.72f, Type.BODY.fit(name, 9.6f, w * 0.5f - 14), free ? over ? 0xFFFFFFFF : 0xFFD8C8F0 : 0xFF8A7AA8);
                int[] all = choices(c, r);
                int now = value(c, r);
                for (int i = 0; i < all.length; i++) {
                    float[] p = pill(width, height, c, r, i);
                    boolean on = all[i] == now, hot = free && mx >= p[0] && mx < p[0] + p[2] && my >= p[1] && my < p[1] + tall;
                    ctx.draw();
                    ctx.fill(Math.round(p[0]), Math.round(p[1]), Math.round(p[0] + p[2]), Math.round(p[1] + tall), on ? free ? 0xFF6A3FC0 : 0xFF3E2C66 : hot ? 0xC04A2E88 : 0x90201438);
                    if (on) ctx.fill(Math.round(p[0]), Math.round(p[1] + tall - 1), Math.round(p[0] + p[2]), Math.round(p[1] + tall), free ? 0xFFFFD98A : 0xFF8A7AA8);
                    String s = word(c, r, all[i]);
                    Type.BODY.centered(ctx, s, p[0] + p[2] / 2, p[1] + tall * 0.7f, Type.BODY.fit(s, 8.6f, p[2] - 3), on ? 0xFFFFFFFF : hot ? 0xFFFFE9C4 : 0xFFA996CC);
                }
            }
        }
        float[] ear = ear(width);
        boolean hear = mx >= ear[0] && mx < ear[0] + ear[2] && my >= ear[1] && my < ear[1] + ear[3];
        ctx.fill(Math.round(ear[0]), Math.round(ear[1]), Math.round(ear[0] + ear[2]), Math.round(ear[1] + ear[3]), hear ? 0xC04A2E88 : 0x90201438);
        String listen = I18n.translate("options.shadowself.sounds");
        Type.BODY.centered(ctx, listen, ear[0] + ear[2] / 2, ear[1] + 10, Type.BODY.fit(listen, 8.6f, ear[2] - 6), hear ? 0xFFFFE9C4 : 0xFFA996CC);
        if (about == null) about = I18n.translate(may ? "options.shadowself.about" : "options.shadowself.locked");
        float y = TOP + 28 + ROWS * step + 15;
        for (Type.Row r : Type.SLANT.wrap(about, 9.5f, Math.min(400, width - 24), 0, 0, 0)) {
            Type.SLANT.centered(ctx, r.text(), width / 2f, y, 9.5f, 0xFFCDBBE8);
            y += 11;
        }
    }

    /** Для перевірки: середина кнопки «послухати». */
    public static float[] ears(int width) {
        float[] e = ear(width);
        return new float[]{e[0] + e[2] / 2, e[1] + e[3] / 2};
    }

    /** Кнопка «послухати» у заголовку лівої половини. */
    private static float[] ear(int width) {
        return new float[]{left(width, 0) + wide(width) - 76, TOP + 5, 70, 14};
    }

    static boolean click(double mx, double my, int width, int height) {
        float[] ear = ear(width);
        if (mx >= ear[0] && mx < ear[0] + ear[2] && my >= ear[1] && my < ear[1] + ear[3]) {
            net.minecraft.client.MinecraftClient mc = net.minecraft.client.MinecraftClient.getInstance();
            Under.open(mc, mc.currentScreen);
            return true;
        }
        float tall = Math.min(15, step(height) - 4);
        for (int c = 0; c < 2; c++) for (int r = 0; r < rows(c); r++) for (int i = 0; i < choices(c, r).length; i++) {
            float[] p = pill(width, height, c, r, i);
            if (mx < p[0] || mx >= p[0] + p[2] || my < p[1] || my >= p[1] + tall) continue;
            int v = choices(c, r)[i];
            if (c == 0) Mine.values()[r].set(v);
            else if (may) ClientPlayNetworking.send(new Net.Tune(r, v));
            else return false;
            return true;
        }
        return false;
    }

    /** Для перевірки: середина кнопки. */
    public static float[] spot(int width, int height, int column, int row, int i) {
        float[] p = pill(width, height, column, row, i);
        return new float[]{p[0] + p[2] / 2, p[1] + MathHelper.floor(Math.min(15, step(height) - 4) / 2)};
    }

    /** Для плівок: своє налаштування за номером рядка. */
    public static void mine(int row, int value) {
        Mine.values()[row].set(value);
    }

    public static int now(int column, int row) {
        return value(column, row);
    }
}
