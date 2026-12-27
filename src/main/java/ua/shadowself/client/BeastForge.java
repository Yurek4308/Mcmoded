package ua.shadowself.client;

import java.util.function.IntFunction;

/** Хижак: зброя, що дихає. Луска на спинці, справжні зуби в яснах, вени до кожного з них, і очі, які стежать за здобиччю. */
class BeastForge extends Forge {
    /** Подих: повільні груди, що здіймаються; кров б'ється окремо, двома поштовхами. */
    final float breath, pulse;
    private final Cut[] flesh;
    /** Голова сама по собі, без кільця для ланцюга. */
    boolean free;
    /** Білок, прожилки, обідок райдужки, її волокна й розжарена середина. */
    int[] iris = {0x3A0812, 0x8A1424, 0x1A0308, 0x6A0C18, 0xD81E34, 0xFF5A3C, 0xFF9A48, 0xFFB45E, 0xFFE9A8};

    BeastForge(Out out, Skin k, State s) {
        super(out, k, s);
        breath = sin(time * 0.075f);
        float beat = (time * 0.035f) % 1;
        pulse = (float) (Math.exp(-Math.pow((beat - 0.12f) * 14, 2)) + 0.7 * Math.exp(-Math.pow((beat - 0.34f) * 14, 2)));
        int gum = blend(k.mid(), k.glow(), 0.45f);
        flesh = new Cut[]{new Cut(0, 0.12f, k.dark(), 0, 0), new Cut(0.05f, 0.55f, k.mid(), 0, 0), new Cut(0.14f, 0.86f, k.dark(), 0, 0.5f), new Cut(0.3f, 1, k.mid(), 0, 0.9f), new Cut(0.5f, 0.97f, k.mid(), 0, 1), new Cut(0.68f, 0.84f, k.dark(), 0, 0.7f),
                new Cut(0.7f, 0.8f, BLACK, 0, 0), new Cut(0.74f, 0.86f, gum, 0.25f, 0), new Cut(0.88f, 0.62f, gum, 0.3f, 0.3f), new Cut(1, 0.3f, shade(gum, 0.6f), 0.2f, 0)};
    }

    // ---- Паща-лезо ----

