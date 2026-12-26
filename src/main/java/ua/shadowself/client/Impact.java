package ua.shadowself.client;

/**
 * Сліди влучань. Форму мітки задає зброя (поріз, дрібні насічки, півмісяць, прокол, вм'ятина), а плоть - її покоління:
 * порожнеча димить, хижак рве краї й лишає патьоки, чорний вогонь тліє, а ікла застрягають у тілі. Двох однакових міток не буває.
 * <p>
 * Осі: x - уздовж тіла праворуч, y - угору, z - від тіла назовні, до того, хто вдарив.
 */
final class Impact {
    static final int CUT = 0, NICKS = 1, CRESCENT = 2, HOLE = 3, DENT = 4, CLAWS = 5;

    private final Forge.Out o;
    private final Forge.Skin skin;
    private final int stage, seed;
    private int dice;

    private Impact(Forge.Out o, int stage, int seed) {
        this.o = o;
        this.stage = stage % 3; // чужі тіні ранять, як порожнеча, лише іншим кольором
        this.skin = Forge.skin(stage);
        this.seed = seed;
    }

    /** weapon - порядковий номер зброї: кинджал, меч, рукавиці, спис, метальне копйо, лук, коса. */
    static int kind(int weapon, int seed) {
        return switch (weapon) {
            case 0 -> NICKS;
            case 2 -> (seed & 1) == 0 ? DENT : CLAWS;
            case 3, 4, 5 -> HOLE;
            case 6 -> CRESCENT;
            default -> CUT;
        };
    }

    /** Наступне випадкове число від -1 до 1, однакове щокадру. */
    private float wild() {
        float v = (float) Math.sin((seed * 7.13f + ++dice) * 12.9898f) * 43758.547f;
        return (v - (float) Math.floor(v)) * 2 - 1;
    }

    // ---- Мітка, що лишається на тілі ----

    /** t - скільки тіків мітці, left - скільки їй лишилось від 1 до 0, tilt - нахил удару в радіанах. */
    static void mark(Forge.Out o, int kind, int stage, int seed, float t, float left, float size, float tilt) {
        new Impact(o, stage, seed).mark(kind, t, left, size, tilt);
    }

