package ua.shadowself.client;

/**
 * Кровник: худий боєць у подертому плащі й старих пов'язках. Кістки ті самі, що й у гравця. Світяться в ньому лише рани, які лишив ти,
 * а на голові й плечах те, чим він був до вашої першої зустрічі. Чиста математика.
 */
final class Reaver extends Biped {
    static final class Skin extends Hide {
        private static final Sheet SHEET = new Sheet();
        static final Box SKULL = SHEET.box(-4, 0, -4, 8, 8, 8), SCARF = SHEET.box(-4.5f, -1.6f, -4.5f, 9, 4, 9), HOOD = SHEET.box(-4.6f, 0, -4.8f, 9.2f, 9, 9.4f), HELM = SHEET.box(-4.6f, 2.6f, -4.6f, 9.2f, 6.2f, 9.2f), PELT = SHEET.box(-4.7f, 4.6f, -4.7f, 9.4f, 4.4f, 9.6f);
        static final Box CHEST = SHEET.box(-4, -12, -2.25f, 8, 12, 4.5f), BELT = SHEET.box(-4.4f, -12.4f, -2.7f, 8.8f, 2.4f, 5.4f), PAD = SHEET.box(-3, -2.4f, -3.2f, 6, 4.4f, 6.4f), ARM = SHEET.box(-2, -10, -2, 4, 12, 4), LEG = SHEET.box(-2, -12, -2, 4, 12, 4), BOOT = SHEET.box(-2.3f, -12.1f, -2.4f, 4.6f, 4.5f, 5);
        static final Box MUZZLE = SHEET.box(-2, -1, 0, 4, 3, 5), PLAIN = SHEET.box(-4, -4, -4, 8, 8, 8);

        Skin() {
            super(AVENGE);
            grain(PLAIN);
            flow(0);
        }

        /** Пов'язка: навскісні витки, поміж ними темне тіло. */
        private int wrap(int f, int u, int v, float x, float y, float z, int seed, float bare) {
            float w = y * 0.9f + (f < TOP ? z : x) * (f == LEFT || f == BACK ? -0.35f : 0.35f) + hash(seed, f, 2) * 3;
            int turn = Math.floorMod((int) Math.floor(w), 3);
            if (hash((int) Math.floor(w / 3), f, seed) < bare) return hash(u, v, seed) > 0.6f ? 2 : 1;
            return turn == 0 ? 0 : PLATE + Math.max(0, Math.min(3, Math.round((turn == 1 ? 1.5f : 0.8f) + (hash(u, v, seed + f) - 0.5f) * 1.6f)));
        }

