package ua.shadowself.client;

import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.util.math.MathHelper;

/** Те, що тягнеться за тілом: плащ, крила, шлейф тіні. Кожна вісь - пружина, тому тканина спізнюється, перелітає й заспокоюється. */
final class Drape {
    private static final int BACK = 0, SIDE = 1, LIFT = 2, WIND = 3, BANK = 4, BEAT = 5, POWER = 6, AXES = 7;
    private static final Map<Integer, Drape> ALL = new HashMap<>();

    /**
     * Куди віднесло тканину цієї миті. back - назад від руху, side - убік, lift - угору на падінні, wind - як сильно її тріпає, bank - крен у повороті,
     * beat - помах крил у радіанах, power - його розмах.
     */
    record View(float back, float side, float lift, float wind, float bank, float beat, float power) {
    }

    static final View STILL = new View(0, 0, 0, 0, 0, 0, 0);

    private final float[] now = new float[AXES], last = new float[AXES], speed = new float[AXES];
    private float yaw;
    private boolean fresh = true;

    static void clear() {
        ALL.clear();
    }

    static void tick(ClientWorld world) {
        ALL.keySet().removeIf(id -> world.getEntityById(id) == null);
        for (Entity e : world.getEntities()) if (e instanceof LivingEntity l && ShadowPose.tracks(l)) ALL.computeIfAbsent(e.getId(), k -> new Drape()).tick(l);
    }

    private void tick(LivingEntity e) {
        System.arraycopy(now, 0, last, 0, AXES);
        double dx = e.getX() - e.prevX, dy = e.getY() - e.prevY, dz = e.getZ() - e.prevZ;
        if (dx * dx + dy * dy + dz * dz > 9) dx = dy = dz = 0;
        float a = e.bodyYaw * MathHelper.RADIANS_PER_DEGREE, turned = fresh ? 0 : MathHelper.wrapDegrees(e.bodyYaw - yaw);
        yaw = e.bodyYaw;
        fresh = false;
        float ahead = (float) (-dx * MathHelper.sin(a) + dz * MathHelper.cos(a)), left = (float) (dx * MathHelper.cos(a) + dz * MathHelper.sin(a)), up = (float) dy, all = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
        boolean flies = !e.isOnGround() && !e.isTouchingWater() && !e.hasVehicle();
        spring(BACK, MathHelper.clamp(ahead * 2.4f, -0.35f, 1.15f), 0.2f, 0.74f);
        spring(SIDE, MathHelper.clamp(-left * 2.2f - turned * 0.035f, -0.9f, 0.9f), 0.17f, 0.78f);
        spring(LIFT, MathHelper.clamp(-up * 1.35f, -0.25f, 1), 0.22f, 0.72f);
        spring(WIND, Math.min(1, all * 1.7f), 0.12f, 0.6f);
        spring(BANK, MathHelper.clamp(turned * 0.07f * Math.min(1, all * 3), -1, 1), 0.1f, 0.7f);
        // Угору крила б'ють часто й глибоко, униз і в розгоні - ширяють
        float soar = MathHelper.clamp((all - 0.55f) * 2.2f, 0, 1) * MathHelper.clamp(0.4f - up * 2.5f, 0, 1);
        spring(POWER, flies ? MathHelper.lerp(soar, 0.34f + 0.42f * MathHelper.clamp(up * 2.2f, 0, 1), 0.05f) : 0.05f, 0.12f, 0.62f);
        now[BEAT] += flies ? MathHelper.lerp(soar, 0.4f + 0.24f * MathHelper.clamp(up * 2.2f, 0, 1), 0.12f) : 0.07f;
    }

    private void spring(int axis, float want, float stiff, float damp) {
        speed[axis] = (speed[axis] + (want - now[axis]) * stiff) * damp;
        now[axis] += speed[axis];
    }

    static View of(int id, float delta) {
        Drape d = ALL.get(id);
        if (d == null) return STILL;
        float[] v = new float[AXES];
        for (int i = 0; i < AXES; i++) v[i] = MathHelper.lerp(delta, d.last[i], d.now[i]);
        return new View(v[BACK], v[SIDE], v[LIFT], v[WIND], v[BANK], v[BEAT], v[POWER]);
    }
}