    private void mark(int kind, float t, float left, float size, float tilt) {
        float open = Math.min(1, t / 2.2f), snap = open * (1 + 0.35f * (float) Math.exp(-t * 0.5f)), wide = 0.05f * size * snap * (0.25f + 0.75f * left);
        switch (kind) {
            case CUT -> {
                float len = 0.34f * size * open, bend = 0.09f * wild();
                gash(path(0, 0, tilt, len, bend, 11), wide, left, t);
                if (wild() > -0.2f) gash(path(0.05f * wild(), 0.075f * Math.signum(wild()), tilt + 0.16f * wild(), len * 0.5f, bend, 7), wide * 0.45f, left, t);
            }
            case NICKS -> {
                int n = 2 + (wild() > 0 ? 1 : 0);
                for (int i = 0; i < n; i++) gash(path(0.07f * wild(), 0.09f * (i - 1) + 0.03f * wild(), tilt + (i % 2 == 0 ? 0.5f : -0.75f) + 0.25f * wild(), 0.17f * size * open, 0.03f * wild(), 7), wide * 0.6f, left, t - i * 0.5f);
            }
            case CRESCENT -> {
                float[][] p = new float[15][];
                float turn = tilt + 0.3f * wild(), r = 0.3f * size;
                for (int i = 0; i < 15; i++) { // півмісяць: дуга, що вгризається гаком
                    float w = (i / 14f * 2 - 1) * 1.45f * open + 1.57f;
                    p[i] = spin((float) Math.cos(w) * r, ((float) Math.sin(w) - 0.62f) * r * 1.1f, turn);
                }
                gash(p, wide * 1.25f, left, t);
                float[] end = p[wild() > 0 ? 14 : 0];
                gash(path(end[0], end[1], turn + 1.1f, 0.08f * size * open, 0.02f, 5), wide * 0.6f, left, t);
            }
            case HOLE -> {
                hole(0.055f * size * snap * (0.3f + 0.7f * left), left);
                int n = 5 + Math.round(wild() + 1);
                float turn = wild() * 3;
                for (int i = 0; i < n; i++) {
                    float w = turn + i * Forge.TAU / n + 0.3f * wild(), len = (0.11f + 0.09f * wild()) * size * open;
                    crack(0.045f * size, w, len, wide * 0.42f, left, t);
                }
            }
            case DENT -> {
                int n = 7;
                float turn = wild() * 3, r0 = 0.09f * size * open, r1 = 0.2f * size * open;
                int round = 24;
                float[][] in = new float[round + 1][], out = new float[round + 1][];
                for (int i = 0; i <= round; i++) {
                    float w = i % round * Forge.TAU / round, a = r0 * waver(w, 0.11f), b = r1 * waver(w + 2, 0.1f);
                    in[i] = new float[]{(float) Math.cos(w) * a, (float) Math.sin(w) * a};
                    out[i] = new float[]{(float) Math.cos(w + 0.3f) * b, (float) Math.sin(w + 0.3f) * b};
                }
                gash(in, wide * 0.5f, left, t);
                gash(out, wide * 0.3f, left, t);
                hole(0.03f * size * snap * left, left);
                for (int i = 0; i < n; i++) crack(r0 * 0.4f, turn + i * Forge.TAU / n + 0.15f * wild(), r1 * (0.9f + 0.5f * wild()), wide * 0.35f, left, t);
            }
            default -> { // чотири борозни від пазурів
                for (int i = 0; i < 4; i++) gash(path((i - 1.5f) * 0.075f * size, 0.02f * wild(), tilt + 1.35f + 0.06f * wild(), (0.2f - 0.03f * Math.abs(i - 1.5f)) * size * open, 0.05f, 8), wide * 0.55f, left, t - i * 0.25f);
            }
        }
    }

    private static float[] spin(float x, float y, float a) {
        float c = (float) Math.cos(a), s = (float) Math.sin(a);
        return new float[]{x * c - y * s, x * s + y * c};
    }

    /** Лінія довжиною 2*len через точку, трохи вигнута; краї хижака рвані. */
    private float[][] path(float x, float y, float tilt, float len, float bend, int n) {
        float[][] p = new float[n][];
        for (int i = 0; i < n; i++) {
            float k = i / (n - 1f) * 2 - 1, jag = stage == 1 ? 0.013f * wild() : stage == 2 ? 0.009f * (float) Math.sin(i * 1.9f + seed) : 0;
            float[] v = spin(k * len, bend * (1 - k * k) + jag, tilt);
            p[i] = new float[]{x + v[0], y + v[1]};
        }
        return p;
    }

    /** Розкрита рана вздовж лінії: темне нутро, світний край, а далі - залежно від покоління. */
    private void gash(float[][] p, float wide, float left, float t) {
        if (t < 0 || wide < 0.0008f) return;
        int n = p.length;
        int core = stage == 2 ? 0x120604 : stage == 1 ? 0x24030A : Forge.BLACK, rim = skin.edge();
        float[][] up = new float[n][], low = new float[n][], u2 = new float[n][], l2 = new float[n][];
        for (int i = 0; i < n; i++) {
            float[] a = p[Math.max(0, i - 1)], b = p[Math.min(n - 1, i + 1)];
            float dx = b[0] - a[0], dy = b[1] - a[1], l = (float) Math.sqrt(dx * dx + dy * dy) + 1e-6f, k = i / (n - 1f) * 2 - 1;
            float w = wide * (float) Math.pow(Math.max(0, 1 - k * k), 0.6) + 0.0012f, wu = w * (stage == 1 ? 1 + 0.5f * wild() : 1), wl = w * (stage == 1 ? 1 + 0.5f * wild() : 1);
            float nx = -dy / l, ny = dx / l;
            up[i] = new float[]{p[i][0] + nx * wu, p[i][1] + ny * wu, 0.004f};
            low[i] = new float[]{p[i][0] - nx * wl, p[i][1] - ny * wl, 0.004f};
            u2[i] = new float[]{p[i][0] + nx * wu * 0.62f, p[i][1] + ny * wu * 0.62f, 0.009f};
            l2[i] = new float[]{p[i][0] - nx * wl * 0.62f, p[i][1] - ny * wl * 0.62f, 0.009f};
        }
        float beat = 0.75f + 0.25f * (float) Math.sin(t * 0.45f + seed);
        for (int i = 0; i < n - 1; i++) {
            o.face(up[i], up[i + 1], low[i + 1], low[i], rim, 1);
            o.face(u2[i], u2[i + 1], l2[i + 1], l2[i], core, 1);
            o.beam(up[i], up[i + 1], wide * 1.6f, skin.glow(), 0.55f * beat * left);
            o.beam(low[i], low[i + 1], wide * 1.6f, skin.glow(), 0.55f * beat * left);
        }
        bleed(p, wide, left, t);
    }

