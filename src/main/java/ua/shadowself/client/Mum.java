package ua.shadowself.client;

/** Німота: зігнута постать, обмотана гнилою повстю. Очниці порожні, рот розпоротий до вух і зашитий, у вуха забито цвяхи, на грудях зашито ще кілька ротів, а під горлом висить мішок, який пухне від чужих звуків. Чиста математика. */
final class Mum extends Brush {
    static final class Skin extends Hide {
        private static final Sheet SHEET = new Sheet();
        static final Box CHEST = SHEET.box(-4.5f, -2, -3, 9, 11, 6), BELLY = SHEET.box(-3.5f, -2, -2.5f, 7, 9, 5), HOOD = SHEET.box(-3.5f, -1, -4, 7, 9, 7), MUFF = SHEET.box(-1, -3, -3, 2, 6, 6);
        static final Box FACE = SHEET.box(-3, 0, 0, 6, 6, 1), JAW = SHEET.box(-3, -3, 0, 6, 3, 1), MAW = SHEET.box(-2.5f, -3, -1, 5, 5, 1), SACK = SHEET.box(-4.5f, -8, -1, 9, 9, 6), LIT = SHEET.box(-4.5f, -8, -1, 9, 9, 6), SHAWL = SHEET.box(-6, -7, -4, 12, 9, 8);
        static final Box UP = SHEET.box(-1.5f, -11, -1.5f, 3, 12, 3), LOW = SHEET.box(-1.5f, -11, -1.5f, 3, 12, 3), MITT = SHEET.box(-2.5f, -6, -2, 5, 7, 4), FINGER = SHEET.box(-0.5f, -5, -0.5f, 1, 5, 1);
        static final Box THIGH = SHEET.box(-2, -8, -2, 4, 9, 4), SHIN = SHEET.box(-1.5f, -8, -1.5f, 3, 9, 3), BOOT = SHEET.box(-2.5f, -2, -2.5f, 5, 4, 8), TAIL = SHEET.box(-1, -14, -0.25f, 2, 14, 0.5f), PLAIN = SHEET.box(-4, -4, -4, 8, 8, 8);

        Skin() {
            super(MUM);
            grain(PLAIN);
            flow(0);
        }

        /** Зашиті роти, яких тут не мало б бути: ворушаться, ніби щось кажуть. */
        private int lips(int f, int u, int v, int seed, int cloth) {
            if (f == TOP || f == BOTTOM) return cloth;
            for (int k = 0; k < 2; k++) {
                int cu = 2 + (int) (hash(k, f, seed) * (f < TOP ? 1.9f : 4.9f)), cv = 2 + k * 4 + (int) (hash(k, f, seed + 1) * 1.9f), du = u - cu, dv = v - cv;
                if (Math.abs(du) > 2 || Math.abs(dv) > 1) continue;
                boolean talks = sin(time * 0.23f + k * 2 + f * 1.7f + seed) > 0.55f;
                if (dv == 0) return Math.abs(du) == 2 ? 1 : du % 2 == 0 ? PLATE + 2 : 0;
                if (Math.abs(du) < 2) return dv == 1 && talks ? 0 : PLATE;
            }
            return cloth;
        }

        /** Повстяні обмотки: широкі смуги навскоси, верхній край світлий, під нижнім тінь, подекуди стібок. */
        private int felt(int a, float y, float up, int seed) {
            float line = y * 0.3f + 0.11f * a + seed * 0.37f;
            int band = (int) Math.floor(line);
            float in = line - band;
            if (in < 0.17f) return Math.max(0, Math.round(0.4f + 1.2f * up));
            if (in > 0.72f) return Math.min(5, Math.round(3 + 1.3f * up));
            return Math.max(1, Math.min(4, Math.round(1.5f + 1.4f * up + 0.9f * hash(band, seed, 3) + (hash(a, Math.round(y), seed) > 0.8f ? 0.6f : 0))));
        }

