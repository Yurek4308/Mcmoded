package ua.shadowself;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Де на ярмарку що стоїть і як воно рухається. Чиста математика з часу світу: карусель, колесо, перегони й паперовий кит
 * у кожного гравця й на сервері в тому самому місці, і нічого не треба пересилати.
 */
public final class FairPlan {
    /** Ятки півколом довкола озера; південь вільний - туди падають гості. */
    public static final int STALLS = 8;
    public static final double RING = 12.7, WALK = 10;

    // ---- Карусель над озером ----

    public static final int MOUNTS = 8;
    public static final double MOUNT_R = 5.1;

    // ---- Колесо на північному сході ----

    public static final int CABINS = 10;
    public static final double WHEEL_R = 8.4, WHEEL_FAR = 25.4, WHEEL_ANGLE = Math.toRadians(-54), AXLE = 11;

    // ---- Перегони довкола озера ----

    public static final int RUNNERS = 5;
    public static final double TRACK = 7.35, LANE = 0.42, START = Math.toRadians(118);

    /** Середина кола, де танцюють, і його радіус. */
    public static final double DANCE_X = -2.4, DANCE_Z = 13.1, DANCE_R = 3.05;
    /** Паперовий кит обходить озеро цією дорогою. */
    public static final double PARADE_R = 10.1;
    public static final int PARADE_LONG = 960;
    /** Тир: звідки кидають і де полотно. */
    public static final double AIM_ANGLE = Math.toRadians(234), AIM_NEAR = 16.2, AIM_FAR = 26.2;
    public static final int TARGETS = 14;

    private FairPlan() {
    }

    public static double angle(int stall) {
        return Math.toRadians(150 + stall * 34.3);
    }

    /** {x, z} від середини пристані за кутом і відстанню. */
    public static double[] polar(double angle, double far) {
        return new double[]{0.5 + Math.cos(angle) * far, 0.5 + Math.sin(angle) * far};
    }

    /** Поворот того, хто стоїть під цим кутом і дивиться на середину. */
    public static float inward(double angle) {
        return (float) Math.toDegrees(Math.atan2(Math.cos(angle), -Math.sin(angle)));
    }

    // ---- Карусель ----

    public static double carousel(double time) {
        return time * 0.0128;
    }

    /** Скакун каруселі: {x, y над землею, z, поворот}. */
    public static double[] mount(int i, double time) {
        double a = carousel(time) + i * Math.PI * 2 / MOUNTS, up = 1.05 + 0.34 * Math.sin(time * 0.085 + i * 2.4);
        double[] p = polar(a, MOUNT_R);
        return new double[]{p[0], up, p[1], Math.toDegrees(a)}; // їде проти годинникової стрілки, як дивитись знизу
    }

    // ---- Колесо ----

    public static double wheel(double time) {
        return time * 0.0056;
    }

    /** Гойдалка колеса: {x, y сидіння над землею, z, нахил}. */
    public static double[] cabin(int j, double time) {
        double a = wheel(time) + j * Math.PI * 2 / CABINS, side = Math.cos(a) * WHEEL_R, up = Math.sin(a) * WHEEL_R;
        double[] c = polar(WHEEL_ANGLE, WHEEL_FAR);
        double tx = -Math.sin(WHEEL_ANGLE), tz = Math.cos(WHEEL_ANGLE);
        return new double[]{c[0] + tx * side, AXLE + up - 2.35, c[1] + tz * side, 5 * Math.sin(time * 0.05 + j * 1.7) + 3 * Math.cos(a)};
    }

    // ---- Перегони ----

    /** Скільки тіків від старту до того, як усі добіжать. */
    public static final int RACE_LONG = 620;
    /** Поштовх медузи: різко вперед, далі ковзає. */
    static float pulse(float t) {
        t -= (float) Math.floor(t);
        return t < 0.25f ? AbyssLand.smooth(t / 0.25f) : 1 - AbyssLand.smooth((t - 0.25f) / 0.75f);
    }

