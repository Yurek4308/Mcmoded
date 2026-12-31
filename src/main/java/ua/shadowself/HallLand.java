package ua.shadowself;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static ua.shadowself.AbyssMat.*;

/**
 * Земля спільного Лігва: чаша з вогнищем посередині, лави довкола, щогла з прапором, а далі, поки громада перемагає,
 * виростають палата, сад, брами й кам'яна корона над вогнем. Чиста математика; кожне покоління лише додає до попереднього.
 */
public final class HallLand {
    public static final int TOP = LairLand.TOP, STAGES = 5, SEATS = 8;
    private static final float[] RIM = {0, 13.5f, 18, 24, 28.5f, 33};
    private static final int[] DEEP = {0, 8, 11, 14, 17, 20};
    /** Де стоїть щогла: {x, z}. */
    public static final int[] MAST = {0, -9};

    private HallLand() {
    }

    public static float rim(int stage) {
        return RIM[Math.max(0, Math.min(STAGES, stage))];
    }

    /** Верх щогли над землею. */
    public static int mast(int stage) {
        return 8 + stage;
    }

    /** Місце на лаві довкола вогню: {x, z, поворот}. По двоє між стежками. */
    public static double[] seat(int i) {
        double a = Math.toRadians(45 + 90 * (i % 4) + (i % 8 < 4 ? -13 : 13));
        double x = Math.cos(a) * 6.1, z = Math.sin(a) * 6.1;
        return new double[]{x, z, Math.toDegrees(Math.atan2(x, -z))};
    }

    /** Де постають тіні переможених: за лавами, обабіч західної й східної стежки. */
    public static double[] shade(int i) {
        double a = Math.toRadians(new int[]{169, 191, 11, -11, 159, 201, 21}[i % 7]);
        return new double[]{Math.cos(a) * 10.8, Math.sin(a) * 10.8};
    }

    private static float edge(int stage, int x, int z) {
        float d = (float) Math.hypot(x, z);
        if (d < 0.01f) return 0;
        return d / (RIM[stage] * (1 + 0.06f * AbyssLand.noise(x / d * 2.6f, z / d * 2.6f, 900)));
    }

    private static Map<Long, int[]> whole(int stage) {
        Map<Long, int[]> all = new HashMap<>();
        if (stage <= 0) return all;
        AbyssWorks.Canvas out = (x, y, z, m) -> all.put((long) (x + 512) << 40 | (long) (y + 64) << 20 | (z + 512), new int[]{x, y, z, m.ordinal()});
        int r = (int) Math.ceil(RIM[stage]) + 3;
        for (int x = -r; x <= r; x++) for (int z = -r; z <= r; z++) column(stage, x, z, out);
        furnish(stage, out);
        return all;
    }

    /** Що додає це покоління до попереднього: від вогню до країв. */
    public static List<int[]> grow(int stage) {
        Map<Long, int[]> old = whole(stage - 1), now = whole(stage);
        List<int[]> list = new ArrayList<>();
        now.forEach((k, b) -> {
            int[] was = old.get(k);
            if (was == null || was[3] != b[3]) list.add(b);
        });
        list.sort((a, b) -> Double.compare(order(a), order(b)));
        return list;
    }

    private static double order(int[] b) {
        return Math.hypot(b[0], b[2]) + (b[1] > TOP ? 4 + (b[1] - TOP) * 0.8 : 0);
    }

    private static void column(int stage, int x, int z, AbyssWorks.Canvas out) {
        float q = edge(stage, x, z);
        if (q >= 1) return;
        // Знизу висять кам'яні корені, найдовші під самим вогнем
        float fang = Math.max(0, AbyssLand.noise(x * 0.42f, z * 0.42f, 901)) * 6 * (1 - q) + Math.max(0, 5 - (float) Math.hypot(x, z)) * 1.5f;
        int low = Math.round(TOP - 2 - DEEP[stage] * (float) Math.pow(1 - q * q, 0.8) - fang);
        for (int y = low; y <= TOP; y++) {
            int deep = TOP - y;
            AbyssMat m = deep == 0 ? TURF : deep < 3 && q < 0.96f ? SOIL : STONE;
            if (deep > 3 && AbyssLand.noise(x * 0.3f + y * 0.21f, z * 0.3f - y * 0.17f, 902) > 0.56f) m = VEIN; // світні жили
            out.set(x, y, z, m);
        }
    }

    private static boolean road(int x, int z) {
        return Math.min(Math.abs(x), Math.abs(z)) <= 1;
    }

