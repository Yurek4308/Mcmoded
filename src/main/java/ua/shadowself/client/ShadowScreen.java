package ua.shadowself.client;

import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.BufferRenderer;
import net.minecraft.client.render.GameRenderer;
import net.minecraft.client.render.Tessellator;
import net.minecraft.client.render.VertexFormat;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.client.sound.PositionedSoundInstance;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.MutableText;
import net.minecraft.text.OrderedText;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import org.joml.Matrix4f;
import org.lwjgl.glfw.GLFW;
import ua.shadowself.Combo;
import ua.shadowself.Net;
import ua.shadowself.ShadowData;
import ua.shadowself.ShadowSelf;
import ua.shadowself.ShadowWeapon;
import ua.shadowself.Skill;

import java.util.ArrayList;
import java.util.List;

/** Колесо тіні з підписами та поясненнями і четверта вкладка: книга навичок. */
public class ShadowScreen extends Screen {
    private record Entry(String name, String tip, Identifier icon, String key, int level, int action, int flag, int cost) {
        boolean stays() {
            return action == Net.BIGGER || action == Net.SMALLER;
        }
    }

    private static final int CONTROL = -100;
    private static final String[] TABS = {"shadow", "body", "weapon", "skills", "moves", "combos", "path", "lore", "beasts", "options"};
    /** Ліворуч рухи, праворуч удари з цих положень. */
    private static final String[] MOVES = {"roll", "dash", "slide", "lie", "wall_run", "wall_jump", "tumble", "dodge", "hit_jump", "hit_fall", "hit_crouch", "hit_prone", "hit_run", "hit_roll", "hit_slide", "hit_dash"};
    private static final List<List<Entry>> ALL = new ArrayList<>();
    /** Меню памʼятає останню вкладку. */
    private static int tab = -1;

    static {
        ALL.add(List.of(
                ability("scout", 1, Net.SCOUT, 0, 15),
                ability("control", 1, CONTROL, 0, 0),
                ability("guard", ShadowData.LV_GUARD, Net.GUARD, 0, 20),
                ability("bind", ShadowData.LV_BIND, Net.BIND, 0, 15),
                ability("rebel", ShadowData.LV_REBEL, Net.REBEL, 0, 0),
                ability("recall", 1, Net.RECALL, 0, 0),
                ability("pocket", ShadowData.LV_POCKET, Net.POCKET, 0, 0),
                ability("steed", ShadowData.LV_STEED, Net.STEED, ShadowData.STEED, 20),
                ability("meditate", 1, Net.MEDITATE, ShadowData.MEDITATE, 0)));
        ALL.add(List.of(
                ability("form", ShadowData.LV_FORM, Net.FORM, ShadowData.FORM, 10),
                ability("bigger", ShadowData.LV_FORM, Net.BIGGER, 0, 0),
                ability("wings", ShadowData.LV_WINGS, Net.WINGS, ShadowData.WINGS, 10),
                ability("shield", ShadowData.LV_SHIELD, Net.SHIELD, ShadowData.SHIELD, 15),
                ability("armor", ShadowData.LV_ARMOR, Net.ARMOR, ShadowData.ARMOR, 15),
                ability("sight", ShadowData.LV_SIGHT, Net.SIGHT, ShadowData.SIGHT, 0),
                ability("swim", ShadowData.LV_SWIM, Net.SWIMMING, ShadowData.SWIM_READY, 0),
                ability("smaller", ShadowData.LV_FORM, Net.SMALLER, 0, 0)));
        List<Entry> weapons = new ArrayList<>();
        for (ShadowWeapon w : ShadowWeapon.values()) {
            weapons.add(new Entry("item.shadowself.shadow_" + w.id, "tooltip.shadowself." + w.id,
                    WeaponRenderer.icon(w, 0), "weapon", w.level, Net.WEAPON + w.ordinal(), 0, 8));
        }
        ALL.add(weapons);
    }

    private static Entry ability(String id, int level, int action, int flag, int cost) {
        return new Entry("menu.shadowself." + id, "menu.shadowself." + id + ".tip",
                ShadowSelf.id("textures/gui/" + id + ".png"), key(id), level, action, flag, cost);
    }

    /** Навички самої тіні живуть на кнопках панелі, решта має власні клавіші. */
    private static String key(String id) {
        return switch (id) {
            case "scout" -> "skill1";
            case "bind" -> "skill2";
            case "guard" -> "skill5";
            case "recall" -> "recall_all";
            case "swim", "rebel" -> "menu";
            case "sight" -> "voice"; // навприсядки
            default -> id;
        };
    }

    /** Набір, відкритий у книзі навичок. */
    private Skill.Set book = SkillBar.current();
    private int selected = -1;
    private float opening;
    private int cx, cy, inner, outer;

