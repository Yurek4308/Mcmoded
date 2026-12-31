package ua.shadowself.client;

/**
 * Назирець: задовгий, затонкий, чорний, а лице, кисті й ступні бліді, ніби виступають із темряви самі. Повік нема.
 * Стоїть на тому, за що справді тримається ({@link Prowl}), а голова завжди обернена до того, на кого дивиться. Чиста математика.
 */
final class Follower extends Brush {
    static final class Skin extends Hide {
        private static final Sheet SHEET = new Sheet();
        /** Лице вдвічі дрібніше за решту: верх 16 на 14, щелепа 16 на 6. */
        static final Box FACE = SHEET.box(-8, 6, 0, 16, 14, 2), JAW = SHEET.box(-8, -6, 0, 16, 6, 2), CHIN = SHEET.box(-6, -6, -9, 12, 2, 9), MAW = SHEET.box(-6, -4, -4, 12, 10, 4);
        static final Box SKULL = SHEET.box(-3.8f, 2.6f, -7.6f, 7.6f, 7.2f, 7.8f), NECK = SHEET.box(-1.1f, 0, -1.1f, 2.2f, 9, 2.2f);
        static final Box CHEST = SHEET.box(-4.5f, 0, -2.5f, 9, 11, 5), BELLY = SHEET.box(-2.6f, -1, -1.4f, 5.2f, 10, 2.8f), HIPS = SHEET.box(-3.6f, -3, -1.8f, 7.2f, 5, 3.6f), BLADE = SHEET.box(-1.8f, -3, -0.6f, 3.6f, 6, 1.2f);
        static final Box UPPER = SHEET.box(-1.2f, -14, -1.2f, 2.4f, 14, 2.4f), FORE = SHEET.box(-1, -15, -1, 2, 15, 2), KNOB = SHEET.box(-1.4f, -1.4f, -1.4f, 2.8f, 2.8f, 2.8f);
        static final Box PALM = SHEET.box(-1.8f, -0.7f, 0, 3.6f, 1.4f, 4), BONE = SHEET.box(-0.45f, -0.45f, 0, 0.9f, 0.9f, 3.4f), CLAW = SHEET.box(-0.4f, -0.4f, 0, 0.8f, 0.8f, 3);
        static final Box THIGH = SHEET.box(-1.6f, -13, -1.6f, 3.2f, 13, 3.2f), SHIN = SHEET.box(-1.1f, -13, -1.1f, 2.2f, 13, 2.2f), SOLE = SHEET.box(-1.4f, -0.6f, -1.6f, 2.8f, 1.3f, 5.6f), PLAIN = SHEET.box(-4, -4, -4, 8, 8, 8);
        /** Наскільки розтягнена посмішка. */
        float smile;

        Skin() {
            super(STALK);
            grain(PLAIN);
            flow(0);
        }

        private int flesh(int f, float x, float y, float z, float pale, int seed) {
            float h = hash(Math.round(x * 1.3f), Math.round(y * 0.8f), Math.round(z * 1.3f) + seed), v = pale + (h - 0.5f) * 0.8f + (f == TOP ? 0.3f : f == BOTTOM ? -0.4f : 0);
            return v > 3.2f ? PLATE + (v > 4.3f ? 2 : v > 3.7f ? 1 : 0) : Math.max(0, Math.min(5, Math.round(v * 1.45f)));
        }

        @Override
        void flow(float time) {
            this.time = time;
            // Ребра проступають крізь шкіру, а між ними западини
            paint(CHEST, (f, u, v, x, y, z) -> {
                if (f == BACK) return Math.abs(x) < 1 ? v % 2 == 0 ? PLATE : 0 : flesh(f, x, y, z, 1.1f, 1);
                return f != TOP && f != BOTTOM && (v + 8 - (int) (Math.abs(x) * 0.5f)) % 3 == 0 && Math.abs(x) > 0.8f ? v > 8 ? 4 : hash(u, v, 3) > 0.7f ? PLATE : 5 : f == FRONT && Math.abs(x) < 0.8f && v < 8 ? 4 : flesh(f, x, y, z, 0.2f, 1);
            });
            paint(BELLY, (f, u, v, x, y, z) -> f == BACK && Math.abs(x) < 1 ? v % 2 == 0 ? PLATE : 0 : flesh(f, x, y, z, 0.6f, 2));
            paint(HIPS, (f, u, v, x, y, z) -> v == 0 && Math.abs(x) > 2 ? 5 : flesh(f, x, y, z, 0.8f, 3));
            paint(BLADE, (f, u, v, x, y, z) -> f == BACK ? v == 0 || u == 0 ? 5 : 4 : 2);
            paint(NECK, (f, u, v, x, y, z) -> f == FRONT ? u == 0 ? 5 : v % 3 == 0 ? 3 : 4 : f == BACK ? v % 2 == 0 ? PLATE : 1 : 3);
            paint(UPPER, (f, u, v, x, y, z) -> flesh(f, x, y, z, 0.7f + (u == 0 ? 0.9f : 0), 5));
            paint(FORE, (f, u, v, x, y, z) -> flesh(f, x, y, z, 1.2f - y * 0.19f, 6)); // що далі від тіла, то блідіше
            paint(KNOB, (f, u, v, x, y, z) -> flesh(f, x, y, z, 3, 7));
            paint(PALM, (f, u, v, x, y, z) -> f == TOP ? u % 2 == 0 ? PLATE + 2 : PLATE + 1 : PLATE + 1);
            paint(BONE, (f, u, v, x, y, z) -> PLATE + (z < 0.9f ? 1 : 2));
            paint(CLAW, (f, u, v, x, y, z) -> z > 1.9f ? 0 : PLATE + (z < 0.9f ? 1 : 2));
            paint(THIGH, (f, u, v, x, y, z) -> flesh(f, x, y, z, 0.6f, 8));
            paint(SHIN, (f, u, v, x, y, z) -> flesh(f, x, y, z, 0.9f - y * 0.16f + (f == FRONT && u == 1 ? 0.8f : 0), 9));
            paint(SOLE, (f, u, v, x, y, z) -> z > 2.6f ? u % 2 == 0 ? PLATE + 1 : 1 : PLATE + (f == TOP ? 1 : 0));
            paint(SKULL, (f, u, v, x, y, z) -> f == BOTTOM ? 1 : hash(u, v, f + 20) > (f == TOP ? 0.45f : 0.62f) ? 1 : PLATE + (hash(u, v, f) > 0.6f ? 1 : 0)); // крізь рідке волосся видно шкіру
            paint(MAW, (f, u, v, x, y, z) -> f == BACK ? 0 : hash(u, v, f) > 0.75f ? GLOW : 0);
            paint(CHIN, (f, u, v, x, y, z) -> f == TOP ? hash(u, v, 4) > 0.6f ? GLOW : 0 : PLATE);
            paint(FACE, (f, u, v, x, y, z) -> f == FRONT ? face(u, v) : f == BACK ? -1 : PLATE + 1);
            paint(JAW, (f, u, v, x, y, z) -> f == FRONT ? face(u, v + 14) : f == BACK ? 0 : f == TOP ? u % 2 == 0 && u > 1 && u < 14 ? PLATE + 3 : 0 : PLATE);
        }

