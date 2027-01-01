package ua.shadowself.client;

/** Підлідник: широка пласка голова з пащею на пів неї, сліпі очі, вуса, плавець-пилка й крига, що наросла на хребті. Тіло йде тим шляхом, яким пропливла голова. Чиста математика. */
final class Pike extends Brush {
    static final int LINKS = 10;
    static final float LINK = 0.6f, WIDE = 1.72f, FROM = 0.5f;

    static final class Skin extends Hide {
        private static final Sheet SHEET = new Sheet();
        static final Box HEAD = SHEET.box(-6, 0, -2, 12, 5, 11), SNOUT = SHEET.box(-5, 0, 9, 10, 4, 5), JAW = SHEET.box(-5.5f, -3, -1, 11, 3, 14), THROAT = SHEET.box(-4.5f, -2, -1, 9, 5, 9), BROW = SHEET.box(-1, 0, -2.5f, 2, 2, 5);
        static final Box LINK_A = SHEET.box(-6, -4.5f, 0, 12, 9, 8), LINK_B = SHEET.box(-5.5f, -4, 0, 11, 8, 8), GILL = SHEET.box(0, -4, -6, 1, 8, 6);
        static final Box SAW = SHEET.box(-0.5f, 0, 0, 1, 15, 9), RIB = SHEET.box(-0.5f, 0, 0, 1, 5, 8), TAIL = SHEET.box(-0.5f, -7, -11, 1, 14, 11), PADDLE = SHEET.box(0, -0.5f, -5, 13, 1, 8), BARB = SHEET.box(-0.35f, -0.35f, 0, 0.7f, 0.7f, 14), SLAB = SHEET.box(-4, -4, -4, 8, 8, 8);

        Skin() {
            super(RIME);
            sparks = true;
            paint(SLAB, (f, u, v, x, y, z) -> { // каламутна крига: світлий верх, темніший споді, тріщини навскоси
                float k = hash(u / 2, v / 2, f) + 0.5f * hash(u, v, f + 9);
                if ((u * 2 + v + f) % 9 == 0) return PLATE + 3;
                return f == TOP ? k > 0.8f ? PLATE + 3 : PLATE + 2 : f == BOTTOM ? PLATE : k > 1.05f ? PLATE + 2 : PLATE + 1;
            });
            flow(0);
        }

        /** Луска рядами, на спині паморозь, боком тече світна лінія, черево бліде. */
        private int flank(int f, int u, int v, float x, float y, float z, float high, int seed) {
            if (f == BOTTOM) return (u + v) % 4 == 0 ? PLATE : 4;
            if (f == TOP) return hash(u, v, seed + 3) > 0.84f ? PLATE + 2 : hash(u / 2, v / 2, seed) > 0.62f ? PLATE : (v + (u % 2) * 2) % 4 == 0 ? 0 : 1;
            float line = y - 0.9f - 0.7f * sin(z * 0.8f + seed);
            if (Math.abs(line) < 0.5f) return sin(z * 0.5f - time * 0.16f + seed * 2.1f) > 0.1f ? GLOW + 1 : GLOW;
            if (y > high - 1.1f) return hash(u, 1, seed) > 0.5f ? PLATE + 1 : PLATE;
            if (y < -high * 0.45f) return (u + v) % 3 == 0 ? 5 : 4;
            int row = Math.round(z) + (v % 2) * 2;
            return row % 4 == 0 ? 0 : row % 4 == 1 ? y > 0 ? 3 : 4 : y > 0 ? 1 : 2;
        }

        private int ice(float far, int k, int seed) {
            return far > 0.86f ? GLOW + 2 : far > 0.7f ? PLATE + 3 : (k + seed) % 3 == 0 ? PLATE + 2 : far > 0.35f ? PLATE + 1 : PLATE;
        }

