package ua.shadowself.client;

/**
 * Водолаз: роздутий від води скафандр, обліплений черепашками, і мідний шолом завбільшки з діжку. У віконці горить зелена глибина,
 * а зсередини до скла тулиться око, надто велике для людини. Чиста математика.
 */
final class Copper extends Brush {
    static final class Skin extends Hide {
        private static final Sheet SHEET = new Sheet();
        static final Box CHEST = SHEET.box(-6, 0, -4, 12, 11, 8), BELLY = SHEET.box(-5.5f, -5, -3.5f, 11, 6, 8), COLLAR = SHEET.box(-7, -1, -5, 14, 3, 10);
        static final Box HELM = SHEET.box(-5, 0, -5, 10, 10, 10), CAP = SHEET.box(-4, 0, -4, 8, 1, 8), CHEEK = SHEET.box(0, -3, -3, 1, 6, 6), DEEP = SHEET.box(-4, -4, -4, 8, 8, 8);
        static final Box EYE = SHEET.box(-2.5f, -2.5f, -2.5f, 5, 5, 5), UP = SHEET.box(-2.5f, -8, -2.5f, 5, 9, 5), LOW = SHEET.box(-3, -8, -3, 6, 9, 6), GLOVE = SHEET.box(-2, -4, -2.5f, 4, 4, 5);
        static final Box THIGH = SHEET.box(-3, -6, -3, 6, 7, 6), SHIN = SHEET.box(-2.5f, -6, -2.5f, 5, 7, 5), BOOT = SHEET.box(-3, -3, -3.5f, 6, 4, 9), WEED = SHEET.box(-1.5f, -12, 0, 3, 12, 1), PLAIN = SHEET.box(-4, -4, -4, 8, 8, 8);
        /** Чи тріснуло скло. */
        static final float PORT = 3.1f;

        Skin() {
            super(COPPER);
            grain(PLAIN);
            flow(0);
        }

        /** Мокра парусина: складки, плями, шви. */
        private int cloth(int f, float x, float y, float z, int u, int v, float up) {
            float fold = sin(y * 1.1f + 0.9f * sin((f < TOP ? z : x) * 0.7f + f) + 0.4f * sin(time * 0.05f + x)), rot = hash(u / 2, v / 2, f + 11);
            if (rot > 0.93f) return 0;
            return Math.max(0, Math.min(4, Math.round(1.6f + 1.5f * up + 0.85f * fold + 0.9f * (hash(u, v, f + 3) - 0.5f) - (rot > 0.8f ? 1 : 0))));
        }

        /** Мідь: стікає патиною, клепки блищать. */
        private int copper(int f, int u, int v, int w, int h, float up) {
            float drip = hash(u, f, 51);
            if (v < h * (0.1f + 0.75f * drip) && hash(u, v / 3, f + 7) > 0.62f) return 5;
            return PLATE + Math.max(0, Math.min(3, Math.round(1.2f + 1.2f * up + (u == 0 || v == 0 ? 0.7f : u == w - 1 || v == h - 1 ? -0.9f : 0) + 0.8f * (hash(u, v, f + 60) - 0.5f))));
        }

