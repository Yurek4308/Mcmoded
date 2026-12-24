package ua.shadowself.client;

import ua.shadowself.ShadowWeapon;

/**
 * Кузня: форми зброї. Три покоління для кожного виду - чорне вістря, живий хижак і вільні уламки.
 * Чиста геометрія без жодної залежності від гри, тому форму можна роздивитися окремо від неї.
 * <p>
 * Осі: a - уздовж руків'я до вістря, b - упоперек, c - товщина. Рукавиця: a - від ліктя до кісточок, c - тильний бік кисті.
 */
final class Forge {
    /** Куди кувати: грань, світний пасок і світна пляма. */
    interface Out {
        /** lit: 0 - метал, що живе від світла довкола, 1 - світиться сам. */
        void face(float[] a, float[] b, float[] c, float[] d, int color, float lit);

        void beam(float[] a, float[] b, float wide, int color, float power);

        void spot(float[] at, float size, int color, float power);
    }

    /**
     * Стан зброї цієї миті.
     * grow - наскільки витекла в руку, spread - наскільки розлетілися уламки, pull - натяг лука, charge - накопичений удар,
     * gazeA і gazeB - куди дивиться око, lids - наскільки стулені повіки, rank - ранг пробудження.
     */
    record State(float time, float grow, float spread, float pull, float charge, float gazeA, float gazeB, float lids, int rank) {
        static State still(float time) {
            return new State(time, 1, 0, 0, 0, 0, 0, 0, 0);
        }
    }

    /** Кольори покоління: темна грань, світліша, ріжучий край, серцевина, сяйво. */
    record Skin(int dark, int mid, int edge, int core, int glow) {
    }

    static final Skin[] SKINS = {
            new Skin(0x120A24, 0x2C1A54, 0xB58AFF, 0xF1E6FF, 0x8E4DFF),
            new Skin(0x1D0C1C, 0x4A2140, 0xFF7480, 0xFF5A62, 0xFF2F48),
            new Skin(0x140F2C, 0x3D2E74, 0xA9DEFF, 0xF0FAFF, 0x4FA8FF),
            new Skin(0x071A1A, 0x12403C, 0x8CFFE0, 0xE8FFF8, 0x1FE0A8)}; // зброя чужих тіней із розлому
    private static final int BLACK = 0x05020A, BONE = 0xC9A6A8;

    private final Out out;
    private final State s;
    private final Skin skin;
    private final int stage;
    /** Від цієї точки руків'я лезо виростає, коли зброя тече в руку. */
    private float root = -0.2f;

    private Forge(Out out, int stage, State s) {
        this.out = out;
        this.stage = Math.max(0, Math.min(3, stage)) % 3; // у чужих тіней форма першого покоління, лише сяйво інше
        this.s = s;
        this.skin = skin(stage);
    }

    static void weapon(Out out, ShadowWeapon w, int stage, State s) {
        Forge f = new Forge(out, stage, s);
        switch (w) {
            case SWORD -> f.sword();
            case DAGGER -> f.dagger();
            case SPEAR -> f.spear();
            case JAVELIN -> f.javelin();
            case SCYTHE -> f.scythe();
            case BOW -> f.bow();
            case GAUNTLETS -> f.gauntlet(true);
        }
        f.awake(w);
    }

    /** arm - малювати й темну руку під пластинами. */
    static void gauntlet(Out out, int stage, State s, boolean arm) {
        Forge f = new Forge(out, stage, s);
        f.gauntlet(arm);
        f.awake(ShadowWeapon.GAUNTLETS);
    }

    /** Пробуджена зброя: іскри рангу кружляють довкола, а на найвищому її огортає сяйво. */
    private void awake(ShadowWeapon w) {
        if (s.rank <= 0) return;
        float from = w == ShadowWeapon.GAUNTLETS ? 0.1f : w == ShadowWeapon.BOW ? -0.5f : w == ShadowWeapon.SCYTHE || w == ShadowWeapon.SPEAR || w == ShadowWeapon.JAVELIN ? -0.2f : -0.15f;
        float to = w == ShadowWeapon.GAUNTLETS ? 0.5f : w == ShadowWeapon.DAGGER ? 0.45f : w == ShadowWeapon.BOW ? 0.5f : 0.8f, far = w == ShadowWeapon.GAUNTLETS ? 0.24f : 0.13f, off = w == ShadowWeapon.BOW ? -0.2f : 0;
        for (int i = 0; i < s.rank; i++) {
            float[] last = null;
            for (int k = 0; k < 7; k++) { // кожна іскра тягне короткий хвіст
                float t = s.time * 0.045f + i * 2 * PI / s.rank - k * 0.16f, a = from + (to - from) * (0.5f + 0.5f * sin(t * 0.37f + i));
                float[] at = {a, off + cos(t) * far, sin(t) * far};
                if (last != null) out.beam(last, at, 0.03f * (1 - k / 7f), skin.edge, 0.9f * (1 - k / 7f) * s.grow);
                else out.spot(at, 0.09f, skin.edge, s.grow);
                last = at;
            }
        }
        if (s.rank >= 3 && w != ShadowWeapon.SCYTHE && w != ShadowWeapon.BOW) out.beam(new float[]{from, 0, 0}, new float[]{to, 0, 0}, 0.42f, skin.glow, (0.2f + 0.05f * sin(s.time * 0.1f)) * s.grow);
    }

    /** Лише око, для меню й плями на долоні. */
    static Skin skin(int stage) {
        return SKINS[Math.max(0, Math.min(3, stage))];
    }

    // ---- Меч ----

    private void sword() {
        switch (stage) {
            case 0 -> {
                straight(-0.2f, 0.84f, 0.072f, 0.02f, 0.013f);
                for (int i = 0; i < 3; i++) { // насічки світла обабіч серцевини
                    float a = 0.02f + i * 0.15f;
                    for (int k = -1; k <= 1; k += 2) glint(p(a, 0.012f * k), p(a + 0.03f, 0.036f * k), 0.0045f, 0.021f);
                }
                for (int k = -1; k <= 1; k += 2) wing(k, new float[][]{{-0.17f, 0}, {-0.185f, 0.045f}, {-0.15f, 0.12f}, {-0.06f, 0.225f}}, new float[][]{{-0.26f, 0}, {-0.245f, 0.06f}, {-0.2f, 0.14f}, {-0.06f, 0.225f}}, 0.028f);
                grip(-0.52f, -0.24f, 0.024f);
                gem(-0.215f, 0, 0.034f, 0.02f, 0.034f);
                gem(-0.55f, 0, 0.042f, 0.026f, 0.026f);
            }
            case 1 -> {
                fang(-0.2f, 0.86f, 0.085f, 0.022f, 0.1f, 9);
                for (int k = -1; k <= 1; k += 2) {
                    claw(new float[][]{{-0.2f, 0.03f * k, 0}, {-0.21f, 0.11f * k, 0}, {-0.15f, 0.18f * k, 0}, {-0.04f, 0.17f * k, 0}}, 0.034f);
                    claw(new float[][]{{-0.235f, 0.03f * k, 0}, {-0.28f, 0.1f * k, 0}, {-0.26f, 0.16f * k, 0}, {-0.18f, 0.2f * k, 0}}, 0.026f);
                }
                socket(-0.21f, 0, 0.075f, 0.03f);
                eye(-0.21f, 0, 0.06f, 0.034f);
                sinew(-0.55f, -0.27f, 0.024f);
            }
            default -> {
                chain(-0.17f, 0.86f, 5, 0.078f, 0.024f);
                for (int k = -1; k <= 1; k += 2) shard(new float[][]{{-0.2f, 0.045f * k}, {-0.165f, 0.12f * k}, {-0.2f, 0.215f * k}, {-0.235f, 0.12f * k}}, 0.024f, 11 + k, 0.5f);
                shard(new float[][]{{-0.155f, 0}, {-0.2f, 0.034f}, {-0.245f, 0}, {-0.2f, -0.034f}}, 0.032f, 3, 0);
                grip(-0.5f, -0.25f, 0.022f);
                shard(new float[][]{{-0.52f, 0}, {-0.555f, 0.026f}, {-0.61f, 0}, {-0.555f, -0.026f}}, 0.024f, 5, 0.3f);
                dust(-0.1f, 0.8f, 0.13f, 7);
            }
        }
    }

