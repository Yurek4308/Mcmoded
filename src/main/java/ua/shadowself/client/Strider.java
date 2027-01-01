package ua.shadowself.client;

/** Ходульник: сухий мандрівець у лахах, на очі насунуто крислатий капелюх, за плечима мішок більший за нього, в руці ліхтар на жердині. Ноги примотані до ходуль. Чиста математика. */
final class Strider extends Brush {
    static final class Skin extends Hide {
        private static final Sheet SHEET = new Sheet();
        static final Box CHEST = SHEET.box(-4, -1, -2.5f, 8, 12, 5), TAILS = SHEET.box(-5, -13, -3, 10, 14, 6), SCARF = SHEET.box(-4.5f, -1, -4, 9, 4, 8), END = SHEET.box(-1.5f, -12, -0.5f, 3, 12, 1);
        static final Box HEAD = SHEET.box(-3.5f, 0, -3.5f, 7, 7, 7), BRIM = SHEET.box(-8, 0, -8, 16, 1, 16), CROWN = SHEET.box(-4, 0, -4, 8, 5, 8), TIP = SHEET.box(-2.5f, 0, -2.5f, 5, 5, 5);
        static final Box UP = SHEET.box(-2, -9, -2, 4, 10, 4), LOW = SHEET.box(-1.5f, -9, -1.5f, 3, 10, 3), CUFF = SHEET.box(-2.5f, -9, -2.5f, 5, 4, 5), PALM = SHEET.box(-1.5f, -3, -1.5f, 3, 4, 3);
        static final Box THIGH = SHEET.box(-2, -7, -2, 4, 8, 4), SHIN = SHEET.box(-1.5f, -7, -1.5f, 3, 8, 3), SHOE = SHEET.box(-1.5f, -1, -1.5f, 3, 2, 6), MASK = SHEET.box(-2, -2.5f, 0, 4, 5, 2);
        static final Box SACK = SHEET.box(-6.5f, -13, -11, 13, 14, 11), NECK = SHEET.box(-3, 0, -3, 6, 4, 6), LAMP = SHEET.box(-2, -6, -2, 4, 5, 4), PLAIN = SHEET.box(-4, -4, -4, 8, 8, 8);

        Skin() {
            super(STRIDE);
            grain(PLAIN);
            flow(0);
        }

        private int cloth(int u, int v, int f, int seed, float up) {
            float patch = hash(u / 4, v / 4, seed + f);
            if (patch > 0.68f && (u % 4 == 0 || v % 4 == 0)) return 5;
            return Math.max(0, Math.min(4, Math.round(0.9f + 1.5f * up + (patch > 0.68f ? 1.1f : 0) + 0.9f * (hash(u, v / 3, seed + 1) - 0.4f))));
        }

        private int burlap(int u, int v, int f, float up) {
            float patch = hash(u / 5, v / 5, f + 41);
            if (patch > 0.8f) return u % 5 == 0 || v % 5 == 0 ? PLATE + 3 : 3 + (u + v) % 2;
            return Math.max(PLATE, Math.min(PLATE + 3, PLATE + Math.round(1.1f + up + ((u + v) % 2 == 0 ? 0.45f : -0.45f) + 0.6f * (hash(u, v, f + 9) - 0.5f))));
        }