        @Override
        void flow(float time) {
            this.time = time;
            paint(CHEST, (f, u, v, x, y, z) -> {
                if (f == FRONT && Math.abs(x) < 0.6f) return v % 3 == 1 ? PLATE + 3 : 0; // гачки на грудях
                return cloth(f, x, y, z, u, v, 0.45f);
            });
            paint(BELLY, (f, u, v, x, y, z) -> v == 1 && f != TOP && f != BOTTOM ? (u % 4 == 1 ? PLATE + 2 : 0) : cloth(f, x, y, z, u, v, 0.1f));
            paint(COLLAR, (f, u, v, x, y, z) -> f == TOP || f == BOTTOM ? copper(f, u, v, 14, 10, 0.6f) : v == 1 && u % 3 == 1 ? PLATE + 3 : copper(f, u, v, f < TOP ? 10 : 14, 3, 0.1f));
            paint(HELM, (f, u, v, x, y, z) -> {
                if (f == BOTTOM) return 0;
                if (f == FRONT && sq(x) + sq(y - 4.6f) < sq(PORT - 0.2f)) return -1;
                if (f != TOP && (v == 8 || f == BACK && u == 4)) return u % 3 == 1 ? PLATE + 3 : PLATE;
                return copper(f, u, v, 10, 10, f == TOP ? 1 : f == BACK ? -0.4f : 0.25f);
            });
            paint(CAP, (f, u, v, x, y, z) -> copper(f, u, v, 8, f < TOP || f > BOTTOM ? 1 : 8, 1));
            // Бічні віконця за ґратками: там лише зелена каламуть
            paint(CHEEK, (f, u, v, x, y, z) -> {
                if (f > RIGHT) return PLATE + 1;
                float q = sq(y) + sq(z);
                if (q > 9.6f) return -1;
                if (q > 5) return hash(u, v, 9) > 0.6f ? 5 : PLATE + 2;
                return u == 2 || v == 3 ? PLATE : murk(u, v, 3, 0.2f);
            });
            paint(DEEP, (f, u, v, x, y, z) -> f == FRONT ? -1 : murk(u, v, f, f == BACK ? 0.3f : -0.2f));
            paint(EYE, (f, u, v, x, y, z) -> {
                float q = sq(x) + sq(y);
                if (f == FRONT) return q < 0.5f ? 0 : q < 2.5f ? GLOW : u + v == 1 || u + v == 7 || u == 4 && v == 2 ? PLATE : GLOW + 2;
                return hash(u, v, f + 21) > 0.72f ? PLATE + 1 : f == BACK ? PLATE : GLOW + 1;
            });
            paint(UP, (f, u, v, x, y, z) -> cloth(f, x, y, z, u, v, 0.35f));
            paint(LOW, (f, u, v, x, y, z) -> v == 7 ? PLATE : cloth(f, x, y, z, u, v, 0.25f));
            paint(GLOVE, (f, u, v, x, y, z) -> v == 0 && f != TOP && f != BOTTOM ? PLATE + 1 : Math.max(0, cloth(f, x, y, z, u, v, 0) - 1));
            paint(THIGH, (f, u, v, x, y, z) -> cloth(f, x, y, z, u, v, 0.1f));
            paint(SHIN, (f, u, v, x, y, z) -> cloth(f, x, y, z, u, v, 0));
            paint(BOOT, (f, u, v, x, y, z) -> y < -2 ? 0 : z > 3.4f ? copper(f, u, v, 6, 4, 0.3f) : f == TOP && v % 3 == 1 ? PLATE + 1 : v == 1 ? 2 : 1);
            paint(WEED, (f, u, v, x, y, z) -> {
                if (f == TOP || f == BOTTOM || f < TOP) return f < TOP ? 2 : -1;
                float mid = 1 + 0.9f * sin(v * 0.9f);
                return Math.abs(u - mid) > 1.1f || v > 10 && u != 1 ? -1 : hash(u, v, 8) > 0.6f ? 5 : 3;
            });
        }

        /** Каламуть: зелене світиться й тече, темні нитки в ньому. */
        private int murk(int u, int v, int f, float up) {
            float q = sin(u * 0.9f + time * 0.06f + 1.3f * sin(v * 0.8f - time * 0.04f + f)) + sin(v * 1.1f - time * 0.07f + f * 2);
            return q + up > 1.1f ? GLOW + 1 : q + up > -0.5f ? GLOW : 0;
        }
    }

    /** Хода; погляд; замах, удар, задихається, крутить повітрям, порожній. */
    float step, stride, yaw, pitch, wind, cut, gasp, blow, empty;
    int kind, seed;
    /** Куди летить якір, у блоках від ніг; null - при ньому. */
    float[] hook;
    final float[] port = new float[3], valve = new float[3], grip = new float[3];

    Copper(float time) {
        super(Hide.FUR[Hide.COPPER], Hide.LIGHT[Hide.COPPER], Hide.STEEL[Hide.COPPER], Skin.PLAIN);
        this.time = time;
    }

    private float when(int k) {
        return kind == k ? 1 : 0;
    }

