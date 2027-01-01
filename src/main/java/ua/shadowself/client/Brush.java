package ua.shadowself.client;

import java.util.Arrays;

/**
 * Пензель істот із рідкої тіні: піксельні коробки, як у ванільних мобів, і гладка рідина, що з них стікає: струмені, краплі, скалки.
 * Чиста математика без жодної залежності від гри. Матриці - по 12 чисел; розміри коробок у пікселях, 16 на блок.
 */
abstract class Brush {
    static final float PI = (float) Math.PI, TAU = PI * 2, P = 1 / 16f;

    /** Вигляд грані: сама світиться; має світні пікселі; крізь неї видно спід; уже розтанула. */
    static final int BRIGHT = 1, VEINS = 2, THIN = 4, GONE = 8;

    /** Коробки одним списком чотирикутників: 12 координат і 8 координат на аркуші. */
    static final class Cast {
        static final int QUAD = 20;
        float[] v = new float[QUAD * 3000];
        byte[] kind = new byte[3000];
        int count;

        void clear() {
            count = 0;
        }

        int next(int k) {
            if (count == kind.length) {
                v = Arrays.copyOf(v, v.length * 2);
                kind = Arrays.copyOf(kind, count * 2);
            }
            kind[count] = (byte) k;
            return QUAD * count++;
        }
    }

    /** Гладка рідина, яку малюють одним заходом: точка, нормаль, колір, власне світло. */
    static final class Ink {
        float[] pos = new float[3 * 4000], nor = new float[3 * 4000], lit = new float[4000];
        int[] color = new int[4000], quads = new int[4 * 4000];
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

    /** Краплі, що летять: середина голови, куди тягнеться хвостик, півширина, чи світиться. */
    static final class Drops {
        static final int SIZE = 8;
        float[] v = new float[SIZE * 256];
        int count;

        void clear() {
            count = 0;
        }
    }

    /** Кольори: шерсть від темної до світлої, світло, обладунок; див. {@link Hide}. */
    final int[] fur, light, steel;
    /** Спільна сітка кістки, криги чи булату. */
    final Hide.Box slabs;
    float time, far = 4, pace;
    boolean near = true;
    Cast c;
    Ink ink;
    Drops drops;

    Brush(int[] fur, int[] light, int[] steel, Hide.Box slabs) {
        this.fur = fur;
        this.light = light;
        this.steel = steel;
        this.slabs = slabs;
    }

    // ---- Кістки ----

    /** Поворот на pitch у площині ходи (додатний - перед угору) і на yaw довкола вертикалі: точку from переносить у to. */
    static float[] joint(float x0, float y0, float z0, float[] to, float pitch, float yaw) {
        float c = cos(pitch), k = sin(pitch), a = cos(yaw), b = sin(yaw);
        // Спершу нахил, потім поворот
        float[] m = {a, -b * k, b * c, 0, 0, c, k, 0, -b, -a * k, a * c, 0};
        for (int i = 0; i < 3; i++) m[i * 4 + 3] = to[i] - m[i * 4] * x0 - m[i * 4 + 1] * y0 - m[i * 4 + 2] * z0;
        return m;
    }

    static float[] at(float[] m, float x, float y, float z) {
        return new float[]{m[0] * x + m[1] * y + m[2] * z + m[3], m[4] * x + m[5] * y + m[6] * z + m[7], m[8] * x + m[9] * y + m[10] * z + m[11]};
    }

    static float[] mul(float[] a, float[] b) {
        float[] r = new float[12];
        for (int i = 0; i < 3; i++) {
            for (int j = 0; j < 4; j++) r[i * 4 + j] = a[i * 4] * b[j] + a[i * 4 + 1] * b[4 + j] + a[i * 4 + 2] * b[8 + j];
            r[i * 4 + 3] += a[i * 4 + 3];
        }
        return r;
    }

    /** Місце з власними осями: поворот довкола x, тоді z, тоді y. */
    static float[] place(float x, float y, float z, float rx, float rz, float ry) {
        float a = cos(rx), b = sin(rx), c = cos(rz), d = sin(rz), e = cos(ry), f = sin(ry);
        return new float[]{e * c, -e * d * a + f * b, e * d * b + f * a, x, d, c * a, -c * b, y, -f * c, f * d * a + e * b, -f * d * b + e * a, z};
    }