    // ---- Кинджал ----

    private void dagger() {
        root = -0.14f;
        switch (stage) {
            case 0 -> {
                straight(-0.14f, 0.5f, 0.062f, 0.018f, 0.01f);
                for (int k = -1; k <= 1; k += 2) wing(k, new float[][]{{-0.115f, 0}, {-0.12f, 0.05f}, {-0.1f, 0.14f}}, new float[][]{{-0.185f, 0}, {-0.17f, 0.06f}, {-0.1f, 0.14f}}, 0.024f);
                grip(-0.4f, -0.17f, 0.023f);
                gem(-0.15f, 0, 0.026f, 0.017f, 0.028f);
                ring(-0.385f, 0.036f, 0.009f);
            }
            case 1 -> { // кіготь: круто вигнутий, з оком у корені
                fang(-0.14f, 0.52f, 0.08f, 0.02f, 0.17f, 5);
                claw(new float[][]{{-0.15f, -0.02f, 0}, {-0.17f, -0.08f, 0}, {-0.13f, -0.13f, 0}, {-0.05f, -0.13f, 0}}, 0.026f);
                claw(new float[][]{{-0.15f, 0.02f, 0}, {-0.18f, 0.07f, 0}, {-0.15f, 0.12f, 0}, {-0.08f, 0.15f, 0}}, 0.022f);
                socket(-0.145f, 0, 0.056f, 0.025f);
                eye(-0.145f, 0, 0.045f, 0.028f);
                sinew(-0.42f, -0.19f, 0.023f);
            }
            default -> {
                chain(-0.12f, 0.52f, 3, 0.064f, 0.02f);
                for (int k = -1; k <= 1; k += 2) shard(new float[][]{{-0.145f, 0.035f * k}, {-0.12f, 0.08f * k}, {-0.14f, 0.14f * k}, {-0.17f, 0.08f * k}}, 0.02f, 7 + k, 0.5f);
                grip(-0.4f, -0.18f, 0.021f);
                shard(new float[][]{{-0.42f, 0}, {-0.45f, 0.022f}, {-0.49f, 0}, {-0.45f, -0.022f}}, 0.02f, 4, 0.3f);
                dust(-0.05f, 0.5f, 0.1f, 5);
            }
        }
    }

    // ---- Спис і метальне копйо ----

    private void spear() {
        root = 0.2f;
        switch (stage) {
            case 0 -> {
                pole(-0.72f, 0.28f, 0.018f, 5);
                straight(0.28f, 0.82f, 0.074f, 0.022f, 0.012f);
                for (int k = -1; k <= 1; k += 2) wing(k, new float[][]{{0.32f, 0.015f}, {0.36f, 0.07f}, {0.47f, 0.135f}}, new float[][]{{0.24f, 0.012f}, {0.29f, 0.08f}, {0.47f, 0.135f}}, 0.02f);
                gem(0.27f, 0, 0.036f, 0.024f, 0.032f);
                gem(-0.74f, 0, 0.05f, 0.02f, 0.02f);
            }
            case 1 -> {
                spine(-0.72f, 0.26f, 0.02f, 9);
                fang(0.3f, 0.84f, 0.066f, 0.022f, 0.02f, 6);
                for (int k = -1; k <= 1; k += 2) claw(new float[][]{{0.27f, 0.03f * k, 0}, {0.3f, 0.12f * k, 0}, {0.4f, 0.16f * k, 0}, {0.54f, 0.11f * k, 0}}, 0.032f);
                socket(0.27f, 0, 0.064f, 0.03f);
                eye(0.27f, 0, 0.05f, 0.033f);
            }
            default -> {
                broken(-0.72f, 0.24f, 0.017f, 4);
                shard(new float[][]{{0.36f, 0}, {0.44f, 0.072f}, {0.86f, 0}, {0.44f, -0.072f}}, 0.028f, 1, 0.35f);
                for (int k = -1; k <= 1; k += 2) {
                    shard(new float[][]{{0.31f, 0.04f * k}, {0.36f, 0.11f * k}, {0.52f, 0.12f * k}, {0.39f, 0.065f * k}}, 0.02f, 8 + k, 1);
                    shard(new float[][]{{0.2f, 0.03f * k}, {0.23f, 0.08f * k}, {0.33f, 0.09f * k}, {0.27f, 0.04f * k}}, 0.016f, 14 + k, 0.8f);
                }
                link(0.2f, 0.5f);
                dust(0.1f, 0.75f, 0.13f, 6);
            }
        }
    }

    private void javelin() {
        root = 0.2f;
        switch (stage) {
            case 0 -> {
                pole(-0.68f, 0.36f, 0.013f, 3);
                straight(0.36f, 0.78f, 0.042f, 0.018f, 0.008f);
                for (int k = -1; k <= 1; k += 2) { // зазубрина й оперення
                    wing(k, new float[][]{{0.42f, 0.01f}, {0.37f, 0.05f}, {0.29f, 0.085f}}, new float[][]{{0.35f, 0.008f}, {0.33f, 0.045f}, {0.29f, 0.085f}}, 0.014f);
                    wing(k, new float[][]{{-0.46f, 0.01f}, {-0.52f, 0.05f}, {-0.66f, 0.075f}}, new float[][]{{-0.56f, 0.008f}, {-0.59f, 0.045f}, {-0.66f, 0.075f}}, 0.01f);
                }
                gem(0.35f, 0, 0.026f, 0.015f, 0.02f);
            }
            case 1 -> { // жало з хребцями
                spine(-0.68f, 0.32f, 0.015f, 11);
                fang(0.35f, 0.8f, 0.046f, 0.018f, 0.03f, 5);
                for (int k = -1; k <= 1; k += 2) claw(new float[][]{{0.36f, 0.015f * k, 0}, {0.32f, 0.07f * k, 0}, {0.24f, 0.1f * k, 0}, {0.14f, 0.09f * k, 0}}, 0.02f);
                socket(0.33f, 0, 0.044f, 0.022f);
                eye(0.33f, 0, 0.034f, 0.025f);
            }
            default -> {
                broken(-0.68f, 0.3f, 0.013f, 5);
                shard(new float[][]{{0.4f, 0}, {0.47f, 0.044f}, {0.82f, 0}, {0.47f, -0.044f}}, 0.022f, 2, 0.3f);
                for (int k = -1; k <= 1; k += 2) shard(new float[][]{{0.4f, 0.03f * k}, {0.34f, 0.07f * k}, {0.24f, 0.08f * k}, {0.33f, 0.035f * k}}, 0.014f, 6 + k, 1);
                link(0.25f, 0.5f);
                dust(-0.2f, 0.7f, 0.09f, 5);
            }
        }
    }

    // ---- Коса ----

    /** Точка вигину коси: t від держака до кінчика; повертає {a, b, нормаль a, нормаль b} назовні. */
    private static float[] sickle(float t) {
        float u = 1 - t, x = u * u * u * 0.84f + 3 * u * u * t * 0.60f + 3 * u * t * t * 0.16f - t * t * t * 0.06f, y = u * u * u * 0.80f + 3 * u * u * t * 1.12f + 3 * u * t * t * 1.05f + t * t * t * 0.46f;
        float dx = 3 * u * u * (0.60f - 0.84f) + 6 * u * t * (0.16f - 0.60f) + 3 * t * t * (-0.06f - 0.16f), dy = 3 * u * u * (1.12f - 0.80f) + 6 * u * t * (1.05f - 1.12f) + 3 * t * t * (0.46f - 1.05f);
        float l = (float) Math.sqrt(dx * dx + dy * dy), nx = dy / l, ny = -dx / l, d = 0.70710678f;
        return new float[]{d * (x + y - 1), d * (x - y), d * (nx + ny), d * (nx - ny)};
    }

