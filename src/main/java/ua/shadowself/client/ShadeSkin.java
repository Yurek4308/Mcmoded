package ua.shadowself.client;

/** Шкури чужих тіней із розлому: усі четверо на одному аркуші. Координати - в осях кожної частини тіла. */
final class ShadeSkin extends Hide {
    private static final Sheet SHEET = new Sheet();

    // Переслідувач: вузький хижий череп, сухий тулуб, тонкі кінцівки
    static final Box SKULL = SHEET.box(-3, 0.5f, -4, 6, 6, 8), SNOUT = SHEET.box(-2, 0.8f, 4, 4, 3, 4), JAW = SHEET.box(-2, -1, -1, 4, 1, 6);
    static final Box LEAN = SHEET.box(-3.5f, -6, -2.5f, 7, 6, 5), WAIST = SHEET.box(-2.5f, -12, -1.5f, 5, 6, 3);
    static final Box THIN_ARM = SHEET.box(-1.5f, -5, -1.5f, 3, 7, 3), THIN_FORE = SHEET.box(-1.5f, -10, -1.5f, 3, 6, 3), THIN_LEG = SHEET.box(-1.75f, -7, -2, 3.5f, 7, 4);
    // Громило: груди-скеля з тріщиною, голова втоплена в плечі, кулаки більші за голову
    static final Box ROCK = SHEET.box(-7, -8, -4.5f, 14, 10, 9), BELLY = SHEET.box(-4.5f, -13, -3, 9, 5, 6), STUMP = SHEET.box(-3, 0, -3, 6, 5, 6);
    static final Box CLUB = SHEET.box(-4, -11, -4, 8, 8, 8), BOULDER = SHEET.box(-4, -2.5f, -4, 8, 5, 8), HEAVY_ARM = SHEET.box(-2.5f, -5, -2.5f, 5, 7, 5), HEAVY_LEG = SHEET.box(-3, -12, -3, 6, 12, 6);
    // Лучник: порожній каптур, вузький тулуб, накидка
    static final Box HOOD = SHEET.box(-4.5f, -0.5f, -4.5f, 9, 9, 9), SLIM = SHEET.box(-3, -11, -1.75f, 6, 11, 3.5f), MANTLE = SHEET.box(-5.5f, -3, -3, 11, 4, 6);
    // Вартовий: череп, ребра, під якими світиться осереддя
    static final Box MASK = SHEET.box(-4, 0, -4, 8, 8, 8), RIBS = SHEET.box(-4.5f, -9, -2.75f, 9, 9, 5.5f), HEART = SHEET.box(-3, -8, -1.75f, 6, 7, 3.5f), BONE_ARM = SHEET.box(-1.5f, -10, -1.5f, 3, 12, 3);
    static final Box SLAB = SHEET.box(-4, -4, -4, 8, 8, 8);

    ShadeSkin() {
        super(RIFT);
        still();
        flow(0);
    }

    private static final String[] RIB = {"bbbbbbbbb", "bb.b.b.bb", ".bbb.bbb.", "b...b...b", ".bbb.bbb.", "b...b...b", ".bb.b.bb.", "b.......b", ".........", "........."};

    private void still() {
        grain(SLAB);
        paint(MASK, (f, u, v, x, y, z) -> {
            if (f == FRONT) {
                if ((v == 3 || v == 4) && (u == 1 || u == 2 || u == 5 || u == 6)) return v == 4 && (u == 2 || u == 5) ? GLOW + 2 : GLOW + 1; // очниці
                if (v == 5 && (u == 3 || u == 4)) return 0; // ніс
                if (v == 7) return u % 2 == 0 ? PLATE + 3 : 0; // зуби
            }
            if (f < TOP && v > 5 && u > 3) return 1; // за щелепою вже темрява
            int crack = hash(u + f * 9, v, 71) > 0.86f ? -1 : 0;
            return PLATE + Math.max(0, Math.min(3, Math.round(1.4f + (f == TOP ? 0.7f : 0.9f - v * 0.22f) + (hash(u, v, f + 70) - 0.5f) * 1.2f) + crack));
        });
        paint(RIBS, (f, u, v, x, y, z) -> {
            if (f == TOP) return PLATE + 1 + (u == 4 ? 1 : 0);
            if (f == BOTTOM) return -1;
            if (f == BACK) return u == 4 ? PLATE + (v % 2 == 0 ? 2 : 0) : v % 2 == 0 && v < 8 ? PLATE + 1 : -1; // хребет
            if (f == FRONT) return RIB[v].charAt(u) == 'b' ? PLATE + 1 + (u == 4 || v == 0 ? 1 : 0) + (hash(u, v, 5) > 0.7f ? 1 : 0) : -1;
            return v % 2 == 0 && v < 8 ? PLATE + (v == 0 ? 2 : 1) : -1;
        });
    }

