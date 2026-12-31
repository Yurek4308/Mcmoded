package ua.shadowself.client;

import java.util.function.IntFunction;

/**
 * Гнів: хижак, що догоріло прокинувся. Чорне лезо з розжареною тріщиною виходить із його пащі, краї лиже чорний вогонь,
 * а довкола ширяє зграя ікл-клинків. У замаху вогонь стелиться за рукою, а зграя розлітається й наздоганяє.
 */
final class WrathForge extends BeastForge {
    private final Cut[] brand, tusk;
    private final float[][] past = new float[24][];

    WrathForge(Out out, Skin k, State s) {
        super(out, k, s);
        brand = mirror(new Cut(0, 0, k.edge(), 0.95f, 0), new Cut(0.045f, 0.22f, k.edge(), 0.6f, 0), new Cut(0.045f, 0.22f, k.lite(), 0, 0), new Cut(0.2f, 0.66f, k.mid(), 0, 0.3f), new Cut(0.2f, 0.66f, BLACK, 0, 0),
                new Cut(0.24f, 0.86f, k.lite(), 0, 0), new Cut(0.29f, 0.94f, k.dark(), 0, 0.6f), new Cut(0.4f, 1, k.dark(), 0, 0.8f), new Cut(0.425f, 1, k.glow(), 0.4f, 0, true), new Cut(0.45f, 0.5f, k.edge(), 0.9f, 0, true), new Cut(0.5f, 0.38f, k.core(), 1, 0, true));
        tusk = new Cut[]{new Cut(0, 0.25f, k.mid(), 0, 0), new Cut(0.14f, 0.85f, k.lite(), 0, 0), new Cut(0.36f, 1, k.dark(), 0, 0.5f), new Cut(0.62f, 0.82f, k.mid(), 0, 0.3f), new Cut(0.8f, 0.45f, k.glow(), 0.5f, 0), new Cut(0.9f, 0.24f, k.edge(), 0.9f, 0), new Cut(1, 0, k.core(), 1, 0)};
        iris = new int[]{0x140A1E, 0x4A1E6E, 0x0C0512, shade(k.glow(), 0.45f), k.glow(), k.edge(), blend(k.edge(), k.core(), 0.4f), blend(k.edge(), k.core(), 0.7f), k.core()};
    }

    private static Cut[] mirror(Cut... half) {
        Cut[] all = new Cut[half.length * 2 - 1];
        for (int i = 0; i < half.length; i++) {
            Cut c = half[i];
            all[i] = c;
            all[all.length - 1 - i] = new Cut(1 - c.s(), c.h(), c.color(), c.lit(), c.vein(), c.groove());
        }
        return all;
    }

    private static float mod(float v) {
        return v - (float) Math.floor(v);
    }

    /** Стале випадкове число 0..1 за номером. */
    private static float rnd(int seed) {
        return mod(sin(seed * 12.9898f) * 43758.547f);
    }

    // ---- Пам'ять про замах ----

    /** Де все було lag тіків тому, в осях теперішньої зброї. */
    private float[] was(float lag) {
        if (s.drift() == null || lag < 0.06f) return null;
        int i = Math.min(past.length - 1, Math.round(lag * 6));
        return past[i] == null ? past[i] = s.drift().back(i / 6f) : past[i];
    }

    private float[] bend(float[] v, float lag) {
        float[] m = was(lag);
        return m == null ? v : Rig.at(m, v[0], v[1], v[2]);
    }

    // ---- Чорний вогонь ----

    /**
     * Язик чорного вогню: темний усередині, розжарений по краях. Виростає, гнеться й відривається.
     * dir - куди горить, turn - як повернутий довкола себе, lag - наскільки вже відстала його основа.
     */
    private void flame(float[] at, float[] dir, float length, float wide, float turn, int seed, float lag) {
        if (!s.rich() && seed % 2 != 0) return;
        float life = mod(time * (0.02f + 0.011f * rnd(seed * 7 + 2)) + rnd(seed * 3 + 1)), k = (float) Math.sqrt(sin(life * PI)) * ease(s.grow() * 1.5f - 0.4f);
        if (k < 0.1f) return;
        float[] d = dir.clone();
        norm(d);
        float[] x = Math.abs(d[2]) < 0.9f ? cross(d, new float[]{0, 0, 1}) : cross(d, new float[]{0, 1, 0});
        norm(x);
        float[] y = cross(d, x), side = new float[3], up = new float[3];
        for (int j = 0; j < 3; j++) {
            side[j] = x[j] * cos(turn) + y[j] * sin(turn);
            up[j] = y[j] * cos(turn) - x[j] * sin(turn);
        }
        int n = s.rich() ? 8 : 5;
        float g = length * (0.5f + 0.65f * life) * (1 + 0.4f * s.spread()), lift = Math.max(0, life - 0.62f) * length * 0.9f;
        float[][] mid = new float[n][], l = new float[n][], r = new float[n][], li = new float[n][], ri = new float[n][];
        for (int i = 0; i < n; i++) {
            float t = i / (n - 1f), far = lift + g * t, sway = 0.19f * g * t * sin(time * 0.21f + seed * 1.9f - t * 5.2f), roll = 0.12f * g * t * cos(time * 0.17f + seed * 2.3f - t * 4);
            float w = wide * k * (float) Math.pow(1 - t, 0.95) * (0.7f + 0.85f * sin(PI * Math.min(1, t * 1.6f + 0.1f))) * (1 + 0.2f * sin(t * 9 - time * 0.33f + seed)) * Math.min(1, 0.3f + t * 4);
            float[] c = new float[3], a = new float[3], b = new float[3], ai = new float[3], bi = new float[3];
            for (int j = 0; j < 3; j++) {
                c[j] = at[j] + d[j] * far + side[j] * sway + up[j] * roll;
                a[j] = c[j] - side[j] * w;
                b[j] = c[j] + side[j] * w;
                ai[j] = c[j] - side[j] * w * 0.62f + up[j] * w * 0.3f;
                bi[j] = c[j] + side[j] * w * 0.62f + up[j] * w * 0.3f;
                c[j] += up[j] * w * 0.42f;
            }
            float late = lag + 2.4f * t;
            mid[i] = bend(c, late);
            l[i] = bend(a, late);
            r[i] = bend(b, late);
            li[i] = bend(ai, late);
            ri[i] = bend(bi, late);
        }
        for (int i = 0; i + 1 < n; i++) {
            float t = i / (n - 1f), u = (i + 1) / (n - 1f);
            int e0 = blend(skin.edge(), skin.glow(), t * 1.5f), e1 = blend(skin.edge(), skin.glow(), u * 1.5f), c0 = t < 0.13f ? blend(skin.edge(), skin.glow(), t * 7) : blend(skin.glow(), BLACK, 0.15f + (t - 0.13f) * 3.4f), c1 = blend(skin.glow(), BLACK, 0.15f + (u - 0.13f) * 3.4f), i0 = blend(skin.glow(), BLACK, 0.55f + t * 3), i1 = blend(skin.glow(), BLACK, 0.55f + u * 3);
            out.face(l[i], l[i + 1], li[i + 1], li[i], e0, e1, i1, i0, 0.85f, 0, CRYSTAL, null);
            out.face(r[i], r[i + 1], ri[i + 1], ri[i], e0, e1, i1, i0, 0.85f, 0, CRYSTAL, null);
            out.face(li[i], li[i + 1], mid[i + 1], mid[i], i0, i1, c1, c0, 0.75f - 0.5f * t, 0.25f, CRYSTAL, null);
            out.face(ri[i], ri[i + 1], mid[i + 1], mid[i], i0, i1, c1, c0, 0.75f - 0.5f * t, 0.25f, CRYSTAL, null);
        }
        int m = n / 2;
        out.beam(mid[0], mid[m], wide * 2.4f, skin.glow(), 0.36f * k);
        out.beam(mid[m], mid[n - 2], wide * 1.1f, skin.glow(), 0.5f * k);
    }

