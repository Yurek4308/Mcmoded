package ua.shadowself.client;

import ua.shadowself.ShadowWeapon;

/** Матриці скелета: де опиняється зброя в руці. Рядкові матриці 4x4, без жодної залежності від гри. */
final class Rig {
    /** Напрям леза й краю в осях кисті, як їх кладе вигляд предмета: від третьої та від першої особи. */
    private static final float[] BLADE = {0, sin(100), cos(100)}, EDGE = {0, sin(10), cos(10)};
    private static final float[] VIEW_BLADE = {0, sin(70), cos(70)}, VIEW_EDGE = {0, sin(-20), cos(-20)};
    private static final float D = (float) Math.sqrt(0.5);

    private Rig() {
    }

    /** scale й lift - з моделі предмета, from..to - лезо вздовж осі, grip - де тримає рука, second - де друга, ready - спокій від першого лиця: кисть, лезо, край. */
    record Gear(ShadowWeapon weapon, float scale, float lift, float viewScale, float from, float to, float grip, float second, boolean hook, float[] ready) {
    }

    static Gear gear(ShadowWeapon w) {
        return switch (w) {
            case DAGGER -> new Gear(w, 0.95f, 3.4f, 0.72f, 0.0f, 0.5f, -0.3f, -0.4f, false, new float[]{0.42f, -0.36f, -0.66f, -0.42f, 0.72f, -0.55f, 0.8f, 0.55f, 0.25f});
            case SPEAR -> new Gear(w, 1.6f, 4.5f, 0.95f, 0.4f, 0.8f, -0.3f, 0.03f, false, new float[]{0.42f, -0.42f, -0.62f, -0.24f, 0.4f, -0.88f, 0.92f, 0.38f, 0.05f});
            case JAVELIN -> new Gear(w, 1.5f, 4.5f, 0.92f, 0.42f, 0.77f, -0.3f, 0.03f, false, new float[]{0.5f, -0.34f, -0.66f, -0.34f, 0.5f, -0.8f, 0.9f, 0.42f, 0.05f});
            case SCYTHE -> new Gear(w, 1.7f, 5, 0.95f, 0, 0, -0.3f, -0.46f, true, new float[]{0.62f, -0.52f, -0.86f, -0.06f, 0.88f, -0.46f, -0.72f, 0.05f, -0.68f});
            case CHAIN -> new Gear(w, 1.3f, 4.4f, 0.86f, 0.3f, 1, -0.22f, -0.4f, true, new float[]{0.5f, -0.42f, -0.74f, -0.3f, 0.86f, -0.42f, -0.72f, -0.2f, -0.66f});
            default -> new Gear(w, 1.05f, 4, 0.78f, 0.1f, 0.84f, -0.41f, -0.52f, false, new float[]{0.52f, -0.44f, -0.8f, -0.36f, 0.84f, -0.42f, 0.86f, 0.42f, 0.28f});
        };
    }

    // ---- Стійки ----

    /**
     * Як тримають зброю між ударами: arm і off - кути рук (off - null, якщо рука вільна), blade і edge - куди дивляться лезо й край
     * у просторі моделі (x ліворуч, y вниз, z назад).
     */
    record Stance(float[] arm, float[] off, float[] blade, float[] edge) {
    }

    /** {спокій, напоготові, біг}; null - зброю несуть звичайно. */
    static Stance[] stances(ShadowWeapon w) {
        return switch (w) {
            case SWORD -> SWORD;
            case DAGGER -> DAGGER;
            case SCYTHE -> SCYTHE;
            case SPEAR -> SPEAR;
            case JAVELIN -> JAVELIN;
            case CHAIN -> CHAIN;
            default -> null;
        };
    }

    private static Stance stance(float pitch, float yaw, float roll, float[] off, float bx, float by, float bz, float ex, float ey, float ez) {
        return new Stance(new float[]{pitch, yaw, roll}, off, new float[]{bx, by, bz}, new float[]{ex, ey, ez});
    }

