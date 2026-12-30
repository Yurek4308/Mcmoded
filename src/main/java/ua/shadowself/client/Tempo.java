package ua.shadowself.client;

import java.util.Arrays;

/**
 * Слух: з самого звуку платівки дізнається, де в ній долі й де гучно, тож танець попадає в такт будь-якій музиці, навіть із чужого мода.
 * Чиста математика: спектр шматочками, різкі сплески в ньому, найпевніший крок між ними й найкращий ланцюжок долей.
 */
final class Tempo {
    private static final int SIZE = 1024, HOP = 512;

    /** Готове: миті долей у секундах, гучність по пів секунди від 0 до 1, долей на хвилину. */
    static final class Beats {
        final float[] at, loud;
        final float bpm;

        Beats(float[] at, float[] loud, float bpm) {
            this.at = at;
            this.loud = loud;
            this.bpm = bpm;
        }

        /** Котра доля звучить на цій секунді; дробова частина - скільки вже минуло до наступної. */
        float phase(float sec) {
            float step = 60 / bpm;
            if (at.length < 2) return sec / step;
            if (sec <= at[0]) return (sec - at[0]) / step;
            int n = at.length;
            if (sec >= at[n - 1]) return n - 1 + (sec - at[n - 1]) / step;
            int i = Arrays.binarySearch(at, sec);
            if (i < 0) i = -i - 2;
            i = Math.max(0, Math.min(n - 2, i));
            return i + (sec - at[i]) / (at[i + 1] - at[i]);
        }

        float loud(float sec) {
            if (loud.length == 0) return 0.7f;
            float f = Math.max(0, Math.min(loud.length - 1.001f, sec * 2));
            int i = (int) f;
            return loud[i] + (loud[Math.min(loud.length - 1, i + 1)] - loud[i]) * (f - i);
        }
    }

    /** Рівний такт, коли послухати не вдалося. */
    static Beats steady(float bpm) {
        return new Beats(new float[0], new float[0], bpm);
    }

    private final float rate;
    private final float[] ring = new float[SIZE], window = new float[SIZE], re = new float[SIZE], im = new float[SIZE], last = new float[SIZE / 2];
    private float[] flux = new float[4096], power = new float[4096];
    private int filled, frames;

    Tempo(float rate) {
        this.rate = rate;
        for (int i = 0; i < SIZE; i++) window[i] = 0.5f - 0.5f * (float) Math.cos(2 * Math.PI * i / SIZE);
    }

    /** Наступний відлік звуку, від -1 до 1. */
    void feed(float s) {
        ring[filled++] = s;
        if (filled < SIZE) return;
        frame();
        System.arraycopy(ring, HOP, ring, 0, SIZE - HOP);
        filled = SIZE - HOP;
    }

    private void frame() {
        float sum = 0;
        for (int i = 0; i < SIZE; i++) {
            sum += ring[i] * ring[i];
            re[i] = ring[i] * window[i];
            im[i] = 0;
        }
        fft(re, im);
        float f = 0;
        for (int i = 1; i < SIZE / 2; i++) {
            float m = (float) Math.log1p(30 * Math.sqrt(re[i] * re[i] + im[i] * im[i]) / SIZE * 4), up = m - last[i];
            if (up > 0) f += up * (i < 6 ? 6 : i < 24 ? 2 : 1); // бочка й бас важать більше
            last[i] = m;
        }
        if (frames == flux.length) {
            flux = Arrays.copyOf(flux, frames * 2);
            power = Arrays.copyOf(power, frames * 2);
        }
        flux[frames] = f;
        power[frames++] = (float) Math.sqrt(sum / SIZE);
    }

    private static void fft(float[] a, float[] b) {
        int n = a.length;
        for (int i = 1, j = 0; i < n; i++) {
            int bit = n >> 1;
            for (; (j & bit) != 0; bit >>= 1) j ^= bit;
            j ^= bit;
            if (i < j) {
                float t = a[i];
                a[i] = a[j];
                a[j] = t;
                t = b[i];
                b[i] = b[j];
                b[j] = t;
            }
        }
        for (int len = 2; len <= n; len <<= 1) {
            double ang = -2 * Math.PI / len;
            float wr = (float) Math.cos(ang), wi = (float) Math.sin(ang);
            for (int i = 0; i < n; i += len) {
                float cr = 1, ci = 0;
                for (int k = 0; k < len / 2; k++) {
                    int p = i + k, q = p + len / 2;
                    float xr = a[q] * cr - b[q] * ci, xi = a[q] * ci + b[q] * cr;
                    a[q] = a[p] - xr;
                    b[q] = b[p] - xi;
                    a[p] += xr;
                    b[p] += xi;
                    float t = cr * wr - ci * wi;
                    ci = cr * wi + ci * wr;
                    cr = t;
                }
            }
        }
    }

