package ua.shadowself.client;

/** Вудильник: паща, що лежить у підлозі, а над нею на тоненькій вудочці гойдається теплий ліхтар. Чиста математика. */
final class Angler extends Brush {
    static final class Skin extends Hide {
        private static final Sheet SHEET = new Sheet();
        static final Box HEAD = SHEET.box(-10, 0, -9, 20, 9, 21), JAW = SHEET.box(-10.5f, -5, -8, 21, 5, 21), BODY = SHEET.box(-7, -4, -14, 14, 11, 14), TAIL = SHEET.box(-4, -3, -11, 8, 8, 11);
        static final Box FLUKE = SHEET.box(-0.5f, -7, -9, 1, 14, 9), FIN = SHEET.box(0, -0.5f, -4, 10, 1, 8), SAIL = SHEET.box(-0.5f, 0, -10, 1, 7, 12);
        static final Box LAMP = SHEET.box(-2.5f, -6, -2.5f, 5, 6, 5), CAP = SHEET.box(-1.5f, 0, -1.5f, 3, 1.4f, 3), PLAIN = SHEET.box(-4, -4, -4, 8, 8, 8);

        Skin() {
            super(LURE);
            grain(PLAIN);
            flow(0);
        }

        @Override
        void flow(float time) {
            this.time = time;
            paint(HEAD, (f, u, v, x, y, z) -> {
                if (f == BOTTOM) return hash(u, v, 3) > 0.7f ? 4 : 3;
                if (f == FRONT && v == 8) return 4; // ясна
                if (f == TOP && Math.abs(x) < 1.6f && z < 8) return v % 3 == 0 ? 5 : 1;
                return hash(u / 2, v / 2, f + 7) > 0.86f ? 5 : liquid(f, x, y, z, 0.35f + 0.03f * y, 0, 0.02f, 3);
            });
            paint(JAW, (f, u, v, x, y, z) -> f == TOP ? u < 2 || u > 18 || v < 2 ? 4 : (u + v) % 7 == 0 ? 4 : 5 : f == BOTTOM ? 0 : v == 0 ? 4 : liquid(f, x, y, z, 0.25f, 0, 0.02f, 5));
            paint(BODY, (f, u, v, x, y, z) -> hash(u / 2, v / 2, f + 11) > 0.88f ? 5 : liquid(f, x, y, z, 0.3f + 0.03f * y, 0, 0.03f, 7));
            paint(TAIL, (f, u, v, x, y, z) -> liquid(f, x, y, z, 0.3f, 0, 0.03f, 9));
            for (Box b : new Box[]{FLUKE, FIN, SAIL}) paint(b, (f, u, v, x, y, z) -> {
                float a = b == SAIL ? z : b == FLUKE ? y : x;
                if (b == FLUKE && y * y > 14 + 5 * -z * 0.9f || b == SAIL && y > 6.4f - 0.06f * sq(z - 1) - (hash(Math.round(z), 1, 4) > 0.5f ? 1 : 0) || b == FIN && x > 9.4f - 0.2f * sq(z)) return -1;
                return Math.round(a + 20) % 3 == 0 ? 5 : 2;
            });
            paint(LAMP, (f, u, v, x, y, z) -> { // ніби ліхтар: рамка й полумʼя за шклом
                if (f == TOP || f == BOTTOM) return PLATE;
                boolean frame = u == 0 || u == 4 || v == 0 || v == 5;
                float flame = sq((u - 2) / 1.3f) + sq((v - 3 - 0.4f * sin(time * 0.3f)) / 1.9f);
                return frame ? (u + v) % 2 == 0 ? PLATE : 1 : flame < 0.55f ? GLOW + 2 : flame < 1.4f ? GLOW + 1 : GLOW;
            });
            paint(CAP, (f, u, v, x, y, z) -> PLATE);
        }
    }

    /** На скільки виліз; рот; вогник; хитання; звивання; мертвий вогник; удар. */
    float rise, gape, glow = 1, wriggle, dead, slam;
    int seed;
    /** Де вогник, від ніг: для світла довкола. */
    float[] lamp = {0, 1, 0};

    Angler(float time) {
        super(Hide.FUR[Hide.LURE], Hide.LIGHT[Hide.LURE], Hide.STEEL[Hide.LURE], Skin.PLAIN);
        this.time = time;
    }

