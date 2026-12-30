package ua.shadowself.client;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.resource.language.I18n;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import ua.shadowself.Net;
import ua.shadowself.ShadowData;
import ua.shadowself.ShadowSelf;
import ua.shadowself.ShadowWeapon;
import ua.shadowself.Skill;

/**
 * Утримуєш клавішу набору - над хотбаром стрічка з комірок, і цифра одразу ставить потрібну. Номери сталі, тому рука їх запамʼятовує.
 * Чого зараз немає в руках чи на тілі, те цифра й увімкне. Коротке натискання, як і раніше, гортає набори по колу.
 */
public final class SetWheel {
    private enum Cell {
        SHADOW(Skill.Set.SHADOW, 0, 1, -1), WEAPON(null, 0, 1, Net.WEAPON_LAST), FORM(Skill.Set.FORM, ShadowData.FORM, ShadowData.LV_FORM, Net.FORM), ARMOR(Skill.Set.ARMOR, ShadowData.ARMOR, ShadowData.LV_ARMOR, Net.ARMOR),
        WINGS(Skill.Set.WINGS, ShadowData.WINGS, ShadowData.LV_WINGS, Net.WINGS), STEED(Skill.Set.STEED, ShadowData.STEED, ShadowData.LV_STEED, Net.STEED), PACK(Skill.Set.PACK, 0, ShadowData.LV_GUARD, -1), BOSSES(Skill.Set.BOSSES, 0, 1, -1), BEAST(Skill.Set.BEAST, ShadowData.MORPH, ua.shadowself.Morph.LEVEL, Net.MASK), TRICKS(Skill.Set.TRICKS, 0, ShadowData.LV_TRICKS, -1), OWN(Skill.Set.OWN, 0, 1, -1);

        final Skill.Set set;
        final int flag, level, action;

        Cell(Skill.Set set, int flag, int level, int action) {
            this.set = set;
            this.flag = flag;
            this.level = level;
            this.action = action;
        }
    }

    private static final int TAP = 6, SIZE = 34;
    private static int held;
    private static boolean used, zero, minus;
    private static float show, was;
    private static Cell chosen;

    private SetWheel() {
    }

    static void clear() {
        held = 0;
        used = false;
        show = was = 0;
    }

    /** До того, як гра прочитає хотбар: поки тримаєш клавішу, цифри наші. */
    static void before(MinecraftClient client, boolean down) {
        if (!down || client.player == null || client.currentScreen != null) return;
        KeyBinding[] keys = client.options.hotbarKeys;
        for (int i = 0; i < keys.length; i++) {
            boolean hit = false;
            while (keys[i].wasPressed()) hit = true;
            if (hit) pick(client, i);
        }
        boolean ten = net.minecraft.client.util.InputUtil.isKeyPressed(client.getWindow().getHandle(), org.lwjgl.glfw.GLFW.GLFW_KEY_0); // десята комірка: нуль стоїть одразу за дев'яткою
        if (ten && !zero) pick(client, 9);
        zero = ten;
        boolean own = net.minecraft.client.util.InputUtil.isKeyPressed(client.getWindow().getHandle(), org.lwjgl.glfw.GLFW.GLFW_KEY_MINUS); // а одразу за нулем - свій набір
        if (own && !minus) pick(client, 10);
        minus = own;
    }

    /** Повертає true, коли це було коротке натискання. */
    static boolean tick(boolean down) {
        was = show;
        boolean tap = false;
        if (down) held++;
        else {
            tap = held > 0 && held <= TAP && !used;
            held = 0;
            used = false;
        }
        show = MathHelper.clamp(show + (held > TAP || used && down ? 0.22f : -0.16f), 0, 1);
        return tap;
    }

    private static boolean ready(Cell c, Net.Sync s) {
        return switch (c) {
            case SHADOW -> true;
            case OWN -> Own.made();
            case WEAPON -> s.weapon() >= 0;
            case PACK, BOSSES, TRICKS -> c.set.available(s.flags(), s.weapon(), false);
            default -> (s.flags() & c.flag) != 0;
        };
    }

    private static boolean locked(Cell c, Net.Sync s) {
        return s.level() < c.level || c == Cell.OWN && !Own.made() || c == Cell.BOSSES && !ready(c, s) || (c == Cell.PACK || c == Cell.TRICKS) && !ready(c, s);
    }

