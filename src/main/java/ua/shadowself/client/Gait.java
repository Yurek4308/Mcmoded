package ua.shadowself.client;

/**
 * Усе, що тіло робить між ударами: стоїть і дихає, йде, біжить, стрибає, падає, приземляється, сидить навпочіпки, повзе.
 * Чиста математика: кути в радіанах, відстані в пікселях, як у моделі гравця.
 */
final class Gait {
    /** Що зараз відбувається з тілом; кожне число плавне, від 0 до 1, якщо не сказано інакше. */
    static final class Body {
        /** phase - крок у радіанах, speed - швидкість ніг, run - наскільки це біг, back - рух задки. */
        float phase, speed, run, back;
        /** air - у повітрі, rise - від 1 (злітає) до -1 (падає), fall - як довго падає. */
        float air, rise, fall;
        /** crouch - навпочіпки, land - присід після приземлення, prone - лежить, wall - біжить стіною: -1 ліва, 1 права. */
        float crouch, land, prone, wall;
        /** arms і legs - наскільки руки й ноги вільні від справ самої гри. */
        float arms = 1, legs = 1, age;
        /** Гра вже поклала модель у свій присід. */
        boolean bent;
        /** push - розгін (1) чи гальмування (-1), turn - крутий поворот: 1 праворуч. */
        float push, turn;
        /** Куди дивиться голова відносно тіла, у радіанах. */
        float look, gaze;
        /** Щоб двоє поруч не дихали в такт. */
        float seed;
        /** climb - на драбині, reach - її крок у радіанах; swim - пливе лежачи, stroke - гребок, fast - пірнає дельфіном; tread - тримається на воді сторч. */
        float climb, reach, swim, stroke, fast, tread;
    }

    /** Грають у «хто з нас не справжній»: тіла стоять смирно, щоб тіням було чим себе видати. */
    static boolean quiet;

    /** Одна з дрібниць, якими тіло бавиться з нудьги: {яка, мить від 0 до 1} або null. */
    static float[] fidget(float age, float seed) {
        if (quiet) return null;
        float every = 460, t = age + seed * 97, at = t % every;
        return at < 58 && t > every ? new float[]{(int) (t / every) % 4, at / 58} : null;
    }

    private static final int[] ARMS = {Moves.RIGHT_ARM, Moves.LEFT_ARM}, LEGS = {Moves.RIGHT_LEG, Moves.LEFT_LEG};

    private Gait() {
    }