        /** Лице 16 на 20, рахуючи згори. Людське, тільки розтягнуте на чомусь іншому. */
        private int face(int u, int v) {
            float x = Math.abs(u - 7.5f);
            if (v < 2 && x > 5.6f + v || v > 15 && x > 7.6f - (v - 15) * 0.9f) return -1;
            // Очниця, у ній око без повік
            float ex = x - 3.5f, ey = v - 6, hole = sq(ex / 2.75f) + sq((ey - 0.3f) / 3.1f), ball = sq(ex / 1.6f) + sq(ey / 1.6f);
            if (ball < 1) return ex > 0.5f && v == 7 ? GLOW : GLOW + 1;
            if (hole < 1) return hole > 0.72f && ey > 0 ? 2 : 0;
            if (hole < 1.5f) return ey > 0 ? 3 : 4;
            if (v >= 9 && v <= 11 && x < 1.6f) return v == 11 && x > 0.3f ? 0 : v == 9 ? PLATE + 1 : PLATE;
            // Рот: дуга, що задирається до вух, із двома рядами людських зубів
            float wide = 2.6f + 4.9f * smile, k = x / wide;
            if (k <= 1) {
                float mid = 14.1f - 4.6f * smile * k * k, half = (0.35f + 2 * smile) * (1 - 0.45f * k * k), d = v - mid;
                if (Math.abs(d) <= half) {
                    if (half < 0.8f || Math.abs(d) < 0.42f) return 0;
                    if (Math.abs(d) > half - 0.7f && smile > 0.6f) return GLOW; // ясна
                    return k > 0.86f ? 0 : u % 2 == 0 ? PLATE + 3 : hash(u, v > mid ? 1 : 0, 2) > 0.7f ? 1 : PLATE + 2;
                }
                if (Math.abs(d) <= half + 0.9f) return smile > 0.4f ? 4 : PLATE;
            }
            // Складки, що тягнуться від кутів рота, жили на скронях
            if (smile > 0.5f && x > wide - 0.3f && x < wide + 0.9f && v > 6 && v < 13) return 4;
            if (x > 5.6f && v > 9) return PLATE;
            if (hash(u / 2, v, 31) > 0.9f) return PLATE;
            return PLATE + (v < 3 || x > 6 ? 1 : hash(u, v, 11) > 0.35f ? 3 : 2);
        }
    }

    /** Де тіло, куди верх, куди перед; за що тримаються руки й ноги. Усе в осях світу. */
    float[] at = {0, 1, 0}, up = {0, 1, 0}, fwd = {0, 0, 1};
    final float[][] grip = new float[4][], gripUp = new float[4][];
    final float[] held = new float[4];
    /** Відстань до опори, випростаність, сидіння, витягнута шия, нахил убік, політ, швидкість, вигин у повороті. */
    float high = 0.6f, stand = 1, sit, reach, lean, air, speed, bend;
    /** Яка частина стрибка позаду; на скільки стиснувся перед ним і просів після; хто з рук і ніг зараз у повітрі. */
    float hop, coil, squash;
    /** Яка рука в стрибку попереду: ліва 0, права 1. Штовхає нога навхрест. */
    int lead;
    /** Куди верх того, на що летить. */
    float[] land = {0, 1, 0};
    final float[] fly = new float[4];
    /** Скільки кроків ступлено дробом, наскільки йде, і де в кроці кожна кінцівка (-1 - стоїть). */
    float phase, go;
    final float[] step = {-1, -1, -1, -1};
    /** Куди визирає стоячи: 1 - ліворуч, -1 - праворуч. */
    float side = 1;
    /** Точка, на яку дивиться. */
    float[] eye = {0, 1.6f, 6};
    /** Нахил голови, наскільки вона випростана відносно світу, посмішка, відкритий рот, руки на твоїх очах, замах, трясіння. */
    float roll, level = 1, smile, gape, cover, strike, fury;
    int seed;
    /** На скільки повернуто лікоть чи коліно довкола самої кінцівки, щоб не зайшли в камінь; скільки місця для шиї. */
    final float[] swivel = new float[4];
    float neck = 1;
    /** Стеля над плечима й над тазом, стіни з боків: {@link Prowl#low}. */
    final float[] low = new float[2], thin = new float[2];
    /** Де саме стали плече чи стегно, кисть чи стопа й куди мав би дивитися згин: з цього {@link Prowl#fit} шукає вільне місце. */
    final float[][] root = new float[4][], tip = new float[4][], pole = new float[4][], sole = new float[4][];
    float[] throat, crown;
    /** Камінь довкола й від чого рахувати місця; null - нема кого питати. */
    Prowl.Ground stone;
    double[] stoneAt;
    float stoneSize = 1;
    /** Де висіла б вільна кисть. */
    final float[][] hang = new float[2][];
    private float[] ground;
    /** Де лягло лице: туди малюється чуже обличчя. */
    float[] face, jaw;
    /** Чи натягнуте чуже обличчя: тоді очі й рот лягають поверх нього. */
    boolean wears;