    private void scythe() {
        root = 0.3f;
        int n = 15;
        float[][] back = new float[n][], front = new float[n][];
        float[] thick = new float[n];
        for (int i = 0; i < n; i++) {
            float t = i / (n - 1f), w = (stage == 1 ? 0.125f : 0.115f) * (float) Math.pow(1 - Math.pow(t, 2.4), 0.8) * Math.min(1, 0.55f + t * 3);
            float[] q = sickle(t);
            float tooth = stage == 1 && i > 1 && i < n - 1 ? (i % 2 == 0 ? 0.035f : -0.018f) * (1 - 0.5f * t) : 0;
            back[i] = new float[]{q[0] + q[2] * w * 0.42f, q[1] + q[3] * w * 0.42f};
            front[i] = new float[]{q[0] - q[2] * (w * 0.72f + tooth), q[1] - q[3] * (w * 0.72f + tooth)};
            thick[i] = 0.024f * (1 - 0.75f * t);
        }
        switch (stage) {
            case 0 -> {
                pole(-0.74f, 0.4f, 0.019f, 6);
                blade(back, front, thick, false, true, 0);
                float[] h = sickle(0);
                // Протилежний шип і вузол кріплення
                wing(1, new float[][]{{h[0] + 0.07f, h[1] + 0.02f}, {h[0] + 0.1f, h[1] + 0.09f}, {h[0] + 0.17f, h[1] + 0.17f}}, new float[][]{{h[0] - 0.05f, h[1] + 0.02f}, {h[0] + 0.02f, h[1] + 0.08f}, {h[0] + 0.17f, h[1] + 0.17f}}, 0.022f);
                gem(h[0] + 0.01f, h[1], 0.075f, 0.042f, 0.036f);
                gem(-0.76f, 0, 0.05f, 0.02f, 0.02f);
            }
            case 1 -> {
                spine(-0.74f, 0.4f, 0.021f, 8);
                blade(back, front, thick, false, true, 0);
                vein(back, front, 0.42f, 0.024f);
                for (int i = 2; i < n - 3; i += 3) claw(new float[][]{{back[i][0], back[i][1], 0}, {back[i][0] + sickle(i / (n - 1f))[2] * 0.04f, back[i][1] + sickle(i / (n - 1f))[3] * 0.04f, 0}, {back[i - 1][0] + sickle(i / (n - 1f))[2] * 0.085f, back[i - 1][1] + sickle(i / (n - 1f))[3] * 0.085f, 0}}, 0.017f);
                float[] h = sickle(0);
                socket(h[0], h[1], 0.09f, 0.036f);
                eye(h[0], h[1], 0.07f, 0.039f);
            }
            default -> {
                broken(-0.74f, 0.34f, 0.018f, 5);
                float[] h = sickle(0);
                shard(new float[][]{{h[0] + 0.09f, h[1]}, {h[0], h[1] + 0.05f}, {h[0] - 0.08f, h[1]}, {h[0], h[1] - 0.05f}}, 0.036f, 2, 0.2f);
                int[] cut = {0, 3, 6, 9, 12, 14};
                for (int k = 0; k < 5; k++) {
                    int i = cut[k], j = cut[k + 1], m = (i + j) / 2;
                    float gap = 0.12f;
                    float[][] o = k == 4 ? new float[][]{mix(back[i], back[j], gap), back[m], back[j], front[m], mix(front[i], front[j], gap)}
                            : new float[][]{mix(back[i], back[j], gap), back[m], mix(back[j], back[i], gap * 0.4f), mix(front[j], front[i], gap), front[m], mix(front[i], front[j], gap * 0.4f)};
                    shard(o, 0.026f - k * 0.003f, 20 + k * 3, 0.35f + k * 0.28f);
                }
                for (int i = 0; i < 12; i++) out.beam(q(mix(back[i], front[i], 0.5f), 0), q(mix(back[i + 1], front[i + 1], 0.5f), 0), 0.05f, skin.glow, 0.75f);
                dust(0.35f, 0.75f, 0.42f, 7);
            }
        }
    }

    // ---- Лук ----

    private float[] bowAt(float along, float away) {
        return new float[]{along, 0.085f - away};
    }

    private void bow() {
        root = 0;
        float pull = s.pull;
        int n = 9;
        for (int k = -1; k <= 1; k += 2) {
            float[][] back = new float[n][], belly = new float[n][];
            float[] thick = new float[n];
            for (int i = 0; i < n; i++) {
                float t = i / (n - 1f), along = k * (0.07f + 0.6f * t) * (1 - 0.07f * pull * t), arc = 0.36f * (1 - t * t) + 0.13f * (float) Math.pow(t, 6) - 0.09f * pull * t * t;
                float w = stage == 1 ? 0.05f * (1 - 0.75f * t) + (i % 2 == 0 ? 0.012f : 0) : 0.052f * (1 - 0.82f * t) + (i == 3 ? 0.014f : 0);
                back[i] = bowAt(along, arc + w);
                belly[i] = bowAt(along, arc - w);
                thick[i] = 0.026f * (1 - 0.6f * t);
            }
            if (stage < 2) {
                blade(back, belly, thick, true, false, stage == 0 ? 0.1f : 0);
                if (stage == 1) {
                    vein(back, belly, 0.5f, 0.027f);
                    for (int i = 2; i < 8; i += 2) claw(new float[][]{{back[i][0], back[i][1], 0}, {back[i][0] + 0.03f * k, back[i][1] - 0.03f, 0}, {back[i][0] + 0.09f * k, back[i][1] - 0.045f, 0}}, 0.014f);
                }
            } else {
                int[] cut = {0, 2, 4, 6, 8};
                for (int j = 0; j < 4; j++) {
                    int a = cut[j], b = cut[j + 1], m = a + 1;
                    shard(new float[][]{mix(back[a], back[b], 0.1f), back[m], mix(back[b], back[a], 0.1f), mix(belly[b], belly[a], 0.1f), belly[m], mix(belly[a], belly[b], 0.1f)}, 0.026f - j * 0.004f, 30 + j * 2 + k, 0.2f + 0.3f * j + 0.5f * pull);
                }
                for (int i = 0; i < n - 1; i++) out.beam(q(mix(back[i], belly[i], 0.5f), 0), q(mix(back[i + 1], belly[i + 1], 0.5f), 0), 0.045f, skin.glow, 0.7f);
            }
        }
        float[] mid = bowAt(0, 0.36f);
        switch (stage) {
            case 0 -> {
                prism(new float[]{-0.1f, mid[1], 0}, new float[]{0.1f, mid[1], 0}, 0.026f, 0.026f, 6, skin.dark, 0);
                gem(0, mid[1] - 0.045f, 0.05f, 0.026f, 0.026f);
            }
            case 1 -> {
                socket(0, mid[1], 0.075f, 0.03f);
                eye(0, mid[1], 0.055f, 0.033f);
            }
            default -> shard(new float[][]{{0.09f, mid[1]}, {0, mid[1] - 0.05f}, {-0.09f, mid[1]}, {0, mid[1] + 0.035f}}, 0.03f, 2, 0.2f);
        }
        if (s.grow < 0.85f) return;
        // Тятива й стріла
        float tie = 0.66f * (1 - 0.07f * pull), far = 0.125f - 0.06f * pull;
        float[] up = q(bowAt(tie, far), 0), down = q(bowAt(-tie, far), 0), nock = q(bowAt(0, 0.115f - 0.5f * pull), 0);
        for (float[] end : new float[][]{up, down}) {
            prism(end, nock, 0.0035f, 0.0045f, 4, skin.edge, 1);
            out.beam(end, nock, 0.03f, skin.glow, 0.6f + 0.6f * pull);
        }
        if (pull > 0.04f) {
            float[] tip = q(bowAt(0, 0.62f - 0.1f * pull), 0), neck = lerp(nock, tip, 0.76f);
            prism(nock, neck, 0.009f, 0.009f, 5, skin.mid, 0.2f);
            for (int k = 0; k < 4; k++) {
                float w = k * PI / 2 + s.time * 0.1f, x = cos(w) * 0.034f, y = sin(w) * 0.034f, w1 = w + PI / 2, x1 = cos(w1) * 0.034f, y1 = sin(w1) * 0.034f;
                float[] a = {neck[0] + x, neck[1], neck[2] + y}, b = {neck[0] + x1, neck[1], neck[2] + y1};
                out.face(a, b, tip, tip, skin.edge, 0.9f);
                out.face(a, b, neck, neck, skin.mid, 0.3f);
            }
            out.beam(nock, tip, 0.05f + 0.09f * s.charge, skin.glow, 0.7f * pull + 1.2f * s.charge);
            out.spot(tip, 0.12f + 0.3f * s.charge, skin.glow, 0.6f * pull + s.charge);
        }
    }

