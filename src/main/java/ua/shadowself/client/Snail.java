package ua.shadowself.client;

/** Равлик із хатинкою: чорнильне тіло, що повзе хвилею, а на спині дім із теплими вікнами. Чиста математика. */
final class Snail extends Brush {
    static final class Skin extends Hide {
        private static final Sheet SHEET = new Sheet();
        static final Box BODY = SHEET.box(-4, 0, -4, 8, 5, 8), HEAD = SHEET.box(-3.5f, -1, -1, 7, 6, 6), TAIL = SHEET.box(-2.5f, 0, -8, 5, 3, 8), STEM = SHEET.box(-0.6f, 0, -0.6f, 1.2f, 6, 1.2f), EYE = SHEET.box(-1.1f, -0.4f, -1.1f, 2.2f, 2.2f, 2.2f);
        static final Box HOUSE = SHEET.box(-6, 0, -6, 12, 10, 12), ROOF = SHEET.box(-8, 0, -7.5f, 8.6f, 1.6f, 15), GABLE = SHEET.box(-6, 0, -0.5f, 12, 6, 1), PIPE = SHEET.box(-1.2f, 0, -1.2f, 2.4f, 5, 2.4f), DOOR = SHEET.box(0, 0, 0, 4, 6, 1), PLAIN = SHEET.box(-4, -4, -4, 8, 8, 8);
        /** Чи світиться у вікнах. */
        float lit = 1;

        Skin() {
            super(SNAIL);
            grain(PLAIN);
            flow(0);
        }

        @Override
        void flow(float time) {
            this.time = time;
            for (Box b : new Box[]{BODY, HEAD, TAIL}) paint(b, (f, u, v, x, y, z) -> f == BOTTOM ? 5 : liquid(f, x, y, z, 0.45f + 0.05f * y, 0, 0.05f, 3));
            paint(STEM, (f, u, v, x, y, z) -> v < 2 ? 4 : 3);
            paint(EYE, (f, u, v, x, y, z) -> f == FRONT ? GLOW + 2 : 5);
            paint(HOUSE, (f, u, v, x, y, z) -> {
                if (f == TOP || f == BOTTOM) return PLATE;
                boolean beam = u == 0 || u == 11 || v == 0 || v == 9;
                if (beam) return PLATE;
                if (f == LEFT || f == RIGHT) { // круглі вікна з боків
                    float r = sq((u - 5.5f) / 2.6f) + sq((v - 4.5f) / 2.6f);
                    if (r < 1) return u == 5 || v == 4 ? PLATE : pane(u, v);
                    if (r < 1.7f) return PLATE;
                }
                if (f == FRONT) { // двері й віконце
                    if (u >= 2 && u <= 4 && v >= 3 && v <= 5) return u == 3 && v == 4 ? PLATE : pane(u, v);
                    if (u >= 1 && u <= 5 && v >= 2 && v <= 6) return PLATE;
                    if (u >= 7 && u <= 10 && v >= 3) return 0;
                }
                return PLATE + (hash(u, v, f) > 0.7f ? 3 : 2);
            });
            paint(DOOR, (f, u, v, x, y, z) -> f == FRONT ? u == 3 && v == 3 ? GLOW + 1 : u == 2 ? PLATE : PLATE + 1 : PLATE);
            paint(ROOF, (f, u, v, x, y, z) -> f == BOTTOM ? PLATE : (v / 2 + (u / 2) % 2) % 2 == 0 ? hash(u / 2, v / 2, 3) > 0.7f ? 5 : 4 : 3); // ґонт із темного скла
            paint(GABLE, (f, u, v, x, y, z) -> Math.abs(x) > (v + 1) * 1.1f ? -1 : v == 4 && Math.abs(x) < 1.2f ? pane(u, v) : PLATE + 2);
            paint(PIPE, (f, u, v, x, y, z) -> v == 0 ? PLATE : PLATE + 1);
        }

        private int pane(int u, int v) {
            return lit > 0.5f ? hash(u, v, (int) (time / 14)) > 0.6f ? GLOW + 2 : GLOW + 1 : 2;
        }
    }

    /** Крок хвилі; наскільки сховався в хату; двері; погляд; радість. */
    float step, stride, hide, door, yaw, happy;
    int seed;
    /** Звідки йде дим і де двері: від ніг. */
    float[] smoke = {0, 1, 0};

