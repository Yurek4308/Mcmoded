package ua.shadowself.client;

/**
 * Гонча Безодні на каркасі ванільного вовка: сухі боки з ребрами світла, грива з рваних пасм, довга морда. Чиста математика.
 */
final class Hound extends Brush {
    static final class Skin extends Hide {
        private static final Sheet SHEET = new Sheet();
        static final Box CHEST = SHEET.box(-3.5f, -3.5f, -1, 7, 7, 7), WAIST = SHEET.box(-2.5f, -2.5f, -8, 5, 5, 8), MANE = SHEET.box(-4.5f, -4, -1, 9, 9, 6);
        static final Box HEAD = SHEET.box(-3, -2.5f, -2, 6, 5, 5), SNOUT = SHEET.box(-1.5f, -1.5f, 3, 3, 2, 5), JAW = SHEET.box(-1.25f, -1, 0, 2.5f, 1, 5);
        static final Box[] EAR = {SHEET.box(-1, 0, -0.5f, 2, 3, 1), SHEET.box(-1, 0, -0.5f, 2, 3, 1)};
        static final Box THIGH = SHEET.box(-1.25f, -6, -1.75f, 2.5f, 7, 3.5f), SHIN = SHEET.box(-0.9f, -5.5f, -0.9f, 1.8f, 6, 1.8f), PAW = SHEET.box(-1.2f, -6.5f, -1, 2.4f, 1.4f, 3);
        static final Box TAIL = SHEET.box(-1.25f, -1.25f, -11, 2.5f, 2.5f, 11), SLAB = SHEET.box(-2, -2, -2, 4, 4, 4), LID = SHEET.box(-2.2f, -2.1f, 2.7f, 4.4f, 2.1f, 0.45f);

        Skin() {
            this(HOUND);
        }

        /** Та сама звірина в чужих кольорах: іграшка чи скакун каруселі. */
        Skin(int kind) {
            super(kind);
            sparks = true;
            tame = kind == PAL;
            grain(SLAB);
            paint(LID, (f, u, v, x, y, z) -> v == 1 && f == FRONT ? u == 1 || u == 2 ? 3 : 0 : 2);
            paint(PAW, (f, u, v, x, y, z) -> kind == PAL ? f == FRONT ? 4 : 3 : f == FRONT ? u % 2 == 0 ? PLATE + 2 : 0 : 1);
            paint(JAW, (f, u, v, x, y, z) -> f == TOP ? GLOW : f == FRONT ? 1 : f < TOP && v == 0 ? 1 : 2);
            for (int s = 0; s < 2; s++) paint(EAR[s], (f, u, v, x, y, z) -> (f == FRONT || f == BACK) && v == 0 && u == (f == FRONT ? 0 : 1) ? -1 : f == FRONT && v > 0 ? GLOW : v == 0 ? 0 : 2);
            flow(0);
        }

        /** Приручена: замість вишкіру - світла морда й круглі очі. */
        private final boolean tame;

        private int ribs(int f, int u, int v, float x, float y, float z, int seed) {
            // Крізь боки проступають ребра: світло дихає від грудей до хвоста
            if (tame) return f == TOP ? hash(u, v, seed) > 0.6f ? 3 : 2 : y < -2.2f ? 4 : liquid(f, x, y, z, (y + 2) / 6, 0.1f, 0.045f, seed);
            float bow = z + 0.28f * Math.abs(y), wave = sin(z * 0.5f - time * 0.07f);
            if (f < TOP && y < 1.6f && y > -2.6f && Math.floorMod(Math.round(bow * 2), 5) == 0) return wave > 0.3f ? GLOW + 1 : wave > -0.5f ? GLOW : 3;
            if (f == TOP) return hash(u, v, seed) > 0.72f ? 3 : 1;
            return liquid(f, x, y, z, (y + 2) / 6, -0.6f, 0.12f, seed);
        }

