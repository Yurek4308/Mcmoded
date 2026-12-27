package ua.shadowself.client;

/** Чорне вістря: строгий вороний метал. Жолоб повен світла, на пластинах руни, краї заточені до сяйва. */
final class VoidForge extends Forge {
    /** Двосічне лезо: край, схил, сходинка, пластина з рунами, жолоб із світлом. */
    private final Cut[] blade, single, plate;

    VoidForge(Out out, Skin k, State s) {
        super(out, k, s);
        blade = mirror(new Cut(0, 0, k.edge(), 0.95f, 0), new Cut(0.03f, 0.17f, k.edge(), 0.75f, 0), new Cut(0.03f, 0.17f, k.lite(), 0, 0), new Cut(0.2f, 0.6f, k.mid(), 0, 0.15f), new Cut(0.2f, 0.6f, BLACK, 0, 0),
                new Cut(0.225f, 0.86f, k.lite(), 0, 0), new Cut(0.25f, 0.9f, k.dark(), 0, 0.45f), new Cut(0.4f, 0.97f, k.dark(), 0, 0.45f), new Cut(0.42f, 1, k.lite(), 0, 0, true), new Cut(0.44f, 0.5f, BLACK, 0, 0, true), new Cut(0.472f, 0.4f, k.glow(), 0.9f, 0, true), new Cut(0.5f, 0.38f, k.core(), 1, 0, true));
        single = new Cut[]{new Cut(0, 0.2f, k.mid(), 0, 0), new Cut(0.025f, 0.7f, k.lite(), 0, 0), new Cut(0.05f, 0.94f, k.dark(), 0, 0.4f), new Cut(0.27f, 1, k.dark(), 0, 0.4f), new Cut(0.285f, 1, k.lite(), 0, 0, true), new Cut(0.3f, 0.55f, BLACK, 0, 0, true), new Cut(0.335f, 0.5f, k.core(), 1, 0, true), new Cut(0.37f, 0.55f, BLACK, 0, 0, true),
                new Cut(0.385f, 0.92f, k.lite(), 0, 0, true), new Cut(0.6f, 0.74f, k.mid(), 0, 0.25f), new Cut(0.6f, 0.74f, BLACK, 0, 0), new Cut(0.625f, 0.6f, k.lite(), 0, 0), new Cut(0.9f, 0.2f, k.mid(), 0, 0), new Cut(0.94f, 0.13f, k.edge(), 0.7f, 0), new Cut(1, 0, k.edge(), 0.95f, 0)};
        plate = mirror(new Cut(0, 0, k.edge(), 0.8f, 0), new Cut(0.07f, 0.32f, k.lite(), 0, 0), new Cut(0.28f, 0.8f, k.mid(), 0, 0.2f), new Cut(0.3f, 0.8f, BLACK, 0, 0), new Cut(0.34f, 0.95f, k.lite(), 0, 0), new Cut(0.5f, 1, k.dark(), 0, 0.5f));
    }

    /** Симетричний переріз із його лівої половини. */
    private static Cut[] mirror(Cut... half) {
        Cut[] all = new Cut[half.length * 2 - 1];
        for (int i = 0; i < half.length; i++) {
            Cut c = half[i];
            all[i] = c;
            all[all.length - 1 - i] = new Cut(1 - c.s(), c.h(), c.color(), c.lit(), c.vein(), c.groove());
        }
        return all;
    }

    /** Пряме лезо: at - станції, w - ширини, deep - жолоб. */
    private void straight(float from, float to, float wide, float thick, float[] at, float[] w, float[] deep) {
        int n = at.length;
        float[][] l = new float[n][], r = new float[n][];
        float[] th = new float[n];
        for (int i = 0; i < n; i++) {
            float a = from + (to - from) * at[i];
            l[i] = p(a, -wide * w[i]);
            r[i] = p(a, wide * w[i]);
            th[i] = i == n - 1 ? 0 : thick * (0.45f + 0.55f * Math.min(1, w[i])) * (1 - 0.25f * at[i]);
        }
        loft(l, r, th, deep, blade, STEEL);
        edge(l, 0.05f, 1);
        edge(r, 0.05f, 1);
        float beat = 0.85f + 0.15f * sin(time * 0.12f);
        for (int i = 0; i < n - 1; i++) {
            float g = (deep[i] + deep[i + 1]) / 2;
            if (g > 0.05f) out.beam(q(mix(l[i], r[i], 0.5f), 0), q(mix(l[i + 1], r[i + 1], 0.5f), 0), wide * 0.95f, skin.glow(), 0.5f * beat * g);
        }
        fumes(l, -1, 5, 0.13f);
        fumes(r, 1, 5, 0.13f);
    }

