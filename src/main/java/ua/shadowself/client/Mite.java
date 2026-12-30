package ua.shadowself.client;

/**
 * Маленька пласка тінь, яка бігає картинами. Складена з крапель і мазків; чиста математика: куди малювати, вирішує той, хто кличе.
 * Одиниця - її зріст, ноги в нулі, вісь y донизу, як на екрані.
 */
final class Mite {
    /** Чотирикутник із кольором ARGB на кожен кут. */
    interface Sink {
        void quad(float ax, float ay, float bx, float by, float cx, float cy, float dx, float dy, int a, int b, int c, int d);
    }

    static final int INK = 0xFF120A22, RIM = 0xFF6A45B0, EYES = 0xFFEBDFFF;
    private static final float TAU = (float) (Math.PI * 2);

    private final Sink out;
    private final float x, y, size, side, wide, high;
    /** Скрізь множиться прозорість. */
    private final float alpha;

    /** wide і high - наскільки її сплющило чи витягло. */
    Mite(Sink out, float x, float y, float size, float side, float wide, float high, float alpha) {
        this.out = out;
        this.x = x;
        this.y = y;
        this.size = size;
        this.side = side;
        this.wide = wide;
        this.high = high;
        this.alpha = alpha;
    }

    private float px(float u) {
        return x + u * side * wide * size;
    }

    private float py(float v) {
        return y + v * high * size;
    }

    static int fade(int argb, float k) {
        return Math.max(0, Math.min(255, Math.round((argb >>> 24) * k))) << 24 | argb & 0xFFFFFF;
    }

    /** Мазок від точки до точки з круглими кінцями. */
    void stroke(float ax, float ay, float bx, float by, float ra, float rb, int color) {
        int c = fade(color, alpha);
        float x0 = px(ax), y0 = py(ay), x1 = px(bx), y1 = py(by), dx = x1 - x0, dy = y1 - y0, l = (float) Math.sqrt(dx * dx + dy * dy), r0 = ra * size, r1 = rb * size;
        if (l < 1e-4f) {
            dx = 0;
            dy = 1;
            l = 1;
        }
        dx /= l;
        dy /= l;
        out.quad(x0 - dy * r0, y0 + dx * r0, x1 - dy * r1, y1 + dx * r1, x1 + dy * r1, y1 - dx * r1, x0 + dy * r0, y0 - dx * r0, c, c, c, c);
        cap(x0, y0, -dx, -dy, r0, c);
        cap(x1, y1, dx, dy, r1, c);
    }

    private void cap(float cx, float cy, float dx, float dy, float r, int c) {
        float px = -dy * r, py = dx * r;
        for (int i = 0; i < 6; i++) {
            float a = (i + 1) * TAU / 12, s = (float) Math.sin(a), k = (float) Math.cos(a), qx = (-dy * k + dx * s) * r, qy = (dx * k + dy * s) * r;
            out.quad(cx, cy, cx + px, cy + py, cx + qx, cy + qy, cx, cy, c, c, c, c);
            px = qx;
            py = qy;
        }
    }

    void blob(float ax, float ay, float r, int color) {
        stroke(ax, ay, ax + 0.0001f, ay, r, r, color);
    }

    private static float sin(float a) {
        return (float) Math.sin(a);
    }

    private static float cos(float a) {
        return (float) Math.cos(a);
    }

