package ua.shadowself.client;

/** Стара черепаха, на панцирі якої лежить Лігво: голова, шия, чотири ласти й хвіст. Панцир - сам острів. Чиста математика. */
final class Turtle extends Brush {
    /** Піксель шкури - пів блока. */
    static final float SIZE = 8;

    static final class Skin extends Hide {
        private static final Sheet SHEET = new Sheet();
        // Порядок такий, щоб усе вмістилося на одному аркуші
        static final Box BROW = SHEET.box(-9.5f, 3.5f, 5, 19, 3, 9), LEG_L = SHEET.box(0, -1.5f, -10, 15, 3, 14), NECK = SHEET.box(-6.5f, -6, -22, 13, 11, 22), HEAD = SHEET.box(-9, -7, 0, 18, 13, 20);
        static final Box ARM_R = SHEET.box(-30, -1.5f, -7, 30, 3, 13), SLAB = SHEET.box(-2, -2, -2, 4, 4, 4), ARM_L = SHEET.box(0, -1.5f, -7, 30, 3, 13), LEG_R = SHEET.box(-15, -1.5f, -10, 15, 3, 14);
        static final Box JAW = SHEET.box(-8, -10, 1, 16, 3, 18), TAIL = SHEET.box(-3, -2.5f, -12, 6, 5, 12);
        static final Box[] ARM = {ARM_L, ARM_R}, LEG = {LEG_L, LEG_R};
        /** Повіки: 0 - спить, 1 - очі розплющені. */
        float open = 1;

        Skin() {
            super(TURTLE);
            sparks = true;
            grain(SLAB);
            flow(0);
        }

        static int rows() {
            return SHEET.used();
        }

        /** Луска: шестикутна мозаїка, у швах між лусками повзе світло. */
        private int scale(float a, float b, float tone, int seed) {
            float sx = 3.4f, sy = 3, row = (float) Math.floor(b / sy), off = Math.floorMod((int) row, 2) * 0.5f, col = (float) Math.floor(a / sx + off);
            float dx = a / sx + off - col - 0.5f, dy = b / sy - row - 0.5f, edge = Math.max(Math.abs(dx) * 1.15f, Math.abs(dy) * 0.95f + Math.abs(dx) * 0.35f);
            float id = hash((int) col, (int) row, seed);
            if (edge > 0.44f) return sin(a * 0.33f + b * 0.21f - time * 0.045f + seed) > 0.72f ? GLOW + 1 : 0;
            return Math.max(0, Math.min(5, Math.round(tone + 1.5f * id + (dy > 0.18f ? -0.7f : dy < -0.18f ? 0.6f : 0))));
        }

        private int blade(int f, float along, float back, float a, float z, int u, int v, int seed) {
            if (f != TOP && f != BOTTOM) return f == BACK || f == FRONT ? along > 0.5f && f == BACK ? GLOW : 1 : 1;
            float cut = 1.05f - 0.75f * along * along;
            if (back > cut) return -1;
            if (back > cut - 0.09f) return GLOW + (sin(a * 0.4f - time * 0.08f) > 0.3f ? 1 : 0);
            return f == BOTTOM ? PLATE + (hash(u / 2, v / 2, 4) > 0.6f ? 1 : 0) : scale(a * 0.8f, z, 1.6f - 0.8f * back, seed);
        }

        @Override
        void flow(float time) {
            this.time = time;
            paint(HEAD, (f, u, v, x, y, z) -> {
                if (f == BACK) return 0;
                if (f < TOP) { // велике спокійне око під повікою
                    float ez = (z - 11.5f) / 3.6f, ey = (y - 0.6f) / 2.5f, r = ez * ez + ey * ey;
                    if (r < 1) {
                        if (ey > 2 * open - 1) return ey - (2 * open - 1) < 0.35f ? 0 : 3; // повіка
                        return r > 0.72f ? 0 : r < 0.1f ? 0 : r < 0.3f ? GLOW + 2 : GLOW + 1;
                    }
                    if (r < 1.5f) return 1;
                    if (y < -5.6f) return 0;
                }
                if (f == FRONT) return y < -5.6f ? 0 : y > 0 && Math.abs(Math.abs(x) - 2.5f) < 0.6f && y < 1.2f ? 0 : 3 - Math.min(2, (int) (Math.abs(x) / 4)) + (y > 3 ? 1 : 0);
                return f == BOTTOM ? PLATE : scale(f == TOP ? x : z, f == TOP ? z : y, f == TOP ? 2 : 1.4f, 3);
            });
            paint(BROW, (f, u, v, x, y, z) -> f == BOTTOM ? 0 : Math.min(5, scale(f == TOP ? x : z, f == TOP ? z : y, 2.6f, 5)));
            paint(JAW, (f, u, v, x, y, z) -> f == TOP ? 0 : f == BOTTOM ? PLATE + (hash(u / 2, v / 2, 7) > 0.5f ? 1 : 0) : PLATE + 1 + (v == 0 ? 1 : 0) - (hash(u, v, 8) > 0.7f ? 1 : 0));
            paint(NECK, (f, u, v, x, y, z) -> f >= FRONT ? 0 : f == BOTTOM || f < TOP && y < -3.4f ? PLATE + (Math.floorMod(Math.round(z), 4) == 0 ? 0 : 1) : Math.floorMod(Math.round(z + 1.2f * sin(x * 0.5f + y * 0.4f)), 5) == 0 ? 0 : scale(f == TOP ? x : z, f == TOP ? z : y, 1.3f, 9));
            paint(TAIL, (f, u, v, x, y, z) -> f == FRONT ? 0 : f == BOTTOM ? PLATE : scale(f == TOP ? x : z, f == TOP ? z : y, 1.4f, 11));
            for (int s = 0; s < 2; s++) {
                paint(ARM[s], (f, u, v, x, y, z) -> blade(f, Math.abs(x) / 30, (6 - z) / 13, Math.abs(x), z, u, v, 13));
                paint(LEG[s], (f, u, v, x, y, z) -> blade(f, Math.abs(x) / 15, (4 - z) / 14, Math.abs(x), z, u, v, 17));
            }
        }
    }

