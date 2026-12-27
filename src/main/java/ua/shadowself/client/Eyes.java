package ua.shadowself.client;

import ua.shadowself.ShadowWeapon;

/**
 * Удари від першого лиця. Тут зброю веде не скелет, а власний шлях перед очима: лезо весь час у кадрі, іде однією дугою,
 * після удару лишається там, де спинилось, і звідти ж починається наступний.
 * <p>
 * Рядок таблиці: мить, кисть (праворуч, угору, від ока), куди дивиться лезо, поворот довкола леза в градусах.
 * Мить - не тіки, а частини удару: 0 - початок, 1 - занесено, 2 - лезо торкається ворога, 3 - розмах скінчився, 4 - зброя рушає назад.
 */
final class Eyes {
    private static final float[][]
            // Згори праворуч навскоси донизу
            DOWN = table("""
            0     0.46 -0.40 -0.78   -0.10  0.90 -0.36     0
            1     0.62 -0.20 -0.66    0.42  0.88  0.05     0
            1.5   0.46 -0.18 -0.78    0.02  0.78 -0.55     0
            2     0.20 -0.27 -0.88   -0.56  0.34 -0.72     0
            2.5  -0.06 -0.38 -0.84   -0.84 -0.06 -0.50     0
            3    -0.20 -0.43 -0.78   -0.92 -0.16 -0.32     0
            3.5  -0.18 -0.44 -0.76   -0.90  0.10 -0.38     0
            4    -0.10 -0.45 -0.74   -0.84  0.36 -0.40     0
            """),
            // Навідліг: знизу ліворуч угору
            UP = table("""
            0    -0.10 -0.45 -0.74   -0.84  0.36 -0.40     0
            1    -0.24 -0.45 -0.70   -0.95 -0.06 -0.22     0
            1.5  -0.12 -0.42 -0.80   -0.82  0.04 -0.58     0
            2     0.16 -0.32 -0.88   -0.22  0.36 -0.90     0
            2.5   0.44 -0.22 -0.82    0.52  0.54 -0.60     0
            3     0.58 -0.16 -0.74    0.76  0.60 -0.18     0
            3.5   0.58 -0.22 -0.74    0.62  0.76 -0.12     0
            4     0.54 -0.32 -0.76    0.24  0.94 -0.16     0
            """),
            // Обіруч з-над голови
            CHOP = table("""
            0     0.50 -0.32 -0.76    0.20  0.94 -0.16    20
            1     0.26  0.08 -0.66    0.24  0.90  0.32    60
            1.5   0.22  0.06 -0.76    0.12  0.86 -0.44    62
            2     0.17 -0.16 -0.88   -0.06  0.30 -0.94    58
            2.5   0.14 -0.38 -0.88   -0.14 -0.18 -0.96    52
            3     0.12 -0.47 -0.84   -0.18 -0.34 -0.90    50
            3.5   0.13 -0.48 -0.82   -0.22 -0.10 -0.94    46
            4     0.16 -0.48 -0.80   -0.30  0.30 -0.88    36
            """),
            // Оберт: лезо двічі пролітає перед очима
            ROUND = table("""
            0     0.24 -0.46 -0.78   -0.24  0.44 -0.84    30
            1     0.62 -0.32 -0.64    0.70  0.60  0.10     0
            1.5   0.46 -0.28 -0.78    0.30  0.42 -0.80     0
            2     0.14 -0.29 -0.88   -0.50  0.20 -0.80     0
            2.25 -0.30 -0.36 -0.74   -0.96  0.10 -0.20     0
            2.40 -0.70 -0.60 -0.30   -0.60  0.10  0.75     0
            2.52  0.10 -1.15 -0.05    0.30  0.10  0.95     0
            2.64  0.80 -0.55 -0.35    0.92  0.22  0.20     0
            2.78  0.44 -0.30 -0.78    0.24  0.34 -0.86     0
            2.9   0.08 -0.34 -0.88   -0.62  0.14 -0.74     0
            3    -0.18 -0.42 -0.78   -0.92  0.00 -0.36     0
            3.5  -0.16 -0.44 -0.76   -0.88  0.20 -0.38     0
            4    -0.06 -0.46 -0.74   -0.76  0.50 -0.40     0
            """),
            // Укол від плеча просто в перехрестя
            STAB = table("""
            0     0.46 -0.40 -0.70   -0.36  0.46 -0.80     0
            1     0.62 -0.42 -0.36   -0.46  0.36 -0.82   -36
            1.5   0.50 -0.40 -0.62   -0.40  0.34 -0.86   -10
            2     0.29 -0.33 -1.02   -0.30  0.33 -0.89    40
            2.5   0.26 -0.31 -1.12   -0.27  0.31 -0.90    52
            3     0.27 -0.32 -1.10   -0.28  0.32 -0.90    52
            3.5   0.36 -0.38 -0.86   -0.32  0.44 -0.84    26
            4     0.44 -0.42 -0.72   -0.36  0.60 -0.72     6
            """),
            // Низом, понад самою травою
            LOW = table("""
            0     0.46 -0.44 -0.76    0.10  0.60 -0.76     0
            1     0.66 -0.40 -0.62    0.90  0.16 -0.20     0
            1.5   0.50 -0.38 -0.76    0.46  0.10 -0.86     0
            2     0.18 -0.38 -0.88   -0.44  0.12 -0.88     0
            2.5  -0.12 -0.42 -0.82   -0.88  0.06 -0.46     0
            3    -0.24 -0.46 -0.74   -0.95  0.04 -0.26     0
            3.5  -0.20 -0.46 -0.74   -0.90  0.22 -0.32     0
            4    -0.08 -0.47 -0.74   -0.74  0.54 -0.38     0
            """),
            // Кидок із-за голови
            FLING = table("""
            0     0.50 -0.34 -0.74   -0.20  0.60 -0.76     0
            1     0.56 -0.02 -0.42   -0.16  0.22 -0.96     0
            1.5   0.46 -0.02 -0.66   -0.14  0.12 -0.98     0
            2     0.22 -0.16 -1.02   -0.10  0.00 -0.99     0
            2.5   0.06 -0.36 -0.98   -0.20 -0.30 -0.92     0
            3    -0.02 -0.48 -0.86   -0.34 -0.36 -0.86     0
            4     0.20 -0.50 -0.78   -0.36  0.40 -0.84     0
            """);

