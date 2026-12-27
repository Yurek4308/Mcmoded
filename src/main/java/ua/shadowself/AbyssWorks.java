package ua.shadowself;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static ua.shadowself.AbyssMat.*;

/**
 * Що збудовано й що росте в Безодні. Споруди складаються один раз на креслення й потім лягають у світ чанк за чанком,
 * а дерева, трава й уламки щоразу виводяться з координат, тож сусідні чанки завжди сходяться.
 */
public final class AbyssWorks {
    public interface Canvas {
        void set(int x, int y, int z, AbyssMat m);
    }

    /** Озерця на пристані: по два між стежками. */
    public static final int POOLS = 10;
    /** Плити лічилки перед домом Вереса. */
    public static final int STONES = 10;
    /** Тонкі місця в кузні Глода. */
    public static final int PLATES = 6;

    private static Map<Long, List<int[]>> plan;

    private AbyssWorks() {
    }

    // ---- Місця, про які знає й сама гра ----

    /** Середина озерця: {x, z}. Рахунок від стежки до Яра за годинниковою стрілкою. */
    public static int[] pool(int i) {
        double a = Math.toRadians(-90 + (i / 2) * 72 + (i % 2 == 0 ? 25 : 47));
        return new int[]{(int) Math.round(Math.cos(a) * 20), (int) Math.round(Math.sin(a) * 20)};
    }

    /** Арка на початку стежки до спогаду: {x, z}. */
    public static int[] arch(int memory) {
        double a = AbyssLand.angle(memory);
        return new int[]{(int) Math.round(Math.cos(a) * 27), (int) Math.round(Math.sin(a) * 27)};
    }

    /** Плита лічилки номер i від 0: дві дуги перед домом, упереміш, щоб довелося шукати очима. */
    public static int[] stone(int i) {
        AbyssLand.Isle s = AbyssLand.memory(AbyssLand.VERES);
        int[] order = {3, 8, 0, 6, 2, 9, 5, 1, 7, 4};
        int at = order[i];
        double a = Math.toRadians(at < 5 ? -52 + at * 26 : -62 + (at - 5) * 31), r = at < 5 ? 13 : 19.5;
        return new int[]{s.x() + (int) Math.round(Math.cos(a) * r), s.z() + (int) Math.round(Math.sin(a) * r)};
    }

    /** Тонке місце в підлозі кузні. */
    public static int[] plate(int i) {
        AbyssLand.Isle s = AbyssLand.memory(AbyssLand.HLOD);
        double a = Math.toRadians(30 + i * 60);
        return new int[]{s.x() + (int) Math.round(Math.cos(a) * 14), s.z() + (int) Math.round(Math.sin(a) * 14)};
    }

    /** Слід сина Яра: t від 0 (вхід у ліс) до 1 (двір посередині). */
    public static double[] trail(double t) {
        AbyssLand.Isle s = AbyssLand.memory(AbyssLand.YAR);
        double turn = Math.PI / 2 + t * Math.PI * 2 * 1.62, r = t < 0.08 ? 50 - t * 90 : 42.8 - (t - 0.08) * 40 + 3.4 * Math.sin(t * 34);
        if (t > 0.93) r *= 1 - (t - 0.93) * 6.5;
        return new double[]{s.x() + Math.cos(turn) * r, s.z() + Math.sin(turn) * r};
    }

    /** Лампа Тура стоїть перед брамою, з боку темряви. */
    public static int[] lamp() {
        AbyssLand.Isle s = AbyssLand.memory(AbyssLand.TUR);
        return new int[]{s.x(), s.top() + 1, s.z() + 11};
    }

    private static final int STEPS = 1200;
    private static final double[] WALK = new double[STEPS + 1];

    static {
        double[] last = trail(0);
        for (int i = 1; i <= STEPS; i++) {
            double[] p = trail(i / (double) STEPS);
            WALK[i] = WALK[i - 1] + Math.hypot(p[0] - last[0], p[1] - last[1]);
            last = p;
        }
    }

    /** Довжина сліду в блоках. */
    public static double walk() {
        return WALK[STEPS];
    }

    /** Точка на сліду за s блоків від початку: x, y під ногами, z. */
    public static double[] walk(double s) {
        s = Math.max(0, Math.min(walk(), s));
        int lo = 0, hi = STEPS;
        while (hi - lo > 1) {
            int m = (lo + hi) >>> 1;
            if (WALK[m] <= s) lo = m;
            else hi = m;
        }
        double[] p = trail((lo + (s - WALK[lo]) / Math.max(1e-6, WALK[hi] - WALK[lo])) / STEPS);
        return new double[]{p[0], wood(p[0], p[1]) + 1, p[1]};
    }

    /** Верх землі на острові Яра: двір вирівняно. */
    private static int wood(double x, double z) {
        AbyssLand.Isle s = AbyssLand.memory(AbyssLand.YAR);
        int ix = (int) Math.floor(x), iz = (int) Math.floor(z);
        double d = Math.hypot(ix - s.x(), iz - s.z());
        int g = AbyssLand.top(s, ix, iz);
        return d < 7.5 ? s.top() : d <= 9.6 ? Math.round(s.top() + (g - s.top()) * (float) ((d - 7.5) / 2.1)) : g;
    }

    /** Де висить крапля, з якої починається спогад: x, y землі, z. */
    public static double[] start(int i) {
        AbyssLand.Isle s = AbyssLand.memory(i);
        double a = AbyssLand.angle(i);
        return switch (i) {
            case AbyssLand.YAR -> walk(3);
            case AbyssLand.VILHA -> new double[]{s.x() + 0.5, s.top() + 1, s.z() + 0.5};
            case AbyssLand.HLOD -> new double[]{s.x() + 0.5 - Math.cos(a) * 10, s.top() + 1, s.z() + 0.5 - Math.sin(a) * 10};
            case AbyssLand.TUR -> new double[]{s.x() + 0.5, s.top() + 1, s.z() + 6.5};
            default -> {
                double x = s.x() + 0.5 + Math.cos(Math.toRadians(16)) * 22.6, z = s.z() + 0.5 + Math.sin(Math.toRadians(16)) * 22.6;
                yield new double[]{x, AbyssLand.top(s, (int) Math.floor(x), (int) Math.floor(z)) + 1, z};
            }
        };
    }