    static float[] blend(float[] a, float[] b, float k) {
        float[] m = new float[12];
        for (int i = 0; i < 12; i++) m[i] = a[i] + (b[i] - a[i]) * k;
        return m;
    }

    /** Осі вздовж лінії: y - назад до початку, x - ліворуч. */
    static float[][] frames(float[][] line) {
        float[][] m = new float[line.length][];
        for (int j = 0; j < line.length; j++) {
            float[] a = line[Math.max(0, j - 1)], b = line[Math.min(line.length - 1, j + 1)], y = {a[0] - b[0], a[1] - b[1], a[2] - b[2]};
            norm(y);
            float k = y[0];
            float[] x = {1 - k * y[0], -k * y[1], -k * y[2]};
            norm(x);
            float[] p = line[j];
            m[j] = new float[]{x[0], y[0], x[1] * y[2] - x[2] * y[1], p[0], x[1], y[1], x[2] * y[0] - x[0] * y[2], p[1], x[2], y[2], x[0] * y[1] - x[1] * y[0], p[2]};
        }
        return m;
    }

    static void norm(float[] v) {
        float l = (float) Math.sqrt(v[0] * v[0] + v[1] * v[1] + v[2] * v[2]) + 1e-9f;
        for (int i = 0; i < 3; i++) v[i] /= l;
    }

    static float[] along(float[][] frames, float t) {
        float f = clamp(t) * (frames.length - 1);
        int i = Math.min(frames.length - 2, (int) f);
        return blend(frames[i], frames[i + 1], f - i);
    }

    /** Суглоб між a і c ({y, z}); задовгу відстань рідка нога дотягує. */
    static float[] bend(float[] a, float[] c, float up, float low, float way) {
        float dy = c[0] - a[0], dz = c[1] - a[1], d = (float) Math.sqrt(dy * dy + dz * dz) + 1e-5f, whole = (up + low) * 0.998f;
        float along = d >= whole ? d * up / (up + low) : (up * up - low * low + d * d) / (2 * d), off = d >= whole ? 0.004f : (float) Math.sqrt(Math.max(0, up * up - along * along));
        float ey = dy / d, ez = dz / d, py = ez, pz = -ey;
        if (pz * way < 0) {
            py = -py;
            pz = -pz;
        }
        return new float[]{a[0] + ey * along + py * off, a[1] + ez * along + pz * off};
    }

    /** Лікоть між плечем і долонею: half - довжина кожної половини руки, pole - куди він випирає. */
    static float[] elbow(float[] a, float[] b, float half, float px, float py, float pz) {
        float[] way = {b[0] - a[0], b[1] - a[1], b[2] - a[2]}, pole = {px, py, pz};
        float d = (float) Math.sqrt(sq(way[0]) + sq(way[1]) + sq(way[2])), off = (float) Math.sqrt(Math.max(0.0006f, sq(half) - sq(d / 2))), dot = (px * way[0] + py * way[1] + pz * way[2]) / (d * d + 1e-6f);
        for (int j = 0; j < 3; j++) pole[j] -= way[j] * dot;
        norm(pole);
        return new float[]{(a[0] + b[0]) / 2 + pole[0] * off, (a[1] + b[1]) / 2 + pole[1] * off, (a[2] + b[2]) / 2 + pole[2] * off};
    }

    /** Осі кістки від a до b: точка на глибині from від свого початку лягає в at; довша кістка тягнеться й тоншає. */
    static float[] rod(float[] a, float[] b, float[] at, float whole, float from) {
        float[] m = frames(new float[][]{a, b})[0];
        float len = (float) Math.sqrt(sq(a[0] - b[0]) + sq(a[1] - b[1]) + sq(a[2] - b[2])), k = Math.max(1, len / whole), thin = (float) Math.sqrt(1 / k);
        for (int r = 0; r < 12; r += 4) {
            m[r] *= thin;
            m[r + 1] *= k;
            m[r + 2] *= thin;
            m[r + 3] = at[r / 4] + m[r + 1] * from;
        }
        return m;
    }

    // ---- Коробки ----