    static void apply(float[] p, Body b) {
        if (b.bent) { // гра вже зігнула модель по-своєму: випрямляємо, а тоді сідаємо як слід
            float k = 1;
            pivot(p, Moves.HEAD, k, 0, 0, 0);
            pivot(p, Moves.BODY, k, 0, 0, 0);
            pivot(p, Moves.RIGHT_ARM, k, -5, 2, 0);
            pivot(p, Moves.LEFT_ARM, k, 5, 2, 0);
            pivot(p, Moves.RIGHT_LEG, k * b.legs, -1.9f, 12, 0);
            pivot(p, Moves.LEFT_LEG, k * b.legs, 1.9f, 12, 0);
        }
        float[] base = p.clone();
        float a = Math.min(1, b.speed), run = b.run, still = 1 - Math.min(1, a * 1.5f), c = cos(b.phase), s = sin(b.phase), free = 1 - b.air, breath = sin(b.age * 0.09f), dir = 1 - 2 * b.back;

        // ---- Корпус ----
        float pitch = a * (0.05f + 0.24f * run) * free * dir + 0.012f * breath * still + 0.44f * b.land + 0.5f * b.crouch + b.air * (b.rise > 0 ? 0.1f * b.rise : -0.2f * b.rise);
        float yaw = -(0.13f + 0.12f * run) * a * c * free * (1 - 0.6f * b.crouch) + 0.16f * b.crouch * still, roll = 0.045f * a * s * free;
        // Стоячи, вага перетікає з ноги на ногу: одна тримає, друга відпочиває
        float calm = still * free * (1 - b.crouch) * (1 - b.land) * b.arms, lean = (float) Math.tanh(2.4f * sin(b.age * 0.0165f + b.seed * 2)) * calm;
        pitch += 0.2f * b.push * free + 0.1f * clamp(b.gaze, -1, 1) * (1 - 0.6f * a);
        yaw += 0.24f * clamp(b.look, -1.2f, 1.2f) * (1 - 0.55f * a) * (1 - 0.5f * b.air) + 0.03f * sin(b.age * 0.011f + b.seed * 5) * calm;
        roll += 0.036f * lean + 0.14f * b.turn * a;
        Moves.torso(p, base, 1, pitch, yaw, roll);
        p[Moves.HEAD + 5] += roll * 0.5f - 0.1f * b.turn * a;
        // Таз хитається навпроти плечей: нога тягне за собою стегно
        p[Moves.PELVIS + 1] += (0.12f + 0.16f * run) * a * c * free;
        p[Moves.PELVIS + 2] += -0.05f * a * s * free - 0.07f * lean;
        p[Moves.PELVIS] += -0.12f * b.air * Math.max(0, b.rise) + 0.06f * a * run * cos(2 * b.phase);

        // ---- Ноги ----
        float swing = (0.6f + 0.45f * run) * a * (1 - 0.45f * b.crouch), sink = a * free * (0.5f + 0.9f * run) * (0.9f - 0.5f * cos(2 * b.phase)) + still * free * (0.1f + 0.05f * breath) + 5.2f * b.land + 2.3f * b.crouch;
        for (int i = 0; i < 2; i++) {
            float side = i == 0 ? 1 : -1, cc = c * side, ss = s * side * dir;
            // Нога летить уперед зігнутою, а відштовхується прямою
            float hip = swing * cc - 0.16f * run * a - still * 0.02f, knee = a * (0.14f + (0.62f + 1.15f * run) * (float) Math.pow(Math.max(0, ss), 1.25f)) * (1 - 0.3f * b.crouch), out = 0.035f + 0.02f * still;
            float upHip = i == 0 ? -1.0f : 0.3f, upKnee = i == 0 ? 1.55f : 0.85f, downHip = i == 0 ? -0.42f : 0.22f, downKnee = i == 0 ? 0.62f : 1.0f, r = b.rise * 0.5f + 0.5f, kick = 0.22f * b.fall * sin(b.age * 0.42f + i * 2.4f);
            hip = lerp(b.air, hip, lerp(r, downHip + kick, upHip));
            knee = lerp(b.air, knee, lerp(r, downKnee + kick, upKnee));
            out += 0.1f * b.air * (1 - r) + 0.09f * b.land + 0.07f * b.crouch;
            hip += still * free * b.crouch * (i == 0 ? -0.62f : 0.5f) + free * b.land * (i == 0 ? -0.3f : 0.24f);
            float idle = Math.max(0, lean * side); // нога, що відпочиває, трохи попереду й убік
            hip += -0.2f * idle + 0.05f * calm * side;
            out += 0.05f * idle + 0.02f * calm;
            hip -= 0.16f * Math.max(0, -b.push) * free; // гальмує п'ятами
            Moves.angle(p, LEGS[i], b.legs, hip, 0.05f * side, out * side);
            int k = i == 0 ? Moves.KNEE_RIGHT : Moves.KNEE_LEFT;
            p[k] += (knee - p[k]) * b.legs;
        }

        // ---- Руки ----
        for (int i = 0; i < 2; i++) {
            float side = i == 0 ? 1 : -1, cc = c * side;
            float up = -cc * (0.42f + 0.62f * run) * a * (1 - 0.4f * b.crouch) - 0.06f * run * a - 0.3f * b.crouch - 0.35f * b.land + 0.02f * breath, out = 0.09f + 0.05f * run * a + 0.35f * b.land + 0.02f * breath, bend = 0.2f + a * (0.2f + 1.2f * run) + 0.55f * b.crouch + 0.5f * b.land;
            float r = b.rise * 0.5f + 0.5f, wave = 0.3f * b.fall * sin(b.age * 0.5f + i * 1.9f);
            // Плече й лікоть трохи спізнюються за кроком, на гальмуванні руки викидає вперед, у повороті - назовні
            bend += 0.22f * a * run * sin(b.phase - 0.7f) * side;
            up += -0.42f * Math.max(0, -b.push) + 0.12f * Math.max(0, b.push) - 0.03f * lean * side;
            out += 0.22f * Math.abs(b.push) * Math.max(0, -b.push) + 0.12f * Math.max(0, b.turn * side) * a + 0.035f * calm;
            up = lerp(b.air, up, lerp(r, -0.35f + wave, (i == 0 ? -0.95f : 0.45f)));
            out = lerp(b.air, out, lerp(r, 1.25f + wave * 0.6f, 0.4f));
            bend = lerp(b.air, bend, lerp(r, 0.6f, 1.0f));
            Moves.angle(p, ARMS[i], b.arms, up, 0.7f * yaw, out * side);
            int k = i == 0 ? Moves.BEND_RIGHT : Moves.BEND_LEFT;
            p[k] += (-bend - p[k]) * b.arms;
        }
        Moves.plant(p, 24, sink * b.legs, b.legs * free * Math.max(b.land, 1 - Math.min(1, a * 2)));
        if (calm > 0.6f) bored(p, b, (calm - 0.6f) * 2.5f);
        if (b.prone > 0.01f) crawl(p, b, c, s, a);
        if (b.tread > 0.01f) tread(p, b);
        if (b.climb > 0.01f) climb(p, b);
        if (b.swim > 0.01f) swim(p, b);
    }

