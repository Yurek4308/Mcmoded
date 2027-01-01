package ua.shadowself.client;

/**
 * Дві голови: двоє, зшитих докупи. Посередині грудей шов, і коли вони лютують, він розходиться зубами. Ліва голова довгаста, з іклами й зашитим оком,
 * права вишкірена від вуха до вуха. Чиста математика.
 */
final class Ettin extends Brush {
    static final float BIG = 1.72f;

    static final class Skin extends Hide {
        private static final Sheet SHEET = new Sheet();
        static final Box CHEST = SHEET.box(-9, 0, -5, 18, 12, 10), BELLY = SHEET.box(-7.5f, -6, -5, 15, 7, 11), HUMP = SHEET.box(-6, 0, -4, 12, 5, 7);
        static final Box LONG = SHEET.box(-3.5f, 0, -4, 7, 10, 8), WIDE = SHEET.box(-4, 0, -4, 8, 8, 8), CHIN = SHEET.box(-3, -3, -4, 6, 3, 7), NECK = SHEET.box(-2.5f, -1, -2.5f, 5, 6, 5);
        static final Box UP = SHEET.box(-3, -9, -3, 6, 10, 6), LOW = SHEET.box(-3.5f, -9, -3.5f, 7, 10, 7), PALM = SHEET.box(-2, -4, -3, 4, 4, 6);
        static final Box THIGH = SHEET.box(-3.5f, -6, -3.5f, 7, 7, 7), SHIN = SHEET.box(-3, -6, -3, 6, 7, 6), FOOT = SHEET.box(-3.5f, -2, -3, 7, 3, 9), RAG = SHEET.box(-7, -9, 0, 14, 9, 1), PLAIN = SHEET.box(-4, -4, -4, 8, 8, 8);

        Skin() {
            super(ETTIN);
            grain(PLAIN);
            flow(0);
        }

        private int skin(int f, int u, int v, float x, float y, float z, float up) {
            float vein = Math.abs(sin(x * 0.55f + 1.6f * sin(y * 0.4f + z * 0.3f)) + 0.6f * sin(y * 0.7f - z * 0.5f));
            if (vein < 0.07f && hash(u, v, f) > 0.3f) return PLATE;
            return Math.max(1, Math.min(5, Math.round(2.6f + 1.5f * up + 1.3f * (hash(u, v, f + 3) - 0.5f) + 0.7f * sin(y * 0.8f + x * 0.4f + f))));
        }

        private int seam(float x, float y, int v) {
            return Math.abs(x) < 0.55f ? 0 : Math.abs(x) < 2.1f && v % 3 == 1 ? 0 : -2;
        }