    // ---- Рукавиця ----

    /** Ліктьова частина на a = 0, кісточки на a = 0.5; тильний бік дивиться в +c. */
    private void gauntlet(boolean arm) {
        float g = s.grow, hot = s.charge, shake = hot * 0.006f * sin(s.time * 3.1f);
        root = 0;
        if (arm) prism(new float[]{-0.9f, 0, 0}, new float[]{0.36f, 0, 0}, 0.1f, 0.078f, 8, BLACK, 0);
        switch (stage) {
            case 0 -> {
                for (int i = 0; i < 3; i++) { // пластини одна поверх одної
                    float a = 0.0f + i * 0.115f, r = 0.142f - i * 0.013f;
                    flare(a, a + 0.15f, r * 0.8f, r + shake, 0.05f);
                }
                block(0.34f, 0.5f, 0.118f, 0.098f, 0.08f, 0.074f);
                gemTop(0.42f, 0, 0.05f, 0.032f, 0.083f);
                for (int i = 0; i < 4; i++) {
                    float b = (i - 1.5f) * 0.056f, len = (0.25f + 0.1f * hot) * (1 - 0.13f * Math.abs(i - 1.5f)) * g;
                    block(0.5f, 0.555f, 0.026f, 0.026f, 0.05f, 0.045f, b, 0.012f);
                    spike(new float[]{0.54f, b, 0.03f}, new float[]{0.54f + len, b * 1.25f, 0.045f}, 0.017f, 0.008f);
                }
                plateThumb();
            }
            case 1 -> {
                tube(new float[][]{{0, 0, 0}, {0.1f, 0, 0.004f}, {0.22f, 0, 0}, {0.34f, 0, 0}}, new float[]{0.118f, 0.13f, 0.115f, 0.1f}, 9, skin.dark, 0);
                tube(new float[][]{{0.3f, 0, 0}, {0.36f, 0, 0.004f}, {0.43f, 0, 0.004f}, {0.5f, 0, 0}, {0.53f, 0, 0}}, new float[]{0.09f, 0.128f, 0.134f, 0.112f, 0.06f}, 10, skin.mid, 0);
                for (int k = -1; k <= 1; k += 2) for (int i = 0; i < 3; i++) claw(new float[][]{{0.05f + i * 0.1f, 0.1f * k, 0.02f}, {0.04f + i * 0.1f, 0.17f * k, 0.03f}, {0.09f + i * 0.1f, 0.215f * k, 0.035f}, {0.17f + i * 0.1f, 0.22f * k, 0.03f}}, 0.024f);
                for (int i = -1; i <= 1; i++) out.beam(new float[]{0.02f, 0.035f * i, 0.128f}, new float[]{0.3f, 0.028f * i, 0.112f}, 0.018f, skin.edge, 0.9f);
                eyeTop(0.42f, 0, 0.07f, 0.13f);
                for (int i = 0; i < 4; i++) {
                    float b = (i - 1.5f) * 0.064f, reach = g * (1 + 0.35f * hot);
                    tube(new float[][]{{0.49f, b, 0.01f}, {0.545f, b * 1.05f, 0.026f}, {0.585f, b * 1.1f, 0.018f}}, new float[]{0.036f, 0.037f, 0.022f}, 6, skin.dark, 0);
                    claw(new float[][]{{0.57f, b * 1.1f, 0.02f}, {0.64f * reach, b * 1.2f, 0.035f}, {0.71f * reach, b * 1.3f, 0.02f}, {0.77f * reach, b * 1.35f, -0.03f}}, 0.024f);
                }
                claw(new float[][]{{0.4f, -0.11f, -0.02f}, {0.48f, -0.165f, -0.02f}, {0.57f, -0.16f, -0.04f}, {0.64f, -0.12f, -0.07f}}, 0.034f);
            }
            default -> {
                tube(new float[][]{{0.2f, 0, 0}, {0.36f, 0, 0}, {0.45f, 0, 0}, {0.52f, 0, 0}}, new float[]{0.07f, 0.085f, 0.084f, 0.05f}, 8, BLACK, 0);
                float open = 0.35f + 0.9f * hot + s.spread;
                for (int i = 0; i < 2; i++) for (int k = 0; k < 5; k++) { // кільця пластин довкола передпліччя
                    float w = k * PI * 2 / 5 + PI / 2 + 0.2f * i, r = 0.125f + 0.03f * open;
                    around(0.03f + i * 0.17f, 0.17f + i * 0.17f, w, r, 0.062f, 40 + i * 5 + k, open);
                }
                around(0.36f, 0.52f, PI / 2, 0.1f + 0.012f * open, 0.075f, 60, open * 0.4f);
                for (int i = 0; i < 4; i++) {
                    float b = (i - 1.5f) * 0.055f, away = 0.03f + 0.05f * open;
                    tube(new float[][]{{0.5f, b, 0}, {0.56f, b * 1.1f, 0.008f}}, new float[]{0.024f, 0.018f}, 5, BLACK, 0);
                    spike(new float[]{0.56f + away, b * 1.25f, 0.012f}, new float[]{0.56f + away + 0.2f * g, b * 1.6f, 0.02f}, 0.02f, 0.011f);
                    out.beam(new float[]{0.52f, b, 0.005f}, new float[]{0.6f + away, b * 1.3f, 0.012f}, 0.02f, skin.glow, 0.8f);
                }
                out.beam(new float[]{0, 0, 0}, new float[]{0.5f, 0, 0}, 0.24f, skin.glow, 0.35f + 0.6f * hot);
            }
        }
        if (hot > 0.02f) {
            out.spot(new float[]{0.5f, 0, 0.02f}, 0.35f + 0.5f * hot, skin.glow, hot * (0.9f + 0.25f * sin(s.time * 1.7f)));
            for (int i = 0; i < 8; i++) { // краплі стягуються до кулака
                float t = 1 - (s.time * 0.05f + i * 0.125f) % 1, w = i * 2.4f + s.time * 0.05f, r = 0.1f + 0.45f * t;
                out.spot(new float[]{0.45f + 0.25f * t * sin(i * 3f), cos(w) * r, sin(w) * r}, 0.05f * (1.2f - t), skin.edge, hot);
            }
        }
    }

    private void plateThumb() {
        float[][] o = {{0.38f, -0.1f}, {0.46f, -0.16f}, {0.55f, -0.15f}, {0.52f, -0.1f}};
        facets(o, 0.03f, skin.dark, skin.mid, -0.01f);
    }

    // ---- Збірні частини ----

    /** Пряме лезо зі світною серцевиною. */
    private void straight(float from, float to, float wide, float thick, float core) {
        float len = to - from;
        float[] at = {0, 0.06f, 0.2f, 0.45f, 0.68f, 0.82f, 0.92f, 1}, w = {0.86f, 1, 0.94f, 0.86f, 0.8f, 0.68f, 0.38f, 0};
        float[][] l = new float[at.length][], r = new float[at.length][];
        float[] th = new float[at.length];
        for (int i = 0; i < at.length; i++) {
            l[i] = p(from + len * at[i], -wide * w[i]);
            r[i] = p(from + len * at[i], wide * w[i]);
            th[i] = thick * (w[i] * 0.8f + 0.1f) * (i == at.length - 1 ? 0 : 1);
        }
        blade(l, r, th, true, true, 0);
        // Серцевина: довга щілина, крізь яку видно світло
        float a0 = from + len * 0.08f, a1 = from + len * 0.2f, a2 = from + len * 0.9f, beat = 0.85f + 0.15f * sin(s.time * 0.12f);
        for (int z = -1; z <= 1; z += 2) {
            float c = z * (thick + 0.002f);
            out.face(q(p(a0, 0), c * 0.95f), q(p(a1, core), c * 0.92f), q(p(a2, 0), c * 0.72f), q(p(a1, -core), c * 0.92f), skin.core, 1);
        }
        out.beam(q(p(a0, 0), 0), q(p(a2, 0), 0), core * 9, skin.glow, 0.75f * beat);
        out.beam(q(p(a0, 0), 0), q(p(a2, 0), 0), core * 3.2f, skin.core, 0.55f * beat);
    }

