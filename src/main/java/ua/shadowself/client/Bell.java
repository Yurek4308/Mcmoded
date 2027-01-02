package ua.shadowself.client;

/**
 * Грозова медуза: дзвін із хмари, зсередини на нього тиснуть чиїсь обличчя, по вінцю кільце очей, а щупальця тягнуться аж до землі,
 * і дехто з них закінчується рукою. Нуль - низ дзвона. Чиста математика.
 */
final class Bell extends Brush {
    static final float BIG = 4.2f;

    static final class Skin extends Hide {
        private static final Sheet SHEET = new Sheet();
        // порядок важить: інакше аркуша не стане
        static final Box PLAIN = SHEET.box(-4, -4, -4, 8, 8, 8), DOME = SHEET.box(-9.5f, 0, -9.5f, 19, 5, 19, 1.5f), FRILL = SHEET.box(-11.5f, -4, 0, 23, 4, 1), RIM = SHEET.box(-11.5f, 0, -11.5f, 23, 3, 23, 1.5f), CROWN = SHEET.box(-6.5f, 0, -6.5f, 13, 4, 13, 1.5f), ARM = SHEET.box(-3, -30, 0, 6, 30, 1);

        Skin() {
            super(STORM);
            grain(PLAIN);
            flow(0);
        }

        /** Скільки в ній зараз струму. */
        float charge = 0.4f;

        private int cloud(int f, int u, int v, float x, float y, float z, float up) {
            float t = time * 0.03f, q = sin(x * 0.42f + 1.7f * sin(z * 0.31f + t) + t) + sin(z * 0.37f - y * 0.6f + 1.4f * sin(x * 0.27f - t * 1.3f)) + 0.7f * sin((x + z) * 0.9f + y + t * 2);
            float bolt = Math.abs(sin(x * 0.5f + 2.1f * sin(z * 0.45f + y * 0.7f + (float) Math.floor(time * 0.12f) * 1.9f)) + 0.45f * sin(z * 1.1f + y));
            if (bolt < 0.1f + 0.16f * charge && sin(x * 0.33f - z * 0.27f + time * 0.11f) > 0.25f - charge) return GLOW + (charge > 0.6f && hash(v, u, 3) > 0.5f ? 2 : 1);
            return Math.max(0, Math.min(5, Math.round(2 + 1.05f * q + up + 0.6f * (hash(u, v, f) - 0.5f))));
        }

        @Override
        void flow(float time) {
            this.time = time;
            paint(CROWN, (f, u, v, x, y, z) -> f == BOTTOM ? -1 : cloud(f, u, v, x, y + 9, z, f == TOP ? 1 : 0.4f));
            paint(DOME, (f, u, v, x, y, z) -> f == BOTTOM ? -1 : cloud(f, u, v, x, y + 4, z, f == TOP ? 0.8f : 0));
            paint(RIM, (f, u, v, x, y, z) -> f == BOTTOM ? Math.max(Math.abs(x), Math.abs(z)) > 9.5f ? 1 : -1 : cloud(f, u, v, x, y, z, f == TOP ? 0.5f : -0.5f));
            paint(FRILL, (f, u, v, x, y, z) -> f == TOP || f == BOTTOM || f < TOP ? -1 : y < -3.4f + 2.2f * Math.abs(sin(u * 0.7f + time * 0.05f)) ? -1 : v == 3 ? GLOW : 1 + v % 2);
            paint(ARM, (f, u, v, x, y, z) -> {
                if (f != FRONT && f != BACK) return -1;
                float w = 1.2f + 1.5f * Math.abs(sin(v * 0.45f + time * 0.04f)) * (1 - v / 40f);
                return Math.abs(x) > w ? -1 : Math.abs(x) < 0.6f ? hash(v, (int) (time * 0.1f), 2) > 0.8f ? GLOW + 1 : 5 : Math.abs(x) > w - 1 ? 4 : 3;
            });
        }
    }

    /** Гнів, сумирна, несе; замах; довжина щупалець у блоках; де біжить розряд; куди дивиться. */
    float rage = 1, meek, carry, wind, cut, room = 11, run = 9, yaw, drag;
    int kind, seed;
    final float[] core = new float[3];
    /** Кінці щупалець, у власних осях: туди екран пускає струм. */
    final float[][] tips = new float[12][3], roots = new float[12][3];

    Bell(float time) {
        super(Hide.FUR[Hide.STORM], Hide.LIGHT[Hide.STORM], Hide.STEEL[Hide.STORM], Skin.PLAIN);
        this.time = time;
    }

