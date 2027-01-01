package ua.shadowself.client;

/**
 * Кузня на ногах: закіптюжене горно на залізних лапах. Паща з ґратками, а зсередини за прути тримаються чиїсь обгорілі пальці. Ковадло стирчить, мов язик,
 * на спині дихають міхи, димар перекошений. Чиста математика.
 */
final class Hearth extends Brush {
    static final float BIG = 1.4f;

    static final class Skin extends Hide {
        private static final Sheet SHEET = new Sheet();
        static final Box OVEN = SHEET.box(-8, 0, -7, 16, 14, 14), CROWN = SHEET.box(-7, 0, -6, 14, 3, 12), PIPE = SHEET.box(-2, 0, -2, 4, 8, 4), FIRE = SHEET.box(-6, 0, -4, 12, 9, 8);
        static final Box ARM = SHEET.box(-1.5f, -9, -1.5f, 3, 10, 3), FIST = SHEET.box(-2, -3, -2, 4, 4, 4), LEG = SHEET.box(-1.5f, -8, -1.5f, 3, 9, 3), PAW = SHEET.box(-2, -2, -2.5f, 4, 3, 6), BAG = SHEET.box(-5, -4, 0, 10, 8, 5), PLAIN = SHEET.box(-4, -4, -4, 8, 8, 8);

        Skin() {
            super(HEARTH);
            grain(PLAIN);
            flow(0);
        }

        /** Скільки жару: нуль - залили водою. */
        float heat = 1;

        private int brick(int f, int u, int v, float up) {
            int row = v / 3;
            if (v % 3 == 2 || (u + row * 2) % 5 == 4) return hash(u, v, f) < 0.12f * heat && f != TOP ? GLOW : 0; // жар проступає між цеглинами
            float soot = hash((u + row * 2) / 5, row, f + 9);
            return Math.max(0, Math.min(5, Math.round(1.7f + 1.5f * soot + up + 0.7f * (hash(u, v, f + 3) - 0.5f))));
        }

        @Override
        void flow(float time) {
            this.time = time;
            paint(OVEN, (f, u, v, x, y, z) -> {
                if (f == FRONT) {
                    float arch = y < 5.5f ? Math.abs(x) / 5.6f : (float) Math.sqrt(sq(x / 5.6f) + sq((y - 5.5f) / 3.9f));
                    if (y > 1 && arch < 1) return -1;
                    if (y > 1 && arch < 1.22f) return v % 2 == 0 ? PLATE : PLATE + 1;
                }
                return f == BOTTOM ? 0 : brick(f, u, v, f == BACK ? -0.6f : 0);
            });
            paint(CROWN, (f, u, v, x, y, z) -> f == TOP ? hash(u, v, 5) > 0.6f ? 1 : 2 : v == 1 && u % 3 == 1 ? PLATE + 2 : PLATE);
            paint(PIPE, (f, u, v, x, y, z) -> f == TOP ? 0 : v % 4 == 0 ? PLATE + 1 : hash(u, v, f) > 0.8f ? 2 : PLATE);
            paint(FIRE, (f, u, v, x, y, z) -> {
                if (f == FRONT) return -1;
                float q = sin(x * 0.7f + time * 0.17f + 1.5f * sin(y * 0.6f - time * 0.3f)) + sin(y * 0.9f - time * 0.36f + z) - y * 0.16f + 0.9f;
                return heat < 0.3f ? hash(u, v, 3) > 0.85f ? 2 : 0 : q > 1.1f ? GLOW + 2 : q > 0.2f ? GLOW + 1 : q > -0.7f ? GLOW : 0;
            });
            paint(ARM, (f, u, v, x, y, z) -> v % 5 == 0 ? PLATE + 2 : hash(u, v, f) > 0.84f ? 4 : u == 1 ? PLATE + 1 : PLATE);
            paint(FIST, (f, u, v, x, y, z) -> hash(u, v, f) > 0.8f ? 4 : PLATE + (v == 0 ? 2 : 0));
            paint(LEG, (f, u, v, x, y, z) -> v == 0 || v == 8 ? PLATE + 2 : hash(u, v, f) > 0.8f ? 4 : u == 1 ? PLATE + 1 : PLATE);
            paint(PAW, (f, u, v, x, y, z) -> v == 0 || f == TOP ? PLATE + 1 : 0);
            paint(BAG, (f, u, v, x, y, z) -> f == BACK || f == FRONT ? u == 0 || u == 9 || v == 0 || v == 7 ? PLATE + 2 : 4 : (f < TOP ? u : v) % 2 == 0 ? 2 : 4); // складки шкіри
        }
    }

