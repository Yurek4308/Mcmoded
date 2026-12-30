package ua.shadowself.client;

/**
 * Сліпий: горбань на довгих руках, що ходить на кулаках. Замість очей гладкий камінь, зате вуха завбільшки з голову.
 * Сидячи, він просто брила серед печери. Чиста математика.
 */
final class Giant extends Brush {
    static final class Skin extends Hide {
        private static final Sheet SHEET = new Sheet();
        static final Box CHEST = SHEET.box(-10, -8, -7, 20, 16, 14), HIPS = SHEET.box(-7, -6, -6, 14, 12, 11), HEAD = SHEET.box(-6, -3, -3, 12, 10, 12), JAW = SHEET.box(-5.5f, -3, 0, 11, 3, 9);
        static final Box[] EAR = {SHEET.box(0, -6, -0.5f, 13, 15, 1), SHEET.box(-13, -6, -0.5f, 13, 15, 1)};
        static final Box UPPER = SHEET.box(-4, -17, -4, 8, 17, 8), FORE = SHEET.box(-4.5f, -19, -4.5f, 9, 19, 9), FIST = SHEET.box(-5.5f, -6, -5.5f, 11, 7, 11), PAD = SHEET.box(-5.5f, -4, -5.5f, 11, 7, 11);
        static final Box THIGH = SHEET.box(-4.5f, -11, -4.5f, 9, 12, 9), SHIN = SHEET.box(-4, -10, -4, 8, 10, 8), FOOT = SHEET.box(-4.5f, -3, -4, 9, 3, 12), FINGER = SHEET.box(-1.5f, -6, -1.5f, 3, 6, 3);
        static final Box SLAB = SHEET.box(-4, -4, -4, 8, 8, 8);
        /** Як гаряче у вухах: що голосніше, то світліше. */
        float hear;

        Skin() {
            super(BLIND);
            grain(SLAB);
            flow(0);
        }

        /** Кірка: лежить згори латками, а в тріщинах між ними тьмяно світить. */
        private int crust(int f, float x, float y, float z, float much, int seed) {
            int i = (int) Math.floor((x + 40) / 3 + 0.35 * sin(y * 0.9f + seed)), j = (int) Math.floor((y + 40) / 3 + 0.35 * sin(z * 0.8f + seed)), k = (int) Math.floor((z + 40) / 3 + 0.35 * sin(x * 0.7f + seed));
            float h = hash(i * 7 + k, j, seed) + much + (f == TOP ? 0.35f : f == BOTTOM ? -0.6f : 0);
            if (h < 0.62f) return liquid(f, x, y, z, 0.35f + 0.25f * much, -0.35f, 0.012f, seed);
            float in = Math.min(Math.min(wrap((x + 40) / 3 + 0.35f * sin(y * 0.9f + seed)), wrap((y + 40) / 3 + 0.35f * sin(z * 0.8f + seed))), wrap((z + 40) / 3 + 0.35f * sin(x * 0.7f + seed)));
            if (in < 0.16f && f != TOP) return hash(i, j + k, seed + 5) > 0.95f ? GLOW : 1;
            float up = f == TOP ? 0.9f : 0.25f + 0.05f * y;
            return PLATE + Math.max(0, Math.min(3, Math.round(0.45f + up + (hash((int) Math.floor(x / 2 + 40), (int) Math.floor(y / 2 + 40), (int) Math.floor(z / 2 + 40) + seed) - 0.5f) * 0.9f + (hash(i, j, k) - 0.5f) * 1.3f)));
        }

        private static float wrap(float v) {
            return v - (float) Math.floor(v);
        }

