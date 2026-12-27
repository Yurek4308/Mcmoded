package ua.shadowself.client;

/**
 * Та, що запалила перше світло. Порцелянова постать у сукні з живого золота, волосся тече вгору, за головою - коло полум'я.
 * Перед спалахом розплющує очі. Коли втихне, коло меншає до свічки.
 */
final class First extends Biped {
    static final class State extends Biped.State {
        float rank = 1;
        /** Як яскраво вона світить: 0 - сидить і спить, 1 - бій. */
        float blaze = 1;
    }

    static final int COUNT = 21, NODES = 9;
    private final float blaze, wild;

    First(State s) {
        super(s, Hide.FIRST, FirstSkin.SLAB, 5 + 1.1f * sin(s.time * 0.05f));
        blaze = s.blaze;
        wild = clamp(s.rank - 1) * 0.5f;
    }

    static Strands strands() {
        return new Strands(COUNT, NODES, 0.5f, 0.05f, 0.012f);
    }

    /** Волосся, що підіймається, мов полум'я, і стрічки сукні. */
    float[][][] rest() {
        float[][][] r = new float[COUNT][NODES][];
        for (int i = 0; i < COUNT; i++) {
            float[] root, way, m;
            float len, lift;
            if (i < 13) {
                float w = (i - 6) / 6f;
                m = head;
                root = new float[]{4 * w, 7.6f - 3.4f * Math.abs(w), -2.4f + 0.8f * Math.abs(w)};
                way = new float[]{0.75f * w, 0.5f + 0.5f * blaze - 0.4f * Math.abs(w), -0.85f};
                len = (9 + 5 * hash(i, 3, 5)) * (0.75f + 0.4f * blaze);
                lift = 0.055f * blaze - 0.05f * (1 - blaze);
            } else {
                float w = (i - 17) / 4f;
                m = torso(10);
                root = new float[]{3 * w, -10, -2.3f + 1.2f * w * w};
                way = new float[]{0.55f * w, -0.75f, -0.75f - 0.6f * run};
                len = 19 + 4 * hash(i, 4, 5);
                lift = 0.01f;
            }
            norm(way);
            for (int j = 0; j < NODES; j++) {
                float t = j / (NODES - 1f) * len;
                float[] p = at(m, (root[0] + way[0] * t) * P, (root[1] + way[1] * t) * P, (root[2] + way[2] * t) * P);
                p[1] = Math.max(0.03f, p[1] + lift * t * t * P);
                r[i][j] = p;
            }
        }
        return r;
    }

    void draw(Cast boxes, Ink ink, Drops drops, float[][][] hair) {
        c = boxes;
        this.ink = ink;
        this.drops = drops;
        box(FirstSkin.FACE, head, 0, VEINS);
        box(FirstSkin.HAIR, head, 0.45f, VEINS | THIN);
        soft(FirstSkin.BUST, 1, near ? 3 : 1, 0.05f * breath, VEINS, y -> torso(-y));
        soft(FirstSkin.WAIST, 1, near ? 2 : 1, 0, VEINS, y -> torso(-y));
        box(FirstSkin.COLLAR, torso(0), 0.1f, 0);
        soft(FirstSkin.HIP, 1, 2, 0.05f, VEINS, this::gown);
        soft(FirstSkin.SKIRT, 1, near ? 3 : 1, 0.1f, VEINS, this::gown);
        soft(FirstSkin.FOLD, 1, near ? 2 : 1, 0.1f, VEINS, this::gown);
        soft(FirstSkin.HEM, 1, near ? 3 : 1, 0.15f, VEINS | THIN, this::gown);
        for (int i = 0; i < 2; i++) {
            float side = i == 0 ? -1 : 1;
            box(FirstSkin.ARM, arm[i], 0, VEINS);
            box(FirstSkin.FORE, fore[i], 0, VEINS);
            box(FirstSkin.SLEEVE, turned(fore[i], 0, 0, 0, 0.04f * sin(time * 0.09f + i), side * 0.05f, 0), 0.1f, VEINS | THIN);
        }
        for (int i = 0; i < 13; i++) strand(hair[i], i < 12 && near ? hair[i + 1] : null, 0.3f, 1, 1.5f, 0.25f, i * 1.7f, near ? 6 : 4, -0.45f);
        for (int i = 13; i < COUNT; i++) strand(hair[i], null, 0, 1, 0.95f, 0.2f, i * 1.9f, near ? 5 : 3, -0.3f);
        // Світло скапує з неї вгору
        int n = many(12);
        for (int k = 0; k < n; k++) {
            float cycle = time * (0.012f + 0.01f * hash(k, 1, 21)) + hash(k, 2, 21), t = wrap(cycle);
            int turn = (int) Math.floor(cycle);
            float w = hash(k, turn, 22) * TAU, r = (4 + 5 * hash(k, turn, 23)) * P;
            drop(cos(w) * r, 0.3f + 2.6f * t, sin(w) * r, 0, -0.02f - 0.08f * t, 0, (0.3f + 0.45f * hash(k, turn, 24)) * sin(t * PI) * big(), true);
        }
    }

