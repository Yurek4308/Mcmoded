package ua.shadowself.client;

/**
 * Тіла чужих тіней із розлому. Кістки ті самі, що й у гравця, тож усі рухи працюють, а плоть у кожного своя:
 * переслідувач - сухий хижак, громило - ходяча брила, лучник - порожня мантія, вартовий - кістяк із осереддям.
 */
final class Shade extends Biped {
    static final int STALKER = 0, BRUTE = 1, ARCHER = 2, GUARDIAN = 3;
    static final class State extends Biped.State {
        int kind;
    }

    private final State s;

    Shade(State s) {
        super(s, Hide.RIFT, ShadeSkin.SLAB, s.kind == ARCHER ? 2.6f + 0.9f * sin(s.time * 0.08f) : 0); // лучник ширяє
        this.s = s;
    }

    // ---- Те, що має власну вагу ----

    static final int NODES = 8;

    static Strands strands(int kind) {
        return switch (kind) {
            case STALKER -> new Strands(12, NODES, 0.6f, 0.1f, 0.009f);
            case BRUTE -> new Strands(7, NODES, 0.6f, 0.16f, 0.006f);
            case ARCHER -> new Strands(20, NODES, 0.5f, 0.05f, 0.014f);
            default -> new Strands(15, NODES, 0.55f, 0.07f, 0.01f);
        };
    }

    /** Пасма у спокої: де ростуть і куди звисають. */
    float[][][] rest() {
        int n = s.kind == STALKER ? 12 : s.kind == BRUTE ? 7 : s.kind == ARCHER ? 20 : 15;
        float[][][] r = new float[n][NODES][];
        for (int i = 0; i < n; i++) {
            float[] root, way; // звідки й куди, у пікселях; drop - наскільки тягне донизу
            float len, drop;
            float[] m;
            if (s.kind == STALKER) {
                if (i < 6) { // «вуха» й патли черепа, прищулені назад; у замаху стають дибки
                    float side = i % 2 == 0 ? -1 : 1, row = i / 2;
                    m = head;
                    root = new float[]{side * (2.6f - 0.7f * row), 5.6f - 0.3f * row, -1 - 1.2f * row};
                    way = new float[]{side * (0.45f - 0.1f * row), 0.35f + 0.9f * warn, -1};
                    len = 9 - row;
                    drop = 0.05f - 0.04f * warn;
                } else if (i < 11) { // гребінь на хребті
                    float down = 0.5f + (i - 6) * 2.6f;
                    m = torso(down);
                    root = new float[]{0, -down, -2.3f};
                    way = new float[]{0.12f * sin(i * 2), 0.5f + 0.7f * warn, -1};
                    len = 6.5f - 0.6f * (i - 6);
                    drop = 0.04f;
                } else {
                    m = torso(12);
                    root = new float[]{0, -11, -1};
                    way = new float[]{0.3f * sin(time * 0.07f), 0.1f + 0.3f * run, -1};
                    len = 17;
                    drop = 0.035f * (1 - 0.8f * run);
                }
            } else if (s.kind == BRUTE) { // з плечей і спини стирчать товсті язики
                float w = (i - 3) * 0.55f;
                m = torso(2);
                root = new float[]{4.6f * sin(w), 0.6f - 0.3f * Math.abs(i - 3), -3.6f * cos(w)};
                way = new float[]{0.8f * sin(w), 0.9f + 0.4f * warn, -0.75f * cos(w)};
                len = 6 + 2.2f * hash(i, 1, 5);
                drop = 0.05f;
            } else if (s.kind == ARCHER) {
                if (i < 11) { // замість ніг - подоли мантії
                    float w = i * TAU / 11;
                    m = torso(9);
                    root = new float[]{2.9f * sin(w), -9, 1.6f * cos(w)};
                    way = new float[]{0.42f * sin(w), -1, 0.3f * cos(w) - 0.55f * run};
                    len = 12.5f + 3.5f * hash(i, 2, 5);
                    drop = 0;
                } else if (i > 12) { // накидка на плечах
                    float w = (i - 16) * 0.72f + PI;
                    m = torso(1);
                    root = new float[]{4.4f * sin(w), 0.4f, 1.9f * cos(w)};
                    way = new float[]{0.55f * sin(w), -1, 0.4f * cos(w) - 0.3f * run};
                    len = 7.5f + 2.5f * hash(i, 5, 5);
                    drop = 0;
                } else { // кінчик каптура
                    float side = i == 11 ? 0 : 0.5f;
                    m = head;
                    root = new float[]{side, 6.5f, -3.6f};
                    way = new float[]{side * 0.3f, 0.35f, -1};
                    len = 8 - 2 * side;
                    drop = 0.075f;
                }
            } else if (i < 9) { // плащ вартового: від плечей до землі
                float w = (i - 4) / 4f;
                m = torso(1);
                root = new float[]{4.8f * w, 0.4f - 0.5f * w * w, -2.8f + 0.9f * w * w};
                way = new float[]{0.18f * w, -1, -0.32f - 0.75f * run};
                len = 20 + 2.5f * hash(i, 3, 5);
                drop = 0;
            } else { // поли спереду
                float w = (i - 9) / 5f * 2 - 1;
                m = torso(11);
                root = new float[]{4 * w, -10, 2.2f - 1.6f * w * w};
                way = new float[]{0.28f * w, -1, 0.14f - 0.4f * run};
                len = 11 + 2 * hash(i, 4, 5);
                drop = 0;
            }
            norm(way);
            for (int j = 0; j < NODES; j++) {
                float t = j / (NODES - 1f) * len;
                float[] p = at(m, (root[0] + way[0] * t) * P, (root[1] + way[1] * t) * P, (root[2] + way[2] * t) * P);
                p[1] = Math.max(0.03f, p[1] - drop * t * t * P);
                r[i][j] = p;
            }
        }
        return r;
    }

