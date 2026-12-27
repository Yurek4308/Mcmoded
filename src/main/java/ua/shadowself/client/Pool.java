package ua.shadowself.client;

/**
 * Калюжа під скакуном: справжня поверхня рідини. Хвилі розходяться сіткою від копит, крапель і бульбашок, відбиваються
 * й накладаються, а край тримається на пружинах, хлюпає й тягнеться за рухом. Чиста математика без жодної залежності від гри.
 * Осі ті самі, що й у скакуна: x - ліворуч, z - уперед; розміри в блоках.
 */
final class Pool {
    static final int N = 37, RIM = 40, BUBBLES = 4;
    private static final float CELL = 0.1f, HALF = (N - 1) / 2f * CELL, TAU = (float) Math.PI * 2, MOST = 0.11f;

    private float[] now = new float[N * N], last = new float[N * N], next = new float[N * N];
    private final float[] spare = new float[N * N];
    private final float[] speed = new float[N * N], rim = new float[RIM], rimSpeed = new float[RIM], lastRim = new float[RIM];
    /** Опуклість посередині, у блоках: у калюжі, що повзе, це спина. */
    float dome;
    /** Скільки разів малюнок рідини вкладається в калюжу: у велетенській він інакше розтягнувся б на квадрати. */
    float tiles = 1;
    /** Наскільки малюнок поверхні відстав від скакуна, що біжить. */
    private float drift, lastDrift;
    private boolean fresh = true;

    /** Поштовх поверхні: power - угору чи вниз, wide - радіус у блоках. */
    void touch(float x, float z, float power, float wide) {
        int r = (int) Math.ceil(wide * 2 / CELL), ci = Math.round((x + HALF) / CELL), cj = Math.round((z + HALF) / CELL);
        for (int j = Math.max(1, cj - r); j <= Math.min(N - 2, cj + r); j++) for (int i = Math.max(1, ci - r); i <= Math.min(N - 2, ci + r); i++) {
            float dx = i * CELL - HALF - x, dz = j * CELL - HALF - z;
            speed[j * N + i] += power * (float) Math.exp(-(dx * dx + dz * dz) / (wide * wide));
        }
    }

    /**
     * Один тік. moved - скільки блоків скакун пройшов уперед, turned - на скільки радіанів повернув, radius - якою калюжа хоче бути.
     */
    void tick(float time, float moved, float turned, float radius) {
        System.arraycopy(rim, 0, lastRim, 0, RIM);
        lastDrift = drift;
        drift += moved * 0.3f;
        float slip = Math.max(-0.14f, Math.min(0.14f, moved * 0.5f)), c = (float) Math.cos(turned), s = (float) Math.sin(turned);
        float[] h = now;
        for (int j = 1; j < N - 1; j++) for (int i = 1; i < N - 1; i++) {
            int k = j * N + i;
            float around = (h[k - 1] + h[k + 1] + h[k - N] + h[k + N]) * 0.2f + (h[k - N - 1] + h[k - N + 1] + h[k + N - 1] + h[k + N + 1]) * 0.05f;
            speed[k] = (speed[k] + (around - h[k]) * 0.62f - h[k] * 0.012f) * 0.94f;
        }
        for (int j = 0; j < N; j++) for (int i = 0; i < N; i++) {
            float out = Math.min(1, Math.min(Math.min(i, N - 1 - i), Math.min(j, N - 1 - j)) / 5f); // біля меж сітки хвиля гасне
            int k = j * N + i;
            next[k] = (h[k] + speed[k]) * (0.9f + 0.1f * out);
        }
        if (slip != 0 || turned != 0) { // хвилі лишаються на місці, а скакун від них іде: разом із ними зсувається і їхній розгін
            shift(next, slip, c, s);
            shift(speed, slip, c, s);
        }
        float mean = 0;
        for (float v : next) mean += v / (N * N);
        for (int k = 0; k < N * N; k++) { // рідини не меншає й не більшає; і що б не сталося, рідина не злітає вище за хвилю
            next[k] = Math.max(-MOST, Math.min(MOST, next[k] - mean));
            speed[k] = Math.max(-MOST / 2, Math.min(MOST / 2, speed[k]));
        }
        float[] old = last;
        last = now;
        now = next;
        next = old;

        float run = Math.min(1, Math.abs(moved) * 1.7f);
        for (int i = 0; i < RIM; i++) {
            float w = i * TAU / RIM, front = (float) Math.cos(w);
            // Край повільно пускає язики й тягнеться назад, коли скакун біжить
            float want = radius * (1 + 0.1f * sin(w * 3 + time * 0.045f) + 0.07f * sin(w * 5 - time * 0.07f) + 0.09f * sin(w * 2 - time * 0.031f) * sin(time * 0.043f + w) + run * (front < 0 ? 1.15f * front * front : -0.28f * front) - run * 0.25f * Math.abs(sin(w)));
            if (fresh) {
                rim[i] = lastRim[i] = want;
                continue;
            }
            float side = (rim[(i + 1) % RIM] + rim[(i + RIM - 1) % RIM]) / 2 - rim[i], wave = sample(now, sin(w) * rim[i] * 0.85f, front * rim[i] * 0.85f);
            rimSpeed[i] = (rimSpeed[i] + (want - rim[i]) * 0.1f + side * 0.3f + wave * 0.16f) * 0.8f;
        }
        if (!fresh) for (int i = 0; i < RIM; i++) rim[i] = Math.max(0, rim[i] + rimSpeed[i]);
        fresh = false;

        for (int k = 0; k < BUBBLES; k++) { // бульбашка луснула - від неї пішло коло
            float[] a = bubble(k, time - 1), b = bubble(k, time);
            if (a[2] > 0 && b[2] == 0) touch(a[0], a[1], -0.03f, 0.13f);
        }
    }

