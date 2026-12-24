package ua.shadowself.client;

/** Світло на гранях кузні: чиста математика, спільна для гри й для перегляду форм. */
final class Steel {
    private static final float D = 0.70710678f;
    /** З осей кузні в простір предмета. */
    static final float[] ITEM = {D, D, 0, 0.5f, D, -D, 0, 0.5f, 0, 0, 1, 0.5f, 0, 0, 0, 1};
    private static final float[] LIGHT = {0.337f, 0.848f, 0.289f};

    private Steel() {
    }

    /** Колір грані (0..1): n - нормаль, at - точка відносно ока. Темний метал, холодний обідок, короткий відблиск. */
    static float[] shade(float[] n, float[] at, int color, float lit) {
        float[] eye = {-at[0], -at[1], -at[2]};
        Forge.norm(eye);
        float f = n[0] * eye[0] + n[1] * eye[1] + n[2] * eye[2];
        if (f < 0) {
            n[0] = -n[0];
            n[1] = -n[1];
            n[2] = -n[2];
            f = -f;
        }
        float rim = (float) Math.pow(1 - Math.min(1, f), 3), hx = eye[0] + LIGHT[0], hy = eye[1] + LIGHT[1], hz = eye[2] + LIGHT[2], hl = (float) Math.sqrt(hx * hx + hy * hy + hz * hz);
        float shine = (float) Math.pow(Math.max(0, (n[0] * hx + n[1] * hy + n[2] * hz) / hl), 26) * 0.55f * (1 - lit);
        float up = 0.75f + 0.55f * Math.max(0, n[0] * LIGHT[0] + n[1] * LIGHT[1] + n[2] * LIGHT[2]), k = up + (1 - up) * lit;
        float[] c = {(color >> 16 & 255) / 255f, (color >> 8 & 255) / 255f, (color & 255) / 255f};
        c[0] = Math.min(1, c[0] * k + 0.8f * shine + 0.16f * rim * (1 - lit));
        c[1] = Math.min(1, c[1] * k + 0.75f * shine + 0.1f * rim * (1 - lit));
        c[2] = Math.min(1, c[2] * k + shine + 0.3f * rim * (1 - lit));
        return c;
    }

    /** Згасання сяйва від середини до краю. */
    static float fall(float r) {
        float k = 1 - r;
        return k * k * (0.55f + 0.45f * k);
    }

    /** Рукавиця на руці скелета: вісь руки дивиться вниз, тильний бік кисті - назовні. */
    static float[] arm(boolean right) {
        float out = right ? -1 : 1, wide = 1.36f;
        return new float[]{0, 0, out * wide, out * 0.0625f, 1.02f, 0, 0, 0.15f, 0, wide, 0, 0, 0, 0, 0, 1};
    }

    /** Рукавиця: кисть у точці hand, лікоть позаду, тильний бік угору. */
    static float[] hand(float[] hand, float[] elbow, int side, float size) {
        float[] a = Forge.sub(hand, elbow);
        Forge.norm(a);
        float[] up = {0, 0.55f, 0.85f}, b = Forge.cross(up, a);
        Forge.norm(b);
        float[] c = Forge.cross(a, b);
        if (side < 0) b = new float[]{-b[0], -b[1], -b[2]};
        // Кісточки (a = 0.5) приходять саме в точку кисті
        return new float[]{a[0] * size, b[0] * size, c[0] * size, hand[0] - a[0] * 0.5f * size,
                a[1] * size, b[1] * size, c[1] * size, hand[1] - a[1] * 0.5f * size,
                a[2] * size, b[2] * size, c[2] * size, hand[2] - a[2] * 0.5f * size, 0, 0, 0, 1};
    }
}