    private void bleed(float[][] p, float wide, float left, float t) {
        int n = p.length;
        if (stage == 0) for (int i = 0; i < 3; i++) { // порожнеча сочиться димом угору
            float f = (t * 0.035f + i * 0.33f + 0.1f * seed) % 1;
            float[] a = p[(i * 5 + seed) % n], v = {a[0] + 0.05f * (float) Math.sin(t * 0.1f + i), a[1] + f * 0.42f, 0.03f + 0.1f * f};
            o.smoke(v, v, 0.07f + 0.16f * f, 0, Forge.BLACK, 0.5f * (1 - f) * left, 0);
        }
        else if (stage == 1) for (int i = 0; i < 2 + (int) (wide * 30); i++) { // патьоки повзуть донизу
            float[] a = p[(i * 3 + 1 + seed) % n];
            float run = Math.min(1, t * (0.022f + 0.008f * (i % 3))) * (0.14f + 0.05f * (i % 4)), w = wide * 0.3f + 0.004f;
            float[] top = {a[0], a[1], 0.007f}, end = {a[0] + 0.006f * (float) Math.sin(i * 3), a[1] - run, 0.007f};
            o.face(new float[]{top[0] - w, top[1], 0.006f}, new float[]{top[0] + w, top[1], 0.006f}, new float[]{end[0] + w * 0.45f, end[1], 0.006f}, new float[]{end[0] - w * 0.45f, end[1], 0.006f}, 0x8E0E1E, 0.6f);
            o.spot(end, 0.05f, skin.edge(), 0.6f * left);
        }
        else if (stage == 2) for (int i = 0; i < 5; i++) { // рана тліє: язики й жарини здіймаються вгору
            float f = (t * 0.03f + i * 0.21f + 0.1f * seed) % 1, k = (float) Math.sin(f * Math.PI) * left;
            float[] a = p[(i * 5 + 1 + seed) % n], v = {a[0] + 0.03f * (float) Math.sin(t * 0.14f + i * 2), a[1] + 0.4f * f, 0.02f + 0.05f * f}, w = {a[0], a[1] + 0.12f * f, 0.012f};
            o.beam(w, v, 0.035f, skin.glow(), 0.55f * k);
            o.spot(v, 0.045f, skin.edge(), k);
            o.smoke(v, v, 0.06f + 0.12f * f, 0, Forge.BLACK, 0.45f * k, 0);
        }
        if (stage == 2 && n > 6) for (int i = 0; i < 3; i++) { // ікла застрягли; наприкінці випадають
            float[] a = p[1 + (i * 4 + seed) % (n - 2)];
            float out = Math.min(1, t / 1.6f), fall = Math.max(0, 0.35f - left) / 0.35f;
            spike(new float[]{a[0], a[1] - fall * fall * 0.6f, 0.01f + 0.12f * fall}, new float[]{0.7f * (float) Math.sin(i * 2.3f + seed), 0.6f * (float) Math.cos(i * 3.1f + seed), 1}, (0.1f + 0.05f * (i % 2)) * out, 0.016f + wide * 0.2f);
        }
    }

