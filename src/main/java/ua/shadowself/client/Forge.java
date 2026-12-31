package ua.shadowself.client;

import java.util.Arrays;
import ua.shadowself.ShadowWeapon;

/**
 * Кузня: спільні прийоми, якими викувано всю зброю. Самі форми - у трьох поколіннях:
 * {@link VoidForge} - чорне вістря, {@link BeastForge} - живий хижак, {@link WrathForge} - хижак у чорному вогні.
 * Чиста геометрія без жодної залежності від гри, тому форму можна роздивитися окремо від неї.
 * <p>
 * Осі: a - уздовж руків'я до вістря, b - упоперек, c - товщина. Рукавиця: a - від ліктя до кісточок, c - тильний бік кисті.
 */
abstract class Forge {
    /** Матеріали: кований булат, луската шкура, сколотий кристал. */
    static final int STEEL = 0, HIDE = 1, CRYSTAL = 2;

    /** Куди кувати: грань, світний пасок, світна пляма й темний дим. */
    interface Out {
        /**
         * Грань із власним кольором у кожному куті. lit: 0 - живе від світла довкола, 1 - світиться сама;
         * vein - сила світних прожилок під поверхнею; uv - вісім координат текстури або null.
         */
        void face(float[] a, float[] b, float[] c, float[] d, int ca, int cb, int cc, int cd, float lit, float vein, int material, float[] uv);

        void beam(float[] a, float[] b, float wide, int color, float power);

        void spot(float[] at, float size, int color, float power);

        /** Темний м'який пасок, що не світиться, а затуляє; коли a і b - одна точка, це клубок. */
        void smoke(float[] a, float[] b, float wideA, float wideB, int color, float alphaA, float alphaB);

        /** Клапоть мазка туші: a і d - зовнішній край, b і c - внутрішній; u - наскільки мазок висох (0 - свіжий), v - упоперек. */
        void ink(float[] a, float[] b, float[] c, float[] d, float u0, float u1, float v0, float v1, int color, float alpha0, float alpha1);

        default void face(float[] a, float[] b, float[] c, float[] d, int color, float lit) {
            face(a, b, c, d, color, color, color, color, lit, 0, STEEL, null);
        }
    }

    /** Де була зброя кілька тіків тому, в осях теперішньої; null - нікуди не рухалась. */
    interface Drift {
        float[] back(float ticks);
    }

    /**
     * Стан зброї цієї миті.
     * grow - наскільки витекла в руку, spread - розмах удару, pull - натяг лука, charge - накопичений удар,
     * gazeA і gazeB - куди дивиться око, lids - наскільки стулені повіки, rank - ранг пробудження,
     * rich - малювати найдрібніше, drift - пам'ять про шлях леза.
     */
    record State(float time, float grow, float spread, float pull, float charge, float gazeA, float gazeB, float lids, int rank, boolean rich, Drift drift) {
        State(float time, float grow, float spread, float pull, float charge, float gazeA, float gazeB, float lids, int rank) {
            this(time, grow, spread, pull, charge, gazeA, gazeB, lids, rank, true, null);
        }
    }

    /** Кольори покоління: темна грань, середня, світла, ріжучий край, серцевина, сяйво. */
    record Skin(int dark, int mid, int lite, int edge, int core, int glow) {
    }

    static final Skin[] SKINS = {
            new Skin(0x0F0A1B, 0x211737, 0x4E3E7A, 0xB58AFF, 0xF1E6FF, 0x8E4DFF),
            new Skin(0x170A11, 0x381A27, 0x74394A, 0xFF7480, 0xFFC2A8, 0xFF2F48),
            new Skin(0x0B070C, 0x21151C, 0x5E3E34, 0xFFC76E, 0xFFF9EA, 0xFF7E1C),
            new Skin(0x071A1A, 0x143F3B, 0x3B8C7E, 0x8CFFE0, 0xE8FFF8, 0x1FE0A8), // зброя чужих тіней із розлому
            new Skin(0x0B0F22, 0x1D2858, 0x5470BC, 0xA9DEFF, 0xF0FAFF, 0x4FA8FF)}; // Володар розломів
    static final int BLACK = 0x07040C, BONE = 0xCDB6A6;
    static final float PI = (float) Math.PI, TAU = PI * 2;

    /** Куди лягає кожна деталь: m зсуває й повертає все, що кують далі. */
    static final class Mover implements Out {
        private final Out to;
        float[] m;

        Mover(Out to) {
            this.to = to;
        }

        private float[] at(float[] v) {
            return m == null ? v : new float[]{m[0] * v[0] + m[1] * v[1] + m[2] * v[2] + m[3], m[4] * v[0] + m[5] * v[1] + m[6] * v[2] + m[7], m[8] * v[0] + m[9] * v[1] + m[10] * v[2] + m[11]};
        }

        @Override
        public void face(float[] a, float[] b, float[] c, float[] d, int ca, int cb, int cc, int cd, float lit, float vein, int material, float[] uv) {
            // Візерунок рухається разом із деталлю, а не ковзає по ній
            if (m != null && uv == null) uv = new float[]{a[0], a[1] + a[2], b[0], b[1] + b[2], c[0], c[1] + c[2], d[0], d[1] + d[2]};
            to.face(at(a), at(b), at(c), at(d), ca, cb, cc, cd, lit, vein, material, uv);
        }

        @Override
        public void beam(float[] a, float[] b, float wide, int color, float power) {
            to.beam(at(a), at(b), wide, color, power);
        }

        @Override
        public void spot(float[] a, float size, int color, float power) {
            to.spot(at(a), size, color, power);
        }

        @Override
        public void smoke(float[] a, float[] b, float wideA, float wideB, int color, float alphaA, float alphaB) {
            to.smoke(at(a), at(b), wideA, wideB, color, alphaA, alphaB);
        }

        @Override
        public void ink(float[] a, float[] b, float[] c, float[] d, float u0, float u1, float v0, float v1, int color, float alpha0, float alpha1) {
            to.ink(at(a), at(b), at(c), at(d), u0, u1, v0, v1, color, alpha0, alpha1);
        }
    }

