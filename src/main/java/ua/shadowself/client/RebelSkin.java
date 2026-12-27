package ua.shadowself.client;

/** Тріщини, що проступають на бунтівній тіні: у першій фазі - волосинки, у третій під ними вже сама рідина. Лягають поверх темної шкури гравця. */
final class RebelSkin extends Hide {
    private static final Sheet SHEET = new Sheet();
    static final Box HEAD = SHEET.box(-4, 0, -4, 8, 8, 8), BODY = SHEET.box(-4, -12, -2, 8, 12, 4), ARM = SHEET.box(-2, -10, -2, 4, 12, 4), LEG = SHEET.box(-2, -12, -2, 4, 12, 4);
    static final Box SLAB = SHEET.box(-4, -4, -4, 8, 8, 8);

    private final int phase;

    RebelSkin(int phase) {
        super(REBEL);
        this.phase = phase;
        grain(SLAB);
        flow(0);
    }

    @Override
    void flow(float time) {
        this.time = time;
        paint(HEAD, (f, u, v, x, y, z) -> {
            if (f == FRONT) {
                if (v == 4 && (u == 1 || u == 2 || u == 5 || u == 6)) return GLOW + (u == 2 || u == 5 ? 2 : 1); // очі
                if (phase > 1 && v == 3 && (u == 1 || u == 6)) return GLOW + 1; // лихі брови
                if (phase > 1) { // вишкір від вуха до вуха
                    boolean gape = phase > 2;
                    if (v == 6 && u > 0 && u < 7) return u % 2 == 0 ? GLOW + 2 : gape ? 0 : GLOW + 1;
                    if (v == (gape ? 7 : 5) && (u == 1 || u == 6)) return GLOW + 1;
                    if (gape && v == 7 && u > 1 && u < 6) return u % 2 == 1 ? GLOW + 2 : 0;
                }
            }
            return crack(f, x, y + 13, z, 61);
        });
        paint(BODY, (f, u, v, x, y, z) -> {
            if (f == FRONT && phase > 1) { // груди розірвані навхрест
                float d = Math.min(Math.abs(x + y * 0.55f + 3.3f), Math.abs(x - y * 0.7f - 4.2f));
                if (d < 0.35f * phase && y < -1 && y > -9) return GLOW + (d < 0.28f ? 2 : 1);
            }
            return crack(f, x, y + 13, z, 62);
        });
        paint(ARM, (f, u, v, x, y, z) -> crack(f, x, y - 0.4f * phase, z, 63));
        paint(LEG, (f, u, v, x, y, z) -> crack(f, x, y, z, 64));
    }

    private int crack(int f, float x, float y, float z, int seed) {
        float t = time * 0.02f, q = sin(z * 0.62f + sin(y * 0.6f + x * 0.5f + seed) * 1.8f + seed) + sin(y * 0.58f - x * 0.62f + sin(z * 0.5f + seed) * 1.5f + 1.7f);
        float thin = phase == 1 ? 0.08f : phase == 2 ? 0.17f : 0.26f, a = Math.abs(q), pulse = 0.5f + 0.5f * sin(y * 0.6f - time * 0.17f);
        if (a < thin) return GLOW + (a < thin * 0.45f && pulse > 0.4f ? 1 : 0);
        if (a < thin * 1.8f) return 0;
        // Там, де шкура вже сповзла, видно рідину
        float gone = sin(x * 0.45f + y * 0.33f + seed + t) + sin(z * 0.6f - y * 0.41f + 2 - t);
        return phase > 1 && gone > (phase == 2 ? 1.15f : 0.35f) ? liquid(f, x, y + 4, z, 0.6f, 0.1f, 0.06f, seed) : -1;
    }
}