    public ShadowScreen() {
        super(Text.translatable("menu.shadowself.title"));
        if (tab < 0) tab = Guide.novice() ? 6 : 0; // новачок одразу бачить, куди йти
    }

    @Override
    protected void init() {
        outer = MathHelper.clamp((height - 88) / 2, 58, 110);
        inner = outer * 38 / 100;
        cx = width / 2;
        cy = 20 + (height - 34 - 20) / 2;
    }

    private List<Entry> entries() {
        return ALL.get(tab);
    }

    private Net.Sync state() {
        return client == null || client.player == null ? null : Net.CLIENT.get(client.player.getId());
    }

    /** Покоління зброї цього гравця: у меню вона така сама, як у руці. */
    private static int stage() {
        net.minecraft.client.MinecraftClient mc = net.minecraft.client.MinecraftClient.getInstance();
        Net.Sync s = mc.player == null ? null : Net.CLIENT.get(mc.player.getId());
        return s == null ? 0 : ShadowData.stage(s.level());
    }

    private static ShadowWeapon weapon(Entry e) {
        return e != null && e.action >= Net.WEAPON && e.action < Net.WEAPON + ShadowWeapon.values().length ? ShadowWeapon.values()[e.action - Net.WEAPON] : null;
    }

    private static int cores() {
        net.minecraft.client.MinecraftClient mc = net.minecraft.client.MinecraftClient.getInstance();
        return mc.player == null ? 0 : mc.player.getInventory().count(ua.shadowself.ModItems.CORE);
    }

    private int hovered(double mx, double my) {
        double dx = mx - cx, dy = my - cy, dist = Math.sqrt(dx * dx + dy * dy);
        if (dist < inner * 0.75 || dist > outer + 46) return -1;
        int n = entries().size();
        double a = Math.atan2(dy, dx) + Math.PI / 2 + Math.PI / n;
        return Math.floorMod((int) Math.floor(a / (2 * Math.PI / n)), n);
    }

    @Override
    public void mouseMoved(double mx, double my) {
        int h = tab >= 3 ? -1 : hovered(mx, my);
        if (h >= 0) selected = h;
    }