    Follower(float time) {
        super(Hide.FUR[Hide.STALK], Hide.LIGHT[Hide.STALK], Hide.STEEL[Hide.STALK], Skin.PLAIN);
        this.time = time;
    }

    private static float[] add(float[] a, float[] b, float k) {
        return new float[]{a[0] + b[0] * k, a[1] + b[1] * k, a[2] + b[2] * k};
    }

    private static float[] sum(float[] o, float[] x, float a, float[] y, float b, float[] z, float c) {
        return new float[]{o[0] + x[0] * a + y[0] * b + z[0] * c, o[1] + x[1] * a + y[1] * b + z[1] * c, o[2] + x[2] * a + y[2] * b + z[2] * c};
    }

    /** Осі: y - уздовж кістки, z - якомога ближче до front. */
    static float[] axes(float[] y, float[] front, float[] at) {
        float[] u = Prowl.unit(y), f = Prowl.flat(front, u);
        if (Prowl.dot(f, f) < 1e-4f) f = Prowl.flat(Math.abs(u[1]) < 0.9f ? new float[]{0, 1, 0} : new float[]{1, 0, 0}, u);
        f = Prowl.unit(f);
        float[] x = Prowl.cross(u, f);
        return new float[]{x[0], u[0], f[0], at[0], x[1], u[1], f[1], at[1], x[2], u[2], f[2], at[2]};
    }

    private static float[] scale(float[] m, float x, float y, float z) {
        float[] r = m.clone();
        for (int i = 0; i < 12; i += 4) {
            r[i] *= x;
            r[i + 1] *= y;
            r[i + 2] *= z;
        }
        return r;
    }

    private static float[] blend3(float[] a, float[] b, float k) {
        return new float[]{a[0] + (b[0] - a[0]) * k, a[1] + (b[1] - a[1]) * k, a[2] + (b[2] - a[2]) * k};
    }

    /** Далі, ніж дістає кінцівка, не поставити: a - звідки росте, t - куди хоче. */
    private static float[] within(float[] a, float[] t, float most) {
        float[] d = {t[0] - a[0], t[1] - a[1], t[2] - a[2]};
        float l = (float) Math.sqrt(Prowl.dot(d, d));
        return l <= most ? t : new float[]{a[0] + d[0] * most / l, a[1] + d[1] * most / l, a[2] + d[2] * most / l};
    }

    /** Повернути way довкола лінії a-b. */
    static float[] spun(float[] a, float[] b, float[] way, float angle) {
        if (Math.abs(angle) < 1e-3f) return way;
        float[] k = Prowl.unit(new float[]{b[0] - a[0], b[1] - a[1], b[2] - a[2]}), x = Prowl.cross(k, way);
        float c = cos(angle), s = sin(angle), d = Prowl.dot(k, way) * (1 - c);
        return new float[]{way[0] * c + x[0] * s + k[0] * d, way[1] * c + x[1] * s + k[1] * d, way[2] * c + x[2] * s + k[2] * d};
    }

    static float[] elbow(float[] a, float[] b, float up, float low, float[] way) {
        float[] d = {b[0] - a[0], b[1] - a[1], b[2] - a[2]};
        float far = (float) Math.sqrt(sq(d[0]) + sq(d[1]) + sq(d[2])) + 1e-5f, whole = (up + low) * 0.998f, along = far >= whole ? far * up / (up + low) : (up * up - low * low + far * far) / (2 * far), off = far >= whole ? 0.004f : (float) Math.sqrt(Math.max(0, up * up - along * along));
        float k = 0;
        for (int i = 0; i < 3; i++) k += way[i] * (d[i] /= far);
        float[] w = Prowl.unit(new float[]{way[0] - d[0] * k, way[1] - d[1] * k, way[2] - d[2] * k});
        return new float[]{a[0] + d[0] * along + w[0] * off, a[1] + d[1] * along + w[1] * off, a[2] + d[2] * along + w[2] * off};
    }