        @Override
        void flow(float time) {
            this.time = time;
            paint(SKULL, (f, u, v, x, y, z) -> {
                if (f == FRONT && (v == 3 || v == 4)) { // проріз: одне око дивиться, друге давно згасло
                    if (u == 5 || u == 6) return v == 3 ? GLOW + 1 : GLOW + 2;
                    return u == 0 || u == 7 ? PLATE : 0;
                }
                if (f < TOP && (v == 3 || v == 4) && u < 2) return 0;
                return wrap(f, u, v, x, y, z, 3, 0.12f);
            });
            paint(SCARF, (f, u, v, x, y, z) -> f == BOTTOM ? -1 : f != TOP && y < -1.6f + 1.7f * hash(u / 2, f, 5) ? -1 : f == TOP ? Math.abs(x) < 4 && Math.abs(z) < 4 ? -1 : 3 : v == 0 ? 4 : liquid(f, x, y, z, 0.5f, 0, 0, 7));
            paint(HOOD, (f, u, v, x, y, z) -> {
                if (f == BOTTOM || f == FRONT && v > 1 && u > 0 && u < 9 || f == FRONT && v == 1 && u > 2 && u < 7) return -1;
                if (f != TOP && y < 1.6f * hash(u, f, 9)) return -1;
                return f == FRONT ? 4 : f == TOP && z > 3.4f ? 4 : liquid(f, x, y + 9, z, f == TOP ? 1 : y / 10, 0.2f, 0, 11);
            });
            paint(HELM, (f, u, v, x, y, z) -> { // старий шолом, один бік якого вирвано
                boolean gap = x > 1.2f && y + z * 0.35f > 5.8f + 1.5f * hash(u, v / 2, 13);
                if (f == BOTTOM || gap || f == FRONT && v > 2 && u != 4 && u != 5 && u > 0 && u < 9) return -1;
                int edge = f == TOP ? 2 : v == 0 ? 3 : v > 4 ? 0 : 1;
                return hash(u, v, f + 15) > 0.86f ? 1 : PLATE + Math.max(0, Math.min(3, edge + (hash(u / 2, v, f) > 0.7f ? 1 : 0)));
            });
            paint(PELT, (f, u, v, x, y, z) -> f == BOTTOM || f != TOP && y < 4.8f + 3 * hash(u, f, 17) ? -1 : hash(u, v / 2, f + 19) > 0.6f ? 4 : hash(u, v, 21) > 0.5f ? 3 : 1);
            paint(MUZZLE, (f, u, v, x, y, z) -> f == BOTTOM ? u % 2 == 0 ? PLATE + 3 : 0 : f == FRONT ? v == 0 ? 0 : 2 : f < TOP && v == 2 ? u % 2 == 0 ? PLATE + 3 : 1 : f == TOP ? 3 : 2);
            paint(CHEST, (f, u, v, x, y, z) -> f == TOP ? 2 : f == FRONT && x > -0.8f * (y + 6) / 6 && y > -9 ? wrap(f, u, v, x, y, z, 23, 0.15f) : liquid(f, x, y, z, 0.35f + (y + 12) / 24, 0.1f, 0, 25));
            paint(BELT, (f, u, v, x, y, z) -> f == TOP || f == BOTTOM ? -1 : v == 0 ? 4 : f == FRONT && (u == 4 || u == 5) ? PLATE + 3 : 2);
            paint(PAD, (f, u, v, x, y, z) -> f == BOTTOM ? -1 : v % 2 == 1 && f != TOP ? 0 : PLATE + (f == TOP ? 2 : v == 0 ? 3 : 1) - (hash(u, v, f) > 0.7f ? 1 : 0));
            paint(ARM, (f, u, v, x, y, z) -> v > 6 ? wrap(f, u, v, x, y, z, 27, 0.05f) : f == TOP ? 4 : liquid(f, x, y, z, 0.8f + y * 0.05f, 0.1f, 0, 29));
            paint(LEG, (f, u, v, x, y, z) -> v > 4 && v < 8 ? wrap(f, u, v, x, y, z, 31, 0.3f) : liquid(f, x, y, z, 0.5f + y * 0.03f, 0, 0, 33));
            paint(BOOT, (f, u, v, x, y, z) -> f == TOP ? 1 : v == 0 ? 4 : f == FRONT && v == 3 ? 3 : hash(u, v, f + 35) > 0.75f ? 2 : 1);
        }
    }

    /** Ким він був: чужа тінь, лати, звір, камінь, вогник, ланцюг. */
    static final int SHADE = 0, ARMOR = 1, BEAST = 2, STONE = 3, LAMP = 4, CHAIN = 5;

    static final class State extends Biped.State {
        /** Походження; скільки ран; які вони: 0 - від леза, 1 - колоті, 2 - від важкого, 3 - від навички; котра зустріч. */
        int from, scars, cut, rank = 1;
        /** Захекався; тікає. */
        float spent;
    }

    static final int NODES = 8, HAIR = 15;
    private final State s;

    Reaver(State s) {
        super(s, Hide.AVENGE, Skin.PLAIN, 0);
        this.s = s;
    }

    static Strands strands() {
        return new Strands(HAIR, NODES, 0.55f, 0.075f, 0.011f);
    }

    float[][][] rest() {
        float[][][] r = new float[HAIR][NODES][];
        for (int i = 0; i < HAIR; i++) {
            float[] m, root, way;
            float len;
            if (i < 9) { // плащ зі спини, рваний
                float w = (i - 4) / 4f;
                m = torso(1);
                root = new float[]{4.3f * w, 0.2f, -2.5f + 0.7f * w * w};
                way = new float[]{0.2f * w, -1, -0.28f - 0.85f * run};
                len = 17 + 3.5f * hash(i, 3, 5);
            } else if (i < 13) { // поли спереду
                float w = (i - 9) / 3f * 2 - 1;
                m = torso(11);
                root = new float[]{3.6f * w, -11.4f, 2.3f};
                way = new float[]{0.35f * w, -1, 0.16f - 0.4f * run};
                len = 8.5f + 2 * hash(i, 4, 5);
            } else { // кінці шарфа
                m = head;
                root = new float[]{i == 13 ? -2.6f : -1.2f, -0.6f, -4.2f};
                way = new float[]{-0.35f + 0.2f * (i - 13), -0.42f + 0.35f * run, -1};
                len = 11 - 2.5f * (i - 13);
            }
            norm(way);
            for (int j = 0; j < NODES; j++) {
                float t = j / (NODES - 1f) * len;
                float[] p = at(m, (root[0] + way[0] * t) * P, (root[1] + way[1] * t) * P, (root[2] + way[2] * t) * P);
                p[1] = Math.max(0.03f, p[1] - (i > 12 ? 0.03f : 0) * t * t * P);
                r[i][j] = p;
            }
        }
        return r;
    }