    /**
     * Лезо-щелепа: spine повертає {a, b, нормаль a, нормаль b, півширина, товщина} для станції.
     * Нормаль дивиться до спинки, зуби ростуть у протилежний бік.
     */
    void maw(IntFunction<float[]> spine, int n, int teeth, float tooth, int plates) {
        float[][] back = new float[n][], gum = new float[n][], st = new float[n][];
        float[] th = new float[n];
        for (int i = 0; i < n; i++) {
            float[] v = st[i] = spine.apply(i);
            float w = v[4] * (1 + 0.025f * breath);
            back[i] = p(v[0] + v[2] * w * 0.8f, v[1] + v[3] * w * 0.8f);
            gum[i] = p(v[0] - v[2] * w * 0.72f, v[1] - v[3] * w * 0.72f);
            th[i] = v[5] * (1 + 0.05f * breath);
        }
        loft(back, gum, th, null, flesh, HIDE);
        // Спинні пластини находять одна на одну й ледь ворушаться хвилею
        for (int i = 0; i < plates; i++) {
            float t = (i + 0.4f) / plates * 0.9f, f = t * (n - 1), rise = 0.75f + 0.25f * sin(time * 0.1f - i * 0.9f) + 0.35f * s.spread();
            float[] v = at(st, f), e = at(st, Math.min(n - 1, f + (n - 1f) / plates * 1.15f));
            float w = v[4] * 0.62f, high = v[4] * 0.62f * rise + 0.01f;
            float[] a = p(v[0] + v[2] * w, v[1] + v[3] * w), b = p(e[0] + e[2] * e[4] * 0.7f, e[1] + e[3] * e[4] * 0.7f), tip = p(e[0] + e[2] * (e[4] * 0.8f + high) - (e[0] - v[0]) * 0.1f, e[1] + e[3] * (e[4] * 0.8f + high) - (e[1] - v[1]) * 0.1f);
            float c = v[5] * 1.05f;
            for (int z = -1; z <= 1; z += 2) {
                float[] m = q(mix(mix(a, b, 0.45f), tip, 0.35f), z * c), a3 = q(a, z * c * 0.75f), b3 = q(b, z * c * 0.55f), t3 = q(tip, 0);
                out.face(a3, t3, m, m, skin.dark(), skin.edge(), skin.lite(), skin.lite(), 0.05f, 0.25f, HIDE, null);
                out.face(t3, b3, m, m, skin.edge(), skin.mid(), skin.lite(), skin.lite(), 0.05f, 0.25f, HIDE, null);
                out.face(b3, a3, m, m, skin.mid(), skin.dark(), skin.lite(), skin.lite(), 0, 0.25f, HIDE, null);
            }
            out.beam(q(mix(a, tip, 0.55f), 0), q(tip, 0), 0.02f, skin.glow(), 0.6f);
        }
        // Зуби: великі й малі впереміш, двома рядами; у замаху паща роззявляється
        float open = 0.12f * breath + 0.75f * s.spread();
        for (int i = 0; i < teeth; i++) {
            float t = (i + 0.35f) / teeth, f = t * (n - 1) * 0.93f, big = i % 2 == 0 ? 1 : 0.62f, chew = 0.1f * sin(time * 0.16f + i * 0.7f);
            float[] v = at(st, f), e = at(st, Math.min(n - 1, f + 0.5f));
            float ta = e[0] - v[0], tb = e[1] - v[1], l = (float) Math.sqrt(ta * ta + tb * tb) + 1e-6f;
            ta /= l;
            tb /= l;
            float len = tooth * big * (0.55f + 0.6f * v[4] / 0.085f) * (1 + 0.35f * s.spread()), lean = 0.5f - open * 0.4f + chew, row = i % 2 == 0 ? 0.25f : -0.25f;
            float[] base = {v[0] - v[2] * v[4] * 0.62f, v[1] - v[3] * v[4] * 0.62f}, tip = {base[0] - v[2] * len + ta * len * lean, base[1] - v[3] * len + tb * len * lean}, mid = {base[0] - v[2] * len * 0.55f + ta * len * lean * 0.2f, base[1] - v[3] * len * 0.55f + tb * len * lean * 0.2f};
            fang(q(p(base[0], base[1]), v[5] * row), q(p(mid[0], mid[1]), v[5] * row * 0.8f), q(p(tip[0], tip[1]), v[5] * row * 0.3f), 0.017f * (0.6f + 0.4f * big) * (0.6f + 0.4f * v[4] / 0.085f));
            // Вена до кожного великого зуба
            if (i % 2 == 0) for (int z = -1; z <= 1; z += 2) {
                float[] from = p(v[0] + v[2] * v[4] * 0.1f - ta * 0.02f, v[1] + v[3] * v[4] * 0.1f - tb * 0.02f), to = p(base[0] + v[2] * 0.01f, base[1] + v[3] * 0.01f), bend = p((from[0] + to[0]) / 2 + ta * 0.012f, (from[1] + to[1]) / 2 + tb * 0.012f);
                float k = 0.45f + 0.55f * pulse, c = z * v[5];
                line(q(from, c * 1.02f), q(bend, c * 0.96f), 0.0036f, blend(skin.glow(), skin.core(), k), 0.9f);
                line(q(bend, c * 0.96f), q(to, c * 0.86f), 0.0026f, blend(skin.glow(), skin.core(), k), 0.9f);
            }
        }
        // Головна жила: кров іде від руків'я до вістря
        for (int i = 0; i < n - 3; i++) {
            float[] a = st[i], b = st[i + 1];
            float t = i / (n - 3f), wave = Math.max(0, sin(time * 0.13f - t * 5)), k = 0.35f + 0.65f * wave * wave;
            float[] x = p(a[0] + a[2] * a[4] * (0.12f + 0.06f * sin(i * 1.3f)), a[1] + a[3] * a[4] * (0.12f + 0.06f * sin(i * 1.3f))), y = p(b[0] + b[2] * b[4] * (0.12f + 0.06f * sin((i + 1) * 1.3f)), b[1] + b[3] * b[4] * (0.12f + 0.06f * sin((i + 1) * 1.3f)));
            for (int z = -1; z <= 1; z += 2) line(q(x, z * a[5] * 1.02f), q(y, z * b[5] * 1.02f), 0.007f * (1 - 0.6f * t) + 0.0015f, blend(skin.glow(), skin.core(), k), 1);
            out.beam(q(x, 0), q(y, 0), 0.07f * (1 - 0.4f * t), skin.glow(), 0.2f + 0.5f * k);
            out.beam(q(gum[i], 0), q(gum[i + 1], 0), 0.045f, skin.glow(), 0.3f);
        }
        fumes(gum, -1, 5, 0.12f);
        fumes(back, 1, 4, 0.14f);
        if (s.rich()) for (int i = 0; i < 3; i++) { // слина: світні краплі зриваються із зубів
            float life = (time * 0.017f + i * 0.33f) % 1, f = (0.2f + 0.27f * i) * (n - 1);
            float[] v = at(st, f), d = p(v[0] - v[2] * (v[4] * 0.8f + tooth * 0.6f + 0.13f * life * life), v[1] - v[3] * (v[4] * 0.8f + tooth * 0.6f + 0.13f * life * life));
            out.spot(q(d, 0), 0.05f * (1 - life * 0.6f), skin.edge(), sin(life * PI));
        }
    }

    static float[] at(float[][] st, float f) {
        int i = Math.max(0, Math.min(st.length - 2, (int) f));
        float k = clamp(f - i, 0, 1);
        float[] r = new float[6];
        for (int j = 0; j < 6; j++) r[j] = st[i][j] + (st[i + 1][j] - st[i][j]) * k;
        return r;
    }

    /** Зуб: вигнутий, кістяний при яснах і розжарений на кінчику. */
    void fang(float[] a, float[] b, float[] c, float r) {
        int root = shade(BONE, 0.42f), mid = shade(BONE, 0.85f);
        tube(new float[][]{a, lerp(a, b, 0.6f), b, lerp(b, c, 0.6f), c}, new float[]{r, r * 0.92f, r * 0.68f, r * 0.34f, 0.0006f}, 6, new int[]{blend(root, skin.glow(), 0.4f), mid, BONE, blend(BONE, skin.edge(), 0.6f), skin.core()}, 0.18f, 0, STEEL);
        out.beam(b, c, r * 1.5f, skin.glow(), 0.45f);
    }

