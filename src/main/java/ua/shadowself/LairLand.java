package ua.shadowself;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static ua.shadowself.AbyssMat.*;

/**
 * Земля Лігва: острів, що лежить на спині старої черепахи. Чиста математика.
 * Росте чотирма поколіннями, і кожне лише додає до попереднього, тож збудоване гравцем лишається на місці.
 */
public final class LairLand {
    public static final int TOP = 72, STAGES = 4;
    private static final float[] RIM = {0, 14.5f, 18.5f, 22.5f, 27};
    private static final int[] DEEP = {0, 9, 11, 13, 15};
    /** Скільки тіней переможених і скільки зброї тут стоїть. */
    public static final int SHADES = 7, ARMS = 8;

    private LairLand() {
    }

    /** Середина Лігва з цим номером. */
    public static int[] origin(int plot) {
        return new int[]{AbyssLand.FAR + 400 + 320 * (plot % 32), 320 * (plot / 32)};
    }

    /** Чиє це Лігво: номер за місцем, або -1. */
    public static int plot(double x, double z) {
        if (x < AbyssLand.FAR || z < -1000) return -1;
        int i = (int) Math.round((x - AbyssLand.FAR - 400) / 320), j = (int) Math.round(z / 320);
        return i < 0 || i > 31 || j < 0 ? -1 : j * 32 + i;
    }

    public static float rim(int stage) {
        return RIM[Math.max(0, Math.min(STAGES, stage))];
    }

    /** Де постає тінь переможеного: {x, z} від середини; півколом із півночі, від сходу до заходу. */
    public static double[] shade(int i) {
        double a = Math.toRadians(-172 + i * 164.0 / (SHADES - 1));
        return new double[]{Math.round(Math.cos(a) * 11), Math.round(Math.sin(a) * 11)};
    }

    /** Плінт зі зброєю: {x, z}. */
    public static int[] arm(int i) {
        double a = Math.toRadians(22.5 + i * 45);
        return new int[]{(int) Math.round(Math.cos(a) * 5.6), (int) Math.round(Math.sin(a) * 5.6)};
    }

    /** Озерце, що веде назад на пристань. */
    public static int[] pool() {
        return new int[]{0, 11};
    }

    private static float edge(int stage, int x, int z) {
        float d = (float) Math.hypot(x, z);
        if (d < 0.01f) return 0;
        return d / (RIM[stage] * (1 + 0.035f * AbyssLand.noise(x / d * 2.1f, z / d * 2.1f, 700)));
    }

    /** Весь острів цього покоління, координати від середини, y - справжній. */
    private static Map<Long, int[]> whole(int stage) {
        Map<Long, int[]> all = new HashMap<>();
        if (stage <= 0) return all;
        AbyssWorks.Canvas out = (x, y, z, m) -> all.put((long) (x + 512) << 40 | (long) (y + 64) << 20 | (z + 512), new int[]{x, y, z, m.ordinal()});
        int r = (int) Math.ceil(RIM[stage]) + 3;
        for (int x = -r; x <= r; x++) for (int z = -r; z <= r; z++) column(stage, x, z, out);
        furnish(stage, out);
        return all;
    }

    /** Що додає це покоління до попереднього. Від середини до країв, знизу вгору. */
    public static List<int[]> grow(int stage) {
        Map<Long, int[]> old = whole(stage - 1), now = whole(stage);
        List<int[]> list = new ArrayList<>();
        now.forEach((k, b) -> {
            int[] was = old.get(k);
            if (was == null || was[3] != b[3]) list.add(b);
        });
        old.forEach((k, b) -> { // стара крона дерева поступається новій
            if (!now.containsKey(k) && b[1] > TOP + 2 && Math.hypot(b[0], b[2]) < 9) list.add(new int[]{b[0], b[1], b[2], AIR.ordinal()});
        });
        list.sort((a, b) -> {
            double p = Math.hypot(a[0], a[2]) + (a[1] > TOP ? 3 + (a[1] - TOP) * 0.7 : 0), q = Math.hypot(b[0], b[2]) + (b[1] > TOP ? 3 + (b[1] - TOP) * 0.7 : 0);
            return Double.compare(p, q);
        });
        return list;
    }

