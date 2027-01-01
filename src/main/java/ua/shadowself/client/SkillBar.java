package ua.shadowself.client;

import com.mojang.blaze3d.systems.RenderSystem;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import org.lwjgl.glfw.GLFW;
import ua.shadowself.Combo;
import ua.shadowself.ShadowWeapon;
import ua.shadowself.ShadowWeaponItem;
import ua.shadowself.ModItems;
import ua.shadowself.Net;
import ua.shadowself.ShadowData;
import ua.shadowself.ShadowSelf;
import ua.shadowself.Skill;

import java.util.ArrayList;
import java.util.List;

/**
 * Пʼять постійних кнопок. Взяв меч - на них навички меча, розкрив крила - навички крил.
 * Коли увімкнено кілька форм, набір перемикає окрема клавіша.
 */
public class SkillBar {
    public static final int SLOTS = 5;
    private static final KeyBinding[] KEYS = new KeyBinding[SLOTS];
    private static final boolean[] DOWN = new boolean[SLOTS + 1];
    private static KeyBinding nextKey;

    private static Skill.Set current = Skill.Set.SHADOW, beforeControl = Skill.Set.SHADOW, beforeRide = Skill.Set.SHADOW;
    private static int seenFlags, seenWeapon = -1, clock;
    private static final int[] READY = new int[Skill.values().length], TOTAL = new int[Skill.values().length];
    private static float flash;
    private static final float[] PRESSED = new float[SLOTS];
    private static final int[] SHINE = new int[Skill.values().length];
    private static Skill last;
    private static int lastAt = -1000;

    static void init() {
        int[] codes = {GLFW.GLFW_KEY_Z, GLFW.GLFW_KEY_X, GLFW.GLFW_KEY_C, GLFW.GLFW_KEY_V, GLFW.GLFW_KEY_B};
        for (int i = 0; i < SLOTS; i++) KEYS[i] = ShadowSelfClient.key("skill" + (i + 1), codes[i]);
        nextKey = ShadowSelfClient.key("next_set", GLFW.GLFW_KEY_R);
    }

    public static Skill.Set current() {
        return current;
    }

    /** Котра з п'яти кнопок навичок натиснута; -1 - жодна. */
    static int slot(int key, int scan) {
        for (int i = 0; i < SLOTS; i++) if (KEYS[i].matchesKey(key, scan)) return i;
        return -1;
    }

    public static Text key(int slot) {
        return KEYS[slot].getBoundKeyLocalizedText();
    }

    /** Чи вже можна: рівень дозволяє, а для тіней босів сам бос переможений. */
    static boolean open(Skill k, int level) {
        return level >= k.level && (k.trophy() == null || Guide.isDone(k.trophy()));
    }

    static void clear() {
        current = Skill.Set.SHADOW;
        seenFlags = 0;
        seenWeapon = -1;
        SetWheel.clear();
        Own.clear();
        java.util.Arrays.fill(READY, 0);
        last = null;
    }

    static void cooldown(int skill, int ticks) {
        if (skill < 0 || skill >= READY.length) return;
        READY[skill] = clock + ticks;
        TOTAL[skill] = ticks;
    }

    /** Навичка спрацювала: звідси панель знає, чим її можна продовжити. */
    static void used(Skill skill) {
        last = skill;
        lastAt = clock;
    }

    private static List<Skill.Set> available(Net.Sync s, boolean controlling) {
        List<Skill.Set> list = new ArrayList<>();
        for (Skill.Set set : Skill.Set.values()) if (set.available(s.flags(), s.weapon(), controlling) || set == Skill.Set.OWN && Own.made() && !controlling) list.add(set);
        return list;
    }

    static void set(Skill.Set set) {
        choose(set);
    }

    /** Лише для перевірки: ніби клавішу набору тримають. */
    public static boolean test;

    /** Чи тримають клавішу набору цієї миті. */
    static boolean holding(MinecraftClient client) {
        if (test) return true;
        InputUtil.Key bound = KeyBindingHelper.getBoundKeyOf(nextKey);
        return bound.getCategory() == InputUtil.Type.KEYSYM && bound.getCode() >= 0 && InputUtil.isKeyPressed(client.getWindow().getHandle(), bound.getCode())
                || bound.getCategory() == InputUtil.Type.MOUSE && GLFW.glfwGetMouseButton(client.getWindow().getHandle(), bound.getCode()) == GLFW.GLFW_PRESS;
    }

