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
    private static final float SIZE = 12.5f, LINE = 15;
    private static final int WIDE = 270;

    /** line немає, коли це відповідь на сказане в чаті: слова прийшли готовими. */
    private record Say(Lore.Line line, List<String> rows, int letters, int color) {
        Lore.Who who() {
            return line == null ? Lore.Who.ME : line.who;
        }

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
            QUEUE.removeIf(s -> s.who() == Lore.Who.ME);
            if (now != null && now.who() == Lore.Who.ME) age = Math.max(age, now.lasts() - 8);
        }
        if (QUEUE.size() >= 4) return;
        String text = Text.translatable(line.key(m.variant())).getString();
        QUEUE.add(new Say(line, rows(line.who == Lore.Who.ME ? Type.SLANT : Type.BODY, text), text.length(), switch (line.who) {
            case ME -> 0xDCC2FF;
            case REBEL -> 0xFF7F8E;
            case VERES -> 0x9FC8FF;
            case ZORYA, BOY, FIRST -> 0xFFDFA8;
            default -> 0x9FEBD6;
        }));
    }

    /** Відповідь лунає одразу: розмова не чекає, поки доказано попередню думку. */
    static void reply(String text, int hue) {
        QUEUE.removeIf(s -> s.who() == Lore.Who.ME);
        if (now != null && now.who() == Lore.Who.ME) now = null;
        QUEUE.addFirst(new Say(null, rows(Type.SLANT, text), text.length(), hue == 0 ? 0xDCC2FF : hue));
    }

    /** Що зараз на екрані, одним рядком: для перевірки. */
    public static String words() {
        return now == null ? "" : String.join(" ", now.rows);
    }

    private static List<String> rows(Type font, String text) {
        List<String> rows = new ArrayList<>();
        StringBuilder row = new StringBuilder();
        for (String word : text.split(" ")) {
            if (row.length() > 0 && font.width(row + " " + word, SIZE) > WIDE) {
                rows.add(row.toString());
                row.setLength(0);
            }
            row.append(row.length() > 0 ? " " : "").append(word);
        }
        rows.add(row.toString());
        return rows;
    }

    /** Поки за спиною хтось мчить на чотирьох, тінь зі своїми думками чекає. */
    private static boolean hush(MinecraftClient client, Say next) {
        return next.line != null && next.line != Lore.Line.LOW && next.who() == Lore.Who.ME && client.player != null
                && !client.player.getWorld().getEntitiesByClass(ua.shadowself.Stalker.class, client.player.getBoundingBox().expand(28, 14, 28), s -> s.isAlive() && s.rages()).isEmpty();
    }

    static void tick(MinecraftClient client) {
        if (PalsyScreen.stage() > 0) return; // поки тіло спить, на екрані лише дві клавіші
        if (now != null && ++age > now.lasts()) now = null;
        if (now == null && !QUEUE.isEmpty() && !hush(client, QUEUE.peek())) {
            now = QUEUE.poll();
            age = -4;
            float low = switch (now.who()) {
                case VERES -> 0.55f;
                case HLOD, TUR -> 0.62f;
                case REBEL -> 0.8f;
                case ZORYA, BOY -> 1.5f;
                default -> 1;
            };
            client.getSoundManager().play(PositionedSoundInstance.master(ModSounds.WHISPER, low * (0.94f + client.player.getRandom().nextFloat() * 0.12f), now.who() == Lore.Who.ME ? 0.5f : 0.75f));
        }
    }

    static void render(DrawContext ctx, TextRenderer font, float delta) {
        if (now == null || PalsyScreen.stage() > 0) return;
        float t = age + delta, gone = MathHelper.clamp((t - now.lasts() + 9) / 9, 0, 1);
        if (t <= 0) return;
        boolean stranger = now.who() != Lore.Who.ME;
        Type face = stranger ? Type.BODY : Type.SLANT;
        float cx = ctx.getScaledWindowWidth() / 2f, y = ctx.getScaledWindowHeight() - 74 - now.rows.size() * LINE, wide = 0; // y - лінія першого рядка
        for (String r : now.rows) wide = Math.max(wide, face.width(r, SIZE));
        // Під літерами темна імла: читається на снігу й у небі
        float come = Math.min(1, t / 8) * (1 - gone), half = wide / 2 + 40, tall = now.rows.size() * LINE / 2 + (stranger ? 20 : 14);
        ctx.getMatrices().push();
        ctx.getMatrices().translate(cx, y - 4 + (now.rows.size() - 1) * LINE / 2 - (stranger ? 6 : 0), 0);
        ctx.getMatrices().scale(half / tall, 1, 1);
        Shapes.ring(ctx, 0, 0, 0, tall * 0.55f, alpha(0.5f * come) | 0x07030F, alpha(0.4f * come) | 0x07030F);
        Shapes.ring(ctx, 0, 0, tall * 0.55f, tall, alpha(0.4f * come) | 0x07030F, 0x0007030F);
        ctx.getMatrices().pop();
        if (stranger) { // імʼя й дві риски обабіч
            String name = Text.translatable("voice.shadowself.who." + now.who().name().toLowerCase(java.util.Locale.ROOT)).getString();
            int tone = mix(now.color, 0x6A5488, 0.35f), a = alpha(come);
            float w = Type.HEAD.width(name, 11), ry = y - 16;
            Type.HEAD.shaded(ctx, name, cx - w / 2, ry, 11, a | tone);
            Shapes.stream(ctx, cx - w / 2 - 6, ry - 3, cx - w / 2 - 6 - 22 * come, ry - 3, 0, 0.45f, tone, t, 0.6f);
            Shapes.stream(ctx, cx + w / 2 + 6, ry - 3, cx + w / 2 + 6 + 22 * come, ry - 3, 0, 0.45f, tone, t, 0.6f);
        }
        float written = t * SPEED;
        int count = 0;
        for (int r = 0; r < now.rows.size(); r++) {
            String row = now.rows.get(r);
            int from = count, color = now.color;
            count += row.length();
            if (written < from) break;
            float x = cx - face.width(row, SIZE) / 2, ry = y + r * LINE;
            for (int pass = 0; pass < 2; pass++) {
                boolean shade = pass == 0;
                face.draw(ctx, row, x + (shade ? 0.7f : 0), ry + (shade ? 0.8f : 0), SIZE, 0, (i, move) -> {
                    float past = written - from - i, a = MathHelper.clamp(past / 5, 0, 1), seed = ((from + i) * 0.618034f) % 1, sink = MathHelper.clamp(gone * 1.6f - seed * 0.6f, 0, 1);
                    // Виринає знизу, ледь погойдується, а наприкінці стікає
                    move[1] = (1 - a) * (1 - a) * 5 + sink * sink * 8 + 0.9f * Math.max(0, 1 - past / 26) * MathHelper.sin(t * 0.3f + (from + i) * 0.55f);
                    float show = a * (1 - sink);
                    return shade ? alpha(show * 0.85f) | 0x07030F : alpha(show) | mix(0xFFFFFF, color, MathHelper.clamp(past / 16, 0, 1));
                });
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
