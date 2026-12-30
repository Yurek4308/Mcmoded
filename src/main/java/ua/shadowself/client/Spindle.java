package ua.shadowself.client;

/** Ноги Підмінка: шість чорних спиць, що виросли зі спини корови, і дві передні, гострі. Чиста математика. */
final class Spindle extends Brush {
    static final class Skin extends Hide {
        private static final Sheet SHEET = new Sheet();
        static final Box UP = SHEET.box(-1.3f, -16, -1.3f, 2.6f, 16, 2.6f), LOW = SHEET.box(-0.9f, -20, -0.9f, 1.8f, 20, 1.8f), KNEE = SHEET.box(-1.6f, -1.6f, -1.6f, 3.2f, 3.2f, 3.2f), CORE = SHEET.box(-5, -3, -7, 10, 5, 14), PLAIN = SHEET.box(-4, -4, -4, 8, 8, 8);

        Skin() {
            super(REBEL);
            grain(PLAIN);
            flow(0);
        }

        @Override
        void flow(float time) {
            this.time = time;
            paint(UP, (f, u, v, x, y, z) -> v == 0 || u == 1 && hash(v / 3, f, 5) > 0.4f ? 4 : liquid(f, x, y, z, 0.25f, 0, 0.02f, 3));
            paint(LOW, (f, u, v, x, y, z) -> v > 14 ? PLATE + (v > 17 ? 2 : 1) : u == 0 && hash(v / 2, f, 7) > 0.5f ? 4 : liquid(f, x, y, z, 0.2f, 0, 0.02f, 5));
            paint(KNEE, (f, u, v, x, y, z) -> hash(u, v, f) > 0.6f ? 5 : 3);
            paint(CORE, (f, u, v, x, y, z) -> hash(u / 2, v / 2, f) > 0.75f ? 5 : liquid(f, x, y, z, 0.5f, 0, 0.09f, 9));
        }
    }

    /** На скільки виросли; крок; розмах кроку; передні занесено (-1) чи встромлено (1); у стрибку. */
    float grow = 1, step, stride, stab, air;
    int seed;

    Spindle(float time) {
        super(Hide.FUR[Hide.REBEL], Hide.LIGHT[Hide.REBEL], Hide.STEEL[Hide.REBEL], Skin.PLAIN);
        this.time = time;
    }

    void draw(Cast cast, Drops drip) {
        c = cast;
        drops = drip;
        float breath = sin(time * 0.09f + seed), high = (13 + 0.7f * breath + 1.2f * stride * Math.abs(sin(step))) * grow + 1.5f;
        float[] core = place(0, high * P, 0, -0.12f * stab, 0.06f * stride * sin(step), 0);
        box(Skin.CORE, core, 0.2f * breath, VEINS);
        for (int i = 0; i < 8; i++) {
            float s = i % 2 == 0 ? 1 : -1;
            int row = i / 2;
            float a = new float[]{0.62f, 1.25f, 1.9f, 2.55f}[row], ph = step + (row % 2 == 0 ? 0 : PI) + (s > 0 ? 0 : PI), lift = Math.max(0, sin(ph)) * stride, reach = -cos(ph) * stride * 5.5f;
            float far = (21 + (row == 0 ? 3 : 0)) * grow, ox = s * sin(a) * far, oz = cos(a) * far + reach;
            float[] root = at(core, s * 4 * P, 0, cos(a) * 6 * P), foot = {ox * P, (0.4f + 6 * lift) * P, oz * P};
            if (row == 0) { // передні: коси
                float up = Math.max(0, -stab), down = Math.max(0, stab);
                foot = mix(foot, new float[]{s * 9 * P, 38 * P, 14 * P}, up);
                foot = mix(foot, new float[]{s * 4 * P, 13 * P, 34 * P}, down);
            }
            foot = mix(foot, new float[]{ox * 0.7f * P, (high - 14) * P, (oz * 0.8f - 6) * P}, air);
            float[] knee = {(root[0] + foot[0]) * 0.55f, Math.max(root[1], foot[1]) + (10 + 2 * hash(i, 1, 3)) * P * grow, (root[2] + foot[2]) * 0.55f};
            box(Skin.UP, rod(root, knee, root, 16 * P, 0), 0, VEINS);
            box(Skin.LOW, rod(knee, foot, knee, 20 * P, 0), 0, VEINS);
            box(Skin.KNEE, place(knee[0], knee[1], knee[2], 0.4f, 0.3f, a), 0, 0);
        }
        int n = many(8);
        for (int i = 0; i < n; i++) {
            float t = wrap(time * 0.022f + hash(i, 1, seed)), hang = clamp(t / 0.35f), fall = Math.max(0, t - 0.35f) * 24;
            float[] q = at(core, (hash(i, 5, seed) - 0.5f) * 9 * P, -3 * P, (hash(i, 6, seed) - 0.5f) * 12 * P);
            float y = q[1] - fall * fall * 0.007f;
            if (y > 0.04f && grow > 0.6f) drop(q[0], y, q[2], 0, fall > 0 ? Math.min(0.13f, 0.02f + 0.012f * fall) : 0.045f * hang, 0, 0.7f * smooth(hang * 1.5f), i % 4 == 0);
        }
    }
}