        @Override
        void flow(float time) {
            this.time = time;
            paint(CHEST, (f, u, v, x, y, z) -> {
                int s = f == FRONT || f == BACK ? seam(x, y, v) : -2;
                // Ліва половина тіла темніша: це була інша людина
                return s != -2 ? s : Math.max(0, skin(f, u, v, x, y, z, f == TOP ? 0.5f : 0.1f) - (x > 0 ? 1 : 0));
            });
            paint(BELLY, (f, u, v, x, y, z) -> {
                int s = f == FRONT ? seam(x, y, v) : -2;
                return s != -2 ? s : v > 5 ? PLATE + 1 : Math.max(0, skin(f, u, v, x, y, z, 0) - (x > 0 ? 1 : 0));
            });
            paint(HUMP, (f, u, v, x, y, z) -> Math.abs(x) < 0.6f ? PLATE + 2 : skin(f, u, v, x, y, z, 0.2f));
            paint(NECK, (f, u, v, x, y, z) -> v % 2 == 0 ? 1 : skin(f, u, v, x, y, z, -0.3f));
            // Довгаста: глибокі западини, одне око зашите, на чолі зморшки
            paint(LONG, (f, u, v, x, y, z) -> {
                if (f != FRONT) return f == TOP ? 2 : Math.max(1, skin(f, u, v, x, y, z, 0) - 1);
                if (x < -0.4f && y > 5 && y < 7) return y < 6 || Math.abs(x + 1.8f) < 0.6f ? 0 : 1; // шов замість ока
                if (sq(x - 1.9f) + sq(y - 6) < 2.6f) return 0;
                if (y > 7.6f && v % 2 == 0) return 1;
                return y < 1.2f ? PLATE : Math.max(1, skin(f, u, v, x, y, z, 0.2f) - 1);
            });
            // Вишкірена: рот від вуха до вуха намальовано лише як щілину, зуби окремо
            paint(WIDE, (f, u, v, x, y, z) -> {
                if (f == FRONT) {
                    if (sq(x - 2) + sq(y - 5.2f) < 1.9f || sq(x + 2) + sq(y - 5.4f) < 3.2f) return 0;
                    if (y < 3.2f && y > 0.6f) return y > 2.6f || y < 1 ? PLATE : 0;
                    return skin(f, u, v, x, y, z, 0.4f);
                }
                if (f < TOP && z > 0.4f && y < 2.8f && y > 1) return 0; // усмішка заходить на щоки
                return skin(f, u, v, x, y, z, f == TOP ? 0.3f : 0.1f);
            });
            paint(CHIN, (f, u, v, x, y, z) -> f == TOP ? PLATE : Math.max(1, skin(f, u, v, x, y, z, 0) - 1));
            paint(UP, (f, u, v, x, y, z) -> skin(f, u, v, x, y, z, 0.2f));
            paint(LOW, (f, u, v, x, y, z) -> v == 7 || v == 9 ? PLATE + 1 : skin(f, u, v, x, y, z, 0.1f));
            paint(PALM, (f, u, v, x, y, z) -> skin(f, u, v, x, y, z, -0.2f));
            paint(THIGH, (f, u, v, x, y, z) -> v < 4 ? PLATE + 1 : skin(f, u, v, x, y, z, -0.2f));
            paint(SHIN, (f, u, v, x, y, z) -> v % 3 == 0 ? PLATE + 1 : skin(f, u, v, x, y, z, -0.3f));
            paint(FOOT, (f, u, v, x, y, z) -> f == FRONT || z > 4 ? u % 2 == 0 ? PLATE + 2 : 1 : skin(f, u, v, x, y, z, -0.4f));
            paint(RAG, (f, u, v, x, y, z) -> f == TOP || f == BOTTOM || f < TOP ? -1 : y < -8 + 3.5f * hash(u / 2, f, 9) ? -1 : hash(u, v, 12) > 0.82f ? 1 : v == 1 ? PLATE + 2 : PLATE + 1);
        }
    }

    float step, stride, yaw, pitch, wind, cut, bicker, agree, left, right;
    int kind, seed;
    /** Говорить: наскільки відкрито рот кожної. */
    final float[] say = new float[2];
    final float[][] mouths = new float[2][3], eyes = {new float[3], new float[3], new float[3]};

    Ettin(float time) {
        super(Hide.FUR[Hide.ETTIN], Hide.LIGHT[Hide.ETTIN], Hide.STEEL[Hide.ETTIN], Skin.PLAIN);
        this.time = time;
    }

    private float when(int k) {
        return kind == k ? 1 : 0;
    }

    void draw(Cast cast, Drops drip) {
        c = cast;
        drops = drip;
        float breath = sin(time * 0.055f + seed), club = when(0), sweep = when(1), rock = when(2), scoop = when(3), clap = when(4), stamp = when(5), butt = when(6);
        float hips = (12 - 1.2f * stride + 0.9f * Math.abs(cos(step)) * stride - 2 * stamp * cut - 2.4f * butt * Math.max(wind, cut)) * P;
        float lean = 0.24f + 0.1f * stride - 0.3f * wind * (club + clap + rock + stamp) + 0.42f * cut * (club + clap + rock) + 0.75f * butt * cut + 0.3f * butt * wind + 0.3f * scoop * cut;
        float twist = -0.8f * sweep * wind + 0.9f * sweep * cut + 0.5f * (rock + scoop) * wind - 0.5f * (rock + scoop) * cut + 0.25f * bicker * sin(time * 0.42f);
        float tip = 0.09f * sin(step) * stride + 0.12f * bicker * sin(time * 0.42f) + 0.07f * (right - left);
        float[] low = place(0, hips, 0, lean * 0.3f, tip * 0.5f, twist * 0.35f), top = mul(low, place(0, 5 * P, 0, lean * 0.7f, -tip, twist * 0.65f));
        box(Skin.BELLY, mul(low, place(0, 5 * P, 0.3f * P, 0, 0, 0)), 0.3f + 0.3f * breath, 0);
        box(Skin.CHEST, top, 0.15f * breath, 0);
        box(Skin.HUMP, mul(top, place(0, 10 * P, -2.6f * P, 0.2f, 0, 0)), 0, 0);
        for (int i = 0; i < 6; i++) plain(mul(top, place(0, (1 + i * 2.5f) * P, -5.2f * P, 0.2f, 0, 0)), -0.7f, -0.6f, -1, 0.7f, 0.6f, 0.4f, Hide.PLATE + 2); // хребет на двох
        seam(top);
        rags(low);
        for (int i = 0; i < 2; i++) leg(low, i, stamp);
        heads(top, butt);
        arms(top, breath, club, sweep, rock, scoop, clap, stamp, butt);
    }

