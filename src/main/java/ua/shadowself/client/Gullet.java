package ua.shadowself.client;

/** Те, що тягне канат із того боку: провалля в землі, дві руки на краю, жовті очі в темряві й зуби, між якими застряг канат. Чиста математика. */
final class Gullet extends Brush {
    static final float BIG = 2.5f;

    static final class Skin extends Hide {
        private static final Sheet SHEET = new Sheet();
        static final Box SNOUT = SHEET.box(-11, 0, -4, 22, 9, 18), JAW = SHEET.box(-10, -5, -4, 20, 5, 18), ARM = SHEET.box(-2.5f, -12, -2.5f, 5, 13, 5), PALM = SHEET.box(-3.5f, -2, -1, 7, 3, 7), PLAIN = SHEET.box(-4, -4, -4, 8, 8, 8);

        Skin() {
            super(GULLET);
            grain(PLAIN);
            flow(0);
        }

        private int hide(int f, int u, int v, float x, float y, float z, float up) {
            float wet = sin(x * 0.5f + 1.6f * sin(z * 0.4f + y * 0.3f)) + sin(z * 0.6f - x * 0.3f);
            return Math.max(0, Math.min(5, Math.round(1.5f + 0.9f * wet + up + 0.8f * (hash(u, v, f) - 0.5f))));
        }

        @Override
        void flow(float time) {
            this.time = time;
            paint(SNOUT, (f, u, v, x, y, z) -> f == BOTTOM ? hash(u / 2, v, 3) > 0.6f ? 4 : 3 : f != TOP && y < 1 ? 5 : f == FRONT && y > 4 && y < 7 && Math.abs(Math.abs(x) - 2.5f) < 1 ? 0 : hide(f, u, v, x, y, z, f == TOP ? 0.5f : 0));
            paint(JAW, (f, u, v, x, y, z) -> f == TOP ? hash(u / 2, v, 4) > 0.6f ? 4 : 3 : f != BOTTOM && y > -1 ? 5 : hide(f, u, v, x, y, z, -0.4f));
            paint(ARM, (f, u, v, x, y, z) -> hide(f, u, v, x, y, z, 0));
            paint(PALM, (f, u, v, x, y, z) -> hide(f, u, v, x, y, z, 0.3f));
        }
    }

    /** Наскільки вилізло; ривок; кінець: витягли чи втекло. */
    float out = 0.45f, jerk, won, lost;
    int seed;
    final float[] bite = new float[3];
    final float[][] eyes = new float[6][3];

    Gullet(float time) {
        super(Hide.FUR[Hide.GULLET], Hide.LIGHT[Hide.GULLET], Hide.STEEL[Hide.GULLET], Skin.PLAIN);
        this.time = time;
    }