    float step, stride, yaw, pitch, wind, cut, work, cold, full, clang;
    int kind, weapon, seed;
    final float[] maw = new float[3], tip = new float[3], block = new float[3];
    final float[][] eyes = new float[2][3];
    float heat = 1;

    Hearth(float time) {
        super(Hide.FUR[Hide.HEARTH], Hide.LIGHT[Hide.HEARTH], Hide.STEEL[Hide.HEARTH], Skin.PLAIN);
        this.time = time;
    }

    private float when(int k) {
        return kind == k ? 1 : 0;
    }

    void draw(Cast cast, Drops drip) {
        c = cast;
        drops = drip;
        heat = 1 - cold;
        float breath = sin(time * 0.09f + seed), blast = when(5), coal = when(4), maul = when(3), spin = when(2), thrust = when(1), slash = when(0);
        float hips = (11.4f - 1 * stride + 0.8f * Math.abs(sin(step * 2)) * stride - 3.4f * work - 3 * cold - 1.6f * maul * cut) * P;
        float lean = 0.05f - 0.24f * wind * (blast + coal + maul) + 0.3f * cut * (coal + maul + thrust) + 0.16f * blast * cut + 0.1f * cold, twist = -0.7f * slash * wind + 0.8f * slash * cut + (spin * cut > 0.02f ? time * 0.62f * spin * cut : 0) + 0.5f * thrust * wind - 0.4f * thrust * cut;
        float[] m = place(0, hips, 0, lean, 0.05f * sin(step) * stride + 0.02f * sin(time * 1.6f) * (wind + work) * heat, 0);
        float[] o = mul(m, place(0, 0, 0, 0, 0, twist));
        float puff = 0.25f * breath + 0.9f * blast * wind;
        box(Skin.FIRE, mul(o, place(0, 1 * P, 1.6f * P, 0, 0, 0)), 0, THIN | VEINS);
        plain(o, -5.6f, 1.1f, -2.4f, 5.6f, 9.4f, -1.8f, heat > 0.35f ? Hide.GLOW : 0);
        if (heat > 0.35f) for (int i = 0; i < 9; i++) { // полум'я язиками
            float x = (i - 4) * 1.25f, h = (2.6f + 3.4f * hash(i, 5, 9) + 1.6f * sin(time * 0.33f + i * 2.1f) + 2 * Math.max(wind, 0.6f * work)) * heat, z = -1.2f + 3.6f * hash(i, 6, 9), w = 0.9f + 0.3f * sin(time * 0.41f + i);
            plain(o, x - w, 1.1f, z - 0.5f, x + w, 1.1f + h * 0.55f, z + 0.5f, Hide.GLOW + 1);
            plain(o, x - w * 0.5f, 1.1f, z - 0.2f, x + w * 0.5f, 1.1f + h * 0.4f, z + 0.8f, Hide.GLOW + 2);
            plain(o, x - w * 0.5f, 1.1f + h * 0.5f, z - 0.4f, x + w * 0.45f, 1.1f + h, z + 0.4f, Hide.GLOW + (i % 2));
        }
        box(Skin.OVEN, o, 0.15f * puff, THIN | VEINS);
        box(Skin.CROWN, mul(o, place(0, 13.8f * P, 0, 0, 0, 0)), 0.2f, 0);
        maw(o);
        chimney(o);
        bellows(o, blast);
        anvil(o);
        tools(o);
        for (int i = 0; i < 4; i++) leg(m, i);
        arms(o, slash, thrust, spin, maul, coal, blast);
        for (int i = 0; i < many(8); i++) { // з пащі капає розжарене
            float t = wrap(time * 0.03f + hash(i, 1, seed));
            if (heat < 0.4f) break;
            drop(maw[0] + (hash(i, 2, seed) - 0.5f) * 0.5f, Math.max(0.02f, maw[1] - 0.3f - t * t * (maw[1] - 0.3f)), maw[2] + 0.1f + 0.15f * t, 0, 0.1f * t, 0, 0.7f * big() * sin(t * PI), true);
        }
    }