    @Override
    public void render(DrawContext ctx, int mouseX, int mouseY, float delta) {
        super.render(ctx, mouseX, mouseY, delta);
        ctx.fill(0, 0, width, height, 0x58060310);
        if (tab >= 3) {
            tabs(ctx, mouseX, mouseY);
            if (tab == 3) book(ctx, mouseX, mouseY);
            else if (tab == 4) moves(ctx, mouseX, mouseY);
            else if (tab == 5) combos(ctx, mouseX, mouseY);
            else if (tab == 8) Bestiary.page(ctx, width, height, mouseX, mouseY, client.player == null ? 0 : client.player.age + delta);
            else if (tab == 9) Options.page(ctx, width, height, mouseX, mouseY, client.player == null ? 0 : client.player.age + delta);
            else if (tab == 7) Chronicle.page(ctx, textRenderer, width, height, mouseX, mouseY, client.player == null ? 0 : client.player.age + delta);
            else Guide.page(ctx, textRenderer, width, height, mouseX, mouseY, state() == null ? 1 : state().level(), client.player == null ? 0 : client.player.age + delta);
            return;
        }
        opening = Math.min(1, opening + delta * 0.18f);
        float grow = 1 - (1 - opening) * (1 - opening);
        Net.Sync s = state();
        int level = s == null ? 1 : s.level(), flags = s == null ? 0 : s.flags();
        List<Entry> list = entries();
        int n = list.size();

        tabs(ctx, mouseX, mouseY);
        ctx.draw();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableCull();
        RenderSystem.setShader(GameRenderer::getPositionColorProgram);
        Matrix4f m = ctx.getMatrices().peek().getPositionMatrix();
        float step = MathHelper.TAU / n;
        for (int i = 0; i < n; i++) {
            Entry e = list.get(i);
            boolean open = level >= e.level, over = i == selected, active = e.flag != 0 && (flags & e.flag) != 0;
            float from = i * step - MathHelper.HALF_PI - step / 2 + 0.025f, to = from + step - 0.05f;
            float edge = (outer + (over ? 5 : 0)) * grow;
            int low = !open ? 0xB00C0A10 : active ? 0xE8492285 : over ? 0xE83A1D68 : 0xC8150B24;
            int high = !open ? 0xB0131018 : active ? 0xE86A35B8 : over ? 0xE8562C98 : 0xC8241440;
            ring(m, from, to, inner * grow, edge, low, high);
            ring(m, from, to, edge - 1.6f, edge, over || active ? 0xFFD0A8FF : 0xFF4A3170, over || active ? 0xFFD0A8FF : 0xFF4A3170);
        }
        // Середина: досвід до наступного рівня
        float hub = inner - 5;
        ring(m, 0, MathHelper.TAU, 0, hub * grow, 0xF0050309, 0xF0150B24);
        ring(m, 0, MathHelper.TAU, hub - 3, hub, 0xFF22163A, 0xFF22163A);
        float part = s == null || level >= ShadowData.MAX_LEVEL ? 1 : s.xp() / (float) ShadowData.xpNeeded(level);
        if (part > 0) ring(m, -MathHelper.HALF_PI, -MathHelper.HALF_PI + MathHelper.TAU * part, hub - 3, hub, 0xFFB070FF, 0xFFD0A8FF);
        RenderSystem.enableCull();

        ctx.getMatrices().push();
        ctx.getMatrices().translate(cx, cy - 10, 0);
        ctx.getMatrices().scale(1.6f, 1.6f, 1);
        ctx.drawCenteredTextWithShadow(textRenderer, String.valueOf(level), 0, 0, 0xF0E4FF);
        ctx.getMatrices().pop();
        ctx.drawCenteredTextWithShadow(textRenderer, level >= ShadowData.MAX_LEVEL ? "MAX" : Math.round(part * 100) + "%", cx, cy + 5, 0x9F86C4);

        for (int i = 0; i < n; i++) {
            Entry e = list.get(i);
            boolean open = level >= e.level, over = i == selected;
            float a = i * step - MathHelper.HALF_PI, mid = (inner + outer) / 2f * grow;
            int size = outer >= 88 ? 32 : 24;
            int x = Math.round(cx + MathHelper.cos(a) * mid), y = Math.round(cy + MathHelper.sin(a) * mid);
            RenderSystem.enableBlend();
            ctx.setShaderColor(1, 1, 1, open ? 1 : 0.28f);
            ShadowWeapon arm = weapon(e);
            ctx.drawTexture(arm != null ? WeaponRenderer.icon(arm, ShadowData.stage(level)) : e.icon, x - size / 2, y - size / 2, size, size, 0, 0, 32, 32, 32, 32);
            ctx.setShaderColor(1, 1, 1, 1);
            if (arm != null && open) { // ранги пробудження під зброєю
                int rank = s == null ? 0 : ShadowData.rank(s.awakened(), arm), glow = 0xFF000000 | Forge.skin(ShadowData.stage(level)).edge();
                for (int r = 0; r < ShadowData.MAX_RANK; r++) {
                    int px = x - 9 + r * 7, py = y + size / 2;
                    ctx.fill(px, py, px + 5, py + 4, 0xFF05030A);
                    ctx.fill(px + 1, py + 1, px + 4, py + 3, r < rank ? glow : 0xFF3A2C52);
                }
            }
            // Підпис ззовні колеса: видно всі назви одразу
            MutableText label = Text.translatable(e.name);
            int color = !open ? 0x9489AC : over ? 0xFFFFFF : 0xCDBBE8;
            int w = textRenderer.getWidth(label);
            float side = MathHelper.cos(a);
            int lx = Math.round(cx + side * (outer + 12)), ly = Math.round(cy + MathHelper.sin(a) * (outer + 9)) - 4;
            lx = side > 0.2f ? lx : side < -0.2f ? lx - w : lx - w / 2;
            if (opening >= 1) {
                ctx.drawTextWithShadow(textRenderer, label, lx, ly, color);
                if (!open) {
                    Text need = Text.translatable("menu.shadowself.from_level", e.level);
                    int nw = textRenderer.getWidth(need);
                    ctx.drawTextWithShadow(textRenderer, need, side > 0.2f ? lx : side < -0.2f ? lx + w - nw : cx - nw / 2, ly + (MathHelper.sin(a) < -0.9f ? -10 : 10), 0xD08A9A);
                }
            }
        }
        help(ctx, s, level, selected >= 0 && selected < n ? list.get(selected) : null);
    }

    private void tabs(DrawContext ctx, int mouseX, int mouseY) {
        for (int i = 0; i < TABS.length; i++) {
            int x = tabX(i), half = (int) (tabStep() / 2) - 1;
            boolean on = i == tab, over = mouseY >= 3 && mouseY < 19 && Math.abs(mouseX - x) < half;
            ctx.fill(x - half, 3, x + half, 19, on ? 0xE0341A5C : over ? 0xC0241440 : 0x90100818);
            ctx.fill(x - half, 18, x + half, 19, on ? 0xFFB98CFF : 0xFF3A2358);
            ctx.drawCenteredTextWithShadow(textRenderer, Text.translatable("menu.shadowself.tab." + TABS[i]), x, 7, on ? 0xFFFFFF : 0xA596BC);
            if (i == 7 && !on && Chronicle.unread() > 0) Shapes.ring(ctx, x + half - 4, 7, 0, 2.6f, 0xFFFFE3A0, 0xFFFFC04A);
        }
    }

