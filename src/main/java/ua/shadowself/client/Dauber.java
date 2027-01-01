package ua.shadowself.client;

/** Нічний маляр: довга заляпана блуза, берет, замість лиця палітра, а на ній намальовані очі й рот. На плечі пензель, більший за нього. Чиста математика. */
final class Dauber extends Brush {
    static final class Skin extends Hide {
        private static final Sheet SHEET = new Sheet();
        static final Box CHEST = SHEET.box(-4, -1, -2.5f, 8, 11, 5), SMOCK = SHEET.box(-5, -15, -3.5f, 10, 16, 7), YOKE = SHEET.box(-5, -1, -3, 10, 3, 6), BOW = SHEET.box(-3.5f, -2, 0, 7, 4, 1);
        static final Box HEAD = SHEET.box(-3.5f, 0, -3.5f, 7, 7, 7), FACE = SHEET.box(-5, -1, 0, 10, 9, 1), BERET = SHEET.box(-5, 0, -5, 10, 2, 10), PUFF = SHEET.box(-4, 0, -4, 8, 2, 8);
        static final Box UP = SHEET.box(-2, -10, -2, 4, 11, 4), LOW = SHEET.box(-1.5f, -10, -1.5f, 3, 11, 3), CUFF = SHEET.box(-2.5f, -10, -2.5f, 5, 4, 5), PALM = SHEET.box(-1.5f, -3.5f, -1, 3, 4, 2);
        static final Box THIGH = SHEET.box(-1.5f, -8, -1.5f, 3, 9, 3), SHIN = SHEET.box(-1.5f, -8, -1.5f, 3, 9, 3), CLOG = SHEET.box(-2, -1.5f, -2.5f, 4, 3, 7);
        static final Box HAIR = SHEET.box(-2.5f, -9, -1.5f, 5, 9, 3), BAND = SHEET.box(-2, 0, -1, 4, 3, 2), CAN = SHEET.box(-2, -4, -2, 4, 5, 4), PLAIN = SHEET.box(-4, -4, -4, 8, 8, 8);

        Skin() {
            this(LIGHT[DAUB]);
        }

        Skin(int[] light) {
            super(DAUB, light);
            grain(PLAIN);
            flow(0);
        }

        /** Полотно блузи в плямах: кожна пляма своєї фарби, а з неї донизу біжить патьок. */
        private int smock(int f, int u, int v, float up, int seed) {
            for (int k = 0; k < 2; k++) {
                int cu = Math.floorDiv(u + k * 2, 4), cv = Math.floorDiv(v, 6);
                float h = hash(cu, cv, seed + f * 7 + k * 13);
                if (h < 0.84f) continue;
                int pu = cu * 4 - k * 2 + 1, pv = cv * 6 + 1, tone = PLATE + (int) (hash(cu, cv, seed + 3 + k) * 3.99f);
                int drip = 1 + Math.round(3 * Math.min(1, 0.5f + 0.7f * sin(time * 0.02f + h * 40)));
                if (Math.abs(u - pu) + Math.abs(v - pv) < 2 || u == pu && v > pv && v <= pv + drip) return tone;
            }
            int fold = (int) (2 * sin(u * 1.7f + seed) + v * 0.12f);
            return Math.max(1, Math.min(4, Math.round(1.5f + 1.3f * up + 0.5f * fold * 0.5f + 0.5f * hash(u, v / 3, seed))));
        }

        /** Очі, намальовані на полотні: кліпають, кожне коли схоче. -1 - тут ока нема. */
        private int eye(int f, int u, int v) {
            for (int k = 0; k < 3; k++) {
                int cu = 2 + (int) (hash(k, f, 91) * (f < TOP ? 3.9f : 6.9f)), cv = 2 + k * 5 + (int) (hash(k, f, 92) * 2.9f), du = u - cu, dv = v - cv;
                if (Math.abs(du) > 2 || Math.abs(dv) > 1) continue;
                boolean shut = sin(time * 0.055f + hash(k, f, 93) * 40) > 0.86f;
                if (dv == 0) return Math.abs(du) == 2 ? 0 : shut ? 0 : du == Math.round(0.9f * sin(time * 0.02f + k)) ? 0 : PLATE + 3;
                if (Math.abs(du) < 2) return shut ? smock(f, u, v, 0.3f, 11) : 0;
            }
            return -1;
        }

        /** Що намальовано на полотні: спокій, злість, плач. */
        float anger, tears;

