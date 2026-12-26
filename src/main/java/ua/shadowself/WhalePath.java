package ua.shadowself;

/**
 * Дорога кита довкола пристані: то торкається її краю, де на нього можна зійти, то здіймається над мостами до самих спогадів.
 * Чиста математика: де кит, знають і сервер, і кожен гравець, нічого не пересилаючи.
 */
public final class WhalePath {
    /** Скільки китів і як швидко пливуть, блоків за тік. */
    public static final int WHALES = 3;
    public static final double SPEED = 0.3;
    private static final int N = 2880;
    private static final double[] LONG = new double[N + 1];
    public static final double LENGTH;

    static {
        double[] last = raw(0);
        for (int i = 1; i <= N; i++) {
            double[] p = raw(i / (double) N);
            LONG[i] = LONG[i - 1] + Math.sqrt((p[0] - last[0]) * (p[0] - last[0]) + (p[1] - last[1]) * (p[1] - last[1]) + (p[2] - last[2]) * (p[2] - last[2]));
            last = p;
        }
        LENGTH = LONG[N];
    }

    private WhalePath() {
    }

    /** Точка на колі, k від 0 до 1: x, y, z. */
    static double[] raw(double k) {
        double a = k * Math.PI * 2, wave = Math.cos(5 * (a - AbyssLand.angle(AbyssLand.VILHA) - Math.PI / 5)); // 1 - посередині між мостами
        double r = 77 - 41.5 * wave, up = 0.5 - 0.5 * wave;
        up = up * up * (3 - 2 * up);
        return new double[]{Math.cos(a) * r, AbyssLand.DOCK - 0.7 + 27 * up, Math.sin(a) * r};
    }

    /** Місце на відстані s уздовж дороги. */
    public static double[] at(double s) {
        s = ((s % LENGTH) + LENGTH) % LENGTH;
        int lo = 0, hi = N;
        while (hi - lo > 1) {
            int m = (lo + hi) >>> 1;
            if (LONG[m] <= s) lo = m;
            else hi = m;
        }
        return raw((lo + (s - LONG[lo]) / (LONG[hi] - LONG[lo])) / N);
    }

    /** Де цей кит на своїй дорозі; time - у тіках світу. */
    public static double along(int whale, double time) {
        return time * SPEED + whale * LENGTH / WHALES;
    }
}