    private static final Stance[]
            // Вістря до землі, готове злетіти; у бою - перед собою; на бігу лезо тягнеться позаду
            SWORD = {stance(-0.2f, 0, 0.16f, null, -0.22f, 0.5f, -0.84f, 0.05f, 0.86f, 0.5f),
            stance(-1.0f, -0.42f, 0, new float[]{-0.55f, 0.25f, -0.2f}, 0.3f, -0.78f, -0.55f, -0.1f, -0.55f, 0.8f),
            stance(0.62f, 0.1f, 0.22f, null, -0.3f, 0.3f, 0.9f, 0, 0.95f, -0.3f)},
            DAGGER = {stance(-0.28f, 0, 0.1f, null, 0.18f, 0.12f, -0.97f, 0, 0.99f, 0.12f),
            stance(-1.25f, -0.62f, 0, new float[]{-1.05f, 0.5f, 0}, 0.72f, -0.36f, -0.6f, 0.1f, 0.85f, -0.45f),
            stance(0.7f, 0, 0.3f, new float[]{0.75f, 0, -0.3f}, -0.2f, 0.1f, 0.97f, 0, 0.99f, -0.1f)},
            // Коса лежить на плечі, вигином за спину
            SCYTHE = {stance(-0.92f, -0.34f, 0, null, -0.16f, -0.72f, 0.68f, 0.05f, 0.7f, 0.72f),
            stance(-0.72f, -0.3f, 0.05f, null, -0.42f, -0.8f, -0.42f, 0.5f, 0.2f, -0.84f),
            stance(0.55f, 0.1f, 0.34f, null, -0.32f, -0.12f, 0.94f, -0.1f, 0.98f, 0.1f)},
            // Спис стоїть сторчма, мов у вартового
            SPEAR = {stance(-0.42f, 0, 0.2f, null, 0.02f, -0.995f, -0.08f, 0, -0.08f, 0.995f),
            stance(-0.62f, -0.3f, 0.05f, null, 0.16f, -0.24f, -0.96f, 0, -0.97f, 0.24f),
            stance(-0.1f, 0, 0.16f, null, 0.02f, -0.16f, -0.98f, 0, -0.98f, 0.16f)},
            // Серп опущено, лезом від себе; у бою - поперек грудей, а вільна рука попереду міряє відстань
            CHAIN = {stance(-0.24f, 0.02f, 0.2f, null, -0.16f, 0.42f, -0.89f, -0.1f, 0.9f, 0.42f),
            stance(-1.15f, -0.3f, 0.06f, new float[]{-0.95f, 0.35f, -0.1f}, 0.24f, -0.9f, -0.36f, -0.3f, 0.3f, -0.9f),
            stance(0.5f, 0.08f, 0.34f, null, -0.3f, 0.16f, 0.94f, -0.1f, 0.98f, -0.14f)},
            // Метальний спис несуть за середину, а в бою заносять над плечем
            JAVELIN = {stance(-0.12f, 0, 0.14f, null, -0.02f, -0.12f, -0.99f, 0, -0.99f, 0.12f),
            stance(-2.5f, 0.1f, 0.12f, new float[]{-1.1f, 0.25f, 0}, 0.1f, 0.1f, -0.99f, 0, -0.99f, -0.1f),
            stance(-0.1f, 0, 0.14f, null, -0.02f, -0.2f, -0.98f, 0, -0.98f, 0.2f)};

    // ---- Третя особа ----

    /** Кисть правої руки до повороту. */
    static float[] hand(float[] pose) {
        return mul(fore(pose, Moves.RIGHT_ARM), rotX(-90), rotY(180), move(1 / 16f, 0.125f, -0.625f));
    }

    /**
     * Поворот кисті, що кладе лезо в площину удару або стійки; null - зброя лежить як звичайно.
     * stance - {лезо, край, вага} стійки або null.
     */
    static float[] wrist(float[] hand, Moves act, float tick, float weight, float aim, Gear g, float[] stance) {
        float[] want = want(hand, act, tick, weight, aim, g, stance);
        if (want == null) return null;
        float[] edge = g.hook ? new float[]{0, -EDGE[1], -EDGE[2]} : EDGE, b = new float[3], e = new float[3];
        for (int j = 0; j < 3; j++) for (int i = 0; i < 3; i++) {
            b[j] += hand[i * 4 + j] * want[i];
            e[j] += hand[i * 4 + j] * want[i + 3];
        }
        return mul(move(0, -0.125f, 0.0625f), wide(Moves.align(BLADE, edge, b, e)), move(0, 0.125f, -0.0625f));
    }

    /** Куди мають дивитися лезо і його край, у просторі моделі; null - зброя лежить у кисті як звичайно. */
    static float[] want(float[] hand, Moves act, float tick, float weight, float aim, Gear g, float[] stance) {
        boolean acts = act != null && act.edge != Moves.Edge.FREE && weight > 0.001f, rests = stance != null && stance[6] > 0.001f;
        if (!acts && !rests) return null;
        float[] edge = g.hook ? new float[]{0, -EDGE[1], -EDGE[2]} : EDGE, rest = new float[6];
        for (int i = 0; i < 3; i++) for (int j = 0; j < 3; j++) {
            rest[i] += hand[i * 4 + j] * BLADE[j];
            rest[i + 3] += hand[i * 4 + j] * edge[j];
        }
        if (rests) rest = toward(rest, stance, stance[6]);
        return acts ? toward(rest, act.blade(tick, aim, rest), weight) : rest;
    }

