package ua.shadowself.client;

import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.resource.language.I18n;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import ua.shadowself.Morph;
import ua.shadowself.Net;
import ua.shadowself.ShadowData;
import ua.shadowself.ShadowSelf;
import ua.shadowself.ShadowWeapon;
import ua.shadowself.Skill;

import java.util.ArrayList;
import java.util.List;

/** Новий рівень: картка під верхнім краєм показує, що саме відкрилося, якою клавішею це робиться і що просто виросло. */
public final class Rise {
    /** Рядок картки: картинка, її справжній розмір, назва й клавіші. */
    private record Thing(Identifier icon, int size, String name, String key) {
    }

    private static final List<Thing> LIST = new ArrayList<>();
    private static int known = -1, level, time, lasts, joined;
    private static String grew = "";

    private Rise() {
    }

    static void clear() {
        known = -1;
        joined = 0;
        LIST.clear();
        lasts = 0;
    }

    static void tick(MinecraftClient mc) {
        Net.Sync s = mc.player == null ? null : Net.CLIENT.get(mc.player.getId());
        if (s == null) return;
        joined++;
        if (known >= 0 && s.level() > known && joined > 30) show(known, s.level());
        known = s.level();
        if (time < lasts && mc.currentScreen == null) time += mc.player.hurtTime > 0 || mc.player.handSwinging || SetWheel.shown() > 0.1f ? 3 : 1; // у бою не до читання
    }

    /** Скільки ще видно картку: для перевірки. */
    public static int left() {
        return lasts - time;
    }

    public static int things() {
        return LIST.size();
    }

    private static Identifier gui(String name) {
        return ShadowSelf.id("textures/gui/" + name + ".png");
    }

    private static String key(String id) {
        return Text.keybind(id).getString();
    }

    static void show(int from, int to) {
        LIST.clear();
        level = to;
        time = 0;
        from = Math.max(from, to - 3); // з команди можна перестрибнути й сорок рівнів: показуємо лише останні
        for (int l = from + 1; l <= to; l++) gather(l);
        List<String> more = new ArrayList<>();
        int shades = 1 + to / 5, before = 1 + from / 5, rows = rows(to);
        more.add(I18n.translate("rise.shadowself.energy", Math.round(ShadowData.maxEnergy(to))));
        if (shades > before && to < ShadowData.MAX_LEVEL) more.add(I18n.translate("rise.shadowself.shadows", shades));
        if (rows > rows(from) && to > ShadowData.LV_POCKET) more.add(I18n.translate("rise.shadowself.pocket", rows));
        grew = String.join("  ·  ", more);
        lasts = 100 + 16 * Math.min(6, LIST.size());
    }

    private static int rows(int level) {
        return MathHelper.clamp(1 + (level - ShadowData.LV_POCKET) / 8, 1, 6);
    }

    private static void gather(int l) {
        Object[][] own = {{ShadowData.LV_FORM, "form", "form"}, {ShadowData.LV_SWIM, "swim", null}, {ShadowData.LV_SIGHT, "sight", ""}, {ShadowData.LV_ARMOR, "armor", "armor"}, {ShadowData.LV_POCKET, "pocket", "pocket"},
                {ShadowData.LV_WINGS, "wings", "wings"}, {ShadowData.LV_STEED, "steed", "steed"}, {ShadowData.LV_SHIELD, "shield", "shield"}};
        for (Object[] o : own) if ((int) o[0] == l) LIST.add(new Thing(gui((String) o[1]), 32, I18n.translate("menu.shadowself." + o[1]), o[2] == null ? "" : o[1].equals("sight") ? Choir.eyes() : key("key.shadowself." + o[2])));
        if (l == Morph.LEVEL) LIST.add(new Thing(gui("mask"), 32, I18n.translate("set.shadowself.beast"), key("key.shadowself.mask")));
        if (l == ShadowData.LV_TRICKS) LIST.add(new Thing(gui("tricks"), 32, I18n.translate("set.shadowself.tricks"), key("key.shadowself.next_set")));
        for (ShadowWeapon w : ShadowWeapon.values()) if (w.level == l) LIST.add(new Thing(WeaponRenderer.icon(w, ShadowData.stage(l)), 64, I18n.translate("item.shadowself.shadow_" + w.id), key("key.shadowself.weapon")));
        for (Skill k : Skill.values()) {
            if (k.twin() == l) LIST.add(new Thing(SkillBar.icon(k), 32, I18n.translate("rise.shadowself.twin", I18n.translate("skill.shadowself." + k.id())), ""));
            if (k.level != l || l < 2 || k.trophy() != null) continue;
            boolean kit = (l == ShadowData.LV_GUARD || l == ShadowData.LV_STEED) && (in(Skill.Set.PACK, k) || in(Skill.Set.STEED, k));
            if (!kit) LIST.add(new Thing(SkillBar.icon(k), 32, I18n.translate("skill.shadowself." + k.id()), keys(k)));
        }
        if (l == ShadowData.LV_GUARD) LIST.add(new Thing(gui("pack"), 32, I18n.translate("set.shadowself.pack"), key("key.shadowself.next_set")));
        if (l == ShadowData.LV_WARM) LIST.add(new Thing(gui("sight"), 32, I18n.translate("rise.shadowself.warm"), Choir.eyes()));
        if (l == ShadowData.LV_SKY) LIST.add(new Thing(SkillBar.icon(Skill.WEATHER), 32, I18n.translate("rise.shadowself.sky"), key("key.sneak") + "+" + SkillBar.key(1).getString()));
        if (l == ShadowData.LV_LOAN) LIST.add(new Thing(SkillBar.icon(Skill.LOAN), 32, I18n.translate("rise.shadowself.loan"), key("key.sneak") + "+" + SkillBar.key(2).getString()));
        if (l == ShadowData.LV_DOLLS) LIST.add(new Thing(SkillBar.icon(Skill.PUPPET), 32, I18n.translate("rise.shadowself.dolls"), SkillBar.key(0).getString()));
        if (l == ShadowData.LV_PREDATOR || l == ShadowData.LV_SHARDS) LIST.add(new Thing(gui("grown"), 32, I18n.translate("rise.shadowself.stage"), ""));
        if (l == ShadowData.LV_RIFT || l == ShadowData.LV_DEEP) LIST.add(new Thing(gui("rift"), 32, I18n.translate(l == ShadowData.LV_RIFT ? "rise.shadowself.rift" : "rise.shadowself.deep"), ""));
    }