    /** Поки нічого не діється: розминає плечі, дивиться на власну долоню, потягується, човгає ногою. */
    private static void bored(float[] p, Body b, float w) {
        float[] f = fidget(b.age, b.seed);
        if (f == null) return;
        float t = f[1], k = w * Moves.ease(Math.min(1, t * 5)) * Moves.ease(Math.min(1, (1 - t) * 4)), q = sin(t * 18);
        switch ((int) f[0]) {
            case 0 -> { // шия й плечі
                p[Moves.HEAD + 5] += 0.24f * k * sin(t * 12.5f);
                p[Moves.HEAD + 3] += 0.12f * k * cos(t * 12.5f);
                Moves.torso(p, p.clone(), 0.5f * k, -0.1f, 0, 0.1f * sin(t * 12.5f));
                for (int i = 0; i < 2; i++) p[ARMS[i] + 5] += (i == 0 ? 1 : -1) * 0.16f * k * (0.6f + 0.4f * cos(t * 12.5f));
            }
            case 1 -> { // права долоня перед очима, пальці ворушаться
                Moves.torso(p, p.clone(), 0.6f * k, 0.08f, -0.12f, 0);
                Moves.arm(p, Moves.RIGHT_ARM, k, -1.02f + 0.03f * q, -0.42f, 0.1f * sin(t * 9), 1.5f);
                p[Moves.HEAD + 3] += 0.34f * k;
                p[Moves.HEAD + 4] += 0.16f * k;
            }
            case 2 -> { // потягується: руки вгору, спина дугою
                float up = Moves.ease(Math.min(1, t * 3)), back = Moves.ease(clamp((t - 0.55f) * 3, 0, 1));
                Moves.torso(p, p.clone(), k, -0.2f + 0.24f * back, 0, 0.05f * sin(t * 7));
                p[Moves.PELVIS] += 0.16f * k * (1 - back);
                for (int i = 0; i < 2; i++) {
                    float side = i == 0 ? 1 : -1;
                    Moves.angle(p, ARMS[i], k * (1 - back), -2.7f * up, 0, side * (0.5f - 0.95f * up));
                    int e = i == 0 ? Moves.BEND_RIGHT : Moves.BEND_LEFT;
                    p[e] += (-0.85f + 0.5f * up - p[e]) * k * (1 - back);
                }
                p[Moves.HEAD + 3] -= 0.16f * k * (1 - back);
            }
            default -> { // човгає носаком
                float kick = sin(clamp(t * 3.4f - 0.6f, 0, 2) * PI);
                Moves.angle(p, Moves.RIGHT_LEG, k, -0.34f * kick, 0.12f, 0.08f);
                p[Moves.KNEE_RIGHT] += (0.2f + 0.35f * Math.max(0, -kick) - p[Moves.KNEE_RIGHT]) * k;
                p[Moves.HEAD + 3] += 0.3f * k;
                Moves.torso(p, p.clone(), 0.5f * k, 0.12f, 0.06f, 0);
            }
        }
    }

