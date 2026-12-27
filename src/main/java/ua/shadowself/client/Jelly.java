package ua.shadowself.client;

/** Медуза, що плаває в повітрі: дзвін, який стискається й підкидає, хто на нього стрибне. Каркас ванільного спрута догори дном. Чиста математика. */
final class Jelly extends Brush {
    static final class Skin extends Hide {
        private static final Sheet SHEET = new Sheet();
        static final Box CAP = SHEET.box(-3.5f, 3, -3.5f, 7, 2, 7), CROWN = SHEET.box(-5.5f, 0, -5.5f, 11, 3, 11), BELL = SHEET.box(-7, -5, -7, 14, 5, 14), HEART = SHEET.box(-2.5f, -3, -2.5f, 5, 5, 5), SKIRT = SHEET.box(-7.5f, -4, -7.5f, 15, 4, 15);
        static final Box ARM = SHEET.box(-0.75f, -20, -0.75f, 1.5f, 20, 1.5f), SLAB = SHEET.box(-2, -2, -2, 4, 4, 4);

        Skin() {
            this(JELLY);
        }

        /** Та сама звірина в чужих кольорах: іграшка чи скакун каруселі. */
        Skin(int kind) {
            super(kind);
            grain(SLAB);
            flow(0);
        }

        private int bell(int f, int u, int v, float x, float y, float z, float glow) {
            float a = (float) Math.atan2(z, x), rib = sin(a * 8), r = (float) Math.sqrt(x * x + z * z), wave = sin(r * 0.9f - time * 0.13f + (f == TOP ? 0 : -y * 0.8f));
            if (Math.abs(rib) < 0.2f && r > 2.2f) return GLOW + (wave > 0.55f ? 2 : wave > -0.1f ? 1 : 0);
            if (hash(Math.round(x * 2), Math.round(y * 2) + f, Math.round(z * 2)) > 0.965f) return GLOW + 1;
            return Math.max(0, Math.min(5, Math.round(2.1f + glow + 0.9f * wave + (hash(u / 2, v / 2, f) - 0.5f) * 0.9f)));
        }

        @Override
        void flow(float time) {
            this.time = time;
            paint(CAP, (f, u, v, x, y, z) -> f == BOTTOM ? -1 : bell(f, u, v, x, y + 5, z, f == TOP ? 2.2f : 1.7f));
            paint(CROWN, (f, u, v, x, y, z) -> f == BOTTOM ? -1 : bell(f, u, v, x, y + 5, z, f == TOP ? 1.7f : 1.2f));
            paint(BELL, (f, u, v, x, y, z) -> f == BOTTOM ? -1 : bell(f, u, v, x, y, z, 0.5f + 0.1f * y));
            paint(HEART, (f, u, v, x, y, z) -> GLOW + (hash(u, v + (int) (time * 0.1f), f) > 0.45f ? 2 : 1));
            paint(SKIRT, (f, u, v, x, y, z) -> {
                if (f == TOP || f == BOTTOM) return -1;
                float s = (f < TOP ? z : x), hem = 1.6f + 1.5f * Math.abs(sin(s * 0.62f + 0.6f)) + 0.5f * sin(s * 2 + time * 0.1f);
                if (v > hem) return -1;
                return v > hem - 1.1f ? GLOW + (sin(s * 1.3f + time * 0.09f) > 0 ? 2 : 1) : 1 + (v == 0 ? 1 : 0);
            });
            paint(ARM, (f, u, v, x, y, z) -> f == TOP || f == BOTTOM ? -1 : (v + (int) (time * 0.12f)) % 7 == 0 ? GLOW + 1 : v % 3 == 2 && hash(u, v, f) > 0.5f || v > 16 && hash(u, v, f) > 0.55f ? -1 : v < 6 ? 3 : 2);
        }
    }

    /** Поштовх: 0 - дзвін розправлений, 1 - щойно вдарили згори. */
    float squash, drift;
    int seed;

    Jelly(float time) {
        super(Hide.FUR[Hide.JELLY], Hide.LIGHT[Hide.JELLY], Hide.STEEL[Hide.JELLY], Skin.SLAB);
        this.time = time;
    }

    /** Подих дзвона: повільно розправляється, швидко стискається. */
    static float pulse(float time, int seed) {
        float t = wrap(time * 0.011f + seed * 0.37f);
        return t < 0.3f ? smooth(t / 0.3f) : 1 - smooth((t - 0.3f) / 0.7f);
    }

    void draw(Cast cast, Drops drip) {
        c = cast;
        drops = drip;
        float beat = pulse(time, seed), wide = 1 + 0.1f * beat * -1.2f + 0.24f * squash, high = 1 + 0.16f * beat - 0.45f * squash, tilt = 0.09f * sin(time * 0.021f + seed), roll = 0.09f * cos(time * 0.017f + seed);
        float[] root = place(0, (20 + 1.6f * beat) * P, 0, tilt, roll, seed * 1.3f), bell = mul(root, new float[]{wide, 0, 0, 0, 0, high, 0, 0, 0, 0, wide, 0});
        box(Skin.HEART, mul(root, new float[]{1 + 0.14f * beat, 0, 0, 0, 0, 1 + 0.14f * beat, 0, (0.4f * high) * P, 0, 0, 1 + 0.14f * beat, 0}), 0, BRIGHT);
        box(Skin.CAP, bell, 0, VEINS);
        box(Skin.CROWN, bell, 0, VEINS);
        box(Skin.BELL, bell, 0, VEINS | THIN);
        float flare = 1 - 0.1f * beat + 0.1f * squash;
        box(Skin.SKIRT, mul(bell, new float[]{flare, 0, 0, 0, 0, 1, 0, -4.6f * P, 0, 0, flare, 0}), 0, VEINS | THIN);
        for (int i = 0; i < 8; i++) { // щупальця тягнуться за дзвоном, кожне зі своєю хвилею
            float a = i * TAU / 8 + 0.4f, r = i % 2 == 0 ? 4.4f : 2.4f, len = i % 2 == 0 ? 1 : 1.35f, ca = cos(a), sa = sin(a);
            soft(Skin.ARM, 1, 7, 0, VEINS | THIN, y -> {
                float t = -y / 20, w = 2.2f * t * sin(time * 0.06f - t * 3.4f + ca * 2 + seed), out = r * (1 - 0.16f * beat) + 1.5f * t * (1 - beat) + w;
                float lag = 1.8f * t * beat;
                return mul(root, mul(place((ca * out - sa * w * 0.6f) * P, (-3.4f - 17 * len * t - lag) * P, (sa * out + ca * w * 0.6f) * P, 0.12f * sa * w * 0.3f, -0.12f * ca * w * 0.3f, a), place(0, -y * P, 0, 0, 0, 0)));
            });
        }
        for (int i = 0; i < 5; i++) {
            float t = (time * (0.007f + 0.004f * hash(i, 2, 7)) + hash(i, 1, seed)) % 1;
            drop((hash(i, 3, seed) - 0.5f) * 0.8f, (2 + 26 * t) * P, (hash(i, 4, seed) - 0.5f) * 0.8f, 0, -0.12f, 0, 0.9f * sin(t * PI), i % 2 == 0);
        }
    }
}
