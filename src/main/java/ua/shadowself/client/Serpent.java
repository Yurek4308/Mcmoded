package ua.shadowself.client;

/** Морський вуж Безодні: дугою виринає з чорного моря й пірнає назад. Довге тіло з коробок на гнучкому хребті. Чиста математика. */
final class Serpent extends Brush {
    /** Скільки світу в одному пікселі шкури: чверть блока, як у кита. */
    static final float SIZE = 3;
    static final int LINKS = 17;
    static final float LINK = 9;

    static final class Skin extends Hide {
        private static final Sheet SHEET = new Sheet();
        static final Box HEAD = SHEET.box(-4, -2, -2, 8, 6, 12), JAW = SHEET.box(-3.5f, -4, -1, 7, 2, 10), LINK_A = SHEET.box(-4, -4, 0, 8, 8, 9), LINK_B = SHEET.box(-3.5f, -3.5f, 0, 7, 7, 9);
        static final Box FIN = SHEET.box(-0.5f, 0, 0, 1, 6, 9), GILL = SHEET.box(0, -4, -9, 1, 8, 9), TAIL = SHEET.box(-0.5f, -5, -10, 1, 10, 10), SLAB = SHEET.box(-2, -2, -2, 4, 4, 4);

        Skin() {
            super(SERPENT);
            sparks = true;
            grain(SLAB);
            flow(0);
        }

        private int scale(int f, int u, int v, float y, float z, float high) {
            if (f == BOTTOM || f < TOP && y < -high * 0.45f) return PLATE + (Math.round(z) % 3 == 0 ? 0 : hash(u, v, 5) > 0.7f ? 3 : 2);
            if (f < TOP && Math.abs(y - high * 0.1f) < 0.55f) return GLOW + (sin(z * 0.7f - time * 0.16f) > 0.2f ? 2 : 1);
            int row = Math.floorMod(u + (v % 2 == 0 ? 0 : 2), 4);
            float w = (f == TOP ? 0.8f : 1.8f + y * 0.22f) + (row == 0 ? 1.4f : 0) + 0.6f * sin(z * 0.5f + time * 0.05f);
            return hash(u, v, f) > 0.97f ? GLOW : Math.max(0, Math.min(5, Math.round(w)));
        }

        private int web(int f, float tall, int u, int v) {
            if (f > RIGHT) return -1;
            return u % 3 == 0 ? 1 : tall > 0.75f ? GLOW + (sin(u * 0.9f + time * 0.1f) > 0 ? 2 : 1) : tall > 0.5f ? GLOW : 2;
        }

        @Override
        void flow(float time) {
            this.time = time;
            paint(LINK_A, (f, u, v, x, y, z) -> f >= FRONT ? 0 : scale(f, u, v, y, z, 4));
            paint(LINK_B, (f, u, v, x, y, z) -> f >= FRONT ? 0 : scale(f, u, v, y, z, 3.5f));
            paint(HEAD, (f, u, v, x, y, z) -> {
                if (f < TOP) {
                    float ez = z - 4.5f, ey = y - 1.4f;
                    if (Math.abs(ez) < 2 && Math.abs(ey) < 1.1f) return Math.abs(ez) < 0.6f ? 0 : GLOW + 2;
                    if (y < -1) return u % 2 == 0 ? PLATE + 3 : 0; // зуби
                }
                if (f == FRONT) return v == 1 && (u == 2 || u == 5) ? GLOW : v == 5 ? u % 2 == 0 ? PLATE + 3 : 0 : 2;
                return f == BOTTOM ? 0 : scale(f, u, v, y + 1, z, 4);
            });
            paint(JAW, (f, u, v, x, y, z) -> f == TOP ? GLOW : f == BOTTOM ? PLATE + 2 : f != BACK && v == 0 && u % 2 == 1 ? PLATE + 3 : PLATE + 1);
            paint(FIN, (f, u, v, x, y, z) -> v < 3 - 3 * sin(z / 9 * PI) ? -1 : web(f, y / 6, u, v));
            paint(GILL, (f, u, v, x, y, z) -> {
                float a = -z / 9;
                return Math.abs(y) > 1 + 3.2f * a || a > 0.8f && v % 3 == 1 ? -1 : f > RIGHT ? -1 : v % 3 == 0 ? 1 : a > 0.7f ? GLOW + 1 : a > 0.4f ? GLOW : 2;
            });
            paint(TAIL, (f, u, v, x, y, z) -> {
                float a = -z / 10, cut = 1.2f + 4 * a;
                return Math.abs(y) > cut || a > 0.55f && Math.abs(y) < (a - 0.55f) * 8 ? -1 : f > RIGHT ? -1 : v % 3 == 1 ? 1 : a > 0.6f ? GLOW + 1 : 2;
            });
        }
    }