    /** Вигнуте зубате лезо хижака: спинка гладка, край у зубах, усередині пульсує жила. */
    private void fang(float from, float to, float wide, float thick, float bend, int teeth) {
        int n = teeth * 2 + 3;
        float[][] back = new float[n][], front = new float[n][];
        float[] th = new float[n];
        float breath = 1 + 0.03f * sin(s.time * 0.14f);
        for (int i = 0; i < n; i++) {
            float t = i / (n - 1f), a = from + (to - from) * t, curve = bend * (t * t * 1.5f - 0.55f * t * 1.1f);
            float body = (float) Math.pow(1 - Math.pow(t, 2.6), 0.75) * (0.8f + 0.5f * sin(PI * Math.min(1, t * 1.25f)) * 0.55f) * breath;
            float tooth = i == 0 || i > n - 3 ? 0 : i % 2 == 1 ? 0.3f : -0.2f;
            back[i] = p(a, curve + wide * body * 0.72f);
            front[i] = p(a + (i % 2 == 1 ? 0.018f : 0), curve - wide * body * (0.85f + tooth));
            th[i] = thick * (0.25f + 0.75f * body) * (i == n - 1 ? 0 : 1);
        }
        blade(back, front, th, false, true, 0);
        vein(back, front, 0.4f, thick);
        for (int i = 2; i < n - 3; i += 2) for (int z = -1; z <= 1; z += 2) { // прожилки до зубів
            float[] m = mix(back[i], front[i], 0.42f), e = mix(back[i], front[i], 0.78f);
            line(q(m, z * th[i] * 0.95f), q(p(e[0] + 0.022f, e[1]), z * th[i] * 0.45f), 0.003f, skin.core, 0.8f);
        }
    }

    /** Світна жила вздовж леза. */
    private void vein(float[][] back, float[][] front, float at, float thick) {
        float beat = 0.6f + 0.4f * (float) Math.pow(Math.abs(sin(s.time * 0.07f)), 3);
        int last = back.length * 5 / 6;
        for (int i = 0; i < last; i++) {
            float[] m0 = mix(back[i], front[i], at), m1 = mix(back[i + 1], front[i + 1], at);
            float t = 1 - i / (float) last;
            for (int z = -1; z <= 1; z += 2) line(q(m0, z * thick * (0.55f + 0.5f * t)), q(m1, z * thick * (0.5f + 0.5f * t)), 0.0065f * t + 0.002f, skin.core, 1);
            out.beam(q(m0, 0), q(m1, 0), 0.075f, skin.glow, 0.7f * beat);
        }
    }

    /** Лезо з кількох великих уламків на промені світла. */
    private void chain(float from, float to, int count, float wide, float thick) {
        float step = (to - from) / count;
        for (int i = 0; i < count; i++) {
            float a = from + step * i, t = i / (float) count, w = wide * (1 - 0.32f * t), jag = 0.018f * (i % 2 == 0 ? 1 : -1);
            float[][] o = i == count - 1
                    ? new float[][]{{a + 0.02f, -w * 0.95f}, {a + 0.055f, 0}, {a + 0.02f, w * 0.95f}, {a + step * 0.45f, w * 0.7f}, {a + step + 0.03f, 0}, {a + step * 0.45f, -w * 0.7f}}
                    : new float[][]{{a + 0.012f + jag * 0.5f, -w}, {a + 0.03f, -w * 0.15f}, {a + 0.012f - jag * 0.5f, w * 0.92f}, {a + step * 0.55f, w * (1.04f + jag * 4)}, {a + step - 0.012f + jag, w * 0.8f}, {a + step + 0.012f, w * 0.1f}, {a + step - 0.014f - jag, -w * 0.86f}, {a + step * 0.45f, -w * (1.02f - jag * 4)}};
            shard(o, thick * (1 - 0.35f * t), 2 + i * 5, 0.15f + t);
        }
        link(from - 0.04f, to - step * 0.4f);
    }

    /** Промінь, що тримає уламки разом. */
    private void link(float from, float to) {
        float far = to + (to - from) * 0.42f * s.spread, beat = 0.85f + 0.15f * sin(s.time * 0.3f);
        out.beam(new float[]{from, 0, 0}, new float[]{far, 0, 0}, 0.11f, skin.glow, 0.85f * beat);
        prism(new float[]{from, 0, 0}, new float[]{far, 0, 0}, 0.006f, 0.003f, 4, skin.core, 1);
    }

    /** Держак із чорного металу з кільцями. */
    private void pole(float from, float to, float r, int rings) {
        prism(new float[]{from, 0, 0}, new float[]{to, 0, 0}, r * 0.8f, r, 6, skin.dark, 0);
        for (int i = 0; i < rings; i++) {
            float a = from + (to - from) * (i + 0.6f) / rings;
            prism(new float[]{a - 0.022f, 0, 0}, new float[]{a + 0.022f, 0, 0}, r * 1.35f, r * 1.6f, 6, skin.mid, 0);
            prism(new float[]{a + 0.022f, 0, 0}, new float[]{a + 0.03f, 0, 0}, r * 1.62f, r * 1.3f, 6, skin.edge, 0.9f);
            out.spot(new float[]{a + 0.026f, 0, 0}, r * 5, skin.glow, 0.35f);
        }
    }

    /** Держак-хребет: хребці з гострими відростками. */
    private void spine(float from, float to, float r, int bones) {
        float len = (to - from) / bones;
        for (int i = 0; i < bones; i++) {
            float a = from + len * i, b = 0.012f * sin(i * 1.1f + s.time * 0.04f), b1 = 0.012f * sin((i + 1) * 1.1f + s.time * 0.04f);
            tube(new float[][]{{a, b, 0}, {a + len * 0.2f, b, 0}, {a + len * 0.65f, (b + b1) / 2, 0}, {a + len, b1, 0}}, new float[]{r * 0.8f, r * 1.4f, r * 0.85f, r * 0.8f}, 6, i % 2 == 0 ? skin.dark : skin.mid, 0);
            if (i > 0) claw(new float[][]{{a + len * 0.2f, b + (i % 2 == 0 ? r : -r), 0}, {a + len * 0.35f, b + (i % 2 == 0 ? r * 2.4f : -r * 2.4f), 0}, {a + len * 0.8f, b + (i % 2 == 0 ? r * 3 : -r * 3), 0}}, r * 0.6f);
        }
    }

    /** Держак з уламків. */
    private void broken(float from, float to, float r, int parts) {
        float len = (to - from) / parts;
        for (int i = 0; i < parts; i++) {
            float a = from + len * i, b = 0.012f * (0.3f + s.spread) * sin(i * 2.3f + s.time * 0.06f);
            prism(new float[]{a + 0.012f, b, 0}, new float[]{a + len - 0.012f, -b, 0}, r * (i == 0 ? 0.4f : 1), r * 0.9f, 5, i % 2 == 0 ? skin.dark : skin.mid, 0);
            out.beam(new float[]{a + 0.012f, b + r, 0}, new float[]{a + len - 0.012f, r - b, 0}, 0.012f, skin.edge, 0.7f);
        }
        out.beam(new float[]{from, 0, 0}, new float[]{to, 0, 0}, 0.07f, skin.glow, 0.5f);
    }

