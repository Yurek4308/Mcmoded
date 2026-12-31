package ua.shadowself.client;

/** Незримий: висока постать у ризі з місячного скла. Лиця немає, лише гладка личина з однією щілиною, а замість долонь леза. Чиста математика. */
final class Unseen extends Brush {
    static final class Skin extends Hide {
        private static final Sheet SHEET = new Sheet();
        static final Box MASK = SHEET.box(-3, -5, 0, 6, 10, 2), COWL = SHEET.box(-4.5f, -5, -5, 9, 11, 7), TORSO = SHEET.box(-3.5f, -13, -2, 7, 13, 4), ROBE = SHEET.box(-5.5f, -31, -4, 11, 31, 8), CAPE = SHEET.box(-6.5f, -9, -4.5f, 13, 10, 8);
        static final Box UP = SHEET.box(-1.5f, -14, -1.5f, 3, 15, 3), LOW = SHEET.box(-1.25f, -13, -1.25f, 2.5f, 13, 2.5f), SLEEVE = SHEET.box(-2.5f, -10, -2.5f, 5, 11, 5), EDGE = SHEET.box(-0.4f, -20, -2, 0.8f, 21, 5), PLAIN = SHEET.box(-4, -4, -4, 8, 8, 8);

        Skin() {
            super(UNSEEN);
            grain(PLAIN);
            flow(0);
        }

        /** Скло в складках: світлі ребра, поміж ними видно глибину, і крізь неї повільно спливає світло. */
        private int glass(int a, float y, float up, int seed) {
            float fold = sin(a * 1.05f + 0.5f * sin(y * 0.16f + seed) + seed), run = sin(y * 0.22f - time * 0.055f + a * 0.8f + seed);
            if (run > 0.985f && fold > 0.2f) return GLOW + 1;
            return Math.max(0, Math.min(5, Math.round(1.7f + 1.5f * up + 1.5f * fold + 0.4f * run)));
        }

        @Override
        void flow(float time) {
            this.time = time;
            paint(MASK, (f, u, v, x, y, z) -> {
                float r = sq(x / 3.1f) + sq((y + 0.2f) / 5.2f);
                if (r > 1.02f || f < FRONT && f != BOTTOM && f != TOP && Math.abs(y) > 3.4f || (f == TOP || f == BOTTOM) && Math.abs(x) > 1.6f) return -1;
                if (f != FRONT) return PLATE + 1;
                if ((u == 2 || u == 3) && v > 1 && v < 8) return u == 2 ? v == 2 || v == 7 ? GLOW : GLOW + 2 : 0; // одна щілина на все обличчя
                return r > 0.72f ? PLATE + 1 : x < 0 && y > 0 ? 5 : PLATE + 3;
            });
            paint(COWL, (f, u, v, x, y, z) -> {
                if (f == BOTTOM || f == FRONT && sq(x / 3.6f) + sq((y - 0.1f) / 5) < 1) return -1;
                if (f == TOP && Math.abs(x) > 3.4f) return -1;
                return f == FRONT ? 5 : glass(f < TOP ? Math.round(z) : u, y + 30, f == TOP ? 0.9f : 0.4f + y * 0.05f, 3);
            });
            paint(TORSO, (f, u, v, x, y, z) -> f == FRONT && u == 3 && v > 1 ? v % 3 == 0 ? GLOW + 1 : GLOW : glass(u, y, 0.2f, 5));
            paint(ROBE, (f, u, v, x, y, z) -> {
                if (f == TOP || f == BOTTOM) return -1;
                int a = f < TOP ? Math.round(z) + 9 : u;
                float hem = -31 + 9 * hash(a / 2, f, 11) + 2.4f * sin(a * 1.2f + f);
                if (y < hem || f == FRONT && y < -8 && Math.abs(x) < 0.6f + (-y - 8) * 0.07f) return -1;
                return y < hem + 1.2f ? GLOW : glass(a, y, 0.55f + y * 0.018f, 7 + f);
            });
            paint(CAPE, (f, u, v, x, y, z) -> {
                if (f == BOTTOM) return -1;
                float hem = -8.6f + 3.8f * hash(f < TOP ? v / 2 : u / 2, f, 13);
                int a = f < TOP ? Math.round(z) : u;
                return f != TOP && y < hem ? -1 : f != TOP && y < hem + 1 ? 5 : glass(a, y + 9, f == TOP ? 1 : 0.8f, 17);
            });
            paint(UP, (f, u, v, x, y, z) -> glass(u + f, y, 0.5f, 19));
            paint(LOW, (f, u, v, x, y, z) -> v % 5 == 4 ? PLATE + 3 : glass(u + f, y, 0.3f, 23));
            paint(SLEEVE, (f, u, v, x, y, z) -> f == BOTTOM || y < -9.6f + 4 * hash(u, f, 27) ? -1 : glass(u + f * 2, y, 0.7f, 29));
            paint(EDGE, (f, u, v, x, y, z) -> { // лезо: широке біля руки, гостре на кінці
                float t = -y / 20, back = -1.6f + 2.4f * t * t, front = 2.6f - 2.0f * t;
                if (f >= BOTTOM || f < TOP && (z < back || z > front)) return -1;
                return f == TOP ? PLATE : z > front - 1.1f ? GLOW + 1 : z < back + 1 ? PLATE : PLATE + 2;
            });
        }
    }

