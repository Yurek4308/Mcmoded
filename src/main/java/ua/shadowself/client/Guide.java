package ua.shadowself.client;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.registry.Registries;
import net.minecraft.text.OrderedText;
import net.minecraft.text.Text;
import net.minecraft.util.math.MathHelper;
import ua.shadowself.ModItems;
import ua.shadowself.Net;
import ua.shadowself.Path;
import ua.shadowself.ShadowData;

import java.util.List;

/**
 * Провідник: угорі ліворуч підказує наступний крок із клавішею, яку гравець справді має в налаштуваннях,
 * а в меню показує весь шлях як струмок, що наповнюється крок за кроком.
 */
public final class Guide {
    static final int OPEN = 260, WIDE = 158;
    private static final Path[] ALL = Path.values();

    private static long done, more, far, last;
    private static boolean known, shown = Prefs.on("hints");
    private static Path now, want;
    /** Скільки тіків ця підказка на екрані; наскільки вона виїхала й розгорнулась. */
    private static int age;
    private static float slide, wasSlide, open, wasOpen;

    static void receive(Net.Steps m) {
        done = m.done();
        more = m.more();
        far = m.far();
        last = m.last();
        known = true;
    }

    static void clear() {
        known = false;
        now = want = null;
        slide = wasSlide = open = wasOpen = 0;
        SNOOZED.clear();
    }

    public static boolean isDone(Path s) {
        return s.in(done, more, far, last);
    }

    /** Крок, який зараз підказує екран. */
    public static Path current() {
        return now;
    }

    public static boolean shown() {
        return shown;
    }

    /** Щойно почав: меню відкривається одразу на шляху. */
    static boolean novice() {
        return known && Long.bitCount(done) + Long.bitCount(more) + Long.bitCount(far) + Long.bitCount(last) < 4;
    }

    static void toggle() {
        shown = !shown;
        age = 0;
        Prefs.set("hints", shown);
    }

    /** Найближчий крок, який справді можна зробити зараз; якщо таких немає - той, до якого ще треба дорости. */
    static Path next(ClientPlayerEntity p, int level) {
        Path later = null, night = null;
        // Замала для Безодні, але глянути вже можна: через день нагадує про криницю, щоб не заступити решту шляху
        if (level >= Path.GLIMPSE.level && level < Path.ABYSS.level && !Path.GLIMPSE.in(done) && Path.PUDDLE.in(done) && p.getWorld().getTimeOfDay() / 24000 % 2 == 0) return Path.GLIMPSE;
        for (Path s : ALL) {
            if (s.in(done, more, far, last) || s.extra()) continue;
            if (SNOOZED.containsKey(s)) { // набридати одним і тим самим не варто
                if (night == null) night = s;
                continue;
            }
            if (s.level > level || s.grows()) {
                if (later == null || s.level < later.level) later = s;
                continue;
            }
            // Розлом відкривається вночі або ключем, ядра - лише з нього: удень є ближчі справи
            if (s == Path.RIFT && !ShadowHud.hasRift() && p.getWorld().isDay() && p.getInventory().count(ModItems.RIFT_KEY) == 0
                    || s == Path.AWAKEN && p.getInventory().count(ModItems.CORE) == 0 || waits(p, s)) {
                if (night == null) night = s;
                continue;
            }
            return s;
        }
        return night != null ? night : later;
    }

