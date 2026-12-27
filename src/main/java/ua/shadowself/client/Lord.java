package ua.shadowself.client;

/**
 * Володар розломів. Постать у старому золоті, у грудях якої досі відкритий розлом, а замість ніг стоїть стовп рідини.
 * Перша фаза - воїн із ланцюгом; у другій з його спини виростають дві рідкі руки; у третій шолом розколюється
 * і за плечима розкриваються крила з уламків.
 */
final class Lord extends Biped {
    static final class State extends Biped.State {
        /** Від 1 до 3, між фазами перетікає плавно. */
        float rank = 1;
    }

    static final int COUNT = 23, NODES = 9;
    private final float arms, broken;

    Lord(State s) {
        super(s, Hide.LORD, LordSkin.SLAB, 3 + 0.8f * sin(s.time * 0.05f));
        arms = clamp(s.rank - 1);
        broken = clamp(s.rank - 2);
    }

    static Strands strands() {
        return new Strands(COUNT, NODES, 0.55f, 0.06f, 0.01f);
    }

    /** Плащ, поли й димні пасма з-під шолома. */
    float[][][] rest() {
        float[][][] r = new float[COUNT][NODES][];
        for (int i = 0; i < COUNT; i++) {
            float[] root, way, m;
            float len, drop = 0;
            if (i < 11) { // плащ від плечей до землі й далі шлейфом
                float w = (i - 5) / 5f;
                m = torso(1);
                root = new float[]{6 * w, 1 - 0.6f * w * w, -3.4f + 1.2f * w * w};
                way = new float[]{0.3f * w, -1, -0.42f - 0.7f * run};
                len = 29 + 4 * hash(i, 3, 5);
            } else if (i < 19) {
                float w = (i - 11) / 7f * 2 - 1;
                m = torso(12);
                root = new float[]{3.6f * w, -11, 2.4f - 1.7f * w * w};
                way = new float[]{0.4f * w, -1, 0.2f - 0.4f * run};
                len = 13 + 3 * hash(i, 4, 5);
            } else {
                float side = i % 2 == 0 ? -1 : 1, row = (i - 19) / 2;
                m = head;
                root = new float[]{side * (3 - row), 5 - 2 * row, -3.8f};
                way = new float[]{side * 0.35f, 0.25f + 0.6f * warn, -1};
                len = 13 - 2 * row;
                drop = 0.045f;
            }
            norm(way);
            for (int j = 0; j < NODES; j++) {
                float t = j / (NODES - 1f) * len;
                float[] p = at(m, (root[0] + way[0] * t) * P, (root[1] + way[1] * t) * P, (root[2] + way[2] * t) * P);
                p[1] = Math.max(0.02f, p[1] - drop * t * t * P);
                r[i][j] = p;
            }
        }
        return r;
    }

