package ua.shadowself.client;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;
import net.minecraft.util.math.Vec3d;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import ua.shadowself.Limbs;
import ua.shadowself.RebelShadow;
import ua.shadowself.RiftShade;

import java.util.HashMap;
import java.util.Map;

/** Усе, що в двоногих істот із рідкої тіні має власну вагу й пам'ять: пасма, калюжа під ногами, розгін, напруга перед ударом. */
final class Vitals {
    private static final Map<Integer, Vitals> ALL = new HashMap<>();
    /** Висота шиї моделі над землею. */
    private static final float NECK = 1.501f;

    final Pool pool = new Pool();
    private Strands hair;
    private int kind = -1;
    /** Поза з останнього кадру: за нею ростуть пасма. */
    float[] pose = stand();
    private float speed, lastSpeed, warn, lastWarn, air, yaw, rank, lastRank;

    static void clear() {
        ALL.clear();
    }

    static Vitals of(LivingEntity e) {
        return ALL.computeIfAbsent(e.getId(), k -> new Vitals());
    }

    static float[] stand() {
        float[] p = new float[Moves.SIZE];
        p[Moves.RIGHT_ARM] = -5;
        p[Moves.LEFT_ARM] = 5;
        p[Moves.RIGHT_ARM + 1] = p[Moves.LEFT_ARM + 1] = 2;
        p[Moves.RIGHT_LEG] = -1.9f;
        p[Moves.LEFT_LEG] = 1.9f;
        p[Moves.RIGHT_LEG + 1] = p[Moves.LEFT_LEG + 1] = 12;
        return p;
    }

    static void tick(ClientWorld world) {
        ALL.keySet().removeIf(id -> !(world.getEntityById(id) instanceof LivingEntity));
        for (Entity e : world.getEntities()) {
            if (e instanceof RiftShade s) of(s).tick(s, ShadeRenderer.look(s), s.windup() > 0);
            else if (e instanceof RebelShadow s) of(s).tick(s, RebelRenderer.look(s), false);
            else if (e instanceof ua.shadowself.RiftLord s) of(s).tick(s, LordRenderer.look(s), s.windup() > 0);
            else if (e instanceof ua.shadowself.Avenger s) of(s).tick(s, AvengerRenderer.look(s), s.windup() > 0);
            else if (e instanceof ua.shadowself.FirstLight s) of(s).tick(s, FirstRenderer.look(s), s.windup() > 0);
        }
    }

    /** Яке в істоти тіло. */
    interface Look {
        int kind();

        Strands strands();

        Biped body(Vitals v, float delta);

        float[][][] rest(Biped body);

        /** Фаза чи покоління: змінюється плавно. */
        default float rank() {
            return 1;
        }

        /** Радіус калюжі, у блоках самої істоти. */
        float puddle();
    }

    private void tick(LivingEntity e, Look look, boolean swings) {
        float size = Math.max(0.1f, e.getScale());
        Vec3d moved = new Vec3d(e.getX() - e.prevX, e.getY() - e.prevY, e.getZ() - e.prevZ);
        if (moved.lengthSquared() > 9) moved = Vec3d.ZERO; // крок крізь тінь - не біг
        lastSpeed = speed;
        speed += ((float) moved.horizontalLength() / size - speed) * 0.35f;
        lastWarn = warn;
        warn = swings ? Math.min(1, warn + 0.085f) : warn < 0.02f ? 0 : warn * 0.72f;
        air += ((e.isOnGround() ? 0 : 1) - air) * 0.35f;
        if (kind != look.kind() || hair == null) {
            kind = look.kind();
            hair = look.strands();
            rank = look.rank();
        }
        lastRank = rank;
        rank += MathHelper.clamp(look.rank() - rank, -0.05f, 0.05f);
        float turned = MathHelper.wrapDegrees(e.bodyYaw - yaw) * MathHelper.RADIANS_PER_DEGREE, time = e.age + e.getId() % 97 * 7;
        yaw = e.bodyYaw;
        Quaternionf turn = turn(e, 1);
        Vec3d at = e.getPos();
        hair.tick(look.rest(look.body(this, 1)), v -> {
            Vector3f q = turn.transform(new Vector3f(v[0], v[1], v[2]).mul(size));
            return new double[]{at.x + q.x, at.y + q.y, at.z + q.z};
        }, time, speed);
        float along = (float) (moved.x * -Math.sin(e.bodyYaw * MathHelper.RADIANS_PER_DEGREE) + moved.z * Math.cos(e.bodyYaw * MathHelper.RADIANS_PER_DEGREE)) / size;
        // Туш стікає вниз поштовхами, кожен крок лишає коло
        pool.touch(0.1f * MathHelper.sin(time * 0.7f), 0.1f * MathHelper.cos(time * 0.9f), 0.004f * MathHelper.sin(time * 0.43f), 0.16f);
        if (speed > 0.05f && e.age % 5 == 0) pool.touch(e.age % 10 == 0 ? 0.13f : -0.13f, 0.1f, -0.03f, 0.12f);
        if (e.hurtTime == e.maxHurtTime && e.hurtTime > 0) pool.touch(0, 0, -0.06f, 0.25f);
        pool.tick(time, along, turned, look.puddle() * (1 - air) * Math.min(1, e.age / 8f));
    }

