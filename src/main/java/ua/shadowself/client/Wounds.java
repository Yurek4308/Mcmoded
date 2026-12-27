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
    private record Cut(int kind, float side, float height, float tilt, float size, int stage, int seed, int life, int born) {
    }

    private static class Body {
        final List<Cut> cuts = new ArrayList<>();
        float push, yaw;
        int tripped = -100;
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

    static void hit(LivingEntity e, float yaw, int kind, int stage, int seed, float tilt, boolean low, boolean heavy, boolean trip) {
        Body b = BODIES.computeIfAbsent(e.getId(), k -> new Body());
        b.yaw = yaw;
        b.push = heavy ? 26 : 14;
        b.struck = clock;
        if (trip && e.getMaxHealth() < 100 && clock - b.tripped > 24) b.tripped = clock;
        if (b.cuts.size() >= 6) b.cuts.remove(0);
        // Мітка лежить з того боку, звідки прийшов удар, і далі повертається разом із тілом; нова не лягає просто на стару
        float side = 0, height = 0;
        for (int i = 0; i < 6; i++) {
            side = MathHelper.wrapDegrees(yaw + 180 - e.bodyYaw) + (e.getRandom().nextFloat() - 0.5f) * 60;
            height = low ? 0.1f + e.getRandom().nextFloat() * 0.2f : 0.38f + e.getRandom().nextFloat() * 0.44f;
            boolean free = true;
            for (Cut c : b.cuts) free &= Math.abs(c.height - height) * e.getHeight() > 0.24f || Math.abs(MathHelper.wrapDegrees(c.side - side)) > 45;
            if (free) break;
        }
        b.cuts.add(new Cut(kind, side, height, tilt + (e.getRandom().nextFloat() - 0.5f) * 0.5f, (heavy ? 1.35f : 0.95f) * (0.88f + 0.24f * e.getRandom().nextFloat()), stage, seed, heavy ? 130 : 90, clock));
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
        float t = clock - b.struck + tickDelta, down = clock - b.tripped + tickDelta;
        if (down >= 0 && down < 25) { // підсікли: падає навзнак, лежить і підводиться
            float k = MathHelper.clamp(down / 4.5f, 0, 1), up = MathHelper.clamp((down - 17) / 7, 0, 1);
            k = k * k * (1 + 0.12f * MathHelper.sin(Math.max(0, down - 4.5f) * 1.1f) * (float) Math.exp(-Math.max(0, down - 4.5f) * 0.4f)) * (1 - up * up * (3 - 2 * up));
            matrices.translate(0, e.getWidth() * 0.32f * k, 0);
            matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(-b.yaw));
            matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(84 * k));
            matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(b.yaw));
            return;
        }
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
                float t = clock - c.born + delta, left = MathHelper.clamp((c.life - t) / 30, 0, 1), size = c.size * Math.min(1.5f, 0.55f + w * 0.6f);
                m.push();
                m.translate(0, h * c.height, 0);
                m.multiply(RotationAxis.NEGATIVE_Y.rotationDegrees(c.side));
                m.translate(0, 0, near + 0.03f);
                Metal.draw(m, buffers, Liquid.BRIGHT, 1, o -> Impact.mark(o, c.kind, c.stage, c.seed, t, left, size, c.tilt));
                m.pop();
            }
            m.pop();
        }
    }
}