    /** Тримається на воді: руки розгортають її перед собою, ноги крутять невидимі педалі. */
    private static void tread(float[] p, Body b) {
        float k = b.tread, w = b.age * 0.17f;
        Moves.torso(p, p.clone(), k, 0.14f + 0.03f * sin(w), 0.22f * clamp(b.look, -1, 1), 0.04f * sin(w * 0.5f));
        for (int i = 0; i < 2; i++) {
            float side = i == 0 ? 1 : -1, c = sin(w + (i == 0 ? 0 : 0.5f)), q = cos(w + i * PI);
            Moves.angle(p, ARMS[i], k * b.arms, -0.62f - 0.12f * c, side * (0.18f + 0.38f * c), side * (0.86f + 0.16f * cos(w)));
            int e = i == 0 ? Moves.BEND_RIGHT : Moves.BEND_LEFT, n = i == 0 ? Moves.KNEE_RIGHT : Moves.KNEE_LEFT;
            p[e] += (-0.75f + 0.25f * c - p[e]) * k * b.arms;
            Moves.angle(p, LEGS[i], k, -0.42f + 0.42f * q, side * 0.12f, side * 0.14f);
            p[n] += (0.85f + 0.5f * cos(w + i * PI + 1.2f) - p[n]) * k;
        }
    }

    /** Драбина й ліани: права рука з лівою ногою, тоді навпаки; завмер - тримається там, де спинився. */
    private static void climb(float[] p, Body b) {
        float k = b.climb, c = cos(b.reach), s = sin(b.reach);
        Moves.torso(p, p.clone(), k, 0.1f, 0.14f * c, 0.09f * c);
        p[Moves.PELVIS + 2] -= 0.12f * c * k;
        for (int i = 0; i < 2; i++) {
            float side = i == 0 ? 1 : -1, high = 0.5f + 0.5f * c * side, knee = 0.5f - 0.5f * c * side, off = Math.max(0, s * side); // off - кінцівка якраз переноситься вище
            Moves.angle(p, ARMS[i], k * b.arms, -1.75f - 0.95f * high - 0.12f * off, side * 0.08f, -side * 0.17f);
            int e = i == 0 ? Moves.BEND_RIGHT : Moves.BEND_LEFT, n = i == 0 ? Moves.KNEE_RIGHT : Moves.KNEE_LEFT;
            p[e] += (-1.35f + 1.05f * high - 0.35f * off - p[e]) * k * b.arms;
            Moves.angle(p, LEGS[i], k, -0.28f - 0.85f * knee, side * 0.08f, side * 0.1f);
            p[n] += (0.42f + 1.05f * knee + 0.25f * Math.max(0, -s * side) - p[n]) * k;
        }
    }