        @Override
        void flow(float time) {
            this.time = time;
            paint(CHEST, (f, u, v, x, y, z) -> lips(f, u, v, 3, felt(f < TOP ? Math.round(z) + 9 : u, y, f == TOP ? 1 : 0.35f + 0.04f * y, 1 + f % 2)));
            paint(BELLY, (f, u, v, x, y, z) -> lips(f, u, v, 7, felt(f < TOP ? Math.round(z) + 9 : u, y, 0.1f, 4 + f % 2)));
            paint(SHAWL, (f, u, v, x, y, z) -> {
                if (f == BOTTOM) return -1;
                int a = f < TOP ? Math.round(z) + 20 : u;
                float hem = -6.4f + 3.6f * hash(a / 2, f, 31);
                return f != TOP && y < hem ? -1 : f != TOP && y < hem + 0.9f ? 0 : felt(a, y * 0.8f + 5, f == TOP ? 1.1f : 0.8f, 9);
            });
            paint(HOOD, (f, u, v, x, y, z) -> f == FRONT ? 0 : f == BOTTOM ? 0 : felt(f < TOP ? Math.round(z) + 9 : u, y + 20, f == TOP ? 1.2f : 0.6f, 12));
            paint(MUFF, (f, u, v, x, y, z) -> {
                float r = sq(y / 3.1f) + sq(z / 3.1f);
                if (f < TOP) return r > 1.05f ? -1 : r > 0.55f ? 4 - (u + v) % 2 : r > 0.2f ? PLATE + 1 : PLATE + 3;
                return Math.abs(f < FRONT ? z : y) > 2.1f ? -1 : 2 + (u + v) % 2;
            });
            // Личина: замість очей ями, з яких натекло, рот розпорото від вуха до вуха
            paint(FACE, (f, u, v, x, y, z) -> {
                if (f == BACK) return 0;
                float ax = Math.abs(x);
                if (f != FRONT) return y < 1.4f ? 0 : PLATE;
                if (v == 5) return PLATE;
                if (ax > 0.9f && ax < 2.7f && (v == 1 && u != 4 || v == 2 || v == 3 && ax < 2)) return 0;
                if (v > 2 && u == 1) return 1;
                return ax < 0.9f && v == 3 ? 0 : hash(u, v, 12) > 0.8f ? PLATE + 1 : v == 0 ? PLATE + 2 : PLATE + 3;
            });
            paint(JAW, (f, u, v, x, y, z) -> f == BACK ? 0 : f != FRONT ? v == 0 ? 0 : PLATE : v == 0 ? Math.abs(x) > 2 ? 0 : PLATE : v == 2 && Math.abs(x) > 1.9f ? -1 : v == 2 ? PLATE + 1 : PLATE + 2);
            paint(MAW, (f, u, v, x, y, z) -> f != FRONT ? 0 : sq(x / 2.4f) + sq((y + 0.5f) / 2.4f) < 0.5f + 0.2f * sin(time * 0.7f) ? GLOW + 2 : GLOW);
            // Мішок на горлі: порожній просто шкіра в складках, повний просвічує кільцями
            for (Box b : new Box[]{SACK, LIT}) paint(b, (f, u, v, x, y, z) -> {
                float q = f < TOP ? sq((z - 2) / 3.3f) + sq((y + 3.5f) / 4.7f) : f < FRONT ? sq(x / 4.7f) + sq((z - 2) / 3.3f) : sq(x / 4.7f) + sq((y + 3.5f) / 4.7f);
                if (f == BACK || q > 1.3f) return -1;
                float wave = sin((float) Math.sqrt(q) * 8 - time * 0.24f);
                if (b == LIT) return wave > 0.6f ? GLOW + 1 : wave > 0 ? GLOW : q > 1 ? PLATE + 1 : PLATE + 2;
                return v == 0 || q > 1.05f ? PLATE : (u + (v > 5 ? 1 : 0)) % 3 == 0 ? PLATE + 1 : f == FRONT && v < 4 ? PLATE + 2 : PLATE + 1;
            });
            paint(UP, (f, u, v, x, y, z) -> felt(u + f * 3, y, 0.5f, 15));
            paint(LOW, (f, u, v, x, y, z) -> felt(u + f * 3, y, 0.3f, 17));
            paint(MITT, (f, u, v, x, y, z) -> y < -5 && Math.abs(f < TOP ? z : x) > 1.6f && f != TOP ? -1 : y > -0.4f && f != TOP && f != BOTTOM ? PLATE + v % 2 : Math.min(5, felt(u + f * 5, y * 0.6f, 1.15f, 21) + 1));
            paint(FINGER, (f, u, v, x, y, z) -> v % 2 == 0 ? 4 : 3);
            paint(THIGH, (f, u, v, x, y, z) -> felt(u + f * 3, y, 0.15f, 23));
            paint(SHIN, (f, u, v, x, y, z) -> felt(u + f * 3, y, 0.25f, 25));
            paint(BOOT, (f, u, v, x, y, z) -> f == BOTTOM ? 1 : f == FRONT && y > 0.9f ? 2 : y < -1 && f != TOP ? PLATE + 1 : Math.min(5, felt(u + f * 5, z * 0.7f + y, 0.9f, 27)));
            paint(TAIL, (f, u, v, x, y, z) -> f == TOP || f == BOTTOM || y < -13 + 2 * hash(u, 1, 5) ? -1 : felt(u, y, 0.9f, 29));
        }
    }