    private void flame(float a, float b, float da, float db, float length, float wide, int seed) {
        flame(new float[]{a, b, 0.012f * (rnd(seed * 5) - 0.5f)}, new float[]{da, db, 0.5f * (rnd(seed * 11) - 0.5f)}, length, wide, (rnd(seed * 13) - 0.5f) * 2.4f, seed, late(a));
    }

    /** Чим далі від руки, тим більше відстає. */
    private float late(float a) {
        return Math.max(0, Math.abs(a - hold) - 0.12f) * 0.8f;
    }

    private float hold = -0.3f;

    /** Круглі жарини зриваються й летять за вогнем. */
    private void embers(IntFunction<float[]> from, float da, float db, int count, float far) {
        if (!s.rich()) return;
        for (int i = 0; i < count; i++) {
            float life = mod(time * 0.015f * (1 + rnd(i * 5)) + rnd(i * 7)), k = sin(life * PI) * s.grow();
            float[] c = from.apply(i), p = bend(new float[]{c[0] + da * far * life + 0.03f * sin(time * 0.1f + i), c[1] + db * far * life + 0.09f * (rnd(i * 3) - 0.5f) + 0.03f * sin(time * 0.13f + i * 2), 0.12f * (rnd(i * 11) - 0.5f)}, late(c[0]) + 3.4f * life);
            out.spot(p, 0.05f * k + 0.008f, skin.glow(), k);
            out.spot(p, 0.017f, skin.core(), k);
        }
    }

    // ---- Зграя ----

    /** Ікло-клинок: корінь у початку осей, вістря вздовж a, вигин до +b. */
    private void tusk() {
        int n = s.rich() ? 7 : 5;
        float[][] l = new float[n][], r = new float[n][];
        float[] th = new float[n];
        for (int i = 0; i < n; i++) {
            float t = i / (n - 1f), w = 0.056f * (float) Math.pow(1 - t, 0.62) * (0.7f + 0.5f * sin(PI * Math.min(1, t * 1.5f + 0.12f))), c = 0.2f * t * t - 0.02f, slope = 0.8f * t;
            l[i] = new float[]{0.5f * t + w * slope * 0.7f, c - w};
            r[i] = new float[]{0.5f * t - w * slope * 0.7f, c + w};
            th[i] = 0.019f * (1 - 0.8f * t);
        }
        loft(l, r, th, null, tusk, STEEL);
        for (int i = 0; i + 1 < n; i++) out.beam(q(r[i], 0), q(r[i + 1], 0), 0.052f * (1 - 0.8f * i / (n - 2f)), skin.glow(), 0.8f);
        for (int k = -1; k <= 1; k += 2) {
            float[] a = {0.01f, 0.035f * k, 0}, b = {-0.05f, 0.075f * k, 0}, c = {0.055f, 0.03f * k, 0.012f}, d = {0.055f, 0.03f * k, -0.012f};
            out.face(c, a, b, b, skin.lite(), skin.mid(), skin.edge(), skin.edge(), 0.1f, 0, STEEL, null);
            out.face(d, a, b, b, skin.lite(), skin.mid(), skin.edge(), skin.edge(), 0.1f, 0, STEEL, null);
        }
        out.spot(new float[]{0.02f, 0, 0}, 0.13f, skin.edge(), 0.65f);
    }

    /** Одне ікло на своєму місці home; loose - наскільки спізнюється, tail - чи тягне за собою вогонь. */
    void fly(float[] home, int seed, float loose, boolean tail) {
        float g = ease(s.grow() * 1.8f - 0.5f - 0.3f * rnd(seed * 17));
        if (g < 0.03f) return;
        if (g < 1) home = Rig.mul(Rig.move((1 - g) * 0.4f * (rnd(seed) - 0.5f), (1 - g) * 0.7f * (rnd(seed * 3) - 0.5f), (1 - g) * 0.7f * (rnd(seed * 5) - 0.5f)), home, Rig.rotZ((1 - g) * 260), Rig.scale(g));
        float lag = loose * (0.5f + 1.6f * rnd(seed * 19));
        float[] m = was(lag), at = m == null ? home : Rig.mul(m, home);
        moved(at, this::tusk);
        if (!tail || !s.rich()) return;
        float size = (float) Math.sqrt(home[0] * home[0] + home[4] * home[4] + home[8] * home[8]);
        float[] root = Rig.at(home, 0.03f, 0, 0), back = sub(Rig.at(home, -1, -0.1f, 0), Rig.at(home, 0, 0, 0));
        flame(root, back, 0.3f * size, 0.042f * size, seed * 1.3f, seed * 31 + 7, lag);
    }