    /** Зрівняно так, щоб кожен вигравав приблизно кожен п'ятий забіг. */
    static final float[] EVEN = {0.983f, 0.9732f, 0.8914f, 0.9938f, 0.9585f};
    private static final Map<Integer, float[][]> RACES = new ConcurrentHashMap<>();

    /** Хто біжить: сарнятко, лисеня, журавлик, медузка, китеня. */
    private static float[][] race(int seed) {
        float[][] known = RACES.get(seed);
        if (known != null) return known;
        if (RACES.size() > 40) RACES.clear();
        float[][] r = new float[RUNNERS][RACE_LONG + 1];
        for (int i = 0; i < RUNNERS; i++) {
            float s = 0, v = 0;
            int stop = i == 1 && AbyssLand.rnd(seed, 11, 1) < 0.6f ? 90 + (int) (190 * AbyssLand.rnd(seed, 12, 1)) : i == 2 && AbyssLand.rnd(seed, 11, 2) < 0.4f ? 130 + (int) (150 * AbyssLand.rnd(seed, 12, 2)) : -100;
            for (int t = 0; t <= RACE_LONG; t++) {
                float luck = AbyssLand.rnd(seed, 20 + t / 55, i), base = switch (i) {
                    case 0 -> EVEN[0] + 0.22f * luck; // рівно, але під кінець стомлюється
                    case 1 -> EVEN[1] + 0.30f * luck; // найшвидше, та відволікається
                    case 2 -> EVEN[2] + 0.42f * luck; // то ступає, то підлітає
                    case 3 -> (EVEN[3] + 0.20f * luck) * (0.55f + 0.9f * pulse(t * 0.034f)); // поштовхами
                    default -> EVEN[4] + 0.20f * luck + 0.62f * Math.max(0, t - 230) / 390f; // розганяється довго
                };
                if (i == 0) base *= 1.05f - 0.16f * t / RACE_LONG;
                if (t > stop && t < stop + 38) base = 0.04f;
                v += (base - v) * 0.09f;
                s += v * 0.00245f;
                r[i][t] = s;
            }
        }
        RACES.put(seed, r);
        return r;
    }

    /** Скільки кола пробіг цей учасник за t тіків від старту: 1 - фініш. Далі вже по інерції. */
    public static float run(int seed, int i, float t) {
        if (t <= 0) return 0;
        float[] r = race(seed)[i];
        int a = Math.min(RACE_LONG - 1, (int) t);
        float s = r[a] + (r[a + 1] - r[a]) * Math.min(1, t - a);
        return s <= 1 ? s : 1 + 0.045f * (1 - (float) Math.exp(-(s - 1) * 30)) * (1 + 0.5f * i % 2);
    }

    /** Чи стоїть і бешкетує саме зараз. */
    public static boolean idles(int seed, int i, float t) {
        return t > 12 && run(seed, i, t) < 1 && run(seed, i, t + 1) - run(seed, i, t) < 0.0009f;
    }

    public static int winner(int seed) {
        int best = 0, when = 9999;
        float[][] r = race(seed);
        for (int i = 0; i < RUNNERS; i++) for (int t = 0; t <= RACE_LONG; t++) if (r[i][t] >= 1) {
            if (t < when) {
                when = t;
                best = i;
            }
            break;
        }
        return best;
    }

    /** На котрому тіку переможець торкнувся стрічки. */
    public static int finish(int seed) {
        float[] r = race(seed)[winner(seed)];
        for (int t = 0; t <= RACE_LONG; t++) if (r[t] >= 1) return t;
        return RACE_LONG;
    }

    /** Де на доріжці: {x, z, поворот}. */
    public static double[] lane(int i, double k) {
        double a = START + k * Math.PI * 2;
        double[] p = polar(a, TRACK + i * LANE);
        return new double[]{p[0], p[1], Math.toDegrees(a)};
    }