    private static boolean in(Skill.Set set, Skill k) {
        for (Skill o : set.skills) if (o == k) return true;
        return false;
    }

    /** Котра кнопка: просто або навприсядки. */
    private static String keys(Skill k) {
        for (Skill.Set set : Skill.Set.values()) if (set != Skill.Set.OWN) for (int i = 0; i < set.skills.length; i++) {
            if (set.skills[i] == k) return SkillBar.key(i).getString();
            if (set.skills[i].under() == k) return key("key.sneak") + "+" + SkillBar.key(i).getString();
        }
        return "";
    }

    /** Чи картка зараз сягає лівого кута, де стоїть підказка шляху. */
    static boolean wide() {
        return left > 0 && left < Guide.WIDE + 8 && time < lasts;
    }

    private static float left;

    static void render(DrawContext ctx, float delta) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (time >= lasts || mc.player == null || mc.options.hudHidden || mc.currentScreen != null) return;
        float t = time + delta, in = MathHelper.clamp(t / 12, 0, 1), out = MathHelper.clamp((lasts - t) / 14, 0, 1), a = in * in * (3 - 2 * in) * out * out * (3 - 2 * out);
        if (a < 0.02f) return;
        int all = LIST.size(), n = ctx.getScaledWindowHeight() < 300 && all > 6 ? 6 : all, cols = n > 3 ? 2 : 1, lines = (n + cols - 1) / cols, cell = 0;
        for (Thing o : LIST.subList(0, n)) cell = Math.max(cell, (int) (28 + Type.BODY.width(o.name, 10) + (o.key.isEmpty() ? 0 : 12 + Type.BODY.width(o.key, 8.5f))));
        cell = Math.max(cell, 96);
        String foots = n < all ? I18n.translate("rise.shadowself.more", all - n, key("key.shadowself.menu")) + "  ·  " + grew : grew; // у малому вікні картка не затуляє прицілу
        float foot = Type.SLANT.width(foots, 8.5f);
        int wide = (int) Math.max(Math.max(cols * cell + 16, foot + 24), 130), high = 30 + lines * 20 + 15;
        float k = Math.min(1, (ctx.getScaledWindowWidth() - 12f) / wide), x = ctx.getScaledWindowWidth() / 2f - wide * k / 2, y = (Beam.kind() != 0 ? 46 : 8) - 18 * (1 - a);
        left = x;
        int veil = (int) (255 * a) << 24;
        ctx.getMatrices().push();
        ctx.getMatrices().translate(x, y, 120);
        ctx.getMatrices().scale(k, k, 1);
        ctx.setShaderColor(1, 1, 1, a);
        Shapes.pane(ctx, 0, 0, wide, high, mc.player.age + delta);
        ctx.draw();
        ctx.setShaderColor(1, 1, 1, 1);
        // Кільце розбігається від числа рівня, мов крапля впала
        float ring = MathHelper.clamp((t - 6) / 22, 0, 1), cx = wide / 2f;
        if (ring > 0 && ring < 1) Shapes.ring(ctx, cx, 13, 34 * ring, 34 * ring + 3 * (1 - ring), (int) (180 * (1 - ring) * a) << 24 | 0xCFA8FF);
        Type.HEAD.centered(ctx, I18n.translate("rise.shadowself.level", level), cx, 19, 15, veil | 0xFFE3A0);
        for (int i = 0; i < n; i++) {
            Thing o = LIST.get(i);
            float pop = MathHelper.clamp((t - 10 - i * 4) / 10, 0, 1), show = pop * pop * (3 - 2 * pop) * a;
            if (show < 0.02f) continue;
            float bx = (wide - cols * cell) / 2f + i % cols * cell + 4, by = 27 + i / cols * 20;
            int ink = (int) (255 * show) << 24;
            ctx.getMatrices().push();
            ctx.getMatrices().translate(bx + 6 * (1 - pop), by, 0);
            RenderSystem.enableBlend();
            ctx.setShaderColor(1, 1, 1, show);
            ctx.drawTexture(o.icon, 0, 0, 17, 17, 0, 0, o.size, o.size, o.size, o.size);
            ctx.draw();
            ctx.setShaderColor(1, 1, 1, 1);
            ctx.getMatrices().pop();
            Type.BODY.draw(ctx, o.name, bx + 21, by + 12, 10, ink | 0xF0E4FF);
            if (o.key.isEmpty()) continue;
            float kw = Type.BODY.width(o.key, 8.5f) + 7, kx = bx + 25 + Type.BODY.width(o.name, 10);
            ctx.fill((int) kx, (int) by + 3, (int) (kx + kw), (int) by + 15, (int) (150 * show) << 24 | 0x4A2F78);
            Type.BODY.draw(ctx, o.key, kx + 3.5f, by + 12, 8.5f, ink | 0xFFD98A);
        }
        Type.SLANT.centered(ctx, foots, cx, high - 6, 8.5f, veil | 0xB9A2DC);
        ctx.getMatrices().pop();
    }
}