        @Override
        void flow(float time) {
            this.time = time;
            paint(CHEST, (f, u, v, x, y, z) -> f == FRONT && Math.abs(x) < 3.1f ? Math.abs(x) < 0.6f ? PLATE + 1 : v % 3 == 1 ? PLATE + 2 : 0 : cloth(u, v, f, 3, 0.6f));
            paint(TAILS, (f, u, v, x, y, z) -> {
                if (f == TOP || f == BOTTOM) return -1;
                if (f == FRONT && Math.abs(x) < 1.6f - 0.16f * y) return -1;
                float hem = -12.6f + 4 * hash(u / 2, f, 17);
                return y < hem ? -1 : y < hem + 1 ? 0 : cloth(u, v, f, 11, 0.35f);
            });
            paint(SCARF, (f, u, v, x, y, z) -> f == BOTTOM ? 0 : (v + u / 3) % 3 == 0 ? PLATE : 2);
            paint(END, (f, u, v, x, y, z) -> y < -11 + hash(u, 2, 3) * 4.6f ? -1 : v % 4 == 0 ? PLATE : 2);
            // Лице: темрява під капелюхом, дві цятки й усмішка від вуха до вуха, крізь яку світить ліхтар
            paint(HEAD, (f, u, v, x, y, z) -> {
                if (f == TOP || f == BOTTOM) return 0;
                float side = f < TOP ? 4.2f - z * 0.35f : Math.abs(x), grin = 2 + 0.07f * side * side;
                if (f != BACK && side < 5 && Math.abs(y - grin) < 1.25f) return Math.abs(y - grin) > 0.75f ? 2 : f == FRONT ? -1 : 0;
                return f == BACK ? 2 - (u + v) % 2 : hash(u, v, f) > 0.8f ? 1 : 0;
            });
            paint(MASK, (f, u, v, x, y, z) -> { // хтось ізсередини втискає лице в мішковину
                if (f == BACK) return -1;
                if (f != FRONT) return PLATE;
                float ax = Math.abs(x);
                return y > 0.3f && y < 1.7f && ax > 0.4f && ax < 1.7f ? 1 : y < -0.6f && ax < 0.9f ? 0 : ax > 1.4f && Math.abs(y) > 1.6f ? -1 : PLATE + 2;
            });
            paint(BRIM, (f, u, v, x, y, z) -> {
                float r = x * x + z * z;
                if (f > RIGHT && f < FRONT) return r > 63 - 22 * hash(u / 2, v / 2, 41) ? -1 : r > 52 ? 3 : (u * 2 + v) % 3 == 0 ? 1 : 2;
                return -1;
            });
            paint(CROWN, (f, u, v, x, y, z) -> f < TOP || f >= FRONT ? y < 1.2f ? PLATE : cloth(u, v, f, 33, 0.4f) : 2);
            paint(TIP, (f, u, v, x, y, z) -> cloth(u, v, f, 37, 0.5f));
            paint(UP, (f, u, v, x, y, z) -> cloth(u, v, f, 15, 0.7f));
            paint(LOW, (f, u, v, x, y, z) -> v > 3 + 3 * hash(u, f, 8) ? PLATE + (hash(u, v, f) > 0.6f ? 2 : 1) : cloth(u, v, f, 19, 0.5f));
            paint(CUFF, (f, u, v, x, y, z) -> f == TOP || f == BOTTOM ? 1 : v == 3 ? 5 : cloth(u, v, f, 23, 0.9f));
            paint(PALM, (f, u, v, x, y, z) -> hash(u, v, f) > 0.75f ? PLATE : PLATE + 1);
            paint(THIGH, (f, u, v, x, y, z) -> cloth(u, v, f, 27, 0.3f));
            paint(SHIN, (f, u, v, x, y, z) -> v == 2 || v == 6 ? 0 : hash(u, v, f) > 0.5f ? PLATE + 2 : PLATE + 1);
            paint(SHOE, (f, u, v, x, y, z) -> f == BOTTOM ? PLATE : hash(u, v, f) > 0.7f ? PLATE : PLATE + 1);
            paint(SACK, (f, u, v, x, y, z) -> {
                float ey = (y + 6) / 7, ex = x / 6.5f, ez = (z + 5.5f) / 5.5f; // кути підрізані, щоб не був ящиком
                float round = f < TOP ? sq(ey) * sq(ey) + sq(ez) * sq(ez) : f < FRONT ? sq(ex) * sq(ex) + sq(ez) * sq(ez) : sq(ey) * sq(ey) + sq(ex) * sq(ex);
                if (round > 1.5f) return -1;
                if (f != TOP && Math.abs(y + 3.6f - 0.3f * sin(x + z)) < 0.55f) return 4; // мотузка впоперек
                return burlap(u, v, f, f == TOP ? 0.7f : 0.1f + 0.06f * (y + 6));
            });
            paint(NECK, (f, u, v, x, y, z) -> f == BOTTOM ? -1 : v == 3 && f != TOP ? 5 : f == TOP ? PLATE : burlap(u, v, f, 0.6f));
            paint(LAMP, (f, u, v, x, y, z) -> f == TOP || f == BOTTOM ? 1 : u == 0 || u == 3 || v == 0 || v == 4 ? 2 : v == 3 || hash(u, v + (int) (time * 0.2f), 7) > 0.6f ? GLOW + 2 : GLOW + 1);
        }
    }

