package ua.shadowself.client;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.resource.language.I18n;
import ua.shadowself.Net;
import ua.shadowself.ShadowData;
import ua.shadowself.ShadowWeapon;
import ua.shadowself.Skill;

/**
 * Свій набір: п'ять улюблених навичок з будь-яких інших. Чого для навички бракує, те тінь дістане сама: зброю, броню, крила.
 * Натиснув один раз, і за мить навичка вже летить.
 */
public final class Own {
    private static final int WAIT = 16;
    private static boolean read;
    private static Skill queued;
    private static int left;

    private Own() {
    }

    private static void read() {
        if (read) return;
        read = true;
        Skill[] all = Skill.Set.OWN.skills;
        for (int i = 0; i < all.length; i++) {
            String id = Prefs.text("own_" + i, "");
            for (Skill s : Skill.values()) if (s.id().equals(id)) all[i] = s;
        }
    }

    /** Чи гравець уже щось собі склав. */
    public static boolean made() {
        read();
        return Prefs.number("own", 0) > 0;
    }

    public static void put(int slot, Skill s) {
        read();
        Skill[] all = Skill.Set.OWN.skills;
        for (int i = 0; i < all.length; i++) if (all[i] == s) all[i] = all[slot]; // та сама двічі ні до чого: міняються місцями
        all[slot] = s;
        for (int i = 0; i < all.length; i++) Prefs.text("own_" + i, all[i].id(), true);
        Prefs.set("own", 1);
    }

    /** Чи можна цю навичку носити з собою: рідну калюжу, повернення й другий бік - ні. */
    static boolean fits(Skill s) {
        return s != Skill.RETURN && s != Skill.CLAW && s != Skill.SWAP && s != Skill.SHADOW_BOOM && home(s) != null;
    }

    /** З якого набору навичка родом. */
    static Skill.Set home(Skill s) {
        for (Skill.Set set : Skill.Set.values()) if (set != Skill.Set.OWN && set != Skill.Set.CONTROL) for (Skill k : set.skills) if (k == s) return set;
        return null;
    }

    private static boolean ready(Skill s, Net.Sync now) {
        for (Skill.Set set : Skill.Set.values()) {
            if (set == Skill.Set.OWN || !set.available(now.flags(), now.weapon(), false)) continue;
            for (Skill k : set.skills) if (k == s) return true;
        }
        return false;
    }

    /** Натиснули навичку зі свого набору. Повертає true, якщо вже можна бити. */
    static boolean press(MinecraftClient mc, Skill s, Net.Sync now) {
        if (now == null || ready(s, now)) return true;
        Skill.Set set = home(s);
        int action = set == null ? -1 : switch (set) {
            case FORM -> Net.FORM;
            case ARMOR -> Net.ARMOR;
            case WINGS -> Net.WINGS;
            case STEED -> Net.STEED;
            case BEAST -> Net.MASK;
            default -> set.weapon() ? Net.WEAPON + ShadowWeapon.valueOf(set.name()).ordinal() : -1;
        };
        if (action < 0) {
            mc.player.sendMessage(net.minecraft.text.Text.translatable("msg.shadowself.own_cannot", net.minecraft.text.Text.translatable("set.shadowself." + (set == null ? "shadow" : set.name().toLowerCase(java.util.Locale.ROOT)))), true);
            return false;
        }
        if (queued != s) ShadowSelfClient.send(action);
        queued = s;
        left = WAIT;
        return false;
    }

    static void tick(MinecraftClient mc) {
        if (queued == null) return;
        Net.Sync now = Net.CLIENT.get(mc.player.getId());
        if (now != null && ready(queued, now)) {
            ShadowSelfClient.send(Net.SKILL + queued.ordinal());
            queued = null;
        } else if (--left <= 0) queued = null;
    }

    static void clear() {
        queued = null;
    }

    /** Для перевірки: наче ще нічого не складав. */
    public static void forget() {
        Prefs.set("own", 0);
    }

    /** Чи ця навичка вже лежить у своєму наборі: котра, або -1. */
    static int slot(Skill s) {
        read();
        for (int i = 0; i < Skill.Set.OWN.skills.length; i++) if (Skill.Set.OWN.skills[i] == s) return made() ? i : -1;
        return -1;
    }

    static String name() {
        return I18n.translate("set.shadowself.own");
    }

    static boolean open(int level) {
        return level >= ShadowData.LV_BIND;
    }
}
