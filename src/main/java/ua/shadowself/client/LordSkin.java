package ua.shadowself.client;

/** Шкура Володаря розломів: обсидіанова рідина, а поверх неї старе золото. */
final class LordSkin extends Hide {
    private static final Sheet SHEET = new Sheet();

    /** Шолом із двох половин: у третій фазі вони розходяться. */
    static final Box HELM_R = SHEET.box(-4, -0.5f, -4, 4, 9, 8), HELM_L = SHEET.box(0, -0.5f, -4, 4, 9, 8);
    static final Box CUIRASS = SHEET.box(-6, -8, -3.5f, 12, 9, 7), BELLY = SHEET.box(-3.5f, -13, -2.25f, 7, 5, 4.5f), COLLAR = SHEET.box(-5, -1, -4, 10, 3, 8);
    static final Box UPPER = SHEET.box(-2.5f, -5, -2.5f, 5, 7, 5), GAUNT = SHEET.box(-3, -11, -3, 6, 8, 6), SLAB = SHEET.box(-4, -4, -4, 8, 8, 8);

    LordSkin() {
        super(LORD);
        sparks = true;
        still();
        flow(0);
    }

    private void still() {
        // Кована пластина: світла фаска згори й зліва, темна знизу, посередині рівне золото
        paint(SLAB, (f, u, v, x, y, z) -> {
            if (v == 0 || u == 0) return PLATE + 3;
            if (v == 7 || u == 7) return PLATE;
            return PLATE + (v == 1 || u == 1 ? 1 : hash(u / 2, v / 2, f + 60) > 0.72f ? 1 : 2);
        });
        for (Box b : new Box[]{HELM_R, HELM_L}) {
            boolean left = b == HELM_L;
            paint(b, (f, u, v, x, y, z) -> {
                float ax = Math.abs(x);
                if (f == (left ? RIGHT : LEFT)) return hash(u, v, 3) > 0.5f ? GLOW + 1 : GLOW; // злам: усередині палає
                if (f == BOTTOM) return 0;
                if (f == FRONT) {
                    if (v >= 3 && v <= 4 && ax > 0.8f && ax < 3.4f) return v == 4 && ax < 1.6f ? GLOW + 2 : GLOW + 1; // розкосі очниці
                    if (v == 2 && ax > 2.4f) return GLOW + 1;
                    if (ax < 0.9f) return v > 4 ? v % 2 == 0 ? 0 : GLOW : PLATE + 3; // ґрати на вустах і гребінь
                    if (v > 5 && ax < 2.6f) return v % 2 == 0 ? PLATE : 1;
                    return PLATE + (v == 0 ? 3 : ax > 3 ? 1 : 2) - (v == 5 ? 1 : 0);
                }
                boolean rim = v == 0 || v == 8 || f < TOP && (u == 0 || u == 4);
                if (f == TOP) return ax < 0.9f ? PLATE + 3 : PLATE + (v % 3 == 0 ? 1 : 2);
                return rim ? PLATE + 3 : u == 2 || v == 4 ? PLATE : PLATE + (v < 4 ? 2 : 1);
            });
        }
        paint(COLLAR, (f, u, v, x, y, z) -> f == BOTTOM ? 0 : f == TOP ? PLATE + 1 : v == 0 ? PLATE + 3 : v == 1 ? (u % 3 == 1 ? GLOW + 1 : PLATE + 1) : PLATE);
    }

    @Override
    void flow(float time) {
        this.time = time;
        float beat = 0.5f + 0.5f * sin(time * 0.09f);
        paint(CUIRASS, (f, u, v, x, y, z) -> {
            float far = (float) Math.sqrt(sq(x / 3.6f) + sq((y + 3.6f) / 3.6f));
            if (f == FRONT) {
                if (far < 0.8f) return -1; // розлом у грудях
                if (far < 1.05f) return PLATE + 3;
                if (far < 1.3f) return u % 2 == 0 ? PLATE + 1 : PLATE;
            }
            boolean trim = v == 0 || v == 8 || f < TOP && (u == 0 || u == 6) || (f == FRONT || f == BACK) && (u == 0 || u == 11);
            if (trim && f != TOP) return PLATE + 1 + (hash(u, v, f) > 0.5f ? 1 : 0);
            if (f == BACK && (u == 5 || u == 6)) return v % 2 == 0 ? PLATE + 2 : GLOW;
            return liquid(f, x, y + 14, z, f == TOP ? 1.2f : 0.8f + y * 0.05f, 0.2f, 0.09f, 61);
        });
        paint(BELLY, (f, u, v, x, y, z) -> f == FRONT && (u == 3 || u == 2 || u == 4) && v % 2 == 1 ? GLOW + (u == 3 ? 1 : 0) : liquid(f, x, y + 14, z, 0.5f, 0, 0.12f, 62));
        paint(UPPER, (f, u, v, x, y, z) -> v == 0 && f != TOP ? PLATE + 1 : liquid(f, x, y + 9, z, 0.8f + y * 0.06f, 0.2f, 0.1f, 63));
        paint(GAUNT, (f, u, v, x, y, z) -> {
            if (v == 0 || v == 7) return PLATE + 2 + (u % 2 == 0 ? 1 : 0);
            float crack = sin(x * 1.1f + sin(y * 0.8f + z) * 1.6f) + sin(z * 0.9f - y * 0.6f);
            if (Math.abs(crack) < 0.16f + 0.06f * beat) return GLOW + (hash(u, v + (int) (time * 0.1f), f) > 0.6f ? 1 : 0);
            return PLATE + (v == 1 || u == 0 ? 2 : v == 6 || u == 5 ? 0 : hash(u / 2 + f, v / 2, 7) > 0.7f ? 2 : 1);
        });
    }
}