    private static void choose(Skill.Set set) {
        if (current != set) flash = 1;
        current = set;
    }

    static void tick(MinecraftClient client, boolean controlling) {
        clock++;
        flash = Math.max(0, flash - 0.08f);
        for (int i = 0; i < SLOTS; i++) PRESSED[i] = Math.max(0, PRESSED[i] - 0.16f);
        for (int i = 0; i < SHINE.length; i++) {
            if (READY[i] == clock && TOTAL[i] > 25) SHINE[i] = 10;
            else if (SHINE[i] > 0) SHINE[i]--;
        }
        Net.Sync s = Net.CLIENT.get(client.player.getId());
        if (s == null) return;

        // Щойно увімкнув форму - її навички одразу на кнопках
        int fresh = s.flags() & ~seenFlags;
        if ((fresh & ShadowData.STEED) != 0 && current != Skill.Set.OWN) {
            beforeRide = current;
            choose(Skill.Set.STEED);
        }
        boolean stays = current == Skill.Set.OWN; // свій набір обрано навмисне: ніщо його не збиває
        if (!stays && (fresh & ShadowData.ARMOR) != 0) choose(Skill.Set.ARMOR);
        if (!stays && (fresh & ShadowData.WINGS) != 0) choose(Skill.Set.WINGS);
        if (!stays && (fresh & ShadowData.FORM) != 0) choose(Skill.Set.FORM);
        if (!stays && (fresh & ShadowData.MORPH) != 0) choose(Skill.Set.BEAST);
        if (!stays && s.weapon() >= 0 && s.weapon() != seenWeapon) choose(Skill.Set.of(ua.shadowself.ShadowWeapon.values()[s.weapon()]));
        seenFlags = s.flags();
        seenWeapon = s.weapon();

        List<Skill.Set> list = available(s, controlling);
        if (controlling && current != Skill.Set.CONTROL) {
            beforeControl = current;
            choose(Skill.Set.CONTROL);
        } else if (!list.contains(current)) {
            Skill.Set back = current == Skill.Set.CONTROL ? beforeControl : current == Skill.Set.STEED ? beforeRide : null;
            // Зграя чекає наказів завжди, та сама на кнопки не лізе
            if (back == null || !list.contains(back)) for (Skill.Set set : list) if (set != Skill.Set.PACK && set != Skill.Set.BOSSES && set != Skill.Set.TRICKS && set != Skill.Set.OWN) back = set;
            choose(back);
        }

        Own.tick(client);
        boolean typing = client.currentScreen != null;
        for (int i = 0; i < SLOTS; i++) if (pressed(client, KEYS[i], i) && !typing) {
            if (Ring.coaching()) Ring.press(i);
            else press(client, i);
        }
        pressed(client, nextKey, SLOTS);
        if (SetWheel.tick((test || DOWN[SLOTS]) && !typing && !controlling) && !typing && !controlling) choose(list.get(Math.floorMod(list.indexOf(current) + (client.player.isSneaking() ? -1 : 1), list.size()))); // навприсядки гортає назад
    }

    /** Читає клавішу напряму, тому навичка спрацює, навіть якщо та сама клавіша зайнята чимось іншим. */
    private static boolean pressed(MinecraftClient client, KeyBinding key, int index) {
        boolean hit = false;
        while (key.wasPressed()) hit = true;
        InputUtil.Key bound = KeyBindingHelper.getBoundKeyOf(key);
        boolean down = false;
        long window = client.getWindow().getHandle();
        if (bound.getCode() >= 0) {
            down = bound.getCategory() == InputUtil.Type.MOUSE
                    ? GLFW.glfwGetMouseButton(window, bound.getCode()) == GLFW.GLFW_PRESS
                    : bound.getCategory() == InputUtil.Type.KEYSYM && InputUtil.isKeyPressed(window, bound.getCode());
        }
        if (down && !DOWN[index]) hit = true;
        DOWN[index] = down;
        return hit;
    }

