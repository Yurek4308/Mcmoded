package ua.shadowself.client;

/**
 * Перемальовує знімок гри тушшю: мокрі плями замість пікселів, контури там, де далеке ховається за близьким, папір і рвані краї.
 * Лише числа й жодного слова про гру, тож рахується осторонь від кадру й перевіряється окремо.
 */
public final class InkWash {
    public static final int W = 384, H = 448;

    private final int w, h, seed;
    private final float[][] c = new float[3][];
    private float[] l;

    private InkWash(int w, int h, int seed) {
        this.w = w;
        this.h = h;
        this.seed = seed;
    }

    /**
     * rgb - знімок удвічі більший за картину (768 на 896), depth - відстань у блоках до кожної точки або null; tone - барва туші.
     * Повертає W на H точок ARGB із прозорими рваними краями.
     */
    public static int[] paint(int[] rgb, float[] depth, int tone, int seed) {
        InkWash k = new InkWash(W, H, seed);
        for (int i = 0; i < 3; i++) k.c[i] = k.half(rgb, 16 - 8 * i);
        k.l = k.luma();
        float[] far = depth == null ? null : k.near(depth), lines = k.contours(rgb, depth);
        k.levels(far);
        float[][] raw = {k.c[0].clone(), k.c[1].clone(), k.c[2].clone()};
        for (int i = 0; i < 2; i++) k.wet(3 - i);
        k.colour(raw, far, tone);
        return k.paper(lines, far);
    }

    // ---- Знімок ----

