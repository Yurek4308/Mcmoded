package ua.shadowself.client;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.EntityRenderer;
import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import ua.shadowself.NightTrain;
import ua.shadowself.Stars;
import ua.shadowself.UnderBed;
import ua.shadowself.Wonder;

import java.util.HashMap;
import java.util.Map;

/** Усі дива, що живуть недовго: кожне малюється по-своєму, а спільне в них те, що вони з рідкої тіні. */
final class WonderRenderer extends EntityRenderer<Wonder> {
    private static final int PALE = 0xCFEFFF, AMBER = 0xFFC76A, STAR = 0xFFE7A4;
    private static final Map<Integer, GuestRenderer.Self> SELVES = new HashMap<>();

    WonderRenderer(EntityRendererFactory.Context ctx) {
        super(ctx);
        shadowRadius = 0;
    }

    static void clear() {
        SELVES.clear();
    }

    @Override
    public Identifier getTexture(Wonder e) {
        return ShadowEntityRenderer.SILHOUETTE;
    }

    private static float ease(float t) {
        t = MathHelper.clamp(t, 0, 1);
        return t * t * (3 - 2 * t);
    }

    /** Стале випадкове число від 0 до 1. */
    private static float rnd(int seed, int k) {
        int h = seed * 73856093 ^ k * 19349663;
        h ^= h >>> 13;
        h *= 1274126177;
        return ((h ^ h >>> 16) & 0xFFFF) / 65535f;
    }

    @Override
    public void render(Wonder e, float yaw, float delta, MatrixStack m, VertexConsumerProvider buffers, int light) {
        float time = e.age + delta + e.getId() % 97 * 7;
        m.push();
        switch (e.kind()) {
            case STAR -> star(e, delta, time, m, buffers);
            case IMP -> imp(e, delta, time, m, buffers, light, false);
            case CAR -> car(e, delta, time, m, buffers, light);
            case UNDER -> under(e, delta, time, m, buffers, light);
            case STRANGER -> stranger(e, delta, m, buffers, light);
            case FEAR -> fear(e, delta, time, m, buffers, light);
            case CACHE -> cache(e, delta, time, m, buffers, light);
            case PALSY -> palsy(e, delta, time, m, buffers, light);
            case HIDER -> hider(e, delta, time, m, buffers, light);
        }
        m.pop();
    }

    // ---- Зірка ----

    private static void star(Wonder e, float delta, float time, MatrixStack m, VertexConsumerProvider buffers) {
        float since = e.since + delta;
        if (e.stage() == 0) { // летить: голова, хвіст і бризки
            float k = MathHelper.clamp((e.shown + delta) / Stars.FALLS, 0, 1), u = (float) Math.pow(k, 1.25), a = e.getYaw() * MathHelper.RADIANS_PER_DEGREE;
            float[] from = {MathHelper.cos(a) * 74, 96, MathHelper.sin(a) * 74};
            Metal.draw(m, buffers, Liquid.BRIGHT, 1, o -> {
                float[] head = {from[0] * (1 - u), from[1] * (1 - u) + 0.4f, from[2] * (1 - u)};
                float[] was = head;
                for (int i = 1; i <= 16; i++) {
                    float t = Math.max(0, u - i * 0.022f);
                    float[] next = {from[0] * (1 - t), from[1] * (1 - t) + 0.4f, from[2] * (1 - t)};
                    float fade = 1 - i / 17f;
                    o.beam(was, next, 1.7f * fade + 0.1f, i < 5 ? 0xFFF7DC : i < 10 ? STAR : 0xB99CFF, fade * fade * Math.min(1, k * 8));
                    was = next;
                }
                o.spot(head, 7, STAR, 0.7f);
                o.spot(head, 2.6f, 0xFFFFFF, 1);
                for (int i = 0; i < 14; i++) {
                    float t = u - 0.02f * i - 0.01f * MathHelper.sin(time + i), w = 1.4f * MathHelper.sin(time * 0.7f + i * 2.1f);
                    if (t > 0) o.spot(new float[]{from[0] * (1 - t) + w, from[1] * (1 - t) + w * 0.6f, from[2] * (1 - t) - w}, 0.8f - 0.04f * i, 0xFFE9B0, 0.7f);
                }
            });
            return;
        }
        boolean held = e.stage() == 2, gone = e.stage() == 3;
        float fade = gone ? 1 - ease(since / 24) : 1, burst = e.stage() == 1 ? 1 - ease(since / 26) : 0, size = (held ? 0.62f : 0.85f) * (gone ? 1 + 0.8f * ease(since / 24) : 1), beat = 0.9f + 0.1f * MathHelper.sin(time * 0.17f);
        if (fade <= 0.01f) return;
        float hover = held ? 0 : 0.42f + 0.07f * MathHelper.sin(time * 0.08f);
        jewel(m, buffers, 0, hover, 0, size * beat, STAR, fade, time);
        if (!held) Metal.draw(m, buffers, Liquid.BRIGHT, 1, o -> { // стовп світла, щоб здалеку бачити
            for (int i = 0; i < 6; i++) o.beam(new float[]{0, hover + i * 5, 0}, new float[]{0, hover + i * 5 + 5, 0}, 0.75f - i * 0.05f, STAR, (0.34f - i * 0.05f) * fade * beat);
            for (int i = 0; i < 9; i++) {
                float t = (time * 0.012f + i / 9f) % 1, w = i * 2.4f + time * 0.03f;
                o.spot(new float[]{MathHelper.cos(w) * 0.5f, t * 3.2f, MathHelper.sin(w) * 0.5f}, 0.16f * (1 - t), 0xFFF6D8, fade);
            }
            if (burst > 0.01f) for (int i = 0; i < 26; i++) {
                float w = i * MathHelper.TAU / 26, far = 6.5f * (1 - burst);
                o.beam(new float[]{MathHelper.cos(w) * far * 0.6f, 0.15f, MathHelper.sin(w) * far * 0.6f}, new float[]{MathHelper.cos(w) * far, 0.15f + 0.4f * burst, MathHelper.sin(w) * far}, 0.3f * burst, 0xFFF0C0, burst);
            }
        });
    }