    /** Те, чого не зробиш, коли заманеться: чорне сонце, сьомий день і кіт, що сидить у ще не виміняному бубонці. */
    private static boolean waits(ClientPlayerEntity p, Path s) {
        return s == Path.ECLIPSE && ua.shadowself.Eclipse.depth(p.getWorld(), 0) <= 0 && p.getInventory().count(ua.shadowself.Curios.EYE) == 0
                || (s == Path.FAIR || s == Path.RIDE || s == Path.WINNER) && p.getWorld().getTimeOfDay() / 24000 % 7 != 6
                || s == Path.CURIOS && p.getInventory().count(ua.shadowself.Curios.BELL) == 0
                || s == Path.TOYS && p.getWorld().getTimeOfDay() / 24000 % 7 != 6 || (s == Path.HOUNDS || s == Path.EEL || s == Path.PUP || s == Path.LOST || s == Path.CHIME || s == Path.REALMS) && p.getWorld().getRegistryKey() != ua.shadowself.Abyss.WORLD
                || (s == Path.NOSE || s == Path.GROWN) && !Path.PUP.in(done)
                || s == Path.CARRY || s == Path.ODD && !Beam.odd(p) || s == Path.DREAM && p.getWorld().isDay()
                || s == Path.ANGLE && p.getInventory().count(net.minecraft.item.Items.FISHING_ROD) == 0
                || (s == Path.CANVAS || s == Path.GALLERY) && p.getWorld().getNonSpectatingEntities(net.minecraft.entity.decoration.painting.PaintingEntity.class, p.getBoundingBox().expand(12)).isEmpty()
                || s == Path.WITNESS || s == Path.GUEST && p.getWorld().getNonSpectatingEntities(ua.shadowself.Guest.class, p.getBoundingBox().expand(40)).isEmpty()
                || (s == Path.DANCE || s == Path.ALL_SONGS) && !Disco.plays() || (s == Path.MASK || s == Path.ALL_MASKS) && Masks.count() == 0 || s == Path.SHIFTER && Masks.count() < 2
                || later(p, s);
    }

    /** Кроки з див: у кожного своя пора чи своє місце, і поки не вони, підказувати нічого. */
    private static boolean later(ClientPlayerEntity p, Path s) {
        long hour = Math.floorMod(p.getWorld().getTimeOfDay(), 24000L);
        boolean top = p.getWorld().getRegistryKey() == net.minecraft.world.World.OVERWORLD, night = hour > 13000 && hour < 23000;
        return switch (s) {
            case NIGHTMARE, STAR, TRAIN, STRANGER -> !top || !night || s != Path.NIGHTMARE; // самі трапляються: кличе про них сама подія
            case UNDER, GOSSIP, STASH, PALSY, BREW, MEME, STRANGER_IN, CARRY -> true;
            case SCARE -> folk(p, false) == 0;
            case LENT -> hour < 12000 || hour > 22000 || folk(p, false) == 0;
            case HIDE -> !top || hour > 11500 || folk(p, true) == 0;
            case SPAN -> !top || hour > 3500 && hour < 9000 || hour > 12000 || p.getWorld().isRaining();
            case SKY, SKY_LOOSE -> !top || s == Path.SKY && !p.getWorld().isRaining();
            case CHESS -> p.getWorld().getTimeOfDay() / 24000 % 7 != 6;
            case FRUIT -> !top || night;
            case VOICE_FOOL -> !Path.VOICE.in(done, more, far, last);
            default -> false;
        };
    }

    private static int folk(ClientPlayerEntity p, boolean small) {
        return p.getWorld().getEntitiesByClass(net.minecraft.entity.passive.VillagerEntity.class, p.getBoundingBox().expand(24, 8, 24), v -> v.isBaby() == small).size();
    }

    /** Кроки, які гравець бачив довго, але не схотів: відпочивають і вертаються згодом. */
    private static final java.util.Map<Path, Integer> SNOOZED = new java.util.HashMap<>();
    private static final int ENOUGH = 20 * 60 * 6, SNOOZE = 20 * 60 * 25;
    private static int life;