    /** Одна грань шматка коробки b. Кінець уздовж осі axis із меншим числом іде за матрицею lo, з більшим - за hi. */
    void side(Hide.Box b, int face, float x0, float y0, float z0, float x1, float y1, float z1, float[] lo, float[] hi, int axis, float grow, int kind) {
        int q = c.next(kind);
        boolean back = face == Hide.LEFT || face == Hide.BOTTOM || face == Hide.FRONT;
        for (int k = 0; k < 4; k++) {
            int j = back ? 3 - k : k;
            boolean fu = j == 1 || j == 2, fv = j >= 2;
            float x, y, z, tu, tv;
            if (face < Hide.TOP) {
                x = face == Hide.LEFT ? x1 : x0;
                y = fv ? y0 : y1;
                z = fu ? z0 : z1;
                tu = (b.z1 - z) / (b.z1 - b.z0) * b.d;
                tv = (b.y1 - y) / (b.y1 - b.y0) * b.h;
            } else if (face < Hide.FRONT) {
                y = face == Hide.TOP ? y1 : y0;
                x = fu ? x1 : x0;
                z = fv ? z0 : z1;
                tu = (x - b.x0) / (b.x1 - b.x0) * b.w;
                tv = (b.z1 - z) / (b.z1 - b.z0) * b.d;
            } else {
                z = face == Hide.FRONT ? z1 : z0;
                x = fu ? x1 : x0;
                y = fv ? y0 : y1;
                tu = (x - b.x0) / (b.x1 - b.x0) * b.w;
                tv = (b.y1 - y) / (b.y1 - b.y0) * b.h;
            }
            float[] m = (axis == 1 ? y == y0 : axis == 2 ? z == z0 : x == x0) ? lo : hi;
            if (grow != 0) {
                x += x == b.x1 ? grow : x == b.x0 ? -grow : 0;
                y += y == b.y1 ? grow : y == b.y0 ? -grow : 0;
                z += z == b.z1 ? grow : z == b.z0 ? -grow : 0;
            }
            put(q + k * 3, m, x * P, y * P, z * P);
            // Ледь усередину пікселя, щоб сусід на аркуші не просвічував по краю
            c.v[q + 12 + k * 2] = (b.u[face] + tu + (fu ? -0.02f : 0.02f)) / Hide.SIZE;
            c.v[q + 13 + k * 2] = (b.v[face] + tv + (fv ? -0.02f : 0.02f)) / Hide.SIZE;
        }
    }

    void put(int i, float[] m, float x, float y, float z) {
        c.v[i] = m[0] * x + m[1] * y + m[2] * z + m[3];
        c.v[i + 1] = m[4] * x + m[5] * y + m[6] * z + m[7];
        c.v[i + 2] = m[8] * x + m[9] * y + m[10] * z + m[11];
    }

    /** Тверда коробка цілком. */
    void box(Hide.Box b, float[] m, float grow, int kind) {
        for (int f = 0; f < 6; f++) side(b, f, b.x0, b.y0, b.z0, b.x1, b.y1, b.z1, m, m, 1, grow, kind);
    }

    interface Frame {
        float[] at(float local);
    }

    /** М'яка коробка: уздовж осі розрізана на cuts шматків, і кожен розріз має власні осі. */
    void soft(Hide.Box b, int axis, int cuts, float grow, int kind, Frame frame) {
        float a0 = axis == 1 ? b.y0 : b.z0, a1 = axis == 1 ? b.y1 : b.z1;
        float[] lo = frame.at(a0 - grow);
        for (int i = 0; i < cuts; i++) {
            float a = a0 + (a1 - a0) * i / cuts, e = i == cuts - 1 ? a1 : a0 + (a1 - a0) * (i + 1) / cuts;
            float[] hi = frame.at(i == cuts - 1 ? e + grow : e);
            for (int f = 0; f < 6; f++) {
                boolean cap = axis == 1 ? f == Hide.TOP || f == Hide.BOTTOM : f >= Hide.FRONT;
                if (cap && (f == Hide.TOP || f == Hide.FRONT ? i < cuts - 1 : i > 0)) continue;
                if (axis == 1) side(b, f, b.x0, a, b.z0, b.x1, e, b.z1, lo, hi, 1, grow, kind);
                else side(b, f, b.x0, b.y0, a, b.x1, b.y1, e, lo, hi, 2, grow, kind);
            }
            lo = hi;
        }
    }