    /** Кулаки: мить, той, що б'є (убік, угору, від ока), і другий. Бік рахується від середини екрана. */
    private static final float[][]
            JAB = table("""
            0     0.42 -0.30 -0.95    0.42 -0.30 -0.95   0
            1     0.60 -0.36 -0.58    0.32 -0.22 -1.06   0
            2     0.10 -0.11 -1.34    0.46 -0.35 -0.80   0
            2.6   0.05 -0.09 -1.44    0.49 -0.38 -0.74   0
            3.3   0.20 -0.18 -1.16    0.45 -0.34 -0.85   0
            4     0.40 -0.29 -0.97    0.42 -0.30 -0.94   0
            """),
            HOOK = table("""
            0     0.42 -0.30 -0.95    0.42 -0.30 -0.95   0
            1     0.82 -0.24 -0.60    0.36 -0.20 -0.98   0
            1.5   0.66 -0.12 -0.98    0.40 -0.24 -0.90   0
            2     0.14 -0.10 -1.18    0.46 -0.32 -0.82   0
            2.6  -0.18 -0.14 -1.06    0.52 -0.36 -0.76   0
            3.3   0.06 -0.26 -0.98    0.47 -0.33 -0.86   0
            4     0.40 -0.30 -0.95    0.42 -0.30 -0.94   0
            """),
            RISE = table("""
            0     0.42 -0.30 -0.95    0.42 -0.30 -0.95   0
            1     0.40 -0.66 -0.56    0.36 -0.22 -1.00   0
            1.5   0.28 -0.48 -0.90    0.40 -0.28 -0.92   0
            2     0.13 -0.06 -1.12    0.46 -0.36 -0.82   0
            2.6   0.10  0.20 -1.06    0.48 -0.40 -0.78   0
            3.3   0.22  0.00 -0.98    0.45 -0.35 -0.86   0
            4     0.40 -0.28 -0.95    0.42 -0.30 -0.94   0
            """),
            SMASH = table("""
            0     0.42 -0.30 -0.95    0.42 -0.30 -0.95   0
            1     0.30  0.20 -0.74    0.30  0.20 -0.74   0
            1.5   0.28  0.16 -0.92    0.28  0.16 -0.92   0
            2     0.25 -0.28 -1.14    0.25 -0.28 -1.14   0
            2.6   0.25 -0.52 -1.10    0.25 -0.52 -1.10   0
            3.3   0.30 -0.50 -1.02    0.30 -0.50 -1.02   0
            4     0.40 -0.34 -0.96    0.40 -0.34 -0.96   0
            """),
            DRIVE = table("""
            0     0.50 -0.24 -0.62    0.30 -0.26 -1.08   0
            1     0.56 -0.26 -0.54    0.30 -0.24 -1.06   0
            2     0.05 -0.07 -1.50    0.50 -0.36 -0.72   0
            2.8   0.03 -0.06 -1.56    0.52 -0.38 -0.70   0
            3.4   0.14 -0.14 -1.30    0.48 -0.35 -0.80   0
            4     0.38 -0.28 -0.98    0.42 -0.30 -0.94   0
            """);