    /**
     * Ікла віялом за точкою (a, b). aim - куди дивиться середина, fan - розхил до крайнього, from - відступ, size - розмір.
     * Раз на кілька секунд одне з них зривається, облітає зброю й вертається на місце.
     */
    private void flock(float a, float b, float aim, int count, float fan, float from, float size, float reach, int seed) {
        for (int i = 0; i < count; i++) {
            float ph = count == 1 ? 0 : i * 2 / (count - 1f) - 1, side = ph < 0 ? -1 : 1, turn = aim + ph * (fan + 20 * s.spread()) + 2.4f * sin(time * 0.055f + i * 1.9f);
            float o = from + 0.016f * sin(time * 0.07f + i * 1.3f) + 0.15f * s.spread() * (1 - 0.35f * Math.abs(ph));
            float[] home = Rig.mul(Rig.move(a, b, -0.02f - 0.03f * Math.abs(ph) + 0.012f * (i % 2)), Rig.rotZ(turn), Rig.move(o, 0, 0), Rig.rotX(16 * sin(time * 0.05f + i * 2.2f)), Rig.scale(size * (1 - 0.24f * Math.abs(ph))), new float[]{1, 0, 0, 0, 0, side, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1});
            float turnOf = 46, now = mod(time / (turnOf * count) + i / (float) count + seed * 0.37f) * count;
            if (now < 1 && s.spread() < 0.2f && s.rich()) { // його черга летіти
                float u = now, k = Math.min(1, Math.min(u, 1 - u) * 6), w = u * TAU * 1.5f + i, far = reach * sin(u * PI), r = 0.15f + 0.04f * sin(u * 9);
                float cw = cos(aim * PI / 180), sw = sin(aim * PI / 180), dir = u < 0.5f ? 1 : -1;
                float[] c = {a + cw * far - sw * cos(w) * r, b + sw * far + cw * cos(w) * r, sin(w) * r};
                float[] go = {cw * dir * 0.9f + sw * sin(w) * 0.6f, sw * dir * 0.9f - cw * sin(w) * 0.6f, cos(w) * 0.6f};
                norm(go);
                float[] x = cross(go, new float[]{0, 0, 1});
                norm(x);
                float[] y = cross(go, x), there = {go[0] * size, x[0] * size, y[0] * size, c[0], go[1] * size, x[1] * size, y[1] * size, c[1], go[2] * size, x[2] * size, y[2] * size, c[2], 0, 0, 0, 1};
                k = ease(k);
                for (int j = 0; j < 12; j++) home[j] += (there[j] - home[j]) * k;
            }
            fly(home, seed * 40 + i, 1, i % 2 == 0 || now < 1);
        }
    }

    // ---- Лезо й паща ----

    /** Лезо з тріщиною: spine повертає {a, b, нормаль a, нормаль b, півширина, товщина}. */
    private float[][] brand(IntFunction<float[]> spine, int n, int barbs, float barb) {
        float[][] l = new float[n][], r = new float[n][], st = new float[n][];
        float[] th = new float[n], deep = new float[n];
        for (int i = 0; i < n; i++) {
            float[] v = st[i] = spine.apply(i);
            float t = i / (n - 1f), w = v[4] * (1 + 0.02f * breath);
            l[i] = p(v[0] - v[2] * w, v[1] - v[3] * w);
            r[i] = p(v[0] + v[2] * w, v[1] + v[3] * w);
            th[i] = v[5];
            deep[i] = Math.min(1, Math.min(t * 9, (1 - t) * 5));
        }
        loft(l, r, th, deep, brand, HIDE);
        edge(l, 0.045f, 0.9f);
        edge(r, 0.045f, 0.9f);
        for (int i = 0; i + 1 < n; i++) { // жар у тріщині тече до вістря
            float t = i / (n - 1f), wave = Math.max(0, sin(time * 0.14f - t * 6)), k = (0.4f + 0.6f * wave) * deep[i];
            float[] a = q(mix(l[i], r[i], 0.5f), 0), b = q(mix(l[i + 1], r[i + 1], 0.5f), 0);
            out.beam(a, b, st[i][4] * 1.5f, skin.glow(), 0.75f * k);
            out.beam(a, b, st[i][4] * 0.45f, skin.edge(), 0.8f * k);
        }
        if (s.rich()) for (int i = 0; i < n * 2 / 3; i += 2) for (int z = -1; z <= 1; z += 2) { // дрібні тріщини вбік
            float[] v = st[i + 1];
            float k = z * (i % 4 == 0 ? 1 : -1), c = v[5] * 0.99f, w = v[4], x0 = 0.12f, x1 = 0.38f + 0.2f * rnd(i * 3), lean = 0.03f * (rnd(i * 7) + 0.3f), heat = 0.5f + 0.5f * sin(time * 0.1f + i);
            float[] a = p(v[0] + v[2] * w * x0 * k, v[1] + v[3] * w * x0 * k), b = p(v[0] + v[2] * w * x1 * k * 0.6f + v[3] * lean * 0.7f, v[1] + v[3] * w * x1 * k * 0.6f - v[2] * lean * 0.7f), e = p(v[0] + v[2] * w * x1 * k + v[3] * lean * 0.5f, v[1] + v[3] * w * x1 * k - v[2] * lean * 0.5f);
            line(q(a, z * c * 0.96f), q(b, z * c), 0.0028f, blend(skin.glow(), skin.core(), heat), 1);
            line(q(b, z * c), q(e, z * c * 0.9f), 0.0018f, blend(skin.glow(), skin.edge(), heat), 1);
        }
        for (int i = 0; i < barbs; i++) for (int k = -1; k <= 1; k += 2) { // зазубні: дивляться назад, як ікла риби
            float t = (i + 0.75f + (k > 0 ? 0.4f : 0)) / (barbs + 1f) * 0.86f;
            float[] v = at(st, t * (n - 1)), e = at(st, Math.min(n - 1.01f, t * (n - 1) + 0.4f));
            float ta = e[0] - v[0], tb = e[1] - v[1], len = (float) Math.sqrt(ta * ta + tb * tb) + 1e-6f, big = barb * (1 - 0.55f * t) * (1 + 0.5f * s.spread());
            ta /= len;
            tb /= len;
            float[] o = {v[0] + v[2] * v[4] * 0.86f * k, v[1] + v[3] * v[4] * 0.86f * k};
            float[] m = p(o[0] + v[2] * big * 0.62f * k + ta * big * 0.12f, o[1] + v[3] * big * 0.62f * k + tb * big * 0.12f), tip = p(o[0] + v[2] * big * 0.8f * k - ta * big * 0.95f, o[1] + v[3] * big * 0.8f * k - tb * big * 0.95f);
            talon(new float[][]{q(p(o[0], o[1]), 0), q(m, 0), q(mix(m, tip, 0.5f), 0), q(tip, 0)}, 0.0165f * (1 - 0.45f * t), 0);
        }
        return st;
    }