    /** Навприсядки дехто з навичок показує свій другий бік. */
    private static Skill shown(Skill k) {
        MinecraftClient client = MinecraftClient.getInstance();
        Net.Sync s = client.player == null ? null : Net.CLIENT.get(client.player.getId());
        Skill under = k.under();
        return under != null && s != null && client.player.isSneaking() && s.level() >= under.level && (s.flags() & ShadowData.FORM) == 0 && !client.player.getAbilities().flying && current != Skill.Set.CONTROL ? under : k;
    }

    /** Навичка на цій кнопці, якщо її можна натиснути просто зараз; інакше null. */
    static Skill ready(int slot) {
        MinecraftClient client = MinecraftClient.getInstance();
        Net.Sync s = client.player == null ? null : Net.CLIENT.get(client.player.getId());
        if (s == null || slot >= current.skills.length) return null;
        Skill k = shown(current.skills[slot]);
        return k != null && READY[k.ordinal()] <= clock && open(k, s.level()) ? k : null;
    }

    public static void press(MinecraftClient client, int slot) {
        Skill base = current.skills[slot], skill = shown(base);
        PRESSED[slot] = 1;
        if (skill == Skill.RETURN) {
            ShadowSelfClient.toggleControl(client, client.player);
        } else if (READY[skill.ordinal()] <= clock) {
            if (current == Skill.Set.OWN && !Own.press(client, base, Net.CLIENT.get(client.player.getId()))) return;
            ShadowSelfClient.send(Net.SKILL + base.ordinal());
        }
    }

    public static Identifier icon(Skill s) {
        return s == Skill.WEATHER ? Skies.icon() : ShadowSelf.id("textures/gui/skill/" + s.id() + ".png");
    }

    /** Праворуч від навичок: особлива дія на праву кнопку й зброя, на яку можна перетекти. */

    private static void special(DrawContext ctx, Net.Sync s, int x, int y, float delta) {
        MinecraftClient client = MinecraftClient.getInstance();
        TextRenderer font = client.textRenderer;
        ShadowWeapon w = ShadowWeapon.values()[s.weapon()];
        int stage = ShadowData.stage(s.level()), rank = ShadowData.rank(s.awakened(), w);
        Forge.Skin skin = Forge.skin(stage);
        float rest = client.player.getItemCooldownManager().getCooldownProgress(ModItems.WEAPONS[w.ordinal()], delta), beat = 0.5f + 0.5f * MathHelper.sin((clock + delta) * 0.4f);
        boolean ready = s.marked() && w == ShadowWeapon.DAGGER || s.stuck() && w == ShadowWeapon.JAVELIN || s.riposte() && w == ShadowWeapon.SWORD || w == ShadowWeapon.SCYTHE && s.souls() > 0;
        float held = client.player.isUsingItem() && client.player.getActiveItem().getItem() instanceof ShadowWeaponItem ? Math.min(1, (client.player.getItemUseTime() + delta) / (w == ShadowWeapon.BOW ? 40f : ShadowWeaponItem.CHARGE)) : 0;
        int edge = rest > 0 ? 0xFF4A3170 : 0xFF000000 | skin.edge();
        if (ready && rest <= 0) ctx.fill(x - 2, y - 2, x + 21, y + 21, (int) (70 + 150 * beat) << 24 | skin.glow());
        ctx.fill(x, y, x + 19, y + 19, edge);
        ctx.fill(x + 1, y + 1, x + 18, y + 18, 0xF0140A22);
        if (held > 0) ctx.fill(x + 1, y + 18 - Math.round(17 * held), x + 18, y + 18, 0xB0000000 | skin.glow());
        RenderSystem.enableBlend();
        ctx.drawTexture(ShadowSelf.id("textures/gui/special/" + w.id + ".png"), x + 1, y + 1, 17, 17, 0, 0, 32, 32, 32, 32);
        ctx.getMatrices().push();
        ctx.getMatrices().translate(0, 0, 200);
        if (rest > 0) ctx.fill(x + 1, y + 18 - Math.round(17 * rest), x + 18, y + 18, 0xB0000000);
        if (w == ShadowWeapon.SCYTHE) {
            String n = String.valueOf(s.souls());
            ctx.drawText(font, n, x + 18 - font.getWidth(n), y + 10, s.souls() > 0 ? 0xFFFFFFFF : 0xFF8E7AB0, true);
        }
        for (int i = 0; i < rank; i++) ctx.fill(x + 2 + i * 4, y + 2, x + 4 + i * 4, y + 4, 0xFF000000 | skin.core());
        label(ctx, font, client.options.useKey.isDefault() ? Text.translatable("hud.shadowself.rmb").getString() : client.options.useKey.getBoundKeyLocalizedText().getString(), x, y);
        ctx.getMatrices().pop();

        if (s.other() < 0 || s.other() >= ShadowWeapon.values().length) return;
        int x1 = x + 22;
        ctx.fill(x1, y, x1 + 19, y + 19, 0xFF6B4A9C);
        ctx.fill(x1 + 1, y + 1, x1 + 18, y + 18, 0xF0140A22);
        RenderSystem.enableBlend();
        ctx.fillGradient(x1 + 1, y + 1, x1 + 18, y + 18, 0xFF2A1A45, 0xFF150B26);
        ctx.drawTexture(WeaponRenderer.icon(ShadowWeapon.values()[s.other()], stage), x1 + 1, y + 1, 17, 17, 0, 0, 64, 64, 64, 64);
        label(ctx, font, client.options.swapHandsKey.getBoundKeyLocalizedText().getString(), x1, y);
    }

