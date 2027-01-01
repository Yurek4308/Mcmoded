package ua.shadowself.client;

/** Лічильник: худий писар, у якого замість ребер рахівниця. Намистини їдуть самі, з рота тягнеться довгий чек, у правій перо завбільшки з меч, у лівій лінійка. Чиста математика. */
final class Clerk extends Brush {
    static final class Skin extends Hide {
        private static final Sheet SHEET = new Sheet();
        static final Box SPINE = SHEET.box(-5.5f, -1, -3.5f, 11, 15, 2), YOKE = SHEET.box(-6, 0, -4, 12, 3, 7), HIPS = SHEET.box(-3.5f, -3, -3, 7, 5, 5), TAILS = SHEET.box(-5.5f, -15, -1, 11, 15, 1), LAPEL = SHEET.box(-0.5f, -14, -3, 1, 14, 5);
        static final Box HEAD = SHEET.box(-3, 0, -3.5f, 6, 9, 6), COLLAR = SHEET.box(-3.5f, -2, -3.5f, 7, 3, 7), LENS = SHEET.box(-1.5f, -1.5f, 0, 3, 3, 1);
        static final Box UP = SHEET.box(-1.5f, -11, -1.5f, 3, 12, 3), LOW = SHEET.box(-1.5f, -11, -1.5f, 3, 12, 3), GUARD = SHEET.box(-2, -10, -2, 4, 7, 4), PALM = SHEET.box(-1.5f, -3, -1, 3, 4, 2);
        static final Box THIGH = SHEET.box(-1.5f, -9, -1.5f, 3, 10, 3), SHIN = SHEET.box(-1.5f, -9, -1.5f, 3, 10, 3), SHOE = SHEET.box(-1.5f, -1.5f, -2, 3, 3, 9), TAPE = SHEET.box(-1.5f, -24, 0, 3, 24, 0.5f), RULE = SHEET.box(-1.5f, -26, -0.25f, 3, 28, 0.5f), VANE = SHEET.box(-2.5f, 0, -0.25f, 5, 16, 0.5f);
        static final Box JAW = SHEET.box(-2.5f, -3, -2, 5, 3, 5), PLAIN = SHEET.box(-4, -4, -4, 8, 8, 8);

        Skin() {
            super(CLERK);
            grain(PLAIN);
            flow(0);
        }

        /** Сукно в тонку смужку; край темний, подекуди ляпка чорнила. */
        private int cloth(int u, int v, int f, float up, int seed) {
            if (u % 4 == 1) return 4;
            if (hash(u / 2, v / 2, seed + f) > 0.94f) return 0;
            return Math.max(1, Math.min(3, Math.round(1.1f + 1.3f * up + 0.8f * hash(u, v / 3, seed))));
        }

        /** Рядки цифр на папері: повзуть догори, поки він рахує. */
        private int paper(int u, int v, int w, float run) {
            int line = Math.floorMod(v + (int) run, 3);
            return u == 0 || u == w - 1 ? PLATE + 2 : line == 1 && hash(u, Math.floorDiv(v + (int) run, 3), 7) > 0.35f ? 1 : PLATE + 3;
        }

