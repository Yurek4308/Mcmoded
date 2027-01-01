package ua.shadowself.client;

/** Купол повітряної кулі: шістнадцять клинів нічного сукна й старого шовку, зорі, пояс із місяцями, латки; між клинами він надимається. Чиста математика. */
final class Silk extends Brush {
    static final class Skin extends Hide {
        private static final Sheet SHEET = new Sheet();
        /** Спереду один двоклин, ззаду другий. */
        static final Box CLOTH = SHEET.box(0, 0, 0, 24, 112, 1), PLAIN = SHEET.box(0, 0, 0, 1, 1, 1);

        Skin() {
            super(SILK);
            flow(0);
        }

        @Override
        void flow(float time) {
            this.time = time;
            paint(CLOTH, (f, u, v, x, y, z) -> {
                if (f < FRONT) return 1;
                int side = f == FRONT ? 0 : 1, q = u % 12;
                boolean dark = u < 12;
                float m = Math.abs(q - 5.5f);
                if (q == 0) return dark ? 0 : PLATE; // шов
                if (v > 104) return v == 105 ? 5 : (v + u) % 5 == 0 ? 4 : 1; // спідниця навколо отвору
                if (v < 9) return v == 8 ? 5 : dark ? 2 : 3;
                if (v >= 44 && v < 66) { // пояс: місяць у кожному клині, по краях зубці
                    int e = Math.min(v - 44, 65 - v);
                    if (e == 0) return PLATE + 2;
                    if (e < 4 && e - 1 < 3.4f - m * 0.62f) return PLATE + 2;
                    float cx = q - 5.5f, cy = (v - 54.5f) * 0.92f;
                    boolean disc = cx * cx + cy * cy < 13.5f, bite = sq(cx - (dark ? 1.9f : -1.9f)) + cy * cy * 1.05f < 9.4f;
                    return disc && !bite ? GLOW + 2 : (q + v) % 7 == 0 ? 2 : 1;
                }
                if (dark) { // ніч: зорі мерехтять
                    float h = hash(u, v, side + 3);
                    if (h > 0.982f) return hash(u, v, (int) (time * 0.03f + h * 900)) > 0.25f ? GLOW + 2 : GLOW + 1;
                    float fade = v / 112f;
                    return Math.max(1, Math.min(4, Math.round(3.2f - 2.3f * fade + 0.8f * (hash(u / 2, v / 5, side + 8) - 0.5f) - (q > 9 ? 0.6f : 0))));
                }
                int pu = (q - 1) / 5, pv = v / 9; // шовк у латках
                if (hash(pu, pv, side + 21) > 0.86f) {
                    boolean edge = (q - 1) % 5 == 0 || v % 9 == 0;
                    return edge ? PLATE : (u + v) % 3 == 0 ? 4 : 3;
                }
                return PLATE + Math.max(0, Math.min(3, Math.round(2.7f - 1.1f * v / 112f - (q > 9 ? 0.7f : 0) + 0.9f * (hash(u, v / 4, side + 11) - 0.5f))));
            });
            paint(PLAIN, (f, u, v, x, y, z) -> 1);
        }
    }

    /** Висота від отвору й радіус там, у блоках. */
    private static final float[] H = {0, 0.5f, 1.2f, 2, 2.9f, 3.8f, 4.7f, 5.5f, 6.2f, 6.75f, 7.1f, 7.25f}, R = {0.78f, 1.02f, 1.5f, 2.1f, 2.68f, 3.05f, 3.12f, 2.88f, 2.32f, 1.55f, 0.72f, 0};
    private static final int GORES = 16;
    /** Де отвір над дном кошика; хитання; скільки жару всередині. */
    float mouth = 3.35f, tilt, fire, full = 1;
    int seed;

    Silk(float time) {
        super(Hide.FUR[Hide.SILK], Hide.LIGHT[Hide.SILK], Hide.STEEL[Hide.SILK], Skin.PLAIN);
        this.time = time;
    }