    void draw(Cast cast, Drops drip) {
        c = cast;
        drops = drip;
        float breath = sin(time * 0.05f + seed), kneel = smooth(gasp), stomp = when(1), steam = when(2), lash = when(3), call = when(4), toss = when(0);
        float puff = 1 + 0.03f * breath + 0.24f * blow + 0.14f * steam * wind - 0.1f * kneel, shake = 0.06f * sin(time * 1.7f) * (kneel + steam * cut);
        float hips = (13 - 1.1f * stride - 7 * kneel + 0.8f * Math.abs(cos(step)) * stride + 2 * stomp * wind - 2.4f * stomp * cut - 2 * call * cut) * P;
        float lean = 0.3f + 0.08f * stride + 0.45f * kneel - 0.34f * wind * (steam + call + stomp) + 0.5f * cut * (toss + steam + call) + 0.2f * empty;
        float twist = -0.75f * lash * wind + 0.9f * lash * cut - 0.5f * toss * wind + 0.5f * toss * cut;
        float[] low = place(0, hips, 0, lean * 0.3f, 0.09f * sin(step) * stride, twist * 0.4f), top = mul(low, place(0, 3 * P, 0, lean * 0.7f, 0.06f * sin(time * 0.045f + seed) - 0.07f * sin(step) * stride + shake, twist * 0.6f));
        swell(low, puff);
        swell(top, puff);
        box(Skin.BELLY, mul(low, place(0, 3 * P, 0, 0, 0, 0)), 0.25f + 0.2f * breath, 0);
        box(Skin.CHEST, top, 0.1f * breath, 0);
        float[] yoke = mul(top, place(0, 10.4f * P, 0.2f * P, 0, 0, 0));
        box(Skin.COLLAR, yoke, 0, 0);
        for (int i = 0; i < 8; i++) { // гайки на комірі
            float a = i * TAU / 8 + 0.39f;
            plain(mul(yoke, place(sin(a) * 6 * P, 2 * P, cos(a) * 4.2f * P, 0, 0, a)), -0.5f, 0, -0.5f, 0.5f, 0.8f, 0.5f, Hide.PLATE + 3);
        }
        for (int i = 0; i < 4; i++) { // свинцеві грузила на поясі
            float x = (i - 1.5f) * 3;
            plain(mul(low, place(x * P, -0.5f * P, 4.9f * P, 0.1f * sin(time * 0.06f + i) + 0.3f * stride * sin(step), 0, 0)), -1.1f, -3, -0.4f, 1.1f, 0.4f, 0.6f, i % 2 == 0 ? 1 : 2);
        }
        helm(yoke, shake);
        back(top);
        for (int i = 0; i < 2; i++) leg(low, i, kneel, stomp);
        arms(top, kneel, breath);
        dress(top, low, yoke);
    }

    private static void swell(float[] m, float k) {
        for (int j = 0; j < 12; j += 4) {
            m[j] *= k;
            m[j + 2] *= k;
        }
    }

    // ---- Шолом ----

    private void helm(float[] yoke, float shake) {
        float peer = 0.16f * sin(time * 0.037f + seed), wide = Math.max(wind, 0.6f * empty);
        float[] h = mul(yoke, place(0, 1.6f * P, 0.4f * P, -0.28f + pitch + 0.35f * gasp + 0.1f * wind, peer + shake * 1.6f, yaw + 0.5f * blow * sin(time * 0.9f)));
        lives(h, shell(h), wide);
    }

    /** Самий шолом на чиїйсь голові: у віконце видно лице. Нуль - верх шиї, вісь угору. */
    void worn(Cast cast) {
        c = cast;
        float[] m = place(0, -0.9f * P, 0, 0, 0, 0);
        shell(m);
        plain(m, -5.6f, -0.8f, -5.2f, 5.6f, 0.4f, 5.2f, Hide.PLATE);
    }

    /** Мідь, ґратки й кільце віконця; повертає осі віконця. */
    private float[] shell(float[] h) {
        box(Skin.HELM, h, 0, THIN);
        box(Skin.CAP, mul(h, place(0, 9.9f * P, 0, 0, 0, 0)), 0.1f, 0);
        plain(h, -2.4f, 10.8f, -2.4f, 2.4f, 11.5f, 2.4f, Hide.PLATE + 2);
        plain(h, -0.7f, 11.4f, -2, 0.7f, 12.6f, 2, Hide.PLATE + 1);
        for (int i = -1; i <= 1; i += 2) box(Skin.CHEEK, mul(h, place((i > 0 ? 4.9f : -5.9f) * P, 4.8f * P, 0, 0, 0, 0)), 0, THIN | VEINS);
        // Переднє віконце: товсте кільце, клепки, всередині глибина
        float[] w = mul(h, place(0, 4.6f * P, 5 * P, 0, 0, 0));
        for (int i = 0; i < 12; i++) {
            float a = i * TAU / 12;
            float[] q = mul(w, place(sin(a) * 3.35f * P, cos(a) * 3.35f * P, 0.3f * P, 0, -a, 0));
            plain(q, -1, -0.5f, -0.9f, 1, 0.6f, 0.9f, i % 5 == 2 ? 5 : Hide.PLATE + 1 + (i < 3 || i > 9 ? 1 : 0));
            if (i % 3 == 0) plain(q, -0.35f, -0.2f, 0.9f, 0.35f, 0.5f, 1.3f, Hide.PLATE + 3);
        }
        return w;
    }