    /** Дзвін Вільги номер i: сам блок. */
    public static int[] bell(int i) {
        AbyssLand.Isle p = AbyssLand.pad(i);
        return new int[]{p.x(), p.top() + 4, p.z()};
    }

    /** Місток-нитка до острівця i: блок за блоком від попереднього. */
    public static List<int[]> thread(int i) {
        AbyssLand.Isle to = AbyssLand.pad(i), from = i == 0 ? AbyssLand.memory(AbyssLand.VILHA) : AbyssLand.pad(i - 1);
        double dx = to.x() - from.x(), dz = to.z() - from.z(), len = Math.hypot(dx, dz), cut = i == 0 ? 16.5 : 3, end = len - (i == PADS_LAST ? 8 : 3);
        List<int[]> list = new ArrayList<>();
        java.util.Set<Long> seen = new java.util.HashSet<>();
        for (double t = cut; t <= end; t += 0.4) {
            double k = (t - cut) / (end - cut), y = from.top() + (to.top() - from.top()) * k - 1.6 * Math.sin(k * Math.PI);
            for (int side = 0; side < 2; side++) {
                int x = (int) Math.round(from.x() + dx / len * t - dz / len * (side - 0.5) * 1.1), z = (int) Math.round(from.z() + dz / len * t + dx / len * (side - 0.5) * 1.1);
                if (seen.add((long) x << 32 | z & 0xFFFFFFFFL)) list.add(new int[]{x, (int) Math.round(y), z});
            }
        }
        return list;
    }

    private static final int PADS_LAST = AbyssLand.PADS - 1;

    /** Верх землі під плитою лічилки. */
    public static int stoneTop(int i) {
        int[] p = stone(i);
        return AbyssLand.top(AbyssLand.memory(AbyssLand.VERES), p[0], p[1]);
    }

    /** Середина дому Зорі: x, y підлоги, z. */
    public static int[] home() {
        AbyssLand.Isle s = AbyssLand.memory(AbyssLand.VERES);
        return new int[]{s.x() - 3, AbyssLand.top(s, s.x(), s.z()), s.z()};
    }

    /** Чи близько до сліду: там дерева не ростуть. */
    private static boolean onTrail(int x, int z, double wide) {
        for (int i = 0; i <= 230; i++) {
            double[] p = trail(i / 230.0);
            if (Math.abs(p[0] - x) < wide && Math.abs(p[1] - z) < wide) return true;
        }
        return false;
    }

    // ---- Креслення ----

    private static void put(int x, int y, int z, AbyssMat m) {
        plan.computeIfAbsent((long) (x >> 4) << 32 | z >> 4 & 0xFFFFFFFFL, k -> new ArrayList<>()).add(new int[]{x, y, z, m.ordinal()});
    }

    private static float rnd(int x, int y, int z) {
        return AbyssLand.rnd(x, y, z);
    }

    private static synchronized Map<Long, List<int[]>> plan() {
        if (plan != null) return plan;
        plan = new HashMap<>();
        dock();
        for (int i = 0; i < 5; i++) road(i);
        yard();
        pads();
        forge();
        gate();
        house();
        bottom();
        return plan;
    }

    /** Усе збудоване, що потрапляє в цей чанк, у порядку будівництва. */
    public static void build(int chunkX, int chunkZ, Canvas out) {
        List<int[]> list = plan().get((long) chunkX << 32 | chunkZ & 0xFFFFFFFFL);
        if (list != null) for (int[] b : list) out.set(b[0], b[1], b[2], ALL[b[3]]);
    }

    private static void column(int x, int y, int z, int high, AbyssMat foot, AbyssMat body, AbyssMat top) {
        for (int i = 0; i < high; i++) put(x, y + i, z, i == 0 ? foot : body);
        if (top != null) put(x, y + high, z, top);
    }

    private static void dock() {
        int y = AbyssLand.DOCK;
        for (int x = -29; x <= 29; x++) for (int z = -29; z <= 29; z++) {
            double d = Math.hypot(x, z), a = Math.atan2(z, x);
            if (d > 28.5 || AbyssLand.top(AbyssLand.memory(5), x, z) < 0) continue;
            for (int up = 1; up <= 9; up++) put(x, y + up, z, AIR);
            boolean ring = Math.abs(d - 8.5) < 0.7 || Math.abs(d - 25.5) < 0.8, ray = d > 8 && Math.abs(Math.sin(a * 5 - Math.PI / 2 * 5)) < 0.9 / d;
            put(x, y - 1, z, STONE);
            put(x, y, z, d > 27 && rnd(x, 3, z) < 0.5f ? TURF : ring ? BRICK : ray ? VEIN : d < 14 ? TILE : rnd(x, 4, z) < 0.1f ? SOIL : TILE);
            if (d < 6.4) { // озеро посередині
                put(x, y, z, POOL);
                put(x, y - 1, z, MIRROR);
            }
        }
        for (int i = 0; i < POOLS; i++) {
            int[] p = pool(i);
            for (int x = -2; x <= 2; x++) for (int z = -2; z <= 2; z++) {
                int far = x * x + z * z;
                if (far > 6) continue;
                boolean in = far <= 2;
                put(p[0] + x, y, p[1] + z, in ? POOL : BRICK);
                put(p[0] + x, y - 1, p[1] + z, in ? MIRROR : STONE);
            }
            double l = Math.hypot(p[0], p[1]); // позаду озерця кам'яна плита, на якій проступає назва криниці
            int bx = p[0] + (int) Math.round(p[0] / l * 3.4), bz = p[1] + (int) Math.round(p[1] / l * 3.4);
            column(bx, y + 1, bz, 2, BRICK, PILLAR, SLAB);
        }
        portals(AbyssWorks::put);
        for (int i = 0; i < 5; i++) { // арки стежок
            double a = AbyssLand.angle(i), nx = -Math.sin(a), nz = Math.cos(a);
            int[] c = arch(i);
            for (int side = -1; side <= 1; side += 2) {
                int x = (int) Math.round(c[0] + nx * 3.2 * side), z = (int) Math.round(c[1] + nz * 3.2 * side);
                column(x, y + 1, z, 5, BRICK, PILLAR, BRICK);
            }
            for (int k = -4; k <= 4; k++) put((int) Math.round(c[0] + nx * k), y + (Math.abs(k) == 4 ? 6 : 7), (int) Math.round(c[1] + nz * k), Math.abs(k) == 4 ? SLAB : BRICK);
        }
    }