    void draw(Cast cast, Drops drip) {
        c = cast;
        drops = drip;
        float end = Math.max(won, lost), close = clamp(end * 2.2f - 1.2f), r = 21 * (1 - close);
        for (int i = 0; i < 12 && r > 0.5f; i++) { // провалля: чорне коло й тріснутий край
            float a = i * TAU / 12;
            plain(place(0, 0.02f + 0.0006f * i, 0, 0, 0, a), -r * 0.27f, 0, 0, r * 0.27f, 0.1f, r, 0);
            float[] q = place(sin(a) * r * P, 0, cos(a) * r * P, -0.4f - 0.2f * hash(i, 1, 3), 0.2f * (hash(i, 2, 3) - 0.5f), a);
            plain(q, -r * 0.27f, -1, -1, r * 0.25f, 1.3f + 1.6f * hash(i, 3, 3), 1.4f + 2 * hash(i, 4, 3), i % 3 == 0 ? 2 : 1);
        }
        if (close >= 1) return;
        float rise = mix(-17, 1, smooth(out)) + 16 * (float) Math.sin(Math.min(1, won * 1.6f) * PI) * (won > 0 ? 1 : 0) - 26 * smooth(won * 1.8f - 0.8f) - 24 * lost, gape = 0.3f + 0.12f * sin(time * 0.08f) + 0.5f * (won > 0 ? sin(Math.min(1, won * 1.5f) * PI) : 0) - 0.12f * jerk, shake = 0.05f * sin(time * 1.9f) * (jerk + (won > 0 ? 1 - won : 0));
        float[] h = place(0, rise * P, (1 - 3 * jerk) * P, -0.5f - 0.35f * won, shake, 0.06f * sin(time * 0.05f));
        float[] up = mul(h, place(0, 0, 0, -gape * 0.5f, 0, 0)), low = mul(h, place(0, 0, 0, gape, 0, 0));
        box(Skin.SNOUT, up, 0, 0);
        box(Skin.JAW, low, 0, 0);
        plain(up, -9, 8.6f, -3, 9, 11, 8, 2);
        plain(up, -6, 10.8f, -3, 6, 12.6f, 5, 3);
        for (int i = 0; i < 30; i++) {
            boolean down = i % 2 == 0;
            float t = (i / 2 + 0.5f) / 15 * 2 - 1, a = Math.abs(t), x = a > 0.62f ? Math.signum(t) * (down ? 10.6f : 9.6f) : t / 0.62f * (down ? 10 : 9), z = a > 0.62f ? 13.4f - (a - 0.62f) / 0.38f * 13 : 13.6f, l = 2.6f + 3.4f * hash(i, 5, 7);
            if (i == 14 && won > 0.25f) continue; // той, на якому тримався канат
            float[] q = mul(down ? up : low, place(x * P, (down ? 0.3f : -0.3f) * P, z * P, (down ? 1 : -1) * 0.12f, 0.24f * (hash(i, 6, 7) - 0.5f), 0));
            float s = down ? -1 : 1, w = 0.85f;
            plain(q, -w, s > 0 ? 0 : -l * 0.55f, -w * 0.8f, w, s > 0 ? l * 0.55f : 0, w * 0.8f, Hide.PLATE + 2);
            plain(q, -w * 0.55f, s > 0 ? l * 0.5f : -l, -w * 0.5f, w * 0.55f, s > 0 ? l : -l * 0.5f, w * 0.5f, Hide.PLATE + 3);
        }
        System.arraycopy(at(up, 0, -0.6f * P, 13.6f * P), 0, bite, 0, 3);
        for (int i = 0; i < 6; i++) { // очі, по три з кожного боку
            float s = i % 2 == 0 ? 1 : -1, k = i / 2, open = clamp(1.1f - (float) Math.pow(Math.max(0, sin(time * 0.05f + i * 1.3f)), 30)) * (0.7f + 0.3f * jerk), size = 1.7f - 0.35f * k;
            float[] e = mul(up, place(s * (5.4f + 2.3f * k) * P, (11.2f - 1.7f * k) * P, (7.4f - 3 * k) * P, -0.15f, s * -0.2f, s * (0.25f + 0.3f * k)));
            plain(e, -size - 0.5f, -size - 0.5f, -1, size + 0.5f, size + 0.5f, 0.5f, 1);
            plain(e, -size, -size * open, 0, size, size * open, 0.9f, Hide.GLOW + 1);
            plain(e, -size * 0.25f, -size * open * 0.9f, 0.5f, size * 0.25f, size * open * 0.9f, 1.1f, 0);
            System.arraycopy(at(e, 0, 0, P), 0, eyes[i], 0, 3);
        }
        for (int i = 0; i < 2; i++) { // руки вчепились у край
            float s = i == 0 ? 1 : -1, pull = 0.6f * sin(time * 0.07f + i) + 2 * jerk, slip = won > 0 ? won * 14 : lost * 16;
            float[] hand = {s * (17.5f + 0.4f * pull) * P, (1.4f - slip) * P, (8 + pull) * P}, root = {s * 12 * P, (rise - 8) * P, -2 * P}, el = elbow(root, hand, 12 * P, s, 0.9f, -0.2f);
            box(Skin.ARM, rod(root, el, root, 12 * P, 0), 0.3f, 0);
            box(Skin.ARM, rod(el, hand, el, 12 * P, 0), 0, 0);
            float[] p = place(hand[0], hand[1], hand[2], 0.15f, 0, s * 0.35f);
            box(Skin.PALM, p, 0, 0);
            for (int k = 0; k < 4; k++) {
                float[] q = mul(p, place((k - 1.5f) * 1.8f * P, 0.2f * P, 5.6f * P, 0.1f, 0, (k - 1.5f) * 0.14f));
                plain(q, -0.75f, -0.8f, 0, 0.75f, 0.8f, 4, 2);
                q = mul(q, place(0, 0, 3.8f * P, 0.5f + 0.1f * sin(time * 0.1f + k), 0, 0));
                plain(q, -0.65f, -0.7f, 0, 0.65f, 0.7f, 3.6f, 3);
                plain(q, -0.45f, -0.5f, 3.4f, 0.45f, 0.4f, 6, Hide.PLATE + 1);
            }
        }
        for (int i = 0; i < many(10); i++) {
            float t = wrap(time * 0.04f + hash(i, 1, seed));
            drop(bite[0] + (hash(i, 2, seed) - 0.5f) * 1.1f, Math.max(0.02f, bite[1] - t * t * Math.max(0, bite[1])), bite[2] - 0.2f * hash(i, 3, seed), 0, 0.12f * t, 0, 0.8f * big() * sin(t * PI), false);
        }
    }