    void draw(Cast boxes, Ink ink, Drops drops, float[][][] hair) {
        c = boxes;
        this.ink = ink;
        this.drops = drops;
        float puff = s.spent * 0.5f * Math.max(0, sin(time * 0.6f));
        box(Skin.SKULL, head, 0, VEINS);
        box(Skin.SCARF, head, 0.1f, THIN);
        crown();
        soft(Skin.CHEST, 1, near ? 4 : 1, 0.12f * breath + puff, 0, y -> torso(-y));
        box(Skin.BELT, torso(11.5f), 0, THIN);
        for (int i = 0; i < 2; i++) {
            float side = i == 0 ? -1 : 1;
            if (lost[i]) stub(arm[i], 1.8f, i);
            else half(Skin.ARM, arm[i], fore[i], -4.2f);
            if (lost[2 + i]) stub(leg[i], 1.9f, 2 + i);
            else {
                half(Skin.LEG, leg[i], shin[i], -6);
                box(Skin.BOOT, shin[i], 0, 0);
            }
            if (lost[i]) continue;
            boolean big = s.from == ARMOR || s.from == STONE;
            if (i == 1 || big && s.rank > 2) { // наплічник: з кожною зустріччю їх більшає
                float[] m = turned(arm[i], side * 0.9f, 1.5f, 0, 0.04f * breath, side * 0.22f, 0);
                if (s.from == STONE) {
                    slab(m, -3, -2.2f, -3.2f, 3.2f, 2.6f, 3.2f, 31 + i);
                    slab(turned(m, side * 0.8f, 2.4f, 0.4f, 0.2f, side * 0.3f, 0.3f), -2, -0.6f, -2.2f, 2, 2.2f, 1.8f, 35 + i);
                } else box(Skin.PAD, m, 0, THIN);
            }
            if (s.from == CHAIN && i == 0) for (int k = 0; k < 4; k++) { // ланцюг, намотаний на руку
                float[] m = turned(k < 2 ? arm[i] : fore[i], 0, -0.5f - 2.7f * k, 0, 0.3f, side * 0.35f, 0);
                plain(m, -2.6f, -0.5f, -2.6f, 2.6f, 0.5f, 2.6f, Hide.PLATE + (k % 2 == 0 ? 3 : 1));
            }
        }
        for (int i = 0; i < HAIR; i++) strand(hair[i], i < 8 && near ? hair[i + 1] : null, 0.35f, 1, i < 9 ? 1.75f : i < 13 ? 1.5f : 1.1f, i < 13 ? 0.45f : 0.2f, i * 1.9f, near ? 6 : 4, 0.9f);
        scars();
        int n = many(3 + s.scars * 2);
        for (int k = 0; k < n; k++) { // рани досі кровлять твоїм світлом
            float cycle = time * (0.017f + 0.012f * hash(k, 1, 21)) + hash(k, 2, 21), f = wrap(cycle), fall = Math.max(0, f - 0.4f) * 34, hang = clamp(f / 0.4f);
            int turn = (int) Math.floor(cycle);
            float[] p = at(torso(6), (hash(k, turn, 22) - 0.5f) * 6 * P, -(3 + 7 * hash(k, turn, 24)) * P, 2.6f * P);
            float y = p[1] - fall * fall * 0.0055f;
            if (y > 0.05f) drop(p[0], y, p[2] - pace * fall * 0.6f, 0, fall > 0 ? Math.min(0.12f, 0.02f + 0.012f * fall) : 0.05f * hang, 0, 0.55f * smooth(hang * 1.5f), k % 2 == 0);
        }
    }