    /** Паща: ґратки замість зубів, нижня щелепа - заслінка, а за прути хтось тримається. */
    private void maw(float[] o) {
        float open = clamp(0.2f + 0.8f * Math.max(wind, cut) + 0.35f * full * (0.5f + 0.5f * sin(time * 0.3f)) - 0.3f * cold);
        float[] f = mul(o, place(0, 0, 7 * P, 0, 0, 0));
        System.arraycopy(at(f, 0, 5 * P, 0.4f * P), 0, maw, 0, 3);
        for (int i = 0; i < 6; i++) { // верхні зуби: прути, загнуті й відламані
            float x = (i - 2.5f) * 1.9f, l = (3 + 2.6f * hash(i, 1, 9)) * (1 - 0.2f * open), top = 9.1f - 0.1f * x * x;
            float[] q = mul(f, place(x * P, top * P, 0.1f * P, 0.12f * (hash(i, 2, 9) - 0.5f), 0.14f * (hash(i, 3, 9) - 0.5f), 0));
            plain(q, -0.45f, -l, -0.45f, 0.45f, 0.5f, 0.45f, Hide.PLATE + 1);
            plain(q, -0.28f, -l - 1.1f, -0.28f, 0.28f, -l, 0.28f, Hide.PLATE + 2);
        }
        float[] j = mul(f, place(0, 1.2f * P, 0.1f * P, 1.15f * open, 0, 0));
        plain(j, -5.9f, -0.5f, -0.6f, 5.9f, 0.9f, 0.5f, Hide.PLATE);
        for (int i = 0; i < 5; i++) {
            float x = (i - 2) * 2.1f, l = 2.4f + 2 * hash(i, 4, 9);
            plain(j, x - 0.5f, 0.6f, -0.4f, x + 0.5f, l, 0.3f, Hide.PLATE + 1);
            plain(j, x - 0.3f, l - 0.1f, -0.3f, x + 0.3f, l + 1.2f, 0.2f, Hide.PLATE + 2);
        }
        for (int i = 0; i < 2; i++) { // пальці зсередини
            float s = i == 0 ? 1 : -1, grab = 0.5f + 0.5f * sin(time * 0.05f + i * 2.6f), y = (4.6f + 1.2f * sin(time * 0.033f + i)) * (1 - 0.3f * open);
            for (int k = 0; k < 4; k++) {
                float[] q = mul(f, place(s * (2.3f + k * 0.62f) * P, (y - 0.25f * k) * P, -0.5f * P, -0.2f + 0.3f * grab, s * 0.1f, 0));
                plain(q, -0.25f, -0.3f, -1.4f, 0.25f, 0.25f, 0.9f, 0);
                plain(q, -0.25f, -1.3f - 0.5f * grab, 0.6f, 0.25f, 0.2f, 1.1f, k % 2 == 0 ? 0 : 1);
            }
        }
        for (int i = 0; i < 2; i++) { // очі: дві продухвини над пащею, і зіниці в них ходять
            float s = i == 0 ? 1 : -1, squint = 0.5f + 0.5f * Math.max(wind, work);
            float[] e = mul(f, place(s * 4.4f * P, 11.3f * P, 0.1f * P, 0, -s * 0.3f * squint, 0));
            plain(e, -2, -1.1f, -0.3f, 2, 1.1f, 0.25f, 0);
            float look = yaw * 1.4f + 0.3f * sin(time * 0.04f);
            if (heat > 0.25f) {
                float x = Math.max(-1.1f, Math.min(1.1f, look * 1.6f));
                plain(e, x - 0.75f, -0.75f, 0.1f, x + 0.75f, 0.75f, 0.45f, Hide.GLOW + 1);
                plain(e, x - 0.3f, -0.35f, 0.3f, x + 0.3f, 0.35f, 0.6f, Hide.GLOW + 2);
            }
            plain(e, -2.5f, 0.9f, -0.2f, 2.5f, 1.9f, 1, Hide.PLATE);
            System.arraycopy(at(e, 0, 0, 0.6f * P), 0, eyes[i], 0, 3);
        }
    }

