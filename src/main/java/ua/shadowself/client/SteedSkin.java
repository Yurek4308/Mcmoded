package ua.shadowself.client;

/** Шкура скакуна на ванільних коробках коня. */
final class SteedSkin extends Hide {
    private static final Sheet SHEET = new Sheet();

    // Ванільні розміри до пікселя; шия, голова й грива - від основи шиї, нога - від плеча, хвіст - від крупа
    static final Box BODY = SHEET.box(-5, 11, -10, 10, 10, 22), TACK = SHEET.box(-5, 11, -10, 10, 10, 22), CORE = SHEET.box(-4, 12, -9, 8, 8, 20);
    static final Box NECK = SHEET.box(-2.05f, -6, -5, 4.1f, 12, 7), HEAD = SHEET.box(-3, 6, -5, 6, 5, 7), MUZZLE = SHEET.box(-2, 6, 2, 4, 5, 5), EAR = SHEET.box(-1, 0, -0.5f, 2, 3, 1);
    static final Box BRIDLE = SHEET.box(-3, 6, -5, 6, 5, 7), NOSE = SHEET.box(-2, 6, 2, 4, 5, 5), MASK = SHEET.box(-3, 6, -5, 6, 5, 7);
    static final Box MANE = SHEET.box(-1, -5, -7, 2, 16, 2), TAIL = SHEET.box(-1.5f, -5, -1.5f, 3, 5, 3);
    static final Box[] LEG = {SHEET.box(-2, -8, -2, 4, 8, 4), SHEET.box(-2, -8, -2, 4, 8, 4), SHEET.box(-2, -8, -2, 4, 8, 4), SHEET.box(-2, -8, -2, 4, 8, 4)};
    static final Box SLAB = SHEET.box(-4, -4, -4, 8, 8, 8);

    private final int stage;

    SteedSkin(int stage) {
        super(stage);
        this.stage = stage;
        sparks = stage == 2;
        still();
        flow(0);
    }

    private int body(int face, float x, float y, float z) {
        float up = face == TOP ? 1.15f : face == BOTTOM ? -0.25f : (y - 11) / 10;
        // Груди й круп опукліші за бік: туди падає більше світла
        float bulge = face < TOP ? 0.45f * (float) Math.exp(-sq((z - 7) / 3.5f) - sq((y - 17) / 3)) + 0.5f * (float) Math.exp(-sq((z + 5.5f) / 3.5f) - sq((y - 17.5f) / 3)) : 0;
        return liquid(face, x, y, z, up, bulge * 1.6f, 0.1f, 3);
    }

    @Override
    void flow(float time) {
        this.time = time;
        paint(BODY, (f, u, v, x, y, z) -> body(f, x, y, z));
        paint(CORE, (f, u, v, x, y, z) -> hash(Math.round(x + z) / 2, Math.round(y - time * 0.12f) / 2, f + (int) (time * 0.06f)) > 0.42f ? GLOW + 1 : GLOW);
        paint(NECK, (f, u, v, x, y, z) -> liquid(f, x, y + 18, z + 14, 0.35f + 0.05f * y, 0.1f, 0.1f, 9));
        paint(HEAD, (f, u, v, x, y, z) -> {
            if (f < TOP && v == 1 && (u == 1 || u == 2)) return GLOW + (u == 1 ? 1 : 2); // око: зіниця спереду
            if (f < TOP && v == 0 && (u == 1 || u == 2)) return 0;
            return liquid(f, x, y + 18, z + 14, f == TOP ? 1.1f : f == BOTTOM ? -0.2f : (y - 5) / 5, 0.35f, 0.03f, 11);
        });
        paint(MUZZLE, (f, u, v, x, y, z) -> {
            if (f == FRONT && v == 2 && (u == 0 || u == 3)) return GLOW; // ніздрі
            if (f < TOP && v == 3 && u < 3) return 0; // рот
            return liquid(f, x, y + 18, z + 14, f == TOP ? 1.05f : f == BOTTOM ? -0.2f : (y - 5) / 5.5f, 0.3f, 0.03f, 12);
        });
        for (int i = 0; i < 4; i++) {
            int seed = 20 + i * 3;
            paint(LEG[i], (f, u, v, x, y, z) -> {
                if (f == BOTTOM) return -1;
                // Шкура внизу стікає патьоками різної довжини, під ними вже гладка рідина
                if (-y > 5.6f + 2.2f * hash(u, f, seed) + 0.7f * sin(time * 0.06f + u * 2.3f + f * 1.7f + seed)) return -1;
                return liquid(f, x, y + 11 - time * 0.02f, z + seed, 0.75f + 0.09f * y, 0.15f, 0.13f, seed);
            });
        }
    }