    /** Погляд; замах і удар; лежить; падає; пішки; хода пішки; який прийом; скільки ще цілі ходулі. */
    float yaw, pitch, wind, cut, lies, falls, foot, step, stride, side, fore;
    float[] part = {1, 1}, shake = new float[2];
    int kind, seed;
    /** Низ кожної ходулі у власних осях тіла, в блоках; null - ходулі немає. */
    float[][] tips = {{0.2f, -5, 0}, {-0.2f, -5, 0.4f}};
    float[] eyes = new float[3], lamp = new float[3];
    final float[][] cracks = new float[2][];

    Strider(float time) {
        super(Hide.FUR[Hide.STRIDE], Hide.LIGHT[Hide.STRIDE], Hide.STEEL[Hide.STRIDE], Skin.PLAIN);
        this.time = time;
    }

    void draw(Cast cast, Drops drip) {
        c = cast;
        drops = drip;
        cracks[0] = cracks[1] = null;
        float w = smooth(wind) * (1 - cut), l = smooth(lies), f = smooth(foot), breath = sin(time * 0.07f + seed), aloft = (1 - l) * (1 - f);
        float hips = mix(mix(0.5f, 13.4f - 1.2f * stride + 0.6f * Math.abs(cos(step)) * stride, f), 3.2f, l * (1 - f)) * P;
        float fling = kind == 2 || kind == 5 ? 1 : 0, whirl = kind == 1 || kind == 4 ? 1 : 0;
        float lean = (0.2f + 0.06f * sin(time * 0.05f + seed)) * aloft + 0.3f * f + 0.15f * stride - 0.5f * w * fling + 0.5f * cut * fling + (kind == 0 || kind == 3 ? 0.4f * w + 0.3f * cut : 0) * aloft;
        float twist = whirl * (-1.1f * w + 1.2f * cut) + fling * (-0.5f * w + 0.6f * cut) + 0.08f * sin(step) * stride;
        float[] low = place(0, hips, 0, lean * 0.3f + fore * (1 - l) + 1.45f * l, side * (1 - l) + 0.05f * sin(time * 0.06f) * aloft, twist * 0.4f);
        float[] top = mul(low, place(0, 1 * P, 0, lean * 0.7f - 0.35f * l + 0.12f * l * sin(time * 0.3f), 0.05f * sin(time * 0.045f + seed), twist * 0.6f));
        box(Skin.CHEST, top, 0.1f * breath, 0);
        soft(Skin.TAILS, 1, 6, 0.1f, THIN, y -> {
            float t = clamp(-y / 13), flare = 1 + 0.16f * t;
            float[] m = mul(low, place(0.7f * P * sin(time * 0.06f - t * 2 + seed) * t, 1.5f * P, (-0.4f - (1.5f + 2.5f * stride + 3 * falls) * t * (1 - l) + 0.8f * sin(time * 0.07f - t * 2.4f) * t) * P, -lean * 0.3f * t, 0, 0));
            for (int j = 0; j < 12; j += 4) {
                m[j] *= flare;
                m[j + 2] *= flare;
            }
            return m;
        });
        for (int i = 0; i < 2; i++) leg(low, i, f, l);
        sack(top, w, whirl, fling, l);
        float[] neck = mul(top, place(0, 11 * P, 0.4f * P, 0, 0, 0));
        box(Skin.SCARF, mul(neck, place(0, 0.2f * P, 0, -lean * 0.3f, 0, yaw * 0.3f)), 0.1f, 0);
        for (int i = 0; i < 2; i++) { // кінці шарфа летять за вітром
            int k = i;
            soft(Skin.END, 1, 7, 0, THIN | VEINS, y -> {
                float t = -y / 12;
                return mul(neck, place((3.2f - 1.6f * k) * P, 1 * P, (-3.6f - 0.6f * k) * P, -0.9f - 0.35f * t + 0.25f * sin(time * 0.13f - t * 4 + k) * t * 2, 0.35f + 0.25f * k + 0.2f * sin(time * 0.1f - t * 3 + k * 2), 0));
            });
        }
        float[] head = mul(neck, place(0, 1.6f * P, 0.3f * P, -lean * 0.5f + pitch - 0.9f * l + 0.35f * aloft, 0.08f * sin(time * 0.05f + seed) + 0.15f * l * sin(time * 0.4f), yaw));
        for (int j = 0; j < 3; j++) head[j * 4 + 1] *= 1.12f;
        box(Skin.HEAD, head, 0, VEINS);
        float gape = clamp(0.16f + 0.05f * breath + 0.9f * Math.max(w, cut));
        for (int s = -1; s <= 1; s += 2) {
            float[] cheek = mul(head, place(s * 3.45f * P, 0, 0, 0, 0, s * PI / 2)); // усмішка заходить аж на щоки
            teeth(cheek, s > 0 ? -3.2f : 0.6f, s > 0 ? -0.6f : 3.2f, 3.5f + 0.5f * gape, 0, 3, 1, true, Hide.PLATE + 2, 31 + s);
            teeth(cheek, s > 0 ? -3.2f : 0.6f, s > 0 ? -0.6f : 3.2f, 2.1f - 0.9f * gape, 0, 3, 1, false, Hide.PLATE + 1, 41 + s);
            plain(mul(head, place(s * (1.75f + 0.1f * s) * P, (5.1f + 0.35f * s) * P, 3.3f * P, 0, 0, 0)), -0.3f, -0.3f, 0, 0.3f, 0.3f, 0.5f, Hide.GLOW + 2); // дві цятки на різній висоті
        }
        for (int i = -1; i <= 1; i += 2) {
            teeth(head, i < 0 ? -3.3f : 0, i < 0 ? 0 : 3.3f, 2.9f + 0.5f * gape, 3.45f, 4, 1.15f, true, Hide.PLATE + 3, 20 + i);
            teeth(head, i < 0 ? -3.3f : 0, i < 0 ? 0 : 3.3f, 1.1f - 1.1f * gape, 3.45f, 4, 1.05f, false, Hide.PLATE + 2, 25 + i);
        }
        plain(head, -3.3f, 0.1f, -3.2f, 3.3f, 6.8f, 2.7f, 0);
        plain(head, -3.2f, 0.9f, 2.72f, 3.2f, 3.6f, 2.85f, Hide.GLOW); // у роті жевріє
        eyes = at(head, 0, 5 * P, 4 * P);
        float[] hat = mul(head, place(0, 5.6f * P, -0.2f * P, -0.12f + 0.03f * breath, 0.06f, 0.15f));
        float[] brim = {hat[0], hat[1], hat[2], hat[3], hat[4], hat[5], hat[6], hat[7], hat[8], hat[9], hat[10], hat[11]};
        box(Skin.BRIM, brim, 0, THIN);
        box(Skin.CROWN, mul(hat, place(0, 0.8f * P, 0, 0, 0, 0)), 0, VEINS);
        float[] tip = mul(hat, place(0, 5.4f * P, -0.5f * P, -0.3f, 0.12f, 0.3f));
        box(Skin.TIP, tip, 0, 0);
        for (int i = 0; i < 9; i++) { // з крисів звисає лахміття
            float a = i * TAU / 9, l2 = 2.5f + 4 * hash(i, 3, 71);
            plain(mul(hat, place(sin(a) * 6.6f * P, 0.3f * P, cos(a) * 6.6f * P, -0.1f * cos(a) + 0.08f * sin(time * 0.08f + i), 0.1f * sin(a) + 0.06f * sin(time * 0.07f + i * 2), 0)), -0.45f, -l2, -0.1f, 0.45f, 0.2f, 0.1f, 2 + i % 2);
        }
        arms(top, w, breath, fling, whirl, l, f);
    }

