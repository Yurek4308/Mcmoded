package ua.shadowself.client;

/**
 * Колекціонер: довгий оксамитовий фрак, білі рукавички із задовгими пальцями, а на шиї мідний патрон, у який він укручує чужі голови.
 * За спиною шафка зі скляними дверцятами. Самі голови малює гра, тут лише місця для них. Чиста математика.
 */
final class Cabinet extends Brush {
    static final float BIG = 1.28f;

    static final class Skin extends Hide {
        private static final Sheet SHEET = new Sheet();
        static final Box CHEST = SHEET.box(-4.5f, 0, -2.5f, 9, 12, 5), WAIST = SHEET.box(-3.5f, -4, -2, 7, 5, 4), TAIL = SHEET.box(-4.5f, -17, -1, 9, 17, 2), UP = SHEET.box(-1.5f, -8, -1.5f, 3, 9, 3), LOW = SHEET.box(-1.5f, -8, -1.5f, 3, 9, 3);
        static final Box THIGH = SHEET.box(-1.5f, -8, -1.5f, 3, 9, 3), SHIN = SHEET.box(-1.5f, -8, -1.5f, 3, 9, 3), SHOE = SHEET.box(-1.5f, -1, -2, 3, 2, 7), BACK = SHEET.box(-11, 0, 0, 22, 25, 1), SIDE = SHEET.box(0, 0, 0, 1, 25, 7), PLANK = SHEET.box(-11, 0, 0, 22, 1, 7), PLAIN = SHEET.box(-4, -4, -4, 8, 8, 8);

        Skin() {
            super(VELVET);
            grain(PLAIN);
            flow(0);
        }

        private int velvet(int f, int u, int v, float x, float y, float z, float up) {
            if (hash(u, v, f + 40) > 0.94f) return 5; // пил
            return Math.max(0, Math.min(4, Math.round(1.5f + 1.3f * up + 0.9f * sin(y * 0.35f + 0.8f * sin((f < TOP ? z : x) * 1.2f + f)) + 0.7f * (hash(u, v / 2, f) - 0.5f))));
        }

        private int wood(int u, int v, int f, float up) {
            if (u % 5 == 4) return 0; // щілина між дошками
            return hash(u, v / 5, f) > 0.86f - 0.2f * up ? PLATE + 1 : hash(u / 5, f, 7) > 0.5f ? PLATE : hash(u, v / 7, f + 3) > 0.55f ? PLATE : 1;
        }

        @Override
        void flow(float time) {
            this.time = time;
            paint(CHEST, (f, u, v, x, y, z) -> {
                if (f != FRONT) return velvet(f, u, v, x, y, z, f == TOP ? 0.7f : 0);
                float open = 2.2f - 0.12f * (12 - y);
                if (Math.abs(x) < open && y > 2) return Math.abs(x) < 0.6f ? y > 9.5f ? 0 : v % 3 == 0 ? GLOW + 1 : PLATE + 3 : PLATE + 3; // манишка, краватка й ґудзики
                return Math.abs(Math.abs(x) - open) < 0.9f && y > 2 ? 4 : velvet(f, u, v, x, y, z, 0.1f);
            });
            paint(WAIST, (f, u, v, x, y, z) -> f == FRONT && Math.abs(x) < 1.2f && v % 2 == 0 ? GLOW : velvet(f, u, v, x, y, z, -0.4f));
            paint(TAIL, (f, u, v, x, y, z) -> {
                if (f == TOP || f == BOTTOM) return f == TOP ? 2 : -1;
                if (f >= FRONT && Math.abs(x) < 0.35f + 0.09f * Math.max(0, -y - 3)) return -1;
                return y < -16.6f + 2.4f * hash(u, f, 5) ? -1 : f == FRONT ? 1 : velvet(f, u, v, x, y, z, 0.1f);
            });
            paint(UP, (f, u, v, x, y, z) -> velvet(f, u, v, x, y, z, 0.3f));
            paint(LOW, (f, u, v, x, y, z) -> v == 7 ? GLOW : v == 8 ? PLATE + 3 : velvet(f, u, v, x, y, z, 0.1f));
            paint(THIGH, (f, u, v, x, y, z) -> u == 1 ? 2 : 0);
            paint(SHIN, (f, u, v, x, y, z) -> v > 6 ? PLATE + 3 : u == 1 ? 2 : 0);
            paint(SHOE, (f, u, v, x, y, z) -> z > 3.6f ? PLATE + 3 : f == TOP ? 1 : 0);
            paint(BACK, (f, u, v, x, y, z) -> f >= FRONT ? u == 0 || u == 21 || v == 0 || v == 24 ? wood(v, u, f, 0.6f) : f == FRONT ? (u / 2 + v / 3) % 2 == 0 ? 2 : 1 : wood(v, u, f, 0) : wood(u, v, f, 0));
            paint(SIDE, (f, u, v, x, y, z) -> wood(v, u, f, 0.3f));
            paint(PLANK, (f, u, v, x, y, z) -> wood(u, v, f, f == TOP ? 0.5f : 0));
        }
    }