    void draw(Cast boxes, Ink ink, Drops drops, float[][][] hair) {
        c = boxes;
        this.ink = ink;
        this.drops = drops;
        helm();
        // Груди: розлом усередині обертається й дихає
        float[] heart = turned(torso(3.6f), 0, -3.6f, 0.6f, 0, 0, 0);
        float beat = (float) Math.pow(Math.max(0, sin(time * 0.1f)), 4), wide = 2.3f + 0.3f * beat + 0.8f * warn + 0.4f * broken;
        ball(heart, wide, 0.45f, light[2], light[1], 1);
        for (int k = 0; k < 3; k++) hoop(turned(heart, 0, 0, 1.6f + k * 0.8f, 0.25f * sin(time * 0.05f + k), 0.25f * cos(time * 0.043f + k * 2), 0), 3.1f - 0.35f * k + 0.5f * warn, 0.24f, time * 0.06f * (k % 2 == 0 ? 1 : -1), light[k == 1 ? 2 : 1]);
        soft(LordSkin.CUIRASS, 1, near ? 3 : 1, 0.05f * breath + 0.15f * warn, VEINS | THIN, y -> torso(-y));
        soft(LordSkin.BELLY, 1, near ? 2 : 1, 0, VEINS, y -> torso(-y));
        box(LordSkin.COLLAR, torso(0), 0.1f, VEINS);
        for (int i = 0; i < 2; i++) limb(i);
        if (arms > 0.02f) for (int side = -1; side <= 1; side += 2) reach(side);
        column(12.4f, 9.5f);
        // Золоті обручі довкола стовпа
        for (int k = 0; k < 2; k++) {
            float[] m = turned(torso(13), 0, -15 - 5 * k + 0.5f * sin(time * 0.06f + k), 0, PI / 2 + 0.14f * sin(time * 0.04f + k * 2), 0.14f * cos(time * 0.05f + k), 0);
            hoop(m, 5.4f + 1.5f * k, 0.36f, time * (k == 0 ? 0.03f : -0.022f), steel[2]);
        }
        for (int i = 0; i < 11; i++) strand(hair[i], i < 10 && near ? hair[i + 1] : null, 0.35f, 1, 2.5f, 0.5f, i * 1.9f, near ? 6 : 4, 0.75f);
        for (int i = 11; i < 19; i++) strand(hair[i], null, 0, 1, 2.1f, 0.4f, i * 1.9f, near ? 6 : 4, 0.6f);
        for (int i = 19; i < COUNT; i++) strand(hair[i], null, 0, 1, 1.3f, 0.2f, i * 2.1f, near ? 5 : 3, 0.5f);
        drip();
    }

    private void helm() {
        float gap = 0.12f + 1.5f * broken + 0.5f * warn * broken, tip = 0.16f * broken;
        for (int side = -1; side <= 1; side += 2) {
            float[] half = turned(head, side * gap, 0.4f * broken * sin(time * 0.08f + side), 0, 0, -side * tip, 0);
            box(side < 0 ? LordSkin.HELM_R : LordSkin.HELM_L, half, 0.15f, VEINS);
            // Роги: стовбур із чотирьох колін, від кожного гілка
            float[] a = turned(half, side * 3.4f, 7.2f, -0.8f, -0.35f, -side * 0.95f, 0);
            for (int k = 0; k < 4; k++) {
                float r = 1.35f - 0.24f * k, len = 4.1f - 0.45f * k;
                slab(a, -r, -0.4f, -r, r, len, r, 3 + k);
                if (k > 0) {
                    float[] b = turned(a, 0, len * 0.4f, 0, 0.5f + 0.1f * k, side * 0.9f, 0);
                    plain(b, -0.45f, 0, -0.45f, 0.45f, 3.4f - 0.5f * k, 0.45f, Hide.PLATE + 2);
                }
                a = turned(a, 0, len - 0.2f, 0, 0.12f, side * (0.42f - 0.1f * k), 0);
            }
            plain(a, -0.3f, 0, -0.3f, 0.3f, 2, 0.3f, Hide.PLATE + 3);
        }
        // Під шоломом нічого, крім світла
        ball(turned(head, 0, 4, 0, 0, 0, 0), 2.2f + 0.9f * broken, 1, light[2], light[1], 1);
    }