    private static void furnish(int stage, AbyssWorks.Canvas out) {
        int y = TOP;
        float rim = RIM[stage];
        for (int x = -34; x <= 34; x++) for (int z = -34; z <= 34; z++) {
            double d = Math.hypot(x, z);
            float q = edge(stage, x, z), g = AbyssLand.rnd(x, 911, z);
            if (q > 0.97f) continue;
            if (d < 1.7) { // чаша вогню
                out.set(x, y, z, AIR);
                out.set(x, y - 1, z, MIRROR);
            } else if (d < 2.9) out.set(x, y, z, BRICK);
            else if (d < 8.3) out.set(x, y, z, Math.abs(d - 7.6) < 0.5 || g < 0.1f ? VEIN : g < 0.24f ? BRICK : TILE);
            else if (road(x, z) && q < 0.93f) out.set(x, y, z, g < 0.16f ? VEIN : g < 0.3f ? SOIL : TILE);
            else if (Math.abs(d - 19.5) < 0.8 && stage >= 3 && g < 0.9f) out.set(x, y, z, g < 0.2f ? VEIN : TILE);
            else {
                float thick = AbyssLand.noise(x * 0.21f, z * 0.21f, 912);
                if (g < 0.24f + 0.4f * thick) out.set(x, y + 1, z, GRASS);
                else if (g > 0.965f - 0.04f * Math.max(0, thick)) out.set(x, y + 1, z, BLOOM);
            }
        }
        // Цямрина довкола чаші: низькі зубці, щоб вогонь було куди покласти
        for (int i = 0; i < 8; i++) {
            double a = Math.toRadians(22.5 + i * 45);
            out.set((int) Math.round(Math.cos(a) * 2.4), y + 1, (int) Math.round(Math.sin(a) * 2.4), SLAB);
        }
        // Лави: чотири дуги між стежками
        for (int x = -7; x <= 7; x++) for (int z = -7; z <= 7; z++) {
            double d = Math.hypot(x, z);
            if (Math.abs(d - 6.1) < 0.52 && Math.min(Math.abs(x), Math.abs(z)) >= 2) out.set(x, y + 1, z, SLAB);
        }
        mastAt(stage, out);
        int[] w = LairLand.pool(); // озерце назад на пристань
        for (int x = -2; x <= 2; x++) for (int z = -2; z <= 2; z++) {
            int far = x * x + z * z;
            if (far > 6) continue;
            out.set(w[0] + x, y, w[1] + z, far <= 2 ? POOL : BRICK);
            out.set(w[0] + x, y - 1, w[1] + z, far <= 2 ? MIRROR : STONE);
            out.set(w[0] + x, y + 1, w[1] + z, AIR);
        }
        lamps(8.9, 4, 45, 2, out);
        if (stage >= 2) {
            lamps(14.6, 4, 24, 3, out);
            lamps(14.6, 4, 66, 3, out);
            for (int i = 0; i < 6; i++) {
                double a = Math.toRadians(new int[]{28, 62, 118, 152, 332, 208}[i]);
                tree((int) Math.round(Math.cos(a) * 12), y + 1, (int) Math.round(Math.sin(a) * 12), 4 + i % 3, i, out);
            }
        }
        if (stage >= 3) hall(out);
        if (stage >= 4) {
            pond(out);
            for (int i = 0; i < 9; i++) {
                double a = Math.toRadians(17 + i * 40 + 11 * AbyssLand.rnd(i, 921, 3)), r = 23.4;
                int x = (int) Math.round(Math.cos(a) * r), z = (int) Math.round(Math.sin(a) * r);
                if (Math.min(Math.abs(x), Math.abs(z)) > 3 && !(z < -10 && Math.abs(x) < 12) && Math.hypot(x - 14, z - 14) > 7) tree(x, y + 1, z, 5 + i % 4, i + 7, out);
            }
            for (int i = 0; i < 4; i++) if (i != 3) gate(i, 24, out); // брами на трьох стежках, четверту тримає палата
        }
        if (stage >= 5) crown(out);
    }

    /** Щогла: прапор на ній малює саме вогнище. */
    private static void mastAt(int stage, AbyssWorks.Canvas out) {
        int x = MAST[0], z = MAST[1], y = TOP;
        for (int i = -1; i <= 1; i++) for (int j = -1; j <= 1; j++) {
            out.set(x + i, y, z + j, BRICK);
            out.set(x + i, y + 1, z + j, i == 0 && j == 0 ? PILLAR : i == 0 || j == 0 ? SLAB : AIR);
        }
        for (int k = 2; k <= mast(stage); k++) out.set(x, y + k, z, k == 2 ? PILLAR : WALL);
        out.set(x, y + mast(stage) + 1, z, LAMP);
    }

