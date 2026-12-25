package ua.shadowself.client;

import java.util.Arrays;

/**
 * Скакун: скелет, хода й усе, що на ньому росте. Чиста математика без жодної залежності від гри.
 * Осі: x - ліворуч, y - угору, z - туди, куди він біжить; початок між копитами, розміри в блоках.
 * Копито спершу знаходить місце на землі, а суглоби згинаються за ним, тому ноги не ковзають.
 */
final class Steed {
    private static final float PI = (float) Math.PI, TAU = PI * 2;
    static final int PELVIS = 0, CHEST = 1, NECK = 2, CREST = 3, HEAD = 4, EAR = 5, FRONT = 7, HIND = 15, BONES = 23;

    /** Стан цієї миті; усе вже згладжене тим, хто малює. */
    static final class Pose {
        float time;
        /** Кроків від початку руху, 1 - повний цикл ніг. */
        float phase;
        /** Швидкість у блоках за тік. */
        float speed;
        /** У повітрі; вгору чи вниз; дибки; присів перед стрибком; нахил у повороті. */
        float air, rise, rear, crouch, lean;
        /** Приземлення й різке гальмування, згасають самі. */
        float land, brake;
        /** Куди дивиться голова, у радіанах: убік і вниз. */
        float yaw, nod;
        /** Як далеко від ока: тонкі лінії здалеку не мають ставати пунктиром. */
        float far = 4;
        /** Покоління тіні: 0 - вороний булат, 1 - хижак, 2 - уламки криги. */
        int stage;
        boolean near = true;
    }

    /** Гладка сітка, яку малюють одним заходом: точка, нормаль, колір, власне світло. */
    static final class Cast {
        float[] pos = new float[3 * 9000], nor = new float[3 * 9000], lit = new float[9000];
        int[] color = new int[9000], quads = new int[4 * 9000];
        int points, count;

        void clear() {
            points = count = 0;
        }

        int point(float x, float y, float z, float nx, float ny, float nz, int rgb, float light) {
            if (points == lit.length) {
                int n = points * 2;
                pos = Arrays.copyOf(pos, n * 3);
                nor = Arrays.copyOf(nor, n * 3);
                lit = Arrays.copyOf(lit, n);
                color = Arrays.copyOf(color, n);
            }
            int i = points * 3;
            pos[i] = x;
            pos[i + 1] = y;
            pos[i + 2] = z;
            nor[i] = nx;
            nor[i + 1] = ny;
            nor[i + 2] = nz;
            lit[points] = light;
            color[points] = rgb;
            return points++;
        }

        void quad(int a, int b, int c, int d) {
            if (count * 4 + 4 > quads.length) quads = Arrays.copyOf(quads, quads.length * 2);
            int i = count++ * 4;
            quads[i] = a;
            quads[i + 1] = b;
            quads[i + 2] = c;
            quads[i + 3] = d;
        }
    }

    /** Чверті циклу для кожної ноги: ліва й права передні, ліва й права задні. */
    private static final float[] WALK = {0.25f, 0.75f, 0, 0.5f}, TROT = {0.5f, 1, 0, 0.5f}, RUN = {0.44f, 0.6f, 0, 0.13f};
    /** Суглоби в позі спокою: {y, z}. */
    private static final float[] ELBOW = {0.87f, 0.367f}, KNEE = {0.48f, 0.418f}, FETLOCK = {0.16f, 0.4f}, TOE = {0, 0.47f}, SHOULDER = {1.24f, 0.37f},
            HIP = {1.09f, -0.56f}, STIFLE = {0.88f, -0.392f}, HOCK = {0.515f, -0.703f}, ANKLE = {0.16f, -0.66f}, TIP = {0, -0.588f};
    static final float SEAT = 1.4f;

    final Pose s;
    final Forge.Skin skin;
    /** Матриці кісток, по 12 чисел: з пози спокою в теперішню. */
    final float[][] bones = new float[BONES][];
    /** Чи стоїть копито на землі. */
    final boolean[] down = new boolean[4];
    final float[][] hooves = new float[4][];
    private final float walk, run, slow, beat;

    Steed(Pose s) {
        this.s = s;
        skin = Forge.SKINS[Math.min(2, s.stage)];
        walk = clamp(s.speed / 0.09f) * (1 - s.air);
        run = gallop(s.speed) * (1 - s.air);
        slow = clamp((s.speed - 0.08f) / 0.1f);
        beat = s.phase * TAU;
        trunk();
        for (int i = 0; i < 4; i++) leg(i);
    }

    private static float gallop(float speed) {
        return smooth((speed - 0.26f) / 0.24f);
    }

    /** Скільки блоків проходить за повний цикл ніг. */
    static float stride(float speed) {
        return mix(mix(0.95f, 1.9f, clamp((speed - 0.08f) / 0.1f)), 4.4f, gallop(speed));
    }

    // ---- Скелет ----

    /** Поворот на pitch у площині ходи (додатний - перед угору) і на yaw довкола вертикалі: точку from переносить у to. */
    private static float[] joint(float x0, float y0, float z0, float[] to, float pitch, float yaw) {
        float c = cos(pitch), k = sin(pitch), a = cos(yaw), b = sin(yaw);
        // Спершу нахил, потім поворот
        float[] m = {a, -b * k, b * c, 0, 0, c, k, 0, -b, -a * k, a * c, 0};
        for (int i = 0; i < 3; i++) m[i * 4 + 3] = to[i] - m[i * 4] * x0 - m[i * 4 + 1] * y0 - m[i * 4 + 2] * z0;
        return m;
    }

    static float[] at(float[] m, float x, float y, float z) {
        return new float[]{m[0] * x + m[1] * y + m[2] * z + m[3], m[4] * x + m[5] * y + m[6] * z + m[7], m[8] * x + m[9] * y + m[10] * z + m[11]};
    }

    static float[] turn(float[] m, float x, float y, float z) {
        return new float[]{m[0] * x + m[1] * y + m[2] * z, m[4] * x + m[5] * y + m[6] * z, m[8] * x + m[9] * y + m[10] * z};
    }

    /** Подих, крок, стрибок: наскільки тулуб нахилений, піднятий і вигнутий. */
    private float pitch, bob, arch;