    // ---- Малювання ----

    void draw(Cast boxes, Ink ink, Drops drops, float[][][] hair) {
        c = boxes;
        this.ink = ink;
        this.drops = drops;
        switch (s.kind) {
            case STALKER -> stalker(hair);
            case BRUTE -> brute(hair);
            case ARCHER -> archer(hair);
            default -> guardian(hair);
        }
        drip();
    }

    private void stalker(float[][][] hair) {
        box(ShadeSkin.SKULL, head, 0, VEINS);
        box(ShadeSkin.SNOUT, head, 0, VEINS);
        box(ShadeSkin.JAW, turned(head, 0, 0.8f, 0.5f, 0.1f + 0.05f * breath + 0.5f * warn, 0, 0), 0, VEINS | THIN);
        soft(ShadeSkin.LEAN, 1, near ? 3 : 1, 0, VEINS, y -> torso(-y));
        soft(ShadeSkin.WAIST, 1, near ? 3 : 1, 0, VEINS, y -> torso(-y));
        for (int i = 0; i < 2; i++) {
            if (lost[i]) stub(arm[i], 1.5f, i);
            else {
                box(ShadeSkin.THIN_ARM, arm[i], 0, VEINS);
                box(ShadeSkin.THIN_FORE, fore[i], 0, VEINS);
                claws(fore[i], i == 0 ? 3.5f : 6.5f + 2.5f * warn, 1.1f, i);
            }
            if (lost[2 + i]) stub(leg[i], 1.7f, 2 + i);
            else {
                box(ShadeSkin.THIN_LEG, leg[i], 0, VEINS | THIN);
                foot(i, 1.5f, 0.85f, 1.9f);
            }
        }
        for (int i = 0; i < hair.length; i++) {
            boolean tail = i == 11;
            strand(hair[i], null, 0, 1, tail ? 1.5f : i < 6 ? 1.15f : 1.05f, tail ? 0.35f : 0, i * 2.1f, near ? 6 : 4, tail ? 0.6f : 0.5f);
        }
    }

