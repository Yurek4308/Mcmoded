package ua.shadowself.client;

/** Лис-поводир: сутінкова шерсть із жаринами, бліді груди й хвіст, що світить тому, хто йде слідом. Чиста математика. */
final class Fox extends Brush {
    static final class Skin extends Hide {
        private static final Sheet SHEET = new Sheet();
        static final Box BODY = SHEET.box(-3, -3, -5.5f, 6, 6, 11), HEAD = SHEET.box(-4, -2.5f, -1, 8, 6, 6), NOSE = SHEET.box(-2, -2.5f, 5, 4, 2, 3), RUFF = SHEET.box(-3.5f, -3.5f, 3, 7, 6, 3);
        static final Box[] EAR = {SHEET.box(-1.5f, 0, -0.5f, 3, 3, 1), SHEET.box(-1.5f, 0, -0.5f, 3, 3, 1)};
        static final Box LEG = SHEET.box(-1, -6, -1, 2, 6, 2), TAIL = SHEET.box(-2, -2.5f, -13, 4, 5, 13), SLAB = SHEET.box(-2, -2, -2, 4, 4, 4);

        Skin() {
            this(FOX);
        }

        /** Та сама звірина в чужих кольорах: іграшка чи скакун каруселі. */
        Skin(int kind) {
            super(kind);
            sparks = true;
            grain(SLAB);
            paint(NOSE, (f, u, v, x, y, z) -> f == BACK ? 0 : f == TOP ? v == 0 && (u == 1 || u == 2) ? 0 : 4 : f == FRONT ? v == 0 && (u == 1 || u == 2) ? 0 : PLATE + 3 : v == 0 ? 4 : PLATE + 3);
            for (int s = 0; s < 2; s++) paint(EAR[s], (f, u, v, x, y, z) -> (f == FRONT || f == BACK) && v == 0 && u != 1 ? -1 : f < TOP && v == 0 ? -1 : f == FRONT && u == 1 && v > 0 ? GLOW : v < 2 ? 0 : 3);
            paint(LEG, (f, u, v, x, y, z) -> v > 2 ? 0 : v > 1 ? 1 : 3);
            flow(0);
        }

        private int fur(int f, float x, float y, float z, float mid, float high, int seed) {
            float up = f == TOP ? 1 : f == BOTTOM ? -1 : (y - mid) / high;
            return up < -0.7f ? PLATE + 2 : liquid(f, x, y, z, up * 0.8f + 0.5f, 0.6f, 0.2f, seed);
        }

        @Override
        void flow(float time) {
            this.time = time;
            paint(BODY, (f, u, v, x, y, z) -> f == FRONT ? 2 : fur(f, x, y, z, 0, 3, 1));
            paint(RUFF, (f, u, v, x, y, z) -> f == BACK ? 2 : f == FRONT || f == BOTTOM ? PLATE + (hash(u, v, 3) > 0.55f ? 3 : 2) : y < -0.5f ? PLATE + 2 : 3);
            paint(HEAD, (f, u, v, x, y, z) -> {
                if (f == FRONT) {
                    boolean eye = v == 3 && (u == 1 || u == 6);
                    return eye ? GLOW + 2 : v == 3 && (u == 0 || u == 7) ? 0 : v >= 4 ? PLATE + 3 : v == 3 && (u == 2 || u == 5) ? 4 : 4 - (v == 0 ? 1 : 0) - (hash(u, v, 9) > 0.7f ? 1 : 0);
                }
                if (f < TOP && v >= 4 && z > 1) return PLATE + 2;
                return f == BACK ? 2 : f == BOTTOM ? PLATE + 2 : fur(f, x, y, z, 0.5f, 3, 2);
            });
            paint(TAIL, (f, u, v, x, y, z) -> { // кінець хвоста світиться, жарина за жариною
                float t = -z / 13, hot = t + 0.16f * sin(x * 1.7f + y + time * 0.12f) + (hash(u, v, f) - 0.5f) * 0.18f;
                if (hot > 0.86f) return GLOW + 2;
                if (hot > 0.7f) return GLOW + 1;
                if (hot > 0.6f) return GLOW;
                return fur(f, x, y, z, 0, 3, 4);
            });
        }
    }

    float step, stride, run, yaw, pitch, sit, wag;
    /** Скрадається; веде задом; у стрибку: угору 1, униз -1; носом у траві; обтрушується; спить; потягується; чухається; нюшить; крен. */
    float stalk, wiggle, dive, nose, shake, sleep, stretch, scratch, sniff, bank;
    int seed;

    Fox(float time) {
        super(Hide.FUR[Hide.FOX], Hide.LIGHT[Hide.FOX], Hide.STEEL[Hide.FOX], Skin.SLAB);
        this.time = time;
    }

