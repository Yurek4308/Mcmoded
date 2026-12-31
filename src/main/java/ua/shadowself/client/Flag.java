package ua.shadowself.client;

/** Стяг облоги: спис у калюжі, а на ньому рідке полотнище, яке майорить і рветься, коли його гризуть. Чиста математика. */
final class Flag extends Brush {
    static final class Skin extends Hide {
        private static final Sheet SHEET = new Sheet();
        static final Box CLOTH = SHEET.box(0, -13, -0.5f, 22, 13, 1), RAGS = SHEET.box(-1, -5, -0.5f, 2, 5, 1), PLAIN = SHEET.box(-4, -4, -4, 8, 8, 8);
        /** Наскільки полотнище ціле. */
        float whole = 1;

        Skin(int kind) {
            super(kind);
            grain(PLAIN);
            flow(0);
        }

        @Override
        void flow(float time) {
            this.time = time;
            paint(CLOTH, (f, u, v, x, y, z) -> {
                if (f == LEFT || f == RIGHT || f == TOP || f == BOTTOM) return -1;
                float tail = x > 13 ? Math.abs(y + 6.5f) / 6.5f - (22 - x) / 9 : -1; // роздвоєний кінець
                if (tail < 0 && x > 13) return -1;
                float torn = hash((int) x / 2, (int) (y + 13) / 2, 5);
                if (torn > 0.35f + whole * 0.7f || x > 6 + 17 * (0.35f + 0.65f * whole)) return -1;
                float cx = x - 7, cy = y + 6.5f, r = (float) Math.sqrt(cx * cx + cy * cy); // знак: око, що не заплющується
                if (Math.abs(cy) < 2.6f - 0.16f * cx * cx) return r < 1.2f ? 0 : GLOW + (r < 2 ? 2 : 1);
                if (y > -1.2f || y < -11.8f) return GLOW;
                return liquid(FRONT, x, y, 0, 0.55f + 0.02f * y, 0.3f, 0.05f, 7);
            });
            paint(RAGS, (f, u, v, x, y, z) -> f == TOP || y < -5 + 3 * hash(u, f, 9) ? -1 : GLOW + (v < 2 ? 0 : 1));
        }
    }

    /** Наскільки піднято; ціле; здригається від укусу. */
    float up, whole = 1, shake;
    int seed;

    Flag(float time, int kind) {
        super(Hide.FUR[kind], Hide.LIGHT[kind], Hide.STEEL[kind], Skin.PLAIN);
        this.time = time;
    }

    void draw(Cast cast, Drops drip) {
        c = cast;
        drops = drip;
        float lean = 0.05f * sin(time * 0.05f + seed) + 0.3f * shake * sin(time * 1.7f);
        float[] pole = place(0, 0, 0, 0.5f * lean, lean, 0);
        for (int i = 0; i < 5; i++) slab(pole, -1, i * 11, -1, 1, 11 + i * 11, 1, 3 + i);
        plain(pole, -1.4f, 20, -1.4f, 1.4f, 21.4f, 1.4f, Hide.PLATE + 3);
        float[] tip = mul(pole, place(0, 55 * P, 0, 0, 0, 0)); // вістря
        plain(tip, -1.7f, 0, -0.5f, 1.7f, 2, 0.5f, Hide.PLATE + 2);
        plain(tip, -1.1f, 2, -0.4f, 1.1f, 5, 0.4f, Hide.PLATE + 3);
        plain(tip, -0.5f, 5, -0.3f, 0.5f, 8, 0.3f, Hide.GLOW + 2);
        float high = mix(24, 53.5f, smooth(up)), open = 0.12f + 0.88f * smooth(up);
        for (int i = 0; i < 2; i++) box(Skin.RAGS, mul(tip, place((i == 0 ? 1.3f : -1.3f) * P, 0.4f * P, 0, 0.2f * sin(time * 0.13f + i), (i == 0 ? 0.25f : -0.25f) + 0.12f * sin(time * 0.11f + i * 2), 0)), 0, THIN | VEINS);
        // Полотнище хвилею: чим далі від древка, тим ширший помах
        cloth(pole, high, open);
        int n = many(5);
        for (int i = 0; i < n; i++) {
            float t = wrap(time * 0.018f + hash(i, 1, seed)), fall = t * 26, x = (4 + 14 * hash(i, 5, seed)) * open;
            float y = (high - 12) * P - fall * fall * 0.004f;
            if (y > 0.05f) drop(x * P, y, 0.12f * sin(time * 0.1f - x * 0.3f), 0, Math.min(0.12f, 0.02f + 0.01f * fall), 0, 0.6f * smooth(t * 4), i % 2 == 0);
        }
    }

    private void cloth(float[] pole, float high, float open) {
        Hide.Box b = Skin.CLOTH;
        int cuts = 8;
        for (int i = 0; i < cuts; i++) {
            float a = b.x1 * i / cuts, e = b.x1 * (i + 1) / cuts;
            for (int f = Hide.FRONT; f <= Hide.BACK; f++) side(b, f, a, b.y0, b.z0, e, b.y1, b.z1, sway(pole, a, high, open), sway(pole, e, high, open), 0, 0, THIN | VEINS);
        }
    }

    private float[] sway(float[] pole, float x, float high, float open) {
        float t = x / 22, w = time * 0.17f - t * 4.2f + seed;
        float[] m = mul(pole, place((1 + x * (open - 1)) * P, (high - 3 * t * t * (1.3f - open) - 14 * (1 - open) * t) * P, (2.6f * t * sin(w) + 1.2f * shake * sin(time * 2.1f - t * 6)) * P, 0, 0, 0.3f * t * cos(w)));
        return m;
    }
}