    /** Крило гарди: згладжене по точках, з жолобком і гранню. */
    private void wing(int side, float[][] top, float[][] low, float thick, int n) {
        float[][] l = new float[n][], r = new float[n][];
        float[] th = new float[n];
        for (int i = 0; i < n; i++) {
            float t = i / (n - 1f);
            float[] x = spline(top, t), y = spline(low, t);
            l[i] = p(x[0], x[1] * side);
            r[i] = p(y[0], y[1] * side);
            th[i] = i == n - 1 ? 0 : thick * (1 - 0.75f * t);
        }
        loft(l, r, th, null, plate, STEEL);
        for (int i = 0; i < n - 1; i++) out.beam(q(l[i], 0), q(l[i + 1], 0), 0.03f, skin.glow(), 0.7f);
    }

    /** Шип із чотирьох граней. */
    private void thorn(float[] from, float[] to, float wide, float thick) {
        float[] d = sub(to, from);
        norm(d);
        float[] x = {-d[1], d[0], 0};
        float[][] ring = {{from[0] + x[0] * wide, from[1] + x[1] * wide, from[2]}, {from[0], from[1], from[2] + thick}, {from[0] - x[0] * wide, from[1] - x[1] * wide, from[2]}, {from[0], from[1], from[2] - thick}};
        for (int i = 0; i < 4; i++) out.face(ring[i], ring[(i + 1) % 4], to, to, i % 2 == 0 ? skin.mid() : skin.dark(), i % 2 == 0 ? skin.dark() : skin.mid(), skin.edge(), skin.edge(), 0.1f, 0.2f, STEEL, null);
        out.beam(from, to, wide * 1.6f, skin.glow(), 0.35f);
    }

    /** Самоцвіт у чотирьох лапках. */
    private void jewel(float a, float b, float la, float lb, float thick) {
        gem(a, b, la, lb, thick);
        for (int i = 0; i < 4; i++) for (int z = -1; z <= 1; z += 2) {
            float w = PI / 4 + i * PI / 2;
            thorn(q(p(a + cos(w) * la * 1.35f, b + sin(w) * lb * 1.35f), z * thick * 0.35f), q(p(a + cos(w) * la * 0.45f, b + sin(w) * lb * 0.45f), z * thick * 1.08f), 0.006f, 0.006f);
        }
    }

    /** Держак: гранований ворон із гвинтовою рискою, кільцями й обмоткою там, де тримає рука. */
    private void pole(float from, float to, float r, float[] bands, float[] wraps) {
        int n = 18;
        float[][] c = new float[n][];
        float[] rr = new float[n];
        int[] color = new int[n];
        for (int i = 0; i < n; i++) {
            float t = i / (n - 1f);
            c[i] = new float[]{from + (to - from) * t, 0, 0};
            rr[i] = r * (0.92f + 0.08f * sin(t * PI));
            color[i] = blend(skin.dark(), skin.mid(), 0.3f + 0.3f * sin(i * 1.9f));
        }
        tube(c, rr, 8, color, 0, 0.35f, STEEL);
        if (s.rich()) { // гвинтова нитка світла
            int m = Math.round((to - from) * 70);
            float[] last = null;
            for (int i = 0; i <= m; i++) {
                float t = i / (float) m, w = t * (to - from) * 34 - time * 0.03f, k = r * 1.02f;
                float[] v = {from + (to - from) * t, cos(w) * k, sin(w) * k};
                float run = Math.max(0, sin(time * 0.08f - t * 7));
                if (last != null) out.beam(last, v, 0.012f, skin.glow(), 0.35f + 0.65f * run);
                last = v;
            }
        }
        for (float a : bands) {
            moulding(a - 0.03f, a + 0.03f, r * 0.95f, r * 1.45f, r * 1.7f, r * 1.3f, r * 1.7f, r * 1.45f, r * 0.95f);
            halo(a, r * 1.42f);
        }
        for (int i = 0; i + 1 < wraps.length; i += 2) wrap(wraps[i], wraps[i + 1], r * 1.08f);
    }

    /** Навершя: точена краплина з шипом і самоцвітом. */
    private void pommel(float a, float r, boolean charm) {
        moulding(a - 0.075f, a, 0.002f, r * 0.55f, r * 1.15f, r * 1.3f, r * 0.95f, r * 1.15f, r * 0.8f);
        gem(a - 0.028f, 0, r * 0.62f, r * 0.62f, r * 1.42f);
        if (charm) chain(a - 0.07f, 0, 4, 0.0125f);
    }

