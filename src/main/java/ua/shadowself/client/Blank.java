package ua.shadowself.client;

/** Безіменний: на зріст як ти, в чорному плащі, обвішаному порожніми бирками. Лице гладке, мов чистий аркуш, лише посередині затерта смуга. Чиста математика. */
final class Blank extends Brush {
    static final class Skin extends Hide {
        private static final Sheet SHEET = new Sheet();
        static final Box CHEST = SHEET.box(-4, -1, -2.5f, 8, 12, 5), ROBE = SHEET.box(-5, -17, -3.5f, 10, 18, 7), CAPE = SHEET.box(-6, -5, -3.5f, 12, 6, 7);
        static final Box HEAD = SHEET.box(-3.5f, 0, -3.5f, 7, 8, 7), HOOD = SHEET.box(-4.5f, -1, -4.5f, 9, 10, 9), PEAK = SHEET.box(-3, 0, -6, 6, 5, 6);
        static final Box UP = SHEET.box(-2, -7, -2, 4, 8, 4), LOW = SHEET.box(-1.5f, -7, -1.5f, 3, 8, 3), CUFF = SHEET.box(-2.5f, -7, -2.5f, 5, 5, 5), PALM = SHEET.box(-1, -3, -1.5f, 2, 3, 3);
        static final Box THIGH = SHEET.box(-1.5f, -6, -1.5f, 3, 7, 3), SHIN = SHEET.box(-1.5f, -6, -1.5f, 3, 7, 3), FOOT = SHEET.box(-1.5f, -1, -2, 3, 2, 5);
        static final Box TAG = SHEET.box(-1.5f, -5, 0, 3, 5, 1), PLAIN = SHEET.box(-4, -4, -4, 8, 8, 8);

        Skin() {
            super(BLANK);
            grain(PLAIN);
            flow(0);
        }

        /** Наскільки розтулився рот, якого нема. */
        float open;

        private int cloth(int f, float x, float y, float z, int u, int v, float up) {
            float fold = sin((f < TOP ? z : x) * 1.5f + 0.6f * sin(y * 0.3f + time * 0.03f) + f);
            return Math.max(0, Math.min(4, Math.round(0.9f + 1.4f * up + 0.9f * fold + 0.6f * (hash(u, v / 2, f + 3) - 0.5f))));
        }

        private int paper(int u, int v, int f, float up) {
            return hash(u, v, f + 70) > 0.93f ? PLATE + 1 : up > 0.35f ? PLATE + 3 : up > -0.1f ? PLATE + 2 : PLATE + 1;
        }

