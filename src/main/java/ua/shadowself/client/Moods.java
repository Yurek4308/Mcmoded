package ua.shadowself.client;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.model.ModelPart;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.feature.FeatureRenderer;
import net.minecraft.client.render.entity.feature.FeatureRendererContext;
import net.minecraft.client.render.entity.model.BipedEntityModel;
import net.minecraft.client.render.entity.model.EntityModel;
import net.minecraft.client.render.entity.model.ModelWithHead;
import net.minecraft.client.render.entity.model.SinglePartEntityModel;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.util.math.MathHelper;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import ua.shadowself.Grudge;
import ua.shadowself.Net;

import java.util.HashMap;
import java.util.Map;

/** Що в моба на обличчі: шрами того, хто вернувся, піднятий щит і чистий жах того, хто тікає. */
public final class Moods {
    private static final class Look {
        Net.Temper now;
        float fear, lastFear, low, lastLow, knee, lastKnee;
        int lost;
    }

    private static final Map<Integer, Look> ALL = new HashMap<>();
    /** Скільки шрамів намальовано в останньому кадрі: для перевірки. */
    public static int drawn;

    private Moods() {
    }

    static void clear() {
        ALL.clear();
    }

    static void receive(Net.Temper m) {
        ALL.computeIfAbsent(m.entity(), k -> new Look()).now = m;
    }

    public static int mood(int id) {
        Look l = ALL.get(id);
        return l == null ? 0 : l.now.mood();
    }

    public static int scars(int id) {
        Look l = ALL.get(id);
        return l == null ? 0 : l.now.scars();
    }

    private static boolean afraid(Look l) {
        return l.now.mood() == 1 || l.now.mood() == 2;
    }

    private static float knee(Look l, float delta) {
        float k = MathHelper.lerp(delta, l.lastKnee, l.knee);
        return k * k * (3 - 2 * k);
    }

    static void tick(MinecraftClient mc) {
        if (ALL.isEmpty()) return;
        ALL.entrySet().removeIf(en -> {
            Look l = en.getValue();
            Entity e = mc.world.getEntityById(en.getKey());
            l.lost = e == null ? l.lost + 1 : 0;
            l.lastFear = l.fear;
            l.lastLow = l.low;
            l.lastKnee = l.knee;
            l.knee = MathHelper.clamp(l.knee + (l.now.mood() == 3 ? 0.14f : -0.11f), 0, 1);
            l.fear = MathHelper.clamp(l.fear + (afraid(l) ? 0.16f : -0.08f), 0, 1);
            l.low = MathHelper.clamp(l.low + (l.now.mood() == 2 ? 0.14f : -0.16f), 0, 1);
            if (e != null && afraid(l) && e.age % 3 == 0) { // піт аж бризкає
                double a = e.age * 2.4, r = e.getWidth() * 0.55;
                mc.world.addParticle(ParticleTypes.SPLASH, e.getX() + Math.cos(a) * r, e.getEyeY() + 0.25, e.getZ() + Math.sin(a) * r, Math.cos(a) * 0.1, 0.12, Math.sin(a) * 0.1);
            }
            return l.lost > 60 || l.now.mood() == 0 && l.now.scars() == 0 && l.fear <= 0 && l.low <= 0 && l.knee <= 0;
        });
    }

    /** Дрібно труситься; загнаний ще й осідає. */
    public static void shake(LivingEntity e, MatrixStack m, float delta) {
        Look l = ALL.isEmpty() ? null : ALL.get(e.getId());
        if (l == null) return;
        float knee = knee(l, delta);
        if (knee > 0) m.translate(0, (e.getHeight() > 1.2f && e.getWidth() < 1 ? -0.58f : -0.12f) * knee, 0);
        float k = MathHelper.lerp(delta, l.lastFear, l.fear), t = e.age + delta;
        if (k <= 0) return;
        m.translate(0.022f * k * MathHelper.sin(t * 2.9f), 0, 0.022f * k * MathHelper.cos(t * 3.7f));
    }