    @Override
    void flow(float time) {
        this.time = time;
        paint(SKULL, (f, u, v, x, y, z) -> {
            if (f == FRONT && v == 2 && (u < 2 || u > 3)) return GLOW + (u == 0 || u == 5 ? 1 : 2); // дві пари щілин
            if (f == FRONT && v == 1 && (u == 0 || u == 5)) return GLOW;
            if (f < TOP && v == 2 && u < 2) return GLOW + 1 - u;
            return liquid(f, x, y + 20, z, f == TOP ? 1.1f : y / 7, 0.25f, 0.05f, 31);
        });
        paint(SNOUT, (f, u, v, x, y, z) -> v == 2 && f != TOP && f != BOTTOM ? hash(u, f, 9) > 0.35f ? PLATE + 3 : 0 : liquid(f, x, y + 20, z, f == TOP ? 1.1f : 0.6f, 0.3f, 0.04f, 32));
        paint(JAW, (f, u, v, x, y, z) -> f == TOP ? u == 0 || u == 3 || v == 0 ? v % 2 == 0 ? PLATE + 3 : 0 : GLOW : liquid(f, x, y + 18, z, 0.3f, 0, 0.04f, 33));
        paint(LEAN, (f, u, v, x, y, z) -> liquid(f, x, y + 12, z, f == TOP ? 1.1f : 1 + y / 8, 0.2f + (f == FRONT && (u + v) % 3 == 0 ? 0.6f : 0), 0.1f, 34));
        paint(WAIST, (f, u, v, x, y, z) -> liquid(f, x, y + 12, z, 0.3f + (v % 2 == 0 ? 0.35f : 0), 0, 0.1f, 35)); // ребра під шкірою
        paint(THIN_ARM, (f, u, v, x, y, z) -> liquid(f, x, y + 8, z, f == TOP ? 1.1f : 0.8f + y * 0.05f, 0.1f, 0.1f, 36));
        paint(THIN_FORE, (f, u, v, x, y, z) -> v == 5 && f != BOTTOM ? GLOW : liquid(f, x, y + 8 - time * 0.02f, z, 0.6f, 0, 0.14f, 37));
        paint(THIN_LEG, (f, u, v, x, y, z) -> -y > 4.6f + 2 * hash(u, f, 38) && f != TOP ? -1 : liquid(f, x, y + 8 - time * 0.02f, z, 0.7f + y * 0.05f, 0, 0.1f, 38));

        float beat = 0.5f + 0.5f * sin(time * 0.12f);
        paint(ROCK, (f, u, v, x, y, z) -> {
            if (f == FRONT) { // розколина на грудях: усередині кипить
                float far = (float) Math.sqrt(sq(x / 3.6f) + sq((y + 2.5f) / 3.1f)) + 0.18f * sin(x * 2.1f + y * 1.3f);
                if (far < 0.62f) return GLOW + (far < 0.34f + 0.16f * beat ? 2 : 1);
                if (far < 0.95f) return hash(u, v, 41) > 0.4f ? GLOW : 0;
                if (far < 1.2f) return 0;
            }
            float crack = sin(x * 0.8f + sin(y * 0.9f + z) * 1.8f) + sin(z * 0.7f + y * 0.6f + 2);
            if (Math.abs(crack) < 0.12f && f != BOTTOM) return hash(u, v, f) > 0.3f ? GLOW : 0;
            return stone(f, u, v, 42, f == TOP ? 1.5f : 0.4f + (y + 8) * 0.12f);
        });
        paint(BELLY, (f, u, v, x, y, z) -> liquid(f, x, y + 14, z, 0.4f + 0.06f * (y + 13), 0, 0.13f, 43));
        paint(STUMP, (f, u, v, x, y, z) -> f == FRONT && v == 2 ? u == 0 || u == 5 ? 0 : GLOW + (u == 2 || u == 3 ? 2 : 1) : f == FRONT && v == 3 ? 0 : f < TOP && v == 2 && u == 0 ? GLOW : stone(f, u, v, 44, f == TOP ? 1.5f : 1.1f - v * 0.2f));
        paint(CLUB, (f, u, v, x, y, z) -> {
            float crack = sin(x * 0.9f + sin(y * 0.8f + z * 0.7f) * 1.7f + 1) + sin(z * 0.8f - y * 0.7f);
            if (Math.abs(crack) < 0.17f) return GLOW + (hash(u, v + (int) (time * 0.1f), f) > 0.7f ? 1 : 0);
            return stone(f, u, v, 45, f == TOP ? 1.3f : 0.5f + (y + 11) * 0.08f);
        });
        paint(BOULDER, (f, u, v, x, y, z) -> {
            float crack = sin(x * 0.8f + sin(z * 0.9f + y) * 1.6f + 2) + sin(z * 0.75f - y * 0.9f + 1);
            return Math.abs(crack) < 0.13f ? hash(u, v, f) > 0.25f ? GLOW : 0 : stone(f, u, v, 48, f == TOP ? 1.9f : 1 - v * 0.15f);
        });
        paint(HEAVY_ARM, (f, u, v, x, y, z) -> liquid(f, x, y + 8 - time * 0.02f, z, 0.6f, 0, 0.16f, 46));
        paint(HEAVY_LEG, (f, u, v, x, y, z) -> v > 6 ? stone(f, u, v, 47, v == 7 ? 1.4f : 0.4f) : liquid(f, x, y + 12, z, 0.4f, 0, 0.13f, 47));

        paint(HOOD, (f, u, v, x, y, z) -> {
            if (f == FRONT && u > 0 && u < 8 && v > 1) return u == 1 && v == 2 || u == 7 && v == 2 ? 0 : -1; // лиця немає
            if (f == BOTTOM) return -1;
            boolean hem = (f == FRONT || f < TOP && u == 0) && hash(v, f, 51) > 0.45f;
            return hem ? 4 : liquid(f, x, y + 16, z, f == TOP ? 1.1f : (y + 1) / 10, 0.35f, 0.05f, 51);
        });
        paint(SLIM, (f, u, v, x, y, z) -> f == FRONT && (u == 2 || u == 3) && v % 3 == 1 ? GLOW : liquid(f, x, y + 12, z, 0.75f + y * 0.05f, 0.1f, 0.08f, 52));
        paint(MANTLE, (f, u, v, x, y, z) -> f == BOTTOM || v == 3 && f != TOP && hash(u, f, 53) > 0.55f ? -1 : liquid(f, x, y + 12, z, f == TOP ? 1.2f : 0.9f, 0.4f, 0.05f, 53));

        paint(HEART, (f, u, v, x, y, z) -> hash(Math.round(x + z) / 2, Math.round(y - time * 0.14f) / 2, f + (int) (time * 0.07f)) > 0.45f - 0.2f * beat ? GLOW + 1 : GLOW);
        paint(BONE_ARM, (f, u, v, x, y, z) -> v > 3 && v < 6 || v == 11 ? hash(u, v, f + (int) (time * 0.1f)) > 0.4f ? GLOW : 1 : PLATE + (u == 1 ? 2 : 1) + (v == 0 || v == 6 ? 1 : 0)); // між кістками - рідина
    }

    /** Застигла тінь: грубі брили з кількох пікселів, краї світліші. */
    private int stone(int f, int u, int v, int seed, float up) {
        float big = hash(u / 3 + f * 5, v / 2, seed), edge = u % 3 == 0 || v % 2 == 0 ? 0.35f : 0;
        return Math.max(0, Math.min(5, Math.round(0.9f + up * 1.2f + (big - 0.5f) * 1.7f + edge - 0.3f)));
    }
}