    /** На ходулях нога вирівняна вздовж жердини й примотана; пішки ступає сама. */
    private void leg(float[] low, int i, float f, float l) {
        float s = i == 0 ? 1 : -1;
        float[] hip = at(low, s * 2.3f * P, 0, 0), foot, tip = tips[i];
        boolean pole = tip != null && f < 0.5f && l < 0.5f;
        float[] way = pole ? new float[]{tip[0] - hip[0], tip[1] - hip[1], tip[2] - hip[2]} : new float[]{s * 0.05f, -1, 0};
        float len = (float) Math.sqrt(sq(way[0]) + sq(way[1]) + sq(way[2])), reach = 13 * P;
        norm(way);
        if (f >= 0.5f) {
            float ph = step + (i == 0 ? 0 : PI), swing = sin(ph) * stride, up = Math.max(0, cos(ph)) * stride;
            foot = new float[]{s * 2.6f * P, (1.5f + 3 * up) * P, hip[2] + (0.5f + 6 * swing + (i == 0 ? 1.4f : -1.4f) * (1 - stride)) * P};
        } else if (!pole && l > 0.3f) foot = at(low, s * (2.6f + 0.8f * sin(time * 0.25f + i * 2)) * P, -12.4f * P, (1.5f - 2.5f * i + 2 * sin(time * 0.3f + i * 3)) * P);
        else foot = new float[]{hip[0] + way[0] * Math.min(reach, len * 0.8f), hip[1] + way[1] * Math.min(reach, len * 0.8f), hip[2] + way[2] * Math.min(reach, len * 0.8f)};
        float[] span = {foot[0] - hip[0], foot[1] - hip[1], foot[2] - hip[2]};
        float d = (float) Math.sqrt(sq(span[0]) + sq(span[1]) + sq(span[2])), off = (float) Math.sqrt(Math.max(0.0002f, sq(6.8f * P) - sq(d / 2)));
        float[] k = {(hip[0] + foot[0]) / 2, (hip[1] + foot[1]) / 2, (hip[2] + foot[2]) / 2 + off};
        if (l > 0.3f && f < 0.5f) k = mix(k, at(low, s * 3.4f * P, -6 * P, 2.5f * P), 0.6f * l);
        box(Skin.THIGH, rod(hip, k, hip, 6.7f * P, 0), 0, 0);
        box(Skin.SHIN, rod(k, foot, k, 6.7f * P, 0), 0, 0);
        box(Skin.SHOE, pole ? mul(rod(hip, foot, foot, 99, 0), place(0, 0, 0, 0, 0, s * 0.12f)) : place(foot[0], foot[1], foot[2], l > 0.3f && f < 0.5f ? 1.3f : 0, 0, s * 0.15f), 0, THIN);
        if (!pole || len < 0.9f) return;
        // Жердина: від коліна до землі, збоку від ноги; приступка, мотузки, залізний наконечник
        float shk = shake[i] * 0.06f * sin(time * 2.6f);
        float[] m = rod(hip, tip, new float[]{hip[0] + s * 2.2f * P, hip[1], hip[2] + shk}, 99, 0);
        float end = len / P, whole = part[i], peg = Math.min(reach, len * 0.8f) / P, from = peg - 9;
        boolean broken = whole <= 0;
        float at = end - 22; // де рубають: на висоті грудей того, хто внизу
        if (at < peg + 4) at = (peg + end) / 2;
        float hinge = broken ? at : end;
        plank(m, from, hinge, i);
        plain(m, -s * 4.6f - 0.4f, -peg - 2, -1.4f, -s * 4.6f + s * 4.4f + 0.4f, -peg - 0.7f, 1.4f, Hide.PLATE + 1); // приступка
        for (int j = 0; j < 3; j++) { // не примотані: прибиті цвяхами крізь кістку
            float y = -peg + 2.6f + 2.4f * j;
            plain(m, s > 0 ? -5.4f : -1.6f, y, -0.4f, s > 0 ? 1.6f : 5.4f, y + 0.7f, 0.3f, 5);
            plain(m, s > 0 ? -6 : 5.4f, y - 0.35f, -0.75f, s > 0 ? -5.4f : 6, y + 1.05f, 0.65f, Hide.PLATE + 3);
            plain(m, s > 0 ? -3.9f : 3.2f, y - 1.6f - j, 1.55f, s > 0 ? -3.2f : 3.9f, y, 1.75f, 1);
        }
        if (broken) { // переламана: нижня половина лишилась стояти
            float[] g = mul(m, place(0, -at * P, 0, 0.5f, s * 0.35f, 0));
            plank(g, 0.5f, end - at, i + 5);
        }
        if (whole < 0.99f) { // зарубки: що ближче до кінця, то глибші й тепліші
            float deep = 1.9f * (1 - whole);
            plain(m, -1.25f, -at - 0.7f - deep, -1.25f, 1.25f, -at + 0.7f + deep * 0.5f, 1.25f, Hide.GLOW + (whole < 0.5f ? 1 : 0));
            for (int j = 0; j < 5; j++) plain(mul(m, place(0, (-at + 2 - j) * P, 0, 0.5f * (hash(j, 2, i) - 0.5f), 0.7f * (hash(j, 3, i) - 0.5f), j)), 1, -1.6f, -0.2f, 1.5f, 1.6f, 0.2f, Hide.PLATE + 3);
            cracks[i] = at(m, 0, -at * P, 0);
        }
    }

