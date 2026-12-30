package ua.shadowself.client;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.resource.language.I18n;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.LivingEntity;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import ua.shadowself.Debt;
import ua.shadowself.Net;
import ua.shadowself.Slant;

import java.util.HashMap;
import java.util.Map;

/** Позика в завтра на екрані: дві тіні навхрест, поки сили вдвічі, а назавтра сонце, що повзе до обіду. */
public final class Tomorrow {
    private record Seen(int state, int ticks, int at, int since) {
    }

    private static final Map<Integer, Seen> ALL = new HashMap<>();
    private static int clock;

    private Tomorrow() {
    }

    static void clear() {
        ALL.clear();
    }

    static void receive(Net.Debt m) {
        if (m.state() == 0) {
            ALL.remove(m.entity());
            return;
        }
        Seen was = ALL.get(m.entity());
        ALL.put(m.entity(), new Seen(m.state(), m.ticks(), clock, was != null && was.state == m.state() ? was.since : clock));
    }

    /** 1 - дві тіні, 2 - жодної. */
    public static int state(int entity) {
        Seen s = ALL.get(entity);
        return s == null ? 0 : s.state;
    }

    static int left(int entity) {
        Seen s = ALL.get(entity);
        return s == null ? 0 : Math.max(0, s.ticks - (clock - s.at));
    }

    static void tick(MinecraftClient mc) {
        clock++;
        ALL.values().removeIf(s -> clock - s.at > 80);
    }

    static boolean any() {
        for (Seen s : ALL.values()) if (s.state == 1) return true;
        return false;
    }

    /** Одна тінь сьогоднішня, друга завтрашня: лягають у різні боки й рухаються разом. */
    static void cast(ClientWorld w, float time, float delta, VertexConsumerProvider buffers, Vec3d cam) {
        for (Map.Entry<Integer, Seen> en : ALL.entrySet()) {
            if (en.getValue().state != 1 || !(w.getEntityById(en.getKey()) instanceof LivingEntity e) || e.isInvisible()) continue;
            float[] way = Slant.of(w, e.getPos(), 1);
            if (way == null) way = new float[]{0.5f, 0.6f};
            float len = MathHelper.clamp(Slant.length(way), 0.75f, 2.2f), a = (float) MathHelper.atan2(way[1], way[0]);
            float shown = MathHelper.clamp((clock - en.getValue().since + delta) / 16, 0, 1) * MathHelper.clamp(left(en.getKey()) / 20f, 0, 1);
            for (int s = -1; s <= 1; s += 2) {
                float b = a + s * (0.42f + 0.05f * MathHelper.sin(time * 0.07f));
                Umbra.lay(w, e, e.getLerpedPos(delta), new float[]{MathHelper.cos(b) * len, MathHelper.sin(b) * len}, s > 0 ? 1.18f : 1, shown, s > 0 ? 1 : 0.3f, time, delta, buffers, cam);
            }
        }
    }

    private static String clock(int ticks) {
        int sec = ticks / 20;
        return sec / 60 + ":" + (sec % 60 < 10 ? "0" : "") + sec % 60;
    }

    /** Поки їх дві: скільки ще триває позика, просто над посудиною. */
    static void strong(DrawContext ctx, int me, float time, float x, float y) {
        if (state(me) != 1) return;
        int left = left(me);
        String text = I18n.translate("debt.shadowself.strong", clock(left));
        float w = Type.BODY.width(text, 10) + 27, part = MathHelper.clamp(left / (float) Debt.LASTS, 0, 1);
        ctx.draw();
        Shapes.pane(ctx, x, y, w, 18, time);
        for (int s = -1; s <= 1; s += 2) Shapes.stream(ctx, x + 11, y + 12, x + 11 + s * 5, y + 5, 0, 1.8f, s > 0 ? 0xFFCFA8FF : 0xFF7A58B8, 0, 0);
        Shapes.arc(ctx, x + 11, y + 9, 7.4f, 8.6f, part, left < 300 && time % 10 < 5 ? 0xFFFF9AA8 : 0xFFFFD98A);
        Type.BODY.draw(ctx, text, x + 22, y + 12.5f, 10, 0xFFF0E4FF);
        ctx.draw();
    }

    /** Наступного дня: ні посудини, ні навичок, лише сонце сходить до обіду. */
    static void owes(DrawContext ctx, int me, float time) {
        int left = left(me);
        String name = I18n.translate("debt.shadowself.owes"), line = I18n.translate("debt.shadowself.left", Math.max(1, Math.round(left / 1200f)));
        float x = 10, y = ctx.getScaledWindowHeight() - 36, wide = Math.max(Type.BODY.width(name, 11), Type.SLANT.width(line, 9)) + 44, part = 1 - MathHelper.clamp(left / (float) Debt.NOON, 0, 1);
        if (x + wide > ctx.getScaledWindowWidth() / 2f - 96) y -= 28; // на вузькому екрані стає над панеллю речей
        ctx.draw();
        Shapes.pane(ctx, x, y, wide, 28, time);
        Shapes.arc(ctx, x + 15, y + 14, 10, 11.4f, part, 0xFFFFD98A);
        float up = 5 - 9 * part;
        Shapes.ring(ctx, x + 15, y + 14 + up, 0, 4.6f, 0xFFFFE9B0, 0xFFFFB85A);
        for (int i = 0; i < 8; i++) {
            float a = i * MathHelper.TAU / 8 + time * 0.02f;
            Shapes.ring(ctx, x + 15 + MathHelper.cos(a) * 6.8f, y + 14 + up + MathHelper.sin(a) * 6.8f, 0, 0.8f, 0xFFFFD98A);
        }
        Type.BODY.draw(ctx, name, x + 32, y + 13, 11, 0xFFF0E4FF);
        Type.SLANT.draw(ctx, line, x + 32, y + 23, 9, 0xFFBFA8E0);
        ctx.draw();
    }
}