        @Override
        void flow(float time) {
            this.time = time;
            paint(SPINE, (f, u, v, x, y, z) -> f == FRONT ? v % 4 == 3 ? 0 : 1 : cloth(u, v, f, f == BACK ? 0.5f : 0.7f, 3));
            paint(YOKE, (f, u, v, x, y, z) -> f == BOTTOM ? 0 : f == TOP ? cloth(u, v, f, 1.2f, 5) : v == 2 ? 5 : cloth(u, v, f, 0.8f, 5));
            paint(HIPS, (f, u, v, x, y, z) -> v == 0 && f != TOP && f != BOTTOM ? Math.abs(x) < 1 && f == FRONT ? GLOW + 1 : PLATE + 1 : cloth(u, v, f, 0.3f, 7));
            paint(LAPEL, (f, u, v, x, y, z) -> f == BACK ? 1 : f == FRONT ? v % 4 == 2 ? GLOW + 1 : 4 : cloth(u, v, f, 0.6f, 31));
            paint(TAILS, (f, u, v, x, y, z) -> {
                if (f == TOP) return 2;
                if (f == BOTTOM) return -1;
                float split = Math.abs(x) < (v - 2) * 0.2f ? 1 : 0;
                return f >= FRONT && (split > 0 || v > 14 - Math.abs(x) * 0.5f) ? -1 : f < TOP ? 1 : cloth(u, v, f, 0.25f, 9);
            });
            // Череп, обтягнутий пергаментом: очниці порожні, носа нема, рот завжди відкритий
            paint(HEAD, (f, u, v, x, y, z) -> {
                float ax = Math.abs(x);
                if (f == TOP) return ax < 1 && Math.abs(z) < 1 ? 1 : hash(u, v, 21) > 0.8f ? PLATE : PLATE + 1;
                if (f == BOTTOM) return 0;
                boolean crack = f == BACK ? Math.abs(x - 0.6f * sin(y * 1.4f)) < 0.5f && y > 3 : f < TOP && Math.abs(z + 1.2f - 0.5f * sin(y * 1.9f)) < 0.5f && y > 4.5f;
                if (crack) return 1;
                if (f != FRONT) return y < 2.2f && z > -1 ? 0 : z > 0.5f && y < 4.6f ? PLATE : PLATE + (hash(u, v, f) > 0.7f ? 0 : 1); // запалі щоки
                if (y < 2.4f) return ax < 2.1f ? 0 : PLATE;
                if (sq((ax - 1.55f) / 1.35f) + sq((y - 5.3f) / 1.65f) < 1) return 0;
                if (ax < 0.3f + (4.4f - y) * 0.5f && y > 2.9f && y < 4.4f) return 0;
                if (ax > 0.9f && ax < 1.9f && y < 4 && y > 2.3f && hash(u, 3, 9) > 0.3f) return 1; // чорнило тече з очниць
                return y > 7.4f ? PLATE + 1 : y < 3.4f ? PLATE : PLATE + 1 + (ax < 1 && y > 6.6f ? 1 : 0);
            });
            paint(JAW, (f, u, v, x, y, z) -> f == TOP ? 0 : f == BOTTOM ? PLATE : f == FRONT ? v == 0 ? PLATE : Math.abs(x) < 0.6f ? PLATE : PLATE + 1 : f == BACK ? 0 : z < 0 ? 0 : PLATE);
            paint(LENS, (f, u, v, x, y, z) -> f == BACK ? -1 : f != FRONT ? 1 : Math.abs(x) + Math.abs(y) > 1.8f ? 1 : u + v == 1 ? 4 : 0);
            paint(COLLAR, (f, u, v, x, y, z) -> f == TOP || f == BOTTOM ? 1 : f == FRONT && Math.abs(x) < 1 ? 0 : v == 0 ? PLATE + 3 : v == 1 ? PLATE + 2 : PLATE + 1);
            paint(UP, (f, u, v, x, y, z) -> cloth(u + 1, v, f, 0.7f, 15));
            paint(LOW, (f, u, v, x, y, z) -> cloth(u + 1, v, f, 0.5f, 17));
            paint(GUARD, (f, u, v, x, y, z) -> f == TOP || f == BOTTOM ? 0 : v == 0 || v == 6 ? 4 : hash(u, v, f + 3) > 0.86f ? 2 : 0);
            paint(PALM, (f, u, v, x, y, z) -> f == FRONT && v == 3 ? PLATE + 1 : hash(u, v, f) > 0.82f ? 1 : PLATE + 2);
            paint(THIGH, (f, u, v, x, y, z) -> cloth(u + 1, v, f, 0.15f, 19));
            paint(SHIN, (f, u, v, x, y, z) -> v > 5 ? v == 6 ? PLATE + 1 : (v + u) % 3 == 0 ? PLATE + 2 : PLATE + 3 : cloth(u + 1, v, f, 0.15f, 21));
            paint(SHOE, (f, u, v, x, y, z) -> f == BOTTOM ? 0 : z > 5 && y > 0.4f ? -1 : f == FRONT ? 3 : f == TOP && z > 1 && z < 3 ? GLOW + 1 : z > 4 ? 3 : 1);
            paint(TAPE, (f, u, v, x, y, z) -> f == TOP || f == BOTTOM ? -1 : v == 23 && u % 2 == 0 ? -1 : f < TOP ? PLATE + 2 : paper(u, v, 3, -time * 0.12f));
            paint(RULE, (f, u, v, x, y, z) -> f == TOP || f == BOTTOM || f < TOP ? PLATE : u == 0 && v % 2 == 0 || u < 2 && v % 6 == 0 ? 0 : PLATE + 2 + (v / 6) % 2);
            paint(VANE, (f, u, v, x, y, z) -> {
                if (f == TOP || f == BOTTOM) return -1;
                float half = 2.6f * (float) Math.sin(Math.min(1, (y + 1) / 13) * 2.4f) * (x > 0 ? 1 : 0.75f);
                if (Math.abs(x) > half || v % 5 == 3 && Math.abs(x) > half - 1.1f) return -1;
                return u == 2 ? PLATE + 3 : (u + v) % 3 == 0 ? 2 : 3;
            });
        }
    }

