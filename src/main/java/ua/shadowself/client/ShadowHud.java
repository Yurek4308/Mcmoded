package ua.shadowself.client;

import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import ua.shadowself.Combo;
import ua.shadowself.ModSounds;
import ua.shadowself.Net;
import ua.shadowself.Pack;
import ua.shadowself.ShadowData;
import ua.shadowself.ShadowSelf;
import ua.shadowself.ShadowWeaponItem;
import ua.shadowself.ShadowWeapon;

/** Посудина з рідкою тінню в лівому нижньому куті та іконки того, що зараз увімкнено. */
public class ShadowHud {
    private static final int WIDTH = 84;
    private static final Identifier FLUID = ShadowSelf.id("textures/gui/fluid.png");
    private static final Object[][] MODES = {{ShadowData.FORM, "form"}, {ShadowData.ARMOR, "armor"}, {ShadowData.WINGS, "wings"},
            {ShadowData.SHIELD, "shield"}, {ShadowData.MEDITATE, "meditate"}, {ShadowData.SWIM, "swim"}, {ShadowData.SEES, "sight"}};
    private static float shown = -1;
    private static Combo banner;
    private static boolean bannerFresh;
    private static int bannerTime;

    static void combo(Combo c, boolean fresh) {
        banner = c;
        bannerFresh = fresh;
        bannerTime = 0;
    }

    static void tick(MinecraftClient client) {
        if (banner != null && ++bannerTime > 46) banner = null;
        // У темряві медитації чути власне серце
        if (client.player != null && ShadowAnim.get(client.player.getId(), ShadowData.MEDITATE, 1) > 0.5f) {
            if (client.player.age % 45 == 0) client.player.playSound(ModSounds.HEARTBEAT, 0.7f, 0.9f);
            if (client.player.age % 130 == 0) client.player.playSound(ModSounds.HUM, 0.5f, 1);
        }
    }

    /** Наскільки вище посудини вже щось намальовано: рядки досвіду стають над цим. */
    static int roof;

