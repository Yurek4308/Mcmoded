package ua.shadowself.client;

/**
 * Шкура істоти з рідкої тіні: піксельна розгортка на коробках, яка тече. Чиста математика без жодної залежності від гри.
 * Малюнок рахується з місця пікселя на тілі, а не з його місця на аркуші, тому жилки переходять через ребра без розривів.
 */
abstract class Hide {
    static final int SIZE = 128, DROP = 64;
    static final int LEFT = 0, RIGHT = 1, TOP = 2, BOTTOM = 3, FRONT = 4, BACK = 5;
    /** Місця на аркуші, де лежить суцільний колір: шерсть від темної до світлої, світло, обладунок. */
    static final int COAT = 0, GLOW = 6, PLATE = 9, TONES = 13;
    /** Чиї це кольори: три покоління скакуна, чужі тіні з розломів, бунтівна тінь, Володар розломів, кит Безодні, та, що запалила світло. */
    static final int RIFT = 3, REBEL = 4, LORD = 5, WHALE = 6, FIRST = 7, KINDS = 8;

    static final int[][] FUR = {{0x0E0A18, 0x181227, 0x241B3B, 0x322653, 0x44336F, 0x5A4690}, {0x14090C, 0x210E13, 0x30161D, 0x441F29, 0x592A36, 0x733A46}, {0x0E090A, 0x1A1112, 0x2A1B19, 0x3E2920, 0x583B2A, 0x7A563A},
            {0x060D0E, 0x0B1819, 0x112627, 0x1A393A, 0x265250, 0x37706B}, {0x0B0608, 0x150A0E, 0x221017, 0x341721, 0x4B2130, 0x672F43}, {0x07080F, 0x0E1120, 0x161B33, 0x222A4C, 0x333F6B, 0x4A5A90}, {0x080612, 0x100C20, 0x1A1433, 0x271E4C, 0x382B69, 0x4F3F8E}, {0x8A5A2E, 0xC79250, 0xEFC582, 0xFBE0AC, 0xFFF0D0, 0xFFFBF0}};
    static final int[][] LIGHT = {{0x5E2BB0, 0x9A4DF0, 0xDDBEFF}, {0x92142A, 0xE8263F, 0xFFA79E}, {0xB8480C, 0xFF8E24, 0xFFE6A8}, {0x0F8A70, 0x2CE8B4, 0xD0FFF0}, {0x96102E, 0xFF2A4A, 0xFFC0B8}, {0x1C7FA0, 0x5FE6FF, 0xFFF1C4}, {0x5A32C4, 0xA277FF, 0xF1E6FF}, {0xFF9A3C, 0xFFD27A, 0xFFFFFF}};
    static final int[][] STEEL = {{0x2B2146, 0x43346B, 0x5F4C93, 0x8671BF}, {0x6E564E, 0x9C8073, 0xC7AD9B, 0xEADAC8}, {0x5C3B16, 0x9C6B26, 0xDCA94A, 0xFFEBB8}, {0x475C58, 0x6E8A84, 0x9CBAB1, 0xD6ECE4}, {0x2E1219, 0x4E1D29, 0x7A3342, 0xB85866}, {0x33260F, 0x8A6420, 0xD2A23E, 0xFFE9A6}, {0x2C2850, 0x443E74, 0x625B9C, 0x8D86C6}, {0x7A4E22, 0xC48A3C, 0xF0C468, 0xFFF0C0}};

    /** Аркуш, на якому граням роздають місця: полицями, одна за одною. */
    static final class Sheet {
        private int x = TONES + 1, y, shelf = 1;

        private void place(Box b, int face) {
            int w = b.wide(face), h = b.tall(face);
            if (x + w > SIZE) {
                y += shelf;
                shelf = 0;
                x = 0;
            }
            b.u[face] = x;
            b.v[face] = y;
            x += w;
            shelf = Math.max(shelf, h);
            if (y + shelf > SIZE) throw new IllegalStateException("аркуш шкури замалий");
        }

