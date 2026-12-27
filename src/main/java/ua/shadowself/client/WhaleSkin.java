package ua.shadowself.client;

/** Шкура кита-тіні: ніч із сузірʼями на спині, світна течія вздовж боків і бліде смугасте черево. Піксель тут - чверть блока. */
final class WhaleSkin extends Hide {
    private static final Sheet SHEET = new Sheet();

    // Уперед - z; середина кита в нулі
    static final Box BODY = SHEET.box(-7.5f, -6.5f, -8, 15, 13, 16), HEAD = SHEET.box(-7, -4, 8, 14, 10, 16), JAW = SHEET.box(-6, -7, 7, 12, 3, 16);
    static final Box LOIN = SHEET.box(-6, -5, -21, 12, 10, 13), STEM = SHEET.box(-4, -3.5f, -32, 8, 7, 11), TIP = SHEET.box(-2.5f, -2, -41, 5, 4, 9);
    static final Box[] FLUKE = {SHEET.box(0, -0.5f, -7, 14, 1, 9), SHEET.box(-14, -0.5f, -7, 14, 1, 9)};
    static final Box[] FIN = {SHEET.box(0, -0.5f, -3, 9, 1, 7), SHEET.box(-9, -0.5f, -3, 9, 1, 7)}, END = {SHEET.box(0, -0.5f, -3, 9, 1, 6), SHEET.box(-9, -0.5f, -3, 9, 1, 6)};
    static final Box DORSAL = SHEET.box(-0.5f, 0, -3, 1, 3, 5), SLAB = SHEET.box(-2, -2, -2, 4, 4, 4);

    WhaleSkin() {
        this(WHALE);
    }

    WhaleSkin(int kind) {
        super(kind);
        sparks = true;
        grain(SLAB);
        flow(0);
    }

    static int rows() {
        return SHEET.used();
    }

    /** z - уздовж усього тіла, high - півтіла в цьому місці. */
    private int hide(int f, int u, int v, float x, float y, float z, float high, float mid) {
        float up = f == TOP ? 1 : f == BOTTOM ? -1 : (y - mid) / high;
        int i = Math.round(x * 2), k = Math.round(z);
        // Світна течія вздовж боку: тонка, вигинається й біжить до хвоста
        if (f < TOP) {
            float line = mid + 0.3f + 1.5f * sin(z * 0.19f + time * 0.03f) + 0.7f * sin(z * 0.47f - time * 0.021f) + (z > 6 ? Math.min(1, (z - 6) / 4) * 2.2f : 0);
            float off = Math.abs(y - line);
            if (off < 0.55f) return GLOW + (hash(k + (int) (time * 0.18f), 3, f) > 0.72f ? 2 : sin(z * 0.35f + time * 0.12f) > -0.2f ? 1 : 0);
            if (off < 1.1f && hash(k, (int) (y * 2), f + 4) > 0.8f) return GLOW;
        }
        // Сузірʼя: на спині густо, з боків рідше; кожна зірка мружиться у свій час
        if (f == TOP || f < TOP && up > 0.05f) {
            float star = hash(i, k, f * 7 + Math.round(y));
            if (star > (f == TOP ? 0.95f : 0.962f)) {
                float blink = sin(time * 0.05f + star * 900);
                return GLOW + (blink > 0.55f ? 2 : blink > -0.5f ? 1 : 0);
            }
        }
        if (f == BOTTOM || f < TOP && up < -0.42f) { // черево: світлі борозни
            int row = f == BOTTOM ? Math.round(x + 40) : Math.round(y + 40);
            return PLATE + (row % 2 == 0 ? 0 : f == BOTTOM ? 2 : 1) + (hash(i, k, 8) > 0.8f ? 1 : 0);
        }
        float t = time * 0.02f, q = sin(z * 0.24f + sin(y * 0.5f + x * 0.3f - t) * 1.4f + t) + sin(y * 0.4f - x * 0.33f + sin(z * 0.2f + t * 0.6f) * 1.3f);
        float w = 1 + 1.5f * up + (q > 1 ? 1 : q < -1 ? -0.8f : 0) + (hash(i / 2, Math.round(y), k / 2) - 0.5f) * 0.8f;
        return Math.max(0, Math.min(5, Math.round(w)));
    }

