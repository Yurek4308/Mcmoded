package ua.shadowself.client;

/**
 * Ланцюг, що тягнеться за рукою. Поки ним не б'ють, це справжня мотузка: провисає, гойдається й лягає на землю.
 * В ударі він іде за рухом, як батіг: далекі ланки повторюють шлях ближніх із запізненням. Чиста математика.
 * Осі рухів: x - праворуч, y - угору, z - уперед; кути в градусах, відстані в блоках, усе від кисті.
 */
final class Lash {
    static final int N = 24;
    /** Скільки ланцюга звисає, коли його не кинуто. */
    static final float REST = 0.95f;
    /** У велетня все більше. */
    float size = 1;
    private static final float RAD = (float) Math.PI / 180;

    /** Куди летить ланцюг: s - від 0 біля руки до 1 на вантажі, t - тіки від початку руху. */
    interface Drive {
        float[] at(float s, float t);
    }

    // ---- Удари серії: {мить, убік, угору, відстань} вантажу ----

    /** Мить, коли вантаж проходить перед тілом; рухи рук підігнані під неї. */
    static final float HIT = 4.3f;
    private static final float[][][] SWINGS = {
            {{0, 40, -62, 0.95f}, {1.4f, 118, -8, 1.3f}, {2.4f, 112, 14, 2.4f}, {3.4f, 70, 9, 4.2f}, {4.3f, 4, 1, 5.4f}, {5.3f, -62, -3, 5.2f}, {6.8f, -108, -7, 3.6f}, {9, -118, -26, 1.9f}, {12, -80, -58, 1.1f}, {15, -40, -74, 0.95f}},
            {{0, -60, -56, 0.95f}, {1.4f, -128, -6, 1.3f}, {2.4f, -116, 4, 2.4f}, {3.4f, -72, -1, 4.2f}, {4.3f, -4, -7, 5.4f}, {5.3f, 60, -6, 5.2f}, {6.8f, 108, -2, 3.6f}, {9, 116, -22, 1.9f}, {12, 78, -56, 1.1f}, {15, 34, -74, 0.95f}},
            {{0, 10, -60, 0.95f}, {1.6f, 8, -160, 1.4f}, {2.5f, 5, -215, 2.6f}, {3.4f, 2, -268, 4.3f}, {4.3f, 0, -345, 5.7f}, {4.8f, 0, -374, 5.9f}, {6.6f, 0, -374, 5.7f}, {9, 0, -386, 3.2f}, {12, 6, -412, 1.3f}, {15, 10, -430, 0.95f}},
            {{0, 40, -60, 0.95f}, {1.4f, 120, -4, 1.5f}, {2.6f, 96, 5, 3.2f}, {4.3f, 0, 4, 4.8f}, {6.4f, -180, 6, 5}, {8.5f, -360, 3, 5}, {10.6f, -540, 5, 4.9f}, {12.4f, -676, 2, 4.2f}, {14.6f, -770, -14, 2.4f}, {17, -800, -50, 1.2f}, {19, -810, -74, 0.95f}},
            {{0, 40, -62, 0.95f}, {1.3f, 24, -140, 1.3f}, {2.4f, 12, -96, 2.6f}, {3.3f, 4, -48, 4.2f}, {4.3f, 0, 6, 5.2f}, {5.6f, -4, 64, 5}, {7.5f, -8, 104, 3.4f}, {10, -10, 118, 1.8f}, {13, 20, 20, 1}, {16, 30, -74, 0.95f}}};

    /** Удар номер which від 0; reach - де зупиняється вантаж, near - наскільки нахилено погляд. */
    static Drive swing(int which, float reach, float pitch) {
        float[][] k = SWINGS[which];
        float most = 0;
        for (float[] row : k) most = Math.max(most, row[3]);
        float far = Math.max(1, reach) / most, down = which == 2 || which == 4 ? 1 : 0.75f, tail = which == 3 ? 1.5f : 1.05f;
        return (s, t) -> {
            float[] v = sample(k, Math.max(0, t - tail * (float) Math.pow(s, 1.25) + tail)), r = sample(k, t);
            return tilt(polar(v[1], v[2], (REST + (r[3] - REST) * far) * s), pitch * down * Math.min(1, t / 2) * Math.max(0, Math.min(1, (13 - t) / 3)));
        };
    }

    /** Кружляння збоку: у бою вантаж не висить, а малює кола. */
    static Drive twirl(float radius) {
        return (s, t) -> {
            float w = t * 0.62f - 1.5f * s * s;
            return new float[]{(0.18f + 0.1f * (float) Math.sin(t * 0.13f)) * s, (float) Math.sin(-w) * radius * s, (float) Math.cos(w) * radius * s};
        };
    }