    // ---- Книга навичок: ліворуч набори, праворуч пʼять кнопок обраного ----

    private static Identifier setIcon(Skill.Set set) {
        return switch (set) {
            case SHADOW -> ShadowSelf.id("textures/gui/guard.png");
            case BOSSES -> ShadowSelf.id("textures/gui/skill/abyss.png");
            case BEAST -> ShadowSelf.id("textures/gui/mask.png");
            case FORM, ARMOR, WINGS, CONTROL, PACK, STEED, TRICKS, OWN -> ShadowSelf.id("textures/gui/" + set.name().toLowerCase(java.util.Locale.ROOT) + ".png");
            default -> WeaponRenderer.icon(ShadowWeapon.valueOf(set.name()), stage());
        };
    }

    /** Над якою навичкою книги миша: 0-4 або -1. */
    private int bookRow(double mx, double my) {
        int size = bookStep(), x = bookLeft() + size * 2 + 8, right = Math.min(width - 4, x + 400 - size * 2 - 8), step = (height - 58) / 5, i = (int) Math.floor((my - 24) / step);
        return mx < x || mx > right || i < 0 || i > 4 ? -1 : i;
    }

    private double lastX, lastY;

    private int bookLeft() {
        return Math.max(4, width / 2 - 200);
    }

    private int bookStep() {
        return MathHelper.clamp((height - 58) / ((Skill.Set.values().length + 1) / 2), 18, 32);
    }

    private int bookAt(double mx, double my) {
        int size = bookStep(), col = (int) Math.floor((mx - bookLeft()) / size), row = (int) Math.floor((my - 24) / size);
        return col < 0 || col > 1 || row < 0 || row * 2 + col >= Skill.Set.values().length ? -1 : row * 2 + col;
    }

