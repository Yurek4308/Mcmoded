package ua.shadowself.client;

import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.LivingEntity;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import org.joml.Vector3f;
import ua.shadowself.Net;

import java.util.HashMap;
import java.util.Map;

/**
 * Краплі довкола ворога: скільки ударів його зв'язки ще попереду. З кожним ударом одна падає.
 * Коли падає остання, над головою лишається повільний вир: він видихся, саме час.
 */
public final class Beads {
    private static final int AMBER = 0xF2C16A, PALE = 0x9FC2E6;

    private static final class Ring {
        int left, age, spent;
        /** Скільки крапель намальовано: зайві падають одна по одній. */
        float shown, last, tired, lastTired;
        final float[] fall = new float[8];
    }

    private static final class Tie {
        final int one, two, hue;
        int left, age, cut = -1;

        Tie(int one, int two, int hue, int left) {
            this.one = one;
            this.two = two;
            this.hue = hue;
            this.left = left;
        }
    }

    private static final Map<Integer, Ring> RINGS = new HashMap<>();
    private static final Map<Long, Tie> TIES = new HashMap<>();

    private Beads() {
    }

    static void clear() {
        RINGS.clear();
        TIES.clear();
    }

    /** Для перевірки: скільки крапель кружляє довкола когось і чи він видихся. */
    public static int left(int id) {
        Ring r = RINGS.get(id);
        return r == null ? 0 : r.left;
    }

    public static boolean spent(int id) {
        Ring r = RINGS.get(id);
        return r != null && r.spent > 0;
    }

    public static int ties() {
        int n = 0;
        for (Tie t : TIES.values()) if (t.cut < 0) n++;
        return n;
    }

    static void receive(Net.Links m) {
        Ring r = RINGS.computeIfAbsent(m.who(), k -> new Ring());
        for (int i = m.left(); i < Math.min(r.left, r.fall.length); i++) r.fall[i] = 0.01f;
        if (m.left() > r.left) java.util.Arrays.fill(r.fall, 0);
        r.left = Math.min(r.fall.length, m.left());
        r.spent = m.spent();
    }

    static void receive(Net.Bond m) {
        long key = (long) Math.min(m.one(), m.two()) << 32 | Math.max(m.one(), m.two());
        Tie t = TIES.get(key);
        if (m.ticks() > 0) {
            if (t == null || t.cut >= 0) TIES.put(key, new Tie(m.one(), m.two(), m.hue(), m.ticks()));
            else t.left = m.ticks();
        } else if (t != null && t.cut < 0) t.cut = 0;
    }

    static void tick(MinecraftClient mc) {
        if (mc.isPaused()) return;
        RINGS.values().removeIf(r -> {
            r.age++;
            r.last = r.shown;
            r.shown += ((r.left > 0 ? 1 : 0) - r.shown) * 0.25f;
            r.lastTired = r.tired;
            if (r.spent > 0) r.spent--;
            r.tired += ((r.spent > 0 ? 1 : 0) - r.tired) * 0.2f;
            boolean falls = false;
            for (int i = 0; i < r.fall.length; i++) if (r.fall[i] > 0 && r.fall[i] < 1) {
                r.fall[i] = Math.min(1, r.fall[i] + 0.11f);
                falls = true;
            }
            return r.left == 0 && r.spent == 0 && !falls && r.shown < 0.02f && r.tired < 0.02f;
        });
        TIES.values().removeIf(t -> {
            t.age++;
            if (t.cut < 0 && --t.left <= 0) t.cut = 0;
            return t.cut >= 0 && ++t.cut > 14;
        });
    }

