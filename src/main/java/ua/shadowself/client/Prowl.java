package ua.shadowself.client;

/**
 * Як Назирець ходить. Кожна рука й нога стоїть на справжньому блоці, доки тіло не відійде задалеко, а тоді шукає нове місце.
 * Підлога, стіна й стеля для нього те саме: змінюється лише, куди верх. Чиста математика, світ дають ззовні.
 */
final class Prowl {
    /** Пройти промінь: null або {x, y, z, nx, ny, nz}. */
    interface Ground {
        double[] cast(double x, double y, double z, double dx, double dy, double dz);
    }

    /** На повен зріст, пригнувшись, рачки, навпочіпки, визирає лежачи, визирає стоячи, летить. */
    static final int WALK = 0, STOOP = 1, CRAWL = 2, SIT = 3, PEEK = 4, LEAN = 5, LEAP = 6;
    /** Скільки тіків триває приземлення. */
    private static final int LANDS = 9;

    static final class Limb {
        double[] at = new double[3], last = new double[3], from = new double[3], to = new double[3];
        float[] n = {0, 1, 0}, was = n, next = n;
        float t = 1, held, lastHeld;
        /** 0 - тримається за щось, 1 - у повітрі. */
        float fly, lastFly;
        int took = 4;
        /** Де ця нога в кроці (0 - щойно стала, -1 - не йде); з якої миті маху почала; ступає сама, поза чергою. */
        float step = -1, lastStep = -1, since;
        boolean own;
        /** Наскільки високо перенести, щоб не зачепити ребра; -1 - ще не міряно. */
        float bump = -1;
        /** Щойно став: для звуку. */
        boolean tapped;
    }

    /** Ліва рука, права рука, ліва нога, права нога. */
    final Limb[] limbs = {new Limb(), new Limb(), new Limb(), new Limb()};
    final double[] c = new double[3], lastC = new double[3];
    float[] up = {0, 1, 0}, lastUp = up, fwd = {0, 0, 1}, lastFwd = fwd;
    /** На скільки випростаний, на скільки присів, на скільки витяг шию вперед і вбік; у польоті. */
    float stand, lastStand, sit, lastSit, reach, lastReach, lean, lastLean, air, lastAir;
    /** Висота таза над опорою й швидкість. */
    float high = 0.5f, lastHigh = 0.5f, speed, lastSpeed, bend, lastBend;
    /** Скільки кроків ступлено (дробом) і наскільки він зараз іде: 0 - стоїть, 1 - іде. */
    float phase, lastPhase, go, lastGo;
    private float lift;
    /** Чи тисне зверху й з боків: спереду, ззаду. Крізь отвір в один блок лізе пласко, з витягнутими руками й ногами. */
    final float[] low = new float[2], thin = new float[2], lastLow = new float[2], lastThin = new float[2];
    /** Лікті, коліна й шия: куди відвернулися від каменю. Плавно, тік за тіком. */
    private final float[] swivel = new float[4], lastSwivel = new float[4];
    private float neck = 1, lastNeck = 1;
    /** Плечі, як їх намальовано востаннє, і вільні кисті: щоб рука, звисаючи, не пройшла крізь блок. */
    private final double[][] shoulder = new double[4][], hanging = new double[2][];
    private float size = 0.8f;
    private boolean ready, flew;
    /** Куди верх того, на що приземляється. */
    private float[] floor = {0, 1, 0};
    /** Яка частина стрибка вже позаду, -1 - не летить; чи стиснувся перед ним. Ставить той, хто малює, перед кожним тіком. */
    float hop = -1;
    boolean coils;
    private float hopped, lastHopped;
    /** На скільки стиснувся перед стрибком і на скільки просів, приземлившись. */
    float coil, lastCoil, squash, lastSquash;
    /** Яка рука летить попереду: ліва 0, права 1. Штовхає нога навхрест від неї. */
    int lead;
    /** Скільки ще тіків гасить приземлення. */
    private int landed;
    /** Де намальовано кисті й стопи: звідси вони й рушають, коли доводиться шукати землю. */
    private final double[][] touch = new double[4][];

    private static double[] v(double x, double y, double z) {
        return new double[]{x, y, z};
    }

    static float dot(float[] a, float[] b) {
        return a[0] * b[0] + a[1] * b[1] + a[2] * b[2];
    }