    /** Хода; погляд; замах і удар; який удар: 0 - плескіт, 1 - хвиля, 2 - хапає, 3 - вертає звуки; давиться; горло, тримає. */
    float step, stride, yaw, pitch, wind, cut, choke, full, hold;
    int kind, seed;
    float[] throat = new float[3], mouth = new float[3];

    Mum(float time) {
        super(Hide.FUR[Hide.MUM], Hide.LIGHT[Hide.MUM], Hide.STEEL[Hide.MUM], Skin.PLAIN);
        this.time = time;
    }

    void draw(Cast cast, Drops drip) {
        c = cast;
        drops = drip;
        float w = smooth(wind) * (1 - cut), breath = sin(time * 0.075f + seed), shake = choke * (0.09f * sin(time * 1.9f) + 0.05f * sin(time * 3.1f + 1)), slam = kind == 1 ? cut : 0;
        float down = 1.6f * stride + 4.5f * slam + 5.5f * smooth(choke) + 1.5f * w, hips = (16.2f - down + 0.5f * Math.abs(cos(step)) * stride) * P;
        float lean = 0.3f + 0.16f * stride + 0.06f * breath * 0.4f + (kind == 1 ? -0.45f : kind == 3 ? -0.5f : kind == 2 ? 0.15f : -0.1f) * w + (kind == 1 ? 0.55f : 0.28f) * cut + 0.5f * smooth(choke) + 0.1f * hold, twist = 0.07f * sin(step) * stride + shake;
        float[] low = place(0, hips, -1.5f * P, lean * 0.45f, 0, -twist);
        box(Skin.BELLY, low, 0, VEINS);
        float[] top = mul(low, place(0, 7 * P, 0, lean * 0.55f, 0.03f * sin(time * 0.05f), 2 * twist));
        box(Skin.CHEST, top, 0.25f * breath, VEINS);
        box(Skin.SHAWL, mul(top, place(0, 8.2f * P, -0.2f * P, 0.04f, 0, 0)), 0.15f * breath, THIN);
        for (int i = 0; i < 2; i++) leg(low, i);
        // Голова витягнута вперед і ледь схилена набік: прислухається
        float tilt = 0.14f * sin(time * 0.031f + seed) * (1 - choke);
        float[] head = mul(top, place(0, 9.2f * P, 1.6f * P, -lean * 0.72f + 0.16f + pitch - (kind == 3 ? 0.5f * w : 0) + 0.25f * smooth(choke), tilt + shake * 1.5f, yaw));
        for (int j = 0; j < 3; j++) { // голова вузька й видовжена
            head[j * 4] *= 0.9f;
            head[j * 4 + 1] *= 1.16f;
        }
        box(Skin.HOOD, head, 0.1f, 0);
        for (int s = -1; s <= 1; s += 2) for (int i = 0; i < 2; i++) { // у вуха забито цвяхи
            float[] nail = mul(head, place(s * 3.4f * P, (4.4f - 1.5f * i) * P, (-0.4f - 1.3f * i) * P, 0.2f * i, s * (-PI / 2 + 0.16f - 0.3f * i), 0));
            plain(nail, -0.28f, -0.5f, -0.28f, 0.28f, 3 + 1.2f * i, 0.28f, 5);
            plain(nail, -0.9f, 2.8f + 1.2f * i, -0.9f, 0.9f, 3.3f + 1.2f * i, 0.9f, 4);
            plain(mul(head, place(s * 3.75f * P, (3.6f - 1.5f * i) * P, (-0.4f - 1.3f * i) * P, 0, 0, 0)), -0.15f, -3, -0.5f, 0.15f, 0.4f, 0.5f, 1);
        }
        float gape = Math.max(kind == 3 ? cut : 0, smooth(choke) * (0.6f + 0.4f * sin(time * 1.3f)));
        float[] face = mul(head, place(0, 2.1f * P, 2.8f * P, 0.05f - 0.25f * gape, 0, 0)), jaw = mul(head, place(0, 2.1f * P, 2.8f * P, 0.05f + 0.55f * gape, 0, 0));
        box(Skin.FACE, face, 0.05f, 0);
        box(Skin.JAW, jaw, 0.05f, THIN);
        if (gape > 0.08f) {
            box(Skin.MAW, mul(head, place(0, 2 * P, 2.9f * P, 0, 0, 0)), 0, VEINS | THIN);
            teeth(face, -2.7f, 2.7f, 0.1f, 1.05f, 7, 1.7f, true, Hide.PLATE + 3, 6);
            teeth(jaw, -2.5f, 2.5f, -0.3f, 1.05f, 6, 1.5f, false, Hide.PLATE + 2, 9);
        }
        for (int i = 0; i < 5; i++) { // стібки: закритий рот стягують, відкритий рвуть
            float x = (i - 2) * 1.15f, low1 = 0.95f + (i % 2 == 0 ? 0.25f : 0);
            float[] a = at(face, x * P, low1 * P, 1.2f * P), b = at(jaw, (x + 0.25f) * P, -low1 * P, 1.2f * P);
            if (gape > 0.45f && i % 2 == 1) b = at(face, (x + 0.3f) * P, -1.4f * P, 1.5f * P); // цей уже луснув
            float len = (float) Math.sqrt(sq(a[0] - b[0]) + sq(a[1] - b[1]) + sq(a[2] - b[2])) / P;
            plain(rod(a, b, a, 99, 0), -0.22f, -len, -0.22f, 0.22f, 0, 0.22f, 0);
            plain(mul(jaw, place((x + 0.25f) * P, -low1 * P, 1.3f * P, 0.1f * sin(time * 0.08f + i) - lean * 0.2f, 0.08f * sin(time * 0.06f + i * 2), 0)), -0.14f, -3 - 3 * hash(i, 4, 19), -0.14f, 0.14f, 0.2f, 0.14f, 0); // довгі кінці ниток
        }
        mouth = at(head, 0, 2 * P, 5 * P);
        // Горло: порожнє висить складкою, повне випинається наперед
        float k = 0.35f + 0.95f * full + 0.7f * smooth(choke) * (0.5f + 0.5f * sin(time * 0.9f)) + 0.05f * sin(time * 0.3f) * (0.3f + full);
        float[] sack = mul(top, place(0, 9.4f * P, 2.6f * P, -lean * 0.6f, 0.03f * sin(time * 0.11f), 0));
        for (int i = 0; i < 12; i++) if (i % 4 != 3) sack[i] *= i % 4 == 2 ? k : i % 4 == 0 ? 0.72f + 0.42f * k : 0.66f + 0.32f * k;
        box(full > 0.3f || choke > 0.4f ? Skin.LIT : Skin.SACK, sack, 0, THIN | VEINS);
        throat = at(sack, 0, -3.5f * P, 3.5f * P);
        for (int i = 0; i < 2; i++) arm(top, head, i, breath, w);
        for (int i = 0; i < 9; i++) { // кінці обмоток звисають звідусіль
            float[] root = i < 3 ? mul(top, place((i - 1) * 3.4f * P, (7 - i) * P, -3.1f * P, 0, 0, 0)) : mul(i < 6 ? top : low, place((i % 2 == 0 ? 1 : -1) * (3.8f + 0.3f * (i % 3)) * P, (i < 6 ? 1 + i % 3 : 2 - i % 3) * P, (1.6f - 1.7f * (i % 3)) * P, 0.1f, 0, i));
            int n = i;
            soft(Skin.TAIL, 1, 5, 0, THIN, y -> {
                float t = -y / 14;
                return mul(root, place(0, 0, 0, -lean - 0.5f * stride * t + 0.1f * sin(time * 0.09f - t * 3 + n * 2) * t - 0.12f, 0.12f * sin(time * 0.06f + n) * t, 0));
            });
        }
        if (choke > 0.05f) for (int i = 0; i < many(8); i++) {
            float t = wrap(time * 0.05f + hash(i, 1, seed)), a = hash(i, 5, seed) * TAU;
            drop(mouth[0] + cos(a) * 5 * P * t, mouth[1] + (sin(a) * 4 - 9 * t * t) * P, mouth[2] + 11 * P * t, 0, 0.05f, -0.05f, 0.8f * sin(t * PI) * choke, i % 2 == 0);
        }
    }

