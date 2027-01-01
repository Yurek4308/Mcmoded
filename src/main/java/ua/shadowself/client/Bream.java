package ua.shadowself.client;

/**
 * Риба-острів: лоб у мусі стирчить із води, око завбільшки з діжку, а паща ширша за хату. Один піксель тут - понад третину блока.
 * Початок координат - середина острова на поверхні води, голова дивиться вперед. Чиста математика.
 */
final class Bream extends Brush {
    /** У скільки разів більша за звичайні істоти. */
    static final float BIG = 6;

    static final class Skin extends Hide {
        private static final Sheet SHEET = new Sheet();
        static final Box TRUNK = SHEET.box(-20, -16, -9, 40, 16, 18, 0.8f), HEAD = SHEET.box(-15, -6, 0, 30, 13, 17, 0.9f), JAW = SHEET.box(-14, -5, 0, 28, 5, 17, 0.9f);
        static final Box RUMP = SHEET.box(-11, -12, -8, 22, 12, 16, 0.8f), STEM = SHEET.box(-5, -9, -8, 10, 9, 16), FLUKE = SHEET.box(-1, -14, -12, 2, 28, 12, 0.85f), FIN = SHEET.box(0, -1, -8, 24, 2, 14, 0.85f);
        static final Box SIDE = SHEET.box(0, -12, -9, 6, 12, 18, 0.8f), EYE = SHEET.box(-3.5f, -3.5f, -3.5f, 7, 7, 7), PLAIN = SHEET.box(-4, -4, -4, 8, 8, 8);

        Skin() {
            super(BREAM);
            grain(PLAIN);
            flow(0);
        }

        /** Мул, луска, мох; унизу бліде черево. */
        private int mud(int f, int u, int v, float x, float y, float z, float low, float high) {
            float up = (y - low) / (high - low);
            if (f == BOTTOM) return hash(u / 2, v / 2, 5) > 0.7f ? PLATE : PLATE + 1;
            boolean scale = (u + (v / 2 % 2) * 2) % 4 == 0 && v % 2 == 0;
            if (f != TOP && up < 0.3f + 0.1f * sin(u * 0.7f)) return scale ? PLATE : hash(u, v, f) > 0.6f ? PLATE + 1 : 3;
            float moss = sin(x * 0.33f + 1.7f * sin(z * 0.21f)) + sin(z * 0.4f - x * 0.17f) + (f == TOP ? 0.9f : up - 0.9f);
            int c = Math.round(1.2f + 1.1f * moss + 1.1f * (hash(u, v, f + 3) - 0.5f) - (scale ? 0.9f : 0));
            return Math.max(0, Math.min(5, c));
        }

        @Override
        void flow(float time) {
            this.time = time;
            paint(TRUNK, (f, u, v, x, y, z) -> mud(f, u, v, x, y, z, -16, 0));
            paint(SIDE, (f, u, v, x, y, z) -> mud(f, u, v, x, y, z, -13, 0));
            paint(RUMP, (f, u, v, x, y, z) -> mud(f, u, v, x, y, z, -12, 0));
            paint(STEM, (f, u, v, x, y, z) -> mud(f, u, v, x, y, z, -9, 0));
            paint(HEAD, (f, u, v, x, y, z) -> f == BOTTOM ? Math.abs(x) > 13 || z > 15 ? PLATE : maw(u, v) : f != TOP && y < -4.8f ? PLATE : f == FRONT && Math.abs(Math.abs(x) - 1.8f) < 0.9f && y < -1 && y > -3.4f ? 0 : mud(f, u, v, x, y, z, -12, 7));
            paint(JAW, (f, u, v, x, y, z) -> f == TOP ? Math.abs(x) > 12 || z > 15 ? PLATE : maw(u, v) : f != BOTTOM && v == 0 ? PLATE : mud(f, u, v, x, y, z, -9, 1));
            paint(FLUKE, (f, u, v, x, y, z) -> {
                if (f > RIGHT) return f == FRONT ? 1 : -1;
                float edge = -12 + 4.5f * (1 - Math.abs(y) / 14) + 1.6f * hash(v, 3, 7);
                return z < edge ? -1 : Math.abs(y) < 2 && z > -2 ? 2 : v % 3 == 0 ? 4 : z < edge + 1 ? 5 : 2 + (hash(u, v, 9) > 0.5f ? 1 : 0);
            });
            paint(FIN, (f, u, v, x, y, z) -> {
                if (f != TOP && f != BOTTOM) return f == RIGHT ? 1 : -1;
                float edge = -8 + 0.28f * x + 2 * hash(u, 4, 8), fore = 6 - 0.012f * x * x;
                return z < edge || z > fore ? -1 : u % 3 == 0 ? 4 : z < edge + 1 ? 5 : f == TOP ? 2 + (hash(u, v, 9) > 0.5f ? 1 : 0) : 1;
            });
            // Око старе, з пліснявою по краю; зіниця щілиною
            paint(EYE, (f, u, v, x, y, z) -> {
                if (f != FRONT) return f == BACK ? PLATE : hash(u, v, f) > 0.7f ? PLATE : PLATE + 2;
                float q = sq(x) + sq(y);
                return Math.abs(x) < 0.6f && Math.abs(y) < 2.6f ? 0 : q < 5.5f ? GLOW + 1 : q < 8.5f ? GLOW : hash(u, v, 4) > 0.6f ? PLATE + 1 : PLATE + 2;
            });
        }