    private void half(Hide.Box b, float[] up, float[] low, float cut) {
        for (int f = 0; f < 6; f++) {
            if (f != Hide.BOTTOM) side(b, f, b.x0, cut, b.z0, b.x1, b.y1, b.z1, up, up, 1, 0, 0);
            if (f != Hide.TOP) side(b, f, b.x0, b.y0, b.z0, b.x1, cut + 1.1f, b.z1, low, low, 1, -0.06f, 0); // заходить під верхню половину: у згині не світить дірка
        }
    }

    /** З чого видно, ким він був. */
    private void crown() {
        switch (s.from) {
            case ARMOR -> {
                box(Skin.HELM, head, 0, THIN);
                for (int k = 0; k < 4; k++) plain(turned(head, -0.3f, 8.6f, 2.6f - 2.2f * k, -0.35f, 0.12f, 0), -0.4f, 0, -1.2f, 0.4f, 2.8f - 0.5f * k, 0.9f, k % 2 == 0 ? 4 : 3); // обламаний гребінь
            }
            case BEAST -> {
                box(Skin.PELT, head, 0.1f, THIN);
                box(Skin.MUZZLE, turned(head, 0, 7, 4, 0.16f - 0.2f * warn, 0, 0), 0, 0);
                for (int k = -1; k <= 1; k += 2) {
                    float[] e = turned(head, k * 3, 8.8f, 0.6f, -0.35f, -k * 0.28f, 0);
                    plain(e, -1, 0, -0.5f, 1, 2, 0.5f, 3);
                    plain(e, -0.5f, 2, -0.4f, 0.5f, 3.4f, 0.4f, 4);
                    plain(turned(head, k * 1.7f, 8.1f, 4.6f, 0, 0, 0), -0.5f, -0.35f, 0, 0.5f, 0.35f, 0.4f, Hide.GLOW + 1);
                }
            }
            case STONE -> {
                box(Skin.HOOD, head, 0, THIN);
                for (int k = -1; k <= 1; k += 2) {
                    float[] a = turned(head, k * 3.8f, 6, 0, 0.1f, -k * 0.9f, 0);
                    slab(a, -1.3f, -0.4f, -1.3f, 1.3f, 3.4f, 1.3f, 41);
                    slab(turned(a, 0, 3, 0, 0.35f, k * 0.75f, 0), -0.9f, 0, -0.9f, 0.9f, 3.6f, 0.9f, 43);
                }
            }
            case LAMP -> { // крислатий бриль, а за спиною на ґирлизі згаслий ліхтар
                float[] h = turned(head, 0, 6.6f, 0, -0.06f, 0.05f, 0);
                plain(h, -7, 0, -7, 7, 0.8f, 7, Hide.PLATE + 1);
                plain(h, -6, 0.7f, -6, 6, 1.4f, 6, Hide.PLATE);
                plain(h, -3.6f, 1.3f, -3.6f, 3.6f, 4.4f, 3.6f, Hide.PLATE + 1);
                plain(h, -3.8f, 1.4f, -3.8f, 3.8f, 2.4f, 3.8f, 1);
                float[] stick = turned(torso(3), 2.6f, -9, -3.6f, -0.1f, 0.32f, 0);
                plain(stick, -0.4f, -4, -0.4f, 0.4f, 25, 0.4f, Hide.PLATE);
                float[] lamp = turned(stick, 0, 24, -0.6f, 0.35f * sin(time * 0.07f) + 0.4f * run, -0.32f + 0.2f * sin(time * 0.09f), 0);
                plain(lamp, -0.2f, -3, -0.2f, 0.2f, 0, 0.2f, Hide.PLATE);
                plain(lamp, -1.6f, -7.2f, -1.6f, 1.6f, -3, 1.6f, 0);
                plain(lamp, -1.1f, -6.6f, -1.7f, 1.1f, -3.8f, 1.7f, Hide.GLOW + 1);
                plain(lamp, -1.7f, -6.6f, -1.1f, 1.7f, -3.8f, 1.1f, Hide.GLOW + 1);
            }
            case CHAIN -> {
                box(Skin.HOOD, head, 0, THIN);
                for (int k = 0; k < 5; k++) {
                    float a = (k - 2) * 0.62f;
                    float[] m = turned(head, 4.6f * sin(a), 7.6f + 1.2f * cos(a), 1.4f, -0.2f, -a, 0);
                    plain(m, -0.6f, 0, -0.6f, 0.6f, 2.2f + (k % 2), 0.6f, Hide.PLATE + 2);
                    plain(m, -0.3f, 2.2f + (k % 2), -0.3f, 0.3f, 4 + (k % 2), 0.3f, Hide.PLATE + 3);
                }
            }
            default -> box(Skin.HOOD, head, 0, THIN);
        }
    }