    @Override
    void sword() {
        straight(-0.2f, 0.88f, 0.071f, 0.021f, new float[]{0, 0.02f, 0.042f, 0.062f, 0.12f, 0.2f, 0.34f, 0.5f, 0.66f, 0.78f, 0.88f, 0.95f, 1}, new float[]{0.78f, 0.84f, 1.24f, 0.88f, 0.94f, 1, 0.97f, 0.92f, 0.86f, 0.78f, 0.6f, 0.34f, 0}, new float[]{0, 0, 0, 0, 0.4f, 1, 1, 1, 1, 1, 0.5f, 0, 0});
        for (int k = -1; k <= 1; k += 2) runes(-0.03f, 0.42f, 0.024f * k, 0.034f, 6, 0.0195f, 0.22f);
        for (int k = -1; k <= 1; k += 2) {
            wing(k, new float[][]{{-0.175f, 0}, {-0.186f, 0.05f}, {-0.15f, 0.125f}, {-0.045f, 0.225f}}, new float[][]{{-0.265f, 0}, {-0.25f, 0.06f}, {-0.2f, 0.145f}, {-0.045f, 0.225f}}, 0.027f, 9);
            wing(k, new float[][]{{-0.19f, 0}, {-0.2f, 0.04f}, {-0.175f, 0.09f}, {-0.105f, 0.13f}}, new float[][]{{-0.245f, 0}, {-0.235f, 0.045f}, {-0.2f, 0.1f}, {-0.105f, 0.13f}}, 0.036f, 7);
            thorn(new float[]{-0.235f, 0.07f * k, 0}, new float[]{-0.315f, 0.115f * k, 0}, 0.014f, 0.012f);
            thorn(q(p(-0.13f, 0.075f * k), 0), q(p(-0.085f, 0.105f * k), 0), 0.012f, 0.01f);
        }
        moulding(-0.285f, -0.235f, 0.02f, 0.03f, 0.036f, 0.03f, 0.04f, 0.034f);
        jewel(-0.213f, 0, 0.036f, 0.024f, 0.044f);
        wrap(-0.51f, -0.28f, 0.0225f);
        moulding(-0.535f, -0.5f, 0.019f, 0.03f, 0.033f, 0.03f, 0.022f);
        pommel(-0.53f, 0.029f, true);
    }

    @Override
    void dagger() {
        root = -0.14f;
        straight(-0.14f, 0.52f, 0.06f, 0.019f, new float[]{0, 0.05f, 0.1f, 0.18f, 0.32f, 0.5f, 0.66f, 0.8f, 0.92f, 1}, new float[]{0.82f, 0.9f, 1.2f, 0.9f, 1, 0.98f, 0.86f, 0.64f, 0.32f, 0}, new float[]{0, 0, 0, 0.4f, 1, 1, 1, 0.5f, 0, 0});
        for (int k = -1; k <= 1; k += 2) runes(0.02f, 0.24f, 0.021f * k, 0.03f, 4, 0.018f, 0.2f);
        for (int k = -1; k <= 1; k += 2) {
            wing(k, new float[][]{{-0.115f, 0}, {-0.122f, 0.045f}, {-0.105f, 0.095f}, {-0.05f, 0.15f}}, new float[][]{{-0.19f, 0}, {-0.178f, 0.05f}, {-0.145f, 0.105f}, {-0.05f, 0.15f}}, 0.024f, 8);
            thorn(new float[]{-0.165f, 0.05f * k, 0}, new float[]{-0.225f, 0.085f * k, 0}, 0.011f, 0.01f);
        }
        moulding(-0.205f, -0.165f, 0.018f, 0.028f, 0.034f, 0.026f, 0.03f);
        jewel(-0.15f, 0, 0.028f, 0.02f, 0.036f);
        wrap(-0.385f, -0.2f, 0.022f);
        moulding(-0.405f, -0.378f, 0.018f, 0.028f, 0.03f, 0.022f);
        float[][] c = new float[17][]; // кільце на палець
        int[] color = new int[17];
        for (int i = 0; i < 17; i++) {
            float w = i * TAU / 16;
            c[i] = new float[]{-0.442f + cos(w) * 0.037f, sin(w) * 0.037f, 0};
            color[i] = i % 4 == 0 ? skin.lite() : skin.mid();
        }
        tube(c, fill(17, 0.0095f), 6, color, 0, 0.3f, STEEL);
        chain(-0.48f, 0, 3, 0.0105f);
    }