    public static void pose(EntityModel<?> model, LivingEntity e, float age) {
        Look l = ALL.isEmpty() ? null : ALL.get(e.getId());
        if (l == null || !(model instanceof BipedEntityModel<?> b)) return;
        float delta = MathHelper.clamp(age - e.age, 0, 1), k = MathHelper.lerp(delta, l.lastFear, l.fear), low = MathHelper.lerp(delta, l.lastLow, l.low);
        float knee = knee(l, delta);
        if (knee > 0) { // навколішках: руки опущені, голова теж
            float sigh = 0.04f * MathHelper.sin(age * 0.09f);
            turn(b.rightLeg, knee, 1.5f, 0.06f, 0);
            turn(b.leftLeg, knee, 1.5f, -0.06f, 0);
            turn(b.rightArm, knee, -0.32f + sigh, 0, 0.14f);
            turn(b.leftArm, knee, -0.32f + sigh, 0, -0.14f);
            b.head.pitch = MathHelper.lerp(knee, b.head.pitch, 0.62f + sigh);
            b.hat.copyTransform(b.head);
            return;
        }
        if (k <= 0) {
            if ((l.now.ways() >> Grudge.Way.STEEL.ordinal() & 1) != 0 && !e.handSwinging && !e.getOffHandStack().isEmpty()) { // щит перед собою
                b.leftArm.pitch = -0.95f + 0.05f * MathHelper.sin(age * 0.1f);
                b.leftArm.yaw = 0.42f;
                b.leftArm.roll = 0;
            }
            return;
        }
        float run = MathHelper.sin(age * 0.9f), shut = MathHelper.sin(age * 1.7f) * 0.05f;
        // Біжить із піднятими руками, а в кутку ховає під ними голову
        turn(b.rightArm, k, MathHelper.lerp(low, -2.75f + 0.35f * run, -2.35f + shut), MathHelper.lerp(low, 0, -0.75f), MathHelper.lerp(low, 0.35f, 0.15f));
        turn(b.leftArm, k, MathHelper.lerp(low, -2.75f - 0.35f * run, -2.3f - shut), MathHelper.lerp(low, 0, 0.75f), MathHelper.lerp(low, -0.35f, -0.15f));
        b.head.pitch = MathHelper.lerp(low * k, b.head.pitch, 0.75f);
        b.hat.copyTransform(b.head);
    }

    private static void turn(ModelPart arm, float k, float pitch, float yaw, float roll) {
        arm.pitch = MathHelper.lerp(k, arm.pitch, pitch);
        arm.yaw = MathHelper.lerp(k, arm.yaw, yaw);
        arm.roll = MathHelper.lerp(k, arm.roll, roll);
    }

    // ---- Шрами ----

    /** Ламані на передній грані голови: частка ширини, частка висоти. */
    private static final float[][][] CUTS = {
            {{0.80f, 0.16f}, {0.71f, 0.38f}, {0.76f, 0.56f}, {0.62f, 0.92f}},
            {{0.06f, 0.70f}, {0.22f, 0.78f}, {0.36f, 0.72f}, {0.47f, 0.84f}},
            {{0.14f, 0.20f}, {0.27f, 0.36f}, {0.21f, 0.52f}, {0.31f, 0.62f}}};

    private static final ModelPart.Cuboid[] BIG = new ModelPart.Cuboid[1];
    private static final Matrix4f PLACE = new Matrix4f();

    static final class Scars<T extends LivingEntity, M extends EntityModel<T>> extends FeatureRenderer<T, M> {
        Scars(FeatureRendererContext<T, M> ctx) {
            super(ctx);
        }

        @Override
        public void render(MatrixStack m, VertexConsumerProvider buffers, int light, T e, float limb, float speed, float delta, float age, float yaw, float pitch) {
            int n = ALL.isEmpty() ? 0 : scars(e.getId());
            boolean friend = n > 0 && mood(e.getId()) == 4;
            if (n == 0 || buffers instanceof Umbra || e.isInvisible()) return;
            M model = getContextModel();
            ModelPart head = Drench.Sight.head(model);
            if (head == null || !head.visible) return;
            boolean strict = !(model instanceof ModelWithHead) && model instanceof SinglePartEntityModel<?>;
            BIG[0] = null;
            boolean[] named = {false};
            head.forEachCuboid(m, (at, path, i, c) -> {
                boolean own = path.endsWith("head") || path.isEmpty();
                if (strict && !path.endsWith("head") || named[0] && !own) return;
                if (BIG[0] != null && own == named[0] && size(c) <= size(BIG[0]) * 1.01f) return;
                named[0] = own;
                BIG[0] = c;
                PLACE.set(at.getPositionMatrix());
            });
            ModelPart.Cuboid c = BIG[0];
            if (c == null) return;
            drawn++;
            if (friend) Metal.draw(new MatrixStack(), buffers, light, 1, o -> band(o, c, e.age + delta));
            Metal.draw(new MatrixStack(), buffers, light, 1, o -> {
                for (int i = 0; i < Math.min(n, CUTS.length); i++) {
                    float[][] cut = CUTS[i];
                    line(o, c, cut, 0.115f, -0.10f, 0xFF3A0E22, 0.1f);
                    line(o, c, cut, 0.045f, -0.16f, 0xFFD9A4FF, 0.9f);
                    if (i == 0) for (int s = 0; s < 3; s++) { // зашивав сам, нашвидкуруч
                        float[] a = cut[s], b = cut[s + 1];
                        float x = (a[0] + b[0]) / 2, y = (a[1] + b[1]) / 2;
                        line(o, c, new float[][]{{x - 0.10f, y - 0.03f}, {x + 0.10f, y + 0.03f}}, 0.05f, -0.20f, 0xFFE8E0D0, 0.25f);
                    }
                }
            });
        }