    /** Повертає пару {напрям, край} від a до b на частку k найкоротшою дугою: кисть обертається, а лезо не скорочується й не перестрибує. */
    static float[] toward(float[] a, float[] b, float k) {
        if (k <= 0.0005f) return java.util.Arrays.copyOf(a, 6);
        if (k >= 0.9995f) return java.util.Arrays.copyOf(b, 6);
        float[] m = Moves.align(new float[]{a[0], a[1], a[2]}, new float[]{a[3], a[4], a[5]}, new float[]{b[0], b[1], b[2]}, new float[]{b[3], b[4], b[5]});
        float turn = (float) Math.acos(Moves.clamp((m[0] + m[4] + m[8] - 1) / 2, -1, 1));
        float[] axis = {m[7] - m[5], m[2] - m[6], m[3] - m[1]}, out = java.util.Arrays.copyOf(a, 6);
        if (turn < 1e-3f) return java.util.Arrays.copyOf(b, 6);
        if (turn > 3.1f) { // рівно пів оберта: вісь видно лише з діагоналі
            axis = new float[]{(float) Math.sqrt(Math.max(0, (m[0] + 1) / 2)), (float) Math.sqrt(Math.max(0, (m[4] + 1) / 2)), (float) Math.sqrt(Math.max(0, (m[8] + 1) / 2))};
            if (axis[0] > 0.01f) {
                axis[1] = Math.copySign(axis[1], m[1] + m[3]);
                axis[2] = Math.copySign(axis[2], m[2] + m[6]);
            } else axis[2] = Math.copySign(axis[2], m[5] + m[7]);
        }
        Forge.norm(axis);
        turn(out, 0, axis, k * turn * 180 / Forge.PI);
        turn(out, 3, axis, k * turn * 180 / Forge.PI);
        return out;
    }

    /** Предмет цілком: від простору моделі до простору предмета. */
    static float[] held(float[] pose, Moves act, float tick, float weight, float aim, Gear g, float[] stance) {
        float[] hand = hand(pose), wrist = wrist(hand, act, tick, weight, aim, g, stance);
        if (wrist != null) hand = mul(hand, wrist);
        return mul(hand, move(0, g.lift / 16, 0.5f / 16), rotY(-90), rotZ(55), scale(g.scale), move(-0.5f, -0.5f, -0.5f));
    }

    /** Передпліччя: усе, що нижче ліктя. */
    static float[] fore(float[] pose, int arm) {
        return mul(part(pose, arm), joint(pose[arm == Moves.RIGHT_ARM ? Moves.BEND_RIGHT : Moves.BEND_LEFT], Moves.UPPER));
    }

    /** Гомілка: усе, що нижче коліна. */
    static float[] shin(float[] pose, int leg) {
        return mul(part(pose, leg), joint(pose[leg == Moves.RIGHT_LEG ? Moves.KNEE_RIGHT : Moves.KNEE_LEFT], Moves.THIGH));
    }

    /** Згин на angle довкола осі, що проходить на at пікселів нижче від опори. */
    static float[] joint(float angle, float at) {
        return mul(move(0, at / 16, 0), wide(Moves.euler(angle, 0, 0)), move(0, -at / 16, 0));
    }

    /** {оберт у градусах, крок уперед, висота, перевертання, осідання} усього тіла в мить tick; крок, висота й осідання в пікселях. */
    static float[] body(Moves act, float tick, float legs) {
        float[] k = act.sample(tick);
        float w = act.weight(tick) * legs;
        float r = 12 * (float) (Math.cos(Moves.rad(k[Moves.LEG_R]) * w) * Math.cos(Moves.rad(k[Moves.SPREAD]) * w)), l = 12 * (float) (Math.cos(Moves.rad(k[Moves.LEG_L]) * w) * Math.cos(Moves.rad(k[Moves.SPREAD]) * w));
        // Таз іде за плечима: корпус повертається весь, а не лише в поясі
        return new float[]{k[Moves.ROOT] + k[Moves.YAW] * 0.32f * w, k[Moves.STEP] * w, k[Moves.HOP] * w - (act.tumbles() ? 0 : Math.max(0, 12 - Math.max(r, l) - 0.4f)), k[Moves.TUMBLE], act.tumbles() ? k[Moves.SINK] : 0};
    }

