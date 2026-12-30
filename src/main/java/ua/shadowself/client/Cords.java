package ua.shadowself.client;

import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import org.joml.Vector3f;
import ua.shadowself.Net;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

/** Нитки ляльковода: п'ять рідких струн від хреста в руці до голови, рук і ніг ляльки. Кожен замах пробігає ними хвилею. */
public final class Cords {
    private static final class Tie {
        final int owner, doll;
        int age, cut = -1, pluck = -100;

        Tie(int owner, int doll) {
            this.owner = owner;
            this.doll = doll;
        }
    }

    private static final Map<Long, Tie> ALL = new HashMap<>();
    /** Голова, руки, ноги: скільки вбік і яка частка зросту. */
    private static final float[][] KNOTS = {{0, 1.02f}, {0.95f, 0.62f}, {-0.95f, 0.62f}, {0.42f, 0.2f}, {-0.42f, 0.2f}};

    private Cords() {
    }

    static void clear() {
        ALL.clear();
    }

    static void receive(Net.Strings m) {
        long key = (long) m.owner() << 32 | m.doll();
        if (m.on()) ALL.put(key, new Tie(m.owner(), m.doll()));
        else if (ALL.get(key) != null) ALL.get(key).cut = 0;
    }

    static void pluck(Net.Fx m) {
        for (Tie t : ALL.values()) if (t.owner == m.entity()) t.pluck = t.age;
    }

    /** Скільки ляльок на нитках у цього гравця: для перевірки. */
    public static int count(int owner) {
        int n = 0;
        for (Tie t : ALL.values()) if (t.owner == owner && t.cut < 0) n++;
        return n;
    }

    /** Рука з хрестом тримається перед собою й піднімається з кожним рухом ляльки. */
    static void pose(LivingEntity e, float[] p, float delta) {
        if (ALL.isEmpty() || !(e instanceof PlayerEntity) || e.handSwingProgress > 0) return;
        float w = 0, wave = 99;
        for (Tie t : ALL.values()) if (t.owner == e.getId()) {
            w = Math.max(w, t.cut >= 0 ? 1 - Math.min(1, (t.cut + delta) / 10) : Math.min(1, (t.age + delta) / 8));
            wave = Math.min(wave, t.age + delta - t.pluck);
        }
        if (w <= 0.01f) return;
        float lift = wave < 9 ? 0.55f * MathHelper.sin(wave / 9 * MathHelper.PI) : 0.04f * MathHelper.sin((e.age + delta) * 0.12f);
        Moves.arm(p, Moves.RIGHT_ARM, Moves.ease(w), -1.32f - lift, -0.12f, 0.06f, 0.55f);
    }

    static void tick(MinecraftClient mc) {
        if (mc.isPaused()) return;
        for (Iterator<Tie> i = ALL.values().iterator(); i.hasNext(); ) {
            Tie t = i.next();
            t.age++;
            if (t.cut >= 0 && ++t.cut > 16 || mc.world == null || t.age > 20 && mc.world.getEntityById(t.doll) == null) i.remove();
        }
    }