    /** Хребет: точка за s блоків від голови назад, у блоках. */
    interface Spine {
        float[] at(float s);
    }

    private final Spine spine;
    float gape;

    Serpent(Spine spine, float time) {
        super(Hide.FUR[Hide.SERPENT], Hide.LIGHT[Hide.SERPENT], Hide.STEEL[Hide.SERPENT], Skin.SLAB);
        this.spine = spine;
        this.time = time;
    }

    static float length() {
        return (LINKS * LINK + 10) * SIZE * P;
    }

    private float[] frame(float s, float thick) {
        float e = 0.5f;
        float[] at = spine.at(s), a = spine.at(s + e), b = spine.at(s - e), f = {b[0] - a[0], b[1] - a[1], b[2] - a[2]};
        norm(f);
        // Верх - туди, куди вигнута дуга, але не догори ногами
        float[] x = {f[2], 0, -f[0]};
        norm(x);
        float[] y = {f[1] * x[2] - f[2] * x[1], f[2] * x[0] - f[0] * x[2], f[0] * x[1] - f[1] * x[0]};
        float[] m = new float[12];
        for (int i = 0; i < 3; i++) {
            m[i * 4] = x[i] * SIZE * thick;
            m[i * 4 + 1] = y[i] * SIZE * thick;
            m[i * 4 + 2] = f[i] * SIZE;
            m[i * 4 + 3] = at[i];
        }
        return m;
    }

    void draw(Cast cast, Drops drip) {
        c = cast;
        drops = drip;
        float unit = SIZE * P;
        float[] head = frame(2 * unit, 1.12f);
        box(Skin.HEAD, head, 0, VEINS);
        box(Skin.JAW, mul(head, place(0, -1.6f * P, -1 * P, 0.12f + 0.5f * gape, 0, 0)), 0, VEINS);
        for (int i = 0; i < 2; i++) {
            float side = i == 0 ? 1 : -1;
            box(Skin.GILL, mul(head, place(side * 3.6f * P, 0.4f * P, 0, 0, i * PI, side * -(0.5f + 0.18f * sin(time * 0.12f)))), 0, VEINS | THIN);
        }
        for (int i = 0; i < LINKS; i++) {
            float t = (i + 0.5f) / LINKS, a = (4 + i * LINK) * unit, thick = 0.92f + 0.3f * sin(clamp(t * 1.5f) * PI) - 0.62f * t * t, next = 0.92f + 0.3f * sin(clamp((t + 1f / LINKS) * 1.5f) * PI) - 0.62f * sq(t + 1f / LINKS);
            Hide.Box b = i % 2 == 0 ? Skin.LINK_A : Skin.LINK_B;
            float[] lo = frame(a + LINK * unit, next), hi = frame(a, thick);
            float back = LINK * P;
            for (int r = 0; r < 12; r += 4) hi[r + 3] -= hi[r + 2] * back; // передня грань стоїть у своїй точці
            for (int f = 0; f < 4; f++) side(b, f, b.x0, b.y0, b.z0, b.x1, b.y1, b.z1, lo, hi, 2, 0, VEINS);
            if (i % 2 == 1 && i < LINKS - 2) box(Skin.FIN, mul(blend(lo, hi, 0.0f), place(0, 3.2f * P, 0, 0, 0, 0)), 0, VEINS | THIN);
        }
        box(Skin.TAIL, frame((4 + LINKS * LINK) * unit, 0.8f), 0, VEINS | THIN);
    }
}