    /** Сама зірочка: п'ять променів навколо ясного серця, трохи хитається. */
    static void jewel(MatrixStack m, VertexConsumerProvider buffers, float x, float y, float z, float size, int color, float power, float time) {
        Metal.draw(m, buffers, Liquid.BRIGHT, 1, o -> {
            float turn = time * 0.018f, tilt = 0.35f * MathHelper.sin(time * 0.05f);
            for (int k = 0; k < 2; k++) for (int i = 0; i < 5; i++) {
                float a = i * MathHelper.TAU / 5 + (k == 1 ? MathHelper.TAU / 10 : 0) + tilt, far = size * (k == 0 ? 0.42f : 0.2f), up = MathHelper.cos(a) * far, out = MathHelper.sin(a) * far;
                float[] tip = {x + MathHelper.cos(turn) * out, y + up, z + MathHelper.sin(turn) * out};
                o.beam(new float[]{x, y, z}, tip, size * (k == 0 ? 0.17f : 0.1f), k == 0 ? 0xFFFFFF : color, power * 0.95f);
                o.spot(tip, size * 0.13f, color, power * 0.8f);
            }
            o.spot(new float[]{x, y, z}, size * 1.5f, color, power * 0.42f);
            o.spot(new float[]{x, y, z}, size * 0.52f, 0xFFFFFF, power);
        });
    }

    // ---- Злодюжка ----

    private static Vector3f v(double x, double y, double z) {
        return new Vector3f((float) x, (float) y, (float) z);
    }

    private static void limb(Liquid q, float r0, float r1, Vector3f... p) {
        float[] r = new float[p.length];
        for (int i = 0; i < p.length; i++) r[i] = MathHelper.lerp(i / (p.length - 1f), r0, r1);
        q.tube(p, r, 6, 0.98f, 0.98f, 0.03f);
    }

    /** Пара очей; look - куди дивляться, у власних осях. */
    private static void eyes(MatrixStack m, VertexConsumerProvider buffers, float y, float z, float apart, float size, int color, float open) {
        if (open < 0.05f) return;
        Metal.draw(m, buffers, Liquid.BRIGHT, 1, o -> {
            for (int s = -1; s <= 1; s += 2) {
                float[] c = {apart * s, y, z};
                o.spot(c, size * 3.4f, color, 0.4f * open);
                o.spot(c, size * 1.5f, color, open);
                o.spot(c, size * 0.8f, 0xFFFFFF, open);
            }
        });
    }

    private static float blink(Wonder e, float time) {
        return (time + rnd(e.getId(), 3) * 90) % 84 < 4 ? 0.1f : 1;
    }