    private void chimney(float[] o) {
        float[] q = mul(o, place(-3.6f * P, 15.6f * P, -2.6f * P, -0.1f, 0.16f, 0));
        box(Skin.PIPE, q, 0, 0);
        q = mul(q, place(0, 7.4f * P, 0, -0.16f, -0.42f + 0.05f * sin(time * 0.08f), 0.4f));
        box(Skin.PIPE, q, -0.2f, 0);
        plain(q, -2.8f, 7, -2.8f, 2.8f, 8.2f, 2.8f, Hide.PLATE + 1);
        plain(q, -1.6f, 8.1f, -1.6f, 1.6f, 8.3f, 1.6f, heat > 0.3f ? Hide.GLOW : 0);
        float[] s = mul(o, place(4.6f * P, 16 * P, -1 * P, 0, -0.3f, 0)); // другий димар обламаний
        plain(s, -1.3f, 0, -1.3f, 1.3f, 3, 1.3f, Hide.PLATE);
        plain(s, -1.3f, 3, -1.3f, 0.2f, 4.2f, 0.4f, Hide.PLATE);
    }

    /** Міхи на спині: роздуваються й складаються, мов легені. */
    private void bellows(float[] o, float blast) {
        float in = 0.5f + 0.5f * sin(time * (0.09f + 0.2f * work)), k = mix(0.55f + 0.5f * in, mix(1.5f, 0.35f, cut), blast * Math.max(wind, cut)) * (1 - 0.5f * cold);
        float[] q = mul(o, place(0, 7.5f * P, -6.8f * P, 0.14f, 0, PI));
        float[] b = q.clone();
        for (int j = 0; j < 12; j += 4) b[j + 2] *= k;
        box(Skin.BAG, b, 0, 0);
        float[] lid = mul(q, place(0, 0, 5 * k * P, 0, 0, 0));
        plain(lid, -5.6f, -4.6f, -0.3f, 5.6f, 4.6f, 0.9f, 3);
        plain(lid, -0.7f, 3, 0.6f, 0.7f, 8, 1.6f, 4);
        plain(lid, -1.4f, -1.4f, 0.8f, 1.4f, 1.4f, 1.3f, Hide.PLATE + 1);
    }

    /** Ковадло стирчить з-під пащі, на ньому під час роботи лежить розпечений брусок. */
    private void anvil(float[] o) {
        float[] a = mul(o, place(0, -0.6f * P, 9.6f * P, 0.05f, 0, 0));
        plain(a, -1.8f, -4.4f, -2.4f, 1.8f, -1.6f, 1.4f, Hide.PLATE);
        plain(a, -2.6f, -1.8f, -3, 2.6f, 0.8f, 2.6f, Hide.PLATE + 1);
        plain(a, -1.7f, -0.9f, 2.6f, 1.7f, 0.6f, 4.4f, Hide.PLATE + 1);
        plain(a, -0.8f, -0.3f, 4.4f, 0.8f, 0.5f, 6, Hide.PLATE + 2);
        plain(a, -2.9f, 0.6f, -3.2f, 2.9f, 1, 2.8f, Hide.PLATE + 2);
        System.arraycopy(at(a, 0, 1.5f * P, 0), 0, block, 0, 3);
        if (work > 0.2f) {
            plain(a, -3.8f, 1, -0.7f, 3.8f, 2.1f - 0.5f * clang, 0.7f, Hide.GLOW + (clang > 0.3f ? 2 : 1));
            for (int i = 0; i < 7; i++) if (clang > 0.15f) { // іскри віялом
                float g = (i - 3) * 0.5f, t = 1 - clang;
                float[] p = at(a, sin(g) * (2 + 15 * t) * P, (2 + 9 * t - 12 * t * t) * P, cos(g) * (1 + 10 * t) * P);
                drop(p[0], p[1], p[2], sin(g) * -0.12f, -0.05f, cos(g) * -0.12f, 0.9f * clang, true);
            }
        }
    }