    private static void lamps(double r, int many, double from, int high, AbyssWorks.Canvas out) {
        for (int i = 0; i < many; i++) {
            double a = Math.toRadians(from + i * 360.0 / many);
            int x = (int) Math.round(Math.cos(a) * r), z = (int) Math.round(Math.sin(a) * r);
            if (z < -12 && Math.abs(x) < 8) continue; // тут буде палата
            for (int k = 1; k < high; k++) out.set(x, TOP + k, z, WALL);
            out.set(x, TOP + high, z, LAMP);
        }
    }

    private static void tree(int x, int y, int z, int high, int seed, AbyssWorks.Canvas out) {
        AbyssMat leaf = seed % 3 == 0 ? LEAF_EMBER : seed % 3 == 1 ? LEAF_PALE : LEAF;
        for (int k = 0; k < high; k++) out.set(x, y + k, z, LOG);
        for (int i = -3; i <= 3; i++) for (int j = -3; j <= 3; j++) {
            double d = Math.hypot(i, j);
            if (d > 3.1 - (seed % 2) * 0.6) continue;
            float n = AbyssLand.rnd(x + i, 931, z + j);
            out.set(x + i, y + high - (d > 1.9 ? 1 : 0), z + j, leaf);
            if (d < 1.9) out.set(x + i, y + high + 1, z + j, leaf);
            if (d < 1.1) out.set(x + i, y + high + 2, z + j, leaf);
            if (d > 2 && n < 0.4f) for (int k = 2; k <= 2 + (int) (n * 7); k++) out.set(x + i, y + high - k, z + j, STRAND);
        }
    }

    /** Палата на півночі: довгий стіл, лави, скрині, книги; стін нема, бо чужих тут нема. */
    private static void hall(AbyssWorks.Canvas out) {
        int y = TOP, x0 = -6, x1 = 6, z0 = -21, z1 = -13;
        for (int x = x0 - 1; x <= x1 + 1; x++) for (int z = z0 - 1; z <= z1 + 1; z++) {
            boolean in = x >= x0 && x <= x1 && z >= z0 && z <= z1;
            out.set(x, y, z, in ? PLANK : BRICK);
            for (int k = 1; k <= 9; k++) out.set(x, y + k, z, AIR);
        }
        for (int x : new int[]{x0, -2, 2, x1}) for (int z : new int[]{z0, z1}) for (int k = 1; k <= 4; k++) out.set(x, y + k, z, k == 1 ? BRICK : BEAM);
        for (int z : new int[]{-18, -15}) for (int x : new int[]{x0, x1}) for (int k = 1; k <= 4; k++) out.set(x, y + k, z, k == 1 ? BRICK : BEAM);
        for (int x = x0; x <= x1; x++) for (int z : new int[]{z0, z1}) out.set(x, y + 5, z, BEAM_X);
        for (int z = z0; z <= z1; z++) for (int x : new int[]{x0, x1}) out.set(x, y + 5, z, BEAM_Z);
        // Дах уздовж
        for (int i = 0; i <= 5; i++) for (int x = x0 - 1; x <= x1 + 1; x++) {
            if (z0 - 1 + i < -17) out.set(x, y + 5 + i, z0 - 1 + i, ROOF_N);
            if (z1 + 1 - i > -17) out.set(x, y + 5 + i, z1 + 1 - i, ROOF_S);
        }
        for (int x = x0 - 1; x <= x1 + 1; x++) out.set(x, y + 10, -17, RIDGE);
        for (int i = 1; i <= 4; i++) for (int z = z0 + i; z <= z1 - i; z++) for (int x : new int[]{x0, x1}) if (Math.abs(z + 17) <= 4 - i) out.set(x, y + 5 + i, z, z == -17 && i == 2 ? WINDOW : PLANK);
        for (int x = x0 + 1; x < x1; x++) for (int k = 1; k <= 4; k++) if (Math.abs(x) != 2) out.set(x, y + k, z0, k == 1 || k == 4 ? PLANK : Math.abs(x) == 4 && k < 4 ? WINDOW : PLANK); // глуха лише задня стіна
        for (int x = -4; x <= 4; x++) {
            out.set(x, y + 1, -17, TABLE);
            if (x % 2 == 0) {
                out.set(x, y + 1, -18, BENCH);
                out.set(x, y + 1, -16, BENCH);
            }
        }
        for (int x : new int[]{-3, 0, 3}) out.set(x, y + 2, -17, CANDLE);
        for (int x : new int[]{-5, 5}) for (int k = 1; k <= 3; k++) out.set(x, y + k, z0 + 1, BOOKS);
        for (int x : new int[]{-3, -1, 1, 3}) out.set(x, y + 1, z0 + 1, CHEST);
        for (int x : new int[]{-3, 3}) {
            out.set(x, y + 8, -17, CHAIN);
            out.set(x, y + 9, -17, CHAIN);
            out.set(x, y + 7, -17, LAMP);
        }
    }

