package ua.shadowself.client;

import static ua.shadowself.client.Moves.BODY;
import static ua.shadowself.client.Moves.HEAD;
import static ua.shadowself.client.Moves.KNEE_LEFT;
import static ua.shadowself.client.Moves.KNEE_RIGHT;
import static ua.shadowself.client.Moves.LEFT_ARM;
import static ua.shadowself.client.Moves.LEFT_LEG;
import static ua.shadowself.client.Moves.PI;
import static ua.shadowself.client.Moves.RIGHT_ARM;
import static ua.shadowself.client.Moves.RIGHT_LEG;

/**
 * Танці. Кожен рух - поза від долі такту: ціле число - сильна доля, половинка - слабка. Платівка складає з них власний танець.
 * Чиста математика, кути в радіанах, як у моделі гравця.
 */
final class Groove {
    enum Move {
        /** Крок убік із приставкою; погойдування; твіст; хвиля руками; робот; місячна хода; стрибки з розведеними руками. */
        STEP, SWAY, TWIST, WAVE, ROBOT, GLIDE, JACK,
        /** Вальс; коломийка навприсядки; оберт на носку; плескання; диско з пальцем угору; гітара; трясе головою. */
        WALTZ, SQUAT, PIROUETTE, CLAP, DISCO, GUITAR, BANG,
        /** Флос; снігур, що падає назад і встає; джига; тупіт; зомбі; завмирання; їзда на коні; оберт на голові. */
        FLOSS, LIMBO, JIG, STOMP, GHOUL, FREEZE, GALLOP, HEADSPIN
    }

    /** Танець платівки: рухи по вісім долей, доля в чотири чи в три, наскільки широкий. */
    record Song(int time, float wide, Move... moves) {
    }

    private static final java.util.Map<String, Song> SONGS = java.util.Map.ofEntries(
            java.util.Map.entry("13", new Song(4, 0.6f, Move.FREEZE, Move.GHOUL, Move.SWAY, Move.FREEZE)),
            java.util.Map.entry("cat", new Song(4, 1, Move.STEP, Move.DISCO, Move.CLAP, Move.GLIDE)),
            java.util.Map.entry("blocks", new Song(3, 1, Move.WALTZ, Move.PIROUETTE, Move.WALTZ, Move.WAVE)),
            java.util.Map.entry("chirp", new Song(4, 1, Move.TWIST, Move.ROBOT, Move.TWIST, Move.CLAP)),
            java.util.Map.entry("far", new Song(4, 0.8f, Move.SWAY, Move.WAVE, Move.SWAY, Move.PIROUETTE)),
            java.util.Map.entry("mall", new Song(4, 0.9f, Move.STEP, Move.WAVE, Move.FLOSS, Move.SWAY)),
            java.util.Map.entry("mellohi", new Song(3, 0.9f, Move.WALTZ, Move.SWAY, Move.WALTZ, Move.PIROUETTE)),
            java.util.Map.entry("stal", new Song(4, 1, Move.STEP, Move.CLAP, Move.LIMBO, Move.PIROUETTE)),
            java.util.Map.entry("strad", new Song(4, 1, Move.WAVE, Move.LIMBO, Move.STEP, Move.JACK)),
            java.util.Map.entry("ward", new Song(4, 1, Move.STOMP, Move.ROBOT, Move.BANG, Move.GLIDE)),
            java.util.Map.entry("11", new Song(4, 0.5f, Move.FREEZE, Move.GHOUL, Move.FREEZE, Move.GHOUL)),
            java.util.Map.entry("wait", new Song(4, 1, Move.JIG, Move.CLAP, Move.JACK, Move.SQUAT)),
            java.util.Map.entry("pigstep", new Song(4, 1.1f, Move.STOMP, Move.GALLOP, Move.HEADSPIN, Move.BANG)),
            java.util.Map.entry("otherside", new Song(4, 1.1f, Move.DISCO, Move.JACK, Move.FLOSS, Move.PIROUETTE)),
            java.util.Map.entry("5", new Song(4, 0.5f, Move.GHOUL, Move.FREEZE, Move.LIMBO, Move.FREEZE)),
            java.util.Map.entry("relic", new Song(4, 1, Move.JIG, Move.STOMP, Move.SQUAT, Move.CLAP)),
            java.util.Map.entry("creator", new Song(4, 1.1f, Move.GUITAR, Move.JACK, Move.DISCO, Move.SQUAT)),
            java.util.Map.entry("creator_music_box", new Song(3, 0.7f, Move.PIROUETTE, Move.WALTZ, Move.ROBOT, Move.WALTZ)),
            java.util.Map.entry("precipice", new Song(4, 1, Move.GLIDE, Move.STOMP, Move.WAVE, Move.HEADSPIN)));

