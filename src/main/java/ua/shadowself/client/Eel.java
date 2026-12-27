package ua.shadowself.client;

/** Мурена: голова з довгими щелепами, комір-зябра й низка коробок, нанизаних на той самий шлях, яким пропливла голова. Чиста математика. */
final class Eel extends Brush {
    static final int LINKS = 18;
    /** Довжина ланки в блоках і скільки світу в пікселі шкури. */
    static final float LINK = 0.62f, SIZE = 1.25f;

    static final class Skin extends Hide {
        private static final Sheet SHEET = new Sheet();
        static final Box HEAD = SHEET.box(-3.5f, -1, -2, 7, 5, 11), JAW = SHEET.box(-3, -2, 0, 6, 2, 9), NECK = SHEET.box(-4, -4, 0, 8, 8, 8), LINK_A = SHEET.box(-3.5f, -4, 0, 7, 8, 8), LINK_B = SHEET.box(-3, -3.5f, 0, 6, 7, 8);
        static final Box FIN = SHEET.box(-0.5f, 0, 0, 1, 6, 8), KEEL = SHEET.box(-0.5f, -4, 0, 1, 4, 8), FRILL = SHEET.box(0, -5, -7, 1, 10, 7), BARB = SHEET.box(-0.5f, -0.5f, -6, 1, 1, 6), TAIL = SHEET.box(-0.5f, -5, -9, 1, 10, 9), SLAB = SHEET.box(-2, -2, -2, 4, 4, 4);

        Skin() {
            super(EEL);
            sparks = true;
            grain(SLAB);
            paint(BARB, (f, u, v, x, y, z) -> z < -4 ? GLOW + 2 : z < -2 ? GLOW + 1 : 1);
            flow(0);
        }

        /** Боком біжить світна лінія, від неї донизу - бліді смуги, на спині - темні плями. */
        private int flank(int f, int u, int v, float x, float y, float z, float high, int seed) {
            if (f == BOTTOM) return PLATE + (Math.round(z) % 2 == 0 ? 1 : 2);
            if (f == TOP) return hash(u / 2, v / 2, seed) > 0.55f ? 0 : 1;
            float line = y - 0.6f - 0.5f * sin(z * 0.8f + seed);
            if (Math.abs(line) < 0.55f) return GLOW + (sin(z * 0.55f - time * 0.22f + seed * 1.7f) > 0.35f ? 2 : 1);
            if (y < -high * 0.35f) return Math.round(z + y * 0.5f) % 3 == 0 ? PLATE + 1 : PLATE;
            return hash(u, v, f + seed) > 0.965f ? GLOW + 1 : liquid(f, x, y, z, (y + high) / (2 * high), 0.1f, 0.08f, seed);
        }

        private int web(int f, float far, int k, int seed) {
            if (f > RIGHT) return -1;
            return k % 3 == 0 ? PLATE + 1 : far > 0.8f ? GLOW + (sin(k + time * 0.12f + seed) > 0 ? 2 : 1) : far > 0.55f ? GLOW : 2;
        }

        @Override
        void flow(float time) {
            this.time = time;
            paint(NECK, (f, u, v, x, y, z) -> f >= FRONT ? 0 : flank(f, u, v, x, y, z, 4, 1));
            paint(LINK_A, (f, u, v, x, y, z) -> f >= FRONT ? 0 : flank(f, u, v, x, y, z, 4, 2));
            paint(LINK_B, (f, u, v, x, y, z) -> f >= FRONT ? 0 : flank(f, u, v, x, y, z, 3.5f, 4));
            paint(HEAD, (f, u, v, x, y, z) -> {
                if (f < TOP) {
                    float ez = z - 4.4f, ey = y - 2.1f;
                    if (Math.abs(ez) < 1.6f && Math.abs(ey) < 1.1f) return Math.abs(ez) < 0.6f ? 0 : GLOW + 2; // вузька зіниця
                    if (y < 0) return u % 2 == 0 ? PLATE + 3 : 0; // верхні зуби
                    return y > 3 ? 3 : 1 + (hash(u, v, f) > 0.6f ? 1 : 0);
                }
                if (f == FRONT) return v == 4 ? u % 2 == 0 ? PLATE + 3 : 0 : v == 2 && (u == 2 || u == 4) ? GLOW : 2;
                return f == BOTTOM ? GLOW : u == 3 ? 4 : hash(u, v, 3) > 0.6f ? 2 : 1;
            });
            paint(JAW, (f, u, v, x, y, z) -> f == TOP ? GLOW + (z < 4 ? 1 : 0) : f == BOTTOM ? PLATE + 1 : f != BACK && v == 0 ? u % 2 == 1 ? PLATE + 3 : 0 : 1);
            paint(FIN, (f, u, v, x, y, z) -> y / 6 > 0.55f + 0.42f * sin(z / 8 * PI) ? -1 : web(f, y / 6, u, 3));
            paint(KEEL, (f, u, v, x, y, z) -> -y / 4 > 0.5f + 0.45f * sin(z / 8 * PI) ? -1 : web(f, -y / 4, u, 5));
            paint(FRILL, (f, u, v, x, y, z) -> {
                float a = -z / 7;
                return Math.abs(y) > 1.4f + 4 * a || a > 0.78f && v % 3 == 1 ? -1 : web(f, a, v, 7);
            });
            paint(TAIL, (f, u, v, x, y, z) -> {
                float a = -z / 9;
                return Math.abs(y) > 5 * (1 - a * a * 0.9f) || a > 0.85f && v % 2 == 0 ? -1 : web(f, Math.max(a, Math.abs(y) / 5), v, 9);
            });
        }
    }

    /** Точка хребта за s блоків від голови назад. */
    interface Spine {
        float[] at(float s);
    }