    void draw(Cast cast, Drops drip) {
        c = cast;
        drops = drip;
        float beat = time * (0.07f + 0.05f * wind), pulse = (float) Math.pow(0.5f + 0.5f * sin(beat), 2), squeeze = 1 - 0.1f * pulse - 0.1f * wind, tall = 1 + (0.16f * pulse + 0.14f * wind) * (1 - 0.75f * carry);
        float[] m = place(0, 0, 0, 0.05f * sin(time * 0.031f + seed), 0.05f * sin(time * 0.027f), 0);
        float[] d = m.clone();
        for (int j = 0; j < 12; j += 4) {
            d[j] *= squeeze;
            d[j + 1] *= tall;
            d[j + 2] *= squeeze;
        }
        box(Skin.CROWN, mul(d, place(0, 7.6f * P, 0, 0, 0, 0)), 0, THIN | VEINS);
        box(Skin.DOME, mul(d, place(0, 2.8f * P, 0, 0, 0, 0)), 0, THIN | VEINS);
        box(Skin.RIM, d, 0, THIN | VEINS);
        plain(mul(d, place(0, 11.4f * P, 0, 0, 0, 0)), -3.5f, 0, -3.5f, 3.5f, 1.3f, 3.5f, 4);
        for (int i = 0; i < 4; i++) {
            float[] q = mul(d, place(0, 0.3f * P, 0, 0, 0, i * PI / 2));
            box(Skin.FRILL, mul(q, place(0, 0, 11 * P, -0.25f - 0.3f * pulse + 0.06f * sin(time * 0.09f + i), 0, 0)), 0, THIN | VEINS);
        }
        faces(d);
        eyes(d);
        maw(d, pulse);
        for (int i = 0; i < 4; i++) { // ротові лопаті, мов рване мереживо
            float a = i * PI / 2 + 0.5f, len = Math.min(1, room / 9) * (1 - 0.35f * meek);
            float[] q = mul(m, place(sin(a) * 3 * P, 0.5f * P, cos(a) * 3 * P, 0, 0, a));
            int n = i;
            soft(Skin.ARM, 1, 9, 0, THIN | VEINS, y -> {
                float t = clamp(-y / 30);
                float[] w = mul(q, place(1.6f * P * sin(time * 0.05f - t * 5 + n) * t, 0, (1.2f * sin(time * 0.045f - t * 4 + n * 2) - 5 * drag) * t * P * 2, -0.1f - 0.2f * t, 0.1f * sin(time * 0.04f - t * 3 + n), 0.5f * sin(time * 0.03f - t * 2 + n)));
                for (int j = 0; j < 12; j += 4) w[j + 1] *= len;
                return w;
            });
        }
        for (int i = 0; i < 12; i++) tentacle(m, i);
    }

    /** Обличчя, що тиснуть на дзвін зсередини: роти розтулені, звуку нема. */
    private void faces(float[] d) {
        for (int i = 0; i < 5; i++) {
            float a = i * TAU / 5 + 0.35f, push = 0.5f + 0.5f * sin(time * 0.045f + i * 2.3f), out = (0.4f + 1.8f * push * push) * (1 - 0.6f * meek);
            float[] q = mul(d, place(sin(a) * 8.2f * P, (4.9f + 0.7f * sin(i * 3)) * P, cos(a) * 8.2f * P, 0, 0.2f * sin(time * 0.03f + i), a));
            q = mul(q, place(0, 0, out * P, 0, 0, 0));
            plain(q, -2.1f, -2.2f, -1, 2.1f, 2.6f, 1.1f, 4);
            plain(q, -1.5f, -3.1f, -1, 1.5f, -2, 0.9f, 4);
            plain(q, -2.2f, 1.1f, 0.9f, 2.2f, 1.9f, 1.7f, 5);
            plain(q, -0.45f, -0.6f, 1, 0.45f, 1.2f, 1.9f, 5);
            for (int s = -1; s <= 1; s += 2) plain(q, s * 1.1f - 0.65f, 0, 0.9f, s * 1.1f + 0.65f, 1.1f, 1.25f, 0);
            float gape = 0.6f + 0.9f * push;
            plain(q, -0.9f, -1.2f - gape, 0.8f, 0.9f, -0.9f, 1.25f, 0);
        }
    }

    /** Кільце очей: кліпають хвилею, і всі дивляться на тебе. */
    private void eyes(float[] d) {
        int n = 14;
        for (int i = 0; i < n; i++) {
            float a = i * TAU / n + 0.2f, flat = 0.97f / Math.max(Math.abs(sin(a)), Math.abs(cos(a))), r = 11.4f * Math.min(1.12f, flat), size = 0.9f + 0.5f * hash(i, 1, 4);
            float blink = (float) Math.pow(Math.max(0, sin(time * 0.06f - i * 0.45f)), 22), open = clamp((1 - blink) * (1 - 0.55f * meek) * (0.75f + 0.4f * wind));
            float[] e = mul(d, place(sin(a) * r * P, 1.5f * P, cos(a) * r * P, 0.2f, 0, a));
            plain(e, -size - 0.4f, -size - 0.3f, -0.6f, size + 0.4f, size + 0.3f, 0.35f, 0);
            if (open > 0.12f) {
                float look = Math.max(-0.5f, Math.min(0.5f, off(yaw - a) * 0.5f)) * size;
                plain(e, -size, -size * open, 0, size, size * open, 0.6f, Hide.GLOW + 2);
                plain(e, look - size * 0.4f, -Math.min(size * 0.5f, size * open), 0.3f, look + size * 0.4f, Math.min(size * 0.5f, size * open), 0.8f, Hide.GLOW);
                plain(e, look - size * 0.16f, -Math.min(size * 0.4f, size * open), 0.5f, look + size * 0.16f, Math.min(size * 0.4f, size * open), 0.95f, 0);
            }
        }
    }