    /** Коли тіло перевертається, воно робить це довкола своєї середини, а та на цей час опускається до землі. */
    /** На скільки опустити таз: разом із випадом стегна не лягають нижче за товщину ноги. */
    static float sink(float[] k, float drop) {
        return Math.max(0, Math.min(k[Moves.SINK], 7.2f + Math.min(0, drop)));
    }

    static float[] bodyMatrix(float[] b) {
        float[] m = mul(move(0, b[2] / 16, 0), rotY(b[0]), move(0, 0, -b[1] / 16));
        return b.length < 4 || b[3] == 0 && b[4] == 0 ? m : mul(m, move(0, 0.8f - b[4] / 16, 0), rotX(-b[3]), move(0, -0.8f, 0));
    }

    /** Перехід у простір моделі, який гра додає сама. */
    static float[] model(float size) {
        return mul(new float[]{-size, 0, 0, 0, 0, -size, 0, 0, 0, 0, size, 0, 0, 0, 0, 1}, move(0, -1.501f, 0));
    }

    /** Де була б точка моделі, якби тіло стояло так, як у мить b, а не now. */
    static float[] between(float[] now, float[] b, float size) {
        float[] c = model(size);
        return mul(invert(c), invert(bodyMatrix(now)), bodyMatrix(b), c);
    }

    // ---- Перша особа ----

    /** Матриця від осей камери до простору, у якому гра сама малює предмет. old - попередній удар, з якого рух перетікає. */
    static float[] view(Moves act, float tick, Moves old, float oldTick, Gear g, float breath) {
        return view(act, tick, old, oldTick, g, breath, 0);
    }

    /** twirl - на скільки градусів зброя зараз прокручена в пальцях. */
    static float[] view(Moves act, float tick, Moves old, float oldTick, Gear g, float breath, float twirl) {
        float[] k = g.ready.clone();
        k[1] += breath;
        if (old != null && tick < Moves.JOIN) blend(k, old, oldTick, g);
        if (act != null) blend(k, act, tick, g);
        if (twirl != 0) { // довкола осі, поперечної до леза й краю
            float[] n = Forge.cross(new float[]{k[3], k[4], k[5]}, new float[]{k[6], k[7], k[8]});
            Forge.norm(n);
            turn(k, 3, n, twirl);
            turn(k, 6, n, twirl);
        }
        float[] edge = g.hook ? new float[]{0, -VIEW_EDGE[1], -VIEW_EDGE[2]} : VIEW_EDGE;
        float[] grip = point(display(g), g.grip, 0);
        return mul(move(k[0], k[1], k[2]), wide(Moves.align(VIEW_BLADE, edge, new float[]{k[3], k[4], k[5]}, new float[]{k[6], k[7], k[8]})), move(-grip[0], -grip[1], -grip[2]));
    }

    /** Обертає трійку чисел, що починається з i, довкола осі n. */
    static void turn(float[] k, int i, float[] n, float degrees) {
        float c = cos(degrees), s = sin(degrees), x = k[i], y = k[i + 1], z = k[i + 2], d = (n[0] * x + n[1] * y + n[2] * z) * (1 - c);
        k[i] = x * c + (n[1] * z - n[2] * y) * s + n[0] * d;
        k[i + 1] = y * c + (n[2] * x - n[0] * z) * s + n[1] * d;
        k[i + 2] = z * c + (n[0] * y - n[1] * x) * s + n[2] * d;
    }

    private static void blend(float[] k, Moves act, float tick, Gear g) {
        if (act.edge == Moves.Edge.FREE) return;
        float[] v = Eyes.view(act, tick, g.weapon);
        if (v == null) v = act.view(tick);
        float w = act.viewWeight(tick);
        for (int i = 0; i < 3; i++) k[i] += (v[i] - k[i]) * w;
        System.arraycopy(toward(new float[]{k[3], k[4], k[5], k[6], k[7], k[8]}, new float[]{v[3], v[4], v[5], v[6], v[7], v[8]}, w), 0, k, 3, 6);
    }

    /** Лук від першого лиця, від осей камери до простору предмета: опущений у спокої, піднятий до ока, коли тягнуть. */
    static float[] bow(float pull, float breath, boolean left) {
        float t = Moves.ease(Math.min(1, pull * 2.2f)), shake = pull > 0.95f ? 0.0025f * (float) Math.sin(breath * 900) : 0;
        float[] up = {-0.3f - 0.06f * t, 0.9f, -0.32f + 0.32f * t}, back = {0.62f - 0.52f * t, 0.3f - 0.36f * t, 0.72f + 0.28f * t};
        float[] m = mul(move(0.5f - 0.22f * t, -0.34f + 0.16f * t + breath + shake, -0.86f - 0.04f * t), wide(Moves.align(new float[]{1, 0, 0}, new float[]{0, 1, 0}, up, back)), scale(0.8f), move(0, 0.275f, 0));
        return left ? mirrored(m) : m;
    }