    void draw(Cast cast, Drops drip) {
        c = cast;
        drops = drip;
        float[] m = place(0, mouth, 0, tilt + 0.012f * sin(time * 0.03f + seed), 0.012f * sin(time * 0.037f + seed * 2), 0);
        int rows = H.length - 1;
        float whole = 0;
        float[] way = new float[H.length];
        for (int i = 1; i < H.length; i++) way[i] = whole += (float) Math.sqrt(sq(H[i] - H[i - 1]) + sq(R[i] - R[i - 1]));
        for (int i = 0; i < rows; i++) for (int g = 0; g < GORES; g++) {
            Hide.Box b = Skin.CLOTH;
            int face = g / 2 % 2 == 0 ? Hide.FRONT : Hide.BACK, from = g % 2 * 12;
            for (int half = 0; half < 2; half++) {
                int q = c.next(Brush.THIN | (i > 0 ? Brush.VEINS : 0));
                for (int k = 0; k < 4; k++) {
                    boolean right = k == 1 || k == 2, high = k >= 2;
                    int r = high ? i + 1 : i;
                    float part = (half + (right ? 1 : 0)) / 2f, a = (g + part) / GORES * TAU, puff = part == 0.5f ? 1 + 0.045f * sin(Math.min(1, H[r] / 6.6f) * PI) : 1;
                    puff *= 1 + 0.012f * sin(time * 0.05f + g * 1.7f + r * 0.9f);
                    put(q + k * 3, m, sin(a) * R[r] * puff * full, H[r], cos(a) * R[r] * puff * full);
                    c.v[q + 12 + k * 2] = (b.u[face] + from + part * 12 + (right ? -0.03f : 0.03f)) / Hide.SIZE;
                    c.v[q + 13 + k * 2] = (b.v[face] + 112 * (1 - way[r] / whole) + (high ? 0.03f : -0.03f)) / Hide.SIZE;
                }
            }
        }
        float[] crown = mul(m, place(0, 7.2f, 0, 0, 0, 0));
        plain(crown, -3, 0, -3, 3, 1.2f, 3, Hide.PLATE + 1);
        plain(crown, -0.4f, 1, -0.4f, 0.4f, 9, 0.4f, Hide.PLATE);
        for (int i = 0; i < 5; i++) { // вимпел на маківці
            float x = 0.8f + i * 1.9f, wave = 1.1f * sin(time * 0.16f - i * 0.8f) * i * 0.3f;
            plain(crown, wave - 0.2f, 5.2f + i * 0.35f, x, wave + 0.2f, 8.8f - i * 0.35f, x + 2, Hide.GLOW);
        }
        // Канати від пояса до кошика
        for (int i = 0; i < 8; i++) {
            float a = (i + 0.5f) / 8 * TAU, k = i % 2 == 0 ? 0.3f : -0.3f;
            int s = (int) Math.floor((a + PI / 4) / (PI / 2)) % 4;
            float[] corner = {(s == 0 || s == 1 ? 1 : -1) * 0.8f, 1.1f, (s == 0 || s == 3 ? 1 : -1) * 0.8f};
            rope(at(m, sin(a) * 3.0f * full, 3.75f, cos(a) * 3.0f * full), at(m, sin(a) * 1.45f * full, 0.95f, cos(a) * 1.45f * full), 0.3f);
            float ca = (float) Math.atan2(sin(a), cos(a));
            corner = new float[]{(sin(ca) > 0 ? 1 : -1) * 0.8f, 1.1f, (cos(ca) > 0 ? 1 : -1) * 0.8f};
            rope(at(m, sin(a) * 1.45f * full, 0.95f, cos(a) * 1.45f * full), corner, 0.34f);
        }
    }

    private void rope(float[] a, float[] b, float r) {
        float[] m = rod(a, b, a, 99, 0);
        float l = (float) Math.sqrt(sq(a[0] - b[0]) + sq(a[1] - b[1]) + sq(a[2] - b[2])) / P;
        plain(m, -r, -l, -r, r, 0, r, Hide.PLATE + 1);
    }
}