    private void lives(float[] h, float[] w, float wide) {
        float[] in = mul(h, place(0, 4.8f * P, 0.4f * P, 0, 0, 0));
        box(Skin.DEEP, in, 0, THIN | VEINS);
        plain(in, -3.7f, -3.7f, -3.7f, 3.7f, 3.7f, -3.1f, Hide.GLOW);
        System.arraycopy(at(w, 0, 0, 0.8f * P), 0, port, 0, 3);
        // Що там живе. Найчастіше око; часом воно відпливає, і в скло б'є долоня
        float round = wrap(time / 260 + hash(seed, 2, 3)), hand = smooth((round - 0.68f) * 14) * smooth((0.9f - round) * 14) * (1 - wide) * (1 - gasp);
        float dart = (float) Math.floor(time / 23 + seed), a = (hash((int) dart, 1, seed) - 0.5f) * 1.1f * (1 - wide), b = (hash((int) dart, 2, seed) - 0.5f) * 0.9f * (1 - wide) + 0.9f * gasp, size = 1.02f + 0.26f * wide - 0.12f * gasp;
        float[] e = mul(in, place((0.5f * sin(time * 0.05f) - 2 * hand) * P, (0.4f * sin(time * 0.067f) - 0.2f - 1.4f * gasp) * P, (1.9f + 0.5f * wide - 5 * hand) * P, -b, 0.2f * sin(time * 0.03f), a));
        for (int j = 0; j < 12; j++) if (j % 4 < 3) e[j] *= size;
        box(Skin.EYE, e, 0, VEINS);
        float blink = (float) Math.pow(Math.max(0, sin(time * 0.041f + seed)), 90) * (1 - wide);
        if (blink > 0.1f) plain(e, -2.7f, 2.7f - 5.4f * blink, -2, 2.7f, 2.8f, 2.8f, 1);
        if (hand > 0.03f) { // п'ять розпластаних пальців на склі
            float slap = hand * (1 + 0.08f * sin(time * 0.9f));
            float[] p = mul(in, place(0.4f * P, (-2.6f + 0.4f * sin(time * 0.3f)) * P, (4.3f * slap) * P, 0, 0.14f * sin(time * 0.11f), 0));
            plain(p, -1.1f, -0.6f, -0.3f, 1.1f, 1.9f, 0.2f, Hide.GLOW + 1);
            for (int i = 0; i < 5; i++) {
                float[] q = mul(p, place((i - 2) * 0.55f * P, (i == 0 ? 0.5f : 1.8f) * P, 0, 0, -(i - 2) * 0.27f, 0));
                plain(q, -0.25f, 0, -0.25f, 0.25f, i == 0 ? 1.7f : 2.5f - 0.2f * Math.abs(i - 2), 0.15f, Hide.GLOW + 1);
                plain(q, -0.2f, (i == 0 ? 1.5f : 2.2f), 0.1f, 0.2f, i == 0 ? 1.9f : 2.7f, 0.25f, 0);
            }
        }
        for (int i = 0; i < 3; i++) { // тріщина в склі
            float[] q = mul(w, place((1.1f - i * 0.75f) * P, (1.9f - i * 1.1f) * P, 0.5f * P, 0, 0.7f + (i == 1 ? 0.9f : 0), 0));
            plain(q, -0.08f, -0.7f, 0, 0.08f, 0.7f, 0.08f, Hide.GLOW + 2);
        }
        // Повітря скінчилося: скло вилетіло, і те, що було всередині, лізе назовні
        if (empty > 0.05f) for (int i = 0; i < 7; i++) {
            float g = i * TAU / 7 + 0.3f, out = smooth(empty) * (0.75f + 0.5f * hash(i, 6, seed));
            float[] q = mul(w, place(sin(g) * 1.8f * P, cos(g) * 1.8f * P, -1 * P, 0, 0, 0));
            q = mul(q, place(0, 0, 0, PI / 2 + cos(g) * 0.35f, 0, 0));
            for (int j = 0; j < 9; j++) {
                float t = j / 9f, r = 1.05f * (1 - t) + 0.22f;
                q = mul(q, place(0, j == 0 ? 0 : 1.9f * out * P, 0, 0.34f * sin(time * 0.13f - j * 0.7f + i * 2) + 0.08f * cos(g), 0.3f * sin(time * 0.11f - j * 0.6f + i) + 0.13f * sin(g), 0));
                plain(q, -r, -0.2f, -r, r, 2 * out, r, j % 3 == 2 ? 5 : j > 6 ? Hide.GLOW : 1);
                if (j % 2 == 1 && j < 8) plain(q, -r * 0.5f, 0.3f, r, r * 0.5f, 1.1f, r + 0.25f, 4);
            }
        }
    }

