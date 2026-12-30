package ua.shadowself.client;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.ingame.InventoryScreen;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.resource.language.I18n;
import net.minecraft.client.sound.PositionedSoundInstance;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.text.Text;
import net.minecraft.util.math.MathHelper;
import org.lwjgl.glfw.GLFW;
import ua.shadowself.Absorbed;
import ua.shadowself.ModSounds;
import ua.shadowself.Morph;
import ua.shadowself.Net;
import ua.shadowself.ShadowData;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Шафа з чужими шкурами: усі, кого здолано, їхні сили й повзунок розміру. Коротке натискання клавіші вдягає останню, довге відчиняє шафу. */
public final class Masks extends Screen {
    private static Net.Shapes known = new Net.Shapes(List.of(), List.of(), "");
    private static KeyBinding key;
    private static int held;
    private static float size = 1;

    private record Kind(String id, EntityType<?> type, int kills, int need, String name) {
    }

    private static final int COLS = 5, ROWS = 3, CELL = 44;
    private final List<Kind> all = new ArrayList<>();
    private final Map<String, LivingEntity> bodies = new HashMap<>();
    private int page, chosen, x0, y0, panel;
    private boolean drags;
    private float open;

    // ---- Клавіша ----

    static void bind() {
        key = ShadowSelfClient.key("mask", GLFW.GLFW_KEY_G);
    }

    static void receive(Net.Shapes m) {
        known = m;
    }

    static void clear() {
        known = new Net.Shapes(List.of(), List.of(), "");
    }

    static void tick(MinecraftClient mc) {
        boolean down = key.isPressed() && mc.currentScreen == null;
        while (key.wasPressed()) if (held == 0) held = 1;
        if (held == 0) return;
        if (down) {
            if (++held > 7) {
                held = 0;
                mc.setScreen(new Masks());
            }
        } else {
            held = 0;
            if (mc.currentScreen == null) ShadowSelfClient.send(Net.MASK);
        }
    }

    // ---- Екран ----

    public Masks() {
        super(Text.translatable("masks.shadowself.title"));
        Net.Sync s = state();
        if (s != null) size = s.size();
    }

    private Net.Sync state() {
        MinecraftClient mc = MinecraftClient.getInstance();
        return mc.player == null ? null : Net.CLIENT.get(mc.player.getId());
    }

    private int level() {
        Net.Sync s = state();
        return s == null ? 1 : s.level();
    }

    private float least() {
        return Math.max(0.15f, 0.8f - level() * 0.015f);
    }

    private float most() {
        return 1.2f + level() * 0.056f;
    }

    @Override
    protected void init() {
        all.clear();
        for (int i = 0; i < known.types().size(); i++) {
            String id = known.types().get(i);
            EntityType<?> t = Morph.type(id);
            if (t == null || client == null || client.world == null) continue;
            all.add(new Kind(id, t, known.kills().get(i), Morph.need(t, Morph.traits(t, client.world).contains(Morph.Trait.FLY)), t.getName().getString()));
        }
        all.sort(Comparator.comparingInt(Kind::need).thenComparing(Kind::name));
        for (int i = 0; i < all.size(); i++) if (all.get(i).id.equals(known.last())) chosen = i;
        page = chosen / (COLS * ROWS);
        panel = MathHelper.clamp(width - 40 - COLS * CELL - 14, 118, 170);
        x0 = (width - COLS * CELL - 14 - panel) / 2;
        y0 = (height - ROWS * CELL) / 2 - 4;
    }

    @Override
    public boolean shouldPause() {
        return false;
    }

    private LivingEntity body(Kind k) {
        return bodies.computeIfAbsent(k.id, i -> Mask.make(k.type));
    }

    private int pages() {
        return Math.max(1, (all.size() + COLS * ROWS - 1) / (COLS * ROWS));
    }

    private int at(double mx, double my) {
        int c = (int) Math.floor((mx - x0) / CELL), r = (int) Math.floor((my - y0) / CELL), i = page * COLS * ROWS + r * COLS + c;
        return c < 0 || r < 0 || c >= COLS || r >= ROWS || i >= all.size() ? -1 : i;
    }