        private static float[] spot(ModelPart.Cuboid c, float x, float y, float z) {
            Vector3f p = PLACE.transformPosition(new Vector3f(x / 16, (c.minY + (c.maxY - c.minY) * y) / 16, z / 16));
            return new float[]{p.x, p.y, p.z};
        }

        /** Фіолетова стрічка довкола голови, з вузлом і двома кінцями ззаду: на ній видно, що свій. */
        private static void band(Forge.Out o, ModelPart.Cuboid c, float time) {
            float g = 0.62f, x0 = c.minX - g, x1 = c.maxX + g, z0 = c.minZ - g, z1 = c.maxZ + g;
            float[][] round = {{x0, z0}, {x1, z0}, {x1, z1}, {x0, z1}};
            int[] shade = {0xFF8A4FE0, 0xFF6A35B8, 0xFF54289A, 0xFF6A35B8};
            for (int i = 0; i < 4; i++) {
                float[] a = round[i], b = round[(i + 1) % 4];
                for (int j = 0; j < 2; j++) {
                    float up = j == 0 ? 0.13f : 0.24f, low = j == 0 ? 0.24f : 0.31f;
                    float[] p0 = spot(c, a[0], up, a[1]), p1 = spot(c, a[0], low, a[1]), p2 = spot(c, b[0], low, b[1]), p3 = spot(c, b[0], up, b[1]);
                    o.face(p0, p1, p2, p3, j == 0 ? shade[i] : 0xFF3C1C70, 0.35f);
                    o.face(p3, p2, p1, p0, j == 0 ? shade[i] : 0xFF3C1C70, 0.35f);
                }
            }
            float mid = (c.minX + c.maxX) / 2;
            for (int i = 0; i < 2; i++) { // кінці теліпаються
                float side = i == 0 ? -1 : 1, x = mid + side * 0.4f, z = z1 + 0.15f, px = x, py = 0.18f, pz = z;
                for (int k = 1; k <= 4; k++) {
                    float nx = x + side * 0.45f * k + 0.4f * MathHelper.sin(time * 0.16f + k * 0.8f + i), ny = 0.18f + 0.16f * k, nz = z + 0.35f * k + 0.3f * MathHelper.sin(time * 0.21f + k + i * 2);
                    float[] p0 = spot(c, px - 0.75f, py, pz), p1 = spot(c, nx - 0.75f, ny, nz), p2 = spot(c, nx + 0.75f, ny, nz), p3 = spot(c, px + 0.75f, py, pz);
                    o.face(p0, p1, p2, p3, k % 2 == 0 ? 0xFF6A35B8 : 0xFF8A4FE0, 0.35f);
                    o.face(p3, p2, p1, p0, k % 2 == 0 ? 0xFF54289A : 0xFF6A35B8, 0.35f);
                    px = nx;
                    py = ny;
                    pz = nz;
                }
            }
        }

        private static float size(ModelPart.Cuboid c) {
            return (c.maxX - c.minX) * (c.maxY - c.minY) * (c.maxZ - c.minZ);
        }

        private static float[] at(ModelPart.Cuboid c, float x, float y, float lift) {
            Vector3f p = PLACE.transformPosition(new Vector3f((c.minX + (c.maxX - c.minX) * x) / 16, (c.minY + (c.maxY - c.minY) * y) / 16, (c.minZ + lift) / 16));
            return new float[]{p.x, p.y, p.z};
        }

        private static void line(Forge.Out o, ModelPart.Cuboid c, float[][] p, float wide, float lift, int color, float lit) {
            for (int i = 0; i + 1 < p.length; i++) {
                float dx = p[i + 1][0] - p[i][0], dy = p[i + 1][1] - p[i][1], len = MathHelper.sqrt(dx * dx + dy * dy), nx = -dy / len * wide / 2, ny = dx / len * wide / 2;
                float a = p.length == 2 ? 1 : i == 0 ? 0.25f : 1, b = p.length == 2 ? 1 : i + 2 == p.length ? 0.25f : 1; // кінці сходять нанівець
                float[] p0 = at(c, p[i][0] + nx * a, p[i][1] + ny * a, lift), p1 = at(c, p[i][0] - nx * a, p[i][1] - ny * a, lift), p2 = at(c, p[i + 1][0] - nx * b, p[i + 1][1] - ny * b, lift), p3 = at(c, p[i + 1][0] + nx * b, p[i + 1][1] + ny * b, lift);
                o.face(p0, p1, p2, p3, color, lit);
                o.face(p3, p2, p1, p0, color, lit);
            }
        }
    }
}