    private static void label(DrawContext ctx, TextRenderer font, String key, int x, int y) {
        if (font.getWidth(key) > 20) key = font.trimToWidth(key, 20);
        ctx.drawText(font, key, x + 10 - font.getWidth(key) / 2, y - 9, 0xFFD9C4FF, true);
    }

    static void render(DrawContext ctx, Net.Sync s, boolean controlling, float delta) {
        if (Ring.orders(ctx, delta)) return;
        TextRenderer font = MinecraftClient.getInstance().textRenderer;
        boolean armed = s.weapon() >= 0 && s.weapon() < ShadowWeapon.values().length && !controlling && MinecraftClient.getInstance().player.getMainHandStack().getItem() instanceof ShadowWeaponItem;
        SetWheel.render(ctx, s, delta);
        float big = Options.bar();
        if (big != 1) { // росте й меншає від свого нижнього кута, щоб не лізти на хотбар
            ctx.getMatrices().push();
            ctx.getMatrices().translate(ctx.getScaledWindowWidth() / 2f + 96, ctx.getScaledWindowHeight(), 0);
            ctx.getMatrices().scale(big, big, 1);
            ctx.getMatrices().translate(-ctx.getScaledWindowWidth() / 2f - 96, -ctx.getScaledWindowHeight(), 0);
            bar(ctx, s, controlling, delta, font, armed);
            ctx.getMatrices().pop();
        } else bar(ctx, s, controlling, delta, font, armed);
    }

