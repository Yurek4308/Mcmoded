package ua.shadowself.client;

import java.util.ArrayList;
import java.util.List;

/**
 * Шкура скакуна: піксельна розгортка на ванільних коробках, яка тече. Чиста математика без жодної залежності від гри.
 * Малюнок рахується з місця пікселя на тілі, а не з його місця на аркуші, тому жилки переходять через ребра без розривів.
 */
final class SteedSkin {
    static final int SIZE = 128, DROP = 64;
    static final int LEFT = 0, RIGHT = 1, TOP = 2, BOTTOM = 3, FRONT = 4, BACK = 5;
    /** Місця на аркуші, де лежить суцільний колір: шерсть від темної до світлої, світло, обладунок. */
    static final int COAT = 0, GLOW = 6, PLATE = 9, TONES = 13;

    static final int[][] FUR = {{0x0E0A18, 0x181227, 0x241B3B, 0x322653, 0x44336F, 0x5A4690}, {0x14090C, 0x210E13, 0x30161D, 0x441F29, 0x592A36, 0x733A46}, {0x0A111D, 0x131E31, 0x1D304D, 0x2A456C, 0x3B5F92, 0x5480B5}};
    static final int[][] LIGHT = {{0x5E2BB0, 0x9A4DF0, 0xDDBEFF}, {0x92142A, 0xE8263F, 0xFFA79E}, {0x2B72BE, 0x5FBDF5, 0xD8F4FF}};
    static final int[][] STEEL = {{0x2B2146, 0x43346B, 0x5F4C93, 0x8671BF}, {0x6E564E, 0x9C8073, 0xC7AD9B, 0xEADAC8}, {0x3E74AE, 0x6CA9DC, 0xA4D8F8, 0xE3F7FF}};

    /** Коробка в пікселях тіла: x ліворуч, y угору, z уперед; і де на аркуші лежить кожна з її шести граней. */
    static final class Box {
        final float x0, y0, z0, x1, y1, z1;
        final int w, h, d;
        final int[] u = new int[6], v = new int[6];

        Box(float x0, float y0, float z0, float w, float h, float d) {
            this.x0 = x0;
            this.y0 = y0;
            this.z0 = z0;
            x1 = x0 + w;
            y1 = y0 + h;
            z1 = z0 + d;
            this.w = (int) Math.ceil(w - 0.2f);
            this.h = (int) Math.ceil(h - 0.2f);
            this.d = (int) Math.ceil(d - 0.2f);
            for (int f = 0; f < 6; f++) place(this, f);
        }

        int wide(int face) {
            return face < TOP ? d : w;
        }

        int tall(int face) {
            return face == TOP || face == BOTTOM ? d : h;
        }
    }

    private static int shelfX = TONES + 1, shelfY = 0, shelf = 1;

    /** Полиці: грань лягає поруч із попередньою, а як не влазить - на нову полицю. */
    private static void place(Box b, int face) {
        int w = b.wide(face), h = b.tall(face);
        if (shelfX + w > SIZE) {
            shelfY += shelf;
            shelf = 0;
            shelfX = 0;
        }
        b.u[face] = shelfX;
        b.v[face] = shelfY;
        shelfX += w;
        shelf = Math.max(shelf, h);
        if (shelfY + shelf > SIZE) throw new IllegalStateException("аркуш скакуна замалий");
    }

    // Ванільні розміри до пікселя; шия, голова й грива - від основи шиї, нога - від плеча, хвіст - від крупа
    static final Box BODY = new Box(-5, 11, -10, 10, 10, 22), TACK = new Box(-5, 11, -10, 10, 10, 22), CORE = new Box(-4, 12, -9, 8, 8, 20);
    static final Box NECK = new Box(-2.05f, -6, -5, 4.1f, 12, 7), HEAD = new Box(-3, 6, -5, 6, 5, 7), MUZZLE = new Box(-2, 6, 2, 4, 5, 5), EAR = new Box(-1, 0, -0.5f, 2, 3, 1);
    static final Box BRIDLE = new Box(-3, 6, -5, 6, 5, 7), NOSE = new Box(-2, 6, 2, 4, 5, 5), MASK = new Box(-3, 6, -5, 6, 5, 7);
    static final Box MANE = new Box(-1, -5, -7, 2, 16, 2), TAIL = new Box(-1.5f, -5, -1.5f, 3, 5, 3);
    static final Box[] LEG = {new Box(-2, -8, -2, 4, 8, 4), new Box(-2, -8, -2, 4, 8, 4), new Box(-2, -8, -2, 4, 8, 4), new Box(-2, -8, -2, 4, 8, 4)};
    static final Box SLAB = new Box(-4, -4, -4, 8, 8, 8);

    private final int stage;
    final int[] coat = new int[SIZE * SIZE], glow = new int[SIZE * SIZE];
    private final int[] fur, light, steel;

    SteedSkin(int stage) {
        this.stage = stage;
        fur = FUR[stage];
        light = LIGHT[stage];
        steel = STEEL[stage];
        for (int i = 0; i < TONES; i++) coat[i] = 0xFF000000 | (i < GLOW ? fur[i] : i < PLATE ? light[i - GLOW] : steel[i - PLATE]);
        still();
        flow(0);
    }