        @Override
        void flow(float time) {
            this.time = time;
            paint(CHEST, (f, u, v, x, y, z) -> crust(f, x, y, z, 0.28f + 0.035f * y - (f == FRONT ? 0.25f : 0), 3));
            paint(HIPS, (f, u, v, x, y, z) -> crust(f, x, y, z, 0.02f * y, 11));
            paint(PAD, (f, u, v, x, y, z) -> f == BOTTOM ? 1 : v == b(PAD, f) - 1 && f != TOP ? PLATE : crust(f, x, y, z, 0.7f, 17));
            paint(UPPER, (f, u, v, x, y, z) -> liquid(f, x, y, z, 0.3f + y / 40, 0, 0.03f, 21));
            paint(FORE, (f, u, v, x, y, z) -> crust(f, x, y, z, -0.12f - 0.022f * y - (f == BACK ? 0.3f : 0), 23));
            paint(FIST, (f, u, v, x, y, z) -> f == BOTTOM ? 1 : crust(f, x, y, z, 0.45f, 29));
            paint(FINGER, (f, u, v, x, y, z) -> v > 3 ? PLATE + 2 : v > 1 ? PLATE + 1 : 2);
            paint(THIGH, (f, u, v, x, y, z) -> liquid(f, x, y, z, 0.35f + y / 34, 0, 0.03f, 31));
            paint(SHIN, (f, u, v, x, y, z) -> crust(f, x, y, z, -0.1f, 37));
            paint(FOOT, (f, u, v, x, y, z) -> f == FRONT ? u % 3 == 1 ? 1 : PLATE + 2 : f == BOTTOM ? 0 : crust(f, x, y, z, 0.3f, 41));
            paint(HEAD, (f, u, v, x, y, z) -> {
                float ax = Math.abs(x);
                if (f == BOTTOM) return 1;
                if (f == FRONT) {
                    // Де мали бути очі, суцільний камінь із кривою тріщиною
                    if (y > 0.4f && y < 5) return Math.abs(y - 2.7f - 0.7f * sin(x * 1.1f)) < 0.55f && ax < 4.6f ? 1 : PLATE + (hash(u / 2, v / 2, 7) > 0.4f ? 3 : 2);
                    if (v == 9) return u % 2 == 0 ? PLATE + 3 : 0; // верхні зуби
                    if (v == 8) return 1;
                    if (ax < 1.1f && y < 1 && y > -1.5f) return v == 7 ? 0 : PLATE + 1; // ніздрі
                    return PLATE + (v == 0 ? 3 : hash(u / 2, v, 7) > 0.35f ? 2 : 1);
                }
                if (f < TOP && v >= 8) return v == 9 && z > 1 ? u % 2 == 0 ? PLATE + 3 : 0 : 1;
                if (f < TOP && y < 1.5f && z < 2.5f) return liquid(f, x, y, z, 0.4f, 0, 0.02f, 43);
                return PLATE + (f == TOP ? (Math.abs(x + 0.8f * sin(z)) < 0.7f ? 0 : hash(u / 2, v / 2, 9) > 0.4f ? 3 : 2) : hash(u / 2, v / 2, 13) > 0.5f ? 2 : 1);
            });
            paint(JAW, (f, u, v, x, y, z) -> f == TOP ? u == 0 || u == 10 || v == 0 ? (u + v) % 2 == 0 ? PLATE + 3 : 1 : v < 6 ? 3 : 1 : f == BOTTOM ? 1 : v == 0 ? 2 : crust(f, x, y * 2, z, 0.15f, 47));
            for (int s = 0; s < 2; s++) paint(EAR[s], (f, u, v, x, y, z) -> ear(f, Math.abs(x), y));
        }

        private static int b(Box b, int f) {
            return b.tall(f);
        }

        /** Вухо: перетинка на трьох жилах, по якій пробігає почуте. */
        private int ear(int f, float x, float y) {
            float edge = 12.2f - 0.055f * sq(y - 3) - (hash(Math.round(y), 3, 5) > 0.72f ? 1.4f : 0), low = -5.2f + 0.028f * sq(x - 5) + (x > 9 ? 0.6f * (x - 9) : 0);
            if (x > edge || y < low || y > 8.6f - 0.07f * sq(x - 6.5f)) return -1;
            if (f != FRONT && f != BACK) return PLATE + 1;
            float a = (float) Math.atan2(y - 0.2f, x + 1.5f), r = (float) Math.sqrt(sq(x + 1.5f) + sq(y - 0.2f));
            boolean rib = Math.abs(a - 0.62f) * r < 0.62f || Math.abs(a - 0.12f) * r < 0.62f || Math.abs(a + 0.36f) * r < 0.62f;
            if (f == BACK) return rib ? PLATE + 2 : x > edge - 1.2f ? PLATE + 1 : hash(Math.round(x), Math.round(y), 19) > 0.75f ? 4 : 3;
            if (rib) return PLATE + (r > 6 ? 3 : 2);
            float wave = sin(r * 1.15f - time * 0.35f); // кола йдуть від слуху до краю
            if (r < 3.4f) return hear > 0.3f ? GLOW + 2 : r < 2.4f ? 0 : GLOW + 1;
            if (wave > 0.92f - 1.3f * hear) return hear > 0.55f && wave > 0.6f ? GLOW + 1 : GLOW;
            return x > edge - 1.2f ? PLATE + 1 : r < 5 ? 2 : hash(Math.round(x), Math.round(y), 23) > 0.7f ? 5 : 4;
        }
    }