    void draw(Cast cast, Drops drip) {
        c = cast;
        drops = drip;
        float breath = sin(time * 0.07f + seed), deep = -(1 - rise) * (22 - 3.5f * clamp(gape * 3)) * P, wave = wriggle * sin(time * 0.5f);
        float[] body = place(0, deep + (8 + 0.5f * breath) * P, -0.1f, -0.06f - 0.35f * slam, 0.05f * wave, 0.12f * wave);
        // Лежить на череві, розкинувши плавці
        float[] trunk = mul(body, place(0, 0, -7 * P, 0.05f, 0, 0.18f * sin(time * 0.5f - 0.9f) * wriggle)), tail = mul(trunk, place(0, 1 * P, -13 * P, 0.08f, 0, 0.35f * sin(time * 0.5f - 1.8f) * wriggle + 0.05f * breath));
        box(Skin.BODY, trunk, 0.1f * breath, VEINS);
        box(Skin.TAIL, tail, 0, VEINS);
        box(Skin.FLUKE, mul(tail, place(0, 1 * P, -10 * P, 0, 0, 0.45f * sin(time * 0.5f - 2.6f) * wriggle)), 0, THIN);
        box(Skin.SAIL, mul(trunk, place(0, 6.6f * P, -2 * P, 0, 0.1f * wave, 0)), 0, THIN);
        for (int i = 0; i < 2; i++) {
            float s = i == 0 ? 1 : -1, flap = 0.25f + 0.3f * wriggle * sin(time * 0.6f + i * 2);
            float[] m = mul(trunk, place(s * 6.5f * P, -1 * P, 0, 0, s * -flap, i == 0 ? 0.3f : PI - 0.3f));
            box(Skin.FIN, m, 0, THIN);
        }
        float open = gape * 1.15f + 0.05f * breath * rise;
        float[] head = mul(body, place(0, 0, -6 * P, -0.62f * open, 0, 0)), jaw = mul(body, place(0, 0.3f * P, -6 * P, 0.42f * open, 0, 0));
        head = mul(head, place(0, 0, 6 * P, 0, 0, 0));
        jaw = mul(jaw, place(0, 0, 6 * P, 0, 0, 0));
        box(Skin.HEAD, head, 0, VEINS);
        box(Skin.JAW, jaw, 0, VEINS);
        // Зуби задовгі, щоб рот колись міг закритися
        for (int i = 0; i < 9; i++) {
            float x = (i - 4) * 2.3f, l = 4.2f + 3.4f * hash(i, 1, 3), k = 3.6f + 3.6f * hash(i, 2, 3);
            tooth(head, x, 0.4f, 11.2f, -l, 0.55f);
            tooth(jaw, x + 1.1f, -0.4f, 12.4f, k, 0.55f);
        }
        for (int i = 0; i < 5; i++) for (int s = -1; s <= 1; s += 2) {
            tooth(head, s * 9.4f, 0.4f, 8.4f - i * 3.4f, -3 - 2.6f * hash(i, s + 5, 3), 0.5f);
            tooth(jaw, s * 9.8f, -0.4f, 9.4f - i * 3.4f, 2.8f + 2.8f * hash(i, s + 9, 3), 0.5f);
        }
        for (int s = -1; s <= 1; s += 2) { // очі як насінини: світла тут ніколи не було
            plain(head, s * 7.2f - 1, 8.2f, 4, s * 7.2f + 1, 9.8f, 6, Hide.PLATE + 3);
            plain(head, s * 7.2f - 0.4f, 9.4f, 4.6f, s * 7.2f + 0.4f, 10, 5.4f, 0);
        }
        // Вудочка: з лоба вгору й дугою вперед; поки він під землею, вогник висить на місці
        float sway = 1.6f * sin(time * 0.055f + seed), bob = 0.7f * sin(time * 0.083f);
        float[] root = at(head, 0, 9 * P, 2 * P), up = at(head, 0, 26 * P, 5 * P), end = {sway * P, (17.5f + bob) * P, (2 + 0.6f * sin(time * 0.04f)) * P}, high = {end[0] * 0.5f, 25 * P, -2.5f * P};
        float[] far = at(head, sway * P, (21 + bob) * P, 20 * P);
        root = mix(new float[]{0, -1 * P, -4 * P}, root, rise);
        high = mix(high, up, rise);
        end = mix(end, far, rise);
        float[] last = root;
        for (int i = 1; i <= 9; i++) {
            float t = i / 9f, a = sq(1 - t), b = 2 * t * (1 - t), d = t * t;
            float[] p = {root[0] * a + high[0] * b + end[0] * d, root[1] * a + high[1] * b + end[1] * d, root[2] * a + high[2] * b + end[2] * d};
            float w = 1.1f - 0.75f * t;
            float[] m = Follower.axes(new float[]{p[0] - last[0], p[1] - last[1], p[2] - last[2]}, new float[]{0, 0, 1}, last);
            float l = (float) Math.sqrt(sq(p[0] - last[0]) + sq(p[1] - last[1]) + sq(p[2] - last[2])) / P;
            plain(m, -w / 2, -0.1f, -w / 2, w / 2, l + 0.1f, w / 2, i % 2 == 0 ? 2 : 3);
            last = p;
        }
        lamp = new float[]{end[0], end[1] - 0.2f, end[2]};
        if (dead < 1) {
            float[] m = place(end[0], end[1] - 0.6f * P, end[2], 0.05f * sin(time * 0.06f), 0.09f * sin(time * 0.055f + seed), 0);
            box(Skin.CAP, m, 0, 0);
            box(Skin.LAMP, m, -0.5f * dead, dead > 0 ? 0 : BRIGHT | VEINS);
        }
        int n = many(8);
        for (int i = 0; i < n; i++) {
            float t = wrap(time * 0.02f + hash(i, 1, seed)), hang = clamp(t / 0.4f), fall = Math.max(0, t - 0.4f) * 22;
            float[] q = at(jaw, (hash(i, 5, seed) - 0.5f) * 18 * P, -4 * P, (hash(i, 6, seed) - 0.3f) * 16 * P);
            float y = q[1] - fall * fall * 0.007f;
            if (rise > 0.5f && y > 0.04f) drop(q[0], y, q[2], 0, fall > 0 ? Math.min(0.12f, 0.02f + 0.012f * fall) : 0.04f * hang, 0, 0.6f * smooth(hang * 1.5f), i % 3 == 0);
        }
    }

    private void tooth(float[] m, float x, float y, float z, float l, float w) {
        float a = Math.min(y, y + l), b = Math.max(y, y + l), mid = y + l * 0.55f;
        plain(m, x - w, Math.min(y, mid), z - w, x + w, Math.max(y, mid), z + w, Hide.PLATE + 2);
        plain(m, x - w * 0.55f, Math.min(mid, y + l), z - w * 0.55f, x + w * 0.55f, Math.max(mid, y + l), z + w * 0.55f, Hide.PLATE + 3);
    }
}