    // ---- Паперовий кит ----

    /** Кут голови ходи за t тіків від початку. */
    public static double parade(double t) {
        return Math.toRadians(100) + t * 0.0075;
    }

    // ---- Тир ----

    /** Мішень: {убік, вгору, розмір, очки}. Час - у тіках світу. */
    public static double[] target(int i, double time) {
        if (i < 5) { // кити пливуть поволі нижнім рядом
            double s = (time * 0.028 + i * 2.1) % 10.5 - 5.25;
            return new double[]{s, 1.15 + 0.16 * Math.sin(time * 0.06 + i), 0.62, 1};
        }
        if (i < 9) { // журавлі назустріч і швидше
            double s = 5.25 - (time * 0.055 + (i - 5) * 2.63) % 10.5;
            return new double[]{s, 2.4 + 0.3 * Math.sin(time * 0.09 + i * 2), 0.46, 2};
        }
        // нічниці сіпаються, мов справжні
        double a = time * 0.047 + i * 1.9;
        return new double[]{3.9 * Math.sin(a) + 0.5 * Math.sin(a * 3.7), 3.55 + 0.45 * Math.sin(a * 2.3 + i), 0.33, 3};
    }

    /** Точка тиру у світі: убік, вгору над землею, як глибоко від кутка стрільця до полотна (0..1). */
    public static double[] gallery(double side, double up, double deep) {
        double r = AIM_NEAR + (AIM_FAR - AIM_NEAR) * deep;
        double[] p = polar(AIM_ANGLE, r);
        return new double[]{p[0] - Math.sin(AIM_ANGLE) * side, up, p[1] + Math.cos(AIM_ANGLE) * side};
    }

    // ---- Наперстки ----

    /** Скільки перестановок у цьому колі й скільки тіків кожна. */
    public static int swaps(int streak) {
        return 4 + 2 * streak;
    }

    public static int beat(int streak) {
        return Math.max(6, 15 - 3 * streak);
    }

    /** Під яким стаканчиком нічниця спочатку і після всього. */
    public static int hidden(int seed) {
        return (int) (AbyssLand.rnd(seed, 51, 3) * 3) % 3;
    }

    /** Яку пару міняють k-тою: 0 - ліві, 1 - праві, 2 - крайні. */
    public static int pair(int seed, int k) {
        return (int) (AbyssLand.rnd(seed, 52, k) * 3) % 3;
    }

    /** Де зараз стаканчик, що стояв на місці i: {убік, уперед}. t - тіки від початку перестановок. */
    public static double[] cup(int seed, int streak, int i, double t) {
        int at = i, d = beat(streak), n = swaps(streak);
        for (int k = 0; k < n; k++) {
            int[] p = pair(seed, k) == 0 ? new int[]{0, 1} : pair(seed, k) == 1 ? new int[]{1, 2} : new int[]{0, 2};
            if (t < (k + 1) * d) {
                double q = Math.max(0, t / d - k);
                q = q * q * (3 - 2 * q);
                if (at != p[0] && at != p[1]) return new double[]{(at - 1) * 0.52, 0};
                int to = at == p[0] ? p[1] : p[0];
                return new double[]{(at - 1 + (to - at) * q) * 0.52, Math.sin(q * Math.PI) * 0.24 * (at == p[0] ? 1 : -1)};
            }
            if (at == p[0]) at = p[1];
            else if (at == p[1]) at = p[0];
        }
        return new double[]{(at - 1) * 0.52, 0};
    }

    public static int place(int seed, int streak, int i) {
        return (int) Math.round(cup(seed, streak, i, 9999)[0] / 0.52) + 1;
    }

    // ---- Силомір ----

    /** Повзунок бігає туди-сюди: 1 - на самій горі. */
    public static double gauge(double t) {
        return 0.5 - 0.5 * Math.cos(t * 0.185);
    }
}