    private void limb(int i) {
        float side = i == 0 ? -1 : 1;
        for (int k = 0; k < 3; k++) { // наплічники ширяють лускою
            float up = 4 - k * 2.4f + 0.25f * sin(time * 0.06f + k + i) + 0.8f * warn * (3 - k), r = 4.1f - 0.45f * k;
            slab(turned(arm[i], side * (1.4f + 0.5f * k), up, 0, 0, side * (0.26f + 0.2f * k), 0), -r, -0.85f, -r, r, 0.85f, r, 24 + k + i * 3);
        }
        float[] spike = turned(arm[i], side * 3, 5 + 2 * warn, 0, 0, -side * 0.55f, 0);
        plain(spike, -0.7f, 0, -0.7f, 0.7f, 3, 0.7f, Hide.PLATE + 2);
        plain(spike, -0.35f, 3, -0.35f, 0.35f, 5, 0.35f, Hide.PLATE + 3);
        if (lost[i]) {
            stub(arm[i], 2.2f, i);
            return;
        }
        box(LordSkin.UPPER, arm[i], 0, VEINS);
        box(LordSkin.GAUNT, fore[i], 0.1f + 0.15f * warn, VEINS);
        slab(turned(fore[i], side * 3.4f, -5, 0, 0, side * 0.12f, 0), -0.6f, -3.4f, -2.4f, 0.6f, 2.4f, 2.4f, 40 + i);
        claws(fore[i], 3.4f, 1.2f, i);
    }

    /** Рука з рідини за спиною: на долоні кружляє скалка розлому. */
    private float[] palm(int side) {
        float sway = sin(time * 0.06f + side * 1.3f), lift = 6 * warn;
        return at(torso(2), side * (15 + 1.2f * sway) * P * arms, (3 + 1.8f * sin(time * 0.045f + side) + lift) * P * arms, (7 + 5 * warn) * P * arms - 3 * P);
    }

    private void reach(int side) {
        float[] a = at(torso(3), side * 3 * P, -3 * P, -3.4f * P), d = palm(side), b = at(torso(2), side * (11 + 2 * warn) * P * arms, (9 + 2 * sin(time * 0.05f + side)) * P * arms, -8 * P * arms - 3 * P);
        float[][] line = new float[10][];
        for (int j = 0; j < 10; j++) {
            float t = j / 9f, u = 1 - t;
            line[j] = new float[3];
            for (int k = 0; k < 3; k++) line[j][k] = u * u * a[k] + 2 * u * t * b[k] + t * t * d[k];
        }
        strand(line, null, 0, 1, 2.7f * arms, 0.55f, side * 3, near ? 8 : 5, 0.45f);
        for (int f = 0; f < 5; f++) { // пальці
            float w = f * TAU / 5 + time * 0.02f, open = 2.4f + 0.7f * sin(time * 0.09f + f) + 1.4f * warn;
            float[][] q = new float[5][];
            for (int j = 0; j < 5; j++) {
                float t = j / 4f, r = open * sin(t * 2.2f) * P * arms;
                q[j] = new float[]{d[0] + cos(w) * r, d[1] + sin(w) * r * 0.6f + 2.4f * t * P, d[2] + (4.4f * t) * P * arms};
            }
            strand(q, null, 0, 1, 1.1f * arms, 0, f * 2 + side, near ? 5 : 3, 0.4f);
        }
    }

    private void drip() {
        int n = many(9);
        for (int k = 0; k < n; k++) {
            float cycle = time * (0.018f + 0.012f * hash(k, 1, 21)) + hash(k, 2, 21), f = wrap(cycle), fall = Math.max(0, f - 0.4f) * 34, hang = clamp(f / 0.4f);
            int turn = (int) Math.floor(cycle);
            float[] p = k % 3 == 0 && !lost[k % 2] ? at(fore[k % 2], (hash(k, turn, 22) - 0.5f) * 5 * P, -11 * P, (hash(k, turn, 23) - 0.5f) * 5 * P)
                    : at(torso(12), (hash(k, turn, 22) - 0.5f) * 7 * P, -13 * P, (hash(k, turn, 23) - 0.5f) * 4 * P);
            float y = p[1] - fall * fall * 0.0055f;
            if (y > 0.05f) drop(p[0], y, p[2] - pace * fall * 0.6f, 0, fall > 0 ? Math.min(0.12f, 0.02f + 0.012f * fall) : 0.05f * hang, 0, (0.4f + 0.35f * hash(k, turn, 24)) * smooth(hang * 1.5f), k % 3 == 0);
        }
    }