    /** Сукня гойдається й відстає від руху. */
    private float[] gown(float y) {
        float t = clamp((-y - 10) / 15f), sway = 1.4f * t * sin(time * 0.06f - t * 2), back = (6 * run + 0.6f * sin(time * 0.045f)) * t * t;
        return turned(torso(10), sway, 0, -back, 0.1f * t * run, 0.03f * sin(time * 0.06f - t * 2), 0);
    }

    void lights(Forge.Out o) {
        float hot = blaze * (1 + 0.6f * warn), r = (8.2f + 2.4f * warn + 1.2f * wild) * P * (0.35f + 0.65f * blaze);
        float[] mid = {0, 4.6f * P, -4.4f * P};
        // Коло за головою: полум'яні пелюстки, кожна живе окремо
        int n = 16;
        float[] last = null;
        for (int i = 0; i <= n; i++) {
            float w = i * TAU / n + time * (0.012f + 0.05f * warn), flick = 0.75f + 0.25f * sin(time * 0.31f + i * 2.4f);
            float[] p = at(head, mid[0] + cos(w) * r, mid[1] + sin(w) * r, mid[2]);
            if (last != null) o.beam(last, p, (0.9f + 0.6f * warn) * P, light[1], 0.75f * hot);
            last = p;
            if (i == n) break;
            float tall = (3.2f + 3.6f * flick + 5 * warn + (i % 4 == 0 ? 3 : 0)) * P * blaze;
            float[] q = at(head, mid[0] + cos(w) * (r + tall), mid[1] + sin(w) * (r + tall), mid[2] - 1.5f * P);
            o.beam(p, q, (1.7f + warn) * P, i % 2 == 0 ? light[1] : light[0], 0.85f * hot);
            o.spot(p, (2.2f + 1.4f * warn) * P, light[2], 0.7f * hot);
        }
        o.spot(at(head, 0, 4 * P, 0), 1.5f + 2.6f * warn, light[1], (0.34f + 0.4f * warn) * (0.4f + 0.6f * blaze));
        // Між долонями - те саме перше світло
        float[] a = at(fore[0], 0, -11 * P, 1.5f * P), b = at(fore[1], 0, -11 * P, 1.5f * P), g = {(a[0] + b[0]) / 2, (a[1] + b[1]) / 2, (a[2] + b[2]) / 2};
        float big = 0.34f + 0.05f * sin(time * 0.5f) + 1.5f * warn;
        o.spot(g, big * 2.6f, light[0], 0.5f);
        o.spot(g, big * 1.3f, light[1], 0.8f);
        o.spot(g, big * 0.6f, light[2], 1);
        if (warn > 0.05f) for (int i = 0; i < 10; i++) { // світло збігається до долонь
            float w = i * 2.399f + time * 0.05f, d = (2.6f - 1.8f * warn) * (0.5f + 0.5f * wrap(-time * 0.045f + i * 0.31f)), h = sin(i * 1.7f);
            float[] p = {g[0] + cos(w) * d, g[1] + h * d * 0.6f, g[2] + sin(w) * d};
            o.beam(p, mix(p, g, 0.35f), 0.07f, light[1], 0.7f * warn);
        }
    }
}