    /** Пазур із суглобами: темний, лускатий, з гострим світлим кінчиком. */
    void talon(float[][] path, float r, int joints) {
        int n = joints == 0 || !s.rich() ? 6 : 10;
        float[][] c = new float[n][];
        float[] w = new float[n];
        int[] color = new int[n];
        for (int i = 0; i < n; i++) {
            float t = i / (n - 1f), knot = joints == 0 ? 0 : 0.28f * (float) Math.pow(Math.max(0, cos(t * 1.25f * joints * TAU)), 6) * (1 - t);
            c[i] = spline(path, t);
            w[i] = r * (float) Math.pow(1 - t, 0.75) * (0.86f + knot + 0.22f * sin(PI * Math.min(1, t * 1.7f))) + 0.0005f;
            color[i] = t < 0.55f ? blend(skin.dark(), skin.lite(), knot * 3) : blend(skin.mid(), blend(BONE, skin.edge(), 0.5f), (t - 0.55f) / 0.45f);
        }
        tube(c, w, joints == 0 ? 5 : 6, color, 0, joints == 0 ? 0 : 0.45f, HIDE);
        for (int i = n * 2 / 3; i < n - 1; i++) out.beam(c[i], c[i + 1], 0.022f, skin.glow(), 0.6f * (i - n * 2 / 3f + 1) / (n / 3f));
    }

    // ---- Око ----

    /** Око в лускатих повіках: райдужка з прожилок, щілина зіниці звужується, коли здобич близько. */
    void eye(float a, float b, float r, float lift, float lids, int sides) {
        for (int z = -1; z <= 1; z += 2) if (sides > 1 || z > 0) look(a, b, r, lift, z, lids);
        out.spot(new float[]{a, b, sides > 1 ? 0 : lift + 0.03f}, r * 6, skin.glow(), 0.6f * (1 - lids) * (0.75f + 0.25f * pulse));
    }

    private void look(float a, float b, float r, float lift, int z, float lids) {
        int n = 18;
        float open = 1 - lids;
        float[][] rim = new float[n + 1][], lid = new float[n + 1][], brow = new float[n + 1][];
        for (int i = 0; i <= n; i++) { // мигдалина впоперек клинка
            float w = i * TAU / n, y = cos(w), x = sin(w) * (1 - Math.abs(cos(w)) * 0.35f) * 0.62f;
            float bump = i % 2 == 0 ? 1.12f : 0.98f;
            rim[i] = new float[]{a + x * r * open, b + y * r, z * lift};
            lid[i] = new float[]{a + x * r * 1.22f + sin(w) * r * 0.1f, b + y * r * 1.16f, z * lift * 1.28f};
            brow[i] = new float[]{a + (x * 1.5f + sin(w) * 0.42f) * r * bump, b + y * r * 1.42f * bump, z * lift * 0.5f};
        }
        float[] mid = {a, b, z * lift * 1.12f};
        for (int i = 0; i < n; i++) {
            int c = i % 2 == 0 ? skin.mid() : skin.dark();
            out.face(rim[i], rim[i + 1], lid[i + 1], lid[i], BLACK, BLACK, skin.lite(), skin.lite(), 0, 0, HIDE, null); // повіка
            out.face(lid[i], lid[i + 1], brow[i + 1], brow[i], skin.lite(), skin.lite(), shade(c, 0.7f), shade(c, 0.7f), 0, 0.3f, HIDE, null); // надбрів'я
            if (open > 0.1f) out.face(rim[i], rim[i + 1], mid, mid, iris[0], iris[0], iris[1], iris[1], 0.6f, 0.9f, STEEL, null); // білок у прожилках
        }
        if (open < 0.12f) return;
        float ia = a + clamp(s.gazeA(), -1, 1) * r * 0.15f, ib = b + clamp(s.gazeB(), -1, 1) * r * 0.36f, ir = r * 0.55f, h = lift * 1.13f + 0.002f, sq = Math.min(1, open * 1.1f);
        int m = 20;
        for (int i = 0; i < m; i++) { // райдужка: темний обідок, радіальні волокна, розжарена середина
            float w = i * TAU / m, w1 = (i + 1) * TAU / m;
            float[] o0 = {ia + cos(w) * ir * sq, ib + sin(w) * ir, z * h}, o1 = {ia + cos(w1) * ir * sq, ib + sin(w1) * ir, z * h}, d0 = {ia + cos(w) * ir * 0.86f * sq, ib + sin(w) * ir * 0.86f, z * (h + 0.001f)}, d1 = {ia + cos(w1) * ir * 0.86f * sq, ib + sin(w1) * ir * 0.86f, z * (h + 0.001f)};
            float[] i0 = {ia + cos(w) * ir * 0.42f * sq, ib + sin(w) * ir * 0.42f, z * (h + 0.003f)}, i1 = {ia + cos(w1) * ir * 0.42f * sq, ib + sin(w1) * ir * 0.42f, z * (h + 0.003f)}, c = {ia, ib, z * (h + 0.004f)};
            int fiber = iris[i % 2 == 0 ? 4 : 5];
            out.face(o0, o1, d1, d0, iris[2], iris[2], iris[3], iris[3], 1, 0, STEEL, null);
            out.face(d0, d1, i1, i0, shade(fiber, 0.7f), shade(fiber, 0.7f), iris[6], iris[6], 1, 0, STEEL, null);
            out.face(i0, i1, c, c, iris[7], iris[7], iris[8], iris[8], 1, 0, STEEL, null);
        }
        float ph = z * (h + 0.0085f), slit = ir * (s.lids() > 0.15f ? 0.12f : 0.2f + 0.03f * sin(time * 0.09f)) * (1 + 0.8f * s.spread());
        float[] top = {ia + ir * 0.92f * sq, ib, ph}, low = {ia - ir * 0.92f * sq, ib, ph}, l = {ia, ib - slit, ph}, rr = {ia, ib + slit, ph};
        out.face(top, rr, low, l, BLACK, 0);
        for (int i = 0; i < 2; i++) { // мокрі відблиски
            float g = ir * (i == 0 ? 0.17f : 0.08f), ga = ia + ir * (i == 0 ? 0.38f : -0.4f) * open, gb = ib - ir * (i == 0 ? 0.36f : -0.3f), gh = z * (h + 0.0105f);
            out.face(new float[]{ga - g, gb, gh}, new float[]{ga, gb + g, gh}, new float[]{ga + g, gb, gh}, new float[]{ga, gb - g, gh}, 0xFFFFFF, 1);
        }
    }