    final Mover out;
    final State s;
    final Skin skin;
    final float time;
    /** Від цієї точки руків'я лезо виростає, коли зброя тече в руку. */
    float root = -0.2f;

    Forge(Out out, Skin skin, State s) {
        this.out = new Mover(out);
        this.skin = skin;
        this.s = s;
        this.time = s.time;
    }

    abstract void sword();

    abstract void dagger();

    abstract void spear();

    abstract void javelin();

    abstract void scythe();

    abstract void bow();

    abstract void gauntlet();

    /** Серп на короткому руків'ї: ним замахується рука, а з навершя тече ланцюг. */
    abstract void kama();

    /** Вантаж на кінці ланцюга: кільце в початку осей, вістря вздовж a. */
    abstract void weight();

    /** Одна ланка довкола початку осей, уздовж a; i - яка вона від руки. */
    abstract void link(int i, float size);

    /** Що покоління додає руці: пластини, пазурі чи вільні уламки. finger - кінчик пальця й куди він дивиться. */
    abstract void fingertip(int finger, float[] at, float[] dir);

    abstract void cuff(float length);

    /** Малювати деталь зсунутою. */
    void moved(float[] m, Runnable part) {
        float[] before = out.m;
        out.m = before == null ? m : Rig.mul(before, m);
        part.run();
        out.m = before;
    }

    private static Forge of(Out out, int stage, State s) {
        Skin skin = skin(stage);
        return switch (Math.max(0, Math.min(3, stage)) % 3) { // у чужих тіней форма першого покоління, лише сяйво інше
            case 1 -> new BeastForge(out, skin, s);
            case 2 -> new WrathForge(out, skin, s);
            default -> new VoidForge(out, skin, s);
        };
    }

    static void weapon(Out out, ShadowWeapon w, int stage, State s) {
        Forge f = of(out, stage, s);
        switch (w) {
            case SWORD -> f.sword();
            case DAGGER -> f.dagger();
            case SPEAR -> f.spear();
            case JAVELIN -> f.javelin();
            case SCYTHE -> f.scythe();
            case BOW -> f.bow();
            case GAUNTLETS -> {
                f.root = 0;
                f.sleeve();
                f.gauntlet();
            }
            case CHAIN -> f.kama();
        }
        f.awake(w);
    }

    /** Вантаж, що летить на кінці ланцюга. */
    static void weight(Out out, int stage, State s) {
        Forge f = of(out, stage, s);
        f.root = 0;
        f.weight();
    }

    /** Окреме ікло, що летить у ворога: home - де воно й куди дивиться. */
    static void fang(Out out, State s, float[] home, int seed) {
        WrathForge f = new WrathForge(out, skin(2), s);
        f.fly(home, seed, 0, true);
    }

    /** Паща, що кидається на ворога: s.spread - наскільки роззявлена, neck - шлях від зброї до голови. */
    static void bite(Out out, State s, float[] home, float[][] neck) {
        WrathForge f = new WrathForge(out, skin(2), s);
        f.root = 0;
        f.lunge(home, neck);
    }

    /** Чорний вогонь довкола тіла; осі світу, початок біля ніг. */
    static void blaze(Out out, State s, float wide, float tall, float power) {
        new WrathForge(out, skin(2), s).blaze(wide, tall, power);
    }

    /** Чужий вогонь уздовж леза: from і to - звідки докуди вздовж осі зброї. */
    static void torch(Out out, State s, float from, float to, boolean across) {
        new WrathForge(out, skin(2), s).torch(from, to, across);
    }

    /** Відстань між ланками в блоках. */
    static final float LINK = 0.098f;

    /**
     * Ланцюг уздовж шляху: ланки витікають із руки, тож їх стільки, скільки вміщає його довжина.
     * from і to - яку частину шляху малювати. Повертає {точка, напрям} кінця.
     */
    static float[][] links(Out out, int stage, State s, float[][] path, float size) {
        Forge f = of(out, stage, s);
        int n = path.length;
        float[] along = new float[n];
        for (int i = 1; i < n; i++) along[i] = along[i - 1] + len(sub(path[i], path[i - 1]));
        float whole = along[n - 1];
        int count = Math.max(1, Math.round(whole / (LINK * size))), at = 0;
        if (!s.rich) count = Math.max(1, count / 2);
        float[] side = null, dir = {1, 0, 0};
        float step = whole / count, k = step / LINK;
        for (int i = 0; i < count; i++) {
            float d = (i + 0.5f) * step;
            while (at < n - 2 && along[at + 1] < d) at++;
            float t = clamp((d - along[at]) / Math.max(1e-5f, along[at + 1] - along[at]), 0, 1);
            float[] c = smooth(path, at, t), e = smooth(path, at, Math.min(1, t + 0.1f)), b = smooth(path, at, Math.max(0, t - 0.1f));
            float[] x = sub(e, b);
            if (len(x) < 1e-6f) continue;
            norm(x);
            dir = x;
            // Напрям боку переносимо від ланки до ланки, щоб ланцюг не перекручувало
            if (side == null) side = Math.abs(x[1]) < 0.9f ? new float[]{0, 1, 0} : new float[]{1, 0, 0};
            float p = side[0] * x[0] + side[1] * x[1] + side[2] * x[2];
            float[] y = {side[0] - x[0] * p, side[1] - x[1] * p, side[2] - x[2] * p};
            norm(y);
            side = y;
            float[] z = cross(x, y);
            int which = i;
            f.moved(new float[]{x[0], y[0], z[0], c[0], x[1], y[1], z[1], c[1], x[2], y[2], z[2], c[2], 0, 0, 0, 1}, () -> f.link(which, LINK * k));
        }
        f.cord(path, whole);
        return new float[][]{path[n - 1], dir};
    }

