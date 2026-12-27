package ua.shadowself;

import static ua.shadowself.AbyssMat.*;

/** Помости щоденної глибини: шість обрисів, серед яких кожен поверх вибирає свій. Чиста математика. */
public final class PitLand {
    /** Найвищий поміст, відстань між ними, скільки їх один під одним і найбільший радіус. */
    public static final int TOP = 220, STEP = 26, FLOORS = 7, R = 16;
    public static final int KINDS = 6;

    private PitLand() {
    }

    /** Середина шахти з цим номером. */
    public static int[] origin(int slot) {
        return new int[]{-AbyssLand.FAR - 400 - 320 * slot, 0};
    }

    public static int y(int step) {
        return TOP - STEP * step;
    }

    /** Поміст; координати від середини, y від рівня підлоги. */
    public static void build(int kind, int seed, AbyssWorks.Canvas out) {
        double turn = AbyssLand.rnd(seed, 811, kind) * Math.PI * 2;
        for (int x = -R; x <= R; x++) for (int z = -R; z <= R; z++) {
            double d = Math.hypot(x, z), a = Math.atan2(z, x) + turn;
            float wave = AbyssLand.noise(x / 5f, z / 5f, seed);
            boolean on = switch (kind) {
                case 0 -> d < 13.6 + wave;
                case 1 -> d < 4.2 || d > 10 && d < 15.2 || d < 12 && Math.abs(Math.sin(a * 2)) < 2.1 / Math.max(2.1, d); // колесо
                case 2 -> { // острівці довкола середнього
                    boolean in = d < 4.8;
                    for (int i = 0; i < 6; i++) in |= Math.hypot(x - Math.cos(i * Math.PI / 3 + turn) * 10.4, z - Math.sin(i * Math.PI / 3 + turn) * 10.4) < 3.5 + (i % 2) * 0.7;
                    yield in;
                }
                case 3 -> d < 5.2 || d < 15.5 && (Math.abs(Math.cos(a) * d) < 3.3 || Math.abs(Math.sin(a) * d) < 3.3); // хрест
                case 4 -> d < 14.4 + wave;
                default -> d < 12.8;
            };
            if (!on) continue;
            boolean ring = Math.abs(d - 4) < 0.55 || Math.abs(d - 11.2) < 0.5;
            boolean rim = switch (kind) {
                case 0, 4 -> d > 12.6;
                case 1 -> d > 14.2;
                default -> false;
            };
            out.set(x, 0, z, d < 1.3 ? VEIN : rim ? BRICK : ring ? VEIN : AbyssLand.rnd(x, 812 + kind, z) < 0.14f ? STONE : TILE);
            out.set(x, -1, z, STONE);
            if (d < 9 || AbyssLand.rnd(x, 813, z) < 0.5f) out.set(x, -2, z, AbyssLand.rnd(x, 814, z) < 0.1f ? VEIN : STONE);
            if (kind == 5 && d > 11.3) for (int up = 1; up <= (AbyssLand.rnd(x, 815, z) < 0.4f ? 2 : 1); up++) out.set(x, up, z, BRICK); // чаша з бортиком
        }
        if (kind == 4) for (int i = 0; i < 6; i++) { // зала зі стовпами
            double a = i * Math.PI / 3 + turn;
            int x = (int) Math.round(Math.cos(a) * 8.6), z = (int) Math.round(Math.sin(a) * 8.6), high = 3 + (int) (AbyssLand.rnd(seed, 816, i) * 3);
            for (int up = 1; up <= high; up++) out.set(x, up, z, up == 1 || up == high ? BRICK : PILLAR);
        }
        for (int i = 0; i < 4; i++) { // ліхтарі знизу: видно, куди падаєш
            double a = i * Math.PI / 2 + turn + 0.6;
            int x = (int) Math.round(Math.cos(a) * 3), z = (int) Math.round(Math.sin(a) * 3);
            out.set(x, -3, z, STRAND);
            out.set(x, -4, z, LAMP);
        }
    }
}
