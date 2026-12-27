package ua.shadowself.client;

/** Сарна Безодні: ванільний каркас, тонкі ноги, на боках світні плямки, а на рогах замість листя бруньки світла. Чиста математика. */
final class Deer extends Brush {
    /** Шкура: темна спина, бліде черево, плямки мружаться кожна у свій час. */
    static final class Skin extends Hide {
        private static final Sheet SHEET = new Sheet();
        static final Box BODY = SHEET.box(-3.5f, -3.5f, -7.5f, 7, 7, 15), CHEST = SHEET.box(-3, -4, 5, 6, 7, 4), NECK = SHEET.box(-1.5f, 0, -1.75f, 3, 9, 3.5f);
        static final Box HEAD = SHEET.box(-2, -1.5f, -2, 4, 4, 5), NOSE = SHEET.box(-1.25f, -1.5f, 3, 2.5f, 2.5f, 3), TAIL = SHEET.box(-1, -3.5f, -1, 2, 4, 1.5f);
        static final Box[] EAR = {SHEET.box(0, -0.5f, -1, 3.5f, 2, 1), SHEET.box(-3.5f, -0.5f, -1, 3.5f, 2, 1)};
        static final Box THIGH = SHEET.box(-1.5f, -7, -1.75f, 3, 8, 3.5f), SHIN = SHEET.box(-1, -7, -1, 2, 7, 2), HOOF = SHEET.box(-1.2f, -8, -1.2f, 2.4f, 1.2f, 2.4f), SLAB = SHEET.box(-2, -2, -2, 4, 4, 4);

        Skin() {
            this(DEER);
        }

        /** Та сама звірина в чужих кольорах: іграшка чи скакун каруселі. */
        Skin(int kind) {
            super(kind);
            grain(SLAB);
            paint(NOSE, (f, u, v, x, y, z) -> f == BACK ? 0 : f == FRONT ? v == 0 ? 0 : PLATE : v == 0 || f == TOP ? 3 : v == 1 ? 2 : PLATE + 1);
            paint(TAIL, (f, u, v, x, y, z) -> f == BACK ? v > 0 ? PLATE + 3 : PLATE + 2 : f == FRONT ? 1 : v > 1 ? PLATE + 2 : 3);
            for (int s = 0; s < 2; s++) paint(EAR[s], (f, u, v, x, y, z) -> {
                float a = Math.abs(x) / 3.5f;
                return (f == FRONT || f == BACK) && a > 0.75f && v == 1 ? -1 : f == FRONT ? a > 0.2f && a < 0.8f ? GLOW : PLATE : f == TOP ? 4 : 2;
            });
            paint(SHIN, (f, u, v, x, y, z) -> v > 4 ? 1 : v > 3 ? 2 : f == BACK ? PLATE : 3);
            paint(HOOF, (f, u, v, x, y, z) -> 0);
            flow(0);
        }

        private int fur(int f, int u, int v, float x, float y, float z, float mid, float high, int seed) {
            float up = f == TOP ? 1 : f == BOTTOM ? -1 : (y - mid) / high;
            int i = Math.round(x * 2), j = Math.round(y), k = Math.round(z);
            if (up < -0.62f) return PLATE + (hash(i, j, k) > 0.6f ? 2 : 1);
            // Плямки: розсипані по спині й боках, як у малечі
            float spot = hash(i, j * 3 + f, k * 7 + seed);
            if (up > -0.2f && up < 1.01f && spot > 0.885f && (f < FRONT)) {
                float wink = sin(time * 0.045f + spot * 700);
                return wink > 0.35f ? GLOW + 2 : wink > -0.6f ? GLOW + 1 : GLOW;
            }
            float w = 2.3f + 1.1f * up + 0.7f * sin(z * 0.7f + sin(y * 0.8f + time * 0.02f) + time * 0.03f) + (hash(i / 2, j, k / 2 + seed) - 0.5f) * 0.9f;
            return Math.max(0, Math.min(5, Math.round(up > 0.9f ? w - 1.2f : w)));
        }

