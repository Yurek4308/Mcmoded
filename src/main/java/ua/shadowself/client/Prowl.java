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

    static final class Limb {
        double[] at = new double[3], last = new double[3], from = new double[3], to = new double[3];
        float[] n = {0, 1, 0};
        float t = 1, held, lastHeld;
        int took = 4;
        /** Де ця нога в кроці (0 - щойно стала, -1 - не йде); з якої миті маху почала; ступає сама, поза чергою. */
        float step = -1, lastStep = -1, since;
        boolean own;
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
    private boolean ready;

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
        for (Limb l : limbs) {
            copy(l.at, l.last);
            l.lastHeld = l.held;
            l.tapped = false;
        }
        // Рачки через сходинку: груди піднімаються перед ребром блока, а черево не опускається, доки над ним
        lift += ((posture == CRAWL ? over(g, center) : 0) - lift) * 0.36f;
        double k = posture == LEAP ? 1 : 0.55;
        for (int i = 0; i < 3; i++) c[i] += (center[i] + up[i] * lift - c[i]) * k;
        float[] v = {(float) (c[0] - lastC[0]), (float) (c[1] - lastC[1]), (float) (c[2] - lastC[2])};
        float went = (float) Math.sqrt(dot(v, v));
        speed += (went - speed) * 0.35f;
        float[] top = unit(n);
        if (posture == CRAWL && went > 0.02f) { // тіло лежить уздовж схилу, яким іде
            float slope = dot(v, top) / went, low = 0.85f * Math.min(1, went * 14);
            if (Math.abs(slope) < 0.93f) top = unit(new float[]{top[0] - v[0] / went * slope * low, top[1] - v[1] / went * slope * low, top[2] - v[2] / went * slope * low});
        }
        up = toward(up, top, posture == LEAP ? 0.12f : 0.34f);
        float[] want = went > 0.025f && posture != PEEK && posture != LEAN ? flat(v, up) : flat(look, up);
        if (dot(want, want) > 1e-4f) fwd = toward(fwd, unit(want), went > 0.025f ? 0.3f : 0.12f);
        fwd = unit(flat(fwd, up));
        stand += ((posture == WALK ? 1 : posture == LEAN ? 0.97f : posture == STOOP ? 0.7f : 0) - stand) * 0.13f;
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
        float x = hand ? 0.50f * crawl + 0.17f * sit + 0.3f * stand : 0.46f * crawl + 0.26f * sit + 0.12f * stand;
        float z = hand ? (0.66f + 0.32f * reach) * crawl + 0.46f * sit + 0.1f * stand : -0.62f * crawl + 0.14f * sit - 0.02f * stand;
        return new float[]{s * x, z + ahead};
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

    /** Знайти опору: униз від зручного місця, а якщо там край, то за ним, під ребро. */
    private double[] hold(Ground g, int i, float ahead, int posture) {
        float[] r = rest(i, ahead), l = left(up, fwd);
        float lift = 0.45f;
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
            if (posture == CRAWL && dot(n, up) < 0.5f && Math.abs(face) > 0.5f) { // не стіна, а сходинка: на неї згори, а ні - то на землю перед нею
                double[] top = ledge(g, wall, new float[]{-n[0], -n[1], -n[2]});
                if (top != null && (i < 2 == face < 0 || far(top, c) < 0.95)) return top;
                if (i > 1 && face > 0) {
                    double[] low = g.cast(wall[0] + n[0] * 0.14 + up[0] * 0.3, wall[1] + n[1] * 0.14 + up[1] * 0.3, wall[2] + n[2] * 0.14 + up[2] * 0.3, -up[0] * 1.75, -up[1] * 1.75, -up[2] * 1.75);
                    if (low != null) return low;
                }
            }
            return wall;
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
        return low + (up - low) * stand;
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
        float early = 0.11f * (1 - stand) * (1 - Math.min(1, went * 4));
        for (int i = 0; i < 4; i++) {
            Limb l = limbs[i];
            boolean hand = i < 2;
            l.lastStep = l.step;
            if (posture == LEAP) {
                l.held += -l.held * 0.4f;
                l.t = 1;
                l.step = -1;
                for (int j = 0; j < 3; j++) l.at[j] += v[j];
                continue;
            }
            if (hand && stand > 0.6f) { // стоячи, веде рукою по стіні, якщо вона поруч
                float s = i == 0 ? 1 : -1;
                float[] a = left(up, fwd);
                double tall = 0.25 + 0.75 * stand;
                double[] want = g.cast(c[0] + up[0] * tall, c[1] + up[1] * tall, c[2] + up[2] * tall, (a[0] * s + fwd[0] * 0.35) * 0.95, (a[1] * s + fwd[1] * 0.35) * 0.95, (a[2] * s + fwd[2] * 0.35) * 0.95);
                l.held += ((want == null ? 0 : 1) - l.held) * 0.25f;
                l.step = -1;
                waits(l, want, v, went, 0.3, true);
                continue;
            }
            float p = part(phase + TURN[i] + (hand ? 0 : early));
            double[] rest = hold(g, i, 0, posture);
            l.held += ((rest == null ? 0 : 1) - l.held) * 0.25f;
            l.step = moves ? p : -1;
            if (!moves || l.own) { // стоїть або доступає вже почате
                boolean free = limbs[i ^ 1].t >= 1 && limbs[i ^ 2].t >= 1;
                waits(l, rest, v, went, moves ? 9 : 0.2, free);
                continue;
            }
            if (p < duty) { // опора
                if (l.t < 1) land(l);
                if (rest == null) for (int j = 0; j < 3; j++) l.at[j] += v[j];
                else if (strays(l.at, rest, whole * duty * 0.5 + 0.42)) begin(l, rest, true); // завернув чи зіскочив: переступити, не чекаючи черги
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
                double k = l.t <= 0 ? 1 : 0.55;
                for (int j = 0; j < 3; j++) l.to[j] += (want[j] - l.to[j]) * k;
                l.n = new float[]{(float) want[3], (float) want[4], (float) want[5]};
            }
            l.t = Math.max(0.01f, Math.min(1, (s - l.since) / (1 - l.since)));
            swing(l, went);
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

    private void begin(Limb l, double[] to, boolean own) {
        copy(l.at, l.from);
        System.arraycopy(to, 0, l.to, 0, 3);
        if (to.length > 3) l.n = new float[]{(float) to[3], (float) to[4], (float) to[5]};
        l.t = 0;
        l.own = own;
        l.took = 5;
    }

    private void land(Limb l) {
        copy(l.to, l.at);
        l.t = 1;
        l.own = false;
        l.tapped = true;
    }

    /** Нога в повітрі. На сходинку коліно йде вгору й уперед разом, але верху сягає раніше, ніж ребра блока; зі сходинки навпаки. */
    private void swing(Limb l, float went) {
        double step = 0;
        for (int j = 0; j < 3; j++) step += up[j] * (l.to[j] - l.from[j]);
        float k = step > 0.4 ? ease((l.t - 0.06f) / 0.94f) : step < -0.4 ? ease(l.t / 0.7f) : ease(l.t), h = step > 0.4 ? ease((l.t - 0.04f) / 0.68f) : step < -0.4 ? ease((l.t - 0.34f) / 0.66f) : k;
        float rise = (0.12f + 0.05f * stand + Math.min(0.2f, went * 0.6f)) * (float) Math.sin(Math.PI * Math.pow(l.t, 0.8));
        for (int j = 0; j < 3; j++) l.at[j] = l.from[j] + (l.to[j] - l.from[j]) * k + up[j] * (rise + step * (h - k));
    }

    /** Крок за годинником: коли стоїть, переступає лише тоді, коли незручно. */
    private void waits(Limb l, double[] want, float[] v, float went, double slack, boolean free) {
        if (l.t < 1) {
            l.t = Math.min(1, l.t + 1f / l.took);
            swing(l, went);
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
        f.speed = mix(lastSpeed, speed, delta);
        f.bend = mix(lastBend, bend, delta);
        f.phase = mix(lastPhase, phase, delta);
        f.go = mix(lastGo, go, delta);
        for (int i = 0; i < 4; i++) {
            Limb l = limbs[i];
            f.grip[i] = new float[3];
            for (int j = 0; j < 3; j++) f.grip[i][j] = (float) ((l.last[j] + (l.at[j] - l.last[j]) * delta - o[j]) / size);
            f.gripUp[i] = l.n;
            f.held[i] = mix(l.lastHeld, l.held, delta);
            f.step[i] = l.step < 0 ? -1 : l.step;
        }
    }
}