        @Override
        void flow(float time) {
            this.time = time;
            paint(CHEST, (f, u, v, x, y, z) -> smock(f, u, v, 0.6f, 3));
            paint(YOKE, (f, u, v, x, y, z) -> f == TOP ? smock(f, u, v, 1.3f, 5) : smock(f, u, v, 0.9f, 5));
            paint(SMOCK, (f, u, v, x, y, z) -> {
                if (f == TOP || f == BOTTOM) return -1;
                float hem = -14.6f + 4.4f * hash(u / 2, f, 17);
                if (y < hem) return -1;
                int eye = eye(f, u, v);
                return eye >= 0 ? eye : y < hem + 1 ? 0 : smock(f, u, v, 0.35f + 0.02f * y, 11);
            });
            paint(BOW, (f, u, v, x, y, z) -> { // шарф, намоклий фарбою: крапає вниз
                float end = -1.6f + 1.6f * hash(u, f, 5);
                return y < end ? -1 : y < end + 1 ? GLOW : (u + v) % 3 == 0 ? 2 : 1;
            });
            paint(HEAD, (f, u, v, x, y, z) -> f == FRONT ? 0 : y < 3 && z < 0 || f == BACK && y < 4 ? (u + v) % 2 == 0 ? 1 : 0 : 2);
            // Напнуте полотно замість лиця: дві діри, з яких тече чорне, і намальована усмішка, ширша за саме лице
            paint(FACE, (f, u, v, x, y, z) -> {
                float q = sq(x / 5.1f) + sq((y - 3.5f) / 4.8f);
                if (q > 1.03f) return -1;
                if (f == BACK) return PLATE + 3;
                if (f != FRONT) return 1;
                float ax = Math.abs(x), ey = y - 5 - 0.5f * Math.signum(x);
                float hole = sq((ax - 2.1f) / (1.25f + 0.25f * anger)) + sq(ey / (1.35f + 0.5f * anger));
                if (hole < 1) return 0;
                if (ey < 0 && Math.abs(ax - 2.1f + 0.5f * hash(v, 3, 1)) < (u % 2 == 0 ? 0.7f : 0.3f) && y > 0.4f - 1.5f * tears) return hash(u, v, 6) > 0.12f ? 0 : 1; // патьоки
                float smile = 0.9f + 0.17f * x * x * 0.55f, gap = 0.5f + 1.15f * anger;
                if (ax < 4.5f && Math.abs(y - smile) < gap) return Math.abs(y - smile) < gap - 0.45f ? u % 2 == 0 ? 0 : PLATE + 3 : PLATE;
                if (y < smile && hash(u, 4, 77) > 0.72f && y > smile - 2.2f) return PLATE; // фарба з усмішки стікає
                return q > 0.86f ? 2 : hash(u / 2, v, 19) > 0.9f ? 5 : hash(u, v, 23) > 0.9f ? 4 : PLATE + 3;
            });
            paint(BERET, (f, u, v, x, y, z) -> f > RIGHT && f < FRONT ? x * x + z * z > 27 ? -1 : f == BOTTOM ? 0 : x * x + z * z > 17 ? 2 : 3 : Math.abs(f < TOP ? z : x) > 3.6f ? -1 : v == 0 ? 3 : 1);
            paint(PUFF, (f, u, v, x, y, z) -> f == TOP ? x * x + z * z > 17 ? -1 : hash(u, v, 9) > 0.86f ? PLATE + (u + v) % 3 : 4 : f == BOTTOM ? -1 : Math.abs(f < TOP ? z : x) > 2.9f ? -1 : 3);
            paint(UP, (f, u, v, x, y, z) -> smock(f, u, v, 0.7f, 15));
            paint(LOW, (f, u, v, x, y, z) -> v > 7 ? PLATE + 3 : smock(f, u, v, 0.4f, 19));
            paint(CUFF, (f, u, v, x, y, z) -> f == TOP || f == BOTTOM ? 1 : v == 3 ? 0 : v == 0 ? 4 : smock(f, u, v, 0.9f, 23));
            paint(PALM, (f, u, v, x, y, z) -> hash(u, v, f + 2) > 0.6f ? PLATE + (int) (hash(u, v / 2, f) * 3) : PLATE + 3);
            paint(THIGH, (f, u, v, x, y, z) -> smock(f, u, v, 0.1f, 27));
            paint(SHIN, (f, u, v, x, y, z) -> v % 3 == 0 ? 4 : 1);
            paint(CLOG, (f, u, v, x, y, z) -> f == BOTTOM ? 0 : f == TOP && z < 0.5f ? 0 : z > 3.4f ? 5 : hash(u, v, f + 5) > 0.85f ? PLATE + (u + v) % 3 : 4);
            paint(HAIR, (f, u, v, x, y, z) -> {
                if (f == TOP) return 1;
                float end = -8.8f + 2.6f * hash(u, f, 31) + 0.6f * Math.abs(f < TOP ? z : x);
                return y < end ? -1 : y < end + 3.4f ? y < end + 1.2f ? GLOW + 2 : GLOW + 1 : u % 2 == 0 ? 2 : 3;
            });
            paint(BAND, (f, u, v, x, y, z) -> v == 1 ? PLATE + 3 : 5);
            paint(CAN, (f, u, v, x, y, z) -> f == TOP ? GLOW + 1 : v == 0 ? 5 : v == 1 && (u + f) % 3 > 0 || v == 2 && (u + f) % 3 == 1 ? GLOW + 1 : 3);
        }
    }