    /** Повзунок розміру: x, y, ширина. */
    private float[] slider() {
        return new float[]{x0 + COLS * CELL + 24, y0 + ROWS * CELL - 34, panel - 20};
    }

    /** Де закінчується опис і починається «Розмір». */
    private float s0() {
        return slider()[1] - 14;
    }

    private void slide(double mx) {
        float[] s = slider();
        float t = MathHelper.clamp((float) (mx - s[0]) / s[2], 0, 1);
        size = (float) (least() * Math.pow(most() / least(), t));
        if (Math.abs(size - 1) < 0.06f) size = 1;
    }

    private float[] button(int i) {
        float w = (panel - 24) / 2f;
        return new float[]{x0 + COLS * CELL + 24 + i * (w + 4), y0 + ROWS * CELL - 14, w, 16};
    }

    @Override
    public void render(DrawContext ctx, int mx, int my, float frame) {
        open = Math.min(1, open + 0.12f);
        float a = open * open * (3 - 2 * open), time = client == null || client.player == null ? 0 : client.player.age + client.getRenderTickCounter().getTickDelta(true);
        ctx.fillGradient(0, 0, width, height, (int) (170 * a) << 24 | 0x0A0516, (int) (215 * a) << 24 | 0x0A0516);
        ctx.draw();
        Shapes.pane(ctx, x0 - 8, y0 - 24, COLS * CELL + 12, ROWS * CELL + 34, time);
        Shapes.pane(ctx, x0 + COLS * CELL + 14, y0 - 24, panel, ROWS * CELL + 34, time + 40);
        int veil = (int) (255 * a) << 24;
        Type.HEAD.shaded(ctx, title.getString(), x0, y0 - 9, 13, veil | 0xFFE9C4);
        String many = all.size() + "";
        Type.SLANT.draw(ctx, many, x0 + COLS * CELL - 6 - Type.SLANT.width(many, 10), y0 - 9, 10, veil | 0xBFA8E0);
        if (all.isEmpty()) {
            Type.SLANT.centered(ctx, I18n.translate("masks.shadowself.empty"), x0 + COLS * CELL / 2f, y0 + ROWS * CELL / 2f, 10, veil | 0xBFA8E0);
            return;
        }
        int hover = at(mx, my), level = level();
        for (int i = page * COLS * ROWS; i < Math.min(all.size(), (page + 1) * COLS * ROWS); i++) {
            Kind k = all.get(i);
            int n = i - page * COLS * ROWS, x = x0 + n % COLS * CELL, y = y0 + n / COLS * CELL;
            boolean may = level >= k.need, on = i == chosen;
            ctx.fill(x, y, x + CELL - 4, y + CELL - 4, on ? 0x90583A98 : i == hover ? 0x704A3480 : 0x50201438);
            if (on) {
                ctx.fill(x, y, x + CELL - 4, y + 1, 0xFFB98CFF);
                ctx.fill(x, y + CELL - 5, x + CELL - 4, y + CELL - 4, 0xFFB98CFF);
            }
            draw(ctx, k, x + 1, y + 1, x + CELL - 5, y + CELL - 5, 30, may, i == hover ? time * 0.05f : 0.45f);
            if (!may) Type.HEAD.shaded(ctx, String.valueOf(k.need), x + 3, y + CELL - 8, 9, veil | 0xFF9A9A);
        }
        for (int i = 0; pages() > 1 && i < pages(); i++) {
            float x = x0 + COLS * CELL / 2f + (i - (pages() - 1) / 2f) * 9;
            Shapes.ring(ctx, x, y0 + ROWS * CELL + 2, 0, i == page ? 2.6f : 1.6f, i == page ? 0xFFFFE3A0 : 0xFF6A5088);
        }
        details(ctx, all.get(Math.min(chosen, all.size() - 1)), level, veil, time, mx, my);
        ctx.draw();
    }

