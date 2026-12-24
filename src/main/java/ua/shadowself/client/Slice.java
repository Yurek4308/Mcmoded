package ua.shadowself.client;

/**
 * Площина, якою розрізано кінцівку: навскоси, трохи нижче від плеча чи стегна. Усе в осях самої частини моделі, у блоках.
 * Сітка - ті самі вісім чисел на вершину, що й у {@link Bones}.
 */
final class Slice {
    interface Pen {
        void vertex(float x, float y, float z, float u, float v, float nx, float ny, float nz);
    }

    private static final int V = 8;
    /** Нормаль дивиться геть від тіла; усе, де n·p > at, відпало. */
    final float[] n = new float[3], center = new float[3], middle = new float[3];
    /** Уздовж чого тягнеться кінцівка й два напівребра зрізу. */
    final float[] along = new float[3], u, v;
    final float at;
    /** Голова відлітає цілою, разом з усім, що на ній. */
    final boolean whole;

    Slice(float[] mesh, int seed, boolean whole, boolean torn) {
        this.whole = whole;
        float[] lo = {9, 9, 9}, hi = {-9, -9, -9};
        for (int i = 0; i < mesh.length; i += V) for (int k = 0; k < 3; k++) {
            lo[k] = Math.min(lo[k], mesh[i + k]);
            hi[k] = Math.max(hi[k], mesh[i + k]);
        }
        int a = 0;
        for (int k = 1; k < 3; k++) if (hi[k] - lo[k] > hi[a] - lo[a] + 1e-4f) a = k;
        if (whole) a = 1;
        int b = (a + 1) % 3, c = (a + 2) % 3;
        float way = Math.abs(hi[a]) >= Math.abs(lo[a]) ? 1 : -1, near = way > 0 ? lo[a] : hi[a], far = way > 0 ? hi[a] : lo[a];
        float where = whole ? 0 : near + (far - near) * (torn ? 0.2f + 0.08f * random(seed) : 0.3f + 0.16f * random(seed)), wide = whole ? 0.45f : 1;
        float sb = whole ? 0 : (random(seed + 1) - 0.5f) * (torn ? 0.5f : 1.3f), sc = whole ? 0 : (random(seed + 2) - 0.5f) * (torn ? 0.5f : 1.3f);
        n[a] = way;
        n[b] = sb;
        n[c] = sc;
        float len = (float) Math.sqrt(1 + sb * sb + sc * sc);
        for (int k = 0; k < 3; k++) n[k] /= len;
        center[a] = where;
        center[b] = (lo[b] + hi[b]) / 2;
        center[c] = (lo[c] + hi[c]) / 2;
        at = n[0] * center[0] + n[1] * center[1] + n[2] * center[2];
        along[a] = way;
        System.arraycopy(center, 0, middle, 0, 3);
        middle[a] = (where + far) / 2;
        u = edge(a, b, (hi[b] - lo[b]) / 2 * wide, -way * sb);
        v = edge(a, c, (hi[c] - lo[c]) / 2 * wide, -way * sc);
    }

    private static float[] edge(int a, int b, float half, float slope) {
        float[] e = new float[3];
        e[b] = half;
        e[a] = half * slope;
        return e;
    }

    static float random(int seed) {
        int h = seed * 0x9E3779B9;
        h = (h ^ h >>> 15) * 0x85EBCA6B;
        return ((h ^ h >>> 13) & 0xFFFF) / 65536f;
    }

    /** Точка зрізу: a, b від -1 до 1, out - наскільки далі від тіла. */
    float[] cap(float a, float b, float out) {
        return new float[]{center[0] + u[0] * a + v[0] * b + n[0] * out, center[1] + u[1] * a + v[1] * b + n[1] * out, center[2] + u[2] * a + v[2] * b + n[2] * out};
    }

    private static final float[][] IN = new float[8][V];