    /** Щелепа, що стискає корінь леза: k - бік, from - де вона починається, long - наскільки сягає. */
    private void jaw(int k, float from, float reach, float off, float wide, int teeth, float tooth) {
        int n = 11;
        float open = 0.02f + 0.012f * breath + 0.1f * s.spread();
        maw(i -> {
            float t = i / (n - 1f), w = wide * (float) Math.pow(1 - Math.pow(t, 2.8), 0.8) * (0.72f + 0.5f * sin(PI * Math.min(1, t * 1.2f + 0.1f)));
            float b = k * (off + open * t + reach * (0.3f * t - 0.44f * t * t * t)), slope = k * (open + reach * (0.3f - 1.32f * t * t)) / reach, l = (float) Math.sqrt(1 + slope * slope);
            return new float[]{from + reach * t, b, -slope / l * k, k / l, w + 0.001f, 0.036f * (1 - 0.7f * t)};
        }, n, teeth, tooth, 0);
    }

    /** Роги голови: size - розмах, k - бік. */
    private void horns(float a, float size) {
        float open = 0.02f * breath + 0.14f * s.spread();
        for (int k = -1; k <= 1; k += 2) {
            talon(new float[][]{{a, 0.04f * k, 0}, {a - 0.36f * size, (0.55f + open) * size * k, 0.01f}, {a - 0.05f * size, (1.05f + open) * size * k, 0.012f}, {a + 0.62f * size, (1.16f + open * 1.4f) * size * k, 0}}, 0.21f * size, 3);
            talon(new float[][]{{a - 0.05f, 0.03f * k, 0}, {a - 0.62f * size, (0.38f + open * 0.6f) * size * k, -0.008f}, {a - 0.8f * size, (0.74f + open) * size * k, -0.008f}, {a - 0.62f * size, (1.08f + open) * size * k, 0}}, 0.135f * size, 2);
        }
    }

    // ---- Зброя ----

    @Override
    void sword() {
        int n = 22;
        IntFunction<float[]> spine = i -> {
            float t = i / (n - 1f), w = 0.07f * (float) Math.pow(1 - Math.pow(t, 2.6), 0.8) * (0.8f + 0.22f * sin(PI * Math.min(1, t * 1.5f + 0.05f))) * (1 + 0.1f * sin(t * 21));
            return new float[]{-0.17f + 1.06f * t, 0.012f * sin(t * 7), 0, 1, w + 0.0008f, i == n - 1 ? 0 : 0.024f * (1 - 0.45f * t)};
        };
        brand(spine, n, 5, 0.062f);
        jaw(1, -0.18f, 0.33f, 0.075f, 0.036f, 6, 0.044f);
        jaw(-1, -0.18f, 0.29f, 0.075f, 0.034f, 5, 0.042f);
        horns(-0.215f, 0.215f);
        eye(-0.205f, 0, 0.06f, 0.036f, s.lids(), 2);
        sinew(-0.55f, -0.27f, 0.023f);
        flock(-0.21f, 0, 0, 9, 74, 0.2f, 0.6f, 0.95f, 1);
        for (int i = 0; i < 9; i++) for (int k = -1; k <= 1; k += 2) {
            float t = (i + 0.5f * (k > 0 ? 1 : 0)) / 9f;
            float[] v = spine.apply(Math.round(t * (n - 2)));
            flame(v[0], v[1] + v[4] * 0.8f * k, 1, k * (0.42f - 0.22f * t + 0.5f * s.spread()), 0.27f * (1 - 0.3f * t), 0.032f * (1 - 0.35f * t), i * 2 + (k > 0 ? 1 : 0));
        }
        flame(0.72f, 0, 1, 0.04f, 0.32f, 0.034f, 41);
        flame(0.66f, 0.01f, 1, -0.06f, 0.36f, 0.03f, 42);
        for (int i = 0; i < 3; i++) flame(-0.54f, 0, -1, 0.4f * (i - 1), 0.13f, 0.017f, 50 + i);
        embers(i -> spine.apply((i * 5) % n), 1, 0.1f, 16, 0.3f);
    }