    private static final Skin[] SKINS = new Skin[5];

    /** Своя шкура на кожну фарбу: нею світиться пензель, бант і банка. */
    static Skin skin(int hue) {
        if (SKINS[hue] == null) {
            int c = new int[]{0xFF7AA8, 0x7AD8FF, 0xFFD06A, 0xA8F07A, 0xC89AFF}[hue];
            SKINS[hue] = new Skin(new int[]{mixed(c, 0x000000, 0.4f), c, mixed(c, 0xFFFFFF, 0.72f)});
        }
        return SKINS[hue];
    }

    /** Хода; погляд; замах і удар; який прийом: 0 - хлюпає, 1 - яма, 2 - мазок, 3 - картон; малює на стіні; мокрий; пласка подоба. */
    float step, stride, yaw, pitch, wind, cut, paint, wet, card;
    int kind, seed;
    /** Кінчик пензля, лице, банка: туди лягає світло фарби. */
    float[] tip = new float[3], face = new float[3], can = new float[3];

    Dauber(float time) {
        super(Hide.FUR[Hide.DAUB], Hide.LIGHT[Hide.DAUB], Hide.STEEL[Hide.DAUB], Skin.PLAIN);
        this.time = time;
    }

    void draw(Cast cast, Drops drip) {
        c = cast;
        drops = drip;
        float alive = 1 - card, w = smooth(wind) * (1 - cut), s = smooth(wet), p = smooth(paint), breath = sin(time * 0.08f + seed) * alive, sob = s * 0.07f * sin(time * 0.8f) * (0.5f + 0.5f * sin(time * 0.09f));
        float down = 1.3f * stride + 5 * s + 1.5f * w + 2.5f * (kind == 2 || kind == 1 ? cut : 0), hips = (16.4f - down + 0.6f * Math.abs(cos(step)) * stride) * P;
        float lean = 0.24f + 0.2f * stride + 0.5f * s + sob + (kind == 0 ? -0.25f * w + 0.35f * cut : 0) + (kind == 1 ? 0.3f * w + 0.45f * cut : 0) + (kind == 2 ? -0.1f * w + 0.3f * cut : 0) + 0.06f * p;
        float twist = 0.1f * sin(step) * stride + (kind == 0 ? -0.6f * w + 0.5f * cut : 0) + (kind == 2 ? 0.95f * w - 0.9f * cut : 0) + 0.15f * p * sin(time * 0.25f), hip = 0.05f * sin(time * 0.06f + seed) * alive * (1 - s);
        float[] low = place(0, hips, 0, lean * 0.35f, hip, twist * 0.3f);
        float[] top = mul(low, place(0, 1 * P, 0, lean * 0.65f, -2 * hip, twist * 0.7f));
        box(Skin.CHEST, top, 0.1f * breath, 0);
        box(Skin.YOKE, mul(top, place(0, 9.6f * P, 0, 0, 0, 0)), 0.1f, 0);
        box(Skin.BOW, mul(top, place(0, 9.4f * P, 2.9f * P, 0.1f, 0.06f * sin(time * 0.07f), 0)), 0, THIN | VEINS);
        soft(Skin.SMOCK, 1, 6, 0.1f, THIN, y -> {
            float t = clamp(-y / 15), flare = 1 + 0.16f * t + 0.16f * stride * t;
            float[] m = mul(low, place(0.8f * P * sin(time * 0.05f - t * 2 + seed) * t * alive, 2 * P, (0.5f + (1 + 0.25f * down - 2.2f * stride + 0.5f * sin(time * 0.06f - t * 2.4f)) * t) * P, -lean * 0.3f * t, 0.04f * sin(step) * stride * t, 0));
            for (int j = 0; j < 12; j += 4) {
                m[j] *= flare;
                m[j + 2] *= flare + (0.24f + 0.07f * down) * t;
            }
            return m;
        });
        for (int i = 0; i < 2; i++) leg(low, i);
        float snap = (float) Math.pow(Math.max(0, sin(time * 0.041f + seed * 1.3f)), 22) * alive, tilt = (0.42f + 0.1f * sin(time * 0.04f + seed) + 0.22f * p * sin(time * 0.13f) - 0.95f * snap) * (1 - s) + 0.12f * s;
        for (int i = 0; i < 3; i++) plain(mul(top, place(0, (11.2f + i * 1.1f) * P, (0.2f + 0.3f * i) * P, 0.15f * i, tilt * 0.3f * i, 0)), -0.95f, 0, -0.95f, 0.95f, 1, 0.95f, i % 2 == 0 ? Hide.PLATE + 3 : 5);
        float[] head = mul(top, place(0, 13.4f * P, 1.3f * P, -lean * 0.7f + 0.55f * s + pitch + 0.05f * breath, tilt, yaw));
        plain(mul(top, place(0, 11 * P, 0, 0, 0, 0)), -1.2f, -1, -1.2f, 1.2f, 2, 1.2f, Hide.PLATE + 3);
        box(Skin.HEAD, head, 0, 0);
        box(Skin.FACE, mul(head, place(0, 0.4f * P, 3.6f * P, -0.04f, 0, 0)), 0, THIN | VEINS);
        face = at(head, 0, 5 * P, 5 * P);
        for (int i = -1; i <= 1; i += 2) { // у дірах хтось є: дві цятки, різні заввишки
            plain(mul(head, place(i * 2.1f * P, (5.4f + 0.5f * i) * P, 3.9f * P, 0, 0, 0)), -0.26f, -0.26f, 0, 0.26f, 0.26f, 0.95f, Hide.GLOW + 2);
            for (int k = 0; k < 4; k++) plain(mul(head, place(i * (4.9f - 0.25f * k) * P, (1.5f + 2 * k) * P, 4.3f * P, 0, 0, i * 0.5f)), -0.25f, -0.25f, -0.9f, 0.25f, 0.25f, 0.7f, 5); // полотно прибите цвяхами
        }
        for (int i = 0; i < 11; i++) { // мокре волосся звисає на лице й плечі
            float a = -2.5f + i * 0.5f, r = 3.9f, l = 8 + 5 * hash(i, 2, 61);
            float[] h = mul(head, place(sin(a) * r * P, 7 * P, cos(a) * r * P + (Math.abs(a) < 0.8f ? 1.6f * P : 0), -cos(a) * 0.06f - 0.05f * sin(time * 0.06f + i), sin(a) * 0.1f - tilt * 0.5f * (1 - s), 0));
            plain(h, -0.34f, -l * 0.55f, -0.3f, 0.34f, 0.5f, 0.3f, 1);
            plain(mul(h, place(0, -l * 0.53f * P, 0, 0.05f * sin(time * 0.07f + i * 2), 0.06f * sin(time * 0.05f + i), 0)), -0.2f, -l * 0.47f, -0.2f, 0.2f, 0, 0.2f, 0);
        }
        float[] hat = mul(head, place(-0.6f * P, 6.8f * P, -0.3f * P, -0.1f, 0.16f + 0.03f * sin(time * 0.06f) * alive, 0.2f));
        box(Skin.BERET, hat, 0, THIN);
        box(Skin.PUFF, mul(hat, place(-0.8f * P, 1.7f * P, -0.4f * P, 0, 0.08f, 0)), 0, THIN);
        plain(mul(hat, place(-0.8f * P, 3.6f * P, -0.4f * P, 0.2f, 0.25f, 0)), -0.35f, 0, -0.35f, 0.35f, 1.8f, 0.35f, 2);
        arms(top, w, breath, s, p);
        // Банка з фарбою на поясі
        float[] hook = mul(low, place(4.6f * P, 1 * P, 1.6f * P, 0.1f * sin(time * 0.1f) * alive - lean * 0.3f, 0.08f - 0.2f * stride * sin(step), 0));
        plain(hook, -0.25f, -2.5f, -0.25f, 0.25f, 0.5f, 0.25f, 5);
        box(Skin.CAN, mul(hook, place(0, -3 * P, 0, 0, 0, 0)), 0, VEINS);
        can = at(hook, 0, -2 * P, 0);
        if (card > 0.5f) return;
        for (int i = 0; i < many(4 + Math.round(8 * Math.max(p, Math.max(cut, w)))); i++) { // фарба капає з пензля
            float t = wrap(time * 0.045f + hash(i, 1, seed)), a = hash(i, 2, seed) * TAU, r = (0.8f + 6 * cut) * hash(i, 4, seed) * P;
            drop(tip[0] + cos(a) * r, Math.max(0.03f, tip[1] - 22 * P * t * t), tip[2] + sin(a) * r, 0, 0.1f * t, 0, 0.8f * (1 - t * 0.5f), true);
        }
        if (s > 0.1f) for (int i = 0; i < many(16); i++) { // стікає: мокрий до нитки
            float t = wrap(time * 0.04f + hash(i, 1, 7)), a = hash(i, 2, 7) * TAU;
            drop(cos(a) * 5 * P, (30 - 26 * t) * P, sin(a) * 4 * P, 0, 0.12f, 0, 0.75f * s * sin(t * PI), i % 2 == 0);
        }
    }