    private static void column(int stage, int x, int z, AbyssWorks.Canvas out) {
        float q = edge(stage, x, z), d = (float) Math.hypot(x, z), rim = RIM[stage];
        if (q >= 1) { // крайові щитки панцира виступають за землю
            if (d > rim + 2.2f) return;
            double a = Math.atan2(z, x) * 11 / Math.PI;
            boolean seam = Math.abs(a - Math.round(a)) < 0.09;
            for (int y = TOP - 4; y <= TOP - 2 - (d > rim + 1.2f ? 1 : 0); y++) out.set(x, y, z, seam ? VEIN : y == TOP - 4 ? STONE : BRICK);
            return;
        }
        int low = Math.round(TOP - 3 - DEEP[stage] * (float) Math.pow(1 - q * q, 0.55));
        for (int y = low; y <= TOP; y++) {
            int deep = TOP - y;
            AbyssMat m = deep == 0 ? TURF : deep < 3 && q < 0.95f ? SOIL : STONE;
            if (y < low + 2 && deep > 1) m = plate(x, z); // живіт панцира
            out.set(x, y, z, m);
        }
    }

    /** Візерунок знизу: шестикутні щитки зі світними швами. */
    private static AbyssMat plate(int x, int z) {
        float sx = 7.2f, sz = 6.2f, row = (float) Math.floor(z / sz + 0.5f), off = Math.floorMod((int) row, 2) * 0.5f, dx = x / sx + off - (float) Math.floor(x / sx + off + 0.5f), dz = z / sz - row;
        float e = Math.max(Math.abs(dx) * 1.15f, Math.abs(dz) * 0.95f + Math.abs(dx) * 0.35f);
        return e > 0.43f ? VEIN : e < 0.16f ? BRICK : STONE;
    }