    /** Ланцюги, підкови, гаки й чийсь череп. */
    private void tools(float[] o) {
        for (int i = 0; i < 6; i++) {
            float s = i < 3 ? 1 : -1, z = (i % 3 - 1) * 4.2f, l = 3 + 2.4f * hash(i, 1, 12);
            float[] q = mul(o, place(s * 8.5f * P, 13.2f * P, z * P, 0.1f * sin(time * 0.07f + i) + 0.3f * stride * sin(step + i), s * 0.06f, 0));
            for (int k = 0; k * 1.4f < l; k++) plain(q, k % 2 == 0 ? -0.45f : -0.18f, -1.5f - k * 1.4f, k % 2 == 0 ? -0.18f : -0.45f, k % 2 == 0 ? 0.45f : 0.18f, -0.1f - k * 1.4f, k % 2 == 0 ? 0.18f : 0.45f, Hide.PLATE + 1);
            q = mul(q, place(0, -l * P, 0, 0, 0, s * PI / 2));
            switch (i % 3) {
                case 0 -> { // череп
                    plain(q, -1.4f, -3.4f, -1.2f, 1.4f, -0.8f, 1.2f, Hide.PLATE + 3);
                    plain(q, -1, -4.3f, -0.8f, 1, -3.4f, 1, Hide.PLATE + 3);
                    for (int e = -1; e <= 1; e += 2) plain(q, e * 0.65f - 0.4f, -2.6f, 1, e * 0.65f + 0.4f, -1.7f, 1.3f, 0);
                }
                case 1 -> { // підкова
                    plain(q, -1.5f, -3.4f, -0.3f, -0.8f, -0.8f, 0.3f, Hide.PLATE + 2);
                    plain(q, 0.8f, -3.4f, -0.3f, 1.5f, -0.8f, 0.3f, Hide.PLATE + 2);
                    plain(q, -1.5f, -1.2f, -0.3f, 1.5f, -0.5f, 0.3f, Hide.PLATE + 2);
                }
                default -> { // гак
                    plain(q, -0.3f, -3.6f, -0.3f, 0.3f, -0.4f, 0.3f, Hide.PLATE + 2);
                    plain(q, -0.3f, -3.8f, -0.3f, 0.3f, -3.2f, 1.8f, Hide.PLATE + 2);
                    plain(q, -0.2f, -3.6f, 1.4f, 0.2f, -2.2f, 1.8f, Hide.PLATE + 3);
                }
            }
        }
    }

    /** Чотири лапи, мов у павука, тільки ковані. */
    private void leg(float[] m, int i) {
        float s = i % 2 == 0 ? 1 : -1, f = i < 2 ? 1 : -1, ph = step * 1.3f + (i == 0 || i == 3 ? 0 : PI), swing = sin(ph) * stride, up = Math.max(0, cos(ph)) * stride;
        float[] hip = at(m, s * 6 * P, 0.6f * P, f * 5 * P), foot = {s * 11.6f * P, (1.6f + 2.6f * up) * P, (f * 8.4f + 3.6f * swing) * P};
        float[] k = elbow(hip, foot, 8.2f * P, s * 0.5f, 1, f * 0.3f);
        plain(mul(m, place(s * 6 * P, 0.6f * P, f * 5 * P, 0, 0, 0)), -2.1f, -2, -2.1f, 2.1f, 1.6f, 2.1f, Hide.PLATE);
        box(Skin.LEG, rod(hip, k, hip, 8.2f * P, 0), 0.2f, 0);
        box(Skin.LEG, rod(k, foot, k, 8.2f * P, 0), 0, 0);
        plain(place(k[0], k[1], k[2], 0, 0, 0), -1.8f, -1.6f, -1.8f, 1.8f, 1.8f, 1.8f, Hide.PLATE + 1);
        float[] p = place(foot[0], foot[1], foot[2], 0.5f * up, 0, s * (f > 0 ? 0.6f : 2.3f));
        box(Skin.PAW, p, 0, 0);
        for (int j = -1; j <= 1; j++) plain(mul(p, place(j * 1.4f * P, -1 * P, 3.2f * P, 0.25f, 0, j * 0.3f)), -0.45f, -0.6f, 0, 0.45f, 0.4f, 2.2f, Hide.PLATE + 2);
    }

    // ---- Руки й зброя ----