    private void crack(float from, float angle, float len, float wide, float left, float t) {
        float c = (float) Math.cos(angle), s = (float) Math.sin(angle);
        float[][] p = new float[5][];
        for (int i = 0; i < 5; i++) {
            float r = from + len * i / 4f, off = 0.016f * wild() * i / 2f;
            p[i] = new float[]{c * r - s * off, s * r + c * off};
        }
        int rim = skin.edge();
        for (int i = 0; i < 4; i++) {
            float w = wide * (1 - i / 4.2f), w1 = wide * (1 - (i + 1) / 4.2f);
            o.face(new float[]{p[i][0] - s * w, p[i][1] + c * w, 0.006f}, new float[]{p[i + 1][0] - s * w1, p[i + 1][1] + c * w1, 0.006f}, new float[]{p[i + 1][0] + s * w1, p[i + 1][1] - c * w1, 0.006f}, new float[]{p[i][0] + s * w, p[i][1] - c * w, 0.006f}, rim, 1);
            o.beam(new float[]{p[i][0], p[i][1], 0.006f}, new float[]{p[i + 1][0], p[i + 1][1], 0.006f}, 0.05f, skin.glow(), 0.6f * left);
        }
    }

    /** Глибока дірка: темне коло в світному обідку. */
    private void hole(float r, float left) {
        int n = 18;
        for (int i = 0; i < n; i++) {
            float w = i * Forge.TAU / n, w1 = (i + 1) * Forge.TAU / n, a = waver(w, 0.09f), b = waver(w1, 0.09f);
            float[] c0 = {(float) Math.cos(w) * r * a, (float) Math.sin(w) * r * a, 0.006f}, c1 = {(float) Math.cos(w1) * r * b, (float) Math.sin(w1) * r * b, 0.006f}, mid = {0, 0, 0.011f};
            o.face(c0, c1, mid, mid, skin.edge(), 1);
            o.face(new float[]{c0[0] * 0.74f, c0[1] * 0.74f, 0.013f}, new float[]{c1[0] * 0.74f, c1[1] * 0.74f, 0.013f}, new float[]{0, 0, 0.014f}, new float[]{0, 0, 0.014f}, Forge.BLACK, 1);
        }
        o.spot(new float[]{0, 0, 0.02f}, r * 5, skin.glow(), 0.6f * left);
    }

    private void spike(float[] at, float[] dir, float len, float wide) {
        float[] d = dir.clone();
        Forge.norm(d);
        float[] x = Forge.cross(d, Math.abs(d[1]) < 0.8f ? new float[]{0, 1, 0} : new float[]{1, 0, 0});
        Forge.norm(x);
        float[] y = Forge.cross(d, x), tip = {at[0] + d[0] * len, at[1] + d[1] * len, at[2] + d[2] * len};
        float[][] r = new float[4][];
        for (int i = 0; i < 4; i++) {
            float c = (float) Math.cos(i * 1.5708f + 0.4f) * wide, s = (float) Math.sin(i * 1.5708f + 0.4f) * wide * 0.7f;
            r[i] = new float[]{at[0] + d[0] * len * 0.25f + x[0] * c + y[0] * s, at[1] + d[1] * len * 0.25f + x[1] * c + y[1] * s, at[2] + d[2] * len * 0.25f + x[2] * c + y[2] * s};
        }
        for (int i = 0; i < 4; i++) {
            int c = i % 2 == 0 ? skin.lite() : skin.mid();
            o.face(r[i], r[(i + 1) % 4], tip, tip, c, c, skin.edge(), skin.edge(), 0.25f, 0, Forge.CRYSTAL, null);
            o.face(r[i], r[(i + 1) % 4], at, at, skin.dark(), 0.1f);
        }
        o.beam(at, tip, wide * 2.4f, skin.glow(), 0.6f);
    }

    // ---- Спалах у мить влучання ----