    void draw(Cast cast, Drops drip) {
        c = cast;
        drops = drip;
        float breath = sin(time * 0.05f + seed), crawl = clamp(1 - stand - sit);
        float[] left = Prowl.left(up, fwd), down = {-up[0], -up[1], -up[2]};
        // Тремтіння кадрами: буває, що він ніби випадає з часу
        float tick = Math.max(fury, 0.35f * smooth((sin(time * 0.037f + seed * 3) - 0.93f) / 0.05f)), jx = tick * (hash((int) time, seed, 3) - 0.5f), jy = tick * (hash((int) time, seed, 5) - 0.5f);
        float[] floor = ground = add(at, up, -high);
        // Таз
        // Вага переходить з ноги на ногу: таз іде над тою, що стоїть, і здіймається, коли вона під ним
        float beat = phase * 2 * PI, over = go * stand;
        float sway = 0.03f * sin(time * 0.045f + seed) * (stand + sit) * (1 - 0.7f * go) - 0.075f * over * sin(beat - 0.3f), leg = 27.6f * P;
        // Стрибок: відштовхнувся й витягся, посередині зібрався в клубок, а тоді тягнеться руками до землі
        float push = air * smooth(hop / 0.1f) * (1 - smooth((hop - 0.22f) / 0.2f)), ball = air * smooth((hop - 0.24f) / 0.2f) * (1 - smooth((hop - 0.6f) / 0.26f)), down_ = air * smooth((hop - 0.6f) / 0.3f);
        float[] lying = sum(at, up, -0.02f - 0.06f * (low[0] + low[1]) + 0.035f * breath * crawl * (1 - low[0]) - 0.2f * coil - 0.12f * squash - 0.03f * ball, fwd, -0.40f + 0.1f * reach - 0.12f * coil + 0.05f * ball, left, 0), tall = sum(floor, up, leg * (0.97f - 0.055f * go - 0.05f * Math.min(1, speed * 3.5f) - 0.022f * go * cos(2 * beat - 0.6f) - 0.3f * clamp((0.97f - stand) * 3.4f)), fwd, 0, left, sway + lean * side * -0.05f), squat = sum(floor, up, 6.5f * P, fwd, -0.12f, left, 0);
        float whole = crawl + stand + sit;
        float[] pelvis = new float[3];
        for (int i = 0; i < 3; i++) pelvis[i] = (lying[i] * crawl + tall[i] * stand + squat[i] * sit) / whole;
        pelvis = add(pelvis, up, air * 0.05f);
        // Хребет: рачки лежить над землею й вигинається в повороті, стоячи трохи сутулий
        float hunch = 0.16f + 0.12f * go + 0.34f * clamp(speed * 3) + 1.1f * clamp((0.92f - stand) * 3) * stand;
        float[] d0 = Prowl.unit(sum(new float[3], up, 0.02f * crawl + stand + 0.8f * sit + 0.16f * coil - 0.24f * squash - 0.08f * push + 0.24f * ball + 0.06f * down_, fwd, crawl + hunch * 0.3f * stand + 0.55f * sit, left, (0.35f * bend - 0.16f * go * cos(beat)) * crawl + 0.35f * lean * side + 0.05f * over * sin(beat - 0.3f)));
        float[] d1 = Prowl.unit(sum(new float[3], up, (-0.12f - 0.25f * reach) * crawl + stand + 0.45f * sit + 0.06f * coil - 0.05f * squash + 0.24f * push - 0.12f * ball, fwd, crawl + hunch * stand + 0.85f * sit, left, (0.9f * bend + 0.24f * go * cos(beat)) * crawl + 0.75f * lean * side + 0.065f * over * sin(beat - 0.3f)));
        float[] front = Prowl.unit(sum(new float[3], fwd, stand + 0.7f * sit, up, -crawl - 0.6f * sit, left, 0.12f * jx)), front1 = front;
        float[] waist = axes(d0, front, pelvis);
        box(Skin.HIPS, waist, 0, 0);
        box(Skin.BELLY, waist, 0.05f * breath, 0);
        float[] chest = axes(d1, front1, at(waist, 0, 8.6f * P, 0));
        float twist = (lead == 1 ? 1 : -1) * (air * smooth(hop / 0.15f) * (1 - smooth((hop - 0.7f) / 0.3f))); // плече передньої руки тягне за собою весь корпус
        chest = mul(chest, place(0, 0, 0, 0, 0.18f * jx - 0.2f * over * cos(beat) + 0.22f * twist, 0.25f * jy + 0.05f * sin(time * 0.03f) * stand + 0.3f * twist));
        box(Skin.CHEST, chest, 0.16f * breath + 0.1f, 0);
        for (int i = 0; i < 7; i++) { // хребці стирчать
            float[] m = i < 3 ? mul(waist, place(0, (1 + i * 2.8f) * P, -1.7f * P, 0.2f, 0, 0)) : mul(chest, place(0, (1.4f + (i - 3) * 2.6f) * P, -2.9f * P, 0.2f, 0, 0));
            plain(m, -0.6f, -0.6f, -0.7f, 0.6f, 0.7f, 0.7f, i % 2 == 0 ? Hide.PLATE : 5);
        }
        // Шия тягнеться до того, на кого дивиться
        float[] root = at(chest, 0, 10.6f * P, 0.2f * P), look = Prowl.unit(new float[]{eye[0] - root[0], eye[1] - root[1], eye[2] - root[2]});
        float[] neckway = Prowl.unit(sum(new float[3], d1, 0.7f + 0.3f * stand, look, 0.35f + 0.55f * reach + 0.5f * cover, up, (0.55f * (1 - reach) * (1 - low[0]) - 0.2f * low[0]) * crawl + 0.25f * sit));
        if (lean > 0.01f) neckway = Prowl.unit(add(neckway, left, 0.5f * lean * side));
        float len = (8 + 5 * reach + 3 * lean + 1.5f * crawl + 4 * cover) * P * neck;
        throat = root;
        float[] mid = add(root, neckway, len * 0.5f), nape = add(mid, Prowl.unit(add(neckway, up, 0.35f * (1 - stand))), len * 0.5f);
        crown = add(nape, look, 0.16f);
        for (float[][] q : new float[][][]{{root, mid}, {mid, nape}}) {
            float[] m = axes(new float[]{q[1][0] - q[0][0], q[1][1] - q[0][1], q[1][2] - q[0][2]}, look, q[0]);
            box(Skin.NECK, scale(m, 1, len * 0.5f / (8.4f * P), 1), 0, 0);
        }
        // Голова: лицем завжди до тебе. На стелі висить догори ногами, а тоді поволі повертається, доки не стане рівно
        float[] to = Prowl.unit(new float[]{eye[0] - nape[0], eye[1] - nape[1], eye[2] - nape[2]}), crown = Prowl.unit(Prowl.mix(up, new float[]{0, 1, 0}, Math.min(0.999f, level) * (up[1] < -0.5f ? 1 : 1)));
        if (up[1] < -0.9f) { // просто навпаки: через бік
            float a = PI * (1 - level);
            float[] s = Prowl.unit(Prowl.cross(new float[]{0, 1, 0}, to));
            crown = new float[]{s[0] * sin(a), cos(a), s[2] * sin(a)};
        }
        float[] head = axes(crown, to, nape);
        // axes тримає вісь тімені; лице ж має дивитися точно, тож міняємо їх місцями
        float[] z = to, y = Prowl.unit(Prowl.flat(crown, z)), x = Prowl.cross(y, z);
        head = new float[]{x[0], y[0], z[0], nape[0], x[1], y[1], z[1], nape[1], x[2], y[2], z[2], nape[2]};
        head = mul(head, place(0, -1.5f * P, 0.5f * P, 0.9f * jy, roll + 0.025f * sin(time * 0.041f) + 1.3f * jx, 0.7f * jx));
        box(Skin.SKULL, head, 0, 0);
        float[] half = scale(mul(head, place(0, 0, 0.25f * P, 0, 0, 0)), 0.5f, 0.5f, 0.5f);
        float[] mask = mul(half, place(0, 0, 0, -0.1f * gape, 0, 0));
        box(Skin.FACE, mask, 0, THIN | VEINS);
        face = mask;
        float drop = gape * (0.95f + 0.05f * sin(time * 0.9f));
        float[] jaw = mul(half, place(0, (6 - 13 * drop) * P, -1.5f * drop * P, 0.42f * drop, 0.05f * drop * sin(time * 0.31f), 0)); // відвисає нижче, ніж має
        box(Skin.JAW, jaw, 0, THIN | VEINS);
        this.jaw = jaw;
        if (wears) torn(mask, jaw);
        box(Skin.CHIN, jaw, 0, 0);
        if (gape > 0.02f) {
            box(Skin.MAW, mul(scale(mul(half, place(0, 6.5f * P, -0.5f * P, 0.05f * drop, 0, 0)), 1.05f, 0.05f + 1.3f * drop, 1), place(0, -6 * P, 0, 0, 0, 0)), 0, 0);
            for (int i = -1; i <= 1; i += 2) plain(half, i * 7 - 0.8f, 5 - 13 * drop, -1.5f, i * 7 + 0.8f, 7, 0.6f, Hide.PLATE); // щоки тягнуться, як тісто
            for (int i = -1; i <= 1; i += 2) { // а в горлі ще хтось дивиться
                float r = 0.55f * smooth(gape * 1.4f - 0.4f);
                if (r > 0.05f) plain(half, i * 1.6f - r, 2 - 6 * drop - r, 0.2f, i * 1.6f + r, 2 - 6 * drop + r, 0.6f, Hide.GLOW + 2);
            }
        }
        // Зіниці: дві чорні цятки, що ледь тремтять
        for (int i = -1; i <= 1; i += 2) {
            float px = i * 3.5f + 0.25f * sin(time * 0.7f + i) * hash((int) (time / 9), i, 3), py = 13.5f + 0.2f * sin(time * 0.53f), r = 0.5f - 0.15f * cover;
            plain(mask, px - r, py - r, 1.9f, px + r, py + r, wears ? 2.6f : 2.25f, 0);
        }
        hair(head);
        // Лопатки ходять під шкірою
        for (int i = 0; i < 2; i++) {
            float s = i == 0 ? 1 : -1, work = 1.2f * crawl * go * cos(beat + i * PI);
            box(Skin.BLADE, mul(chest, place(s * 2.7f * P, (7 + work) * P, (-2.7f - 0.5f * crawl) * P, -0.12f, s * 0.2f, s * 0.35f)), 0, 0);
        }
        for (int i = 0; i < 2; i++) arm(i, chest, head, left, crawl, breath);
        for (int i = 0; i < 2; i++) leg(i, waist, left, floor, crawl);
    }