    private void grip(float from, float to, float r) {
        prism(new float[]{from, 0, 0}, new float[]{to, 0, 0}, r * 0.9f, r, 8, BLACK, 0);
        int turns = Math.round((to - from) / 0.042f);
        for (int i = 0; i < turns; i++) { // обмотка навскоси
            float a = from + 0.012f + i * 0.042f;
            float[][] ring = new float[9][], next = new float[9][];
            for (int k = 0; k <= 8; k++) {
                float w = k * PI / 4, slant = 0.014f * sin(w);
                ring[k] = new float[]{a + slant, cos(w) * r * 1.16f, sin(w) * r * 1.16f};
                next[k] = new float[]{a + slant + 0.02f, cos(w) * r * 1.16f, sin(w) * r * 1.16f};
            }
            for (int k = 0; k < 8; k++) out.face(ring[k], ring[k + 1], next[k + 1], next[k], skin.mid, 0.05f);
        }
    }

    /** Руків'я хижака: жили обвивають темне осердя й звисають хвостами. */
    private void sinew(float from, float to, float r) {
        prism(new float[]{from + 0.03f, 0, 0}, new float[]{to, 0, 0}, r * 0.7f, r * 0.9f, 7, BLACK, 0);
        for (int j = 0; j < 3; j++) {
            int n = 13;
            float[][] c = new float[n][];
            float[] w = new float[n];
            for (int i = 0; i < n; i++) {
                float t = i / (n - 1f), a = to - (to - from + 0.07f + j * 0.03f) * t, loose = Math.max(0, t - 0.75f) * 4, ang = j * 2.09f + t * 9;
                c[i] = new float[]{a, cos(ang) * r * (1 + 0.6f * loose) + loose * 0.025f * sin(s.time * 0.1f + j * 2), sin(ang) * r * (1 + 0.6f * loose)};
                w[i] = 0.0095f * (1 - 0.75f * t * t);
            }
            tube(c, w, 4, j == 0 ? skin.mid : skin.dark, 0.05f);
        }
    }

    private void ring(float a, float radius, float r) {
        float[][] c = new float[13][];
        float[] w = new float[13];
        for (int i = 0; i < 13; i++) {
            float ang = i * PI / 6;
            c[i] = new float[]{a - radius + cos(ang) * radius, sin(ang) * radius, 0};
            w[i] = r;
        }
        tube(c, w, 5, skin.mid, 0);
    }

    /** Крило гарди: side дзеркалить його на другий бік. */
    private void wing(int side, float[][] top, float[][] low, float thick) {
        int n = top.length;
        float[][] l = new float[n][], r = new float[n][];
        float[] th = new float[n];
        for (int i = 0; i < n; i++) {
            l[i] = p(top[i][0], top[i][1] * side);
            r[i] = p(low[i][0], low[i][1] * side);
            th[i] = thick * (1 - i / (n - 1f) * 0.85f) * (i == n - 1 ? 0 : 1);
        }
        blade(l, r, th, false, true, 0);
    }

    /** Гострий кіготь по точках. */
    private void claw(float[][] c, float r) {
        int n = 9;
        float[][] q = new float[n][];
        float[] w = new float[n];
        for (int i = 0; i < n; i++) {
            float t = i / (n - 1f);
            q[i] = spline(c, t);
            w[i] = r * (1 - t) * (0.85f + 0.4f * sin(PI * Math.min(1, t * 1.6f)) * 0.5f) + 0.0006f;
        }
        tube(q, w, 6, skin.dark, 0);
        for (int i = n / 2; i < n - 1; i++) out.beam(q[i], q[i + 1], 0.02f, skin.edge, 0.55f * (i - n / 2f + 1) / (n / 2f));
    }

    /** Гострий світний шип: ромб у перерізі. */
    private void spike(float[] from, float[] to, float wide, float thick) {
        float[][] base = {{from[0], from[1] - wide, from[2]}, {from[0], from[1], from[2] + thick}, {from[0], from[1] + wide, from[2]}, {from[0], from[1], from[2] - thick}};
        for (int i = 0; i < 4; i++) out.face(base[i], base[(i + 1) % 4], to, to, i % 2 == 0 ? skin.mid : skin.dark, 0.08f);
        out.face(base[0], base[1], base[2], base[3], skin.dark, 0);
        for (int i = 0; i < 4; i += 2) {
            line(base[i], to, 0.0028f, skin.edge, 1);
            out.beam(base[i], to, 0.036f, skin.glow, 0.6f);
        }
    }

    /** Оправа ока. */
    private void socket(float a, float b, float r, float thick) {
        float[][] o = new float[10][];
        for (int i = 0; i < 10; i++) {
            float w = i * PI / 5, k = i % 2 == 0 ? 1.08f : 0.92f;
            o[i] = new float[]{a + cos(w) * r * 0.92f * k, b + sin(w) * r * k};
        }
        facets(o, thick, skin.dark, skin.mid, 0);
    }

    /** Око з обох боків клинка: зіниця стежить, повіки кліпають. */
    private void eye(float a, float b, float r, float lift) {
        for (int z = -1; z <= 1; z += 2) look(a, b, r, lift, z);
        out.spot(new float[]{a, b, 0}, r * 5.5f, skin.glow, 0.75f * (1 - s.lids));
    }

    private void eyeTop(float a, float b, float r, float lift) {
        look(a, b, r, lift, 1);
        out.spot(new float[]{a, b, lift + 0.03f}, r * 5, skin.glow, 0.7f * (1 - s.lids));
    }

    private void look(float a, float b, float r, float lift, int z) {
        int n = 14;
        float[][] rim = new float[n + 1][];
        float open = 1 - s.lids;
        for (int i = 0; i <= n; i++) { // мигдалина впоперек клинка
            float w = i * 2 * PI / n, y = cos(w), x = sin(w) * (1 - Math.abs(cos(w)) * 0.35f) * 0.62f * open;
            rim[i] = new float[]{a + x * r, b + y * r, z * lift};
        }
        float[] mid = {a, b, z * (lift + 0.004f)};
        for (int i = 0; i < n; i++) out.face(rim[i], rim[i + 1], mid, mid, 0x2A0610, 0.4f);
        for (int i = 0; i < n; i++) line(rim[i], rim[i + 1], 0.0045f, BLACK, 0);
        if (open < 0.12f) return;
        float ia = a + clamp(s.gazeA, -1, 1) * r * 0.16f, ib = b + clamp(s.gazeB, -1, 1) * r * 0.36f, ir = r * 0.52f, h = lift + 0.007f;
        for (int i = 0; i < 12; i++) {
            float w = i * PI / 6, w1 = w + PI / 6, sq = Math.min(1, open * 1.1f);
            float[] o0 = {ia + cos(w) * ir * sq, ib + sin(w) * ir, z * h}, o1 = {ia + cos(w1) * ir * sq, ib + sin(w1) * ir, z * h};
            float[] i0 = {ia + cos(w) * ir * 0.55f * sq, ib + sin(w) * ir * 0.55f, z * (h + 0.002f)}, i1 = {ia + cos(w1) * ir * 0.55f * sq, ib + sin(w1) * ir * 0.55f, z * (h + 0.002f)};
            float[] c = {ia, ib, z * (h + 0.003f)};
            out.face(o0, o1, i1, i0, i % 2 == 0 ? 0xE0283C : 0xFF4A44, 1);
            out.face(i0, i1, c, c, 0xFFB45E, 1);
        }
        float ph = z * (h + 0.007f);
        out.face(new float[]{ia + ir * 0.95f * open, ib, ph}, new float[]{ia, ib + ir * 0.17f, ph}, new float[]{ia - ir * 0.95f * open, ib, ph}, new float[]{ia, ib - ir * 0.17f, ph}, BLACK, 0);
        float g = ir * 0.16f, ga = ia + ir * 0.35f * open, gb = ib - ir * 0.35f, gh = z * (h + 0.009f);
        out.face(new float[]{ga - g, gb, gh}, new float[]{ga, gb + g, gh}, new float[]{ga + g, gb, gh}, new float[]{ga, gb - g, gh}, 0xFFFFFF, 1);
    }