    private void arms(float[] o, float slash, float thrust, float spin, float maul, float coal, float blast) {
        for (int i = 0; i < 2; i++) {
            float s = i == 0 ? 1 : -1, sway = sin(step + (i == 0 ? PI : 0)) * stride * 2;
            float[] root = at(o, s * 9 * P, 9.6f * P, 1.5f * P), hand = at(o, s * 14 * P, (1.4f + 0.5f * sin(time * 0.07f + i)) * P, (7 + sway) * P);
            plain(mul(o, place(s * 9 * P, 9.6f * P, 1.5f * P, 0, 0, 0)), -1.9f, -1.9f, -1.9f, 1.9f, 1.9f, 1.9f, Hide.PLATE + 1);
            if (i == 1) {
                hand = mix(hand, at(o, -18 * P, 11 * P, -3 * P), slash * wind);
                hand = mix(hand, at(o, 3 * P, 5 * P, 17 * P), slash * cut);
                hand = mix(hand, at(o, -12 * P, 8 * P, -6 * P), thrust * wind);
                hand = mix(hand, at(o, -5 * P, 7 * P, 19 * P), thrust * cut);
                hand = mix(hand, at(o, -18 * P, 10 * P, 3 * P), spin * Math.max(wind, cut));
                hand = mix(hand, at(o, -9 * P, 24 * P, -2 * P), maul * wind);
                hand = mix(hand, at(o, -3 * P, -2 * P, 17 * P), maul * cut);
                float lift = 1 - clang;
                hand = mix(hand, at(o, -4 * P, mix(4.5f, 20, lift * lift * (0.4f + 0.6f * Math.abs(sin(time * 0.157f)))) * P, 13.5f * P), work);
            } else {
                hand = mix(hand, at(o, 15 * P, 13 * P, 5 * P), (slash + spin + maul) * Math.max(wind, cut));
                hand = mix(hand, at(o, 6 * P, 1.6f * P, 11.6f * P), work);
            }
            hand = mix(hand, at(o, s * 15 * P, 15 * P, 4 * P), (coal + blast) * wind);
            hand = mix(hand, at(o, s * 14 * P, 2 * P, -2 * P), (coal + blast) * cut);
            hand = mix(hand, at(o, s * 11 * P, -4 * P, 7 * P), cold);
            float[] el = elbow(root, hand, 9.2f * P, s * 0.9f, 0.1f, -0.5f);
            box(Skin.ARM, rod(root, el, root, 9.2f * P, 0), 0.2f, 0);
            float[] l = rod(el, hand, el, 9.2f * P, 0);
            box(Skin.ARM, l, 0.4f, 0);
            plain(place(el[0], el[1], el[2], 0, 0, 0), -1.7f, -1.7f, -1.7f, 1.7f, 1.7f, 1.7f, Hide.PLATE + 1);
            float[] palm = mul(l, place(0, -9 * P, 0, 0, 0, 0));
            box(Skin.FIST, palm, 0, 0);
            float[] grip = mul(palm, place(0, -2.4f * P, 0, 0, 0, 0));
            if (i == 0) tongs(grip);
            else {
                fingers(grip, s, 3, 3.6f, 1.4f, 1.25f, 0.55f, Hide.PLATE + 1, Hide.PLATE + 2);
                arm(mul(grip, place(0, -0.6f * P, 0.6f * P, 0, 0, 0)));
            }
        }
    }

    private void tongs(float[] m) {
        float bite = 0.16f + 0.16f * Math.abs(sin(time * 0.06f)) * (1 - work) + 0.3f * wind;
        for (int s = -1; s <= 1; s += 2) {
            float[] q = mul(m, place(0, 0, 0, 0, s * bite, 0));
            plain(q, -0.5f, -6.5f, -0.5f, 0.5f, 0.6f, 0.5f, Hide.PLATE + 1);
            q = mul(q, place(0, -6.4f * P, 0, 0, -s * bite * 2.1f, 0));
            plain(q, -0.45f, -4, -0.7f, 0.45f, 0.2f, 0.7f, Hide.PLATE + 2);
        }
    }