    /** Плавець чи лопать: темний, край світиться. along - від кореня до кінця, 0..1. */
    private int blade(int f, float along, float back, float z, int u, int v) {
        if (f != TOP && f != BOTTOM) return along > 0.4f ? GLOW + (hash(u, v, f + (int) (time * 0.06f)) > 0.6f ? 1 : 0) : 2;
        if (f == BOTTOM) return PLATE + (hash(u, v, 5) > 0.55f ? 1 : 0);
        float rib = sin(along * 9 + z * 0.7f - time * 0.05f);
        return rib > 0.86f ? GLOW : Math.max(0, Math.min(5, Math.round(1.2f + 1.6f * along + 0.8f * back + (hash(u, v, 21) - 0.5f) * 1.4f)));
    }

    @Override
    void flow(float time) {
        this.time = time;
        paint(BODY, (f, u, v, x, y, z) -> f >= FRONT ? 0 : hide(f, u, v, x, y, z, 6.5f, 0));
        paint(HEAD, (f, u, v, x, y, z) -> {
            if (f < TOP) { // око: темна западина, у ній живе світло
                float ez = z - 12.5f, ey = y + 0.5f;
                if (Math.abs(ez) < 2.6f && Math.abs(ey) < 1.6f && Math.abs(ez) + Math.abs(ey) < 3.4f) return Math.abs(ez) < 1.1f && Math.abs(ey) < 0.6f ? GLOW + (ez > -0.5f && ez < 0.5f ? 2 : 1) : 0;
                if (v == 9) return 0; // рот
            }
            if (f == BOTTOM) return 0;
            if (f == BACK) return 0;
            if (f == FRONT) return v == 9 ? 0 : hash(u, v, 61) > 0.93f ? GLOW + 1 : Math.max(0, Math.min(5, Math.round(2.9f - v * 0.3f + (hash(u / 2, v / 2, 62) - 0.5f) * 1.4f)));
            if (f == TOP && Math.abs(x) < 1.1f && z > 10 && z < 12) return GLOW + 2; // дихало
            return hide(f, u, v, x, y, z, 5.5f, 1);
        });
        paint(JAW, (f, u, v, x, y, z) -> f == TOP ? 0 : f == BACK ? 0 : f == BOTTOM ? PLATE + (Math.round(x + 40.5f) % 2 == 0 ? 0 : 2) + (hash(u, v, 9) > 0.8f ? 1 : 0) : PLATE + (f == FRONT ? u % 2 : v % 2) + (v == 0 ? 1 : 0));
        paint(LOIN, (f, u, v, x, y, z) -> f == FRONT ? 0 : hide(f, u, v, x, y, z, 5, 0));
        paint(STEM, (f, u, v, x, y, z) -> f == FRONT ? 0 : hide(f, u, v, x, y, z, 3.5f, 0));
        paint(TIP, (f, u, v, x, y, z) -> f == FRONT ? 0 : hide(f, u, v, x, y, z, 2, 0));
        for (int s = 0; s < 2; s++) {
            paint(FLUKE[s], (f, u, v, x, y, z) -> {
                float a = Math.abs(x) / 14, b = (z + 7) / 9;
                if ((f == TOP || f == BOTTOM) && (b > 1.12f - 0.55f * a * a || b < 0.42f * (1 - a) * (1 - a) + (a > 0.85f ? 0.2f : 0))) return -1; // серп хвоста
                return f == TOP || f == BOTTOM ? blade(f, a, 1 - b, z, u, v) : -1;
            });
            paint(FIN[s], (f, u, v, x, y, z) -> f == LEFT || f == RIGHT ? -1 : blade(f, Math.abs(x) / 18, 1 - (z + 3) / 7, z, u, v));
            paint(END[s], (f, u, v, x, y, z) -> {
                float a = Math.abs(x) / 9, b = (z + 3) / 6;
                if ((f == TOP || f == BOTTOM) && b > 1.15f - 0.75f * a * a) return -1;
                return f == TOP || f == BOTTOM ? blade(f, 0.5f + a * 0.5f, 1 - b, z, u, v) : -1;
            });
        }
        paint(DORSAL, (f, u, v, x, y, z) -> f < TOP && v < 1 + u / 2 - 1 ? -1 : f < TOP && v == Math.max(0, u / 2) ? GLOW + 1 : 2 + (hash(u, v, 31) > 0.6f ? 1 : 0));
    }
}