    /** Поворот і розмір предмета від першого лиця, записані в його моделі. */
    static float[] display(Gear g) {
        return mul(move(1.13f / 16, 3.2f / 16, 1.13f / 16), rotY(-90), rotZ(25), scale(g.viewScale), move(-0.5f, -0.5f, -0.5f));
    }

    // ---- Точки зброї ----

    /** along - уздовж осі предмета, across - упоперек. */
    static float[] point(float[] m, float along, float across) {
        return at(m, 0.5f + D * (along + across), 0.5f + D * (along - across), 0.5f);
    }

    /** {внутрішня точка леза, вістря}. */
    static float[][] blade(float[] m, Gear g) {
        if (g.hook && g.to > 0) { // короткий серп: від середини вигину до кінчика
            float[] in = Forge.kama(g.from), out = Forge.kama(g.to);
            return new float[][]{point(m, in[0], in[1]), point(m, out[0], out[1])};
        }
        return g.hook ? new float[][]{at(m, 0.6f, 0.95f, 0.5f), at(m, 0, 0.52f, 0.5f)} : new float[][]{point(m, g.from, 0), point(m, g.to, 0)};
    }

    // ---- Матриці ----

    static float[] part(float[] p, int i) {
        return mul(move(p[i] / 16, p[i + 1] / 16, p[i + 2] / 16), wide(Moves.euler(p[i + 3], p[i + 4], p[i + 5])));
    }

    static float[] mul(float[]... list) {
        float[] a = list[0];
        for (int n = 1; n < list.length; n++) {
            float[] b = list[n], r = new float[16];
            for (int i = 0; i < 4; i++) for (int j = 0; j < 4; j++) for (int k = 0; k < 4; k++) r[i * 4 + j] += a[i * 4 + k] * b[k * 4 + j];
            a = r;
        }
        return a;
    }

    /** Обернена до повороту з рівним масштабом. */
    static float[] invert(float[] m) {
        float s = m[0] * m[0] + m[4] * m[4] + m[8] * m[8];
        float[] r = new float[16];
        for (int i = 0; i < 3; i++) for (int j = 0; j < 3; j++) r[i * 4 + j] = m[j * 4 + i] / s;
        for (int i = 0; i < 3; i++) r[i * 4 + 3] = -(r[i * 4] * m[3] + r[i * 4 + 1] * m[7] + r[i * 4 + 2] * m[11]);
        r[15] = 1;
        return r;
    }

    static float[] at(float[] m, float x, float y, float z) {
        return new float[]{m[0] * x + m[1] * y + m[2] * z + m[3], m[4] * x + m[5] * y + m[6] * z + m[7], m[8] * x + m[9] * y + m[10] * z + m[11]};
    }

    static float[] move(float x, float y, float z) {
        return new float[]{1, 0, 0, x, 0, 1, 0, y, 0, 0, 1, z, 0, 0, 0, 1};
    }

    static float[] scale(float s) {
        return new float[]{s, 0, 0, 0, 0, s, 0, 0, 0, 0, s, 0, 0, 0, 0, 1};
    }

    static float[] rotX(float degrees) {
        return wide(Moves.euler(Moves.rad(degrees), 0, 0));
    }

    static float[] rotY(float degrees) {
        return wide(Moves.euler(0, Moves.rad(degrees), 0));
    }

    static float[] rotZ(float degrees) {
        return wide(Moves.euler(0, 0, Moves.rad(degrees)));
    }

    /** Дзеркало зліва направо: для шульги. */
    static float[] mirrored(float[] m) {
        float[] r = m.clone();
        r[1] = -r[1];
        r[2] = -r[2];
        r[3] = -r[3];
        r[4] = -r[4];
        r[8] = -r[8];
        return r;
    }

    private static float[] wide(float[] r) {
        return new float[]{r[0], r[1], r[2], 0, r[3], r[4], r[5], 0, r[6], r[7], r[8], 0, 0, 0, 0, 1};
    }

    private static float sin(double degrees) {
        return (float) Math.sin(Math.toRadians(degrees));
    }

    private static float cos(double degrees) {
        return (float) Math.cos(Math.toRadians(degrees));
    }
}