        Box box(float x0, float y0, float z0, float w, float h, float d) {
            return new Box(this, x0, y0, z0, w, h, d);
        }

        /** Скільки рядків уже зайнято. */
        int used() {
            return y + shelf;
        }
    }

    /** Коробка в пікселях тіла: x ліворуч, y угору, z уперед; і де на аркуші лежить кожна з її шести граней. */
    static final class Box {
        final float x0, y0, z0, x1, y1, z1;
        final int w, h, d;
        final int[] u = new int[6], v = new int[6];

        private Box(Sheet sheet, float x0, float y0, float z0, float w, float h, float d) {
            this.x0 = x0;
            this.y0 = y0;
            this.z0 = z0;
            x1 = x0 + w;
            y1 = y0 + h;
            z1 = z0 + d;
            this.w = (int) Math.ceil(w - 0.2f);
            this.h = (int) Math.ceil(h - 0.2f);
            this.d = (int) Math.ceil(d - 0.2f);
            for (int f = 0; f < 6; f++) sheet.place(this, f);
        }

        int wide(int face) {
            return face < TOP ? d : w;
        }

        int tall(int face) {
            return face == TOP || face == BOTTOM ? d : h;
        }
    }

    final int[] coat = new int[SIZE * SIZE], glow = new int[SIZE * SIZE];
    final int[] fur, light, steel;
    /** Серед жилок спалахують майже білі іскри. */
    boolean sparks;
    float time;

    Hide(int kind) {
        fur = FUR[kind];
        light = LIGHT[kind];
        steel = STEEL[kind];
        for (int i = 0; i < TONES; i++) coat[i] = 0xFF000000 | (i < GLOW ? fur[i] : i < PLATE ? light[i - GLOW] : steel[i - PLATE]);
    }

    /** Перемальовує те, що тече; time - у тіках. */
    abstract void flow(float time);

    /** Зернистий малюнок кістки, криги чи булату для {@link Brush#slab}. */
    final void grain(Box b) {
        paint(b, (f, u, v, x, y, z) -> PLATE + Math.max(0, Math.min(3, Math.round(1.1f + (f == TOP ? 0.8f : v == 0 ? 0.9f : v == b.h - 1 ? -0.8f : 0) + (hash(u, v, f + 60) - 0.5f) * 1.5f))));
    }

    /** Аркуш складається з ARGB: у шкури діри мають нульову альфу, у світла темне - це просто чорне. */
    interface Paint {
        /** Колір пікселя з місця на тілі: до 5 - шерсть, далі світло й обладунок, -1 - діра. */
        int at(int face, int u, int v, float x, float y, float z);
    }

    final void paint(Box b, Paint p) {
        for (int f = 0; f < 6; f++) {
            int w = b.wide(f), h = b.tall(f);
            float dx = (b.x1 - b.x0) / b.w, dy = (b.y1 - b.y0) / b.h, dz = (b.z1 - b.z0) / b.d;
            for (int v = 0; v < h; v++) for (int u = 0; u < w; u++) {
                float x = f == LEFT ? b.x1 : f == RIGHT ? b.x0 : b.x0 + dx * (u + 0.5f);
                float y = f == TOP ? b.y1 : f == BOTTOM ? b.y0 : b.y1 - dy * (v + 0.5f);
                float z = f == FRONT ? b.z1 : f == BACK ? b.z0 : b.z1 - dz * ((f < TOP ? u : v) + 0.5f);
                int c = p.at(f, u, v, x, y, z), i = (b.v[f] + v) * SIZE + b.u[f] + u;
                boolean shine = c >= GLOW && c < PLATE;
                coat[i] = c < 0 ? 0 : 0xFF000000 | (shine ? fur[1] : c < GLOW ? fur[c] : steel[c - PLATE]);
                glow[i] = 0xFF000000 | (shine ? light[c - GLOW] : 0);
            }
        }
    }

    static float hash(int a, int b, int c) {
        int n = a * 374761393 + b * 668265263 + c * 1442695041;
        n = (n ^ n >>> 13) * 1274126177;
        n ^= n >>> 16;
        return (n & 0xFFFF) / 65535f;
    }