        @Override
        void flow(float time) {
            this.time = time;
            paint(BODY, (f, u, v, x, y, z) -> f == FRONT ? 1 : f == BACK ? y < 0 ? PLATE + 2 : 3 : fur(f, u, v, x, y, z, 0, 3.5f, 1));
            paint(CHEST, (f, u, v, x, y, z) -> f == BACK ? 0 : f == FRONT ? y < 1 ? PLATE + (hash(u, v, 5) > 0.5f ? 2 : 1) : 3 : fur(f, u, v, x, y, z, -0.5f, 3.6f, 2));
            paint(NECK, (f, u, v, x, y, z) -> f == BOTTOM ? 0 : f == FRONT ? v > 3 ? PLATE + (hash(u, v, 6) > 0.5f ? 2 : 1) : 3 : f == BACK ? 1 : 2 + (hash(u, v, f) > 0.5f ? 1 : 0));
            paint(HEAD, (f, u, v, x, y, z) -> {
                if (f < TOP && v == 1 && z > 0.6f && z < 1.6f) return GLOW + 2; // око
                if (f < TOP && v == 1 && (z > 1.6f && z < 2.6f || z < 0.6f && z > -0.4f)) return 0;
                return f == BOTTOM ? PLATE + 1 : f < TOP && v == 3 ? PLATE + 1 : f == FRONT && v < 2 ? 4 : 3 + (hash(u, v, f + 11) > 0.6f ? 1 : 0);
            });
            paint(THIGH, (f, u, v, x, y, z) -> f == TOP ? 2 : v > 5 ? 1 : 2 + (hash(u / 2, v, f + 40) > 0.55f ? 1 : 0));
        }
    }

    /** Кроки: місце в кроці, розмах, біг; голова: куди дивиться; пасеться й лежить - від 0 до 1. */
    float step, stride, run, yaw, pitch, graze, bow;
    /** Лежить; чатує з високою головою; рогами вперед; копито гребе; крен у повороті; у стрибку: угору 1, униз -1. */
    float rest, watch, aim, paw, bank, air;
    int seed;
    /** Роги: у самця розлогі, в самиці маленькі, в малечі немає. */
    float horn = 1;

    Deer(float time) {
        super(Hide.FUR[Hide.DEER], Hide.LIGHT[Hide.DEER], Hide.STEEL[Hide.DEER], Skin.SLAB);
        this.time = time;
    }

    void draw(Cast cast, Drops drip) {
        c = cast;
        drops = drip;
        float breath = sin(time * 0.07f + seed), leap = run * sin(step), lift = 0.9f * run * Math.abs(cos(step)) + 0.25f * stride * Math.abs(sin(step));
        float down0 = smooth(rest), sink = 9.7f * down0, rear = Math.max(0, down0 * (1 - down0)) * 1.1f; // лягає спершу на передні
        float[] root = place(0, (15.4f + lift * (1 - down0) - 1.5f * bow - sink - 1.1f * aim) * P, 0, 0.16f * leap * (1 - Math.abs(air)) + 0.22f * bow + rear + 0.07f * aim - 0.3f * air, bank, 0);
        soft(Skin.BODY, 2, 2, 0.12f * breath, VEINS, z -> mul(root, place(0, 0.02f * breath * (z > 0 ? 1 : 0) + 0.05f * leap * (z > 0 ? 1 : -1), 0, 0.02f * z * leap, 0, 0)));
        box(Skin.CHEST, mul(root, place(0, (0.6f + 0.1f * breath) * P, -0.6f * P, 0.05f * leap, 0, 0)), 0, VEINS);
        // Шия й голова: пасеться - тягнеться до самої трави
        float down = 0.62f - 0.25f * run + graze * 1.5f + 0.05f * sin(time * 0.05f + seed) - 0.44f * watch + 0.95f * aim - 0.2f * down0 + 0.25f * air;
        float[] neck = mul(root, place(0, 2.2f * P, 6.6f * P, down, 0, yaw * 0.45f));
        box(Skin.NECK, neck, 0, 0);
        float chew = graze * 0.08f * sin(time * 0.6f);
        float[] head = mul(neck, place(0, 8.6f * P, 0.4f * P, -down + 0.16f + graze * 1.15f + pitch * (1 - graze) * (1 - aim) + chew + 1.15f * aim - 0.06f * watch, 0.08f * sin(time * 0.031f + seed), yaw * 0.55f));
        box(Skin.HEAD, head, 0, VEINS);
        box(Skin.NOSE, head, 0, 0);
        for (int i = 0; i < 2; i++) {
            float side = i == 0 ? 1 : -1, flick = (float) Math.pow(Math.max(0, sin(time * 0.09f + seed + i * 2.4f)), 14);
            box(Skin.EAR[i], mul(head, place(side * 1.7f * P, 2.1f * P, -1.2f * P, 0, side * (0.45f - 0.7f * flick - 0.3f * run + 0.25f * watch - 0.5f * aim), side * (-0.35f + 0.75f * watch - 0.3f * aim))), 0, VEINS);
            if (horn > 0.05f) antler(mul(head, place(side * 1.1f * P, 2.4f * P, -0.6f * P, -0.35f, side * -0.28f, 0)), side, horn);
        }
        box(Skin.TAIL, mul(root, place(0, 2.6f * P, -7.4f * P, -0.35f - 0.9f * Math.max(run, 0.7f * watch) - 0.25f * Math.max(0, sin(time * 0.4f + seed)) * (1 - run) - 0.4f * Math.abs(air), 0, 0)), 0, 0);
        for (int i = 0; i < 4; i++) { // 0, 1 - передні, 2, 3 - задні; ліва й права навперемін
            boolean front = i < 2;
            float side = i % 2 == 0 ? 1 : -1, gait = step + (front == (i % 2 == 0) ? 0 : PI), gallop = step + (front ? 0.35f * side : PI * 0.95f + 0.35f * side);
            float swing = 0.62f * stride * sin(gait) * (1 - run) + 0.95f * run * sin(gallop), fold = Math.max(0, 0.75f * stride * cos(gait) * (1 - run) + 1.25f * run * cos(gallop));
            float kneel = front ? bow : 0;
            float still = 1 - down0;
            swing *= still * (1 - 0.8f * Math.abs(air));
            fold *= still * (1 - 0.8f * Math.abs(air));
            // У повітрі: угору передні підібрані, задні випростані; униз - навпаки
            float lead = front ? 1 : -1, tuck = Math.max(0, air * lead), reach = Math.max(0, -air * lead);
            swing += (front ? 0.95f : 0.35f) * tuck + (front ? 0.55f : -0.75f) * reach * (front ? 1 : 1);
            fold += 1.5f * tuck;
            if (front && side > 0) {
                float dig = paw * (0.5f + 0.5f * sin(time * 0.62f));
                swing += 0.75f * paw - 0.95f * dig;
                fold += 0.95f * paw * (1 - dig);
            }
            swing += down0 * (front ? 1.18f : 1.32f);
            fold += down0 * (front ? 2.5f : 2.35f);
            float[] hip = mul(root, place(side * 2.1f * P, -1.9f * P, (front ? 5.6f : -5.6f) * P, -swing - (front ? 0.02f : 0.12f) * still - 0.16f * leap * (1 - Math.abs(air)) - 0.22f * bow - rear + 0.3f * air + 0.8f * kneel * (side > 0 ? 1 : 0.2f) * -1, 0, 0));
            box(Skin.THIGH, hip, 0, VEINS);
            float[] shin = mul(hip, place(0, -6.6f * P, 0.2f * P, (front ? fold : fold * (0.8f + 0.2f * down0) + 0.14f * still) + 1.5f * kneel * (side > 0 ? 1 : 0.15f), 0, 0));
            box(Skin.SHIN, shin, 0, 0);
            box(Skin.HOOF, shin, 0, 0);
        }
    }

