package ua.shadowself.client;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix3f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import ua.shadowself.ModParticles;
import ua.shadowself.Net;
import ua.shadowself.ShadowData;

import java.util.HashMap;
import java.util.Map;

/** Гравець, що розтікся калюжею: жива крапля з очима, яка тече по підлозі, стінах і стелі. */
public class ShadowPuddle {
    private static class State {
        Direction now, before;
        /** 0..1: скільки вже перетекло на нову поверхню. */
        float flow = 1, lastFlow = 1, speed, lastSpeed;
        Vector3f heading = new Vector3f(0, 0, 1), lastHeading = new Vector3f(0, 0, 1);
        int blink;
        final Pool pool = new Pool();
    }

    private static final Map<Integer, State> STATES = new HashMap<>();

    static void clear() {
        STATES.clear();
    }

    public static Direction surface(AbstractClientPlayerEntity p) {
        if (p == MinecraftClient.getInstance().player) return PuddleCrawl.surface();
        Net.Sync s = Net.CLIENT.get(p.getId());
        return s == null || s.surface() == 0 ? null : Direction.byId(s.surface() - 1);
    }

    static void tick(ClientWorld world) {
        STATES.keySet().removeIf(id -> (Net.CLIENT.get(id) == null || (Net.CLIENT.get(id).flags() & ShadowData.PUDDLE) == 0) && ShadowAnim.get(id, ShadowData.PUDDLE, 1) <= 0);
        for (AbstractClientPlayerEntity p : world.getPlayers()) {
            if ((Net.flags(p) & ShadowData.PUDDLE) == 0) continue;
            State s = STATES.computeIfAbsent(p.getId(), k -> {
                State n = new State();
                n.now = n.before = Direction.DOWN;
                Vec3d look = Vec3d.fromPolar(0, p.getYaw());
                n.heading.set((float) look.x, 0, (float) look.z);
                n.lastHeading.set(n.heading);
                return n;
            });
            Direction d = surface(p);
            if (d != s.now) {
                s.before = s.now;
                s.now = d;
                s.flow = s.lastFlow = 0;
            }
            s.lastFlow = s.flow;
            s.flow = Math.min(1, s.flow + 0.2f);
            Vec3d move = new Vec3d(p.getX() - p.prevX, p.getY() - p.prevY, p.getZ() - p.prevZ);
            s.lastSpeed = s.speed;
            s.speed = MathHelper.lerp(0.35f, s.speed, (float) Math.min(1, move.length() * 4.2));
            s.lastHeading.set(s.heading);
            if (move.lengthSquared() > 0.0009) {
                Vec3d m = move.normalize();
                s.heading.lerp(new Vector3f((float) m.x, (float) m.y, (float) m.z), 0.4f);
                if (s.heading.lengthSquared() < 0.01f) s.heading.set((float) m.x, (float) m.y, (float) m.z);
                s.heading.normalize();
            }
            // Повзе поштовхами: хвиля біжить від голови до хвоста
            s.pool.dome = 0.12f;
            s.pool.touch(0, 0.35f, 0.0045f * MathHelper.sin(p.age * 0.3f), 0.25f);
            if (s.speed > 0.08f) s.pool.touch(0.18f * MathHelper.sin(p.age * 0.9f), 0.45f, 0.012f * MathHelper.sin(p.age * 0.75f), 0.18f);
            if (s.flow < 0.3f) s.pool.touch(0, 0, -0.03f, 0.35f);
            float turn = (float) Math.atan2(s.heading.x, s.heading.z) - (float) Math.atan2(s.lastHeading.x, s.lastHeading.z);
            s.pool.tick(p.age, (float) Math.min(0.5, move.length()), d == Direction.DOWN || d == Direction.UP ? -MathHelper.wrapDegrees(turn * MathHelper.DEGREES_PER_RADIAN) * MathHelper.RADIANS_PER_DEGREE : 0, 0.92f);
            if (s.blink > 0) s.blink--;
            else if (world.random.nextInt(70) == 0) s.blink = 5;
            // Зі стіни й стелі крапає
            if (d != null && d != Direction.DOWN && world.random.nextInt(4) == 0) {
                world.addParticle(ModParticles.DROP, p.getX() + (world.random.nextDouble() - 0.5) * 0.7, p.getY() + (d == Direction.UP ? 0.05 : -0.1), p.getZ() + (world.random.nextDouble() - 0.5) * 0.7, 0, -0.12, 0);
            }
        }
    }

