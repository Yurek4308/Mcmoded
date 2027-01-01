package ua.shadowself.client;

/**
 * Слідопит на каркасі мурахоїда: важкі плечі, пазурі, підібгані всередину, довгий ніс, що ходить над самою землею, і хвіст-віник,
 * який замітає його власні сліди. Очей немає. Чиста математика.
 */
final class Snout extends Brush {
    static final class Skin extends Hide {
        private static final Sheet SHEET = new Sheet();
        static final Box BODY = SHEET.box(-5, -5.5f, -5, 10, 11, 21), MANE = SHEET.box(-1.5f, 0, -5, 3, 5, 21), HEAD = SHEET.box(-2.75f, -3, -1, 5.5f, 5.5f, 7), NOSE = SHEET.box(-1.6f, -1.6f, 0, 3.2f, 3.2f, 13), TIP = SHEET.box(-1.9f, -1.7f, 0, 3.8f, 3.4f, 2);
        static final Box EAR = SHEET.box(-1, 0, -0.5f, 2, 3, 1), UPPER = SHEET.box(-2.5f, -8, -2.5f, 5, 10, 5), FORE = SHEET.box(-2.75f, -7.5f, -2.75f, 5.5f, 8.5f, 5.5f), THIGH = SHEET.box(-2.75f, -8, -3.25f, 5.5f, 10, 6.5f), SHIN = SHEET.box(-2, -7, -2, 4, 8, 4), FOOT = SHEET.box(-2.25f, -1.8f, -2, 4.5f, 1.8f, 6.5f);
        static final Box TAIL = SHEET.box(-2, -6.5f, -24, 4, 11, 24), PLAIN = SHEET.box(-4, -4, -4, 8, 8, 8);

        Skin() {
            super(SNOUT);
            grain(PLAIN);
            flow(0);
        }

        /** Довга шерсть: пасма вздовж тіла, поміж них темрява. */
        private int hair(int f, int u, int v, float x, float y, float z, float up, int seed) {
            int a = Math.round(z * 1.1f), b = f == TOP || f == BOTTOM ? Math.round(x * 2) : Math.round(y * 1.3f + z * 0.35f);
            float lock = hash(b, a / 5 + seed, f == TOP ? 3 : 4), wave = 0.5f * sin(z * 0.45f + y * 0.6f - time * 0.03f);
            return Math.max(0, Math.min(4, Math.round(0.35f + 1.9f * up + (lock - 0.5f) * 2 + wave * 0.7f)));
        }