    static void tick(MinecraftClient client) {
        life++;
        SNOOZED.values().removeIf(t -> t < life);
        if (now != null && age > ENOUGH && !SNOOZED.containsKey(now)) SNOOZED.put(now, life + SNOOZE);
        wasSlide = slide;
        wasOpen = open;
        Net.Sync s = client.player == null ? null : Net.CLIENT.get(client.player.getId());
        if (s == null || !known) return;
        // Бажаний крок памʼятається, поки попередній заїжджає за край: інакше підказка застрягла б на тому, чого зараз не зробиш
        if (want == null || client.player.age % 8 == 0 || now != null && now.in(done, more, far, last)) want = next(client.player, s.level());
        // У бою з бунтівною тінню чи хвилею, чужими очима й у темряві медитації підказка не заважає
        boolean quiet = !shown || Rise.wide() || ShadowHud.fighting() || ShadowSelfClient.controlling() || (s.flags() & ShadowData.MEDITATE) != 0 && now != Path.MEDITATE;
        if (want != now || quiet) {
            slide = Math.max(0, slide - 0.12f);
            if (slide <= 0 && want != now) {
                now = want;
                age = 0;
                open = wasOpen = 1;
            }
            return;
        }
        if (now == null) return;
        boolean soon = now.level > s.level();
        age++;
        // Далекий рівень лише нагадує про себе й зникає, а справжній крок згортається до значка з клавішею
        slide = MathHelper.clamp(slide + (soon && age > OPEN ? -0.1f : 0.1f), 0, 1);
        open = MathHelper.clamp(open + (age > OPEN ? -0.08f : 0.08f), 0, 1);
    }

    private static float ease(float t) {
        return t * t * (3 - 2 * t);
    }

    static void render(DrawContext ctx, MinecraftClient client, TextRenderer font, Net.Sync s, float delta) {
        float in = ease(MathHelper.lerp(delta, wasSlide, slide)), wide = ease(MathHelper.lerp(delta, wasOpen, open));
        if (now == null || in <= 0.01f || client.getDebugHud().shouldShowDebugHud()) return;
        float time = client.player.age + delta;
        boolean soon = now.level > s.level();
        Text title = soon ? Text.translatable("hud.shadowself.grow", now.level) : now.title();
        List<OrderedText> lines = font.wrapLines(soon ? now.title() : now.how(), WIDE - 34);
        String key = soon || now.keys.length == 0 ? "" : Text.keybind(now.keys[0]).getString();
        if (!soon && now.keys.length == 2 && now.keys[0].equals("key.sneak")) key += "+" + Text.keybind(now.keys[1]).getString();
        int small = 26 + (key.isEmpty() ? 0 : font.getWidth(key) + 8);
        int w = Math.round(MathHelper.lerp(wide, small, WIDE)), h = Math.round(MathHelper.lerp(wide, 22, 20 + lines.size() * 10));
        int x = Math.round(-WIDE * (1 - in)) + 5, y = 6;
        // Прилади з «Живих пір року» малюються в тому ж кутку, поки вони в руці
        for (var stack : client.player.getHandItems()) if (Registries.ITEM.getId(stack.getItem()).getNamespace().equals("livingseasons")) y = 92;

        Shapes.pane(ctx, x, y, w, h, time);
        ctx.drawItem(now.stack(), x + 5, y + 3);
        ctx.enableScissor(x, y, x + w, y + h);
        if (wide > 0.05f) {
            int alpha = MathHelper.clamp((int) (255 * wide), 8, 255) << 24;
            ctx.drawText(font, title, x + 27, y + 5, alpha | (soon ? 0xB9A9D2 : 0xF0E4FF), true);
            for (int i = 0; i < lines.size(); i++) ctx.drawText(font, lines.get(i), x + 27, y + 16 + i * 10, alpha | 0xB9A2DE, true);
        }
        if (wide < 0.95f && !key.isEmpty()) {
            int alpha = MathHelper.clamp((int) (255 * (1 - wide)), 8, 255) << 24;
            cap(ctx, x + 24, y + 5, font.getWidth(key) + 6, alpha);
            ctx.drawText(font, key, x + 27, y + 7, alpha | 0xF0E4FF, false);
        }
        ctx.disableScissor();
    }