    private void book(DrawContext ctx, int mouseX, int mouseY) {
        Net.Sync s = state();
        int level = s == null ? 1 : s.level(), size = bookStep(), left = bookLeft();
        Skill.Set[] sets = Skill.Set.values();
        int over = bookAt(mouseX, mouseY), row0 = bookRow(mouseX, mouseY);
        lastX = mouseX;
        lastY = mouseY;
        for (int i = 0; i < sets.length; i++) {
            int x = left + i % 2 * size, y = 24 + i / 2 * size;
            boolean on = sets[i] == book, live = sets[i] == SkillBar.current();
            ctx.fill(x + 1, y + 1, x + size - 1, y + size - 1, on ? 0xFFB98CFF : live ? 0xFF7A52B8 : 0xFF35214F);
            ctx.fill(x + 2, y + 2, x + size - 2, y + size - 2, on ? 0xFF3A1D68 : i == over ? 0xFF2A1748 : 0xF0140A22);
            int in = size >= 32 ? 24 : size >= 24 ? 18 : 16, pad = (size - in) / 2;
            RenderSystem.enableBlend();
            ctx.drawTexture(setIcon(sets[i]), x + pad, y + pad, in, in, 0, 0, 32, 32, 32, 32);
        }
        int x = left + size * 2 + 8, right = Math.min(width - 4, x + 400 - size * 2 - 8), step = (height - 58) / 5;
        ctx.getMatrices().push();
        for (int i = 0; i < 5; i++) {
            Skill k = book.skills[i];
            int y = 24 + i * step;
            boolean open = SkillBar.open(k, level);
            ctx.fill(x, y + 1, right, y + step - 1, i == row0 ? 0xD81E1136 : 0xC80B0614);
            int in = Math.min(24, step - 6), iy = y + (step - in) / 2;
            RenderSystem.enableBlend();
            ctx.setShaderColor(1, 1, 1, open ? 1 : 0.3f);
            ctx.drawTexture(SkillBar.icon(k), x + 4, iy, in, in, 0, 0, 32, 32, 32, 32);
            ctx.setShaderColor(1, 1, 1, 1);
            int tx = x + in + 10;
            MutableText name = Text.literal("[").append(SkillBar.key(i)).append("] ").withColor(0xB98CFF)
                    .append(Text.translatable("skill.shadowself." + k.id()).formatted(open ? Formatting.WHITE : Formatting.GRAY));
            ctx.drawText(textRenderer, name, tx, y + 4, 0xFFFFFFFF, true);
            Text info = open ? Text.translatable("menu.shadowself.numbers", Math.round(k.cost * (1 - level * 0.012f)), String.format(java.util.Locale.ROOT, "%.1f", k.cooldown * (1 - level * 0.007f) / 20))
                    : k.trophy() != null ? Text.translatable("menu.shadowself.trophy") : Text.translatable("menu.shadowself.from_level", k.level);
            ctx.drawText(textRenderer, info, right - 4 - textRenderer.getWidth(info), y + 4, open ? 0xFF8E7AB0 : 0xFFD08A9A, true);
            int mine = Own.slot(k), rank = Knack.rank(k), room = right - tx - 4;
            if (mine >= 0 && book != Skill.Set.OWN) { // уже у своєму наборі
                String at = SkillBar.key(mine).getString();
                ctx.fill(x + 2, iy + in - 7, x + 4 + textRenderer.getWidth(at), iy + in + 2, 0xE0341A5C);
                ctx.drawText(textRenderer, at, x + 3, iy + in - 6, 0xFFFFE3A0, false);
            }
            if (open && rank >= 0) {
                Knack.pips(ctx, k, right - 49, y + 16, 45);
                if (Knack.points(k) > 0) room -= 52;
            }
            int row = y + 15;
            Text tip = k == Skill.ABSORB && s != null && s.charges() > 0
                    ? Text.translatable("menu.shadowself.absorbed", Text.translatable("absorbed.shadowself." + s.absorbed().toLowerCase(java.util.Locale.ROOT)), s.charges())
                    : Text.translatable("skill.shadowself." + k.id() + ".tip");
            for (OrderedText line : textRenderer.wrapLines(tip, room)) {
                if (row + 8 > y + step) break;
                ctx.drawText(textRenderer, line, tx, row, 0xFFBCA9D8, true);
                row += 9;
            }
            Skill under = k.under();
            if (under == null) continue;
            Text other = Text.translatable("menu.shadowself.under", Text.keybind("key.sneak"), Text.translatable("skill.shadowself." + under.id()), Text.translatable("skill.shadowself." + under.id() + ".tip"));
            if (level < under.level) other = Text.translatable("menu.shadowself.under.locked", Text.translatable("skill.shadowself." + under.id()), under.level);
            int rows = Math.max(0, (y + step - row + 1) / 9), wide = right - tx - 4;
            if (rows > 0 && textRenderer.wrapLines(other, wide).size() > rows) other = Text.literal(textRenderer.trimToWidth(other.getString(), wide * rows - 14 * rows) + "…"); // не вміщається: обірвати чесно, а не посеред думки
            for (OrderedText line : textRenderer.wrapLines(other, wide)) {
                if (row + 8 > y + step) break;
                ctx.drawText(textRenderer, line, tx, row, level >= under.level ? 0xFFFFE0A0 : 0xFF8A7AA0, true);
                row += 9;
            }
        }
        ctx.getMatrices().pop();
        int y = height - 33;
        ctx.fill(left, y, right, height, 0xD80B0614);
        ctx.fill(left, y, right, y + 1, 0xFF4A3170);
        if (row0 >= 0) { // що навичка вже вміє й що вміти буде
            Skill k = book.skills[row0];
            int rank = Knack.rank(k);
            Text grows = rank < 0 ? Text.translatable("menu.shadowself.knack.none") : rank >= ua.shadowself.Mastery.TOP ? Text.translatable("menu.shadowself.knack.top", Knack.points(k))
                    : Text.translatable("menu.shadowself.knack", Knack.points(k), ua.shadowself.Mastery.STEPS[rank], Knack.gift(k, rank + 1));
            net.minecraft.text.MutableText has = Text.empty();
            for (int i = 1; i <= Math.min(3, rank); i++) has.append(i == 1 ? "" : ", ").append(Knack.gift(k, i));
            ctx.drawCenteredTextWithShadow(textRenderer, textRenderer.trimToWidth(grows.getString(), right - left - 8), (left + right) / 2, y + 6, 0xFFE3A0);
            net.minecraft.text.MutableText put = Text.translatable("menu.shadowself.own.put", SkillBar.key(0), SkillBar.key(1), SkillBar.key(2), SkillBar.key(3), SkillBar.key(4));
            ctx.drawCenteredTextWithShadow(textRenderer, textRenderer.trimToWidth((rank > 0 && (client.player.age / 50) % 2 == 0 ? has : Own.fits(k) ? put : has).getString(), right - left - 8), (left + right) / 2, y + 19, 0xA58ED0);
            return;
        }
        String id = book.name().toLowerCase(java.util.Locale.ROOT);
        ctx.drawCenteredTextWithShadow(textRenderer, Text.translatable("set.shadowself." + id), (left + right) / 2, y + 6, 0xF0E4FF);
        ctx.drawCenteredTextWithShadow(textRenderer, Text.translatable("menu.shadowself.how." + (book.weapon() ? "weapon" : id)), (left + right) / 2, y + 19, 0xA58ED0);
    }