    /** Те, що не тече: вуха, волосся, сідло, вуздечка, обладунок. */
    private void still() {
        paint(EAR, (f, u, v, x, y, z) -> f == FRONT && v > 0 ? GLOW + (v == 1 ? 1 : 0) : v == 0 ? 4 : 3);
        paint(MANE, (f, u, v, x, y, z) -> {
            return hair(u + f * 2, v, 40, 0.75f);
        });
        paint(TAIL, (f, u, v, x, y, z) -> f != TOP && v > 2 && hash(u, f, 14) > 0.75f - 0.25f * (v - 2) ? -1 : hair(u + f * 3, v, 42, 0.8f - 0.05f * v));
        grain(SLAB);
        paint(TACK, (f, u, v, x, y, z) -> tack(f, u, v));
        paint(BRIDLE, (f, u, v, x, y, z) -> f < TOP && (u == 4 || v == 3 && u < 4) || (f == TOP || f == BOTTOM) && v == 4 ? PLATE + (f < TOP && u == 4 && v == 3 ? 3 : 1) : -1);
        paint(NOSE, (f, u, v, x, y, z) -> f < TOP && u == 2 || (f == TOP || f == BOTTOM) && v == 2 || f < TOP && v == 3 && u > 2 ? PLATE + (f < TOP && u == 2 && v == 3 ? 3 : 1) : -1);
        paint(MASK, (f, u, v, x, y, z) -> {
            if (stage != 1) return -1;
            if (f == TOP) return PLATE + (v == 0 ? 3 : u == 0 || u == w(MASK) - 1 ? 1 : 2);
            if (f == FRONT) return v < 2 ? PLATE + 2 - v : -1;
            return f < TOP && (v == 0 || v == 1 && u > 3) ? PLATE + 1 : -1;
        });
    }

    private static int w(Box b) {
        return b.w;
    }

    private int hair(int u, int v, int seed, float up) {
        float n = hash(u, 0, seed);
        if (n > 0.82f && hash(u, v / 3, seed) > 0.5f) return GLOW;
        return Math.max(0, Math.min(5, Math.round(0.8f + 1.7f * up + (n - 0.5f) * 2.6f)));
    }

    /** Сідло з попругою, а в хижака ще й кістяні пластини на плечах і крупі. Сідло лежить над серединою спини. */
    private int tack(int f, int u, int v) {
        int along = f < TOP ? u : v, s = along - 8; // 0..8 - довжина сідла
        if (s >= 0 && s < 9) {
            if (f == TOP) return s == 0 || s == 8 ? PLATE : u < 2 || u > 7 ? PLATE + 1 : s == 1 || s == 7 ? PLATE + 2 : 2;
            if (f < TOP) {
                if (v < 4) return v == 3 || s == 0 || s == 8 ? PLATE + 1 : 3;
                if (v == 4) return s > 0 && s < 8 ? PLATE : -1;
                return s == 4 ? PLATE + (v == 7 ? 3 : 0) : -1;
            }
            if (f == BOTTOM) return s == 4 ? PLATE : -1;
        }
        if (stage != 1) return -1;
        int chip = hash(u, v, f + 31) > 0.72f ? 1 : 0;
        if (f == FRONT) return v > 2 && v < 8 && !(v > 5 && (u < 2 || u > 7)) ? (u == 4 || u == 5) && v == 4 ? GLOW + 1 : PLATE + (u == 0 || u == 9 ? 0 : 1) + (v == 3 ? 1 : 0) + chip : -1;
        if (f == BACK) return v < 4 ? PLATE + 1 + (v == 0 ? 1 : 0) + chip * (v % 2) : -1;
        if (f < TOP) {
            if (u < 7) { // плече: край скошений до сідла
                int low = u < 2 ? 7 : 6 - (u + 1) / 2;
                return v < low ? PLATE + (v == low - 1 ? 0 : 1 + (v == 0 ? 1 : 0) + chip) : -1;
            }
            if (u > 16) {
                int k = u - 17, low = 3 + (k + 1) / 2 + (k == 4 ? -1 : 0);
                return v < low ? PLATE + (v == low - 1 ? 0 : 1 + (v == 0 ? 1 : 0) + chip) : -1;
            }
            return -1;
        }
        if (f == TOP && (along < 7 || along > 16)) return u == 0 || u == 9 ? PLATE + 2 : u == 1 || u == 8 ? PLATE + 1 : along % 3 == 1 && u > 2 && u < 7 ? PLATE + 1 + chip : -1;
        return -1;
    }
}