    /** Клавіша, намальована клавішею. */
    private static void cap(DrawContext ctx, int x, int y, int w, int alpha) {
        ctx.fill(x + 1, y, x + w - 1, y + 13, alpha | 0x8F62DC);
        ctx.fill(x, y + 1, x + w, y + 12, alpha | 0x8F62DC);
        ctx.fill(x + 1, y + 1, x + w - 1, y + 11, alpha | 0x24123F);
    }

    // ---- Сторінка меню ----

    private static final int COLS = 12, ROWS = (ALL.length + COLS - 1) / COLS;

    private static float cell(int width) {
        return Math.min(46, (width - 16f) / COLS);
    }

    private static float row(int height) {
        return Math.min(50, (height - 74f) / ROWS);
    }

    /** Струмок звивається: парні ряди течуть праворуч, непарні назад. */
    private static float[] place(int i, int width, int height) {
        int row = i / COLS, col = i % COLS;
        if (row % 2 == 1) col = COLS - 1 - col;
        return new float[]{width / 2f + (col - (COLS - 1) / 2f) * cell(width), 24 + (row + 0.5f) * row(height) + 2.5f * MathHelper.sin(i * 1.9f)};
    }

    private static int at(double mx, double my, int width, int height) {
        for (int i = 0; i < ALL.length; i++) {
            float[] c = place(i, width, height);
            if (Math.abs(mx - c[0]) < cell(width) / 2 && Math.abs(my - c[1]) < row(height) / 2) return i;
        }
        return -1;
    }

    private static int[] button(TextRenderer font, int width, int height) {
        int w = font.getWidth(Text.translatable("menu.shadowself.path.hints." + (shown ? "on" : "off"))) + 14;
        return new int[]{width / 2 - w / 2, height - 49, w, 13};
    }

    public static boolean click(TextRenderer font, double mx, double my, int width, int height) {
        int[] b = button(font, width, height);
        if (mx < b[0] || mx >= b[0] + b[2] || my < b[1] || my >= b[1] + b[3]) return false;
        toggle();
        return true;
    }