    private void moves(DrawContext ctx, int mouseX, int mouseY) {
        int rows = MOVES.length / 2, wide = Math.min(204, width / 2 - 6), left = width / 2 - wide - 2, step = MathHelper.clamp((height - 74) / rows, 18, 25);
        Object[] keys = {Text.keybind("key.shadowself.dodge"), Text.keybind("key.sneak"), Text.keybind("key.jump"), Text.keybind("key.attack")};
        int over = -1;
        for (int side = 0; side < 2; side++) ctx.drawCenteredTextWithShadow(textRenderer, Text.translatable("menu.shadowself.moves." + (side == 0 ? "body" : "hits")), left + side * (wide + 4) + wide / 2, 25, 0xB98CFF);
        for (int i = 0; i < MOVES.length; i++) {
            int x = left + i / rows * (wide + 4), y = 37 + i % rows * step;
            boolean hot = mouseX >= x && mouseX < x + wide && mouseY >= y && mouseY < y + step;
            if (hot) over = i;
            ctx.fill(x, y, x + wide, y + step - 1, hot ? 0xE02A1748 : 0xC80B0614);
            ctx.fill(x, y, x + 1, y + step - 1, i < rows ? 0xFF8F62DC : 0xFFFFC04A);
            Text name = Text.translatable("move.shadowself." + MOVES[i]);
            Text how = Text.translatable("move.shadowself." + MOVES[i] + ".keys", keys);
            ctx.drawText(textRenderer, name, x + 6, y + step / 2 - 9, hot ? 0xFFFFFFFF : 0xFFE4D6FF, true);
            // Довга назва клавіші не має вилазити на сусідній стовпчик
            float fits = Math.min(1, (wide - 10f) / Math.max(1, textRenderer.getWidth(how)));
            ctx.getMatrices().push();
            ctx.getMatrices().translate(x + 6, y + step / 2f, 0);
            ctx.getMatrices().scale(fits, fits, 1);
            ctx.drawText(textRenderer, how, 0, 0, 0xFF9C86C6, true);
            ctx.getMatrices().pop();
        }
        int y = height - 33, right = width / 2 + wide + 2;
        ctx.fill(left, y, right, height, 0xD80B0614);
        ctx.fill(left, y, right, y + 1, 0xFF4A3170);
        List<net.minecraft.text.OrderedText> lines = textRenderer.wrapLines(Text.translatable(over < 0 ? "menu.shadowself.moves.how" : "move.shadowself." + MOVES[over] + ".tip", keys), right - left - 12);
        for (int i = 0; i < Math.min(2, lines.size()); i++) ctx.drawCenteredTextWithShadow(textRenderer, lines.get(i), width / 2, y + (lines.size() == 1 ? 12 : 6 + i * 13), over < 0 ? 0xA58ED0 : 0xF0E4FF);
    }

    /** Список звʼязок: відкриті з назвами, решта - загадками з підказкою першої навички. */
    private void combos(DrawContext ctx, int mouseX, int mouseY) {
        Net.Sync s = state();
        int known = s == null ? 0 : s.combos(), all = Combo.values().length, rows = (all + 1) / 2;
        int wide = Math.min(204, width / 2 - 6), left = width / 2 - wide - 2, step = MathHelper.clamp((height - 58) / rows, 15, 22);
        Combo over = null;
        for (int i = 0; i < all; i++) {
            Combo c = Combo.values()[i];
            boolean open = (known >> i & 1) != 0;
            int x = left + i / rows * (wide + 4), y = 23 + i % rows * step;
            boolean hot = mouseX >= x && mouseX < x + wide && mouseY >= y && mouseY < y + step;
            if (hot) over = c;
            ctx.fill(x, y, x + wide, y + step - 1, hot ? 0xE02A1748 : 0xC80B0614);
            ctx.fill(x, y, x + 1, y + step - 1, open ? 0xFFFFC04A : 0xFF35214F);
            int in = step - 3;
            RenderSystem.enableBlend();
            ctx.drawTexture(SkillBar.icon(c.first), x + 4, y + 1, in, in, 0, 0, 32, 32, 32, 32);
            ctx.drawText(textRenderer, "+", x + 7 + in, y + step / 2 - 4, 0xFF8E7AB0, true);
            if (open) ctx.drawTexture(SkillBar.icon(c.second), x + 15 + in, y + 1, in, in, 0, 0, 32, 32, 32, 32);
            else ctx.drawText(textRenderer, "?", x + 15 + in + in / 2 - 3, y + step / 2 - 4, 0xFF6E6480, true);
            Text name = open ? Text.translatable("combo.shadowself." + c.id()) : Text.literal("???");
            ctx.drawText(textRenderer, name, x + 22 + in * 2, y + step / 2 - 4, open ? 0xFFFFE3A0 : 0xFF7D7392, true);
        }
        int y = height - 33, right = width / 2 + wide + 2;
        ctx.fill(left, y, right, height, 0xD80B0614);
        ctx.fill(left, y, right, y + 1, 0xFF4A3170);
        int cx = width / 2;
        if (over == null) {
            ctx.drawCenteredTextWithShadow(textRenderer, Text.translatable("menu.shadowself.combos", Integer.bitCount(known), all), cx, y + 6, 0xF0E4FF);
            ctx.drawCenteredTextWithShadow(textRenderer, Text.translatable("menu.shadowself.combos.how"), cx, y + 19, 0xA58ED0);
            return;
        }
        boolean open = (known >> over.ordinal() & 1) != 0;
        MutableText recipe = Text.translatable("skill.shadowself." + over.first.id()).append(" + ")
                .append(open ? over == Combo.AMBUSH ? Text.translatable("menu.shadowself.combos.any") : Text.translatable("skill.shadowself." + over.second.id()) : Text.literal("?"));
        ctx.drawCenteredTextWithShadow(textRenderer, recipe, cx, y + 6, 0xFFE3A0);
        ctx.drawCenteredTextWithShadow(textRenderer, Text.translatable(open ? "menu.shadowself.combos.bonus" : "menu.shadowself.combos.hint"), cx, y + 19, 0xA58ED0);
    }

