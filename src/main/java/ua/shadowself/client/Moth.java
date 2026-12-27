package ua.shadowself.client;

/** Нічниця: дві пари крил з очима-плямами на тонкому тільці. Літають роєм, тож малюються разом. Чиста математика. */
final class Moth extends Brush {
    static final class Skin extends Hide {
        private static final Sheet SHEET = new Sheet();
        static final Box[] WING = {SHEET.box(0, -0.1f, -2.5f, 6, 0.2f, 6), SHEET.box(-6, -0.1f, -2.5f, 6, 0.2f, 6)}, TAIL = {SHEET.box(0, -0.1f, -5, 5, 0.2f, 5), SHEET.box(-5, -0.1f, -5, 5, 0.2f, 5)};
        static final Box SLAB = SHEET.box(-2, -2, -2, 4, 4, 4);

        Skin() {
            super(FOX);
            grain(SLAB);
            for (int s = 0; s < 2; s++) {
                paint(WING[s], (f, u, v, x, y, z) -> {
                    float a = Math.abs(x), eye = (a - 3.6f) * (a - 3.6f) + (z - 1.2f) * (z - 1.2f);
                    if (f != TOP && f != BOTTOM || a + Math.max(0, z - 1) * 0.9f > 6.4f && z > 2.5f || a > 5 && z < -1.4f) return -1;
                    return eye < 0.6f ? GLOW + 2 : eye < 2.4f ? GLOW + 1 : a > 4.6f || z > 2.6f ? PLATE + 2 : u % 2 == 0 ? 4 : 3;
                });
                paint(TAIL[s], (f, u, v, x, y, z) -> {
                    float a = Math.abs(x);
                    if (f != TOP && f != BOTTOM || a > 4 && z < -3 || a > 2.2f && z < -4 || a < 1 && z < -3) return -1;
                    return z < -3 ? GLOW : a > 3.4f ? PLATE + 1 : u % 2 == 0 ? 3 : 2;
                });
            }
        }

        @Override
        void flow(float time) {
        }
    }

    Moth(Cast cast) {
        super(Hide.FUR[Hide.FOX], Hide.LIGHT[Hide.FOX], Hide.STEEL[Hide.FOX], Skin.SLAB);
        c = cast;
    }

    /** flap - кут крил: 0 - розкриті, 1.4 - складені над спиною. */
    void one(float x, float y, float z, float yaw, float pitch, float size, float flap) {
        float[] m = mul(place(x, y, z, pitch, 0, yaw), new float[]{size, 0, 0, 0, 0, size, 0, 0, 0, 0, size, 0});
        plain(m, -0.45f, -0.45f, -2.6f, 0.45f, 0.45f, 2.2f, 1);
        plain(m, -0.6f, -0.5f, 0.6f, 0.6f, 0.6f, 2, Hide.PLATE + 2);
        for (int i = 0; i < 2; i++) {
            float side = i == 0 ? 1 : -1;
            box(Skin.WING[i], mul(m, place(side * 0.3f * P, 0.2f * P, 0.4f * P, 0, side * flap, side * 0.12f)), 0, VEINS | THIN);
            box(Skin.TAIL[i], mul(m, place(side * 0.3f * P, 0.1f * P, -0.2f * P, 0, side * (flap * 0.86f - 0.06f), side * -0.12f)), 0, VEINS | THIN);
        }
    }
}