    float step, stride, yaw, pitch, wind, cut, swap, bare;
    int kind, seed;
    /** Чи є голова на шиї. */
    boolean topped = true;
    /** Сім місць на полиці, патрон на шиї, долоні перед грудьми, табличка: точки й поворот (ліворуч-праворуч). */
    final float[][] slots = new float[7][];
    final float[] crown = new float[3], palms = new float[3], plate = new float[12], rack = new float[12], neckFrame = new float[12];

    Cabinet(float time) {
        super(Hide.FUR[Hide.VELVET], Hide.LIGHT[Hide.VELVET], Hide.STEEL[Hide.VELVET], Skin.PLAIN);
        this.time = time;
    }

    private float when(int k) {
        return kind == k ? 1 : 0;
    }

    void draw(Cast cast, Drops drip) {
        c = cast;
        drops = drip;
        float breath = sin(time * 0.05f + seed), snip = when(7), run = when(4), dash = when(6), blade = when(1), spit = when(5), bow = 0.55f * swap;
        float hips = (17 - 0.9f * stride + 0.6f * Math.abs(cos(step)) * stride - 1.6f * run * cut - 1.4f * snip * wind) * P;
        float lean = 0.12f + 0.1f * stride + 0.5f * bow - 0.16f * wind + 0.35f * cut * (snip + dash + blade) + 0.9f * run * Math.max(0.3f * wind, cut) - 0.25f * spit * wind + 0.3f * spit * cut, twist = -0.6f * blade * wind + 0.7f * blade * cut - 0.3f * snip * wind + 0.25f * snip * cut;
        float[] low = place(0, hips, 0, lean * 0.3f, 0.04f * sin(step) * stride, twist * 0.4f), top = mul(low, place(0, 3.4f * P, 0, lean * 0.7f, 0.04f * sin(time * 0.041f + seed), twist * 0.6f));
        box(Skin.WAIST, mul(low, place(0, 3.4f * P, 0, 0, 0, 0)), 0.1f, 0);
        box(Skin.CHEST, top, 0.08f * breath, 0);
        for (int s = -1; s <= 1; s += 2) plain(mul(top, place(s * 2.6f * P, 11.6f * P, 0.2f * P, 0, s * -0.35f, 0)), -2, 0, -2.9f, 2, 3.2f, -1.6f, 3); // високий комір
        float[] tail = mul(low, place(0, 2.4f * P, -1.8f * P, 0, 0, 0));
        soft(Skin.TAIL, 1, 6, 0.1f, THIN, y -> {
            float t = clamp(-y / 17);
            return mul(tail, place(0.5f * P * sin(time * 0.06f - t * 3) * t, 0, 0, 0.08f + (0.15f + 0.6f * stride + 0.7f * run * cut) * t, 0.05f * sin(step - t) * stride, 0));
        });
        for (int i = 0; i < 2; i++) leg(low, i);
        neck(top);
        cupboard(top);
        arms(top, breath, snip, run, dash, blade, spit);
    }