    /** Вхід до Лігва: між стежками до Глода й Тура, за спиною в того, хто щойно спустився. */
    public static int[] lair() {
        return new int[]{0, 24};
    }

    /** Криниця щоденної глибини: між стежками до Вільги й Глода. */
    public static int[] pit() {
        return new int[]{23, 7};
    }

    /** Обидва входи: їх дописують і на пристань зі старіших версій. */
    public static void portals(Canvas out) {
        int y = AbyssLand.DOCK;
        for (int k = 0; k < 2; k++) {
            int[] p = k == 0 ? lair() : pit();
            double l = Math.hypot(p[0], p[1]), ux = p[0] / l, uz = p[1] / l;
            for (int x = -3; x <= 3; x++) for (int z = -3; z <= 3; z++) {
                double d = Math.hypot(x, z);
                if (d > 3.2) continue;
                for (int up = 1; up <= 5; up++) out.set(p[0] + x, y + up, p[1] + z, AIR);
                out.set(p[0] + x, y, p[1] + z, d < 1.6 ? POOL : d < 2.4 ? BRICK : k == 0 ? VEIN : COAL);
                out.set(p[0] + x, y - 1, p[1] + z, d < 1.6 ? MIRROR : STONE);
            }
            for (int side = -1; side <= 1; side += 2) { // два ікла обіймають криницю
                double sx = p[0] + ux * 1.6 - uz * 2.8 * side, sz = p[1] + uz * 1.6 + ux * 2.8 * side;
                int bx = (int) Math.round(sx), bz = (int) Math.round(sz);
                for (int up = 1; up <= 3; up++) out.set(bx, y + up, bz, up == 1 ? BRICK : k == 0 ? LOG : PILLAR);
                int tx = (int) Math.round(sx - ux + uz * side * 0.6), tz = (int) Math.round(sz - uz - ux * side * 0.6);
                out.set(tx, y + 4, tz, k == 0 ? LOG : BRICK);
                out.set(tx, y + 3, tz, k == 0 ? LAMP : CHAIN);
            }
        }
    }

    /** Стежка до спогаду: кам'яні плити в повітрі, подекуди провалені. */
    private static void road(int i) {
        AbyssLand.Isle to = AbyssLand.memory(i);
        double a = AbyssLand.angle(i), c = Math.cos(a), s = Math.sin(a), len = Math.hypot(to.x(), to.z()) - to.r() * 0.93, from = 27;
        int down = AbyssLand.DOCK, up = edgeTop(to, c, s);
        for (double t = from; t < len + 3; t += 0.45) {
            float k = AbyssLand.smooth((float) ((t - from) / (len - from)));
            double sag = -5.5 * Math.sin(k * Math.PI);
            int y = (int) Math.round(down + (up - down) * k + sag), step = (int) Math.floor(t / 3);
            boolean rest = Math.abs((t - from) % 34 - 17) < 4.2;
            boolean hole = !rest && t > from + 7 && t < len - 5 && rnd(step, 31 + i, 0) < 0.17f && rnd(step - 1, 31 + i, 0) >= 0.17f;
            double wide = rest ? Math.sqrt(Math.max(0, 17.6 - Math.pow(Math.abs((t - from) % 34 - 17), 2))) : 1.9;
            for (double o = -wide; o <= wide; o += 0.45) {
                int x = (int) Math.round(c * t - s * o), z = (int) Math.round(s * t + c * o);
                boolean rim = Math.abs(o) > wide - 0.6;
                if (hole || rim && !rest && rnd(x, 32, z) < 0.3f) continue;
                put(x, y, z, rest ? (rim ? BRICK : TILE) : rim ? BRICK : Math.abs(o) < 0.4 && step % 3 != 0 ? VEIN : rnd(x, 33, z) < 0.25f ? STONE : TILE);
                if (!rim || rnd(x, 34, z) < 0.4f) put(x, y - 1, z, STONE);
                if (Math.abs(o) < 1 && rnd(step, 35, i) < 0.6f) put(x, y - 2, z, STONE); // краплі каменю знизу
                if (Math.abs(o) < 0.4 && rnd(step, 35, i) < 0.3f) for (int d = 3; d < 3 + (int) (rnd(step, 36, i) * 9); d++) put(x, y - d, z, d > 5 ? WALL : STONE);
            }
            if (rest && Math.abs((t - from) % 34 - 17) < 0.23) for (int side = -1; side <= 1; side += 2) {
                int x = (int) Math.round(c * t - s * 3.4 * side), z = (int) Math.round(s * t + c * 3.4 * side);
                int high = 1 + (int) (rnd(x, 37, z) * 4);
                column(x, y + 1, z, high, BRICK, PILLAR, rnd(x, 38, z) < 0.6f ? LAMP : null);
            }
        }
    }