    static void pick(MinecraftClient client, int i) {
        Net.Sync s = Net.CLIENT.get(client.player.getId());
        used = true;
        if (s == null || i < 0 || i >= Cell.values().length) return;
        Cell c = Cell.values()[i];
        chosen = c;
        if (c == Cell.OWN && !Own.made()) client.player.sendMessage(net.minecraft.text.Text.translatable("msg.shadowself.own_empty", net.minecraft.text.Text.keybind("key.shadowself.menu")), true);
        if (locked(c, s)) return;
        if (ready(c, s)) SkillBar.set(c == Cell.WEAPON ? Skill.Set.of(ShadowWeapon.values()[s.weapon()]) : c.set);
        else if (c.action >= 0) ShadowSelfClient.send(c.action); // увімкнеться - і набір стане сам
        client.getSoundManager().play(net.minecraft.client.sound.PositionedSoundInstance.master(ua.shadowself.ModSounds.WHOOSH, 1.7f, 0.35f));
    }

    private static Identifier icon(Cell c, Net.Sync s) {
        return switch (c) {
            case SHADOW -> ShadowSelf.id("textures/gui/guard.png");
            case BOSSES -> ShadowSelf.id("textures/gui/skill/abyss.png");
            case BEAST -> ShadowSelf.id("textures/gui/mask.png");
            case WEAPON -> WeaponRenderer.icon(ShadowWeapon.values()[Math.max(0, s.weapon())], ShadowData.stage(s.level()));
            default -> ShadowSelf.id("textures/gui/" + c.name().toLowerCase(java.util.Locale.ROOT) + ".png");
        };
    }

    static void render(DrawContext ctx, Net.Sync s, float delta) {
        float a = MathHelper.lerp(delta, was, show);
        if (a < 0.03f || s == null) return;
        a = a * a * (3 - 2 * a);
        MinecraftClient client = MinecraftClient.getInstance();
        Cell[] all = Cell.values();
        float w = all.length * SIZE + 12, k = Math.min(1, (ctx.getScaledWindowWidth() - 8) / w), x = ctx.getScaledWindowWidth() / 2f - w * k / 2, y = ctx.getScaledWindowHeight() - 128 + 8 * (1 - a);
        int veil = (int) (255 * a) << 24;
        ctx.getMatrices().push();
        ctx.getMatrices().translate(x, y, 150);
        ctx.getMatrices().scale(k, k, 1);
        ctx.setShaderColor(1, 1, 1, a);
        Shapes.pane(ctx, 0, 0, w, 48, client.player.age + delta);
        ctx.draw();
        for (int i = 0; i < all.length; i++) {
            Cell c = all[i];
            boolean on = ready(c, s), shut = locked(c, s), now = c == Cell.WEAPON ? s.weapon() >= 0 && SkillBar.current() == Skill.Set.of(ShadowWeapon.values()[s.weapon()]) : SkillBar.current() == c.set;
            int cx = 7 + i * SIZE;
            ctx.setShaderColor(1, 1, 1, 1);
            ctx.fill(cx, 5, cx + SIZE - 2, 34, (int) ((now ? 200 : 110) * a) << 24 | (now ? 0x5A34A8 : 0x120A22));
            if (now || c == chosen && used) ctx.fill(cx, 33, cx + SIZE - 2, 34, veil | 0xFFD98A);
            com.mojang.blaze3d.systems.RenderSystem.enableBlend();
            ctx.setShaderColor(1, 1, 1, a * (shut ? 0.2f : on ? 1 : 0.55f));
            ctx.drawTexture(icon(c, s), cx + 7, 9, 20, 20, 0, 0, 32, 32, 32, 32);
            ctx.draw();
            ctx.setShaderColor(1, 1, 1, 1);
            Type.HEAD.shaded(ctx, i == 10 ? "−" : String.valueOf((i + 1) % 10), cx + 2.5f, 13.5f, 9, veil | (shut ? 0x7A6A98 : 0xFFE9C4));
            String name = shut && s.level() < c.level ? I18n.translate("menu.shadowself.from_level", c.level) : I18n.translate("set.shadowself." + (c == Cell.WEAPON ? s.weapon() >= 0 ? ShadowWeapon.values()[s.weapon()].name().toLowerCase(java.util.Locale.ROOT) : "weapon" : c.set.name().toLowerCase(java.util.Locale.ROOT)));
            Type.BODY.centered(ctx, name, cx + SIZE / 2f - 1, 42.5f, Type.BODY.fit(name, 7.6f, SIZE - 1), veil | (now ? 0xFFFFFF : shut ? 0x7A6A98 : 0xC8B4E8));
            ctx.draw();
        }
        ctx.getMatrices().pop();
    }

    public static void test(MinecraftClient client, int cell) {
        pick(client, cell);
    }

    /** Для перевірки. */
    public static float shown() {
        return show;
    }
}