    /** Обходить грані одного боку: far - те, що відпало. */
    void emit(float[] mesh, boolean far, Pen pen) {
        if (whole) {
            if (far) for (int i = 0; i < mesh.length; i += V) pen.vertex(mesh[i], mesh[i + 1], mesh[i + 2], mesh[i + 3], mesh[i + 4], mesh[i + 5], mesh[i + 6], mesh[i + 7]);
            return;
        }
        float sign = far ? 1 : -1;
        for (int q = 0; q + 4 * V <= mesh.length; q += 4 * V) {
            int count = 0;
            for (int i = 0; i < 4; i++) {
                int a = q + i * V, b = q + (i + 1) % 4 * V;
                float da = sign * (side(mesh, a) - at), db = sign * (side(mesh, b) - at);
                if (da >= 0) System.arraycopy(mesh, a, IN[count++], 0, V);
                if (da * db < -1e-9f) {
                    float t = da / (da - db);
                    for (int k = 0; k < V; k++) IN[count][k] = mesh[a + k] + (mesh[b + k] - mesh[a + k]) * t;
                    count++;
                }
            }
            if (count < 3) continue;
            for (int i = 1; i + 1 < count; i += 2) { // багатокутник віялом із чотирикутників
                put(pen, IN[0]);
                put(pen, IN[i]);
                put(pen, IN[i + 1]);
                put(pen, IN[Math.min(i + 2, count - 1)]);
            }
        }
    }

    private float side(float[] m, int i) {
        return m[i] * n[0] + m[i + 1] * n[1] + m[i + 2] * n[2];
    }

    private static void put(Pen pen, float[] p) {
        pen.vertex(p[0], p[1], p[2], p[3], p[4], p[5], p[6], p[7]);
    }

    // ---- Замість крові - туш ----

    /**
     * Зріз: чорна порожнеча з жаром по краю, з якої тягнуться пасма тіні. side: 1 - на тілі, -1 - на відсіченому шматку;
     * age - скільки тіків тому відсікли, left - від 1 до 0, поки тане.
     */
    void ooze(Forge.Out o, int side, float time, float age, int seed, Forge.Skin skin, float left) {
        float hot = (float) Math.exp(-age / 16) * 0.9f + 0.22f, gush = 1 + 2.2f * (float) Math.exp(-age / 5);
        float lift = 0.004f * side;
        float[][] c = {cap(-1, -1, lift), cap(1, -1, lift), cap(1, 1, lift), cap(-1, 1, lift)};
        if (side > 0) o.face(c[0], c[1], c[2], c[3], 0x07040D, 0);
        else o.face(c[3], c[2], c[1], c[0], 0x07040D, 0);
        for (int i = 0; i < 4; i++) o.beam(c[i], c[(i + 1) % 4], 0.03f, skin.edge(), hot * left);
        o.spot(cap(0, 0, lift * 3), 0.2f + 0.14f * hot, skin.glow(), hot * left);
        for (int i = 0; i < 9; i++) {
            float a = random(seed + i * 3) * 1.7f - 0.85f, b = random(seed + i * 3 + 1) * 1.7f - 0.85f, long_ = (0.1f + 0.2f * random(seed + i * 3 + 2)) * gush * (0.4f + 0.6f * left), wide = 0.05f + 0.035f * random(seed + i);
            float[] last = null;
            for (int j = 0; j <= 5; j++) {
                float t = j / 5f, sway = 0.07f * t * (float) Math.sin(time * 0.16f + i * 1.9f + t * 3.2f), drift = 0.07f * t * (float) Math.cos(time * 0.13f + i * 2.7f + t * 2.6f);
                float[] p = cap(a * (1 - 0.35f * t), b * (1 - 0.35f * t), side * long_ * t);
                p[0] += sway;
                p[2] += drift;
                p[1] += 0.1f * t * t * long_;
                if (last != null) {
                    float s = (j - 1) / 5f;
                    o.smoke(last, p, wide * (1.1f - s), wide * (1.1f - t), Forge.BLACK, 0.95f * left * (1 - s), 0.95f * left * (1 - t));
                    if (i % 3 == 0 && j < 4) o.beam(last, p, 0.012f, skin.edge(), 0.8f * hot * left * (1 - s));
                }
                last = p;
            }
        }
    }
}