    private void brute(float[][][] hair) {
        soft(ShadeSkin.ROCK, 1, near ? 3 : 1, 0.15f * breath + 0.2f * warn, VEINS, y -> torso(-y));
        soft(ShadeSkin.BELLY, 1, near ? 2 : 1, 0, VEINS, y -> torso(-y));
        // Голова втоплена між плечима й дивиться з-під брил
        float[] h = turned(head, 0, -1.6f, 3.4f, 0, 0, 0);
        box(ShadeSkin.STUMP, h, 0, VEINS);
        for (int side = -1; side <= 1; side += 2) { // ікла знизу
            plain(turned(h, side * 1.9f, 0.4f, 3.1f, 0.25f, -side * 0.2f, 0), -0.55f, 0, -0.55f, 0.55f, 2.2f, 0.55f, Hide.PLATE + 2);
        }
        for (int i = 0; i < 2; i++) {
            float side = i == 0 ? -1 : 1, hover = 0.25f * sin(time * 0.07f + i * 2) + 0.9f * warn;
            if (lost[i]) stub(arm[i], 2.4f, i);
            else {
                box(ShadeSkin.HEAVY_ARM, arm[i], 0, VEINS);
                // Наплічник - окрема брила, що ширяє над рукою
                box(ShadeSkin.BOULDER, turned(arm[i], side * 1.1f, 1.4f + hover, 0, 0.03f * breath, side * (0.2f + 0.05f * warn), 0), 0, VEINS);
                for (int k = 0; k < 3; k++) plain(turned(arm[i], side * (2.6f + 0.5f * k), 3.6f + hover * 1.2f, (k - 1) * 2.4f, 0.25f * (1 - k), side * 0.45f, 0), -0.75f, 0, -0.75f, 0.75f, 2.6f - 0.6f * Math.abs(k - 1), 0.75f, Hide.PLATE + 1 + (k == 1 ? 1 : 0));
                // Кулак: рідина тримає купи каменю, і в замаху вони розходяться
                box(ShadeSkin.CLUB, fore[i], 0.12f + 0.5f * warn + 0.06f * breath, VEINS);
                for (int k = 0; k < 3; k++) slab(turned(fore[i], (k - 1) * 2.4f, -10.6f - 0.7f * warn, 3.4f + 0.6f * warn, 0.5f, 0, 0), -0.95f, -1.2f, -0.8f, 0.95f, 1, 1.4f, 8 + k); // кісточки
                slab(turned(fore[i], side * (4.4f + 0.8f * warn), -6.6f, 0, 0, side * 0.08f, 0), -0.7f, -2.7f, -2.8f, 0.7f, 2.7f, 2.8f, 12 + i);
            }
            if (lost[2 + i]) stub(leg[i], 2.6f, 2 + i);
            else {
                box(ShadeSkin.HEAVY_LEG, leg[i], 0, VEINS);
            }
        }
        for (int i = 0; i < hair.length; i++) strand(hair[i], null, 0, 1, 1.5f, 0.3f, i * 1.7f, near ? 7 : 4, 0.45f);
        // Осереддя в розколині на грудях
        float[] m = turned(torso(3), 0, -2.6f, 4.1f, 0, 0, 0);
        ball(m, 1.7f + 0.25f * sin(time * 0.24f) + 1.1f * warn, 0.55f, light[2], light[1], 0.95f);
    }

    private void archer(float[][][] hair) {
        box(ShadeSkin.HOOD, head, 0, VEINS | THIN);
        plain(head, -4.1f, 0.3f, -4.1f, 4.1f, 8.2f, 2.9f, Hide.COAT); // усередині порожньо й чорно
        // Єдине око плаває в каптурі й звужується, коли він цілиться
        float[] eye = turned(head, 0.35f * sin(time * 0.06f), 4 + 0.25f * breath, 3.1f, 0, 0, 0);
        ball(eye, 1.65f - 0.5f * warn, 0.5f, light[2], light[1], 1);
        hoop(eye, 2.5f + 0.7f * sin(time * 0.1f) - 0.7f * warn, 0.22f, time * 0.05f, light[1]);
        soft(ShadeSkin.SLIM, 1, near ? 4 : 1, 0, VEINS, y -> torso(-y));
        box(ShadeSkin.MANTLE, torso(1), 0.1f, VEINS | THIN);
        for (int i = 0; i < 2; i++) {
            if (lost[i]) {
                stub(arm[i], 1.4f, i);
                continue;
            }
            box(ShadeSkin.THIN_ARM, arm[i], -0.15f, VEINS);
            box(ShadeSkin.THIN_FORE, fore[i], -0.15f, VEINS);
            sleeve(fore[i], i);
        }
        for (int i = 0; i < hair.length; i++) strand(hair[i], i < 10 ? hair[i + 1] : null, i < 10 && near ? 0.12f : 0, 1, i < 11 ? 1.75f : 1.6f, 0.25f, i * 1.3f, near ? 6 : 4, 0.55f);
        // Там, де були б ноги, під ним лише крапле
    }