    private void back(float[] top) {
        // Балон і клапан, з якого йде шланг
        float[] b = mul(top, place(0, 5 * P, -4.4f * P, 0, 0, 0));
        plain(b, -3, -3.5f, -2.6f, 3, 4, 0.5f, Hide.PLATE + 1);
        plain(b, -3.3f, 2, -2.9f, 3.3f, 3, 0.5f, 5);
        plain(b, -3.3f, -2.6f, -2.9f, 3.3f, -1.6f, 0.5f, Hide.PLATE);
        plain(b, -1.3f, -1.2f, -3.8f, 1.3f, 1.4f, -2.4f, Hide.PLATE + 2);
        float[] wheel = mul(b, place(2.2f * P, 4.4f * P, -1 * P, 0, 0, time * (0.02f + 0.5f * blow)));
        plain(wheel, -1.4f, 0, -0.3f, 1.4f, 0.5f, 0.3f, Hide.PLATE + 3);
        plain(wheel, -0.3f, 0, -1.4f, 0.3f, 0.5f, 1.4f, Hide.PLATE + 3);
        System.arraycopy(at(b, 0, 0.1f * P, -3.9f * P), 0, valve, 0, 3);
    }

    private void leg(float[] low, int i, float kneel, float stomp) {
        float s = i == 0 ? 1 : -1, ph = step + (i == 0 ? 0 : PI), swing = sin(ph) * stride, up = Math.max(0, cos(ph)) * stride, raise = i == 1 ? stomp * wind * 7 : 0;
        float[] hip = at(low, s * 3 * P, 0, 0), foot = {s * (3.3f + 0.5f * kneel) * P, (3 + 2.6f * up + raise) * P, hip[2] + (0.4f + 4.4f * swing + 0.5f * raise - (i == 0 ? 6 : 1) * kneel) * P};
        float[] knee = bend(new float[]{hip[1], hip[2]}, new float[]{foot[1], foot[2]}, 5.8f * P, 5.8f * P, 1), k = {(hip[0] + foot[0]) / 2 + s * 0.3f * P, Math.max(2.5f * P, knee[0]), knee[1]};
        box(Skin.THIGH, rod(hip, k, hip, 5.8f * P, 0), 0.2f, 0);
        float[] m = rod(k, foot, k, 5.8f * P, 0);
        box(Skin.SHIN, m, 0.1f, 0);
        for (int j = 0; j < 2; j++) plain(m, -2.9f, -2.2f - j * 2.2f, -2.9f, 2.9f, -1.6f - j * 2.2f, 2.9f, 0); // мотузка довкола литки
        float[] b = place(foot[0], foot[1], foot[2], 0.34f * up + 0.5f * raise / 7 - (i == 0 ? 0.9f : 0) * kneel, 0, s * 0.14f);
        box(Skin.BOOT, b, 0.1f, 0);
        plain(b, -3.3f, -3.1f, -3.8f, 3.3f, -2, 5.8f, 0);
    }

    // ---- Руки ----