    /** Мале око на тілі леза: кліпає у власному ритмі. */
    void spot(float a, float b, float r, float lift, int seed) {
        float wink = (time * 0.9f + seed * 41) % 83, lids = wink < 7 ? 1 - Math.abs(wink - 3.5f) / 3.5f : 0.12f;
        float[] v = p(a, b);
        if (s.grow() > 0.9f) eye(v[0], v[1], r, lift, lids, 2);
    }

    // ---- Руків'я ----

    /** Жили обвивають кість і звисають живими хвостами. */
    void sinew(float from, float to, float r) {
        tube(new float[][]{{from + 0.03f, 0, 0}, {(from + to) / 2, 0, 0}, {to, 0, 0}}, new float[]{r * 0.72f, r * 0.95f, r * 0.9f}, 9, new int[]{BLACK, skin.dark(), BLACK}, 0, 0.8f, HIDE);
        for (int j = 0; j < 5; j++) {
            int n = s.rich() ? 20 : 9;
            float[][] c = new float[n][];
            float[] w = new float[n];
            int[] color = new int[n];
            for (int i = 0; i < n; i++) {
                float t = i / (n - 1f), a = to - (to - from + 0.1f + (j % 3) * 0.045f) * t, loose = Math.max(0, t - 0.72f) / 0.28f, ang = j * TAU / 5 + t * 8.5f, wave = sin(time * 0.1f + j * 1.7f - loose * 2.5f);
                c[i] = new float[]{a, cos(ang) * r * (1 + 0.5f * loose) + loose * 0.05f * wave, sin(ang) * r * (1 + 0.5f * loose) + loose * 0.035f * cos(time * 0.08f + j * 2 - loose * 2)};
                w[i] = 0.0092f * (1 - 0.82f * t * t) * (1 + 0.18f * sin(t * 40 - time * 0.2f));
                color[i] = blend(j % 2 == 0 ? skin.mid() : skin.dark(), skin.edge(), loose * loose);
            }
            tube(c, w, 5, color, 0.04f, 0.6f, HIDE);
        }
    }

    /** Держак-хребет: хребці з відростками, між ними світиться мозок. */
    void spine(float from, float to, float r, int bones, int hold0, int hold1) {
        float len = (to - from) / bones;
        for (int i = 0; i < bones; i++) {
            float a = from + len * i, b = 0.011f * sin(i * 1.1f + time * 0.045f), b1 = 0.011f * sin((i + 1) * 1.1f + time * 0.045f), swell = 1 + 0.06f * sin(time * 0.1f - i * 0.6f);
            boolean grip = i >= hold0 && i <= hold1;
            int c = i % 2 == 0 ? skin.mid() : blend(skin.mid(), skin.lite(), 0.4f);
            tube(new float[][]{{a + len * 0.04f, b, 0}, {a + len * 0.16f, b, 0}, {a + len * 0.32f, b, 0}, {a + len * 0.62f, (b + b1) / 2, 0}, {a + len * 0.84f, b1, 0}, {a + len * 0.95f, b1, 0}}, new float[]{r * 0.8f, r * 1.42f * swell, r * 1.3f, r * 0.86f, r * 1.12f, r * 0.75f}, 8, new int[]{skin.dark(), blend(c, BONE, 0.25f), c, skin.dark(), c, skin.dark()}, 0, 0.4f, HIDE);
            out.spot(new float[]{a, b, 0}, r * 5, skin.glow(), 0.45f + 0.4f * Math.max(0, sin(time * 0.13f - i * 0.6f)));
            if (grip || i == 0) continue;
            for (int k = -1; k <= 1; k += 2) { // остисті відростки обабіч, третій - назовні
                float up = i % 2 == 0 ? 1 : 0.7f;
                talon(new float[][]{{a + len * 0.2f, b + r * k, 0}, {a + len * 0.3f, b + r * 2.1f * k * up, 0}, {a + len * 0.62f, b + r * 2.9f * k * up, 0}, {a + len * 1.0f, b + r * 2.7f * k * up, 0}}, r * 0.52f, 0);
            }
        }
    }