    static float sin(float a) {
        return (float) Math.sin(a);
    }

    /** Рідка тінь: смуги темнішого й світлішого повільно перетікають, поміж ними проступають жилки. */
    final int liquid(int face, float x, float y, float z, float up, float add, float thin, int seed) {
        float t = time * 0.045f, q = sin(z * 0.5f + sin(y * 0.55f + x * 0.42f + seed - t * 0.7f) * 1.7f + seed * 1.3f + t) + sin(y * 0.66f - x * 0.5f + sin(z * 0.38f + seed + t * 0.5f) * 1.5f + t * 0.6f);
        int i = Math.round(x * 2), j = Math.round(y * 2), k = Math.round(z * 2);
        if (Math.abs(q) < thin && face != BOTTOM && hash(i, j + (int) (time * 0.05f), k) > 0.28f) return GLOW + (hash(i, j, k + (int) (time * 0.12f)) > 0.74f ? 1 : 0) + (sparks && hash(j, k, i) > 0.9f ? 1 : 0);
        // Мокрий відблиск: одна смуга світліша, поруч провал у темряву
        float v = 0.75f + 1.75f * up + add + (q > 1.05f ? 1.1f : q < -1.05f ? -0.9f : 0) + (hash(i / 3, j / 3, k / 3 + seed) - 0.5f) * 0.9f;
        return Math.max(0, Math.min(5, Math.round(v)));
    }

    static float sq(float v) {
        return v * v;
    }

    /** Краплі, намальовані до світла: кругла темна, видовжена темна, кругла світна, видовжена світна; голова краплі вгорі. */
    static int[] drops(int kind) {
        int[] fur = FUR[kind], light = LIGHT[kind], out = new int[DROP * 4 * DROP];
        for (int k = 0; k < 4; k++) for (int j = 0; j < DROP; j++) for (int i = 0; i < DROP; i++) {
            float x = (i + 0.5f) / DROP * 2 - 1, y = 1 - (j + 0.5f) / DROP * 2, wide, ny;
            if (k % 2 == 0) {
                wide = (float) Math.sqrt(Math.max(0, 0.94f - y * y));
                ny = y;
            } else if (y > 0.36f) {
                wide = (float) Math.sqrt(Math.max(0, 0.38f - sq(y - 0.36f)));
                ny = (y - 0.36f) / 0.62f;
            } else {
                float t = (y + 0.98f) / 1.34f;
                wide = t <= 0 ? 0 : 0.616f * (float) Math.pow(t, 1.35f);
                ny = -0.25f * (1 - t);
            }
            if (Math.abs(x) >= wide) continue;
            float nx = x / Math.max(wide, 0.01f), rim = (float) Math.pow(Math.max(Math.abs(nx), Math.min(1, ny * ny)), 3);
            int c;
            if (k < 2) { // чорнило: згори відблиск неба, знизу крізь край пробивається світло
                c = Brush.mixed(Brush.mixed(fur[0], fur[2], 0.5f + 0.5f * ny), light[0], 0.7f * rim * (float) Math.max(0, 0.35f - ny * 0.7f + nx * 0.25f));
                c = Brush.mixed(c, fur[5], 0.85f * (float) Math.exp(-sq((ny - 0.62f) / 0.2f) - sq(nx / 0.55f)));
                c = Brush.mixed(c, 0xF4F0FF, 0.95f * (float) Math.exp(-sq((ny - 0.42f) / 0.13f) - sq((nx + 0.36f) / 0.15f)));
            } else {
                c = Brush.mixed(Brush.mixed(light[2], light[1], 0.5f + 0.7f * (float) Math.sqrt(sq(nx) + sq(ny))), light[0], 0.85f * rim);
                c = Brush.mixed(c, 0xFFFFFF, 0.9f * (float) Math.exp(-sq((ny - 0.42f) / 0.16f) - sq((nx + 0.34f) / 0.17f)));
            }
            out[j * DROP * 4 + k * DROP + i] = 0xFF000000 | c;
        }
        return out;
    }
}