    static void render(WorldRenderContext ctx) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (ALL.isEmpty() || mc.world == null || ctx.consumers() == null) return;
        float delta = ctx.tickCounter().getTickDelta(false), time = mc.world.getTime() % 100000 + delta;
        for (Tie t : ALL.values()) if (mc.world.getEntityById(t.owner) instanceof PlayerEntity p && mc.world.getEntityById(t.doll) instanceof LivingEntity d) draw(mc, t, p, d, delta, time, ctx.camera().getPos(), ctx.consumers());
    }

    private static void draw(MinecraftClient mc, Tie t, PlayerEntity p, LivingEntity d, float delta, float time, Vec3d cam, VertexConsumerProvider buffers) {
        boolean own = p == mc.player && mc.options.getPerspective().isFirstPerson();
        float body = (float) Math.toRadians(MathHelper.lerpAngleDegrees(delta, p.prevBodyYaw, p.bodyYaw)), look = p.getYaw(delta);
        Vec3d right = Vec3d.fromPolar(0, own ? look + 90 : (float) Math.toDegrees(body) + 90), ahead = Vec3d.fromPolar(0, own ? look : (float) Math.toDegrees(body));
        Vec3d hand = own ? p.getCameraPosVec(delta).add(p.getRotationVec(delta).multiply(0.75)).add(right.multiply(0.42)).subtract(0, 0.3, 0)
                : p.getLerpedPos(delta).add(right.multiply(0.42)).add(ahead.multiply(0.42)).add(0, p.isSneaking() ? 1.05 : 1.32, 0);
        float drop = t.cut >= 0 ? (t.cut + delta) / 16f : 0, fresh = MathHelper.clamp((t.age + delta) / 9, 0, 1), wave = t.age + delta - t.pluck;
        hand = hand.add(0, wave < 8 ? 0.12 * MathHelper.sin(wave / 8 * MathHelper.PI) : 0.015 * MathHelper.sin(time * 0.1f), 0);
        MatrixStack m = new MatrixStack();
        m.translate(hand.x - cam.x, hand.y - cam.y, hand.z - cam.z);
        Vec3d at = d.getLerpedPos(delta).subtract(hand);
        float turn = (float) Math.toRadians(MathHelper.lerpAngleDegrees(delta, d.prevBodyYaw, d.bodyYaw)), wide = d.getWidth() * 0.5f, tall = d.getHeight();
        float size = own ? 0.6f : 1;
        Vector3f r = right.toVector3f(), f = ahead.toVector3f();
        Liquid.draw(m, buffers, Liquid.BRIGHT, time, 1.3f, 0xC9A8FF, 1, q -> {
            if (t.cut < 0) for (int i = 0; i < 2; i++) { // хрест ляльковода
                Vector3f a = i == 0 ? r : f;
                q.tube(new Vector3f[]{new Vector3f(a).mul(-0.17f * size), new Vector3f(), new Vector3f(a).mul(0.17f * size)}, new float[]{0.012f * size, 0.02f * size, 0.012f * size}, 6, 0.98f, 0.98f, 0.02f);
            }
            for (int k = 0; k < 5; k++) {
                Vector3f from = k == 0 ? new Vector3f() : new Vector3f(k < 3 ? r : f).mul((k % 2 == 1 ? 0.16f : -0.16f) * size);
                float side = KNOTS[k][0] * wide;
                Vector3f to = new Vector3f((float) at.x - MathHelper.cos(turn) * side, (float) at.y + tall * KNOTS[k][1], (float) at.z - MathHelper.sin(turn) * side);
                int n = 20;
                Vector3f[] c = new Vector3f[n];
                float[] w = new float[n];
                float far = new Vector3f(to).sub(from).length();
                for (int i = 0; i < n; i++) {
                    float s = i / (n - 1f) * fresh, sag = MathHelper.sin(s * MathHelper.PI);
                    float run = wave < 14 ? 0.16f * MathHelper.sin(s * 22 - wave * 1.9f + k) * sag * (1 - wave / 14) : 0;
                    c[i] = new Vector3f(from).lerp(to, s).add(run * r.x + 0.02f * sag * MathHelper.sin(time * 0.17f + k * 2 + s * 6), sag * (far * 0.035f + 0.02f * k) + run * 0.5f - drop * drop * 2.2f * s, run * r.z);
                    w[i] = (0.0075f + 0.0022f * MathHelper.sin(s * 40 - time * 0.7f + k)) * (1 - drop) * (own ? 0.55f + 0.45f * Math.min(1, s * 5) : 1);
                }
                q.tube(c, w, 4, 0.98f, 0.98f, 0.06f);
                if (fresh >= 1 && t.cut < 0) q.drop(to.x, to.y, to.z, 0.035f, 0.98f);
            }
        });
    }
}
