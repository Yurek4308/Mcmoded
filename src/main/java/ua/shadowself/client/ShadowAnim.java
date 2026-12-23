package ua.shadowself.client;

import net.minecraft.util.math.MathHelper;
import ua.shadowself.Net;

import java.util.HashMap;
import java.util.Map;

/** Плавна поява й зникнення форм: рідина витікає і стікає, а не вмикається миттєво. */
public class ShadowAnim {
    private static final int COUNT = 8;
    private static final Map<Integer, float[][]> STATE = new HashMap<>();

    public static void tick() {
        STATE.keySet().removeIf(id -> !Net.CLIENT.containsKey(id));
        Net.CLIENT.forEach((id, s) -> {
            float[][] a = STATE.computeIfAbsent(id, k -> new float[2][COUNT]);
            for (int i = 0; i < COUNT; i++) {
                a[0][i] = a[1][i];
                a[1][i] = MathHelper.clamp(a[1][i] + ((s.flags() >> i & 1) != 0 ? 0.09f : -0.12f), 0, 1);
            }
        });
    }

    /** Від 0 до 1 із мʼяким початком і кінцем. */
    public static float get(int id, int flag, float tickDelta) {
        float[][] a = STATE.get(id);
        if (a == null) return 0;
        int i = Integer.numberOfTrailingZeros(flag);
        float t = MathHelper.lerp(tickDelta, a[0][i], a[1][i]);
        return t * t * (3 - 2 * t);
    }

    public static void clear() {
        STATE.clear();
    }
}