        @Override
        void flow(float time) {
            this.time = time;
            paint(LINK_A, (f, u, v, x, y, z) -> f >= FRONT ? 0 : flank(f, u, v, x, y, z, 4.5f, 2));
            paint(LINK_B, (f, u, v, x, y, z) -> f >= FRONT ? 0 : flank(f, u, v, x, y, z, 4, 5));
            paint(HEAD, (f, u, v, x, y, z) -> {
                if (f < TOP) {
                    float ez = z - 5.2f, ey = y - 3.1f;
                    if (Math.abs(ez) < 1.1f && Math.abs(ey) < 1.1f) return GLOW + 2; // сліпе око: самий більмо
                    if (Math.abs(ez) < 2.1f && Math.abs(ey) < 1.6f) return 0;
                    if (y < 1) return u % 2 == 0 ? PLATE + 3 : 0;
                    return hash(u, v, f) > 0.72f ? PLATE : v < 1 ? 3 : 1 + (hash(u / 2, v, f) > 0.5f ? 1 : 0);
                }
                if (f == FRONT) return 1;
                return f == BOTTOM ? gum(u, v, z / 10) : hash(u, v, 3) > 0.8f ? PLATE + 2 : hash(u / 2, v / 2, 5) > 0.55f ? PLATE : Math.abs(x) < 1 ? 3 : 1;
            });
            paint(SNOUT, (f, u, v, x, y, z) -> {
                if (f < TOP || f == FRONT) return v == tallest(f) ? u % 2 == 0 ? PLATE + 3 : 0 : f == FRONT && v == 1 && (u == 2 || u == 7) ? GLOW : v == 0 ? 3 : 2;
                return f == BOTTOM ? gum(u, v, 1) : hash(u, v, 7) > 0.7f ? PLATE + 1 : 2;
            });
            paint(JAW, (f, u, v, x, y, z) -> f == TOP ? Math.abs(x) > 4 || z > 11.6f ? (u + v) % 2 == 0 ? PLATE + 3 : 0 : gum(u, v, z / 12) : f == BOTTOM ? (u + v) % 4 == 0 ? PLATE : 4 : f != BACK && v == 0 ? u % 2 == 1 ? PLATE + 3 : 0 : v == 1 ? 3 : 4);
            paint(THROAT, (f, u, v, x, y, z) -> f == FRONT ? sq(x / 4.4f) + sq((y - 0.5f) / 2.6f) < 0.45f + 0.15f * sin(time * 0.3f) ? GLOW + 1 : GLOW : 0);
            paint(BROW, (f, u, v, x, y, z) -> f == TOP ? PLATE + 2 : f == BOTTOM ? 0 : v == 0 ? PLATE + 2 : PLATE);
            paint(GILL, (f, u, v, x, y, z) -> {
                float a = -z / 6;
                return f > RIGHT || Math.abs(y) > 1.6f + 2.6f * a || a > 0.8f && v % 2 == 0 ? -1 : v % 2 == 0 ? a > 0.55f ? GLOW + 1 : PLATE : 2;
            });
            // Пилка: зуби дивляться назад, край світиться
            paint(SAW, (f, u, v, x, y, z) -> {
                float a = y / 15, front = 9 - 4.2f * a - 1.6f * a * a, back = 2.4f * a * a + (v % 4 < 2 ? 0.9f : 0);
                return f > RIGHT || z > front || z < back ? -1 : z > front - 1.3f ? a > 0.3f ? GLOW + 2 : PLATE + 3 : z < back + 1 ? PLATE + 1 : ice(a * 0.68f, u + v / 2, 1);
            });
            paint(RIB, (f, u, v, x, y, z) -> f > RIGHT || y / 5 > 0.35f + 0.6f * (z % 4) / 4 ? -1 : ice(y / 5, u, 2));
            paint(TAIL, (f, u, v, x, y, z) -> {
                float a = -z / 11, edge = 2 + 5.2f * (float) Math.pow(a, 0.8f);
                return f > RIGHT || Math.abs(y) > edge || a > 0.62f && Math.abs(y) < (a - 0.62f) * 11 || a > 0.9f && v % 2 == 0 ? -1 : v % 3 == 0 ? PLATE + 1 : a > 0.8f ? GLOW + 1 : 2;
            });
            paint(PADDLE, (f, u, v, x, y, z) -> {
                if (f != TOP && f != BOTTOM) return -1;
                float a = x / 13, edge = 3.4f - 2.6f * a * a;
                return z > edge - 0.6f || z < -1.4f - 3.8f * a + 1.4f * a * a || a > 0.84f && v % 2 == 0 ? -1 : z > edge - 1.7f ? PLATE + 2 : v % 2 == 0 ? a > 0.7f ? GLOW : PLATE : 2;
            });
            paint(BARB, (f, u, v, x, y, z) -> z > 12.5f ? GLOW + 2 : z > 10.5f ? GLOW + 1 : z > 9 ? GLOW : v % 3 == 0 ? 2 : 4);
        }