    static float[] cross(float[] a, float[] b) {
        return new float[]{a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0]};
    }

    static float[] unit(float[] a) {
        float l = (float) Math.sqrt(dot(a, a));
        return l < 1e-6f ? new float[]{0, 1, 0} : new float[]{a[0] / l, a[1] / l, a[2] / l};
    }

    /** a без тієї частини, що вздовж n. */
    static float[] flat(float[] a, float[] n) {
        float k = dot(a, n);
        return new float[]{a[0] - n[0] * k, a[1] - n[1] * k, a[2] - n[2] * k};
    }

    private static float[] toward(float[] a, float[] b, float k) {
        float d = dot(a, b);
        if (d < -0.96f) { // просто назад: спершу вбік, інакше нема куди крутитись
            float[] side = Math.abs(a[1]) < 0.9f ? cross(a, new float[]{0, 1, 0}) : cross(a, new float[]{1, 0, 0});
            b = unit(side);
        }
        return unit(new float[]{a[0] + (b[0] - a[0]) * k, a[1] + (b[1] - a[1]) * k, a[2] + (b[2] - a[2]) * k});
    }

    static float[] left(float[] up, float[] fwd) {
        return unit(cross(up, fwd));
    }

    private static void copy(double[] a, double[] b) {
        System.arraycopy(a, 0, b, 0, 3);
    }

    private static double far(double[] a, double[] b) {
        return Math.sqrt((a[0] - b[0]) * (a[0] - b[0]) + (a[1] - b[1]) * (a[1] - b[1]) + (a[2] - b[2]) * (a[2] - b[2]));
    }

    /** center - середина тіла, n - куди верх опори, look - куди дивиться, posture - одна з поз вище, side - куди визирає (для LEAN). */
    void tick(Ground g, double[] center, float[] n, float[] look, int posture, float out) {
        if (!ready || far(center, c) > 6) snap(g, center, n, look, posture);
        copy(c, lastC);
        lastUp = up;
        lastFwd = fwd;
        lastStand = stand;
        lastSit = sit;
        lastReach = reach;
        lastLean = lean;
        lastAir = air;
        lastHigh = high;
        lastSpeed = speed;
        lastBend = bend;
        lastHopped = posture == LEAP && !flew ? 0 : hopped;
        if (posture == LEAP) hopped = Math.max(0, hop);
        lastCoil = coil;
        coil += ((coils ? 1 : 0) - coil) * (coils ? 0.38f : 0.55f);
        squeeze(g);
        for (Limb l : limbs) {
            copy(l.at, l.last);
            l.lastHeld = l.held;
            l.lastFly = l.fly;
            l.tapped = false;
        }
        // Рачки через сходинку: груди піднімаються перед ребром блока, а черево не опускається, доки над ним
        lift += ((posture == CRAWL ? Math.min(over(g, center), 1.05f * (1 - Math.max(low[0], low[1]))) : 0) - lift) * 0.36f;
        double k = posture == LEAP ? 1 : 0.55;
        for (int i = 0; i < 3; i++) c[i] += (center[i] + up[i] * lift - c[i]) * k;
        float[] v = {(float) (c[0] - lastC[0]), (float) (c[1] - lastC[1]), (float) (c[2] - lastC[2])};
        float went = (float) Math.sqrt(dot(v, v));
        speed += (went - speed) * 0.35f;
        float[] top = floor = unit(n);
        if (landed > 0) landed--;
        if (posture == CRAWL && went > 0.02f && landed == 0) { // тіло лежить уздовж схилу, яким іде
            float slope = dot(v, top) / went, low = 0.85f * Math.min(1, went * 14);
            if (Math.abs(slope) < 0.93f) top = unit(new float[]{top[0] - v[0] / went * slope * low, top[1] - v[1] / went * slope * low, top[2] - v[2] / went * slope * low});
        }
        lastSquash = squash;
        squash = landed > 0 ? (float) Math.sin(Math.PI * Math.pow(1 - landed / (float) LANDS, 0.7)) * (1 - 0.6f * Math.min(1, went / 0.3f)) : 0; // на бігу не присідає
        if (posture == LEAP && went > 0.02f && (hopped > 0.1f || dot(v, fwd) > 0)) { // тіло йде дугою, а не дошкою
            float rise = Math.max(-0.8f, Math.min(0.85f, dot(v, top) / went));
            top = unit(new float[]{top[0] - v[0] / went * rise * 0.9f, top[1] - v[1] / went * rise * 0.9f, top[2] - v[2] / went * rise * 0.9f});
        }
        up = toward(up, top, posture == LEAP ? 0.42f : 0.34f);
        boolean back = (posture == LEAP || coils) && dot(v, fwd) <= 0; // ще відходить назад, готуючись: дивиться вперед
        float[] want = went > 0.025f && !back && posture != PEEK && posture != LEAN ? flat(v, up) : flat(look, up);
        if (dot(want, want) > 1e-4f) fwd = toward(fwd, unit(want), went > 0.025f ? 0.3f : 0.12f);
        fwd = unit(flat(fwd, up));
        stand += ((posture == WALK ? 1 : posture == LEAN ? 0.97f : posture == STOOP ? 0.7f : 0) - stand) * (coils ? 0.3f : 0.13f);
        sit += ((posture == SIT ? 1 : 0) - sit) * 0.09f;
        reach += ((posture == PEEK ? out : 0) - reach) * 0.13f;
        lean += ((posture == LEAN ? out : 0) - lean) * 0.12f;
        air += ((posture == LEAP ? 1 : 0) - air) * 0.35f;
        float[] turned = cross(lastFwd, fwd);
        bend += (dot(turned, up) * 6 - bend) * 0.3f;
        double[] base = g.cast(c[0], c[1], c[2], -up[0] * 1.6, -up[1] * 1.6, -up[2] * 1.6);
        float deep = base == null ? 0.5f : (float) far(new double[]{base[0], base[1], base[2]}, c);
        limbs(g, v, went, posture);
        // Стоячи, таз тримається на обох ногах: поки одна ще внизу, вище за її довжину не піднятись
        double[] feet = new double[2];
        for (int i = 0; i < 2; i++) {
            Limb l = limbs[i + 2];
            float part = ease(l.t);
            for (int j = 0; j < 3; j++) feet[i] += up[j] * ((l.t >= 1 ? l.at[j] : l.from[j] + (l.to[j] - l.from[j]) * part) - c[j]);
        }
        float legs = (float) -Math.min((feet[0] + feet[1]) / 2, Math.min(feet[0], feet[1]) + 0.13), want2 = stand > 0.5f && posture != LEAP && Math.abs(legs) < 1.9f ? legs : deep;
        if (stand > 0.5f && posture != LEAP) want2 = Math.min(want2, 0.2f + clearance(g) + 0.42f * (1 - stand)); // зі сходинки не сідає на неї: таз тримається над каменем, доки не мине ребра
        high += (want2 - high) * (stand > 0.5f ? 0.45f : 0.4f);
    }

    private static float ease(float t) {
        t = Math.max(0, Math.min(1, t));
        return t * t * (3 - 2 * t);
    }

    private void snap(Ground g, double[] center, float[] n, float[] look, int posture) {
        ready = true;
        copy(center, c);
        up = unit(n);
        float[] f = flat(look, up);
        fwd = dot(f, f) < 1e-4f ? unit(flat(new float[]{0.3f, 0.1f, 1}, up)) : unit(f);
        stand = posture == WALK || posture == LEAN ? 1 : posture == STOOP ? 0.7f : 0;
        sit = posture == SIT ? 1 : 0;
        for (int i = 0; i < 4; i++) {
            double[] at = hold(g, i, 0, posture);
            copy(at == null ? c : at, limbs[i].at);
            limbs[i].t = 1;
        }
        lastC[0] = c[0];
    }

    /** Де цій руці чи нозі зручно, у частках тіла: ліворуч, уперед. */
    private float[] rest(int i, float ahead) {
        boolean hand = i < 2;
        float s = i % 2 == 0 ? 1 : -1, crawl = Math.max(0, 1 - stand - sit);
        int e = hand ? 0 : 1;
        float tight = low[e] * thin[e] * crawl;
        float x = hand ? 0.50f * crawl + 0.17f * sit + 0.3f * stand : 0.46f * crawl + 0.26f * sit + 0.12f * stand;
        float z = hand ? (0.66f + 0.32f * reach) * crawl + 0.46f * sit + 0.1f * stand : -0.62f * crawl + 0.14f * sit - 0.02f * stand;
        // У вузькому лікті нема куди дітися: руки далеко попереду, ноги волочаться позаду
        return new float[]{s * mix(x, Math.min(x, hand ? 0.21f : 0.24f), thin[e]), mix(z, hand ? 1.44f : -1.14f, tight) + ahead};
    }

    /** Наскільки середина тіла вища за найвищий камінь просто під тазом. */
    private float clearance(Ground g) {
        double least = 9;
        for (double o : new double[]{-0.2, 0, 0.2}) {
            double[] hit = g.cast(c[0] + fwd[0] * o + up[0] * 1.2, c[1] + fwd[1] * o + up[1] * 1.2, c[2] + fwd[2] * o + up[2] * 1.2, -up[0] * 3, -up[1] * 3, -up[2] * 3);
            if (hit != null && hit[3] * up[0] + hit[4] * up[1] + hit[5] * up[2] > 0.6) least = Math.min(least, (c[0] - hit[0]) * up[0] + (c[1] - hit[1]) * up[1] + (c[2] - hit[2]) * up[2]);
        }
        return (float) least;
    }

    /** На скільки підняти тіло, щоб воно не черкало блока попереду, під собою й одразу за собою. */
    private float over(Ground g, double[] at) {
        double need = 0;
        for (double o : new double[]{-0.4, -0.15, 0.1, 0.32, 0.52, 0.75, 0.98}) {
            double[] hit = g.cast(at[0] + fwd[0] * o + up[0] * 1.05, at[1] + fwd[1] * o + up[1] * 1.05, at[2] + fwd[2] * o + up[2] * 1.05, -up[0] * 1.6, -up[1] * 1.6, -up[2] * 1.6);
            if (hit == null || hit[3] * up[0] + hit[4] * up[1] + hit[5] * up[2] < 0.6) continue;
            need = Math.max(need, (hit[0] - at[0]) * up[0] + (hit[1] - at[1]) * up[1] + (hit[2] - at[2]) * up[2] + 0.46 - Math.max(0, o - 0.52) * 1.1); // голова далеко попереду: заздалегідь, але потроху
        }
        return (float) Math.min(1.05, need);
    }

    /** Чи є в перешкоди верх, на який можна стати: wall - де в неї вперлися, into - углиб неї. */
    private double[] ledge(Ground g, double[] wall, float[] into) {
        double[] top = g.cast(wall[0] + into[0] * 0.17 + up[0] * 1.15, wall[1] + into[1] * 0.17 + up[1] * 1.15, wall[2] + into[2] * 0.17 + up[2] * 1.15, -up[0] * 1.25, -up[1] * 1.25, -up[2] * 1.25);
        return top != null && top[3] * up[0] + top[4] * up[1] + top[5] * up[2] > 0.6 ? top : null;
    }

    /** Чи нема поруч отвору: тоді рука лізе в нього, а не впирається в стіну над ним чи збоку. */
    private double[] mouth(Ground g, double[] wall, float[] n, int i) {
        float[] l = left(up, fwd), in = flat(new float[]{-n[0], -n[1], -n[2]}, up);
        if (dot(in, in) < 0.1f) return null;
        in = unit(in);
        double deep = (wall[0] - c[0]) * in[0] + (wall[1] - c[1]) * in[1] + (wall[2] - c[2]) * in[2] + 0.3, s = i == 0 ? 0.25 : -0.25;
        for (double k : new double[]{0, 0.4, 0.8}) {
            double[] q = new double[3];
            for (int j = 0; j < 3; j++) q[j] = c[j] + in[j] * deep + l[j] * s - up[j] * k;
            if (g.cast(c[0], c[1], c[2], q[0] - c[0], q[1] - c[1], q[2] - c[2]) != null) continue;
            double[] low = g.cast(q[0], q[1], q[2], -up[0] * 1.2, -up[1] * 1.2, -up[2] * 1.2);
            if (low != null && low[3] * up[0] + low[4] * up[1] + low[5] * up[2] > 0.6) return low;
        }
        return null;
    }

    private double[] hold(Ground g, int i, float ahead, int posture) {
        return tuck(g, find(g, i, ahead, posture), i);
    }

    /** Знайти опору: униз від зручного місця, а якщо там край, то за ним, під ребро. */
    private double[] find(Ground g, int i, float ahead, int posture) {
        float[] r = rest(i, ahead), l = left(up, fwd);
        float lift = 0.45f - 0.2f * low[i < 2 ? 0 : 1];
        double[] p = v(c[0] + l[0] * r[0] + fwd[0] * r[1], c[1] + l[1] * r[0] + fwd[1] * r[1], c[2] + l[2] * r[0] + fwd[2] * r[1]);
        if (i > 1 && stand > 0.55f) { // нога шукає, куди ступити: хоч на блок вище, хоч на блок нижче
            double[] top = g.cast(p[0] + up[0] * 0.8, p[1] + up[1] * 0.8, p[2] + up[2] * 0.8, -up[0] * 2.7, -up[1] * 2.7, -up[2] * 2.7);
            if (top != null) return top;
        }
        // Чи нема стіни між тілом і тим місцем: тоді рука лягає на неї
        double most = i < 2 && posture == CRAWL ? 1.15 + 0.32 / Math.max(0.3, far(p, c)) : 1.15; // пальцям теж треба місце
        double[] wall = g.cast(c[0], c[1], c[2], (p[0] - c[0]) * most, (p[1] - c[1]) * most, (p[2] - c[2]) * most);
        if (wall != null) {
            float[] n = {(float) wall[3], (float) wall[4], (float) wall[5]};
            float face = dot(n, fwd);
            if (posture == CRAWL && dot(n, up) < -0.3f) { // стеля щілини: спирається не на неї, а на те, що під нею
                double[] low = g.cast(wall[0] + n[0] * 0.05, wall[1] + n[1] * 0.05, wall[2] + n[2] * 0.05, n[0] * 1.3, n[1] * 1.3, n[2] * 1.3);
                if (low != null) return low;
            }
            if (posture == CRAWL && dot(n, up) < (i > 1 && face > 0 ? 0.75f : 0.5f) && Math.abs(face) > 0.5f) { // не стіна, а сходинка: на неї згори, а ні - то на землю перед нею
                double[] top = ledge(g, wall, new float[]{-n[0], -n[1], -n[2]});
                if (top != null && (i < 2 == face < 0 || far(top, c) < 0.95)) return top;
                if (i > 1 && face > 0) {
                    double[] low = g.cast(wall[0] + n[0] * 0.14 + up[0] * 0.3, wall[1] + n[1] * 0.14 + up[1] * 0.3, wall[2] + n[2] * 0.14 + up[2] * 0.3, -up[0] * 1.75, -up[1] * 1.75, -up[2] * 1.75);
                    if (low != null) return low;
                }
            }
            double[] in = i < 2 && posture == CRAWL && face < -0.25f && dot(n, up) < 0.85f ? mouth(g, wall, n, i) : null;
            return in != null ? in : wall;
        }
        double[] down = g.cast(p[0] + up[0] * lift, p[1] + up[1] * lift, p[2] + up[2] * lift, -up[0] * 1.75, -up[1] * 1.75, -up[2] * 1.75);
        if (down != null) return down;
        // Порожньо під рукою: хапається за бік блока, на якому тримається тіло
        double[] q = v(p[0] - up[0] * 0.8, p[1] - up[1] * 0.8, p[2] - up[2] * 0.8), in = v(c[0] - up[0] * 0.8 - q[0], c[1] - up[1] * 0.8 - q[1], c[2] - up[2] * 0.8 - q[2]);
        return g.cast(q[0], q[1], q[2], in[0], in[1], in[2]);
    }

    /** Хто коли ступає, у частках кроку: ліва рука разом із правою ногою, права рука з лівою. */
    private static final float[] TURN = {0, 0.5f, 0.5f, 0};

    private static float part(float a) {
        return a - (float) Math.floor(a);
    }

    /** Скільки проходить за повний крок обома ногами. */
    private float stride(float went) {
        float up = Math.max(1.25f, Math.min(2.35f, 1.15f + went * 4.6f)), low = Math.max(0.95f, Math.min(2.3f, 0.86f + went * 3.7f));
        return (low + (up - low) * stand) * (1 - 0.55f * tight());
    }

    /** Наскільки він зараз у щілині. */
    float tight() {
        return Math.max(low[0] * thin[0], low[1] * thin[1]) * Math.max(0, 1 - stand - sit);
    }

    /** Промацати стелю й стіни біля плечей і біля таза. */
    private void squeeze(Ground g) {
        float[] l = left(up, fwd);
        for (int e = 0; e < 2; e++) {
            lastLow[e] = low[e];
            lastThin[e] = thin[e];
            float top = 0, side = 0;
            for (double o : e == 0 ? new double[]{0.5, 1.1, 1.9} : new double[]{0.3, -0.85}) {
                double[] hit = g.cast(c[0], c[1], c[2], fwd[0] * o, fwd[1] * o, fwd[2] * o);
                if (hit != null) continue;
                double[] q = v(c[0] + fwd[0] * o, c[1] + fwd[1] * o, c[2] + fwd[2] * o);
                if (stand > 0.5f || g.cast(q[0], q[1], q[2], up[0] * 0.75, up[1] * 0.75, up[2] * 0.75) == null) continue;
                top = 1;
                boolean a = g.cast(q[0], q[1], q[2], l[0] * 0.66, l[1] * 0.66, l[2] * 0.66) != null, b = g.cast(q[0], q[1], q[2], -l[0] * 0.66, -l[1] * 0.66, -l[2] * 0.66) != null;
                side = Math.max(side, a && b ? 1 : a || b ? 0.5f : 0);
            }
            low[e] += (top - low[e]) * 0.4f;
            thin[e] += (side - thin[e]) * 0.4f;
        }
    }

    /** Яку частку кроку нога стоїть. */
    private float duty(float went) {
        float fast = Math.min(1, went * 3.2f);
        return (0.68f - 0.16f * fast) * (1 - stand) + (0.61f - 0.11f * fast) * stand;
    }

    /**
     * Ноги йдуть за кроком, а не за відстанню: стала на землю попереду, проїхала під тілом, відірвалась позаду.
     * Коли тіло стоїть, хто стоїть незручно, той переступає сам.
     */
    private void limbs(Ground g, float[] v, float went, int posture) {
        boolean moves = went > 0.014f && posture != LEAP;
        float whole = stride(went), duty = duty(went);
        lastPhase = phase;
        lastGo = go;
        go += ((moves ? 1 : 0) - go) * (moves ? 0.22f : 0.16f);
        if (moves) phase += went / whole;
        if (posture == LEAP) {
            if (!flew) { // штовхає та нога, що зараз стоїть під тілом, а не позаду
                double a = shoulder[2] == null ? 0 : far(limbs[2].at, shoulder[2]) + (limbs[2].t < 1 ? 1 : 0), b = shoulder[3] == null ? 0 : far(limbs[3].at, shoulder[3]) + (limbs[3].t < 1 ? 1 : 0);
                lead = a <= b ? 1 : 0;
            }
            flew = true;
        }
        else if (flew) { // приземлився: руки й ноги одразу шукають землю, а не висять там, де були в польоті
            flew = false;
            landed = LANDS;
            phase = (float) Math.floor(phase) + (lead == 1 ? 0.06f : 0.56f); // передня долоня вже позаду, друга щойно стала: далі біжить із цього кроку
            for (int i = 0; i < 4; i++) { // руки вже на землі; ноги доносить під себе, як заєць
                Limb l = limbs[i];
                if (i < 2 && l.fly < 0.5f) continue;
                int took = i < 2 ? 2 : 3;
                double[] at = null;
                for (float ahead : new float[]{Math.min(1.2f, 0.3f + went * took), 0.3f, 0.05f}) if (at == null) at = hold(g, i, ahead, posture); // на вузькому далеко не ступиш
                if (touch[i] != null && far(touch[i], c) < 3) copy(touch[i], l.at);
                copy(l.at, l.last);
                l.fly = l.lastFly = 0;
                l.held = l.lastHeld = 1;
                l.n = l.was = up;
                if (at == null) { // нема куди: лишається підібганою
                    l.t = 1;
                    l.own = false;
                    continue;
                }
                begin(l, at, true);
                l.took = took;
                if (i - 2 != lead && moves) { // цю веде сам крок
                    l.own = false;
                    l.since = Math.max(0, (part(phase + TURN[i] + 0.11f * (1 - Math.min(1, went * 4))) - duty) / (1 - duty));
                }
            }
        }
        float left = posture == LEAP ? (1 - hopped) / Math.max(0.02f, hopped - lastHopped) : 0; // скільки тіків ще летіти
        float early = 0.11f * (1 - stand) * (1 - Math.min(1, went * 4));
        for (int i = 0; i < 4; i++) {
            Limb l = limbs[i];
            boolean hand = i < 2;
            l.lastStep = l.step;
            if (posture == LEAP) {
                l.t = 1;
                l.step = -1;
                boolean on = l.fly < 0.5f;
                if (!hand) on &= i - 2 != lead && hopped < 0.34f && shoulder[i] != null && far(l.at, shoulder[i]) < 24.6f / 16 * size; // ноги штовхають, доки дістають до землі
                else if (left > (i == lead ? 2.6f : 1.2f)) on = false;
                else if (!on && shoulder[i] != null) { // а руки першими її знаходять: права трохи раніше за ліву
                    double[] at = below(g, shoulder[i], v, (i == lead ? 0.75f : 0.95f) + went, i == 0 ? 0.16f : -0.16f, 27f / 16 * size);
                    if (at != null) {
                        copy(at, l.at);
                        copy(at, l.last);
                        l.n = l.next = l.was = new float[]{(float) at[3], (float) at[4], (float) at[5]};
                        l.held = l.lastHeld = 1;
                        l.tapped = on = true;
                    }
                }
                l.fly += ((on ? 0 : 1) - l.fly) * (on ? 0.6f : hand ? 0.55f : 0.45f);
                continue;
            }
            l.fly = 0;
            if (hand && stand > 0.6f) { // стоячи, веде рукою по стіні, якщо вона поруч
                float s = i == 0 ? 1 : -1;
                float[] a = left(up, fwd);
                double tall = 0.25 + 0.75 * stand;
                double[] want = g.cast(c[0] + up[0] * tall, c[1] + up[1] * tall, c[2] + up[2] * tall, (a[0] * s + fwd[0] * 0.35) * 0.95, (a[1] * s + fwd[1] * 0.35) * 0.95, (a[2] * s + fwd[2] * 0.35) * 0.95);
                if (want == null && shoulder[i] != null) { // руки довгі: перед сходинкою кисть лягає на неї, а не в неї
                    double[] q = shoulder[i], d = {hanging[i][0] - q[0] + fwd[0] * 0.2 - up[0] * 0.56, hanging[i][1] - q[1] + fwd[1] * 0.2 - up[1] * 0.56, hanging[i][2] - q[2] + fwd[2] * 0.2 - up[2] * 0.56};
                    want = g.cast(q[0], q[1], q[2], d[0], d[1], d[2]);
                    if (want != null && want[3] * up[0] + want[4] * up[1] + want[5] * up[2] < 0.5) {
                        double[] top = ledge(g, want, new float[]{(float) -want[3], (float) -want[4], (float) -want[5]});
                        if (top != null) want = top;
                    }
                }
                l.held += ((want == null ? 0 : 1) - l.held) * (want == null ? 0.25f : 0.5f);
                l.step = -1;
                waits(g, l, want, v, went, 0.3, true);
                continue;
            }
            float p = part(phase + TURN[i] + (hand ? 0 : early));
            double[] rest = hold(g, i, 0, posture);
            l.held += ((rest == null ? 0 : 1) - l.held) * 0.25f;
            l.step = moves ? p : -1;
            if (!moves || l.own) { // стоїть або доступає вже почате
                boolean free = limbs[i ^ 1].t >= 1 && limbs[i ^ 2].t >= 1;
                waits(g, l, rest, v, went, moves ? 9 : 0.2, free);
                continue;
            }
            if (p < duty) { // опора
                if (l.t < 1) land(l);
                if (rest == null) for (int j = 0; j < 3; j++) l.at[j] += v[j];
                else if (strays(l.at, rest, whole * duty * 0.5 + 0.42) || stretched(l.at, i) || hand && shut(g, l, i)) { // завернув чи зіскочив: переступити, не чекаючи черги
                    int took = went > 0.22f ? 2 : went > 0.12f ? 3 : 5; // на бігу швидко й наперед, бо тіло тим часом втече
                    double[] ahead = went > 0.12f ? hold(g, i, Math.min(1.25f, went * (took + 1.5f) + (duty - p) * whole * 0.5f), posture) : null;
                    begin(l, ahead == null ? rest : ahead, true);
                    l.took = took;
                }
                continue;
            }
            float s = (p - duty) / (1 - duty);
            if (l.t >= 1) {
                if (s > 0.8f) continue; // запізно починати
                begin(l, l.at, false);
                l.since = s;
            }
            if (s < 0.72f) { // доки в повітрі, ще вибирає, куди ступити
                double[] want = hold(g, i, Math.min(1.25f, (1 - p) * whole + duty * whole * 0.5f + 0.13f * stand), posture);
                if (want == null) want = rest;
                if (want == null) {
                    for (int j = 0; j < 3; j++) l.at[j] += v[j];
                    l.t = 1;
                    continue;
                }
                if (l.t > 0 && far(l.to, want) > 0.4) { // зовсім інше місце, як-от верх блока замість підлоги: далі летить туди звідси, а не навпіл між ними
                    copy(l.at, l.from);
                    l.was = l.n;
                    l.since = Math.min(s - 0.02f, 0.9f);
                    l.bump = -1;
                }
                System.arraycopy(want, 0, l.to, 0, 3);
                l.next = new float[]{(float) want[3], (float) want[4], (float) want[5]};
            }
            l.t = Math.max(0.01f, Math.min(1, (s - l.since) / (1 - l.since)));
            swing(g, l, went);
            if (l.t >= 1) l.tapped = true;
        }
    }

    /**
     * Чи лишилася кінцівка надто далеко позаду або збоку. Та, що вже стоїть попереду, на своєму місці, хоч би й на блок вище:
     * тіло до неї ще дійде. Без цього нога, щойно ставши на сходинку, стрибала назад униз.
     */
    private boolean strays(double[] at, double[] rest, double most) {
        float[] d = {(float) (at[0] - rest[0]), (float) (at[1] - rest[1]), (float) (at[2] - rest[2])}, l = left(up, fwd);
        float ahead = dot(d, fwd), side = dot(d, l), high = dot(d, up);
        return Math.sqrt(Math.min(0, ahead) * Math.min(0, ahead) + side * side) > most || ahead > most + 0.75 || Math.abs(high) > 1.7;
    }

    /** Кінцівка вже не дістає: краще переступити, ніж тягти кисть крізь ребро. */
    private boolean stretched(double[] at, int i) {
        return shoulder[i] != null && far(at, shoulder[i]) > (i < 2 ? 25.8f : 25.2f) / 16 * size && far(shoulder[i], c) < 2.5;
    }

    /** Плече вже зайшло в отвір, а долоня лишилася на стіні зовні: між ними камінь, тож пора відпускати. */
    private boolean shut(Ground g, Limb l, int i) {
        if (shoulder[i] == null || dot(l.n, up) > 0.6f && low[0] < 0.3f || far(shoulder[i], c) > 2.5) return false;
        double[] p = shoulder[i], q = v(l.at[0] + l.n[0] * 0.1, l.at[1] + l.n[1] * 0.1, l.at[2] + l.n[2] * 0.1);
        return g.cast(p[0], p[1], p[2], q[0] - p[0], q[1] - p[1], q[2] - p[2]) != null;
    }

    /** Наскільки вище прямої між from і to стирчить камінь: стільки треба перенести ногу. */
    private float bump(Ground g, Limb l) {
        double most = 0;
        for (double k : new double[]{0.25, 0.5, 0.75}) {
            double[] p = new double[3];
            for (int j = 0; j < 3; j++) p[j] = l.from[j] + (l.to[j] - l.from[j]) * k;
            double[] hit = g.cast(p[0] + up[0] * 1.1, p[1] + up[1] * 1.1, p[2] + up[2] * 1.1, -up[0] * 1.1, -up[1] * 1.1, -up[2] * 1.1);
            if (hit == null || hit[3] * up[0] + hit[4] * up[1] + hit[5] * up[2] < 0.6) continue;
            most = Math.max(most, (hit[0] - p[0]) * up[0] + (hit[1] - p[1]) * up[1] + (hit[2] - p[2]) * up[2]);
        }
        return (float) Math.min(1, most);
    }

    /** Пальцям і носкам теж треба місце: якщо перед ними стіна, відступити від неї. */
    private double[] tuck(Ground g, double[] at, int i) {
        if (at == null || at.length < 6) return at;
        boolean hand = i < 2;
        float[] n = {(float) at[3], (float) at[4], (float) at[5]}, l = left(up, fwd), d = flat(new float[]{fwd[0] + up[0] * 0.2f, fwd[1] + up[1] * 0.2f, fwd[2] + up[2] * 0.2f}, n);
        float side = (i % 2 == 0 ? 1 : -1) * (hand ? 0.35f : 0.15f) * (1 - thin[hand ? 0 : 1]);
        if (dot(d, d) < 0.02f) return at;
        d = unit(new float[]{d[0] + l[0] * side, d[1] + l[1] * side, d[2] + l[2] * side});
        double room = hand ? 0.54 : 0.27;
        double[] hit = g.cast(at[0] + n[0] * 0.09, at[1] + n[1] * 0.09, at[2] + n[2] * 0.09, d[0] * room, d[1] * room, d[2] * room);
        if (hit == null) return at;
        double back = room - far(hit, at);
        double[] low = g.cast(at[0] - d[0] * back + n[0] * 0.3, at[1] - d[1] * back + n[1] * 0.3, at[2] - d[2] * back + n[2] * 0.3, -n[0] * 0.6, -n[1] * 0.6, -n[2] * 0.6);
        return low == null ? at : low;
    }

    /**
     * Лікті, коліна й шия за тим, що намальовано щойно: якщо кістка йде крізь камінь, згин повертається довкола кінцівки
     * туди, де вільно, а шия вкорочується. o і size - як у {@link #pose}.
     */
    void fit(Ground g, Follower f, double[] o, float size) {
        System.arraycopy(swivel, 0, lastSwivel, 0, 4);
        lastNeck = neck;
        if (f == null || f.root[0] == null || f.throat == null) return;
        for (int i = 0; i < 4; i++) {
            float bone = (i < 2 ? 14 : 13) / 16f, low = (i < 2 ? 15 : 13) / 16f, best = 0;
            double worst = 99;
            for (float a : new float[]{swivel[i], 0, 0.5f, -0.5f, 1, -1, 1.6f, -1.6f, 2.3f, -2.3f, 3.1f}) {
                float[] e = Follower.elbow(f.root[i], f.tip[i], bone, low, Follower.spun(f.root[i], f.tip[i], f.pole[i], a));
                double bad = through(g, f.root[i], e, 1.08, o, size) + through(g, f.tip[i], e, 0.96, o, size) + Math.abs(a) * 0.02;
                if (bad < worst - 1e-4) {
                    worst = bad;
                    best = a;
                }
                if (worst < 0.001) break;
            }
            swivel[i] += Math.max(-0.42f, Math.min(0.42f, best - swivel[i]));
        }
        this.size = size;
        for (int i = 0; i < 4; i++) shoulder[i] = world(f.root[i], o, size);
        for (int i = 0; i < 4; i++) touch[i] = world(f.sole[i], o, size);
        for (int i = 0; i < 2; i++) hanging[i] = world(f.hang[i], o, size);
        double[] a = world(f.throat, o, size), b = world(f.crown, o, size), hit = g.cast(a[0], a[1], a[2], b[0] - a[0], b[1] - a[1], b[2] - a[2]);
        float want = hit == null ? 1 : (float) Math.max(0.25, neck * (far(hit, a) - 0.12) / Math.max(0.05, far(a, b)));
        neck += (want - neck) * (want < neck ? 0.6f : 0.12f);
    }

    /** Скільки з дороги a-b вільно від каменю: 1 - уся. */
    static float open(Ground g, float[] a, float[] b, double[] o, float size) {
        double[] p = world(a, o, size), q = world(b, o, size), hit = g.cast(p[0], p[1], p[2], q[0] - p[0], q[1] - p[1], q[2] - p[2]);
        return hit == null ? 1 : (float) (far(hit, p) / Math.max(1e-4, far(p, q)));
    }

    private static double[] world(float[] p, double[] o, float size) {
        return v(o[0] + p[0] * size, o[1] + p[1] * size, o[2] + p[2] * size);
    }

    /** Яка частина кістки сидить у камені: 0 - вільна. */
    private static double through(Ground g, float[] a, float[] b, double part, double[] o, float size) {
        double[] p = world(a, o, size), q = world(b, o, size);
        // Кінчик лежить на самій поверхні, тож промінь починається на волосину далі
        double s = 0.07;
        double[] d = v(q[0] - p[0], q[1] - p[1], q[2] - p[2]), hit = g.cast(p[0] + d[0] * s, p[1] + d[1] * s, p[2] + d[2] * s, d[0] * (part - s), d[1] * (part - s), d[2] * (part - s));
        return hit == null ? 0 : 1.05 - Math.min(1, far(hit, p) / Math.max(1e-4, far(p, q)));
    }

    private void begin(Limb l, double[] to, boolean own) {
        l.bump = -1;
        l.was = l.n;
        copy(l.at, l.from);
        System.arraycopy(to, 0, l.to, 0, 3);
        l.next = to.length > 3 ? new float[]{(float) to[3], (float) to[4], (float) to[5]} : l.n;
        l.t = 0;
        l.own = own;
        l.took = 5;
    }

    private void land(Limb l) {
        copy(l.to, l.at);
        l.n = l.next;
        l.t = 1;
        l.own = false;
        l.tapped = true;
    }

    /** Нога в повітрі. На сходинку коліно йде вгору й уперед разом, але верху сягає раніше, ніж ребра блока; зі сходинки навпаки. */
    private void swing(Ground g, Limb l, float went) {
        l.n = mix(l.was, l.next, ease(l.t)); // долоня повертається з однієї поверхні на другу поступово
        if (l.bump < 0 || l.t < 0.5f) l.bump = Math.max(l.bump, bump(g, l));
        double step = 0;
        for (int j = 0; j < 3; j++) step += up[j] * (l.to[j] - l.from[j]);
        float k = step > 0.4 ? ease((l.t - 0.06f) / 0.94f) : step < -0.4 ? ease(l.t / 0.7f) : ease(l.t), h = step > 0.4 ? ease((l.t - 0.04f) / 0.68f) : step < -0.4 ? ease((l.t - 0.34f) / 0.66f) : k;
        float rise = Math.max(0.12f + 0.05f * stand + Math.min(0.2f, went * 0.6f), l.bump + 0.14f - (Math.abs(step) > 0.4 ? 0.5f : 0)) * (float) Math.sin(Math.PI * Math.pow(l.t, 0.8));
        for (int j = 0; j < 3; j++) l.at[j] = l.from[j] + (l.to[j] - l.from[j]) * k + up[j] * (rise + step * (h - k));
        out(g, l.at, up);
        out(g, l.at, l.n);
    }

    /** Якщо точка опинилася в камені, витягти її на поверхню вздовж way. */
    private static void out(Ground g, double[] at, float[] way) {
        double[] hit = g.cast(at[0] + way[0] * 0.8, at[1] + way[1] * 0.8, at[2] + way[2] * 0.8, -way[0] * 0.8, -way[1] * 0.8, -way[2] * 0.8);
        if (hit != null) for (int j = 0; j < 3; j++) at[j] = hit[j] + way[j] * 0.04;
    }

    /** Земля, до якої падає: трохи попереду плеча, а не те, повз що пролітає. */
    private double[] below(Ground g, double[] from, float[] v, float ahead, float side, float reach) {
        float[] f = flat(v, floor), l = left(floor, fwd);
        f = dot(f, f) < 1e-5f ? new float[3] : unit(f);
        float[] d = unit(new float[]{f[0] * ahead + l[0] * side - floor[0], f[1] * ahead + l[1] * side - floor[1], f[2] * ahead + l[2] * side - floor[2]});
        double[] hit = g.cast(from[0], from[1], from[2], d[0] * reach, d[1] * reach, d[2] * reach);
        return hit != null && hit[3] * floor[0] + hit[4] * floor[1] + hit[5] * floor[2] > 0.6 ? hit : null;
    }

    /** Крок за годинником: коли стоїть, переступає лише тоді, коли незручно. */
    private void waits(Ground g, Limb l, double[] want, float[] v, float went, double slack, boolean free) {
        if (l.t < 1) {
            l.t = Math.min(1, l.t + 1f / l.took);
            swing(g, l, went);
            if (l.t >= 1) {
                l.tapped = true;
                l.own = false;
            }
        } else if (want == null) for (int j = 0; j < 3; j++) l.at[j] += v[j];
        else if (far(l.at, want) > slack && free) begin(l, want, true);
    }

    // ---- Для малюнка: усе між двома тіками ----

    static float mix(float a, float b, float k) {
        return a + (b - a) * k;
    }

    static float[] mix(float[] a, float[] b, float k) {
        return unit(new float[]{mix(a[0], b[0], k), mix(a[1], b[1], k), mix(a[2], b[2], k)});
    }

    /** Скласти позу моделі. o - від чого рахувати місця, size - у скільки разів модель більша за одиницю. */
    void pose(Follower f, float delta, double[] o, float size) {
        f.up = mix(lastUp, up, delta);
        f.fwd = unit(flat(mix(lastFwd, fwd, delta), f.up));
        f.at = new float[3];
        for (int i = 0; i < 3; i++) f.at[i] = (float) ((lastC[i] + (c[i] - lastC[i]) * delta - o[i]) / size);
        f.high = mix(lastHigh, high, delta) / size;
        f.stand = mix(lastStand, stand, delta);
        f.sit = mix(lastSit, sit, delta);
        f.reach = mix(lastReach, reach, delta);
        f.lean = mix(lastLean, lean, delta);
        f.air = mix(lastAir, air, delta);
        f.hop = mix(lastHopped, hopped, delta);
        f.land = floor;
        f.lead = lead;
        f.coil = mix(lastCoil, coil, delta);
        f.squash = mix(lastSquash, squash, delta);
        f.speed = mix(lastSpeed, speed, delta);
        f.bend = mix(lastBend, bend, delta);
        f.phase = mix(lastPhase, phase, delta);
        f.go = mix(lastGo, go, delta);
        for (int i = 0; i < 4; i++) f.swivel[i] = mix(lastSwivel[i], swivel[i], delta);
        f.neck = mix(lastNeck, neck, delta);
        for (int i = 0; i < 2; i++) {
            f.low[i] = mix(lastLow[i], low[i], delta);
            f.thin[i] = mix(lastThin[i], thin[i], delta);
        }
        for (int i = 0; i < 4; i++) {
            Limb l = limbs[i];
            f.grip[i] = new float[3];
            for (int j = 0; j < 3; j++) f.grip[i][j] = (float) ((l.last[j] + (l.at[j] - l.last[j]) * delta - o[j]) / size);
            f.gripUp[i] = l.n;
            f.held[i] = mix(l.lastHeld, l.held, delta);
            f.fly[i] = mix(l.lastFly, l.fly, delta);
            f.step[i] = l.step < 0 ? -1 : l.step;
        }
    }
}