        @Override
        void flow(float time) {
            this.time = time;
            paint(CHEST, (f, u, v, x, y, z) -> cloth(f, x, y, z, u, v, 0.4f));
            paint(ROBE, (f, u, v, x, y, z) -> {
                if (f == TOP || f == BOTTOM) return -1;
                float hem = -16.6f + 3.4f * hash(u / 2, f, 17);
                if (f == FRONT && Math.abs(x) < 0.5f + 0.1f * Math.max(0, -y - 3)) return y > -2 ? 0 : -1;
                return y < hem ? -1 : y < hem + 1 ? 0 : cloth(f, x, y, z, u, v, 0.15f + 0.03f * (y + 8));
            });
            paint(CAPE, (f, u, v, x, y, z) -> {
                if (f == TOP) return cloth(f, x, y, z, u, v, 1);
                float hem = -4.8f + 2.2f * hash(u / 2, f, 29);
                return f == BOTTOM || y < hem ? -1 : y < hem + 1 ? 4 : cloth(f, x, y, z, u, v, 0.7f);
            });
            // Лице: чистий аркуш, натягнутий на щось живе. Де очі, лише западини, а рота нема, поки він не заговорить
            paint(HEAD, (f, u, v, x, y, z) -> {
                if (f != FRONT) return paper(u, v, f, f == TOP ? 1 : f == BOTTOM ? -1 : -0.05f);
                float ax = Math.abs(x), ry = 0.35f + 2.1f * open, mouth = sq(x / (1.5f + 0.5f * open)) + sq((y - 1.9f) / ry);
                if (open > 0.08f && mouth < 1) return 0;
                if (open > 0.08f && mouth < 1.9f) return PLATE;
                float pit = sq((ax - 1.8f) / 1.25f) + sq((y - 5.2f) / 1.15f);
                if (pit < 0.5f) return 5;
                if (pit < 1.25f) return PLATE;
                if (y < 4.2f && y > 2.2f && u % 2 == (int) (time * 0.05f) % 2 && open > 0.2f) return PLATE + 1; // папір натягується
                float rub = Math.abs(y - 3.9f - 0.3f * x);
                if (rub < 0.6f && hash(u + (int) (time * 0.07f), v, 5) > 0.45f) return PLATE + 1;
                return paper(u, v, f, 0.5f - 0.1f * ax);
            });
            paint(HOOD, (f, u, v, x, y, z) -> {
                if (f == BOTTOM) return -1;
                if (f == FRONT) {
                    float q = sq(x / 3.7f) + sq((y - 3.6f) / 4.7f);
                    return q < 1 ? -1 : q < 1.25f ? 5 : cloth(f, x, y, z, u, v, 0.7f);
                }
                return cloth(f, x, y, z, u, v, f == TOP ? 1 : 0.5f);
            });
            paint(PEAK, (f, u, v, x, y, z) -> f == FRONT ? -1 : cloth(f, x, y, z, u, v, f == TOP ? 0.9f : 0.3f));
            paint(UP, (f, u, v, x, y, z) -> cloth(f, x, y, z, u, v, 0.5f));
            paint(LOW, (f, u, v, x, y, z) -> v > 4 ? paper(u, v, f, 0) : cloth(f, x, y, z, u, v, 0.3f));
            paint(CUFF, (f, u, v, x, y, z) -> {
                if (f == TOP || f == BOTTOM) return f == TOP ? -1 : 0;
                return y < -6.6f + 1.6f * hash(u, f, 31) ? -1 : v == 3 ? 4 : cloth(f, x, y, z, u, v, 0.6f);
            });
            paint(PALM, (f, u, v, x, y, z) -> paper(u, v, f, 0.2f));
            paint(THIGH, (f, u, v, x, y, z) -> cloth(f, x, y, z, u, v, 0));
            paint(SHIN, (f, u, v, x, y, z) -> cloth(f, x, y, z, u, v, 0));
            paint(FOOT, (f, u, v, x, y, z) -> f == BOTTOM ? 0 : z > 1 ? 1 : 2);
            // Бирка: порожня, з дірочкою вгорі й лінійкою під ім'я
            paint(TAG, (f, u, v, x, y, z) -> f == TOP || f == BOTTOM ? PLATE + 1 : f < TOP ? PLATE + 1 : v == 0 && u != 1 ? -1 : v == 1 && u == 1 ? 3 : v == 3 ? PLATE + 1 : PLATE + 3);
        }
    }

    /** Хода; погляд; замах і удар; схилив голову й питає; вдоволений; напис на бирці. */
    float step, stride, yaw, pitch, wind, cut, ask, glad, mouth;
    int seed;
    float[] face = new float[3], tag = new float[3];

    Blank(float time) {
        super(Hide.FUR[Hide.BLANK], Hide.LIGHT[Hide.BLANK], Hide.STEEL[Hide.BLANK], Skin.PLAIN);
        this.time = time;
    }