    /** Коробка одного кольору в осях m, у пікселях. */
    void plain(float[] m, float x0, float y0, float z0, float x1, float y1, float z1, int tone) {
        float u = (tone + 0.5f) / Hide.SIZE, v = 0.5f / Hide.SIZE;
        int kind = tone >= Hide.GLOW && tone < Hide.PLATE ? BRIGHT : 0;
        for (int f = 0; f < 6; f++) {
            int q = c.next(kind);
            for (int k = 0; k < 4; k++) {
                int j = f == Hide.LEFT || f == Hide.BOTTOM || f == Hide.FRONT ? 3 - k : k;
                boolean fu = j == 1 || j == 2, fv = j >= 2;
                float x = f == Hide.LEFT ? x1 : f == Hide.RIGHT ? x0 : fu ? x1 : x0;
                float y = f == Hide.TOP ? y1 : f == Hide.BOTTOM ? y0 : fv ? y0 : y1;
                float z = f == Hide.FRONT ? z1 : f == Hide.BACK ? z0 : (f < Hide.TOP ? fu : fv) ? z0 : z1;
                put(q + k * 3, m, x * P, y * P, z * P);
                c.v[q + 12 + k * 2] = u;
                c.v[q + 13 + k * 2] = v;
            }
        }
    }

    /** Довгі пальці з суглобами: m - долоня, вісь пальців донизу; curl - наскільки зігнуті, tip - колір кігтя. */
    void fingers(float[] m, float s, int n, float len, float wide, float curl, float thick, int tone, int tip) {
        for (int i = 0; i < n; i++) {
            float t = n < 2 ? 0 : i / (n - 1f) * 2 - 1, l = len * (1 - 0.16f * t * t) * (0.92f + 0.16f * hash(i, 3, 41)), twitch = 0.09f * sin(time * 0.11f + i * 2.3f) + 0.35f * (float) Math.pow(Math.max(0, sin(time * 0.047f + i * 1.7f + s)), 18), k = curl + twitch;
            float[] q = mul(m, place(0, 0, t * wide * P, -t * 0.16f, s * k * 0.55f, 0));
            plain(q, -thick, -l * 0.42f, -thick, thick, 0.3f, thick, tone);
            q = mul(q, place(0, -l * 0.4f * P, 0, 0, -s * k * 1.1f, 0));
            plain(q, -thick * 1.15f, -l * 0.05f, -thick * 1.15f, thick * 1.15f, l * 0.05f, thick * 1.15f, tone);
            plain(q, -thick * 0.85f, -l * 0.34f, -thick * 0.85f, thick * 0.85f, 0, thick * 0.85f, tone);
            q = mul(q, place(0, -l * 0.32f * P, 0, 0, -s * k * 1.2f, 0));
            plain(q, -thick * 0.6f, -l * 0.34f, -thick * 0.6f, thick * 0.6f, 0, thick * 0.6f, tip);
        }
    }

    /** Ряд зубів уздовж x: down - ростуть униз; кожен своєї довжини, подекуди щербина. */
    void teeth(float[] m, float x0, float x1, float y, float z, int n, float len, boolean down, int tone, int seed) {
        float step = (x1 - x0) / n;
        for (int i = 0; i < n; i++) {
            float h = hash(i, seed, 13);
            if (h > 0.9f) continue;
            float l = len * (0.55f + 0.75f * h), x = x0 + step * (i + 0.5f), w = step * 0.36f;
            float[] q = mul(m, place(x * P, y * P, z * P, 0.2f * (hash(i, seed, 5) - 0.5f), 0.26f * (hash(i, seed, 7) - 0.5f), 0));
            plain(q, -w, down ? -l * 0.6f : 0, -0.28f, w, down ? 0 : l * 0.6f, 0.28f, tone);
            plain(q, -w * 0.55f, down ? -l : l * 0.55f, -0.2f, w * 0.55f, down ? -l * 0.55f : l, 0.2f, tone);
        }
    }