    /** Докуди тягнеться стежка до спогаду, рахуючи від середини пристані. */
    public static double roadEnd(int i) {
        AbyssLand.Isle to = AbyssLand.memory(i);
        return Math.hypot(to.x(), to.z()) - to.r() * 0.93;
    }

    /** Точка посередині стежки за t блоків від середини пристані: x, y під ногами, z. */
    public static double[] road(int i, double t) {
        AbyssLand.Isle to = AbyssLand.memory(i);
        double a = AbyssLand.angle(i), c = Math.cos(a), s = Math.sin(a), len = roadEnd(i);
        float k = AbyssLand.smooth((float) ((t - 27) / (len - 27)));
        return new double[]{Math.round(c * t) + 0.5, Math.round(AbyssLand.DOCK + (edgeTop(to, c, s) - AbyssLand.DOCK) * k - 5.5 * Math.sin(k * Math.PI)) + 1, Math.round(s * t) + 0.5};
    }

    /** Де на дикому острові стоїть скриня, або null. */
    public static int[] chest(AbyssLand.Isle s) {
        if (!s.wild() || s.r() <= 9 || rnd(s.seed(), 131, 1) >= 0.42f) return null;
        int kind = (int) (rnd(s.seed(), 132, 2) * 6), y = AbyssLand.top(s, s.x(), s.z()) + 1;
        return kind == 1 ? new int[]{s.x() + 2, y, s.z() - 2} : kind == 3 ? new int[]{s.x() + 1, y, s.z() - 1} : kind == 4 ? new int[]{s.x(), y, s.z()} : null;
    }

    /** На якій висоті острів зустрічає стежку. */
    private static int edgeTop(AbyssLand.Isle s, double c, double si) {
        for (double r = s.r() * 0.93; r > 0; r -= 1) {
            int t = AbyssLand.top(s, (int) Math.round(s.x() - c * r), (int) Math.round(s.z() - si * r));
            if (t > 0) return t;
        }
        return s.top();
    }

    private static int ground(AbyssLand.Isle s, int x, int z) {
        return AbyssLand.top(s, x, z);
    }

    // ---- Яр: двір посеред лісу ----

    private static void yard() {
        AbyssLand.Isle s = AbyssLand.memory(AbyssLand.YAR);
        int y = s.top();
        for (int x = -9; x <= 9; x++) for (int z = -9; z <= 9; z++) {
            double d = Math.hypot(x, z);
            if (d > 9.6) continue;
            int g = ground(s, s.x() + x, s.z() + z);
            int at = d < 7.5 ? y : Math.round(y + (g - y) * (float) ((d - 7.5) / 2.1));
            for (int up = 1; up < 12; up++) put(s.x() + x, at + up, s.z() + z, AIR);
            for (int k = Math.min(g, at) - 1; k < at; k++) put(s.x() + x, k, s.z() + z, SOIL);
            put(s.x() + x, at, s.z() + z, d < 7 && rnd(x, 51, z) < 0.35f ? SOIL : TURF);
        }
        for (int k = -6; k <= 6; k++) for (int side = 0; side < 4; side++) { // тин із ворітьми назустріч сліду
            int x = side == 0 ? -6 : side == 1 ? 6 : k, z = side == 2 ? -6 : side == 3 ? 6 : k;
            if (side == 3 && Math.abs(k) <= 1 || rnd(x, 52, z) < 0.12f) continue;
            put(s.x() + x, y + 1, s.z() + z, FENCE);
        }
        for (int side = -1; side <= 1; side += 2) column(s.x() + side * 2, y + 1, s.z() + 6, 3, LOG, LOG, null);
        for (int k = -2; k <= 2; k++) put(s.x() + k, y + 4, s.z() + 6, LOG_X);
        hut(s.x() - 3, y, s.z() - 3);
        put(s.x() + 4, y + 1, s.z() - 4, HAY);
        put(s.x() + 4, y + 2, s.z() - 4, HAY);
        put(s.x() + 3, y + 1, s.z() - 4, HAY);
    }

    private static void hut(int x, int y, int z) {
        for (int i = -2; i <= 2; i++) for (int j = -2; j <= 2; j++) {
            boolean wall = Math.abs(i) == 2 || Math.abs(j) == 2, corner = Math.abs(i) == 2 && Math.abs(j) == 2;
            put(x + i, y, z + j, PLANK);
            if (wall) for (int up = 1; up <= 3; up++) put(x + i, y + up, z + j, j == 2 && i == 0 && up < 3 ? AIR : corner ? BEAM : up == 2 && (i == 0 || j == 0) ? WINDOW : PLANK);
        }
        for (int k = 0; k <= 3; k++) for (int j = -3; j <= 3; j++) for (int side = -1; side <= 1; side += 2) put(x + side * (3 - k), y + 3 + k, z + j, k == 3 ? RIDGE : side < 0 ? ROOF_W : ROOF_E);
    }

    // ---- Вільга: стартовий острів і дзвони ----