    private void leg(float[] low, int i) {
        float s = i == 0 ? 1 : -1, ph = step + (i == 0 ? 0 : PI), swing = sin(ph) * stride, up = Math.max(0, cos(ph)) * stride;
        float[] hip = at(low, s * 2 * P, 0, 0), foot = {s * 2.2f * P, (1 + 2.6f * up) * P, hip[2] + (0.3f + 6 * swing) * P}, knee = bend(new float[]{hip[1], hip[2]}, new float[]{foot[1], foot[2]}, 8.2f * P, 8.2f * P, 1), k = {(hip[0] + foot[0]) / 2, knee[0], knee[1]};
        box(Skin.THIGH, rod(hip, k, hip, 8.2f * P, 0), 0.1f, 0);
        box(Skin.SHIN, rod(k, foot, k, 8.2f * P, 0), 0, 0);
        box(Skin.SHOE, place(foot[0], foot[1], foot[2], 0.5f * up, 0, s * 0.18f), 0, 0);
    }

    /** Шия: хребці й мідний патрон. Голови нема, то з нього тягнуться пальці. */
    private void neck(float[] top) {
        float[] n = mul(top, place(0, 11.4f * P, 0.2f * P, 0.12f, 0.06f * sin(time * 0.05f), 0));
        for (int i = 0; i < 4; i++) plain(mul(n, place(0, i * 1.1f * P, 0, 0.05f * i, 0, 0)), -1, 0, -1, 1, 0.9f, 1, Hide.PLATE + 2 + i % 2);
        float[] s = mul(n, place(0, 4.2f * P, 0.2f * P, pitch - 0.1f, 0, yaw));
        plain(s, -2, 0, -2, 2, 0.8f, 2, Hide.GLOW);
        plain(s, -1.6f, 0.8f, -1.6f, 1.6f, 1.5f, 1.6f, Hide.PLATE + 1);
        plain(s, -1.9f, 1.3f, -1.9f, 1.9f, 1.7f, 1.9f, Hide.GLOW);
        System.arraycopy(at(s, 0, 1.6f * P, 0), 0, crown, 0, 3);
        System.arraycopy(s, 0, neckFrame, 0, 12);
        if (topped && swap < 0.4f) return;
        for (int i = 0; i < 6; i++) {
            float a = i * TAU / 6 + 0.3f, k = 0.35f + 0.35f * sin(time * 0.14f + i * 1.7f), grow = topped ? clamp((swap - 0.4f) * 2.5f) : 1;
            float[] q = mul(s, place(sin(a) * 1 * P, 1.5f * P, cos(a) * 1 * P, 0, 0, a));
            for (int j = 0; j < 3; j++) {
                float l = (2.6f - 0.5f * j) * grow, r = 0.42f - 0.08f * j;
                q = mul(q, place(0, 0, 0, j == 0 ? 0.25f : 0.5f * k, 0, 0));
                plain(q, -r, 0, -r, r, l, r, j == 2 ? 0 : Hide.PLATE + 3);
                q = mul(q, place(0, l * P, 0, 0, 0, 0));
            }
        }
    }