        /** Піднебіння: темне, у рубцях, а що глибше, то ясніше світиться зсередини. */
        private int gum(int u, int v, float out) {
            float deep = 1 - out + 0.18f * sin(time * 0.12f + v * 0.9f);
            return deep > 0.92f ? GLOW + 1 : deep > 0.66f ? GLOW : v % 3 == 0 ? 3 : (u + v) % 4 == 0 ? 2 : 1;
        }

        private int tallest(int f) {
            return SNOUT.tall(f) - 1;
        }
    }

    interface Spine {
        float[] at(float s);
    }

    private final Spine spine;
    /** Паща; лежить і б'ється; наскільки піднято пилку; напрям голови. */
    float gape, dim, fin, yaw, pitch, wet;
    /** Де кінчик носа й паща: туди лягає світло. */
    float[] mouth = new float[3], eyeA = new float[3], eyeB = new float[3];

    Pike(Spine spine, float time) {
        super(Hide.FUR[Hide.RIME], Hide.LIGHT[Hide.RIME], Hide.STEEL[Hide.RIME], Skin.SLAB);
        this.spine = spine;
        this.time = time;
    }

    /** Півширина тіла відносно найширшого місця. */
    static float thick(float t) {
        t = clamp(t);
        return 0.9f + 0.16f * sin(clamp(t * 3.2f) * PI) - 0.68f * (float) Math.pow(t, 1.5f);
    }

    /** Осі тіла за s блоків від голови. */
    private float[] frame(float s, float thick) {
        float e = 0.3f;
        float[] at = spine.at(s), a = spine.at(s + e), b = spine.at(Math.max(0, s - e)), f = {b[0] - a[0], b[1] - a[1], b[2] - a[2]};
        norm(f);
        float[] x = {f[2], 0, -f[0]};
        float flat = (float) Math.sqrt(x[0] * x[0] + x[2] * x[2]);
        if (flat < 0.35f) { // стоїть прямовисно: боки там, де вони в голови
            float k = smooth(1 - flat / 0.35f), hx = cos(yaw), hz = -sin(yaw);
            x[0] = x[0] / Math.max(0.05f, flat) * (1 - k) + hx * k;
            x[2] = x[2] / Math.max(0.05f, flat) * (1 - k) + hz * k;
        }
        norm(x);
        float dot = x[0] * f[0] + x[1] * f[1] + x[2] * f[2];
        for (int i = 0; i < 3; i++) x[i] -= f[i] * dot;
        norm(x);
        float[] l = spine.at(s + 1.2f), r = spine.at(Math.max(0, s - 1.2f));
        float turn = (at[0] - l[0]) * (r[2] - at[2]) - (at[2] - l[2]) * (r[0] - at[0]), roll = clamp(Math.abs(turn) * 0.7f) * 0.4f * Math.signum(turn) + dim * 0.5f * sin(time * 0.33f + s * 0.9f);
        float[] y = {f[1] * x[2] - f[2] * x[1], f[2] * x[0] - f[0] * x[2], f[0] * x[1] - f[1] * x[0]};
        float c = cos(roll), k = sin(roll);
        float[] m = new float[12];
        for (int i = 0; i < 3; i++) {
            m[i * 4] = (x[i] * c + y[i] * k) * WIDE * thick;
            m[i * 4 + 1] = (y[i] * c - x[i] * k) * WIDE * thick * 0.96f;
            m[i * 4 + 2] = f[i] * WIDE * 0.8f;
            m[i * 4 + 3] = at[i];
        }
        return m;
    }