    /** Чого немає в списку (платівка з іншого мода), те теж має свій сталий танець. */
    static Song song(String id) {
        Song s = SONGS.get(id.startsWith("minecraft:") ? id.substring(10) : id);
        if (s != null) return s;
        int h = id.hashCode() & 0x7FFFFFFF;
        Move[] all = Move.values(), m = new Move[4];
        for (int i = 0; i < 4; i++) m[i] = all[(h / (int) Math.pow(23, i) + i * 5) % all.length];
        return new Song(4, 1, m);
    }

    static int songs() {
        return SONGS.size();
    }

    static java.util.Set<String> known() {
        return SONGS.keySet();
    }

    private Groove() {
    }

    private static float sin(float a) {
        return (float) Math.sin(a);
    }

    private static float cos(float a) {
        return (float) Math.cos(a);
    }

    /** Різкий рух, що встигає за чверть долі, а далі стоїть. */
    private static float snap(float t) {
        t = Math.max(0, Math.min(1, t * 3.2f));
        return t * t * (3 - 2 * t);
    }

    /** Пружинка: 1 на долю, спадає до наступної. */
    private static float beat(float b) {
        float f = b - (float) Math.floor(b);
        return (1 - f) * (1 - f);
    }

    /**
     * Увесь танець: який рух зараз і як він переходить у наступний. b - доля від початку платівки, loud - наскільки гучно (0..1),
     * w - наскільки вже розтанцювався. Повертає, куди зсунуте й повернуте все тіло: {x, y, z у блоках, поворот, нахил уперед, нахил убік}.
     */
    static float[] dance(float[] p, Song s, float b, float loud, float w, float seed) {
        int phrase = s.time * 2;
        float at = Math.max(0, b), turn = at / phrase;
        int n = (int) turn;
        float in = (turn - n) * phrase, k = Moves.ease(Math.min(1, in / 0.9f));
        Move now = s.moves[n % s.moves.length], was = s.moves[Math.floorMod(n - 1, s.moves.length)];
        float power = s.wide * (0.55f + 0.45f * loud);
        float[] a = p.clone(), c = p.clone();
        float[] ra = move(a, now, in, n % 2 == 1, power, s.time, at, seed);
        if (k < 1) {
            float[] rc = move(c, was, phrase + in, n % 2 == 0, power, s.time, at, seed);
            for (int i = 0; i < p.length; i++) a[i] = c[i] + (a[i] - c[i]) * k;
            for (int i = 0; i < 6; i++) ra[i] = rc[i] + ((i == 3 ? near(ra[i] - rc[i]) : ra[i] - rc[i])) * k;
        }
        for (int i = 0; i < p.length; i++) p[i] += (a[i] - p[i]) * w;
        for (int i = 0; i < 6; i++) ra[i] *= w;
        return ra;
    }

    private static float near(float a) {
        a %= 2 * PI;
        return a > PI ? a - 2 * PI : a < -PI ? a + 2 * PI : a;
    }

    private static void leg(float[] p, boolean right, float hip, float out, float knee) {
        int i = right ? RIGHT_LEG : LEFT_LEG;
        p[i + 3] = hip;
        p[i + 4] = 0.06f * (right ? 1 : -1);
        p[i + 5] = out * (right ? 1 : -1);
        p[right ? KNEE_RIGHT : KNEE_LEFT] = knee;
    }

    /** up - угору вперед (0 - висить, 3.1 - над головою), out - убік, flex - лікоть. */
    private static void arm(float[] p, boolean right, float up, float out, float flex) {
        Moves.arm(p, right ? RIGHT_ARM : LEFT_ARM, 1, -up, 0, out * (right ? 1 : -1), flex);
    }

