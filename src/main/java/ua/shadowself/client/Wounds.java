package ua.shadowself.client;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;
import net.minecraft.util.math.Vec3d;

/** Сліди удару на самому ворогові: світні розрізи, що поволі гаснуть, і хитання від поштовху. */
public final class Wounds {
    private record Cut(float side, float height, float tilt, float length, int stage, int life, int born) {
    }

    private static class Body {
        final List<Cut> cuts = new ArrayList<>();
        float push, yaw;
        int struck = -100;
    }

    private static final Map<Integer, Body> BODIES = new HashMap<>();
    private static int clock;

    private Wounds() {
    }

    static void clear() {
        BODIES.clear();
    }

    public static int count() {
        int n = 0;
        for (Body b : BODIES.values()) n += b.cuts.size();
        return n;
    }

    static void hit(LivingEntity e, float yaw, int which, int stage, boolean heavy) {
        Body b = BODIES.computeIfAbsent(e.getId(), k -> new Body());
        b.yaw = yaw;
        b.push = heavy ? 26 : 14;
        b.struck = clock;
        if (b.cuts.size() >= 4) b.cuts.remove(0);
        float[] tilts = {0.35f, 0.75f, -0.65f, 1.35f};
        // Розріз лежить з того боку, звідки прийшов удар, і далі повертається разом із тілом
        float side = MathHelper.wrapDegrees(yaw + 180 - e.bodyYaw) + (e.getRandom().nextFloat() - 0.5f) * 34;
        b.cuts.add(new Cut(side, 0.5f + e.getRandom().nextFloat() * 0.26f, tilts[which & 3] + (e.getRandom().nextFloat() - 0.5f) * 0.3f, heavy ? 1.3f : 0.9f, stage, heavy ? 90 : 60, clock));
    }

    static void tick(ClientWorld world) {
        clock++;
        for (Iterator<Map.Entry<Integer, Body>> it = BODIES.entrySet().iterator(); it.hasNext(); ) {
            Map.Entry<Integer, Body> m = it.next();
            Body b = m.getValue();
            b.cuts.removeIf(c -> clock - c.born > c.life);
            if (world.getEntityById(m.getKey()) == null || b.cuts.isEmpty() && clock - b.struck > 20) it.remove();
        }
    }

    /** Ворог хитається туди, куди його вдарили, і гойдається назад. */
    public static void sway(LivingEntity e, MatrixStack matrices, float tickDelta) {
        Body b = BODIES.get(e.getId());
        if (b == null) return;
        float t = clock - b.struck + tickDelta;
        if (t > 16 || t < 0) return;
        float angle = b.push * MathHelper.sin(Math.min(MathHelper.PI, t * 0.5f) + Math.max(0, t - 6.28f) * 0.7f) * (float) Math.exp(-t * 0.17f);
        if (e.getMaxHealth() >= 100) angle *= 0.3f;
        if (Math.abs(angle) < 0.2f) return;
        matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(-b.yaw));
        matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(angle));
        matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(b.yaw));
    }

    static void render(ClientWorld world, MatrixStack m, VertexConsumerProvider buffers, Vec3d cam, float delta) {
        for (Map.Entry<Integer, Body> entry : BODIES.entrySet()) {
            Entity found = world.getEntityById(entry.getKey());
            if (!(found instanceof LivingEntity e) || entry.getValue().cuts.isEmpty() || e.isInvisible()) continue;
            Vec3d at = e.getLerpedPos(delta);
            m.push();
            m.translate(at.x - cam.x, at.y - cam.y, at.z - cam.z);
            sway(e, m, delta);
            m.multiply(RotationAxis.NEGATIVE_Y.rotationDegrees(MathHelper.lerpAngleDegrees(delta, e.prevBodyYaw, e.bodyYaw)));
            float w = e.getWidth(), h = e.getHeight(), near = h > w * 1.7f ? w * 0.36f : w * 0.5f; // тонке тіло вужче за свою коробку
            for (Cut c : entry.getValue().cuts) {
                float t = clock - c.born + delta, open = Math.min(1, t / 2.5f), left = MathHelper.clamp((c.life - t) / 24, 0, 1), beat = 0.8f + 0.2f * MathHelper.sin(t * 0.5f);
                Forge.Skin skin = Forge.skin(c.stage);
                float a = c.side * MathHelper.RADIANS_PER_DEGREE, nx = -MathHelper.sin(a), nz = MathHelper.cos(a), tx = MathHelper.cos(a), tz = MathHelper.sin(a), ct = MathHelper.cos(c.tilt), st = MathHelper.sin(c.tilt);
                float len = Math.min(0.62f, 0.34f + w * 0.3f) * c.length * 0.5f * open, thick = 0.032f * left * (0.6f + 0.4f * c.length);
                float cx = nx * (near + 0.03f), cy = h * c.height, cz = nz * (near + 0.03f);
                Metal.draw(m, buffers, Liquid.BRIGHT, left, o -> {
                    int n = 6;
                    float[] last = null, lastUp = null, lastLow = null;
                    for (int i = 0; i <= n; i++) {
                        float k = i / (float) n * 2 - 1, wide = thick * (1 - k * k) + 0.0015f, bow = 0.05f * (1 - k * k); // розріз трохи вигнутий
                        float along = k * len, off = bow, x = along * ct - off * st, y = along * st + off * ct;
                        float[] p = {cx + tx * x, cy + y, cz + tz * x};
                        float[] up = {p[0] - tx * st * wide, p[1] + ct * wide, p[2] - tz * st * wide}, low = {p[0] + tx * st * wide, p[1] - ct * wide, p[2] + tz * st * wide};
                        if (last != null) {
                            o.face(lastUp, up, low, lastLow, skin.core(), 1);
                            o.beam(last, p, 0.16f, skin.glow(), 0.9f * beat);
                            o.beam(last, p, 0.05f, skin.edge(), 0.8f);
                        }
                        last = p;
                        lastUp = up;
                        lastLow = low;
                    }
                    for (int i = 0; i < 3; i++) { // світло крапає з розрізу
                        float f = (t * 0.045f + i * 0.37f) % 1, x = (i - 1) * len * 0.5f;
                        o.spot(new float[]{cx + tx * x * ct, cy + x * st - f * f * 0.55f, cz + tz * x * ct}, 0.075f * (1 - f), skin.edge(), 1 - f);
                    }
                });
            }
            m.pop();
        }
    }
}