    @Override
    void dagger() {
        root = -0.14f;
        int n = 16;
        IntFunction<float[]> spine = i -> {
            float t = i / (n - 1f), w = 0.058f * (float) Math.pow(1 - Math.pow(t, 2.4), 0.8) * (0.82f + 0.2f * sin(PI * Math.min(1, t * 1.5f + 0.05f))) * (1 + 0.1f * sin(t * 16));
            return new float[]{-0.12f + 0.67f * t, 0.03f * t * t, -0.06f * t, 1, w + 0.0008f, i == n - 1 ? 0 : 0.021f * (1 - 0.45f * t)};
        };
        brand(spine, n, 3, 0.05f);
        jaw(1, -0.13f, 0.21f, 0.058f, 0.027f, 4, 0.034f);
        jaw(-1, -0.13f, 0.18f, 0.058f, 0.026f, 4, 0.032f);
        horns(-0.15f, 0.145f);
        eye(-0.142f, 0, 0.045f, 0.029f, s.lids(), 2);
        sinew(-0.42f, -0.185f, 0.0215f);
        flock(-0.145f, 0, 0, 6, 66, 0.15f, 0.42f, 0.6f, 2);
        for (int i = 0; i < 6; i++) for (int k = -1; k <= 1; k += 2) {
            float t = (i + 0.5f * (k > 0 ? 1 : 0)) / 6f;
            float[] v = spine.apply(Math.round(t * (n - 2)));
            flame(v[0], v[1] + v[4] * 0.8f * k, 1, k * (0.42f - 0.2f * t + 0.5f * s.spread()), 0.19f * (1 - 0.3f * t), 0.026f * (1 - 0.3f * t), 60 + i * 2 + (k > 0 ? 1 : 0));
        }
        flame(0.42f, 0.02f, 1, 0.08f, 0.22f, 0.026f, 81);
        for (int i = 0; i < 2; i++) flame(-0.41f, 0, -1, 0.4f * (i - 0.5f), 0.1f, 0.014f, 84 + i);
        embers(i -> spine.apply((i * 5) % n), 1, 0.1f, 9, 0.2f);
    }

    @Override
    void spear() {
        root = 0.2f;
        spine(-0.76f, 0.25f, 0.0185f, 13, 3, 7);
        int n = 16;
        IntFunction<float[]> spine = i -> {
            float t = i / (n - 1f), w = 0.066f * (float) Math.pow(1 - Math.pow(t, 1.9), 0.85) * (0.55f + 0.6f * sin(PI * Math.min(1, t * 1.8f + 0.12f))) * (1 + 0.08f * sin(t * 15));
            return new float[]{0.28f + 0.66f * t, 0, 0, 1, w + 0.0008f, i == n - 1 ? 0 : 0.026f * (1 - 0.45f * t)};
        };
        brand(spine, n, 3, 0.05f);
        jaw(1, 0.25f, 0.3f, 0.062f, 0.032f, 6, 0.04f);
        jaw(-1, 0.25f, 0.3f, 0.062f, 0.032f, 6, 0.04f);
        horns(0.235f, 0.16f);
        eye(0.25f, 0, 0.05f, 0.034f, s.lids(), 2);
        orbit(0.12f, 6, 0.15f, 0.42f, 12, 3);
        for (int i = 0; i < 7; i++) for (int k = -1; k <= 1; k += 2) {
            float t = (i + 0.5f * (k > 0 ? 1 : 0)) / 7f;
            float[] v = spine.apply(Math.round(t * (n - 2)));
            flame(v[0], v[4] * 0.8f * k, 1, k * (0.4f - 0.2f * t + 0.4f * s.spread()), 0.2f * (1 - 0.3f * t), 0.027f * (1 - 0.3f * t), 100 + i * 2 + (k > 0 ? 1 : 0));
        }
        flame(0.8f, 0, 1, 0.04f, 0.26f, 0.026f, 121);
        for (int i = 0; i < 3; i++) flame(-0.74f, 0, -1, 0.4f * (i - 1), 0.14f, 0.016f, 124 + i);
        embers(i -> spine.apply((i * 5) % n), 1, 0.1f, 11, 0.24f);
    }

    /** Ікла кільцем довкола держака, вістрями вперед. */
    private void orbit(float a, int count, float r, float size, float tilt, int seed) {
        for (int i = 0; i < count; i++) {
            float w = i * TAU / count + time * 0.028f, rr = r * (1 + 0.08f * sin(time * 0.08f + i * 2) + 0.9f * s.spread()), cw = cos(w), sw = sin(w), at = a + 0.02f * sin(time * 0.06f + i * 1.7f) + 0.14f * s.spread();
            // Вісь b ікла дивиться до держака: вигин замикається над вістрям
            float[] home = Rig.mul(new float[]{1, 0, 0, at, 0, -cw, sw, cw * rr, 0, -sw, -cw, sw * rr, 0, 0, 0, 1}, Rig.rotZ(-tilt - 24 * s.spread()), Rig.scale(size));
            fly(home, seed * 40 + i, 1, i % 2 == 0);
        }
    }

    @Override
    void javelin() {
        root = 0.2f;
        spine(-0.7f, 0.32f, 0.0142f, 16, 4, 8);
        int n = 14;
        IntFunction<float[]> spine = i -> {
            float t = i / (n - 1f), w = 0.042f * (float) Math.pow(1 - Math.pow(t, 1.8), 0.85) * (0.6f + 0.52f * sin(PI * Math.min(1, t * 1.8f + 0.15f)));
            return new float[]{0.34f + 0.54f * t, 0, 0, 1, w + 0.0008f, i == n - 1 ? 0 : 0.02f * (1 - 0.45f * t)};
        };
        brand(spine, n, 3, 0.04f);
        jaw(1, 0.32f, 0.2f, 0.04f, 0.021f, 4, 0.028f);
        jaw(-1, 0.32f, 0.2f, 0.04f, 0.021f, 4, 0.028f);
        horns(0.31f, 0.1f);
        eye(0.325f, 0, 0.034f, 0.025f, s.lids(), 2);
        orbit(-0.62f, 3, 0.055f, 0.3f, -14, 4);
        orbit(0.2f, 4, 0.1f, 0.28f, 12, 5);
        for (int i = 0; i < 5; i++) for (int k = -1; k <= 1; k += 2) {
            float t = (i + 0.5f * (k > 0 ? 1 : 0)) / 5f;
            float[] v = spine.apply(Math.round(t * (n - 2)));
            flame(v[0], v[4] * 0.8f * k, 1, k * 0.3f, 0.16f * (1 - 0.3f * t), 0.02f * (1 - 0.3f * t), 140 + i * 2 + (k > 0 ? 1 : 0));
        }
        flame(0.76f, 0, 1, 0.03f, 0.2f, 0.02f, 155);
        for (int i = 0; i < 3; i++) flame(-0.7f, 0, -1, 0.35f * (i - 1), 0.17f, 0.016f, 158 + i);
        embers(i -> spine.apply((i * 5) % n), -1, 0.1f, 8, 0.24f);
    }

