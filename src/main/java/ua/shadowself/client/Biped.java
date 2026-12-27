package ua.shadowself.client;

/**
 * Двонога істота з рідкої тіні на кістках гравця: з пози {@link Moves} виходять осі голови, тулуба, рук і ніг, а плоть малює нащадок.
 * Осі: x - ліворуч, y - угору, z - уперед; початок між ступнями, розміри в блоках.
 */
abstract class Biped extends Brush {
    /** Висота шиї моделі над землею. */
    static final float NECK = 1.501f;

    /** Стан цієї миті. */
    static class State {
        /** Поза з {@link Moves}: опори, кути, згини. */
        float[] pose;
        float time, speed, far = 4;
        /** Замах: 0 - спокій, 1 - ось-ось ударить. */
        float warn;
        /** Відсічене: права й ліва рука, права й ліва нога. */
        boolean[] lost = new boolean[4];
        boolean near = true;
    }

    private final Spine spine = new Spine();
    final float[] head, chest;
    final float[][] arm = new float[2][], fore = new float[2][], leg = new float[2][], shin = new float[2][];
    final float run, warn, breath;
    final boolean[] lost;

    /** lift - на скільки пікселів верх тіла ширяє над звичним місцем. */
    Biped(State s, int hide, Hide.Box slabs, float lift) {
        super(Hide.FUR[hide], Hide.LIGHT[hide], Hide.STEEL[hide], slabs);
        time = s.time;
        far = s.far;
        near = s.near;
        pace = s.speed;
        warn = s.warn;
        lost = s.lost;
        run = clamp(s.speed * 4);
        breath = sin(time * 0.08f);
        float[] p = s.pose, air = {1, 0, 0, 0, 0, 1, 0, lift * P, 0, 0, 1, 0};
        spine.set(p[Moves.SPINE], p[Moves.SPINE + 1], p[Moves.SPINE + 2]);
        head = mul(air, bone(p, Moves.HEAD));
        chest = mul(air, bone(p, Moves.BODY));
        for (int i = 0; i < 2; i++) {
            float side = i == 0 ? -1 : 1;
            float[] off = {1, 0, 0, side * P, 0, 1, 0, 0, 0, 0, 1, 0};
            float[] a = mul(air, bone(p, Moves.RIGHT_ARM + 6 * i)), l = bone(p, Moves.RIGHT_LEG + 6 * i);
            arm[i] = mul(a, off);
            fore[i] = mul(mul(a, inner(Rig.joint(p[Moves.BEND_RIGHT + i], Moves.UPPER))), off);
            leg[i] = l;
            shin[i] = mul(l, inner(Rig.joint(p[Moves.KNEE_RIGHT + i], Moves.THIGH)));
        }
    }

    /** Частина моделі (y донизу, z назад) у наших осях. */
    static float[] bone(float[] p, int part) {
        float[] m = inner(Rig.part(p, part));
        m[7] += NECK;
        return m;
    }

    static float[] inner(float[] m) {
        return new float[]{m[0], -m[1], -m[2], m[3], -m[4], m[5], m[6], -m[7], -m[8], m[9], m[10], -m[11]};
    }

    /** Осі тулуба на глибині down пікселів від шиї: там, куди його зігнув хребет. */
    float[] torso(float down) {
        float[] o = new float[3], x = new float[3], z = new float[3], a = new float[3], b = new float[3];
        spine.bend(0, down, 0, null, o);
        spine.bend(1, down, 0, null, x);
        spine.bend(0, down, 1, null, z);
        spine.bend(0, down - 0.5f, 0, null, a);
        spine.bend(0, down + 0.5f, 0, null, b);
        float[] m = new float[12];
        for (int i = 0; i < 3; i++) {
            m[i * 4] = x[i] - o[i];
            m[i * 4 + 1] = b[i] - a[i];
            m[i * 4 + 2] = z[i] - o[i];
            m[i * 4 + 3] = (o[i] - (b[i] - a[i]) * down) * P;
        }
        return mul(chest, inner(m));
    }

    static float[] turned(float[] m, float x, float y, float z, float rx, float rz, float ry) {
        return mul(m, place(x * P, y * P, z * P, rx, rz, ry));
    }

    /** Коліно вже шкіряне, а нижче нога стікає в землю. */
    void foot(int i, float thick, float thin, float wide) {
        int rows = near ? 8 : 4, sides = near ? 9 : 6, last = -1;
        float[] m = shin[i];
        for (int j = 0; j <= rows; j++) {
            float t = j / (float) rows, y = -4.6f - 7.3f * t, r = mix(thick, thin, smooth(t * 1.6f)) + (wide - thin) * smooth((t - 0.72f) / 0.28f), flow = sin(t * 7 - time * 0.2f + i * 2);
            last = ring(m, y, r * (1 + 0.1f * flow), r * (1 + 0.1f * flow) * (t > 0.7f ? 1.25f : 1), 1 - smooth(t * 3), sides, last, fur[0], fur[2], light[1], 0.6f * (float) Math.pow(Math.max(0, flow), 5), i * 2 + t * 2, 0);
        }
        cap(at(m, 0, -12 * P, 0), last, sides, fur[0]);
    }

    void cap(float[] p, int ring, int sides, int color) {
        int mid = ink.point(p[0], Math.max(0.003f, p[1]), p[2], 0, -1, 0, color, 0);
        for (int q = 0; q < sides; q += 2) ink.quad(ring + q, ring + (q + 1) % sides, ring + (q + 2) % sides, mid);
    }