    private void trunk() {
        float breath = sin(s.time * 0.075f), idle = (1 - walk) * (1 - s.air), t = s.phase;
        // На чвалі круп і плечі гойдаються по черзі: зад підбирається, коли передні ноги відриваються
        pitch = run * 0.13f * sin(beat + 0.9f) + walk * (1 - run) * 0.012f * sin(beat * 2 + 1) + s.rear * 0.86f + s.air * clamp(s.rise, -1, 1) * 0.36f - s.crouch * 0.05f + s.brake * 0.16f - s.land * 0.05f;
        bob = walk * (1 - run) * mix(0.012f, 0.032f, slow) * sin(beat * 2 - 0.4f) + run * 0.085f * sin(beat - 0.7f) - s.crouch * 0.17f - s.land * 0.2f + idle * 0.007f * breath - s.brake * 0.08f;
        arch = run * 0.17f * sin(beat - 0.35f) + s.crouch * 0.12f + s.land * 0.1f - s.air * 0.1f * s.rise + s.brake * 0.14f;
        float cy = 1.08f, cz = mix(-0.08f, -0.56f, Math.min(1, s.rear + s.brake * 0.7f));
        float[] mid = {0, cy + bob - s.rear * 0.1f, cz};
        float[] frame = joint(0, cy, cz, mid, pitch, 0);
        // Перед і зад тулуба згинаються назустріч: хребет працює
        float sway = walk * (1 - run) * 0.035f * sin(beat + 0.5f);
        bones[CHEST] = joint(0, 1.2f, -0.06f, at(frame, 0, 1.2f, -0.06f), pitch - arch * 0.45f, sway * 0.5f);
        bones[PELVIS] = joint(0, 1.2f, -0.26f, at(frame, 0, 1.2f + arch * 0.1f, -0.26f), pitch + arch * 0.62f, -sway);

        float nod = walk * (1 - run) * mix(0.075f, 0.03f, slow) * sin(beat * 2 + 0.6f) + run * 0.12f * sin(beat + 2.4f), look = idle * (0.05f * sin(s.time * 0.023f) + 0.03f * sin(s.time * 0.061f + 1));
        float reach = -0.30f * run - 0.05f * slow * walk + 0.07f * idle + nod + look - s.nod * 0.35f - s.crouch * 0.12f + s.land * 0.16f + s.brake * 0.3f + s.air * (0.12f * Math.max(0, s.rise) - 0.12f * Math.max(0, -s.rise));
        float wag = s.yaw + idle * 0.12f * sin(s.time * 0.017f), base = pitch * 0.55f + s.rear * 0.1f;
        // Коли фиркає, голова коротко труситься
        float shake = idle * (float) Math.pow(Math.max(0, sin(s.time * 0.011f)), 40) * 0.2f * sin(s.time * 1.6f);
        bones[NECK] = joint(0, 1.24f, 0.42f, at(bones[CHEST], 0, 1.24f, 0.42f), base + reach, wag * 0.28f + sway * 0.4f);
        bones[CREST] = joint(0, 1.51f, 0.64f, at(bones[NECK], 0, 1.51f, 0.64f), base + reach * 1.35f - 0.06f * run, wag * 0.62f + shake * 0.5f);
        float tuck = base * 0.55f + 0.24f * run + reach * 0.4f - s.nod * 0.55f - 0.12f * s.rear - 0.1f * s.crouch + 0.2f * s.brake + 0.06f * idle * sin(s.time * 0.031f + 2) + nod * 0.7f;
        bones[HEAD] = joint(0, 1.87f, 0.89f, at(bones[CREST], 0, 1.87f, 0.89f), tuck, wag + shake);
        for (int side = 0; side < 2; side++) { // вуха: на чвалі притиснуті, на місці слухають
            float x = side == 0 ? 0.052f : -0.052f, flick = (float) Math.pow(Math.max(0, sin(s.time * 0.043f + side * 2.4f)), 18) * 0.5f;
            bones[EAR + side] = joint(x, 1.945f, 0.94f, at(bones[HEAD], x, 1.945f, 0.94f), tuck + 0.75f * run + 0.3f * s.rear + flick * 0.6f - 0.12f * idle, wag + shake + (side == 0 ? 1 : -1) * (0.15f + flick));
        }
    }

    // ---- Ноги ----

    private static float elevation(float[] a, float[] b) {
        return (float) Math.atan2(b[0] - a[0], b[1] - a[1]);
    }