    /** Кожна зустріч лишає рану. Яка вона, залежить від твоєї зброї. */
    private void scars() {
        int n = Math.min(5, s.scars);
        for (int i = 0; i < n; i++) {
            float[] m = switch (i) {
                case 0 -> turned(torso(5), 0.6f, -5, 2.3f, 0, 0.72f, 0);
                case 1 -> turned(head, 1.9f, 4.2f, 4.05f, 0, 1.1f, 0);
                case 2 -> turned(torso(4), -0.8f, -4.4f, -2.3f, 0, -0.6f, PI);
                case 3 -> turned(leg[0], 0, -3.2f, 2.05f, 0, 0.5f, 0);
                default -> turned(arm[0], -2.05f, -1.4f, 0, 0, 0, -PI / 2);
            };
            if (i == 3 && lost[2] || i == 4 && lost[0]) continue;
            float big = i == 0 || i == 2 ? 1 : 0.62f;
            for (int r = 0; r < 12; r += 4) for (int k = 0; k < 2; k++) m[r + k] *= big;
            switch (s.cut) {
                case 1 -> { // колота: темна діра у світному зубчастому обідку
                    for (int k = 0; k < 4; k++) plain(mul(m, place(0, 0, 0, 0, k * PI / 4, 0)), -0.35f, -2.3f + 0.5f * (k % 2), 0, 0.35f, 2.3f - 0.5f * (k % 2), 0.12f, Hide.GLOW + 1);
                    plain(m, -0.9f, -0.9f, 0, 0.9f, 0.9f, 0.2f, 0);
                }
                case 2 -> { // тріщини від важкого
                    for (int k = 0; k < 5; k++) {
                        float a = k * TAU / 5 + 0.4f * hash(k, i, 3), len = 2.2f + 1.7f * hash(k, i, 5);
                        float[] q = mul(m, place(0, 0, 0, 0, a, 0));
                        plain(q, -0.3f, 0.3f, 0, 0.3f, len, 0.14f, Hide.GLOW + 1);
                        plain(mul(q, place(0, len * P, 0, 0, 0.7f * (hash(k, i, 7) - 0.5f) * 2, 0)), -0.2f, 0, 0, 0.2f, len * 0.5f, 0.12f, Hide.GLOW);
                    }
                    plain(m, -0.7f, -0.7f, 0, 0.7f, 0.7f, 0.18f, Hide.GLOW + 2);
                }
                case 3 -> { // пропалене тінню: плями, що тліють
                    for (int k = 0; k < 9; k++) {
                        float x = (hash(k, i, 11) - 0.5f) * 7, y = (hash(k, i, 13) - 0.5f) * 5, q = 0.5f + 0.7f * hash(k, i, 17);
                        plain(m, x - q, y - q, 0, x + q, y + q, 0.1f + 0.01f * k, sin(time * 0.11f + k * 1.7f) > 0.3f ? Hide.GLOW + 1 : k % 3 == 0 ? 0 : Hide.GLOW);
                    }
                }
                default -> { // довгий рубець зі стібками
                    plain(m, -4.6f, -0.42f, 0, 4.6f, 0.42f, 0.14f, Hide.GLOW + 1);
                    plain(m, -3.4f, -0.2f, 0, 3.4f, 0.2f, 0.2f, Hide.GLOW + 2);
                    for (int k = -1; k <= 1; k++) plain(mul(m, place(k * 2.6f * P, 0, 0, 0, 0.25f, 0)), -0.22f, -1.3f, 0, 0.22f, 1.3f, 0.24f, Hide.PLATE + 2);
                }
            }
        }
    }

    void lights(Forge.Out o) {
        if (s.scars > 0) o.spot(at(torso(5), 0.6f * P, -5 * P, 2.6f * P), 0.55f + 0.5f * warn, light[0], 0.28f + 0.1f * sin(time * 0.13f) + 0.4f * warn);
        o.spot(at(head, 1.5f * P, 4 * P, 4.2f * P), 0.3f + 0.12f * warn, light[1], 0.5f + 0.4f * warn);
    }
}