        @Override
        void flow(float time) {
            this.time = time;
            paint(BODY, (f, u, v, x, y, z) -> {
                float q = (z + 5) / 21, h = (y + 5.5f) / 11, d = h - (1.02f - (q - 0.4f) * 1.72f); // чорна смуга через плече у світлій облямівці
                if (f != BOTTOM && f != BACK && q > 0.3f) {
                    if (Math.abs(d) < 0.17f) return hash(u, v, 5) > 0.85f ? 1 : 0;
                    if (Math.abs(d) < 0.28f) return hash(u, v, 6) > 0.25f ? 5 : 4;
                }
                return f == BOTTOM ? 0 : hair(f, u, v, x, y, z, f == TOP ? 1 : 0.25f + 0.6f * h, 2);
            });
            paint(MANE, (f, u, v, x, y, z) -> {
                if (f == BOTTOM) return -1;
                float tooth = hash(f < TOP ? u : v, 3, 11) * 3.4f + 0.8f * sin(z * 0.9f);
                if (f != TOP && y > 1.4f + tooth || f == TOP && tooth < 3.6f) return -1;
                return y > tooth ? 4 : hash(u, v, 9) > 0.6f ? 2 : 1;
            });
            paint(HEAD, (f, u, v, x, y, z) -> {
                if (f < TOP && z > 1.6f && z < 4.8f && Math.abs(y - 0.4f) < 0.8f) return Math.round(z * 2) % 3 == 0 ? 0 : 5; // замість ока зашита риска
                return hair(f, u, v, x, y, z, f == TOP ? 0.9f : 0.45f + y * 0.08f, 7);
            });
            paint(NOSE, (f, u, v, x, y, z) -> {
                if (f == TOP && u == 1 && z > 1) return sin(z * 0.75f + time * 0.16f) > 0.62f ? GLOW + 1 : sin(z * 0.75f + time * 0.16f) > 0.1f ? GLOW : 3; // запах біжить до голови
                return f == BOTTOM ? 1 : hair(f, u, v, x, y, z, f == TOP ? 1 : 0.6f, 9);
            });
            paint(TIP, (f, u, v, x, y, z) -> f == FRONT ? v == 1 && (u == 0 || u == 3) ? GLOW + 2 : v == 2 && (u == 0 || u == 3) ? GLOW + 1 : 0 : f == TOP ? 2 : 1);
            paint(EAR, (f, u, v, x, y, z) -> v == 0 && f != TOP && u == 0 ? -1 : f == FRONT ? 3 : 1);
            paint(UPPER, (f, u, v, x, y, z) -> hair(f, u, v, x, y, z, 0.75f + y * 0.04f, 12));
            paint(FORE, (f, u, v, x, y, z) -> v == 4 && f != TOP && f != BOTTOM ? 0 : v >= 2 && f != BOTTOM ? hash(u, v, f) > 0.3f ? 5 : 4 : hair(f, u, v, x, y, z, 0.7f, 13)); // білі манжети
            paint(THIGH, (f, u, v, x, y, z) -> hair(f, u, v, x, y, z, 0.55f + y * 0.05f, 14));
            paint(SHIN, (f, u, v, x, y, z) -> hair(f, u, v, x, y, z, 0.35f, 15));
            paint(FOOT, (f, u, v, x, y, z) -> f == FRONT ? u % 2 == 0 ? PLATE + 1 : 0 : 1);
            paint(TAIL, (f, u, v, x, y, z) -> { // віник: довгі пасма висять униз і стеляться назад
                float back = -z / 24, hem = -7 + 3.4f * hash(f < TOP ? u : v, 3, 21) * (0.3f + 0.9f * back), top = 4.5f - 3.4f * hash(f < TOP ? u : v, 5, 23) * back;
                if (f == BOTTOM || f < TOP && (y < hem || y > top) || f == TOP && back > 0.45f && hash(v, 7, 24) > 0.45f || f == BACK && hash(u, v, 25) > 0.4f || f == FRONT) return -1;
                float lock = hash(Math.round(z * 1.2f + y * 0.7f), 2, 26);
                return lock > 0.86f ? 5 : lock > 0.6f ? 3 : lock > 0.3f ? 2 : y < hem + 1.5f ? 3 : 1;
            });
        }
    }

    /** Крок, розмах, біг; нюшить; погляд; став дибки; лапи: -1 занесені, 0 розведені, 1 зімкнулись; рве землю; у стрибку; розгублений; мете хвостом; хекає. */
    float step, stride, run, sniff, yaw, pitch, rear, arms, dig, air, lost, sweep, pant;
    int seed;
    /** Кінчик носа й долоні: від ніг, у блоках. */
    float[] nose = {0, 0.2f, 1.8f};
    final float[][] hands = new float[2][];

    Snout(float time) {
        super(Hide.FUR[Hide.SNOUT], Hide.LIGHT[Hide.SNOUT], Hide.STEEL[Hide.SNOUT], Skin.PLAIN);
        this.time = time;
    }