    private static void torso(float[] p, float pitch, float yaw, float roll) {
        Moves.torso(p, p.clone(), 1, pitch, yaw, roll);
    }

    private static void head(float[] p, float pitch, float yaw, float roll) {
        p[HEAD + 3] = pitch;
        p[HEAD + 4] = yaw;
        p[HEAD + 5] = roll;
    }

    /** b - доля всередині фрази, flip - у другий бік, a - розмах. */
    static float[] move(float[] p, Move m, float b, boolean flip, float a, int time, float all, float seed) {
        float[] r = new float[6];
        float side = flip ? -1 : 1, bounce = 0.5f - 0.5f * cos(2 * PI * b), hit = beat(b), half = PI * b;
        float sink = 1.2f * hit * a + 0.3f;
        // Стояча основа: ноги трохи нарізно
        leg(p, true, 0, 0.09f, 0);
        leg(p, false, 0, 0.09f, 0);
        head(p, 0.06f * hit, 0, 0);
        int whole = (int) Math.floor(b);
        float f = b - whole;
        boolean odd = whole % 2 == 1;
        switch (m) {
            case STEP -> { // крок, приставити, крок, приставити; руки вільно ходять
                float s = sin(half) * side;
                r[0] = 0.42f * a * -cos(half) * side;
                torso(p, 0.05f, 0.14f * s, 0.07f * s * a);
                leg(p, true, -0.05f, 0.12f + 0.26f * a * Math.max(0, s), 0.3f * bounce);
                leg(p, false, -0.05f, 0.12f + 0.26f * a * Math.max(0, -s), 0.3f * bounce);
                arm(p, true, 0.5f + 0.5f * a * sin(half * 2), 0.22f + 0.2f * a * bounce, 1.2f);
                arm(p, false, 0.5f - 0.5f * a * sin(half * 2), 0.22f + 0.2f * a * bounce, 1.2f);
                head(p, 0.1f * hit, -0.2f * s, 0.12f * s);
            }
            case SWAY -> { // повільне погойдування, вага з ноги на ногу
                float s = sin(half * 0.5f) * side;
                r[0] = 0.12f * s * a;
                torso(p, 0.03f, 0.1f * s, 0.13f * s * a);
                arm(p, true, 0.25f + 0.18f * s, 0.2f + 0.2f * a * Math.max(0, s), 0.5f);
                arm(p, false, 0.25f - 0.18f * s, 0.2f + 0.2f * a * Math.max(0, -s), 0.5f);
                head(p, 0.08f, 0.1f * s, 0.2f * s * a);
                sink = 0.7f + 0.4f * Math.abs(s);
            }
            case TWIST -> { // таз в один бік, плечі в інший
                float s = sin(half * 2) * side;
                torso(p, 0.12f, 0.42f * s * a, 0);
                leg(p, true, -0.18f, 0.16f, 0.5f);
                leg(p, false, -0.18f, 0.16f, 0.5f);
                p[RIGHT_LEG + 4] = p[LEFT_LEG + 4] = -0.5f * s * a;
                arm(p, true, 1.0f + 0.5f * s, 0.3f, 1.3f);
                arm(p, false, 1.0f - 0.5f * s, 0.3f, 1.3f);
                r[3] = -0.12f * s;
                sink = 1.6f + 1.8f * (0.5f - 0.5f * cos(half * 0.5f)) * a;
            }
            case WAVE -> { // хвиля біжить з однієї долоні в другу
                float t = half * side;
                for (int i = 0; i < 2; i++) {
                    float q = sin(t + (i == 0 ? 0 : -1.7f));
                    arm(p, i == 0, 0.12f, 1.45f + 0.45f * q * a, 0.55f + 0.55f * sin(t + (i == 0 ? -0.8f : -0.9f)));
                }
                torso(p, 0.04f, 0, 0.12f * sin(t - 0.8f) * a);
                head(p, 0, 0.4f * sin(t - 0.8f), 0.1f * sin(t - 0.8f));
                r[0] = 0.1f * sin(t - 0.8f) * a;
                sink = 0.8f + 0.6f * bounce;
            }
            case ROBOT -> { // ривок, завмер, ривок
                float k = snap(f);
                float[][] key = {{1.55f, 0, 0, 1.5f, 0.3f}, {0, 1.5f, 1.55f, 0, -0.35f}, {1.55f, 1.5f, 1.55f, 1.5f, 0}, {0.1f, 0.2f, 1.6f, 1.55f, 0.4f}};
                float[] x = key[Math.floorMod(whole - 1, 4)], y = key[Math.floorMod(whole, 4)], q = new float[5];
                for (int i = 0; i < 5; i++) q[i] = x[i] + (y[i] - x[i]) * k;
                arm(p, true, q[0], 0.1f, q[1]);
                arm(p, false, q[2], 0.1f, q[3]);
                torso(p, 0.02f, q[4] * side * a, 0);
                head(p, 0, -q[4] * side * 1.4f, 0);
                r[3] = 0.25f * q[4] * side;
                sink = 0.5f + 0.7f * (1 - k);
            }
            case GLIDE -> { // місячна хода: їде назад, наче земля слизька
                float s = sin(half), t = 2 * Math.abs(b / 4 % 1 - 0.5f) - 0.5f;
                r[2] = 0.9f * a * t;
                r[3] = b / 4 % 1 < 0.5f ? 0 : PI;
                leg(p, true, 0.36f * s, 0.05f, 0.75f * Math.max(0, s));
                leg(p, false, -0.36f * s, 0.05f, 0.75f * Math.max(0, -s));
                torso(p, 0.16f, 0.1f * s, 0);
                arm(p, true, -0.4f * s, 0.12f, 0.35f);
                arm(p, false, 0.4f * s, 0.12f, 0.35f);
                head(p, 0.1f - 0.2f * hit, 0, 0);
                sink = 0.7f;
            }
            case JACK -> { // стрибки: руки й ноги врозтіч
                float o = Moves.ease(0.5f - 0.5f * cos(half)), hop = Math.abs(sin(half));
                r[1] = 0.2f * a * hop;
                leg(p, true, 0, 0.06f + 0.36f * o * a, 0.25f * hop);
                leg(p, false, 0, 0.06f + 0.36f * o * a, 0.25f * hop);
                arm(p, true, 0.1f, 0.25f + 2.45f * o, 0.25f);
                arm(p, false, 0.1f, 0.25f + 2.45f * o, 0.25f);
                torso(p, 0.05f * hop, 0, 0);
                sink = 1.4f * (1 - hop);
            }
            case WALTZ -> { // раз-два-три: широкий крок, два дрібні, тіло пливе колом
                float bar = b / time, step = b % time, up = sin(PI * Math.min(1, step / time)), g = bar * PI * side;
                r[0] = 0.42f * a * sin(g);
                r[2] = 0.42f * a * (1 - cos(g)) - 0.42f * a;
                r[3] = g;
                r[1] = 0.05f * up;
                boolean lead = (int) bar % 2 == 0;
                float s = Moves.ease(Math.min(1, step));
                leg(p, lead, -0.4f * s * (1 - step / time), 0.08f, 0.2f);
                leg(p, !lead, 0.32f * s * (1 - step / time), 0.08f, 0.35f);
                torso(p, -0.05f, 0, 0.08f * sin(g * 2) * a);
                arm(p, true, 1.35f, 0.75f, 0.5f); // тримає невидимого партнера
                arm(p, false, 1.15f, 0.35f, 1.5f);
                head(p, -0.12f, 0.35f * side, 0.1f);
                sink = 1.1f * (1 - up) + 0.2f;
            }
            case SQUAT -> { // навприсядки: то одна нога вперед, то друга
                float k = Moves.ease(Math.min(1, f * 1.8f)), low = 5.2f - 1.5f * sin(PI * f);
                boolean right = odd == flip;
                leg(p, right, -1.35f * k, 0.12f, 0.12f * (1 - k) + 0.1f);
                leg(p, !right, -0.85f, 0.2f, 1.9f);
                torso(p, -0.08f, 0, 0);
                arm(p, true, 1.25f, 0.1f, 1.7f); // руки схрещені
                arm(p, false, 1.15f, 0.1f, 1.7f);
                p[RIGHT_ARM + 4] = -0.55f;
                p[LEFT_ARM + 4] = 0.55f;
                head(p, -0.05f, 0.2f * (right ? -1 : 1), 0);
                r[1] = 0.03f * sin(PI * f);
                for (int i = HEAD; i <= LEFT_LEG; i += 6) p[i + 1] += low;
                return r;
            }
            case PIROUETTE -> { // оберт на носку, нога підібрана, руки кільцем угорі
                float t = b / (time * 2), spin = Moves.ease(Math.max(0, Math.min(1, (t - 0.12f) / 0.72f)));
                r[3] = spin * 4 * PI * side;
                float up = Moves.ease(Math.min(1, t * 6)) * Moves.ease(Math.min(1, (1 - t) * 6));
                r[1] = 0.07f * up;
                leg(p, flip, 0, 0.03f, 0);
                leg(p, !flip, -0.75f * up, 0.62f * up, 1.75f * up);
                arm(p, true, 2.3f * up + 0.2f, 0.45f, 0.95f);
                arm(p, false, 2.3f * up + 0.2f, 0.45f, 0.95f);
                torso(p, -0.05f, 0, 0);
                head(p, -0.18f * up, 0, 0);
                sink = 0.8f * (1 - up);
            }
            case CLAP -> { // плескає на слабку долю, притупуючи
                float c = beat(b + 0.5f), o = 0.75f * (1 - c);
                boolean high = whole % 4 >= 2;
                arm(p, true, high ? 2.35f : 1.35f, 0, 0.75f);
                arm(p, false, high ? 2.35f : 1.35f, 0, 0.75f);
                p[RIGHT_ARM + 4] = -0.34f + o;
                p[LEFT_ARM + 4] = 0.34f - o;
                boolean right = odd == flip;
                leg(p, right, -0.55f * bounce * a, 0.1f, 0.9f * bounce * a);
                torso(p, 0.04f, 0.16f * (right ? 1 : -1) * bounce, 0.06f * (right ? -1 : 1) * bounce);
                head(p, 0.12f * hit, 0, 0.12f * (right ? -1 : 1) * bounce);
                r[1] = 0.03f * bounce;
                sink = 0.7f * hit;
            }
            case DISCO -> { // палець у небо, потім навскіс до підлоги
                float k = snap(f), up = odd ? 1 - k : k, s = side;
                boolean right = !flip;
                arm(p, right, 0.4f + 2.35f * up, 0.55f * up + 0.1f, 0.08f);
                if (up < 0.5f) p[(right ? RIGHT_ARM : LEFT_ARM) + 4] = -0.7f * s * (1 - 2 * up);
                arm(p, !right, -0.35f, 0.5f, 1.5f); // друга на поясі
                torso(p, 0.03f, 0.28f * s * (up - 0.5f) * 2, 0.1f * s * (0.5f - up) * 2 * a);
                leg(p, right, -0.05f, 0.24f, 0.1f);
                leg(p, !right, -0.2f, 0.12f, 0.45f);
                head(p, -0.35f * up + 0.15f * (1 - up), -0.35f * s * (up - 0.5f) * 2, 0);
                r[0] = 0.08f * s * (up - 0.5f);
                sink = 0.9f + 0.9f * hit;
            }
            case GUITAR -> { // гітара, якої немає
                float s = sin(half * 4);
                arm(p, !flip, 0.75f + 0.3f * s, 0.12f, 1.35f);
                p[(!flip ? RIGHT_ARM : LEFT_ARM) + 4] = -0.45f * side;
                arm(p, flip, 1.15f, 0.5f, 0.75f + 0.1f * sin(half));
                torso(p, -0.1f - 0.1f * hit, 0.22f * side, 0.1f * sin(half) * a);
                leg(p, true, -0.32f, 0.3f, 0.5f);
                leg(p, false, 0.16f, 0.3f, 0.4f);
                head(p, 0.42f * hit - 0.12f, 0.12f * side, 0);
                r[1] = whole % 4 == 3 ? 0.24f * a * sin(PI * f) : 0;
                sink = 2;
            }
            case BANG -> { // трясе головою, аж плечі ходять
                float s = beat(b);
                torso(p, 0.3f + 0.24f * s * a, 0, 0);
                head(p, 0.15f + 0.65f * s, 0.12f * sin(half * 0.5f), 0);
                arm(p, true, 0.35f + 0.3f * s, 0.28f, 1.0f);
                arm(p, false, 0.35f + 0.3f * s, 0.28f, 1.0f);
                leg(p, true, -0.3f, 0.2f, 0);
                leg(p, false, 0.22f, 0.2f, 0);
                sink = 1.4f + 1.2f * s;
            }
            case FLOSS -> { // руки по черзі перед собою й за спиною, таз назустріч
                float s = sin(half * 2) * side, z = cos(half) > 0 ? 1 : -1;
                for (int i = 0; i < 2; i++) arm(p, i == 0, (i == 0 ? z : -z) * 0.32f, 0.12f + 0.42f * s * (i == 0 ? 1 : -1), 0.05f);
                torso(p, 0.02f, 0, -0.12f * s * a);
                r[0] = -0.11f * s * a;
                head(p, 0, 0, 0.08f * s);
                sink = 0.8f + 0.4f * Math.abs(s);
            }
            case LIMBO -> { // прогинається назад під невидимою жердкою й випростується
                float t = b / (time * 2), low = Moves.ease(Math.min(1, t * 3)) * Moves.ease(Math.min(1, (1 - t) * 5));
                torso(p, -0.62f * low * Math.min(1, a), 0, 0.05f * sin(half * 2));
                head(p, 0.45f * low, 0, 0);
                arm(p, true, 0.35f * low, 0.5f + 0.75f * low + 0.1f * sin(half * 2), 0.35f);
                arm(p, false, 0.35f * low, 0.5f + 0.75f * low - 0.1f * sin(half * 2), 0.35f);
                leg(p, true, -0.12f * low, 0.24f, 0);
                leg(p, false, -0.12f * low, 0.24f, 0);
                r[2] = 0.35f * low * t;
                sink = 0.6f + 3.6f * low;
            }
            case JIG -> { // ірландська: руки вздовж тіла, ноги самі по собі
                boolean right = odd == flip;
                float k = sin(PI * f);
                leg(p, right, -0.95f * k, 0.1f - 0.14f * k, 1.25f * k * (f < 0.5f ? 1 : 0.35f));
                leg(p, !right, 0.1f * k, 0.05f, 0.1f);
                arm(p, true, 0, 0.05f, 0.03f);
                arm(p, false, 0, 0.05f, 0.03f);
                torso(p, -0.04f, 0, 0);
                r[1] = 0.17f * a * Math.abs(sin(half));
                r[3] = b > time ? (b - time) / time * 2 * PI * side : 0;
                head(p, -0.06f, 0, 0);
                sink = 0.2f;
            }
            case STOMP -> { // важкий тупіт, кулаки донизу
                boolean right = odd == flip;
                float k = f < 0.55f ? sin(PI * f / 1.1f) : 1 - Moves.ease((f - 0.55f) / 0.3f);
                leg(p, right, -1.1f * k, 0.18f + 0.1f * k, 1.35f * k);
                leg(p, !right, 0.05f, 0.16f, 0.2f);
                torso(p, 0.2f, 0.2f * (right ? -1 : 1) * k, 0.14f * (right ? 1 : -1) * k * a);
                arm(p, true, 0.55f + 0.6f * (right ? -k : k), 0.45f, 1.15f);
                arm(p, false, 0.55f + 0.6f * (right ? k : -k), 0.45f, 1.15f);
                head(p, 0.18f + 0.25f * beat(b + 0.12f), 0, 0.1f * (right ? 1 : -1) * k);
                r[0] = 0.09f * (right ? -1 : 1) * k;
                sink = 1.7f + 1.6f * beat(b + 0.12f) * a;
            }
            case GHOUL -> { // руки вперед, тіло хилиться, наче його тягнуть за нитки
                float s = sin(half * 0.5f) * side;
                arm(p, true, 1.5f + 0.18f * sin(half * 0.5f + 1), 0.05f, 0.25f + 0.2f * s);
                arm(p, false, 1.5f + 0.18f * sin(half * 0.5f + 2.4f), 0.05f, 0.25f - 0.2f * s);
                torso(p, 0.14f, 0.12f * s, 0.2f * s * a);
                head(p, 0.2f, 0.2f * s, 0.42f * s);
                leg(p, true, 0.22f * s, 0.1f, 0.3f * Math.max(0, s));
                leg(p, false, -0.22f * s, 0.1f, 0.3f * Math.max(0, -s));
                r[0] = 0.08f * s;
                sink = 1;
            }
            case FREEZE -> { // стоїть нерухомо; раз на чотири долі різко повертає голову
                float k = snap(f), q = whole % 4 == 0 ? k : whole % 4 == 1 ? 1 : whole % 4 == 2 ? 1 - k : 0, s = whole / 4 % 2 == 0 ? side : -side;
                head(p, 0.06f, 1.0f * q * s, 0.22f * q * s);
                arm(p, true, 0.03f, 0.06f, 0.06f);
                arm(p, false, 0.03f, 0.06f, 0.06f);
                torso(p, 0.04f, 0.1f * q * s, 0);
                sink = 0.2f;
            }
            case GALLOP -> { // скаче, крутячи ласо
                boolean right = !flip;
                float hop = Math.abs(sin(half * 2));
                r[1] = 0.1f * hop * a;
                leg(p, true, -0.35f, 0.32f, 0.65f + 0.35f * hop);
                leg(p, false, -0.35f, 0.32f, 0.65f + 0.35f * hop);
                torso(p, 0.12f + 0.08f * hop, 0.12f * side, 0);
                arm(p, right, 2.6f + 0.35f * cos(half * 2), 0.45f + 0.35f * sin(half * 2), 0.6f);
                arm(p, !right, 1.0f - 0.18f * hop, 0.05f, 0.95f);
                p[(!right ? RIGHT_ARM : LEFT_ARM) + 4] = -0.4f * (!right ? 1 : -1);
                head(p, 0.1f * hop, 0, 0);
                r[3] = 0.4f * sin(half * 0.5f);
                sink = 2.2f;
            }
            case HEADSPIN -> { // стає на голову й крутиться дзиґою
                float t = b / (time * 2), up = Moves.ease(Math.min(1, t * 4)) * Moves.ease(Math.min(1, (1 - t) * 4));
                r[5] = PI * up * side;
                r[1] = 1.92f * (0.5f - 0.5f * cos(PI * up)) + 0.18f * sin(PI * up);
                r[3] = Moves.ease(Math.max(0, Math.min(1, (t - 0.16f) / 0.68f))) * 6 * PI * side;
                float open = up * (0.5f + 0.5f * sin(half * 1.5f));
                leg(p, true, -0.75f * open, 0.2f + 0.75f * up * (1 - open), 0.35f * up);
                leg(p, false, 0.75f * open, 0.2f + 0.75f * up * (1 - open), 0.35f * up);
                arm(p, true, 0.25f + 0.2f * up, 0.3f + 0.75f * up, 0.35f + 0.7f * up);
                arm(p, false, 0.25f + 0.2f * up, 0.3f + 0.75f * up, 0.35f + 0.7f * up);
                torso(p, 0, 0, 0);
                head(p, 0, 0, 0);
                sink = 0.6f * (1 - up);
                if (up > 0.2f) return r; // ноги в повітрі
            }
        }
        boolean stands = m != Move.HEADSPIN;
        // Опорна нога стоїть на землі, піднята лишається, як є
        float hold = r[1] * 16;
        if (stands) {
            float kr = p[KNEE_RIGHT], kl = p[KNEE_LEFT], hr = p[RIGHT_LEG + 3], hl = p[LEFT_LEG + 3];
            boolean freeRight = hr < -0.42f && kr > 0.25f, freeLeft = hl < -0.42f && kl > 0.25f;
            Moves.plant(p, 24 + hold, sink, 1);
            if (freeRight || m == Move.PIROUETTE && !flip) {
                p[RIGHT_LEG + 3] = hr;
                p[KNEE_RIGHT] = kr;
            }
            if (freeLeft || m == Move.PIROUETTE && flip) {
                p[LEFT_LEG + 3] = hl;
                p[KNEE_LEFT] = kl;
            }
        } else Moves.plant(p, 24, sink, 0);
        return r;
    }
}