    private static void imp(Wonder e, float delta, float time, MatrixStack m, VertexConsumerProvider buffers, int light, boolean sack) {
        float grow = ease((e.shown + delta) / 16) * (e.stage() >= 2 && !sack ? 1 - ease((e.since + delta) / 18) : 1);
        m.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(-MathHelper.lerpAngleDegrees(delta, e.prevYaw, e.getYaw())));
        double dx = e.getX() - e.prevX, dz = e.getZ() - e.prevZ;
        float run = Math.min(1, (float) Math.sqrt(dx * dx + dz * dz) * 7), step = time * 0.62f;
        boolean holds = e.stage() == 1 && !sack;
        Liquid.draw(m, buffers, light, time, 0.8f, 1, q -> q.puddle(0, 0.03f, 0, 0.34f + 0.3f * (1 - grow), 0.95f));
        if (grow < 0.04f) return;
        m.scale(1 + 0.5f * (1 - grow), grow, 1 + 0.5f * (1 - grow));
        float hop = Math.abs(MathHelper.sin(step)) * 0.09f * run, lean = 0.16f * run;
        Liquid.draw(m, buffers, light, time, 0.9f, 1, q -> {
            // Тулуб-крапля з гострою маківкою
            q.orb(0, 0.42f + hop, lean * 0.4f, 0.2f, 0.98f);
            q.orb(0, 0.68f + hop, lean, 0.165f, 0.98f);
            for (int s = -1; s <= 1; s += 2) {
                float g = MathHelper.sin(step + (s > 0 ? 0 : MathHelper.PI)), lift = Math.max(0, MathHelper.cos(step + (s > 0 ? 0 : MathHelper.PI))) * 0.12f * run;
                limb(q, 0.055f, 0.04f, v(0.09 * s, 0.32 + hop, 0), v(0.11 * s, 0.17 + lift, 0.13 * g * run + 0.04), v(0.11 * s, 0.03 + lift, 0.2 * g * run), v(0.11 * s, 0.03 + lift, 0.2 * g * run + 0.08));
                if (holds) limb(q, 0.045f, 0.03f, v(0.15 * s, 0.5 + hop, 0.02), v(0.24 * s, 0.78 + hop, 0.03), v(0.14 * s, 1.08 + hop, 0));
                else limb(q, 0.045f, 0.03f, v(0.15 * s, 0.5 + hop, 0.02), v(0.25 * s, 0.4 + hop, -0.1 * g * run), v(0.22 * s, 0.33 + hop, 0.2 * -g * run + 0.1));
                limb(q, 0.05f, 0.008f, v(0.09 * s, 0.76 + hop, lean), v(0.15 * s, 0.88 + hop, lean - 0.03), v(0.17 * s, 0.98 + hop, lean - 0.1 - 0.05 * run));
            }
            limb(q, 0.05f, 0.012f, v(0, 0.36 + hop, -0.14), v(0.04 * MathHelper.sin(time * 0.3f), 0.36 + hop, -0.32), v(0.1 * MathHelper.sin(time * 0.3f - 0.8f), 0.46 + hop, -0.5));
            if (sack) q.orb(0, 0.62f + hop, -0.26f, 0.23f + 0.012f * MathHelper.sin(time * 0.4f), 0.98f);
        });
        eyes(m, buffers, 0.7f + hop, lean + 0.155f, 0.062f, 0.036f, sack ? 0xB8E6FF : AMBER, blink(e, time));
    }

    // ---- Потяг ----

    private void car(Wonder e, float delta, float time, MatrixStack m, VertexConsumerProvider buffers, int light) {
        double way = NightTrain.way(e.clock() + delta, e.leave()), fast = way - NightTrain.way(e.clock() + delta - 1, e.leave());
        float up = ease((float) ((way + NightTrain.FROM) / 14 + 0.05)) * (1 - ease((float) ((way - 46) / 16)));
        if (up < 0.02f) return;
        Vec3d cam = dispatcher.camera.getPos(), at = NightTrain.at(e.stop(), e.getYaw(), e.what(), way);
        Vec3d off = at.subtract(e.getLerpedPos(delta)); // годинник точніший за проміжну позицію
        m.translate(off.x, off.y, off.z);
        double floor = at.y;
        m.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(-e.getYaw()));
        float roll = (float) (way / 0.5), sway = 0.012f * MathHelper.sin(time * 0.21f + e.what() * 1.7f) * Math.min(1, (float) fast * 3 + 0.25f);
        // Замість рейок під колесами тече смуга тіні
        Liquid.draw(m, buffers, light, time, 0.75f, 1, q -> q.sheet(14, 5, 2, 5, (float) (0.01 + fast * 0.2), (s, t, o) -> {
            float z = (s - 0.5f) * 7.6f, edge = 1.05f + 0.13f * MathHelper.sin(z * 1.9f + time * 0.11f) + 0.08f * MathHelper.sin(z * 4.3f - time * 0.17f);
            o.set((t - 0.5f) * 2 * edge, 0.035f + 0.02f * MathHelper.sin(z * 3 + time * 0.3f), z);
        }, (s, t) -> (t < 0.01f || t > 0.99f ? 0.35f : 0.95f) * up));
        m.scale(1, up, 1);
        m.multiply(RotationAxis.POSITIVE_Z.rotation(sway));
        if (e.what() == 0) engine(m, buffers, light, time, roll, (float) fast, cam, floor);
        else coach(e, m, buffers, light, time, roll, cam, floor);
    }

    private static void wheel(Liquid q, float x, float y, float z, float r, float turn) {
        int n = 15;
        Vector3f[] c = new Vector3f[n];
        float[] w = new float[n];
        for (int i = 0; i < n; i++) {
            float a = i * MathHelper.TAU / (n - 1);
            c[i] = v(x, y + MathHelper.sin(a) * r, z + MathHelper.cos(a) * r);
            w[i] = 0.055f;
        }
        q.tube(c, w, 5, 0.98f, 0.98f, 0);
        for (int i = 0; i < 3; i++) {
            float a = -turn + i * MathHelper.PI / 3;
            limb(q, 0.028f, 0.028f, v(x, y + MathHelper.sin(a) * r, z + MathHelper.cos(a) * r), v(x, y, z), v(x, y - MathHelper.sin(a) * r, z - MathHelper.cos(a) * r));
        }
    }

    private static void engine(MatrixStack m, VertexConsumerProvider buffers, int light, float time, float roll, float fast, Vec3d cam, double floor) {
        Slabs.draw(m, buffers, light, time, 0.9f, Liquid.VIOLET, cam, floor - 0.6, b -> {
            b.box(-1.05, 0.72, -3, 1.05, 0.96, 2.9);
            b.both(0.92, 0.96, -3, 1.05, 1.95, -0.85); // будка: боки до вікон
            b.box(-1.05, 0.96, -0.95, 1.05, 1.95, -0.82);
            b.both(0.92, 1.95, -3, 1.05, 2.75, -2.86);
            b.both(0.92, 1.95, -0.98, 1.05, 2.75, -0.82);
            b.box(-1.22, 2.75, -3.15, 1.22, 2.9, -0.6);
            b.box(-1, 2.9, -2.95, 1, 2.99, -0.8);
            b.both(0.55, 0.4, 2.6, 0.85, 0.72, 3.05); // буфери
        });
        Liquid.draw(m, buffers, light, time, 1, 1, q -> {
            // Котел: пузата труба з обручами
            Vector3f[] c = {v(0, 1.72, -0.85), v(0, 1.72, 0.1), v(0, 1.72, 1.1), v(0, 1.72, 2.1), v(0, 1.72, 2.62), v(0, 1.72, 2.8)};
            q.tube(c, new float[]{0.78f, 0.82f, 0.82f, 0.8f, 0.74f, 0.4f}, 16, 0.98f, 0.98f, 0.02f);
            for (int i = 0; i < 3; i++) {
                float z = 0.05f + i * 0.95f;
                q.tube(new Vector3f[]{v(0, 1.72, z), v(0, 1.72, z + 0.09)}, new float[]{0.87f, 0.87f}, 16, 0.98f, 0.98f, 0);
            }
            q.tube(new Vector3f[]{v(0, 2.35, 2.05), v(0, 2.85, 2.05), v(0, 3.15, 2.05), v(0, 3.42, 2.05), v(0, 3.5, 2.05)}, new float[]{0.2f, 0.19f, 0.22f, 0.36f, 0.3f}, 10, 0.98f, 0.98f, 0.05f); // димар
            q.orb(0, 2.58f, 0.75f, 0.3f, 0.98f);
            for (int s = -1; s <= 1; s += 2) {
                for (int i = 0; i < 3; i++) wheel(q, 1.13f * s, 0.62f, -1.9f + i * 1.3f, 0.6f, roll * 0.83f);
                wheel(q, 1.1f * s, 0.4f, 2.2f, 0.36f, roll * 1.3f);
                float a = -roll * 0.83f, rx = MathHelper.cos(a) * 0.32f, ry = MathHelper.sin(a) * 0.32f; // шатун
                limb(q, 0.055f, 0.055f, v(1.24 * s, 0.62 + ry, -1.9 + rx), v(1.24 * s, 0.62 + ry, -0.6 + rx), v(1.24 * s, 0.62 + ry, 0.7 + rx));
                limb(q, 0.06f, 0.05f, v(1.24 * s, 0.62 + ry, 0.7 + rx), v(1.18 * s, 0.74, 2));
                for (int i = 0; i < 4; i++) limb(q, 0.05f, 0.035f, v((0.14 + 0.24 * i) * s, 0.74, 2.95), v((0.1 + 0.3 * i) * s, 0.14, 3.5 - 0.13 * i)); // ґратка попереду
            }
            // Дим не розвіюється, а лягає позаду краплями
            for (int i = 0; i < 11; i++) {
                float t = (time * 0.021f + i / 11f) % 1, w = i * 2.4f;
                q.orb(MathHelper.sin(w + t * 3) * 0.35f * t, 3.55f + t * 2.6f * (1 - 0.4f * Math.min(1, fast * 1.2f)), 2.05f - t * (0.5f + fast * 26 * t), 0.16f + 0.34f * MathHelper.sin(t * MathHelper.PI), 0.9f * (1 - t));
            }
        });
        Metal.draw(m, buffers, Liquid.BRIGHT, 1, o -> { // два бліді ока замість ліхтаря
            float open = time % 130 < 5 ? 0.15f : 1;
            for (int s = -1; s <= 1; s += 2) {
                float[] c = {0.3f * s, 1.86f, 2.92f};
                o.spot(c, 1.25f, PALE, 0.45f * open);
                o.spot(c, 0.42f, PALE, open);
                o.spot(c, 0.2f, 0xFFFFFF, open);
                o.beam(c, new float[]{0.7f * s, 0.7f, 9}, 0.9f, PALE, 0.13f * open);
            }
            o.spot(new float[]{0, 1.25f, -0.75f}, 1.1f, 0x8FEBD8, 0.4f + 0.12f * MathHelper.sin(time * 0.4f)); // топка
        });
    }

    private static void coach(Wonder e, MatrixStack m, VertexConsumerProvider buffers, int light, float time, float roll, Vec3d cam, double floor) {
        int n = e.what();
        Slabs.draw(m, buffers, light, time, 0.8f, Liquid.VIOLET, cam, floor - 0.6, b -> {
            b.box(-1.25, 0.5, -2.8, 1.25, 0.68, 2.8);
            for (int s = 0; s < 2; s++) { // боки: низька стінка, посередині вхід
                b.both(1.13, 0.68, s == 0 ? -2.8 : 0.75, 1.25, 1.32, s == 0 ? -0.75 : 2.8);
                b.both(1.1, 1.32, s == 0 ? -2.8 : 0.7, 1.28, 1.42, s == 0 ? -0.7 : 2.8);
            }
            for (double z : new double[]{-2.74, -1.75, -0.78, 0.78, 1.75, 2.74}) b.both(1.14, 0.68, z - 0.06, 1.25, 2.62, z + 0.06);
            b.box(-1.25, 0.68, -2.8, -0.42, 2.62, -2.69);
            b.box(0.42, 0.68, -2.8, 1.25, 2.62, -2.69);
            b.box(-1.25, 0.68, 2.69, -0.42, 2.62, 2.8);
            b.box(0.42, 0.68, 2.69, 1.25, 2.62, 2.8);
            b.both(1.02, 2.56, -2.8, 1.3, 2.72, 2.8);
            for (double z : new double[]{-2.1, 1.45}) { // лави
                b.both(0.42, 0.95, z, 1.12, 1.06, z + 0.62);
                b.both(0.42, 1.06, z - 0.06, 1.12, 1.62, z + 0.04);
            }
        });
        Liquid.draw(m, buffers, light, time, 0.9f, 1, q -> {
            q.sheet(4, 9, 2, 3, 0.012f, (s, t, o) -> { // дах дугою
                float a = (t - 0.5f) * 2;
                o.set(a * 1.38f, 2.68f + 0.42f * (1 - a * a), (s - 0.5f) * 6);
            }, (s, t) -> 0.98f);
            for (int s = -1; s <= 1; s += 2) for (int i = 0; i < 2; i++) wheel(q, 1.12f * s, 0.4f, -1.9f + i * 3.8f, 0.38f, roll * 1.3f);
            limb(q, 0.07f, 0.07f, v(0, 0.6, 2.8), v(0, 0.52 + 0.03 * MathHelper.sin(time * 0.2f), 3.2), v(0, 0.6, 3.65)); // зчеплення
            for (int i = 0; i < 4; i++) passenger(q, e, n, i, time);
        });
        Metal.draw(m, buffers, Liquid.BRIGHT, 1, o -> {
            float swing = 0.07f * MathHelper.sin(time * 0.13f + n);
            float[] lamp = {swing, 2.32f, 0};
            o.spot(lamp, 2.6f, 0x9FEBE0, 0.26f);
            o.spot(lamp, 0.5f, PALE, 0.9f);
            for (int i = 0; i < 4; i++) {
                if (rnd(n * 31 + 7, i) < 0.28f) continue;
                float[] p = seat(n, i, time);
                float open = (time + rnd(n, i) * 200) % 120 < 4 ? 0.1f : 1, face = i < 2 ? 1 : -1;
                for (int s = -1; s <= 1; s += 2) {
                    float[] c = {p[0] + 0.065f * s, p[1] + 0.66f, p[2] + 0.15f * face};
                    o.spot(c, 0.17f, PALE, 0.45f * open);
                    o.spot(c, 0.06f, 0xFFFFFF, open);
                }
            }
        });
    }

    private static float[] seat(int n, int i, float time) {
        float side = i % 2 == 0 ? 1 : -1;
        return new float[]{0.76f * side, 1.06f + 0.012f * MathHelper.sin(time * 0.1f + i * 2 + n), i < 2 ? -1.72f : 1.82f};
    }

    /** Пасажир: сидить рівно, хитається разом із вагоном; у кого капелюх, у кого клунок. */
    private static void passenger(Liquid q, Wonder e, int n, int i, float time) {
        if (rnd(n * 31 + 7, i) < 0.28f) return; // місце вільне
        float[] p = seat(n, i, time);
        float nod = 0.03f * MathHelper.sin(time * 0.06f + i * 1.9f + n), kind = rnd(n * 17, i + 5), face = i < 2 ? 1 : -1;
        limb(q, 0.2f, 0.12f, v(p[0], p[1], p[2]), v(p[0] + nod * 0.4, p[1] + 0.25, p[2]), v(p[0] + nod, p[1] + 0.48, p[2]));
        q.orb(p[0] + nod, p[1] + 0.66f, p[2], 0.15f, 0.98f);
        for (int s = -1; s <= 1; s += 2) limb(q, 0.06f, 0.05f, v(p[0] + 0.09 * s, p[1] + 0.06, p[2] + 0.1 * face), v(p[0] + 0.1 * s, p[1] + 0.04, p[2] + 0.38 * face), v(p[0] + 0.1 * s, p[1] - 0.34, p[2] + 0.42 * face));
        if (kind < 0.4f) { // циліндр
            q.tube(new Vector3f[]{v(p[0] + nod, p[1] + 0.76, p[2]), v(p[0] + nod, p[1] + 0.785, p[2])}, new float[]{0.24f, 0.24f}, 12, 0.98f, 0.98f, 0);
            q.tube(new Vector3f[]{v(p[0] + nod, p[1] + 0.78, p[2]), v(p[0] + nod, p[1] + 1.02, p[2]), v(p[0] + nod, p[1] + 1.03, p[2])}, new float[]{0.145f, 0.155f, 0.02f}, 10, 0.98f, 0.98f, 0);
        } else if (kind < 0.7f) q.tube(new Vector3f[]{v(p[0] + nod, p[1] + 0.72, p[2]), v(p[0] + nod, p[1] + 0.86, p[2] - 0.05 * face), v(p[0] + nod, p[1] + 1.02, p[2] - 0.2 * face)}, new float[]{0.17f, 0.1f, 0.015f}, 8, 0.98f, 0.98f, 0); // каптур
        else q.orb(p[0], p[1] + 0.16f, p[2] + 0.3f * face, 0.12f, 0.98f); // клунок на колінах
    }

    // ---- Під ліжком ----

    private void under(Wonder e, float delta, float time, MatrixStack m, VertexConsumerProvider buffers, int light) {
        float since = e.since + delta, melt = e.stage() == 3 ? 1 - ease(since / 20) : 1;
        if (melt < 0.03f) return;
        if (e.what() == UnderBed.YOU && e.stage() > 0) {
            Entity own = e.ownerId() == null ? null : e.getWorld().getPlayerByUuid(e.ownerId());
            m.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(0));
            m.scale(0.56f, 0.56f, 0.56f);
            if (own != null) figure(e, delta, m, buffers, light, melt * ease(since / (e.stage() == 1 ? 18 : 1)), 0x3A2C58, 0xE6D4FF, 0.8f, e.stage() == 2 && since % 40 < 34);
            return;
        }
        m.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(-e.getYaw()));
        if (e.stage() == 0) { // самі очі й трохи темряви, що витікає
            Liquid.draw(m, buffers, light, time, 0.7f, 1, q -> q.puddle(0, 0.03f, 0.1f, 0.42f + 0.05f * MathHelper.sin(time * 0.07f), 0.95f));
            float peek = MathHelper.clamp(0.75f + 0.6f * MathHelper.sin(time * 0.021f), 0, 1);
            m.translate(0.1f * MathHelper.sin(time * 0.013f), 0.02f * MathHelper.sin(time * 0.09f), 0.62f);
            eyes(m, buffers, 0.13f, 0, 0.085f, 0.04f, 0xFFE0A0, peek * blink(e, time));
            return;
        }
        if (e.what() == UnderBed.THIEF) {
            m.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(e.getYaw()));
            m.scale(1, melt, 1);
            imp(e, delta, time, m, buffers, light, true);
            return;
        }
        if (e.what() == UnderBed.HAND) {
            hand(e, delta, time, m, buffers, light, melt);
            return;
        }
        // Маленьке страховисько: кругле, вухате й само боїться
        boolean dances = e.stage() == 2;
        float beat = dances ? Math.abs(MathHelper.sin(time * 0.22f)) : 0, tilt = dances ? 0.28f * MathHelper.sin(time * 0.22f) : 0.05f * MathHelper.sin(time * 0.9f), small = melt * (0.6f + 0.4f * ease(since / 14));
        Liquid.draw(m, buffers, light, time, 0.8f, 1, q -> q.puddle(0, 0.03f, 0, 0.3f + 0.2f * (1 - melt), 0.95f));
        m.translate(0, beat * 0.16f, 0);
        m.multiply(RotationAxis.POSITIVE_Z.rotation(tilt));
        m.scale(1, small * (1 - 0.12f * (1 - beat) * (dances ? 1 : 0)), 1);
        Liquid.draw(m, buffers, light, time, 1, 1, q -> {
            q.orb(0, 0.27f, 0, 0.25f, 0.98f);
            for (int s = -1; s <= 1; s += 2) {
                float flap = 0.05f * MathHelper.sin(time * 0.2f + s);
                limb(q, 0.07f, 0.015f, v(0.13 * s, 0.44, 0), v(0.22 * s, 0.6 + flap, -0.02), v(0.2 * s, 0.74 + flap, -0.06));
                limb(q, 0.045f, 0.035f, v(0.22 * s, 0.28, 0.04), v(0.34 * s, dances ? 0.46 + flap : 0.22, 0.1), v(0.36 * s, dances ? 0.6 + flap * 2 : 0.16, 0.16));
                limb(q, 0.06f, 0.05f, v(0.1 * s, 0.1, 0.02), v(0.11 * s, 0.03, 0.1));
            }
        });
        eyes(m, buffers, 0.32f, 0.23f, 0.095f, 0.055f, 0xFFF0C4, blink(e, time));
    }

    /** Рука: виростає з темряви, а тоді тягнеться до того, хто зазирнув. */
    private void hand(Wonder e, float delta, float time, MatrixStack m, VertexConsumerProvider buffers, int light, float melt) {
        Entity p = e.ownerId() == null ? null : e.getWorld().getPlayerByUuid(e.ownerId());
        float since = e.since + delta, reach = e.stage() == 2 ? ease(since / 9) : 0, rise = (e.stage() == 1 ? ease(since / 12) : 1) * melt;
        Vector3f to = v(0, 1.1, 0.9);
        if (p != null) {
            Vec3d d = p.getLerpedPos(delta).add(0, 0.9, 0).subtract(e.getLerpedPos(delta));
            float a = e.getYaw() * MathHelper.RADIANS_PER_DEGREE, c = MathHelper.cos(a), s = MathHelper.sin(a);
            Vector3f far = v(d.x * c + d.z * s, d.y, -d.x * s + d.z * c);
            to.lerp(far, reach);
        }
        to.mul(rise);
        Liquid.draw(m, buffers, light, time, 1.1f, 1, q -> {
            q.puddle(0, 0.03f, 0.2f, 0.75f, 0.96f);
            int n = 12;
            Vector3f[] c = new Vector3f[n];
            float[] r = new float[n];
            for (int i = 0; i < n; i++) {
                float t = i / (n - 1f), bow = MathHelper.sin(t * MathHelper.PI);
                c[i] = new Vector3f(to).mul(t).add(0.22f * bow * MathHelper.sin(time * 0.15f + t * 4), 0.35f * bow, 0.2f * (1 - t));
                r[i] = 0.16f - 0.075f * t + 0.012f * MathHelper.sin(t * 18 - time * 0.5f);
            }
            q.tube(c, r, 9, 0.98f, 0.98f, 0.05f);
            Vector3f palm = c[n - 1], dir = new Vector3f(palm).sub(c[n - 2]).normalize(), side = new Vector3f(dir).cross(0, 1, 0).normalize(), up = new Vector3f(side).cross(dir);
            q.orb(palm.x, palm.y, palm.z, 0.13f, 0.98f);
            float grip = reach * 0.9f;
            for (int f = 0; f < 5; f++) {
                float w = (f - 2) * 0.42f;
                Vector3f a = new Vector3f(dir).mul(MathHelper.cos(w)).add(new Vector3f(side).mul(MathHelper.sin(w)));
                limb(q, 0.045f, 0.01f, new Vector3f(palm).add(new Vector3f(a).mul(0.08f)), new Vector3f(palm).add(new Vector3f(a).mul(0.26f)).add(new Vector3f(up).mul(0.07f - 0.06f * grip)), new Vector3f(palm).add(new Vector3f(a).mul(0.42f - 0.14f * grip)).add(new Vector3f(up).mul(-0.06f - 0.2f * grip)));
            }
        });
    }

    // ---- Постать за склом ----

    private void stranger(Wonder e, float delta, MatrixStack m, VertexConsumerProvider buffers, int light) {
        float melt = e.stage() == 3 ? 1 - ease((e.since + delta) / 28) : ease((e.shown + delta) / 24);
        figure(e, delta, m, buffers, Math.max(light, 0x700070), melt, 0x4A3A72, 0xFFFFFF, 0.5f, false); // у темній шибці має бути видно, чиє це обличчя
    }

    /** Подоба господаря дива: темна, мокра й уважна. */
    private void figure(Wonder e, float delta, MatrixStack m, VertexConsumerProvider buffers, int light, float rise, int tint, int iris, float glow, boolean waves) {
        if (rise <= 0.02f) return;
        GuestRenderer.Self s = SELVES.computeIfAbsent(e.getId(), k -> {
            PlayerEntity p = e.ownerId() == null ? null : e.getWorld().getPlayerByUuid(e.ownerId());
            return p == null ? null : new GuestRenderer.Self((ClientWorld) e.getWorld(), p.getGameProfile());
        });
        if (s == null) return;
        if (SELVES.size() > 5) SELVES.keySet().removeIf(k -> k != e.getId());
        if (s.posed != e.age) {
            s.posed = e.age;
            s.setId(e.getId());
            s.setPos(e.getX(), e.getY(), e.getZ());
            s.prevX = s.lastRenderX = e.prevX;
            s.prevY = s.lastRenderY = e.prevY;
            s.prevZ = s.lastRenderZ = e.prevZ;
            s.age = e.age;
            double dx = e.getX() - e.prevX, dz = e.getZ() - e.prevZ;
            s.limbAnimator.updateLimbs(Math.min(1, (float) Math.sqrt(dx * dx + dz * dz) * 4), 0.4f);
            s.setYaw(e.getYaw());
            s.prevYaw = e.prevYaw;
            s.bodyYaw = s.headYaw = e.getYaw();
            s.prevBodyYaw = s.prevHeadYaw = e.prevYaw;
            s.setOnGround(true);
            if (e.what() != s.waved && e.kind() == Wonder.Kind.STRANGER) {
                if (s.waved >= 0 || e.what() > 0) s.waveAt = e.age;
                s.waved = e.what();
            }
            if (waves && s.age - s.waveAt > 40) s.waveAt = e.age;
        }
        Vector3f at = new Matrix4f(m.peek().getPositionMatrix()).transformPosition(0, 0, 0, new Vector3f());
        MatrixStack own = new MatrixStack();
        own.peek().getPositionMatrix().set(m.peek().getPositionMatrix());
        own.peek().getNormalMatrix().set(m.peek().getNormalMatrix());
        var r = dispatcher.getRenderer(s);
        float yaw = MathHelper.lerpAngleDegrees(delta, e.prevYaw, e.getYaw());
        Drench.pour(s, buffers, new Vec3d(at.x, at.y, at.z), dispatcher.camera.getPos(), light, e.age + delta, rise, glow, tint, iris, out -> r.render(s, yaw, delta, own, out, light));
    }

    // ---- Страх ----

    private void fear(Wonder e, float delta, float time, MatrixStack m, VertexConsumerProvider buffers, int light) {
        float since = e.since + delta;
        boolean loom = e.stage() == 2, seen = e.stage() == 1, dies = e.stage() == 3;
        float left = MathHelper.clamp(e.part(), 0, 1), tall = loom ? ease(since / 9) * (1 - ease((since - 22) / 11)) * 1.35f : ease((e.shown + delta) / 18) * (0.45f + 0.55f * left) * (dies ? 1 - ease(since / 16) : 1);
        if (tall < 0.03f) return;
        m.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(-MathHelper.lerpAngleDegrees(delta, e.prevYaw, e.getYaw())));
        float shake = seen ? 0.05f : 0, x = shake * MathHelper.sin(time * 2.7f), wide = loom ? 1.25f : 0.75f + 0.25f * left;
        int seed = e.what();
        Liquid.draw(m, buffers, light, time, seen ? 1.5f : 0.9f, 1, q -> {
            q.puddle(0, 0.03f, 0, 0.5f + 0.55f * (1 - left) + (dies ? 0.3f : 0), 0.96f);
            int n = 13;
            Vector3f[] c = new Vector3f[n];
            float[] r = new float[n];
            for (int i = 0; i < n; i++) {
                float t = i / (n - 1f), bow = t * t * 0.42f;
                c[i] = v(x + 0.13f * MathHelper.sin(time * 0.09f + t * 3 + seed) * t, t * 2.05f * tall, bow);
                r[i] = wide * (0.34f * (1 - t) * (1 - t) + 0.13f + 0.03f * MathHelper.sin(t * 14 - time * 0.24f));
            }
            q.tube(c, r, 10, 0.98f, 0.98f, 0.03f);
            Vector3f top = c[n - 1];
            q.orb(top.x, top.y + 0.1f, top.z + 0.08f, 0.24f * wide, 0.98f);
            q.tendrils(0, 0, 0, 0.42f * wide, 0.7f * tall, 6, 1.6f, 0.05f, 1);
            for (int s = -1; s <= 1; s += 2) { // довгі руки перед собою
                float w = MathHelper.sin(time * 0.12f + s + seed), open = loom ? 0.75f : 0.32f;
                Vector3f sh = v(0.13 * s + x, 1.62 * tall, 0.26), el = v((0.42 + open * 0.3) * s, (loom ? 1.9 : 1.15 + 0.1 * w) * tall, 0.42), ha = v((open + 0.05 * w) * s, (loom ? 2.25 : 1.2 + 0.18 * w) * tall, loom ? 0.85 : 0.98);
                limb(q, 0.075f, 0.035f, sh, el, ha);
                for (int f = -1; f <= 1; f++) limb(q, 0.026f, 0.004f, ha, v(ha.x + 0.07 * f, ha.y + 0.05, ha.z + 0.14), v(ha.x + 0.1 * f, ha.y - 0.09, ha.z + 0.27));
            }
        });
        int eyes = loom ? 2 : 3 + seed % 3;
        float open = seen ? 1.25f : blink(e, time);
        Metal.draw(m, buffers, Liquid.BRIGHT, 1, o -> {
            float hy = 2.05f * tall + 0.13f, hz = 0.5f + 0.24f * wide;
            for (int i = 0; i < eyes; i++) {
                float ex = loom ? (i * 2 - 1) * 0.1f : (rnd(seed, i) - 0.5f) * 0.3f, ey = loom ? 0 : (rnd(seed, i + 9) - 0.5f) * 0.26f, s = loom ? 0.07f : 0.035f + 0.03f * rnd(seed, i + 20);
                float[] c = {x + ex + 0.13f * MathHelper.sin(time * 0.09f + 3 + seed), hy + ey, hz - Math.abs(ex) * 0.4f};
                o.spot(c, s * 4, seen ? 0xFFF2D0 : 0xFF5A6E, 0.45f * open);
                o.spot(c, s * 1.5f, seen ? 0xFFFFFF : 0xFFB0B8, Math.min(1, open));
            }
        });
    }

    // ---- Сонний параліч ----

    /** Висока, з довгими руками й усмішкою не за розміром. Стоїть у ногах, сидить на грудях, а тоді вливається в того, хто лежить. */
    private void palsy(Wonder e, float delta, float time, MatrixStack m, VertexConsumerProvider buffers, int light) {
        m.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(-MathHelper.lerpAngleDegrees(delta, e.prevYaw, e.getYaw())));
        float since = e.since + delta, laugh = MathHelper.sin(time * 1.55f) * (0.35f + 0.65f * Math.abs(MathHelper.sin(time * 0.11f)));
        int stage = e.stage();
        boolean sits = stage == 2 || stage == 3;
        float in = stage == 3 ? ease(since / ua.shadowself.Palsy.ENTERS) : 0, back = stage == 4 ? ease(since / 12) : stage == 5 ? 1 : 0, sink = stage == 5 ? 1 - ease(since / 20) : 1, close = sits ? ease(since / 58) : 0;
        if (sink < 0.03f) return;
        float grow = 1 + 0.05f * e.what(), roll = 0.12f * e.what() + 0.1f * MathHelper.sin(time * 0.07f);
        // Кожна точка тіла; у третьому стані все стікає до обличчя того, хто лежить
        java.util.function.Function<Vector3f, Vector3f> to = p -> {
            Vector3f o = new Vector3f(p.x, p.y * (sits ? 1 : grow) * sink, p.z - (stage == 2 ? 0 : 0.7f * back));
            if (in > 0) {
                float w = MathHelper.clamp(in * 1.9f - 0.9f * MathHelper.clamp(0.9f - p.z, 0, 1), 0, 1);
                o.lerp(v(0.03 * MathHelper.sin(time + p.y * 6), 0.62, 0.98), w * w * (3 - 2 * w));
            }
            return o;
        };
        float thin = 1 - 0.75f * in, bob = 0.022f * laugh;
        Vector3f head = sits ? v(0.02 * laugh, 0.66 + bob, 0.36 + 0.17 * close) : v(0.03 * MathHelper.sin(time * 0.05f), 1.86 + bob, 0.1), at = to.apply(head);
        float size = (sits ? 0.2f : 0.21f) * (1 - 0.6f * in);
        Liquid.draw(m, buffers, light, time, 0.85f, 1, q -> {
            q.puddle(0, 0.03f, sits ? -0.05f : -0.7f * back, (sits ? 0.52f : 0.42f) * thin, 0.96f);
            Vector3f[] spine = sits ? new Vector3f[]{v(0, 0.2, -0.16), v(0, 0.42, -0.2), v(0, 0.58 + bob, -0.02), v(0, 0.62 + bob, 0.2)} : new Vector3f[]{v(0, 0.92, 0), v(0, 1.2, 0.02), v(0, 1.5 + bob, 0), v(0.01, 1.7 + bob, 0.05)};
            for (int i = 0; i < spine.length; i++) spine[i] = to.apply(spine[i]);
            limb(q, 0.15f * thin, 0.075f * thin, spine);
            q.orb(at.x, at.y, at.z, size, 0.98f);
            for (int s = -1; s <= 1; s += 2) {
                float wave = 0.04f * MathHelper.sin(time * 0.1f + s);
                Vector3f[] leg = sits ? new Vector3f[]{v(0.1 * s, 0.22, -0.12), v(0.4 * s, 0.5, 0.12), v(0.34 * s, 0.03, 0.08)} : new Vector3f[]{v(0.09 * s, 0.94, 0), v(0.12 * s, 0.48, 0.05), v(0.13 * s, 0.02, 0)};
                Vector3f[] arm = sits ? new Vector3f[]{v(0.17 * s, 0.58 + bob, 0.08), v(0.46 * s, 0.5, 0.3), v(0.4 * s, 0.05, 0.62)} : new Vector3f[]{v(0.2 * s, 1.52 + bob, 0), v((0.33 + wave) * s, 1.0, 0.06), v((0.27 + wave) * s, 0.42, 0.16)};
                for (int i = 0; i < 3; i++) {
                    leg[i] = to.apply(leg[i]);
                    arm[i] = to.apply(arm[i]);
                }
                limb(q, 0.075f * thin, 0.05f * thin, leg);
                limb(q, 0.055f * thin, 0.035f * thin, arm);
                Vector3f hand = arm[2];
                for (int f = -1; f <= 2; f++) { // пальці задовгі
                    float tap = 0.03f * MathHelper.sin(time * 0.4f + f * 1.3f);
                    limb(q, 0.02f * thin, 0.003f, hand, sits ? v(hand.x + 0.045 * f, hand.y + 0.05 + tap, hand.z + 0.1) : v(hand.x + 0.03 * f, hand.y - 0.1, hand.z + 0.03), sits ? v(hand.x + 0.07 * f, hand.y - 0.01, hand.z + 0.24) : v(hand.x + 0.045 * f, hand.y - 0.27 - tap, hand.z + 0.05));
                }
            }
            for (int i = 0; i < 9; i++) { // волосся стікає
                float w = -2.4f + i * 0.6f, dx = MathHelper.sin(w) * size * 0.85f, dz = -MathHelper.cos(w) * size * 0.7f;
                limb(q, 0.035f * thin, 0.004f, v(at.x + dx * 0.7, at.y + size * 0.6, at.z + dz * 0.6), v(at.x + dx * 1.15, at.y - size * 0.3, at.z + dz), v(at.x + dx * 1.2, at.y - (sits ? 0.28 : 0.52) + 0.02 * MathHelper.sin(time * 0.13f + i), at.z + dz * 1.1));
            }
        });
        if (in > 0.75f) return;
        boolean shy = stage >= 4;
        float open = shy ? 1.35f : (time % 90 < 4 ? 0.1f : 1), c = MathHelper.cos(roll), s0 = MathHelper.sin(roll);
        Metal.draw(m, buffers, Liquid.BRIGHT, 1, o -> { // обличчя: очі й усмішка від вуха до вуха
            for (int s = -1; s <= 1; s += 2) {
                float ex = 0.42f * size * s, ey = 0.16f * size;
                float[] eye = {at.x + ex * c - ey * s0, at.y + ex * s0 + ey * c, at.z + size * 0.93f};
                o.spot(eye, size * 0.85f * open, 0xB9C8FF, 0.4f);
                o.spot(eye, size * 0.36f * open, 0xFFFFFF, 1);
            }
            int n = shy ? 6 : 12;
            float[] was = null;
            for (int i = 0; i <= n; i++) {
                float t = i / (float) n * 2 - 1, wide = shy ? 0.13f : 0.72f + 0.06f * laugh, mx, my;
                if (shy) { // круглий рот: «ой»
                    mx = MathHelper.cos(t * MathHelper.PI) * wide * size;
                    my = -0.42f * size + MathHelper.sin(t * MathHelper.PI) * wide * size;
                } else {
                    mx = t * wide * size;
                    my = (-0.62f + 0.42f * t * t) * size;
                }
                float[] now = {at.x + mx * c - my * s0, at.y + mx * s0 + my * c, at.z + size * (0.98f - 0.28f * t * t)};
                if (was != null) o.beam(was, now, size * 0.13f, 0xFFFFFF, 0.95f);
                if (!shy && i % 2 == 1) { // зуби
                    float gap = size * (0.1f + 0.07f * Math.abs(laugh)) * (1 - t * t);
                    o.beam(now, new float[]{now[0] - gap * -s0, now[1] - gap * c, now[2]}, size * 0.07f, 0xEFE6FF, 0.8f);
                }
                was = now;
            }
        });
    }

    // ---- Хованки ----

    /** Лежить тінню дерева. Майже такою, як треба. */
    private void hider(Wonder e, float delta, float time, MatrixStack m, VertexConsumerProvider buffers, int light) {
        float since = e.since + delta;
        if (e.stage() > 0) { // знайшли: підводиться й чемно махає
            float up = ease(since / 14) * (1 - ease((since - 62) / 20));
            figure(e, delta, m, buffers, Math.max(light, 0x500050), up, 0x5A4680, 0xFFE2A8, 0.8f, true);
            return;
        }
        m.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(-e.getYaw()));
        float grown = ease((e.shown + delta) / 20), hum = 0.02f * MathHelper.sin(time * 0.9f) * (time % 150 < 26 ? 1 : 0.15f);
        int seed = e.what();
        Liquid.draw(m, buffers, light, time * 0.25f, 0.18f, 1, q -> {
            for (int i = 0; i < 8; i++) q.puddle(hum * i * 0.3f, 0.02f, 0.05f + i * 0.17f * grown, 0.15f * grown, 0.9f);
            for (int i = 0; i < 7; i++) {
                float w = i * MathHelper.TAU / 6 + seed, d = i == 6 ? 0 : 0.3f;
                q.puddle((MathHelper.cos(w) * d + hum) * grown, 0.021f + i * 0.0006f, (1.62f + MathHelper.sin(w) * d) * grown, (0.3f + 0.07f * rnd(seed, i)) * grown, 0.9f);
            }
        });
        boolean near = e.part() > 0.5f;
        float peek = near ? 0 : MathHelper.clamp(MathHelper.sin(time * 0.045f + seed) * 6 - 4, 0, 1);
        if (peek > 0.05f) Metal.draw(m, buffers, Liquid.BRIGHT, 1, o -> {
            for (int s = -1; s <= 1; s += 2) {
                float[] c = {0.1f * s, 0.07f, 1.6f};
                o.spot(c, 0.34f, 0xFFE2A8, 0.45f * peek);
                o.spot(c, 0.13f, 0xFFFFFF, peek);
            }
        });
    }

    // ---- Схованка ----

    private void cache(Wonder e, float delta, float time, MatrixStack m, VertexConsumerProvider buffers, int light) {
        PlayerEntity p = MinecraftClient.getInstance().player;
        float near = p == null ? 0 : 1 - ease(((float) Math.sqrt(p.squaredDistanceTo(e)) - 7) / 13);
        if (near < 0.03f) return;
        float breath = 1 + 0.12f * MathHelper.sin(time * 0.06f);
        m.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(e.getYaw()));
        Liquid.draw(m, buffers, light, time, 0.9f * near, 1, q -> {
            q.puddle(0, 0.035f, 0, 0.5f * breath * near, 0.9f);
            for (int s = -1; s <= 1; s += 2) { // хрест, як на старих мапах
                Vector3f[] c = new Vector3f[7];
                float[] r = new float[7];
                for (int i = 0; i < 7; i++) {
                    float t = (i / 6f - 0.5f) * 2;
                    c[i] = v(t * 0.62 * near, 0.07 + 0.02 * MathHelper.sin(time * 0.12f + i), t * s * 0.62 * near + 0.05 * MathHelper.sin(i * 1.7f + s));
                    r[i] = 0.07f * (1 - t * t * 0.75f);
                }
                q.tube(c, r, 6, 0.98f, 0.98f, 0.02f);
            }
        });
        float t = (time * 0.014f) % 1;
        Metal.draw(m, buffers, Liquid.BRIGHT, 1, o -> {
            o.spot(new float[]{0, 0.1f + t * 1.6f, 0}, 0.22f * MathHelper.sin(t * MathHelper.PI), 0xFFD98A, near);
            o.spot(new float[]{0, 0.12f, 0}, 0.6f, 0xFFC76A, 0.18f * near * breath);
        });
    }

    /** Кого зараз показано постаттю: для перевірки. */
    static boolean shows(LivingEntity e) {
        return SELVES.containsValue(e);
    }
}