    @Override
    void spear() {
        root = 0.2f;
        pole(-0.74f, 0.26f, 0.0175f, new float[]{-0.6f, -0.12f, 0.17f}, new float[]{-0.42f, -0.2f, -0.05f, 0.1f});
        straight(0.27f, 0.86f, 0.088f, 0.024f, new float[]{0, 0.08f, 0.17f, 0.27f, 0.4f, 0.55f, 0.7f, 0.84f, 0.94f, 1}, new float[]{0.34f, 0.5f, 0.86f, 1, 0.93f, 0.78f, 0.6f, 0.4f, 0.2f, 0}, new float[]{0, 0, 0.6f, 1, 1, 1, 1, 0.6f, 0, 0});
        for (int k = -1; k <= 1; k += 2) runes(0.4f, 0.58f, 0.029f * k, 0.03f, 3, 0.021f, 0.3f);
        for (int k = -1; k <= 1; k += 2) {
            wing(k, new float[][]{{0.31f, 0.012f}, {0.345f, 0.06f}, {0.41f, 0.108f}, {0.52f, 0.14f}}, new float[][]{{0.235f, 0.012f}, {0.275f, 0.075f}, {0.36f, 0.13f}, {0.52f, 0.14f}}, 0.022f, 8);
            wing(k, new float[][]{{0.27f, 0.01f}, {0.265f, 0.05f}, {0.23f, 0.09f}, {0.15f, 0.115f}}, new float[][]{{0.215f, 0.01f}, {0.215f, 0.045f}, {0.2f, 0.08f}, {0.15f, 0.115f}}, 0.018f, 7);
        }
        moulding(0.19f, 0.3f, 0.018f, 0.028f, 0.036f, 0.03f, 0.04f, 0.034f, 0.022f);
        jewel(0.268f, 0, 0.036f, 0.022f, 0.044f);
        pommel(-0.73f, 0.024f, false);
        thorn(new float[]{-0.79f, 0, 0}, new float[]{-0.88f, 0, 0}, 0.014f, 0.014f);
        chain(0.2f, -0.03f, 3, 0.011f);
    }

    @Override
    void javelin() {
        root = 0.2f;
        pole(-0.66f, 0.36f, 0.0125f, new float[]{-0.36f, 0.08f, 0.3f}, new float[]{-0.3f, -0.1f});
        straight(0.36f, 0.82f, 0.044f, 0.018f, new float[]{0, 0.1f, 0.22f, 0.4f, 0.6f, 0.78f, 0.92f, 1}, new float[]{0.5f, 0.85f, 1, 0.86f, 0.68f, 0.46f, 0.2f, 0}, new float[]{0, 0.3f, 1, 1, 1, 0.6f, 0, 0});
        for (int k = -1; k <= 1; k += 2) {
            wing(k, new float[][]{{0.43f, 0.008f}, {0.39f, 0.04f}, {0.34f, 0.066f}, {0.26f, 0.088f}}, new float[][]{{0.36f, 0.008f}, {0.34f, 0.032f}, {0.31f, 0.058f}, {0.26f, 0.088f}}, 0.014f, 7);
            wing(k, new float[][]{{0.33f, 0.008f}, {0.3f, 0.03f}, {0.26f, 0.045f}, {0.2f, 0.056f}}, new float[][]{{0.28f, 0.008f}, {0.265f, 0.024f}, {0.24f, 0.04f}, {0.2f, 0.056f}}, 0.011f, 6);
        }
        for (int k = 0; k < 3; k++) { // три лопаті оперення довкола держака
            float w = k * TAU / 3 + 0.5f, y = cos(w), z = sin(w);
            float[][] f = {{-0.42f, 0.012f}, {-0.5f, 0.05f}, {-0.66f, 0.082f}, {-0.62f, 0.045f}, {-0.6f, 0.012f}};
            for (int i = 0; i < 3; i++) {
                float[] a = f[i], b = f[i + 1], o = f[4];
                out.face(new float[]{a[0], a[1] * y, a[1] * z}, new float[]{b[0], b[1] * y, b[1] * z}, new float[]{o[0], o[1] * y, o[1] * z}, new float[]{o[0], o[1] * y, o[1] * z}, skin.lite(), skin.mid(), skin.dark(), skin.dark(), 0, 0.5f, STEEL, null);
                out.beam(new float[]{a[0], a[1] * y, a[1] * z}, new float[]{b[0], b[1] * y, b[1] * z}, 0.028f, skin.edge(), 0.8f);
            }
        }
        jewel(0.35f, 0, 0.024f, 0.014f, 0.026f);
        pommel(-0.65f, 0.017f, false);
    }