    void draw(Cast cast, Drops drip) {
        c = cast;
        drops = drip;
        float breath = sin(time * (0.075f + 0.12f * pant) + seed), up = smooth(rear), flat = 1 - up, gait = step, bob = 0.5f * stride * Math.abs(sin(gait)) + 1.6f * run * Math.max(0, sin(gait * 1));
        float tilt = -1.12f * up + 0.05f * stride * sin(gait * 2) * flat + 0.2f * run * sin(gait) * flat - 0.5f * air + 0.12f * dig * flat, roll = 0.05f * stride * sin(gait) * flat;
        float high = 12.6f + bob + 0.25f * breath + 5 * Math.abs(air) + 1.2f * up - 1.4f * dig * flat, back = (-8 + 3 * up) * P;
        float[] root = place(0, high * P, back, tilt, roll, 0);
        float curve = 0.10f + 0.10f * run * cos(gait) + 0.34f * up + 0.1f * dig, sway = 0.10f * stride * sin(gait) * flat + 0.05f * lost * sin(time * 0.13f);
        Frame spine = z -> mul(root, place(0, 0, 0, curve * z / 16, 0, sway * z / 16));
        soft(Skin.BODY, 2, 5, 0.12f * breath, VEINS, spine);
        soft(Skin.MANE, 2, 5, 0, THIN, z -> mul(spine.at(z), place(0, 5 * P, 0, 0, 0.12f * sin(time * 0.07f + z * 0.2f), 0)));
        // Голова: ніс майже торкається землі й ходить із боку в бік
        float swing = sniff * (0.34f * sin(time * 0.17f + seed) + 0.1f * sin(time * 0.41f)) + lost * 0.75f * sin(time * 0.11f + seed), level = -tilt - curve;
        float[] from = at(spine.at(15), 0, 0.8f * P, 14.5f * P);
        // Кут голови рахується від землі: кінчик носа лягає рівно на слід, а не крізь нього
        float above = mix(0.42f, 0.2f, sniff) + 0.05f * sin(time * 0.29f) * sniff, floor = (float) Math.asin(clamp((from[1] - above) / 1.3f)) - 0.05f;
        float down = mix(Math.max(0.1f, floor) * (1 - 0.95f * lost) - 0.35f * lost, 0.05f, up) + pitch * 0.4f * (1 - sniff) + 0.02f * breath;
        float[] neck = mul(mul(spine.at(15), place(0, 0.8f * P, 14.5f * P, level + down, 0.1f * lost * sin(time * 0.2f), 0)), place(0, 0, 0, 0, 0, yaw + swing));
        box(Skin.HEAD, neck, 0, VEINS);
        // Під рилом друга паща: щелепа, якої в такого звіра не мало б бути
        float bite = clamp(0.1f + 0.05f * breath + 0.85f * up + 0.5f * pant * Math.max(0, sin(time * 0.35f)) + 0.6f * Math.abs(air) + 0.5f * dig);
        float[] jaw = mul(neck, place(0, -2.7f * P, 0.6f * P, 0.12f + 0.75f * bite, 0, 0));
        plain(mul(neck, place(0, -2.8f * P, 0.8f * P, 0, 0, 0)), -2.1f, -0.15f, 0, 2.1f, 0.2f, 7, 0);
        plain(jaw, -2.2f, -1.5f, 0, 2.2f, -0.2f, 7.2f, 1);
        plain(jaw, -1.7f, -0.25f, 0.4f, 1.7f, -0.1f, 6.6f, Hide.GLOW);
        for (int s = -1; s <= 1; s += 2) {
            float[] gum = mul(jaw, place(s * 2 * P, 0, 3.6f * P, 0, 0, s * PI / 2)), lip = mul(neck, place(s * 2.2f * P, -2.5f * P, 4.4f * P, 0, 0, s * PI / 2));
            teeth(gum, -3.1f, 3.1f, -0.4f, 0, 6, 1.9f, false, Hide.PLATE + 3, 60 + s);
            teeth(lip, -3.1f, 3.1f, 0, 0.1f, 6, 1.9f, true, Hide.PLATE + 2, 64 + s);
        }
        teeth(jaw, -1.8f, 1.8f, -0.4f, 7, 4, 2.3f, false, Hide.PLATE + 3, 70);
        float curl = 0.012f + 0.01f * sin(time * 0.3f) * sniff - 0.03f * up;
        Frame trunk = z -> mul(neck, place(0, -0.9f * P, 5.6f * P, 0.06f + curl * z, 0, 0.35f * swing * z / 13));
        soft(Skin.NOSE, 2, 4, 0, VEINS, trunk);
        float[] end = mul(trunk.at(13), place(0, 0, 12.4f * P, 0.12f * sin(time * 0.9f) * Math.max(sniff, lost), 0, 0));
        // Кінець рила розкривається чотирма пелюстками, а всередині зуби
        float bloom = clamp(0.16f + 0.14f * sin(time * 0.13f + seed) + 0.2f * sniff * Math.max(0, sin(time * 0.5f)) + 0.9f * up + 0.6f * Math.abs(air) + 0.35f * Math.max(0, -arms));
        plain(end, -1.5f, -1.5f, -0.3f, 1.5f, 1.5f, 0.5f, 0);
        plain(end, -0.8f, -0.8f, 0.5f, 0.8f, 0.8f, 0.75f, Hide.GLOW + 1);
        for (int i = 0; i < 4; i++) {
            float[] petal = mul(mul(end, place(0, 0, 0, 0, i * PI / 2 + PI / 4, 0)), place(0, 1.5f * P, 0.3f * P, -0.12f - 1.25f * bloom, 0, 0));
            plain(petal, -1.5f, -0.3f, 0, 1.5f, 0.35f, 2.6f, 3);
            plain(petal, -1, -0.25f, 2.6f, 1, 0.3f, 4, 2);
            plain(petal, -1.15f, -0.45f, 0.2f, 1.15f, -0.3f, 3.2f, 5);
            for (int k = 0; k < 4; k++) plain(mul(petal, place((k % 2 == 0 ? -0.7f : 0.7f) * P, -0.4f * P, (0.9f + 0.85f * k) * P, 0.3f, 0, 0)), -0.22f, -1.2f, -0.22f, 0.22f, 0, 0.22f, Hide.PLATE + 3);
        }
        nose = at(end, 0, 0, 2 * P);
        float lick = Math.max(0, sin(time * 0.21f + seed) - 0.55f) / 0.45f * (0.3f + 0.7f * sniff); // язик-стрічка куштує слід
        if (lick > 0.05f) plain(mul(end, place(0, -1.1f * P, 1.4f * P, 0.55f, 0, 0.3f * sin(time * 0.6f))), -0.35f, -0.2f, 0, 0.35f, 0.2f, 5.5f * lick, Hide.GLOW + 1);
        for (int s = -1; s <= 1; s += 2) box(Skin.EAR, mul(neck, place(s * 2.1f * P, 1.9f * P, 0.2f * P, -0.5f - 0.5f * run + 0.35f * lost, -s * (0.35f + 0.12f * sin(time * 0.23f + s)), s * 0.3f)), 0, 0);
        for (int i = 0; i < 4; i++) leg(root, spine, i, up, flat);
        // Хвіст-віник
        float w = 0.5f * sweep * sin(time * 0.14f + seed) + 0.16f * stride * sin(gait - 1), droop = -0.4f + 1.15f * up + 0.25f * run - 0.3f * tilt * flat + 0.3f * Math.abs(air);
        soft(Skin.TAIL, 2, 6, 0, THIN, z -> {
            float t = -z / 24;
            return mul(root, place(0, (0.5f + 2 * t * t * (1 - up)) * P, -4.4f * P, droop * (0.55f + 0.45f * t), 0.05f * sin(time * 0.05f), w * (0.3f + 0.9f * t)));
        });
        int n = many(9);
        for (int i = 0; i < n; i++) { // з черева й з носа крапле
            float t = wrap(time * (0.019f + 0.01f * hash(i, 2, 3)) + hash(i, 1, seed)), hang = clamp(t / 0.35f), fall = Math.max(0, t - 0.35f) * 22;
            boolean tip = i % 4 == 0;
            float[] q = tip ? at(end, 0, -1.6f * P, 1.2f * P) : at(root, (hash(i, 5, seed) - 0.5f) * 8 * P, -5.5f * P, (hash(i, 6, seed) * 18 - 4) * P);
            float y = q[1] - fall * fall * 0.007f;
            if (y > 0.04f) drop(q[0], y, q[2], 0, fall > 0 ? Math.min(0.12f, 0.02f + 0.012f * fall) : 0.045f * hang, 0, (tip ? 0.5f : 0.65f) * smooth(hang * 1.5f), tip);
        }
    }