    private void shift(float[] f, float slip, float c, float s) {
        System.arraycopy(f, 0, spare, 0, f.length);
        for (int j = 0; j < N; j++) for (int i = 0; i < N; i++) {
            float x = i * CELL - HALF, z = j * CELL - HALF + slip;
            f[j * N + i] = sample(spare, x * c - z * s, z * c + x * s);
        }
    }

    /** Бульбашка номер k: {x, z, радіус}. Набрякає, хвилину тримається й лускає. */
    float[] bubble(int k, float time) {
        float cycle = time * (0.012f + 0.006f * hash(k, 1)) + hash(k, 2), f = cycle - (float) Math.floor(cycle);
        int turn = (int) Math.floor(cycle);
        float w = hash(k * 7 + turn, 3) * TAU, far = edge(w, 1) * (0.25f + 0.6f * hash(k * 7 + turn, 4)), size = f > 0.62f ? 0 : (0.035f + 0.045f * hash(k * 7 + turn, 5)) * Math.min(1, f * 4) * (1 + 0.12f * sin(time * 0.6f + k));
        return new float[]{sin(w) * far, (float) Math.cos(w) * far, edge(w, 1) < 0.3f ? 0 : size};
    }

    private static float hash(int a, int b) {
        return Hide.hash(a, b, 77);
    }

    private static float sin(float a) {
        return (float) Math.sin(a);
    }

    private static float sample(float[] f, float x, float z) {
        float i = Math.max(0, Math.min(N - 1.001f, (x + HALF) / CELL)), j = Math.max(0, Math.min(N - 1.001f, (z + HALF) / CELL));
        int a = (int) i, b = (int) j, k = b * N + a;
        float u = i - a, v = j - b;
        return (f[k] * (1 - u) + f[k + 1] * u) * (1 - v) + (f[k + N] * (1 - u) + f[k + N + 1] * u) * v;
    }

    /** Висота хвилі посеред тіка. */
    float height(float x, float z, float delta) {
        float a = sample(last, x, z);
        return a + (sample(now, x, z) - a) * delta;
    }

    /** Де край у напрямку w: 0 - уперед, чверть кола - ліворуч. */
    float edge(float w, float delta) {
        float f = w / TAU * RIM;
        f -= (float) Math.floor(f / RIM) * RIM;
        int i = (int) f % RIM, j = (i + 1) % RIM;
        float k = f - (int) f, a = lastRim[i] + (rim[i] - lastRim[i]) * delta, b = lastRim[j] + (rim[j] - lastRim[j]) * delta;
        return a + (b - a) * k;
    }

    float drift(float delta) {
        return lastDrift + (drift - lastDrift) * delta;
    }

    /**
     * Точка поверхні: s - від середини до краю, w - напрямок. Повертає {x, y, z, u, v, гребінь}: малюнок тече сам
     * і ламається на хвилях, як дно крізь воду; гребінь - наскільки ця точка вища за спокій.
     */
    float[] point(float s, float w, float time, float delta) {
        float r = edge(w, delta) * s, x = sin(w) * r, z = (float) Math.cos(w) * r, h = height(x, z, delta), e = 0.06f;
        float gx = (height(x + e, z, delta) - h) / e, gz = (height(x, z + e, delta) - h) / e, calm = 1 - s * s * s * s;
        float u = x * 0.4f + 0.075f * sin(z * 2.6f + time * 0.075f) + 0.05f * sin((x + z) * 1.9f - time * 0.05f) + 0.36f * gx + time * 0.0016f;
        float v = (z - drift(delta)) * 0.4f + 0.075f * sin(x * 2.9f - time * 0.066f) + 0.05f * sin((x - z) * 2.2f + time * 0.058f) + 0.36f * gz - time * 0.0011f;
        return new float[]{x, 0.012f + (0.016f + Math.max(-0.014f - dome * 0.6f, h)) * calm + dome * (float) Math.sqrt(1 - s * s), z, u, v, h * calm};
    }
}