    Beats finish() {
        int n = frames;
        float fps = rate / HOP;
        if (n < fps * 6) return steady(105);
        // Сплески над місцевим середнім
        float[] o = new float[n];
        int r = Math.round(fps * 0.4f);
        double run = 0;
        double[] sum = new double[n + 1];
        for (int i = 0; i < n; i++) sum[i + 1] = sum[i] + flux[i];
        for (int i = 0; i < n; i++) {
            int a = Math.max(0, i - r), b = Math.min(n, i + r);
            o[i] = (float) Math.max(0, flux[i] - (sum[b] - sum[a]) / (b - a) * 1.05);
            run += o[i] * o[i];
        }
        float norm = (float) Math.sqrt(run / n) + 1e-6f;
        for (int i = 0; i < n; i++) o[i] = Math.min(6, o[i] / norm);
        int lo = Math.round(fps * 60 / 178), hi = Math.round(fps * 60 / 58);
        float[] ac = new float[hi * 4 + 2];
        for (int l = Math.max(1, lo / 2); l < ac.length && l < n; l++) {
            double s = 0;
            for (int i = l; i < n; i++) s += o[i] * o[i - l];
            ac[l] = (float) (s / (n - l));
        }
        float best = -1, step = fps * 60 / 105;
        for (int l = lo; l <= hi; l++) {
            float bpm = fps * 60 / l, off = (float) (Math.log(bpm / 108) / Math.log(2)), like = (float) Math.exp(-0.5 * off * off / 0.36);
            float s = 0;
            for (int m = 1; m <= 4; m++) { // справжня доля повторюється й через дві, три, чотири
                float top = 0;
                for (int d = -m / 2 - 1; d <= m / 2 + 1; d++) if (l * m + d < ac.length) top = Math.max(top, ac[l * m + d]);
                s += top / (m == 1 ? 1 : 1.6f);
            }
            if (s * like > best) {
                best = s * like;
                step = l;
                if (l > lo && l < hi) {
                    float a = ac[l - 1], b = ac[l], c = ac[l + 1], d = a - 2 * b + c;
                    if (Math.abs(d) > 1e-6f) step = l + Math.max(-0.5f, Math.min(0.5f, 0.5f * (a - c) / d));
                }
            }
        }
        // Найкращий ланцюжок: і на сплески попадає, і крок тримає
        float[] score = new float[n], price = new float[Math.round(step * 2) + 2];
        int[] from = new int[n];
        int near = Math.max(1, Math.round(step / 2)), far = Math.round(step * 2);
        for (int d = near; d <= far; d++) {
            float q = (float) Math.log(d / step);
            price[d] = 260 * q * q / 6;
        }
        for (int i = 0; i < n; i++) {
            float top = 0;
            int at = -1;
            for (int d = near; d <= far && d <= i; d++) {
                float s = score[i - d] - price[d];
                if (s > top) {
                    top = s;
                    at = i - d;
                }
            }
            score[i] = o[i] + top;
            from[i] = at;
        }
        int end = n - 1;
        for (int i = Math.max(0, n - far); i < n; i++) if (score[i] > score[end]) end = i;
        float[] back = new float[n / near + 2];
        int k = 0;
        for (int i = end; i >= 0 && k < back.length; i = from[i]) back[k++] = (i * HOP + SIZE / 2f) / rate;
        float[] at = new float[k];
        for (int i = 0; i < k; i++) at[i] = back[k - 1 - i];
        int halves = (int) (n / fps * 2) + 1;
        float[] loud = new float[halves];
        int[] many = new int[halves];
        float peak = 1e-4f;
        for (int i = 0; i < n; i++) {
            int q = Math.min(halves - 1, (int) (i / fps * 2));
            loud[q] += power[i];
            many[q]++;
        }
        for (int i = 0; i < halves; i++) {
            loud[i] /= Math.max(1, many[i]);
            peak = Math.max(peak, loud[i]);
        }
        for (int i = 0; i < halves; i++) loud[i] = (float) Math.sqrt(Math.min(1, loud[i] / (peak * 0.75f)));
        return new Beats(at, loud, fps * 60 / step);
    }
}