    /** Рукав, що звисає з передпліччя. */
    private void sleeve(float[] m, int i) {
        if (!near) return;
        for (int k = 0; k < 2; k++) {
            float[][] line = new float[5][];
            for (int j = 0; j < 5; j++) {
                float t = j / 4f;
                line[j] = at(m, (k - 0.5f) * 1.6f * P, (-4.5f - 0.6f * t) * P, (-1.2f - 4.6f * t) * P);
                line[j][1] -= 2.6f * t * t * P;
            }
            strand(line, null, 0, 1, 1.2f, 0.2f, i * 3 + k, 5, 0.6f);
        }
    }

    private void guardian(float[][][] hair) {
        box(ShadeSkin.MASK, head, 0, VEINS);
        for (int side = -1; side <= 1; side += 2) { // роги назад і вгору
            float[] a = turned(head, side * 3.6f, 6.2f, -0.6f, -0.55f, -side * 0.75f, 0);
            slab(a, -1.2f, -0.4f, -1.2f, 1.2f, 3.2f, 1.2f, 3);
            a = turned(a, 0, 3, 0, 0.35f, side * 0.45f, 0);
            slab(a, -0.95f, 0, -0.95f, 0.95f, 3.4f, 0.95f, 4);
            a = turned(a, 0, 3.2f, 0, 0.45f, side * 0.4f, 0);
            plain(a, -0.6f, 0, -0.6f, 0.6f, 3, 0.6f, Hide.PLATE + 2);
            plain(a, -0.32f, 3, -0.32f, 0.32f, 4.6f, 0.32f, Hide.PLATE + 3);
        }
        float beat = (float) Math.pow(Math.max(0, sin(time * 0.12f)), 4);
        soft(ShadeSkin.HEART, 1, near ? 3 : 1, 0.25f * beat + 0.5f * warn, VEINS, y -> torso(-y));
        soft(ShadeSkin.RIBS, 1, near ? 3 : 1, 0.1f + 0.35f * warn, VEINS | THIN, y -> torso(-y));
        for (int k = 0; k < 2; k++) slab(torso(10 + k * 1.6f), -1.1f, -11.2f - k * 1.8f, -1.2f, 1.1f, -9.8f - k * 1.8f, 1.2f, 20 + k); // хребет під ребрами
        for (int i = 0; i < 2; i++) {
            float side = i == 0 ? -1 : 1;
            if (lost[i]) {
                stub(arm[i], 1.6f, i);
                continue;
            }
            for (int k = 0; k < 3; k++) { // наплічники лускою
                float up = 2.6f - k * 1.9f + 0.2f * sin(time * 0.06f + k + i) + 0.6f * warn * (3 - k);
                slab(turned(arm[i], side * (1.1f + 0.35f * k), up, 0, 0, side * (0.3f + 0.18f * k), 0), -2.9f + 0.2f * k, -0.7f, -3 + 0.25f * k, 2.9f - 0.2f * k, 0.7f, 3 - 0.25f * k, 24 + k + i * 3);
            }
            Hide.Box b = ShadeSkin.BONE_ARM;
            for (int f = 0; f < 6; f++) {
                if (f != Hide.BOTTOM) side(b, f, b.x0, -4.5f, b.z0, b.x1, b.y1, b.z1, arm[i], arm[i], 1, 0, VEINS);
                if (f != Hide.TOP) side(b, f, b.x0, b.y0, b.z0, b.x1, -4.5f, b.z1, fore[i], fore[i], 1, 0, VEINS);
            }
            claws(fore[i], 2.6f, 0.8f, i);
        }
        column(11, 5.4f);
        for (int i = 0; i < 9; i++) strand(hair[i], i < 8 && near ? hair[i + 1] : null, 0.35f, 1, 1.9f, 0.5f, i * 1.9f, near ? 6 : 4, 0.72f);
        for (int i = 9; i < hair.length; i++) strand(hair[i], null, 0, 1, 1.7f, 0.4f, i * 1.9f, near ? 6 : 4, 0.6f);
    }

    // ---- Спільні частини ----