    static void render(WorldRenderContext ctx) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (RINGS.isEmpty() && TIES.isEmpty() || mc.world == null || ctx.consumers() == null) return;
        float delta = ctx.tickCounter().getTickDelta(false), time = mc.world.getTime() % 100000 + delta;
        Vec3d cam = ctx.camera().getPos();
        for (Map.Entry<Integer, Ring> en : RINGS.entrySet())
            if (mc.world.getEntityById(en.getKey()) instanceof LivingEntity e && e.squaredDistanceTo(cam) < 48 * 48 && !e.isInvisible() && !(e instanceof ua.shadowself.Hush h && !h.shown()) && !(e instanceof ua.shadowself.Rime r && !r.exposed())) ring(en.getValue(), e, delta, time, cam, ctx.consumers());
        for (Tie t : TIES.values())
            if (mc.world.getEntityById(t.one) instanceof LivingEntity a && mc.world.getEntityById(t.two) instanceof LivingEntity b) tie(t, a, b, delta, time, cam, ctx.consumers());
    }

    private static void ring(Ring r, LivingEntity e, float delta, float time, Vec3d cam, VertexConsumerProvider buffers) {
        Vec3d at = e.getLerpedPos(delta).subtract(cam);
        float wide = e.getWidth() * 0.5f + 0.42f, tall = e.getHeight(), size = MathHelper.clamp(tall / 2.4f, 0.7f, 2.2f), shown = MathHelper.lerp(delta, r.last, r.shown), tired = MathHelper.lerp(delta, r.lastTired, r.tired);
        MatrixStack m = new MatrixStack();
        m.translate(at.x, at.y, at.z);
        int n = Math.max(1, r.left);
        if (shown > 0.02f || r.left > 0) Liquid.draw(m, buffers, Liquid.BRIGHT, time, 1.7f, AMBER, 1, q -> {
            for (int i = 0; i < r.fall.length; i++) {
                float fall = r.fall[i] <= 0 ? 0 : Math.min(1, r.fall[i] + 0.11f * delta);
                if (i >= r.left && (fall <= 0 || fall >= 1)) continue;
                float a = time * 0.115f + i * MathHelper.TAU / Math.max(n, 3), w = wide * (0.55f + 0.45f * Math.max(shown, 0.4f)) + 0.5f * fall;
                float y = tall * 0.62f + 0.09f * MathHelper.sin(time * 0.19f + i * 2) - tall * 0.62f * fall * fall, k = size * (1 - 0.55f * fall);
                float x = MathHelper.cos(a) * w, z = MathHelper.sin(a) * w;
                q.orb(x, y, z, 0.085f * k, 1);
                // Хвостик тягнеться назад по колу
                Vector3f[] p = new Vector3f[6];
                float[] t = new float[6];
                for (int j = 0; j < 6; j++) {
                    float b = a - j * 0.085f;
                    p[j] = new Vector3f(MathHelper.cos(b) * w, y - 0.012f * j, MathHelper.sin(b) * w);
                    t[j] = 0.055f * k * (1 - j / 5.5f);
                }
                q.tube(p, t, 5, 0.9f, 0.15f, 0.09f);
            }
        });
        if (tired > 0.02f) Liquid.draw(m, buffers, Liquid.BRIGHT, time, 1.1f, PALE, 1, q -> {
            float y = tall + 0.24f * size;
            for (int s = 0; s < 2; s++) { // повільний вир над головою
                Vector3f[] p = new Vector3f[16];
                float[] t = new float[16];
                for (int j = 0; j < 16; j++) {
                    float k = j / 15f, a = -time * 0.09f + s * MathHelper.PI + k * 4.4f, w = (0.07f + 0.27f * k) * size * tired;
                    p[j] = new Vector3f(MathHelper.cos(a) * w, y + 0.05f * MathHelper.sin(a * 2 + time * 0.1f), MathHelper.sin(a) * w);
                    t[j] = 0.026f * size * tired * MathHelper.sin((0.1f + 0.85f * k) * MathHelper.PI);
                }
                q.tube(p, t, 5, 0.95f, 0.5f, 0.05f);
            }
            for (int i = 0; i < 4; i++) { // піт крапає
                float t = (time * 0.045f + i * 0.25f) % 1, a = i * 2.4f + 0.7f;
                q.drop(MathHelper.cos(a) * wide * 0.62f, tall * 0.86f * (1 - t * t), MathHelper.sin(a) * wide * 0.62f, 0.035f * size * tired * (1 - 0.5f * t), 0.9f);
            }
        });
    }

    /** Ланцюг: ланка через ланку, провисає, доки двоє поруч, і бринить натягнутий, коли розходяться. */
    private static void tie(Tie t, LivingEntity a, LivingEntity b, float delta, float time, Vec3d cam, VertexConsumerProvider buffers) {
        Vec3d from = a.getLerpedPos(delta).add(0, a.getHeight() * 0.5, 0), to = b.getLerpedPos(delta).add(0, b.getHeight() * 0.5, 0).subtract(from);
        MatrixStack m = new MatrixStack();
        m.translate(from.x - cam.x, from.y - cam.y, from.z - cam.z);
        float far = (float) to.length(), gone = t.cut < 0 ? 0 : Math.min(1, (t.cut + delta) / 14), fresh = MathHelper.clamp((t.age + delta) / 7, 0, 1), loose = MathHelper.clamp(1.25f - far * 0.17f, 0, 1), tight = MathHelper.clamp((far - 5) / 3, 0, 1);
        Vector3f way = to.toVector3f(), side = new Vector3f(way).cross(0, 1, 0);
        if (side.lengthSquared() < 1e-4f) side.set(1, 0, 0);
        side.normalize();
        int n = MathHelper.clamp((int) (far * 3.3f), 5, 46);
        Liquid.draw(m, buffers, Liquid.BRIGHT, time, 1.7f, t.hue, 1, q -> {
            for (int i = 0; i < n; i++) {
                float k = (i + 0.5f) / n;
                if (k > fresh) break;
                if (gone > 0 && Math.abs(k - 0.5f) < gone * 0.5f) continue; // рветься від середини
                float sag = -loose * 1.1f * 4 * k * (1 - k) - gone * gone * 1.6f, hum = tight * 0.05f * MathHelper.sin(time * 2.6f + i * 0.9f) * MathHelper.sin(k * MathHelper.PI);
                Vector3f c = new Vector3f(way).mul(k).add(side.x * hum, sag, side.z * hum), d = new Vector3f(way).normalize().mul(0.2f);
                Vector3f w = i % 2 == 0 ? new Vector3f(side).mul(0.095f) : new Vector3f(0, 0.095f, 0);
                Vector3f[] p = new Vector3f[9];
                float[] r = new float[9];
                for (int j = 0; j < 9; j++) { // ланка - кільце, витягнуте вздовж ланцюга
                    float g = j * MathHelper.TAU / 8;
                    p[j] = new Vector3f(c).add(new Vector3f(d).mul(MathHelper.cos(g))).add(new Vector3f(w).mul(MathHelper.sin(g)));
                    r[j] = 0.034f * (1 - 0.6f * gone);
                }
                q.tube(p, r, 4, 0.98f, 0.98f, 0.05f);
            }
        });
    }
}