        @Override
        void flow(float time) {
            this.time = time;
            paint(CHEST, (f, u, v, x, y, z) -> f == BOTTOM && tame || f == FRONT && tame && u > 1 && u < 5 ? 4 + (hash(u, v, 31) > 0.7f ? 1 : 0) : f >= FRONT ? 1 : ribs(f, u, v, x, y, z, 3));
            paint(WAIST, (f, u, v, x, y, z) -> f >= FRONT ? 1 : ribs(f, u, v, x, y, z, 5));
            paint(MANE, (f, u, v, x, y, z) -> { // рвані пасма: ззаду зубцями, спереду гладко
                if (f == FRONT || f == BACK) return f == BACK ? -1 : 1 + (hash(u, v, 8) > 0.6f ? 1 : 0);
                float back = (5 - z) / 6, tooth = 0.62f + 0.38f * hash(f < TOP ? v : u, f, 21);
                if (back > tooth) return -1;
                return back > tooth - 0.17f ? tame ? 4 : GLOW + (sin(time * 0.1f + u + v) > 0.4f ? 1 : 0) : hash(u / 2, v, f + 3) > 0.62f ? tame ? 3 : 4 : 2;
            });
            paint(HEAD, (f, u, v, x, y, z) -> {
                if (tame) {
                    if (f == FRONT) return (u == 1 || u == 4) && (v == 1 || v == 2) ? v == 1 ? GLOW + 2 : GLOW + 1 : v == 0 && (u == 1 || u == 4) ? 4 : v >= 3 ? 4 : 2;
                    if (f < TOP) return z > 1.6f && y < 0 ? 4 : y > 1.6f ? 3 : liquid(f, x, y, z, (y + 2) / 5, 0.2f, 0.06f, 9);
                    return f == TOP ? u == 2 || u == 3 ? 4 : 3 : 4;
                }
                if (f == FRONT) return v == 1 && (u == 0 || u == 5) ? GLOW + 2 : v == 1 && (u == 1 || u == 4) ? GLOW + 1 : v == 0 ? 2 : 1;
                if (f < TOP && v == 1 && z > 1.8f) return GLOW + 2;
                if (f < TOP && v == 1 && z > 0.6f) return GLOW;
                return f == TOP ? u == 2 || u == 3 ? 4 : 2 : liquid(f, x, y, z, (y + 2) / 5, 0, 0.1f, 9);
            });
            if (tame) paint(SNOUT, (f, u, v, x, y, z) -> f == FRONT ? v == 0 ? 0 : 5 : f == BOTTOM ? 4 : f == TOP ? z > 7 ? 0 : 3 : v == 0 ? 3 : 5);
            else paint(SNOUT, (f, u, v, x, y, z) -> f == FRONT ? v == 0 ? 0 : PLATE + 3 : f == BOTTOM ? u % 2 == 0 ? PLATE + 3 : 0 : f < TOP && v == 1 ? u % 2 == 0 ? PLATE + 3 : 0 : f == TOP && (u == 1) ? 3 : 2);
            paint(THIGH, (f, u, v, x, y, z) -> f == TOP ? 2 : liquid(f, x, y, z, (y + 6) / 9, 0.1f, tame ? 0.05f : 0.14f, 13));
            paint(SHIN, (f, u, v, x, y, z) -> v > 3 ? tame ? 1 : 0 : v == 2 && f == BACK && !tame ? GLOW : tame ? 2 : 1);
            paint(TAIL, (f, u, v, x, y, z) -> {
                float t = -z / 11;
                if (t > 0.55f && hash(u, v, f + (int) (time * 0.06f)) < (t - 0.5f) * 1.3f) return -1;
                return t > 0.8f ? GLOW + 1 : t > 0.68f ? GLOW : hash(u, v, f) > 0.7f ? 3 : 1;
            });
        }
    }