    /** Брила кістки чи криги: шматок спільного малюнка, для кожного зерна свій. */
    void slab(float[] m, float x0, float y0, float z0, float x1, float y1, float z1, int seed) {
        Hide.Box b = slabs;
        for (int f = 0; f < 6; f++) {
            int q = c.count;
            plainFace(m, x0, y0, z0, x1, y1, z1, f);
            float w = Math.min(8, f < Hide.TOP ? z1 - z0 : x1 - x0), h = Math.min(8, f == Hide.TOP || f == Hide.BOTTOM ? z1 - z0 : y1 - y0);
            float u = b.u[f] + (int) ((8 - w) * Hide.hash(seed, f, 1)), v = b.v[f] + (int) ((8 - h) * Hide.hash(seed, f, 2));
            for (int k = 0; k < 4; k++) {
                int j = f == Hide.LEFT || f == Hide.BOTTOM || f == Hide.FRONT ? 3 - k : k, i = q * Cast.QUAD + 12 + k * 2;
                c.v[i] = (u + (j == 1 || j == 2 ? w - 0.02f : 0.02f)) / Hide.SIZE;
                c.v[i + 1] = (v + (j >= 2 ? h - 0.02f : 0.02f)) / Hide.SIZE;
            }
        }
    }

    void plainFace(float[] m, float x0, float y0, float z0, float x1, float y1, float z1, int f) {
        int q = c.next(0);
        for (int k = 0; k < 4; k++) {
            int j = f == Hide.LEFT || f == Hide.BOTTOM || f == Hide.FRONT ? 3 - k : k;
            boolean fu = j == 1 || j == 2, fv = j >= 2;
            float x = f == Hide.LEFT ? x1 : f == Hide.RIGHT ? x0 : fu ? x1 : x0;
            float y = f == Hide.TOP ? y1 : f == Hide.BOTTOM ? y0 : fv ? y0 : y1;
            float z = f == Hide.FRONT ? z1 : f == Hide.BACK ? z0 : (f < Hide.TOP ? fu : fv) ? z0 : z1;
            put(q + k * 3, m, x * P, y * P, z * P);
        }
    }

    // ---- Рідина ----

    /** Крапля: голова в блоках, хвостик проти руху, півширина в пікселях. */
    void drop(float x, float y, float z, float tx, float ty, float tz, float size, boolean shine) {
        if (size < 0.1f) return;
        if (drops.count * Drops.SIZE + Drops.SIZE > drops.v.length) drops.v = Arrays.copyOf(drops.v, drops.v.length * 2);
        int i = Drops.SIZE * drops.count++;
        float[] v = drops.v;
        v[i] = x;
        v[i + 1] = y;
        v[i + 2] = z;
        v[i + 3] = tx;
        v[i + 4] = ty;
        v[i + 5] = tz;
        v[i + 6] = size * P;
        v[i + 7] = shine ? 1 : 0;
    }

    static float hash(int a, int b, int c) {
        return Hide.hash(a, b, c);
    }

    /** Скільки крапель малювати на цій відстані й наскільки вони тоді більші. */
    int many(int n) {
        return near ? n : far < 32 ? (n + 1) / 2 : n / 4;
    }

    float big() {
        return near ? 1 : far < 32 ? 1.3f : 1.8f;
    }

    /**
     * Кільце навколо осі y матриці m на висоті y пікселів; square - наскільки воно ще квадратне. hot - скільки світла,
     * around - 0: жилка з одного боку, 1: усім обводом. Повертає перший номер, щоб наступне кільце з'єдналося з цим.
     */
    int ring(float[] m, float y, float rx, float rz, float square, int sides, int last, int dark, int mid, int glow, float hot, float turn, float around) {
        int first = ink.points;
        for (int q = 0; q < sides; q++) {
            float w = (q + 0.5f) * TAU / sides, a = cos(w), b = sin(w), box = mix(1, 0.97f / Math.max(Math.abs(a), Math.abs(b)), square), vein = mix((float) Math.pow(Math.max(0, cos(w - turn)), 3), 1, around);
            float nx = m[0] * a + m[2] * b, ny = m[4] * a + m[6] * b, nz = m[8] * a + m[10] * b, l = (float) Math.sqrt(nx * nx + ny * ny + nz * nz) + 1e-9f;
            float[] p = at(m, a * rx * box * P, y * P, b * rz * box * P);
            float power = clamp(hot * vein), up = 0.5f + 0.5f * ny / l;
            ink.point(p[0], Math.max(0.003f, p[1]), p[2], nx / l, ny / l, nz / l, mixed(mixed(dark, mid, 0.35f + 0.5f * up), glow, power), power * 0.8f);
        }
        if (last >= 0) for (int q = 0; q < sides; q++) ink.quad(last + q, last + (q + 1) % sides, first + (q + 1) % sides, first + q);
        return first;
    }