    /** k - від 0 до 1, big - розмах, tilt - нахил удару. */
    static void flash(Forge.Out o, int kind, int stage, int seed, float k, float big, float tilt) {
        new Impact(o, stage, seed).flash(kind, k, big, tilt);
    }

    private void flash(int kind, float k, float big, float tilt) {
        float open = 1 - (1 - k) * (1 - k) * (1 - k), fade = 1 - k * k, thin = (1 - k) * (1 - k);
        switch (kind) {
            case CUT -> streak(tilt, 1.4f * big, 0.085f * big, open, thin, 0.1f);
            case NICKS -> {
                for (int i = 0; i < 3; i++) streak(tilt + (i - 1) * 0.85f + 0.2f * wild(), (0.85f - 0.1f * i) * big, 0.05f, Math.min(1, open * 1.3f - i * 0.12f), thin, 0.06f * wild());
            }
            case CRESCENT -> {
                float[] last = null;
                for (int i = 0; i <= 18; i++) {
                    float s = i / 18f, w = tilt + (s - 0.5f) * 3.3f * open + 1.57f, r = (0.95f + 0.25f * open) * big;
                    float[] p = {(float) Math.cos(w) * r, ((float) Math.sin(w) - 0.55f) * r, 0.25f - 0.3f * s};
                    if (last != null) {
                        float thick = 0.16f * big * (float) Math.sin(s * Forge.PI) * thin;
                        o.smoke(last, p, thick * 3.4f, thick * 3.4f, Forge.BLACK, 0.9f * fade, 0.9f * fade);
                        o.beam(last, p, thick, skin.glow(), 1);
                        o.beam(last, p, thick * 0.3f, skin.core(), 1);
                    }
                    last = p;
                }
            }
            case HOLE -> { // прокол наскрізь: промінь виходить з іншого боку й розкривається зіркою
                float[] in = {0, 0, 0.7f * big * (1 - open)}, out = {0, 0, -1.7f * big * open};
                o.smoke(in, out, 0.1f * big * fade, 0.3f * big * fade, Forge.BLACK, 0.9f * fade, 0.6f * fade);
                o.beam(in, out, 0.09f * big * thin + 0.01f, skin.core(), 1);
                o.beam(in, out, 0.26f * big * thin, skin.glow(), 0.8f);
                int n = 7;
                float turn = 3 * wild();
                for (int i = 0; i < n; i++) {
                    float w = turn + i * Forge.TAU / n + 0.3f * wild(), r = (0.35f + 0.5f * Math.abs(wild())) * big * open;
                    o.beam(new float[]{(float) Math.cos(w) * r * 0.35f, (float) Math.sin(w) * r * 0.35f, 0.1f}, new float[]{(float) Math.cos(w) * r, (float) Math.sin(w) * r, 0.22f}, 0.05f * thin + 0.006f, skin.edge(), 1);
                }
                ring(0.5f * big * open, 0.06f * thin, 0.1f, 0.9f);
            }
            case DENT -> {
                ring(0.95f * big * open, 0.16f * thin, 0.1f, 1);
                ring(0.55f * big * open, 0.1f * thin, 0.3f, 0.8f);
                o.spot(new float[]{0, 0, 0.1f}, 1.3f * big * thin, skin.glow(), 1);
                for (int i = 0; i < 9; i++) {
                    float w = i * 0.698f + 0.3f * wild(), r0 = 0.3f * big * open, r1 = (0.7f + 0.5f * Math.abs(wild())) * big * open;
                    float[] a = {(float) Math.cos(w) * r0, (float) Math.sin(w) * r0, 0.12f}, b = {(float) Math.cos(w) * r1, (float) Math.sin(w) * r1, 0.02f};
                    o.smoke(a, b, 0.13f * big * fade, 0.02f, Forge.BLACK, 0.95f * fade, 0.5f * fade);
                }
            }
            default -> {
                for (int i = 0; i < 4; i++) {
                    float x = (i - 1.5f) * 0.2f * big, len = (0.62f - 0.1f * Math.abs(i - 1.5f)) * big, from = 1 - 2 * Math.min(1, k * 2.4f - i * 0.08f);
                    float[] a = {x + 0.22f * big, len, 0.16f}, b = {x - 0.22f * big, Math.max(-1, from) * len, 0.16f};
                    o.smoke(a, b, 0.04f * fade, 0.17f * big * fade, Forge.BLACK, 0.85f * fade, 0.95f * fade);
                    o.beam(a, b, 0.05f * thin + 0.006f, skin.edge(), 1);
                }
            }
        }
        splash(kind, k, big, tilt);
    }