    private static void pond(AbyssWorks.Canvas out) {
        for (int x = -6; x <= 6; x++) for (int z = -6; z <= 6; z++) {
            double d = Math.hypot(x, z) + 0.6 * AbyssLand.noise(x * 0.7f, z * 0.7f, 941);
            int px = 14 + x, pz = 14 + z;
            if (d > 5.2) continue;
            out.set(px, TOP + 1, pz, AIR);
            out.set(px, TOP - 1, pz, MIRROR);
            out.set(px, TOP, pz, d < 4.1 ? SEA : TURF);
            if (d >= 4.1 && AbyssLand.rnd(x, 942, z) < 0.5f) out.set(px, TOP + 1, pz, GRASS);
        }
        for (int i = -1; i <= 1; i++) for (int k = 0; k < 8; k++) if (i == 0 || k == 3) out.set(14 - 4 + k, TOP, 14 + i, k == 3 ? BRICK : PLANK); // кладка
    }

    /** Кам'яна брама над стежкою. */
    private static void gate(int side, int far, AbyssWorks.Canvas out) {
        int dx = side == 0 ? 1 : side == 1 ? 0 : side == 2 ? -1 : 0, dz = side == 1 ? 1 : 0;
        int cx = dx * far, cz = dz * far, sx = dx == 0 ? 1 : 0, sz = dx == 0 ? 0 : 1;
        for (int s = -1; s <= 1; s += 2) for (int k = 1; k <= 6; k++) {
            out.set(cx + sx * 3 * s, TOP + k, cz + sz * 3 * s, k == 1 || k == 6 ? BRICK : PILLAR);
            if (k <= 2) out.set(cx + sx * 4 * s, TOP + k, cz + sz * 4 * s, k == 1 ? BRICK : WALL);
        }
        for (int i = -4; i <= 4; i++) {
            out.set(cx + sx * i, TOP + 7, cz + sz * i, BRICK);
            if (Math.abs(i) <= 2) out.set(cx + sx * i, TOP + 8, cz + sz * i, i == 0 ? VEIN : SLAB);
        }
        out.set(cx, TOP + 6, cz, CHAIN);
        out.set(cx, TOP + 5, cz, LAMP);
    }

    /** Корона: розколоте кільце каменю, що висить над вогнем. */
    private static void crown(AbyssWorks.Canvas out) {
        int y = TOP + 19;
        for (int x = -14; x <= 14; x++) for (int z = -14; z <= 14; z++) {
            double d = Math.hypot(x, z), a = Math.toDegrees(Math.atan2(z, x)) + 180;
            if (Math.abs(d - 11.5) > 1.6) continue;
            double part = (a + 6) % 72; // п'ять уламків
            if (part > 58) continue;
            int i = (int) ((a + 6) / 72) % 5, up = y + new int[]{0, 2, -1, 1, 3}[i];
            double tooth = Math.abs(part - 29) / 29;
            boolean in = Math.abs(d - 11.5) < 0.9;
            for (int k = in ? -1 : 0; k <= (in ? 1 : 0); k++) out.set(x, up + k, z, k == 0 && in ? VEIN : AbyssLand.rnd(x, 951, z) < 0.3f ? STONE : BRICK);
            if (in && tooth < 0.55) for (int k = 2; k <= 2 + (int) ((0.55 - tooth) * 9); k++) out.set(x, up + k, z, BRICK);
            if (Math.abs(part - 29) < 2.4 && in) out.set(x, up - 2, z, CHAIN);
            if (Math.abs(part - 29) < 2.4 && in) out.set(x, up - 3, z, LAMP);
            else if (in && AbyssLand.rnd(x, 952, z) < 0.35f) for (int k = 2; k < 3 + (int) (AbyssLand.rnd(x, 953, z) * 5); k++) out.set(x, up - k, z, STRAND);
        }
        for (int i = 0; i < 10; i++) { // стовпи по краю тримають небо
            double a = Math.toRadians(18 + i * 36);
            int x = (int) Math.round(Math.cos(a) * 28), z = (int) Math.round(Math.sin(a) * 28), high = 6 + (int) (AbyssLand.rnd(i, 954, 0) * 6);
            for (int k = 1; k <= high; k++) out.set(x, TOP + k, z, k == 1 || k == high ? BRICK : PILLAR);
            out.set(x, TOP + high + 1, z, LAMP);
        }
    }
}
