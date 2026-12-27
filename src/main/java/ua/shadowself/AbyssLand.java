package ua.shadowself;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.Map;

/**
 * Земля Безодні: чиста математика, стовпчик за стовпчиком. Острови - це краплі, що зависли над морем: зверху пласкі,
 * знизу витягнуті у хвіст. Посередині пристань, довкола неї пʼять спогадів, під нею, на дні моря, купол.
 */
public final class AbyssLand {
    public static final int HEIGHT = 256, SEA = 40;
    /** Пристань: де стоять криниці. */
    public static final int DOCK = 64, DOCK_R = 30;
    /** Купол на дні: підлога, радіус, найвища точка. */
    public static final int FLOOR = 5, DOME_R = 36, DOME_TOP = 33;
    /** Спогади в порядку літопису: кут у градусах, відстань, висота, радіус, глибина. */
    public static final int YAR = 0, VILHA = 1, HLOD = 2, TUR = 3, VERES = 4;
    private static final int[][] MEMORY = {{-90, 168, 70, 58, 52}, {-18, 136, 72, 20, 34}, {54, 156, 60, 38, 46}, {126, 160, 66, 42, 44}, {198, 150, 78, 27, 48}};
    private static final int CELL = 58;
    /** Далеко на сході лежать Лігва гравців, далеко на заході - спуски щоденної глибини; своїх островів там немає. */
    public static final int FAR = 3600;

    /** Один острів. */
    public record Isle(int x, int z, int top, float r, float depth, int seed, boolean wild) {
    }

    /** Острівці Вільги: куди тягнуться містки, один за одним. */
    public static final int PADS = 6;
    private static final Isle[] LANDMARK = new Isle[MEMORY.length + 1 + PADS];
    private static final Map<Long, Isle> CELLS = new ConcurrentHashMap<>();
    private static final Isle NONE = new Isle(0, 0, 0, 0, 0, 0, false);

    static {
        for (int i = 0; i < MEMORY.length; i++) {
            double a = Math.toRadians(MEMORY[i][0]);
            LANDMARK[i] = new Isle((int) Math.round(Math.cos(a) * MEMORY[i][1]), (int) Math.round(Math.sin(a) * MEMORY[i][1]), MEMORY[i][2], MEMORY[i][3], MEMORY[i][4], 900 + i, false);
        }
        LANDMARK[MEMORY.length] = new Isle(0, 0, DOCK, DOCK_R, 20, 990, false);
        double a = Math.toRadians(MEMORY[VILHA][0]);
        for (int i = 0; i < PADS; i++) {
            double far = MEMORY[VILHA][1] + 42 + i * 24, off = i == PADS - 1 ? 0 : i % 2 == 0 ? 13 : -13;
            LANDMARK[MEMORY.length + 1 + i] = new Isle((int) Math.round(Math.cos(a) * far - Math.sin(a) * off), (int) Math.round(Math.sin(a) * far + Math.cos(a) * off), MEMORY[VILHA][2] + 3 + i * 4, i == PADS - 1 ? 13 : 6.5f, i == PADS - 1 ? 30 : 17, 920 + i, false);
        }
    }

    private AbyssLand() {
    }

    public static Isle memory(int i) {
        return LANDMARK[i];
    }

    /** Острівець Вільги, від першого до останнього. */
    public static Isle pad(int i) {
        return LANDMARK[MEMORY.length + 1 + i];
    }

    public static double angle(int i) {
        return Math.toRadians(MEMORY[i][0]);
    }

    // ---- Шум ----

    static int hash(int x, int y, int z) {
        int h = x * 374761393 + y * 668265263 + z * 2147483647 * 31 + 974711;
        h = (h ^ h >>> 13) * 1274126177;
        h = (h ^ h >>> 16) * 668265263;
        return h ^ h >>> 15;
    }

    /** Від 0 до 1. */
    public static float rnd(int x, int y, int z) {
        return (hash(x, y, z) >>> 8) / 16777216f;
    }

    private static float ease(float t) {
        return t * t * t * (t * (t * 6 - 15) + 10);
    }

    /** Гладкий шум від -1 до 1. */
    static float noise(float x, float y, float z) {
        int ix = (int) Math.floor(x), iy = (int) Math.floor(y), iz = (int) Math.floor(z);
        float fx = ease(x - ix), fy = ease(y - iy), fz = ease(z - iz), v = 0;
        for (int i = 0; i < 8; i++) {
            int a = i & 1, b = i >> 1 & 1, c = i >> 2;
            v += rnd(ix + a, iy + b, iz + c) * (a == 1 ? fx : 1 - fx) * (b == 1 ? fy : 1 - fy) * (c == 1 ? fz : 1 - fz);
        }
        return v * 2 - 1;
    }