    /** Самі ходулі, вкорочені під гравця: high - де його п'яти, у блоках; від них іще нога до стегна. */
    void pair(Cast cast, Drops drip, float high) {
        c = cast;
        drops = drip;
        for (int i = 0; i < 2; i++) {
            float s = i == 0 ? 1 : -1, whole = high / P + 11.25f, lift = lift(i);
            float[] m = place(s * 0.13f, high + 11.25f * P + lift, 0, -swing(i), 0, 0);
            m = mul(m, place(s * 2.6f * P, 0, 0, 0, 0, 0));
            plank(m, 4, whole, i);
            plain(m, s > 0 ? -4.6f : -1, -13, -2, s > 0 ? 1 : 4.6f, -11.6f, 2.4f, Hide.PLATE + 1);
            for (int j = 0; j < 2; j++) plain(m, s > 0 ? -4.9f : -1.5f, -6.4f - 3.4f * j, -2.3f, s > 0 ? 1.5f : 4.9f, -5.5f - 3.4f * j, 2.3f, j == 0 ? Hide.GLOW : Hide.PLATE + 3); // ремені
        }
    }

    /** Кут ноги: спільний для ходулі й для ноги, що на ній стоїть. */
    float swing(int i) {
        return 0.34f * stride * sin(step + (i == 0 ? 0 : PI));
    }