    private static float[] smooth(float[][] c, int i, float f) {
        float[] a = c[Math.max(0, i - 1)], b = c[i], d = c[i + 1], e = c[Math.min(c.length - 1, i + 2)], r = new float[3];
        for (int k = 0; k < 3; k++) r[k] = 0.5f * (2 * b[k] + (d[k] - a[k]) * f + (2 * a[k] - 5 * b[k] + 4 * d[k] - e[k]) * f * f + (3 * b[k] - a[k] - 3 * d[k] + e[k]) * f * f * f);
        return r;
    }

    /** Те, що тягнеться крізь усі ланки: світло, жила чи нитка. */
    void cord(float[][] path, float whole) {
        for (int i = 0; i + 1 < path.length; i++) {
            float run = Math.max(0, sin(time * 0.35f - i * 0.8f));
            out.beam(path[i], path[i + 1], 0.09f, skin.glow, 0.22f + 0.5f * run);
        }
    }

    /** arm - малювати й темну руку під пластинами. */
    static void gauntlet(Out out, int stage, State s, boolean arm) {
        Forge f = of(out, stage, s);
        f.root = 0;
        if (arm) f.sleeve();
        f.gauntlet();
        f.awake(ShadowWeapon.GAUNTLETS);
    }

    /** Кисть тіні, що стискає руків'я: воно лежить уздовж осі a, а зап'ястя - у бік +b. */
    static void hand(Out out, int stage, State s) {
        of(out, stage, s).fist();
    }

    /** Передпліччя від зап'ястя (a = 0) до ліктя (a = length). */
    static void forearm(Out out, int stage, State s, float length) {
        Forge f = of(out, stage, s);
        int n = 7;
        float[][] c = new float[n][];
        float[] r = new float[n];
        int[] color = new int[n];
        for (int i = 0; i < n; i++) {
            float t = i / (n - 1f);
            c[i] = new float[]{t * length, 0, 0};
            r[i] = 0.043f + 0.045f * ease(t * 1.4f) + 0.004f * sin(t * 14 - f.time * 0.12f);
            color[i] = blend(f.skin.dark, BLACK, t);
        }
        f.tube(c, r, 10, color, 0, 0.6f, HIDE);
        f.cuff(length);
    }

    private void fist() {
        // Долоня: пласка, звужується до зап'ястя
        float[][] l = {{-0.078f, 0.022f}, {-0.086f, 0.05f}, {-0.08f, 0.1f}, {-0.05f, 0.145f}, {-0.04f, 0.17f}}, r = {{0.078f, 0.022f}, {0.086f, 0.05f}, {0.078f, 0.1f}, {0.05f, 0.145f}, {0.04f, 0.17f}};
        loft(l, r, new float[]{0.03f, 0.043f, 0.047f, 0.043f, 0.04f}, null, new Cut[]{new Cut(0, 0, BLACK, 0, 0), new Cut(0.12f, 0.7f, skin.dark, 0, 0.3f), new Cut(0.35f, 1, skin.dark, 0, 0.7f), new Cut(0.65f, 1, skin.mid, 0, 0.7f), new Cut(0.88f, 0.7f, skin.dark, 0, 0.3f), new Cut(1, 0, BLACK, 0, 0)}, HIDE);
        for (int f = 0; f < 4; f++) {
            float x = (f - 1.5f) * 0.0425f, big = 1 - 0.08f * Math.abs(f - 1.2f);
            finger(f, new float[][]{{x * 1.05f, 0.06f, 0.03f}, {x, 0.036f, 0.052f}, {x, -0.008f, 0.056f}, {x, -0.046f, 0.03f}, {x * 0.97f, -0.05f, -0.012f}, {x * 0.95f, -0.026f, -0.042f}}, 0.0215f * big);
        }
        finger(4, new float[][]{{0.05f, 0.09f, -0.03f}, {0.078f, 0.045f, -0.046f}, {0.074f, -0.004f, -0.052f}, {0.05f, -0.044f, -0.036f}, {0.022f, -0.058f, -0.008f}}, 0.023f);
    }

    private void finger(int which, float[][] path, float thick) {
        int n = 11;
        float[][] c = new float[n][];
        float[] r = new float[n];
        int[] color = new int[n];
        for (int i = 0; i < n; i++) {
            float t = i / (n - 1f), joint = (float) Math.exp(-Math.pow((t - 0.3f) * 9, 2)) + (float) Math.exp(-Math.pow((t - 0.62f) * 9, 2));
            c[i] = spline(path, t);
            r[i] = thick * (1 - 0.35f * t + 0.16f * joint) * (i == n - 1 ? 0.45f : 1);
            color[i] = blend(BLACK, joint > 0.5f ? skin.lite : skin.mid, 0.35f + 0.5f * Math.min(1, joint));
        }
        tube(c, r, 7, color, 0, 0.5f, HIDE);
        float[] d = sub(c[n - 1], c[n - 3]);
        norm(d);
        fingertip(which, c[n - 1], d);
    }

    static Skin skin(int stage) {
        return SKINS[Math.max(0, Math.min(4, stage))];
    }

    /** Пробуджена зброя: іскри рангу кружляють довкола, а на найвищому її огортає сяйво. */
    private void awake(ShadowWeapon w) {
        if (s.rank <= 0) return;
        boolean fist = w == ShadowWeapon.GAUNTLETS, bow = w == ShadowWeapon.BOW, pole = w == ShadowWeapon.SCYTHE || w == ShadowWeapon.SPEAR || w == ShadowWeapon.JAVELIN;
        float from = fist ? 0.1f : bow ? -0.5f : pole ? -0.2f : -0.15f, to = fist || bow ? 0.5f : w == ShadowWeapon.DAGGER ? 0.45f : 0.8f, far = fist ? 0.24f : 0.13f, off = bow ? -0.2f : 0;
        for (int i = 0; i < s.rank; i++) {
            float[] last = null;
            for (int k = 0; k < 7; k++) { // кожна іскра тягне короткий хвіст
                float t = time * 0.045f + i * TAU / s.rank - k * 0.16f, a = from + (to - from) * (0.5f + 0.5f * sin(t * 0.37f + i));
                float[] at = {a, off + cos(t) * far, sin(t) * far};
                if (last != null) out.beam(last, at, 0.03f * (1 - k / 7f), skin.edge, 0.9f * (1 - k / 7f) * s.grow);
                else out.spot(at, 0.09f, skin.edge, s.grow);
                last = at;
            }
        }
        if (s.rank >= 3 && w != ShadowWeapon.SCYTHE && !bow) out.beam(new float[]{from, 0, 0}, new float[]{to, 0, 0}, 0.42f, skin.glow, (0.2f + 0.05f * sin(time * 0.1f)) * s.grow);
    }