    private void leg(int i) {
        boolean front = i < 2;
        float side = i % 2 == 0 ? 1 : -1, shift = mix(mix(WALK[i], TROT[i], slow), RUN[i], run), duty = mix(mix(0.62f, 0.46f, slow), 0.26f, run);
        float stride = stride(s.speed), reach = Math.min(0.62f, stride * duty * 0.5f) * walk, lift = mix(mix(0.12f, 0.24f, slow), front ? 0.4f : 0.34f, run) * walk;
        float u = wrap(s.phase + shift), z, y, curl;
        if (u < duty) { // опора: копито стоїть, тіло проходить над ним
            float t = u / duty;
            z = reach * (1 - 2 * t);
            y = 0;
            curl = smooth((t - 0.7f) / 0.3f) * 0.55f;
            down[i] = walk > 0.2f;
        } else { // перенос: зігнулась, винеслась уперед, розпрямилась перед землею
            float t = (u - duty) / (1 - duty), e = mix(t, t * t * (3 - 2 * t), 0.75f);
            z = reach * (2 * e - 1) + (front ? 0.06f : 0.02f) * run * sin(t * PI);
            y = lift * (float) Math.pow(sin((float) Math.pow(t, 0.9) * PI), 0.9);
            curl = 0.55f * (1 - smooth(t * 2.5f)) + (front ? 1.25f : 0.95f) * smooth(t * 3) * (1 - smooth((t - 0.45f) / 0.45f)) - 0.18f * smooth((t - 0.75f) / 0.25f) * walk;
        }
        curl *= walk;
        float idle = (1 - walk) * (1 - s.air) * (1 - s.rear), rest = 0;
        if (idle > 0) {
            if (front) { // час від часу риє землю копитом
                float dig = (float) Math.pow(Math.max(0, sin(s.time * 0.0093f + i * 1.9f)), 26) * idle, p = s.time * 0.32f;
                y += dig * 0.13f * Math.max(0, sin(p));
                z += dig * (0.1f + 0.15f * cos(p));
                curl += dig * 0.9f * Math.max(0, sin(p));
            } else { // задня відпочиває на носку
                rest = idle * smooth(sin(s.time * 0.011f + i * PI) * 4 - 2.6f);
                z += rest * 0.07f;
                y += rest * 0.035f;
                curl += rest * 0.85f;
            }
        }
        z += (front ? 0.2f : 0.26f) * s.brake - (front ? 0.02f : -0.05f) * s.crouch;
        float[] tip = {(front ? TOE[0] : TIP[0]) + y, (front ? TOE[1] : TIP[1]) + z};
        if (s.air > 0) { // на зльоті передні підібгані, задні ще штовхають; униз передні тягнуться до землі
            float r = clamp(s.rise, -1, 1), up = Math.max(0, r), dn = Math.max(0, -r), soft = 0.025f * sin(s.time * 0.45f + i * 1.9f);
            float fy = front ? 0.5f + 0.1f * up - 0.4f * dn + soft + side * 0.045f : 0.2f - 0.12f * up + 0.3f * dn + soft - side * 0.045f, fz = front ? 0.62f + 0.12f * up + 0.2f * dn : -0.92f - 0.3f * up + 0.42f * dn;
            float[] p = at(bones[front ? CHEST : PELVIS], 0, fy, fz);
            tip[0] = mix(tip[0], p[1], s.air);
            tip[1] = mix(tip[1], p[2], s.air);
            curl = mix(curl, front ? 1.5f - 1.25f * dn : 0.95f - 0.3f * dn, s.air);
        }
        if (s.rear > 0) { // дибки: передні б'ють повітря, задні широко стоять
            float paw = s.time * 0.5f + i * PI;
            if (front) {
                float[] p = at(bones[CHEST], 0, 0.6f + 0.13f * sin(paw), 0.78f + 0.13f * cos(paw));
                tip[0] = mix(tip[0], p[1], s.rear);
                tip[1] = mix(tip[1], p[2], s.rear);
                curl = mix(curl, 1.15f + 0.45f * cos(paw + 0.6f), s.rear);
            } else tip[1] = mix(tip[1], -0.5f - side * 0.1f, s.rear);
        }
        float wide = (front ? 0.148f : 0.152f) * (front ? mix(1, 0.72f, run) : mix(1, 0.86f, run)) * (front ? 1 : 1 + 0.25f * s.rear) - s.lean * 0.12f * (1 - s.air), x = side * wide, x0 = side * (front ? 0.148f : 0.152f);
        int b = (front ? FRONT : HIND) + (side > 0 ? 0 : 4), root = front ? CHEST : PELVIS;
        float[] rest0 = front ? FETLOCK : ANKLE, toe0 = front ? TOE : TIP;
        // Копито лежить на землі, а підігнуте відхиляється назад
        float bend = -curl, dy = toe0[0] - rest0[0], dz = toe0[1] - rest0[1];
        float[] ankle = {tip[0] - (dy * cos(bend) + dz * sin(bend)), tip[1] - (dz * cos(bend) - dy * sin(bend))};
        float swing = clamp((ankle[1] - rest0[1]) * 0.9f, -0.7f, 0.7f), raised = clamp((ankle[0] - rest0[0]) * 1.4f);
        float[] top = front ? SHOULDER : HIP, mid0 = front ? ELBOW : STIFLE, low0 = front ? KNEE : HOCK;
        float[] t3 = at(bones[root], x0, top[0], top[1]);
        float hang = front ? pitch * 0.35f : pitch * 0.3f;
        float a1 = hang + swing * (front ? 0.42f : 0.62f) + raised * (front ? 0.22f : 0.5f) + (front ? 0 : s.crouch * 0.22f + s.land * 0.2f + s.brake * 0.35f);
        bones[b] = joint(x0, top[0], top[1], t3, a1, 0);
        float[] elbow = at(bones[b], x0, mid0[0], mid0[1]);
        // Колінний суглоб дивиться вперед, скаковий - назад
        float l1 = dist(mid0, low0), l2 = dist(low0, rest0);
        float[] e2 = {elbow[1], elbow[2]}, knee = bend(e2, ankle, l1, l2, front ? 1 : -1);
        float slide = (x - x0);
        bones[b + 1] = joint(x0, mid0[0], mid0[1], elbow, elevation(e2, knee) - elevation(mid0, low0), 0);
        lean(bones[b + 1], mid0[0], slide * 0.5f / l1);
        bones[b + 2] = joint(x0, low0[0], low0[1], new float[]{elbow[0] + slide * 0.5f, knee[0], knee[1]}, elevation(knee, ankle) - elevation(low0, rest0), 0);
        lean(bones[b + 2], low0[0], slide * 0.5f / l2);
        bones[b + 3] = joint(x0, rest0[0], rest0[1], new float[]{x + (elbow[0] - x0), ankle[0], ankle[1]}, bend, 0);
        hooves[i] = at(bones[b + 3], x0, toe0[0], toe0[1]);
        if (s.air > 0.4f || front && s.rear > 0.4f || y > 0.02f) down[i] = false;
    }

    /** Ледь зсуває нижній кінець кістки вбік: ноги сходяться під тілом. */
    private static void lean(float[] m, float y0, float k) {
        m[1] -= k;
        m[3] += k * y0;
    }

    private static float dist(float[] a, float[] b) {
        return (float) Math.hypot(a[0] - b[0], a[1] - b[1]);
    }

    /** Суглоб між a і c ({y, z}); задовгу відстань рідка нога дотягує. */
    private static float[] bend(float[] a, float[] c, float up, float low, float way) {
        float dy = c[0] - a[0], dz = c[1] - a[1], d = (float) Math.sqrt(dy * dy + dz * dz) + 1e-5f, whole = (up + low) * 0.998f;
        float along = d >= whole ? d * up / (up + low) : (up * up - low * low + d * d) / (2 * d), off = d >= whole ? 0.004f : (float) Math.sqrt(Math.max(0, up * up - along * along));
        float ey = dy / d, ez = dz / d, py = ez, pz = -ey;
        if (pz * way < 0) {
            py = -py;
            pz = -pz;
        }
        return new float[]{a[0] + ey * along + py * off, a[1] + ez * along + pz * off};
    }

    /** Де сідло в цю мить: {наскільки вище звичного, наскільки вперед, нахил у радіанах}. */
    float[] saddle() {
        float[] p = saddlePoint();
        return new float[]{p[1] - SEAT, p[2] + 0.02f, pitch - arch * 0.2f};
    }

    private float[] saddlePoint() {
        float[] a = at(bones[CHEST], 0, SEAT, -0.02f), b = at(bones[PELVIS], 0, SEAT, -0.02f);
        return new float[]{(a[0] + b[0]) / 2, a[1] * 0.75f + b[1] * 0.25f, a[2] * 0.75f + b[2] * 0.25f};
    }

    // ---- Шкіра ----

    /** Точка й нормаль, які тягнуть одразу кілька кісток. */
    private void bind(SteedMesh.Part p, int i, float off, float[] to) {
        float x = p.pos[i * 3] + p.nor[i * 3] * off, y = p.pos[i * 3 + 1] + p.nor[i * 3 + 1] * off, z = p.pos[i * 3 + 2] + p.nor[i * 3 + 2] * off, nx = p.nor[i * 3], ny = p.nor[i * 3 + 1], nz = p.nor[i * 3 + 2];
        float px = 0, py = 0, pz = 0, qx = 0, qy = 0, qz = 0;
        for (int k = i * 4; k < i * 4 + 4; k++) {
            float w = p.weight[k];
            if (w == 0) continue;
            float[] m = bones[p.bone[k]];
            px += w * (m[0] * x + m[1] * y + m[2] * z + m[3]);
            py += w * (m[4] * x + m[5] * y + m[6] * z + m[7]);
            pz += w * (m[8] * x + m[9] * y + m[10] * z + m[11]);
            qx += w * (m[0] * nx + m[1] * ny + m[2] * nz);
            qy += w * (m[4] * nx + m[5] * ny + m[6] * nz);
            qz += w * (m[8] * nx + m[9] * ny + m[10] * nz);
        }
        float l = (float) Math.sqrt(qx * qx + qy * qy + qz * qz) + 1e-9f;
        to[0] = px;
        to[1] = py;
        to[2] = pz;
        to[3] = qx / l;
        to[4] = qy / l;
        to[5] = qz / l;
    }

