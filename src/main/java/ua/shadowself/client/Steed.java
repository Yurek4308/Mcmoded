package ua.shadowself.client;

import java.util.Arrays;

/**
 * Скакун: ванільний кінь із рідкої тіні. Коробки мають ті самі розміри, що й у звичайного коня, але тулуб гнеться,
 * а ноги нижче колін, грива й хвіст - уже гладка рідина. Чиста математика без жодної залежності від гри.
 * Осі: x - ліворуч, y - угору, z - туди, куди він біжить; початок між копитами, розміри в блоках, 16 пікселів на блок.
 */
final class Steed extends Brush {
    private static final float LEAN = PI / 6;
    static final int PELVIS = 0, CHEST = 1, NECK = 2, CREST = 3, HEAD = 4, BONES = 5;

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
        /** Сила останнього приземлення й скільки тіків минуло: стільки летять його бризки. */
        float burst, since = 40;
        /** Навальний ривок. */
        float rush;
        /** Куди дивиться голова, у радіанах: убік і вниз. */
        float yaw, nod;
        /** Як далеко від ока: здалеку крапель і граней менше. */
        float far = 4;
        /** Покоління тіні: 0 - вороний, 1 - хижак, 2 - уламки криги. */
        int stage;
        boolean near = true;
    }

    /** Чверті циклу для кожної ноги: ліва й права передні, ліва й права задні. */
    private static final float[] WALK = {0.25f, 0.75f, 0, 0.5f}, TROT = {0.5f, 1, 0, 0.5f}, RUN = {0.44f, 0.6f, 0, 0.13f};
    /** Плече й стегно; довжини до коліна й від нього. */
    private static final float TOP = 11 * P, FORE = 9.9f * P, AFT = -8 * P, WIDE = 3 * P, UPPER = 5.1f * P, LOWER = 4.94f * P, ANKLE = P;
    /** Висота, до якої прив'язана поза вершника, і теперішній верх сідла. */
    static final float SEAT = 1.4f;
    private static final float SADDLE = 21.5f * P;

    final Pose s;
    /** Кістки, по 12 чисел: тулуб - зі спокою в теперішнє, шия й голова - зі своїх осей. */
    final float[][] bones = new float[BONES][];
    /** Чи стоїть копито на землі. */
    final boolean[] down = new boolean[4];
    final float[][] hooves = new float[4][];
    private final float[] curls = new float[4], planted = new float[4];
    private final float[][] thighs = new float[4][], shins = new float[4][];
    private final float[][][] legs = new float[4][][];
    private final float walk, run, slow, beat, idle;

    Steed(Pose s) {
        super(Hide.FUR[s.stage], Hide.LIGHT[s.stage], Hide.STEEL[s.stage], SteedSkin.SLAB);
        this.s = s;
        time = s.time;
        far = s.far;
        near = s.near;
        pace = s.speed;
        walk = clamp(s.speed / 0.09f) * (1 - s.air);
        run = gallop(s.speed) * (1 - s.air);
        slow = clamp((s.speed - 0.08f) / 0.1f);
        beat = s.phase * TAU;
        idle = (1 - walk) * (1 - s.air) * (1 - s.rear);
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

    /** Подих, крок, стрибок: наскільки тулуб нахилений, піднятий і вигнутий. */
    private float pitch, bob, arch;

    private void trunk() {
        float breath = sin(s.time * 0.075f), still = (1 - walk) * (1 - s.air);
        // На чвалі круп і плечі гойдаються по черзі: зад підбирається, коли передні ноги відриваються
        pitch = run * 0.13f * sin(beat + 0.9f) + walk * (1 - run) * 0.012f * sin(beat * 2 + 1) + s.rear * 0.84f + s.air * clamp(s.rise, -1, 1) * 0.36f - s.crouch * 0.05f + s.brake * 0.16f - s.land * 0.05f;
        bob = walk * (1 - run) * mix(0.01f, 0.03f, slow) * sin(beat * 2 - 0.4f) + run * (0.07f * sin(beat - 0.7f) + 0.005f) - s.crouch * 0.16f - s.land * 0.19f + still * 0.006f * breath - s.brake * 0.07f;
        arch = run * 0.2f * sin(beat - 0.35f) + s.crouch * 0.14f + s.land * 0.12f - s.air * 0.1f * s.rise + s.brake * 0.14f;
        float cy = P * 15, cz = mix(-0.02f, AFT, Math.min(1, s.rear + s.brake * 0.7f));
        float[] mid = {0, cy + bob - s.rear * 0.03f, cz}, frame = joint(0, cy, cz, mid, pitch, 0);
        // Перед і зад тулуба згинаються назустріч: хребет працює
        float sway = walk * (1 - run) * 0.035f * sin(beat + 0.5f);
        bones[CHEST] = joint(0, 1, 0.1f, at(frame, 0, 1 + arch * 0.1f, 0.1f), pitch - arch * 0.5f, sway * 0.5f);
        bones[PELVIS] = joint(0, 1, -0.04f, at(frame, 0, 1 + arch * 0.1f, -0.04f), pitch + arch * 0.6f, -sway);

        float nod = walk * (1 - run) * mix(0.075f, 0.03f, slow) * sin(beat * 2 + 0.6f) + run * 0.12f * sin(beat + 2.4f), look = still * (0.05f * sin(s.time * 0.023f) + 0.03f * sin(s.time * 0.061f + 1));
        float reach = -0.27f * run - 0.05f * slow * walk + nod + look - s.nod * 0.35f - s.crouch * 0.12f + s.land * 0.16f + s.brake * 0.34f + s.air * (0.12f * Math.max(0, s.rise) - 0.12f * Math.max(0, -s.rise)) - 0.22f * s.rush;
        float wag = s.yaw + still * 0.12f * sin(s.time * 0.017f), base = pitch * (0.55f - 0.2f * s.rear);
        // Коли фиркає, голова коротко труситься
        float shake = still * (float) Math.pow(Math.max(0, sin(s.time * 0.011f)), 40) * 0.2f * sin(s.time * 1.6f);
        float[] root = at(bones[CHEST], 0, 20 * P, 12 * P);
        bones[NECK] = joint(0, 0, 0, root, base + reach - LEAN, wag * 0.28f + sway * 0.4f);
        bones[CREST] = joint(0, 0, 0, root, base + reach * 1.3f - LEAN, wag * 0.6f + shake * 0.5f);
        float tuck = base * 0.6f + 0.2f * run + reach * 0.45f - s.nod * 0.55f - 0.1f * s.rear - 0.1f * s.crouch + 0.2f * s.brake + 0.06f * still * sin(s.time * 0.031f + 2) + nod * 0.7f - 0.22f * s.rush;
        bones[HEAD] = joint(0, 6 * P, -1.5f * P, at(bones[CREST], 0, 6 * P, -1.5f * P), tuck - LEAN, wag + shake);
    }

    /** Тулуб на відстані z від середини: перед іде за плечима, зад за крупом, а рідкими боками біжать хвилі. */
    private float[] spine(float z) {
        float[] m = blend(bones[PELVIS], bones[CHEST], smooth((z + 0.42f) / 0.9f));
        float wave = sin(z * 8 + s.time * 0.21f + s.phase * 5) * (0.008f + 0.022f * run + 0.05f * s.land) + 0.09f * s.land + 0.05f * s.crouch, x = 1 + wave, y = 1 - wave * 0.9f, mid = P * 16;
        for (int i = 0; i < 12; i += 4) {
            m[i] *= x;
            m[i + 3] += m[i + 1] * mid * (1 - y);
            m[i + 1] *= y;
        }
        return m;
    }

    /** Шия на висоті y пікселів від своєї основи. */
    private float[] neck(float y) {
        return y >= 6 ? bones[HEAD] : blend(bones[NECK], bones[CREST], smooth((y + 5) / 11));
    }

    // ---- Ноги ----

    /** Де копито на землі чи над нею в цю частку циклу: {угору, уперед, підгин, частка опори або -1}. */
    private float[] foot(int i, float phase) {
        boolean front = i < 2;
        float stride = stride(s.speed), shift = mix(mix(WALK[i], TROT[i], slow), RUN[i], run), duty = Math.min(1 / stride, mix(mix(0.62f, 0.46f, slow), 0.26f, run));
        float reach = stride * duty * 0.5f * walk, lift = mix(mix(0.1f, 0.2f, slow), front ? 0.34f : 0.3f, run) * walk, u = wrap(phase + shift);
        if (u < duty) { // опора: копито стоїть, тіло проходить над ним
            float t = u / duty;
            return new float[]{0, reach * (1 - 2 * t), smooth((t - 0.7f) / 0.3f) * 0.55f * walk, t};
        }
        // Перенос: зігнулась, винеслась уперед, розпрямилась перед землею
        float t = (u - duty) / (1 - duty), e = mix(t, t * t * (3 - 2 * t), 0.75f);
        float curl = 0.55f * (1 - smooth(t * 2.5f)) + (front ? 1.25f : 0.95f) * smooth(t * 3) * (1 - smooth((t - 0.45f) / 0.45f)) - 0.18f * smooth((t - 0.75f) / 0.25f) * walk;
        return new float[]{lift * (float) Math.pow(sin((float) Math.pow(t, 0.9) * PI), 0.9), reach * (2 * e - 1) + (front ? 0.06f : 0.02f) * run * sin(t * PI), curl * walk, -1};
    }

    private void leg(int i) {
        boolean front = i < 2;
        float side = i % 2 == 0 ? 1 : -1, z0 = front ? FORE : AFT;
        float[] foot = foot(i, s.phase);
        float y = foot[0], z = z0 + foot[1], curl = foot[2];
        down[i] = foot[3] >= 0 && walk > 0.2f;
        if (idle > 0) {
            if (front) { // час від часу риє землю копитом
                float dig = (float) Math.pow(Math.max(0, sin(s.time * 0.0093f + i * 1.9f)), 26) * idle, p = s.time * 0.32f;
                y += dig * 0.13f * Math.max(0, sin(p));
                z += dig * (0.08f + 0.13f * cos(p));
                curl += dig * 0.9f * Math.max(0, sin(p));
            } else { // задня відпочиває на носку
                float rest = idle * smooth(sin(s.time * 0.011f + i * PI) * 4 - 2.6f);
                z += rest * 0.06f;
                y += rest * 0.03f;
                curl += rest * 0.8f;
            }
        }
        z += (front ? 0.2f : 0.26f) * s.brake - (front ? 0.02f : -0.05f) * s.crouch;
        if (s.air > 0) { // на зльоті передні підібгані, задні ще штовхають; униз передні тягнуться до землі
            float r = clamp(s.rise, -1, 1), up = Math.max(0, r), dn = Math.max(0, -r), soft = 0.025f * sin(s.time * 0.45f + i * 1.9f);
            float fy = front ? 0.34f + 0.08f * up - 0.28f * dn + soft + side * 0.045f : 0.16f - 0.1f * up + 0.16f * dn + soft - side * 0.045f, fz = front ? FORE + 0.2f + 0.1f * up + 0.1f * dn : AFT - 0.3f - 0.2f * up + 0.4f * dn;
            float[] p = at(bones[front ? CHEST : PELVIS], 0, fy, fz);
            y = mix(y, p[1], s.air);
            z = mix(z, p[2], s.air);
            curl = mix(curl, front ? 1.4f - 1.2f * dn : 0.95f - 0.4f * dn, s.air);
        }
        if (s.rear > 0) { // дибки: передні б'ють повітря, задні широко стоять
            float paw = s.time * 0.5f + i * PI;
            if (front) {
                float[] p = at(bones[CHEST], 0, 0.36f + 0.12f * sin(paw), FORE + 0.26f + 0.12f * cos(paw));
                y = mix(y, p[1], s.rear);
                z = mix(z, p[2], s.rear);
                curl = mix(curl, 1.1f + 0.45f * cos(paw + 0.6f), s.rear);
            } else z = mix(z, AFT + 0.02f - side * 0.09f, s.rear);
        }
        float x0 = side * WIDE, x = side * WIDE * (1 - 0.2f * run) * (front ? 1 : 1 + 0.2f * s.rear) - s.lean * 0.12f * (1 - s.air);
        float[] top = at(spine(z0), x0, TOP, z0), a = {top[1], top[2]}, c = {y + ANKLE * cos(curl), z - ANKLE * sin(curl)};
        // Коліно дивиться вперед, скаковий суглоб - назад
        float[] knee = bend(a, c, UPPER, LOWER, front ? 1 : -1);
        float[] k = {(top[0] + x) / 2, knee[0], knee[1]}, end = {x, c[0], c[1]};
        thighs[i] = rod(top, k, top, UPPER, 0);
        shins[i] = rod(k, end, k, LOWER, UPPER);
        float[][] line = new float[11][];
        for (int j = 0; j < line.length; j++) line[j] = j < 5 ? mix(top, k, j / 5f) : mix(k, end, (j - 5) / 5f);
        legs[i] = frames(line);
        hooves[i] = new float[]{x, y, z};
        curls[i] = curl;
        planted[i] = clamp(1 - y / 0.09f) * (1 - s.air) * (front ? 1 - s.rear : 1);
        if (s.air > 0.4f || front && s.rear > 0.4f || y > 0.02f) down[i] = false;
    }

    /** Де сідло в цю мить: {наскільки вище звичного, наскільки вперед, нахил у радіанах}. */
    float[] saddle() {
        float[] p = at(spine(-0.02f), 0, SADDLE, -0.02f);
        return new float[]{p[1] - SEAT, p[2] + 0.02f, pitch - arch * 0.2f};
    }

    /** Те, що потрібно вершникові, аби сидіти разом із рухом. */
    Gait.Seat seat(float duck) {
        return new Gait.Seat(beat, walk * slow * (1 - run), run, s.air, clamp(s.rise, -1, 1), s.land, s.rear, s.brake, s.lean, duck, s.time);
    }

    // ---- Коробки ----

    // ---- Тіло ----

    /** Увесь скакун; грива й хвіст приходять уже зі своєю інерцією. */
    void draw(Cast boxes, Ink ink, Drops drops, float[][][] mane, float[][][] tail) {
        c = boxes;
        this.ink = ink;
        this.drops = drops;
        body();
        head();
        for (int i = 0; i < 4; i++) limb(i);
        hair(mane, tail);
        gear();
        if (s.stage == 1) beast();
        loose();
    }

    private static final float[] CUTS = {-10, -4.6f, 0.8f, 6.4f, 12};

    private void body() {
        int cuts = s.near ? 11 : 4;
        if (s.stage < 2) {
            soft(SteedSkin.BODY, 2, cuts, 0.05f, VEINS, z -> spine(z * P));
            return;
        }
        // Третє покоління: тулуб розійшовся на брили, поміж ними світиться рідина
        soft(SteedSkin.CORE, 2, s.near ? 5 : 2, -0.2f + 0.12f * sin(s.time * 0.12f), VEINS, z -> spine(z * P));
        SteedSkin.Box b = SteedSkin.BODY;
        float burst = 1.6f * s.land + 0.9f * s.rush + 0.35f * run + 0.5f * s.air;
        for (int i = 0; i < 4; i++) for (int j = 0; j < 4; j++) {
            int sx = (j & 1) * 2 - 1, sy = (j & 2) - 1, seed = i * 4 + j;
            float w = s.time * (0.035f + 0.02f * hash(seed, 1, 5)) + seed * 1.7f, out = 0.3f + 0.22f * sin(w) + burst * (0.4f + 0.6f * hash(seed, 2, 5));
            float z0 = CUTS[i], z1 = CUTS[i + 1], zc = (z0 + z1) / 2, back = -(0.4f * run + 0.7f * s.rush) * (0.5f + hash(seed, 3, 5));
            float[] m = spine(zc * P), turn = place(0, 0, 0, 0.02f * sin(w * 1.3f) * (1 + burst), 0.025f * sin(w * 0.9f + 1) * (1 + burst), 0.02f * sin(w + 2) * (1 + burst));
            // Брила ледь повертається довкола власної середини
            float cx = sx * 2.5f * P, cy = (16 + sy * 2.5f) * P, cz = zc * P;
            float[] from = {1, 0, 0, -cx, 0, 1, 0, -cy, 0, 0, 1, -cz}, away = {1, 0, 0, cx + sx * out * P, 0, 1, 0, cy + sy * out * 0.9f * P, 0, 0, 1, cz + (0.25f * sin(w * 0.7f) + back) * P};
            float[] at = mul(m, mul(away, mul(turn, from)));
            float x0 = sx < 0 ? -5 : 0.12f, x1 = sx < 0 ? -0.12f : 5, y0 = sy < 0 ? 11 : 16.12f, y1 = sy < 0 ? 15.88f : 21;
            for (int f = 0; f < 6; f++) side(b, f, x0, y0, z0 + 0.2f, x1, y1, z1 - 0.2f, at, at, 1, 0, VEINS);
        }
    }

    private void head() {
        soft(SteedSkin.NECK, 1, s.near ? 4 : 1, 0, VEINS, y -> neck(Math.min(y, 5.99f)));
        float[] h = bones[HEAD];
        // Горло: коли голова піднята, під нею не світить дірка
        plain(bones[CREST], -1.9f, 5, -4.4f, 1.9f, 7.8f, 1.8f, SteedSkin.COAT + 1);
        box(SteedSkin.HEAD, h, 0, VEINS);
        box(SteedSkin.MUZZLE, h, 0, VEINS);
        for (int side = -1; side <= 1; side += 2) { // вуха: на чвалі притиснуті, на місці слухають
            float flick = (float) Math.pow(Math.max(0, sin(s.time * 0.043f + side * 1.2f)), 18) * 0.5f;
            box(SteedSkin.EAR, mul(h, place(side * 1.6f * P, 10.4f * P, -4.3f * P, -0.75f * run - 0.3f * s.rear - 0.5f * s.rush - flick * 0.6f + 0.05f * idle, -side * (0.1f + flick * 0.6f), side * flick)), 0, VEINS);
        }
        box(SteedSkin.BRIDLE, h, 0.2f, THIN);
        box(SteedSkin.NOSE, h, 0.18f, THIN);
        if (s.stage == 1) box(SteedSkin.MASK, h, 0.42f, THIN);
    }

    private void limb(int i) {
        float[][] line = legs[i];
        boolean front = i < 2;
        // Ванільна нога, зігнута в коліні: верх цілий, нижче коліна її вже роз'їдають краплі
        SteedSkin.Box b = SteedSkin.LEG[i];
        float[] up = thighs[i], low = shins[i];
        float split = -UPPER / P;
        for (int f = 0; f < 6; f++) {
            if (f != SteedSkin.BOTTOM) side(b, f, b.x0, split, b.z0, b.x1, b.y1, b.z1, up, up, 1, 0, VEINS | THIN);
            if (f != SteedSkin.TOP) side(b, f, b.x0, b.y0, b.z0, b.x1, split, b.z1, low, low, 1, 0, VEINS | THIN);
        }
        // Усередині темно: ні в коліні, ні крізь діри не видно трави
        plain(blend(line[4], line[6], 0.5f), -1.9f, -1.7f, -1.9f, 1.9f, 1.7f, 1.9f, SteedSkin.COAT + 1);
        plain(low, -1.4f, split - 1.7f, -1.4f, 1.4f, split + 0.5f, 1.4f, SteedSkin.COAT);
        stream(i, line, low);
        if (walk > 0.3f && s.air < 0.5f) trail(i, front);
    }

    /** Нижче коліна нога стікає: квадратна під шкурою, далі кругла, тонша в путі, а копито - важка крапля, що розпливається по землі. */
    private void stream(int i, float[][] line, float[] shin) {
        int rings = s.near ? 10 : 4, sides = s.near ? 12 : 6, last = -1;
        float thin = (float) Math.sqrt(shin[0] * shin[0] + shin[4] * shin[4] + shin[8] * shin[8]), drag = s.speed * 0.16f * walk, k = planted[i], curl = curls[i];
        int dark = fur[0], mid = fur[2], glow = light[1], deep = light[0];
        for (int j = 0; j <= rings; j++) {
            float u = j / (float) rings, t = 0.42f + 0.56f * u, flow = sin(u * 7 - s.time * (0.13f + 0.16f * walk) + i * 1.7f);
            float r = (mix(1.84f, 1.12f, smooth(u * 1.25f)) + 0.35f * smooth((u - 0.75f) * 4)) * thin * (1 + 0.13f * flow * smooth(u * 3)), square = 1 - smooth((u - 0.12f) / 0.4f);
            float[] m = along(line, t).clone();
            m[11] -= drag * sin(u * PI) * u;
            last = ring(m, 0, r, r, square, sides, last, dark, mid, glow, 0.62f * (float) Math.pow(Math.max(0, flow), 5) * smooth(u * 3), i * 2 + u * 2.2f, 0);
        }
        float[] h = hooves[i], m = joint(0, 0, 0, new float[]{h[0], Math.max(0.003f, h[1]), h[2]}, -curl, 0);
        float[] high = {mix(2.3f, 1.35f, k), mix(1.4f, 0.75f, k), mix(0.5f, 0.28f, k), mix(-0.05f, 0.03f, k)}, wide = {mix(1.45f, 1.7f, k), mix(1.95f, 2.3f, k), mix(1.75f, 2.85f, k), mix(0.9f, 3.05f, k)};
        for (int j = 0; j < 4; j++) {
            float wave = 1 + 0.05f * sin(s.time * 0.1f + i * 2 + j);
            last = ring(m, high[j], wide[j] * wave, wide[j] * 1.12f * wave, 0, sides, last, dark, mid, j == 0 ? glow : deep, j == 0 ? 0.35f + 0.3f * walk : j == 2 ? 0.25f * k : 0, 0, j == 0 ? 1 : 0.4f);
        }
        float[] sole = at(m, 0, (high[3] - 0.25f * (1 - k)) * P, 0);
        int mid0 = ink.point(sole[0], Math.max(0.003f, sole[1]), sole[2], -m[1], -m[5], -m[9], dark, 0);
        for (int q = 0; q < sides; q += 2) ink.quad(last + q, last + (q + 1) % sides, last + (q + 2) % sides, mid0);
    }

    /** Бульбашки, що набрякають у калюжі: половинки кулі з гарячим обідком біля поверхні. scale - блоків калюжі в одному блоці скакуна. */
    void bubbles(Ink to, Pool pool, float scale, float delta) {
        if (!s.near || s.air > 0.5f) return;
        int dark = fur[0], mid = fur[2], glow = light[1], sides = 10, rows = 4;
        for (int k = 0; k < Pool.BUBBLES; k++) {
            float[] b = pool.bubble(k, s.time);
            float r = b[2] / scale, x = b[0] / scale, z = b[1] / scale, y = (0.02f + pool.height(b[0], b[1], delta)) / scale;
            if (r < 0.004f) continue;
            int last = -1;
            for (int i = 0; i < rows; i++) {
                float a = i / (float) rows * PI / 2, c = cos(a), up = sin(a);
                int first = to.points;
                for (int q = 0; q < sides; q++) {
                    float w = q * TAU / sides, nx = cos(w) * c, nz = sin(w) * c;
                    to.point(x + nx * r, y + up * r * 0.7f, z + nz * r, nx, up, nz, mixed(mixed(dark, mid, 0.35f + 0.35f * up), glow, i == 0 ? 0.6f : 0), i == 0 ? 0.4f : 0);
                }
                if (last >= 0) for (int q = 0; q < sides; q++) to.quad(last + q, last + (q + 1) % sides, first + (q + 1) % sides, first + q);
                last = first;
            }
            int top = to.point(x, y + r * 0.7f, z, 0, 1, 0, mixed(dark, mid, 0.7f), 0);
            for (int q = 0; q < sides; q += 2) to.quad(last + q, last + (q + 1) % sides, last + (q + 2) % sides, top);
        }
    }

    /** Краплі, що лишаються в повітрі там, де копито щойно було, і бризки з-під нього. */
    private void trail(int i, boolean front) {
        float pace = s.speed / stride(s.speed);
        int n = many(Math.round(4 + 7 * run));
        for (int k = 0; k < n; k++) {
            float age = 5.5f * wrap(hash(k, 1, i + 40) + s.time * 0.17f), h = hash(k, 2, i + 40);
            float[] f = foot(i, s.phase - age * pace), g = foot(i, s.phase - (age + 0.8f) * pace);
            if (f[3] >= 0) continue; // копито стояло - нічого не губило
            float y = f[0] + (1 + 2.5f * h) * P - 0.006f * age * age, z = (front ? FORE : AFT) + f[1] - s.speed * age * 0.9f - 0.05f;
            drop(hooves[i][0] + (hash(k, 3, i + 40) - 0.5f) * (3 + age * 0.6f) * P, Math.max(0.03f, y), z, 0, (g[0] - f[0]) * 0.8f, (g[1] - f[1]) * 0.6f - s.speed * 0.2f, (0.28f + 0.42f * h * h) * (1 - age / 6.5f) * big(), k % 3 == 0);
        }
        float[] now = foot(i, s.phase);
        if (now[3] < 0 || !s.near) return;
        float age = now[3] * Math.min(1 / stride(s.speed), mix(mix(0.62f, 0.46f, slow), 0.26f, run)) / Math.max(pace, 0.01f);
        if (age > 6) return;
        for (int k = 0; k < 8; k++) { // корона бризок
            float w = k * TAU / 8 + i, push = (0.9f + 0.6f * run) * (0.7f + 0.6f * hash(k, i, 3)), far = (2.6f + age * push) * P, rise = 1.4f + run - 0.64f * age;
            drop(hooves[i][0] + cos(w) * far, Math.max(0.02f, (0.4f + age * (1.4f + run) - age * age * 0.32f) * P), hooves[i][2] + sin(w) * far, -cos(w) * push * P * 1.6f, -rise * P * 1.6f, -sin(w) * push * P * 1.6f, 0.62f - 0.09f * age, k % 3 == 0);
        }
    }

    // ---- Грива й хвіст ----

    static final int MANE = 12, MANE_NODES = 7, TAIL = 5, TAIL_NODES = 10;

    static Strands mane() {
        return new Strands(MANE + 1, MANE_NODES, 0.62f, 0.09f, 0.0075f);
    }

    static Strands tail() {
        return new Strands(TAIL, TAIL_NODES, 0.6f, 0.07f, 0.008f);
    }

    /** Форма гриви у спокої: пасма відходять від шиї назад і під власною вагою хилять донизу. Останнє - чубчик між вухами. */
    float[][][] maneRest() {
        float[][][] r = new float[MANE + 1][MANE_NODES][];
        for (int i = 0; i <= MANE; i++) {
            float t = i / (MANE - 1f), y = mix(-4.6f, 10.6f, t), x = (i % 2 == 0 ? 1 : -1) * 0.45f, reach = 4.6f + 1.8f * sin(t * PI) + 2.6f * hash(i, 2, 8);
            for (int j = 0; j < MANE_NODES; j++) {
                float q = j / (MANE_NODES - 1f), far = q * reach;
                float[] p;
                if (i == MANE) {
                    p = at(bones[HEAD], 0, (11 + 1.6f * sin(q * PI * 0.9f)) * P, (-2.6f + 4.2f * q) * P);
                    p[1] -= 0.02f * q;
                } else {
                    p = at(neck(y), x * (1 + 3.4f * q) * P, (y + 0.12f * far) * P, (-5.6f - far) * P);
                    p[1] -= 0.075f * far * far * P * (1 - 0.6f * run);
                }
                r[i][j] = p;
            }
        }
        return r;
    }

    /** Хвіст: від крупа назад і вниз під ванільним кутом, на чвалі здіймається. */
    float[][][] tailRest() {
        float[][][] r = new float[TAIL][TAIL_NODES][];
        float swish = idle * (0.1f * sin(s.time * 0.05f) + 0.35f * (float) Math.pow(Math.max(0, sin(s.time * 0.019f)), 12) * sin(s.time * 0.33f));
        for (int i = 0; i < TAIL; i++) {
            float side = i - (TAIL - 1) / 2f, x = side * 0.55f * P, y = 18.3f * P, z = -9.4f * P, step = 15f / (TAIL_NODES - 1) * P * (1 - 0.05f * Math.abs(side));
            for (int j = 0; j < TAIL_NODES; j++) {
                float q = j / (TAIL_NODES - 1f), a = LEAN + 0.35f * (1 - q) + 0.66f * run + 0.35f * s.air + 0.25f * slow * walk - 0.25f * q * (1 - run) + 0.35f * s.rear;
                r[i][j] = at(bones[PELVIS], x, y, z);
                x += (side * 0.09f * sin(q * PI) + swish * (0.3f + q)) * step;
                y -= cos(a) * step;
                z -= sin(a) * step;
            }
        }
        return r;
    }

    private void hair(float[][][] mane, float[][][] tail) {
        soft(SteedSkin.MANE, 1, s.near ? 6 : 2, 0, VEINS, y -> neck(y));
        int each = s.near ? 3 : 1;
        for (int i = 0; i <= MANE; i++) {
            for (int e = 0; e < each; e++) { // між сусідніми ланцюжками - ще по пасму, коротшому чи довшому
                int n = i * 3 + e;
                float share = i >= MANE - 1 ? 0 : e / (float) each, cut = 0.62f + 0.38f * hash(n, 1, 33), fat = (i == MANE ? 0.62f : 0.82f) + 0.4f * hash(n, 2, 33);
                strand(mane[i], share == 0 ? null : mane[i + 1], share, e == 0 ? 1 : cut, s.near ? fat : fat * 1.6f, 0, n * 2.4f, s.near ? 6 : 4, 0.5f);
            }
            shed(mane[i], i, 0.5f, i % 3 == 0);
        }
        // Корінь хвоста - ванільна коробка, з неї витікають струмені
        float[][] root = frames(new float[][]{tail[TAIL / 2][0], tail[TAIL / 2][1], tail[TAIL / 2][2], tail[TAIL / 2][3], tail[TAIL / 2][4]});
        soft(SteedSkin.TAIL, 1, s.near ? 3 : 1, 0, VEINS, y -> along(root, -y / 6.7f));
        for (int i = 0; i < TAIL; i++) {
            for (int e = 0; e < each; e++) {
                int n = i * 3 + e;
                strand(tail[i], e == 0 ? null : tail[(i + e) % TAIL], e * 0.34f, e == 0 ? 1 : 0.6f + 0.38f * hash(n, 1, 43), (s.near ? 0.85f : 1.35f) + 0.35f * hash(n, 2, 43), 0.7f, n * 1.9f, s.near ? 6 : 5, 0.55f);
            }
            shed(tail[i], i + 20, 0.6f, i % 2 == 0);
        }
    }

    /** З кінчика зривається крапля: набрякає, відривається й падає або лишається позаду. */
    private void shed(float[][] guide, int seed, float size, boolean shine) {
        if (!s.near && seed % 2 == 0) return;
        float cycle = s.time * (0.035f + 0.05f * run) * (0.8f + 0.5f * hash(seed, 1, 81)) + hash(seed, 2, 81), f = wrap(cycle), swell = clamp(f / 0.4f), age = Math.max(0, f - 0.4f) * (22 - 12 * run);
        float[] a = guide[guide.length - 1], b = guide[guide.length - 2];
        float slow = s.speed * age * 0.75f, y = a[1] - 0.0055f * age * age;
        if (y < 0.02f) return;
        // Поки висить - хвостик тягнеться до пасма, далі - проти руху
        float hold = age > 0 ? 0 : 1, k = (float) Math.sqrt(sq(a[0] - b[0]) + sq(a[1] - b[1]) + sq(a[2] - b[2])) + 1e-5f, neck = 1.6f * P * swell;
        drop(a[0], y, a[2] - slow, hold * (b[0] - a[0]) / k * neck, hold * (b[1] - a[1]) / k * neck + 0.011f * age, hold * (b[2] - a[2]) / k * neck - s.speed * 0.3f * (1 - hold), size * swell * (1 - 0.6f * clamp((f - 0.7f) / 0.3f)) * big(), shine);
    }

    // ---- Сідло, повід, обладунок ----

    private void gear() {
        float grow = s.stage == 2 ? 0.95f : 0.5f;
        soft(SteedSkin.TACK, 2, s.near ? 11 : 4, grow, VEINS | THIN, z -> spine(z * P));
        if (!s.near) return;
        float[] m = spine(3 * P), b = spine(-4 * P);
        int dark = SteedSkin.PLATE, mid = dark + 1, lite = dark + 2, edge = dark + 3;
        // Передня лука з ріжком і задня з валиком
        plain(m, -2, 21 + grow, 2.6f, 2, 22.1f + grow, 3.8f, mid);
        plain(m, -0.8f, 22.1f + grow, 2.4f, 0.8f, 23.1f + grow, 4, lite);
        plain(b, -3.4f, 21 + grow, -5.2f, 3.4f, 22.3f + grow, -4.1f, mid);
        plain(b, -2.4f, 22.3f + grow, -5.3f, 2.4f, 22.9f + grow, -4.3f, lite);
        for (int side = -1; side <= 1; side += 2) { // стремена гойдаються окремо від боків
            float swing = -0.12f * s.speed + 0.1f * run * sin(beat - 0.6f) + 0.35f * s.air * s.rise + 0.2f * s.land;
            float[] q = mul(spine(-0.5f * P), place(side * (5.55f + grow) * P, 14.5f * P, -0.5f * P, swing, side * 0.05f, 0));
            plain(q, -0.25f, -3, -0.4f, 0.25f, 0.8f, 0.4f, dark);
            plain(q, -0.8f, -5.2f, -0.6f, 0.8f, -4.5f, 0.6f, edge);
            plain(q, -0.8f, -4.5f, -0.6f, -0.35f, -2.9f, 0.6f, mid);
            plain(q, 0.35f, -4.5f, -0.6f, 0.8f, -2.9f, 0.6f, mid);
            plain(q, -0.8f, -2.9f, -0.6f, 0.8f, -2.4f, 0.6f, mid);
        }
    }

    /** Повід: від вудил до рук вершника, провисає й тремтить на бігу. */
    void reins(Cast to, boolean ridden) {
        c = to;
        if (!s.near) return;
        for (int side = -1; side <= 1; side += 2) {
            float[] bit = at(bones[HEAD], side * 2.35f * P, 7.4f * P, 4.4f * P), hand = ridden ? at(spine(4 * P), side * 2.2f * P, 27.2f * P, 6.2f * P) : at(spine(3 * P), side * 0.6f * P, 22.8f * P, 3.4f * P);
            float[][] p = new float[12][];
            for (int i = 0; i < p.length; i++) {
                float t = i / (p.length - 1f), sag = 4 * t * (1 - t);
                p[i] = mix(bit, hand, t);
                p[i][0] += side * 0.12f * sag * (0.8f + 0.3f * (1 - t));
                p[i][1] -= sag * (0.07f + 0.04f * walk * sin(beat * 2 + t * 3) - 0.04f * run);
            }
            float[][] f = frames(p);
            for (int i = 0; i + 1 < p.length; i++) {
                float len = (float) Math.sqrt(sq(p[i][0] - p[i + 1][0]) + sq(p[i][1] - p[i + 1][1]) + sq(p[i][2] - p[i + 1][2])) / P;
                plain(blend(f[i], f[i + 1], 0.5f), -0.3f, -len / 2 - 0.1f, -0.3f, 0.3f, len / 2 + 0.1f, 0.3f, SteedSkin.PLATE + 1);
            }
        }
    }

    /** Роги, шипи вздовж хребта й ікла на плечах. */
    private void beast() {
        float[] h = bones[HEAD];
        for (int side = -1; side <= 1; side += 2) {
            float[] a = mul(h, place(side * 2.2f * P, 10.8f * P, -1.6f * P, -0.2f, -side * 0.55f, 0));
            slab(a, -1.05f, -0.4f, -1.05f, 1.05f, 2.7f, 1.05f, 3);
            a = mul(a, place(0, 2.5f * P, 0, 0.6f, side * 0.35f, 0));
            slab(a, -0.8f, 0, -0.8f, 0.8f, 3.4f, 0.8f, 4);
            a = mul(a, place(0, 3.2f * P, 0, -0.75f, side * 0.4f, 0));
            plain(a, -0.55f, 0, -0.55f, 0.55f, 2.8f, 0.55f, SteedSkin.PLATE + 3);
            plain(a, -0.3f, 2.8f, -0.3f, 0.3f, 4, 0.3f, SteedSkin.GLOW + 2);
            for (int k = 0; k < 2; k++) { // ікла на плечах
                float[] q = mul(spine(8.5f * P), place(side * 5.3f * P, (19.2f - 2.6f * k) * P, (9.6f + k * 0.8f) * P, 0.9f + 0.1f * k, -side * 1.05f, 0));
                slab(q, -0.7f, -0.3f, -0.7f, 0.7f, 1.6f, 0.7f, k);
                plain(q, -0.4f, 1.6f, -0.4f, 0.4f, 3, 0.4f, SteedSkin.PLATE + 3);
            }
        }
        for (int k = 0; k < 3; k++) { // гребінь на лобі
            float[] q = mul(h, place(0, 11.2f * P, (0.6f - 1.9f * k) * P, -0.35f, 0, 0));
            slab(q, -0.5f, 0, -0.7f, 0.5f, 1.8f - 0.3f * k, 0.7f, 10 + k);
        }
        for (int k = 0; k < 8; k++) { // хребет здіймається, коли звір лютує
            float z = k < 3 ? 10.6f - 2 * k : 1.6f - 2 * k, tall = 2.1f + 0.9f * hash(k, 3, 1) + 0.5f * run + 0.9f * s.rush + 0.5f * s.rear;
            float[] q = mul(spine(z * P), place(0, 21.2f * P, z * P, -0.5f + 0.25f * s.rush, 0, 0));
            slab(q, -0.7f, 0, -0.7f, 0.7f, tall * 0.65f, 0.7f, 20 + k);
            plain(q, -0.42f, tall * 0.65f, -0.42f, 0.42f, tall, 0.42f, SteedSkin.PLATE + 3);
        }
    }

    /** Ріг, гребінь і скалки криги, що кружляють довкола; у навальному ривку вони сходяться перед грудьми вістрям. */
    void ice(Forge.Out to) {
        if (s.stage != 2) return;
        float[] h = bones[HEAD];
        float lift = (0.3f + 0.2f * sin(s.time * 0.08f) + 0.5f * s.rush) * P;
        crystal(to, at(h, 0, 10.2f * P, 0.2f * P), at(h, 0, 15.2f * P, 3 * P), 1.35f * P, 0.12f);
        crystal(to, at(h, 0, 14 * P + lift, 2.3f * P + lift * 0.6f), at(h, 0, 20.5f * P + lift, 6 * P + lift * 0.6f), 0.85f * P, 0.55f);
        for (int side = -1; side <= 1; side += 2) crystal(to, at(h, side * 1.4f * P, 10.6f * P, -0.8f * P), at(h, side * 3 * P, 14 * P, 0.4f * P), 0.6f * P, 0.2f);
        for (int k = 0; k < 7; k++) { // гребінь ширяє над спиною
            float z = k < 3 ? 10.4f - 2.4f * k : 2.2f - 2.2f * k, tall = 2.9f + 1.6f * hash(k, 3, 2), up = 0.6f + 0.35f * sin(s.time * 0.06f + k * 0.9f) + 0.8f * s.land + 0.5f * run, side = 1.1f * (hash(k, 2, 2) - 0.5f) + 0.35f * sin(s.time * 0.05f + k);
            if (k > 2 && z > -5.5f) continue; // тут сидить вершник
            float[] m = spine(z * P);
            crystal(to, at(m, side * 0.3f * P, (20.6f + up) * P, z * P), at(m, side * P, (21 + up + tall) * P, (z - 1.6f - 1.5f * run) * P), 0.85f * P, 0.18f);
        }
        int n = many(18);
        for (int j = 0; j < n; j++) {
            float turn = j * 2.4f + s.time * (0.016f + 0.012f * hash(j, 7, 6)), far = (11 + 6 * hash(j, 1, 6)) * P, size = (1.1f + 1.5f * hash(j, 2, 6)) * big() * P, wob = s.time * 0.05f + j;
            float x = cos(turn) * far * 0.8f, z = sin(turn) * far * 1.25f + P, y = (4 + 19 * hash(j, 3, 6)) * P + 0.05f * sin(wob);
            if (Math.abs(z - P) < 13 * P && Math.abs(x) < 8 * P) x = Math.signum(x + 0.001f) * (8 + hash(j, 6, 6) * 2) * P; // не крізь боки й не крізь вершника
            z -= run * (0.12f + 0.3f * hash(j, 5, 6));
            int row = j / 6;
            float w = j * TAU / 6 + row * 0.5f + s.time * 0.2f, cone = (1.5f + 3.2f * row) * P;
            x = mix(x, cos(w) * cone, s.rush);
            y = mix(y, P * 17 + sin(w) * cone, s.rush);
            z = mix(z, (27 - 4.2f * row) * P, s.rush);
            // Уламок повільно перекидається, а в ривку всі вістря дивляться вперед
            float[] d = {mix(sin(wob * 0.6f + j) * 0.7f, 0, s.rush), mix(cos(wob * 0.45f + j * 2), 0, s.rush), mix(sin(wob * 0.37f + j * 3) * 0.7f - 0.6f * run, 1, s.rush)};
            norm(d);
            crystal(to, new float[]{x - d[0] * size, y - d[1] * size, z - d[2] * size}, new float[]{x + d[0] * size * 1.5f, y + d[1] * size * 1.5f, z + d[2] * size * 1.5f}, size * 0.42f, j % 4 == 0 ? 0.7f : 0.16f);
        }
    }

    // ---- Краплі, що відриваються ----

    static final int DRIPS = 14;

    /** Крапля номер k під черевом: {x, y, z, скільки тіків падає, розмір, висота черева над нею, наскільки набрякла}. */
    float[] drip(int k) {
        float cycle = s.time * (0.022f + 0.012f * hash(k, 1, 51)) + hash(k, 2, 51), f = wrap(cycle);
        int turn = (int) Math.floor(cycle);
        float x = (hash(k, turn, 52) - 0.5f) * 9 * P, z = (-9 + 20 * hash(k, turn, 53)) * P, size = 0.6f + 0.5f * hash(k, turn, 54), hang = clamp(f / 0.45f), fall = Math.max(0, f - 0.45f) * 40;
        float[] p = at(spine(z), x, 11 * P, z);
        return new float[]{p[0], p[1] - (hang * hang * 1.7f + 0.2f) * size * P - fall * fall * 0.0055f, p[2] - s.speed * fall * 0.8f, fall, size, p[1], hang};
    }

    /** З черева капає, а на швидкості з крупа зриває цілі жмені. */
    private void loose() {
        int n = many(DRIPS);
        for (int k = 0; k < n; k++) {
            float[] d = drip(k);
            float x = d[0], y = d[1], z = d[2], fall = d[3], size = d[4], top = d[5], hang = d[6];
            boolean shine = k % 4 == 0;
            if (y > 0.04f) { // спершу тягнеться з черева, потім зривається
                float tail = fall > 0 ? Math.min(0.14f, 0.012f * fall + 0.03f) : top - y + 0.02f;
                drop(x, y, z, 0, tail, fall > 0 ? -s.speed * 0.2f : 0, size * smooth(hang * 1.6f), shine);
            } else if (s.air < 0.3f && s.rear < 0.3f && s.near) { // розбилась об калюжу
                float late = fall - (float) Math.sqrt(Math.max(0, top) / 0.0055f);
                if (late < 6) for (int j = 0; j < 5; j++) {
                    float w = j * TAU / 5 + k, rise = 0.05f - 0.018f * late;
                    drop(x + cos(w) * late * 0.035f, 0.02f + Math.max(0, late * (0.05f - 0.009f * late)), z + sin(w) * late * 0.035f, -cos(w) * 0.05f, -rise, -sin(w) * 0.05f, size * 0.42f * (1 - late / 6), shine);
                }
            }
        }
        if (s.burst > 0 && s.since >= 0 && s.since < 13) { // приземлився: з-під копит вінцем летять бризки
            int splash = many(Math.round(10 + 16 * s.burst));
            for (int k = 0; k < splash; k++) {
                float w = (k + hash(k, 1, 91)) * TAU / splash, push = (0.035f + 0.05f * hash(k, 2, 91)) * (0.6f + s.burst), rise = (0.06f + 0.07f * hash(k, 3, 91)) * (0.6f + s.burst), age = s.since, y = 0.05f + rise * age - 0.0065f * age * age;
                if (y > 0.02f) drop(cos(w) * (0.3f + push * age), y, sin(w) * (0.55f + push * age) - s.speed * age * 0.8f, -cos(w) * push * 1.6f, (0.013f * age - rise) * 1.6f, -sin(w) * push * 1.6f, (0.45f + 0.55f * hash(k, 4, 91)) * (1 - age / 15) * big(), k % 4 == 0);
            }
        }
        float torn = Math.max(run, clamp(s.speed / 0.5f) * s.air);
        if (torn < 0.05f) return;
        n = many(Math.round(24 * torn + 16 * s.rush));
        for (int k = 0; k < n; k++) {
            float cycle = s.time * 0.13f + hash(k, 1, 61), age = wrap(cycle) * 7.5f;
            int turn = (int) Math.floor(cycle);
            float x = (hash(k, turn, 62) - 0.5f) * 10 * P, y = (12 + 9.5f * hash(k, turn, 63)) * P, z = (-9 + 5 * hash(k, turn, 64)) * P, side = (hash(k, turn, 65) - 0.5f) * 0.05f;
            float[] p = at(spine(z), x, y, z);
            drop(p[0] + side * age, Math.max(0.03f, p[1] + 0.012f * age - 0.0045f * age * age), p[2] - s.speed * age * 0.72f, -side, 0.009f * age - 0.012f, s.speed * (0.08f + 0.2f * hash(k, turn, 66)), (1 - 0.11f * age) * smooth(age * 2) * (0.28f + 0.55f * sq(hash(k, turn, 67))), k % 4 == 0);
        }
    }

    // ---- М'яке світло ----

    /** Ореоли, яких пікселі самі не дають: очі, осереддя брил, копита в мить дотику. */
    void halo(Forge.Out light) {
        int[] glow = this.light;
        float blink = (float) Math.pow(Math.max(0, sin(s.time * 0.037f)), 90), fire = 1 - 0.9f * blink;
        for (int side = -1; side <= 1; side += 2) {
            float[] h = bones[HEAD], eye = at(h, side * 3.15f * P, 9.5f * P, 0.2f * P);
            light.spot(eye, 0.3f, glow[0], (0.55f + 0.3f * run + 0.4f * s.rush) * fire);
            float back = 0.5f * run + 0.4f * s.rush;
            if (back > 0.03f) { // на чвалі погляд лишає слід
                float[] mid = at(h, side * (3.3f + 0.6f * run) * P, 9.9f * P, (0.2f - 5 * back) * P), end = at(h, side * (3.6f + 1.6f * run) * P, (10.3f + 0.5f * sin(s.time * 0.31f)) * P, (0.2f - 13 * back) * P);
                light.beam(eye, mid, 0.05f, glow[1], 0.8f * fire * clamp(back * 3));
                light.beam(mid, end, 0.035f, glow[0], 0.7f * fire * clamp(back * 3));
            }
            float puff = wrap(s.time * (0.02f + 0.03f * run)), breath = puff < 0.45f ? sin(puff / 0.45f * PI) : 0;
            if (s.near && breath > 0.05f) {
                float far = 0.05f + 0.2f * puff / 0.45f;
                light.smoke(at(h, side * 1.5f * P, 8.5f * P, 7.1f * P), at(h, side * (1.5f * P + 0.25f * far), 8.5f * P - 0.25f * far, 7.1f * P + far * (1 - 0.7f * run)), 0.03f, 0.05f + 0.25f * far, fur[3], 0.45f * breath, 0.02f);
            }
        }
        for (int i = 0; i < 4; i++) if (down[i]) light.spot(new float[]{hooves[i][0], hooves[i][1] + 0.03f, hooves[i][2]}, 0.4f, glow[0], 0.4f * walk);
        if (s.stage == 2 && s.near) for (int k = 0; k < 3; k++) light.spot(at(spine((-6 + 7 * k) * P), 0, P * 16, (-6 + 7 * k) * P), 1.1f, glow[0], 0.16f + 0.05f * sin(s.time * 0.1f + k) + 0.25f * s.land + 0.2f * s.rush);
    }

    // ---- Дрібна математика ----

}