    static float noise(float x, float z, int seed) {
        int ix = (int) Math.floor(x), iz = (int) Math.floor(z);
        float fx = ease(x - ix), fz = ease(z - iz);
        float a = rnd(ix, seed, iz) * (1 - fx) + rnd(ix + 1, seed, iz) * fx, b = rnd(ix, seed, iz + 1) * (1 - fx) + rnd(ix + 1, seed, iz + 1) * fx;
        return (a * (1 - fz) + b * fz) * 2 - 1;
    }

    // ---- Острови ----

    /** Дикий острів клітинки, або null: поруч зі спогадами й на стежках до них порожньо. */
    private static Isle cell(int cx, int cz) {
        Isle got = CELLS.computeIfAbsent((long) cx << 32 | cz & 0xFFFFFFFFL, k -> {
            if (CELLS.size() > 20000) CELLS.clear();
            if (rnd(cx, 1, cz) > 0.62f || Math.abs(cx * CELL) > FAR - 200) return NONE;
            int x = cx * CELL + (int) (rnd(cx, 2, cz) * (CELL - 14)) + 7, z = cz * CELL + (int) (rnd(cx, 3, cz) * (CELL - 14)) + 7;
            float size = rnd(cx, 4, cz), r = 6 + 17 * size * size;
            int top = (int) (52 + 66 * (float) Math.pow(rnd(cx, 5, cz), 1.5));
            for (Isle m : LANDMARK) if (Math.hypot(x - m.x, z - m.z) < m.r + r + 16) return NONE;
            for (int i = 0; i < MEMORY.length; i++) { // стежка від пристані має бути видна здалеку
                double a = angle(i), along = x * Math.cos(a) + z * Math.sin(a), off = Math.abs(-x * Math.sin(a) + z * Math.cos(a));
                if (along > 0 && along < MEMORY[i][1] && off < r + 9) return NONE;
            }
            return new Isle(x, z, top, r, r * (1.1f + 1.1f * rnd(cx, 6, cz)), hash(cx, 7, cz) & 0xFFFF, true);
        });
        return got == NONE ? null : got;
    }

    /** Усі острови, що можуть дістати до цього стовпчика. */
    public static List<Isle> near(int x, int z, float more) {
        List<Isle> list = new ArrayList<>(6);
        for (Isle m : LANDMARK) if (Math.abs(x - m.x) < m.r * 1.25f + more && Math.abs(z - m.z) < m.r * 1.25f + more) list.add(m);
        int cx = Math.floorDiv(x, CELL), cz = Math.floorDiv(z, CELL);
        for (int i = -1; i <= 1; i++) for (int j = -1; j <= 1; j++) {
            Isle s = cell(cx + i, cz + j);
            if (s != null && Math.abs(x - s.x) < s.r * 1.25f + more && Math.abs(z - s.z) < s.r * 1.25f + more) list.add(s);
        }
        return list;
    }

    /** Наскільки далеко від середини: 0 посередині, 1 на самому краю. */
    static float edge(Isle s, float x, float z) {
        float dx = x - s.x, dz = z - s.z, d = (float) Math.sqrt(dx * dx + dz * dz);
        if (d < 0.01f) return 0;
        // Край хвилястий, але без вузьких зубців: шум береться за напрямком, а не за місцем
        float a = dx / d, b = dz / d, wave = s.seed >= 990 && s.seed < 1000 && !s.wild ? 0.03f : 0.17f;
        return d / (s.r * (1 + wave * noise(a * 1.7f + s.seed, b * 1.7f, s.seed) + 0.6f * wave * noise(a * 4.1f, b * 4.1f + s.seed, s.seed + 1)));
    }

    /** Верх острова в цьому місці, або -1, якщо його тут немає. */
    public static int top(Isle s, int x, int z) {
        float q = edge(s, x, z);
        if (q >= 1) return -1;
        float hill = s.wild ? s.r * 0.16f * (1 - q * q) * (0.4f + noise(x / 19f, z / 19f, s.seed)) + 1.4f * noise(x / 7f, z / 7f, s.seed + 5) * (1 - q) : relief(s, x, z, q);
        return Math.round(s.top + hill - (q > 0.86f ? (q - 0.86f) * 14 : 0));
    }

    /** Спогади мають власний рельєф, щоб на них було де битися. */
    private static float relief(Isle s, int x, int z, float q) {
        int id = s.seed - 900;
        if (id == YAR) { // ліс у западині між пагорбами
            float hills = noise(x / 23f, z / 23f, 41) * 5 + noise(x / 9f, z / 9f, 42) * 1.6f;
            return hills * (0.35f + 0.65f * Math.min(1, q * 1.5f)) + 5 * Math.max(0, q - 0.6f);
        }
        if (id == HLOD) return q < 0.62f ? 0 : 6.5f * smooth((q - 0.62f) / 0.2f) + 2.2f * noise(x / 6f, z / 6f, 43) * smooth((q - 0.68f) / 0.2f); // чаша кузні
        if (id == TUR) return 0.9f * noise(x / 14f, z / 14f, 44) * smooth((q - 0.55f) / 0.3f);
        if (id == VERES) return 6 * smooth(1 - q * 1.15f) + 0.8f * noise(x / 8f, z / 8f, 45) * smooth((q - 0.45f) * 4); // дім на пагорбі
        if (id == VILHA) return 0;
        return 0;
    }