    private float lift(int i) {
        return 0.16f * stride * Math.max(0, cos(step + (i == 0 ? 0 : PI)));
    }

    /** Жердина шматками: сучки, обручі й різне дерево. */
    private void plank(float[] m, float from, float to, int seed) {
        int n = Math.max(1, Math.round((to - from) / 9));
        for (int i = 0; i < n; i++) {
            float a = mix(from, to, i / (float) n), b = mix(from, to, (i + 1f) / n), r = 1.15f - 0.25f * (i / (float) n), x = 0.18f * sin(i * 2.3f + seed);
            plain(m, x - r, -b, -r, x + r, -a, r, Hide.PLATE + (i + seed) % 2);
            plain(m, x - r - 0.25f, -b, -r - 0.25f, x + r + 0.25f, -b + 1, r + 0.25f, i == n - 1 ? 0 : Hide.PLATE + 2);
        }
    }

    private void sack(float[] top, float w, float whirl, float fling, float l) {
        float swing = 0.06f * sin(time * 0.06f + seed) + 0.12f * sin(step * 2) * stride, spin = whirl * (0.8f * w - 1.5f * cut);
        float[] m = mul(top, place(0, 9.5f * P, -2.4f * P, 0.14f + swing + 0.25f * w * fling - 0.35f * cut * whirl, 0.05f * sin(time * 0.05f), spin));
        box(Skin.SACK, m, 0.5f, THIN);
        box(Skin.NECK, mul(m, place(0, 0.8f * P, -5 * P, -0.2f, 0.1f, 0.3f)), 0, THIN);
        for (int s = -1; s <= 1; s += 2) plain(top, s * 2.9f - 0.7f, 1, 2.3f, s * 2.9f + 0.7f, 11, 2.8f, 5); // лямки
        // Чуже добро стирчить на всі боки: ніжка стільця, рама, віник, горщик, годинник, чобіт
        for (int i = 0; i < 4; i++) { // у мішку хтось є, і не один
            float push = Math.max(0, sin(time * 0.045f + i * 1.9f + seed)), roll = 0.16f * sin(time * 0.06f + i * 2.4f);
            float[] q = i < 2 ? mul(m, place((i == 0 ? -2.8f : 2.6f) * P, (i == 0 ? -3.8f : -8.2f) * P, (-11.1f + 0.9f - 1.5f * push) * P, 0, roll, PI)) : mul(m, place((i == 2 ? 6.1f : -6.1f) * P + (i == 2 ? 1 : -1) * 1.5f * push * P, (i == 2 ? -4.4f : -7.6f) * P, -5.4f * P, 0, roll, i == 2 ? PI / 2 : -PI / 2));
            box(Skin.MASK, q, 0.2f, THIN);
        }
        for (int i = 0; i < 2; i++) { // руки тягнуться з горловини й хапають повітря
            float q = i == 0 ? 1 : -1, grab = sin(time * 0.09f + i * 2.6f + seed);
            float[] a = mul(m, place((q * 2.2f) * P, 1.5f * P, -5 * P, -0.5f - 0.18f * grab, -q * (0.5f + 0.12f * sin(time * 0.07f + i)), 0.3f * q));
            plain(a, -0.8f, -1, -0.8f, 0.8f, 7, 0.8f, Hide.PLATE + 2);
            a = mul(a, place(0, 6.8f * P, 0, 0.9f + 0.3f * grab, q * 0.3f, 0));
            plain(a, -0.7f, -0.5f, -0.7f, 0.7f, 6, 0.7f, Hide.PLATE + 2);
            a = mul(a, place(0, 6 * P, 0, 0.3f * grab, 0, 0));
            plain(a, -1, -0.5f, -0.6f, 1, 1.8f, 0.6f, Hide.PLATE + 1);
            fingers(mul(a, place(0, 1.6f * P, 0, PI, 0, PI / 2)), q, 4, 4.6f, 1, 0.55f + 0.4f * grab, 0.3f, Hide.PLATE + 2, 1);
        }
        float[] g;
        g = mul(m, place(0.5f * P, 2.6f * P, -3.4f * P, -0.2f, 0.12f, 0.1f)); // рама з краєвидом
        plain(g, -3, 0, -0.3f, 3, 5, 0.1f, 3);
        plain(g, -3.6f, -0.6f, -0.5f, -2.6f, 5.6f, 0.5f, Hide.GLOW + 1);
        plain(g, 2.6f, -0.6f, -0.5f, 3.6f, 5.6f, 0.5f, Hide.GLOW + 1);
        plain(g, -3.6f, 4.8f, -0.5f, 3.6f, 5.8f, 0.5f, Hide.GLOW + 1);
        g = mul(m, place(6.9f * P, -9.5f * P, -8 * P, swing * 2, 0.16f, 0)); // збоку торохтить казанок
        plain(g, -0.15f, -0.5f, -0.15f, 0.15f, 2.5f, 0.15f, 1);
        plain(g, -1.7f, -3.8f, -1.7f, 1.7f, -0.5f, 1.7f, 1);
        plain(g, -2, -1.1f, -2, 2, -0.3f, 2, 5);
        g = mul(m, place(-6.9f * P, -2 * P, -8 * P, swing * 2.4f, -0.16f, 0)); // а з другого боку чобіт
        plain(g, -0.15f, -0.5f, -0.15f, 0.15f, 2, 0.15f, 1);
        plain(g, -1.2f, -4.5f, -1.2f, 1.2f, -0.5f, 1.2f, 3);
        plain(g, -1.3f, -6, -1.3f, 1.3f, -4.2f, 2.6f, 2);
    }