    /**
     * Плавець лежить грудьми донизу. Спокійно - кролем: тіло перекочується з боку на бік за рукою, що гребе. Швидко - дельфіном:
     * руки витягнуті вперед, а хвиля йде від грудей через поперек аж до стоп.
     */
    private static void swim(float[] p, Body b) {
        float k = b.swim, crawl = 1 - b.fast, w = b.stroke;
        float[] at = p.clone();
        Moves.torso(at, p, 1, 0.1f * crawl + 0.2f * b.fast * sin(w * 1.25f), 0, 0.42f * crawl * sin(w));
        at[Moves.PELVIS] = 0.04f * crawl - 0.34f * b.fast * sin(w * 1.25f - 0.9f);
        at[Moves.PELVIS + 2] = 0.12f * crawl * sin(w - 0.6f);
        at[Moves.HEAD + 5] = p[Moves.HEAD + 5] + 0.12f * crawl * sin(w);
        for (int i = 0; i < 2; i++) {
            float side = i == 0 ? 1 : -1, a = w + i * PI;
            a -= 0.4f * sin(a);
            float turn = a - 2 * PI * (float) Math.floor(a / (2 * PI)), over = Math.max(0, sin(turn)); // 0 - рука витягнута вперед, до PI - гребе, далі - повертається понад водою
            boolean pull = turn < PI;
            float arm = -PI + turn, flex = pull ? 0.25f + 0.75f * over : 0.2f + 1.35f * Math.max(0, -sin(turn)), out = pull ? 0.05f : 0.34f * Math.max(0, -sin(turn));
            arm = lerp(b.fast, arm > 0.35f * PI ? arm - 2 * PI : arm, -PI + 0.1f * sin(w * 1.25f + 0.5f));
            if (b.fast < 0.5f && pull == false) arm = lerp(b.fast * 2, -PI + turn, arm);
            Moves.angle(at, ARMS[i], 1, arm, 0, side * lerp(b.fast, out, -0.1f));
            at[i == 0 ? Moves.BEND_RIGHT : Moves.BEND_LEFT] = -lerp(b.fast, flex, 0.08f);
            float kick = w * 3 + i * PI, whip = w * 1.25f - 1.7f;
            Moves.angle(at, LEGS[i], 1, lerp(b.fast, 0.08f + 0.3f * sin(kick), 0.12f + 0.34f * sin(whip)), 0, side * lerp(b.fast, 0.06f, 0.02f));
            at[i == 0 ? Moves.KNEE_RIGHT : Moves.KNEE_LEFT] = lerp(b.fast, 0.16f + 0.24f * Math.max(0, sin(kick - 1.1f)), 0.12f + 0.55f * Math.max(0, sin(whip - 0.9f)));
        }
        for (int i = 0; i < p.length; i++) {
            boolean arm = i >= Moves.RIGHT_ARM && i < Moves.RIGHT_LEG || i == Moves.BEND_RIGHT || i == Moves.BEND_LEFT;
            p[i] += (at[i] - p[i]) * k * (arm && (i - Moves.RIGHT_ARM) % 6 > 2 | i == Moves.BEND_RIGHT | i == Moves.BEND_LEFT ? b.arms : 1);
        }
    }

    /** Як почувається скакун під вершником; усе від 0 до 1, phase - цикл ніг у радіанах. */
    record Seat(float phase, float trot, float gallop, float air, float rise, float land, float rear, float brake, float lean, float duck, float age) {
    }