    /** Де кулак перед очима; null - цей рух ведуть кути скелета. */
    static float[] fist(Moves act, float tick, boolean strong, int side) {
        float[][] rows = switch (act) {
            case FIST_1, RUN_FIST, DASH_FIST -> JAB;
            case FIST_2 -> HOOK;
            case FIST_3, JUMP_FIST, ROLL_FIST -> RISE;
            case SLAM, FALL_FIST -> SMASH;
            case PUNCH -> DRIVE;
            default -> null;
        };
        if (rows == null) return null;
        if (act == Moves.FIST_2) strong = !strong; // гак б'є друга рука
        float s = part(act, tick);
        int n = rows.length, i = 0, c = strong ? 1 : 4;
        while (i < n - 2 && s > rows[i + 1][0]) i++;
        float h = rows[i + 1][0] - rows[i][0], t = Moves.clamp((s - rows[i][0]) / h, 0, 1);
        float[] at = new float[3];
        for (int k = 0; k < 3; k++) at[k] = hermite(t, h, rows, i, rows[Math.max(0, i - 1)][c + k], rows[i][c + k], rows[i + 1][c + k], rows[Math.min(n - 1, i + 2)][c + k]);
        at[0] *= side;
        return at;
    }

    /** Як та сама дуга лягає на іншу зброю: ширина розмаху, зсув кисті, наскільки лезо підняте й розвернуте. */
    private record Fit(float wide, float x, float y, float z, float up, float twist) {
    }

    private Eyes() {
    }

    private static float[][] table(String text) {
        String[] lines = text.strip().split("\n");
        float[][] rows = new float[lines.length][8];
        for (int i = 0; i < lines.length; i++) {
            String[] cells = lines[i].strip().split("\\s+");
            for (int j = 0; j < 8; j++) rows[i][j] = Float.parseFloat(cells[j]);
        }
        return rows;
    }