    /** Темна рука під рукавицею. */
    private void sleeve() {
        tube(new float[][]{{-0.9f, 0, 0}, {-0.3f, 0, 0}, {0.1f, 0, 0}, {0.36f, 0, 0}}, new float[]{0.115f, 0.1f, 0.092f, 0.078f}, 10, new int[]{BLACK, BLACK, skin.dark, BLACK}, 0, 0.35f, HIDE);
    }

    // ---- Леза ----

    /** Точка перерізу леза: s - упоперек від 0 до 1, h - висота над площиною, колір, світіння, прожилки, чи належить жолобу. */
    record Cut(float s, float h, int color, float lit, float vein, boolean groove) {
        Cut(float s, float h, int color, float lit, float vein) {
            this(s, h, color, lit, vein, false);
        }
    }

    /**
     * Лезо, натягнуте на переріз: l і r - його лінії обабіч, thick - товщина на кожній станції, deep - наскільки там прорізано жолоб.
     */
    void loft(float[][] l, float[][] r, float[] thick, float[] deep, Cut[] cut, int material) {
        int n = l.length, m = cut.length, skip = s.rich || n < 8 ? 1 : 2; // здалеку вистачає кожної другої станції
        for (int z = -1; z <= 1; z += 2) for (int k = 0; k < m - 1; k++) {
            Cut p = cut[k], q = cut[k + 1];
            if (p.s == q.s && Math.abs(p.h - q.h) < 0.01f) continue; // лише зміна кольору на ребрі
            for (int i = 0; i < n - 1; i += skip) {
                int j = Math.min(n - 1, i + skip);
                float g0 = deep == null ? 0 : deep[i], g1 = deep == null ? 0 : deep[j], t0 = tone(i, n), t1 = tone(j, n);
                float[] a = station(l[i], r[i], thick[i] * z, p, g0), b = station(l[i], r[i], thick[i] * z, q, g0), c = station(l[j], r[j], thick[j] * z, q, g1), d = station(l[j], r[j], thick[j] * z, p, g1);
                boolean groove = p.groove && q.groove;
                float lit = groove ? Math.max(p.lit, q.lit) * (g0 + g1) / 2 : (p.lit + q.lit) / 2;
                out.face(a, b, c, d, paint(p, g0, t0), paint(q, g0, t0), paint(q, g1, t1), paint(p, g1, t1), lit, (p.vein + q.vein) / 2, material, null);
            }
        }
    }

    /** Лезо темніше біля кореня, а кожна станція ледь інша: видно, що його кували. */
    private static float tone(int i, int n) {
        return (0.72f + 0.28f * Math.min(1, i / (n * 0.3f))) * (i % 2 == 0 ? 1.04f : 0.95f);
    }

    private int paint(Cut c, float deep, float tone) {
        int color = c.groove ? blend(skin.dark, c.color, deep) : c.color;
        return c.lit > 0.5f ? color : shade(color, tone);
    }

    private static float[] station(float[] l, float[] r, float c, Cut p, float deep) {
        float h = p.groove ? 0.96f + (p.h - 0.96f) * deep : p.h;
        return new float[]{l[0] + (r[0] - l[0]) * p.s, l[1] + (r[1] - l[1]) * p.s, c * h};
    }

    /** Світло вздовж ріжучого краю. */
    void edge(float[][] line, float wide, float power) {
        for (int i = 0; i < line.length - 1; i++) {
            out.beam(q(line[i], 0), q(line[i + 1], 0), wide, skin.glow, 0.5f * power);
            out.beam(q(line[i], 0), q(line[i + 1], 0), wide * 0.22f, skin.core, 0.75f * power);
        }
    }

    /** Дим, що злизує з краю: темні язики тягнуться назад, до руків'я. away - куди від леза, 1 або -1. */
    void fumes(float[][] line, float away, int count, float length) {
        if (!s.rich || s.grow < 0.6f) return;
        for (int i = 0; i < count; i++) {
            float k = (i * 0.618f + time * 0.006f) % 1, f = k * (line.length - 1.001f), life = (time * 0.028f + i * 0.37f) % 1;
            int j = (int) f;
            float[] at = mix(line[j], line[j + 1], f - j);
            float wide = 0.075f * (1 - 0.4f * k), fade = sin(life * PI) * 0.4f;
            for (int m = 0; m < 5; m++) { // клубки, що рідшають і розходяться
                float t = m / 5f, wave = sin(time * 0.11f + i * 2.1f + t * 3);
                float[] v = {at[0] - length * t * (0.4f + life), at[1] + away * (0.012f + 0.09f * t * life) + 0.02f * wave * t, 0.03f * sin(i * 3.7f + time * 0.07f) * t};
                out.smoke(v, v, wide * (1 + 0.9f * t + 0.5f * life), 0, BLACK, fade * (1 - t), 0);
            }
        }
    }

    // ---- Руни ----

    /** Знаки з рисок у сітці 2 на 4: {x0, y0, x1, y1, ...}. */
    private static final int[][] GLYPHS = {
            {0, 0, 0, 4, 0, 4, 2, 2, 0, 1, 2, 3}, {1, 0, 1, 4, 0, 1, 2, 1, 0, 3, 2, 3}, {0, 0, 2, 2, 2, 2, 0, 4, 0, 2, 2, 2},
            {0, 0, 0, 3, 2, 0, 2, 3, 0, 3, 1, 4, 2, 3, 1, 4}, {0, 4, 2, 4, 1, 4, 1, 0, 0, 1, 2, 1}, {0, 0, 1, 2, 2, 0, 1, 2, 1, 2, 1, 4},
            {0, 1, 2, 3, 2, 1, 0, 3, 1, 0, 1, 4}, {0, 0, 2, 0, 2, 0, 0, 4, 0, 4, 2, 4}};