    /** wake - наскільки прокинулась; look - куди дивиться, у радіанах; rim - радіус панцира в блоках. */
    float wake = 1, yaw, pitch, rim = 24;

    Turtle(float time) {
        super(Hide.FUR[Hide.TURTLE], Hide.LIGHT[Hide.TURTLE], Hide.STEEL[Hide.TURTLE], Skin.SLAB);
        this.time = time;
    }

    /** Осі - від середини острова на рівні краю панцира; голова дивиться в +z. */
    void draw(Cast cast, Drops drip) {
        c = cast;
        drops = drip;
        float k = SIZE * P, slow = time * (0.012f + 0.01f * wake), breath = sin(time * 0.02f);
        float[] big = {SIZE, 0, 0, 0, 0, SIZE, 0, 0, 0, 0, SIZE, 0};
        float out = 6 + 4 * wake, up = -6.5f + 8.5f * wake;
        // Шия виходить з-під краю й здіймається; голова несе погляд
        float[] neck = mul(place(0, -5.5f, rim - 5, 0, 0, 0), big);
        float lift = 0.12f + 0.5f * wake + 0.03f * breath, turn = yaw * 0.5f;
        IntFrame at = z -> { // z: від -22 (у панцирі) до 0 (біля голови), пікселі
            float t = (z + 22) / 22, a = -lift * sin(t * PI * 0.9f) * 1.15f, x = turn * t * t * 9, y = (up + 5.5f) / k * 1.0f * smooth(t) - 1, zz = -8 + (22 + out) * t;
            return mul(neck, mul(place(x * P, y * P, zz * P, a, 0, turn * t), place(0, 0, -z * P, 0, 0, 0)));
        };
        soft(Skin.NECK, 2, 6, 0, VEINS, at::at);
        float[] head = mul(at.at(0), place(0, 0.8f * P, -1.5f * P, lift * sin(PI * 0.9f) * 1.15f + pitch + 0.08f * (1 - wake) + 0.02f * breath, 0.02f * sin(time * 0.013f), yaw * 0.5f));
        box(Skin.HEAD, head, 0, VEINS);
        box(Skin.BROW, head, 0, VEINS);
        box(Skin.JAW, mul(head, place(0, 0, 0, 0.03f + 0.03f * Math.max(0, breath), 0, 0)), 0, 0);
        for (int i = 0; i < 2; i++) {
            float side = i == 0 ? 1 : -1, row = sin(slow * 3.2f), after = sin(slow * 3.2f - 0.8f);
            float[] arm = mul(place(side * (rim - 5) * 0.8f, -6.5f, (rim - 5) * 0.62f, 0.16f * after, side * (0.3f * row - 0.24f), side * (0.42f + 0.16f * after)), big);
            box(Skin.ARM[i], arm, 0, VEINS | THIN);
            float[] leg = mul(place(side * (rim - 4) * 0.66f, -7, -(rim - 5) * 0.78f, 0.2f * row, side * (-0.2f - 0.22f * after), side * (0.85f - 0.14f * row)), big);
            box(Skin.LEG[i], leg, 0, VEINS | THIN);
        }
        box(Skin.TAIL, mul(place(0, -7, -(rim - 2), 0.14f * breath + 0.1f, 0, 0.16f * sin(slow * 2)), big), 0, VEINS);
        for (int i = 0; i < 26; i++) { // мох і світлячки на голові та шиї стікають угору
            float t = (time * (0.004f + 0.003f * hash(i, 1, 3)) + hash(i, 2, 3)) % 1;
            float[] m = i % 2 == 0 ? head : at.at(-20 * hash(i, 6, 1)), p = at(m, (hash(i, 4, 5) - 0.5f) * 15 * P, 6.5f * P, (i % 2 == 0 ? 2 + 16 * hash(i, 5, 5) : 0) * P);
            drop(p[0], p[1] + 5 * t * t, p[2], 0, -0.3f - 0.6f * t, 0, 3.2f * (0.4f + hash(i, 7, 2)) * (1 - t * t), hash(i, 8, 1) > 0.5f);
        }
    }

    private interface IntFrame {
        float[] at(float z);
    }
}
