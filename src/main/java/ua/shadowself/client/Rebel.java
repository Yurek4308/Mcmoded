package ua.shadowself.client;

/**
 * Те, що проростає крізь бунтівну тінь. Спершу вона схожа на тебе, лише в тріщинах; у другій фазі зі спини вириваються
 * ще дві руки й обличчя розтягує вишкір; у третій ноги стають стовпом рідини, а довкола голови кружляє корона.
 */
final class Rebel extends Biped {
    static final class State extends Biped.State {
        /** Фаза від 1 до 3, між ними - плавно. */
        float rank = 1;
        boolean clone;
    }

    static final int NODES = 8, CAPE = 9, CREST = 6;
    private final State s;
    /** Наскільки вже виросло те, що дає друга фаза й третя. */
    private final float second, third;

    Rebel(State s) {
        super(s, Hide.REBEL, RebelSkin.SLAB, 0);
        this.s = s;
        second = smooth(s.rank - 1);
        third = smooth(s.rank - 2);
    }

    static Strands strands() {
        return new Strands(CAPE + CREST, NODES, 0.55f, 0.07f, 0.011f);
    }

    float[][][] rest() {
        float[][][] r = new float[CAPE + CREST][NODES][];
        for (int i = 0; i < r.length; i++) {
            float[] root, way, m;
            float len, drop = 0;
            if (i < CAPE) { // рваний плащ від плечей
                float w = (i - (CAPE - 1) / 2f) / (CAPE / 2f);
                m = torso(1);
                root = new float[]{3.9f * w, 0.3f - 0.4f * w * w, -2.1f + 0.5f * w * w};
                way = new float[]{0.22f * w, -1, -0.3f - 0.9f * run};
                len = s.clone ? 9 : 15 + 5 * hash(i, 1, 9) + 2 * second;
            } else { // чуб і роги, що здіймаються з фазою
                float w = (i - CAPE - (CREST - 1) / 2f) / (CREST / 2f);
                m = head;
                root = new float[]{3.4f * w, 7.7f, 0.4f - 2 * Math.abs(w)};
                way = new float[]{0.7f * w, 0.55f + 0.5f * second, -1 + 0.55f * second};
                len = (s.clone ? 3 : 5) + 4.5f * second * (1 - 0.4f * Math.abs(w));
                drop = 0.05f * (1 - 0.8f * second);
            }
            norm(way);
            for (int j = 0; j < NODES; j++) {
                float t = j / (NODES - 1f) * len;
                r[i][j] = at(m, (root[0] + way[0] * t) * P, (root[1] + way[1] * t) * P, (root[2] + way[2] * t) * P);
                r[i][j][1] = Math.max(0.03f, r[i][j][1] - drop * t * t * P);
            }
        }
        return r;
    }

    void draw(Cast boxes, Ink ink, Drops drops, float[][][] hair) {
        c = boxes;
        this.ink = ink;
        this.drops = drops;
        float grow = 0.14f;
        box(RebelSkin.HEAD, head, grow, VEINS | THIN);
        soft(RebelSkin.BODY, 1, near ? 6 : 2, grow, VEINS | THIN, y -> torso(-y));
        for (int i = 0; i < 2; i++) {
            if (!lost[i]) {
                split(RebelSkin.ARM, arm[i], fore[i], -4, grow);
                claws(fore[i], (i == 0 ? 1.8f : 3) + 2.2f * second, 0.85f, i);
            }
            if (!lost[2 + i] && third < 0.5f) split(RebelSkin.LEG, leg[i], shin[i], -6, grow);
        }
        if (third > 0.05f) column(11, 4.2f * third);
        for (int i = 0; i < hair.length; i++) strand(hair[i], i < CAPE - 1 && near ? hair[i + 1] : null, i < CAPE ? 0.35f : 0, 1, i < CAPE ? 1.55f : 0.95f + 0.35f * second, i < CAPE ? 0.45f : 0, i * 1.9f, near ? 6 : 4, 0.6f);
        if (!s.clone && second > 0.05f) for (int side = -1; side <= 1; side += 2) limb(side, 0, second);
        if (!s.clone && third > 0.05f) for (int side = -1; side <= 1; side += 2) limb(side, 1, third);
        drip();
    }

    private void split(Hide.Box b, float[] up, float[] low, float at, float grow) {
        for (int f = 0; f < 6; f++) {
            if (f != Hide.BOTTOM) side(b, f, b.x0, at, b.z0, b.x1, b.y1, b.z1, up, up, 1, grow, VEINS | THIN);
            if (f != Hide.TOP) side(b, f, b.x0, b.y0, b.z0, b.x1, at, b.z1, low, low, 1, grow, VEINS | THIN);
        }
    }