    /**
     * Струмінь між двома ланцюжками: хвилями товщає й тоншає, гострий кінчик світиться.
     * cut - яку частку довжини проходить, belly - наскільки він пузатий посередині.
     */
    void strand(float[][] guide, float[][] other, float share, float cut, float fat, float belly, float seed, int sides, float cool) {
        float[][] g = guide;
        if (other != null) {
            g = new float[guide.length][];
            for (int j = 0; j < g.length; j++) g[j] = mix(guide[j], other[j], share);
        }
        float[][] p = near ? spline(g, 2) : g.clone();
        int n = Math.max(4, Math.round((p.length - 1) * cut) + 1), last = -1, dark = fur[0], mid = fur[3], glow = light[1], tip = light[2];
        p = Arrays.copyOf(p, n);
        for (int j = 0; j < n; j++) { // пасмо в'ється: хвиля біжить від кореня й росте до кінчика
            float t = j / (n - 1f), curl = 0.03f * t * (1 + 0.6f * pace);
            p[j] = new float[]{p[j][0] + curl * sin(time * 0.13f + seed * 2 - t * 3.4f), p[j][1] + curl * 0.8f * cos(time * 0.11f + seed * 3 - t * 3), p[j][2] + curl * 0.6f * sin(time * 0.09f + seed - t * 3.2f)};
        }
        float[][] f = frames(p);
        float least = far * 0.0021f / P;
        for (int j = 0; j < n; j++) {
            float t = j / (n - 1f), r = fat * ((0.35f + 0.65f * (float) Math.pow(1 - t, 1.6f)) * (float) Math.pow(1 - t, 0.55f) * (1 - belly) + belly * (0.62f + 0.62f * sin(t * 2.7f)) * (float) Math.pow(1 - t * t, 0.8f)) * (1 + 0.14f * sin(t * 9 - time * 0.15f + seed)) + 0.03f;
            float hot = smooth((t - cool) / (1 - cool)), pulse = (float) Math.pow(Math.max(0, sin(t * 5 - time * 0.1f + seed * 1.3f)), 8);
            r = Math.max(r, least * (1 - t * t * t * t));
            last = ring(f[j], 0, r, r, 0, sides, last, dark, mid, hot > 0.7f ? mixed(glow, tip, (hot - 0.7f) * 2.4f) : glow, Math.max(hot, 0.5f * pulse), seed + t * 3, hot);
        }
    }

    /** Гранчаста скалка між двома точками. */
    void crystal(Forge.Out o, float[] a, float[] b, float r, float lit) {
        int[] ice = steel, glow = light;
        float[] d = Forge.sub(b, a), u = Forge.cross(d, Math.abs(d[0]) * 1.4f < Math.abs(d[1]) + Math.abs(d[2]) ? new float[]{1, 0, 0} : new float[]{0, 0, 1}), v, m = mix(a, b, 0.28f);
        Forge.norm(u);
        v = Forge.cross(d, u);
        Forge.norm(v);
        for (int k = 0; k < 5; k++) {
            float w = k * TAU / 5, e = (k + 1) * TAU / 5;
            float[] p = {m[0] + (u[0] * cos(w) + v[0] * sin(w)) * r, m[1] + (u[1] * cos(w) + v[1] * sin(w)) * r, m[2] + (u[2] * cos(w) + v[2] * sin(w)) * r}, q = {m[0] + (u[0] * cos(e) + v[0] * sin(e)) * r, m[1] + (u[1] * cos(e) + v[1] * sin(e)) * r, m[2] + (u[2] * cos(e) + v[2] * sin(e)) * r};
            int tone = lit > 0.5f ? glow[1] : ice[k % 2], tip = lit > 0.5f ? glow[2] : ice[3];
            o.face(p, q, b, b, tone, tone, tip, tip, lit, 0, Forge.CRYSTAL, null);
            o.face(q, p, a, a, tone, tone, ice[0], ice[0], lit, 0, Forge.CRYSTAL, null);
        }
        if (lit > 0.5f) o.beam(m, b, r * 1.5f, glow[1], 0.4f);
    }