    /** Хода; погляд; замах і удар; який прийом: 0 - перо, 1 - лінійка, 2 - намистини, 3 - віднімає; стоїть на нулі; скільки намистин уже поїхало. */
    float step, stride, yaw, pitch, wind, cut, zero, slid;
    int kind, seed, whole = 12;
    /** Кінчик пера, скельця, груди: туди лягає світло. */
    float[] nib = new float[3], eyes = new float[3], chest = new float[3];

    Clerk(float time) {
        super(Hide.FUR[Hide.CLERK], Hide.LIGHT[Hide.CLERK], Hide.STEEL[Hide.CLERK], Skin.PLAIN);
        this.time = time;
    }

    void draw(Cast cast, Drops drip) {
        c = cast;
        drops = drip;
        float w = smooth(wind) * (1 - cut), breath = sin(time * 0.07f + seed), z = smooth(zero), still = 1 - z, pen = kind == 0 ? cut : 0, sweep = kind == 1 ? cut : 0, throwing = kind == 2 ? cut : 0, writes = kind == 3 ? Math.max(w, cut) : 0;
        float down = 1.2f * stride + 3.4f * pen + 3.5f * (kind == 1 ? w + cut : 0) + 2 * writes, hips = (19.2f - down + 0.5f * Math.abs(cos(step)) * stride) * P;
        float lean = (0.16f + 0.1f * stride + 0.02f * breath) * still + 0.34f * pen - 0.2f * (kind == 0 ? w : 0) + (kind == 1 ? 0.28f * w + 0.3f * cut : 0) - 0.34f * (kind == 2 ? w : 0) + 0.2f * throwing + 0.42f * writes - 0.1f * z;
        float twist = 0.06f * sin(step) * stride + (kind == 0 ? 0.55f * w - 0.5f * pen : 0) + (kind == 1 ? -0.9f * w + 0.9f * sweep : 0), tick = still * 0.02f * (wrap(time * 0.05f) < 0.5f ? 1 : -1);
        float[] low = place(0, hips, -0.5f * P - 2 * P * pen, lean * 0.4f, 0, twist * 0.4f);
        box(Skin.HIPS, low, 0, VEINS);
        float[] top = mul(low, place(0, 1.6f * P, 0, lean * 0.6f, tick, twist * 0.6f));
        chest = at(top, 0, 7 * P, 3 * P);
        box(Skin.SPINE, top, 0, 0);
        box(Skin.YOKE, mul(top, place(0, 13 * P, 0, 0, 0, 0)), 0.1f * breath, 0);
        for (int s = -1; s <= 1; s += 2) box(Skin.LAPEL, mul(top, place(s * 5.6f * P, 13.4f * P, 0.4f * P, 0, s * 0.03f, s * 0.35f)), 0, VEINS);
        abacus(top);
        for (int i = 0; i < 2; i++) leg(low, i, pen);
        soft(Skin.TAILS, 1, 5, 0, THIN, y -> {
            float t = -y / 15;
            return mul(low, place(0, 1 * P, -2.9f * P, -lean * 0.4f - (0.5f * stride + 0.5f * pen + 0.9f * sweep) * t + 0.05f * sin(time * 0.08f - t * 3) * t - 0.1f, 0.05f * sin(time * 0.05f) * t, 0));
        });
        ribs(top, breath);
        // Голова на довгій шиї з голих хребців: звисла над рахунком, а на нулі підводиться й чекає
        float jerk = (float) Math.pow(Math.max(0, sin(time * 0.037f + seed)), 26), nod = (0.16f - lean * 0.6f) * still + 0.03f * sin(time * 0.1f + seed) + 0.22f * writes - 0.34f * z + pitch, tilt = (0.3f + 0.12f * sin(time * 0.027f + seed) + tick * 2 + 0.55f * jerk) * still;
        float[] neck = mul(top, place(0, 15.2f * P, -0.3f * P, 0.55f * still, 0, 0));
        box(Skin.COLLAR, mul(neck, place(0, 1.2f * P, 0, nod * 0.3f, tilt * 0.2f, yaw * 0.4f)), 0, 0);
        for (int i = 0; i < 5; i++) { // хребці
            plain(neck, -0.9f, 0.6f + i * 1.5f, -0.9f, 0.9f, 1.7f + i * 1.5f, 0.9f, Hide.PLATE + i % 2);
            plain(mul(neck, place(0, (1.2f + i * 1.5f) * P, -0.8f * P, -0.5f, 0, 0)), -0.3f, -0.3f, -1.5f, 0.3f, 0.3f, 0, Hide.PLATE + 1);
            neck = mul(neck, place(0, 0, 0.1f * P, -0.1f * still, tilt * 0.14f, yaw * 0.1f));
        }
        float[] head = mul(neck, place(0, 7.4f * P, 0.4f * P, nod - 0.1f * still, tilt * 0.5f, yaw * 0.6f));
        float gape = clamp(0.26f + 0.07f * breath + 0.5f * Math.max(w, cut) + 0.3f * writes + 0.35f * z + 0.4f * jerk);
        box(Skin.HEAD, head, 0, 0);
        teeth(head, -2, 2, 2.5f, 2.35f, 7, 1.15f, true, Hide.PLATE + 3, 3);
        float[] jaw = mul(head, place(0, 1.5f * P, -1.6f * P, 0.25f + 0.75f * gape, 0.12f * jerk, 0));
        box(Skin.JAW, mul(jaw, place(0, 0, 1.6f * P, 0, 0, 0)), -0.05f, 0);
        teeth(jaw, -1.9f, 1.9f, -0.2f, 4.3f, 6, 1, false, Hide.PLATE + 2, 8);
        for (int s = -1; s <= 1; s += 2) { // шкіра натягнута між щелепами
            plain(mul(jaw, place(s * 2.35f * P, 0, 2.6f * P, -0.5f * gape, 0, 0)), -0.2f, -0.4f, -0.5f, 0.2f, 2.6f, 0.5f, Hide.PLATE);
            for (int i = 0; i < 4; i++) plain(mul(head, place(s * (2.6f + 0.3f * (i % 2)) * P, (7.6f - i * 0.9f) * P, (-1.2f - 0.8f * i) * P, 0.25f + 0.15f * sin(time * 0.07f + i), s * (0.18f + 0.07f * i), 0)), -0.18f, -7 + i, -0.18f, 0.18f, 0.3f, 0.18f, i % 2 == 0 ? 3 : 4); // рідкі пасма
        }
        box(Skin.LENS, mul(head, place(-1.6f * P, 5.3f * P, 2.55f * P, 0.05f, 0.12f, -0.1f)), 0.25f, VEINS | THIN); // одне скельце, тріснуте
        plain(mul(head, place(-1.6f * P, 5.3f * P, 3.3f * P, 0.05f, 0.12f, 0)), -0.33f, -0.33f, 0, 0.33f, 0.33f, 0.5f, Hide.GLOW + 2); // в очницях лише по цятці
        plain(mul(head, place(1.5f * P, 5.2f * P, 1.9f * P, 0, 0, 0)), -0.28f, -0.28f, 0, 0.28f, 0.28f, 0.75f, Hide.GLOW + 2);
        eyes = at(head, 0, 5.3f * P, 3.4f * P);
        float[] spike = mul(head, place(0.5f * P, 8.8f * P, -0.6f * P, -0.16f, 0.07f, 0)); // шпичак із нанизаними рахунками, забитий у тім'я
        plain(spike, -0.3f, -0.5f, -0.3f, 0.3f, 8.5f, 0.3f, 5);
        plain(spike, -0.15f, 8.5f, -0.15f, 0.15f, 10, 0.15f, Hide.PLATE + 3);
        plain(spike, -0.9f, -0.2f, -0.9f, 0.9f, 0.35f, 0.9f, 1);
        for (int i = 0; i < 6; i++) plain(mul(spike, place(0.3f * P * sin(i * 2.1f), (1.4f + 1.05f * i) * P, 0.3f * P * cos(i * 1.7f), 0.2f * sin(i * 3.1f + seed) + 0.05f * sin(time * 0.1f + i), 0.24f * sin(i * 1.9f), i * 1.1f)), -2.1f, 0, -1.4f, 2.1f, 0.18f, 1.9f, Hide.PLATE + 2 + i % 2);
        // Чек із рота: через ліве плече й за спину, мов шалик
        float[] lips = at(jaw, 0, 0.6f * P, 3.6f * P), over = at(top, 5.2f * P, 17.3f * P, 1.5f * P);
        float blow = 2 * stride + 5 * sweep + 3 * pen;
        float[][] way = new float[7][];
        way[0] = lips;
        way[1] = mix(mix(lips, over, 0.45f), at(top, 3.4f * P, 14.6f * P, 6.5f * P), 0.6f);
        way[2] = over;
        for (int i = 3; i < 7; i++) {
            float t = (i - 2) / 4f, sway = sin(time * 0.07f - t * 3.4f + seed);
            way[i] = at(top, (5.6f + 1.6f * t + 1.3f * sway * t) * P, (16.2f - 27 * t) * P, (-4.6f - (1.6f + blow) * t * 1.6f + 0.8f * sway * t) * P);
            way[i][1] = Math.max(0.6f * P, way[i][1]);
        }
        float[][] line = frames(spline(way, 3));
        soft(Skin.TAPE, 1, 14, 0, THIN, y -> {
            float[] m = along(line, -y / 24);
            for (int j = 0; j < 12; j += 4) m[j + 3] -= m[j + 1] * y * P;
            return m;
        });
        arms(top, w, breath, z, pen, sweep, throwing);
        if (writes > 0.05f || pen > 0.1f) for (int i = 0; i < many(7); i++) { // чорнило з пера
            float t = wrap(time * 0.07f + hash(i, 1, seed)), a = hash(i, 2, seed) * TAU;
            drop(nib[0] + cos(a) * 3 * P * t, nib[1] - 9 * P * t * t, nib[2] + sin(a) * 3 * P * t, 0, 0.06f, 0, 0.7f * sin(t * PI), i % 3 == 0);
        }
    }