    void draw(Cast cast, Drops drip) {
        c = cast;
        drops = drip;
        float breath = sin(time * 0.1f + seed), bound = run * sin(step), lift = run * 1.1f * Math.abs(cos(step)) + 0.2f * stride * Math.abs(sin(step));
        float rest = smooth(sleep), up = 1 - rest, shiver = shake * sin(time * 1.5f), low = 3.1f * stalk + 2.6f * stretch + 5.7f * rest;
        // Кінцеві пози складаються: присів, витягнувся, пірнув носом
        float tilt = 0.24f * bound * (1 - Math.abs(dive)) - 0.78f * sit * up + 0.5f * stretch + 0.62f * nose - 0.95f * dive + 0.05f * stalk;
        float[] root = place(0, (8.8f + lift * up - 1.6f * sit * up - low + 1.8f * nose + 1.2f * stretch) * P, (-1.4f * sit * up - 1.6f * stretch) * P, tilt, bank + 0.3f * shiver + 0.32f * scratch, 0.22f * wiggle * sin(time * 1.1f));
        box(Skin.BODY, root, 0.08f * breath, VEINS);
        box(Skin.RUFF, mul(root, place(0, 0, 0, 0.35f * sit * up, 0.25f * shiver, 0)), 0, 0);
        float dip = 0.95f * sniff + 0.55f * nose, curl = 1.15f * rest;
        float[] head = mul(root, place(curl * 2.6f * P, (1.4f + 1.6f * sit * up - 1.4f * stalk - 2.6f * sniff - 1.6f * rest) * P, (5.4f + 0.4f * sit * up + 0.8f * sniff - 0.6f * rest) * P,
                0.78f * sit * up - 0.24f * bound * (1 - Math.abs(dive)) + pitch * up + 0.03f * breath + dip + 0.3f * rest - 0.42f * stretch + 0.6f * dive - 0.05f * stalk + 0.1f * sniff * sin(time * 1.3f),
                0.16f * (float) Math.pow(Math.max(0, sin(time * 0.024f + seed)), 6) * up + 0.5f * shiver - 0.35f * scratch + 0.45f * rest, yaw * up + curl + 0.35f * sniff * sin(time * 0.16f)));
        box(Skin.HEAD, head, 0, VEINS);
        box(Skin.NOSE, head, 0, 0);
        for (int i = 0; i < 2; i++) {
            float side = i == 0 ? 1 : -1, flick = (float) Math.pow(Math.max(0, sin(time * 0.11f + seed + i * 3)), 18);
            box(Skin.EAR[i], mul(head, place(side * 2.5f * P, 3.4f * P, 0.4f * P, -0.12f - 0.5f * run + 0.4f * flick + 0.3f * stalk - 0.5f * rest - 0.4f * nose, side * (-0.12f - 0.25f * rest) + 0.4f * shiver, side * 0.1f)), 0, VEINS);
        }
        for (int i = 0; i < 4; i++) {
            boolean front = i < 2;
            float side = i % 2 == 0 ? 1 : -1, gait = step + (front == (i % 2 == 0) ? 0 : PI), gallop = step + (front ? 0.3f * side : PI + 0.3f * side), swing = 0.8f * stride * sin(gait) * (1 - run) + 1.15f * run * sin(gallop);
            swing *= up * (1 - Math.abs(dive)) * (1 - 0.35f * stalk);
            // Ноги відлічуються від землі, хоч би як нахилилось тіло
            float leg = -swing - tilt + sit * up * (front ? 0 : -1.58f) + (front ? -1.25f * stretch : 0.12f * stretch) + rest * (front ? -1.45f : 1.35f);
            if (dive != 0) leg += front ? -0.9f * Math.max(0, dive) - 0.35f * Math.max(0, -dive) : 0.95f * Math.max(0, dive) + 1.25f * Math.max(0, -dive);
            if (nose > 0) leg += front ? 0.35f * nose : 0;
            float splay = side * (0.16f * stalk + 0.1f * wiggle), high = (stalk * 1.6f + 1.1f * stretch * (front ? 1 : 0)) * P;
            if (!front && side > 0 && scratch > 0.01f) { // задня лапа так і мигтить за вухом
                leg += scratch * (-1.35f + 0.42f * sin(time * 1.7f));
                splay += 0.45f * scratch;
            }
            box(Skin.LEG, mul(root, place(side * 1.9f * P, -2.9f * P + high, (front ? 4.2f : -4.2f) * P, leg, splay, 0)), 0, 0);
        }
        // Хвіст: м'який, іде за рухом; кінець здіймається, щоб світити
        float w = (wag + 0.22f * sin(time * 0.09f + seed)) * up + 1.5f * rest + 0.5f * wiggle * sin(time * 1.1f + 1) + 0.6f * shiver, high0 = 0.35f + 0.55f * sit * up - 0.5f * run - 0.55f * stalk + 1.05f * stretch - 0.35f * rest + 0.5f * nose - 0.5f * dive;
        soft(Skin.TAIL, 2, 4, 0, VEINS, z -> {
            float t = -z / 13;
            return mul(root, mul(place(0, 1.4f * P, -5.2f * P, high0, 0, w * 0.5f), place(1.6f * P * w * t * t * 2, (-1.2f + 5.5f * t * t * (1 - 0.5f * run)) * P * t, 0, -0.5f * t * (1 - run), 0, w * t)));
        });
        float[] tip = mul(root, place(0, 1.4f * P, -5.2f * P, high0, 0, w * 0.5f));
        for (int i = 0; i < 6; i++) { // жарини злітають із хвоста
            float t = (time * (0.018f + 0.006f * hash(i, 3, 1)) + hash(i, 1, seed)) % 1;
            float[] p = at(tip, (hash(i, 5, 2) - 0.5f) * 4 * P, (3 + 3 * hash(i, 6, 2)) * P, (-11 - 3 * hash(i, 7, 2)) * P);
            drop(p[0], p[1] + 0.7f * t, p[2], 0, -0.1f, 0, 0.7f * (1 - t) * (0.5f + hash(i, 9, 4)), true);
        }
    }
}