    @Override
    void scythe() {
        root = 0.3f;
        pole(-0.76f, 0.42f, 0.019f, new float[]{-0.62f, -0.06f, 0.18f, 0.34f}, new float[]{-0.46f, -0.18f, 0.0f, 0.12f});
        int n = 21;
        float[][] back = new float[n][], front = new float[n][];
        float[] thick = new float[n], deep = new float[n];
        for (int i = 0; i < n; i++) {
            float t = i / (n - 1f), w = 0.118f * (float) Math.pow(1 - Math.pow(t, 2.4), 0.8) * Math.min(1, 0.5f + t * 3.2f);
            float[] v = sickle(t);
            back[i] = p(v[0] + v[2] * w * 0.45f, v[1] + v[3] * w * 0.45f);
            front[i] = p(v[0] - v[2] * w * 0.78f, v[1] - v[3] * w * 0.78f);
            thick[i] = i == n - 1 ? 0 : 0.025f * (1 - 0.7f * t);
            deep[i] = i < 2 || i > n - 4 ? 0 : 1;
        }
        loft(back, front, thick, deep, single, STEEL);
        edge(front, 0.055f, 1.1f);
        for (int i = 2; i < n - 4; i++) out.beam(q(mix(back[i], front[i], 0.335f), 0), q(mix(back[i + 1], front[i + 1], 0.335f), 0), 0.06f, skin.glow(), 0.7f);
        if (s.rich()) for (int i = 0; i < 6; i++) { // руни вздовж вигину
            float t = 0.16f + i * 0.115f, wave = Math.max(0, sin(time * 0.09f - i * 0.8f));
            float[] v = sickle(t);
            int j = Math.round(t * (n - 1));
            glyph(mix(back[j], front[j], 0.5f), new float[]{-v[3], v[2]}, 0.036f * (1 - 0.35f * t), i * 3 + 2, thick[j] * 0.86f, 0.25f + 0.75f * wave * wave * wave);
        }
        for (int i = 0; i < 4; i++) { // шипи на спинці
            int j = 4 + i * 3;
            float[] v = sickle(j / (n - 1f));
            thorn(q(back[j], 0), q(p(back[j][0] + v[2] * 0.055f + v[3] * 0.045f, back[j][1] + v[3] * 0.055f - v[2] * 0.045f), 0), 0.02f, 0.012f);
        }
        fumes(front, -0.3f, 7, 0.1f);
        fumes(back, 1, 5, 0.12f);
        float[] h = sickle(0);
        wing(1, new float[][]{{h[0] + 0.075f, h[1] + 0.01f}, {h[0] + 0.095f, h[1] + 0.07f}, {h[0] + 0.12f, h[1] + 0.12f}, {h[0] + 0.19f, h[1] + 0.19f}}, new float[][]{{h[0] - 0.055f, h[1] + 0.01f}, {h[0] - 0.01f, h[1] + 0.075f}, {h[0] + 0.05f, h[1] + 0.13f}, {h[0] + 0.19f, h[1] + 0.19f}}, 0.024f, 9);
        wing(-1, new float[][]{{h[0] + 0.06f, -h[1]}, {h[0] + 0.12f, -h[1] + 0.005f}, {h[0] + 0.16f, -h[1] + 0.01f}, {h[0] + 0.2f, -h[1] - 0.01f}}, new float[][]{{h[0] + 0.02f, -h[1] - 0.05f}, {h[0] + 0.09f, -h[1] - 0.04f}, {h[0] + 0.14f, -h[1] - 0.025f}, {h[0] + 0.2f, -h[1] - 0.01f}}, 0.02f, 7);
        moulding(h[0] - 0.12f, h[0] - 0.04f, 0.02f, 0.032f, 0.04f, 0.032f, 0.042f, 0.034f);
        jewel(h[0] + 0.01f, h[1], 0.062f, 0.04f, 0.046f);
        pommel(-0.75f, 0.026f, false);
        thorn(new float[]{-0.82f, 0, 0}, new float[]{-0.93f, 0, 0}, 0.016f, 0.016f);
        chain(h[0] - 0.05f, h[1] - 0.05f, 4, 0.0135f);
    }