    private void leg(float[] low, int i) {
        float s = i == 0 ? 1 : -1, ph = step + (i == 0 ? 0 : PI), swing = sin(ph) * stride, up = Math.max(0, cos(ph)) * stride;
        float[] hip = at(low, s * 2.3f * P, -0.5f * P, 0);
        float[] foot = {s * (2.9f + 1.2f * smooth(choke)) * P, (2 + 3.2f * up) * P, hip[2] + (1 + 6.5f * swing + (i == 0 ? 1.5f : -2) * (1 - stride)) * P};
        float[] knee = bend(new float[]{hip[1], hip[2]}, new float[]{foot[1] + 1.5f * P, foot[2]}, 8 * P, 8 * P, 1), k = {(hip[0] + foot[0]) / 2 + s * 0.4f * P, knee[0], knee[1]};
        box(Skin.THIGH, rod(hip, k, hip, 8 * P, 0), 0, VEINS);
        box(Skin.SHIN, rod(k, new float[]{foot[0], foot[1] + 1.5f * P, foot[2]}, k, 8 * P, 0), 0, VEINS);
        float[] sole = place(foot[0], foot[1], foot[2], 0.55f * up - 0.3f * Math.max(0, -swing), 0, s * -0.12f);
        for (int j = 0; j < 3; j++) sole[j * 4] *= 0.72f;
        box(Skin.BOOT, sole, 0, 0);
    }

