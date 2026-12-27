package ua.shadowself.client;

import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.Entity;
import net.minecraft.util.math.MathHelper;
import ua.shadowself.Net;

import java.util.HashMap;
import java.util.Map;

/** Плавна поява й зникнення форм: рідина витікає і стікає, а не вмикається миттєво. */
public class ShadowAnim {
    private static final int COUNT = 8, AIR = 8, SPEED = 9;
    private static final Map<Integer, float[][]> STATE = new HashMap<>();

    public static void tick() {
        STATE.keySet().removeIf(id -> !Net.CLIENT.containsKey(id));
        Net.CLIENT.forEach((id, s) -> {
            float[][] a = STATE.computeIfAbsent(id, k -> new float[2][COUNT + 2]);
            for (int i = 0; i < COUNT; i++) {
                a[0][i] = a[1][i];
                a[1][i] = MathHelper.clamp(a[1][i] + ((s.flags() >> i & 1) != 0 ? 0.09f : -0.12f), 0, 1);
            }
            Entity e = MinecraftClient.getInstance().world == null ? null : MinecraftClient.getInstance().world.getEntityById(id);
            a[0][AIR] = a[1][AIR];
            a[0][SPEED] = a[1][SPEED];
            double dx = e == null ? 0 : e.getX() - e.prevX, dz = e == null ? 0 : e.getZ() - e.prevZ;
            a[1][AIR] = MathHelper.lerp(0.22f, a[1][AIR], e != null && !e.isOnGround() && !e.isTouchingWater() ? 1 : 0);
            a[1][SPEED] = MathHelper.lerp(0.2f, a[1][SPEED], (float) Math.min(1, Math.sqrt(dx * dx + dz * dz) * 2.6));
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

    /** Плавно: 1 у повітрі, 0 на землі. */
    static float air(int id, float tickDelta) {
        float[][] a = STATE.get(id);
        return a == null ? 0 : MathHelper.lerp(tickDelta, a[0][AIR], a[1][AIR]);
    }

    /** Плавна швидкість від 0 до 1. */
    static float speed(int id, float tickDelta) {
        float[][] a = STATE.get(id);
        return a == null ? 0 : MathHelper.lerp(tickDelta, a[0][SPEED], a[1][SPEED]);
    }

    public static void clear() {
        STATE.clear();
    }
}