    void draw(Cast cast, Drops drip) {
        c = cast;
        drops = drip;
        float[] o = spine.at(0), head = mul(place(o[0], o[1], o[2], pitch, 0, yaw), new float[]{WIDE, 0, 0, 0, 0, WIDE, 0, 0, 0, 0, WIDE, 0});
        float up = 0.5f * gape, low = 0.06f + 0.78f * gape, breath = sin(time * 0.1f);
        float[] top = mul(head, place(0, -0.6f * P, -3 * P, -up, 0, 0));
        box(Skin.HEAD, top, 0, VEINS);
        box(Skin.SNOUT, mul(top, place(0, 0.1f * P, 0, 0.05f, 0, 0)), 0, VEINS);
        box(Skin.BROW, mul(top, place(4.7f * P, 4.1f * P, 5.2f * P, 0.12f, -0.3f, 0)), 0.2f, 0);
        box(Skin.BROW, mul(top, place(-4.7f * P, 4.1f * P, 5.2f * P, 0.12f, 0.3f, 0)), 0.2f, 0);
        float[] jaw = mul(head, place(0, -0.5f * P, -2.4f * P, low, 0, 0));
        box(Skin.JAW, jaw, 0, VEINS);
        if (gape > 0.12f) box(Skin.THROAT, mul(head, place(0, -0.6f * P, -3.4f * P, 0, 0, 0)), 0, VEINS);
        // Ікла: довгі спереду, менші по боках
        for (int i = 0; i < 12; i++) {
            float side = i % 2 == 0 ? 1 : -1, k = i / 2, x = k < 2 ? 1.5f + 2 * k : 4.4f, z = k < 2 ? 13.3f : 12 - 2.3f * (k - 2), long1 = k == 1 ? 3.6f : k == 0 ? 2.4f : 2.2f - 0.18f * k;
            plain(mul(top, place(side * x * P, 0.2f * P, z * P, 0.1f, side * 0.08f, 0)), -0.45f, -long1, -0.45f, 0.45f, 0.5f, 0.45f, Hide.PLATE + 3);
            plain(mul(jaw, place(side * (x - 0.3f) * P, -0.2f * P, (z - 1.5f) * P, 0.1f, side * -0.08f, 0)), -0.4f, -0.3f, -0.4f, 0.4f, long1 * 0.85f, 0.4f, Hide.PLATE + 3);
        }
        for (int i = 0; i < 2; i++) {
            float side = i == 0 ? 1 : -1, n = i;
            box(Skin.GILL, mul(head, place(side * 5.9f * P, 0.4f * P, -3 * P, 0, i * PI, side * -(0.3f + 0.5f * gape + 0.08f * breath))), 0, VEINS | THIN);
            // Довгі вуса від носа й коротші з підборіддя
            soft(Skin.BARB, 2, 6, 0, VEINS, z -> {
                float t = z / 14;
                return mul(top, place((side * (4.6f + 7.5f * sin(t * 1.5f))) * P, (1 - 2.5f * t + 1.9f * t * sin(time * 0.09f - t * 3 + n)) * P, (11.5f - 15 * t * t + 5 * t) * P, 0.2f, 0, side * (1.2f + 1.5f * t)));
            });
            soft(Skin.BARB, 2, 4, 0, VEINS, z -> {
                float t = z / 14;
                return mul(jaw, place((side * (1.8f + 2 * t)) * P, (-3 - 6.5f * t) * P, (10 - 4 * t + 1.5f * t * sin(time * 0.12f - t * 2 + n * 2)) * P, 1.2f, 0, side * 0.2f));
            });
        }
        mouth = at(head, 0, 0.2f * P, 9 * P);
        eyeA = at(top, 6.1f * P, 3.1f * P, 5.2f * P);
        eyeB = at(top, -6.1f * P, 3.1f * P, 5.2f * P);
        for (int i = 0; i < LINKS; i++) {
            float t = i / (float) LINKS, s = FROM * 0.1f + i * LINK;
            Hide.Box b = i % 2 == 0 ? Skin.LINK_A : Skin.LINK_B;
            float[] hi = frame(s, thick(t)), lo = frame(s + LINK * 1.07f, thick(t + 1f / LINKS)), mid = frame(s + LINK * 0.5f, thick(t + 0.5f / LINKS));
            float back = b.z1 * P;
            float[] far = hi.clone();
            for (int r = 0; r < 12; r += 4) hi[r + 3] -= hi[r + 2] * back;
            for (int f = 0; f < 4; f++) side(b, f, b.x0, b.y0, b.z0, b.x1, b.y1, b.z1, lo, hi, 2, 0, VEINS);
            if (i == LINKS - 1) for (int f = 4; f < 6; f++) side(b, f, b.x0, b.y0, b.z0, b.x1, b.y1, b.z1, lo, hi, 2, 0, 0);
            if (i >= 1 && i <= 3) { // пилка на хребті: складена лежить, піднята стоїть вище за людину
                float tall = (0.24f + 0.86f * fin) * (i == 2 ? 1 : i == 1 ? 0.72f : 0.8f), sway = 0.05f * sin(time * 0.2f + i);
                float[] q = mul(far, place(0, 4 * P, -7 * P, -0.35f * (1 - fin), sway, 0));
                for (int r = 0; r < 12; r += 4) {
                    q[r + 1] *= tall;
                    q[r + 2] *= 1.35f;
                }
                box(Skin.SAW, q, 0, VEINS | THIN);
            } else if (i > 3 && i < 9) box(Skin.RIB, mul(far, place(0, 3.9f * P, -8 * P, 0, 0.12f * sin(time * 0.17f - i), 0)), 0, VEINS | THIN);
            if (i < 8) for (int j = 0; j < 2; j++) { // крига, що наросла
                float h = hash(i, j, 17), x = (j == 0 ? 1 : -1) * (2.2f + 2.3f * h), w = 1.5f + 1.5f * hash(i, j, 3), tall = 0.9f + 2.1f * hash(i, j, 5);
                slab(mul(mid, place(x * P, 3.7f * P, (hash(i, j, 7) - 0.5f) * 5 * P, 0.25f * (h - 0.5f), x * -0.06f, h * 3)), -w, -0.6f, -w, w, tall, w, i * 7 + j);
            }
            if (i == 1 || i == 5) for (int j = 0; j < 2; j++) {
                float sd = j == 0 ? 1 : -1, k = i == 1 ? 1 : 0.55f, beat = sin(time * 0.16f + i) * 0.28f + dim * 0.6f * sin(time * 0.5f + j * 2);
                float[] q = mul(mid, place(sd * 4.8f * P, -2.4f * P, 1 * P, 0.15f, 0, 0));
                q = mul(q, place(0, 0, 0, 0, sd * (-0.28f + beat), sd * (0.35f + 0.25f * beat)));
                for (int r = 0; r < 12; r += 4) {
                    q[r] *= k * sd;
                    q[r + 1] *= k;
                    q[r + 2] *= k;
                }
                box(Skin.PADDLE, q, 0, VEINS | THIN);
            }
        }
        float end = FROM * 0.1f + LINKS * LINK;
        box(Skin.TAIL, mul(frame(end - 0.15f, 0.72f), place(0, 0, 0, 0, 0, 0.3f * sin(time * 0.22f - 5) + 0.6f * dim * sin(time * 0.5f))), 0, VEINS | THIN);
        if (wet > 0.02f) for (int i = 0; i < many(26); i++) { // вода збігає з нього струмками
            float t = wrap(time * (0.035f + 0.02f * hash(i, 1, 3)) + hash(i, 2, 3)), s = (end + 1) * hash(i, 4, (int) (time * 0.03f + hash(i, 2, 3)));
            float[] p = spine.at(s);
            float w = 0.5f * thick(s / end);
            drop(p[0] + (hash(i, 5, 9) - 0.5f) * 2 * w, p[1] + 0.1f - 2.1f * t * t, p[2] + (hash(i, 6, 9) - 0.5f) * 2 * w, 0, 0.35f + 0.5f * t, 0, 1.3f * wet * (0.4f + hash(i, 7, 2)) * (1 - 0.6f * t), i % 3 == 0);
        }
    }
}