    /** Пазурі гарди стискаються в такт подиху, а в ударі розчепірюються. */
    void clutch(float a, float size, int pairs) {
        float open = 0.1f * breath + 0.4f * s.spread();
        for (int k = -1; k <= 1; k += 2) for (int i = 0; i < pairs; i++) {
            float back = i * 0.36f, x = size * (1 - 0.2f * i), o = open * size;
            talon(new float[][]{{a - back * size * 0.45f, 0.03f * k, 0}, {a - x * (0.12f + back * 0.6f), (0.6f * x + o * 0.4f) * k, 0.012f * (i - 1)}, {a + x * (0.22f - back * 0.9f), (0.98f * x + o) * k, 0.02f * (i - 1)}, {a + x * (0.85f - back * 1.1f) - o * 0.5f, (0.86f * x + o * 1.3f) * k, 0.012f * (i - 1)}}, 0.036f - 0.006f * i, 2);
        }
    }

    // ---- Зброя ----

    float[] fangSpine(float t, float from, float to, float wide, float thick, float bend) {
        float a = from + (to - from) * t, curve = bend * (t * t * 1.5f - 0.6f * t), slope = bend * (3 * t - 0.6f) / (to - from), l = (float) Math.sqrt(1 + slope * slope);
        float body = (float) Math.pow(Math.max(0, 1 - Math.pow(t, 2.5)), 0.72) * (0.78f + 0.32f * sin(PI * Math.min(1, t * 1.3f)));
        return new float[]{a, curve, -slope / l, 1 / l, wide * body + 0.001f, thick * (0.2f + 0.8f * body) * (t >= 0.999f ? 0 : 1)};
    }

    @Override
    void sword() {
        int n = 22;
        maw(i -> fangSpine(i / (n - 1f), -0.19f, 0.88f, 0.074f, 0.024f, 0.1f), n, 15, 0.062f, 8);
        spot(0.13f, -0.028f + 0.022f, 0.019f, 0.0265f, 1);
        spot(0.36f, -0.012f + 0.022f, 0.015f, 0.0235f, 2);
        clutch(-0.215f, 0.2f, 3);
        eye(-0.205f, 0, 0.058f, 0.034f, s.lids(), 2);
        sinew(-0.55f, -0.27f, 0.023f);
    }

    @Override
    void dagger() {
        root = -0.14f;
        int n = 18;
        maw(i -> fangSpine(i / (n - 1f), -0.13f, 0.54f, 0.066f, 0.021f, 0.16f), n, 9, 0.052f, 5);
        spot(0.1f, 0.0f, 0.015f, 0.023f, 3);
        clutch(-0.15f, 0.135f, 2);
        eye(-0.142f, 0, 0.044f, 0.028f, s.lids(), 2);
        sinew(-0.42f, -0.185f, 0.0215f);
    }

    @Override
    void spear() {
        root = 0.2f;
        spine(-0.76f, 0.25f, 0.0185f, 13, 3, 7);
        int n = 18;
        // Дві щелепи навколо одного вістря
        maw(i -> {
            float[] v = fangSpine(i / (n - 1f), 0.29f, 0.86f, 0.05f, 0.023f, -0.05f);
            return new float[]{v[0], v[1] - 0.012f, v[2], v[3], v[4], v[5]};
        }, n, 9, 0.05f, 0);
        maw(i -> {
            float[] v = fangSpine(i / (n - 1f), 0.29f, 0.86f, 0.05f, 0.021f, 0.05f);
            return new float[]{v[0], v[1] + 0.012f, -v[2], -v[3], v[4], v[5]};
        }, n, 9, 0.05f, 0);
        float open = 0.05f * s.spread() + 0.008f * breath;
        for (int k = -1; k <= 1; k += 2) {
            talon(new float[][]{{0.25f, 0.026f * k, 0}, {0.27f, (0.12f + open) * k, 0}, {0.38f, (0.17f + open) * k, 0}, {0.55f, (0.12f + open) * k, 0}}, 0.034f, 2);
            talon(new float[][]{{0.22f, 0.02f * k, 0}, {0.2f, 0.08f * k, 0}, {0.13f, 0.115f * k, 0}, {0.04f, 0.1f * k, 0}}, 0.024f, 1);
        }
        eye(0.255f, 0, 0.05f, 0.034f, s.lids(), 2);
    }

    @Override
    void javelin() {
        root = 0.2f;
        spine(-0.7f, 0.32f, 0.0142f, 16, 4, 8);
        int n = 16;
        maw(i -> fangSpine(i / (n - 1f), 0.35f, 0.82f, 0.04f, 0.018f, 0.025f), n, 9, 0.036f, 5);
        for (int k = -1; k <= 1; k += 2) {
            talon(new float[][]{{0.36f, 0.012f * k, 0}, {0.33f, 0.07f * k, 0}, {0.25f, 0.105f * k, 0}, {0.13f, 0.09f * k, 0}}, 0.021f, 2);
            talon(new float[][]{{-0.64f, 0.01f * k, 0}, {-0.68f, 0.05f * k, 0}, {-0.75f, 0.06f * k, 0}, {-0.83f, 0.035f * k, 0}}, 0.014f, 1);
        }
        eye(0.33f, 0, 0.034f, 0.025f, s.lids(), 2);
    }