    /** Самоцвіт із двох гострих боків; серцевина світиться. */
    private void gem(float a, float b, float la, float lb, float thick) {
        float[][] o = {p(a + la, b), p(a, b + lb), p(a - la, b), p(a, b - lb)};
        facets(o, thick, skin.mid, skin.dark, 0);
        float k = 0.6f;
        for (int z = -1; z <= 1; z += 2) {
            float c = z * (thick + 0.002f);
            out.face(q(p(a + la * k, b), c * (1 - k * 0.45f)), q(p(a, b + lb * k), c * (1 - k * 0.45f)), q(p(a, b), c), q(p(a, b), c), skin.core, 1);
            out.face(q(p(a - la * k, b), c * (1 - k * 0.45f)), q(p(a, b + lb * k), c * (1 - k * 0.45f)), q(p(a, b), c), q(p(a, b), c), skin.edge, 1);
            out.face(q(p(a + la * k, b), c * (1 - k * 0.45f)), q(p(a, b - lb * k), c * (1 - k * 0.45f)), q(p(a, b), c), q(p(a, b), c), skin.edge, 1);
            out.face(q(p(a - la * k, b), c * (1 - k * 0.45f)), q(p(a, b - lb * k), c * (1 - k * 0.45f)), q(p(a, b), c), q(p(a, b), c), skin.core, 1);
        }
        out.spot(q(p(a, b), 0), Math.max(la, lb) * 5, skin.glow, 0.65f);
    }

    /** Самоцвіт на тильному боці кисті. */
    private void gemTop(float a, float b, float la, float lb, float lift) {
        float[] top = {a, b, lift + 0.03f};
        float[][] o = {{a + la, b, lift}, {a, b + lb, lift}, {a - la, b, lift}, {a, b - lb, lift}};
        for (int i = 0; i < 4; i++) out.face(o[i], o[(i + 1) % 4], top, top, i % 2 == 0 ? skin.core : skin.edge, 1);
        out.spot(top, 0.2f, skin.glow, 0.8f);
    }

    /**
     * Уламок: гранований камінь зі світними ребрами. free - наскільки вільно він плаває,
     * коли зброя в спокої, і далеко відлітає, коли б'є.
     */
    private void shard(float[][] outline, float thick, int seed, float free) {
        int n = outline.length;
        float ca = 0, cb = 0;
        for (float[] o : outline) {
            ca += o[0] / n;
            cb += o[1] / n;
        }
        float t = s.time * 0.05f, idle = 0.006f + 0.006f * free, far = s.spread * free, wild = sin(seed * 12.9f), wild2 = sin(seed * 7.3f + 2);
        float da = idle * sin(t + seed) + far * 0.34f * Math.max(0.15f, ca - root), db = idle * sin(t * 1.3f + seed * 2) + far * 0.07f * wild, dc = idle * sin(t * 0.8f + seed * 3) + far * 0.05f * wild2;
        float turn = 0.05f * sin(t * 0.9f + seed) + far * 0.5f * wild, tc = cos(turn), ts = sin(turn);
        float[][] o = new float[n][];
        for (int i = 0; i < n; i++) {
            float x = outline[i][0] - ca, y = outline[i][1] - cb;
            o[i] = p(ca + da + x * tc - y * ts, cb + db + x * ts + y * tc);
        }
        float[] m = p(ca + da, cb + db);
        for (int z = -1; z <= 1; z += 2) for (int i = 0; i < n; i++) {
            float[] top = q(p(m[0] + 0.012f * wild, m[1] + 0.006f * wild2), dc + z * thick);
            int tone = blend(skin.dark, skin.mid, ((i * 5 + seed) % 7) / 6f);
            out.face(q(o[i], dc), q(o[(i + 1) % n], dc), top, top, tone, 0.06f);
        }
        for (int i = 0; i < n; i++) {
            float[] a = q(o[i], dc), b = q(o[(i + 1) % n], dc);
            line(a, b, 0.0032f, skin.edge, 1);
            out.beam(a, b, 0.032f, skin.glow, 0.5f);
        }
    }

    /** Пластина довкола передпліччя. */
    private void around(float a0, float a1, float w, float r, float half, int seed, float open) {
        float t = s.time * 0.06f, bob = 0.004f * sin(t + seed), cw = cos(w), sw = sin(w), rr = r + bob;
        float[] n = {0, cw, sw}, side = {0, -sw, cw};
        float mid = (a0 + a1) / 2, len = (a1 - a0) / 2 * 0.92f, tilt = 0.1f * open * sin(seed * 5f);
        float[][] o = new float[4][];
        float[][] f = {{-1, -0.8f}, {-0.9f, 0.85f}, {1, 0.7f}, {0.9f, -0.85f}};
        for (int i = 0; i < 4; i++) {
            float along = f[i][0] * len, across = f[i][1] * half, lift = rr + tilt * f[i][0] * 0.1f;
            o[i] = new float[]{mid + along, n[1] * lift + side[1] * across, n[2] * lift + side[2] * across};
        }
        float[] top = {mid, n[1] * (rr + 0.03f), n[2] * (rr + 0.03f)}, low = {mid, n[1] * (rr - 0.012f), n[2] * (rr - 0.012f)};
        for (int i = 0; i < 4; i++) {
            out.face(o[i], o[(i + 1) % 4], top, top, blend(skin.dark, skin.mid, ((i * 3 + seed) % 5) / 4f), 0.06f);
            out.face(o[i], o[(i + 1) % 4], low, low, skin.dark, 0);
            line(o[i], o[(i + 1) % 4], 0.0032f, skin.edge, 1);
            out.beam(o[i], o[(i + 1) % 4], 0.03f, skin.glow, 0.45f);
        }
    }

    /** Дрібний пил уламків, що кружляє вздовж зброї. */
    private void dust(float from, float to, float far, int count) {
        for (int i = 0; i < count; i++) {
            float t = (i * 0.618f + s.time * 0.0022f) % 1, w = i * 2.4f + s.time * 0.025f, r = far * (0.7f + 0.3f * sin(i * 5f)) * (1 + s.spread), size = 0.014f + 0.008f * sin(i * 3.3f);
            float a = from + (to - from) * t, b = cos(w) * r, c = sin(w) * r * 0.6f, tw = s.time * 0.05f + i;
            float[] x = {a + size * 1.6f, b, c}, y = {a, b + size * cos(tw), c + size * sin(tw)}, x1 = {a - size * 1.6f, b, c}, y1 = {a, b - size * cos(tw), c - size * sin(tw)};
            out.face(x, y, x1, y1, i % 2 == 0 ? skin.mid : skin.edge, 0.4f);
            out.spot(new float[]{a, b, c}, 0.05f, skin.glow, 0.45f);
        }
    }

    // ---- Грані ----

    /**
     * Лезо між двома лініями l і r: темні схили, що сходяться до хребта, а де край гострий - світла фаска й сяйво.
     * core більше нуля - по хребту йде світна смуга.
     */
    private void blade(float[][] l, float[][] r, float[] thick, boolean sharpL, boolean sharpR, float core) {
        int n = l.length;
        for (int z = -1; z <= 1; z += 2) for (int i = 0; i < n - 1; i++) {
            float[][] row0 = row(l[i], r[i], thick[i] * z, sharpL, sharpR, core), row1 = row(l[i + 1], r[i + 1], thick[i + 1] * z, sharpL, sharpR, core);
            for (int k = 0; k < 5; k++) {
                boolean rim = k == 0 && sharpL || k == 4 && sharpR, heart = k == 2;
                if (heart && core <= 0) continue;
                int c = rim ? skin.edge : heart ? skin.core : k < 2 ? skin.mid : skin.dark;
                out.face(row0[k], row0[k + 1], row1[k + 1], row1[k], c, rim ? 0.75f : heart ? 1 : 0);
            }
        }
        for (int i = 0; i < n - 1; i++) {
            if (sharpL) edge(l[i], l[i + 1]);
            if (sharpR) edge(r[i], r[i + 1]);
        }
    }

    private void edge(float[] a, float[] b) {
        out.beam(q(a, 0), q(b, 0), 0.055f, skin.glow, 0.75f);
        out.beam(q(a, 0), q(b, 0), 0.014f, skin.core, 0.8f);
    }