    /** Ріг: темна гілка з відростками; на кожному кінці брунька світла, що дихає. */
    private void antler(float[] m, float side, float k) {
        float a = k;
        plain(m, -0.45f, 0, -0.45f, 0.45f, 3.4f * a, 0.45f, 2);
        float[] up = mul(m, place(0, 3.2f * a * P, 0, -0.55f, side * -0.55f, 0));
        plain(up, -0.4f, 0, -0.4f, 0.4f, 4.2f * a, 0.4f, 3);
        float[] tip = mul(up, place(0, 4 * a * P, 0, 0.75f, side * 0.5f, 0));
        plain(tip, -0.35f, 0, -0.35f, 0.35f, 3 * a, 0.35f, 4);
        bud(tip, 3.2f * a, 0);
        float[] fore = mul(m, place(0, 2.2f * a * P, 0, 1.05f, side * -0.2f, 0));
        plain(fore, -0.35f, 0, -0.35f, 0.35f, 2.8f * a, 0.35f, 3);
        bud(fore, 3 * a, 1);
        float[] out = mul(up, place(0, 2.4f * a * P, 0, 0.3f, side * -0.85f, 0));
        plain(out, -0.3f, 0, -0.3f, 0.3f, 2.4f * a, 0.3f, 4);
        bud(out, 2.6f * a, 2);
        float[] back = mul(tip, place(0, 1.2f * a * P, 0, -1.1f, 0, 0));
        plain(back, -0.3f, 0, -0.3f, 0.3f, 1.8f * a, 0.3f, 4);
        bud(back, 2 * a, 3);
    }

    private void bud(float[] m, float y, int n) {
        float[] p = at(m, 0, y * P, 0);
        drop(p[0], p[1], p[2], 0, 0, 0, 0.75f + 0.22f * sin(time * 0.08f + n * 1.9f + seed), true);
    }
}
