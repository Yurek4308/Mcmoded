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
        Moves.torso(p, base, 1, pitch, yaw, roll);
        p[Moves.HEAD + 5] += roll * 0.5f;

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
            Moves.angle(p, LEGS[i], b.legs, hip, 0.05f * side, out * side);
            int k = i == 0 ? Moves.KNEE_RIGHT : Moves.KNEE_LEFT;
            p[k] += (knee - p[k]) * b.legs;
        }

        // ---- Руки ----
        for (int i = 0; i < 2; i++) {
            float side = i == 0 ? 1 : -1, cc = c * side;
            float up = -cc * (0.42f + 0.62f * run) * a * (1 - 0.4f * b.crouch) - 0.06f * run * a - 0.3f * b.crouch - 0.35f * b.land + 0.02f * breath, out = 0.09f + 0.05f * run * a + 0.35f * b.land + 0.02f * breath, bend = 0.2f + a * (0.2f + 1.2f * run) + 0.55f * b.crouch + 0.5f * b.land;
            float r = b.rise * 0.5f + 0.5f, wave = 0.3f * b.fall * sin(b.age * 0.5f + i * 1.9f);
            up = lerp(b.air, up, lerp(r, -0.35f + wave, (i == 0 ? -0.95f : 0.45f)));
            out = lerp(b.air, out, lerp(r, 1.25f + wave * 0.6f, 0.4f));
            bend = lerp(b.air, bend, lerp(r, 0.6f, 1.0f));
            Moves.angle(p, ARMS[i], b.arms, up, 0.7f * yaw, out * side);
            int k = i == 0 ? Moves.BEND_RIGHT : Moves.BEND_LEFT;
            p[k] += (-bend - p[k]) * b.arms;
        }
        Moves.plant(p, 24, sink * b.legs, b.legs * free * Math.max(b.land, 1 - Math.min(1, a * 2)));
        if (b.prone > 0.01f) crawl(p, b, c, s, a);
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
            Moves.angle(p, LEGS[i], 1, hip, 0.3f * side, 0.3f * side + 0.06f * s.lean);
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