    /** Млин над головою. up - наскільки вище кисті площина кола. */
    static Drive mill(float radius, float up, float speed) {
        return (s, t) -> {
            float w = -t * speed + 1.15f * s * s, rise = up * (float) Math.sqrt(s) + 0.12f * s * (float) Math.sin(t * 0.21f + s);
            return new float[]{(float) Math.sin(w) * radius * s, rise, (float) Math.cos(w) * radius * s};
        };
    }

    /** Кидок до точки to: ланцюг розмотується хвилями, натягується, а після back сповзає назад. */
    static Drive cast(float[] to, float out, float back) {
        float whole = Forge.len(to);
        float[] d = to.clone();
        Forge.norm(d);
        float[] x = Math.abs(d[1]) < 0.95f ? Forge.cross(d, new float[]{0, 1, 0}) : new float[]{1, 0, 0};
        Forge.norm(x);
        float[] y = Forge.cross(x, d);
        return (s, t) -> {
            float go = Math.min(1, t / out), k = go * (2 - go), home = back > 500 ? 0 : Math.max(0, Math.min(1, (t - back) / 6)), l = Math.max(REST * 0.8f, whole * k * (1 - home * home));
            float slack = (1 - k) + 0.9f * home + 0.05f, wave = slack * 0.34f * (float) Math.sin(s * Math.PI), a = s * 11 - t * 1.7f;
            float[] r = new float[3];
            for (int i = 0; i < 3; i++) r[i] = d[i] * l * s + (x[i] * (float) Math.sin(a) + y[i] * (float) Math.cos(a * 0.8f)) * wave;
            r[1] -= 0.25f * home * (float) Math.sin(s * Math.PI);
            return r;
        };
    }

    private static float[] polar(float side, float up, float r) {
        float c = (float) Math.cos(up * RAD) * r;
        return new float[]{(float) Math.sin(side * RAD) * c, (float) Math.sin(up * RAD) * r, (float) Math.cos(side * RAD) * c};
    }

    /** Нахил погляду: плюс - униз. */
    private static float[] tilt(float[] v, float pitch) {
        float c = (float) Math.cos(pitch * RAD), s = (float) Math.sin(pitch * RAD);
        return new float[]{v[0], v[1] * c - v[2] * s, v[2] * c + v[1] * s};
    }

    /** Плавна крива крізь ключі без перельотів. */
    static float[] sample(float[][] k, float t) {
        int n = k.length, i = 0;
        if (t <= k[0][0]) return k[0];
        if (t >= k[n - 1][0]) return k[n - 1];
        while (k[i + 1][0] < t) i++;
        float[] r = new float[k[0].length];
        float h = k[i + 1][0] - k[i][0], u = (t - k[i][0]) / h, u2 = u * u, u3 = u2 * u;
        for (int c = 1; c < r.length; c++) r[c] = (2 * u3 - 3 * u2 + 1) * k[i][c] + (u3 - 2 * u2 + u) * h * slope(k, i, c) + (3 * u2 - 2 * u3) * k[i + 1][c] + (u3 - u2) * h * slope(k, i + 1, c);
        r[0] = t;
        return r;
    }

    private static float slope(float[][] k, int i, int c) {
        if (i == 0 || i == k.length - 1) return 0;
        float a = (k[i][c] - k[i - 1][c]) / (k[i][0] - k[i - 1][0]), b = (k[i + 1][c] - k[i][c]) / (k[i + 1][0] - k[i][0]);
        return a * b <= 0 ? 0 : 2 * a * b / (a + b);
    }

    // ---- Мотузка ----

    /** Точки у світі: теперішні й тік тому. */
    private final double[][] now = new double[N][3], last = new double[N][3];
    private boolean fresh = true;
    private Drive drive;
    /** Наскільки ланцюг веде рух, а не вага, і скільки цей рух триває. */
    private float weight, lastWeight, since;

    void lead(Drive d, float t) {
        if (d != null && drive == null) since = t;
        drive = d;
    }

    /** Одразу новий рух: ланцюг підхоплює його з того місця, де летів. */
    void restart() {
        weight *= 0.25f;
        lastWeight *= 0.25f;
    }