    /** true - намальовано калюжу, звичайна модель не потрібна. */
    public static boolean render(AbstractClientPlayerEntity p, float tickDelta, MatrixStack matrices, VertexConsumerProvider buffers, int light) {
        float k = ShadowAnim.get(p.getId(), ShadowData.PUDDLE, tickDelta);
        State s = STATES.get(p.getId());
        if (k < 0.35f || s == null) return false;
        float time = p.age + tickDelta, grow = MathHelper.clamp((k - 0.3f) / 0.7f, 0, 1);
        float flow = MathHelper.lerp(tickDelta, s.lastFlow, s.flow), speed = MathHelper.lerp(tickDelta, s.lastSpeed, s.speed);
        Vector3f heading = new Vector3f(s.lastHeading).lerp(s.heading, tickDelta);
        // Перетікання: на старій поверхні пляма стискається, на новій розростається
        if (flow < 1) blob(p, s, s.before, heading, grow * (1 - flow), speed, false, time, matrices, buffers, light);
        blob(p, s, s.now, heading, grow * (0.35f + 0.65f * flow), speed, true, time, matrices, buffers, light);
        return true;
    }

    private static void blob(AbstractClientPlayerEntity p, State s, Direction d, Vector3f heading, float size, float speed, boolean eyes,
                             float time, MatrixStack matrices, VertexConsumerProvider buffers, int light) {
        if (size < 0.03f) return;
        if (d == null) { // у повітрі - витягнута крапля
            matrices.push();
            matrices.translate(0, 0.12f, 0);
            Vector3f dir = new Vector3f(heading);
            Liquid.draw(matrices, buffers, light, time, 0.8f, 1, q -> {
                int n = 9;
                Vector3f[] c = new Vector3f[n];
                float[] r = new float[n];
                for (int i = 0; i < n; i++) {
                    float t = i / (n - 1f);
                    c[i] = new Vector3f(dir).mul(0.3f - t * (0.7f + speed * 0.9f)).add(0.04f * MathHelper.sin(time * 0.9f - t * 6) * t, 0, 0.04f * MathHelper.cos(time * 0.8f - t * 6) * t);
                    r[i] = size * 0.34f * MathHelper.sqrt(Math.max(0, MathHelper.sin(0.12f + (1 - t) * 1.9f) * (1 - t * 0.75f))) * (t == 0 ? 0.25f : 1);
                }
                q.tube(c, r, 9, 0.98f, 0.9f, 0.06f);
            });
            matrices.pop();
            return;
        }
        Vector3f up = new Vector3f(-d.getOffsetX(), -d.getOffsetY(), -d.getOffsetZ());
        Vector3f z = new Vector3f(heading).sub(new Vector3f(up).mul(heading.dot(up)));
        if (z.lengthSquared() < 0.02f) z.set(Math.abs(up.y) > 0.5f ? 0 : 0, Math.abs(up.y) > 0.5f ? 0 : 1, Math.abs(up.y) > 0.5f ? 1 : 0);
        z.normalize();
        Vector3f x = up.cross(z, new Vector3f());
        matrices.push();
        matrices.translate(d.getOffsetX() * 0.295, d == Direction.UP ? 0.195 : d == Direction.DOWN ? 0.005 : 0.1, d.getOffsetZ() * 0.295);
        matrices.multiply(new Quaternionf().setFromNormalized(new Matrix3f(x, up, z)));
        float wide = size * (0.92f - 0.2f * speed), longer = size * (0.92f + 0.42f * speed);
        float delta = MathHelper.clamp(time - p.age, 0, 1);
        matrices.push();
        matrices.scale(size, Math.min(1, size * 1.3f), size);
        Liquid.draw(matrices, buffers, light, time, 0.75f, 1, q -> q.pool(s.pool, 0, time, delta, 0.98f));
        matrices.pop();
        Liquid.draw(matrices, buffers, light, time, 0.75f, 1, q -> {
            // Щупальця, якими вона себе тягне
            for (int i = 0; i < 7; i++) {
                float w = (i - 3) * 0.42f, reach = (0.16f + 0.42f * speed) * size * (0.75f + 0.35f * MathHelper.sin(time * 0.33f + i * 2.1f));
                Vector3f[] c = new Vector3f[7];
                float[] r = new float[7];
                for (int j = 0; j < 7; j++) {
                    float t = j / 6f, bend = w + 0.35f * t * MathHelper.sin(time * 0.21f + i * 1.7f);
                    c[j] = new Vector3f(MathHelper.sin(bend) * (wide * 0.8f + reach * t), 0.03f + 0.045f * MathHelper.sin(t * 3.1f), MathHelper.cos(bend) * (longer * 0.86f + reach * t));
                    r[j] = 0.075f * size * (1 - t * 0.9f);
                }
                q.tube(c, r, 6, 0.98f, 0.92f, 0.05f);
            }
            if (speed > 0.08f) for (int i = -2; i <= 2; i++) { // розмазаний слід
                Vector3f[] c = new Vector3f[9];
                float[] r = new float[9];
                for (int j = 0; j < 9; j++) {
                    float t = j / 8f;
                    c[j] = new Vector3f(i * 0.2f * wide * (1 - t * 0.6f) + 0.06f * MathHelper.sin(time * 0.4f - t * 6 + i), 0.02f, -longer * 0.75f - t * 1.5f * speed);
                    r[j] = 0.08f * size * (1 - t) + 0.004f;
                }
                q.tube(c, r, 5, 0.96f, 0.15f, 0.07f);
            }
        });
        if (eyes) eyes(s, matrices, buffers, size, longer);
        matrices.pop();
    }