    /** Вузол навколо блока: кілька витків і кінець, що звисає. */
    void knot(Cast cast, float yaw) {
        c = cast;
        float[] q = place(0, 0, 0, 0, 0, yaw);
        for (int i = 0; i < 3; i++) plain(mul(q, place(0, (i - 1) * 1.7f * P, 0, 0.12f * (i - 1), 0.1f * i, 0)), -2.6f, -0.9f, -2.6f, 2.6f, 0.9f, 2.6f, Hide.PLATE + 1 + i % 2);
        plain(mul(q, place(0, 0, 1.6f * P, 0, 0, 0)), -1.3f, -1.6f, 0, 1.3f, 1.6f, 2, Hide.PLATE + 2);
        float[] t = mul(q, place(1.8f * P, -2 * P, 1.6f * P, 0.08f * sin(time * 0.05f), 0, 0.25f));
        for (int i = 0; i < 4; i++) {
            plain(t, -0.55f, -2.2f, -0.55f, 0.55f, 0, 0.55f, Hide.PLATE + 1 + i % 2);
            t = mul(t, place(0, -2.1f * P, 0, 0.1f * sin(time * 0.06f - i), 0, -0.1f));
        }
    }

    /** Гак на канаті й петля, за яку тримаються. */
    void sling(Cast cast) {
        c = cast;
        float[] q = place(0, 0, 0, 0.05f * sin(time * 0.3f), 0.06f * sin(time * 0.23f), 0);
        plain(q, -1.5f, 0.4f, -2, 1.5f, 1.6f, 2, 0);
        for (int s = -1; s <= 1; s += 2) {
            plain(q, s * 1.3f - 0.4f, -2.6f, -0.7f, s * 1.3f + 0.4f, 0.6f, 0.7f, 1);
            plain(q, s * 3.4f - 0.5f, -3.6f, -0.5f, s * 3.4f + 0.5f, -2.4f, 0.5f, Hide.PLATE + 2);
        }
        plain(q, -3.6f, -2.9f, -0.55f, 3.6f, -1.9f, 0.55f, Hide.PLATE + 1);
    }

    /** Червона шматина, зав'язана на канаті. */
    void rag(Cast cast) {
        c = cast;
        plain(place(0, 0, 0, 0, 0, 0), -2.1f, -2.1f, -1, 2.1f, 2.1f, 1, 5);
        for (int s = -1; s <= 1; s += 2) {
            float[] q = place(s * 0.8f * P, -1.8f * P, 0, 0.15f * sin(time * 0.13f + s), s * 0.25f, 0);
            for (int i = 0; i < 3; i++) {
                plain(q, -0.9f, -2.4f, -0.25f, 0.9f, 0, 0.25f, 5 - i % 2);
                q = mul(q, place(0, -2.3f * P, 0, 0.25f * sin(time * 0.16f - i + s), 0, 0));
            }
        }
    }

    /** Кручений канат між двома точками гладкої лінії. */
    void hawser(Cast cast, float[][] line, float fat, int row) {
        c = cast;
        float[][] f = frames(line);
        for (int j = 0; j + 1 < line.length; j++) {
            float len = (float) Math.sqrt(sq(line[j][0] - line[j + 1][0]) + sq(line[j][1] - line[j + 1][1]) + sq(line[j][2] - line[j + 1][2])) / P, r = fat * ((row + j) % 2 == 0 ? 1.1f : 0.9f);
            float[] m = blend(f[j], f[j + 1], 0.5f);
            for (int k = 0; k < 3; k++) m[k * 4 + 3] = (line[j][k] + line[j + 1][k]) / 2;
            m = mul(m, place(0, 0, 0, 0, 0, (row + j) * 0.8f));
            plain(m, -r, -len / 2 - 0.1f, -r, r, len / 2 + 0.1f, r, Hide.PLATE + ((row + j) % 2 == 0 ? 2 : 1));
        }
    }
}
