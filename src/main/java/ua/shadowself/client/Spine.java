package ua.shadowself.client;

/**
 * Хребет. Тулуб моделі - суцільний брусок, а тут він гнеться й скручується від попереку до плечей: груди живуть з руками й головою,
 * таз - із ногами. Верх лишається в осях самої частини, тож плащ, крила й усе, що на плечах, стоїть на місці.
 * Чиста математика: відстані в пікселях, вісь y донизу.
 */
public final class Spine {
    /** Яку частку нахилу, повороту й крену грудей забирає таз. */
    static final float PITCH = 0.42f, YAW = 0.36f, ROLL = 0.3f;
    private static final int FROM = -2, ROWS = 17;

    /** rot - дев'ять чисел на піксель висоти, mid - де там середина тулуба. */
    private final float[] rot = new float[ROWS * 9], mid = new float[ROWS * 3];
    private float x, y, z;
    private boolean fresh;

    /** Поворот попереку відносно грудей: вісь, помножена на кут. */
    static float[] twist(float[] chest, float[] pelvis) {
        float[] r = new float[9]; // chest обернений, помножений на pelvis
        for (int i = 0; i < 3; i++) for (int j = 0; j < 3; j++) for (int k = 0; k < 3; k++) r[i * 3 + j] += chest[k * 3 + i] * pelvis[k * 3 + j];
        float c = Moves.clamp((r[0] + r[4] + r[8] - 1) / 2, -1, 1), a = (float) Math.acos(c), s = (float) Math.sin(a);
        float k = s < 1e-4f ? 0.5f : a / (2 * s);
        return new float[]{(r[7] - r[5]) * k, (r[2] - r[6]) * k, (r[3] - r[1]) * k};
    }

    /** Гнеться поперек, а ребра майже ні. */
    private static float share(float y) {
        float t = Moves.clamp((y / 12 - 0.16f) / 0.78f, 0, 1);
        return t * t * (3 - 2 * t);
    }

    private static void turn(float vx, float vy, float vz, float k, float[] m, int at) {
        float x = vx * k, y = vy * k, z = vz * k, a = (float) Math.sqrt(x * x + y * y + z * z);
        if (a < 1e-5f) {
            for (int i = 0; i < 9; i++) m[at + i] = i % 4 == 0 ? 1 : 0;
            return;
        }
        x /= a;
        y /= a;
        z /= a;
        float c = (float) Math.cos(a), s = (float) Math.sin(a), t = 1 - c;
        m[at] = t * x * x + c;
        m[at + 1] = t * x * y - s * z;
        m[at + 2] = t * x * z + s * y;
        m[at + 3] = t * x * y + s * z;
        m[at + 4] = t * y * y + c;
        m[at + 5] = t * y * z - s * x;
        m[at + 6] = t * x * z - s * y;
        m[at + 7] = t * y * z + s * x;
        m[at + 8] = t * z * z + c;
    }

    public float x() {
        return x;
    }

    public float y() {
        return y;
    }

    public float z() {
        return z;
    }

    public Spine set(float vx, float vy, float vz) {
        if (fresh && vx == x && vy == y && vz == z) return this;
        x = vx;
        y = vy;
        z = vz;
        fresh = true;
        float[] step = new float[9];
        for (int i = 0; i < ROWS; i++) {
            turn(vx, vy, vz, share(FROM + i), rot, i * 9);
            if (i == 0) {
                mid[1] = FROM;
                continue;
            }
            turn(vx, vy, vz, share(FROM + i - 0.5f), step, 0);
            for (int k = 0; k < 3; k++) mid[i * 3 + k] = mid[i * 3 - 3 + k] + step[k * 3 + 1];
        }
        return this;
    }

    /** Точка тулуба (і напрям n, якщо є) після згину; усе в пікселях, у тих самих осях. */
    void bend(float px, float py, float pz, float[] n, float[] out) {
        float f = Moves.clamp(py - FROM, 0, ROWS - 1.001f);
        int i = (int) f;
        f -= i;
        int a = i * 9, b = a + 9;
        float over = py - FROM - (i + f); // що нижче за таблицю - іде прямо
        for (int k = 0; k < 3; k++) {
            float r0 = rot[a + k * 3] + (rot[b + k * 3] - rot[a + k * 3]) * f, r1 = rot[a + k * 3 + 1] + (rot[b + k * 3 + 1] - rot[a + k * 3 + 1]) * f, r2 = rot[a + k * 3 + 2] + (rot[b + k * 3 + 2] - rot[a + k * 3 + 2]) * f;
            out[k] = mid[i * 3 + k] + (mid[i * 3 + 3 + k] - mid[i * 3 + k]) * f + r0 * px + r1 * over + r2 * pz;
            if (n != null) out[k + 3] = r0 * n[0] + r1 * n[1] + r2 * n[2];
        }
    }

    /**
     * Остання дія над позою: таз лишається там, де стояв би рівний тулуб, а груди, плечі й голова сідають на дугу хребта.
     */
    static void settle(float[] p) {
        float[] chest = Moves.euler(p[Moves.BODY + 3], p[Moves.BODY + 4], p[Moves.BODY + 5]);
        float[] v = twist(chest, Moves.euler(p[Moves.PELVIS], p[Moves.PELVIS + 1], p[Moves.PELVIS + 2]));
        float a = (float) Math.sqrt(v[0] * v[0] + v[1] * v[1] + v[2] * v[2]);
        if (a < 0.004f) {
            p[Moves.SPINE] = p[Moves.SPINE + 1] = p[Moves.SPINE + 2] = 0;
            return;
        }
        float hold = Math.min(1, 1.5f / a); // далі поперек не гнеться
        System.arraycopy(new float[]{v[0] * hold, v[1] * hold, v[2] * hold}, 0, p, Moves.SPINE, 3);
        float[] end = new float[3];
        new Spine().set(p[Moves.SPINE], p[Moves.SPINE + 1], p[Moves.SPINE + 2]).bend(0, 12, 0, null, end);
        float[] d = Moves.mul(chest, -end[0], 12 - end[1], -end[2]);
        for (int part = Moves.HEAD; part <= Moves.LEFT_ARM; part += 6) for (int k = 0; k < 3; k++) p[part + k] += d[k];
    }
}