    private void help(DrawContext ctx, Net.Sync s, int level, Entry e) {
        int y = height - 33, half = Math.min(170, width / 2 - 8);
        ctx.fill(cx - half, y, cx + half, height, 0xD80B0614);
        ctx.fill(cx - half, y, cx + half, y + 1, 0xFF4A3170);
        if (e == null) {
            ctx.drawCenteredTextWithShadow(textRenderer, Text.translatable("menu.shadowself.hint"), cx, y + 6, 0xB9A9D2);
            ctx.drawCenteredTextWithShadow(textRenderer, next(level), cx, y + 19, 0xA58ED0);
            return;
        }
        int row = y + 3;
        MutableText tip = Text.translatable(e.tip);
        ShadowWeapon arm = weapon(e);
        if (arm != null) tip = Text.translatable("hud.shadowself.rmb").append(": ").append(Text.translatable("special.shadowself." + arm.id));
        for (OrderedText line : textRenderer.wrapLines(tip, half * 2 - 12)) {
            if (row > y + 13) break;
            ctx.drawText(textRenderer, line, cx - textRenderer.getWidth(line) / 2, row, 0xFFE6D6FF, true);
            row += 10;
        }
        MutableText info = Text.empty();
        if (arm != null && level >= e.level && s != null) {
            int rank = ShadowData.rank(s.awakened(), arm);
            info.append(rank >= ShadowData.MAX_RANK ? Text.translatable("menu.shadowself.awake_max") : Text.translatable("menu.shadowself.awaken", rank + 1, ShadowData.coresFor(rank), cores())
                    .withColor(cores() >= ShadowData.coresFor(rank) ? ShadowSelf.TEAL : 0xA596BC));
        } else if (level < e.level) {
            info.append(Text.translatable("menu.shadowself.opens", e.level).formatted(Formatting.RED));
        } else {
            info.append(Text.translatable("menu.shadowself.key", Text.keybind("key.shadowself." + e.key)));
            if (e.cost > 0 && level < ShadowData.MAX_LEVEL) info.append("   ").append(Text.translatable("menu.shadowself.cost", Math.round(e.cost * (1 - level * 0.012f))));
            if (e.stays() && s != null) info.append("   ").append(Text.translatable("msg.shadowself.size", Math.round(s.size() * 100)));
        }
        ctx.drawCenteredTextWithShadow(textRenderer, info, cx, y + 23, 0xB09AD6);
    }

    /** Що відкриється далі: щоб було видно, куди розвиватися. */
    private static Text next(int level) {
        Entry best = null;
        for (List<Entry> list : ALL) for (Entry e : list) if (e.level > level && (best == null || e.level < best.level)) best = e;
        return best == null ? Text.translatable("menu.shadowself.all_open") : Text.translatable("menu.shadowself.next", best.level, Text.translatable(best.name));
    }

    private int tabX(int i) {
        return Math.round(width / 2f + (i - (TABS.length - 1) / 2f) * tabStep());
    }

    private float tabStep() {
        return Math.min(71, (width - 4f) / TABS.length);
    }

    private void ring(Matrix4f m, float from, float to, float r0, float r1, int low, int high) {
        int n = Math.max(2, (int) ((to - from) * 14));
        BufferBuilder buf = Tessellator.getInstance().begin(VertexFormat.DrawMode.TRIANGLE_STRIP, VertexFormats.POSITION_COLOR);
        for (int i = 0; i <= n; i++) {
            float a = MathHelper.lerp(i / (float) n, from, to), c = MathHelper.cos(a), q = MathHelper.sin(a);
            buf.vertex(m, cx + c * r1, cy + q * r1, 0).color(high);
            buf.vertex(m, cx + c * r0, cy + q * r0, 0).color(low);
        }
        BufferRenderer.drawWithGlobalProgram(buf.end());
    }