    @Override
    void kama() {
        root = 0.05f;
        pole(-0.5f, 0.2f, 0.021f, new float[]{-0.44f, 0.0f, 0.12f}, new float[]{-0.38f, -0.06f});
        int n = 17;
        float[][] back = new float[n][], front = new float[n][];
        float[] thick = new float[n], deep = new float[n];
        for (int i = 0; i < n; i++) {
            float t = i / (n - 1f), w = 0.1f * (float) Math.pow(1 - Math.pow(t, 2.6), 0.8) * Math.min(1, 0.6f + t * 2.4f);
            float[] v = kama(t);
            back[i] = p(v[0] + v[2] * w * 0.45f, v[1] + v[3] * w * 0.45f);
            front[i] = p(v[0] - v[2] * w * 0.75f, v[1] - v[3] * w * 0.75f);
            thick[i] = i == n - 1 ? 0 : 0.027f * (1 - 0.68f * t);
            deep[i] = i < 2 || i > n - 4 ? 0 : 1;
        }
        loft(back, front, thick, deep, single, STEEL);
        edge(front, 0.05f, 1.1f);
        for (int i = 2; i < n - 4; i++) out.beam(q(mix(back[i], front[i], 0.335f), 0), q(mix(back[i + 1], front[i + 1], 0.335f), 0), 0.055f, skin.glow(), 0.7f);
        if (s.rich()) for (int i = 0; i < 4; i++) { // руни вздовж вигину
            float t = 0.2f + i * 0.14f, wave = Math.max(0, sin(time * 0.09f - i * 0.8f));
            float[] v = kama(t);
            int j = Math.round(t * (n - 1));
            glyph(mix(back[j], front[j], 0.52f), new float[]{-v[3], v[2]}, 0.034f * (1 - 0.3f * t), i * 3 + 1, thick[j] * 0.86f, 0.25f + 0.75f * wave * wave * wave);
        }
        for (int i = 0; i < 3; i++) { // шипи на спинці
            int j = 3 + i * 3;
            float[] v = kama(j / (n - 1f));
            thorn(q(back[j], 0), q(p(back[j][0] + v[2] * 0.05f + v[3] * 0.035f, back[j][1] + v[3] * 0.05f - v[2] * 0.035f), 0), 0.018f, 0.011f);
        }
        fumes(front, -0.3f, 5, 0.1f);
        fumes(back, 1, 4, 0.11f);
        // Протилежний бік: короткий гак-противага
        wing(1, new float[][]{{0.24f, 0.01f}, {0.25f, 0.07f}, {0.22f, 0.13f}, {0.15f, 0.18f}}, new float[][]{{0.15f, 0.01f}, {0.17f, 0.06f}, {0.17f, 0.1f}, {0.15f, 0.18f}}, 0.024f, 7);
        thorn(new float[]{0.24f, 0, 0}, new float[]{0.35f, 0.01f, 0}, 0.02f, 0.016f);
        jewel(0.2f, 0, 0.05f, 0.036f, 0.042f);
        eyelet(-0.55f, 0.034f, 0.01f);
    }

    @Override
    void weight() {
        eyelet(-0.005f, 0.036f, 0.0105f);
        moulding(0.03f, 0.11f, 0.018f, 0.034f, 0.026f, 0.04f, 0.03f);
        straight(0.1f, 0.5f, 0.078f, 0.036f, new float[]{0, 0.1f, 0.22f, 0.45f, 0.7f, 0.9f, 1}, new float[]{0.4f, 0.85f, 1, 0.72f, 0.42f, 0.18f, 0}, new float[]{0, 0.4f, 1, 1, 0.8f, 0.2f, 0});
        for (int side = -1; side <= 1; side += 2) // зазублини назад: тримають того, кого зачепили
            wing(side, new float[][]{{0.17f, 0.05f}, {0.17f, 0.11f}, {0.1f, 0.16f}, {-0.01f, 0.17f}}, new float[][]{{0.09f, 0.03f}, {0.1f, 0.075f}, {0.07f, 0.115f}, {-0.01f, 0.17f}}, 0.022f, 7);
        jewel(0.15f, 0, 0.036f, 0.028f, 0.04f);
    }

    @Override
    void link(int i, float size) {
        int n = s.rich() ? 8 : 5;
        boolean flat = i % 2 == 0, rune = i % 7 == 3;
        float[][] c = new float[n + 1][];
        float[] r = new float[n + 1];
        int[] color = new int[n + 1];
        for (int k = 0; k <= n; k++) { // овальне кільце; сусідні стоять навхрест
            float t = k * TAU / n, u = cos(t) * size * 0.74f, v = sin(t) * size * 0.4f;
            c[k] = new float[]{u, flat ? v : 0, flat ? 0 : v};
            r[k] = size * (0.125f + 0.04f * Math.abs(cos(t)));
            color[k] = rune ? k % 2 == 0 ? skin.edge() : skin.glow() : k % 2 == 0 ? skin.lite() : skin.mid();
        }
        tube(c, r, s.rich() ? 5 : 4, color, rune ? 0.85f : 0, rune ? 0 : 0.2f, STEEL);
        if (rune) out.spot(new float[]{0, 0, 0}, size * 3.2f, skin.glow(), 0.6f);
    }