    @Override
    void scythe() {
        root = 0.3f;
        spine(-0.78f, 0.4f, 0.0205f, 13, 3, 8);
        int n = 26;
        maw(i -> {
            float t = i / (n - 1f), w = 0.082f * (float) Math.pow(1 - Math.pow(t, 2.6), 0.75) * Math.min(1, 0.62f + t * 2.4f);
            float[] v = sickle(t);
            return new float[]{v[0], v[1], v[2], v[3], w + 0.001f, i == n - 1 ? 0 : 0.028f * (1 - 0.7f * t)};
        }, n, 19, 0.066f, 9);
        for (int i = 0; i < 2; i++) {
            float[] v = sickle(0.3f + 0.24f * i);
            spot(v[0] + v[2] * 0.02f, v[1] + v[3] * 0.02f, 0.021f - 0.004f * i, 0.026f - 0.004f * i, 4 + i);
        }
        float[] h = sickle(0);
        float open = 0.03f * breath + 0.05f * s.spread();
        talon(new float[][]{{h[0] + 0.02f, h[1] + 0.03f, 0}, {h[0] + 0.06f, h[1] + 0.11f + open, 0}, {h[0] + 0.14f, h[1] + 0.15f + open, 0}, {h[0] + 0.25f, h[1] + 0.13f, 0}}, 0.034f, 2);
        talon(new float[][]{{h[0] - 0.03f, h[1] + 0.02f, 0}, {h[0] - 0.05f, h[1] + 0.09f, 0}, {h[0] - 0.12f, h[1] + 0.12f + open, 0}, {h[0] - 0.22f, h[1] + 0.09f, 0}}, 0.028f, 2);
        talon(new float[][]{{h[0] + 0.05f, h[1] - 0.02f, 0}, {h[0] + 0.12f, h[1] - 0.04f - open, 0}, {h[0] + 0.18f, h[1] - 0.02f, 0}, {h[0] + 0.24f, h[1] + 0.03f, 0}}, 0.026f, 1);
        eye(h[0], h[1], 0.068f, 0.04f, s.lids(), 2);
    }

    @Override
    void kama() {
        root = 0.05f;
        spine(-0.52f, 0.18f, 0.0215f, 8, 1, 5);
        int n = 20;
        maw(i -> {
            float t = i / (n - 1f), w = 0.074f * (float) Math.pow(1 - Math.pow(t, 2.7), 0.75) * Math.min(1, 0.66f + t * 2.2f);
            float[] v = kama(t);
            return new float[]{v[0], v[1], v[2], v[3], w + 0.001f, i == n - 1 ? 0 : 0.028f * (1 - 0.68f * t)};
        }, n, 13, 0.06f, 7);
        float open = 0.02f * breath + 0.04f * s.spread();
        float[] v = kama(0.38f);
        spot(v[0] + v[2] * 0.02f, v[1] + v[3] * 0.02f, 0.02f, 0.026f, 9);
        talon(new float[][]{{0.2f, 0.03f, 0}, {0.23f, 0.1f + open, 0}, {0.18f, 0.16f + open, 0}, {0.08f, 0.18f, 0}}, 0.03f, 2);
        talon(new float[][]{{0.22f, 0.0f, 0}, {0.29f, 0.03f + open, 0}, {0.34f, 0.02f, 0}, {0.4f, -0.03f, 0}}, 0.024f, 1);
        eye(0.2f, 0, 0.05f, 0.036f, s.lids(), 2);
        eyelet(-0.555f, 0.032f, 0.011f);
    }

    /** Голова хижака: дві щелепи, роззявлені в польоті. */
    @Override
    void weight() {
        float open = 0.055f + 0.02f * breath + 0.15f * s.spread();
        if (!free) eyelet(-0.01f, 0.034f, 0.011f);
        tube(new float[][]{{0.02f, 0, 0}, {0.06f, 0, 0}, {0.11f, 0, 0}, {0.17f, 0, 0}}, new float[]{0.024f, 0.045f, 0.058f, 0.03f}, 9, new int[]{skin.dark(), skin.mid(), skin.dark(), BLACK}, 0, 0.7f, HIDE);
        int n = 13;
        for (int k = -1; k <= 1; k += 2) { // верхня щелепа довша й гачкувата
            float side = k, reach = k > 0 ? 0.36f : 0.3f;
            maw(i -> {
                float t = i / (n - 1f), w = 0.05f * (float) Math.pow(1 - Math.pow(t, 3), 0.8) * (0.75f + 0.5f * t * (1 - t));
                float b = side * (0.05f + open * t - 0.07f * t * t * t);
                return new float[]{0.09f + reach * t, b, -side * (open - 0.21f * t * t) / reach * 0.7f, side, w + 0.001f, 0.036f * (1 - 0.72f * t)};
            }, n, 7, 0.055f, k > 0 ? 4 : 0);
            talon(new float[][]{{0.08f, 0.04f * k, 0}, {0.03f, 0.1f * k, 0}, {-0.05f, 0.13f * k, 0}, {-0.14f, 0.12f * k, 0}}, 0.022f, 1); // роги назад
        }
        if (s.grow() > 0.9f) eye(0.16f, 0.055f, 0.03f, 0.037f, s.lids(), 2);
    }