    private static float[][] path(Moves act) {
        String n = act.name();
        if (act.cutTo > 50 || act.edge == Moves.Edge.FREE || act.draws()) return null;
        if (n.startsWith("JUMP_") || n.startsWith("ROLL_") || n.equals("PARRIED")) return UP;
        if (n.startsWith("FALL_") || n.equals("MORPH_SWORD")) return CHOP;
        if (n.startsWith("RUN_")) return DOWN;
        if (n.startsWith("CROUCH_") || n.startsWith("PRONE_") || n.startsWith("SLIDE_")) return LOW;
        if (n.startsWith("DASH_") || n.equals("MORPH_SCYTHE")) return ROUND;
        if (n.equals("THROW") || n.equals("CHAIN_CAST")) return FLING;
        if (act.thrusts()) return STAB;
        return switch (n.charAt(n.length() - 1)) {
            case '1' -> DOWN;
            case '2' -> UP;
            case '3' -> n.startsWith("SPEAR") ? DOWN : CHOP;
            case '4' -> n.startsWith("SPEAR") ? CHOP : ROUND;
            default -> null;
        };
    }

    private static Fit fit(Moves act, ShadowWeapon w) {
        boolean stab = act.thrusts();
        float hook = path(act) == UP ? 0 : 180; // вигин серпа дивиться туди, куди летить лезо
        return switch (w) {
            case DAGGER -> new Fit(0.86f, 0, 0.05f, -0.06f, 0, 0);
            case SPEAR, JAVELIN -> stab ? new Fit(1, 0.05f, -0.1f, 0.04f, 0, 0) : new Fit(1, 0.04f, -0.04f, -0.04f, 0, 0);
            case SCYTHE -> new Fit(1.05f, 0.04f, -0.08f, -0.1f, 0.12f, hook);
            case CHAIN -> new Fit(0.95f, 0, 0, -0.03f, 0.05f, hook);
            default -> new Fit(1, 0, 0, 0, 0, 0);
        };
    }

    /** Котра частина удару зараз іде. */
    static float part(Moves act, float tick) {
        float[] at = {0, Math.max(0.4f, act.cutFrom), act.contact > 0 ? act.contact : (act.cutFrom + act.cutTo) / 2, act.cutTo, back(act)};
        if (at[2] <= at[1]) at[1] = at[2] * 0.5f;
        if (at[3] <= at[2]) at[3] = at[2] + 1;
        for (int i = 0; i < 4; i++) if (tick < at[i + 1]) return i + Math.max(0, tick - at[i]) / (at[i + 1] - at[i]);
        return 4;
    }

    /** Коли зброя перед очима рушає назад у спокій. */
    static float back(Moves act) {
        return act.thrusts() ? act.cutTo + 2 : Math.max(act.cutTo + 1.5f, Math.min(act.rest, act.cutTo + 5));
    }

    /** {кисть xyz, лезо xyz, край xyz} в осях камери; null - для цього руху власного шляху немає. */
    static float[] view(Moves act, float tick, ShadowWeapon w) {
        float[][] rows = path(act);
        if (rows == null) return null;
        float s = part(act, tick);
        int n = rows.length, i = 0;
        while (i < n - 2 && s > rows[i + 1][0]) i++;
        Fit f = fit(act, w);
        float h = rows[i + 1][0] - rows[i][0], t = Moves.clamp((s - rows[i][0]) / h, 0, 1);
        float[][] q = new float[4][];
        for (int j = 0; j < 4; j++) q[j] = quaternion(rows[Math.max(0, Math.min(n - 1, i - 1 + j))], f, j == 1 || j == 0 ? null : q[1]);
        q[0] = near(q[0], q[1]);
        q[2] = near(q[2], q[1]);
        q[3] = near(q[3], q[2]);
        float[] hand = new float[3], turn = new float[4];
        for (int k = 0; k < 3; k++) hand[k] = hermite(t, h, rows, i, rows[Math.max(0, i - 1)][k + 1], rows[i][k + 1], rows[i + 1][k + 1], rows[Math.min(n - 1, i + 2)][k + 1]);
        for (int k = 0; k < 4; k++) turn[k] = hermite(t, h, rows, i, q[0][k], q[1][k], q[2][k], q[3][k]);
        float[] m = matrix(turn);
        return new float[]{hand[0] * f.wide + f.x, hand[1] + f.y, hand[2] + f.z, m[0], m[3], m[6], m[1], m[4], m[7]};
    }