    private void arm(float[] top, float[] head, int i, float breath, float w) {
        float s = i == 0 ? 1 : -1, k = cut, sway = 1.4f * sin(step + (i == 0 ? PI : 0)) * stride * 2.6f;
        float[] root = at(top, s * 5.4f * P, 6.8f * P, 0), rest = {s * (7.4f + 0.5f * breath) * P, root[1] - 18 * P, root[2] + (2.5f + sway) * P}, back, out;
        float shh = i == 1 ? (1 - w) * (1 - k) * (1 - choke) * (1 - hold) * (1 - 0.85f * stride) : 0; // палець до місця, де мали б бути губи
        rest = mix(rest, at(head, 0, -6.6f * P, 4.9f * P), smooth(shh));
        switch (kind) {
            case 0 -> {
                back = new float[]{s * 17 * P, root[1] - 1 * P, root[2] + 6 * P};
                out = new float[]{s * 2.3f * P, root[1] - 5 * P, root[2] + 15 * P};
            }
            case 1 -> {
                back = new float[]{s * 6 * P, root[1] + 16 * P, root[2] + 1 * P};
                out = new float[]{s * 5.5f * P, 5 * P, root[2] + 11 * P};
            }
            case 2 -> {
                back = new float[]{s * 13 * P, root[1] - 3 * P, root[2] - 9 * P};
                out = new float[]{s * 4.5f * P, root[1] - 3 * P, root[2] + 17 * P};
            }
            default -> {
                back = new float[]{s * 4.5f * P, throat[1] - 1 * P, throat[2] + 1 * P};
                out = new float[]{s * 6.5f * P, mouth[1] - 2 * P, mouth[2] + 1 * P};
            }
        }
        float[] hand = mix(mix(rest, back, w), out, k);
        hand = mix(hand, new float[]{s * (i == 0 ? 1.5f : 4.5f) * P, root[1] - (i == 0 ? 0 : 8) * P, root[2] + 15 * P}, smooth(hold));
        hand = mix(hand, new float[]{s * (4.4f + 0.8f * sin(time * 1.7f + i)) * P, throat[1] - 1.5f * P, throat[2] + 1.5f * P}, smooth(choke));
        float[] mid = mix(root, hand, 0.5f), way = {hand[0] - root[0], hand[1] - root[1], hand[2] - root[2]};
        float d = (float) Math.sqrt(sq(way[0]) + sq(way[1]) + sq(way[2])), off = (float) Math.sqrt(Math.max(0.0006f, sq(11 * P) - sq(d / 2)));
        float[] pole = {s * (0.8f - 0.55f * shh), -0.55f - 0.6f * shh, -0.35f + 0.25f * shh};
        float dot = (pole[0] * way[0] + pole[1] * way[1] + pole[2] * way[2]) / (d * d + 1e-6f);
        for (int j = 0; j < 3; j++) pole[j] -= way[j] * dot;
        norm(pole);
        float[] elbow = {mid[0] + pole[0] * off, mid[1] + pole[1] * off, mid[2] + pole[2] * off};
        elbow = mix(elbow, new float[]{hand[0] - 2.2f * P, hand[1] - 10.3f * P, hand[2] - 3.2f * P}, smooth(shh));
        box(Skin.UP, rod(root, elbow, root, 11 * P, 0), 0.1f, VEINS);
        float[] l = rod(elbow, hand, elbow, 11 * P, 0);
        box(Skin.LOW, l, 0, VEINS);
        float[] mitt = mul(l, place(0, -10.4f * P, 0, -0.25f * (1 - shh) + 0.2f * shh - 0.5f * k * (kind == 2 ? 1 : 0), 0, kind == 0 || hold > 0.3f ? s * 1.4f : 0));
        float[] palm = mul(mitt, place(0, 0, 0, 0, 0, 0));
        for (int j = 0; j < 3; j++) {
            palm[j * 4] *= 0.62f;
            palm[j * 4 + 1] *= 0.72f;
            palm[j * 4 + 2] *= 0.8f;
        }
        box(Skin.MITT, palm, 0.1f, THIN);
        plain(mul(mitt, place(-s * 1.6f * P, -1.5f * P, 0.4f * P, 0, -s * 0.6f, 0)), -0.4f, -4.5f, -0.4f, 0.4f, 0.6f, 0.4f, Hide.PLATE + 1);
        fingers(mul(mitt, place(0, -3.4f * P, 0, 0, 0, s * 1.35f)), s, shh > 0.45f ? 3 : 4, 8.5f, 1.5f, 0.3f + 0.45f * k * (kind == 2 ? 1 : 0.3f) + 1.1f * smooth(shh), 0.42f, Hide.PLATE + 1, 1);
        if (shh > 0.45f) box(Skin.FINGER, mul(mitt, place(0.3f * P, -5.6f * P, -0.4f * P, 0, 0, 0)), 0.15f, 0);
    }
}