    /** Руни вздовж лінії: світло перебігає ними від руків'я до вістря. across - зсув убік, c - висота над лезом. */
    void runes(float from, float to, float across, float size, int count, float c, float taper) {
        if (!s.rich) return;
        for (int i = 0; i < count; i++) {
            float t = count == 1 ? 0.5f : i / (count - 1f), a = from + (to - from) * t, wave = Math.max(0, sin(time * 0.09f - t * 4.2f));
            float power = 0.25f + 0.75f * wave * wave * wave, k = size * (1 - taper * t);
            glyph(p(a, across * (1 - taper * t)), new float[]{1, 0}, k, i * 3 + (across > 0 ? 1 : 5), c * (1 - taper * 0.8f * t), power);
        }
    }

    void glyph(float[] at, float[] along, float size, int which, float c, float power) {
        int[] g = GLYPHS[Math.floorMod(which, GLYPHS.length)];
        int color = blend(skin.glow, skin.core, power);
        for (int i = 0; i < g.length; i += 4) for (int z = -1; z <= 1; z += 2) {
            float x0 = (g[i + 1] - 2) * 0.25f * size, y0 = (g[i] - 1) * 0.3f * size, x1 = (g[i + 3] - 2) * 0.25f * size, y1 = (g[i + 2] - 1) * 0.3f * size, l = (float) Math.sqrt((x1 - x0) * (x1 - x0) + (y1 - y0) * (y1 - y0)), w = size * 0.05f, nx = -(y1 - y0) / l * w, ny = (x1 - x0) / l * w;
            float[][] v = {{x0 + nx, y0 + ny}, {x1 + nx, y1 + ny}, {x1 - nx, y1 - ny}, {x0 - nx, y0 - ny}}, o = new float[4][];
            for (int j = 0; j < 4; j++) o[j] = new float[]{at[0] + v[j][0] * along[0] - v[j][1] * along[1], at[1] + v[j][0] * along[1] + v[j][1] * along[0], c * z};
            out.face(o[0], o[1], o[2], o[3], shade(color, 0.35f + 0.65f * power), 1);
        }
        out.spot(new float[]{at[0], at[1], 0}, size * 2.2f, skin.glow, 0.55f * power);
    }

    // ---- Прикраси ----

    /** Огранений самоцвіт: вісім боків, пласка верхівка, іскра всередині. */
    void gem(float a, float b, float la, float lb, float thick) {
        int n = 8;
        float beat = 0.8f + 0.2f * sin(time * 0.13f + a * 9);
        for (int z = -1; z <= 1; z += 2) {
            float c = z * thick;
            for (int i = 0; i < n; i++) {
                float w0 = i * TAU / n, w1 = (i + 1) * TAU / n;
                float[] o0 = q(p(a + cos(w0) * la, b + sin(w0) * lb), 0), o1 = q(p(a + cos(w1) * la, b + sin(w1) * lb), 0), m0 = q(p(a + cos(w0) * la * 0.62f, b + sin(w0) * lb * 0.62f), c * 0.82f), m1 = q(p(a + cos(w1) * la * 0.62f, b + sin(w1) * lb * 0.62f), c * 0.82f), t = q(p(a, b), c);
                int side = blend(skin.glow, skin.edge, ((i * 3) % 8) / 7f), top = blend(skin.edge, skin.core, ((i * 5 + 2) % 8) / 7f);
                out.face(o0, o1, m1, m0, shade(side, 0.45f), shade(side, 0.45f), side, side, 0.8f, 0, CRYSTAL, null);
                out.face(m0, m1, t, t, top, top, skin.core, skin.core, 1, 0, CRYSTAL, null);
            }
        }
        out.spot(q(p(a, b), 0), Math.max(la, lb) * 5.5f, skin.glow, 0.7f * beat);
        out.spot(q(p(a, b), 0), Math.max(la, lb) * 1.8f, skin.core, 0.5f * beat);
    }

    /** Точене кільце: r - радіуси вздовж осі. */
    void moulding(float from, float to, float... r) {
        float[][] c = new float[r.length][];
        int[] color = new int[r.length];
        for (int i = 0; i < r.length; i++) {
            c[i] = new float[]{from + (to - from) * i / (r.length - 1f), 0, 0};
            color[i] = i == 0 || i == r.length - 1 ? skin.dark : r[i] >= r[Math.max(0, i - 1)] && r[i] >= r[Math.min(r.length - 1, i + 1)] ? skin.lite : skin.mid;
        }
        tube(c, r, 10, color, 0, 0, STEEL);
    }

    /** Світний обідок довкола держака. */
    void halo(float a, float r) {
        tube(new float[][]{{a - 0.004f, 0, 0}, {a, 0, 0}, {a + 0.004f, 0, 0}}, new float[]{r * 0.97f, r * 1.06f, r * 0.97f}, 10, new int[]{skin.edge, skin.core, skin.edge}, 1, 0, STEEL);
        out.spot(new float[]{a, 0, 0}, r * 6, skin.glow, 0.4f);
    }