    /**
     * Один тік. hand - кисть у світі, yaw - куди дивиться тіло в градусах гри, t - час руху, ground - висота підлоги,
     * body - вісь тіла, крізь яке ланцюг не проходить: {x, z, верх}.
     */
    void tick(double[] hand, float yaw, float t, double ground, double[] body) {
        if (fresh || dist(hand, now[0]) > 6 * size) {
            for (int i = 0; i < N; i++) for (int k = 0; k < 3; k++) now[i][k] = last[i][k] = hand[k] - (k == 1 ? REST * size * i / (N - 1.0) : 0);
            fresh = false;
        }
        lastWeight = weight;
        weight = drive == null ? Math.max(0, weight - 0.2f) : Math.min(1, weight + 0.4f);
        double[][] was = new double[N][];
        for (int i = 0; i < N; i++) was[i] = now[i].clone();
        for (int i = 1; i < N; i++) {
            double heavy = i == N - 1 ? 0.95 : 0.9;
            for (int k = 0; k < 3; k++) {
                double v = (now[i][k] - last[i][k]) * heavy;
                now[i][k] += Math.max(-1.5, Math.min(1.5, v)) - (k == 1 ? 0.055 : 0);
            }
        }
        now[0] = hand.clone();
        // У польоті ланцюг довший; коли падає вільно - змотується назад до руки
        double[] tip = now[N - 1];
        double out = Math.max(REST * size, Math.min(dist(tip, hand), 8 * size) * 0.86), step = out / (N - 1);
        for (int round = 0; round < 12; round++) {
            for (int i = 1; i < N; i++) {
                double[] a = now[i - 1], b = now[i];
                double dx = b[0] - a[0], dy = b[1] - a[1], dz = b[2] - a[2], l = Math.sqrt(dx * dx + dy * dy + dz * dz) + 1e-9;
                if (l <= step) continue;
                double k = (l - step) / l * (i == 1 ? 1 : 0.5);
                if (i > 1) {
                    a[0] += dx * k;
                    a[1] += dy * k;
                    a[2] += dz * k;
                }
                b[0] -= dx * k;
                b[1] -= dy * k;
                b[2] -= dz * k;
            }
            now[0] = hand.clone();
        }
        for (int i = 1; i < N; i++) {
            double[] p = now[i];
            if (p[1] < ground + 0.03) { // лежить на землі й тягнеться слідом
                p[1] = ground + 0.03;
                p[0] += (was[i][0] - p[0]) * 0.35;
                p[2] += (was[i][2] - p[2]) * 0.35;
            }
            double dx = p[0] - body[0], dz = p[2] - body[1], l = Math.sqrt(dx * dx + dz * dz);
            if (p[1] < body[2] && l < 0.27 * size && l > 1e-4) {
                p[0] = body[0] + dx / l * 0.27 * size;
                p[2] = body[1] + dz / l * 0.27 * size;
            }
        }
        for (int i = 0; i < N; i++) System.arraycopy(was[i], 0, last[i], 0, 3);
        if (drive != null && weight > 0) for (int i = 1; i < N; i++) {
            double[] p = place(drive, hand, yaw, i / (N - 1f), t, ground), q = place(drive, hand, yaw, i / (N - 1f), t - 1, ground);
            for (int k = 0; k < 3; k++) {
                now[i][k] += (p[k] - now[i][k]) * weight;
                last[i][k] += (q[k] - last[i][k]) * weight;
            }
        }
    }

    private static double[] place(Drive d, double[] hand, float yaw, float s, float t, double ground) {
        float[] v = d.at(s, t);
        double a = Math.toRadians(yaw), sin = Math.sin(a), cos = Math.cos(a);
        // Гра дивиться вздовж (-sin, cos), праворуч від неї (-cos, -sin)
        return new double[]{hand[0] - cos * v[0] - sin * v[2], Math.max(ground + 0.03, hand[1] + v[1]), hand[2] - sin * v[0] + cos * v[2]};
    }

    /**
     * Де ланцюг у цьому кадрі, відносно точки eye. hand - де кисть саме зараз: перші ланки завжди при ній.
     * back - на скільки тіків раніше: з цього складається слід.
     */
    float[][] path(double[] hand, float yaw, float t, float delta, double ground, double[] eye, float back) {
        float w = lastWeight + (weight - lastWeight) * delta;
        w = w * w * (3 - 2 * w);
        float[][] r = new float[N][3];
        double[] off = new double[3];
        for (int k = 0; k < 3; k++) off[k] = hand[k] - (last[0][k] + (now[0][k] - last[0][k]) * delta);
        for (int i = 0; i < N; i++) {
            float s = i / (N - 1f);
            double[] p = new double[3];
            for (int k = 0; k < 3; k++) p[k] = last[i][k] + (now[i][k] - last[i][k]) * delta + off[k] * (1 - s) * (1 - s);
            if (drive != null && w > 0.001f) {
                double[] d = place(drive, hand, yaw, s, t - back, ground);
                for (int k = 0; k < 3; k++) p[k] += (d[k] - p[k]) * w;
            }
            for (int k = 0; k < 3; k++) r[i][k] = (float) (p[k] - eye[k]);
        }
        return r;
    }

    float led(float delta) {
        return lastWeight + (weight - lastWeight) * delta;
    }

    double[] tip() {
        return now[N - 1];
    }

    private static double dist(double[] a, double[] b) {
        double x = a[0] - b[0], y = a[1] - b[1], z = a[2] - b[2];
        return Math.sqrt(x * x + y * y + z * z);
    }
}