    void draw(Cast cast, Drops drip) {
        c = cast;
        drops = drip;
        float a = smooth(ask), breath = sin(time * 0.06f + seed), jerk = (float) Math.pow(Math.max(0, sin(time * 0.031f + seed * 1.7f)), 24);
        float hips = (12 - 0.9f * stride - 0.6f * a + 0.5f * Math.abs(cos(step)) * stride) * P, lean = 0.34f + 0.14f * stride + 0.2f * a - 0.2f * glad;
        float[] low = place(0, hips, 0, lean * 0.3f, 0, 0), top = mul(low, place(0, 1 * P, 0, lean * 0.7f, 0.03f * sin(time * 0.04f + seed), 0.06f * sin(step) * stride));
        box(Skin.CHEST, top, 0.1f * breath, 0);
        float[] cape = mul(top, place(0, 11.2f * P, 0, 0, 0, 0));
        soft(Skin.ROBE, 1, 7, 0.1f, THIN, y -> {
            float t = clamp(-y / 17), flare = 1 + 0.2f * t;
            float[] m = mul(low, place(0.6f * P * sin(time * 0.05f - t * 3 + seed) * t, 1.5f * P, (-0.3f - (0.6f + 3 * stride) * t + 0.7f * sin(time * 0.06f - t * 2.6f) * t) * P, -lean * 0.3f * t, 0.05f * sin(step) * stride * t, 0));
            for (int j = 0; j < 12; j += 4) {
                m[j] *= flare;
                m[j + 2] *= flare;
            }
            return m;
        });
        for (int i = 0; i < 2; i++) leg(low, i);
        float tilt = 0.85f * a * (1 + 0.08f * sin(time * 0.05f)) + 1.05f * jerk * (1 - a) + 0.06f * sin(time * 0.033f + seed) + 0.2f * glad * sin(time * 0.35f);
        float[] neck = mul(top, place(0, 11 * P, 0, 0.35f, 0, 0));
        for (int i = 0; i < 4; i++) plain(mul(neck, place(0, i * 1.1f * P, 0, 0, tilt * 0.12f * i, 0)), -0.9f, 0, -0.9f, 0.9f, 1, 0.9f, Hide.PLATE + i % 2);
        float[] head = mul(neck, place(0, 3.4f * P, 0.4f * P, -lean * 0.7f - 0.3f + pitch + 0.1f * a, tilt, yaw + 0.5f * jerk));
        for (int j = 0; j < 3; j++) head[j * 4 + 1] *= 1.16f; // голова видовжена
        box(Skin.HEAD, head, 0, 0);
        if (mouth > 0.1f) { // усередині таки є зуби, і їх забагато
            for (int j = 0; j < 2; j++) {
                teeth(head, -1.35f, 1.35f, 1.9f + 1.7f * mouth, 3.3f - 0.5f * j, 5, 0.9f, true, Hide.PLATE + 2 - j, 3 + j);
                teeth(head, -1.35f, 1.35f, 1.9f - 1.9f * mouth, 3.3f - 0.5f * j, 5, 0.9f, false, Hide.PLATE + 2 - j, 9 + j);
            }
        }
        face = at(head, 0, 4.4f * P, 4 * P);
        box(Skin.HOOD, head, 0.1f, THIN);
        box(Skin.PEAK, mul(head, place(0, 3.2f * P, -2 * P, -0.45f + 0.05f * breath, 0, 0)), 0, THIN);
        box(Skin.CAPE, cape, 0.15f, THIN);
        arms(top, a, breath);
        // Бирки: по плащу, по пелерині й на каптурі
        for (int i = 0; i < 20; i++) {
            float ring = i < 8 ? 0 : i < 17 ? 1 : 2, n = ring == 0 ? 8 : ring == 1 ? 9 : 3, k = ring == 0 ? i : ring == 1 ? i - 8 : i - 17, ang = (k + 0.5f * (1 - ring % 2)) / n * TAU + 0.35f + 0.3f * hash(i, 1, seed);
            float sway = 0.16f * sin(time * 0.07f + i * 1.9f) + 0.45f * stride * sin(step + i), side = 0.14f * sin(time * 0.055f + i * 2.7f), cord = 1 + 2.4f * hash(i, 2, seed);
            float[] m;
            if (ring == 0) m = mul(cape, place(sin(ang) * 6.3f * P, -3.4f * P, cos(ang) * 4.1f * P, 0, 0, ang));
            else if (ring == 1) m = mul(low, place(sin(ang) * 6 * P, (-3.5f - 7 * hash(i, 3, seed)) * P, (cos(ang) * 4.7f - 0.6f) * P, 0, 0, ang));
            else m = mul(head, place((k - 1) * 4.2f * P, (k == 1 ? -0.5f : 1.5f) * P, -4.7f * P, 0, 0, PI));
            if (ring == 1 && Math.abs(sin(ang)) < 0.25f && cos(ang) > 0) continue; // спереду плащ розхристаний
            m = mul(m, place(0, 0, 0.35f * P, -0.2f - 0.5f * Math.abs(sway) * (stride + 0.2f), side + sway * 0.4f, 0));
            plain(m, -0.12f, -cord, -0.12f, 0.12f, 0.3f, 0.12f, 4);
            box(Skin.TAG, mul(m, place(0, -cord * P, 0, 0.05f, 0.1f * sin(time * 0.09f + i), 0.25f * sin(time * 0.06f + i * 1.3f))), 0, THIN);
        }
        for (int i = 0; i < many(7); i++) { // з подолу скрапує те, що лишилося від імен
            float t = wrap(time * 0.03f + hash(i, 1, seed)), g = hash(i, 2, seed) * TAU;
            drop(sin(g) * 5.5f * P, (3.5f - 3.3f * t * t) * P, cos(g) * 4.4f * P - 1 * P, 0, 0.08f * t, 0, 0.8f * sin(t * PI), false);
        }
    }

