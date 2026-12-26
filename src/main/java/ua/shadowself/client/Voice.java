package ua.shadowself.client;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.sound.PositionedSoundInstance;
import net.minecraft.text.Text;
import net.minecraft.util.math.MathHelper;
import ua.shadowself.Lore;
import ua.shadowself.ModSounds;
import ua.shadowself.Net;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;

/** Голос тіні: літери виринають одна за одною над гарячою панеллю, стоять і стікають донизу. */
public final class Voice {
    private static final float SPEED = 1.15f;
    private static final int WIDE = 250;

    private record Say(Lore.Line line, List<String> rows, int letters, int color) {
        /** Скільки тіків репліка на екрані: доки пишеться, доки читається, доки тане. */
        int lasts() {
            return Math.round(letters / SPEED + 26 + letters * 0.75f);
        }
    }

    private static final Deque<Say> QUEUE = new ArrayDeque<>();
    private static Say now;
    private static int age;
    private static boolean on = Prefs.on("voice");

    private Voice() {
    }

    static boolean on() {
        return on;
    }

    static void toggle() {
        on = !on;
        Prefs.set("voice", on);
        if (!on) clear();
    }

    static void clear() {
        QUEUE.clear();
        now = null;
    }

    /** Що звучить просто зараз. */
    public static Lore.Line current() {
        return now == null ? null : now.line;
    }

    static void receive(MinecraftClient client, Net.Voice m) {
        if (!on || m.line() < 0 || m.line() >= Lore.Line.values().length) return;
        Lore.Line line = Lore.Line.values()[m.line()];
        // Що повторюється, те не стає в чергу; чужий голос у бою перебиває спокійні думки
        if (line.variants() > 1 && (now != null || !QUEUE.isEmpty()) && line != Lore.Line.LOW) return;
        if (line == Lore.Line.LOW || line.who == Lore.Who.VERES || line.who == Lore.Who.REBEL || line.who.warm()) {
            QUEUE.removeIf(s -> s.line.who == Lore.Who.ME);
            if (now != null && now.line.who == Lore.Who.ME) age = Math.max(age, now.lasts() - 8);
        }
        if (QUEUE.size() >= 4) return;
        String text = Text.translatable(line.key(m.variant())).getString();
        TextRenderer font = client.textRenderer;
        List<String> rows = new ArrayList<>();
        StringBuilder row = new StringBuilder();
        for (String word : text.split(" ")) {
            if (row.length() > 0 && font.getWidth(row + " " + word) > WIDE) {
                rows.add(row.toString());
                row.setLength(0);
            }
            row.append(row.length() > 0 ? " " : "").append(word);
        }
        rows.add(row.toString());
        QUEUE.add(new Say(line, rows, text.length(), switch (line.who) {
            case ME -> 0xDCC2FF;
            case REBEL -> 0xFF7F8E;
            case VERES -> 0x9FC8FF;
            case ZORYA, BOY, FIRST -> 0xFFDFA8;
            default -> 0x9FEBD6;
        }));
    }

    static void tick(MinecraftClient client) {
        if (now != null && ++age > now.lasts()) now = null;
        if (now == null && !QUEUE.isEmpty()) {
            now = QUEUE.poll();
            age = -4;
            float low = switch (now.line.who) {
                case VERES -> 0.55f;
                case HLOD, TUR -> 0.62f;
                case REBEL -> 0.8f;
                case ZORYA, BOY -> 1.5f;
                default -> 1;
            };
            client.getSoundManager().play(PositionedSoundInstance.master(ModSounds.WHISPER, low * (0.94f + client.player.getRandom().nextFloat() * 0.12f), now.line.who == Lore.Who.ME ? 0.5f : 0.75f));
        }
    }

    static void render(DrawContext ctx, TextRenderer font, float delta) {
        if (now == null) return;
        float t = age + delta, gone = MathHelper.clamp((t - now.lasts() + 9) / 9, 0, 1);
        if (t <= 0) return;
        boolean stranger = now.line.who != Lore.Who.ME;
        int cx = ctx.getScaledWindowWidth() / 2, y = ctx.getScaledWindowHeight() - 84 - now.rows.size() * 11;
        int wide = 0;
        for (String r : now.rows) wide = Math.max(wide, font.getWidth(r));
        // Під літерами темна імла: читається на снігу й у небі
        float come = Math.min(1, t / 8) * (1 - gone), half = wide / 2f + 34, tall = now.rows.size() * 5.5f + (stranger ? 18 : 13);
        ctx.getMatrices().push();
        ctx.getMatrices().translate(cx, y + now.rows.size() * 5.5f - (stranger ? 6 : 1), 0);
        ctx.getMatrices().scale(half / tall, 1, 1);
        Shapes.ring(ctx, 0, 0, 0, tall * 0.55f, alpha(0.62f * come) | 0x07030F, alpha(0.5f * come) | 0x07030F);
        Shapes.ring(ctx, 0, 0, tall * 0.55f, tall, alpha(0.5f * come) | 0x07030F, 0x0007030F);
        ctx.getMatrices().pop();
        if (stranger) {
            Text name = Text.translatable("voice.shadowself.who." + now.line.who.name().toLowerCase(java.util.Locale.ROOT));
            int a = alpha(come);
            if (a >>> 24 > 8) ctx.drawText(font, name, cx - font.getWidth(name) / 2, y - 12, a | mix(now.color, 0x4A3A60, 0.45f), true);
        }
        float written = t * SPEED;
        int count = 0;
        for (int r = 0; r < now.rows.size(); r++) {
            String row = now.rows.get(r);
            int x = cx - font.getWidth(row) / 2, ry = y + r * 11;
            for (int i = 0; i < row.length(); i++, count++) {
                float a = MathHelper.clamp((written - count) / 5, 0, 1);
                if (a <= 0) break;
                char c = row.charAt(i);
                if (c == ' ') continue;
                float seed = (count * 0.618034f) % 1, sink = MathHelper.clamp(gone * 1.6f - seed * 0.6f, 0, 1), show = a * (1 - sink);
                int al = alpha(show);
                if (al >>> 24 <= 8) continue;
                ctx.getMatrices().push();
                // Виринає знизу, ледь погойдується, а наприкінці стікає
                ctx.getMatrices().translate(x + font.getWidth(row.substring(0, i)), ry + (1 - a) * (1 - a) * 5 + sink * sink * 7 + 0.9f * Math.max(0, 1 - (written - count) / 26) * MathHelper.sin(t * 0.3f + count * 0.55f), 0);
                ctx.drawText(font, String.valueOf(c), 0, 0, al | mix(0xFFFFFF, now.color, Math.min(1, (written - count) / 16)), true);
                ctx.getMatrices().pop();
            }
        }
    }

    private static int alpha(float a) {
        return MathHelper.clamp((int) (255 * a), 0, 255) << 24;
    }

    private static int mix(int a, int b, float t) {
        int r = 0;
        for (int i = 0; i < 24; i += 8) r |= Math.round(MathHelper.lerp(t, a >> i & 255, b >> i & 255)) << i;
        return r;
    }
}