    /**
     * У сідлі: коліна обіймають боки, гомілки спадають уздовж них. На рисі тіло підстрибує, на чвалі привстає
     * й подається до гриви, у стрибку летить уперед, на приземленні складається. right, left - наскільки руки вільні.
     */
    static void ride(float[] p, Seat s, float right, float left) {
        float[] base = p.clone();
        float beat = sin(s.phase + 0.4f), post = Math.max(0, sin(2 * s.phase)) * s.trot, up = Math.max(0, s.rise) * s.air, dn = Math.max(0, -s.rise) * s.air, breath = 0.015f * sin(s.age * 0.08f);
        float stand = s.gallop * (0.75f + 0.25f * beat) + 0.55f * post + 0.8f * up + 0.35f * dn;
        float pitch = 0.04f + breath + 0.07f * post + s.gallop * (0.46f + 0.07f * beat) + 0.42f * up + 0.08f * dn + 0.55f * s.land + 0.34f * s.rear - 0.3f * s.brake;
        pitch += (1.3f - pitch) * Math.min(1, s.duck * 1.2f); // під низькою стелею лягає на шию
        Moves.torso(p, base, 1, pitch, 0, 0.1f * s.lean);
        // Голова лишається рівною, хоч як хилиться тіло
        p[Moves.HEAD + 3] -= pitch * 0.25f;
        for (int i = 0; i < 2; i++) {
            float side = i == 0 ? 1 : -1;
            float hip = -1.12f + 0.34f * stand - 0.35f * dn + 0.3f * s.brake - 0.2f * s.land, knee = 1.2f + 0.24f * s.gallop + 0.3f * up - 0.55f * dn - 0.45f * s.brake + 0.45f * s.land - 0.3f * stand;
            // Кінь широкий: стегна розведені й лежать на сідлі, а гомілки звисають обабіч
            Moves.angle(p, LEGS[i], 1, hip, 0.92f * side, 0.24f * side + 0.06f * s.lean);
            p[LEGS[i]] = -3 * side;
            p[i == 0 ? Moves.KNEE_RIGHT : Moves.KNEE_LEFT] = Math.max(0.15f, knee);
        }
        for (int i = 0; i < 2; i++) {
            float side = i == 0 ? 1 : -1, free = i == 0 ? right : left;
            // Руки тримають повід над холкою, на чвалі тягнуться до гриви, на дибках міцно тримаються
            float reach = -0.82f + pitch * 0.35f - 0.3f * s.gallop - 0.12f * beat * s.gallop + 0.05f * post - 0.35f * s.rear + 0.25f * s.brake - 0.3f * up, bend = 0.75f - 0.35f * s.gallop + 0.12f * beat * s.gallop - 0.3f * s.rear + 0.5f * s.brake + 0.3f * s.land;
            Moves.angle(p, ARMS[i], free, reach, -0.34f * side, 0.06f * side);
            int k = i == 0 ? Moves.BEND_RIGHT : Moves.BEND_LEFT;
            p[k] += (-Math.max(0.05f, bend) - p[k]) * free;
        }
        // Привстав у стременах: усе тіло трохи вище
        float lift = -2.1f * stand * Math.max(0, 1 - s.duck * 2) + 1.4f * s.land - s.duck * 16 / 0.9375f;
        for (int part : new int[]{Moves.HEAD, Moves.BODY, Moves.RIGHT_ARM, Moves.LEFT_ARM, Moves.RIGHT_LEG, Moves.LEFT_LEG}) p[part + 1] += lift;
    }

    /** Як пливе над землею тінь без ніг: ahead і side - куди її несе, lift - падає, rise - наскільки вже виросла з калюжі. */
    record Hover(float ahead, float side, float lift, float rise, float age, float seed) {
    }

    /** Груди йдуть уперед, поперек і все нижче тягнеться слідом; руки спізнюються ще більше. Із калюжі першими виринають долоні. */
    static void hover(float[] p, Hover h, float arms) {
        float w = h.age * 0.08f + h.seed, breath = sin(w), born = 1 - Moves.ease(clamp(h.rise, 0, 1)), reach = 1 - Moves.ease(clamp(h.rise * 1.5f - 0.5f, 0, 1));
        float pitch = 0.1f + 0.28f * h.ahead + 0.03f * breath + 0.85f * born, roll = 0.2f * h.side + 0.03f * sin(w * 0.6f);
        Moves.torso(p, p.clone(), 1, pitch, 0.05f * sin(w * 0.43f) + 0.2f * clamp(p[Moves.HEAD + 4], -1, 1), roll);
        p[Moves.PELVIS] = pitch * 0.5f + 0.62f * h.ahead + 0.07f * sin(w - 0.9f);
        p[Moves.PELVIS + 1] = 0.1f * sin(w * 0.43f - 1);
        p[Moves.PELVIS + 2] = roll * 0.4f - 0.3f * h.side;
        p[Moves.HEAD + 3] += 0.45f * born;
        p[Moves.HEAD + 5] += roll * 0.4f;
        for (int i = 0; i < 2; i++) {
            float x = i == 0 ? 1 : -1, sway = sin(w - 0.7f + i * 0.9f), up = lerp(born, (i == 0 ? -0.32f : -0.18f) + 0.95f * h.ahead + 0.07f * sway, -2.75f * reach - 0.3f * (1 - reach));
            Moves.angle(p, ARMS[i], arms, up, -0.12f * x, x * lerp(born, 0.2f + 0.05f * sway + 0.55f * Math.max(0, h.lift) + 0.12f * h.ahead, -0.12f));
            int e = i == 0 ? Moves.BEND_RIGHT : Moves.BEND_LEFT;
            p[e] += (-lerp(born, 0.5f - 0.25f * h.ahead + 0.08f * sway, 0.35f) - p[e]) * arms;
        }
    }