    /** Кроки й біг; голова; припала до землі; виє; вишкірена; нюшить; у стрибку: угору 1, униз -1; мотає головою; ковзає; крен; тремтить перед стрибком; тікає. */
    float step, stride, run, yaw, pitch, low, howl, snarl, sniff, air, tug, skid, bank, coil, cower;
    /** Прирученій: сидить; лежить; догори черевом; кличе бавитись; махає хвостом; чухає за вухом чи гребе; їсть; мала (1) чи доросла (0); стара з гривою; дрімає. */
    float sit, lie, roll, bow, wag, dig, eat, young, old, nap;
    /** Де голова, щелепи й шия: туди лягають палиця й шарф. */
    float[] headAt, neckAt;
    int seed;
    private final int kind;

    Hound(float time) {
        this(time, Hide.HOUND);
    }

    Hound(float time, int kind) {
        super(Hide.FUR[kind], Hide.LIGHT[kind], Hide.STEEL[kind], Skin.SLAB);
        this.time = time;
        this.kind = kind;
    }

    private static float[] size(float x, float y, float z) {
        return new float[]{x, 0, 0, 0, 0, y, 0, 0, 0, 0, z, 0};
    }

    void draw(Cast cast, Drops drip) {
        c = cast;
        drops = drip;
        float flat = 1 - Math.abs(air), breath = sin(time * 0.16f + seed), leap = run * sin(step) * flat, bend = run * cos(step) * flat, lift = run * 1.3f * Math.abs(cos(step)) * flat + 0.25f * stride * Math.abs(sin(step));
        float shiver = coil * 0.35f * sin(time * 2.6f), leg = 1 - 0.24f * young, still = Math.max(Math.max(sit, lie), roll), sink = (3.6f * Math.min(1.3f, low) + 2.2f * skid + 2.4f * sit + 7.7f * lie + 2.6f * bow) * (0.35f + 0.65f * leg) - 0.6f * dig * Math.abs(sin(time * 0.9f));
        float tilt = 0.2f * leap - 0.62f * air - 0.16f * coil + 0.34f * skid - 0.12f * howl + 0.1f * low + 0.28f * tug - 0.62f * sit + 0.44f * bow + 0.2f * dig + 0.03f * lie * breath;
        float high = 11.4f * leg + lift - sink;
        float[] root = place(shiver * P, (high + (4.4f - high) * roll + (roll > 0 ? 2.6f * sin(roll * PI) : 0)) * P, -1.6f * coil * P, tilt, bank + 0.12f * tug * sin(time * 0.9f) + roll * (PI * 0.94f + 0.16f * sin(time * 0.35f)), 0.12f * tug * sin(time * 1.1f));
        // Хребет гнеться на бігу: груди й крижі - окремо
        float[] chest = mul(root, place(0, 0, 0, 0.14f * bend, 0, 0)), hips = mul(root, place(0, 0, 0.5f * P, -0.3f * bend - 0.14f * coil + 0.2f * air, 0, 0));
        box(Skin.CHEST, chest, 0.1f * breath, VEINS);
        box(Skin.WAIST, hips, 0, VEINS);
        float hackles = Math.max(snarl, 0.6f * low);
        float ruff = 1 - clamp((young - 0.15f) / 0.5f) + 0.16f * old;
        if (ruff > 0.1f) box(Skin.MANE, mul(mul(chest, place(0, 0.3f * P, 1.2f * P, -0.12f * hackles, 0, 0)), size(0.78f + 0.22f * ruff, 0.78f + 0.22f * ruff, 0.5f + 0.5f * ruff)), 0.35f * hackles, VEINS | THIN);
        neckAt = mul(chest, place(0, 0.6f * P, 5.3f * P, 0.28f, 0, 0));
        // Шия окремої коробки не має: голова просто висунута вперед, як у вовка
        float down = 0.75f * sniff + 0.22f * low - 0.95f * howl + 0.4f * cower - 0.25f * tug + 0.95f * eat + 0.35f * dig + 0.16f * lie - 0.2f * bow + 0.25f * nap, up = 2.6f * howl - 2.4f * Math.min(1.2f, low) - 4 * sniff - 2 * cower - 3.6f * eat - 2.4f * dig - 1.9f * lie * (0.45f + 0.55f * nap) + 0.6f * young;
        float[] head = mul(chest, place(0, (2.2f + up) * P, (7.6f + 1.2f * low - 1.3f * howl + 0.7f * sniff - 1.1f * young) * P, down - tilt * 0.8f - 0.14f * bend + pitch + 0.03f * breath, 0.1f * sin(time * 0.05f + seed) * (1 - snarl) + 0.5f * tug * sin(time * 0.9f), yaw + 0.55f * tug * sin(time * 0.9f + 0.4f) + 0.3f * sniff * sin(time * 0.17f)));
        headAt = head;
        float big = 1 + 0.36f * young;
        head = mul(head, size(big, big, big));
        box(Skin.HEAD, head, 0, VEINS);
        float lid = kind == Hide.PAL ? Math.max(nap, (time + seed * 7) % 113 < 5 ? 1 : 0) : 0; // спить чи просто кліпнула
        if (lid > 0.08f) box(Skin.LID, mul(mul(head, place(0, 1.6f * P, 0, 0, 0, 0)), size(1, lid, 1)), 0, 0);
        float[] nose = size(1, 1, 1 - 0.52f * young);
        nose[11] = 1.5f * young * P;
        box(Skin.SNOUT, mul(mul(head, place(0, 0, 0, -0.16f * snarl, 0, 0)), nose), 0, 0);
        float gape = Math.max(0.62f * snarl * (0.8f + 0.2f * sin(time * 0.8f)), Math.max(0.34f * howl, 0.1f + 0.05f * breath));
        gape = gape * (1 - 0.8f * tug) * (1 - nap) + 0.3f * eat * Math.abs(sin(time * 0.7f)) + 0.22f * wag * (1 - eat) * (0.7f + 0.3f * sin(time * 0.6f));
        box(Skin.JAW, mul(mul(head, place(0, -1.4f * P, 2.6f * P, gape, 0, 0)), size(1, 1, 1 - 0.52f * young)), 0, 0);
        for (int i = 0; i < 2; i++) {
            float side = i == 0 ? 1 : -1, back = Math.max(Math.max(run, hackles), cower);
            float flop = young * (i == 0 ? 0.35f : 1.25f) * (1 - 0.6f * hackles), ear = 1 + 0.35f * young;
            back = Math.max(back, 0.45f * wag + 0.3f * nap);
            box(Skin.EAR[i], mul(mul(head, place(side * 2 * P, 2.2f * P, -0.6f * P, -0.2f - 0.95f * back + 0.2f * howl + 0.35f * flop, side * (-0.18f - 0.75f * flop), side * 0.2f)), size(ear, ear, 1)), 0, VEINS);
        }
        for (int i = 0; i < 4; i++) {
            boolean front = i < 2;
            float side = i % 2 == 0 ? 1 : -1, gait = step + (front == (i % 2 == 0) ? 0 : PI), gallop = step + (front ? 0.45f * side : PI * 0.9f + 0.4f * side);
            float swing = (0.65f * stride * sin(gait) * (1 - run) + 1.1f * run * sin(gallop)) * flat, fold = Math.max(0, 0.8f * stride * cos(gait) * (1 - run) + 1.35f * run * cos(gallop)) * flat;
            // Припала: лікті в боки, коліна зігнуті
            float bent = Math.min(1.3f, low), stay = -tilt;
            float hip = stay - swing, knee = fold;
            if (front) {
                hip += 0.75f * bent - 1.05f * Math.max(0, air) - 0.2f * Math.max(0, -air) - 0.75f * skid - 0.35f * tug;
                knee += -0.02f + 1.25f * bent * 0.9f + 0.5f * Math.max(0, air) - 0.1f * skid;
                hip -= 0.55f * bent;
            } else {
                hip += -0.55f * bent + 0.95f * Math.max(0, air) + 1.05f * Math.max(0, -air) * -0.6f - 0.35f * skid - 0.18f;
                knee += 0.32f + 1.05f * bent - 0.3f * Math.max(0, air) + 0.35f * skid;
            }
            // Сидить: задні складені, передні стовпчиком; лежить: передні простягнуті
            float over = 1 - still;
            if (still > 0 || bow > 0 || dig > 0) {
                hip = hip * over + stay * still;
                knee *= over;
                if (front) {
                    hip += -1.48f * lie - 0.95f * bow;
                    knee += 0.05f * lie - 0.1f * bow;
                    if (dig > 0) {
                        float claw = sin(time * 1.1f + (side > 0 ? 0 : PI));
                        hip += dig * (-0.75f + 0.65f * claw);
                        knee += dig * 0.5f * Math.max(0, claw);
                    }
                } else {
                    hip += -1.22f * sit - 1.32f * lie;
                    knee += 2.25f * sit + 2.6f * lie;
                }
                if (roll > 0) { // лапи в повітрі, перебирають
                    hip += roll * ((front ? -0.75f : 0.35f) + 0.35f * sin(time * 0.5f + i * 1.7f));
                    knee += roll * (1.25f + 0.4f * sin(time * 0.45f + i * 2.3f));
                }
            }
            float[] at = mul(front ? chest : hips, place(side * (front ? 2.6f : 1.9f) * P, (front ? -1.8f : -0.9f) * P, (front ? 3.6f : -6.4f) * P, hip, side * (0.12f * bent + 0.1f * skid + 0.16f * lie + 0.3f * roll), 0));
            float thick = 1 + 0.12f * young;
            box(Skin.THIGH, mul(at, size(thick, leg, thick)), 0, VEINS);
            float[] shin = mul(at, place(0, -5 * leg * P, (front ? 0 : -0.3f) * P, knee, 0, 0));
            box(Skin.SHIN, mul(shin, size(thick, leg, thick)), 0, 0);
            box(Skin.PAW, mul(mul(shin, place(0, 1.1f * leg * P, 0.1f * P, still > 0 && front ? 0 : 0, 0, 0)), size(1 + 0.22f * young, leg, 1 + 0.12f * young)), 0, 0);
        }
        float tail = kind == Hide.PAL ? 0.8f : 1; // у домашньої хвіст коротший, зате не вгаває
        float w = 0.3f * sin(time * 0.12f + seed) * (1 - snarl) * (1 - wag) + 0.2f * sin(step) * stride + 0.75f * wag * sin(time * (0.75f + 0.25f * young)), lash = -0.75f * wag * (1 - lie) * (1 - sit) - 0.55f * bow - 0.35f * sit + 0.95f * cower + 0.5f * low - 0.35f * snarl - 0.3f * run - 0.4f * howl;
        soft(Skin.TAIL, 2, 5, 0, VEINS | THIN, z -> {
            float t = -z / 11;
            return mul(mul(hips, place(1.6f * P * w * t * t * 3, (1.4f - 5.5f * t * t * (0.25f + lash)) * P, (-7.4f - 0.4f * t) * P, -0.45f - lash * (0.5f + 0.6f * t) - 0.1f * bend, 0, w * t)), size(tail, tail, tail * (1 - 0.38f * young)));
        });
        for (int i = 0; i < 7; i++) { // з гриви й хвоста зриваються краплі
            float t = (time * (0.02f + 0.008f * hash(i, 3, 1)) + hash(i, 1, seed)) % 1;
            float[] p = at(chest, (hash(i, 5, seed) - 0.5f) * 8 * P, (3 + 2 * hash(i, 6, 2)) * P, (-3 - 8 * hash(i, 7, seed)) * P);
            if (i > 2 && (young > 0.4f || nap > 0.5f)) break;
            drop(p[0], p[1] + 0.8f * t, p[2] - 0.3f * run * t, 0, -0.12f, 0, 0.85f * (1 - t) * (0.5f + hash(i, 9, 4)), i % 3 == 0);
        }
    }
}