    private void arms(float[] top, float w, float breath, float fling, float whirl, float l, float f) {
        for (int i = 0; i < 2; i++) {
            float s = i == 0 ? 1 : -1, sway = sin(step + (i == 0 ? PI : 0)) * stride * 2.4f;
            float[] root = at(top, s * 5.4f * P, 9.6f * P, 0), hand;
            if (i == 0) { // ліва тримає ліхтар на жердині
                hand = at(top, 8 * P, (4 + 0.5f * breath) * P, (7.5f + sway) * P);
                hand = mix(hand, at(top, 12 * P, 10 * P, 1 * P), Math.max(w, cut) * (1 - 0.3f * whirl));
                hand = mix(hand, at(top, 9 * P, 13 * P, 3 * P), l);
            } else { // права на лямці, а в бою лізе в мішок
                hand = at(top, -3.8f * P, (7 + 0.4f * breath) * P, 4.6f * P);
                float[] back = fling > 0 ? at(top, -6.5f * P, 15 * P, -6 * P) : whirl > 0 ? at(top, -9 * P, 8 * P, -5 * P) : at(top, -11 * P, 12 * P, 2 * P);
                float[] out = fling > 0 ? at(top, -5 * P, 9 * P, 14 * P) : whirl > 0 ? at(top, 5 * P, 6 * P, 11 * P) : at(top, -9 * P, 3 * P, 10 * P);
                hand = mix(mix(hand, back, w), out, cut);
                hand = mix(hand, at(top, -8 * P, (13 + 2 * sin(time * 0.3f)) * P, 4 * P), l);
            }
            float[] mid = mix(root, hand, 0.5f), way = {hand[0] - root[0], hand[1] - root[1], hand[2] - root[2]}, pole = {s * 0.8f, -0.5f, -0.5f};
            float d = (float) Math.sqrt(sq(way[0]) + sq(way[1]) + sq(way[2])), off = (float) Math.sqrt(Math.max(0.0006f, sq(10.4f * P) - sq(d / 2))), dot = (pole[0] * way[0] + pole[1] * way[1] + pole[2] * way[2]) / (d * d + 1e-6f);
            for (int j = 0; j < 3; j++) pole[j] -= way[j] * dot;
            norm(pole);
            float[] elbow = {mid[0] + pole[0] * off, mid[1] + pole[1] * off, mid[2] + pole[2] * off};
            box(Skin.UP, rod(root, elbow, root, 10.4f * P, 0), 0.1f, 0);
            float[] low = rod(elbow, hand, elbow, 10.4f * P, 0);
            box(Skin.LOW, mul(low, place(0, -1.6f * P, 0, 0, 0, 0)), -0.2f, 0);
            plain(low, -1.3f, -2.5f, -1.3f, 1.3f, 1, 1.3f, 2);
            box(Skin.CUFF, low, 0.1f, 0);
            box(Skin.PALM, mul(low, place(0, -10.3f * P, 0, 0, 0, 0)), 0.1f, 0);
            fingers(mul(low, place(0, -13 * P, 0, 0, 0, i == 0 ? 0.4f : -0.4f)), s, 4, 7.5f, 1.4f, i == 0 ? 0.95f : 0.45f, 0.38f, Hide.PLATE + 1, 1);
            if (i == 1) continue;
            float[] aim = {0.25f, 0.55f, 0.8f};
            aim = mix(aim, new float[]{0.5f, 0.8f, -0.1f}, Math.max(w, cut));
            aim = mix(aim, at0(top, 0.3f, 0.95f, 0.1f), l);
            norm(aim);
            float[] far = {hand[0] + aim[0], hand[1] + aim[1], hand[2] + aim[2]}, held = rod(hand, far, hand, 99, 0);
            plain(held, -0.5f, -19, -0.5f, 0.5f, 7, 0.5f, Hide.PLATE + 1);
            plain(held, -0.7f, -19.6f, -0.7f, 0.7f, -18.2f, 0.7f, Hide.PLATE + 2);
            float[] hook = at(held, 0, -18.8f * P, 0), hang = place(hook[0], hook[1], hook[2], 0.16f * sin(time * 0.09f) + 0.4f * stride * sin(step), 0.14f * sin(time * 0.075f + 1), 0.4f);
            plain(hang, -0.15f, -2.4f, -0.15f, 0.15f, 0.2f, 0.15f, 1);
            box(Skin.LAMP, mul(hang, place(0, -1 * P, 0, 0, 0, 0)), 0, VEINS);
            plain(hang, -1.3f, -2.1f, -1.3f, 1.3f, -1.2f, 1.3f, 2);
            lamp = at(hang, 0, -4.5f * P, 0);
        }
    }

    private static float[] at0(float[] m, float x, float y, float z) {
        return new float[]{m[0] * x + m[1] * y + m[2] * z, m[4] * x + m[5] * y + m[6] * z, m[8] * x + m[9] * y + m[10] * z};
    }
}