    private void arm(int i, float[] chest, float[] head, float[] left, float crawl, float breath) {
        float s = i == 0 ? 1 : -1;
        float[] sh = at(chest, s * (5 - 0.6f * crawl) * P, 9 * P, 0.3f * P);
        // Вільна рука звисає нижче колін і ледь відстає від тіла
        // У такт із протилежною ногою, а кисть доганяє лікоть
        float swing = go * stand * (0.42f + 0.25f * clamp(speed * 3)) * cos(phase * 2 * PI + i * PI - 0.35f), late = go * stand * cos(phase * 2 * PI + i * PI - 1.3f), hang = 26.6f + 0.6f * breath - 3.4f * Math.max(0, swing);
        float[] free = sum(sh, up, -hang * P, left, s * (1.6f - 1.3f * Math.max(0, swing)) * P, fwd, (1.5f + 17 * swing) * P);
        float over = Prowl.dot(new float[]{free[0] - ground[0], free[1] - ground[1], free[2] - ground[2]}, up); // зігнувшись, руками не заходить у підлогу
        if (over < 6 * P) free = sum(free, up, 6 * P - over, left, s * 0.12f, fwd, 0.1f);
        this.hang[i] = free;
        if (stone != null && air < 0.05f) { // пальці на пів блока нижче за кисть: рука згинається рівно настільки, щоб не зайти в камінь
            float[] tips = sum(free, up, -10.5f * P, fwd, 1.5f * P, left, 0);
            float k = Prowl.open(stone, sh, tips, stoneAt, stoneSize);
            if (k < 1) free = add(free, new float[]{sh[0] - tips[0], sh[1] - tips[1], sh[2] - tips[2]}, 1.03f - k);
        }
        boolean first = i == lead;
        float gone = fly[i], bend = smooth((hop - 0.02f) / 0.3f), find = smooth((hop - (first ? 0.46f : 0.56f)) / 0.34f);
        if (gone > 0.01f) { // одна рука летить далеко попереду, друга притиснута до грудей і виходить уперед аж перед самою землею
            float[] back = first ? new float[]{1.02f, -0.35f, 0.12f} : new float[]{0.18f, -0.92f, 0.16f}, fold = first ? new float[]{1.5f, -0.02f, 0.04f} : new float[]{0.46f, -0.66f, 0.14f};
            float[] last = first ? new float[]{1.12f, -1.0f, 0.14f} : new float[]{1.02f, -0.88f, 0.22f}, q = blend3(blend3(back, fold, bend), last, find);
            free = blend3(free, sum(sh, fwd, q[0], up, q[1], left, s * q[2]), gone);
        }
        float hold = clamp(held[i] * 1.2f) * (1 - gone), flat = Math.max(hold, 0.7f * find * gone);
        float[] n = gripUp[i] == null ? up : gripUp[i], t = grip[i] == null ? free : blend3(free, add(grip[i], n, 1.3f * P), smooth(hold));
        float[] fingers = Prowl.unit(blend3(Prowl.unit(sum(new float[3], up, -1, fwd, 0.42f * late, left, 0)), ahead(n, left, s), smooth(hold)));
        float[] back = Prowl.unit(blend3(new float[]{left[0] * s, left[1] * s, left[2] * s}, n, smooth(hold)));
        if (gone > 0.01f) {
            fingers = Prowl.unit(blend3(fingers, sum(new float[3], fwd, (first ? 0.9f : 0.3f) + 0.1f * bend + 0.35f * find, up, (first ? -0.25f : -0.8f) + 0.1f * bend + (first ? -0.25f : 0.35f) * find, left, 0), gone));
            back = Prowl.unit(blend3(back, sum(new float[3], up, 0.4f + 0.6f * find, fwd, 0.6f, left, s * 0.3f * (1 - find)), gone));
        }
        if (strike > 0) {
            float k = strike * (i == 1 ? 1 : 0.85f);
            t = blend3(t, add(eye, Prowl.unit(new float[]{sh[0] - eye[0], sh[1] - eye[1], sh[2] - eye[2]}), 0.35f), k);
        }
        if (cover > 0) { // долоні лягають на чужі очі
            float[] z = {head[2], head[6], head[10]};
            t = blend3(t, sum(eye, left, s * 0.22f, z, -0.12f, up, 0.02f), smooth(cover));
            fingers = Prowl.unit(blend3(fingers, new float[]{-left[0] * s + z[0] * 0.2f, 0.25f - left[1] * s, -left[2] * s + z[2] * 0.2f}, smooth(cover)));
            back = Prowl.unit(blend3(back, new float[]{-z[0], -z[1], -z[2]}, smooth(cover)));
        }
        float reachy = (14 + 15) * P;
        float[] wrist = add(t, fingers, -3 * P * Math.max(smooth(hold), cover));
        float[] way = Prowl.unit(sum(new float[3], up, 1.15f * (1 - stand) * (1 - 0.75f * low[0] * (1 - 0.6f * thin[0])) * (1 - 0.8f * gone) + 0.1f, left, s * (0.75f + 0.2f * stand + 0.6f * low[0] * (1 - thin[0])) * (1 - 0.45f * gone), fwd, -0.65f * stand - 0.1f - 0.7f * gone));
        wrist = within(sh, wrist, 28.6f * P);
        if (stone != null && air < 0.05f && hold < 0.98f && cover < 0.1f) { // доки кисть лише лягає на камінь, крізь нього не йде
            float[] knuckles = add(wrist, fingers, 9 * P);
            float k = Math.min(Prowl.open(stone, sh, wrist, stoneAt, stoneSize), Prowl.open(stone, sh, knuckles, stoneAt, stoneSize));
            if (k < 0.99f) wrist = blend3(sh, wrist, Math.max(0.3f, k - 0.05f));
        }
        if (gone > 0.01f) wrist = add(wrist, land, under(wrist, add(wrist, fingers, 10.5f * P)));
        this.root[i] = sh;
        tip[i] = wrist;
        sole[i] = add(add(wrist, fingers, 3 * P), up, -1.3f * P);
        pole[i] = way;
        float[] e = elbow(sh, wrist, 14 * P, 15 * P, spun(sh, wrist, way, swivel[i]));
        box(Skin.UPPER, rod(sh, e, sh, 14 * P, 0), 0, 0);
        box(Skin.FORE, rod(e, wrist, e, 15 * P, 0), 0, 0);
        box(Skin.KNOB, axes(new float[]{wrist[0] - e[0], wrist[1] - e[1], wrist[2] - e[2]}, up, e), 0, 0);
        hand(wrist, fingers, back, s, flat, i);
    }