    private void leg(float[] low, int i) {
        float s = i == 0 ? 1 : -1, ph = step + (i == 0 ? 0 : PI), swing = sin(ph) * stride, up = Math.max(0, cos(ph)) * stride;
        float[] hip = at(low, s * 1.9f * P, 0, 0), foot = {s * 2 * P, (1 + 2.4f * up) * P, hip[2] + (0.4f + 5 * swing) * P};
        float[] knee = bend(new float[]{hip[1], hip[2]}, new float[]{foot[1], foot[2]}, 5.7f * P, 5.7f * P, 1), k = {(hip[0] + foot[0]) / 2, knee[0], knee[1]};
        box(Skin.THIGH, rod(hip, k, hip, 5.7f * P, 0), 0, 0);
        box(Skin.SHIN, rod(k, foot, k, 5.7f * P, 0), 0, 0);
        box(Skin.FOOT, place(foot[0], foot[1], foot[2], 0.4f * up, 0, s * 0.08f), 0, 0);
    }

    private void arms(float[] top, float a, float breath) {
        for (int i = 0; i < 2; i++) {
            float s = i == 0 ? 1 : -1, sway = sin(step + (i == 0 ? PI : 0)) * stride * 3;
            float[] root = at(top, s * 5.2f * P, 9.8f * P, 0), hand = {root[0] + s * 1.4f * P, root[1] - (15.6f - 0.3f * breath) * P, root[2] + (3.4f + sway) * P};
            if (i == 1) hand = mix(hand, at(top, -1.6f * P, (8.4f + 0.5f * sin(time * 0.05f)) * P, 11.5f * P), a); // простягає тобі бирку
            else hand = mix(hand, at(top, 3 * P, 3.4f * P, 5 * P), 0.9f * a);
            hand = mix(hand, at(top, s * 3.4f * P, 7 * P, 5.5f * P), glad * 0.9f);
            float[] mid = mix(root, hand, 0.5f), way = {hand[0] - root[0], hand[1] - root[1], hand[2] - root[2]}, pole = {s * 0.7f, -0.5f, -0.6f};
            float d = (float) Math.sqrt(sq(way[0]) + sq(way[1]) + sq(way[2])), off = (float) Math.sqrt(Math.max(0.0006f, sq(8.6f * P) - sq(d / 2))), dot = (pole[0] * way[0] + pole[1] * way[1] + pole[2] * way[2]) / (d * d + 1e-6f);
            for (int j = 0; j < 3; j++) pole[j] -= way[j] * dot;
            norm(pole);
            float[] elbow = {mid[0] + pole[0] * off, mid[1] + pole[1] * off, mid[2] + pole[2] * off};
            box(Skin.UP, rod(root, elbow, root, 8.6f * P, 0), 0.1f, 0);
            float[] l = rod(elbow, hand, elbow, 8.6f * P, 0);
            box(Skin.LOW, mul(l, place(0, -1.6f * P, 0, 0, 0, 0)), 0, 0);
            plain(l, -1.2f, -2.5f, -1.2f, 1.2f, 1, 1.2f, 1);
            box(Skin.CUFF, mul(l, place(0, 1 * P, 0, 0, 0, 0)), 0.1f, THIN);
            float[] palm = mul(l, place(0, -8.6f * P, 0, 0, 0, 0));
            box(Skin.PALM, palm, 0, 0);
            fingers(mul(palm, place(0, -2.6f * P, 0, 0, 0, 0)), s, 5, i == 1 ? 7 : 8.5f, 1.3f, 0.3f + (i == 1 ? 0.2f * a : 0.5f * a), 0.3f, Hide.PLATE + 2, 1);
            if (i == 1 && a > 0.05f) {
                float[] m = place(hand[0], hand[1] - 1.5f * P, hand[2] + 2.4f * P, 0.12f * sin(time * 0.06f), 0.1f * sin(time * 0.08f), 0);
                for (int j = 0; j < 12; j++) if (j % 4 < 3) m[j] *= 1.35f * a;
                plain(m, -0.12f, -1.4f, -0.12f, 0.12f, 1.2f, 0.12f, 4);
                box(Skin.TAG, mul(m, place(0, -1.3f * P, 0, 0, 0, 0)), 0, THIN);
                tag = at(m, 0, -4 * P, 0.6f * P);
            }
        }
    }
}