    /** Обмотка двома ременями навхрест: поміж ними ромби темного осердя. */
    void wrap(float from, float to, float r) {
        tube(new float[][]{{from, 0, 0}, {(from + to) / 2, 0, 0}, {to, 0, 0}}, new float[]{r * 0.9f, r * 1.02f, r * 0.92f}, 10, new int[]{BLACK, BLACK, BLACK}, 0, 0.5f, STEEL);
        float turns = (to - from) / 0.075f;
        int n = s.rich ? Math.round(turns * 10) : Math.round(turns * 6);
        for (int dir = -1; dir <= 1; dir += 2) {
            float[][] last = null;
            for (int i = 0; i <= n; i++) {
                float t = i / (float) n, w = dir * t * turns * TAU + (dir > 0 ? 0 : PI), a = from + (to - from) * t, rr = r * (1.13f + (dir > 0 ? 0.03f : 0) + 0.1f * sin(t * PI)), half = 0.012f;
                float[][] now = {{a - half, cos(w) * rr * 0.97f, sin(w) * rr * 0.97f}, {a, cos(w) * rr * 1.05f, sin(w) * rr * 1.05f}, {a + half, cos(w) * rr * 0.97f, sin(w) * rr * 0.97f}};
                if (last != null) {
                    int c = i % 2 == 0 ? skin.mid : shade(skin.mid, 0.85f);
                    out.face(last[0], last[1], now[1], now[0], shade(c, 0.6f), skin.lite, skin.lite, shade(c, 0.6f), 0, 0, HIDE, null);
                    out.face(last[1], last[2], now[2], now[1], skin.lite, shade(c, 0.6f), shade(c, 0.6f), skin.lite, 0, 0, HIDE, null);
                }
                last = now;
            }
        }
    }

    /** Ланцюжок із підвіскою, що гойдається. */
    void chain(float a, float b, int links, float size) {
        if (!s.rich) return;
        float sway = 0.35f * sin(time * 0.06f) + 0.15f * sin(time * 0.13f + 1) + s.spread * 0.9f, x = a, y = b;
        for (int i = 0; i < links; i++) {
            float w = sway * (0.4f + 0.6f * i / links), dx = -cos(w) * size * 1.5f, dy = -sin(w) * size * 1.5f;
            float[][] c = new float[7][];
            float[] r = new float[7];
            int[] color = new int[7];
            for (int k = 0; k < 7; k++) {
                float t = k * TAU / 6, u = cos(t) * size, v = sin(t) * size * 0.55f, l = (float) Math.sqrt(dx * dx + dy * dy), ex = dx / l, ey = dy / l;
                boolean flat = i % 2 == 0;
                c[k] = new float[]{x + dx * 0.5f + ex * u - (flat ? ey * v : 0), y + dy * 0.5f + ey * u + (flat ? ex * v : 0), flat ? 0 : v};
                r[k] = size * 0.2f;
                color[k] = k % 3 == 0 ? skin.lite : skin.mid;
            }
            tube(c, r, 4, color, 0, 0, STEEL);
            x += dx;
            y += dy;
        }
        float w = sway * 1.1f, cx = -cos(w), cy = -sin(w);
        crystal(new float[]{x + cx * size * 2.4f, y + cy * size * 2.4f, 0}, new float[]{cx, cy, 0}, size * 3, size * 1.1f, 3, time * 0.05f, 0.55f);
    }

    /** Довгастий кристал: дві піраміди основа до основи. */
    void crystal(float[] at, float[] dir, float length, float wide, int seed, float turn, float lit) {
        float[] d = dir.clone();
        norm(d);
        float[] x = Math.abs(d[2]) < 0.85f ? cross(d, new float[]{0, 0, 1}) : cross(d, new float[]{0, 1, 0});
        norm(x);
        float[] y = cross(d, x);
        int n = 4;
        float[][] ring = new float[n][];
        float shift = length * 0.12f;
        for (int i = 0; i < n; i++) {
            float w = turn + i * TAU / n, r = wide * (i % 2 == 0 ? 1 : 0.7f), u = cos(w) * r, v = sin(w) * r;
            ring[i] = new float[]{at[0] - d[0] * shift + x[0] * u + y[0] * v, at[1] - d[1] * shift + x[1] * u + y[1] * v, at[2] - d[2] * shift + x[2] * u + y[2] * v};
        }
        float[] top = {at[0] + d[0] * length, at[1] + d[1] * length, at[2] + d[2] * length}, low = {at[0] - d[0] * length * 0.75f, at[1] - d[1] * length * 0.75f, at[2] - d[2] * length * 0.75f};
        for (int i = 0; i < n; i++) {
            int c = blend(skin.mid, skin.lite, ((i * 3 + seed) % 5) / 4f), e = blend(c, skin.edge, 0.45f);
            out.face(ring[i], ring[(i + 1) % n], top, top, c, c, e, e, lit, 0, CRYSTAL, null);
            out.face(ring[i], ring[(i + 1) % n], low, low, shade(c, 0.75f), shade(c, 0.75f), skin.dark, skin.dark, lit * 0.6f, 0, CRYSTAL, null);
        }
    }

    // ---- Труби ----

    void tube(float[][] c, float[] r, int sides, int[] color, float lit, float vein, int material) {
        int n = c.length;
        if (!s.rich) sides = Math.max(4, sides * 2 / 3);
        float[][] last = null;
        float along = 0;
        float[] first = null;
        for (int i = 0; i < n; i++) {
            float[] d = sub(c[Math.min(n - 1, i + 1)], c[Math.max(0, i - 1)]);
            norm(d);
            float[] x;
            if (first == null) x = Math.abs(d[2]) < 0.85f ? cross(d, new float[]{0, 0, 1}) : cross(d, new float[]{0, 1, 0});
            else { // переносимо попередній напрям, щоб трубу не перекручувало
                float k = first[0] * d[0] + first[1] * d[1] + first[2] * d[2];
                x = new float[]{first[0] - d[0] * k, first[1] - d[1] * k, first[2] - d[2] * k};
            }
            norm(x);
            first = x;
            float[] y = cross(d, x);
            float[][] ring = new float[sides + 1][];
            for (int k = 0; k <= sides; k++) {
                float w = k * TAU / sides, cw = cos(w) * r[i], sw = sin(w) * r[i];
                ring[k] = new float[]{c[i][0] + x[0] * cw + y[0] * sw, c[i][1] + x[1] * cw + y[1] * sw, c[i][2] + x[2] * cw + y[2] * sw};
            }
            float step = i == 0 ? 0 : len(sub(c[i], c[i - 1]));
            if (last != null) for (int k = 0; k < sides; k++) {
                float around = TAU * Math.max(r[i], 0.01f), v0 = around * k / sides, v1 = around * (k + 1) / sides;
                int c0 = color[i - 1], c1 = color[i];
                out.face(last[k], last[k + 1], ring[k + 1], ring[k], c0, c0, c1, c1, lit, vein, material, new float[]{along, v0, along, v1, along + step, v1, along + step, v0});
            }
            along += step;
            if ((i == 0 || i == n - 1) && r[i] > 0.012f) for (int k = 0; k < sides; k++) out.face(ring[k], ring[k + 1], c[i], c[i], color[i], color[i], shade(color[i], 0.8f), shade(color[i], 0.8f), lit, 0, material, null);
            last = ring;
        }
    }