    private final float[] v = new float[6];

    void body(SteedMesh mesh, Cast c) {
        int lod = s.near ? 0 : 1, first = c.points;
        SteedMesh.Part p = mesh.body[lod];
        for (int i = 0; i < p.n; i++) {
            bind(p, i, 0, v);
            // Спина ловить світло, черево тоне в темряві, у западинах - тінь; ноги темнішають до копит
            float up = 0.5f + 0.5f * v[4], low = clamp(p.pos[i * 3 + 1] / 0.5f), k = p.tone[i] * (0.3f + 0.7f * up) * (0.72f + 0.28f * low);
            c.point(v[0], v[1], v[2], v[3], v[4], v[5], tint(mixed(skin.dark(), skin.mid(), k * 0.85f), 0.45f + 0.62f * k), 0);
        }
        int[] q = mesh.quads[lod];
        for (int i = 0; i < q.length; i += 4) c.quad(first + q[i], first + q[i + 1], first + q[i + 2], first + q[i + 3]);
    }

    /** Пластини: темний булат зі світним краєм, кістка хижака або брили криги, що ширяють над тілом. */
    void plates(SteedMesh mesh, Cast c, Forge.Out light) {
        for (SteedMesh.Plate plate : mesh.plates) {
            int kind = plate.kind(), rows = plate.rows(), cols = plate.cols(), n = rows * cols;
            boolean bone = s.stage == 1 && kind != 2, ice = s.stage == 2;
            if (s.stage == 0 && kind >= 3 && kind <= 5) continue; // у першого покоління круп вільний
            float hover = ice && kind != 2 ? 0.02f + 0.008f * sin(s.time * 0.07f + kind * 1.7f) : 0, thick = 0.014f;
            int dark = bone ? 0x2A1614 : tint(skin.dark(), 1.3f), mid = bone ? 0x8B7268 : ice ? skin.lite() : tint(skin.mid(), 1.25f), lite = bone ? Forge.BONE : ice ? skin.edge() : skin.lite();
            int top = c.points;
            float[][] edge = new float[cols][], spine = new float[rows][], left = new float[rows][], right = new float[rows][];
            for (int i = 0; i < n; i++) {
                int r = i / cols, k = i % cols;
                float a = 2f * k / (cols - 1) - 1, b = r / (rows - 1f), ridge = (float) Math.exp(-a * a * 60), rim = Math.max(smooth((Math.abs(a) - 0.72f) / 0.28f), smooth((b - 0.74f) / 0.26f));
                bind(plate.part(), i, hover + ridge * 0.006f, v);
                int color = mixed(mixed(dark, mid, 0.25f + 0.5f * (0.5f + 0.5f * v[4])), lite, 0.55f * ridge + 0.7f * rim * rim);
                c.point(v[0], v[1], v[2], v[3], v[4], v[5], color, ice ? 0.16f : 0.04f);
                float[] at = {v[0] + v[3] * 0.003f, v[1] + v[4] * 0.003f, v[2] + v[5] * 0.003f};
                if (r == rows - 1) edge[k] = at;
                if (k == cols / 2) spine[r] = at;
                if (k == 0) left[r] = at;
                if (k == cols - 1) right[r] = at;
            }
            for (int r = 0; r + 1 < rows; r++) for (int k = 0; k + 1 < cols; k++) c.quad(top + r * cols + k, top + r * cols + k + 1, top + (r + 1) * cols + k + 1, top + (r + 1) * cols + k);
            rim(plate, c, hover, thick, dark, lite);
            if (light == null || !s.near) continue;
            float power = 0.55f + 0.2f * sin(s.time * 0.09f + kind);
            trace(light, edge, 0.014f, skin.edge(), power);
            trace(light, left, 0.01f, skin.edge(), power * 0.7f);
            trace(light, right, 0.01f, skin.edge(), power * 0.7f);
            if (kind == 0) trace(light, spine, 0.013f, skin.edge(), power * 0.8f);
        }
    }

    /** Боки пластини: без них вона була б паперовою. */
    private void rim(SteedMesh.Plate plate, Cast c, float hover, float thick, int dark, int lite) {
        int rows = plate.rows(), cols = plate.cols(), n = 2 * (rows + cols) - 4, a = -1, b = -1, a0 = 0, b0 = 0;
        for (int j = 0; j <= n; j++) {
            int k = j % n, r, q;
            if (k < cols) {
                r = 0;
                q = k;
            } else if (k < cols + rows - 1) {
                r = k - cols + 1;
                q = cols - 1;
            } else if (k < 2 * cols + rows - 2) {
                r = rows - 1;
                q = cols - 1 - (k - cols - rows + 2);
            } else {
                r = rows - 1 - (k - 2 * cols - rows + 3);
                q = 0;
            }
            int i = r * cols + q;
            bind(plate.part(), i, hover, v);
            // Нормаль бічної грані дивиться від середини пластини
            float[] o = v.clone();
            bind(plate.part(), (rows / 2) * cols + cols / 2, hover, v);
            float nx = o[0] - v[0], ny = o[1] - v[1], nz = o[2] - v[2], l = (float) Math.sqrt(nx * nx + ny * ny + nz * nz) + 1e-6f;
            int e = c.point(o[0], o[1], o[2], nx / l, ny / l, nz / l, lite, 0.1f), f = c.point(o[0] - o[3] * thick, o[1] - o[4] * thick, o[2] - o[5] * thick, nx / l, ny / l, nz / l, dark, 0);
            if (a >= 0) c.quad(a, e, f, b);
            a = e;
            b = f;
        }
    }

    private void trace(Forge.Out light, float[][] p, float wide, int color, float power) {
        wide = Math.max(wide, s.far * 0.0036f);
        for (int i = 0; i + 1 < p.length; i++) light.beam(p[i], p[i + 1], wide, color, power);
    }