    /** Куди пливе й наскільки швидко; погляд; замах і сам удар; який це удар: 0 - навхрест, 1 - згори, 2 - випад; спійманий; ширяє вище. */
    float step, stride, yaw, pitch, wind, cut, caught, rise;
    int kind, seed;
    final float[][] tips = new float[2][];

    Unseen(float time) {
        super(Hide.FUR[Hide.UNSEEN], Hide.LIGHT[Hide.UNSEEN], Hide.STEEL[Hide.UNSEEN], Skin.PLAIN);
        this.time = time;
    }

    void draw(Cast cast, Drops drip) {
        c = cast;
        drops = drip;
        float breath = sin(time * 0.06f + seed), high = 35.5f + 1.1f * breath + 7 * rise - 9 * smooth(caught), lean = 0.10f + 0.3f * stride + 0.35f * cut - 0.22f * wind * (1 - cut) + 0.5f * caught, twist = kind == 0 ? 0.55f * wind - 0.95f * cut : 0;
        float[] top = place(0, high * P, 0, lean, 0.05f * sin(time * 0.045f) + 0.1f * caught * sin(time * 1.3f), twist);
        // Риза: згори слухається тулуба, а долі тягнеться слідом
        float drag = 0.42f * stride + 0.25f * cut;
        soft(Skin.ROBE, 1, 7, 0.1f * breath, THIN | VEINS, y -> {
            float t = -y / 31, wave = 0.07f * sin(time * 0.09f - t * 4 + seed) * t;
            return mul(top, place(0, 0, 0, -lean * 0.75f * t - drag * t * -1 + wave, 0.06f * t * sin(time * 0.07f - t * 3), -twist * 0.7f * t));
        });
        box(Skin.TORSO, top, 0.2f * breath, VEINS);
        box(Skin.CAPE, mul(top, place(0, 1.2f * P, -0.1f * P, 0.05f, 0, 0)), 0.15f * breath, THIN | VEINS);
        float[] head = mul(top, place(0, 6.4f * P, 1.2f * P, -lean * 0.8f + pitch + 0.35f * caught, 0.16f * sin(time * 0.05f + 1) + 0.3f * caught, yaw - twist * 0.8f));
        box(Skin.COWL, head, 0, THIN | VEINS);
        box(Skin.MASK, mul(head, place(0, 0, 1.6f * P, 0, 0, 0)), 0, VEINS | THIN);
        for (int i = 0; i < 5; i++) { // вінець зі скалок
            float a = (i - 2) * 0.55f, hover = 0.7f * sin(time * 0.08f + i * 1.7f) + 1.5f * wind;
            float[] m = mul(head, place(sin(a) * 5.2f * P, (6 + 2.6f * cos(a) + hover) * P, -2.6f * P, -0.25f, -a * 0.8f, time * 0.02f * (i % 2 == 0 ? 1 : -1)));
            plain(m, -0.55f, -2, -0.55f, 0.55f, 1.6f, 0.55f, Hide.PLATE + 2);
            plain(m, -0.3f, 1.6f, -0.3f, 0.3f, 3.4f, 0.3f, Hide.GLOW + 2);
        }
        for (int i = 0; i < 2; i++) arm(top, i, breath);
        int n = many(8);
        for (int i = 0; i < n; i++) {
            float t = wrap(time * (0.012f + 0.008f * hash(i, 2, 3)) + hash(i, 1, seed)), a = hash(i, 5, seed) * TAU;
            drop(cos(a) * 6 * P, (3 + 14 * t) * P, sin(a) * 5 * P - 0.3f * stride * t, 0, -0.06f, 0, 0.55f * sin(t * PI), i % 2 == 0);
        }
    }