    private static void bar(DrawContext ctx, Net.Sync s, boolean controlling, float delta, TextRenderer font, boolean armed) {
        int w = ctx.getScaledWindowWidth(), x0 = w / 2 + 98, y = ctx.getScaledWindowHeight() - 21;
        // Широке вікно - усе в один рядок, вужче - права кнопка й сусідня зброя стають над навичками
        boolean row = armed && x0 + SLOTS * 20 + 45 <= w - 2, above = armed && !row;
        if (x0 + SLOTS * 20 > w - 2) { // зовсім вузьке: піднімаємо панель над хотбаром
            x0 = w - SLOTS * 20 - 2;
            y -= 44;
        }
        boolean max = s.level() >= ShadowData.MAX_LEVEL;
        for (int i = 0; i < SLOTS; i++) {
            Skill k = shown(current.skills[i]);
            int x = x0 + i * 20 + Math.round(flash * flash * 14), left = READY[k.ordinal()] - clock;
            boolean open = open(k, s.level());
            boolean poor = !max && s.energy() < k.cost * (1 - s.level() * 0.012f) * Knack.thrift(k);
            int edge = !open ? 0xFF2A2433 : left > 0 ? 0xFF4A3170 : poor ? 0xFF7A2A48 : 0xFFA878F0;
            // Золота рамка підказує, чим продовжити комбо
            boolean combo = open && left <= 0 && clock - lastAt < Combo.WINDOW && Combo.of(last, k) != null;
            if (combo) {
                int glow = (int) (150 + 105 * MathHelper.sin((clock + delta) * 0.45f));
                ctx.fill(x - 2, y - 2, x + 21, y + 21, glow << 24 | 0xFFC04A);
                edge = 0xFFFFE3A0;
            }
            int sink = PRESSED[i] > 0.3f ? 1 : 0;
            if (SHINE[k.ordinal()] > 0) edge = 0xFFFFFFFF;
            ctx.fill(x + sink, y + sink, x + 19 - sink, y + 19 - sink, edge);
            ctx.fill(x + 1, y + 1, x + 18, y + 18, open ? 0xF0140A22 : 0xF00B0910);
            RenderSystem.enableBlend();
            ctx.setShaderColor(1, 1, 1, !open ? 0.22f : poor ? 0.45f : 1);
            ctx.drawTexture(icon(k), x + 1, y + 1, 17, 17, 0, 0, 32, 32, 32, 32);
            ctx.setShaderColor(1, 1, 1, 1);
            ctx.getMatrices().push();
            ctx.getMatrices().translate(0, 0, 200);
            if (!open) {
                String need = k.trophy() != null ? "?" : String.valueOf(k.level);
                ctx.drawText(font, need, x + 10 - font.getWidth(need) / 2, y + 6, 0xFFB08A9A, true);
            } else if (left > 0) {
                float part = MathHelper.clamp((left - delta) / TOTAL[k.ordinal()], 0, 1);
                ctx.fill(x + 1, y + 18 - Math.round(17 * part), x + 18, y + 18, 0xB0000000);
                String sec = left > 20 ? String.valueOf((left + 19) / 20) : "";
                ctx.drawText(font, sec, x + 10 - font.getWidth(sec) / 2, y + 6, 0xFFFFFFFF, true);
            } else if (k == Skill.WEATHER && Skies.held(true) != ua.shadowself.Sky.Kind.NONE) { // під першою погодою лежить друга
                ctx.drawText(font, "2", x + 13, y + 10, 0xFFBFE4FF, true);
            } else if (k == Skill.ABSORB && s.charges() > 0) {
                String n = String.valueOf(s.charges());
                ctx.drawText(font, n, x + 18 - font.getWidth(n), y + 10, 0xFFFFE08A, true);
            }
            if (open) Knack.pips(ctx, k, x + 1, y + 16, 17);
            if (PRESSED[i] > 0 || SHINE[k.ordinal()] > 0) ctx.fill(x + 1, y + 1, x + 18, y + 18, (int) (130 * Math.max(PRESSED[i], SHINE[k.ordinal()] / 10f)) << 24 | 0xE2CCFF);
            if (k == current.skills[i] && k.under() != null && s.level() >= k.under().level) ctx.fill(x + 14, y + 2, x + 17, y + 5, 0xFFFFE3A0); // є другий бік: присядь
            String key = key(i).getString();
            if (font.getWidth(key) > 18) key = font.trimToWidth(key, 18);
            ctx.drawText(font, key, x + 10 - font.getWidth(key) / 2, y - 9, open ? 0xFFD9C4FF : 0xFF6E6480, true);
            ctx.getMatrices().pop();
        }
        if (armed) special(ctx, s, above ? x0 + SLOTS * 20 - 42 : x0 + SLOTS * 20 + 4, above ? y - 32 : y, delta);
        // Назва набору; якщо є інші - підказка, чим перемкнути
        Text name = Text.translatable("set.shadowself." + current.name().toLowerCase(java.util.Locale.ROOT));
        int color = flash > 0 ? 0xFFFFFFFF : 0xFFB58CF0;
        boolean more = !controlling && available(s, false).size() > 1;
        Text next = Text.literal("[").append(nextKey.getBoundKeyLocalizedText()).append("]");
        if (above) { // місця лише до слотів угорі: довгу назву стискаємо
            float k = Math.min(1, 54f / font.getWidth(name));
            ctx.getMatrices().push();
            ctx.getMatrices().translate(x0, y - 20 + 4 * (1 - k), 0);
            ctx.getMatrices().scale(k, k, 1);
            ctx.drawText(font, name, 0, 0, color, true);
            ctx.getMatrices().pop();
            if (more) ctx.drawText(font, next, x0, y - 31, 0xFF8E7AB0, true);
            return;
        }
        ctx.drawText(font, name, x0, y - 20, color, true);
        if (more) ctx.drawText(font, next, x0 + 99 - font.getWidth(next), y - 20, 0xFF8E7AB0, true);
    }
}