    /** Лінії світла на тілі: удари серця біжать ними від грудей до копит. */
    void lines(SteedMesh mesh, Forge.Out light) {
        for (int j = 0; j < mesh.lines.length; j++) {
            SteedMesh.Line line = mesh.lines[j];
            SteedMesh.Part p = line.part();
            float[] a = null;
            float pa = 0;
            int step = s.near ? 1 : 3;
            for (int i = 0; i < p.n; i += step) {
                bind(p, i, 0, v);
                float t = i / (p.n - 1f), taper = sin((0.08f + 0.88f * t) * PI), pulse = sin(t * 5 - s.time * (0.12f + 0.2f * s.speed) + j / 2 * 0.9f), power = (0.34f + 0.3f * run + 0.62f * (float) Math.pow(Math.max(0, pulse), 6)) * (0.35f + 0.65f * taper);
                float[] b = {v[0], v[1], v[2]};
                if (a != null) {
                    float w = Math.max(line.width() * (0.35f + 0.65f * taper), s.far * 0.0042f * (0.4f + 0.6f * taper));
                    light.beam(a, b, w * 1.15f, skin.core(), (pa + power) * 0.42f);
                    light.beam(a, b, w * 4.2f, skin.glow(), (pa + power) * 0.24f);
                }
                a = b;
                pa = power;
            }
        }
    }

    /** Повід: від вудил до рук вершника, провисає й тремтить на бігу. */
    void reins(Cast c, boolean ridden) {
        if (!s.near) return;
        for (int side = -1; side <= 1; side += 2) {
            float[] bit = at(bones[HEAD], side * 0.052f, 1.6f, 1.265f), hand = mix(at(bones[CHEST], side * 0.045f, ridden ? 1.62f : 1.44f, ridden ? 0.3f : 0.17f), at(bones[NECK], side * 0.045f, ridden ? 1.62f : 1.44f, ridden ? 0.3f : 0.17f), 0.4f);
            float[][] p = new float[13][];
            for (int i = 0; i < p.length; i++) {
                float t = i / (p.length - 1f), sag = 4 * t * (1 - t);
                p[i] = mix(bit, hand, t);
                p[i][0] += side * 0.15f * sag * (0.7f + 0.3f * (1 - t));
                p[i][1] -= sag * (0.1f + 0.05f * walk * sin(beat * 2 + t * 3) - 0.05f * run);
            }
            strap(c, p, 0.011f);
        }
    }

    /** Вузький ремінь сталої ширини. */
    private void strap(Cast c, float[][] p, float wide) {
        int a = -1;
        for (int i = 0; i < p.length; i++) {
            float[] d = Forge.sub(p[Math.min(p.length - 1, i + 1)], p[Math.max(0, i - 1)]), x;
            Forge.norm(d);
            x = Forge.cross(d, new float[]{0, 1, 0});
            Forge.norm(x);
            float[] y = Forge.cross(d, x);
            int b = c.points;
            for (int k = 0; k < 4; k++) {
                float u = k == 0 ? 1 : k == 2 ? -1 : 0, w = k == 1 ? 1 : k == 3 ? -1 : 0, nx = x[0] * u + y[0] * w, ny = x[1] * u + y[1] * w, nz = x[2] * u + y[2] * w;
                c.point(p[i][0] + nx * wide * (u == 0 ? 0.4f : 1), p[i][1] + ny * wide, p[i][2] + nz * wide, nx, ny, nz, w == 0 ? skin.lite() : skin.mid(), 0.08f);
            }
            if (a >= 0) for (int k = 0; k < 4; k++) c.quad(a + k, a + (k + 1) % 4, b + (k + 1) % 4, b + k);
            a = b;
        }
    }

    /** Те, що потрібно вершникові, аби сидіти разом із рухом. */
    Gait.Seat seat(float duck) {
        return new Gait.Seat(beat, walk * slow * (1 - run), run, s.air, clamp(s.rise, -1, 1), s.land, s.rear, s.brake, s.lean, duck, s.time);
    }

    /** Очі, ніздрі, подих. */
    void face(Forge.Out light) {
        float[] h = bones[HEAD];
        float blink = (float) Math.pow(Math.max(0, sin(s.time * 0.037f)), 90), fire = 1 - 0.9f * blink;
        for (int side = -1; side <= 1; side += 2) {
            float[] in = at(h, side * 0.0825f, 1.806f, 1.112f), eye = at(h, side * 0.089f, 1.816f, 1.082f), out = at(h, side * 0.088f, 1.83f, 1.048f);
            float[] trail = at(h, side * (0.105f + 0.02f * run), 1.862f + 0.012f * sin(s.time * 0.31f), 0.97f - 0.16f * run);
            light.beam(in, eye, 0.03f, skin.core(), fire);
            light.beam(eye, out, 0.034f, skin.core(), fire);
            light.beam(out, trail, 0.03f, skin.edge(), (0.4f + 0.4f * run) * fire);
            light.spot(eye, 0.15f, skin.glow(), 0.75f * fire);
            float puff = wrap(s.time * (0.02f + 0.03f * run)), breath = puff < 0.45f ? sin(puff / 0.45f * PI) : 0;
            float[] nose = at(h, side * 0.047f, 1.588f, 1.36f);
            light.spot(nose, 0.05f, skin.glow(), 0.2f + 0.35f * breath + 0.2f * run);
            if (s.near && breath > 0.05f) {
                float far = 0.05f + 0.2f * puff / 0.45f;
                float[] mist = at(h, side * (0.05f + 0.1f * far), 1.588f - 0.25f * far, 1.36f + far * (1 - 0.7f * run));
                light.smoke(nose, mist, 0.03f, 0.05f + 0.22f * far, 0x2A1D45, 0.4f * breath, 0.02f);
            }
        }
    }

    // ---- Грива й хвіст ----

    static final int MANE = 11, MANE_NODES = 7, TAIL = 5, TAIL_NODES = 10;
    /** Гребінь шиї від холки до потилиці: {y, z}. */
    private static final float[][] RIDGE = {{1.415f, 0.36f}, {1.475f, 0.4f}, {1.56f, 0.455f}, {1.66f, 0.515f}, {1.755f, 0.585f}, {1.84f, 0.665f}, {1.905f, 0.75f}, {1.945f, 0.84f}, {1.955f, 0.925f}};

    static Strands mane() {
        return new Strands(MANE + 1, MANE_NODES, 0.62f, 0.09f, 0.0075f);
    }

    static Strands tail() {
        return new Strands(TAIL, TAIL_NODES, 0.6f, 0.07f, 0.008f);
    }

    private float[] neck(float t, float y, float z, float x) {
        // Низ гриви їде з грудьми, середина - з шиєю, верх - із потилицею
        float a = clamp(t * 3.2f), b = clamp((t - 0.45f) * 3), d = clamp((t - 0.86f) * 6);
        float[] p = mix(at(bones[CHEST], x, y, z), at(bones[NECK], x, y, z), a);
        p = mix(p, at(bones[CREST], x, y, z), b);
        return mix(p, at(bones[HEAD], x, y, z), d);
    }