    private static float[][] row(float[] l, float[] r, float c, boolean sharpL, boolean sharpR, float core) {
        float a = sharpL ? 0.13f : 0.06f, b = sharpR ? 0.87f : 0.94f, h = core / 2;
        return new float[][]{q(l, 0), q(mix(l, r, a), c * 0.42f), q(mix(l, r, 0.5f - h), c), q(mix(l, r, 0.5f + h), c), q(mix(l, r, b), c * 0.42f), q(r, 0)};
    }

    /** Плаский гранований багатокутник із піком посередині. */
    private void facets(float[][] o, float thick, int dark, int mid, float lift) {
        int n = o.length;
        float ca = 0, cb = 0;
        for (float[] v : o) {
            ca += v[0] / n;
            cb += v[1] / n;
        }
        for (int z = -1; z <= 1; z += 2) for (int i = 0; i < n; i++) {
            float[] top = {ca, cb, lift + z * thick};
            out.face(q(o[i], lift), q(o[(i + 1) % n], lift), top, top, blend(dark, mid, ((i * 3 + (z > 0 ? 0 : 2)) % 5) / 4f), 0);
        }
    }

    /** Призма між двома точками. */
    private void prism(float[] a, float[] b, float r0, float r1, int sides, int color, float lit) {
        tube(new float[][]{a, b}, new float[]{r0, r1}, sides, color, lit);
    }

    private void tube(float[][] c, float[] r, int sides, int color, float lit) {
        int n = c.length;
        float[][] last = null;
        for (int i = 0; i < n; i++) {
            float[] d = sub(c[Math.min(n - 1, i + 1)], c[Math.max(0, i - 1)]);
            norm(d);
            float[] x = Math.abs(d[2]) < 0.85f ? cross(d, new float[]{0, 0, 1}) : cross(d, new float[]{0, 1, 0});
            norm(x);
            float[] y = cross(d, x);
            float[][] ring = new float[sides + 1][];
            for (int k = 0; k <= sides; k++) {
                float w = k * 2 * PI / sides, cw = cos(w) * r[i], sw = sin(w) * r[i];
                ring[k] = new float[]{c[i][0] + x[0] * cw + y[0] * sw, c[i][1] + x[1] * cw + y[1] * sw, c[i][2] + x[2] * cw + y[2] * sw};
            }
            if (last != null) for (int k = 0; k < sides; k++) out.face(last[k], last[k + 1], ring[k + 1], ring[k], color, lit);
            if ((i == 0 || i == n - 1) && r[i] > 0.012f) for (int k = 0; k < sides; k++) out.face(ring[k], ring[k + 1], c[i], c[i], color, lit);
            last = ring;
        }
    }

    /** Наруч: пластина, що розширюється до кисті й має світну кромку. */
    private void flare(float a0, float a1, float r0, float r1, float dip) {
        int n = 10;
        float[][] low = new float[n + 1][], high = new float[n + 1][], in = new float[n + 1][];
        for (int i = 0; i <= n; i++) {
            float w = i * 2 * PI / n + PI / 2, tip = Math.max(0, sin(w)), a = a1 + dip * tip * tip - 0.012f;
            low[i] = new float[]{a0, cos(w) * r0 * 1.05f, sin(w) * r0};
            high[i] = new float[]{a, cos(w) * r1 * 1.08f, sin(w) * r1};
            in[i] = new float[]{a - 0.012f, cos(w) * r1 * 0.86f, sin(w) * r1 * 0.86f};
        }
        for (int i = 0; i < n; i++) {
            out.face(low[i], low[i + 1], high[i + 1], high[i], i % 2 == 0 ? skin.mid : skin.dark, 0);
            out.face(high[i], high[i + 1], in[i + 1], in[i], skin.dark, 0);
            line(high[i], high[i + 1], 0.0045f, skin.edge, 1);
            out.beam(high[i], high[i + 1], 0.036f, skin.glow, 0.6f);
        }
    }

    private void block(float a0, float a1, float w0, float w1, float h0, float h1) {
        block(a0, a1, w0, w1, h0, h1, 0, 0);
    }

    /** Гранований брусок уздовж a. */
    private void block(float a0, float a1, float w0, float w1, float h0, float h1, float b, float c) {
        float[][] f = {{-1, -0.55f}, {-0.7f, 1}, {0.7f, 1}, {1, -0.55f}, {0.7f, -1}, {-0.7f, -1}};
        int n = f.length;
        for (int i = 0; i < n; i++) {
            float[] x = f[i], y = f[(i + 1) % n];
            out.face(new float[]{a0, b + x[0] * w0, c + x[1] * h0}, new float[]{a0, b + y[0] * w0, c + y[1] * h0}, new float[]{a1, b + y[0] * w1, c + y[1] * h1}, new float[]{a1, b + x[0] * w1, c + x[1] * h1}, i % 2 == 0 ? skin.mid : skin.dark, 0);
            out.face(new float[]{a1, b + x[0] * w1, c + x[1] * h1}, new float[]{a1, b + y[0] * w1, c + y[1] * h1}, new float[]{a1, b, c}, new float[]{a1, b, c}, skin.dark, 0);
        }
    }

    /** Тонка риска світла на поверхні. */
    private void glint(float[] a, float[] b, float half, float lift) {
        for (int z = -1; z <= 1; z += 2) line(q(a, z * lift), q(b, z * lift * 0.8f), half, skin.edge, 1);
    }

    private void line(float[] a, float[] b, float half, int color, float lit) {
        prism(a, b, half, half, 3, color, lit);
    }

    // ---- Точки ----

    /** Поки зброя витікає в руку, усе за руків'ям ще коротше й тонше. */
    private float[] p(float a, float b) {
        if (s.grow >= 1) return new float[]{a, b};
        float g = Math.max(0.02f, s.grow);
        return new float[]{a > root ? root + (a - root) * g : a, b * (0.35f + 0.65f * g)};
    }

    private static float[] q(float[] ab, float c) {
        return new float[]{ab[0], ab[1], c};
    }

    private static float[] mix(float[] a, float[] b, float t) {
        return new float[]{a[0] + (b[0] - a[0]) * t, a[1] + (b[1] - a[1]) * t};
    }

    private static float[] lerp(float[] a, float[] b, float t) {
        return new float[]{a[0] + (b[0] - a[0]) * t, a[1] + (b[1] - a[1]) * t, a[2] + (b[2] - a[2]) * t};
    }

    /** Катмулл-Ром по точках. */
    private static float[] spline(float[][] c, float t) {
        int n = c.length - 1;
        float f = Math.min(n - 1e-4f, t * n);
        int i = (int) f;
        f -= i;
        float[] a = c[Math.max(0, i - 1)], b = c[i], d = c[i + 1], e = c[Math.min(n, i + 2)], r = new float[3];
        for (int k = 0; k < 3; k++) r[k] = 0.5f * (2 * b[k] + (d[k] - a[k]) * f + (2 * a[k] - 5 * b[k] + 4 * d[k] - e[k]) * f * f + (3 * b[k] - a[k] - 3 * d[k] + e[k]) * f * f * f);
        return r;
    }

    static int blend(int a, int b, float t) {
        int r = 0;
        for (int i = 16; i >= 0; i -= 8) r |= Math.round((a >> i & 255) + ((b >> i & 255) - (a >> i & 255)) * t) << i;
        return r;
    }

    static float[] sub(float[] a, float[] b) {
        return new float[]{a[0] - b[0], a[1] - b[1], a[2] - b[2]};
    }

    static float[] cross(float[] a, float[] b) {
        return new float[]{a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0]};
    }

    static void norm(float[] v) {
        float l = (float) Math.sqrt(v[0] * v[0] + v[1] * v[1] + v[2] * v[2]);
        if (l < 1e-7f) return;
        v[0] /= l;
        v[1] /= l;
        v[2] /= l;
    }

    private static final float PI = (float) Math.PI;

    private static float clamp(float v, float lo, float hi) {
        return Math.max(lo, Math.min(hi, v));
    }

    private static float sin(float a) {
        return (float) Math.sin(a);
    }

    private static float cos(float a) {
        return (float) Math.cos(a);
    }
}