    /** Шов на грудях: у люті розходиться, і в ньому зуби. */
    private void seam(float[] top) {
        float gape = clamp(agree + 0.7f * wind + 0.5f * bicker) * (0.85f + 0.15f * sin(time * 0.5f));
        float[] m = mul(top, place(0, 5 * P, 5.05f * P, 0, 0, 0));
        if (gape > 0.06f) {
            for (int i = 0; i < 5; i++) {
                float w = 2.5f * gape * (1 - 0.16f * sq(i - 2));
                plain(m, -w, -5 + i * 2, -0.3f, w, -3 + i * 2, 0.05f, 0);
                plain(m, -w - 0.4f, -5 + i * 2, -0.3f, -w, -3 + i * 2, 0.16f, Hide.PLATE);
                plain(m, w, -5 + i * 2, -0.3f, w + 0.4f, -3 + i * 2, 0.16f, Hide.PLATE);
            }
            for (int s = -1; s <= 1; s += 2) teeth(mul(m, place(s * 2.3f * gape * P, 0, 0.1f * P, 0, s * PI / 2, 0)), -4, 4, 0, 0, 7, 2.2f * gape, false, Hide.PLATE + 3, 5 + s);
        }
        for (int i = 0; i < 4; i++) { // грубі стібки
            float w = 2.2f + 1.9f * gape;
            plain(mul(m, place(0, (-4 + i * 2.8f) * P, 0.3f * P, 0, 0.14f * (i % 2 * 2 - 1), 0)), -w, -0.25f, -0.2f, w, 0.25f, 0.25f, 1);
        }
    }

    private void rags(float[] low) {
        for (int i = 0; i < 2; i++) {
            float back = i == 0 ? 0 : PI, sway = 0.05f * sin(time * 0.05f + i) + 0.35f * stride * (i == 0 ? Math.abs(sin(step)) : -0.3f + Math.abs(sin(step)));
            soft(Skin.RAG, 1, 3, 0, THIN, y -> mul(low, mul(place(0, 0, 0, 0, 0, back), place(0, 0, 5.4f * P, -Math.abs(sway) * clamp(-y / 9), 0.03f * sin(time * 0.07f + y), 0))));
        }
        for (int i = 0; i < 5; i++) { // на поясі черепи тих, хто не розсудив
            float a = (i - 2) * 0.62f;
            float[] q = mul(low, place(sin(a) * 7.6f * P, 0.2f * P, cos(a) * 6 * P, 0.15f * sin(time * 0.06f + i) + 0.3f * stride * sin(step + i), 0, a));
            plain(q, -1.3f, -3, -1, 1.3f, -0.6f, 1.1f, Hide.PLATE + 2);
            plain(q, -0.9f, -3.8f, -0.6f, 0.9f, -3, 0.9f, Hide.PLATE + 2);
            for (int s = -1; s <= 1; s += 2) plain(q, s * 0.6f - 0.35f, -2.2f, 0.9f, s * 0.6f + 0.35f, -1.4f, 1.2f, 0);
        }
    }

    private void leg(float[] low, int i, float stamp) {
        float s = i == 0 ? 1 : -1, ph = step + (i == 0 ? 0 : PI), swing = sin(ph) * stride, up = Math.max(0, cos(ph)) * stride + (i == (int) (time / 11) % 2 ? 2.2f * stamp * wind : 0);
        float[] hip = at(low, s * 4.4f * P, 0, 0), foot = {s * 5 * P, (2 + 2.4f * up) * P, hip[2] + (0.5f + 4.6f * swing) * P};
        float[] knee = bend(new float[]{hip[1], hip[2]}, new float[]{foot[1], foot[2]}, 5.8f * P, 5.8f * P, 1), k = {(hip[0] + foot[0]) / 2 + s * 0.6f * P, knee[0], knee[1]};
        box(Skin.THIGH, rod(hip, k, hip, 5.8f * P, 0), 0.3f, 0);
        box(Skin.SHIN, rod(k, foot, k, 5.8f * P, 0), 0.1f, 0);
        box(Skin.FOOT, place(foot[0], foot[1], foot[2], 0.34f * up, 0, s * 0.2f), 0, 0);
    }

