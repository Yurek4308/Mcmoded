package ua.shadowself.client;

/** Шкура тієї, що запалила перше світло: порцеляна, крізь яку просвічує полум'я, і сукня з розплавленого золота. */
final class FirstSkin extends Hide {
    private static final Sheet SHEET = new Sheet();

    static final Box FACE = SHEET.box(-4, 0, -4, 8, 8, 8), HAIR = SHEET.box(-4, 0, -4, 8, 8, 8);
    static final Box BUST = SHEET.box(-3.5f, -6, -2, 7, 6, 4), WAIST = SHEET.box(-2.5f, -10, -1.5f, 5, 4, 3), COLLAR = SHEET.box(-4, -1.5f, -2.5f, 8, 2, 5);
    static final Box HIP = SHEET.box(-3, -13, -2, 6, 3, 4), SKIRT = SHEET.box(-3.75f, -16, -2.75f, 7.5f, 3, 5.5f), FOLD = SHEET.box(-4.75f, -20, -3.75f, 9.5f, 4, 7.5f), HEM = SHEET.box(-6, -26, -5, 12, 6, 10);
    static final Box ARM = SHEET.box(-1.5f, -5, -1.5f, 3, 7, 3), FORE = SHEET.box(-1.5f, -10, -1.5f, 3, 5, 3), SLEEVE = SHEET.box(-2.5f, -9, -2.5f, 5, 4, 5), SLAB = SHEET.box(-4, -4, -4, 8, 8, 8);

    /** Чи розплющені очі: на спалаху вона дивиться. */
    boolean open;

    FirstSkin() {
        super(FIRST);
        sparks = true;
        still();
        flow(0);
    }

    static int rows() {
        return SHEET.used();
    }

    private void still() {
        grain(SLAB);
        paint(COLLAR, (f, u, v, x, y, z) -> f == BOTTOM ? 1 : v == 0 ? PLATE + 3 : u % 2 == 0 ? PLATE + 1 : PLATE + 2);
    }

    /** Золото, що повільно стікає сукнею: складки темніші, гребені світяться. */
    private int gown(int f, float x, float y, float z, float up, int seed) {
        if (f == BOTTOM) return GLOW + 1;
        float along = f < TOP ? z : x, t = time * 0.05f;
        float fold = sin(along * 1.25f + 0.5f * sin(y * 0.3f + t) + seed) + 0.35f * sin(along * 2.7f - y * 0.2f + seed);
        if (fold > 1.08f) return GLOW + (hash(Math.round(along * 2), Math.round(y + time * 0.12f), seed) > 0.55f ? 2 : 1);
        return Math.max(0, Math.min(5, Math.round(2.4f + 1.5f * fold + up + (hash(Math.round(along * 2), Math.round(y * 2), seed + 4) - 0.5f) * 0.9f)));
    }

    @Override
    void flow(float time) {
        this.time = time;
        paint(FACE, (f, u, v, x, y, z) -> {
            if (f == FRONT) {
                boolean eye = u == 1 || u == 2 || u == 5 || u == 6;
                if (v == 4 && eye) return open ? GLOW + 2 : 0;
                if (v == 5 && (u == 1 || u == 6)) return open ? GLOW + 1 : 4; // сльоза світла
                if (v == 5 && (u == 2 || u == 5)) return GLOW + (hash(u, (int) (time * 0.04f), 5) > 0.5f ? 1 : 2);
                if (v == 6 && (u == 3 || u == 4)) return 1;
                if (v == 1 && (u == 3 || u == 4)) return GLOW + 2;
                return v < 2 ? 4 : 5;
            }
            // Тріщини порцеляни
            float crack = sin(x * 0.9f + sin(y * 0.8f + z) * 1.5f) + sin(z * 0.9f - y * 0.7f);
            return Math.abs(crack) < 0.14f ? GLOW + 1 : f == TOP ? 5 : 4;
        });
        paint(HAIR, (f, u, v, x, y, z) -> {
            if (f == BOTTOM) return -1;
            if (f == FRONT) return v < 2 || v < 5 && (u == 0 || u == 7) ? hair(u, v, 9) : -1;
            if (f < TOP) return z > 2 && v > 4 ? -1 : hair(Math.round(z), v, 11);
            return hair(u, v, 12);
        });
        paint(BUST, (f, u, v, x, y, z) -> gown(f, x, y, z, 0.6f, 3));
        paint(WAIST, (f, u, v, x, y, z) -> f == FRONT && u == 2 ? GLOW + (v % 2) + 1 : v == 0 ? PLATE + 3 : v == 3 ? PLATE + 2 : gown(f, x, y, z, 0.2f, 3));
        paint(HIP, (f, u, v, x, y, z) -> gown(f, x * 0.8f, y, z * 0.8f, 0.4f, 4));
        paint(SKIRT, (f, u, v, x, y, z) -> gown(f, x * 0.7f, y, z * 0.7f, 0.2f, 4));
        paint(FOLD, (f, u, v, x, y, z) -> gown(f, x * 0.65f, y, z * 0.65f, 0.1f, 4));
        paint(HEM, (f, u, v, x, y, z) -> {
            if (f == TOP) return 3;
            if (f != BOTTOM && v == 5 && hash(u, f, 17) > 0.45f + 0.25f * sin(time * 0.07f + u)) return -1; // поділ тане
            return v >= 4 && f != BOTTOM ? GLOW + (hash(u, v + (int) (time * 0.1f), f) > 0.5f ? 1 : 0) : gown(f, x * 0.6f, y, z * 0.6f, 0, 4);
        });
        for (Box b : new Box[]{ARM, FORE}) paint(b, (f, u, v, x, y, z) -> {
            float crack = sin(y * 0.8f + x * 1.4f + sin(z * 1.2f) * 1.3f);
            return Math.abs(crack) < 0.12f ? GLOW + 1 : f == BOTTOM ? 5 : 4 + (hash(u, v, f + 21) > 0.5f ? 1 : 0);
        });
        paint(SLEEVE, (f, u, v, x, y, z) -> f == TOP ? 3 : f == BOTTOM ? GLOW + 1 : v == 3 ? PLATE + 3 : gown(f, x, y, z, 0.4f - v * 0.1f, 6));
    }

    private int hair(int u, int v, int seed) {
        float n = sin(u * 1.9f + seed) + 0.6f * sin(u * 0.8f + v * 0.35f - time * 0.04f);
        return n > 1.05f ? GLOW + (hash(u, v + (int) (time * 0.08f), seed) > 0.6f ? 2 : 1) : Math.max(1, Math.min(5, Math.round(3 + 1.3f * n)));
    }
}