    /** На скільки підняти, щоб жодна з точок не зайшла під камінь. */
    private float under(float[]... all) {
        float most = 0;
        if (stone != null) for (float[] a : all) most = Math.max(most, (1 - Prowl.open(stone, add(a, land, 1.6f), a, stoneAt, stoneSize)) * 1.62f);
        return most;
    }

    /** Дірки замість очей і рот, прорізаний до вух: крізь чуже обличчя видно його власне. */
    private void torn(float[] mask, float[] jaw) {
        for (int i = -1; i <= 1; i += 2) {
            plain(mask, i * 3.5f - 2.5f, 11, 1.9f, i * 3.5f + 2.5f, 16, 2.28f, 0);
            plain(mask, i * 3.5f - 1.5f, 12, 1.9f, i * 3.5f + 1.5f, 15, 2.4f, Hide.GLOW + 1);
        }
        int n = 5 + Math.round(9 * smile);
        for (int i = 0; i < n; i++) {
            float x = i - (n - 1) / 2f, k = Math.abs(x) / 7.5f, y = 6.3f + 4.6f * smile * k * k;
            plain(mask, x - 0.5f, y - 0.2f, 1.9f, x + 0.5f, y + 0.6f + 1.1f * smile, 2.3f, 0);
            if (smile > 0.3f && i > 0 && i < n - 1 && i % 5 != 3) plain(mask, x - 0.36f, y + 0.4f, 1.9f, x + 0.36f, y + 0.5f + smile, 2.42f, Hide.PLATE + 3);
            if (Math.abs(x) < 5) plain(jaw, x - 0.36f, -1.1f, 1.9f, x + 0.36f, -0.1f, 2.42f, i % 3 == 1 ? 0 : Hide.PLATE + 2);
        }
    }