        private int maw(int u, int v) {
            return hash(u / 2, v, 31) > 0.75f ? PLATE : 0;
        }
    }

    /** Рот; дрож; плямкає; куди дивиться кожне око; наскільки пірнула. */
    float open, shake, chew, deep, look, peek;
    int seed;
    final float[][] eyes = new float[2][3];

    Bream(float time) {
        super(Hide.FUR[Hide.BREAM], Hide.LIGHT[Hide.BREAM], Hide.STEEL[Hide.BREAM], Skin.PLAIN);
        this.time = time;
    }

    void draw(Cast cast, Drops drip) {
        c = cast;
        drops = drip;
        float swim = clamp(deep), slow = time * (0.02f + 0.05f * swim), wag = 0.05f + 0.16f * swim, tremble = 0.02f * shake * sin(time * 1.3f);
        // Тулуб із трьох частин, далі хвіст: хвиля біжить від голови
        float[] mid = place(0, -3.4f * P, 0, 0, tremble, 0);
        float[] fore = mul(mid, place(0, 0, 17 * P, 0.03f, 0, wag * 0.3f * sin(slow))), aft = mul(mid, place(0, 0, -17 * P, -0.05f, 0, -wag * 0.5f * sin(slow - 0.7f)));
        bulk(mid, 1.22f, 1.02f, 0);
        bulk(fore, 1.08f, 0.96f, 0);
        bulk(aft, 1.02f, 0.94f, 0);
        float[] rump = mul(aft, place(0, 0.4f * P, -14 * P, 0.06f, 0, -wag * sin(slow - 1.3f)));
        box(Skin.RUMP, rump, 0.2f, 0);
        float[] stem = mul(rump, place(0, -0.6f * P, -14 * P, 0.1f, 0, -wag * 1.6f * sin(slow - 1.9f)));
        box(Skin.STEM, stem, 0, 0);
        float[] fluke = mul(stem, place(0, -4 * P, -7 * P, 0, 0, -wag * 2.2f * sin(slow - 2.5f)));
        box(Skin.FLUKE, fluke, 0, THIN);
        float[] sail = mul(rump, place(0, 3 * P, 0, 0.5f, 0, 0));
        for (int j = 0; j < 12; j += 4) sail[j + 1] *= 0.42f;
        box(Skin.FLUKE, sail, 0, THIN);
        for (int i = 0; i < 2; i++) { // грудні плавці гребуть, задні ледь ворушаться
            float s = i == 0 ? 1 : -1, row = sin(time * (0.025f + 0.06f * swim) + i * 0.4f), beat = (0.12f + 0.4f * swim) * row;
            float[] f = mul(fore, place(s * 21 * P, -9 * P, 2 * P, 0.25f * row * (0.3f + swim), 0, 0));
            f = mul(f, place(0, 0, 0, 0, s * (-0.22f + beat), s * (0.35f + 0.15f * row)));
            mirror(f, s);
            box(Skin.FIN, f, 0, THIN);
            float[] g = mul(aft, place(s * 19 * P, -11 * P, -3 * P, 0, s * (-0.4f - 0.5f * beat), s * 0.7f));
            mirror(g, s * 0.6f);
            box(Skin.FIN, g, 0, THIN);
        }
        head(mul(fore, place(0, 0.6f * P, 8 * P, 0, tremble * 1.4f, wag * 0.3f * sin(slow + 0.5f))));
        for (int i = 0; i < 40; i++) { // черепашки по боках
            float s = i % 2 == 0 ? 1 : -1, r = 0.8f + 1.3f * hash(i, 8, 7), z = (hash(i, 5, 7) - 0.5f) * 46, y = -3 - 11 * hash(i, 6, 7);
            float[] q = mul(mid, place(s * (24.6f - Math.abs(z) * 0.1f + (y > -3.5f || y < -13 ? -4 : 1.6f)) * P, y * P, z * P, 0, -s * PI / 2, 0));
            plain(q, -r, 0, -r, r, r * 0.7f, r, Hide.PLATE + 1);
            plain(q, -r * 0.6f, r * 0.6f, -r * 0.6f, r * 0.6f, r * 1.2f, r * 0.6f, Hide.PLATE + 2);
        }
    }