    private static void furnish(int stage, AbyssWorks.Canvas out) {
        int y = TOP;
        for (int x = -13; x <= 13; x++) for (int z = -13; z <= 13; z++) {
            double d = Math.hypot(x, z);
            if (Math.abs(d - 8.2) < 0.75) out.set(x, y, z, AbyssLand.rnd(x, 711, z) < 0.12f ? SOIL : TILE);
            else if (d < 2.6) out.set(x, y, z, d < 1.2 ? SOIL : BRICK);
            else if (Math.abs(x) <= 1 && z > 8 && z < 12) out.set(x, y, z, TILE);
            else if (d < 13.5 && AbyssLand.rnd(x, 712, z) < 0.2f) out.set(x, y + 1, z, AbyssLand.rnd(x, 713, z) < 0.08f ? BLOOM : GRASS);
        }
        for (int i = 0; i < ARMS; i++) {
            int[] p = arm(i);
            out.set(p[0], y, p[1], TILE);
            out.set(p[0], y + 1, p[1], SLAB);
        }
        for (int i = 0; i < SHADES; i++) {
            double[] p = shade(i);
            int cx = (int) p[0], cz = (int) p[1];
            for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) {
                out.set(cx + x, y, cz + z, x == 0 && z == 0 ? MIRROR : Math.abs(x) + Math.abs(z) == 2 ? BRICK : VEIN);
                out.set(cx + x, y + 1, cz + z, AIR);
            }
        }
        int[] w = pool();
        for (int x = -2; x <= 2; x++) for (int z = -2; z <= 2; z++) {
            int far = x * x + z * z;
            if (far > 6) continue;
            out.set(w[0] + x, y, w[1] + z, far <= 2 ? POOL : BRICK);
            out.set(w[0] + x, y - 1, w[1] + z, far <= 2 ? MIRROR : STONE);
            out.set(w[0] + x, y + 1, w[1] + z, AIR);
        }
        heart(stage, out);
        if (stage >= 2) { // сад довкола
            for (int x = -19; x <= 19; x++) for (int z = -19; z <= 19; z++) {
                double d = Math.hypot(x, z);
                if (d < 14 || edge(2, x, z) > 0.95f) continue;
                float g = AbyssLand.rnd(x, 721, z);
                if (g < 0.4f) out.set(x, y + 1, z, GRASS);
                else if (g > 0.97f) out.set(x, y + 1, z, BLOOM);
            }
            for (int i = 0; i < 6; i++) {
                double a = Math.toRadians(8 + i * 34 - (i > 2 ? -10 : 0));
                sapling((int) Math.round(Math.cos(a) * 15.8), y + 1, (int) Math.round(Math.sin(a) * 15.8), i, out);
            }
            for (int i = 0; i < 4; i++) {
                double a = Math.toRadians(45 + i * 90);
                int x = (int) Math.round(Math.cos(a) * 13.2), z = (int) Math.round(Math.sin(a) * 13.2);
                out.set(x, y + 1, z, WALL);
                out.set(x, y + 2, z, WALL);
                out.set(x, y + 3, z, LAMP);
            }
        }
        if (stage >= 3) { // лука до самого краю: трава купинами, стежки до колонади, каміння
            for (int x = -28; x <= 28; x++) for (int z = -28; z <= 28; z++) {
                double d = Math.hypot(x, z);
                float q = edge(stage, x, z), g = AbyssLand.rnd(x, 722, z), thick = AbyssLand.noise(x * 0.23f, z * 0.23f, 723);
                if (d < 18.5 || q > 0.96f) continue;
                double a = Math.atan2(z, x) * 4 / Math.PI;
                boolean road = Math.abs(a - Math.round(a)) * d * Math.PI / 4 < 0.8 && Math.floorMod(Math.round(a), 2) == 0 || stage == 4 && Math.abs(d - 22.3) < 0.7;
                if (road && AbyssLand.rnd(x, 724, z) < 0.8f) out.set(x, y, z, AbyssLand.rnd(x, 725, z) < 0.25f ? VEIN : TILE);
                else if (g < 0.34f + 0.5f * thick) out.set(x, y + 1, z, GRASS);
                else if (g > 0.965f - 0.05f * Math.max(0, thick)) out.set(x, y + 1, z, BLOOM);
                else if (g > 0.95f - 0.05f * Math.max(0, thick)) out.set(x, y + 1, z, SLAB);
            }
            for (int i = 0; i < 7; i++) {
                double a = Math.toRadians(20 + i * 51.4 + 9 * AbyssLand.rnd(i, 726, 3)), r = stage == 4 ? 20.2 : 19.6;
                int x = (int) Math.round(Math.cos(a) * r), z = (int) Math.round(Math.sin(a) * r);
                if (Math.hypot(x - 13, z - 12) > 7) sapling(x, y + 1, z, i + 9, out);
            }
        }
        if (stage >= 3) { // ставок для журавлів
            for (int x = -5; x <= 5; x++) for (int z = -5; z <= 5; z++) {
                double d = Math.hypot(x, z) + 0.5 * AbyssLand.noise(x * 0.7f, z * 0.7f, 731);
                int px = 13 + x, pz = 12 + z;
                if (d > 4.6 || edge(3, px, pz) > 0.93f) continue;
                out.set(px, y + 1, pz, AIR);
                out.set(px, y - 1, pz, MIRROR);
                out.set(px, y, pz, d < 3.5 ? SEA : TURF);
                if (d >= 3.5 && AbyssLand.rnd(x, 732, z) < 0.4f) out.set(px, y + 1, pz, GRASS);
            }
        }
        if (stage >= 4) { // колонада по краю
            for (int i = 0; i < 14; i++) {
                double a = Math.toRadians(i * 360.0 / 14 + 13);
                int x = (int) Math.round(Math.cos(a) * 24.4), z = (int) Math.round(Math.sin(a) * 24.4), high = 3 + (int) (AbyssLand.rnd(i, 741, 0) * 5);
                for (int k = 1; k <= high; k++) out.set(x, y + k, z, k == 1 || k == high ? BRICK : PILLAR);
                if (i % 2 == 0) out.set(x, y + high + 1, z, LAMP);
            }
        }
    }

    /** Серце Лігва: дерево, що вищає з кожним поколінням. */
    private static void heart(int stage, AbyssWorks.Canvas out) {
        int y = TOP + 1, high = 5 + stage * 2, wide = 3 + stage;
        for (int i = 0; i < high; i++) {
            out.set(0, y + i, 0, LOG);
            if (i < 2 + stage) {
                out.set(1, y + i, 0, LOG);
                out.set(0, y + i, 1, LOG);
                if (i < 1 + stage) out.set(1, y + i, 1, LOG);
            }
        }
        for (int k = 0; k < 4; k++) out.set(k == 0 ? 2 : k == 1 ? -1 : k == 2 ? 1 : 0, y, k == 0 ? 1 : k == 1 ? 0 : k == 2 ? 2 : -1, k < 2 ? LOG_X : LOG_Z);
        for (int b = 0; b < 3 + stage; b++) { // гілки
            double a = b * 2.4 + 0.5, len = wide * 0.75;
            for (double t = 0.5; t <= len; t += 0.5) out.set((int) Math.round(Math.cos(a) * t), y + high - 2 + (int) Math.round(t * 0.35), (int) Math.round(Math.sin(a) * t), Math.abs(Math.cos(a)) > 0.7 ? LOG_X : LOG_Z);
        }
        for (int i = -wide; i <= wide; i++) for (int j = -wide; j <= wide; j++) {
            double d = Math.hypot(i, j) / (wide + 0.4);
            float n = AbyssLand.rnd(i, 751 + stage, j);
            if (d > 1) continue;
            int lift = (int) Math.round((1.5 + stage * 0.4) * (1 - d * d));
            AbyssMat leaf = n < 0.72f ? LEAF_EMBER : LEAF_PALE;
            for (int k = Math.max(0, lift - 2); k <= lift; k++) if (n > 0.1 * d) out.set(i, y + high - 1 + k, j, leaf);
            if (d > 0.4 && n > 0.62f && Math.hypot(i, j) > 2) {
                int len = Math.min(high - 5 + Math.max(0, lift - 2), 1 + (int) ((n - 0.62f) * 9));
                for (int k = 1; k <= len; k++) out.set(i, y + high - 1 + Math.max(0, lift - 2) - k, j, STRAND);
                if (n > 0.9f) out.set(i, y + high - 2 + Math.max(0, lift - 2) - len, j, LAMP);
            }
        }
        out.set(0, y + high, 0, LOG);
    }

    private static void sapling(int x, int y, int z, int seed, AbyssWorks.Canvas out) {
        int high = 3 + (int) (AbyssLand.rnd(seed, 761, 1) * 3);
        for (int i = 0; i < high; i++) out.set(x, y + i, z, LOG);
        for (int i = -2; i <= 2; i++) for (int j = -2; j <= 2; j++) {
            double d = Math.hypot(i, j);
            if (d > 2.4) continue;
            out.set(x + i, y + high - (d > 1.6 ? 1 : 0), z + j, seed % 2 == 0 ? LEAF : LEAF_PALE);
            if (d < 1.2) out.set(x + i, y + high + 1, z + j, seed % 2 == 0 ? LEAF : LEAF_PALE);
            if (d > 1.9 && AbyssLand.rnd(x + i, 762, z + j) < 0.45f) out.set(x + i, y + high - 2, z + j, STRAND);
        }
    }
}