    private void arms(float[] top, float kneel, float breath) {
        for (int i = 0; i < 2; i++) {
            float s = i == 0 ? 1 : -1, sway = sin(step + (i == 0 ? PI : 0)) * stride * 2.6f;
            float[] root = at(top, s * 7.6f * P, 8 * P, 0), hand = {root[0] + s * 2.2f * P, root[1] - (15 - 0.4f * breath) * P, root[2] + (3.6f + sway) * P};
            if (i == 1) { // якірна рука
                float spin = time * 0.55f;
                hand = mix(hand, new float[]{root[0] + (sin(spin) * 2 - 2) * P, root[1] + 13.5f * P, root[2] + (cos(spin) * 2 + 1) * P}, when(0) * wind);
                hand = mix(hand, at(top, -4 * P, 7.5f * P, 15 * P), hook != null ? 1 : when(0) * cut);
            } else {
                hand = mix(hand, at(top, 12 * P, 11 * P, 7 * P), when(0) * wind);
                hand = mix(hand, at(top, 3 * P, 6 * P, -7.4f * P), when(3) * wind); // береться за шланг за спиною
                hand = mix(hand, at(top, 7 * P, 4 * P, 13 * P), when(3) * cut);
            }
            hand = mix(hand, at(top, s * 14 * P, (7 + 1.5f * sin(time * 0.8f + i)) * P, 2 * P), when(2) * wind);
            hand = mix(hand, at(top, s * 11 * P, 2 * P, -3 * P), when(2) * cut);
            hand = mix(hand, at(top, s * 8 * P, (20 + sin(time * 0.7f + i)) * P, 5 * P), when(4) * wind);
            hand = mix(hand, at(top, s * 5 * P, -4 * P, 12 * P), when(4) * cut);
            hand = mix(hand, at(top, s * 11 * P, 10 * P, 1 * P), when(1) * wind);
            hand = mix(hand, at(top, s * 5.4f * P, (15.5f + 0.5f * sin(time * 1.1f + i)) * P, 5.4f * P), kneel); // хапається за шолом
            hand = mix(hand, at(top, s * 13 * P, (9 + 6 * sin(time * 0.9f + i * 2)) * P, 5 * P * sin(time * 0.7f + i)), blow);
            float[] mid = mix(root, hand, 0.5f), way = {hand[0] - root[0], hand[1] - root[1], hand[2] - root[2]}, pole = {s * 0.9f, -0.35f, -0.5f};
            float d = (float) Math.sqrt(sq(way[0]) + sq(way[1]) + sq(way[2])), off = (float) Math.sqrt(Math.max(0.0006f, sq(8.2f * P) - sq(d / 2))), dot = (pole[0] * way[0] + pole[1] * way[1] + pole[2] * way[2]) / (d * d + 1e-6f);
            for (int j = 0; j < 3; j++) pole[j] -= way[j] * dot;
            norm(pole);
            float[] elbow = {mid[0] + pole[0] * off, mid[1] + pole[1] * off, mid[2] + pole[2] * off};
            box(Skin.UP, rod(root, elbow, root, 8.2f * P, 0), 0.25f, 0);
            float[] l = rod(elbow, hand, elbow, 8.2f * P, 0);
            box(Skin.LOW, l, 0.1f, 0);
            plain(l, -3.3f, -7.4f, -3.3f, 3.3f, -6, 3.3f, Hide.PLATE + 1);
            float[] palm = mul(l, place(0, -7.6f * P, 0, 0, 0, 0));
            box(Skin.GLOVE, palm, 0.1f, 0);
            float[] tips = mul(palm, place(0, -3.6f * P, 0, 0, 0, 0));
            if (i == 1) {
                fingers(tips, s, 4, 4.5f, 1.9f, 1.15f, 0.62f, 1, 0);
                anchor(tips);
            } else fingers(tips, s, 5, 7.8f, 2.1f, 0.28f + 0.5f * kneel + 0.25f * wind, 0.5f, 4, 0); // ця рукавиця луснула, і пальці там розмокли
        }
    }