    /** Форма гриви у спокої: пасма здіймаються з гребеня, лягають назад і спадають то на один бік, то на другий. */
    float[][][] maneRest() {
        float[][][] r = new float[MANE + 1][MANE_NODES][];
        for (int i = 0; i <= MANE; i++) {
            boolean lock = i == MANE; // останнє пасмо - чубчик
            float t = lock ? 1 : i / (MANE - 1f);
            float[] g = ridge(t);
            float side = i % 2 == 0 ? 1 : -1, len = lock ? 0.26f : 0.36f + 0.2f * sin(t * PI * 0.92f) + 0.05f * sin(i * 5f);
            for (int j = 0; j < MANE_NODES; j++) {
                float k = j / (MANE_NODES - 1f), out = sin(k * PI * 0.62f);
                float y = g[0] + g[2] * len * 0.42f * out - len * 0.6f * k * k, z = g[1] - Math.abs(g[3]) * len * 0.5f * out - len * 0.34f * k, x = side * (0.02f + 0.17f * out * (0.45f + len));
                if (lock) {
                    y = 1.965f + 0.07f * sin(k * PI) - 0.13f * k;
                    z = 0.955f + 0.21f * k;
                    x = 0.03f * sin(k * 3);
                    r[i][j] = at(bones[HEAD], x, y, z);
                } else r[i][j] = neck(t, y, z, x);
            }
        }
        return r;
    }

    /** {y, z, напрям назовні y, z}. */
    private static float[] ridge(float t) {
        float x = t * (RIDGE.length - 1);
        int i = Math.min(RIDGE.length - 2, (int) x);
        float f = x - i, dy = RIDGE[i + 1][0] - RIDGE[i][0], dz = RIDGE[i + 1][1] - RIDGE[i][1], l = (float) Math.hypot(dy, dz);
        return new float[]{mix(RIDGE[i][0], RIDGE[i + 1][0], f) - dz / l * 0.02f, mix(RIDGE[i][1], RIDGE[i + 1][1], f) + dy / l * 0.02f, dz / l, -dy / l};
    }

    float[][][] tailRest() {
        float[][][] r = new float[TAIL][TAIL_NODES][];
        float lift = 0.05f + 0.13f * run + 0.1f * s.rear + 0.05f * s.air, swish = (1 - walk) * 0.12f * sin(s.time * 0.05f);
        for (int i = 0; i < TAIL; i++) {
            float a = i * TAU / TAIL, len = 0.98f + 0.1f * sin(i * 3f);
            for (int j = 0; j < TAIL_NODES; j++) {
                float k = j / (TAIL_NODES - 1f), open = 0.035f + 0.1f * sin(Math.min(1, k * 1.15f) * PI * 0.8f);
                float y = 1.275f + lift * sin(Math.min(1, k * 2.2f) * PI * 0.5f) * 1.2f - len * k * k * (0.98f - 0.5f * run) + sin(a) * open, z = -0.8f - len * (0.3f * smooth(k * 2.4f) + 0.16f * k + 0.35f * run * k), x = cos(a) * open + swish * k;
                r[i][j] = at(bones[PELVIS], x, y, z);
            }
        }
        return r;
    }

    /** Пасма з ланцюжків: кожен веде кілька стрічок різної довжини, кінчики світяться. guide[i][j] - точки в просторі скакуна. */
    void hair(Cast c, float[][][] guide, boolean tail) {
        int each = s.near ? tail ? 10 : 7 : tail ? 3 : 2, n = guide.length, bits = guide[0].length, per = s.near ? 2 : 1;
        for (int g = 0; g < n; g++) for (int e = 0; e < each; e++) {
            float seed = g * 3.1f + e * 1.7f, f = tail ? 0 : (e + 0.5f) / each - 0.5f, cut = tail ? 0.72f + 0.28f * Math.abs(sin(seed * 2.3f)) : 0.66f + 0.34f * Math.abs(sin(seed * 1.9f));
            if (!tail && g == n - 1) f = 0;
            // Пасмо між двома ланцюжками того самого боку
            int other = tail ? (g + 1) % n : f > 0 ? Math.min(n - 2, g + 2) : Math.max(0, g - 2);
            float share = tail ? 0.5f * (e % 3) / 3f : g == n - 1 ? 0 : Math.abs(f);
            int m = (bits - 1) * per + 1;
            float[][] q = new float[bits][];
            for (int j = 0; j < bits; j++) {
                float k = j / (bits - 1f), curl = (tail ? 0.05f : 0.028f) * k * (1 + 0.4f * s.speed);
                float[] p = mix(guide[g][j], guide[other][j], share);
                p[0] += curl * sin(s.time * 0.13f + seed * 2 - k * 4.5f) + (tail ? 0.035f * cos(seed * 4) : 0.02f * cos(seed * 5)) * (0.3f + k);
                p[1] += curl * 0.8f * cos(s.time * 0.11f + seed * 3 - k * 4) + (tail ? 0.03f : 0.018f) * sin(seed * 4) * (0.3f + k);
                p[2] += curl * 0.6f * sin(s.time * 0.09f + seed - k * 5);
                q[j] = p;
            }
            float[][] line = per == 1 ? q : spline(q, per);
            int last = Math.max(3, Math.round((m - 1) * cut));
            float wide = tail ? 0.034f : 0.03f + 0.006f * sin(seed);
            ribbon(c, line, last + 1, Math.max(wide * (s.near ? 1 : 1.6f), s.far * 0.0042f), seed);
        }
    }