    // ---- Керування ----

    /** Одразу на цю вкладку. */
    public void open(int i) {
        tab(i);
    }

    private void tab(int i) {
        tab = Math.floorMod(i, TABS.length);
        book = SkillBar.current();
        selected = -1;
        opening = 0.4f;
        click();
    }

    private void click() {
        client.getSoundManager().play(PositionedSoundInstance.master(SoundEvents.UI_BUTTON_CLICK, 0.7f));
    }

    private void choose(int i) {
        if (i < 0 || i >= entries().size()) return;
        Entry e = entries().get(i);
        Net.Sync s = state();
        click();
        if (s == null || s.level() < e.level) return;
        if (!e.stays()) close();
        if (e.action == CONTROL) ShadowSelfClient.toggleControl(client, client.player);
        else ShadowSelfClient.send(e.action);
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (my >= 3 && my < 19) {
            for (int i = 0; i < TABS.length; i++) {
                if (Math.abs(mx - tabX(i)) < tabStep() / 2 - 1) {
                    tab(i);
                    return true;
                }
            }
        }
        if (tab == 3) {
            int i = bookAt(mx, my);
            if (i >= 0) {
                book = Skill.Set.values()[i];
                click();
            }
            return true;
        }
        if (tab == 7 && Chronicle.click(mx, my, width, height)) click();
        if (tab == 8 && Bestiary.click(mx, my, width, height)) click();
        if (tab == 9 && Options.click(mx, my, width, height)) click();
        if (tab == 6 && Guide.click(textRenderer, mx, my, width, height)) click();
        if (tab >= 4) return true;
        int h = hovered(mx, my);
        if (h < 0) return super.mouseClicked(mx, my, button);
        ShadowWeapon arm = weapon(entries().get(h));
        if (button == 1 && arm != null) { // права кнопка пробуджує зброю ядрами
            click();
            ShadowSelfClient.send(Net.AWAKEN + arm.ordinal());
            return true;
        }
        choose(h);
        return true;
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double dx, double dy) {
        if (tab == 7 && my > 20 && Chronicle.wheel(mx, dy, width)) return true;
        tab(tab + (dy < 0 ? 1 : -1));
        return true;
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if (ShadowSelfClient.isMenuKey(key, scan)) {
            close();
            return true;
        }
        if (tab == 3) {
            int slot = SkillBar.slot(key, scan), row = bookRow(lastX, lastY);
            if (slot >= 0 && row >= 0 && Own.fits(book.skills[row])) {
                Own.put(slot, book.skills[row]);
                click();
                return true;
            }
        }
        if (tab == 3 && (key == GLFW.GLFW_KEY_DOWN || key == GLFW.GLFW_KEY_RIGHT || key == GLFW.GLFW_KEY_UP || key == GLFW.GLFW_KEY_LEFT)) {
            int move = key == GLFW.GLFW_KEY_DOWN ? 2 : key == GLFW.GLFW_KEY_RIGHT ? 1 : key == GLFW.GLFW_KEY_UP ? -2 : -1;
            book = Skill.Set.values()[Math.floorMod(book.ordinal() + move, Skill.Set.values().length)];
            return true;
        }
        if (tab == 7 && Chronicle.key(key) || tab == 8 && Bestiary.key(key)) return true;
        int n = tab >= 3 ? 0 : entries().size();
        switch (key) {
            case GLFW.GLFW_KEY_1, GLFW.GLFW_KEY_2, GLFW.GLFW_KEY_3, GLFW.GLFW_KEY_4, GLFW.GLFW_KEY_5, GLFW.GLFW_KEY_6, GLFW.GLFW_KEY_7, GLFW.GLFW_KEY_8, GLFW.GLFW_KEY_9 -> tab(key - GLFW.GLFW_KEY_1);
            case GLFW.GLFW_KEY_0 -> tab(TABS.length - 1);
            case GLFW.GLFW_KEY_TAB -> tab(tab + 1);
            case GLFW.GLFW_KEY_RIGHT, GLFW.GLFW_KEY_DOWN -> selected = n == 0 ? -1 : Math.floorMod(selected + 1, n);
            case GLFW.GLFW_KEY_LEFT, GLFW.GLFW_KEY_UP -> selected = n == 0 ? -1 : Math.floorMod(Math.max(selected, 0) - 1, n);
            case GLFW.GLFW_KEY_ENTER, GLFW.GLFW_KEY_SPACE -> {
                if (tab < 3) choose(selected);
            }
            default -> {
                return super.keyPressed(key, scan, mods);
            }
        }
        return true;
    }

    @Override
    public boolean shouldPause() {
        return false;
    }
}