    /** Темна подоба: та сама шкура, лише втоплена в тінь. */
    private void draw(DrawContext ctx, Kind k, int x1, int y1, int x2, int y2, int room, boolean may, float turn) {
        LivingEntity e = body(k);
        if (e == null) return;
        float big = Math.max(e.getType().getDimensions().height(), e.getType().getDimensions().width() * 1.1f), dx = MathHelper.sin(turn) * 40, cx = (x1 + x2) / 2f, cy = (y1 + y2) / 2f;
        ctx.draw();
        if (may) ctx.setShaderColor(0.62f, 0.46f, 0.95f, 1);
        else ctx.setShaderColor(0.1f, 0.07f, 0.16f, 1);
        try {
            InventoryScreen.drawEntity(ctx, x1, y1, x2, y2, Math.max(4, Math.round(room / Math.max(0.7f, big))), 0.0625f, cx + dx, cy - 8, e);
        } catch (RuntimeException ex) {
            bodies.put(k.id, null);
        }
        ctx.draw();
        ctx.setShaderColor(1, 1, 1, 1);
    }

    private void details(DrawContext ctx, Kind k, int level, int veil, float time, int mx, int my) {
        int px = x0 + COLS * CELL + 24, w = panel - 20;
        LivingEntity e = body(k);
        float shown = MathHelper.clamp(0.62f + 0.38f * (float) (Math.log(size) / Math.log(2.6)), 0.3f, 1.15f);
        draw(ctx, k, px, y0 - 22, px + w, y0 + 40, Math.round(54 * shown), level >= k.need, time * 0.03f);
        Type.HEAD.shaded(ctx, k.name, px, y0 + 49, Type.HEAD.fit(k.name, 13, w), veil | 0xFFE9C4);
        float y = y0 + 59;
        if (level < k.need) {
            Type.SLANT.draw(ctx, I18n.translate("masks.shadowself.need", k.need), px, y, 9.5f, veil | 0xFF9A9A);
            y += 11;
        }
        if (e != null) {
            StringBuilder can = new StringBuilder();
            for (Morph.Trait t : Morph.traits(k.type, e.getWorld())) can.append(can.isEmpty() ? "" : ", ").append(I18n.translate("trait.shadowself." + t.name().toLowerCase(java.util.Locale.ROOT)));
            List<String> own = can.isEmpty() ? List.of() : lines(can.toString(), w), hits = lines(I18n.translate("infuse.shadowself." + Absorbed.of(e).name().toLowerCase(java.util.Locale.ROOT)), w);
            float row = Math.min(10, (s0() - y - 2) / Math.max(1, own.size() + hits.size() - 1)); // над повзунком місця рівно стільки
            for (String line : own) {
                Type.SLANT.draw(ctx, line, px, y, Math.min(9.5f, row), veil | 0xCDB6F2);
                y += row;
            }
            for (String line : hits) {
                Type.SLANT.draw(ctx, line, px, y, Math.min(9.5f, row), veil | 0xFFD9A0);
                y += row;
            }
        }
        float[] s = slider();
        float at = (float) (Math.log(size / least()) / Math.log(most() / least())), one = (float) (Math.log(1 / least()) / Math.log(most() / least()));
        String percent = Math.round(size * 100) + "%";
        Type.SLANT.draw(ctx, I18n.translate("masks.shadowself.size"), s[0], s[1] - 5, 9.5f, veil | 0xBFA8E0);
        Type.HEAD.draw(ctx, percent, s[0] + s[2] - Type.HEAD.width(percent, 10), s[1] - 5, 10, veil | 0xFFE9C4);
        ctx.fill((int) s[0], (int) s[1] + 2, (int) (s[0] + s[2]), (int) s[1] + 5, 0xFF1C1230);
        ctx.fill((int) s[0], (int) s[1] + 2, (int) (s[0] + s[2] * at), (int) s[1] + 5, 0xFF8A5CE0);
        ctx.fill((int) (s[0] + s[2] * one), (int) s[1], (int) (s[0] + s[2] * one) + 1, (int) s[1] + 7, 0xFF6A5088);
        Shapes.ring(ctx, s[0] + s[2] * at, s[1] + 3.5f, 0, 4.2f, 0xFFFFF3D8, 0xFFB98CFF);
        boolean worn = client != null && client.player != null && Net.SHAPES.containsKey(client.player.getId());
        for (int i = 0; i < 2; i++) {
            float[] b = button(i);
            boolean live = i == 0 ? level >= k.need : worn, over = live && mx >= b[0] && mx < b[0] + b[2] && my >= b[1] && my < b[1] + b[3];
            ctx.fill((int) b[0], (int) b[1], (int) (b[0] + b[2]), (int) (b[1] + b[3]), !live ? 0x50201438 : over ? 0xD07048C0 : 0xA04A2E88);
            String text = I18n.translate(i == 0 ? "masks.shadowself.wear" : "masks.shadowself.self");
            Type.HEAD.centered(ctx, text, b[0] + b[2] / 2, b[1] + 11, Type.HEAD.fit(text, 10.5f, b[2] - 6), live ? veil | 0xFFF3D8 : veil | 0x6A5A88);
        }
    }