    /** Гостра стрічка ромбом: темна від кореня, з гарячим кінчиком. */
    private void ribbon(Cast c, float[][] p, int n, float wide, float seed) {
        int a = -1;
        float[] side = {1, 0, 0};
        for (int i = 0; i < n; i++) {
            float t = i / (n - 1f), w = wide * (0.5f + 0.5f * Math.min(1, t * 5)) * (float) Math.pow(1 - t, 0.72) + 0.0012f;
            float[] d = Forge.sub(p[Math.min(n - 1, i + 1)], p[Math.max(0, i - 1)]);
            Forge.norm(d);
            // Площина стрічки повільно скручується
            float tw = seed + t * 1.6f;
            float[] ref = {cos(tw), 0.3f * sin(tw), sin(tw)}, x = Forge.cross(d, ref);
            if (x[0] * x[0] + x[1] * x[1] + x[2] * x[2] < 1e-5f) x = side;
            Forge.norm(x);
            if (x[0] * side[0] + x[1] * side[1] + x[2] * side[2] < 0) x = new float[]{-x[0], -x[1], -x[2]};
            side = x;
            float[] y = Forge.cross(d, x);
            float hot = smooth((t - 0.5f) / 0.5f), thin = w * 0.36f;
            int color = mixed(mixed(skin.dark(), skin.mid(), 0.25f + 0.35f * t), skin.edge(), hot * 0.9f), rim = mixed(skin.mid(), skin.edge(), 0.3f + 0.7f * hot);
            float lit = hot * 0.75f;
            int b = c.point(p[i][0] + x[0] * w, p[i][1] + x[1] * w, p[i][2] + x[2] * w, x[0], x[1], x[2], rim, Math.max(0.12f, lit));
            c.point(p[i][0] + y[0] * thin, p[i][1] + y[1] * thin, p[i][2] + y[2] * thin, y[0], y[1], y[2], color, lit);
            c.point(p[i][0] - x[0] * w, p[i][1] - x[1] * w, p[i][2] - x[2] * w, -x[0], -x[1], -x[2], rim, Math.max(0.12f, lit));
            c.point(p[i][0] - y[0] * thin, p[i][1] - y[1] * thin, p[i][2] - y[2] * thin, -y[0], -y[1], -y[2], color, lit);
            if (a >= 0) for (int k = 0; k < 4; k++) c.quad(a + k, a + (k + 1) % 4, b + (k + 1) % 4, b + k);
            a = b;
        }
    }

    /** Щітки над копитами: короткі язики, що тягнуться за рухом. */
    void feathers(Cast c, Forge.Out light) {
        for (int i = 0; i < 4; i++) {
            boolean front = i < 2;
            int b = (front ? FRONT : HIND) + (i % 2 == 0 ? 3 : 7);
            float x0 = (i % 2 == 0 ? 1 : -1) * (front ? 0.148f : 0.152f), z0 = front ? 0.4f : -0.66f, wind = Math.min(1, s.speed * 1.4f);
            if (s.near) for (int j = 0; j < 8; j++) {
                float a = (j - 3.5f) * 0.55f, len = 0.15f + 0.05f * sin(j * 4f + i);
                float[][] p = new float[5][];
                for (int k = 0; k < 5; k++) {
                    float t = k / 4f, out = 0.036f + 0.03f * sin(t * PI);
                    float[] q = at(bones[b], x0 + sin(a) * out, 0.17f - len * 0.75f * t * (1 - 0.45f * wind) + 0.03f * wind * t, z0 - cos(a) * out);
                    q[1] = Math.max(0.01f, q[1] + 0.012f * sin(s.time * 0.45f + j * 2 - t * 4 + i) * t);
                    q[2] -= (0.05f + 0.24f * wind) * t * t;
                    p[k] = q;
                }
                ribbon(c, p, 5, 0.02f, j * 1.3f + i);
            }
            if (light != null && down[i]) light.spot(new float[]{hooves[i][0], hooves[i][1] + 0.03f, hooves[i][2] - 0.02f}, 0.22f, skin.glow(), 0.4f * walk);
        }
    }

    // ---- Покоління ----

    /** Роги й шипи хижака або ріг і скалки криги. */
    void crown(Forge.Out to) {
        Forge.Mover o = new Forge.Mover(to);
        if (s.stage == 1) {
            o.m = bones[HEAD];
            for (int side = -1; side <= 1; side += 2) {
                horn(o, new float[][]{{side * 0.05f, 1.925f, 1.0f}, {side * 0.125f, 2.03f, 0.985f}, {side * 0.185f, 2.13f, 1.05f}, {side * 0.175f, 2.2f, 1.18f}, {side * 0.13f, 2.215f, 1.29f}}, 0.034f, 5);
                horn(o, new float[][]{{side * 0.075f, 1.74f, 0.985f}, {side * 0.12f, 1.69f, 0.955f}, {side * 0.14f, 1.66f, 0.89f}}, 0.018f, 3);
            }
            for (int k = 0; k < 4; k++) { // шипи на лобовій пластині
                float t = k / 3f, y = mix(1.93f, 1.72f, t), z = mix(1.075f, 1.285f, t);
                spike(o, new float[]{0, y, z}, new float[]{0, y + mix(0.13f, 0.05f, t), z + mix(0.05f, 0.04f, t)}, 0.017f);
            }
            for (int k = 0; k < 4; k++) { // хребет: по шипу на кожній пластині крупа
                float t = k / 3f, z = mix(-0.76f, -0.32f, t);
                o.m = bones[PELVIS];
                spike(o, new float[]{0, mix(1.36f, 1.41f, t), z}, new float[]{0, mix(1.36f, 1.41f, t) + 0.13f + 0.05f * sin(t * PI), z - 0.13f}, 0.032f);
            }
            o.m = bones[CHEST];
            for (int side = -1; side <= 1; side += 2) for (int k = 0; k < 3; k++) { // плечові ікла
                float y = 1.13f - 0.075f * k, z = 0.47f + 0.045f * k;
                horn(o, new float[][]{{side * (0.2f - 0.02f * k), y, z}, {side * (0.275f - 0.015f * k), y + 0.03f, z + 0.03f}, {side * (0.3f - 0.02f * k), y + 0.05f, z + 0.13f}}, 0.02f, 3);
            }
        } else if (s.stage == 2) {
            o.m = bones[HEAD];
            crystal(o, new float[]{0, 1.9f, 1.09f}, new float[]{0, 2.38f, 1.42f}, 0.034f, 0.25f);
            for (int side = -1; side <= 1; side += 2) crystal(o, new float[]{side * 0.035f, 1.915f, 1.06f}, new float[]{side * 0.075f, 2.1f, 1.15f}, 0.018f, 0.2f);
            int n = s.near ? 15 : 7;
            o.m = null;
            for (int j = 0; j < n; j++) { // скалки пливуть над гривою
                float t = (j + 0.5f) / n, w = s.time * 0.04f + j * 2.4f, size = 0.1f + 0.06f * sin(j * 3.3f);
                float[] g = ridge(t), a = neck(t, g[0] + g[2] * (0.13f + 0.03f * sin(w)), g[1] + g[3] * (0.13f + 0.03f * sin(w)), 0.07f * sin(w * 0.7f + j));
                float[] b = {a[0] + 0.25f * size * sin(j), a[1] + size * (0.95f - 0.35f * run), a[2] - size * (0.55f + 0.8f * run)};
                crystal(o, a, b, size * 0.2f, 0.2f);
            }
            for (int k = 0; k < 4; k++) { // крижаний гребінь на крупі
                float t = k / 3f, z = mix(-0.76f, -0.32f, t), h = 0.15f + 0.09f * sin(t * PI);
                o.m = bones[PELVIS];
                for (int side = -1; side <= 1; side += 2) crystal(o, new float[]{side * 0.05f, 1.37f, z}, new float[]{side * (0.09f + 0.02f * sin(k * 4)), 1.38f + h, z - 0.12f}, 0.024f, 0.15f);
            }
            o.m = null;
            for (int j = 0; j < (s.near ? 12 : 4); j++) { // іній кружляє довкола ніг
                float w = s.time * 0.045f + j * TAU / 12, life = wrap(s.time * 0.006f + j * 0.31f), size = 0.07f * sin(life * PI);
                float[] a = {cos(w) * 0.45f, 0.12f + 0.75f * life, sin(w) * 0.85f - 0.1f - 0.5f * s.speed * life};
                crystal(o, a, new float[]{a[0], a[1] + size * 1.7f, a[2] - size * s.speed}, size * 0.3f, 0.3f);
            }
        }
    }