    @Override
    void bow() {
        root = 0;
        int n = 13;
        Cut[] cut = {new Cut(0, 0, skin.edge(), 0.9f, 0), new Cut(0.09f, 0.35f, skin.lite(), 0, 0), new Cut(0.3f, 0.86f, skin.dark(), 0, 0.4f), new Cut(0.4f, 1, skin.lite(), 0, 0, true), new Cut(0.44f, 0.55f, BLACK, 0, 0, true), new Cut(0.5f, 0.5f, skin.core(), 1, 0, true), new Cut(0.56f, 0.55f, BLACK, 0, 0, true), new Cut(0.6f, 1, skin.lite(), 0, 0, true), new Cut(0.78f, 0.86f, skin.mid(), 0, 0.3f), new Cut(0.94f, 0.4f, skin.lite(), 0, 0), new Cut(1, 0, skin.dark(), 0, 0)};
        for (int k = -1; k <= 1; k += 2) {
            float[][] l = new float[n][], r = new float[n][];
            float[] th = new float[n], deep = new float[n];
            for (int i = 0; i < n; i++) {
                float t = i / (n - 1f), w = 0.05f * (1 - 0.72f * t) * (1 + 0.16f * sin(t * 12.5f)) + (i == 0 ? 0.008f : 0);
                float[] v = limb(k, t);
                l[i] = p(v[0] + v[2] * w * 1.15f, v[1] + v[3] * w * 1.15f);
                r[i] = p(v[0] - v[2] * w * 0.8f, v[1] - v[3] * w * 0.8f);
                th[i] = 0.027f * (1 - 0.6f * t);
                deep[i] = i < 1 || i > n - 3 ? 0 : 1;
            }
            loft(l, r, th, deep, cut, STEEL);
            edge(l, 0.045f, 0.9f);
            for (int i = 1; i < n - 3; i++) out.beam(q(mix(l[i], r[i], 0.5f), 0), q(mix(l[i + 1], r[i + 1], 0.5f), 0), 0.05f, skin.glow(), 0.6f + 0.6f * s.charge());
            for (int i = 0; i < 3; i++) { // шипи на спинці
                int j = 3 + i * 3;
                float[] v = limb(k, j / (n - 1f));
                thorn(q(l[j], 0), q(new float[]{l[j][0] + v[2] * 0.05f + k * 0.045f, l[j][1] + v[3] * 0.05f}, 0), 0.016f, 0.01f);
            }
            float[] v = limb(k, 1); // гачок для тятиви
            thorn(q(p(v[0], v[1]), 0), q(p(v[0] + k * 0.075f, v[1] - 0.03f), 0), 0.015f, 0.012f);
            fumes(l, -1, 3, 0.05f * k);
        }
        float b = bowAt(0, 0.36f)[1];
        moved(Rig.move(0, b, 0), () -> {
            wrap(-0.075f, 0.075f, 0.024f);
            moulding(-0.12f, -0.07f, 0.024f, 0.034f, 0.04f, 0.032f, 0.026f);
            moulding(0.07f, 0.12f, 0.026f, 0.032f, 0.04f, 0.034f, 0.024f);
            jewel(0, -0.042f, 0.036f, 0.022f, 0.03f);
        });
        string();
    }

    @Override
    void gauntlet() {
        float g = s.grow(), hot = s.charge(), shake = hot * 0.006f * sin(time * 3.1f);
        for (int i = 0; i < 4; i++) flare(-0.05f + i * 0.095f, 0.09f + i * 0.095f, 0.126f - i * 0.008f, 0.147f - i * 0.0125f + shake, 0.045f);
        // Тильна пластина й самоцвіт
        float[][] l = {{0.33f, -0.082f}, {0.37f, -0.112f}, {0.45f, -0.116f}, {0.505f, -0.1f}}, r = {{0.33f, 0.082f}, {0.37f, 0.112f}, {0.45f, 0.116f}, {0.505f, 0.1f}};
        loft(l, r, new float[]{0.07f, 0.092f, 0.092f, 0.07f}, null, plate, STEEL);
        moved(Rig.move(0, 0, 0.082f), () -> jewel(0.42f, 0, 0.05f, 0.032f, 0.034f));
        for (int i = 0; i < 4; i++) {
            float b = (i - 1.5f) * 0.056f, len = (0.27f + 0.1f * hot) * (1 - 0.13f * Math.abs(i - 1.5f)) * g;
            float[] rr = {0.018f, 0.031f, 0.034f, 0.028f, 0.02f};
            float[][] c = new float[5][];
            for (int j = 0; j < 5; j++) c[j] = new float[]{0.485f + j * 0.024f, b, 0.03f - 0.004f * j};
            tube(c, rr, 8, new int[]{skin.dark(), skin.mid(), skin.lite(), skin.mid(), skin.dark()}, 0, 0.3f, STEEL);
            float[] sc = {1, 1};
            moved(Rig.mul(Rig.move(0.55f, b, 0.034f), Rig.rotZ(-(i - 1.5f) * 4), Rig.rotY(-4)), () -> {
                float[] at = {0, 0.12f, 0.3f, 0.55f, 0.8f, 1}, w = {0.7f, 1, 0.9f, 0.72f, 0.42f, 0};
                float[][] x = new float[6][], y = new float[6][];
                float[] th = new float[6];
                for (int j = 0; j < 6; j++) {
                    x[j] = new float[]{at[j] * len * sc[0], -0.0185f * w[j]};
                    y[j] = new float[]{at[j] * len * sc[1], 0.0185f * w[j]};
                    th[j] = 0.0095f * w[j];
                }
                loft(x, y, th, new float[]{0, 0.5f, 1, 1, 0.4f, 0}, blade, STEEL);
                edge(x, 0.03f, 0.8f);
                edge(y, 0.03f, 0.8f);
            });
        }
        // Великий палець у двох пластинах
        tube(new float[][]{{0.37f, -0.095f, -0.02f}, {0.42f, -0.135f, -0.015f}, {0.48f, -0.148f, -0.012f}, {0.55f, -0.13f, -0.01f}}, new float[]{0.034f, 0.042f, 0.036f, 0.018f}, 7, new int[]{skin.dark(), skin.lite(), skin.mid(), skin.dark()}, 0, 0.3f, STEEL);
        surge();
    }

