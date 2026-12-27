package ua.shadowself.client;

import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.Entity;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import ua.shadowself.ShadowEntity;

/** Замість ніг у тіні пасма з власною вагою: на бігу стеляться позаду, на повороті заносяться, над місцем колишуться. */
final class Shroud {
    private static final int TAILS = 9, NODES = 8;
    /** Де в моделі поперек, з якого вони ростуть, і де в неї земля. */
    private static final float WAIST = 0.62f, FEET = 1.501f;
    private static final Map<Integer, Shroud> ALL = new HashMap<>();

    private final Strands strands = new Strands(TAILS, NODES, 0.4f, 0.06f, 0.012f);
    private boolean ready;

    static void clear() {
        ALL.clear();
    }

    static Shroud of(ShadowEntity e) {
        return ALL.computeIfAbsent(e.getId(), k -> new Shroud());
    }

    static void tick(ClientWorld world) {
        ALL.keySet().removeIf(id -> !(world.getEntityById(id) instanceof ShadowEntity));
        for (Entity e : world.getEntities()) if (e instanceof ShadowEntity s) of(s).step(s);
    }

    private static final float[][][] REST = rest();

    /** Пасма в осях моделі, коли тінь стоїть. */
    private static float[][][] rest() {
        float[][][] r = new float[TAILS][NODES][];
        for (int j = 0; j < TAILS; j++) {
            float w = j * MathHelper.TAU / TAILS, len = 0.62f + 0.22f * ((j * 5 % 9) / 9f);
            for (int i = 0; i < NODES; i++) {
                float t = i / (NODES - 1f), in = 1 - 0.35f * t;
                r[j][i] = new float[]{MathHelper.cos(w) * 0.17f * in, WAIST + t * len, MathHelper.sin(w) * 0.085f * in};
            }
        }
        return r;
    }

    /** Поворот моделі у світі, без розміру й відбиття. */
    private static Quaternionf turn(ShadowEntity e, float delta) {
        float yaw = MathHelper.lerpAngleDegrees(delta, e.prevBodyYaw, e.bodyYaw);
        return new Quaternionf().rotationY((180 - yaw) * MathHelper.RADIANS_PER_DEGREE).mul(ShadowEntityRenderer.lean(Drape.of(e.getId(), delta)));
    }

    private void step(ShadowEntity e) {
        Quaternionf q = turn(e, 1);
        float rise = MathHelper.clamp(e.age / (float) ShadowEntity.RISE, 0, 1), sunk = (1 - rise) * (1 - rise) * -2.2f;
        Vec3d at = e.getPos().add(0, sunk, 0);
        strands.tick(REST, v -> {
            Vector3f p = q.transform(new Vector3f(-v[0], FEET - v[1], v[2]));
            return new double[]{at.x + p.x, at.y + p.y, at.z + p.z};
        }, e.age + e.getId() * 13, (float) e.getPos().subtract(e.prevX, e.prevY, e.prevZ).length());
        ready = true;
    }

    /** Точки пасом в осях моделі: корені рівно на поясі цього кадру. */
    float[][][] local(ShadowEntity e, float delta) {
        if (!ready) return REST;
        Quaternionf back = turn(e, delta).conjugate();
        float[][][] r = new float[TAILS][NODES][];
        double[] root = new double[3], t = new double[3];
        Vector3f v = new Vector3f();
        for (int j = 0; j < TAILS; j++) {
            strands.at(j, 0, delta, root);
            for (int i = 0; i < NODES; i++) {
                strands.at(j, i, delta, t);
                back.transform(v.set((float) (t[0] - root[0]), (float) (t[1] - root[1]), (float) (t[2] - root[2])));
                r[j][i] = new float[]{REST[j][0][0] - v.x, REST[j][0][1] - v.y, REST[j][0][2] + v.z};
            }
        }
        return r;
    }
}
