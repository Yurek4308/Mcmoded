package ua.shadowself.client;

/** Кошик повітряної кулі: плетений, зі шкіряним бортиком, мішечками піску й пальником. Хтось лишив у ньому капелюх і підзорну трубу. Чиста математика. */
final class Basket extends Brush {
    static final class Skin extends Hide {
        private static final Sheet SHEET = new Sheet();
        static final Box WALL = SHEET.box(-13.5f, 0, -1, 27, 16, 2), FLOOR = SHEET.box(-13.5f, 0, -13.5f, 27, 2, 27), BAG = SHEET.box(-2, -6, -2, 4, 6, 4), HAT = SHEET.box(-4, 0, -4, 8, 1, 8), TOP_HAT = SHEET.box(-2, 0, -2, 4, 4, 4), PLAIN = SHEET.box(-4, -4, -4, 8, 8, 8);

        Skin() {
            super(SILK);
            grain(PLAIN);
            flow(0);
        }

        @Override
        void flow(float time) {
            this.time = time;
            paint(WALL, (f, u, v, x, y, z) -> {
                if (f == TOP) return 5;
                if (v < 2 && f != BOTTOM) return v == 0 ? 5 : 3; // шкіряний бортик
                if (f < TOP || f == BOTTOM) return PLATE;
                if (v > 13) return v == 14 ? 3 : 2;
                int cell = (u / 3 + v / 2) % 2, k = u % 3; // лоза: через прут
                return cell == 0 ? k == 1 ? PLATE + 2 : PLATE + 1 : v % 2 == 0 ? PLATE + (hash(u / 3, v, f) > 0.5f ? 2 : 1) : PLATE;
            });
            paint(FLOOR, (f, u, v, x, y, z) -> f == TOP ? v % 5 == 0 ? PLATE : PLATE + 1 + (hash(u / 9, v / 5, 3) > 0.5f ? 1 : 0) : f == BOTTOM ? (u / 4 + v / 4) % 2 == 0 ? PLATE : 2 : 2);
            paint(BAG, (f, u, v, x, y, z) -> f == TOP ? PLATE : v == 1 ? 3 : (u + v) % 2 == 0 ? PLATE + 1 : PLATE + 2);
            paint(HAT, (f, u, v, x, y, z) -> f < TOP || f >= FRONT || x * x + z * z > 17 ? -1 : x * x + z * z > 12 ? 2 : 1);
            paint(TOP_HAT, (f, u, v, x, y, z) -> f < TOP || f >= FRONT ? v == 3 ? GLOW + 1 : 2 : 3);
        }
    }

    float fire, sway;
    int seed;
    /** Сопло пальника: звідти б'є полум'я. */
    static final float NOZZLE = 2.45f;

    Basket(float time) {
        super(Hide.FUR[Hide.SILK], Hide.LIGHT[Hide.SILK], Hide.STEEL[Hide.SILK], Skin.PLAIN);
        this.time = time;
    }

    void draw(Cast cast, Drops drip) {
        c = cast;
        drops = drip;
        float[] m = place(0, 0.02f, 0, 0, 0, 0);
        box(Skin.FLOOR, m, 0, 0);
        for (int i = 0; i < 4; i++) {
            float[] w = mul(m, place(0, 1.4f * P, 0, 0, 0, i * PI / 2));
            box(Skin.WALL, mul(w, place(0, 0, 12.4f * P, 0, 0, 0)), 0, 0);
            plain(w, 12, 0, 12, 14, 17.5f, 14, 3); // кутові стійки
            plain(w, 12.5f, 17, 12.5f, 13.5f, 36, 13.5f, Hide.PLATE);
            for (int s = -1; s <= 1; s += 2) { // мішечки з піском
                float[] h = mul(w, place(s * 7 * P, 14.4f * P, 14 * P, 0.05f + 0.06f * sin(time * 0.06f + i * 2 + s), 0.05f * sin(time * 0.05f + i + s * 2), 0));
                plain(h, -0.25f, -2.5f, -0.25f, 0.25f, 0.8f, 0.25f, 4);
                box(Skin.BAG, mul(h, place(0, -2.2f * P, 1 * P, 0, 0, 0)), 0, 0);
            }
        }
        // Пальник на рамі
        float[] t = place(0, 36 * P, 0, 0, 0, 0);
        for (int i = 0; i < 2; i++) {
            float[] q = mul(t, place(0, 0, 0, 0, 0, i * PI / 2 + PI / 4));
            plain(q, -18.4f, -0.6f, -0.6f, 18.4f, 0.6f, 0.6f, 2);
        }
        plain(t, -2.6f, -1, -2.6f, 2.6f, 1, 2.6f, 3);
        plain(t, -1.7f, 1, -1.7f, 1.7f, 3.4f, 1.7f, 5);
        plain(t, -2.1f, 3.2f, -2.1f, 2.1f, 3.9f, 2.1f, 1);
        // Чийсь капелюх на бортику й труба на мотузці
        float[] hat = place(9 * P, 17.6f * P, 12.4f * P, 0.1f, -0.12f, 0.5f);
        box(Skin.HAT, hat, 0, THIN);
        box(Skin.TOP_HAT, mul(hat, place(0, 0.5f * P, 0, 0, 0, 0)), 0, VEINS);
        float[] tube = place(-13.9f * P, 15.5f * P, -6 * P, 0.1f * sin(time * 0.05f), 0.08f * sin(time * 0.045f), 0);
        plain(tube, -0.2f, -4, -0.2f, 0.2f, 1.5f, 0.2f, 4);
        plain(tube, -1, -9, -1, 1, -4, 1, 3);
        plain(tube, -1.3f, -10, -1.3f, 1.3f, -8.6f, 1.3f, Hide.PLATE + 2);
        plain(tube, -0.8f, -4, -0.8f, 0.8f, -2.6f, 0.8f, Hide.PLATE + 2);
    }
}