    /** Якір: у руці волочиться, в замаху крутиться над головою, в кидку летить на ланцюгу. */
    private void anchor(float[] hand) {
        float[] from = at(hand, 0, -1.5f * P, 0);
        System.arraycopy(from, 0, grip, 0, 3);
        float[] m;
        if (hook != null) {
            float[] way = {from[0] - hook[0], from[1] - hook[1], from[2] - hook[2]};
            norm(way);
            m = frames(new float[][]{{hook[0] + way[0], hook[1] + way[1] + 0.25f, hook[2] + way[2]}, hook})[0];
            m[3] = hook[0];
            m[7] = hook[1];
            m[11] = hook[2];
            float[] ring = at(m, 0, 15 * P, 0);
            chain(from, ring);
        } else {
            float spin = when(0) * wind, a = time * 0.55f, drag = (1 - spin) * (0.5f + 0.35f * stride);
            float[] d = {mix(-0.12f, sin(a), spin), mix(-1, 0.12f, spin), mix(-drag, cos(a), spin)};
            norm(d);
            float len = mix(0.18f, 0.75f, spin);
            float[] ring = {from[0] + d[0] * len, from[1] + d[1] * len, from[2] + d[2] * len};
            // Гаки не провалюються крізь землю: якір лягає дедалі похиліше
            float deep = ring[1] + d[1] * 17 * P;
            if (deep < 0.06f && spin < 0.5f) {
                float y = Math.max(-1, Math.min(0, (0.06f - ring[1]) / (17 * P))), flat = (float) Math.sqrt(1 - y * y), side = (float) Math.sqrt(d[0] * d[0] + d[2] * d[2]) + 1e-5f;
                d = new float[]{d[0] / side * flat, y, d[2] / side * flat};
            }
            m = frames(new float[][]{ring, {ring[0] + d[0], ring[1] + d[1], ring[2] + d[2]}})[0];
            float[] foot = {ring[0] + d[0] * 15 * P, ring[1] + d[1] * 15 * P, ring[2] + d[2] * 15 * P};
            m[3] = foot[0];
            m[7] = foot[1];
            m[11] = foot[2];
            chain(from, ring);
        }
        // Вісь y - від гаків до кільця
        plain(m, -0.9f, 0, -0.9f, 0.9f, 14, 0.9f, 1);
        plain(m, -4.6f, 11, -0.7f, 4.6f, 12.3f, 0.7f, 2);
        plain(m, -5.2f, 10.7f, -1, -4.4f, 12.6f, 1, Hide.PLATE);
        plain(m, 4.4f, 10.7f, -1, 5.2f, 12.6f, 1, Hide.PLATE);
        plain(m, -1.3f, 14, -0.4f, 1.3f, 14.7f, 0.4f, Hide.PLATE + 1);
        plain(m, -1.3f, 16.2f, -0.4f, 1.3f, 16.8f, 0.4f, Hide.PLATE + 1);
        plain(m, -1.5f, 14.4f, -0.4f, -0.9f, 16.5f, 0.4f, Hide.PLATE + 1);
        plain(m, 0.9f, 14.4f, -0.4f, 1.5f, 16.5f, 0.4f, Hide.PLATE + 1);
        for (int i = -1; i <= 1; i += 2) { // два гаки, вигнуті догори
            float[] q = mul(m, place(0, 0.4f * P, 0, 0, i * 0.3f, 0));
            for (int j = 0; j < 4; j++) {
                plain(q, i > 0 ? -0.3f : -2.5f, -1.1f + 0.1f * j, -1 + 0.1f * j, i > 0 ? 2.5f : 0.3f, 1 - 0.1f * j, 1 - 0.1f * j, j == 1 ? Hide.PLATE : 1);
                q = mul(q, place(i * 2.2f * P, 0, 0, 0, i * 0.36f, 0));
            }
            plain(q, i > 0 ? -0.6f : -0.7f, -1, -1.6f, i > 0 ? 0.7f : 0.6f, 1.8f, 1.6f, 2);
            plain(q, -0.3f, 1.6f, -0.6f, 0.3f, 3, 0.6f, 4);
        }
        slime(m, 3);
    }

    /** Водорості на якорі. */
    private void slime(float[] m, int n) {
        for (int i = 0; i < n; i++) {
            float[] a = at(m, (i - 1) * 2.4f * P, (2 + i * 4) * P, 0);
            float l = Math.min(7, a[1] / P - 0.5f);
            if (l < 1.5f) continue;
            float[] q = place(a[0], a[1], a[2], 0.2f * sin(time * 0.08f + i * 2), 0.16f * sin(time * 0.07f + i), i);
            for (int j = 0; j * 1.7f < l; j++) {
                plain(q, -0.7f + 0.08f * j, -1.8f, -0.2f, 0.7f - 0.08f * j, 0, 0.2f, j % 2 == 0 ? 5 : 3);
                q = mul(q, place(0, -1.7f * P, 0, 0.16f * sin(time * 0.1f - j + i), 0.2f * sin(time * 0.08f - j * 0.8f + i), 0));
            }
        }
    }

    private void chain(float[] a, float[] b) {
        float len = (float) Math.sqrt(sq(a[0] - b[0]) + sq(a[1] - b[1]) + sq(a[2] - b[2]));
        int n = Math.min(60, Math.max(1, Math.round(len / (2.1f * P))));
        float[] m = frames(new float[][]{b, a})[0];
        for (int i = 0; i < n; i++) {
            float t = (i + 0.5f) / n, sag = (float) Math.min(0.5, len * 0.05) * 4 * t * (1 - t);
            float[] q = m.clone();
            for (int j = 0; j < 3; j++) q[j * 4 + 3] = mix(a[j], b[j], t);
            q[7] = Math.max(0.05f, q[7] - sag);
            boolean flat = i % 2 == 0;
            plain(q, flat ? -0.9f : -0.3f, -1.4f, flat ? -0.3f : -0.9f, flat ? 0.9f : 0.3f, 1.4f, flat ? 0.3f : 0.9f, i % 3 == 0 ? Hide.PLATE : 1);
        }
    }