    private static float off(float a) {
        a %= TAU;
        return a > PI ? a - TAU : a < -PI ? a + TAU : a;
    }

    /** Знизу паща: зуби колом, у глибині горить. */
    private void maw(float[] d, float pulse) {
        float[] q = mul(d, place(0, -0.4f * P, 0, 0, 0, time * 0.008f));
        plain(q, -3.6f, 0.8f, -3.6f, 3.6f, 1.6f, 3.6f, 0);
        plain(q, -2, 0.3f, -2, 2, 1.1f, 2, Hide.GLOW + (wind > 0.5f ? 2 : 0));
        for (int i = 0; i < 14; i++) {
            float a = i * TAU / 14, l = 2 + 1.8f * hash(i, 2, 9);
            float[] t = mul(q, place(sin(a) * 4.3f * P, 1.2f * P, cos(a) * 4.3f * P, 0, 0, a));
            t = mul(t, place(0, 0, 0, 0.5f + 0.35f * pulse - 0.6f * wind, 0, 0));
            plain(t, -0.55f, -l, -0.45f, 0.55f, 0.4f, 0.45f, Hide.PLATE + 2);
            plain(t, -0.3f, -l - 1.3f, -0.3f, 0.3f, -l, 0.3f, Hide.PLATE + 3);
        }
        System.arraycopy(at(q, 0, 0, 0), 0, core, 0, 3);
    }

    private void tentacle(float[] m, int i) {
        float a = i * TAU / 12 + 0.13f, r = 8.4f + 1.6f * (i % 2), whole = room * 16 / BIG, len = (whole + 1.5f - 3 * hash(i, 3, 4)) * mix(1, 0.72f, meek) * (carry > 0.5f ? 0.55f + 0.2f * hash(i, 4, 4) : 1);
        int n = near ? 13 : 9;
        float[] q = mul(m, place(sin(a) * r * P, 0.4f * P, cos(a) * r * P, 0, 0, a));
        System.arraycopy(at(q, 0, 0, 0), 0, roots[i], 0, 3);
        float cage = kind == 2 ? Math.max(wind, cut) : 0, lift = kind == 3 ? 0.35f * wind : 0;
        for (int j = 0; j < n; j++) {
            float t = j / (float) n, w = (0.85f - 0.45f * t) * (1 + 0.14f * sin(time * 0.2f - j)), step = len / n * (1 - lift);
            float bendX = (0.045f + 0.03f * meek) * sin(time * 0.05f - j * 0.55f + i * 1.7f) + cage * (j < 4 ? -0.11f : 0.07f) + 0.05f * drag - 0.10f * meek * (j > n / 2 ? 1 : 0), bendZ = 0.045f * sin(time * 0.043f - j * 0.5f + i * 2.6f);
            q = mul(q, place(0, j == 0 ? 0 : -step * P, 0, bendX, bendZ, 0));
            boolean hot = Math.abs(run * n - j) < 1.3f;
            plain(q, -w, -step - 0.3f, -w, w, 0.2f, w, hot ? Hide.GLOW + 2 : j % 3 == 0 ? 3 : 2);
            if (!hot && (j + i) % 3 == 1) plain(q, -w - 0.3f, -step * 0.5f - 0.5f, -w - 0.3f, w + 0.3f, -step * 0.5f + 0.4f, w + 0.3f, hash(j, i, (int) (time * 0.12f)) > 0.72f - 0.3f * wind ? Hide.GLOW + 1 : 4);
            if (j == n - 1) {
                System.arraycopy(at(q, 0, -step * P, 0), 0, tips[i], 0, 3);
                if (i % 3 == 0) { // рука, бліда й мокра
                    float[] h = mul(q, place(0, -step * P, 0, 0.15f * sin(time * 0.06f + i), 0, 0));
                    plain(h, -1.1f, -2.4f, -0.5f, 1.1f, 0.3f, 0.5f, Hide.PLATE + 2);
                    for (int k = 0; k < 4; k++) {
                        float curl = 0.25f + 0.3f * sin(time * 0.05f + k * 0.5f + i);
                        float[] g = mul(h, place((k - 1.5f) * 0.6f * P, -2.2f * P, 0, curl * 0.6f, (k - 1.5f) * -0.1f, 0));
                        plain(g, -0.24f, -1.7f, -0.25f, 0.24f, 0.2f, 0.25f, Hide.PLATE + 2);
                        g = mul(g, place(0, -1.6f * P, 0, curl, 0, 0));
                        plain(g, -0.2f, -1.5f, -0.2f, 0.2f, 0.1f, 0.2f, Hide.PLATE + 1);
                    }
                } else plain(q, -0.25f, -step - 1.4f, -0.25f, 0.25f, -step, 0.25f, Hide.GLOW + 1);
            }
        }
    }
}