    /** Гладкий перехід між двома рядками: без перельотів за крайні пози. */
    private static float hermite(float t, float h, float[][] rows, int i, float a, float b, float c, float d) {
        float before = i > 0 ? rows[i][0] - rows[i - 1][0] : h, after = i + 2 < rows.length ? rows[i + 2][0] - rows[i + 1][0] : h;
        float m0 = i > 0 ? slope((b - a) / before, (c - b) / h, before, h) : 0, m1 = i + 2 < rows.length ? slope((c - b) / h, (d - c) / after, h, after) : 0, u = 1 - t;
        return (1 + 2 * t) * u * u * b + t * u * u * h * m0 + t * t * (3 - 2 * t) * c - t * t * u * h * m1;
    }

    private static float slope(float d0, float d1, float h0, float h1) {
        if (d0 * d1 <= 0) return 0;
        float w0 = 2 * h1 + h0, w1 = h1 + 2 * h0;
        return (w0 + w1) / (w0 / d0 + w1 / d1);
    }

    /** Лезо й поворот довкола нього - кватерніон; за нуль повороту вважається край, розвернутий до ока плазом. */
    private static float[] quaternion(float[] row, Fit f, float[] like) {
        float[] b = {row[4], row[5] + f.up, row[6]};
        Forge.norm(b);
        // Край лежить у площині екрана, доки лезо не дивиться просто вперед; домішка вгору не дає йому тоді стрибнути
        float[] face = {0, 0.35f, 1}, e = Forge.cross(b, face);
        Forge.norm(e);
        Rig.turn(e, 0, b, row[7] + f.twist);
        float[] c = Forge.cross(b, e);
        float[] m = {b[0], e[0], c[0], b[1], e[1], c[1], b[2], e[2], c[2]};
        float trace = m[0] + m[4] + m[8];
        float[] q;
        if (trace > 0) {
            float s = (float) Math.sqrt(trace + 1) * 2;
            q = new float[]{s / 4, (m[7] - m[5]) / s, (m[2] - m[6]) / s, (m[3] - m[1]) / s};
        } else if (m[0] > m[4] && m[0] > m[8]) {
            float s = (float) Math.sqrt(1 + m[0] - m[4] - m[8]) * 2;
            q = new float[]{(m[7] - m[5]) / s, s / 4, (m[1] + m[3]) / s, (m[2] + m[6]) / s};
        } else if (m[4] > m[8]) {
            float s = (float) Math.sqrt(1 + m[4] - m[0] - m[8]) * 2;
            q = new float[]{(m[2] - m[6]) / s, (m[1] + m[3]) / s, s / 4, (m[5] + m[7]) / s};
        } else {
            float s = (float) Math.sqrt(1 + m[8] - m[0] - m[4]) * 2;
            q = new float[]{(m[3] - m[1]) / s, (m[2] + m[6]) / s, (m[5] + m[7]) / s, s / 4};
        }
        return like == null ? q : near(q, like);
    }

    private static float[] near(float[] q, float[] to) {
        return q[0] * to[0] + q[1] * to[1] + q[2] * to[2] + q[3] * to[3] >= 0 ? q : new float[]{-q[0], -q[1], -q[2], -q[3]};
    }

    private static float[] matrix(float[] q) {
        float l = (float) Math.sqrt(q[0] * q[0] + q[1] * q[1] + q[2] * q[2] + q[3] * q[3]), w = q[0] / l, x = q[1] / l, y = q[2] / l, z = q[3] / l;
        return new float[]{1 - 2 * (y * y + z * z), 2 * (x * y - w * z), 2 * (x * z + w * y), 2 * (x * y + w * z), 1 - 2 * (x * x + z * z), 2 * (y * z - w * x), 2 * (x * z - w * y), 2 * (y * z + w * x), 1 - 2 * (x * x + y * y)};
    }
}