    private void leg(float[] low, int i) {
        float s = i == 0 ? 1 : -1, ph = step + (i == 0 ? 0 : PI), swing = sin(ph) * stride, up = Math.max(0, cos(ph)) * stride;
        float[] hip = at(low, s * 2.2f * P, -0.5f * P, 0), foot = {s * 2.4f * P, (1.5f + 3.6f * up) * P, hip[2] + (0.6f + 7 * swing + (i == 0 ? 1.2f : -1.2f) * (1 - stride)) * P};
        float[] knee = bend(new float[]{hip[1], hip[2]}, new float[]{foot[1] + 1 * P, foot[2]}, 7.3f * P, 7.3f * P, 1), k = {(hip[0] + foot[0]) / 2 + s * 0.3f * P, knee[0], knee[1]};
        box(Skin.THIGH, rod(hip, k, hip, 7.3f * P, 0), 0, 0);
        box(Skin.SHIN, rod(k, new float[]{foot[0], foot[1] + 1 * P, foot[2]}, k, 7.3f * P, 0), 0, 0);
        box(Skin.CLOG, place(foot[0], foot[1], foot[2], 0.5f * up - 0.3f * Math.max(0, -swing), 0, s * 0.14f), 0, 0);
    }

    private void arms(float[] top, float w, float breath, float s, float p) {
        float[] grip = null, aim = null;
        for (int i = 1; i >= 0; i--) { // права веде, ліва лягає туди, де держак
            float q = i == 0 ? 1 : -1, sway = sin(step + (i == 0 ? PI : 0)) * stride * 3;
            float[] root = at(top, q * 5.2f * P, 9.6f * P, 0), hand;
            if (i == 1) {
                float[] rest = at(top, -7 * P, (2.4f + 0.4f * breath) * P, (5 + sway * 0.3f) * P), back, out, aw = new float[]{-0.28f, 0.88f, -0.5f}, ab, ao;
                switch (kind) {
                    case 0 -> {
                        back = at(top, -9 * P, 8 * P, -6 * P);
                        out = at(top, 3 * P, 7 * P, 13 * P);
                        ab = at0(top, -0.5f, 0.45f, -0.8f);
                        ao = at0(top, 0.45f, 0.1f, 0.9f);
                    }
                    case 1 -> {
                        back = at(top, -2 * P, 15 * P, 6 * P);
                        out = at(top, -1 * P, 3 * P, 11 * P);
                        ab = at0(top, 0, 0.9f, 0.4f);
                        ao = new float[]{0.05f, -0.58f, 0.85f};
                    }
                    case 2 -> {
                        back = at(top, -11 * P, 3 * P, -5 * P);
                        out = at(top, 6 * P, 1 * P, 11 * P);
                        ab = at0(top, -0.8f, -0.3f, -0.55f);
                        ao = new float[]{0.55f, -0.5f, 0.75f};
                    }
                    default -> {
                        back = at(top, (-4 + 4 * sin(time * 0.5f)) * P, (9 + 4 * cos(time * 0.5f)) * P, 12 * P);
                        out = at(top, -8 * P, 13 * P, 8 * P);
                        ab = at0(top, 0, 0.3f, 1);
                        ao = at0(top, -0.4f, 0.9f, 0.2f);
                    }
                }
                hand = mix(mix(rest, back, w), out, cut);
                aim = mix(mix(aw, ab, w), ao, cut);
                hand = mix(hand, at(top, (-2 + 4 * sin(time * 0.33f)) * P, (8 + 5 * sin(time * 0.21f)) * P, 9 * P), p); // водить пензлем по стіні
                aim = mix(aim, at0(top, 0.1f * sin(time * 0.33f), 0.35f + 0.25f * sin(time * 0.21f), 1), p);
                hand = mix(hand, new float[]{root[0] - 1 * P, root[1] - 15 * P, root[2] + 4 * P}, s);
                aim = mix(aim, new float[]{-0.5f, -0.25f, 0.8f}, s);
                norm(aim);
                grip = hand;
            } else {
                float[] rest = {root[0] + 2 * P, root[1] - 17 * P, root[2] + (1.5f + sway) * P}, two = {grip[0] - aim[0] * 6 * P, grip[1] - aim[1] * 6 * P, grip[2] - aim[2] * 6 * P};
                hand = mix(rest, two, kind == 3 ? 0 : Math.max(w, cut));
                hand = mix(hand, at(top, 7 * P, 5 * P, 7 * P), p * (1 - s));
                hand = mix(hand, new float[]{face[0] + 1.5f * P, face[1] - 1 * P, face[2] + 1 * P}, s); // затуляє лице
            }
            float[] mid = mix(root, hand, 0.5f), way = {hand[0] - root[0], hand[1] - root[1], hand[2] - root[2]}, pole = {q * 0.9f, -0.5f, -0.4f};
            float d = (float) Math.sqrt(sq(way[0]) + sq(way[1]) + sq(way[2])), off = (float) Math.sqrt(Math.max(0.0006f, sq(10 * P) - sq(d / 2))), dot = (pole[0] * way[0] + pole[1] * way[1] + pole[2] * way[2]) / (d * d + 1e-6f);
            for (int j = 0; j < 3; j++) pole[j] -= way[j] * dot;
            norm(pole);
            float[] elbow = {mid[0] + pole[0] * off, mid[1] + pole[1] * off, mid[2] + pole[2] * off};
            box(Skin.UP, rod(root, elbow, root, 10 * P, 0), 0.1f, 0);
            float[] l = rod(elbow, hand, elbow, 10 * P, 0);
            box(Skin.LOW, l, 0, 0);
            box(Skin.CUFF, mul(l, place(0, 2 * P, 0, 0, 0, 0)), 0, 0);
            float[] palm = mul(l, place(0, -9.4f * P, 0, 0, 0, 0));
            box(Skin.PALM, palm, 0.1f, 0);
            fingers(mul(palm, place(0, -3 * P, 0, 0, 0, q * 1.2f)), q, 4, i == 1 ? 6 : 9, 1.3f, i == 1 ? 0.9f : 0.35f + 0.3f * Math.max(w, cut), 0.36f, Hide.PLATE + 3, Hide.PLATE + i);
        }
        // Пензель: довгий держак, обідок і волосінь, мокра від фарби
        float[] far = {grip[0] + aim[0], grip[1] + aim[1], grip[2] + aim[2]}, held = rod(grip, far, grip, 99, 0);
        plain(held, -0.6f, -12, -0.6f, 0.6f, 12, 0.6f, 5);
        plain(held, -0.85f, 12, -0.85f, 0.85f, 13.5f, 0.85f, Hide.GLOW + 1);
        box(Skin.BAND, mul(held, place(0, -14 * P, 0, 0, 0, 0)), 0.1f, 0);
        float lag = 0.25f * cut + 0.16f * p * sin(time * 0.33f + 1.5f) + 0.05f * sin(time * 0.1f);
        float[] neck = mul(held, place(0, -14 * P, 0, 0, 0, 0));
        soft(Skin.HAIR, 1, 4, 0.1f, THIN | VEINS, y -> mul(neck, place(0, 0, 0, 0.06f * y * lag, 0.03f * y * lag, 0)));
        tip = at(held, 0, -22 * P, 0);
    }

    private static float[] at0(float[] m, float x, float y, float z) {
        return new float[]{m[0] * x + m[1] * y + m[2] * z, m[4] * x + m[5] * y + m[6] * z, m[8] * x + m[9] * y + m[10] * z};
    }
}
