package ua.shadowself.client;

/** Світло на гранях кузні: чиста математика, спільна для гри й для перегляду форм. */
final class Steel {
    private static final float D = 0.70710678f;
    /** З осей кузні в простір предмета. */
    static final float[] ITEM = {D, D, 0, 0.5f, D, -D, 0, 0.5f, 0, 0, 1, 0.5f, 0, 0, 0, 1};
    private static final float[] LIGHT = {0.337f, 0.848f, 0.289f};

    private Steel() {
    }

    /**
     * Колір точки (0..1): n - нормаль, x, y, z - точка відносно ока. Вороний метал: гострий відблиск, відбите небо й холодний обідок.
     * gloss - наскільки поверхня полірована.
     */
    static void shade(float n0, float n1, float n2, float x, float y, float z, int color, float lit, float gloss, float[] to) {
        float l = (float) Math.sqrt(x * x + y * y + z * z) + 1e-6f, ex = -x / l, ey = -y / l, ez = -z / l;
        float f = n0 * ex + n1 * ey + n2 * ez, side = f < 0 ? -1 : 1, nx = n0 * side, ny = n1 * side, nz = n2 * side;
        f = Math.min(1, f * side);
        float rim = 1 - f;
        rim = rim * rim * rim;
        float hx = ex + LIGHT[0], hy = ey + LIGHT[1], hz = ez + LIGHT[2], hl = (float) Math.sqrt(hx * hx + hy * hy + hz * hz) + 1e-6f, h = Math.max(0, (nx * hx + ny * hy + nz * hz) / hl);
        float h2 = h * h, h4 = h2 * h2, h8 = h4 * h4, h16 = h8 * h8, dark = 1 - lit;
        float shine = (0.75f * h16 * h16 * h8 + 0.14f * h4) * gloss * dark;
        // Відбите небо: рівна холодна смуга над обрієм і темрява під ним
        float ry = 2 * f * ny - ey, sky = Math.max(0, Math.min(1, ry * 2.2f + 0.35f));
        sky = sky * sky * (3 - 2 * sky) * (0.1f + 0.5f * rim) * gloss * dark;
        float lamp = Math.max(0, nx * LIGHT[0] + ny * LIGHT[1] + nz * LIGHT[2]), k = 0.62f + 0.75f * lamp;
        k += (1 - k) * lit;
        to[0] = Math.min(1, (color >> 16 & 255) / 255f * k + 0.82f * shine + 0.5f * sky + 0.12f * rim * dark);
        to[1] = Math.min(1, (color >> 8 & 255) / 255f * k + 0.8f * shine + 0.55f * sky + 0.08f * rim * dark);
        to[2] = Math.min(1, (color & 255) / 255f * k + shine + 0.78f * sky + 0.22f * rim * dark);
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
