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
import ua.shadowself.Net;
import ua.shadowself.ShadowData;
import ua.shadowself.ShadowSelf;
import ua.shadowself.ShadowWeapon;

import java.util.ArrayList;
import java.util.List;

/** Колесо тіні: три вкладки, навколо іконки з підписами, унизу пояснення й клавіша. */
public class ShadowScreen extends Screen {
    private record Entry(String name, String tip, Identifier icon, String key, int level, int action, int flag, int cost) {
        boolean stays() {
            return action == Net.BIGGER || action == Net.SMALLER;
        }
    }

    private static final int CONTROL = -100;
    private static final String[] TABS = {"shadow", "body", "weapon"};
    private static final List<List<Entry>> ALL = new ArrayList<>();
    /** Меню памʼятає останню вкладку. */
    private static int tab;

    static {
        ALL.add(List.of(
                ability("scout", 1, Net.SCOUT, 0, 15),
                ability("control", 1, CONTROL, 0, 0),
                ability("guard", ShadowData.LV_GUARD, Net.GUARD, 0, 20),
                ability("recall", 1, Net.RECALL, 0, 0),
                ability("bind", ShadowData.LV_BIND, Net.BIND, 0, 15),
                ability("meditate", 1, Net.MEDITATE, ShadowData.MEDITATE, 0)));
        ALL.add(List.of(
                ability("form", ShadowData.LV_FORM, Net.FORM, ShadowData.FORM, 10),
                ability("bigger", ShadowData.LV_FORM, Net.BIGGER, 0, 0),
                ability("wings", ShadowData.LV_WINGS, Net.WINGS, ShadowData.WINGS, 10),
                ability("shield", ShadowData.LV_SHIELD, Net.SHIELD, ShadowData.SHIELD, 15),
                ability("armor", ShadowData.LV_ARMOR, Net.ARMOR, ShadowData.ARMOR, 15),
                ability("swim", ShadowData.LV_SWIM, Net.SWIMMING, ShadowData.SWIM_READY, 0),
                ability("smaller", ShadowData.LV_FORM, Net.SMALLER, 0, 0)));
        List<Entry> weapons = new ArrayList<>();
        for (ShadowWeapon w : ShadowWeapon.values()) {
            weapons.add(new Entry("item.shadowself.shadow_" + w.id, "tooltip.shadowself." + w.id,
                    ShadowSelf.id("textures/item/shadow_" + w.id + ".png"), "weapon", w.level, Net.WEAPON + w.ordinal(), 0, 8));
        }
        ALL.add(weapons);
    }

    private static Entry ability(String id, int level, int action, int flag, int cost) {
        return new Entry("menu.shadowself." + id, "menu.shadowself." + id + ".tip",
                ShadowSelf.id("textures/gui/" + id + ".png"), id, level, action, flag, cost);
    }

    private int selected = -1;
    private float opening;
    private int cx, cy, inner, outer;

    public ShadowScreen() {
        super(Text.translatable("menu.shadowself.title"));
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

    private int hovered(double mx, double my) {
        double dx = mx - cx, dy = my - cy, dist = Math.sqrt(dx * dx + dy * dy);
        if (dist < inner * 0.75 || dist > outer + 46) return -1;
        int n = entries().size();
        double a = Math.atan2(dy, dx) + Math.PI / 2 + Math.PI / n;
        return Math.floorMod((int) Math.floor(a / (2 * Math.PI / n)), n);
    }

    @Override
    public void mouseMoved(double mx, double my) {
        int h = hovered(mx, my);
        if (h >= 0) selected = h;
    }

    @Override
    public void render(DrawContext ctx, int mouseX, int mouseY, float delta) {
        super.render(ctx, mouseX, mouseY, delta);
        ctx.fill(0, 0, width, height, 0x58060310);
        opening = Math.min(1, opening + delta * 0.18f);
        float grow = 1 - (1 - opening) * (1 - opening);
        Net.Sync s = state();
        int level = s == null ? 1 : s.level(), flags = s == null ? 0 : s.flags();
        List<Entry> list = entries();
        int n = list.size();

        // Вкладки
        for (int i = 0; i < 3; i++) {
            int x = tabX(i);
            boolean on = i == tab, over = mouseY >= 3 && mouseY < 19 && Math.abs(mouseX - x) < 42;
            ctx.fill(x - 42, 3, x + 42, 19, on ? 0xE0341A5C : over ? 0xC0241440 : 0x90100818);
            ctx.fill(x - 42, 18, x + 42, 19, on ? 0xFFB98CFF : 0xFF3A2358);
            ctx.drawCenteredTextWithShadow(textRenderer, Text.translatable("menu.shadowself.tab." + TABS[i]), x, 7, on ? 0xFFFFFF : 0xA596BC);
        }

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
            ctx.drawTexture(e.icon, x - size / 2, y - size / 2, size, size, 0, 0, 32, 32, 32, 32);
            ctx.setShaderColor(1, 1, 1, 1);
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
        for (OrderedText line : textRenderer.wrapLines(Text.translatable(e.tip), half * 2 - 12)) {
            if (row > y + 13) break;
            ctx.drawText(textRenderer, line, cx - textRenderer.getWidth(line) / 2, row, 0xFFE6D6FF, true);
            row += 10;
        }
        MutableText info = Text.empty();
        if (level < e.level) {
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
        return width / 2 + (i - 1) * 88;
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

    private void tab(int i) {
        tab = Math.floorMod(i, 3);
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
            for (int i = 0; i < 3; i++) {
                if (Math.abs(mx - tabX(i)) < 42) {
                    tab(i);
                    return true;
                }
            }
        }
        int h = hovered(mx, my);
        if (h < 0) return super.mouseClicked(mx, my, button);
        choose(h);
        return true;
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double dx, double dy) {
        tab(tab + (dy < 0 ? 1 : -1));
        return true;
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if (ShadowSelfClient.isMenuKey(key, scan)) {
            close();
            return true;
        }
        int n = entries().size();
        switch (key) {
            case GLFW.GLFW_KEY_1, GLFW.GLFW_KEY_2, GLFW.GLFW_KEY_3 -> tab(key - GLFW.GLFW_KEY_1);
            case GLFW.GLFW_KEY_TAB -> tab(tab + 1);
            case GLFW.GLFW_KEY_RIGHT, GLFW.GLFW_KEY_DOWN -> selected = Math.floorMod(selected + 1, n);
            case GLFW.GLFW_KEY_LEFT, GLFW.GLFW_KEY_UP -> selected = Math.floorMod(Math.max(selected, 0) - 1, n);
            case GLFW.GLFW_KEY_ENTER, GLFW.GLFW_KEY_SPACE -> choose(selected);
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