    /**
     * Крапля номер i, розвернута до ока: чотири кути за матрицею m у просторі камери й початок її малюнка на аркуші крапель;
     * null - уже розтанула. Довга тягнеться хвостиком туди, куди дивиться на екрані її напрям.
     */
    static float[] sprite(Drops d, int i, float[] m) {
        int k = i * Drops.SIZE;
        if (d.v[k + 6] <= 0) return null;
        float[] c = at(m, d.v[k], d.v[k + 1], d.v[k + 2]);
        float scale = (float) Math.sqrt(m[0] * m[0] + m[4] * m[4] + m[8] * m[8]), r = d.v[k + 6] * scale, x = d.v[k + 3], y = d.v[k + 4], z = d.v[k + 5];
        float tx = m[0] * x + m[1] * y + m[2] * z, ty = m[4] * x + m[5] * y + m[6] * z, tz = m[8] * x + m[9] * y + m[10] * z, far = (float) Math.sqrt(c[0] * c[0] + c[1] * c[1] + c[2] * c[2]) + 1e-6f;
        float ex = -c[0] / far, ey = -c[1] / far, ez = -c[2] / far, into = tx * ex + ty * ey + tz * ez;
        tx -= ex * into;
        ty -= ey * into;
        tz -= ez * into;
        float reach = (float) Math.sqrt(tx * tx + ty * ty + tz * tz);
        boolean tear = reach > r * 0.7f;
        float ax, ay, az; // куди дивиться голова
        if (tear) {
            ax = -tx / reach;
            ay = -ty / reach;
            az = -tz / reach;
        } else { // кругла стоїть рівно до світового верху
            ax = m[1] / scale;
            ay = m[5] / scale;
            az = m[9] / scale;
            float w = ax * ex + ay * ey + az * ez;
            ax -= ex * w;
            ay -= ey * w;
            az -= ez * w;
            float l = (float) Math.sqrt(ax * ax + ay * ay + az * az);
            if (l < 0.05f) {
                ax = 0;
                ay = 1;
                l = 1;
            }
            ax /= l;
            ay /= l;
            az /= l;
        }
        float sx = ay * ez - az * ey, sy = az * ex - ax * ez, sz = ax * ey - ay * ex, wide = tear ? r * 1.6f : r, up = tear ? r * 1.05f : r, low = tear ? r * 1.1f + reach : r;
        return new float[]{c[0] - sx * wide + ax * up, c[1] - sy * wide + ay * up, c[2] - sz * wide + az * up, c[0] + sx * wide + ax * up, c[1] + sy * wide + ay * up, c[2] + sz * wide + az * up,
                c[0] + sx * wide - ax * low, c[1] + sy * wide - ay * low, c[2] + sz * wide - az * low, c[0] - sx * wide - ax * low, c[1] - sy * wide - ay * low, c[2] - sz * wide - az * low, (tear ? 0.25f : 0) + (d.v[k + 7] > 0 ? 0.5f : 0)};
    }

    /**
     * Росте з калюжі чи тане в неї: усе, що нижче землі, розпливається по ній, а низ тіла розширюється, мов нагрітий віск.
     * sink - на скільки блоків він занурений, melt - наскільки вже розтанув.
     */
    static void melt(float[] v, int i, float sink, float melt) {
        float y = (v[i + 1] - sink) * (1 - 0.72f * melt), low = clamp(1 - y / 0.55f), flare = 1 + low * low * (0.45f * melt + 0.3f * clamp(sink));
        v[i] *= flare;
        v[i + 1] = Math.max(0.012f, y);
        v[i + 2] *= flare;
    }