    private float[] half(int[] rgb, int shift) {
        float[] o = new float[w * h];
        for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) {
            int i = y * 2 * w * 2 + x * 2;
            o[y * w + x] = ((rgb[i] >> shift & 255) + (rgb[i + 1] >> shift & 255) + (rgb[i + w * 2] >> shift & 255) + (rgb[i + w * 2 + 1] >> shift & 255)) / 1020f;
        }
        return o;
    }

    private float[] near(float[] depth) {
        float[] o = new float[w * h];
        for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) {
            int i = y * 2 * w * 2 + x * 2;
            o[y * w + x] = Math.min(Math.min(depth[i], depth[i + 1]), Math.min(depth[i + w * 2], depth[i + w * 2 + 1]));
        }
        return o;
    }

    private float[] luma() {
        float[] o = new float[w * h];
        for (int i = 0; i < o.length; i++) o[i] = c[0][i] * 0.32f + c[1][i] * 0.56f + c[2][i] * 0.12f;
        return o;
    }

    /** Далі за це - небо. */
    private static final float SKY = 380;

    /** Розтягнути світло й тінь: і печера, і полудень мають дати повну гаму туші. Небо рахується окремо, щоб не вибілити чи не затопити землю. */
    private void levels(float[] far) {
        int[] bins = new int[256], sky = new int[256];
        int land = 0;
        for (int i = 0; i < l.length; i++) if (far == null || far[i] < SKY) {
            bins[clamp((int) (l[i] * 255), 0, 255)]++;
            land++;
        } else sky[clamp((int) (l[i] * 255), 0, 255)]++;
        float under = part(sky, 0.03f), over = part(sky, 0.97f), air = part(sky, 0.5f);
        boolean split = far != null && land > l.length / 12;
        if (!split) for (int i = 0; i < l.length; i++) if (far != null && far[i] >= SKY) bins[clamp((int) (l[i] * 255), 0, 255)]++;
        float low = part(bins, 0.02f), high = Math.max(low + 0.16f, part(bins, 0.985f)), mid = (part(bins, 0.5f) - low) / (high - low);
        float g = (float) (Math.log(0.40) / Math.log(clamp(mid, 0.12f, 0.88f))); // середина знімка стає темнуватою серединою картини
        g = clamp(g, 0.55f, split ? 1.5f : 1.3f);
        for (int i = 0; i < l.length; i++) {
            float v = clamp((l[i] - low) / (high - low), 0, 1), to = 0.05f + 0.95f * (float) Math.pow(v, g);
            if (split && far[i] >= SKY) to = clamp(0.19f + 0.53f * air + 0.50f * ((l[i] - (under + over) / 2) / Math.max(0.22f, over - under)), 0.05f, 0.97f);
            float k = to / Math.max(0.02f, l[i]);
            for (float[] ch : c) ch[i] = clamp(ch[i] * k, 0, 1.4f);
            l[i] = to;
        }
    }

    private static float part(int[] bins, float share) {
        int all = 0, sum = 0;
        for (int b : bins) all += b;
        for (int i = 0; i < 256; i++) if ((sum += bins[i]) >= all * share) return i / 255f;
        return 1;
    }

    // ---- Контури ----

    /** Лінії на повному знімку, щоб вийшли гладкими: де рветься відстань і де різко темнішає. */
    private float[] contours(int[] rgb, float[] depth) {
        int W2 = w * 2, H2 = h * 2;
        float[] e = new float[W2 * H2], g = new float[W2 * H2];
        for (int i = 0; i < g.length; i++) g[i] = ((rgb[i] >> 16 & 255) * 0.32f + (rgb[i] >> 8 & 255) * 0.56f + (rgb[i] & 255) * 0.12f) / 255f;
        float[] thin = blur(g, W2, H2, 2), wide = blur(g, W2, H2, 5);
        for (int y = 2; y < H2 - 2; y++) for (int x = 2; x < W2 - 2; x++) {
            int i = y * W2 + x;
            float v = clamp(((wide[i] - thin[i]) / (wide[i] + 0.10f) - 0.045f) * 9, 0, 0.62f);
            if (depth != null) {
                float d = depth[i], a = Math.abs(depth[i - 2] + depth[i + 2] - 2 * d), b = Math.abs(depth[i - 2 * W2] + depth[i + 2 * W2] - 2 * d);
                float step = clamp((Math.max(a, b) / (0.10f + d * 0.055f) - 0.55f) * 1.5f, 0, 1), fade = clamp(1.35f - d / 70, 0.12f, 1);
                v = Math.max(v * clamp(1.25f - d / 26, 0.1f, 1), step * fade);
            }
            e[i] = v;
        }
        e = blur(e, W2, H2, 1);
        float[] o = new float[w * h];
        for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) {
            int i = y * 2 * W2 + x * 2;
            o[y * w + x] = clamp((e[i] + e[i + 1] + e[i + W2] + e[i + W2 + 1]) * 0.36f, 0, 1);
        }
        return o;
    }

    /** Розмиття віконцем у два проходи. */
    private static float[] blur(float[] s, int w, int h, int r) {
        float[] t = new float[s.length], o = new float[s.length];
        for (int y = 0; y < h; y++) {
            float sum = 0;
            for (int x = -r; x <= r; x++) sum += s[y * w + clamp(x, 0, w - 1)];
            for (int x = 0; x < w; x++) {
                t[y * w + x] = sum / (2 * r + 1);
                sum += s[y * w + Math.min(w - 1, x + r + 1)] - s[y * w + Math.max(0, x - r)];
            }
        }
        for (int x = 0; x < w; x++) {
            float sum = 0;
            for (int y = -r; y <= r; y++) sum += t[clamp(y, 0, h - 1) * w + x];
            for (int y = 0; y < h; y++) {
                o[y * w + x] = sum / (2 * r + 1);
                sum += t[Math.min(h - 1, y + r + 1) * w + x] - t[Math.max(0, y - r) * w + x];
            }
        }
        return o;
    }

    // ---- Мокрий пензель ----

    /** Кувахара: кожна точка бере барву з того сусіднього клаптя, де найрівніше. Пікселі зливаються в плями, а краї лишаються. */
    private void wet(int r) {
        double[][] sum = new double[5][(w + 1) * (h + 1)];
        for (int y = 0; y < h; y++) {
            double[] row = new double[5];
            for (int x = 0; x < w; x++) {
                int i = y * w + x, j = (y + 1) * (w + 1) + x + 1;
                row[0] += c[0][i];
                row[1] += c[1][i];
                row[2] += c[2][i];
                row[3] += l[i];
                row[4] += l[i] * l[i];
                for (int k = 0; k < 5; k++) sum[k][j] = sum[k][j - w - 1] + row[k];
            }
        }
        for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) {
            double r0 = 0, r1 = 0, r2 = 0, all = 0;
            for (int q = 0; q < 4; q++) {
                int x0 = clamp(q % 2 == 0 ? x - r : x, 0, w - 1), x1 = clamp(q % 2 == 0 ? x : x + r, 0, w - 1) + 1, y0 = clamp(q < 2 ? y - r : y, 0, h - 1), y1 = clamp(q < 2 ? y : y + r, 0, h - 1) + 1;
                int a = y0 * (w + 1) + x0, b = y0 * (w + 1) + x1, d = y1 * (w + 1) + x0, e = y1 * (w + 1) + x1, n = (x1 - x0) * (y1 - y0);
                double m = (sum[3][e] - sum[3][b] - sum[3][d] + sum[3][a]) / n, var = Math.max(0, (sum[4][e] - sum[4][b] - sum[4][d] + sum[4][a]) / n - m * m), k = 1 / (1e-5 + var * var * 4000 + var);
                k *= k;
                r0 += k * (sum[0][e] - sum[0][b] - sum[0][d] + sum[0][a]) / n;
                r1 += k * (sum[1][e] - sum[1][b] - sum[1][d] + sum[1][a]) / n;
                r2 += k * (sum[2][e] - sum[2][b] - sum[2][d] + sum[2][a]) / n;
                all += k;
            }
            int i = y * w + x;
            c[0][i] = (float) (r0 / all);
            c[1][i] = (float) (r1 / all);
            c[2][i] = (float) (r2 / all);
        }
        l = luma();
    }

    // ---- Барва ----

    private void colour(float[][] raw, float[] far, int tone) {
        float[] t = {(tone >> 16 & 255) / 255f, (tone >> 8 & 255) / 255f, (tone & 255) / 255f}, dark = {0.055f + 0.05f * t[0], 0.030f + 0.05f * t[1], 0.085f + 0.06f * t[2]}, light = {0.97f, 0.90f, 0.82f};
        float[] glow = new float[l.length];
        for (int i = 0; i < l.length; i++) { // вогонь і лава лишаються теплими навіть у туші
            float max = Math.max(raw[0][i], Math.max(raw[1][i], raw[2][i]));
            glow[i] = clamp((raw[0][i] - raw[2][i] - 0.30f) * 2.6f, 0, 1) * clamp((max - 0.62f) * 3, 0, 1);
        }
        glow = blur(blur(glow, w, h, 7), w, h, 7);
        for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) {
            int i = y * w + x;
            float a = noise(x / 74f, y / 92f, 40, 4) - 0.5f, b = noise(x / 52f, y / 60f, 41, 3) - 0.5f;
            float v = clamp(l[i] * (1 + a * 0.62f), 0, 1);
            if (far != null && far[i] < SKY) { // далечінь тане в туман
                float mist = clamp((far[i] - 18) / 90, 0, 1) * (0.42f + 0.9f * (noise(x / 150f, y / 34f, 42, 4) - 0.35f));
                v = v + (0.52f - v) * clamp(mist, 0, 0.72f);
            }
            float warm = clamp(glow[i] * 2.4f, 0, 1);
            for (int k = 0; k < 3; k++) {
                float ink = v < 0.5f ? dark[k] + (t[k] * 0.62f - dark[k]) * smooth(v * 2) : t[k] * 0.62f + (light[k] - t[k] * 0.62f) * smooth(v * 2 - 1);
                float own = c[k][i] * (0.35f + 0.65f * v), keep = (far != null && far[i] >= SKY ? 0.46f : 0.26f) + 0.50f * warm;
                float o = ink + (own - ink) * keep + (k == 0 ? 0.09f : k == 1 ? -0.015f : -0.06f) * b * (0.3f + v);
                o += new float[]{0.42f, 0.20f, 0.03f}[k] * glow[i] * 0.75f;
                c[k][i] = o;
            }
        }
    }

    // ---- Папір ----

    private int[] paper(float[] lines, float[] far) {
        int[] o = new int[w * h];
        float[] drops = drops();
        java.util.Random grain = new java.util.Random(seed * 31L + 5);
        float black0 = 0.050f, black1 = 0.028f, black2 = 0.085f;
        for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) {
            int i = y * w + x;
            float nx = x * 2f / w - 1, ny = y * 2f / h - 1, vig = 1 - 0.40f * (float) Math.pow(clamp(nx * nx * 0.8f + ny * ny * 0.7f, 0, 1.4f), 1.3);
            float press = 0.55f + 0.9f * noise(x / 21f, y / 21f, 43, 3), line = clamp(lines[i] * press, 0, 1) * 0.92f, tooth = 1 + (float) grain.nextGaussian() * 0.028f + (noise(x / 2.3f, y / 2.3f, 44, 2) - 0.5f) * 0.11f;
            float r = c[0][i] * vig * tooth, g = c[1][i] * vig * tooth, b = c[2][i] * vig * tooth;
            r += (black0 - r) * line;
            g += (black1 - g) * line;
            b += (black2 - b) * line;
            // Рваний мокрий край: туш трохи темніє там, де висохла останньою
            float side = Math.min(Math.min(x, w - 1 - x), Math.min(y, h - 1 - y)), torn = side - 5 - 30 * Math.max(0, noise(x / 34f, y / 34f, 45, 5) - 0.36f) - 5 * noise(x / 5f, y / 5f, 46, 2);
            float a = clamp(torn / 2.6f, 0, 1), rim = clamp(1 - Math.abs(torn - 3) / 4, 0, 1) * 0.55f;
            r *= 1 - rim;
            g *= 1 - rim;
            b *= 1 - rim;
            if (drops[i] > a) {
                float k = drops[i] - a;
                r += (black0 * 1.4f - r) * k;
                g += (black1 * 1.4f - g) * k;
                b += (black2 * 1.4f - b) * k;
                a = drops[i];
            }
            o[i] = (int) (a * 255 + 0.5f) << 24 | (int) (clamp(r, 0, 1) * 255) << 16 | (int) (clamp(g, 0, 1) * 255) << 8 | (int) (clamp(b, 0, 1) * 255);
        }
        return o;
    }

    /** Бризки туші довкола країв. */
    private float[] drops() {
        float[] o = new float[w * h];
        java.util.Random r = new java.util.Random(seed * 77L + 3);
        for (int k = 0; k < 64; k++) {
            float side = r.nextFloat(), along = r.nextFloat(), in = 3 + (float) Math.abs(r.nextGaussian()) * 16, size = 0.6f + r.nextFloat() * r.nextFloat() * r.nextFloat() * 5.2f;
            float x = side < 0.5f ? along * w : side < 0.75f ? in : w - in, y = side >= 0.5f ? along * h : side < 0.25f ? in : h - in;
            for (int j = (int) (y - size - 1); j <= y + size + 1; j++) for (int i = (int) (x - size - 1); i <= x + size + 1; i++) {
                if (i < 1 || j < 1 || i >= w - 1 || j >= h - 1) continue;
                float d = (float) Math.hypot(i - x, j - y);
                o[j * w + i] = Math.max(o[j * w + i], clamp(size - d + 0.5f, 0, 1) * 0.92f);
            }
        }
        return o;
    }

    // ---- Дрібниці ----

    private float noise(float x, float y, int salt, int octaves) {
        float sum = 0, all = 0, k = 1;
        for (int i = 0; i < octaves; i++, k *= 0.5f, x *= 2, y *= 2) {
            int xi = (int) Math.floor(x), yi = (int) Math.floor(y);
            float fx = smooth(x - xi), fy = smooth(y - yi);
            float a = hash(xi, yi, salt + i * 7), b = hash(xi + 1, yi, salt + i * 7), d = hash(xi, yi + 1, salt + i * 7), e = hash(xi + 1, yi + 1, salt + i * 7);
            sum += k * (a + (b - a) * fx + (d - a + (e - d - b + a) * fx) * fy);
            all += k;
        }
        return sum / all;
    }

    private float hash(int x, int y, int salt) {
        int n = x * 374761393 + y * 668265263 + (salt + seed * 131) * 1274126177;
        n = (n ^ n >>> 13) * 1103515245;
        return ((n ^ n >>> 16) & 0xFFFFFF) / 16777215f;
    }

    private static float smooth(float t) {
        t = clamp(t, 0, 1);
        return t * t * (3 - 2 * t);
    }

    private static float clamp(float v, float a, float b) {
        return v < a ? a : Math.min(v, b);
    }

    private static int clamp(int v, int a, int b) {
        return v < a ? a : Math.min(v, b);
    }
}