    /** Полум'я й зграя вздовж кривого леза: at дає {a, b, нормаль a, нормаль b}, dir дивиться до вістря. */
    private void crest(IntFunction<float[]> spine, int n, int flames, int tusks, float size, float fire, int seed) {
        for (int i = 0; i < flames; i++) {
            float t = i / (flames - 1f) * 0.94f;
            float[] v = at(rows(spine, n), t * (n - 1));
            float ta = v[3], tb = -v[2];
            int k = i % 3 == 2 ? -1 : 1; // більше вогню на спинці
            flame(new float[]{v[0] + v[2] * v[4] * 0.75f * k, v[1] + v[3] * v[4] * 0.75f * k, 0.014f * (rnd(seed + i) - 0.5f)}, new float[]{ta + v[2] * k * (0.62f + 0.5f * s.spread()), tb + v[3] * k * (0.62f + 0.5f * s.spread()), 0.4f * (rnd(seed + i * 3) - 0.5f)}, fire * (1 - 0.4f * t), 0.13f * fire * (1 - 0.35f * t), (rnd(seed + i * 5) - 0.5f) * 2.2f, seed + i, late(v[0]) + 0.6f * t);
        }
        for (int i = 0; i < tusks; i++) { // ікла пливуть за спинкою, як плавці
            float t = 0.06f + i / (float) tusks * 0.86f, off = 0.075f + 0.012f * sin(time * 0.07f + i * 1.5f) + 0.13f * s.spread();
            float[] v = at(rows(spine, n), t * (n - 1));
            float turn = (float) Math.toDegrees(Math.atan2(-v[2], v[3])) + 34 + 26 * s.spread() + 3 * sin(time * 0.06f + i * 2);
            fly(Rig.mul(Rig.move(v[0] + v[2] * (v[4] + off), v[1] + v[3] * (v[4] + off), 0.03f * (i % 2 == 0 ? 1 : -1)), Rig.rotZ(turn), Rig.rotX(14 * sin(time * 0.05f + i)), Rig.scale(size * (1 - 0.42f * t)), new float[]{1, 0, 0, 0, 0, -1, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1}), seed + 60 + i, 1, i % 2 == 0);
        }
    }

    private float[][] rows;

    private float[][] rows(IntFunction<float[]> spine, int n) {
        if (rows != null && rows.length == n) return rows;
        rows = new float[n][];
        for (int i = 0; i < n; i++) rows[i] = spine.apply(i);
        return rows;
    }

    @Override
    void scythe() {
        root = 0.3f;
        spine(-0.78f, 0.4f, 0.0205f, 13, 3, 8);
        int n = 26;
        IntFunction<float[]> spine = i -> {
            float t = i / (n - 1f), w = 0.082f * (float) Math.pow(1 - Math.pow(t, 2.5), 0.78) * Math.min(1, 0.6f + t * 2.6f) * (1 + 0.07f * sin(t * 24));
            float[] v = sickle(t);
            return new float[]{v[0] - v[2] * 0.012f, v[1] - v[3] * 0.012f, v[2], v[3], w + 0.0008f, i == n - 1 ? 0 : 0.029f * (1 - 0.6f * t)};
        };
        brand(spine, n, 5, 0.066f);
        crest(spine, n, 24, 7, 0.52f, 0.27f, 200);
        float[] h = sickle(0);
        float a = (float) Math.toDegrees(Math.atan2(-h[2], h[3]));
        moved(Rig.mul(Rig.move(h[0], h[1], 0), Rig.rotZ(a)), () -> { // голова дивиться вздовж леза
            jaw(1, 0.02f, 0.3f, 0.085f, 0.036f, 6, 0.046f);
            jaw(-1, 0.02f, 0.26f, 0.095f, 0.036f, 5, 0.046f);
            horns(-0.02f, 0.2f);
        });
        eye(h[0], h[1], 0.07f, 0.041f, s.lids(), 2);
        for (int i = 0; i < 3; i++) flame(-0.78f, 0, -1, 0.4f * (i - 1), 0.15f, 0.018f, 270 + i);
        embers(i -> spine.apply((i * 7) % n), 0.6f, 0.7f, 18, 0.26f);
    }

    @Override
    void kama() {
        root = 0.05f;
        spine(-0.52f, 0.18f, 0.0215f, 8, 1, 5);
        int n = 20;
        IntFunction<float[]> spine = i -> {
            float t = i / (n - 1f), w = 0.07f * (float) Math.pow(1 - Math.pow(t, 2.6), 0.78) * Math.min(1, 0.62f + t * 2.4f) * (1 + 0.07f * sin(t * 18));
            float[] v = kama(t);
            return new float[]{v[0] - v[2] * 0.01f, v[1] - v[3] * 0.01f, v[2], v[3], w + 0.0008f, i == n - 1 ? 0 : 0.027f * (1 - 0.6f * t)};
        };
        brand(spine, n, 3, 0.052f);
        crest(spine, n, 15, 5, 0.42f, 0.21f, 300);
        float[] h = kama(0);
        float a = (float) Math.toDegrees(Math.atan2(-h[2], h[3]));
        moved(Rig.mul(Rig.move(h[0], h[1], 0), Rig.rotZ(a)), () -> {
            jaw(1, 0.01f, 0.2f, 0.07f, 0.027f, 4, 0.036f);
            jaw(-1, 0.01f, 0.18f, 0.075f, 0.027f, 4, 0.036f);
            horns(-0.02f, 0.14f);
        });
        eye(0.2f, 0, 0.052f, 0.036f, s.lids(), 2);
        eyelet(-0.555f, 0.032f, 0.011f);
        embers(i -> spine.apply((i * 7) % n), 0.6f, 0.3f, 10, 0.2f);
    }