    /** Аркуш складається з ARGB: у шкури діри мають нульову альфу, у світла темне - це просто чорне. */
    private interface Paint {
        /** Колір пікселя з місця на тілі: до 5 - шерсть, далі світло й обладунок, -1 - діра. */
        int at(int face, int u, int v, float x, float y, float z);
    }

    private void paint(Box b, Paint p) {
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

    private static float sin(float a) {
        return (float) Math.sin(a);
    }

    private float time;

    /** Рідка тінь: смуги темнішого й світлішого повільно перетікають, поміж ними проступають жилки. */
    private int liquid(int face, float x, float y, float z, float up, float add, float thin, int seed) {
        float t = time * 0.045f, q = sin(z * 0.5f + sin(y * 0.55f + x * 0.42f + seed - t * 0.7f) * 1.7f + seed * 1.3f + t) + sin(y * 0.66f - x * 0.5f + sin(z * 0.38f + seed + t * 0.5f) * 1.5f + t * 0.6f);
        int i = Math.round(x * 2), j = Math.round(y * 2), k = Math.round(z * 2);
        if (Math.abs(q) < thin && face != BOTTOM && hash(i, j + (int) (time * 0.05f), k) > 0.28f) return GLOW + (hash(i, j, k + (int) (time * 0.12f)) > 0.74f ? 1 : 0) + (stage == 2 && hash(j, k, i) > 0.9f ? 1 : 0);
        // Мокрий відблиск: одна смуга світліша, поруч провал у темряву
        float v = 0.75f + 1.75f * up + add + (q > 1.05f ? 1.1f : q < -1.05f ? -0.9f : 0) + (hash(i / 3, j / 3, k / 3 + seed) - 0.5f) * 0.9f;
        return Math.max(0, Math.min(5, Math.round(v)));
    }

    private int body(int face, float x, float y, float z) {
        float up = face == TOP ? 1.15f : face == BOTTOM ? -0.25f : (y - 11) / 10;
        // Груди й круп опукліші за бік: туди падає більше світла
        float bulge = face < TOP ? 0.45f * (float) Math.exp(-sq((z - 7) / 3.5f) - sq((y - 17) / 3)) + 0.5f * (float) Math.exp(-sq((z + 5.5f) / 3.5f) - sq((y - 17.5f) / 3)) : 0;
        return liquid(face, x, y, z, up, bulge * 1.6f, 0.1f, 3);
    }

    /** Те, що тече; time - у тіках. */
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

    private static float sq(float v) {
        return v * v;
    }

    /** Те, що не тече: вуха, волосся, сідло, вуздечка, обладунок. */
    private void still() {
        paint(EAR, (f, u, v, x, y, z) -> f == FRONT && v > 0 ? GLOW + (v == 1 ? 1 : 0) : v == 0 ? 4 : 3);
        paint(MANE, (f, u, v, x, y, z) -> {
            return hair(u + f * 2, v, 40, 0.75f);
        });
        paint(TAIL, (f, u, v, x, y, z) -> f != TOP && v > 2 && hash(u, f, 14) > 0.75f - 0.25f * (v - 2) ? -1 : hair(u + f * 3, v, 42, 0.8f - 0.05f * v));
        paint(SLAB, (f, u, v, x, y, z) -> PLATE + Math.max(0, Math.min(3, Math.round(1.1f + (f == TOP ? 0.8f : v == 0 ? 0.9f : v == 7 ? -0.8f : 0) + (hash(u, v, f + 60) - 0.5f) * 1.5f))));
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

    /** Краплі, намальовані до світла: кругла темна, видовжена темна, кругла світна, видовжена світна; голова краплі вгорі. */
    static int[] drops(int stage) {
        int[] fur = FUR[stage], light = LIGHT[stage], out = new int[DROP * 4 * DROP];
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
                c = Steed.mixed(Steed.mixed(fur[0], fur[2], 0.5f + 0.5f * ny), light[0], 0.7f * rim * (float) Math.max(0, 0.35f - ny * 0.7f + nx * 0.25f));
                c = Steed.mixed(c, fur[5], 0.85f * (float) Math.exp(-sq((ny - 0.62f) / 0.2f) - sq(nx / 0.55f)));
                c = Steed.mixed(c, 0xF4F0FF, 0.95f * (float) Math.exp(-sq((ny - 0.42f) / 0.13f) - sq((nx + 0.36f) / 0.15f)));
            } else {
                c = Steed.mixed(Steed.mixed(light[2], light[1], 0.5f + 0.7f * (float) Math.sqrt(sq(nx) + sq(ny))), light[0], 0.85f * rim);
                c = Steed.mixed(c, 0xFFFFFF, 0.9f * (float) Math.exp(-sq((ny - 0.42f) / 0.16f) - sq((nx + 0.34f) / 0.17f)));
            }
            out[j * DROP * 4 + k * DROP + i] = 0xFF000000 | c;
        }
        return out;
    }
}