    /** Ребра розчепірені й тримають рахівницю, мов пальці. */
    private void ribs(float[] top, float breath) {
        for (int s = -1; s <= 1; s += 2) for (int i = 0; i < 4; i++) {
            float y = 1.6f + i * 3, open = 0.06f * breath;
            float[] a = mul(top, place(s * 5.6f * P, y * P, -0.6f * P, 0.12f, 0, s * (-0.22f - open)));
            plain(a, -0.42f, -0.42f, 0, 0.42f, 0.42f, 4.6f, Hide.PLATE + 1);
            float[] b = mul(a, place(0, 0, 4.5f * P, 0.1f, 0, s * (-1.25f - open)));
            plain(b, -0.36f, -0.36f, 0, 0.36f, 0.36f, 2.5f - 0.3f * (i % 2), Hide.PLATE + 2);
        }
    }

    /** Рахівниця замість нутра: чотири дротини, на кожній до шести намистин. Ті, що вже відняті, темні й з'їхали ліворуч. */
    private void abacus(float[] top) {
        for (int s = -1; s <= 1; s += 2) plain(top, s * 4.5f - 0.55f, 0, 0.9f, s * 4.5f + 0.55f, 13, 2.4f, Hide.PLATE);
        for (int i = 0; i < 2; i++) plain(top, -5, i * 12, 0.8f, 5, 1 + i * 12, 2.5f, Hide.PLATE);
        int n = Math.max(1, Math.min(24, whole)), rows = Math.max(3, (n + 5) / 6), made = 0;
        for (int r = 0; r < rows; r++) {
            float y = 11.3f - r * (10.3f / rows) - 0.4f;
            plain(top, -4, y - 0.2f, 1.45f, 4, y + 0.2f, 1.85f, Hide.PLATE + 2);
            int here = Math.min(rows == 3 ? (n + 2 - r) / 3 : 6, n - made);
            for (int i = 0; i < here; i++) {
                float gone = smooth(clamp(slid - (made + i))), x = mix(3.35f - 1.2f * (here - 1 - i), -3.35f + 1.2f * i, gone), jump = sin(gone * PI) * 0.5f;
                plain(top, x - 0.52f, y - 1.05f + jump, 0.6f, x + 0.52f, y + 1.05f + jump, 2.9f, zero > 0.3f ? Hide.GLOW + (wrap(time * 0.07f) < 0.5f ? 2 : 1) : gone > 0.6f ? 4 : Hide.GLOW + 1 - (i + r) % 2);
            }
            made += here;
        }
    }