    /** Куди лягають пальці, коли долоня вже на чомусь: уперед, а по стіні вгору. */
    private float[] ahead(float[] n, float[] left, float s) {
        float[] f = Prowl.flat(add(add(fwd, up, 0.25f), left, s * 0.35f * (1 - thin[0])), n);
        return Prowl.dot(f, f) < 0.02f ? Prowl.unit(Prowl.flat(up, n)) : Prowl.unit(f);
    }

    private void hand(float[] wrist, float[] way, float[] back, float s, float flat, int i) {
        float[] m = turned(way, back, wrist);
        box(Skin.PALM, m, 0, 0);
        float press = Math.max(flat, cover), spread = 0.1f + 0.2f * press * (1 - 0.8f * thin[0]);
        for (int k = 0; k < 4; k++) { // пальці перебирають по черзі, наче він чогось чекає
            float drum = press * Math.max(0, sin(time * 0.35f - k * 0.9f + i)) * smooth((sin(time * 0.043f + i * 2 + seed) - 0.55f) * 4) * (speed < 0.03f ? 1 : 0);
            float bow = -0.25f * press - 0.35f * drum, fall = 0.38f * press + 0.25f + 0.25f * drum;
            float[] a = mul(m, place((k - 1.5f) * 0.98f * P, 0, 3.8f * P, bow, 0, -(k - 1.5f) * spread * -1));
            box(Skin.BONE, a, 0, 0);
            float[] b = mul(a, place(0, 0, 3.2f * P, fall, 0, 0));
            box(Skin.BONE, scale(b, 0.92f, 0.92f, 0.95f), 0, 0);
            box(Skin.CLAW, mul(b, place(0, 0, 3 * P, fall * 0.8f, 0, 0)), 0, 0);
        }
        float[] a = mul(m, place(-s * 1.7f * P, 0, 1.2f * P, 0.1f, 0, -s * (0.95f - 0.6f * thin[0])));
        box(Skin.BONE, a, 0, 0);
        box(Skin.CLAW, mul(a, place(0, 0, 3 * P, 0.4f, 0, s * 0.3f)), 0, 0);
    }

    /** Осі, у яких z іде за way, а y - за back. */
    private static float[] turned(float[] way, float[] back, float[] at) {
        float[] z = Prowl.unit(way), y = Prowl.flat(back, z);
        if (Prowl.dot(y, y) < 1e-3f) y = Prowl.flat(new float[]{0.2f, 1, 0.1f}, z);
        y = Prowl.unit(y);
        float[] x = Prowl.cross(y, z);
        return new float[]{x[0], y[0], z[0], at[0], x[1], y[1], z[1], at[1], x[2], y[2], z[2], at[2]};
    }