    /** Кидок пащі: голова на шиї з хребців і полум'я. */
    void lunge(float[] home, float[][] neck) {
        free = true;
        hold = 0;
        moved(home, super::weight);
        int n = neck.length;
        float size = (float) Math.sqrt(home[0] * home[0] + home[4] * home[4] + home[8] * home[8]);
        float[] r = new float[n];
        int[] color = new int[n];
        for (int i = 0; i < n; i++) {
            float t = i / (n - 1f);
            r[i] = size * (0.012f + 0.048f * t) * (1 + 0.14f * (i % 2)) * s.grow();
            color[i] = i % 2 == 0 ? skin.mid() : skin.dark();
        }
        tube(neck, r, 8, color, 0, 0.45f, HIDE);
        for (int i = 1; i < n; i++) {
            float t = i / (n - 1f);
            float[] d = sub(neck[i - 1], neck[i]);
            norm(d);
            out.beam(neck[i - 1], neck[i], r[i] * 3.4f, skin.glow(), 0.1f + 0.16f * Math.max(0, sin(time * 0.5f - i * 0.9f)));
            for (int k = 0; k < 2; k++) {
                float w = i * 2.4f + k * PI;
                flame(neck[i], new float[]{d[0] + 0.7f * cos(w) * d[2], d[1] + 0.8f * sin(w) + 0.3f, d[2] - 0.7f * cos(w) * d[0]}, size * (0.16f + 0.2f * t), size * 0.026f, w, 640 + i * 2 + k, 0);
            }
        }
        for (int i = 0; i < 18; i++) { // грива
            float w = i * TAU / 18;
            float[] at = Rig.at(home, 0.03f, cos(w) * 0.055f, sin(w) * 0.055f), to = sub(Rig.at(home, -1, cos(w) * 0.8f, sin(w) * 0.8f), Rig.at(home, 0, 0, 0));
            flame(at, to, size * (0.3f + 0.12f * (i % 3)), size * 0.027f, w, 700 + i, 0);
        }
        out.spot(Rig.at(home, 0.2f, 0, 0), size * 0.75f, skin.glow(), 0.5f * s.grow() * Math.min(1, len(sub(neck[n - 1], neck[0])) / 1.6f));
    }

    /** Тіло в чорному вогні: язики від ніг до плечей і жарини, що здіймаються вгору. */
    void blaze(float wide, float tall, float power) {
        hold = 0;
        int count = s.rich() ? 26 : 14;
        for (int i = 0; i < count; i++) {
            float t = (i + 0.5f) / count, w = i * 2.4f + 0.02f * time * (i % 2 == 0 ? 1 : -1), r = wide * (0.62f - 0.18f * t), c = cos(w), z = sin(w);
            flame(new float[]{c * r, tall * (0.04f + 0.8f * t * t), z * r}, new float[]{c * 0.32f, 1, z * 0.32f}, (0.5f + 0.34f * wide) * (1.2f - 0.4f * t) * (0.8f + 0.2f * power), 0.06f + 0.05f * wide, w, 740 + i * (s.rich() ? 1 : 2), 0);
        }
        for (int i = 0; i < 9; i++) {
            float life = mod(time * 0.02f * (1 + rnd(i * 5)) + rnd(i * 7)), k = sin(life * PI) * s.grow(), w = i * 2.4f + life * 1.5f, r = wide * (0.5f + 0.35f * life);
            float[] at = {cos(w) * r, tall * (0.3f + 1.05f * life), sin(w) * r};
            out.spot(at, 0.09f * k + 0.01f, skin.glow(), k);
            out.spot(at, 0.03f, skin.core(), k);
        }
    }

    /** Полум'я вздовж осі зброї, як у паленого меча. */
    void torch(float from, float to, boolean across) {
        hold = -0.3f;
        int count = s.rich() ? 26 : 13;
        for (int i = 0; i < count; i++) {
            float t = (i + 0.5f) / count, a = from + (to - from) * t, w = i * 2.4f;
            float[] at = across ? new float[]{0.02f, a, 0} : new float[]{a, 0, 0}, dir = across ? new float[]{0.7f, 0.25f * sin(w), 0.5f * cos(w)} : new float[]{0.75f, 0.9f * sin(w), 0.55f * cos(w)};
            flame(at, dir, 0.3f + 0.12f * sin(t * PI), 0.05f, w, 700 + i, late(a));
        }
        embers(i -> across ? new float[]{0.05f, from + (to - from) * rnd(i * 17), 0} : new float[]{from + (to - from) * rnd(i * 17), 0, 0}, 0.4f, 0.5f, 10, 0.5f);
    }

    /** Голова на ланцюзі: паща з вогнем усередині, а довкола неї кружляють ікла. */
    @Override
    void weight() {
        hold = 0;
        super.weight();
        orbit(0.06f, 5, 0.17f, 0.34f, 10, 9);
        for (int i = 0; i < 8; i++) {
            float w = i * TAU / 8;
            flame(new float[]{0.04f, cos(w) * 0.05f, sin(w) * 0.05f}, new float[]{-1, cos(w) * 0.6f, sin(w) * 0.6f}, 0.24f, 0.034f, w, 400 + i, 0);
        }
        for (int i = 0; i < 3; i++) flame(new float[]{0.16f, 0, 0}, new float[]{1, 0.3f * (i - 1), 0}, 0.2f, 0.03f, i * 1.2f, 410 + i, 0);
        out.spot(new float[]{0.16f, 0, 0}, 0.4f, skin.glow(), 0.8f);
    }

    @Override
    void link(int i, float size) {
        super.link(i, size);
        if (i % 3 != 0 || !s.rich()) return;
        float w = i * 2.4f;
        flame(new float[]{0, 0, 0}, new float[]{-0.7f, cos(w), sin(w)}, size * 1.5f, size * 0.22f, w, 430 + i, 0);
    }