    private static void mirror(float[] m, float s) {
        for (int j = 0; j < 12; j += 4) {
            m[j] *= s;
            m[j + 2] *= Math.abs(s);
        }
    }

    private void bulk(float[] m, float wide, float tall, int kind) {
        float[] q = m.clone();
        for (int j = 0; j < 12; j += 4) {
            q[j] *= wide;
            q[j + 1] *= tall;
        }
        box(Skin.TRUNK, q, 0, kind);
        for (int i = -1; i <= 1; i += 2) {
            float[] s = mul(q, place(i * 19.9f * P, -2 * P, 0, 0, 0, 0));
            mirror(s, i);
            for (int j = 0; j < 12; j += 4) s[j] /= wide;
            box(Skin.SIDE, s, 0, kind);
        }
    }

    // ---- Голова ----

    private void head(float[] neck) {
        float gape = 0.06f + 0.3f * open + 0.28f * chew * (0.5f + 0.5f * sin(time * 0.7f)), nod = 0.03f * sin(time * 0.03f) - 0.1f * open;
        neck = mul(neck, place(0, 0.4f * P, 0, 0, 0, 0));
        for (int j = 0; j < 12; j++) if (j % 4 < 3) neck[j] *= 1.12f;
        float[] h = mul(neck, place(0, 0, 0, nod - 0.04f, 0, 0));
        for (int j = 0; j < 12; j += 4) h[j] *= 1.28f;
        box(Skin.HEAD, h, 0, 0);
        float[] w = mul(neck, place(0, 0, 0, nod - 0.04f, 0, 0)); // те саме без розтягу
        float[] lip = mul(w, place(0, -3.4f * P, 17 * P, 0.1f, 0, 0)); // верхня губа нависає, на ній шрами від гачків
        plain(lip, -15, -2.6f, -2, 15, 2, 2.6f, 2);
        plain(lip, -11, -2.9f, -1, 11, 0.6f, 3.6f, 3);
        for (int i = 0; i < 4; i++) {
            float[] q = mul(lip, place((i * 6 - 9) * P, -1.4f * P, 3.4f * P, 0, 0.5f * (hash(i, 1, 3) - 0.5f), 0));
            plain(q, -0.3f, -1.2f, -0.3f, 0.3f, 1.6f, 0.6f, Hide.PLATE);
            if (i % 2 == 0) plain(q, 0, -3.4f, 0.2f, 0.4f, -0.8f, 0.6f, 0); // обірвана волосінь
        }
        // Надбрівні горби, ніздрі, роги з каменю
        for (int i = -1; i <= 1; i += 2) {
            plain(mul(w, place(i * 13 * P, 6.4f * P, 9 * P, -0.12f, i * -0.18f, 0)), -5, -1, -6, 5, 2, 5, 3);
            plain(mul(w, place(i * 8 * P, 7.4f * P, 3 * P, 0.2f, i * -0.3f, 0)), -2.4f, -1, -3, 2.4f, 2.2f, 3, 4);
            for (int j = 0; j < 3; j++) plain(mul(w, place(i * (4 + j * 5) * P, 7 * P, (14 - j * 5) * P, -0.5f - 0.2f * j, i * (-0.2f - 0.15f * j), 0)), -0.8f, 0, -0.8f, 0.8f, 2.6f + j, 0.8f, Hide.PLATE + 1);
        }
        float[] jaw = mul(neck, place(0, -5.4f * P, 0.5f * P, gape * 1.7f, 0, 0)), wide = jaw.clone();
        for (int j = 0; j < 12; j += 4) wide[j] *= 1.34f;
        box(Skin.JAW, wide, 0, 0);
        // Зуби в два ряди, криві, кожен довший за людину
        for (int i = 0; i < 34; i++) {
            boolean low = i % 2 == 0;
            float t = (i / 2 + 0.5f) / 17 * 2 - 1, a = Math.abs(t), x = a > 0.6f ? Math.signum(t) * (low ? 17.6f : 18) : t / 0.6f * 17, z = a > 0.6f ? 17 - (a - 0.6f) / 0.4f * 13 : 16.2f - 0.6f * sq(t / 0.6f);
            float len = (2.2f + 3.4f * hash(i, 2, 77)) * (low ? 1.1f : 0.9f), fat = 0.6f + 0.5f * hash(i, 3, 77);
            if (hash(i, 9, 77) > 0.9f) continue;
            float[] q = mul(low ? jaw : w, place(x * P, (low ? -0.3f : -5.7f) * P, z * P, (low ? 1 : -1) * (a > 0.6f ? 0.05f : 0.22f) + 0.2f * (hash(i, 4, 77) - 0.5f), 0.3f * (hash(i, 5, 77) - 0.5f) + (a > 0.6f ? Math.signum(t) * (low ? -0.16f : 0.16f) : 0), 0));
            float d = low ? 1 : -1;
            tooth(q, fat, 0, len * 0.5f, d, Hide.PLATE + 2);
            tooth(q, fat * 0.62f, len * 0.45f, len * 0.85f, d, Hide.PLATE + 3);
            tooth(q, fat * 0.3f, len * 0.8f, len * 1.1f, d, Hide.PLATE + 3);
        }
        // Вуса з підборіддя та бахрома водоростей
        for (int i = 0; i < 9; i++) {
            float x = (i - 4) * 3.6f, l = 4 + 7 * hash(i, 1, 5);
            float[] q = mul(jaw, place(x * P, -5 * P, (15 - 0.1f * x * x) * P, 0.2f * sin(time * 0.04f + i), 0.14f * sin(time * 0.05f + i * 2), 0));
            for (int j = 0; j < 5; j++) {
                float r = 0.7f * (1 - j / 6f);
                plain(q, -r, -l / 5 - 0.2f, -r, r, 0, r, j % 2 == 0 ? 2 : 4);
                q = mul(q, place(0, -l / 5 * P, 0, 0.2f * sin(time * 0.05f - j * 0.8f + i) + 0.25f * clamp(deep), 0.16f * sin(time * 0.045f - j + i * 2), 0));
            }
        }
        for (int i = 0; i < 2; i++) { // очі збоку, трохи вперед: дивляться на тебе, де б ти не був
            float s = i == 0 ? 1 : -1, out = 0.98f;
            float[] e = mul(w, place(s * 16.9f * P, 3.4f * P, 14.6f * P, 0, 0, s * (PI / 2 - out)));
            float turn = Math.max(-0.75f, Math.min(0.75f, wrapped(look - s * (PI / 2 - out)))), wide2 = 0.85f + 0.25f * shake;
            float[] ball = mul(e, place(0, 0, 0, -peek, 0, turn));
            for (int j = 0; j < 12; j++) if (j % 4 < 3) ball[j] *= wide2;
            box(Skin.EYE, ball, 0, VEINS);
            System.arraycopy(at(ball, 0, 0, 4 * P), 0, eyes[i], 0, 3);
            // Повіки: сонна, поки її не чіпають
            float blink = (float) Math.pow(Math.max(0, sin(time * 0.017f + seed)), 60), up = 0.25f + 0.75f * clamp(open * 1.6f) * (1 - blink);
            plain(e, -4.4f, 3.6f - 5.2f * (1 - up), -4, 4.4f, 5, 4.2f, 2);
            plain(e, -4.4f, -5, -4, 4.4f, -3.2f + 2 * (1 - up), 4.2f, 1);
            plain(e, -5, -5, -4.4f, -3.9f, 5, 3.4f, 1);
            plain(e, 3.9f, -5, -4.4f, 5, 5, 3.4f, 1);
        }
    }

    private void tooth(float[] q, float r, float a, float b, float d, int tone) {
        plain(q, -r, d > 0 ? a : -b, -r, r, d > 0 ? b : -a, r, tone);
    }

    private static float wrapped(float a) {
        a %= TAU;
        return a > PI ? a - TAU : a < -PI ? a + TAU : a;
    }
}