    // ---- Голови ----

    private void heads(float[] top, float butt) {
        float beat = time / 15, turn = beat - (float) Math.floor(beat), hit = (float) Math.pow(sin(turn * PI), 4) * bicker;
        int who = (int) Math.floor(beat) % 2;
        for (int i = 0; i < 2; i++) {
            float s = i == 0 ? 1 : -1, lump = i == who ? hit : 0, struck = i != who ? hit : 0, droop = i == 0 ? left : right, look = s * -0.16f * (1 - agree) - s * 0.95f * bicker, bob = 0.05f * sin(time * 0.05f + i * 2 + seed);
            float[] n = mul(top, place(s * 5 * P, 11 * P, 0.8f * P, 0.34f + 0.3f * droop + 0.5f * butt * cut, -s * 0.24f + bob + s * (0.5f * lump - 0.36f * struck), 0));
            box(Skin.NECK, n, 0, 0);
            float[] h = mul(n, place(0, 4.4f * P, 0.3f * P, -0.42f + pitch + 0.5f * droop - 0.3f * butt * cut + 0.16f * wind - 0.3f * struck, s * 0.2f + bob * 1.6f + s * 0.5f * lump, yaw * (1 - bicker) + look + 0.06f * sin(time * 0.3f) * say[i]));
            float open = Math.max(say[i] * (0.35f + 0.5f * Math.abs(sin(time * 0.45f + i))), Math.max(0.9f * Math.max(wind, cut), bicker * (0.4f + 0.6f * Math.abs(sin(time * 0.5f + i * 2)))));
            if (i == 0) grim(h, open);
            else grin(h, open);
        }
    }

    /** Ліва: довге лице, ікла знизу, борода з вірьовок. */
    private void grim(float[] h, float open) {
        box(Skin.LONG, h, 0, 0);
        plain(h, -3.9f, 7, 3, 3.9f, 8.4f, 5, 1);
        plain(h, -1, 2.6f, 3.6f, 1, 6, 5.8f, 2);
        plain(h, -1.3f, 2, 3.6f, 1.3f, 3.2f, 6.2f, 3);
        float[] eye = at(h, 1.9f * P, 6 * P, 4.3f * P);
        System.arraycopy(eye, 0, eyes[0], 0, 3);
        plain(h, 1.3f, 5.5f, 3.6f, 2.5f, 6.5f, 4.25f, Hide.GLOW + 1);
        plain(h, 1.7f, 5.5f, 4.1f, 2.1f, 6.5f, 4.4f, 0);
        for (int i = 0; i < 3; i++) plain(mul(h, place((-3 + i * 1.1f) * P, 6 * P, 4.1f * P, 0, 0.3f * (i - 1), 0)), -0.15f, -1, -0.1f, 0.15f, 1, 0.25f, Hide.PLATE + 1);
        float[] j = mul(h, place(0, 1 * P, 0, 0.1f + 0.5f * open, 0, 0));
        box(Skin.CHIN, j, 0.2f, 0);
        for (int s = -1; s <= 1; s += 2) { // ікла до самих очей
            float[] t = mul(j, place(s * 2.4f * P, -0.3f * P, 3.1f * P, 0.16f, s * 0.2f, 0));
            plain(t, -0.6f, 0, -0.6f, 0.6f, 2.4f, 0.6f, Hide.PLATE + 2);
            plain(t, -0.4f, 2.2f, -0.4f, 0.4f, 4.2f, 0.4f, Hide.PLATE + 3);
        }
        teeth(j, -1.8f, 1.8f, 0, 2.7f, 4, 1.2f, false, Hide.PLATE + 2, 3);
        teeth(h, -2.6f, 2.6f, 0.2f, 3.5f, 5, 1.1f, true, Hide.PLATE + 2, 8);
        for (int i = 0; i < 7; i++) {
            float[] q = mul(j, place((i - 3) * 0.95f * P, -2.8f * P, (2.4f - 0.2f * sq(i - 3)) * P, 0.1f * sin(time * 0.06f + i), 0.06f * (i - 3), 0));
            float l = 4.4f - 0.25f * sq(i - 3) + 1.4f * hash(i, 2, 5);
            plain(q, -0.35f, -l, -0.35f, 0.35f, 0.4f, 0.35f, i % 2 == 0 ? 1 : 0);
            plain(q, -0.55f, -l * 0.8f, -0.55f, 0.55f, -l * 0.8f + 0.6f, 0.55f, Hide.PLATE + 1);
        }
        for (int s = -1; s <= 1; s += 2) plain(mul(h, place(s * 3.5f * P, 5 * P, -0.5f * P, 0, s * 0.35f, 0)), -0.5f, -1.4f, -1, 0.5f, 1.8f, 1, 2);
        System.arraycopy(at(h, 0, 0.2f * P, 5 * P), 0, mouths[0], 0, 3);
    }