    /** Кроки: де в циклі й наскільки широкі; біг. Голова: куди повернута. */
    float step, stride, run, yaw, pitch;
    /** Вуха: наскільки розгорнуті ліве й праве; скільки в них світла; притиснуті. */
    float left = 0.35f, right = 0.35f, hear, flat;
    /** Сидить брилою; підніс кулаки; ударив; махнув (від -1 до 1) і скільки в тому сили; мацає довкола; рот; затулив вуха; тримає когось біля вуха. */
    float sit, rear, slam, sweep, swing, grope, gape, deaf, hold;
    int seed;

    Giant(float time) {
        super(Hide.FUR[Hide.BLIND], Hide.LIGHT[Hide.BLIND], Hide.STEEL[Hide.BLIND], Skin.SLAB);
        this.time = time;
    }

    private static float[] v(float x, float y, float z) {
        return new float[]{x * P, y * P, z * P};
    }

    private static float[] size(float x, float y, float z) {
        return new float[]{x, 0, 0, 0, 0, y, 0, 0, 0, 0, z, 0};
    }

    /** Лікоть чи коліно: дотягується від a до b двома кістками й згинається в бік way. */
    private static float[] elbow(float[] a, float[] b, float up, float low, float[] way) {
        float[] d = {b[0] - a[0], b[1] - a[1], b[2] - a[2]};
        float far = (float) Math.sqrt(sq(d[0]) + sq(d[1]) + sq(d[2])) + 1e-5f, whole = (up + low) * 0.998f, along = far >= whole ? far * up / (up + low) : (up * up - low * low + far * far) / (2 * far), off = far >= whole ? 0.004f : (float) Math.sqrt(Math.max(0, up * up - along * along));
        for (int i = 0; i < 3; i++) d[i] /= far;
        float k = way[0] * d[0] + way[1] * d[1] + way[2] * d[2];
        float[] w = {way[0] - d[0] * k, way[1] - d[1] * k, way[2] - d[2] * k};
        norm(w);
        return new float[]{a[0] + d[0] * along + w[0] * off, a[1] + d[1] * along + w[1] * off, a[2] + d[2] * along + w[2] * off};
    }