    /** Лотос: стегна розведені, гомілки схрещені, долоні на колінах, спина рівна й дихає. */
    static void lotus(float[] p, float age, float w) {
        float breath = sin(age * 0.07f), pitch = 0.03f - 0.045f * breath;
        Moves.torso(p, p.clone(), w, pitch, 0, 0.012f * sin(age * 0.031f));
        p[Moves.HEAD + 3] += (0.3f - 0.05f * breath - p[Moves.HEAD + 3]) * w;
        p[Moves.HEAD + 4] *= 1 - w;
        for (int i = 0; i < 2; i++) {
            float x = i == 0 ? -1 : 1, low = i == 0 ? 0.02f : 0.2f; // права гомілка лежить поверх лівої
            float[] leg = Moves.limb(new float[]{x * 0.66f, 0.06f, -0.75f}, new float[]{-x * 0.95f, low, -0.26f}, false);
            Moves.angle(p, LEGS[i], w, leg[0], leg[1], leg[2]);
            int n = i == 0 ? Moves.KNEE_RIGHT : Moves.KNEE_LEFT;
            p[n] += (leg[3] - p[n]) * w;
            float[] knee = {p[LEGS[i]] + x * 3.4f, p[LEGS[i] + 1] - 2.1f, p[LEGS[i] + 2] - 4.6f};
            float[] d = {knee[0] - p[ARMS[i]] + x * 1.6f, knee[1] - p[ARMS[i] + 1] - 3.4f, knee[2] - p[ARMS[i] + 2] + 4.4f}, f = {-x * 0.34f, 0.5f, -0.8f};
            float[] arm = Moves.limb(d, f, true);
            Moves.angle(p, ARMS[i], w, arm[0], arm[1], arm[2] - x * 0.02f * breath);
            int e = i == 0 ? Moves.BEND_RIGHT : Moves.BEND_LEFT;
            p[e] += (arm[3] - p[e]) * w;
        }
    }

    /** Робота звичайним предметом чи порожньою рукою: замах іде з плеча, а корпус його підхоплює. u - від 0 до 1, gaze - куди дивиться. */
    static void chop(float[] p, float u, float gaze, boolean right, float w) {
        float k = w * Moves.ease(clamp(u * 9, 0, 1)) * Moves.ease(clamp((1 - u) * 5, 0, 1)), side = right ? 1 : -1;
        float back = Moves.ease(clamp(u / 0.26f, 0, 1)) * (1 - Moves.ease(clamp((u - 0.26f) / 0.26f, 0, 1))), hit = Moves.ease(clamp((u - 0.3f) / 0.24f, 0, 1));
        Moves.torso(p, p.clone(), k, -0.07f * back + (0.16f + 0.14f * Math.max(0, gaze)) * hit, side * (0.34f * back - 0.36f * hit), 0);
        p[Moves.PELVIS + 1] += side * (0.1f - 0.2f * hit) * k;
        int arm = right ? Moves.RIGHT_ARM : Moves.LEFT_ARM, other = right ? Moves.LEFT_ARM : Moves.RIGHT_ARM;
        Moves.arm(p, arm, k, lerp(hit, -1.1f - 1.15f * back, -0.95f + 0.75f * gaze), side * (0.12f * back - 0.34f * hit), 0, lerp(hit, 0.55f + 0.95f * back, 0.12f));
        Moves.angle(p, other, k * 0.6f, -0.35f * back + 0.42f * hit, 0, -side * 0.22f);
        p[right ? Moves.BEND_LEFT : Moves.BEND_RIGHT] += -0.35f * k;
    }