    /** Права: усмішка від вуха до вуха, очі різні, волосся тонке й мокре. */
    private void grin(float[] h, float open) {
        box(Skin.WIDE, h, 0, 0);
        float[] j = mul(h, place(0, 0.8f * P, -2.6f * P, 0.06f + 0.42f * open, 0, 0));
        plain(j, -4.2f, -2.4f, 0, 4.2f, -0.2f, 6.9f, 3);
        plain(j, -3.7f, -0.3f, 1, 3.7f, 0, 6.5f, Hide.PLATE);
        teeth(j, -3.8f, 3.8f, -0.1f, 6.4f, 9, 1.5f, false, Hide.PLATE + 3, 21);
        teeth(h, -3.8f, 3.8f, 2.9f, 3.9f, 9, 1.6f, true, Hide.PLATE + 3, 31);
        for (int s = -1; s <= 1; s += 2) teeth(mul(h, place(s * 3.9f * P, 2.6f * P, 2 * P, 0, 0, s * PI / 2)), -1.6f, 1.6f, 0, 0, 4, 1.2f, true, Hide.PLATE + 2, 40 + s);
        for (int i = 0; i < 2; i++) { // очі вилазять, зіниці крихітні, і дивляться врізнобіч
            float s = i == 0 ? 1 : -1, r = i == 0 ? 0.9f : 1.35f;
            float[] e = mul(h, place(s * 2 * P, (i == 0 ? 5.2f : 5.4f) * P, 3.9f * P, 0.25f * sin(time * 0.07f + i * 3), 0, 0.3f * sin(time * 0.05f + i * 2) * (1 - wind)));
            plain(e, -r, -r, -0.6f, r, r, 0.5f, Hide.GLOW + 2);
            plain(e, -0.3f, -0.3f, 0.4f, 0.3f, 0.3f, 0.75f, 0);
            System.arraycopy(at(e, 0, 0, 0.6f * P), 0, eyes[1 + i], 0, 3);
        }
        for (int i = 0; i < 9; i++) {
            float a = (i - 4) * 0.5f, l = 5 + 4 * hash(i, 3, 6);
            float[] q = mul(h, place(sin(a) * 4.2f * P, 7.4f * P, (-cos(a) * 4.1f + 0.6f) * P, -0.1f + 0.07f * sin(time * 0.06f + i) + 0.2f * stride * sin(step), 0.1f * a, 0));
            plain(q, -0.55f, -l, -0.2f, 0.55f, 0.6f, 0.2f, i % 3 == 0 ? 1 : 0);
        }
        if (open > 0.15f) { // язик до грудей
            float[] q = mul(j, place(0.6f * P, -0.1f * P, 5.6f * P, 0.5f, 0.1f * sin(time * 0.2f), 0));
            for (int i = 0; i < 4; i++) {
                plain(q, -0.9f + 0.1f * i, -0.3f, 0, 0.9f - 0.1f * i, 0.2f, 2.2f, Hide.PLATE);
                q = mul(q, place(0, 0, 2 * P, 0.42f + 0.16f * sin(time * 0.21f - i), 0.1f * sin(time * 0.17f - i), 0));
            }
        }
        System.arraycopy(at(h, 0, 1.6f * P, 5.2f * P), 0, mouths[1], 0, 3);
    }

    // ---- Руки ----

