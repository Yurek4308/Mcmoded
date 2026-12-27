package ua.shadowself.client;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.model.ModelPart;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.RotationAxis;
import org.joml.Matrix3f;
import org.joml.Matrix4f;

/**
 * Лікті й коліна. Кінцівка моделі - суцільний брусок; тут він ділиться навпіл і згинається, а шкіра на згині
 * сходиться по бісектрисі, тож щілин немає. Рукав, штанина й броня згинаються разом із ним.
 */
public final class Bones {
    /** Те, чим мод доповнює кожну частину моделі. */
    public interface Limb {
        float shadowself$bend();

        float shadowself$joint();

        void shadowself$bend(float angle, float at);

        /** Згин тулуба, див. Spine; null - рівний. */
        Spine shadowself$spine();

        void shadowself$spine(float x, float y, float z);

        /** Яка це частина тіла, див. Limbs. */
        void shadowself$limb(int bit);
    }

    private Bones() {
    }

    /** angle - згин у радіанах, at - на скільки пікселів нижче від опори суглоб. */
    static void set(ModelPart part, float angle, float at) {
        ((Limb) (Object) part).shadowself$bend(Math.abs(angle) < 0.01f ? 0 : angle, at);
    }

    /** Дуга хребта: вісь, помножена на кут попереку відносно грудей. */
    static void spine(ModelPart body, float x, float y, float z) {
        ((Limb) (Object) body).shadowself$spine(x, y, z);
    }

    /** Тулуб рівний, як у самій грі. */
    public static void upright(ModelPart body) {
        spine(body, 0, 0, 0);
    }

    public static void straighten(ModelPart... parts) {
        for (ModelPart p : parts) set(p, 0, 0);
    }

    /** Переносить матрицю в осі передпліччя чи гомілки. */
    static void follow(ModelPart part, MatrixStack matrices) {
        part.rotate(matrices);
        joint(part, matrices);
    }

    /** Те саме, якщо сама частина вже повернута. */
    public static void joint(ModelPart part, MatrixStack matrices) {
        Limb l = (Limb) (Object) part;
        if (l.shadowself$bend() == 0) return;
        matrices.translate(0, l.shadowself$joint() / 16, 0);
        matrices.multiply(RotationAxis.POSITIVE_X.rotation(l.shadowself$bend()));
        matrices.translate(0, -l.shadowself$joint() / 16, 0);
    }

    // ---- Сітка ----

    private static final int V = 8;

    /** Знімає грані частини в її власних осях: {x, y, z, u, v, нормаль} на вершину. */
    public static float[] mesh(List<ModelPart.Cuboid> cuboids) {
        List<float[]> out = new ArrayList<>();
        VertexConsumer pen = new VertexConsumer() {
            @Override
            public void vertex(float x, float y, float z, int color, float u, float v, int overlay, int light, float nx, float ny, float nz) {
                out.add(new float[]{x, y, z, u, v, nx, ny, nz});
            }

            @Override
            public VertexConsumer vertex(float x, float y, float z) {
                return this;
            }

            @Override
            public VertexConsumer color(int r, int g, int b, int a) {
                return this;
            }

            @Override
            public VertexConsumer texture(float u, float v) {
                return this;
            }

            @Override
            public VertexConsumer overlay(int u, int v) {
                return this;
            }

            @Override
            public VertexConsumer light(int u, int v) {
                return this;
            }

            @Override
            public VertexConsumer normal(float x, float y, float z) {
                return this;
            }
        };
        MatrixStack still = new MatrixStack();
        for (ModelPart.Cuboid c : cuboids) c.renderCuboid(still.peek(), pen, 0, 0, -1);
        float[] mesh = new float[out.size() * V];
        for (int i = 0; i < out.size(); i++) System.arraycopy(out.get(i), 0, mesh, i * V, V);
        return mesh;
    }

    /** Ділить високі грані на смуги, щоб тулуб гнувся плавно, а не ламався. */
    public static float[] rows(float[] mesh) {
        List<float[]> out = new ArrayList<>();
        for (int q = 0; q + 4 * V <= mesh.length; q += 4 * V) {
            boolean side = Math.abs(mesh[q + 1] - mesh[q + 3 * V + 1]) > Math.abs(mesh[q + 1] - mesh[q + V + 1]); // де висота: між 0 і 3 чи між 0 і 1
            float tall = Math.abs(mesh[q + 1] - mesh[q + 2 * V + 1]) * 16;
            int n = Math.max(1, Math.round(tall / 1.5f));
            for (int i = 0; i < n; i++) {
                float a = i / (float) n, b = (i + 1f) / n;
                if (side) {
                    out.add(between(mesh, q, q + 3 * V, a));
                    out.add(between(mesh, q + V, q + 2 * V, a));
                    out.add(between(mesh, q + V, q + 2 * V, b));
                    out.add(between(mesh, q, q + 3 * V, b));
                } else {
                    out.add(between(mesh, q, q + V, a));
                    out.add(between(mesh, q, q + V, b));
                    out.add(between(mesh, q + 3 * V, q + 2 * V, b));
                    out.add(between(mesh, q + 3 * V, q + 2 * V, a));
                }
            }
        }
        float[] r = new float[out.size() * V];
        for (int i = 0; i < out.size(); i++) System.arraycopy(out.get(i), 0, r, i * V, V);
        return r;
    }