    /** Шафка: три полиці, дверцята розчахуються, коли він тягнеться по голову. Одне місце порожнє, і на табличці твоє ім'я. */
    private void cupboard(float[] top) {
        float[] r = mul(top, place(0, -5 * P, -3.2f * P, 0.06f, 0, PI));
        System.arraycopy(r, 0, rack, 0, 12);
        box(Skin.BACK, mul(r, place(0, -0.06f * P, -0.06f * P, 0, 0, 0)), 0, 0);
        for (int s = -1; s <= 1; s += 2) {
            float[] q = mul(r, place((s > 0 ? 10.07f : -11.07f) * P, 0, 0, 0, 0, 0));
            box(Skin.SIDE, q, 0, 0);
            plain(mul(top, place(s * 3.4f * P, 2 * P, 2.6f * P, 0, 0, 0)), -0.6f, 0, -6, 0.6f, 10, -5, 1);
            plain(mul(top, place(s * 3.2f * P, 2 * P, 0, 0, 0, 0)), -0.6f, 0, -2.8f, 0.6f, 10.4f, 2.8f, 1); // ремені
            float open = 0.35f + 1.5f * swap + 0.06f * sin(time * 0.07f + s), w = 10.6f;
            float[] d = mul(r, place(s * 11 * P, 0.5f * P, 7 * P, 0, 0, s * open));
            float x0 = s > 0 ? -w : 0, x1 = s > 0 ? 0 : w;
            plain(d, x0, 0, 0, x1, 1.1f, 0.7f, Hide.PLATE + 1);
            plain(d, x0, 23, 0, x1, 24.1f, 0.7f, Hide.PLATE + 1);
            plain(d, x0, 1, 0, x0 + 1.1f, 23, 0.7f, Hide.PLATE + 1);
            plain(d, x1 - 1.1f, 1, 0, x1, 23, 0.7f, Hide.PLATE + 1);
            plain(d, (x0 + x1) / 2 - 0.35f, 1, 0.15f, (x0 + x1) / 2 + 0.35f, 23, 0.5f, Hide.PLATE);
            plain(d, x0 + 1, 11.6f, 0.15f, x1 - 1, 12.3f, 0.5f, Hide.PLATE);
            plain(d, s > 0 ? x0 + 1.3f : x1 - 2.1f, 10.4f, 0.7f, s > 0 ? x0 + 2.1f : x1 - 1.3f, 13.4f, 1.1f, Hide.GLOW + 1);
        }
        for (int i = 0; i < 4; i++) box(Skin.PLANK, mul(r, place(0, (i * 8 - (i == 0 ? 0 : 0.4f)) * P, 0, 0, 0, 0)), 0, 0);
        plain(r, -12.4f, 24.6f, -0.6f, 12.4f, 26, 7.8f, Hide.PLATE + 1);
        plain(r, -7, 26, 0.4f, 7, 27.6f, 2.4f, Hide.PLATE);
        for (int i = 0; i < 7; i++) {
            int row = i < 3 ? 2 : i < 6 ? 1 : 0;
            float x = row == 0 ? 0 : (i % 3 - 1) * 6.6f;
            slots[i] = at(r, x * P, (row * 8 + 0.7f) * P, 3.4f * P);
        }
        float[] p = mul(r, place(0, 0.5f * P, 7.1f * P, 0, 0, 0));
        plain(p, -4.6f, -2.3f, 0, 4.6f, 0.5f, 0.5f, Hide.GLOW);
        plain(p, -4.2f, -1.9f, 0.3f, 4.2f, 0.1f, 0.7f, Hide.PLATE + 3);
        System.arraycopy(mul(p, place(0, 0.1f * P, 0.75f * P, 0, 0, 0)), 0, plate, 0, 12);
        for (int s = -1; s <= 1; s += 2) { // свічки нагорі
            float[] q = mul(r, place(s * 10 * P, 26 * P, 3.4f * P, 0, 0, 0));
            float l = 2.4f + 1.4f * hash(s, 2, 5), f = 1.1f + 0.3f * sin(time * 0.5f + s * 2);
            plain(q, -0.9f, 0, -0.9f, 0.9f, l, 0.9f, Hide.PLATE + 3);
            plain(q, -1.1f, l - 1.6f, 0.6f, 0.2f, l - 0.2f, 1.1f, Hide.PLATE + 3);
            plain(q, -0.5f, l, -0.5f, 0.5f, l + f, 0.5f, Hide.GLOW + 1);
            plain(q, -0.25f, l + f * 0.6f, -0.25f, 0.25f, l + f * 1.7f, 0.25f, Hide.GLOW + 2);
        }
        for (int i = 0; i < 5; i++) { // бірки й ключі звисають знизу
            float[] q = mul(r, place((i - 2) * 4.4f * P, 0, 5.4f * P, 0.15f * sin(time * 0.07f + i) + 0.3f * stride * sin(step + i), 0.1f * sin(time * 0.05f + i * 2), 0));
            float l = 2 + 2 * hash(i, 3, 5);
            plain(q, -0.15f, -l, -0.15f, 0.15f, 0, 0.15f, 0);
            plain(q, -0.9f, -l - 2.4f, -0.2f, 0.9f, -l, 0.2f, i % 2 == 0 ? Hide.PLATE + 3 : Hide.GLOW);
        }
    }

    // ---- Руки ----