    /** Корона, ланцюги на грудях, скалки в долонях і крила. */
    void lights(Forge.Out o) {
        for (int k = 0; k < 9; k++) {
            float w = k * TAU / 9 + time * (0.014f + 0.08f * warn), up = 12.5f + 0.7f * sin(time * 0.07f + k * 1.3f) + 1.5f * warn, r = 5.4f + 1.4f * broken, tall = 2.6f + 2 * (k % 3 == 0 ? 1 : 0);
            crystal(o, at(head, cos(w) * r * P, up * P, sin(w) * r * P), at(head, cos(w) * (r + 0.8f) * P, (up + tall) * P, sin(w) * (r + 0.8f) * P), 0.7f * P, k % 3 == 0 ? 0.7f : 0.25f);
        }
        o.spot(at(torso(3), 0, -3.6f * P, 2.5f * P), 1.3f + 0.7f * warn, light[1], 0.5f + 0.14f * sin(time * 0.2f) + 0.4f * warn);
        for (int side = -1; side <= 1; side += 2) o.spot(at(head, side * (2.1f + 1.4f * broken) * P, 4.4f * P, 4.3f * P), 0.4f, light[1], 0.6f + 0.4f * warn);
        if (near) for (int i = 0; i < 4; i++) { // ланцюги звисають від плечей до пояса
            float side = i % 2 == 0 ? -1 : 1, low = i < 2 ? 1 : 0.55f, sway = 0.8f * sin(time * 0.05f + i * 1.7f) + 3 * run;
            float[] a = at(torso(0), side * 5.6f * P, 0.4f * P, 3.2f * P), b = i < 2 ? at(torso(12), side * 1.2f * P, -11.5f * P, 3 * P) : at(torso(0), side * 0.8f * P, -1.2f * P, 4.4f * P);
            float[][] path = new float[9][];
            for (int j = 0; j < 9; j++) {
                float t = j / 8f, sag = sin(t * PI) * low;
                path[j] = new float[]{a[0] + (b[0] - a[0]) * t + side * 1.6f * sag * P, a[1] + (b[1] - a[1]) * t - 3.2f * sag * P, a[2] + (b[2] - a[2]) * t + (2.4f * sag - sway * sag) * P};
            }
            Forge.links(o, 3, new Forge.State(time, 1, 0, 0, 0, 0, 0, 0, 0, true, null), path, 0.8f);
        }
        if (arms > 0.3f) for (int side = -1; side <= 1; side += 2) {
            float[] d = palm(side);
            d[2] += 4 * P;
            d[1] += 3 * P;
            float w = time * 0.07f * side;
            crystal(o, new float[]{d[0] - 2.2f * sin(w) * P, d[1] - 2.6f * P, d[2] - 2.2f * cos(w) * P}, new float[]{d[0] + 2.2f * sin(w) * P, d[1] + 2.6f * P, d[2] + 2.2f * cos(w) * P}, 1.3f * P * arms, 0.7f);
            o.spot(d, 1.1f * arms, light[1], 0.6f + 0.4f * warn);
        }
        if (broken > 0.03f) for (int side = -1; side <= 1; side += 2) for (int k = 0; k < 7; k++) { // крила: віяло довгих уламків, що не торкаються спини
            float open = broken * (1 + 0.1f * sin(time * 0.06f - k * 0.5f) + 0.15f * warn), a = (0.15f + 0.3f * k) * open, from = 8 + k * 0.6f, len = (21 - 1.9f * k) * broken, hover = 0.7f * sin(time * 0.08f + k * 1.1f);
            float[] m = turned(torso(2), side * 1.5f, -1 + hover, -5.5f - 0.5f * k, -0.25f, -side * a, 0);
            crystal(o, at(m, side * 2 * P, from * P, 0), at(m, side * 3.4f * P, (from + len) * P, -2.5f * P), 1.25f * P * broken, k % 2 == 0 ? 0.6f : 0.25f);
        }
    }
}