    /** Що викувала: 0 - робочий молоток, далі меч, спис, ланцюг, молот. Метал ще світиться. */
    private void arm(float[] m) {
        int hot = heat > 0.3f ? Hide.GLOW + 1 : Hide.PLATE + 2, core = heat > 0.3f ? Hide.GLOW + 2 : Hide.PLATE + 3;
        float reach = Math.max(wind, cut);
        switch (work > 0.4f ? 0 : weapon) {
            case 1 -> {
                float[] q = mul(m, place(0, 0, 0, -1.35f - 0.3f * wind, 0, 0));
                plain(q, -0.5f, -2.6f, -0.5f, 0.5f, 1.6f, 0.5f, 1);
                plain(q, -3, 1.4f, -0.8f, 3, 2.4f, 0.8f, Hide.PLATE + 1);
                plain(q, -1.5f, 2.4f, -0.35f, 1.5f, 18, 0.35f, hot);
                plain(q, -0.5f, 2.4f, -0.5f, 0.5f, 19.4f, 0.5f, core);
                plain(q, 1.2f, 7, -0.25f, 2.4f, 9, 0.25f, hot);
                plain(q, -2.3f, 11, -0.25f, -1.2f, 13.4f, 0.25f, hot);
                System.arraycopy(at(q, 0, 12 * P, 0), 0, tip, 0, 3);
            }
            case 2 -> {
                float[] q = mul(m, place(0, 0, 0, -1.5f * mix(0.9f, 1, reach), 0, 0));
                plain(q, -0.5f, -12, -0.5f, 0.5f, 15, 0.5f, Hide.PLATE);
                plain(q, -1.3f, 14.6f, -0.5f, 1.3f, 16, 0.5f, Hide.PLATE + 2);
                plain(q, -1.5f, 16, -0.3f, 1.5f, 20, 0.3f, hot);
                plain(q, -0.8f, 20, -0.3f, 0.8f, 23.4f, 0.3f, core);
                for (int s = -1; s <= 1; s += 2) plain(mul(q, place(s * 1.2f * P, 15.4f * P, 0, 0, s * 2.4f, 0)), -0.4f, 0, -0.3f, 0.4f, 3.4f, 0.3f, hot);
                System.arraycopy(at(q, 0, 20 * P, 0), 0, tip, 0, 3);
            }
            case 3 -> {
                float[] q = mul(m, place(0, 0, 0, mix(0.1f, -1.45f, reach), 0, 0));
                int n = 12;
                for (int i = 0; i < n; i++) {
                    plain(q, i % 2 == 0 ? -0.9f : -0.3f, -2.1f, i % 2 == 0 ? -0.3f : -0.9f, i % 2 == 0 ? 0.9f : 0.3f, 0, i % 2 == 0 ? 0.3f : 0.9f, i > 8 ? hot : Hide.PLATE + 1);
                    q = mul(q, place(0, -1.8f * P, 0, (1 - reach) * (i > 3 ? -0.16f : 0.02f) + 0.06f * sin(time * 0.14f - i * 0.6f), (1 - reach) * 0.08f * sin(time * 0.09f - i * 0.5f), 0));
                }
                plain(q, -0.6f, -3, -0.6f, 0.6f, 0, 0.6f, hot);
                plain(q, -0.6f, -3.6f, -0.6f, 0.6f, -2.6f, 3, hot);
                plain(q, -0.4f, -3.2f, 2.4f, 0.4f, -0.4f, 3, core);
                System.arraycopy(at(q, 0, -2 * P, 0), 0, tip, 0, 3);
            }
            case 4 -> {
                float[] q = mul(m, place(0, 0, 0, -1.3f - 0.3f * wind, 0, 0));
                plain(q, -0.7f, -4, -0.7f, 0.7f, 13, 0.7f, 4);
                plain(q, -2.8f, 12, -4.6f, 2.8f, 17, 4.6f, Hide.PLATE);
                plain(q, -3.1f, 11.7f, -5, 3.1f, 17.3f, -3.6f, hot);
                plain(q, -3.1f, 11.7f, 3.6f, 3.1f, 17.3f, 5, hot);
                plain(q, -1, 17, -1, 1, 18.6f, 1, core);
                System.arraycopy(at(q, 0, 14 * P, 0), 0, tip, 0, 3);
            }
            default -> {
                float[] q = mul(m, place(0, 0, 0, -1.3f, 0, 0));
                plain(q, -0.5f, -2.6f, -0.5f, 0.5f, 6.4f, 0.5f, 4);
                plain(q, -1.2f, 5.8f, -2.6f, 1.2f, 8.2f, 2.2f, Hide.PLATE + 2);
                System.arraycopy(at(q, 0, 7 * P, 0), 0, tip, 0, 3);
            }
        }
    }
}