    private void leg(float[] root, Frame spine, int i, float up, float flat) {
        boolean front = i < 2;
        float side = i % 2 == 0 ? 1 : -1, ph = step + (front == (side > 0) ? 0 : PI) * (1 - run) + run * (front ? 0.35f * side : PI + 0.3f * side), far = (4.6f + 4.5f * run) * stride;
        float lift = Math.max(0, cos(ph)) * stride * (2.6f + 2 * run), go = sin(ph) * far;
        float[] hip = front ? at(spine.at(12.5f), side * 3.7f * P, -1.5f * P, 12.5f * P) : at(root, side * 3.5f * P, -1.5f * P, 0);
        float whole = front ? 8 + 7.5f : 8 + 7, low = front ? 2 : 1.8f;
        float[] foot = {side * (front ? 4.4f : 4.2f) * P, (low + lift) * P, hip[2] + (go + (front ? 0.8f : -0.4f)) * P};
        float claw = 0;
        if (front) {
            // Дибки: лапи розкинуто, тоді вони змикаються; рве землю: гребуть по черзі
            float high = Math.max(0, -arms), shut = Math.max(0, arms), wave = 0.6f * sin(time * 0.12f + side);
            float[] wide = {side * 14.5f * P, hip[1] + (5 + wave) * P, hip[2] + 7 * P}, raised = {side * 8 * P, hip[1] + 13 * P, hip[2] + 3 * P}, hug = {side * 1.6f * P, hip[1] - 1.5f * P, hip[2] + 13.5f * P};
            float[] reach = mix(mix(wide, raised, high), hug, shut);
            foot = mix(foot, reach, up);
            if (dig > 0) {
                float w = time * 0.9f + (side > 0 ? 0 : PI);
                foot = mix(foot, new float[]{side * 3.2f * P, (1.5f + 5 * Math.max(0, cos(w))) * P, hip[2] + (6 + 5.5f * sin(w)) * P}, dig * flat);
            }
            claw = Math.max(Math.max(up, dig), Math.abs(air));
        } else foot[2] += 1.5f * up * P;
        if (air != 0) foot = mix(foot, new float[]{foot[0] * 1.15f, hip[1] - (front ? 5 : 8) * P, hip[2] + (front ? 11 : -8) * P}, Math.abs(air));
        float upper = 8 * P, lower = (whole - 8) * P;
        float[] k = bend(new float[]{hip[1], hip[2]}, new float[]{foot[1], foot[2]}, upper, lower, front ? -1 : 1);
        float open = front ? up : 0;
        float[] knee = {mix((hip[0] + foot[0]) / 2, hip[0] + (foot[0] - hip[0]) * 0.55f + side * 1.5f * P, open), k[0], k[1]};
        box(front ? Skin.UPPER : Skin.THIGH, rod(hip, knee, hip, upper, 0), 0, VEINS);
        float[] m = rod(knee, foot, knee, lower, 0);
        box(front ? Skin.FORE : Skin.SHIN, m, 0, VEINS);
        if (!front) {
            box(Skin.FOOT, place(foot[0], foot[1], foot[2], 0.5f * lift / 3 * (1 - up), 0, side * 0.12f), 0, 0);
            return;
        }
        hands[i] = foot;
        for (int t = -1; t <= 1; t++) { // пазурі: на ходу підібгані під долоню, у бою - гаки
            float big = t == 0 ? 1.15f : 0.9f, tuck = mix(2.15f, 0.18f, claw), hook = mix(0.9f, 0.55f, claw);
            float[] a = mul(m, place(t * 1.75f * P, (-lower / P + 0.4f) * P, mix(1.2f, 0.6f, claw) * P, -tuck, 0, 0));
            plain(a, -0.75f, -4 * big, -0.75f, 0.75f, 0.4f, 0.75f, Hide.PLATE + 1);
            a = mul(a, place(0, -3.8f * big * P, 0, -hook, 0, 0));
            plain(a, -0.55f, -3.4f * big, -0.55f, 0.55f, 0.3f, 0.55f, Hide.PLATE + 2);
            a = mul(a, place(0, -3.2f * big * P, 0, -hook * 0.8f, 0, 0));
            plain(a, -0.32f, -2.4f * big, -0.32f, 0.32f, 0.2f, 0.32f, Hide.PLATE + 3);
        }
    }
}