    /** З усіх потроху капає. */
    private void drip() {
        int n = many(s.kind == BRUTE ? 7 : 5);
        for (int k = 0; k < n; k++) {
            float cycle = time * (0.02f + 0.014f * hash(k, 1, 21)) + hash(k, 2, 21), f = wrap(cycle), fall = Math.max(0, f - 0.4f) * 34, hang = clamp(f / 0.4f);
            int turn = (int) Math.floor(cycle);
            float[] p;
            if (s.kind == BRUTE && !lost[k % 2]) p = at(fore[k % 2], (hash(k, turn, 22) - 0.5f) * 6 * P, -11 * P, (hash(k, turn, 23) - 0.5f) * 6 * P);
            else p = at(torso(s.kind == ARCHER ? 12 : 9), (hash(k, turn, 22) - 0.5f) * 5 * P, (s.kind == ARCHER ? -18 : -9) * P, (hash(k, turn, 23) - 0.5f) * 3 * P);
            float y = p[1] - fall * fall * 0.0055f;
            if (y > 0.05f) drop(p[0], y, p[2] - pace * fall * 0.6f, 0, fall > 0 ? Math.min(0.12f, 0.02f + 0.012f * fall) : 0.05f * hang, 0, (0.45f + 0.35f * hash(k, turn, 24)) * smooth(hang * 1.5f), k % 3 == 0);
        }
        if (run < 0.3f) return;
        n = many(Math.round(9 * run));
        for (int k = 0; k < n; k++) { // на бігу краплі лишаються позаду
            float cycle = time * 0.11f + hash(k, 1, 31), age = wrap(cycle) * 9;
            int turn = (int) Math.floor(cycle);
            float[] p = at(torso(4 + 8 * hash(k, turn, 32)), (hash(k, turn, 33) - 0.5f) * 8 * P, -(4 + 8 * hash(k, turn, 32)) * P, -2 * P);
            drop(p[0], Math.max(0.03f, p[1] + 0.01f * age - 0.0045f * age * age), p[2] - pace * age * 0.8f, 0, 0.008f * age, 0.03f + pace * 0.25f, (0.3f + 0.4f * hash(k, turn, 34)) * (1 - age / 10) * smooth(age), k % 3 == 0);
        }
    }

    /** Скалки, що ширяють, і ореоли: корона вартового, стріли лучника. */
    void lights(Forge.Out o) {
        if (s.kind == GUARDIAN) {
            for (int k = 0; k < 7; k++) {
                float w = k * TAU / 7 + time * (0.02f + 0.1f * warn), up = 10.6f + 0.6f * sin(time * 0.08f + k * 1.3f) + 1.2f * warn, r = 4.4f - 1.2f * warn, tall = 2.4f + 1.4f * (k % 2);
                crystal(o, at(head, cos(w) * r * P, up * P, sin(w) * r * P), at(head, cos(w) * (r + 0.7f) * P, (up + tall) * P, sin(w) * (r + 0.7f) * P), 0.75f * P, k % 2 == 0 ? 0.6f : 0.2f);
            }
            o.spot(at(torso(4), 0, -4 * P, 1.5f * P), 0.9f + 0.6f * warn, light[0], 0.4f + 0.12f * sin(time * 0.24f) + 0.4f * warn);
        } else if (s.kind == ARCHER && near) {
            int n = 5;
            for (int k = 0; k < n; k++) { // запасні стріли віялом за спиною
                float a = (k - 2) * 0.42f * (1 - 0.6f * warn), hover = 0.5f * sin(time * 0.07f + k * 1.7f);
                float[] m = turned(torso(3), 0, -3 + hover, -4.2f, 0, a, 0);
                crystal(o, at(m, 0, 5 * P, 0), at(m, 0, (15.5f + 1.5f * warn) * P, 0), 0.55f * P, 0.6f);
            }
        } else if (s.kind == BRUTE) {
            o.spot(at(torso(3), 0, -2.6f * P, 5 * P), 0.8f + 0.7f * warn, light[0], 0.45f + 0.15f * sin(time * 0.24f) + 0.4f * warn);
            for (int i = 0; i < 2; i++) if (!lost[i]) o.spot(at(fore[i], 0, -8 * P, 0), 0.9f, light[0], 0.1f + 0.5f * warn);
        }
        if (s.kind == STALKER) for (int side = -1; side <= 1; side += 2) o.spot(at(head, side * 2 * P, 4.1f * P, 4.1f * P), 0.26f, light[0], 0.5f + 0.5f * warn);
        if (s.kind == GUARDIAN) for (int side = -1; side <= 1; side += 2) o.spot(at(head, side * 2.1f * P, 4 * P, 4.2f * P), 0.32f, light[0], 0.55f + 0.4f * warn);
        if (s.kind == ARCHER) o.spot(at(head, 0, 4 * P, 4 * P), 0.45f - 0.1f * warn, light[0], 0.5f + 0.4f * warn);
    }
}