    private void arms(float[] top, float breath, float club, float sweep, float rock, float scoop, float clap, float stamp, float butt) {
        float beat = time / 15, turn = beat - (float) Math.floor(beat), hit = (float) Math.pow(sin(turn * PI), 3) * bicker;
        int who = (int) Math.floor(beat) % 2;
        for (int i = 0; i < 2; i++) {
            float s = i == 0 ? 1 : -1, sway = sin(step + (i == 0 ? PI : 0)) * stride * 3, droop = i == 0 ? left : right;
            float[] root = at(top, s * 10.6f * P, 9.4f * P, 0), hand = {root[0] + s * 2.6f * P, root[1] - (15.4f - 0.4f * breath) * P, root[2] + (4.5f + sway) * P};
            if (i == 0) {
                hand = mix(hand, at(top, 9 * P, 23 * P, -5 * P), club * wind);
                hand = mix(hand, at(top, 4 * P, 0, 16 * P), club * cut);
                hand = mix(hand, at(top, 20 * P, 8 * P, -7 * P), sweep * wind);
                hand = mix(hand, at(top, -6 * P, 5 * P, 15 * P), sweep * cut);
            } else {
                hand = mix(hand, at(top, -11 * P, 22 * P, -6 * P), rock * wind);
                hand = mix(hand, at(top, -5 * P, 9 * P, 17 * P), rock * cut);
                hand = mix(hand, at(top, -15 * P, -5 * P, 4 * P), scoop * wind);
                hand = mix(hand, at(top, -3 * P, 20 * P, 14 * P), scoop * cut);
            }
            hand = mix(hand, at(top, s * 21 * P, 10 * P, 4 * P), clap * wind);
            hand = mix(hand, at(top, s * 2.4f * P, 8 * P, 16 * P), clap * cut);
            hand = mix(hand, at(top, s * 17 * P, 12 * P, 0), stamp * Math.max(wind, cut));
            hand = mix(hand, at(top, s * 12 * P, 3 * P, -10 * P), butt * Math.max(wind, cut));
            hand = mix(hand, at(top, (i == who ? s * mix(13, -3.5f, hit) : s * 6) * P, (i == who ? 17 : 14) * P, (i == who ? 7 : 6) * P), bicker); // кожна лупцює сусідню голову своєю рукою
            hand = mix(hand, new float[]{root[0] + s * 0.6f * P, root[1] - 17.2f * P, root[2] - 1 * P}, droop * (1 - bicker));
            float[] el = elbow(root, hand, 9.2f * P, s * 0.9f, -0.3f, -0.55f);
            box(Skin.UP, rod(root, el, root, 9.2f * P, 0), 0.3f, 0);
            float[] l = rod(el, hand, el, 9.2f * P, 0);
            box(Skin.LOW, l, 0.1f, 0);
            float[] palm = mul(l, place(0, -8.6f * P, 0, 0, 0, 0));
            box(Skin.PALM, palm, 0, 0);
            float[] tips = mul(palm, place(0, -3.6f * P, 0, 0, 0, 0));
            if (i == 0) {
                fingers(tips, s, 4, 4, 2.2f, 1.2f * (1 - 0.6f * droop), 0.75f, 2, 1);
                cudgel(palm, s);
            } else fingers(tips, s, 4, 7.5f, 2.4f, 0.35f + 0.6f * rock * wind - 0.2f * scoop, 0.7f, 3, 0);
        }
    }

    /** Довбня: пів дерева, обмотане ланцюгом, у ній застрягли чужі мечі. */
    private void cudgel(float[] palm, float s) {
        float[] m = mul(palm, place(0, -2.6f * P, 1 * P, -1.25f - 0.35f * wind * (when(0) + when(1)), 0, 0));
        plain(m, -0.9f, -4, -0.9f, 0.9f, 5, 0.9f, Hide.PLATE + 1);
        plain(m, -1.7f, 4.6f, -1.7f, 1.7f, 10, 1.7f, 1);
        plain(m, -2.4f, 9.6f, -2.4f, 2.4f, 17, 2.4f, 2);
        plain(m, -2, 16.8f, -2, 2, 18, 2, 1);
        for (int i = 0; i < 3; i++) plain(m, -2.7f, 10.4f + i * 2.3f, -2.7f, 2.7f, 11.2f + i * 2.3f, 2.7f, 0);
        for (int i = 0; i < 9; i++) {
            float a = i * 2.4f, y = 10.5f + i * 0.72f;
            float[] q = mul(m, place(sin(a) * 2.2f * P, y * P, cos(a) * 2.2f * P, 0, 0, a));
            q = mul(q, place(0, 0, 0, PI / 2 - 0.2f, 0, 0));
            float l = i % 4 == 0 ? 4.6f : 2.2f;
            plain(q, -0.35f, 0, -0.35f, 0.35f, l, 0.35f, i % 4 == 0 ? Hide.PLATE + 3 : Hide.PLATE + 2);
            if (i % 4 == 0) plain(q, -1.1f, 1.6f, -0.3f, 1.1f, 2.1f, 0.3f, Hide.PLATE + 1);
        }
    }
}