    private void horn(Forge.Out o, float[][] c, float thick, int per) {
        float[][] q = spline(c, per);
        int n = 7;
        float[] u = null;
        for (int i = 0; i + 1 < q.length; i++) {
            float t = i / (q.length - 1f), t1 = (i + 1) / (q.length - 1f);
            float[] a = q[i], b = q[i + 1], d = Forge.sub(b, a), v;
            Forge.norm(d);
            u = u == null ? Forge.cross(d, new float[]{0, 0.4f, 1}) : Forge.cross(Forge.cross(d, u), d);
            Forge.norm(u);
            v = Forge.cross(d, u);
            float ra = thick * (1 - t) * (1 + 0.1f * (i % 2)), rb = thick * (1 - t1) * (1 + 0.1f * ((i + 1) % 2));
            int ca = mixed(skin.mid(), Forge.BONE, smooth(t * 1.5f)), cb = mixed(skin.mid(), Forge.BONE, smooth(t1 * 1.5f));
            for (int k = 0; k < n; k++) {
                float w0 = k * TAU / n, w1 = (k + 1) * TAU / n;
                o.face(ring(a, u, v, w0, ra), ring(a, u, v, w1, ra), ring(b, u, v, w1, rb), ring(b, u, v, w0, rb), ca, ca, cb, cb, t > 0.85f ? 0.3f : 0, 0, Forge.HIDE, null);
            }
        }
        o.spot(q[q.length - 1], 0.06f, skin.edge(), 0.5f);
    }

    private static float[] ring(float[] c, float[] u, float[] v, float w, float r) {
        float a = cos(w) * r, b = sin(w) * r;
        return new float[]{c[0] + u[0] * a + v[0] * b, c[1] + u[1] * a + v[1] * b, c[2] + u[2] * a + v[2] * b};
    }

    private void spike(Forge.Out o, float[] a, float[] b, float r) {
        float[][] c = {{a[0], a[1], a[2] + r * 1.8f}, {a[0] + r * 0.8f, a[1], a[2]}, {a[0], a[1], a[2] - r * 1.8f}, {a[0] - r * 0.8f, a[1], a[2]}};
        for (int k = 0; k < 4; k++) o.face(c[k], c[(k + 1) % 4], b, b, skin.mid(), skin.dark(), Forge.BONE, Forge.BONE, 0.05f, 0, Forge.HIDE, null);
    }

    /** Гранчаста скалка між двома точками. */
    private void crystal(Forge.Out o, float[] a, float[] b, float r, float lit) {
        float[] d = Forge.sub(b, a);
        float len = (float) Math.sqrt(d[0] * d[0] + d[1] * d[1] + d[2] * d[2]);
        if (len < 0.01f) return;
        float[] u = Forge.cross(d, Math.abs(d[0]) < len * 0.7f ? new float[]{1, 0, 0} : new float[]{0, 0, 1}), v;
        Forge.norm(u);
        v = Forge.cross(d, u);
        Forge.norm(v);
        float[] m = mix(a, b, 0.22f);
        for (int k = 0; k < 5; k++) {
            float[] p = ring(m, u, v, k * TAU / 5, r), q = ring(m, u, v, (k + 1) * TAU / 5, r);
            int tone = k % 2 == 0 ? skin.mid() : skin.lite();
            o.face(p, q, b, b, tone, tone, skin.edge(), skin.edge(), lit, 0, Forge.CRYSTAL, null);
            o.face(q, p, a, a, tone, tone, skin.dark(), skin.dark(), lit, 0, Forge.CRYSTAL, null);
        }
        o.beam(m, b, r * 0.6f, skin.edge(), 0.5f);
    }

    // ---- Дрібна математика ----

    /** Крива Катмулла - Рома через усі точки, для будь-якої кількості чисел у точці. */
    static float[][] spline(float[][] c, int per) {
        int n = c.length, m = (n - 1) * per + 1, dim = c[0].length;
        float[][] out = new float[m][dim];
        for (int i = 0; i < m; i++) {
            int k = Math.min(n - 2, i / per);
            float t = (i - k * per) / (float) per, t2 = t * t, t3 = t2 * t;
            float[] a = c[Math.max(0, k - 1)], b = c[k], d = c[k + 1], e = c[Math.min(n - 1, k + 2)];
            for (int j = 0; j < dim; j++) out[i][j] = 0.5f * (2 * b[j] + (d[j] - a[j]) * t + (2 * a[j] - 5 * b[j] + 4 * d[j] - e[j]) * t2 + (3 * b[j] - a[j] - 3 * d[j] + e[j]) * t3);
        }
        return out;
    }

    static int mixed(int a, int b, float k) {
        k = clamp(k);
        int r = Math.round((a >> 16 & 255) + ((b >> 16 & 255) - (a >> 16 & 255)) * k), g = Math.round((a >> 8 & 255) + ((b >> 8 & 255) - (a >> 8 & 255)) * k), c = Math.round((a & 255) + ((b & 255) - (a & 255)) * k);
        return r << 16 | g << 8 | c;
    }

    private static int tint(int c, float k) {
        return Math.min(255, Math.round((c >> 16 & 255) * k)) << 16 | Math.min(255, Math.round((c >> 8 & 255) * k)) << 8 | Math.min(255, Math.round((c & 255) * k));
    }

    private static float sin(float a) {
        return (float) Math.sin(a);
    }

    private static float cos(float a) {
        return (float) Math.cos(a);
    }

    static float mix(float a, float b, float k) {
        return a + (b - a) * k;
    }

    static float[] mix(float[] a, float[] b, float k) {
        return new float[]{mix(a[0], b[0], k), mix(a[1], b[1], k), mix(a[2], b[2], k)};
    }

    private static float clamp(float v) {
        return clamp(v, 0, 1);
    }

    private static float clamp(float v, float a, float b) {
        return Math.max(a, Math.min(b, v));
    }

    static float smooth(float v) {
        v = clamp(v);
        return v * v * (3 - 2 * v);
    }

    static float wrap(float v) {
        return v - (float) Math.floor(v);
    }
}