    float rank(float delta) {
        return MathHelper.lerp(delta, lastRank, rank);
    }

    /** Куди повернута істота; x - ліворуч, z - уперед. */
    private static Quaternionf turn(LivingEntity e, float delta) {
        return new Quaternionf().rotationY(-MathHelper.lerpAngleDegrees(delta, e.prevBodyYaw, e.bodyYaw) * MathHelper.RADIANS_PER_DEGREE);
    }

    /** Заповнює стан тіла на цю мить. */
    <S extends Biped.State> S fill(S s, LivingEntity e, float delta) {
        s.pose = pose;
        s.time = e.age + delta + e.getId() % 97 * 7;
        s.speed = MathHelper.lerp(delta, lastSpeed, speed);
        s.warn = MathHelper.lerp(delta, lastWarn, warn);
        s.far = (float) Math.sqrt(e.squaredDistanceTo(MinecraftClient.getInstance().gameRenderer.getCamera().getPos()));
        s.near = s.far < 16;
        int mask = Limbs.mask(e);
        s.lost[0] = (mask & Limbs.RIGHT_ARM) != 0;
        s.lost[1] = (mask & Limbs.LEFT_ARM) != 0;
        s.lost[2] = (mask & Limbs.RIGHT_LEG) != 0;
        s.lost[3] = (mask & Limbs.LEFT_LEG) != 0;
        return s;
    }

    /** Пасма в осях самої істоти; корені - рівно на тілі цього кадру. */
    float[][][] local(float[][][] rest, LivingEntity e, float delta) {
        if (hair == null || hair.count != rest.length) return rest;
        Quaternionf back = turn(e, delta).conjugate();
        Vec3d at = e.getLerpedPos(delta);
        float size = Math.max(0.1f, e.getScale());
        float[][][] r = new float[hair.count][hair.nodes][];
        double[] t = new double[3];
        Vector3f v = new Vector3f();
        hair.at(0, 0, delta, t);
        if (at.squaredDistanceTo(t[0], t[1], t[2]) > 25) return rest; // щойно пірнула крізь тінь
        for (int i = 0; i < hair.count; i++) {
            float[] off = new float[3];
            for (int j = 0; j < hair.nodes; j++) {
                hair.at(i, j, delta, t);
                back.transform(v.set((float) (t[0] - at.x), (float) (t[1] - at.y), (float) (t[2] - at.z))).div(size);
                r[i][j] = new float[]{v.x, v.y, v.z};
                float hold = 1 - j / (hair.nodes - 1f);
                for (int k = 0; k < 3; k++) {
                    if (j == 0) off[k] = rest[i][0][k] - r[i][0][k];
                    r[i][j][k] += off[k] * hold;
                }
            }
        }
        return r;
    }

    private static final Brush.Cast BOXES = new Brush.Cast();
    private static final Brush.Ink INK = new Brush.Ink();
    private static final Brush.Drops DROPS = new Brush.Drops();

    interface Painter {
        void draw(Brush.Cast boxes, Brush.Ink ink, Brush.Drops drops);
    }

    /** Малює тіло: матриця - в осях моделі, як у шарів спорядження. */
    static void paint(MatrixStack m, VertexConsumerProvider buffers, int light, int overlay, Coat coat, float glow, Painter body, java.util.function.Consumer<Forge.Out> lights) {
        m.push();
        m.translate(0, NECK, 0);
        m.multiply(RotationAxis.POSITIVE_X.rotationDegrees(180));
        BOXES.clear();
        INK.clear();
        DROPS.clear();
        body.draw(BOXES, INK, DROPS);
        coat.boxes(BOXES, m, buffers, light, overlay, glow);
        Metal.skin(INK, m, buffers, light, 0.55f);
        coat.drops(DROPS, m, buffers, light);
        Metal.draw(m, buffers, light, 1, lights);
        m.pop();
    }

    /** Калюжа під ногами. Матриця - біля ніг, осі світу. */
    void puddle(LivingEntity e, MatrixStack m, VertexConsumerProvider buffers, int light, int color, float delta) {
        if (air > 0.9f) return;
        float size = e.getScale();
        m.push();
        m.multiply(turn(e, delta));
        m.scale(size, size, size);
        Liquid.draw(m, buffers, light, e.age + delta, 0.55f, color, 1, q -> q.pool(pool, 0.006f, e.age + delta, delta, 0.94f));
        m.pop();
    }
}