    private void arm(float[] top, int i, float breath) {
        float s = i == 0 ? 1 : -1, w = smooth(wind) * (1 - cut), k = cut;
        float[] root = at(top, s * 5.2f * P, -1 * P, 0), rest = {s * (9 + 0.8f * breath) * P, root[1] - 19 * P, root[2] + (5 + 1.5f * sin(time * 0.05f + i * 2)) * P}, back, out;
        if (kind == 1) {
            back = new float[]{s * 5 * P, root[1] + 21 * P, root[2] - 7 * P};
            out = new float[]{s * 3 * P, root[1] - 17 * P, root[2] + 17 * P};
        } else if (kind == 2) {
            back = new float[]{s * 10 * P, root[1] - 6 * P, root[2] - 13 * P};
            out = new float[]{s * 1.5f * P, root[1] - 5 * P, root[2] + 25 * P};
        } else {
            back = new float[]{(-15 + (i == 0 ? 6 : 0)) * P, root[1] + (i == 0 ? 9 : -2) * P, root[2] + 3 * P};
            out = new float[]{(16 - (i == 0 ? 0 : 7)) * P, root[1] - (i == 0 ? 12 : 5) * P, root[2] + 14 * P};
        }
        float[] hand = mix(mix(rest, back, w), out, k);
        hand = mix(hand, new float[]{s * 17 * P, root[1] + 6 * P, root[2] - 4 * P}, caught);
        float[] mid = mix(root, hand, 0.5f), way = {hand[0] - root[0], hand[1] - root[1], hand[2] - root[2]};
        float d = (float) Math.sqrt(sq(way[0]) + sq(way[1]) + sq(way[2])), off = (float) Math.sqrt(Math.max(0.0004f, sq(13.5f * P) - sq(d / 2)));
        float[] out2 = {s * 0.75f, 0.25f, -0.62f}; // лікоть - назовні й назад, поперек лінії руки
        float dot = (out2[0] * way[0] + out2[1] * way[1] + out2[2] * way[2]) / (d * d + 1e-6f);
        for (int j = 0; j < 3; j++) out2[j] -= way[j] * dot;
        norm(out2);
        float[] elbow = {mid[0] + out2[0] * off, mid[1] + out2[1] * off, mid[2] + out2[2] * off};
        float[] u = rod(root, elbow, root, 14 * P, 0), l = rod(elbow, hand, elbow, 13 * P, 0);
        box(Skin.UP, u, 0, VEINS);
        box(Skin.SLEEVE, u, 0.1f, THIN | VEINS);
        box(Skin.LOW, l, 0, VEINS);
        // Лезо росте з передпліччя й у замаху випростується
        float open = mix(0.85f, 0.12f, Math.max(w, k)) + 0.03f * sin(time * 0.1f + i);
        float[] e = mul(l, place(0, -12.4f * P, 0.4f * P, -open, 0, 0));
        box(Skin.EDGE, e, 0, THIN | VEINS);
        tips[i] = at(e, 0, -19 * P, 0);
    }
}