    private static void pads() {
        AbyssLand.Isle s = AbyssLand.memory(AbyssLand.VILHA);
        for (int x = -7; x <= 7; x++) for (int z = -7; z <= 7; z++) {
            double d = Math.hypot(x, z);
            if (d < 7.4) put(s.x() + x, s.top(), s.z() + z, d > 6 ? BRICK : TILE);
        }
        for (int i = 0; i < 6; i++) {
            double a = Math.toRadians(i * 60 + 15);
            int x = s.x() + (int) Math.round(Math.cos(a) * 6.6), z = s.z() + (int) Math.round(Math.sin(a) * 6.6);
            column(x, s.top() + 1, z, 2 + (int) (rnd(x, 61, z) * 4), BRICK, PILLAR, i % 2 == 0 ? LAMP : null);
        }
        for (int i = 0; i < AbyssLand.PADS; i++) {
            AbyssLand.Isle p = AbyssLand.pad(i);
            int y = p.top();
            boolean last = i == AbyssLand.PADS - 1;
            for (int x = -9; x <= 9; x++) for (int z = -9; z <= 9; z++) {
                double d = Math.hypot(x, z);
                if (d < (last ? 8.4 : 3.6)) put(p.x() + x, y, p.z() + z, d > (last ? 7.3 : 2.6) ? BRICK : TILE);
            }
            // Дзвін висить на шибеничці з краю
            int bx = p.x(), bz = p.z();
            column(bx + 2, y + 1, bz, 5, BRICK, LOG, LOG);
            put(bx + 1, y + 6, bz, LOG_X);
            put(bx, y + 6, bz, LOG_X);
            put(bx, y + 5, bz, CHAIN);
            put(bx, y + 4, bz, BELL);
        }
    }

    // ---- Глод: кузня ----

    private static void forge() {
        AbyssLand.Isle s = AbyssLand.memory(AbyssLand.HLOD);
        int y = s.top();
        for (int x = -24; x <= 24; x++) for (int z = -24; z <= 24; z++) {
            double d = Math.hypot(x, z);
            if (d > 23.4) continue;
            put(s.x() + x, y, s.z() + z, Math.abs(d - 22.6) < 0.8 || Math.abs(d - 7.5) < 0.6 ? BRICK : rnd(x, 71, z) < 0.12f ? COAL : d < 7 ? IRON : TILE);
            for (int up = 1; up < 7; up++) put(s.x() + x, y + up, s.z() + z, AIR);
        }
        for (int i = 0; i < PLATES; i++) {
            int[] p = plate(i);
            for (int x = -2; x <= 2; x++) for (int z = -2; z <= 2; z++) if (x * x + z * z <= 5) {
                put(p[0] + x, y, p[1] + z, THIN);
                put(p[0] + x, y - 1, p[1] + z, VEIN);
            }
        }
        // Ковадло завбільшки з хату
        for (int x = -3; x <= 3; x++) for (int z = -2; z <= 2; z++) {
            if (Math.abs(x) < 3) put(s.x() + x, y + 1, s.z() + z, IRON);
            if (Math.abs(x) < 2 && Math.abs(z) < 2) put(s.x() + x, y + 2, s.z() + z, IRON);
            put(s.x() + x, y + 3, s.z() + z, Math.abs(x) == 3 && Math.abs(z) == 2 ? AIR : IRON);
        }
        for (int i = 0; i < 8; i++) { // горна й ребра, що сходяться вгорі
            double a = Math.toRadians(22.5 + i * 45), c = Math.cos(a), q = Math.sin(a);
            for (double t = 0; t < 1; t += 0.02) {
                double r = 25.5 * Math.cos(t * 1.25), h = 24 * Math.sin(t * 1.5);
                for (int w = 0; w < (t < 0.5 ? 2 : 1); w++) put(s.x() + (int) Math.round(c * r - q * w), y + (int) Math.round(h), s.z() + (int) Math.round(q * r + c * w), t > 0.93 ? CHAIN : BRICK);
            }
            int x = s.x() + (int) Math.round(Math.cos(a + 0.39) * 24), z = s.z() + (int) Math.round(Math.sin(a + 0.39) * 24);
            for (int k = 0; k < 4; k++) put(x, y + 1 + k, z, k == 1 ? COAL : BRICK);
            put(x, y + 5, z, LAMP);
        }
    }

    // ---- Тур: брама ----

    private static void gate() {
        AbyssLand.Isle s = AbyssLand.memory(AbyssLand.TUR);
        int y = s.top();
        for (int x = -38; x <= 38; x++) {
            int wall = 15 - Math.abs(x) / 5 + (int) (rnd(x / 2, 81, 0) * 3);
            for (int z = -2; z <= 2; z++) {
                int g = ground(s, s.x() + x, s.z() + z);
                if (g < 0) continue;
                boolean open = Math.abs(x) <= 4;
                for (int up = g; up <= y + wall; up++) {
                    if (open && up > y && up <= y + 12 - Math.max(0, Math.abs(x) - 1)) continue;
                    if (Math.abs(z) == 2 && up > y + 2 && rnd(x, 82, up) < 0.22f) continue; // обтесане часом
                    put(s.x() + x, up, s.z() + z, Math.abs(z) == 2 && (up - y) % 5 == 0 ? BRICK : rnd(x, up, z) < 0.3f ? TILE : STONE);
                }
            }
        }
        for (int side = -1; side <= 1; side += 2) for (int x = 5; x <= 9; x++) for (int z = -4; z <= 4; z++) { // вежі
            boolean out = x == 5 || x == 9 || Math.abs(z) == 4;
            for (int up = 0; up <= 23; up++) if (out || up > 20) put(s.x() + side * x, y + up, s.z() + z, up % 6 == 0 ? BRICK : up > 21 && (x + z) % 2 == 0 ? AIR : rnd(x * side, up, z) < 0.25f ? TILE : STONE);
        }
        for (int side = -1; side <= 1; side += 2) for (int k = 0; k < 6; k++) put(s.x() + side * 7, y + 16 - k, s.z() + 5, k == 0 ? CHAIN : BANNER);
        for (int x = -9; x <= 9; x++) for (int z = 3; z <= 20; z++) { // бруківка перед брамою
            if (Math.abs(x) < 4 + rnd(x, 83, z) * 4 && ground(s, s.x() + x, s.z() + z) == y) put(s.x() + x, y, s.z() + z, rnd(x, 84, z) < 0.3f ? SOIL : TILE);
        }
        int[] l = lamp();
        for (int x = -2; x <= 2; x++) for (int z = -2; z <= 2; z++) if (x * x + z * z <= 5) put(l[0] + x, y, l[2] + z, BRICK);
        put(l[0], l[1], l[2], PILLAR);
        put(l[0], l[1] + 1, l[2], WALL);
    }