    /** Хребець із двома відростками. */
    @Override
    void link(int i, float size) {
        float r = size * 0.27f;
        int c = i % 2 == 0 ? skin.mid() : blend(skin.mid(), skin.lite(), 0.45f);
        tube(new float[][]{{-size * 0.42f, 0, 0}, {-size * 0.2f, 0, 0}, {size * 0.12f, 0, 0}, {size * 0.4f, 0, 0}}, new float[]{r * 0.7f, r * 1.25f, r * 0.85f, r * 1.1f}, s.rich() ? 7 : 4, new int[]{shade(c, 0.6f), blend(c, BONE, 0.35f), c, shade(c, 0.7f)}, 0, 0.35f, HIDE);
        if (!s.rich() && i % 2 == 1) return;
        float turn = i * 1.1f, up = 0.8f + 0.35f * sin(i * 1.7f);
        for (int k = 0; k < 2; k++) {
            float w = turn + k * PI, y = cos(w), z = sin(w);
            float[] a = {0, y * r, z * r}, b = {-size * 0.5f, y * r * 3f * up, z * r * 3f * up}, l = {size * 0.2f, y * r * 0.9f, z * r * 0.9f}, m = {-size * 0.2f, y * r * 0.9f, z * r * 0.9f};
            float[] e = {0, -z * r * 0.3f + a[1], y * r * 0.3f + a[2]};
            out.face(l, e, b, b, skin.mid(), skin.mid(), skin.edge(), skin.edge(), 0.1f, 0.2f, HIDE, null);
            out.face(m, e, b, b, skin.dark(), skin.dark(), skin.edge(), skin.edge(), 0.1f, 0.2f, HIDE, null);
        }
        if (i % 2 == 0) out.spot(new float[]{size * 0.45f, 0, 0}, r * 4.5f, skin.glow(), 0.4f + 0.4f * Math.max(0, sin(time * 0.3f - i * 0.5f)));
    }

    /** Крізь хребці тягнеться жива жила. */
    @Override
    void cord(float[][] path, float whole) {
        float[] r = new float[path.length];
        int[] color = new int[path.length];
        for (int i = 0; i < r.length; i++) {
            r[i] = 0.0125f * (1 + 0.35f * Math.max(0, sin(time * 0.35f - i * 0.9f)));
            color[i] = blend(0x5A0E1C, skin.glow(), Math.max(0, sin(time * 0.35f - i * 0.9f)));
        }
        tube(path, r, 5, color, 0.35f, 0.8f, HIDE);
        super.cord(path, whole);
    }

    @Override
    void bow() {
        root = 0;
        int n = 16;
        for (int k = -1; k <= 1; k += 2) {
            int side = k;
            maw(i -> {
                float t = i / (n - 1f), w = 0.044f * (1 - 0.7f * t) * (1 + 0.12f * sin(t * 9));
                float[] v = limb(side, t);
                return new float[]{v[0], v[1], -v[2], -v[3], w, 0.027f * (1 - 0.62f * t)};
            }, n, 8, 0.045f, 0);
            float[] e = limb(k, 1);
            talon(new float[][]{{e[0], e[1], 0}, {e[0] + 0.05f * k, e[1] + 0.012f, 0}, {e[0] + 0.095f * k, e[1] - 0.02f, 0}, {e[0] + 0.12f * k, e[1] - 0.075f, 0}}, 0.017f, 1);
            float[] m = limb(k, 0.55f);
            spot(m[0], m[1], 0.013f, 0.021f, 6 + k);
        }
        float b = bowAt(0, 0.36f)[1];
        for (int k = -1; k <= 1; k += 2) {
            talon(new float[][]{{0.03f * k, b - 0.02f, 0}, {0.07f * k, b - 0.08f, 0}, {0.13f * k, b - 0.115f - 0.03f * s.spread(), 0}, {0.21f * k, b - 0.11f, 0}}, 0.026f, 2);
            talon(new float[][]{{0.03f * k, b + 0.025f, 0}, {0.06f * k, b + 0.06f, 0}, {0.11f * k, b + 0.075f, 0}, {0.17f * k, b + 0.06f, 0}}, 0.019f, 1);
        }
        moved(Rig.move(0, b, 0), () -> tube(new float[][]{{-0.11f, 0, 0}, {-0.05f, 0, 0}, {0, 0, 0}, {0.05f, 0, 0}, {0.11f, 0, 0}}, new float[]{0.03f, 0.027f, 0.034f, 0.027f, 0.03f}, 9, new int[]{skin.mid(), skin.dark(), skin.mid(), skin.dark(), skin.mid()}, 0, 0.8f, HIDE));
        eye(0, b - 0.006f, 0.05f, 0.036f, s.lids(), 2);
        string();
    }