    private static float[] between(float[] mesh, int a, int b, float t) {
        float[] v = new float[V];
        for (int k = 0; k < V; k++) v[k] = mesh[a + k] + (mesh[b + k] - mesh[a + k]) * t;
        return v;
    }

    private static final float[] NORMAL = new float[3], BENT = new float[6];

    /** Малює тулуб, вигнутий дугою. Матриця - уже в осях грудей. */
    public static void arch(float[] rows, Spine spine, MatrixStack.Entry entry, VertexConsumer out, int light, int overlay, int color) {
        Matrix4f m = entry.getPositionMatrix();
        Matrix3f n = entry.getNormalMatrix();
        for (int i = 0; i + 4 * V <= rows.length; i += 4 * V) {
            for (int j = 0; j < 4; j++) {
                int a = i + j * V;
                System.arraycopy(rows, a + 5, NORMAL, 0, 3);
                spine.bend(rows[a] * 16, rows[a + 1] * 16, rows[a + 2] * 16, NORMAL, BENT);
                for (int k = 0; k < 3; k++) {
                    UP[j * V + k] = BENT[k] / 16;
                    UP[j * V + 5 + k] = BENT[k + 3];
                }
                UP[j * V + 3] = rows[a + 3];
                UP[j * V + 4] = rows[a + 4];
            }
            put(UP, 4, m, n, out, light, overlay, color);
        }
    }

    private static final float[] UP = new float[8 * V], LOW = new float[8 * V], P = new float[V];

    /** Малює згин. Матриця - уже в осях частини. */
    public static void draw(float[] mesh, float bend, float at, MatrixStack.Entry entry, VertexConsumer out, int light, int overlay, int color) {
        Matrix4f m = entry.getPositionMatrix();
        Matrix3f n = entry.getNormalMatrix();
        float joint = at / 16, sin = (float) Math.sin(bend), cos = (float) Math.cos(bend), half = (float) Math.cos(bend / 2), wide = Math.min(1.35f, 1 / Math.max(0.2f, half)), hs = (float) Math.sin(bend / 2) * wide, hc = half * wide;
        for (int q = 0; q + 4 * V <= mesh.length; q += 4 * V) {
            int up = 0, low = 0;
            for (int i = 0; i < 4; i++) {
                int a = q + i * V, b = q + (i + 1) % 4 * V;
                float ya = mesh[a + 1] - joint, yb = mesh[b + 1] - joint;
                if (ya <= 1e-4f) System.arraycopy(mesh, a, UP, V * up++, V);
                if (ya >= -1e-4f) lower(mesh, a, joint, sin, cos, low++);
                if (ya * yb < -1e-7f) { // ребро перетинає суглоб: спільна точка обох половин
                    float t = ya / (ya - yb);
                    for (int k = 0; k < V; k++) P[k] = mesh[a + k] + (mesh[b + k] - mesh[a + k]) * t;
                    float z = P[2];
                    P[1] = joint - z * hs;
                    P[2] = z * hc;
                    System.arraycopy(P, 0, UP, V * up++, V);
                    float ny = P[6], nz = P[7];
                    P[6] = ny * cos - nz * sin;
                    P[7] = ny * sin + nz * cos;
                    System.arraycopy(P, 0, LOW, V * low++, V);
                }
            }
            if (up >= 4) put(UP, up, m, n, out, light, overlay, color);
            if (low >= 4) put(LOW, low, m, n, out, light, overlay, color);
        }
    }

    private static void lower(float[] mesh, int a, float joint, float sin, float cos, int i) {
        int to = i * V;
        float y = mesh[a + 1] - joint, z = mesh[a + 2], ny = mesh[a + 6], nz = mesh[a + 7];
        LOW[to] = mesh[a];
        LOW[to + 1] = joint + y * cos - z * sin;
        LOW[to + 2] = y * sin + z * cos;
        LOW[to + 3] = mesh[a + 3];
        LOW[to + 4] = mesh[a + 4];
        LOW[to + 5] = mesh[a + 5];
        LOW[to + 6] = ny * cos - nz * sin;
        LOW[to + 7] = ny * sin + nz * cos;
    }

    private static void put(float[] v, int count, Matrix4f m, Matrix3f n, VertexConsumer out, int light, int overlay, int color) {
        for (int k = 0; k < 4; k++) {
            int i = Math.min(k, count - 1) * V;
            float x = v[i], y = v[i + 1], z = v[i + 2], a = v[i + 5], b = v[i + 6], c = v[i + 7];
            out.vertex(m.m00() * x + m.m10() * y + m.m20() * z + m.m30(), m.m01() * x + m.m11() * y + m.m21() * z + m.m31(), m.m02() * x + m.m12() * y + m.m22() * z + m.m32(),
                    color, v[i + 3], v[i + 4], overlay, light, n.m00() * a + n.m10() * b + n.m20() * c, n.m01() * a + n.m11() * b + n.m21() * c, n.m02() * a + n.m12() * b + n.m22() * c);
        }
    }
}