    private void streak(float tilt, float len, float wide, float open, float thin, float bend) {
        if (open <= 0) return;
        float[] last = null;
        float w0 = 0;
        for (int i = 0; i <= 12; i++) {
            float s = i / 12f * 2 - 1;
            float[] v = spin(s * len * open, bend * (1 - s * s), tilt), p = {v[0], v[1], 0.3f - 0.26f * s * s};
            float w = wide * (1 - s * s) * (0.35f + 0.65f * thin);
            if (last != null) {
                o.smoke(last, p, w0 * 5, w * 5, Forge.BLACK, 0.95f * Math.min(1, thin * 3), 0.95f * Math.min(1, thin * 3));
                o.beam(last, p, w * 3.2f * thin + 0.004f, skin.glow(), 0.9f);
                o.beam(last, p, w * 0.9f * thin + 0.003f, skin.core(), 1);
            }
            last = p;
            w0 = w;
        }
    }

    /** Живий край кола: хвилі цілі, тож кінець завжди сходиться з початком. */
    private float waver(float w, float much) {
        return 1 + much * (float) Math.sin(3 * w + seed) + 0.6f * much * (float) Math.sin(5 * w - seed * 2.3f);
    }

    private void ring(float r, float wide, float z, float power) {
        // Коло одним рухом пензля: замкнене, гладке, десь товще, десь тонше
        float[] last = null;
        int n = 44;
        for (int i = 0; i <= n; i++) {
            float w = i % n * Forge.TAU / n, a = r * waver(w, 0.045f), t = wide * (0.72f + 0.38f * (float) Math.sin(w * 2 + seed * 1.7f));
            float[] p = {(float) Math.cos(w) * a, (float) Math.sin(w) * a, z};
            if (last != null) {
                o.smoke(last, p, t * 2.6f, t * 2.6f, Forge.BLACK, 0.7f * power, 0.7f * power);
                o.beam(last, p, t, skin.edge(), power);
            }
            last = p;
        }
    }

    /** Те, що вилітає з рани: краплі туші, криваві згустки або уламки кристала. */
    private void splash(int kind, float k, float big, float tilt) {
        int n = kind == HOLE ? 9 : 13;
        for (int i = 0; i < n; i++) {
            float a = wild(), b = wild(), c = wild(), go = (0.5f + 0.9f * Math.abs(a)) * big * (1 - (1 - k) * (1 - k));
            float[] d = kind == HOLE ? new float[]{0.4f * b, 0.4f * c, -1} : kind == DENT ? new float[]{b, c, 0.25f} : null;
            if (d == null) {
                float[] v = spin(a > 0 ? 1 : -0.5f, 0.45f * b, tilt);
                d = new float[]{v[0], v[1] + 0.2f, -0.35f + 0.3f * c};
            }
            Forge.norm(d);
            float drop = 0.9f * k * k;
            float[] p = {d[0] * go, d[1] * go - drop, d[2] * go}, tail = {d[0] * go * 0.72f, d[1] * go * 0.72f - drop * 0.7f, d[2] * go * 0.72f};
            float r = (0.035f + 0.05f * Math.abs(b)) * big * (1 - k * 0.7f);
            if (stage == 2) spike(tail, new float[]{d[0] + 0.5f * (float) Math.sin(k * 9 + i), d[1] + 0.5f * (float) Math.cos(k * 8 + i), d[2]}, r * 3.2f, r * 0.6f);
            else {
                o.smoke(p, p, r * 2, 0, stage == 1 ? 0x3A040C : Forge.BLACK, 0.95f * (1 - k * k), 0);
                o.smoke(p, tail, r * 1.4f, r * 0.2f, stage == 1 ? 0x3A040C : Forge.BLACK, 0.85f * (1 - k * k), 0);
                if (i % 3 == 0) o.spot(p, r * 2.2f, skin.edge(), 0.8f * (1 - k));
            }
        }
    }