    /**
     * stride - фаза бігу, pace - наскільки біжить, air - у повітрі: від -1 (злітає) до 1 (падає), 0 - на землі; swim - пливе;
     * wind - куди відносить шлейф, wave - махає рукою, eyes - наскільки розплющені очі.
     */
    void draw(float time, float stride, float pace, float air, float swim, float wind, float wave, float eyes, int ink, int rim, int light) {
        for (int pass = 0; pass < 2; pass++) { // спершу світний обідок, потім саме чорнило
            float fat = pass == 0 ? 0.035f : 0;
            int c = pass == 0 ? rim : ink;
            boolean up = Math.abs(air) > 0.05f;
            float bob = up ? 0 : 0.035f * Math.abs(cos(stride)) * pace, lean = 0.1f * pace + 0.1f * swim, breath = 0.012f * sin(time * 2.4f) * (1 - pace);
            float hipY = -0.36f - bob, neckX = lean, neckY = -0.68f - bob - breath;
            // Шлейф: три стрічки, що тягнуться слідом
            for (int j = 0; j < 3; j++) {
                float ax = neckX * 0.8f - 0.02f, ay = neckY + 0.04f + 0.05f * j;
                for (int i = 0; i < 5; i++) {
                    float t = (i + 1) / 5f, sway = 0.05f * sin(time * 7 - i * 0.9f + j * 2) * t, drag = 0.1f + 0.62f * pace + 0.3f * Math.abs(air);
                    float bx = neckX * 0.8f - 0.05f - (drag + wind) * 0.55f * t - 0.03f * j * t, by = neckY + 0.06f + 0.05f * j + (0.52f - 0.36f * Math.min(1, drag)) * t + sway - 0.32f * air * t;
                    stroke(ax, ay, bx, by, 0.075f * (1 - t * 0.75f) + fat, 0.075f * (1 - Math.min(1, t + 0.2f) * 0.78f) + fat, c);
                    ax = bx;
                    ay = by;
                }
            }
            // Ноги з колінами
            for (int i = 0; i < 2; i++) {
                float p = stride + i * TAU / 2, a = up ? (i == 0 ? -0.55f : 0.25f) - 0.25f * air : 0.75f * sin(p) * pace, b = up ? (i == 0 ? 1.1f : 0.7f) : (0.15f + 1.15f * Math.max(0, cos(p))) * pace;
                if (swim > 0) {
                    a = 1.25f + 0.4f * sin(p * 2);
                    b = 0.2f + 0.25f * Math.max(0, cos(p * 2));
                }
                float kx = neckX * 0.3f + 0.19f * sin(-a) * -1, ky = hipY + 0.19f * cos(a);
                kx = neckX * 0.3f + 0.19f * sin(a) * (swim > 0 ? -1 : 1);
                float d = swim > 0 ? a + b : a - b, fx = kx + 0.18f * sin(d) * (swim > 0 ? -1 : 1), fy = ky + 0.18f * cos(d);
                stroke(neckX * 0.3f, hipY, kx, ky, 0.07f + fat, 0.055f + fat, c);
                stroke(kx, ky, fx, fy, 0.055f + fat, 0.045f + fat, c);
                stroke(fx, fy, fx + 0.06f, fy, 0.045f + fat, 0.035f + fat, c);
            }
            // Тулуб
            stroke(neckX * 0.3f, hipY, neckX, neckY, 0.105f + fat, 0.115f + fat, c);
            // Руки
            for (int i = 0; i < 2; i++) {
                float p = stride + (1 - i) * TAU / 2, a = up ? (i == 0 ? 2.1f : -1.6f) - 0.3f * air : 0.8f * sin(p) * pace + (i == 0 ? 0.12f : -0.12f), b = up ? 0.4f : 0.3f + 0.8f * pace;
                if (swim > 0) {
                    a = 1.9f + 0.7f * sin(p);
                    b = 0.3f;
                }
                if (i == 0 && wave > 0) {
                    a += (1.95f + 0.45f * sin(time * 9) - a) * wave;
                    b += (0.35f - b) * wave;
                }
                float ex = neckX + 0.15f * sin(a), ey = neckY + 0.05f + 0.15f * cos(a), hx = ex + 0.14f * sin(a + b), hy = ey + 0.14f * cos(a + b);
                stroke(neckX, neckY + 0.05f, ex, ey, 0.05f + fat, 0.042f + fat, c);
                stroke(ex, ey, hx, hy, 0.042f + fat, 0.036f + fat, c);
            }
            // Голова з двома чубчиками-краплями
            float hx = neckX + 0.035f, hy = neckY - 0.17f;
            blob(hx, hy, 0.155f + fat, c);
            stroke(hx - 0.06f, hy - 0.1f, hx - 0.14f - 0.05f * pace - 0.08f * wind, hy - 0.22f + 0.03f * sin(time * 5) - 0.08f * air, 0.06f + fat, 0.012f + fat, c);
            stroke(hx + 0.03f, hy - 0.11f, hx - 0.02f - 0.05f * pace - 0.08f * wind, hy - 0.25f + 0.03f * sin(time * 5 + 1) - 0.08f * air, 0.05f + fat, 0.01f + fat, c);
            if (pass == 1 && eyes > 0.05f) for (int i = 0; i < 2; i++) {
                float ex = hx + 0.015f + i * 0.095f;
                stroke(ex, hy - 0.035f * eyes, ex, hy + 0.035f * eyes, 0.026f, 0.026f, light);
            }
        }
    }
}