    void line(float[] a, float[] b, float half, int color, float lit) {
        tube(new float[][]{a, b}, new float[]{half, half}, 3, new int[]{color, color}, lit, 0, STEEL);
    }

    // ---- Спільні для всіх поколінь контури ----

    /** Точка вигину коси: t від держака до кінчика; повертає {a, b, нормаль a, нормаль b} назовні. */
    static float[] sickle(float t) {
        float u = 1 - t, x = u * u * u * 0.84f + 3 * u * u * t * 0.60f + 3 * u * t * t * 0.16f - t * t * t * 0.06f, y = u * u * u * 0.80f + 3 * u * u * t * 1.12f + 3 * u * t * t * 1.05f + t * t * t * 0.46f;
        float dx = 3 * u * u * (0.60f - 0.84f) + 6 * u * t * (0.16f - 0.60f) + 3 * t * t * (-0.06f - 0.16f), dy = 3 * u * u * (1.12f - 0.80f) + 6 * u * t * (1.05f - 1.12f) + 3 * t * t * (0.46f - 1.05f);
        float l = (float) Math.sqrt(dx * dx + dy * dy), nx = dy / l, ny = -dx / l, d = 0.70710678f;
        return new float[]{d * (x + y - 1), d * (x - y), d * (nx + ny), d * (nx - ny)};
    }

    /** Точка леза короткого серпа, у тому ж вигляді, що й {@link #sickle}. */
    static float[] kama(float t) {
        float u = 1 - t, a = u * u * u * 0.2f + 3 * u * u * t * 0.31f + 3 * u * t * t * 0.27f + t * t * t * 0.0f, b = -(3 * u * u * t * 0.17f + 3 * u * t * t * 0.42f + t * t * t * 0.53f);
        float da = 3 * u * u * 0.11f + 6 * u * t * -0.04f + 3 * t * t * -0.27f, db = -(3 * u * u * 0.17f + 6 * u * t * 0.25f + 3 * t * t * 0.11f), l = (float) Math.sqrt(da * da + db * db);
        return new float[]{a, b, -db / l, da / l};
    }

    /** Кільце, крізь яке проходить ланцюг. */
    void eyelet(float a, float r, float thick) {
        int n = 12;
        float[][] c = new float[n + 1][];
        float[] w = new float[n + 1];
        int[] color = new int[n + 1];
        for (int i = 0; i <= n; i++) {
            float t = i * TAU / n;
            c[i] = new float[]{a + cos(t) * r, sin(t) * r, 0};
            w[i] = thick;
            color[i] = i % 3 == 0 ? skin.lite : skin.mid;
        }
        tube(c, w, 6, color, 0, 0.2f, STEEL);
    }

    /** Точка плеча лука: k - верхнє чи нижнє, t від руків'я до кінця; {a, b, нормаль a, нормаль b} до спинки. */
    float[] limb(int k, float t) {
        float[] p = limbAt(k, t), q = limbAt(k, Math.min(1.02f, t + 0.02f)), o = limbAt(k, Math.max(-0.02f, t - 0.02f));
        float da = q[0] - o[0], db = q[1] - o[1], l = (float) Math.sqrt(da * da + db * db);
        return new float[]{p[0], p[1], db / l * k, -da / l * k};
    }

    private float[] limbAt(int k, float t) {
        float along = k * (0.07f + 0.62f * t) * (1 - 0.08f * s.pull * t), arc = 0.36f * (1 - t * t) + 0.15f * (float) Math.pow(Math.max(0, t), 6) - 0.1f * s.pull * t * t;
        return bowAt(along, arc);
    }

    static float[] bowAt(float along, float away) {
        return new float[]{along, 0.085f - away};
    }

    /** Тятива й стріла з чистого світла. */
    void string() {
        if (s.grow < 0.85f) return;
        float pull = s.pull, hum = pull > 0.02f ? 0 : 0.004f * sin(time * 1.9f) * sin(time * 0.11f);
        float[] top = limb(1, 0.97f), low = limb(-1, 0.97f), up = {top[0], top[1] + 0.01f, 0}, down = {low[0], low[1] + 0.01f, 0}, nock = q(bowAt(0, 0.1f - 0.485f * pull + hum), 0);
        for (float[] end : new float[][]{up, down}) {
            line(end, nock, 0.0028f, skin.core, 1);
            out.beam(end, nock, 0.032f, skin.glow, 0.6f + 0.6f * pull);
            for (int i = 0; i < 2; i++) out.spot(lerp(end, nock, (time * 0.02f + i * 0.5f) % 1), 0.05f, skin.edge, 0.7f); // світло перебігає тятивою
        }
        if (pull < 0.04f) return;
        float[] tip = q(bowAt(0, 0.62f - 0.1f * pull), 0), neck = lerp(nock, tip, 0.8f);
        float beat = 1 + 0.12f * s.charge * sin(time * 1.7f);
        tube(new float[][]{nock, lerp(nock, neck, 0.5f), neck}, new float[]{0.006f, 0.009f, 0.008f}, 6, new int[]{skin.mid, skin.lite, skin.edge}, 0.35f, 0, STEEL);
        for (int k = 0; k < 3; k++) { // оперення
            float w = k * TAU / 3 + time * 0.08f, x = cos(w), y = sin(w);
            float[] n0 = lerp(nock, tip, 0.03f), n1 = lerp(nock, tip, 0.19f);
            out.face(n0, new float[]{n0[0] + x * 0.034f, n0[1] - 0.02f, n0[2] + y * 0.034f}, new float[]{n1[0] + x * 0.012f, n1[1], n1[2] + y * 0.012f}, n1, skin.mid, skin.edge, skin.edge, skin.mid, 0.6f, 0, CRYSTAL, null);
        }
        float spin = time * (0.1f + 0.5f * s.charge);
        for (int k = 0; k < 4; k++) {
            float w = k * PI / 2 + spin, x = cos(w) * 0.036f * beat, y = sin(w) * 0.036f * beat, x1 = cos(w + PI / 2) * 0.036f * beat, y1 = sin(w + PI / 2) * 0.036f * beat;
            float[] a = {neck[0] + x, neck[1], neck[2] + y}, b = {neck[0] + x1, neck[1], neck[2] + y1}, back = lerp(nock, tip, 0.72f);
            out.face(a, b, tip, tip, skin.edge, skin.edge, skin.core, skin.core, 1, 0, CRYSTAL, null);
            out.face(a, b, back, back, skin.lite, skin.lite, skin.mid, skin.mid, 0.4f, 0, CRYSTAL, null);
        }
        out.beam(nock, tip, 0.045f + 0.085f * s.charge, skin.glow, 0.7f * pull + 1.2f * s.charge);
        out.spot(tip, 0.12f + 0.3f * s.charge * beat, skin.glow, 0.6f * pull + s.charge);
        if (s.charge > 0.02f) for (int i = 0; i < 9; i++) { // сила стягується до вістря
            float t = 1 - (time * 0.045f + i * 0.111f) % 1, w = i * 2.4f + time * 0.08f, r = 0.05f + 0.34f * t;
            out.spot(new float[]{tip[0] + cos(w) * r, tip[1] + 0.12f * t, tip[2] + sin(w) * r}, 0.05f * (1.2f - t), skin.edge, s.charge);
        }
    }