    private static List<String> lines(String text, float room) {
        List<String> out = new ArrayList<>();
        StringBuilder row = new StringBuilder();
        for (String word : text.split(" ")) {
            if (!row.isEmpty() && Type.SLANT.width(row + " " + word, 9.5f) > room) {
                out.add(row.toString());
                row.setLength(0);
            }
            row.append(row.isEmpty() ? "" : " ").append(word);
        }
        if (!row.isEmpty()) out.add(row.toString());
        return out;
    }

    private void wear(int i) {
        if (i < 0 || i >= all.size() || level() < all.get(i).need) return;
        ClientPlayNetworking.send(new Net.Become(all.get(i).id, size));
        close();
    }

    @Override
    public boolean mouseClicked(double mx, double my, int b) {
        int i = at(mx, my);
        if (i >= 0) {
            if (i == chosen) wear(i);
            else {
                chosen = i;
                if (client != null) client.getSoundManager().play(PositionedSoundInstance.master(ModSounds.STEP, 1.5f, 0.3f));
            }
            return true;
        }
        float[] s = slider();
        if (mx > s[0] - 6 && mx < s[0] + s[2] + 6 && my > s[1] - 5 && my < s[1] + 11) {
            drags = true;
            slide(mx);
            return true;
        }
        for (int k = 0; k < 2; k++) {
            float[] q = button(k);
            if (mx < q[0] || mx >= q[0] + q[2] || my < q[1] || my >= q[1] + q[3]) continue;
            if (k == 0) wear(chosen);
            else {
                ClientPlayNetworking.send(new Net.Become("", 0));
                close();
            }
            return true;
        }
        return super.mouseClicked(mx, my, b);
    }

    @Override
    public boolean mouseDragged(double mx, double my, int b, double dx, double dy) {
        if (drags) slide(mx);
        return drags || super.mouseDragged(mx, my, b, dx, dy);
    }

    @Override
    public boolean mouseReleased(double mx, double my, int b) {
        drags = false;
        return super.mouseReleased(mx, my, b);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double dx, double dy) {
        if (mx > x0 + COLS * CELL + 8) size = MathHelper.clamp(size * (float) Math.pow(1.08, dy), least(), most());
        else page = MathHelper.clamp(page - (int) Math.signum(dy), 0, pages() - 1);
        return true;
    }

    @Override
    public boolean keyPressed(int code, int scan, int mods) {
        if (code == GLFW.GLFW_KEY_ENTER) wear(chosen);
        else if (code == GLFW.GLFW_KEY_RIGHT && chosen < all.size() - 1) chosen++;
        else if (code == GLFW.GLFW_KEY_LEFT && chosen > 0) chosen--;
        else if (code == GLFW.GLFW_KEY_DOWN && chosen + COLS < all.size()) chosen += COLS;
        else if (code == GLFW.GLFW_KEY_UP && chosen >= COLS) chosen -= COLS;
        else return super.keyPressed(code, scan, mods);
        page = chosen / (COLS * ROWS);
        return true;
    }

    /** Для перевірки в грі. */
    public static int count() {
        return known.types().size();
    }
}