    Snail(float time) {
        super(Hide.FUR[Hide.SNAIL], Hide.LIGHT[Hide.SNAIL], Hide.STEEL[Hide.SNAIL], Skin.PLAIN);
        this.time = time;
    }

    void draw(Cast cast, Drops drip) {
        c = cast;
        drops = drip;
        float breath = sin(time * 0.06f + seed), in = smooth(hide), squash = 0.08f * sin(step * 2) * stride;
        // Тіло: чотири скибки, по яких іде хвиля
        for (int i = 0; i < 3; i++) {
            float w = step * 2 - i * 1.3f, z = (7 - i * 7) * (1 - 0.6f * in) * (1 + 0.5f * squash);
            float[] m = place(0, 0.02f + 0.5f * P * Math.max(0, sin(w)) * stride, z * P, 0, 0, i == 0 ? yaw * 0.25f : 0);
            float grow = 1 - 0.15f * Math.abs(i - 1);
            for (int r = 0; r < 12; r += 4) {
                m[r] *= grow;
                m[r + 1] *= (1 + 0.12f * sin(w) * stride) * (1 - 0.5f * in);
            }
            box(Skin.BODY, m, 0.1f * breath, VEINS);
        }
        box(Skin.TAIL, place(0, 0.02f, (-9 + 7 * in) * P, 0, 0, -yaw * 0.3f + 0.12f * sin(step - 1) * stride), 0, VEINS);
        if (in < 0.95f) {
            float[] head = place(0, (4.5f + 0.4f * breath - 2 * in) * P, (10 - 9 * in) * P, -0.25f + 0.08f * sin(time * 0.05f), 0.08f * happy * sin(time * 0.4f), yaw);
            box(Skin.HEAD, head, -0.6f * in, VEINS);
            for (int s = -1; s <= 1; s += 2) { // ріжки ховаються по одному
                float out = clamp(1 - in * 1.6f - (s > 0 ? 0.15f * in : 0)), t = 0.1f * sin(time * 0.09f + s) + 0.25f * happy * sin(time * 0.5f + s);
                float[] m = mul(head, place(s * 2.3f * P, 4.6f * P, 3 * P, 0.25f + t, -s * (0.28f + 0.1f * happy), 0));
                for (int r = 0; r < 12; r += 4) m[r + 1] *= Math.max(0.05f, out);
                box(Skin.STEM, m, 0, 0);
                float[] eye = mul(head, place((s * 2.3f + s * 1.8f * out) * P, (4.6f + 5.6f * out) * P, (3 + (1.6f + 6 * t) * out) * P, 0, 0, 0));
                box(Skin.EYE, eye, 0, BRIGHT | VEINS);
                plain(eye, -0.45f, 0.2f, 1, 0.45f, 1.3f, 1.25f, 0);
            }
        }
        // Хата гойдається на спині, як човен
        float[] base = place(0, (4.4f - 3.2f * in + 0.3f * breath + 0.5f * stride * sin(step * 2)) * P, -1.5f * P, 0.03f * stride * sin(step * 2 + 1), 0.05f * stride * sin(step) + 0.012f * breath, 0);
        box(Skin.HOUSE, base, 0, VEINS);
        for (int s = -1; s <= 1; s += 2) {
            float[] m = mul(base, place(0, 15.6f * P, 0, 0, 0.72f, s > 0 ? PI : 0));
            box(Skin.ROOF, mul(m, place(0.4f * P, 0, 0, 0, 0, 0)), 0, 0);
            box(Skin.GABLE, mul(base, place(0, 10 * P, s * 5.6f * P, 0, 0, 0)), 0, THIN | VEINS);
        }
        plain(base, -0.8f, 15.2f, -7.6f, 0.8f, 16.8f, 7.6f, Hide.PLATE);
        float[] pipe = mul(base, place(3.6f * P, 12.6f * P, -3 * P, 0, 0.04f, 0));
        box(Skin.PIPE, pipe, 0, 0);
        smoke = at(pipe, 0, 5.4f * P, 0);
        // Двері відчиняються, а за ними світло
        if (door > 0.02f) plain(base, 1.2f, 0.6f, 5.7f, 4.8f, 6.4f, 6.05f, Hide.GLOW + 1);
        box(Skin.DOOR, mul(base, place(1 * P, 0.4f * P, 6 * P, 0, 0, -1.7f * smooth(door))), 0, VEINS);
        plain(base, 0.6f, -0.6f, 6, 5.4f, 0.4f, 8, Hide.PLATE + 1); // сходинка
    }
}