    static void page(DrawContext ctx, TextRenderer font, int width, int height, int mouseX, int mouseY, int level, float time) {
        float size = Math.min(cell(width), row(height)) * 0.36f;
        MinecraftClient client = MinecraftClient.getInstance();
        Path next = client.player == null ? null : next(client.player, level);
        // Русло темне, а пройдений відрізок наповнений живою тінню
        for (int i = 1; i < ALL.length; i++) {
            float[] a = place(i - 1, width, height), b = place(i, width, height);
            boolean flows = ALL[i].in(done, more, far, last) && ALL[i - 1].in(done, more, far, last);
            float bow = i % COLS == 0 ? (i / COLS % 2 == 1 ? 1 : -1) * size * 1.1f : 0;
            Shapes.stream(ctx, a[0], a[1], b[0], b[1], bow, 4.2f, 0xFF1B1030, time + i * 3, 0);
            Shapes.stream(ctx, a[0], a[1], b[0], b[1], bow, flows ? 3 : 2, flows ? 0xFF7B45C9 : 0xFF0A0512, time + i * 3, flows ? 1 : 0);
        }
        int over = at(mouseX, mouseY, width, height);
        for (int i = 0; i < ALL.length; i++) {
            Path s = ALL[i];
            float[] c = place(i, width, height);
            boolean got = s.in(done, more, far, last), can = level >= s.level, here = s == next;
            float r = size * (i == over ? 1.12f : 1) + (here ? 0.8f * MathHelper.sin(time * 0.15f) : 0);
            int edge = got ? 0xFFC9A0FF : here ? 0xFFFFD98A : can ? 0xFF7A52B8 : 0xFF3A2C52;
            Shapes.ring(ctx, c[0], c[1], 0, r, got ? 0xFF54289A : 0xFF1A0E2C, got ? 0xFF2A1450 : 0xFF0C0716);
            Shapes.ring(ctx, c[0], c[1], r - 1.4f, r, edge);
            if (here) Shapes.ring(ctx, c[0], c[1], r + 1, r + 5, 0x70FFD98A, 0x00FFD98A);
            ctx.getMatrices().push();
            float k = size / 13;
            ctx.getMatrices().translate(c[0] - 8 * k, c[1] - 8 * k, 0);
            ctx.getMatrices().scale(k, k, 1);
            ctx.drawItem(s.stack(), 0, 0);
            ctx.getMatrices().pop();
            ctx.draw();
            if (!got && !here) { // ще попереду: у тіні
                ctx.getMatrices().push();
                ctx.getMatrices().translate(0, 0, 200);
                Shapes.ring(ctx, c[0], c[1], 0, r - 1.4f, can ? 0x70080412 : 0xB0080412);
                ctx.getMatrices().pop();
            }
            if (!can) {
                String n = String.valueOf(s.level);
                ctx.getMatrices().push();
                ctx.getMatrices().translate(0, 0, 210);
                ctx.drawText(font, n, Math.round(c[0] - font.getWidth(n) / 2f), Math.round(c[1] - 4), 0xFFD08A9A, true);
                ctx.getMatrices().pop();
            }
        }
        int[] b = button(font, width, height);
        boolean hot = mouseX >= b[0] && mouseX < b[0] + b[2] && mouseY >= b[1] && mouseY < b[1] + b[3];
        ctx.fill(b[0], b[1], b[0] + b[2], b[1] + b[3], hot ? 0xE0341A5C : 0xC0140A22);
        ctx.fill(b[0], b[1] + b[3] - 1, b[0] + b[2], b[1] + b[3], shown ? 0xFFB98CFF : 0xFF3A2358);
        ctx.drawCenteredTextWithShadow(font, Text.translatable("menu.shadowself.path.hints." + (shown ? "on" : "off")), width / 2, b[1] + 2, shown ? 0xE4D6FF : 0xA596BC);

        int y = height - 33, half = Math.min(208, width / 2 - 6);
        ctx.fill(width / 2 - half, y, width / 2 + half, height, 0xD80B0614);
        ctx.fill(width / 2 - half, y, width / 2 + half, y + 1, 0xFF4A3170);
        Path s = over >= 0 ? ALL[over] : next;
        if (s == null) {
            ctx.drawCenteredTextWithShadow(font, Text.translatable("menu.shadowself.path.all"), width / 2, y + 12, 0xF0E4FF);
            return;
        }
        Text state = s.in(done, more, far, last) ? Text.translatable("menu.shadowself.path.done") : level < s.level ? Text.translatable("menu.shadowself.from_level", s.level)
                : over < 0 ? Text.translatable("menu.shadowself.path.next") : Text.empty();
        Text head = Text.empty().append(s.title()).append(state.getString().isEmpty() ? Text.empty() : Text.literal("   ").append(state.copy().withColor(s.in(done, more, far, last) ? 0xB98CFF : level < s.level ? 0xD08A9A : 0xFFD98A)));
        ctx.drawCenteredTextWithShadow(font, head, width / 2, y + 6, 0xF0E4FF);
        Text tip = s.how();
        float fits = Math.min(1, (half * 2 - 10f) / Math.max(1, font.getWidth(tip)));
        ctx.getMatrices().push();
        ctx.getMatrices().translate(width / 2f, y + 19, 0);
        ctx.getMatrices().scale(fits, fits, 1);
        ctx.drawCenteredTextWithShadow(font, tip, 0, 0, 0xB9A2DE);
        ctx.getMatrices().pop();
        Text count = Text.literal(Long.bitCount(done) + Long.bitCount(more) + Long.bitCount(far) + Long.bitCount(last) + " / " + ALL.length);
        ctx.drawText(font, count, width / 2 + half - 5 - font.getWidth(count), b[1] + 3, 0xFF8E7AB0, true);
    }
}
