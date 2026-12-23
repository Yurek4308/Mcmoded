package ua.shadowself.client;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.tooltip.Tooltip;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.text.MutableText;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import ua.shadowself.Net;
import ua.shadowself.ShadowData;
import ua.shadowself.ShadowWeapon;

/** Меню тіні: усі форми та здібності. */
public class ShadowScreen extends Screen {
    private static final int W = 104, H = 20, GAP = 4;

    public ShadowScreen() {
        super(Text.translatable("menu.shadowself.title"));
    }

    @Override
    protected void init() {
        int left = width / 2 - (W * 3 + GAP * 2) / 2, top = Math.max(26, height / 2 - 98);
        // Стовпчик 1: тінь
        add(left, top, 0, "scout", 1, Net.SCOUT, 0);
        ButtonWidget control = ButtonWidget.builder(Text.translatable("menu.shadowself.control"), b -> {
            close();
            if (client != null && client.player != null) ShadowSelfClient.toggleControl(client, client.player);
        }).dimensions(left, top + (H + GAP), W, H).tooltip(Tooltip.of(Text.translatable("menu.shadowself.control.tip"))).build();
        addDrawableChild(control);
        add(left, top, 2, "guard", ShadowData.LV_GUARD, Net.GUARD, 0);
        add(left, top, 3, "recall", 1, Net.RECALL, 0);
        add(left, top, 4, "bind", ShadowData.LV_BIND, Net.BIND, 0);
        add(left, top, 5, "meditate", 1, Net.MEDITATE, ShadowData.MEDITATE);

        // Стовпчик 2: форми
        int mid = left + W + GAP;
        add(mid, top, 0, "form", ShadowData.LV_FORM, Net.FORM, ShadowData.FORM);
        add(mid, top, 1, "bigger", ShadowData.LV_FORM, Net.BIGGER, 0);
        add(mid, top, 2, "smaller", ShadowData.LV_FORM, Net.SMALLER, 0);
        add(mid, top, 3, "armor", ShadowData.LV_ARMOR, Net.ARMOR, ShadowData.ARMOR);
        add(mid, top, 4, "wings", ShadowData.LV_WINGS, Net.WINGS, ShadowData.WINGS);
        add(mid, top, 5, "shield", ShadowData.LV_SHIELD, Net.SHIELD, ShadowData.SHIELD);

        // Стовпчик 3: зброя
        int right = mid + W + GAP;
        for (ShadowWeapon w : ShadowWeapon.values()) {
            button(right, top + w.ordinal() * (H + GAP), Text.translatable("item.shadowself.shadow_" + w.id),
                    Text.translatable("tooltip.shadowself." + w.id), w.level, Net.WEAPON + w.ordinal(), true);
        }
    }

    private void add(int x, int top, int row, String name, int level, int action, int flag) {
        MutableText label = Text.translatable("menu.shadowself." + name);
        if (flag != 0 && (flags() & flag) != 0) label = label.formatted(Formatting.LIGHT_PURPLE);
        boolean stay = action == Net.BIGGER || action == Net.SMALLER;
        button(x, top + row * (H + GAP), label, Text.translatable("menu.shadowself." + name + ".tip"), level, action, !stay);
    }

    private void button(int x, int y, MutableText label, Text tip, int level, int action, boolean closes) {
        boolean open = level() >= level;
        Text text = open ? label : Text.translatable("menu.shadowself.locked", label, level);
        ButtonWidget b = ButtonWidget.builder(text, w -> {
            ShadowSelfClient.send(action);
            if (closes) close();
        }).dimensions(x, y, W, H).tooltip(Tooltip.of(tip)).build();
        b.active = open;
        addDrawableChild(b);
    }

    private Net.Sync state() {
        return client == null || client.player == null ? null : Net.CLIENT.get(client.player.getId());
    }

    private int level() {
        Net.Sync s = state();
        return s == null ? 1 : s.level();
    }

    private int flags() {
        Net.Sync s = state();
        return s == null ? 0 : s.flags();
    }

    @Override
    public void render(DrawContext ctx, int mouseX, int mouseY, float delta) {
        super.render(ctx, mouseX, mouseY, delta);
        int top = Math.max(26, height / 2 - 98);
        ctx.drawCenteredTextWithShadow(textRenderer, title, width / 2, top - 18, 0xC9A6FF);
        Net.Sync s = state();
        if (s != null) {
            ctx.drawCenteredTextWithShadow(textRenderer, Text.translatable("menu.shadowself.info", s.level(),
                    s.level() >= ShadowData.MAX_LEVEL ? "MAX" : s.xp() + "/" + ShadowData.xpNeeded(s.level()),
                    Math.round(s.size() * 100)), width / 2, top + 7 * (H + GAP) + 4, 0xB0A0C8);
        }
    }

    @Override
    public boolean shouldPause() {
        return false;
    }
}