    // ---- Верес: дім Зорі ----

    private static void house() {
        AbyssLand.Isle s = AbyssLand.memory(AbyssLand.VERES);
        int y = ground(s, s.x(), s.z()), cx = s.x() - 3, cz = s.z();
        for (int x = -7; x <= 6; x++) for (int z = -7; z <= 7; z++) { // підвалини
            for (int k = y - 5; k < y; k++) put(cx + x, k, cz + z, SOIL);
            put(cx + x, y, cz + z, Math.abs(x) <= 5 && Math.abs(z) <= 5 ? PLANK : TURF);
            for (int up = 1; up < 14; up++) put(cx + x, y + up, cz + z, AIR);
        }
        for (int x = -5; x <= 5; x++) for (int z = -5; z <= 5; z++) {
            boolean ex = Math.abs(x) == 5, ez = Math.abs(z) == 5;
            if (!ex && !ez) continue;
            for (int up = 1; up <= 4; up++) {
                AbyssMat m = ex && ez ? BEAM : up == 4 ? ex ? BEAM_Z : BEAM_X : PLANK;
                if (x == 5 && z >= -2 && z <= 1 && (up == 2 || up == 3)) m = WINDOW; // вікно, у яке вона махала
                if (z == 5 && x == 1 && up < 3) m = up == 1 ? DOOR_LOW : DOOR_TOP;
                put(cx + x, y + up, cz + z, m);
            }
        }
        for (int k = 0; k <= 6; k++) for (int x = -6; x <= 6; x++) for (int side = -1; side <= 1; side += 2) { // двосхилий дах
            if (k == 6 && side == 1) continue;
            put(cx + x, y + 4 + k, cz + side * (6 - k), k == 6 ? RIDGE : side < 0 ? ROOF_N : ROOF_S);
            if (Math.abs(x) == 5 && k > 0) for (int z = 0; z < 6 - k; z++) put(cx + x, y + 4 + k, cz + side * z, PLANK);
        }
        put(cx - 4, y + 1, cz - 4, BED_HEAD);
        put(cx - 4, y + 1, cz - 3, BED_FOOT);
        put(cx + 3, y + 1, cz - 1, TABLE);
        put(cx + 3, y + 1, cz, BENCH);
        put(cx + 3, y + 2, cz - 1, CANDLE);
        put(cx - 4, y + 1, cz + 3, BOOKS);
        put(cx - 4, y + 2, cz + 3, BOOKS);
        put(cx - 4, y + 1, cz + 4, BOOKS);
        put(cx + 4, y + 1, cz + 4, POT);
        for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) put(cx + x, y + 1, cz + z, CARPET);
        for (int i = 0; i < STONES; i++) {
            int[] p = stone(i);
            int g = ground(s, p[0], p[1]);
            for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) {
                put(p[0] + x, g, p[1] + z, x == 0 && z == 0 ? VEIN : BRICK);
                for (int up = 1; up < 4; up++) put(p[0] + x, g + up, p[1] + z, AIR);
                for (int k = 1; k < 3; k++) put(p[0] + x, g - k, p[1] + z, SOIL);
            }
        }
    }

    // ---- Дно ----

    private static void bottom() {
        int y = AbyssLand.FLOOR - 1;
        for (int x = -34; x <= 34; x++) for (int z = -34; z <= 34; z++) {
            double d = Math.hypot(x, z);
            if (Math.abs(d - 9.5) < 0.5 || Math.abs(d - 30) < 0.5) put(x, y, z, VEIN);
        }
        for (int x = -1; x <= 1; x++) for (int z = 31; z <= 33; z++) { // озерце, що веде нагору
            put(x, y, z, POOL);
            put(x, y - 1, z, MIRROR);
        }
        for (int i = 0; i < 8; i++) {
            double a = Math.toRadians(22.5 + i * 45);
            int cx = (int) Math.round(Math.cos(a) * 20), cz = (int) Math.round(Math.sin(a) * 20), high = 7 + (int) (rnd(i, 91, 0) * 8);
            for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) for (int up = 1; up <= high - (x == 0 && z == 0 ? 0 : (int) (rnd(cx + x, 92, cz + z) * 3)); up++)
                put(cx + x, y + up, cz + z, up == 1 || up == high - 2 ? BRICK : PILLAR);
        }
    }

    // ---- Що росте й що загубилось ----

    private static final int TREE = 7;

    /** Рослини, дерева й уламки цього чанка. Кожна клітинка вирішує сама, а малює лише те, що в межах чанка. */
    public static void grow(int chunkX, int chunkZ, Canvas canvas) {
        int x0 = chunkX << 4, z0 = chunkZ << 4;
        Canvas out = (x, y, z, m) -> {
            if (x >> 4 == chunkX && z >> 4 == chunkZ && y > 0 && y < AbyssLand.HEIGHT) canvas.set(x, y, z, m);
        };
        List<AbyssLand.Isle> isles = AbyssLand.near(x0 + 8, z0 + 8, 26);
        for (AbyssLand.Isle s : isles) {
            if (!s.wild() && s.seed() >= 910) continue;
            AbyssRealm realm = s.wild() ? AbyssRealm.at(s.x(), s.z()) : AbyssRealm.VIOLET;
            int id = s.seed() - 900;
            // Трава й квіти
            if (id != AbyssLand.VILHA) for (int x = x0; x < x0 + 16; x++) for (int z = z0; z < z0 + 16; z++) {
                int y = AbyssLand.top(s, x, z);
                if (y < 0 || built(s, x, z)) continue;
                float g = rnd(x, 101, z), thick = 0.24f + 0.3f * AbyssLand.noise(x / 9f, z / 9f, 102);
                if (s.wild() && realm != AbyssRealm.VIOLET && own(out, realm, x, y, z, g)) continue;
                if (g < thick * 0.9f || g > 0.985f) if (s.seed() == 900 + AbyssLand.YAR && onTrail(x, z, 1.2)) continue; // сліди на стежці мають бути видні
                if (g < thick * 0.9f) out.set(x, y + 1, z, GRASS);
                else if (g > 0.985f) out.set(x, y + 1, z, BLOOM);
            }
            // Краплі-ліхтарі під островом
            for (int cx = Math.floorDiv(x0 - 1, 9); cx <= Math.floorDiv(x0 + 16, 9); cx++) for (int cz = Math.floorDiv(z0 - 1, 9); cz <= Math.floorDiv(z0 + 16, 9); cz++) {
                int x = cx * 9 + (int) (rnd(cx, 111, cz) * 9), z = cz * 9 + (int) (rnd(cx, 112, cz) * 9);
                if (rnd(cx, 113, cz) > 0.5f || AbyssLand.top(s, x, z) < 0 || AbyssLand.edge(s, x, z) > 0.9f) continue;
                int low = Math.round(AbyssLand.bottom(s, x, z)), n = 1 + (int) (rnd(cx, 114, cz) * 7);
                if (low - n < AbyssLand.SEA + 2) continue;
                for (int k = 1; k <= n; k++) out.set(x, low - k, z, STRAND);
                out.set(x, low - n - 1, z, LAMP);
            }
            // Дерева: у кожного острова своя барва
            float hue = rnd(s.seed(), 125, 0);
            AbyssMat leaf = id == AbyssLand.VERES ? LEAF_EMBER : id == AbyssLand.TUR ? LEAF_PALE : !s.wild() || hue < 0.5f ? LEAF : hue < 0.78f ? LEAF_PALE : LEAF_EMBER;
            float many = s.wild() ? 0.2f + 0.25f * rnd(s.seed(), 121, 0) : id == AbyssLand.YAR ? 0.62f : id == AbyssLand.VERES ? 0.16f : id == AbyssLand.TUR ? 0.1f : 0;
            for (int cx = Math.floorDiv(x0 - 9, TREE); cx <= Math.floorDiv(x0 + 25, TREE) && many > 0; cx++) for (int cz = Math.floorDiv(z0 - 9, TREE); cz <= Math.floorDiv(z0 + 25, TREE); cz++) {
                if (rnd(cx, 122, cz) > many) continue;
                int x = cx * TREE + 1 + (int) (rnd(cx, 123, cz) * (TREE - 2)), z = cz * TREE + 1 + (int) (rnd(cx, 124, cz) * (TREE - 2));
                float q = AbyssLand.edge(s, x, z);
                if (q > 0.84f || built(s, x, z) || id == AbyssLand.YAR && onTrail(x, z, 3.2)) continue;
                if (id == AbyssLand.TUR && Math.abs(x - s.x()) < 26) continue;
                tree(out, x, AbyssLand.top(s, x, z) + 1, z, s.wild() && s.r() < 10, realm == AbyssRealm.ASH && rnd(x, 147, z) < 0.55f ? AIR : leaf);
            }
            if (s.wild() && s.r() > 9 && rnd(s.seed(), 131, 1) < 0.42f) relic(out, s);
        }
    }

    /** Своє в кожному краї: галявини крижаних уламків, рожеві зарості, плями жару. */
    private static boolean own(Canvas out, AbyssRealm realm, int x, int y, int z, float g) {
        float spot = AbyssLand.noise(x / 6f, z / 6f, 151), wide = AbyssLand.noise(x / 13f, z / 13f, 152);
        switch (realm) {
            case ICE -> {
                if (spot < 0.34f || g > 0.62f) return false;
                out.set(x, y + 1, z, SHARD);
            }
            case BLOOM -> {
                if (g > 0.945f && g <= 0.985f) out.set(x, y + 1, z, BLOOM);
                else if (wide > 0.12f && g < 0.4f) out.set(x, y + 1, z, VEIL);
                else return false;
            }
            default -> {
                if (spot > 0.5f && wide > -0.1f) out.set(x, y, z, COAL);
                else if (spot > 0.36f && g < 0.3f) out.set(x, y + 1, z, BUD);
                else return g < 0.2f; // трави тут рідше
            }
        }
        return true;
    }

    /** Тут уже щось збудовано. */
    private static boolean built(AbyssLand.Isle s, int x, int z) {
        int dx = x - s.x(), dz = z - s.z(), id = s.seed() - 900;
        double d = Math.hypot(dx, dz);
        if (s.wild()) return false;
        return switch (id) {
            case AbyssLand.YAR -> d < 9.5;
            case AbyssLand.HLOD -> d < 27;
            case AbyssLand.TUR -> Math.abs(dx) < 9 && dz > 0 && dz < 21 || Math.abs(dz) < 6;
            case AbyssLand.VERES -> dx > -12 && dx < 6 && Math.abs(dz) < 9 || dx > 6 && d < 23;
            case 90 -> true;
            default -> false;
        };
    }

    /** Чорнильне дерево: стовбур вигинається, крона стікає донизу пасмами. */
    private static void tree(Canvas out, int x, int y, int z, boolean small, AbyssMat leaf) {
        float turn = rnd(x, 141, z) * 6.28f, bend = 1.5f + 3 * rnd(x, 142, z);
        int high = small ? 4 + (int) (rnd(x, 143, z) * 3) : 6 + (int) (rnd(x, 143, z) * 7);
        double px = x, pz = z;
        for (int i = 0; i < high; i++) {
            double t = i / (double) high, ox = x + Math.cos(turn) * bend * t * t, oz = z + Math.sin(turn) * bend * t * t;
            int bx = (int) Math.round(ox), bz = (int) Math.round(oz);
            out.set(bx, y + i, bz, LOG);
            if (bx != (int) Math.round(px) || bz != (int) Math.round(pz)) out.set((int) Math.round(px), y + i, (int) Math.round(pz), LOG);
            if (i == 0) for (int k = 0; k < 4; k++) if (rnd(x + k, 144, z) < 0.45f) out.set(x + (k == 0 ? 1 : k == 1 ? -1 : 0), y, z + (k == 2 ? 1 : k == 3 ? -1 : 0), k < 2 ? LOG_X : LOG_Z);
            px = ox;
            pz = oz;
        }
        int cx = (int) Math.round(px), cz = (int) Math.round(pz), cy = y + high, wide = small ? 2 : 3 + (int) (rnd(x, 145, z) * 2);
        if (leaf == AIR) { // обгоріле: лише голі гілки
            for (int k = 0; k < 4; k++) if (rnd(x + k, 148, z) < 0.75f) for (int i = 1; i <= 1 + (int) (rnd(x, 149, z + k) * wide); i++)
                out.set(cx + (k == 0 ? i : k == 1 ? -i : 0), cy - 1 - k + i / 2, cz + (k == 2 ? i : k == 3 ? -i : 0), k < 2 ? LOG_X : LOG_Z);
            out.set(cx, cy, cz, LOG);
            return;
        }
        for (int i = -wide; i <= wide; i++) for (int j = -wide; j <= wide; j++) {
            double d = Math.hypot(i, j) / (wide + 0.35), n = rnd(x + i, 146, z + j);
            if (d > 1) continue;
            int lift = (int) Math.round(1.6 * (1 - d * d)); // парасолька
            if (n > 0.12 * d) out.set(cx + i, cy + lift - 1, cz + j, leaf);
            if (d < 0.6) out.set(cx + i, cy + lift, cz + j, leaf);
            if (d > 0.45 && n > 0.45) { // пасма
                int len = 1 + (int) ((n - 0.45) * (small ? 5 : 11));
                for (int k = 1; k <= len; k++) out.set(cx + i, cy + lift - 1 - k, cz + j, STRAND);
                if (n > 0.93) out.set(cx + i, cy + lift - 2 - len, cz + j, LAMP);
            }
        }
        out.set(cx, cy, cz, LOG);
    }

    /** Уламки верхнього світу: те, що хтось пам'ятав, але не весь. */
    private static void relic(Canvas out, AbyssLand.Isle s) {
        int kind = (int) (rnd(s.seed(), 132, 2) * 6), x = s.x(), z = s.z(), y = AbyssLand.top(s, x, z);
        for (int i = -4; i <= 4; i++) for (int j = -4; j <= 4; j++) if (i * i + j * j < 20) {
            int g = AbyssLand.top(s, x + i, z + j);
            for (int k = Math.min(g, y); k <= y; k++) out.set(x + i, k, z + j, k == y ? TURF : SOIL);
            for (int k = y + 1; k < y + 7; k++) out.set(x + i, k, z + j, AIR);
        }
        switch (kind) {
            case 0 -> { // двері, що нікуди не ведуть
                for (int i = -1; i <= 1; i += 2) for (int k = 1; k <= 3; k++) out.set(x + i, y + k, z, BEAM);
                for (int i = -1; i <= 1; i++) out.set(x + i, y + 4, z, BEAM_X);
                out.set(x, y + 1, z, DOOR_LOW);
                out.set(x, y + 2, z, DOOR_TOP);
                out.set(x, y + 3, z, PLANK);
            }
            case 1 -> { // стіл, за яким ще сидять
                out.set(x, y + 1, z, TABLE);
                out.set(x, y + 2, z, CANDLE);
                out.set(x - 1, y + 1, z, BENCH);
                out.set(x + 1, y + 1, z, BENCH);
                for (int i = -2; i <= 2; i++) for (int j = -2; j <= 2; j++) out.set(x + i, y, z + j, PLANK);
                out.set(x + 2, y + 1, z - 2, CHEST);
            }
            case 2 -> { // город
                for (int i = -2; i <= 2; i++) {
                    out.set(x + i, y + 1, z + 2, FENCE);
                    out.set(x + i, y + 1, z - 2, FENCE);
                }
                out.set(x, y + 1, z, PUMPKIN);
                out.set(x + 1, y + 1, z - 1, PUMPKIN);
                out.set(x - 2, y + 1, z + 1, HAY);
            }
            case 3 -> { // кут кімнати
                for (int i = -2; i <= 2; i++) for (int j = -2; j <= 2; j++) out.set(x + i, y, z + j, PLANK);
                for (int i = -2; i <= 2; i++) for (int k = 1; k <= 3 - Math.max(0, i); k++) {
                    out.set(x + i, y + k, z - 2, k == 2 && i == 0 ? WINDOW : PLANK);
                    out.set(x - 2, y + k, z + i, PLANK);
                }
                out.set(x - 1, y + 1, z - 1, BED_HEAD);
                out.set(x - 1, y + 1, z, BED_FOOT);
                out.set(x + 1, y + 1, z - 1, CHEST);
            }
            case 4 -> { // мала криниця без води
                for (int i = 0; i < 5; i++) {
                    double a = i * 1.2566 + s.seed();
                    int px = x + (int) Math.round(Math.cos(a) * 3), pz = z + (int) Math.round(Math.sin(a) * 3);
                    for (int k = 1; k <= 1 + (int) (rnd(px, 133, pz) * 4); k++) out.set(px, y + k, pz, k == 1 ? BRICK : PILLAR);
                }
                out.set(x, y + 1, z, CHEST);
            }
            default -> { // дзвін без дзвіниці
                for (int k = 1; k <= 5; k++) out.set(x + 1, y + k, z, LOG);
                out.set(x, y + 5, z, LOG_X);
                out.set(x, y + 4, z, CHAIN);
                out.set(x, y + 3, z, BELL);
            }
        }
    }
}