    private void leg(float[] low, int i, float lunge) {
        float s = i == 0 ? 1 : -1, ph = step + (i == 0 ? 0 : PI), swing = sin(ph) * stride, up = Math.max(0, cos(ph)) * stride, wide = kind == 1 ? Math.max(wind, cut) : 0;
        float[] hip = at(low, s * 1.9f * P, -2 * P, 0);
        float[] foot = {s * (2.3f + 2.6f * wide) * P, (1.5f + 3.4f * up) * P, hip[2] + (0.8f + 7 * swing + (i == 0 ? 1.4f : -1.6f) * (1 - stride) + (i == 0 ? 8 : -7) * lunge) * P};
        float[] knee = bend(new float[]{hip[1], hip[2]}, new float[]{foot[1] + 1 * P, foot[2]}, 9 * P, 9 * P, 1), k = {(hip[0] + foot[0]) / 2 + s * 0.5f * P, knee[0], knee[1]};
        box(Skin.THIGH, rod(hip, k, hip, 9 * P, 0), 0, 0);
        box(Skin.SHIN, rod(k, new float[]{foot[0], foot[1] + 1 * P, foot[2]}, k, 9 * P, 0), 0, 0);
        box(Skin.SHOE, place(foot[0], foot[1], foot[2], 0.5f * up - 0.35f * Math.max(0, -swing) - (i == 1 ? 0.5f * lunge : 0), 0, s * (0.16f + 0.2f * wide)), 0, VEINS | THIN);
    }