    public static void render(DrawContext ctx, boolean controlling, float delta) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null || client.options.hudHidden) return;
        Net.Sync s = Net.CLIENT.get(client.player.getId());
        if (s == null) return;
        TextRenderer font = client.textRenderer;
        float time = client.player.age + delta;
        float calm = ShadowAnim.get(client.player.getId(), ShadowData.MEDITATE, delta);
        if (calm > 0) darkness(ctx, calm, time, client.options.getPerspective().isFirstPerson());

        if ((s.flags() & ShadowData.LENT) != 0) { // тінь позичено: ні посудини, ні навичок, лише місяць, що пливе до світанку
            roof = 0;
            if (Tomorrow.state(client.player.getId()) == 2) Tomorrow.owes(ctx, client.player.getId(), time);
            else lent(ctx, client, time);
            Guide.render(ctx, client, font, s, delta);
            Voice.render(ctx, font, delta);
            return;
        }
        boolean max = s.level() >= ShadowData.MAX_LEVEL;
        float full = ShadowData.maxEnergy(s.level()), part = max ? 1 : Math.min(1, s.energy() / full);
        shown = shown < 0 ? part : MathHelper.lerp(Math.min(1, delta * 0.15f), shown, part);

        int x = 8, y = ctx.getScaledWindowHeight() - 23;
        ctx.drawText(font, Text.translatable("hud.shadowself.level", s.level()), x, y - 11, 0xFFC9A6FF, true);
        if (s.shadows() > 0) {
            String out = "×" + s.shadows();
            ctx.drawText(font, out, x + WIDTH - font.getWidth(out), y - 11, 0xFFFFFFFF, true);
            if (s.guards() > 0) pack(ctx, s, x + WIDTH + 5, y - 2, time);
        }
        // Заокруглена посудина
        ctx.fill(x, y - 1, x + WIDTH, y + 12, 0xFF6B4A9C);
        ctx.fill(x - 1, y, x + WIDTH + 1, y + 11, 0xFF6B4A9C);
        ctx.fill(x, y, x + WIDTH, y + 11, 0xFF0D0915);
        int fill = Math.round(WIDTH * shown);
        if (fill > 0) {
            RenderSystem.enableBlend();
            ctx.drawTexture(FLUID, x, y, time * 0.35f, 0, fill, 11, 64, 11);
            ctx.fill(x, y, x + fill, y + 1, 0x60D9BCFF);
            if (fill < WIDTH) { // край рідини хлюпає
                for (int i = 0; i < 11; i++) {
                    int w = Math.round(1.5f + 1.5f * MathHelper.sin(time * 0.2f + i * 0.7f));
                    ctx.fill(x + fill, y + i, Math.min(x + WIDTH, x + fill + w), y + i + 1, 0xFF3C2166);
                }
            }
        }
        String text = max ? "∞" : Math.round(s.energy()) + " / " + Math.round(full);
        ctx.drawText(font, text, x + (WIDTH - font.getWidth(text)) / 2, y + 2, 0xFFFFFFFF, true);
        ctx.fill(x, y + 14, x + WIDTH, y + 16, 0xFF1E1826);
        int xp = max ? WIDTH : WIDTH * s.xp() / ShadowData.xpNeeded(s.level());
        ctx.fill(x, y + 14, x + Math.min(WIDTH, xp), y + 16, 0xFFB070FF);

        int ix = x;
        for (Object[] mode : MODES) {
            if ((s.flags() & (int) mode[0]) == 0) continue;
            ctx.drawTexture(ShadowSelf.id("textures/gui/" + mode[1] + ".png"), ix, y - 28, 16, 16, 0, 0, 32, 32, 32, 32);
            ix += 17;
        }

        boolean twice = Tomorrow.state(client.player.getId()) == 1;
        roof = twice ? ix > x ? 56 : 39 : 0;
        Tomorrow.strong(ctx, client.player.getId(), time, x + 2, y - (ix > x ? 50 : 33));
        SkillBar.render(ctx, s, controlling, delta);
        charge(ctx, client, s, delta);
        if (rift != null) rift(ctx, client, font, time, delta);
        Guide.render(ctx, client, font, s, delta);
        if (banner != null) banner(ctx, font, bannerTime + delta);
        Recall.overlay(ctx, delta);
        Depth.overlay(ctx, delta);
        Voice.render(ctx, font, delta);
        Shore.overlay(ctx, delta);
        if (controlling) {
            Text t = Text.translatable("hud.shadowself.controlling", Text.keybind("key.shadowself.control"));
            int w = font.getWidth(t), cx = ctx.getScaledWindowWidth() / 2, ty = ctx.getScaledWindowHeight() - 48;
            ctx.fill(cx - w / 2 - 5, ty - 4, cx + w / 2 + 5, ty + 12, 0xA00B0614);
            ctx.drawText(font, t, cx - w / 2, ty, 0xFFC9A6FF, true);
            if (client.crosshairTarget instanceof net.minecraft.util.hit.BlockHitResult b && b.getType() != net.minecraft.util.hit.HitResult.Type.MISS && ua.shadowself.Sight.pokes(client.world.getBlockState(b.getBlockPos()))) {
                Text press = Text.translatable("hud.shadowself.poke", Text.keybind("key.use"));
                ctx.drawText(font, press, cx - font.getWidth(press) / 2, ctx.getScaledWindowHeight() / 2 + 14, 0xFFE8DCFA, true);
            }
            vignette(ctx, 0.8f);
        }
    }

    private static void lent(DrawContext ctx, MinecraftClient client, float time) {
        Net.Loan m = Umbra.loan(client.player.getId());
        if (m == null) return;
        int left = Math.max(0, Umbra.left(m));
        float x = 10, y = ctx.getScaledWindowHeight() - 36, wide = Math.max(118, Type.BODY.width(m.name(), 11) + 44), part = MathHelper.clamp(left / 11900f, 0, 1);
        if (x + wide > ctx.getScaledWindowWidth() / 2f - 96) y -= 28;
        ctx.draw();
        Shapes.pane(ctx, x, y, wide, 28, time);
        Shapes.ring(ctx, x + 15, y + 14, 0, 7.5f, 0xFFF6EBCB, 0xFFE2CFA0);
        Shapes.ring(ctx, x + 15 + 9 * (1 - part), y + 12.5f, 0, 7.2f, 0xFF1A1030); // місяць повнішає до ранку
        Shapes.arc(ctx, x + 15, y + 14, 10, 11.4f, 1 - part, 0xFFFFD98A);
        Type.BODY.draw(ctx, m.name(), x + 32, y + 13, 11, 0xFFF0E4FF);
        Type.SLANT.draw(ctx, net.minecraft.client.resource.language.I18n.translate("lend.shadowself.left", Math.max(1, Math.round(left / 1200f))), x + 32, y + 23, 9, 0xFFBFA8E0);
        ctx.draw();
    }

    /** Стрій зграї зверху: світла крапка - гравець (або здобич, коли полюють), решта - тіні на своїх місцях. */
    private static void pack(DrawContext ctx, Net.Sync s, int x, int y, float time) {
        boolean hunt = s.order() == Pack.Order.HUNT, hold = s.order() == Pack.Order.HOLD;
        int edge = s.ringed() ? 0xFFFFE3A0 : hunt ? 0xFFFF7480 : hold ? 0xFF8CD0FF : 0xFF6B4A9C;
        ctx.fill(x, y, x + 15, y + 15, edge);
        ctx.fill(x + 1, y + 1, x + 14, y + 14, 0xF0140A22);
        int[][] dots = hunt || s.ringed() ? new int[][]{{7, 2}, {11, 4}, {12, 8}, {10, 11}, {4, 11}, {2, 8}, {3, 4}}
                : switch (s.formation()) {
            case WEDGE -> new int[][]{{5, 6}, {9, 6}, {3, 8}, {11, 8}, {1, 10}, {12, 10}};
            case RING -> new int[][]{{4, 3}, {10, 3}, {2, 7}, {12, 7}, {4, 11}, {10, 11}, {7, 12}};
            case CRESCENT -> new int[][]{{1, 8}, {12, 8}, {2, 5}, {11, 5}, {4, 2}, {9, 2}};
        };
        int own = Math.min(dots.length, s.guards()), color = hunt ? 0xFFFF9AA2 : 0xFFB58AFF;
        for (int i = 0; i < dots.length; i++) ctx.fill(x + dots[i][0], y + dots[i][1], x + dots[i][0] + 2, y + dots[i][1] + 2, i < own ? color : 0xFF3A2C52);
        int cy = y + (hunt || s.ringed() || s.formation() != Pack.Formation.WEDGE ? 7 : 3), beat = 170 + (int) (85 * MathHelper.sin(time * 0.2f));
        ctx.fill(x + 7, cy, x + 9, cy + 2, hunt ? beat << 24 | 0xFF2F48 : 0xFFFFFFFF);
    }

    /** Довкола прицілу росте дуга, поки накопичується удар чи натягується лук; після парирування спалахує кільце. */
    private static void charge(DrawContext ctx, MinecraftClient client, Net.Sync s, float delta) {
        if (!client.options.getPerspective().isFirstPerson() || !(client.player.getMainHandStack().getItem() instanceof ShadowWeaponItem w)) return;
        float cx = ctx.getScaledWindowWidth() / 2f, cy = ctx.getScaledWindowHeight() / 2f;
        Forge.Skin skin = Forge.skin(ShadowData.stage(s.level()));
        if (client.player.isUsingItem() && w.holds()) {
            float used = client.player.getItemUseTime() + delta, part = Math.min(1, used / (w.weapon == ShadowWeapon.BOW ? 40f : ShadowWeaponItem.CHARGE));
            Shapes.ring(ctx, cx, cy, 9, 11, 0x50000000);
            Shapes.arc(ctx, cx, cy, 9, 11, part, part >= 1 ? 0xFFFFFFFF : 0xE0000000 | skin.edge());
            if (part >= 1) Shapes.ring(ctx, cx, cy, 12, 14 + 2 * MathHelper.sin(used * 0.8f), 0x90000000 | skin.glow(), skin.glow());
        } else if (s.riposte()) {
            Shapes.ring(ctx, cx, cy, 8, 10, 0xE0000000 | skin.core());
            ctx.drawText(client.textRenderer, "×2", Math.round(cx) + 14, Math.round(cy) - 4, 0xFF000000 | skin.core(), true);
        }
    }

    private static Net.Rift rift;
    private static final Identifier RIFT = ShadowSelf.id("textures/gui/rift.png");

    static void rift(Net.Rift r) {
        rift = r == null || r.wave() < 0 ? null : r;
    }

    /** Іде хвиля з розлому. */
    static boolean fighting() {
        return rift != null && rift.wave() > 0;
    }

    public static boolean hasRift() {
        return rift != null;
    }

    /** Угорі екрана - у який бік розлом і скільки до нього; під час бою це місце займає смуга хвилі. */
    private static void rift(DrawContext ctx, MinecraftClient client, TextRenderer font, float time, float delta) {
        if (rift.wave() > 0) return;
        double dx = rift.pos().getX() + 0.5 - client.player.getX(), dz = rift.pos().getZ() + 0.5 - client.player.getZ();
        if (dx * dx + dz * dz > 1.2e6) return; // сон чи картина: туди звідси не дійти
        float turn = MathHelper.wrapDegrees((float) Math.toDegrees(Math.atan2(-dx, dz)) - client.player.getYaw(delta)), side = MathHelper.clamp(turn / 70, -1, 1);
        int cx = ctx.getScaledWindowWidth() / 2, half = Math.min(110, ctx.getScaledWindowWidth() / 4), x = cx + Math.round(side * half), y = 12;
        float beat = 0.6f + 0.4f * MathHelper.sin(time * 0.15f);
        ctx.fill(cx - half, y + 7, cx + half, y + 8, 0x70207A64);
        ctx.fill(x - 10, y - 3, x + 10, y + 17, (int) (60 * beat) << 24 | 0x1FE0A8);
        RenderSystem.enableBlend();
        ctx.drawTexture(RIFT, x - 8, y - 1, 16, 16, 0, 0, 32, 32, 32, 32);
        Text far = Text.translatable("hud.shadowself.rift", Math.round(Math.sqrt(dx * dx + dz * dz)));
        ctx.drawText(font, far, x - font.getWidth(far) / 2, y + 19, 0xFF9CFFE4, true);
        if (Math.abs(side) >= 1) ctx.drawText(font, side < 0 ? "«" : "»", side < 0 ? x - 18 : x + 13, y + 3, 0xFF9CFFE4, true);
    }

    /** Назва комбо влітає, спалахує і тане. */
    private static void banner(DrawContext ctx, TextRenderer font, float t) {
        float in = Math.min(1, t / 5), out = Math.min(1, (46 - t) / 10), pop = 1 + 1.4f * (1 - in) * (1 - in);
        int alpha = MathHelper.clamp((int) (255 * in * out), 5, 255) << 24;
        int cx = ctx.getScaledWindowWidth() / 2, y = ctx.getScaledWindowHeight() / 4;
        Text name = Text.translatable("combo.shadowself." + banner.id());
        int half = Math.round((font.getWidth(name) + 34) * in);
        ctx.fillGradient(cx - half, y - 7, cx + half, y + 13, (int) (225 * in * out) << 24 | 0x1A0B2E, (int) (225 * in * out) << 24 | 0x0A0414);
        ctx.fill(cx - half, y - 8, cx + half, y - 7, alpha | 0xFFC04A);
        ctx.fill(cx - half, y + 13, cx + half, y + 14, alpha | 0xFFC04A);
        ctx.getMatrices().push();
        ctx.getMatrices().translate(cx, y + 3, 0);
        ctx.getMatrices().scale(1.6f * pop, 1.6f * pop, 1);
        ctx.drawText(font, name, -font.getWidth(name) / 2, -4, alpha | 0xFFE3A0, true);
        ctx.getMatrices().pop();
        Text note = Text.translatable(bannerFresh ? "hud.shadowself.combo_new" : "hud.shadowself.combo");
        ctx.drawText(font, note, cx - font.getWidth(note) / 2, y + 18, alpha | 0xC9A6FF, true);
    }

    /** Медитація: повіки опускаються, світ зникає в темряві, лишається подих і світлячки тіні. */
    private static void darkness(DrawContext ctx, float calm, float time, boolean first) {
        int w = ctx.getScaledWindowWidth(), h = ctx.getScaledWindowHeight();
        float breath = 0.5f + 0.5f * MathHelper.sin(time * 0.07f), deep = first ? 0.88f : 0.76f;
        int base = (int) (255 * calm * (deep - 0.05f * breath)) << 24 | 0x05020B;
        ctx.fill(0, 0, w, h, base);
        vignette(ctx, calm);
        float lids = MathHelper.sin(MathHelper.clamp(calm, 0, 1) * MathHelper.PI);
        int lid = Math.round(h * 0.52f * lids);
        if (first && lid > 1) { // кліпання на початку й наприкінці
            ctx.fill(0, 0, w, lid, 0xFF020106);
            ctx.fill(0, h - lid, w, h, 0xFF020106);
            ctx.fillGradient(0, lid, w, lid + 22, 0xFF020106, 0x00020106);
            ctx.fillGradient(0, h - lid - 22, w, h - lid, 0x00020106, 0xFF020106);
        }
        float show = MathHelper.clamp(calm * 2 - 1, 0, 1);
        if (show <= 0) return;
        for (int i = 0; i < 46; i++) { // світлячки пливуть угору
            float seed = i * 0.6180339f % 1, life = (time * (0.0022f + 0.0025f * seed) + i * 0.137f) % 1;
            float px = (i * 0.7548776f % 1) * w + 14 * MathHelper.sin(time * 0.02f + i), py = h * (1.05f - 1.1f * life);
            float bright = MathHelper.sin(life * MathHelper.PI) * (0.55f + 0.45f * MathHelper.sin(time * 0.11f + i * 2)) * show;
            int size = seed > 0.7f ? 2 : 1, a = MathHelper.clamp((int) (190 * bright), 0, 255);
            if (a > 8) {
                ctx.fill((int) px - 1, (int) py - 1, (int) px + size + 1, (int) py + size + 1, a / 4 << 24 | 0x7A3FE0);
                ctx.fill((int) px, (int) py, (int) px + size, (int) py + size, a << 24 | 0xD9B8FF);
            }
        }
        if (!first) return;
        // Коло подиху: розширюється на вдиху, стискається на видиху
        float r = 24 + 20 * breath;
        Shapes.ring(ctx, w / 2f, h / 2f, r - 1.2f, r, (int) (150 * show * (0.4f + 0.6f * breath)) << 24 | 0xB98CFF);
        Shapes.ring(ctx, w / 2f, h / 2f, r + 3, r + 14 + 12 * breath, (int) (46 * show) << 24 | 0x6A35B8, 0x006A35B8);
        Shapes.ring(ctx, w / 2f, h / 2f, 0, r * 0.9f, (int) (70 * show * breath) << 24 | 0x4A2285, 0x004A2285);
    }

    /** Краї екрана, забарвлені чужою миттю. */
    static void tint(DrawContext ctx, int color, float power) {
        int w = ctx.getScaledWindowWidth(), h = ctx.getScaledWindowHeight(), c = (int) (MathHelper.clamp(power, 0, 1) * 150) << 24 | color;
        ctx.fillGradient(0, 0, w, h / 4, c, color);
        ctx.fillGradient(0, h - h / 4, w, h, color, c);
        int strips = 14, side = w / 7;
        for (int i = 0; i < strips; i++) {
            float f = 1 - i / (float) strips;
            int a = (int) (MathHelper.clamp(power, 0, 1) * 120 * f * f) << 24 | color, x0 = side * i / strips, x1 = side * (i + 1) / strips;
            ctx.fill(x0, 0, x1, h, a);
            ctx.fill(w - x1, 0, w - x0, h, a);
        }
    }

    static void edges(DrawContext ctx, float power) {
        vignette(ctx, power);
    }

    /** Темні краї екрана, що дихають. */
    private static void vignette(DrawContext ctx, float power) {
        int w = ctx.getScaledWindowWidth(), h = ctx.getScaledWindowHeight(), color = (int) (power * 170) << 24 | 0x0C0518;
        ctx.fillGradient(0, 0, w, h / 3, color, 0x000C0518);
        ctx.fillGradient(0, h - h / 3, w, h, 0x000C0518, color);
        int strips = 18, side = w / 6;
        for (int i = 0; i < strips; i++) {
            int a = (int) (power * 150 * (1 - i / (float) strips)) << 24 | 0x0C0518, x0 = side * i / strips, x1 = side * (i + 1) / strips;
            ctx.fill(x0, 0, x1, h, a);
            ctx.fill(w - x1, 0, w - x0, h, a);
        }
    }
}