    static float smooth(float t) {
        t = Math.max(0, Math.min(1, t));
        return t * t * (3 - 2 * t);
    }

    /** Низ: широкі плечі краплі й довгий хвіст посередині. */
    static float bottom(Isle s, int x, int z) {
        float q = edge(s, x, z), rib = noise(x / 5f, z / 5f, s.seed + 9);
        float shoulders = 0.34f * (1 - q * q), tail = 0.66f * (float) Math.exp(-(q * q) / 0.075f);
        return s.top - 2 - s.depth * (shoulders + tail) * (1 + 0.16f * rib) - 1.5f * (1 - q);
    }

    // ---- Шпилі, що стоять на самому дні ----

    private static final int SPIRE = 104;

    private static void spires(int x, int z, AbyssMat[] out) {
        int cx = Math.floorDiv(x, SPIRE), cz = Math.floorDiv(z, SPIRE);
        for (int i = -1; i <= 1; i++) for (int j = -1; j <= 1; j++) {
            int a = cx + i, b = cz + j;
            if (rnd(a, 21, b) > 0.4f) continue;
            float px = a * SPIRE + 14 + rnd(a, 22, b) * (SPIRE - 28), pz = b * SPIRE + 14 + rnd(a, 23, b) * (SPIRE - 28);
            if (Math.abs(x - px) > 22 || Math.abs(z - pz) > 22 || Math.hypot(px, pz) < DOME_R + 24) continue;
            boolean clear = true;
            for (Isle m : LANDMARK) clear &= Math.hypot(px - m.x, pz - m.z) > m.r + 16;
            if (!clear) continue;
            float high = SEA + 14 + 66 * rnd(a, 24, b), wide = 5 + 4 * rnd(a, 25, b), turn = rnd(a, 26, b) * 6.28f;
            for (int y = 1; y < high; y++) { // вигинається, як застигла цівка
                float t = y / high, sway = 7 * t * t, ox = px + sway * (float) Math.cos(turn + t * 2.6f), oz = pz + sway * (float) Math.sin(turn + t * 2.6f);
                float r = wide * (float) Math.pow(1 - t, 0.75) * (1 + 0.2f * noise(y / 6f, a * 3.1f, b * 5.7f)) + 0.35f, d = (float) Math.hypot(x - ox, z - oz);
                if (d < r) out[y] = d < r * 0.45f && rnd(x, y, z) < 0.12f ? AbyssMat.VEIN : AbyssMat.STONE;
            }
        }
    }

    // ---- Стовпчик цілком ----

    /** Заповнює стовпчик висотою HEIGHT. */
    public static void column(int x, int z, AbyssMat[] out) {
        for (int y = 0; y < HEIGHT; y++) out[y] = y == 0 ? AbyssMat.FILM : y <= SEA ? AbyssMat.SEA : AbyssMat.AIR;
        if (Math.abs(x) > FAR) {
            if (x < 0) java.util.Arrays.fill(out, 1, HEIGHT, AbyssMat.AIR); // під спусками немає навіть моря
            return;
        }
        spires(x, z, out);
        for (Isle s : near(x, z, 0)) {
            int top = top(s, x, z);
            if (top < 0) continue;
            int low = Math.max(1, Math.round(bottom(s, x, z)));
            for (int y = low; y <= top; y++) {
                int deep = top - y;
                AbyssMat m = deep == 0 ? AbyssMat.TURF : deep < 3 ? AbyssMat.SOIL : AbyssMat.STONE;
                if (m == AbyssMat.STONE) {
                    float v = Math.abs(noise(x / 11f, y / 8f, z / 11f)); // жили: тонкі поверхні, де шум міняє знак
                    if (v < 0.035f && noise(x / 29f, y / 29f + 40, z / 29f) > 0.05f) m = AbyssMat.VEIN;
                }
                out[y] = m;
            }
        }
        dome(x, z, out);
    }

    private static void dome(int x, int z, AbyssMat[] out) {
        float d = (float) Math.sqrt(x * x + z * z);
        if (d > DOME_R + 2) return;
        for (int y = FLOOR - 3; y <= DOME_TOP + 1; y++) {
            float h = (y - FLOOR) / (float) (DOME_TOP - FLOOR), in = y < FLOOR ? DOME_R : DOME_R * (float) Math.sqrt(Math.max(0, 1 - h * h));
            if (d > in + 1.2f && !(h > 1 && d < DOME_R * 0.45f)) continue;
            boolean shell = d > in - 0.2f || y > DOME_TOP;
            out[y] = shell ? AbyssMat.FILM : y < FLOOR - 1 ? AbyssMat.STONE : y == FLOOR - 1 ? AbyssMat.MIRROR : AbyssMat.AIR;
        }
    }
}