    /** Рука, що вирвалась зі спини: лікоть високо над плечем, долоня шукає ворога. */
    private void limb(int side, int pair, float grown) {
        float w = time * (0.075f + 0.02f * pair) + side * 1.3f + pair * 2.1f, hunt = warn + 0.6f * run;
        float[] m = torso(2 + 3.5f * pair);
        float[][] key = {{side * 1.6f, -2 - 3.5f * pair, -1.8f}, {side * 5.5f, 1.5f - 4 * pair, -5.5f}, {side * (9.5f + 1.2f * sin(w)), 6.5f - 7 * pair + 1.4f * cos(w), -5 + sin(w * 0.7f)},
                {side * (10.5f + 1.5f * sin(w + 1) - 4 * hunt), 3 - 6 * pair + 2 * sin(w), 1.5f + 5 * hunt}, {side * (8.5f + 2 * sin(w + 2) - 5 * hunt), -1.5f - 5 * pair + 2.4f * sin(w + 0.6f), 6 + 6.5f * hunt}};
        float[][] line = new float[key.length][];
        for (int j = 0; j < key.length; j++) line[j] = at(m, mix(key[0][0], key[j][0], grown) * P, mix(key[0][1], key[j][1], grown) * P, mix(key[0][2], key[j][2], grown) * P);
        // Товста біля спини, у лікті вузька, до долоні знову повніє
        float[][] p = near ? spline(line, 4) : line, f = frames(p);
        int sides = near ? 7 : 4, last = -1;
        for (int j = 0; j < p.length; j++) {
            float t = j / (p.length - 1f), r = grown * (1.75f - 1.1f * sin(Math.min(1, t * 1.5f) * PI * 0.5f) + 0.75f * smooth((t - 0.75f) / 0.25f)) * (1 + 0.1f * sin(t * 11 - time * 0.22f + side)), flow = (float) Math.pow(Math.max(0, sin(t * 8 - time * 0.18f + pair)), 5);
            last = ring(f[j], 0, r, r, 0, sides, last, fur[0], fur[2], light[1], 0.7f * flow, t * 4 + time * 0.02f, 0.1f);
        }
        float[] palm = f[f.length - 1];
        for (int k = 0; k < 4; k++) {
            float a = (k - 1.5f) * 0.42f, open = 0.5f + 0.25f * sin(w * 1.3f + k) - 0.25f * hunt, reach = (k == 0 ? 3.6f : 5 - 0.5f * Math.abs(k - 2)) * grown;
            float[][] claw = new float[4][];
            for (int j = 0; j < 4; j++) {
                float t = j / 3f;
                claw[j] = at(palm, sin(a) * reach * t * P, (-reach * t * cos(a) * (1 - 0.15f * t)) * P, (open * reach * t * (1 - 0.8f * t)) * P);
            }
            strand(claw, null, 0, 1, 0.95f * grown, 0, k * 3 + side, near ? 5 : 3, 0.35f);
        }
    }

    private void drip() {
        int n = many(Math.round(3 + 4 * second + 3 * third));
        for (int k = 0; k < n; k++) {
            float cycle = time * (0.02f + 0.014f * hash(k, 1, 21)) + hash(k, 2, 21), f = wrap(cycle), fall = Math.max(0, f - 0.4f) * 34, hang = clamp(f / 0.4f);
            int turn = (int) Math.floor(cycle);
            float[] p = k % 2 == 0 && !lost[1] ? at(fore[1], 0, -11 * P, 0) : at(torso(9), (hash(k, turn, 22) - 0.5f) * 7 * P, -12 * P, (hash(k, turn, 23) - 0.5f) * 3 * P);
            float y = p[1] - fall * fall * 0.0055f;
            if (y > 0.05f) drop(p[0], y, p[2] - pace * fall * 0.6f, 0, fall > 0 ? Math.min(0.12f, 0.02f + 0.012f * fall) : 0.05f * hang, 0, (0.4f + 0.35f * hash(k, turn, 24)) * smooth(hang * 1.5f), k % 3 != 0);
        }
    }

    void lights(Forge.Out o) {
        for (int side = -1; side <= 1; side += 2) {
            float[] eye = at(head, side * 2.1f * P, 3.5f * P, 4.4f * P);
            o.spot(eye, 0.26f + 0.08f * second, light[0], 0.5f + 0.3f * second);
            if (run > 0.2f) o.beam(eye, at(head, side * 2.6f * P, 4 * P, (4 - 9 * run) * P), 0.05f, light[1], 0.6f * run);
        }
        if (s.clone) return;
        if (second > 0.05f) o.spot(at(torso(4), 0, -5 * P, 2.6f * P), 0.8f * second + 0.3f * third, light[0], 0.35f + 0.12f * sin(time * 0.17f));
        int n = many(Math.round(5 * second + 7 * third));
        for (int k = 0; k < n; k++) { // осколки шкури, що відійшли від тіла й плавають поруч
            float w = k * 2.4f + time * (0.015f + 0.01f * hash(k, 1, 8)), r = 7 + 3.5f * hash(k, 2, 8), y = 8 + 18 * hash(k, 3, 8) + sin(time * 0.06f + k), size = 0.8f + 1.1f * hash(k, 4, 8);
            float[] d = {sin(time * 0.03f + k), cos(time * 0.023f + k * 2), sin(time * 0.027f + k * 3)};
            norm(d);
            crystal(o, new float[]{(cos(w) * r - d[0] * size) * P, (y - d[1] * size) * P, (sin(w) * r - d[2] * size) * P}, new float[]{(cos(w) * r + d[0] * size) * P, (y + d[1] * size) * P, (sin(w) * r + d[2] * size) * P}, 0.45f * size * P, k % 4 == 0 ? 0.6f : 0.12f);
        }
        if (third < 0.05f) return;
        for (int k = 0; k < 8; k++) { // корона зі скалок
            float w = k * TAU / 8 + time * 0.03f, up = 10.4f + 0.5f * sin(time * 0.09f + k * 1.7f), r = 4.8f, tall = (2.6f + 1.8f * (k % 2)) * third;
            crystal(o, at(head, cos(w) * r * P, up * P, sin(w) * r * P), at(head, cos(w) * (r + 1) * P, (up + tall) * P, sin(w) * (r + 1) * P), 0.7f * P * third, k % 2 == 0 ? 0.6f : 0.2f);
        }
    }
}