    /** Очі лежать на опуклому переді краплі й кліпають. */
    private static void eyes(State s, MatrixStack matrices, VertexConsumerProvider buffers, float size, float longer) {
        VertexConsumer out = buffers.getBuffer(ShadowGearFeature.EYES);
        MatrixStack.Entry e = matrices.peek();
        float open = s.blink > 0 ? Math.abs(s.blink - 2.5f) / 2.5f : 1, half = 0.4f * size, z = longer * 0.42f;
        // Очі займають v від 0.198 до 0.227 текстури обличчя: стискаємо навколо їхньої середини
        float mid = 0.2125f, near = z - half * 0.8f, far = z + half * 1.2f;
        float[][] c = {{half, far, 0.125f, 0.125f, 0.09f}, {-half, far, 0.25f, 0.125f, 0.09f}, {-half, near, 0.25f, 0.25f, 0.155f}, {half, near, 0.125f, 0.25f, 0.155f}};
        for (int side = 0; side < 2; side++) for (int i = 0; i < 4; i++) {
            float[] v = c[side == 0 ? i : 3 - i];
            float tex = mid + (v[3] - mid) / Math.max(0.12f, open);
            out.vertex(e.getPositionMatrix(), v[0], v[4] * Math.min(1, size * 1.2f) + 0.03f, v[1]).color(255, 255, 255, 255).texture(v[2], MathHelper.clamp(tex, 0.126f, 0.249f))
                    .overlay(OverlayTexture.DEFAULT_UV).light(Liquid.BRIGHT).normal(e, 0, 1, 0);
        }
    }
}