    /** Рідкі кігті на кінці передпліччя. */
    void claws(float[] m, float len, float fat, int seed) {
        for (int k = 0; k < 4; k++) {
            boolean thumb = k == 3;
            float side = thumb ? 0 : k - 1, open = 0.2f + 0.35f * warn + 0.06f * sin(time * 0.1f + k + seed);
            float[][] line = new float[5][];
            for (int j = 0; j < 5; j++) {
                float t = j / 4f, reach = len * (thumb ? 0.62f : 1 - 0.12f * Math.abs(side)) * t;
                line[j] = at(m, (side * (1 + open * reach * 0.5f)) * P, (-9.6f - reach) * P, ((thumb ? -1.1f : 0.9f) + (thumb ? 0.5f : -0.3f) * reach * t + (thumb ? -0.35f : 0.35f) * reach * (1 - t)) * P);
            }
            strand(line, null, 0, 1, fat, 0, seed * 5 + k, near ? 5 : 3, 0.35f);
        }
    }

    /** Кукса: з неї б'є туш. */
    void stub(float[] m, float fat, int seed) {
        float[][] line = new float[6][];
        for (int j = 0; j < 6; j++) {
            float t = j / 5f;
            line[j] = at(m, 0.5f * sin(time * 0.3f + t * 3 + seed) * t * P, (1.5f - 3.5f * t) * P, 0);
            line[j][1] = Math.max(0.03f, line[j][1] - 5 * t * t * P);
        }
        strand(line, null, 0, 1, fat, 0.3f, seed, near ? 7 : 4, 0.4f);
    }

    /** Куля рідкого світла: hot - наскільки світиться сама. */
    void ball(float[] m, float r, float flat, int core, int edge, float hot) {
        int sides = near ? 10 : 6, rows = near ? 6 : 3, last = -1;
        for (int i = 0; i <= rows; i++) {
            float a = (i / (float) rows - 0.5f) * PI, y = sin(a), c = cos(a);
            int first = ink.points;
            for (int q = 0; q < sides; q++) {
                float w = q * TAU / sides, x = cos(w) * c, z = sin(w) * c, wob = 1 + 0.06f * sin(w * 3 + time * 0.3f + y * 2);
                float[] p = at(m, x * r * wob * P, y * r * wob * P, z * r * flat * wob * P);
                ink.point(p[0], p[1], p[2], m[0] * x + m[1] * y + m[2] * z, m[4] * x + m[5] * y + m[6] * z, m[8] * x + m[9] * y + m[10] * z, mixed(edge, core, Math.max(0, z)), hot);
            }
            if (last >= 0) for (int q = 0; q < sides; q++) ink.quad(last + q, last + (q + 1) % sides, first + (q + 1) % sides, first + q);
            last = first;
        }
    }

    /** Тонкий обруч довкола осі z. */
    void hoop(float[] m, float r, float thick, float turn, int color) {
        if (!near) return;
        int n = 20;
        int[] prev = null, start = null;
        for (int i = 0; i <= n; i++) {
            if (i == n) {
                link(prev, start);
                break;
            }
            float w = i * TAU / n + turn, x = cos(w), y = sin(w), k = thick * (0.6f + 0.5f * sin(w * 3 + time * 0.2f));
            int[] now = new int[4];
            for (int q = 0; q < 4; q++) {
                float a = q * PI / 2, out = cos(a) * k, up = sin(a) * k;
                float[] p = at(m, x * (r + out) * P, y * (r + out) * P, up * P);
                now[q] = ink.point(p[0], p[1], p[2], m[0] * x + m[1] * y, m[4] * x + m[5] * y, m[8] * x + m[9] * y, color, 0.9f);
            }
            if (prev != null) link(prev, now);
            else start = now;
            prev = now;
        }
    }

    void link(int[] a, int[] b) {
        for (int q = 0; q < 4; q++) ink.quad(a[q], a[(q + 1) % 4], b[(q + 1) % 4], b[q]);
    }

    /** Нижче пояса - стовп рідини, що розходиться в калюжу. */
    void column(float waist, float wide) {
        float[] from = at(torso(waist), 0, -waist * P, 0);
        int rows = near ? 9 : 4, sides = near ? 14 : 7, last = -1;
        for (int j = 0; j <= rows; j++) {
            float t = j / (float) rows, r = mix(2.9f, 2.1f, sin(t * PI)) + wide * (float) Math.pow(t, 4), sway = 1.1f * sin(t * PI) * sin(time * 0.09f - t * 3), y = from[1] * (1 - t);
            float[] m = {1, 0, 0, from[0] * (1 - t) + sway * P * 0.6f, 0, 1, 0, Math.max(0.01f, y), 0, 0, 1, from[2] * (1 - t) - (0.4f + 3 * run) * sin(t * PI * 0.8f) * P};
            float flow = (float) Math.pow(Math.max(0, sin(t * 9 - time * 0.16f)), 4);
            last = ring(m, 0, r * (1 + 0.06f * sin(t * 12 - time * 0.2f)), r * 0.85f, 1 - smooth(t * 3), sides, last, fur[0], fur[2], light[1], 0.55f * flow + 0.3f * (float) Math.pow(t, 6), time * 0.03f + t * 4, 0.15f);
        }
    }
}