    /** Кільце наруча: випукла пластина зі світною кромкою, пояском і заклепками; спереду загострена. */
    private void flare(float a0, float a1, float r0, float r1, float dip) {
        int n = 14;
        float[] at = {0, 0.35f, 0.72f, 0.84f, 0.9f, 1, 1.02f, 0.95f}, rad = {0.86f, 1.0f, 1.03f, 1.05f, 0.99f, 1.02f, 0.97f, 0.86f};
        int[] color = {BLACK, skin.dark(), skin.mid(), skin.lite(), skin.dark(), skin.edge(), skin.edge(), BLACK};
        float[][] last = null;
        for (int j = 0; j < at.length; j++) {
            float[][] ring = new float[n + 1][];
            for (int i = 0; i <= n; i++) {
                float w = i * TAU / n + PI / 2, tip = Math.max(0, sin(w)), a = a0 + (a1 - a0) * at[j] + dip * tip * tip * tip * at[j], rr = (r0 + (r1 - r0) * Math.min(1, at[j])) * rad[j];
                ring[i] = new float[]{a, cos(w) * rr * 1.06f, sin(w) * rr};
            }
            if (last != null) for (int i = 0; i < n; i++) {
                boolean rim = j == 5 || j == 6;
                float k = i % 2 == 0 ? 1 : 0.86f;
                out.face(last[i], last[i + 1], ring[i + 1], ring[i], shade(color[j - 1], k), shade(color[j - 1], k), shade(color[j], k), shade(color[j], k), rim ? 0.85f : 0, j == 2 || j == 3 ? 0.5f : 0, STEEL, null);
                if (j == 5) out.beam(ring[i], ring[i + 1], 0.034f, skin.glow(), 0.6f);
            }
            last = ring;
        }
        if (s.rich()) for (int k = -1; k <= 1; k += 2) { // заклепки
            float w = PI / 2 + k * 0.62f, rr = r1 * 1.04f, a = a0 + (a1 - a0) * 0.5f;
            crystal(new float[]{a, cos(w) * rr * 1.06f, sin(w) * rr}, new float[]{0, cos(w), sin(w)}, 0.013f, 0.012f, k + 2, 0.4f, 0.5f);
        }
    }

    @Override
    void fingertip(int finger, float[] at, float[] dir) {
        // Пластини на двох суглобах зі світним швом
        if (finger < 4) {
            float x = (finger - 1.5f) * 0.0425f;
            for (int j = 0; j < 2; j++) {
                float w = j == 0 ? 1.15f : 0.15f, y = cos(w) * 0.056f, z = sin(w) * 0.072f + 0.004f;
                crystal(new float[]{x, y, z}, new float[]{0, -sin(w), cos(w)}, 0.021f, 0.016f, finger + j, 0.8f, 0.12f);
                out.spot(new float[]{x, y, z}, 0.04f, skin.glow(), 0.4f);
            }
        }
    }

    @Override
    void cuff(float length) {
        for (int i = 0; i < 3; i++) {
            int j = i;
            // Наруч дивиться кромкою до кисті
            moved(Rig.mul(Rig.move(0.17f + 0.13f * i, 0, 0), new float[]{-1, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1}), () -> flare(0, 0.13f, 0.078f + 0.012f * j, 0.082f + 0.013f * j, 0.03f));
        }
    }
}