    private void arms(float[] top, float breath, float snip, float run, float dash, float blade, float spit) {
        float cast = when(0) + when(3), call = when(2);
        float[] mid = new float[3];
        for (int i = 0; i < 2; i++) {
            float s = i == 0 ? 1 : -1, sway = sin(step + (i == 0 ? PI : 0)) * stride * 4;
            float[] root = at(top, s * 5.4f * P, 10.4f * P, 0), hand = {root[0] + s * 2.4f * P, root[1] - (15 - 0.4f * breath) * P, root[2] + (2.6f + sway) * P};
            hand = mix(hand, at(top, s * 3.4f * P, 4.4f * P, 9 * P), 0.55f * (1 - stride)); // стоїть, склавши пальці
            hand = mix(hand, at(top, s * 10 * P, 18 * P, 3 * P), cast * wind);
            hand = mix(hand, at(top, s * 4 * P, 9 * P, 15 * P), cast * cut);
            hand = mix(hand, at(top, s * 7 * P, -2 * P, 11 * P), call * wind);
            hand = mix(hand, at(top, s * 8 * P, 17 * P, 9 * P), call * cut);
            hand = mix(hand, at(top, -s * 2 * P, 6 * P, -4 * P), (run + dash) * Math.max(wind, cut));
            hand = mix(hand, at(top, i == 1 ? -14 * P : 7 * P, (i == 1 ? 17 : 6) * P, -3 * P), blade * wind);
            hand = mix(hand, at(top, i == 1 ? 7 * P : 9 * P, 3 * P, (i == 1 ? 14 : -2) * P), blade * cut);
            hand = mix(hand, at(top, s * 12 * P, 11 * P, -5 * P), spit * Math.max(wind, cut));
            hand = mix(hand, at(top, s * 9 * P, 12 * P, 6 * P), snip * wind);
            hand = mix(hand, at(top, s * 1.6f * P, 8 * P, 17 * P), snip * cut);
            hand = mix(hand, at(top, s * 3.6f * P, (10 + 0.6f * sin(time * 0.3f)) * P, 9.5f * P), swap);
            float[] el = elbow(root, hand, 8.8f * P, s * 0.95f, -0.25f, -0.5f);
            box(Skin.UP, rod(root, el, root, 8.8f * P, 0), 0.15f, 0);
            float[] l = rod(el, hand, el, 8.8f * P, 0);
            box(Skin.LOW, l, 0, 0);
            float[] palm = mul(l, place(0, -8.4f * P, 0, 0, 0, 0));
            plain(palm, -0.8f, -2.4f, -1.4f, 0.8f, 0.4f, 1.4f, Hide.PLATE + 3);
            float[] tips = mul(palm, place(0, -2.2f * P, 0, 0, 0, 0));
            fingers(tips, s, 5, 7.6f, 1.25f, 0.3f + 0.25f * swap + 0.3f * wind * (1 - snip), 0.32f, Hide.PLATE + 3, 0);
            for (int j = 0; j < 3; j++) mid[j] += hand[j] / 2;
            if (i == 1 && (snip > 0 && Math.max(wind, cut) > 0.05f || bare > 0.3f)) shears(tips, snip);
        }
        System.arraycopy(mid, 0, palms, 0, 3);
    }

    /** Ножиці завбільшки з руку. */
    private void shears(float[] hand, float snip) {
        float open = 0.12f + 0.55f * snip * wind * (1 - cut) + 0.08f * sin(time * 0.3f) * bare;
        float[] m = mul(hand, place(0, -1 * P, 0.6f * P, -0.5f, 0, 0));
        for (int s = -1; s <= 1; s += 2) {
            float[] q = mul(m, place(0, -4 * P, 0, 0, s * open, 0));
            plain(q, -0.5f, -15, -0.25f, 0.5f, 0.6f, 0.25f, Hide.PLATE + 3);
            plain(q, s * 0.5f - 0.35f, -12, -0.15f, s * 0.5f + 0.35f, -1, 0.15f, Hide.PLATE + 2);
            plain(q, -0.35f, 0.6f, -0.35f, 0.35f, 3.4f, 0.35f, 0);
            plain(q, s * -1.9f - 0.3f, 3.2f, -0.3f, s * -1.9f + 0.3f, 6, 0.3f, 0);
            plain(q, s * -0.2f - 0.3f, 3.2f, -0.3f, s * -0.2f + 0.3f, 6, 0.3f, 0);
            plain(q, s > 0 ? -2.2f : -0.1f, 5.6f, -0.3f, s > 0 ? 0.1f : 2.2f, 6.2f, 0.3f, 0);
        }
        plain(m, -0.6f, -4.6f, -0.6f, 0.6f, -3.4f, 0.6f, Hide.GLOW + 1);
    }
}