    /** Їсть або п'є: рука біля рота, голова назустріч. */
    static void feed(float[] p, float age, float w, boolean drink, boolean right) {
        float side = right ? 1 : -1, bite = drink ? 0.02f * sin(age * 0.8f) : 0.08f * sin(age * 1.5f);
        Moves.torso(p, p.clone(), 0.7f * w, drink ? -0.08f : 0.08f, side * -0.1f, 0);
        Moves.arm(p, right ? Moves.RIGHT_ARM : Moves.LEFT_ARM, w, -2.05f + bite, -side * 0.34f, 0, 1.5f - bite);
        p[Moves.HEAD + 3] += w * (drink ? -0.3f : 0.1f + bite);
    }

    /** Веслує: phase - обертання кожного весла. */
    static void row(float[] p, float right, float left, float w) {
        float pull = (sin(right) + sin(left)) * 0.5f;
        Moves.torso(p, p.clone(), w, 0.12f - 0.3f * pull, 0, 0);
        for (int i = 0; i < 2; i++) {
            float side = i == 0 ? 1 : -1, a = i == 0 ? right : left;
            Moves.arm(p, ARMS[i], w, -0.95f + 0.16f * cos(a) + 0.3f * sin(a), -side * 0.1f, side * 0.1f, 0.85f + 0.65f * sin(a));
            int n = i == 0 ? Moves.KNEE_RIGHT : Moves.KNEE_LEFT;
            Moves.angle(p, LEGS[i], w, -1.72f + 0.12f * pull, side * 0.3f, 0);
            p[n] += (0.75f - 0.3f * pull - p[n]) * w;
        }
    }

    /** Лежачи: тіло вже покладене на землю, лікті й коліна тягнуть його вперед. */
    private static void crawl(float[] p, Body b, float c, float s, float a) {
        float k = b.prone;
        Moves.torso(p, p.clone(), k, 0, 0.16f * a * c, 0.1f * a * s);
        p[Moves.HEAD + 3] += (-0.95f - p[Moves.HEAD + 3] * -0.3f - p[Moves.HEAD + 3]) * k;
        for (int i = 0; i < 2; i++) {
            float side = i == 0 ? 1 : -1, cc = c * side;
            Moves.angle(p, ARMS[i], k * b.arms, -2.3f + 0.42f * a * cc, 0, side * (0.55f + 0.12f * a * cc));
            int e = i == 0 ? Moves.BEND_RIGHT : Moves.BEND_LEFT, n = i == 0 ? Moves.KNEE_RIGHT : Moves.KNEE_LEFT;
            p[e] += (-1.25f + 0.4f * a * cc - p[e]) * k * b.arms;
            Moves.angle(p, LEGS[i], k, 0.1f - 0.16f * a, 0, side * (0.16f + 0.42f * a * Math.max(0, -cc)));
            p[n] += (0.12f + 1.1f * a * Math.max(0, -cc) - p[n]) * k;
        }
    }

    private static void pivot(float[] p, int part, float k, float x, float y, float z) {
        p[part] += (x - p[part]) * k;
        p[part + 1] += (y - p[part + 1]) * k;
        p[part + 2] += (z - p[part + 2]) * k;
        if (part == Moves.BODY) p[part + 3] *= 1 - k;
    }

    private static final float PI = Moves.PI;

    private static float clamp(float v, float lo, float hi) {
        return Moves.clamp(v, lo, hi);
    }

    private static float lerp(float t, float a, float b) {
        return a + (b - a) * t;
    }

    private static float sin(float a) {
        return (float) Math.sin(a);
    }

    private static float cos(float a) {
        return (float) Math.cos(a);
    }
}
