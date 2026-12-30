package ua.shadowself.client;

import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.resource.language.I18n;
import net.minecraft.util.math.MathHelper;
import ua.shadowself.Mastery;
import ua.shadowself.Net;
import ua.shadowself.Skill;

/** Майстерність на екрані: скільки разів ужито кожну навичку, риски під її значком і картка, коли вона дістає новий дар. */
public final class Knack {
    private static final int LASTS = 110;
    private static final int[] POINTS = new int[Skill.values().length];
    private static Skill grown;
    private static int rank, age = LASTS;

    private Knack() {
    }

    static void clear() {
        java.util.Arrays.fill(POINTS, 0);
        age = LASTS;
    }

    static void receive(Net.Skillful m) {
        if (m.which() < 0) {
            for (int i = 0; i < POINTS.length && i < m.points().size(); i++) POINTS[i] = m.points().get(i);
            return;
        }
        if (m.which() >= POINTS.length || m.points().isEmpty()) return;
        int was = Mastery.rank(POINTS[m.which()]), now = m.points().get(0);
        POINTS[m.which()] = now;
        if (Mastery.rank(now) <= was) return;
        grown = Skill.values()[m.which()];
        rank = Mastery.rank(now);
        age = 0;
    }

    public static int points(Skill s) {
        return POINTS[s.ordinal()];
    }

    public static int rank(Skill s) {
        return Mastery.gifts(s) == null ? -1 : Mastery.rank(POINTS[s.ordinal()]);
    }

    /** Скільки ще до наступного ступеня: частка від 0 до 1. */
    static float part(Skill s) {
        int r = rank(s);
        if (r < 0) return 0;
        if (r >= Mastery.TOP) return 1;
        int from = r == 0 ? 0 : Mastery.STEPS[r - 1];
        return (POINTS[s.ordinal()] - from) / (float) (Mastery.STEPS[r] - from);
    }

    /** Наскільки дешевша навичка, коли вже вміє ощадити. */
    static float thrift(Skill s) {
        int r = rank(s);
        Mastery.Gift[] all = Mastery.gifts(s);
        if (all != null) for (int i = 0; i < Math.min(3, r); i++) if (all[i] == Mastery.Gift.THRIFT) return r >= 4 ? 0.625f : 0.75f;
        return 1;
    }

    /** Риски: зайняті світяться, теперішня росте. */
    static void pips(DrawContext ctx, Skill s, int x, int y, int wide) {
        int r = rank(s);
        if (r < 0 || points(s) == 0) return;
        float step = wide / (float) Mastery.TOP;
        for (int i = 0; i < Mastery.TOP; i++) {
            int a = Math.round(x + i * step), b = Math.round(x + (i + 1) * step) - 1;
            ctx.fill(a, y, b, y + 2, 0xFF2A1C40);
            if (i < r) ctx.fill(a, y, b, y + 2, r >= Mastery.TOP ? 0xFFFFE3A0 : 0xFFB98CFF);
            else if (i == r) ctx.fill(a, y, a + Math.round((b - a) * part(s)), y + 2, 0xFF7A58B8);
        }
    }

    /** Що дала навичка на цьому ступені. */
    static String gift(Skill s, int rank) {
        Mastery.Gift[] all = Mastery.gifts(s);
        return rank <= 0 || all == null ? "" : I18n.translate(rank <= 3 ? "gift.shadowself." + all[rank - 1].id() : rank == 4 ? "gift.shadowself.stronger" : "gift.shadowself.great");
    }

    static void tick(MinecraftClient mc) {
        if (age < LASTS && mc.currentScreen == null) age++;
    }

    public static int left() {
        return LASTS - age;
    }

    static void render(DrawContext ctx, float delta) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (age >= LASTS || grown == null || mc.player == null || mc.options.hudHidden) return;
        float t = age + delta, a = Math.min(Math.min(1, t / 9), (LASTS - t) / 12);
        if (a <= 0.03f) return;
        a = a * a * (3 - 2 * a);
        String name = I18n.translate("skill.shadowself." + grown.id()), says = gift(grown, rank);
        float wide = Math.max(Type.HEAD.width(name, 12) + 48 + Mastery.TOP * 8, Type.BODY.width(says, 10) + 46), x = ctx.getScaledWindowWidth() - (wide + 8) * a, y = ctx.getScaledWindowHeight() - 98;
        int veil = MathHelper.clamp((int) (255 * a), 4, 255) << 24;
        ctx.draw();
        Shapes.pane(ctx, x, y, wide, 34, t);
        ctx.draw();
        RenderSystem.enableBlend();
        float pop = 1 + 0.35f * MathHelper.clamp(1 - t / 14, 0, 1);
        ctx.getMatrices().push();
        ctx.getMatrices().translate(x + 18, y + 17, 0);
        ctx.getMatrices().scale(pop, pop, 1);
        ctx.setShaderColor(1, 1, 1, a);
        ctx.drawTexture(SkillBar.icon(grown), -11, -11, 22, 22, 0, 0, 32, 32, 32, 32);
        ctx.setShaderColor(1, 1, 1, 1);
        ctx.getMatrices().pop();
        Type.HEAD.draw(ctx, name, x + 35, y + 15, 12, veil | 0xFFF3D8);
        Type.BODY.draw(ctx, says, x + 35, y + 26, 10, veil | 0xD8C2F6);
        ctx.draw();
        for (int i = 0; i < Mastery.TOP; i++) {
            float px = x + wide - 9 - (Mastery.TOP - 1 - i) * 8, r = i == rank - 1 ? 2.6f + 2.6f * MathHelper.clamp(1 - (t - 8) / 14, 0, 1) : 2.6f;
            Shapes.ring(ctx, px, y + 10, 0, r, i < rank ? 0xFFFFD98A : 0xFF3A2C52);
        }
        ctx.draw();
    }
}