    void draw(Cast cast, Drops drip) {
        c = cast;
        drops = drip;
        float breath = sin(time * (0.055f + 0.05f * run) + seed), up = 1 - sit, w = stride * up;
        float bob = w * (0.9f + 1.4f * run) * Math.abs(cos(step)), roll = 0.05f * w * sin(step), high = 26.5f + bob + 0.4f * breath + 9 * rear * (1 - slam) - 6 * slam - 18 * sit - 2.5f * grope + 1.5f * hold;
        // Нахил спини: від землі до неба, коли заносить кулаки
        float tilt = 0.52f - 0.95f * rear * (1 - slam) + 0.42f * slam + 0.14f * grope + 0.1f * run + 0.28f * sit - 0.12f * deaf - 0.22f * hold + 0.02f * breath;
        float[] hips = place(0, high * P, (-6 + 3 * sit) * P, tilt * 0.35f, roll, 0.06f * w * sin(step) + 0.3f * sweep * swing);
        float[] chest = mul(hips, place(0, (9.5f - 2 * sit) * P, (6.5f + 1.5f * grope) * P, tilt * 0.65f, -1.6f * roll, 0.10f * w * sin(step) + 0.55f * sweep * swing));
        box(Skin.HIPS, hips, 0, VEINS);
        box(Skin.CHEST, chest, 0.22f * breath, VEINS);
        // Горб: каміння, що наросло, поки він сидів
        float[][] stones = {{-5, 9, -3, 4.2f, 5, 0.25f, 0.2f}, {3.5f, 9.5f, -4, 5, 7.5f, -0.35f, -0.15f}, {-1, 9.5f, 2.5f, 3.4f, 4.5f, 0.1f, 0.05f}, {7.5f, 8.5f, 1.5f, 3, 4, -0.2f, -0.4f}, {-8, 8, 2, 2.6f, 5, 0.2f, 0.45f}, {0, 8, -7, 3.6f, 4, -0.8f, 0.1f}};
        for (int i = 0; i < stones.length; i++) {
            float[] s = stones[i], m = mul(chest, place(s[0] * P, s[1] * P, s[2] * P, s[5], s[6], 0.5f * i));
            slab(m, -s[3] / 2, -2, -s[3] / 2, s[3] / 2, s[4] * 0.6f, s[3] / 2, i);
            slab(m, -s[3] * 0.32f, s[4] * 0.6f, -s[3] * 0.32f, s[3] * 0.32f, s[4], s[3] * 0.32f, i + 9);
        }
        // Голова висить низько поперед плечей і весь час прислухається то одним, то іншим вухом
        float calm = 1 - Math.max(Math.max(deaf, slam), rear), shake = deaf * 0.32f * sin(time * 1.1f);
        float[] neck = at(chest, 0, (5 - 2 * sit) * P, (6 - 1 * sit) * P);
        float[] head = place(neck[0], neck[1] + (1.5f - 2.5f * sit - 3 * grope - 4 * slam + 2 * rear) * P, neck[2] + (7.5f + 2 * grope - 3 * sit) * P, 0.12f + 0.45f * sit - 0.45f * rear * (1 - slam) + pitch + 0.2f * deaf + 0.35f * slam - 0.12f * gape + 0.3f * grope, (0.07f * sin(time * 0.031f + seed) + 0.3f * (left - right)) * calm + 0.4f * hold, yaw + 0.12f * w * sin(step) - 0.4f * sweep * swing + shake);
        box(Skin.HEAD, head, 0, VEINS);
        slab(mul(head, place(0, 2.8f * P, 9.2f * P, 0.06f, 0.05f, 0)), -6.4f, -2.2f, -1, 1, 2.3f, 0.8f, 71); // наріст просто на очах
        slab(mul(head, place(0, 2.4f * P, 9.2f * P, -0.04f, -0.08f, 0)), 0.4f, -1.9f, -1, 6.5f, 2.6f, 0.5f, 72);
        box(Skin.JAW, mul(head, place(0, -2.6f * P, -0.2f * P, 0.06f + 0.03f * breath + 0.62f * gape, 0, 0)), 0, 0);
        for (int i = 0; i < 2; i++) {
            float side = i == 0 ? 1 : -1, open = i == 0 ? left : right, twitch = (float) Math.pow(Math.max(0, sin(time * 0.11f + i * 2.4f + seed)), 24) * 0.35f * calm;
            float back = 0.75f - 1.05f * clamp(open + twitch) + 0.75f * flat + 0.9f * deaf + 0.35f * sit;
            float big = 1 + 0.12f * open;
            box(Skin.EAR[i], mul(mul(head, place(side * 5.4f * P, 3.4f * P, 0.5f * P, 0.05f, side * (0.24f + 0.2f * open - 0.75f * flat - 0.4f * deaf - 0.5f * sit + 0.04f * breath), side * back)), size(big, big, 1)), 0, VEINS | THIN);
        }
        // Руки
        for (int i = 0; i < 2; i++) {
            float side = i == 0 ? 1 : -1, p = step + (i == 0 ? 0 : PI), lift = Math.max(0, sin(p)) * w, reach = -cos(p) * w * (9 + 8 * run);
            float[] s = at(chest, side * 11 * P, 4.5f * P, 1 * P);
            // Стоїть на кулаках
            float[] t = v(side * (15.5f - 2 * run - 7.5f * sit), 6 + lift * (5 + 5 * run), 12 + reach + (4 - i * 1.5f) * sit);
            float[] over = v(side * (7 + 3 * (1 - rear)), 66, 8), down = v(side * 5.5f, 6, 31);
            t = mix(t, over, smooth(rear * 1.15f) * (1 - slam));
            t = mix(t, down, slam);
            // Мацає: долоні ковзають по землі, то ближче, то далі
            float g = time * 0.16f + i * 2.2f + seed;
            t = mix(t, v(side * (15 + 7 * sin(g)), 4.5f + 2.5f * Math.max(0, cos(g * 1.7f)), 22 + 8 * cos(g)), grope);
            // Мах: бере одна рука, друга тримає
            if (swing > 0 && side * sweep <= 0.001f == (i == 1) | swing > 0) {
                boolean hand = sweep >= 0 == (i == 0) || true;
                if (i == which) t = mix(t, v(-side * 28 * cos((sweep * 0.5f + 0.5f) * PI) * -1, 12, 14 + 20 * sin((sweep * 0.5f + 0.5f) * PI)), swing);
            }
            t = mix(t, at3(at(head, side * 8 * P, 2.5f * P, 2 * P)), deaf);
            if (i == 1) t = mix(t, v(-20.5f, 34 + breath, 21), hold);
            float raised = Math.max(Math.max(rear * (1 - slam), deaf), i == 1 ? hold : 0);
            float[] e = elbow(s, t, 16 * P, 18 * P, new float[]{side * (0.9f + 0.6f * raised), 0.1f - 0.5f * raised + 0.6f * sit, -0.75f + 0.2f * raised});
            box(Skin.UPPER, rod(s, e, s, 16 * P, 0), 0, VEINS);
            float[] f = rod(e, t, e, 18 * P, 1.5f * P);
            box(Skin.FORE, f, 0.15f * lift, VEINS);
            box(Skin.PAD, mul(chest, place(side * 11 * P, 6.5f * P, 0.5f * P, -0.25f * rear, side * (-0.42f + 0.4f * raised), 0)), 0, VEINS);
            float grab = Math.max(i == 1 ? hold : 0, 0.8f * grope), flatHand = grope;
            float[] fist = mul(frame(t, mix(f0(f), new float[]{0, 1, 0}, Math.max(up * (1 - raised) * (1 - lift), 0) * (i == which ? 1 - swing : 1)), side), place(0, 0, 0, 0.9f * flatHand, 0, 0));
            box(Skin.FIST, fist, 0, VEINS);
            for (int k = 0; k < 4; k++) { // пальці: у кулаку сховані, а коли мацає - розчепірені
                if (grab < 0.05f) break;
                float fan = (k - 1.5f) * (0.22f + 0.1f * grope), curl = i == 1 && hold > 0.1f ? 0.95f : 0.25f + 0.2f * sin(g * 2 + k);
                box(Skin.FINGER, mul(mul(fist, place((k - 1.5f) * 2.8f * P, -2.5f * P, 4.5f * P, -1.5f + curl, 0, -fan)), size(1, 1.35f * grab, 1)), 0, 0);
            }
        }
        // Ноги короткі, коліна в боки
        for (int i = 0; i < 2; i++) {
            float side = i == 0 ? 1 : -1, p = step + (i == 0 ? PI : 0) + 0.4f, lift = Math.max(0, sin(p)) * w, reach = -cos(p) * w * (6 + 6 * run);
            float[] s = at(hips, side * 5 * P, -2 * P, 0);
            float[] t = v(side * (8 + 2 * sit), 3 + lift * 4, -5 + reach + 9 * sit + 3 * rear * (1 - slam));
            float[] e = elbow(s, t, 10 * P, 10 * P, new float[]{side * 0.55f, 0.2f, 1});
            box(Skin.THIGH, rod(s, e, s, 10 * P, 1 * P), 0, VEINS);
            box(Skin.SHIN, rod(e, t, e, 10 * P, 0.5f * P), 0, VEINS);
            box(Skin.FOOT, place(t[0], t[1], t[2], 0.5f * lift, 0, side * 0.22f), 0, 0);
        }
        int n = many(8);
        for (int i = 0; i < n; i++) { // скапує з ліктів і щелепи
            float t = wrap(time * (0.014f + 0.008f * hash(i, 3, 1)) + hash(i, 1, seed)), hang = clamp(t / 0.4f), fall = Math.max(0, t - 0.4f) * 30;
            float[] q = i % 3 == 0 ? at(head, (hash(i, 5, seed) - 0.5f) * 8 * P, -4.5f * P, 6 * P) : at(chest, (hash(i, 5, seed) - 0.5f) * 20 * P, -8 * P, (hash(i, 6, seed) - 0.4f) * 12 * P);
            float y = q[1] - fall * fall * 0.006f;
            if (y > 0.05f) drop(q[0], y, q[2], 0, fall > 0 ? Math.min(0.14f, 0.02f + 0.012f * fall) : 0.05f * hang, 0, (0.6f + 0.4f * hash(i, 7, 2)) * smooth(hang * 1.5f), i % 4 == 0);
        }
    }

    /** Котрою рукою махає: 0 - лівою, 1 - правою. */
    int which = 1;

    private static float[] at3(float[] a) {
        return a;
    }

    /** Напрям, куди дивиться верх кістки. */
    private static float[] f0(float[] m) {
        float[] y = {m[1], m[5], m[9]};
        norm(y);
        return y;
    }

    /** Осі з верхом up, передом уперед і центром у t. */
    private static float[] frame(float[] t, float[] up, float side) {
        float[] y = up.clone();
        norm(y);
        float[] z = {0, 0, 1};
        float k = y[2];
        for (int i = 0; i < 3; i++) z[i] -= y[i] * k;
        if (sq(z[0]) + sq(z[1]) + sq(z[2]) < 0.02f) z = new float[]{0, y[2] > 0 ? 1 : -1, 0.2f};
        norm(z);
        float[] x = {y[1] * z[2] - y[2] * z[1], y[2] * z[0] - y[0] * z[2], y[0] * z[1] - y[1] * z[0]};
        return new float[]{x[0], y[0], z[0], t[0], x[1], y[1], z[1], t[1], x[2], y[2], z[2], t[2]};
    }
}