    private void leg(int i, float[] waist, float[] left, float[] floor, float crawl) {
        float s = i == 0 ? 1 : -1;
        float[] hip = at(waist, s * 2.4f * P, -1.5f * P, 0), n = gripUp[i + 2] == null ? up : gripUp[i + 2];
        float[] t = grip[i + 2] == null ? sum(floor, left, s * 2.4f * P, up, 0, fwd, 0) : grip[i + 2];
        t = add(t, n, 1.2f * P);
        boolean kicks = i != lead;
        float gone = fly[i + 2], tuck = smooth((hop - (kicks ? 0.44f : 0.02f)) / 0.3f), bring = smooth((hop - (kicks ? 0.74f : 0.56f)) / 0.28f);
        if (gone > 0.01f) { // одна нога відштовхнулась і тягнеться позаду, друга вже підібрана коліном уперед і першою виходить під тіло
            float[] back = kicks ? new float[]{-1.42f, -0.46f, 0.06f} : new float[]{-0.4f, -0.82f, 0.12f}, fold = kicks ? new float[]{-0.18f, -0.72f, 0.14f} : new float[]{0.42f, -0.62f, 0.12f};
            float[] last = kicks ? new float[]{0.26f, -0.95f, 0.2f} : new float[]{0.58f, -0.95f, 0.18f}, q = blend3(blend3(back, fold, tuck), last, bring);
            t = blend3(t, sum(hip, fwd, q[0], up, q[1], left, s * q[2]), gone);
            t = add(t, land, under(add(t, up, -1.5f * P)));
        }
        float[] way = Prowl.unit(sum(new float[3], fwd, stand + 0.75f * sit - 0.12f * crawl + 1.1f * gone, up, 1.25f * crawl * (1 - 0.75f * low[1] * (1 - 0.6f * thin[1])) * (1 - 0.7f * gone) + 0.9f * sit + 0.08f, left, s * ((0.75f + 0.6f * low[1] * (1 - thin[1])) * crawl * (1 - 0.35f * coil) * (1 - 0.75f * gone) + 0.35f * sit + 0.1f * stand)));
        // Не дістає до землі: висить над тим місцем, куди ступить, а не тягнеться до нього крізь ребро блока
        float[] far = {t[0] - hip[0], t[1] - hip[1], t[2] - hip[2]};
        float drop = Prowl.dot(far, up), flat = Prowl.dot(far, far) - drop * drop, most = 25.7f * P;
        if (drop * drop + flat > most * most && flat < most * most * 0.8f) t = add(t, up, (drop < 0 ? -1 : 1) * ((float) Math.sqrt(most * most - flat) - Math.abs(drop)));
        t = within(hip, t, most);
        root[i + 2] = hip;
        tip[i + 2] = t;
        sole[i + 2] = add(t, n, -1.2f * P);
        pole[i + 2] = way;
        float[] knee = elbow(hip, t, 13 * P, 13 * P, spun(hip, t, way, swivel[i + 2]));
        box(Skin.THIGH, rod(hip, knee, hip, 13 * P, 0), 0, 0);
        box(Skin.SHIN, rod(knee, t, knee, 13 * P, 0), 0, 0);
        box(Skin.KNOB, axes(new float[]{t[0] - knee[0], t[1] - knee[1], t[2] - knee[2]}, fwd, knee), 0, 0);
        float[] toes = Prowl.flat(sum(new float[3], fwd, 1 - 1.6f * crawl * (1 - sit), left, s * (0.15f + 0.5f * crawl), up, 0.1f), n);
        if (Prowl.dot(toes, toes) < 0.02f) toes = Prowl.flat(up, n);
        if (step[i + 2] >= 0 && stand > 0.5f && air < 0.05f) { // перекочується з п'яти на носок, а в повітрі носок звисає
            float p = step[i + 2], heel = p < 0.1f ? -0.28f * (1 - p / 0.1f) : p < 0.36f ? 0 : p < 0.64f ? 0.75f * smooth((p - 0.36f) / 0.28f) : 0.75f - 1.03f * smooth((p - 0.64f) / 0.36f), k = heel * go * stand;
            toes = sum(new float[3], Prowl.unit(toes), cos(k), n, -sin(k), left, 0);
        }
        box(Skin.SOLE, turned(toes, n, t), 0, 0);
    }

    /** Мокре пасмо висить туди, куди тягне землю, хоч би як був повернутий сам. */
    private void hair(float[] head) {
        for (int i = 0; i < 13; i++) {
            float a = (i - 6) * 0.36f + PI, sx = 3.9f * sin(a), sz = -3.7f - 3.9f * -cos(a), len = (9 + 8 * hash(i, 2, 7)) * P;
            float[] p = at(head, sx * P, (9.7f - 0.5f * hash(i, 1, 1)) * P, sz * P), out = Prowl.unit(new float[]{head[0] * sx + head[2] * (sz + 3.7f), head[4] * sx + head[6] * (sz + 3.7f), head[8] * sx + head[10] * (sz + 3.7f)});
            float wave = 0.05f * sin(time * 0.06f + i * 1.7f);
            float[] q = {p[0] + out[0] * (0.09f + wave), p[1] - len * 0.45f + out[1] * 0.06f, p[2] + out[2] * (0.09f + wave)}, r = {q[0] + wave * 0.6f, q[1] - len * 0.55f, q[2] + wave * 0.4f};
            q = lies(q, out);
            r = lies(r, out);
            strand(p, q, 1.05f, i % 3 == 0 ? 2 : 1);
            strand(q, r, 0.7f, i % 3 == 1 ? 2 : 0);
        }
    }

    /** Довге волосся лягає на камінь, а не пірнає в нього. */
    private float[] lies(float[] a, float[] out) {
        float deep = 0.03f - Prowl.dot(new float[]{a[0] - ground[0], a[1] - ground[1], a[2] - ground[2]}, up);
        return deep <= 0 || deep > 1 ? a : add(add(a, up, deep), out, deep * 0.6f);
    }

    private void strand(float[] a, float[] b, float wide, int tone) {
        float[] d = {b[0] - a[0], b[1] - a[1], b[2] - a[2]};
        float l = (float) Math.sqrt(Prowl.dot(d, d)) / P;
        plain(axes(d, fwd, a), -wide, 0, -0.35f, wide, l, 0.35f, tone);
    }
}
