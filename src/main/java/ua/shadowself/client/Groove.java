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
        FLOSS, LIMBO, JIG, STOMP, GHOUL, FREEZE, GALLOP, HEADSPIN,
        /** Новіші: деб; шафл; каблук-носок з окулярами; курча; макарена; поливалка; черв'як на підлозі. */
        DAB, SHUFFLE, HEEL, CHICK, MACARENA, SPRINKLER, WORM,
        /** Літера Т, що здіймається над усіма; щур, який крутиться лежачи; хитає самою головою; розніжка; піднімає стелю; фонк; проводи з труною. */
        TPOSE, RAT, VIBE, SPLIT, ROOF, SWAG, PALL
    }

    /** Танець платівки: рухи по вісім долей, доля в чотири чи в три, наскільки широкий. */
    record Song(int time, float wide, Move... moves) {
    }

    private static final java.util.Map<String, Song> SONGS = java.util.Map.ofEntries(
            java.util.Map.entry("13", new Song(4, 0.6f, Move.FREEZE, Move.GHOUL, Move.SWAY, Move.FREEZE, Move.VIBE)),
            java.util.Map.entry("cat", new Song(4, 1, Move.STEP, Move.DISCO, Move.CLAP, Move.GLIDE, Move.VIBE, Move.CHICK)),
            java.util.Map.entry("blocks", new Song(3, 1, Move.WALTZ, Move.PIROUETTE, Move.WALTZ, Move.WAVE, Move.SPRINKLER)),
            java.util.Map.entry("chirp", new Song(4, 1, Move.TWIST, Move.ROBOT, Move.TWIST, Move.CLAP, Move.HEEL, Move.CHICK)),
            java.util.Map.entry("far", new Song(4, 0.8f, Move.SWAY, Move.WAVE, Move.SWAY, Move.PIROUETTE, Move.VIBE)),
            java.util.Map.entry("mall", new Song(4, 0.9f, Move.STEP, Move.WAVE, Move.FLOSS, Move.SWAY, Move.SPRINKLER, Move.ROOF)),
            java.util.Map.entry("mellohi", new Song(3, 0.9f, Move.WALTZ, Move.SWAY, Move.WALTZ, Move.PIROUETTE, Move.VIBE)),
            java.util.Map.entry("stal", new Song(4, 1, Move.STEP, Move.CLAP, Move.LIMBO, Move.PIROUETTE, Move.MACARENA, Move.DAB)),
            java.util.Map.entry("strad", new Song(4, 1, Move.WAVE, Move.LIMBO, Move.STEP, Move.JACK, Move.MACARENA, Move.ROOF)),
            java.util.Map.entry("ward", new Song(4, 1, Move.STOMP, Move.ROBOT, Move.BANG, Move.GLIDE, Move.DAB, Move.WORM)),
            java.util.Map.entry("11", new Song(4, 0.5f, Move.FREEZE, Move.GHOUL, Move.FREEZE, Move.GHOUL, Move.TPOSE)),
            java.util.Map.entry("wait", new Song(4, 1, Move.JIG, Move.CLAP, Move.JACK, Move.SQUAT, Move.SHUFFLE, Move.SPLIT)),
            java.util.Map.entry("pigstep", new Song(4, 1.1f, Move.STOMP, Move.GALLOP, Move.HEADSPIN, Move.BANG, Move.SWAG, Move.DAB, Move.SHUFFLE)),
            java.util.Map.entry("otherside", new Song(4, 1.1f, Move.DISCO, Move.JACK, Move.FLOSS, Move.PIROUETTE, Move.HEEL, Move.SHUFFLE)),
            java.util.Map.entry("5", new Song(4, 0.5f, Move.GHOUL, Move.FREEZE, Move.LIMBO, Move.FREEZE, Move.PALL)),
            java.util.Map.entry("relic", new Song(4, 1, Move.JIG, Move.STOMP, Move.SQUAT, Move.CLAP, Move.SPLIT, Move.PALL)),
            java.util.Map.entry("creator", new Song(4, 1.1f, Move.GUITAR, Move.JACK, Move.DISCO, Move.SQUAT, Move.SHUFFLE, Move.WORM)),
            java.util.Map.entry("creator_music_box", new Song(3, 0.7f, Move.PIROUETTE, Move.WALTZ, Move.ROBOT, Move.WALTZ, Move.TPOSE)),
            java.util.Map.entry("precipice", new Song(4, 1, Move.GLIDE, Move.STOMP, Move.WAVE, Move.HEADSPIN, Move.SWAG, Move.RAT)));

    /** Чого немає в списку (платівка з іншого мода), те теж має свій сталий танець. */
    static Song song(String id) {
        Song s = SONGS.get(id.startsWith("minecraft:") ? id.substring(10) : id);
        if (s != null) return s;
        int h = id.hashCode() & 0x7FFFFFFF;
        Move[] all = Move.values(), m = new Move[4];
        for (int i = 0; i < 4; i++) m[i] = all[(h / (int) Math.pow(23, i) + i * 5) % all.length];
        return new Song(4, 1, m);
    }

    /** Те, що викликають цифрами 1-9 посеред танцю. */
    static final Move[] MEMES = {Move.DAB, Move.SHUFFLE, Move.HEEL, Move.MACARENA, Move.SPLIT, Move.WORM, Move.RAT, Move.TPOSE, Move.PALL};
    private static final java.util.Map<Move, Song> SOLO = new java.util.EnumMap<>(Move.class);

    /** Один рух, доки не набридне. */
    static Song solo(int move) {
        return SOLO.computeIfAbsent(Move.values()[Math.floorMod(move, Move.values().length)], m -> new Song(m == Move.WALTZ ? 3 : 4, 1.05f, m));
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

    /** Який рух зараз іде й наскільки він уже справжній, а не перехід: 0..1. */
    static Move at(Song s, float b, float[] sure) {
        int phrase = s.time * 2;
        float turn = Math.max(0, b) / phrase, in = (turn - (int) turn) * phrase;
        sure[0] = s.moves.length == 1 ? Math.min(1, Math.max(0, b)) : Moves.ease(Math.min(1, in)) * Moves.ease(Math.min(1, (phrase - in) * 1.2f));
        sure[1] = in;
        return s.moves[(int) turn % s.moves.length];
    }

    /** На скільки пікселів осідають ті, хто несе. */
    static float dip(float in, int time) {
        float low = in >= time ? Moves.ease(Math.min(1, (in - time) / 1.6f)) * Moves.ease(Math.min(1, (time * 2 - in) * 1.6f)) : 0;
        return 0.8f + 1.1f * beat(in) + 3.4f * low;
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
            case DAB -> { // на раз-два качає, на три - обличчям у лікоть і завмер
                int pair = whole / 2 % 2;
                float t = (b / 2) % 1 * 2, k = t < 1 ? 0 : snap(t - 1), s = pair == 0 == flip ? -1 : 1, back = t < 0.35f && b > 1 ? 1 - Moves.ease(t / 0.35f) : 0;
                k = Math.max(k, back);
                boolean right = back > 0.01f && t < 1 ? s < 0 : s > 0;
                float to = right ? 1 : -1;
                arm(p, right, 0.55f + 1.5f * k, 0.15f, 1.3f + 0.75f * k);
                p[(right ? RIGHT_ARM : LEFT_ARM) + 4] = -0.75f * to * k;
                arm(p, !right, 0.55f * (1 - k) + 0.12f, 0.2f + 1.85f * k, 1.3f * (1 - k) + 0.04f);
                torso(p, 0.12f * k + 0.05f * hit, 0.22f * to * k, -0.2f * to * k * a);
                head(p, 0.62f * k + 0.1f * hit, -0.5f * to * k, 0.12f * to * k);
                leg(p, right, -0.1f, 0.12f + 0.24f * k, 0.1f);
                leg(p, !right, -0.1f, 0.12f + 0.12f * k, 0.3f * k);
                r[0] = 0.12f * to * k;
                sink = 1 + 1.6f * k;
            }
            case SHUFFLE -> { // біжить на місці: коліно вгору, опорна їде назад
                boolean right = odd == flip;
                float up = sin(PI * f), slide = Moves.ease(f);
                leg(p, right, -1.15f * up, 0.06f, 1.35f * up);
                leg(p, !right, -0.35f + 0.8f * slide, 0.08f, 0.15f);
                torso(p, 0.14f, 0.18f * (right ? -1 : 1) * up, 0);
                arm(p, true, 0.5f + (right ? -0.7f : 0.75f) * up, 0.18f, 1.5f);
                arm(p, false, 0.5f + (right ? 0.75f : -0.7f) * up, 0.18f, 1.5f);
                r[1] = 0.09f * a * up;
                r[2] = 0.1f * a * (0.5f - slide);
                head(p, 0.12f * hit - 0.03f, 0, 0);
                sink = 0.8f * (1 - up);
            }
            case HEEL -> { // каблук-носок пострибом, руки гойдаються, а наприкінці - окуляри
                boolean right = (int) (b * 2) % 2 == 0 != flip, specs = b >= time * 2 - 2;
                float g = b * 2 % 1, k = sin(PI * Math.min(1, g * 1.15f)), s = sin(half * 2);
                leg(p, right, -0.62f * k, 0.16f * k + 0.04f, 0.08f);
                leg(p, !right, 0.12f * k, 0.05f, 0.35f + 0.25f * k);
                r[1] = 0.08f * a * Math.abs(sin(half * 2));
                r[0] = 0.34f * a * (2 * Math.abs(b / (time * 2) - 0.5f) - 0.5f) * side;
                torso(p, 0.16f, 0.1f * s, 0.07f * (right ? 1 : -1) * k);
                float eyes = specs ? Moves.ease(Math.min(1, (b - time * 2 + 2) * 2.5f)) : 0;
                for (int i = 0; i < 2; i++) {
                    float swing = 0.25f + 0.75f * s;
                    arm(p, i == 0, swing + (2.05f - swing) * eyes, 0.12f + 0.2f * eyes, 0.45f + 1.85f * eyes);
                    p[(i == 0 ? RIGHT_ARM : LEFT_ARM) + 4] = -0.42f * eyes * (i == 0 ? 1 : -1);
                }
                head(p, 0.1f * hit - 0.08f * eyes, 0.16f * s * (1 - eyes), 0.1f * (right ? 1 : -1) * k);
                sink = 0.9f;
            }
            case CHICK -> { // дзьобики, крильця, хвостик, оплески
                int part = Math.min(3, whole / 2);
                float s = sin(half * 4), peck = Math.abs(sin(half * 2));
                if (part == 0) for (int i = 0; i < 2; i++) arm(p, i == 0, 1.25f, 0.35f, 1.9f + 0.35f * peck);
                else if (part == 1) for (int i = 0; i < 2; i++) arm(p, i == 0, 0.15f, 0.35f + 0.75f * peck, 2.2f);
                else if (part == 2) for (int i = 0; i < 2; i++) arm(p, i == 0, 0.35f, 0.4f, 2);
                else for (int i = 0; i < 2; i++) {
                    arm(p, i == 0, 1.5f, 0, 0.7f);
                    p[(i == 0 ? RIGHT_ARM : LEFT_ARM) + 4] = (i == 0 ? 1 : -1) * (-0.36f + 0.7f * peck);
                }
                torso(p, 0.16f + (part == 2 ? 0.14f : 0), part == 2 ? 0.34f * s * a : 0, part == 1 ? 0.06f * s : 0);
                head(p, part == 0 ? 0.32f * peck - 0.1f : -0.05f, 0, part == 0 ? 0 : 0.12f * s);
                leg(p, true, -0.12f, 0.14f, 0.2f);
                leg(p, false, -0.12f, 0.14f, 0.2f);
                sink = 0.9f + (part == 2 ? 2.4f - 1.1f * peck : 0.8f * hit);
            }
            case MACARENA -> { // рука, рука, плече, плече, потилиця, потилиця, бік, бік
                float[][] key = {{0.05f, 0.08f, 0.1f, 0}, {1.55f, 0.02f, 0.05f, 0}, {1.35f, 0, 1.75f, -0.62f}, {2.55f, 0.35f, 2.05f, -0.2f}, {0.2f, 0.42f, 1.55f, 0.2f}};
                for (int i = 0; i < 2; i++) {
                    float at = b - i, q = Math.max(0, at) / 2;
                    int n = Math.min(3, (int) q);
                    float k = at < 0 ? 0 : snap((q - n) * 2);
                    float[] x = key[n], y = key[n + 1];
                    boolean right = i == 0 != flip;
                    arm(p, right, x[0] + (y[0] - x[0]) * k, x[1] + (y[1] - x[1]) * k, x[2] + (y[2] - x[2]) * k);
                    p[(right ? RIGHT_ARM : LEFT_ARM) + 4] = (x[3] + (y[3] - x[3]) * k) * (right ? 1 : -1);
                }
                float s = sin(half * 2), late = b > time * 2 - 2 ? 1 : 0.45f;
                torso(p, 0.03f, 0.2f * s * late, 0.12f * s * late * a);
                r[0] = 0.07f * s * late;
                head(p, 0.05f * hit, -0.12f * s, 0.06f * s);
                sink = 0.7f + 0.5f * Math.abs(s);
            }
            case SPRINKLER -> { // рука за голову, друга вперед: цик-цик-цик, і назад одним махом
                float t = b % 4, tick = t < 3 ? ((int) (t * 2) + snap(t * 2 % 1)) / 6 : 1 - Moves.ease((t - 3) * 1.4f), y = (tick - 0.5f) * 1.7f * side;
                boolean right = !flip;
                arm(p, right, 1.5f, 0.04f, 0.04f);
                arm(p, !right, 2.75f, 0.55f, 2.25f);
                torso(p, 0.05f, 0.5f * y, 0.04f * y);
                r[3] = 0.55f * y;
                head(p, 0.05f + 0.1f * beat(b * 2), 0.12f * y, 0);
                leg(p, true, -0.1f, 0.2f, 0.2f);
                leg(p, false, -0.1f, 0.2f, 0.2f);
                sink = 1.3f + 0.6f * beat(b * 2);
            }
            case WORM -> { // на живіт, і хвиля від грудей до п'ят
                float t = b / (time * 2), down = Moves.ease(Math.min(1, t * 5)) * Moves.ease(Math.min(1, (1 - t) * 5)), w = half * 1.5f;
                float chest = Math.max(0, sin(w)), tail = Math.max(0, sin(w - 1.9f));
                r[4] = -(PI / 2 + 0.16f * sin(w - 2.4f)) * down;
                r[1] = 0.14f * down + 0.16f * down * Math.max(0, sin(w - 0.9f)) + 0.1f * sin(PI * down);
                r[2] = (0.95f - 0.5f * a * (t - 0.5f)) * down;
                torso(p, -0.5f * chest * down, 0, 0);
                head(p, (-0.55f - 0.3f * chest) * down, 0, 0);
                for (int i = 0; i < 2; i++) {
                    arm(p, i == 0, (2.1f - 0.75f * chest) * down, 0.42f * down, (1.5f - 1.1f * chest) * down + 0.1f);
                    leg(p, i == 0, 0.75f * tail * down, 0.05f, 0.5f * tail * down);
                }
                sink = 0.6f * (1 - down);
                if (down > 0.15f) return r;
            }
            case TPOSE -> { // розвів руки, відірвався від землі й дивиться згори
                float t = b / (time * 2), up = Moves.ease(Math.min(1, t * 3.5f)) * Moves.ease(Math.min(1, (1 - t) * 6));
                arm(p, true, 0, 0.08f + 1.49f * Moves.ease(Math.min(1, b * 1.6f)), 0.02f);
                arm(p, false, 0, 0.08f + 1.49f * Moves.ease(Math.min(1, b * 1.6f)), 0.02f);
                leg(p, true, 0, 0.02f, 0);
                leg(p, false, 0, 0.02f, 0);
                head(p, 0.12f * up, 0, 0);
                r[1] = up * (0.62f + 0.05f * sin(half));
                r[3] = Moves.ease(Math.max(0, Math.min(1, (t - 0.2f) / 0.65f))) * 2 * PI * side;
                if (up > 0.02f) return r;
                sink = 0.2f;
            }
            case RAT -> { // ліг на повітря й крутиться
                float t = b / (time * 2), up = Moves.ease(Math.min(1, t * 5)) * Moves.ease(Math.min(1, (1 - t) * 5));
                r[4] = -PI / 2 * up;
                r[3] = Moves.ease(Math.min(1, t * 1.02f)) * 6 * PI * side;
                r[0] = 0.95f * up * sin(r[3]);
                r[2] = 0.95f * up * cos(r[3]);
                r[1] = up * (0.85f + 0.09f * sin(half * 2)) + 0.12f * sin(PI * up);
                arm(p, true, 0.18f * up, 0.05f, 0.05f);
                arm(p, false, 0.18f * up, 0.05f, 0.05f);
                leg(p, true, 0.04f, 0.01f, 0);
                leg(p, false, 0.04f, 0.01f, 0);
                head(p, -0.35f * up, 0, 0);
                sink = 0.3f * (1 - up);
                if (up > 0.02f) return r;
            }
            case VIBE -> { // саме тіло стоїть, а голова живе
                float s = sin(half) * side;
                head(p, 0.12f + 0.1f * hit, 0.2f * s, 0.5f * s);
                torso(p, 0.02f, 0.04f * s, 0.045f * s);
                arm(p, true, 0.06f, 0.07f, 0.12f);
                arm(p, false, 0.06f, 0.07f, 0.12f);
                sink = 0.3f + 0.5f * hit;
            }
            case SPLIT -> { // розніжка: присів, злетів, торкнувся носаків
                float t = b / 2 % 1, u = Math.max(0, Math.min(1, (t - 0.28f) / 0.6f)), high = sin(PI * u), open = Moves.ease(Math.min(1, high * 1.35f)), crouch = u <= 0 ? sin(PI * Math.min(1, t / 0.28f * 0.5f)) : u >= 1 ? 1 - Moves.ease((t - 0.88f) / 0.12f) : 0;
                r[1] = 0.85f * a * high;
                for (int i = 0; i < 2; i++) {
                    leg(p, i == 0, -0.62f * open - 0.3f * crouch, 0.1f + 1.2f * open, 0.6f * crouch);
                    arm(p, i == 0, 0.35f + 0.95f * open - 0.8f * crouch, 0.25f + 0.85f * open, 0.4f * (1 - open));
                }
                torso(p, 0.34f * open + 0.3f * crouch, 0, 0);
                head(p, -0.25f * open - 0.1f * crouch, 0, 0);
                if (high > 0.03f) return r;
                sink = 0.4f + 3.6f * crouch;
            }
            case ROOF -> { // піднімає стелю
                float push = beat(b + 0.5f);
                for (int i = 0; i < 2; i++) arm(p, i == 0, 2.65f + 0.25f * push, 0.42f, 1.15f - 0.95f * push);
                torso(p, -0.04f + 0.07f * hit, 0.1f * sin(half) * side, 0.05f * sin(half) * side);
                head(p, -0.22f + 0.16f * hit, 0, 0);
                r[1] = 0.05f * push;
                sink = 0.7f + 2 * (1 - push) * a;
            }
            case SWAG -> { // фонк: відкинувся, плечі ходять, крок важкий і неквапний
                boolean right = odd == flip;
                float k = sin(PI * f), s = sin(half) * side, wipe = b > time * 2 - 2 ? sin(PI * Math.min(1, (b - time * 2 + 2) / 2)) : 0;
                leg(p, right, -0.42f * k, 0.16f, 0.6f * k);
                leg(p, !right, 0.12f, 0.14f, 0.12f);
                torso(p, -0.17f, 0.22f * s, 0.15f * s * a);
                arm(p, true, -0.15f + 0.35f * s, 0.42f, 0.7f);
                arm(p, false, (-0.15f - 0.35f * s) * (1 - wipe) + 1.55f * wipe, 0.42f * (1 - wipe), 0.7f + 1.4f * wipe);
                p[LEFT_ARM + 4] = 0.5f * wipe;
                head(p, 0.22f * hit - 0.14f, 0.12f * s, -0.12f * s);
                r[0] = 0.07f * s;
                sink = 1.1f + 1.4f * hit;
            }
            case PALL -> { // проводи: ноша на плечі, приставний крок, а тоді дедалі нижче
                float s = sin(half) * side, low = b >= time ? Moves.ease(Math.min(1, (b - time) / 1.6f)) * Moves.ease(Math.min(1, (time * 2 - b) * 1.6f)) : 0;
                boolean right = odd == flip;
                float k = sin(PI * f);
                arm(p, true, 2.55f, 0.32f, 1.55f - 0.15f * hit);
                arm(p, false, 0.25f + 0.55f * s, 0.2f, 0.75f);
                torso(p, 0.02f, 0, 0.09f * s * a);
                leg(p, right, -0.5f * k * (1 - low) - 0.35f * low, 0.12f + 0.1f * low, 0.75f * k * (1 - low) + 0.5f * low);
                leg(p, !right, -0.3f * low, 0.12f + 0.1f * low, 0.5f * low);
                head(p, 0.08f * hit, 0.1f * s, 0.08f * s);
                r[0] = 0.16f * s;
                sink = 0.8f + 1.1f * hit + 3.4f * low;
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