    private void arms(float[] top, float w, float breath, float z, float pen, float sweep, float throwing) {
        for (int i = 0; i < 2; i++) {
            float s = i == 0 ? 1 : -1, sway = sin(step + (i == 0 ? PI : 0)) * stride * 3;
            boolean right = i == 1;
            float[] root = at(top, s * 6.4f * P, 14.2f * P, -0.3f * P), rest, back, out;
            // Спокій: у правій перо над рахунком, у лівій лінійка опущена вздовж стегна
            rest = right ? at(top, -8 * P, (3.5f + 0.6f * breath) * P, (7.5f + sway * 0.4f) * P) : new float[]{root[0] + 2.4f * P, root[1] - 19 * P, root[2] + (2 + sway) * P};
            switch (kind) {
                case 0 -> {
                    back = right ? at(top, -8 * P, 12 * P, -9 * P) : at(top, 6 * P, 10 * P, 12 * P);
                    out = right ? at(top, -2 * P, 11.5f * P, 21 * P) : at(top, 11 * P, 9 * P, -9 * P);
                }
                case 1 -> {
                    back = right ? at(top, -7 * P, 5 * P, 4 * P) : at(top, 14 * P, 6 * P, -10 * P);
                    out = right ? at(top, -12 * P, 9 * P, -3 * P) : at(top, 5 * P, -1 * P, 17 * P);
                }
                case 2 -> {
                    back = at(top, s * 13 * P, 15 * P, -5 * P);
                    out = at(top, s * 7 * P, 4 * P, 14 * P);
                }
                default -> {
                    back = right ? at(top, (-3 + 3 * sin(time * 0.55f)) * P, 1 * P, 15 * P) : at(top, 8 * P, 9 * P, 5 * P);
                    out = right ? at(top, -3 * P, -5 * P, 17 * P) : at(top, 12 * P, 13 * P, 3 * P);
                }
            }
            float[] hand = mix(mix(rest, back, w), out, cut);
            hand = mix(hand, new float[]{root[0] + s * 1.2f * P, root[1] - 20 * P, root[2] + 1.5f * P}, z); // на нулі руки опущені: чекає
            float[] mid = mix(root, hand, 0.5f), way = {hand[0] - root[0], hand[1] - root[1], hand[2] - root[2]}, pole = {s * 0.9f, -0.4f, -0.5f};
            float d = (float) Math.sqrt(sq(way[0]) + sq(way[1]) + sq(way[2])), off = (float) Math.sqrt(Math.max(0.0006f, sq(11 * P) - sq(d / 2))), dot = (pole[0] * way[0] + pole[1] * way[1] + pole[2] * way[2]) / (d * d + 1e-6f);
            for (int j = 0; j < 3; j++) pole[j] -= way[j] * dot;
            norm(pole);
            float[] elbow = {mid[0] + pole[0] * off, mid[1] + pole[1] * off, mid[2] + pole[2] * off};
            box(Skin.UP, rod(root, elbow, root, 11 * P, 0), 0.1f, 0);
            float[] l = rod(elbow, hand, elbow, 11 * P, 0);
            box(Skin.LOW, l, 0, 0);
            box(Skin.GUARD, l, 0.1f, 0);
            // Куди дивиться річ у руці: від передпліччя до свого напряму
            float[] aim = right ? new float[]{0.05f, -0.75f - 0.25f * (kind == 3 ? 1 : 0), 0.45f} : new float[]{0.06f, -0.5f, 0.86f + 0.05f * sway};
            if (right) aim = mix(aim, kind == 0 ? at0(top, 0.05f, 0.05f, 1) : kind == 3 ? new float[]{0.1f, -1, 0.35f} : new float[]{-0.5f, 0.5f, 0.3f}, Math.max(w, cut));
            else aim = mix(aim, kind == 1 ? mix(at0(top, 0.75f, -0.15f, -0.5f), at0(top, -0.35f, -0.3f, 0.95f), cut) : new float[]{0.6f, 0.3f, 0.4f}, Math.max(w, cut));
            aim = mix(aim, new float[]{s * 0.3f, -0.5f, 0.8f}, z);
            norm(aim);
            float[] far = {hand[0] + aim[0], hand[1] + aim[1], hand[2] + aim[2]}, held = rod(hand, far, hand, 99, 0);
            float[] palm = mul(l, place(0, -10.6f * P, 0, 0, 0, 0));
            box(Skin.PALM, palm, 0.1f, 0);
            fingers(mul(palm, place(0, -2.4f * P, 0, 0, 0, s * 1.2f)), s, 4, right ? 6.5f : 8, 1.5f, right ? 0.85f : 0.6f, 0.36f, Hide.PLATE + 1, 1);
            if (right) {
                float len = 15;
                plain(held, -0.45f, -len, -0.45f, 0.45f, 8, 0.45f, Hide.PLATE + 3);
                plain(held, -0.8f, -len - 2.5f, -0.3f, 0.8f, -len, 0.3f, 4);
                plain(held, -0.35f, -len - 5, -0.25f, 0.35f, -len - 2.5f, 0.25f, Hide.GLOW + 1);
                nib = at(held, 0, -(len + 5) * P, 0);
                float[] vane = mul(held, place(0, 2 * P, 0, 0, 0, 0.3f));
                soft(Skin.VANE, 1, 5, 0, THIN, y -> mul(vane, place(0, 0, 0, -0.02f * y * (0.6f + 0.25f * sin(time * 0.12f + y * 0.2f)), 0.012f * y, 0)));
            } else box(Skin.RULE, mul(held, place(0, 0, 0, 0, 0, 0.5f)), 0, THIN);
        }
    }

    /** Напрям у власних осях m, без переносу. */
    private static float[] at0(float[] m, float x, float y, float z) {
        return new float[]{m[0] * x + m[1] * y + m[2] * z, m[4] * x + m[5] * y + m[6] * z, m[8] * x + m[9] * y + m[10] * z};
    }
}