    @Override
    void gauntlet() {
        float g = s.grow(), hot = s.charge(), swell = 1 + 0.03f * breath + 0.05f * hot;
        // Рука-м'яз: сегменти, що стискаються хвилею
        int n = 13;
        float[][] c = new float[n][];
        float[] r = new float[n];
        int[] color = new int[n];
        for (int i = 0; i < n; i++) {
            float t = i / (n - 1f);
            c[i] = new float[]{-0.05f + 0.43f * t, 0, 0.004f * sin(t * 6)};
            r[i] = (0.126f - 0.026f * t + 0.012f * (i % 2)) * swell * (1 + 0.025f * sin(time * 0.12f - i * 0.8f));
            color[i] = i % 2 == 0 ? skin.dark() : skin.mid();
        }
        tube(c, r, 12, color, 0, 0.9f, HIDE);
        tube(new float[][]{{0.3f, 0, 0}, {0.34f, 0, 0.004f}, {0.4f, 0, 0.006f}, {0.46f, 0, 0.005f}, {0.505f, 0, 0}, {0.53f, 0, 0}}, new float[]{0.088f, 0.121f, 0.134f, 0.13f, 0.108f, 0.06f}, 12, new int[]{skin.dark(), skin.mid(), blend(skin.mid(), skin.lite(), 0.5f), skin.mid(), skin.dark(), BLACK}, 0, 0.8f, HIDE);
        // Панцирні пластини на передпліччі
        for (int i = 0; i < 4; i++) {
            float a = 0.0f + i * 0.082f, lift = 0.125f - 0.008f * i, rise = 0.02f + 0.008f * sin(time * 0.1f - i) + 0.02f * hot;
            for (int k = -1; k <= 1; k += 2) {
                float[] x0 = {a, 0, lift + 0.012f}, x1 = {a + 0.12f, 0, lift + rise + 0.022f}, y0 = {a + 0.01f, 0.075f * k, lift * 0.78f}, y1 = {a + 0.095f, 0.085f * k, lift * 0.72f + rise};
                out.face(x0, x1, y1, y0, skin.dark(), skin.edge(), skin.lite(), skin.mid(), 0.04f, 0.5f, HIDE, null);
                out.beam(x1, y1, 0.026f, skin.glow(), 0.55f);
            }
        }
        for (int k = -1; k <= 1; k += 2) for (int i = 0; i < 4; i++) { // ребра-пазурі обхоплюють руку
            float a = 0.02f + i * 0.085f, o = 0.02f * hot + 0.006f * breath;
            talon(new float[][]{{a, 0.095f * k, 0.03f}, {a - 0.012f, (0.165f + o) * k, 0.035f}, {a + 0.03f, (0.215f + o) * k, 0.03f}, {a + 0.115f, (0.225f + o) * k, 0.02f}}, 0.0245f, 2);
        }
        eye(0.415f, 0, 0.066f, 0.136f, s.lids(), 1);
        for (int i = 0; i < 4; i++) {
            float b = (i - 1.5f) * 0.064f, reach = g * (1 + 0.35f * hot), curl = 0.012f * sin(time * 0.09f + i);
            tube(new float[][]{{0.48f, b, 0.012f}, {0.515f, b * 1.02f, 0.034f}, {0.55f, b * 1.06f, 0.036f}, {0.59f, b * 1.1f, 0.022f}}, new float[]{0.034f, 0.041f, 0.036f, 0.025f}, 8, new int[]{skin.dark(), skin.lite(), skin.mid(), skin.dark()}, 0, 0.6f, HIDE);
            talon(new float[][]{{0.57f, b * 1.1f, 0.022f}, {0.57f + 0.085f * reach, b * 1.22f, 0.05f + curl}, {0.57f + 0.165f * reach, b * 1.32f, 0.035f + curl}, {0.57f + 0.235f * reach, b * 1.38f, -0.025f}}, 0.026f, 1);
        }
        talon(new float[][]{{0.39f, -0.11f, -0.02f}, {0.47f, -0.17f, -0.015f}, {0.57f, -0.165f, -0.035f}, {0.66f, -0.115f, -0.075f}}, 0.037f, 2);
        surge();
    }

    @Override
    void fingertip(int finger, float[] at, float[] dir) {
        float l = finger == 4 ? 0.045f : 0.055f;
        float[] tip = {at[0] + dir[0] * l, at[1] + dir[1] * l * 0.7f + l * 0.35f, at[2] + dir[2] * l};
        fang(at, lerp(at, tip, 0.5f), tip, 0.0145f);
    }

    @Override
    void cuff(float length) {
        for (int i = 0; i < 4; i++) {
            float a = 0.13f + 0.1f * i, r = 0.06f + 0.009f * i;
            for (int k = 0; k < 3; k++) {
                float w = k * TAU / 3 + i * 0.7f, y = cos(w), z = sin(w);
                talon(new float[][]{{a + 0.03f, y * r * 0.9f, z * r * 0.9f}, {a + 0.01f, y * r * 1.5f, z * r * 1.5f}, {a - 0.03f, y * r * 1.75f, z * r * 1.75f}, {a - 0.085f, y * r * 1.7f, z * r * 1.7f}}, 0.016f, 1);
            }
            out.spot(new float[]{a, 0, 0}, 0.22f, skin.glow(), 0.18f + 0.2f * pulse);
        }
    }
}
