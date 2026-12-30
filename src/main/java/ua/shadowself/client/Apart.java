package ua.shadowself.client;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.text.MutableText;
import net.minecraft.text.Text;
import org.lwjgl.glfw.GLFW;
import ua.shadowself.ShadowSelf;

import java.util.HashSet;
import java.util.Set;

/**
 * Коли інший мод сидить на тій самій клавіші, гра чує лише когось одного з двох. Один раз, за першої зустрічі, свої клавіші відсуваються на вільні,
 * а якщо гравець потім поставить їх назад, ніхто з ним не сперечається.
 */
public final class Apart {
    /** Для перевірки: у старих сценаріях клавіші стоять, де стояли. */
    public static boolean off;
    private static final int[] FREE = {GLFW.GLFW_KEY_APOSTROPHE, GLFW.GLFW_KEY_BACKSLASH, GLFW.GLFW_KEY_MINUS, GLFW.GLFW_KEY_EQUAL, GLFW.GLFW_KEY_KP_0, GLFW.GLFW_KEY_KP_1, GLFW.GLFW_KEY_KP_2, GLFW.GLFW_KEY_KP_3, GLFW.GLFW_KEY_KP_4, GLFW.GLFW_KEY_KP_5};
    private static MutableText told;
    private static int wait;

    private Apart() {
    }

    private static boolean own(KeyBinding k) {
        return k.getCategory().equals("key.categories.shadowself");
    }

    private static boolean vanilla(KeyBinding k) {
        String id = k.getTranslationKey(); // «key.jump», а в модів ще й назва мода посередині
        return id.startsWith("key.") && id.indexOf('.', 4) < 0;
    }

    public static void settle(MinecraftClient mc) {
        if (off) return;
        Set<String> taken = new HashSet<>();
        for (KeyBinding k : mc.options.allKeys) if (!k.isUnbound()) taken.add(k.getBoundKeyTranslationKey());
        for (KeyBinding mine : mc.options.allKeys) {
            if (!own(mine) || mine.isUnbound() || !mine.isDefault()) continue; // що гравець обрав сам, те його
            KeyBinding rival = null;
            for (KeyBinding k : mc.options.allKeys) if (!own(k) && !vanilla(k) && !k.isUnbound() && k.getBoundKeyTranslationKey().equals(mine.getBoundKeyTranslationKey())) rival = k;
            String mark = "apart_" + mine.getTranslationKey();
            if (rival == null || Prefs.number(mark, 0) > 0) continue;
            Prefs.set(mark, 1);
            for (int code : FREE) {
                InputUtil.Key to = InputUtil.fromKeyCode(code, 0);
                if (!taken.add(to.getTranslationKey())) continue;
                mine.setBoundKey(to);
                MutableText line = Text.translatable(mine.getTranslationKey()).append(": ").append(mine.getBoundKeyLocalizedText());
                told = told == null ? line : told.append(", ").append(line);
                break;
            }
        }
        if (told == null) return;
        KeyBinding.updateKeysByCode();
        mc.options.write();
    }

    /** Сказати про це один раз, коли гравець уже у світі. */
    static void tick(MinecraftClient mc) {
        if (told == null || mc.player == null || ++wait < 100) return;
        mc.player.sendMessage(Text.translatable("msg.shadowself.keys_apart", told).withColor(ShadowSelf.VIOLET), false);
        told = null;
    }
}