    private final Spine spine;
    /** Паща; приголомшена; напрям голови, у радіанах, і чи слухатись його замість хребта. */
    float gape, dim, yaw, pitch;

    Eel(Spine spine, float time) {
        super(Hide.FUR[Hide.EEL], Hide.LIGHT[Hide.EEL], Hide.STEEL[Hide.EEL], Skin.SLAB);
        this.spine = spine;
        this.time = time;
    }

    private float[] frame(float s, float thick) {
        float e = 0.3f;
        float[] at = spine.at(s), a = spine.at(s + e), b = spine.at(Math.max(0, s - e)), f = {b[0] - a[0], b[1] - a[1], b[2] - a[2]};
        norm(f);
        float[] x = {f[2], 0, -f[0]};
        if (x[0] * x[0] + x[2] * x[2] < 0.004f) x[0] = 1; // пливе прямовисно
        norm(x);
        // Боком лягає в поворот, як усе, що плаває
        float[] l = spine.at(s + 1.2f), r = spine.at(Math.max(0, s - 1.2f));
        float turn = (at[0] - l[0]) * (r[2] - at[2]) - (at[2] - l[2]) * (r[0] - at[0]), roll = clamp(Math.abs(turn) * 0.9f) * 0.55f * Math.signum(turn) + 0.5f * dim * sin(time * 0.2f + s);
        float[] y = {f[1] * x[2] - f[2] * x[1], f[2] * x[0] - f[0] * x[2], f[0] * x[1] - f[1] * x[0]};
        float c = cos(roll), k = sin(roll);
        float[] m = new float[12];
        for (int i = 0; i < 3; i++) {
            m[i * 4] = (x[i] * c + y[i] * k) * SIZE * thick;
            m[i * 4 + 1] = (y[i] * c - x[i] * k) * SIZE * thick;
            m[i * 4 + 2] = f[i] * SIZE;
            m[i * 4 + 3] = at[i];
        }
        return m;
    }

    static float thick(float t) {
        return 0.86f + 0.34f * sin(clamp(t * 1.7f) * PI) - 0.6f * t * t;
    }

    void draw(Cast cast, Drops drip) {
        c = cast;
        drops = drip;
        float[] o = spine.at(0);
        float[] head = mul(place(o[0], o[1], o[2], pitch, 0, yaw), new float[]{1.42f, 0, 0, 0, 0, 1.42f, 0, 0, 0, 0, 1.42f, 0});
        float snap = 0.1f + 0.62f * gape;
        box(Skin.HEAD, mul(head, place(0, 0, -1 * P, -0.42f * gape, 0, 0)), 0, VEINS);
        box(Skin.JAW, mul(head, place(0, -0.4f * P, -0.6f * P, snap, 0, 0)), 0, VEINS);
        for (int i = 0; i < 2; i++) {
            float side = i == 0 ? 1 : -1, open = 0.35f + 0.75f * gape + 0.12f * sin(time * 0.13f), curl = sin(time * 0.1f + i);
            box(Skin.FRILL, mul(head, place(side * 3.6f * P, 0.8f * P, -1.4f * P, 0, i * PI, side * -open)), 0, VEINS | THIN);
            soft(Skin.BARB, 2, 3, 0, VEINS, z -> mul(head, place((side * 2.6f - side * z * 0.35f) * P, (-1.6f + 0.05f * z * z * curl) * P, (7 + z * 0.5f) * P, 0.3f, 0, side * (1.9f + 0.2f * sin(time * 0.09f + z * 0.4f)))));
        }
        float from = 0.12f;
        for (int i = 0; i < LINKS; i++) {
            float t = i / (float) LINKS, a = from + i * LINK;
            Hide.Box b = i == 0 ? Skin.NECK : i % 2 == 1 ? Skin.LINK_A : Skin.LINK_B;
            float[] hi = frame(a, thick(t)), lo = frame(a + LINK, thick(t + 1f / LINKS));
            float back = b.z1 * P;
            for (int r = 0; r < 12; r += 4) hi[r + 3] -= hi[r + 2] * back; // передня грань стоїть у своїй точці
            for (int f = 0; f < 4; f++) side(b, f, b.x0, b.y0, b.z0, b.x1, b.y1, b.z1, lo, hi, 2, 0, VEINS);
            float ripple = 0.35f * sin(time * 0.17f - i * 0.8f);
            for (int f = 0; f < 2; f++) {
                Hide.Box fin = f == 0 ? Skin.FIN : Skin.KEEL;
                float y = (f == 0 ? 3.4f : -3.2f) * P;
                float[] p = mul(hi, place(0, y, 0, 0, ripple, 0)), q = mul(lo, place(0, y, 0, 0, 0.35f * sin(time * 0.17f - (i + 1) * 0.8f), 0));
                for (int k = 0; k < 2; k++) side(fin, k, fin.x0, fin.y0, fin.z0, fin.x1, fin.y1, fin.z1, q, p, 2, 0, VEINS | THIN);
            }
        }
        box(Skin.TAIL, frame(from + LINKS * LINK, 0.62f), 0, VEINS | THIN);
        for (int i = 0; i < 16; i++) {
            float t = (time * (0.016f + 0.008f * hash(i, 1, 3)) + hash(i, 2, 3)) % 1, s = LINKS * LINK * hash(i, 4, (int) (time * 0.016f + hash(i, 2, 3)));
            float[] p = spine.at(s);
            drop(p[0] + (hash(i, 5, 9) - 0.5f) * 0.5f, p[1] + 0.35f + 1.5f * t, p[2] + (hash(i, 6, 9) - 0.5f) * 0.5f, 0, -0.2f - 0.3f * t, 0, 1.5f * (0.4f + hash(i, 7, 2)) * (1 - t), i % 3 == 0);
        }
    }
}