    // ---- Завершальний удар серії ----

    /** Кожна зброя закінчує серію по-своєму. */
    static void finish(Forge.Out o, int weapon, int stage, int seed, float k) {
        new Impact(o, stage, seed).finish(weapon, k);
    }

    private void finish(int weapon, float k) {
        float open = 1 - (1 - k) * (1 - k) * (1 - k), thin = (1 - k) * (1 - k), fade = 1 - k * k;
        switch (weapon) {
            case 1 -> { // меч: косий хрест, що розтинає повітря
                streak(0.72f, 2.5f, 0.12f, Math.min(1, open * 1.4f), thin, 0.2f);
                streak(-0.72f, 2.5f, 0.12f, Math.max(0, Math.min(1, open * 1.5f - 0.35f)), thin, -0.2f);
                ring(1.7f * open, 0.07f * thin, 0, 0.8f);
            }
            case 0 -> { // кинджал: десяток тонких порізів один за одним
                for (int i = 0; i < 10; i++) {
                    float at = Forge.clamp(k * 3.2f - i * 0.2f, 0, 1);
                    float tilt = 3.1f * wild(), x = 0.6f * wild(), y = 0.75f * wild();
                    if (at <= 0) continue;
                    float[] v = spin(1, 0, tilt), a = {x - v[0] * 0.9f, y - v[1] * 0.9f, 0.3f}, b = {x - v[0] * 0.9f + v[0] * 1.8f * at, y - v[1] * 0.9f + v[1] * 1.8f * at, 0.3f};
                    o.smoke(a, b, 0.02f, 0.13f * fade, Forge.BLACK, 0.5f * fade, 0.95f * fade);
                    o.beam(a, b, 0.045f * fade, skin.edge(), 0.9f * fade);
                }
            }
            case 6 -> { // коса: велетенський півмісяць, що змикається
                for (int side = -1; side <= 1; side += 2) {
                    float[] last = null;
                    for (int i = 0; i <= 20; i++) {
                        float s = i / 20f, w = side * (2.5f - s * 2.3f * open) - 1.57f, r = 1.9f - 0.5f * open;
                        float[] p = {(float) Math.cos(w) * r, (float) Math.sin(w) * r, 0.2f};
                        if (last != null) {
                            float t = 0.3f * (float) Math.sin(s * Forge.PI) * fade;
                            o.smoke(last, p, t * 2.2f, t * 2.2f, Forge.BLACK, 0.95f * fade, 0.95f * fade);
                            o.beam(last, p, t * 0.6f * thin + 0.01f, skin.edge(), 1);
                        }
                        last = p;
                    }
                }
            }
            case 2 -> { // рукавиці: земля й повітря тріскають колами
                for (int i = 0; i < 3; i++) ring((0.8f + 0.75f * i) * open, 0.16f * thin, 0.35f - 0.25f * i, 1);
                for (int i = 0; i < 12; i++) {
                    float w = i * 0.5236f + 0.25f * wild(), r = (1.3f + 0.8f * Math.abs(wild())) * open;
                    float[] mid = {(float) Math.cos(w + 0.12f) * r * 0.6f, (float) Math.sin(w + 0.12f) * r * 0.6f, 0.1f}, end = {(float) Math.cos(w) * r, (float) Math.sin(w) * r, 0};
                    o.smoke(new float[]{0, 0, 0.2f}, mid, 0.05f, 0.2f * fade, Forge.BLACK, 0.6f * fade, 0.95f * fade);
                    o.smoke(mid, end, 0.2f * fade, 0.02f, Forge.BLACK, 0.95f * fade, 0.4f * fade);
                    o.beam(mid, end, 0.05f * thin + 0.005f, skin.edge(), 0.9f);
                }
            }
            default -> { // списи: свердло, що проходить крізь тіло
                float[] in = {0, 0, 1.2f * (1 - open) + 0.2f}, out = {0, 0, -3.2f * open};
                o.smoke(in, out, 0.18f * fade, 0.5f * fade, Forge.BLACK, 0.95f * fade, 0.5f * fade);
                o.beam(in, out, 0.16f * thin + 0.01f, skin.core(), 1);
                for (int j = 0; j < 3; j++) {
                    float[] last = null;
                    for (int i = 0; i <= 22; i++) {
                        float s = i / 22f, w = s * 13 + j * 2.094f - k * 7, r = (0.12f + 0.55f * s) * (0.4f + 0.6f * open);
                        float[] p = {(float) Math.cos(w) * r, (float) Math.sin(w) * r, in[2] + (out[2] - in[2]) * s};
                        if (last != null) {
                            o.smoke(last, p, 0.11f * fade, 0.11f * fade, Forge.BLACK, 0.9f * fade, 0.9f * fade);
                            o.beam(last, p, 0.035f * fade, skin.edge(), 0.8f);
                        }
                        last = p;
                    }
                }
            }
        }
        // Плоть покоління: порожнеча втягує світло, хижак клацає щелепами, уламки розлітаються голками
        if (stage == 0) for (int i = 0; i < 16; i++) {
            float w = i * 2.39996f, y = 1 - 2 * (i + 0.5f) / 16, r = (float) Math.sqrt(1 - y * y), far = 1.7f * (1 - open) + 0.12f;
            float[] a = {(float) Math.cos(w) * r * far, y * far, (float) Math.sin(w) * r * far}, b = {a[0] * 1.5f, a[1] * 1.5f, a[2] * 1.5f};
            o.smoke(a, b, 0.09f * fade, 0.01f, Forge.BLACK, 0.95f * fade, 0);
            if (i % 2 == 0) o.beam(a, b, 0.025f, skin.edge(), 0.8f * fade);
        }
        else if (stage == 1) for (int jaw = -1; jaw <= 1; jaw += 2) for (int i = 0; i < 9; i++) {
            float s = i / 8f * 2 - 1, shut = Math.min(1, k * 2.6f), y = jaw * (1.35f - 1.15f * shut * shut + 0.4f * Math.max(0, k - 0.5f)), len = (0.42f - 0.16f * Math.abs(s)) * fade;
            float[] base = {s * 1.15f, y * (1 - 0.25f * s * s), 0.45f - 0.7f * s * s}, tip = {base[0] * 0.92f, base[1] - jaw * len, base[2] + 0.05f};
            fang(base, tip, 0.075f * fade);
        }
        else for (int i = 0; i < 18; i++) {
            float w = i * 2.39996f, y = 1 - 2 * (i + 0.5f) / 18, r = (float) Math.sqrt(1 - y * y), far = 0.25f + 1.6f * open;
            float[] d = {(float) Math.cos(w) * r, y, (float) Math.sin(w) * r};
            spike(new float[]{d[0] * far, d[1] * far - 0.6f * k * k, d[2] * far}, d, 0.42f * fade, 0.05f * fade);
        }
    }

    private void fang(float[] base, float[] tip, float r) {
        for (int i = 0; i < 4; i++) {
            float w = i * 1.5708f, w1 = w + 1.5708f;
            o.face(new float[]{base[0] + (float) Math.cos(w) * r, base[1], base[2] + (float) Math.sin(w) * r}, new float[]{base[0] + (float) Math.cos(w1) * r, base[1], base[2] + (float) Math.sin(w1) * r}, tip, tip, Forge.shade(Forge.BONE, 0.7f), Forge.shade(Forge.BONE, 0.7f), Forge.BONE, Forge.BONE, 0.2f, 0, Forge.STEEL, null);
        }
        o.beam(base, tip, r * 1.6f, skin.glow(), 0.55f);
    }
}