    @Override
    void bow() {
        root = hold = 0;
        int n = 13;
        for (int k = -1; k <= 1; k += 2) {
            int side = k;
            IntFunction<float[]> spine = i -> {
                float t = i / (n - 1f), w = 0.043f * (float) Math.pow(1 - Math.pow(t, 3), 0.7) * (1 - 0.35f * t) * (1 + 0.1f * sin(t * 13));
                float[] v = limb(side, t);
                return new float[]{v[0], v[1], v[2], v[3], w + 0.0008f, i == n - 1 ? 0 : 0.027f * (1 - 0.55f * t)};
            };
            brand(spine, n, 2, 0.045f);
            for (int i = 0; i < 7; i++) { // вогонь здіймається від спинки й біжить до кінців
                float t = (i + 0.4f) / 7f;
                float[] v = at(rowsOf(spine, n), t * (n - 1));
                flame(new float[]{v[0] + v[2] * v[4] * 0.7f, v[1] + v[3] * v[4] * 0.7f, 0}, new float[]{v[2] + v[3] * side * 0.9f + 0.4f * side, v[3] - v[2] * side * 0.9f, 0.5f * (rnd(i * 3 + 500) - 0.5f)}, 0.19f * (1 + 0.4f * s.charge()), 0.025f, (rnd(i * 7 + 501) - 0.5f) * 2.2f, 500 + i * 2 + (k > 0 ? 1 : 0), 0);
            }
            for (int i = 0; i < 4; i++) { // ікла вздовж плеча цілять туди ж, куди й стріла
                float t = 0.16f + 0.22f * i, off = 0.085f + 0.012f * sin(time * 0.07f + i * 1.7f + k) + 0.05f * s.charge() + 0.1f * s.spread();
                float[] v = limb(k, t);
                fly(Rig.mul(Rig.move(v[0] + v[2] * off, v[1] + v[3] * off, 0.02f * (i % 2 == 0 ? 1 : -1)), Rig.rotZ(-90 + k * (30 - 26 * s.pull())), Rig.scale(0.54f - 0.06f * i), new float[]{1, 0, 0, 0, 0, -side, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1}), 540 + i * 2 + (k > 0 ? 1 : 0), 0.6f, i % 2 == 0);
            }
        }
        float b = bowAt(0, 0.36f)[1];
        for (int k = -1; k <= 1; k += 2) {
            talon(new float[][]{{0.03f * k, b - 0.02f, 0}, {0.08f * k, b - 0.1f, 0}, {0.16f * k, b - 0.145f - 0.03f * s.spread(), 0}, {0.27f * k, b - 0.13f, 0}}, 0.03f, 2);
            talon(new float[][]{{0.03f * k, b + 0.025f, 0}, {0.06f * k, b + 0.06f, 0}, {0.11f * k, b + 0.075f, 0}, {0.17f * k, b + 0.06f, 0}}, 0.019f, 1);
        }
        moved(Rig.move(0, b, 0), () -> tube(new float[][]{{-0.11f, 0, 0}, {-0.05f, 0, 0}, {0, 0, 0}, {0.05f, 0, 0}, {0.11f, 0, 0}}, new float[]{0.03f, 0.027f, 0.034f, 0.027f, 0.03f}, 9, new int[]{skin.mid(), skin.dark(), skin.mid(), skin.dark(), skin.mid()}, 0, 0.8f, HIDE));
        eye(0, b - 0.006f, 0.052f, 0.036f, s.lids(), 2);
        string();
    }

    private static float[][] rowsOf(IntFunction<float[]> spine, int n) {
        float[][] r = new float[n][];
        for (int i = 0; i < n; i++) r[i] = spine.apply(i);
        return r;
    }

    @Override
    void gauntlet() {
        hold = 0.3f;
        super.gauntlet();
        float hot = s.charge();
        for (int i = 0; i < 4; i++) { // четверо ікл перед кісточками
            float b = (i - 1.5f) * 0.078f, off = 0.05f + 0.05f * hot + 0.1f * s.spread() + 0.01f * sin(time * 0.09f + i * 1.7f);
            fly(Rig.mul(Rig.move(0.62f + off, b * (1.35f + 0.5f * s.spread()), 0.075f), Rig.rotZ(b * 70), Rig.rotX(90), Rig.scale(0.46f + 0.1f * hot), new float[]{1, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1}), 560 + i, 0.8f, false);
        }
        for (int i = 0; i < 5; i++) { // решта віялом над передпліччям
            float ph = i / 2f - 1, w = ph * 1.05f, r = 0.19f + 0.05f * hot + 0.06f * s.spread() + 0.008f * sin(time * 0.07f + i);
            fly(Rig.mul(Rig.move(0.13f, sin(w) * r, cos(w) * r), Rig.rotX((float) Math.toDegrees(-w)), Rig.rotY(-158 + 10 * sin(time * 0.05f + i)), Rig.rotX(90), Rig.scale(0.44f)), 570 + i, 0.8f, false);
        }
        for (int i = 0; i < 16; i++) {
            float w = i * 2.4f, y = cos(w), z = sin(w), t = i / 15f, a = -0.02f + 0.42f * t, r = 0.115f - 0.01f * t;
            flame(new float[]{a, y * r, z * r}, new float[]{-1, y * 0.75f, z * 0.75f}, 0.22f * (1 + 0.7f * hot), 0.032f, w, 580 + i, late(a));
        }
        embers(i -> new float[]{0.4f * rnd(i * 9), 0.1f * (rnd(i * 4) - 0.5f)}, -1, 0.3f, 12, 0.3f);
    }

    @Override
    void fingertip(int finger, float[] at, float[] dir) {
        super.fingertip(finger, at, dir);
        out.spot(at, 0.05f, skin.glow(), 0.5f);
    }

    @Override
    void cuff(float length) {
        super.cuff(length);
        for (int i = 0; i < 8; i++) {
            float w = i * 2.4f, y = cos(w), z = sin(w), a = 0.12f + 0.05f * i, r = 0.05f + 0.004f * i;
            flame(new float[]{a, y * r, z * r}, new float[]{0.7f, y, z}, 0.13f, 0.021f, w, 610 + i, 0);
        }
    }
}