    /** Черепашки, водорості, вода з рукавів. */
    private void dress(float[] top, float[] low, float[] yoke) {
        for (int i = 0; i < 26; i++) {
            boolean up = i % 3 != 0;
            int side = (int) (hash(i, 4, 7) * 4);
            float a = hash(i, 5, 7) * 2 - 1, y = up ? 1 + 8 * hash(i, 6, 7) : -4 + 5 * hash(i, 6, 7), x = side == 0 ? 6 : side == 1 ? -6 : a * 5, z = side == 2 ? 4 : side == 3 ? -4 : a * 3.4f, r = 0.5f + 0.8f * hash(i, 8, 7);
            float[] q = mul(up ? top : mul(low, place(0, 3 * P, 0, 0, 0, 0)), place(x * P, y * P, z * P, side == 2 ? PI / 2 : side == 3 ? -PI / 2 : 0, side == 0 ? -PI / 2 : side == 1 ? PI / 2 : 0, 0));
            plain(q, -r, 0, -r, r, r * 0.8f, r, 4);
            plain(q, -r * 0.65f, r * 0.7f, -r * 0.65f, r * 0.65f, r * 1.4f, r * 0.65f, 4);
            plain(q, -r * 0.3f, r * 1.3f, -r * 0.3f, r * 0.3f, r * 1.45f, r * 0.3f, 0);
        }
        for (int i = 0; i < 9; i++) { // водорості з коміра й плечей
            float a = i * TAU / 9 + 0.35f;
            if (cos(a) > 0.8f) continue;
            float[] q = mul(yoke, place(sin(a) * 7 * P, 0.2f * P, cos(a) * 5.1f * P, 0, 0, a));
            float w = 0.1f * sin(time * 0.06f + i * 1.7f) + 0.35f * stride * sin(step + i) + 0.8f * blow * sin(time * 0.6f + i), k = 0.7f + 0.5f * hash(i, 3, seed);
            int n = i;
            soft(Skin.WEED, 1, 5, 0, THIN, y -> {
                float t = clamp(-y / 12);
                float[] m = mul(q, place(0.9f * P * sin(time * 0.07f - t * 4 + n) * t, 0, 0.3f * P, -0.06f - 0.3f * t * Math.abs(w), w * t, 0));
                for (int j = 0; j < 12; j += 4) m[j + 1] *= k;
                return m;
            });
        }
        for (int i = 0; i < many(12); i++) { // з нього весь час тече
            float t = wrap(time * 0.035f + hash(i, 1, seed)), g = hash(i, 2, seed) * TAU, r = 5 + 2 * hash(i, 9, seed), y = 18 * hash(i, 3, seed) + 3;
            drop(sin(g) * r * P, Math.max(0.3f, y * (1 - t * t)) * P, cos(g) * r * 0.8f * P, 0, 0.12f * t, 0, 0.75f * big() * sin(t * PI), i % 4 == 0);
        }
        if (gasp > 0.1f || empty > 0.1f) for (int i = 0; i < many(10); i++) { // зелене витікає з віконця
            float t = wrap(time * 0.045f + hash(i, 11, seed));
            drop(port[0] + (hash(i, 12, seed) - 0.5f) * 0.3f, Math.max(0.02f, port[1] - 0.2f - t * t * port[1]), port[2] + 0.06f + 0.1f * t, 0, 0.16f * t, 0, 1.1f * big() * Math.max(gasp, empty) * sin(t * PI), true);
        }
    }

    // ---- Шланг ----

    /** Ребристий шланг між двома точками гладкої лінії; row - чергування ребер, щоб сусідні шматки сходились. */
    void tube(Cast cast, float[][] line, float fat, int row) {
        c = cast;
        float[][] f = frames(line);
        for (int j = 0; j + 1 < line.length; j++) {
            float len = (float) Math.sqrt(sq(line[j][0] - line[j + 1][0]) + sq(line[j][1] - line[j + 1][1]) + sq(line[j][2] - line[j + 1][2])) / P;
            boolean rib = (row + j) % 2 == 0;
            float r = (rib ? 1.9f : 1.5f) * fat;
            float[] m = blend(f[j], f[j + 1], 0.5f);
            for (int k = 0; k < 3; k++) m[k * 4 + 3] = (line[j][k] + line[j + 1][k]) / 2;
            plain(m, -r, -len / 2 - 0.15f, -r, r, len / 2 + 0.15f, r, rib ? (row + j) % 14 == 0 ? Hide.PLATE + 1 : 2 : (row + j) % 10 == 1 ? 5 : 1);
        }
    }
}