    static void melt(Cast c, Ink ink, Drops d, float sink, float melt) {
        if (sink <= 0 && melt <= 0) return;
        for (int q = 0; q < c.count; q++) {
            float top = 0;
            for (int k = 0; k < 4; k++) {
                int i = q * Cast.QUAD + k * 3;
                melt(c.v, i, sink, melt);
                top = Math.max(top, c.v[i + 1]);
            }
            if (top < 0.0125f) c.kind[q] = GONE;
        }
        for (int i = 0; i < ink.points; i++) melt(ink.pos, i * 3, sink, melt);
        int left = 0;
        for (int q = 0; q < ink.count; q++) { // усе, що вже пішло в калюжу, більше не малюється
            float top = 0;
            for (int k = 0; k < 4; k++) top = Math.max(top, ink.pos[ink.quads[q * 4 + k] * 3 + 1]);
            if (top > 0.0125f) System.arraycopy(ink.quads, q * 4, ink.quads, 4 * left++, 4);
        }
        ink.count = left;
        for (int i = 0; i < d.count; i++) {
            if (d.v[i * Drops.SIZE + 1] < sink + 0.02f) d.v[i * Drops.SIZE + 6] = 0;
            melt(d.v, i * Drops.SIZE, sink, melt);
        }
    }

    /** Те саме для скалок і світла: точки тануть, перш ніж стати гранями. */
    record Thaw(Forge.Out to, float sink, float melt) implements Forge.Out {
        private float[] at(float[] p) {
            float[] r = p.clone();
            Brush.melt(r, 0, sink, melt);
            return r;
        }

        @Override
        public void face(float[] a, float[] b, float[] c, float[] d, int ca, int cb, int cc, int cd, float lit, float vein, int material, float[] uv) {
            if (Math.max(Math.max(a[1], b[1]), Math.max(c[1], d[1])) > sink) to.face(at(a), at(b), at(c), at(d), ca, cb, cc, cd, lit, vein, material, uv);
        }

        @Override
        public void beam(float[] a, float[] b, float wide, int color, float power) {
            if (Math.max(a[1], b[1]) > sink) to.beam(at(a), at(b), wide, color, power);
        }

        @Override
        public void spot(float[] a, float wide, int color, float power) {
            if (a[1] > sink) to.spot(at(a), wide, color, power);
        }

        @Override
        public void smoke(float[] a, float[] b, float wa, float wb, int color, float ca, float cb) {
            if (Math.max(a[1], b[1]) > sink) to.smoke(at(a), at(b), wa, wb, color, ca, cb);
        }

        @Override
        public void ink(float[] a, float[] b, float[] c, float[] d, float u0, float u1, float v0, float v1, int color, float ca, float cb) {
            to.ink(at(a), at(b), at(c), at(d), u0, u1, v0, v1, color, ca, cb);
        }
    }

    // ---- Дрібна математика ----

    /** Крива Катмулла - Рома через усі точки. */
    static float[][] spline(float[][] c, int per) {
        int n = c.length, m = (n - 1) * per + 1;
        float[][] out = new float[m][3];
        for (int i = 0; i < m; i++) {
            int k = Math.min(n - 2, i / per);
            float t = (i - k * per) / (float) per, t2 = t * t, t3 = t2 * t;
            float[] a = c[Math.max(0, k - 1)], b = c[k], d = c[k + 1], e = c[Math.min(n - 1, k + 2)];
            for (int j = 0; j < 3; j++) out[i][j] = 0.5f * (2 * b[j] + (d[j] - a[j]) * t + (2 * a[j] - 5 * b[j] + 4 * d[j] - e[j]) * t2 + (3 * b[j] - a[j] - 3 * d[j] + e[j]) * t3);
        }
        return out;
    }

    static int mixed(int a, int b, float k) {
        k = clamp(k);
        int r = Math.round((a >> 16 & 255) + ((b >> 16 & 255) - (a >> 16 & 255)) * k), g = Math.round((a >> 8 & 255) + ((b >> 8 & 255) - (a >> 8 & 255)) * k), c = Math.round((a & 255) + ((b & 255) - (a & 255)) * k);
        return r << 16 | g << 8 | c;
    }

    static float sq(float v) {
        return v * v;
    }

    static float sin(float a) {
        return (float) Math.sin(a);
    }

    static float cos(float a) {
        return (float) Math.cos(a);
    }

    static float mix(float a, float b, float k) {
        return a + (b - a) * k;
    }

    static float[] mix(float[] a, float[] b, float k) {
        return new float[]{mix(a[0], b[0], k), mix(a[1], b[1], k), mix(a[2], b[2], k)};
    }

    static float clamp(float v) {
        return clamp(v, 0, 1);
    }

    static float clamp(float v, float a, float b) {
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