    /** Накопичений удар рукавиці: сила стягується до кулака. */
    void surge() {
        float hot = s.charge;
        if (hot < 0.02f) return;
        out.spot(new float[]{0.5f, 0, 0.02f}, 0.35f + 0.5f * hot, skin.glow, hot * (0.9f + 0.25f * sin(time * 1.7f)));
        for (int i = 0; i < 14; i++) {
            float t = 1 - (time * 0.05f + i * 0.0714f) % 1, w = i * 2.4f + time * 0.06f, r = 0.09f + 0.5f * t;
            float[] at = {0.45f + 0.28f * t * sin(i * 3f), cos(w) * r, sin(w) * r}, on = {0.45f + 0.24f * t * sin(i * 3f), cos(w + 0.25f) * r * 0.86f, sin(w + 0.25f) * r * 0.86f};
            out.beam(at, on, 0.028f * (1.2f - t), i % 3 == 0 ? skin.core : skin.edge, hot);
            if (i % 2 == 0) out.smoke(at, on, 0.05f, 0.02f, BLACK, 0.4f * hot, 0);
        }
    }

    // ---- Точки ----

    /** Поки зброя витікає в руку, усе за руків'ям ще коротше й тонше. */
    float[] p(float a, float b) {
        if (s.grow >= 1) return new float[]{a, b};
        float g = Math.max(0.02f, s.grow);
        return new float[]{a > root ? root + (a - root) * g : a, b * (0.35f + 0.65f * g)};
    }

    static float[] q(float[] ab, float c) {
        return new float[]{ab[0], ab[1], c};
    }

    static float[] mix(float[] a, float[] b, float t) {
        return new float[]{a[0] + (b[0] - a[0]) * t, a[1] + (b[1] - a[1]) * t};
    }

    static float[] lerp(float[] a, float[] b, float t) {
        return new float[]{a[0] + (b[0] - a[0]) * t, a[1] + (b[1] - a[1]) * t, a[2] + (b[2] - a[2]) * t};
    }

    /** Катмулл-Ром по точках будь-якої розмірності. */
    static float[] spline(float[][] c, float t) {
        int n = c.length - 1, dim = c[0].length;
        float f = Math.max(0, Math.min(n - 1e-4f, t * n));
        int i = (int) f;
        f -= i;
        float[] a = c[Math.max(0, i - 1)], b = c[i], d = c[i + 1], e = c[Math.min(n, i + 2)], r = new float[dim];
        for (int k = 0; k < dim; k++) r[k] = 0.5f * (2 * b[k] + (d[k] - a[k]) * f + (2 * a[k] - 5 * b[k] + 4 * d[k] - e[k]) * f * f + (3 * b[k] - a[k] - 3 * d[k] + e[k]) * f * f * f);
        return r;
    }

    static float[] fill(int n, float v) {
        float[] r = new float[n];
        Arrays.fill(r, v);
        return r;
    }

    static int blend(int a, int b, float t) {
        t = clamp(t, 0, 1);
        int r = 0;
        for (int i = 16; i >= 0; i -= 8) r |= Math.round((a >> i & 255) + ((b >> i & 255) - (a >> i & 255)) * t) << i;
        return r;
    }

    static int shade(int c, float k) {
        int r = 0;
        for (int i = 16; i >= 0; i -= 8) r |= Math.min(255, Math.round((c >> i & 255) * k)) << i;
        return r;
    }

    static float[] sub(float[] a, float[] b) {
        return new float[]{a[0] - b[0], a[1] - b[1], a[2] - b[2]};
    }

    static float[] cross(float[] a, float[] b) {
        return new float[]{a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0]};
    }

    static float len(float[] v) {
        return (float) Math.sqrt(v[0] * v[0] + v[1] * v[1] + v[2] * v[2]);
    }

    static void norm(float[] v) {
        float l = len(v);
        if (l < 1e-7f) return;
        v[0] /= l;
        v[1] /= l;
        v[2] /= l;
    }

    static float ease(float t) {
        t = clamp(t, 0, 1);
        return t * t * (3 - 2 * t);
    }

    static float clamp(float v, float lo, float hi) {
        return Math.max(lo, Math.min(hi, v));
    }

    static float sin(float a) {
        return (float) Math.sin(a);
    }

    static float cos(float a) {
        return (float) Math.cos(a);
    }
}
