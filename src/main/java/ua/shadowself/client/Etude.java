package ua.shadowself.client;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;

/**
 * Рівень усередині картини. Приступки - це риси самої картини: там, де світле межує з темним, можна стояти.
 * Чого бракує, те домальовано чорнилом. Чиста математика без гри: пікселі картини, секунди, фізика, пастки й той, хто вміє це пройти.
 */
final class Etude {
    /** Що в цій картині діється. */
    enum Rule {CALM, DRIP, WIND, TIDE, FIRE, ROLL, WATCH, ECHO, FLOAT, SWIM, BLINK, DARK}

    /** Приступка: від x0 до x1 на висоті y; ink - домальована; shade - наскільки зараз тверда (для миготливих). */
    static final class Ledge {
        final float x0, x1, y;
        final boolean ink;
        float shade = 1, bounce;
        int hops;

        Ledge(float x0, float x1, float y, boolean ink) {
            this.x0 = x0;
            this.x1 = x1;
            this.y = y;
            this.ink = ink;
        }

        float mid() {
            return (x0 + x1) / 2;
        }
    }

    /** Барва, яку картина загубила. */
    static final class Hue {
        float x, y, since = -1;
        int color;
        Ledge on;

        boolean got() {
            return since >= 0;
        }
    }

    /** Пляма, що падає чи котиться: v - швидкість, wait - скільки ще збирається на краю рами. */
    static final class Blot {
        float x, y, vx, vy, r, wait, turn;
        boolean dead;
        Ledge on;
    }

    /** Клавіші: ліворуч-праворуч і вгору-вниз від -1 до 1, стрибок. */
    static final class Keys {
        float x, y;
        boolean jump, down;
    }

    static final float STEP = 1 / 60f, LAG = 2.1f;

    final int w, h;
    final Rule rule;
    /** Зріст і півширина того, хто грає. */
    final float tall, half, run, jump, pull;
    final List<Ledge> ledges = new ArrayList<>();
    final Ledge ground;
    final Hue[] hues;
    final Ledge door;
    /** Якій барві належить піксель; -1 - сірий, такий і був. */
    final byte[] owner;
    final List<Blot> blots = new ArrayList<>();
    private final Random random;

    // ---- Той, хто грає ----
    float x, y, vx, vy, lastX, lastY, time, stride, squash, melt, born, face = 1;
    Ledge on, safe;
    float level, lastLevel, wind, eye;
    int falls, got;
    boolean won;
    /** Останній дотик: для звуку й бризок. */
    int landed, jumped, hit, picked = -1;
    private float coyote, wish, through, next = 1.2f, still;
    private boolean held;
    private final ArrayDeque<float[]> past = new ArrayDeque<>();
    float[] echo;

    Etude(int[] rgb, int w, int h, long seed, Rule rule) {
        this.w = w;
        this.h = h;
        this.rule = rule;
        random = new Random(seed);
        tall = 1.47f + 0.077f * (float) Math.sqrt(w * h);
        half = tall * 0.24f;
        boolean light = rule == Rule.FLOAT;
        pull = tall * (light ? 11 : 27);
        float high = tall * (light ? 2.7f : 2.15f);
        jump = (float) Math.sqrt(2 * pull * high);
        run = tall * (light ? 3.6f : 4.5f);
        ground = new Ledge(0, w, h - Math.max(0.7f, tall * 0.16f), false);
        ledges.add(ground);
        draw(rgb);
        connect();
        x = lastX = Math.min(w * 0.12f + half, w * 0.5f);
        y = lastY = ground.y;
        on = safe = ground;
        hops(ground);
        List<Ledge> free = new ArrayList<>(ledges);
        free.remove(ground);
        int n = Math.min(free.size(), ledges.size() >= 10 ? 5 : ledges.size() >= 6 ? 4 : 3);
        hues = new Hue[n];
        owner = new byte[w * h];
        int[] colors = split(rgb, n);
        List<Ledge> taken = new ArrayList<>();
        for (int i = 0; i < n; i++) { // найдальша від уже зайнятих
            Ledge best = null;
            float most = -1;
            for (Ledge l : free) {
                float near = Math.abs(l.mid() - x) + (ground.y - l.y) * 0.8f;
                for (Ledge t : taken) near = Math.min(near, Math.abs(l.mid() - t.mid()) + Math.abs(l.y - t.y) * 1.3f);
                if (near > most) {
                    most = near;
                    best = l;
                }
            }
            free.remove(best);
            taken.add(best);
            Hue d = hues[i] = new Hue();
            d.on = best;
            d.x = best.x0 + (best.x1 - best.x0) * (0.3f + 0.4f * random.nextFloat());
            d.y = best.y - tall * 0.62f;
            d.color = colors[i];
        }
        Ledge top = null;
        for (Ledge l : ledges) if (l != ground && (top == null || l.y + (taken.contains(l) ? tall * 1.2f : 0) < top.y + (taken.contains(top) ? tall * 1.2f : 0))) top = l;
        door = top == null ? ground : top;
        level = lastLevel = h * 1.04f;
    }

    // ---- Приступки з рис картини ----

    static float lum(int c) {
        return (c >> 16 & 255) * 0.3f + (c >> 8 & 255) * 0.59f + (c & 255) * 0.11f;
    }

    private void draw(int[] rgb) {
        int top = (int) Math.ceil(tall * 1.55f), low = (int) Math.floor(ground.y - tall * 1.05f);
        float[] e = new float[w * h];
        for (int yy = 1; yy < h; yy++) for (int xx = 0; xx < w; xx++) {
            int a = rgb[(yy - 1) * w + xx], b = rgb[yy * w + xx];
            e[yy * w + xx] = Math.abs(lum(a) - lum(b)) + 0.25f * (Math.abs((a >> 16 & 255) - (b >> 16 & 255)) + Math.abs((a & 255) - (b & 255)));
        }
        float[] sorted = e.clone();
        Arrays.sort(sorted);
        float need = Math.max(6, sorted[(int) (sorted.length * 0.7f)]);
        List<float[]> found = new ArrayList<>(); // вага, x0, x1, y
        float shortest = tall * 1.25f, longest = Math.min(w * 0.46f, tall * 4.6f);
        for (int yy = top; yy <= low; yy++) {
            int from = -1, hole = 0;
            float sum = 0;
            for (int xx = 0; xx <= w; xx++) {
                boolean good = xx < w && e[yy * w + xx] >= need;
                if (good) {
                    if (from < 0) from = xx;
                    hole = 0;
                    sum += e[yy * w + xx];
                } else if (from >= 0 && (++hole > 1 || xx == w)) {
                    int to = xx - hole + 1;
                    float len = to - from;
                    if (len >= Math.min(shortest, 3)) {
                        float a = from, b = to;
                        if (len > longest) { // задовга риса: лишається шматок, щоразу інший
                            a = from + (len - longest) * random.nextFloat();
                            b = a + longest;
                        } else if (len < shortest) {
                            float mid = (a + b) / 2;
                            a = mid - shortest / 2;
                            b = mid + shortest / 2;
                        }
                        float push = Math.max(0, -a) - Math.max(0, b - w);
                        found.add(new float[]{sum / len * (float) Math.sqrt(Math.min(len, longest) / tall) * (0.8f + 0.4f * random.nextFloat()), a + push, b + push, yy});
                    }
                    from = -1;
                    sum = 0;
                    hole = 0;
                }
            }
        }
        found.sort((a, b) -> Float.compare(b[0], a[0]));
        int many = Math.max(3, Math.min(11, Math.round(w * h / (tall * tall * 8.6f))));
        for (float[] f : found) {
            if (ledges.size() > many) break;
            if (room(f[1], f[2], f[3], 1.5f)) ledges.add(new Ledge(f[1], f[2], f[3], false));
        }
    }

    private boolean room(float x0, float x1, float yy, float up) {
        for (Ledge l : ledges) {
            if (Math.abs(l.y - yy) < tall * up && x0 < l.x1 + tall * 0.3f && x1 > l.x0 - tall * 0.3f && l != ground) return false;
            if (l == ground && l.y - yy < tall * 1.0f) return false;
        }
        return true;
    }

    /** Чи можна з a дострибнути на b; запас лишається на неспритність. */
    boolean can(Ledge a, Ledge b) {
        float up = a.y - b.y, high = jump * jump / (2 * pull);
        if (up > high * 0.84f) return false;
        float t = (jump + (float) Math.sqrt(Math.max(0, jump * jump - 2 * pull * up))) / pull, gap = Math.max(0, Math.max(b.x0 - a.x1, a.x0 - b.x1));
        return gap <= run * t * 0.66f;
    }

    /** Скільки стрибків від цієї приступки до кожної іншої. */
    void hops(Ledge from) {
        for (Ledge l : ledges) l.hops = 99;
        from.hops = 0;
        ArrayDeque<Ledge> q = new ArrayDeque<>(List.of(from));
        while (!q.isEmpty()) {
            Ledge a = q.poll();
            for (Ledge b : ledges) if (b.hops == 99 && can(a, b)) {
                b.hops = a.hops + 1;
                q.add(b);
            }
        }
    }

    /** Домалювати чорнилом те, чого бракує, щоб усюди можна було дістатися. */
    private void connect() {
        float high = jump * jump / (2 * pull) * 0.74f, size = tall * 1.7f;
        for (int turn = 0; turn < 16; turn++) {
            hops(ground);
            Ledge a = null, b = null;
            float best = 1e9f, peak = h;
            for (Ledge i : ledges) {
                if (i.hops < 99) peak = Math.min(peak, i.y);
                if (i.hops < 99) for (Ledge j : ledges) if (j.hops == 99) {
                    float cost = Math.max(0, Math.max(j.x0 - i.x1, i.x0 - j.x1)) + 1.3f * Math.max(0, i.y - j.y);
                    if (cost < best) {
                        best = cost;
                        a = i;
                        b = j;
                    }
                }
            }
            float gx, gy, mx;
            if (a == null) { // усе досяжне; чи досить високо?
                if (peak < h * 0.42f && ledges.size() > 3 || peak < tall * 2.4f) break;
                for (Ledge i : ledges) if (i.hops < 99 && (a == null || i.y < a.y)) a = i;
                gx = a.mid() > w / 2f ? a.mid() - w * 0.36f : a.mid() + w * 0.36f;
                gy = a.y - high;
                mx = gx;
            } else {
                gy = Math.max(b.y, a.y - high);
                gx = b.mid();
                mx = gx;
            }
            float reach = run * (jump / pull) * 0.95f, near = Math.max(a.x0, Math.min(a.x1, mx));
            float at = Math.max(near - reach, Math.min(near + reach, mx));
            at = Math.max(size / 2, Math.min(w - size / 2, at));
            // Просто над іншою приступкою тісно: посунутися вбік
            for (int k = 0; k < 8 && !room(at - size / 2, at + size / 2, gy, 0.9f); k++) at = Math.max(size / 2, Math.min(w - size / 2, near + (k % 2 == 0 ? 1 : -1) * size * (0.5f + 0.3f * k)));
            ledges.add(new Ledge(at - size / 2, at + size / 2, Math.max(tall * 1.4f, gy), true));
        }
        hops(ground);
        ledges.removeIf(l -> l.hops == 99);
    }

    // ---- Барви ----

    /** Ділить пікселі за відтінком: найпомітніші відтінки картини стають тим, що треба зібрати. */
    private int[] split(int[] rgb, int n) {
        int bins = 12;
        float[] sum = new float[bins], r = new float[bins], g = new float[bins], b = new float[bins];
        float[] hue = new float[w * h], sat = new float[w * h];
        for (int i = 0; i < w * h; i++) {
            float cr = (rgb[i] >> 16 & 255) / 255f, cg = (rgb[i] >> 8 & 255) / 255f, cb = (rgb[i] & 255) / 255f, max = Math.max(cr, Math.max(cg, cb)), min = Math.min(cr, Math.min(cg, cb)), d = max - min;
            sat[i] = d;
            float k = d < 1e-4f ? 0 : max == cr ? ((cg - cb) / d + 6) % 6 : max == cg ? (cb - cr) / d + 2 : (cr - cg) / d + 4;
            hue[i] = k / 6;
            int q = (int) (hue[i] * bins) % bins;
            float weight = d * d + 0.0004f;
            sum[q] += weight;
            r[q] += cr * weight;
            g[q] += cg * weight;
            b[q] += cb * weight;
        }
        int[] out = new int[n], pick = new int[n];
        boolean[] used = new boolean[bins];
        for (int k = 0; k < n; k++) {
            int best = -1;
            for (int q = 0; q < bins; q++) if (!used[q] && (best < 0 || sum[q] > sum[best])) best = q;
            used[best] = true;
            pick[k] = best;
            float t = Math.max(1e-6f, sum[best]), cr = r[best] / t, cg = g[best] / t, cb = b[best] / t, max = Math.max(cr, Math.max(cg, cb)), min = Math.min(cr, Math.min(cg, cb));
            if (sum[best] < 0.02f || max - min < 0.06f) { // бідна на колір картина: барва - просто світло
                float f = k / (float) n;
                out[k] = rgbOf(0.72f + 0.25f * f, 0.45f, 1);
            } else { // яскравіша, ніж на полотні, щоб її було видно
                float up = 0.95f / max, mid = max;
                cr = clamp((mid + (cr - mid) * 1.35f) * up);
                cg = clamp((mid + (cg - mid) * 1.35f) * up);
                cb = clamp((mid + (cb - mid) * 1.35f) * up);
                out[k] = Math.round(cr * 255) << 16 | Math.round(cg * 255) << 8 | Math.round(cb * 255);
            }
        }
        for (int i = 0; i < w * h; i++) {
            int q = (int) (hue[i] * bins) % bins, best = 0, far = 99;
            for (int k = 0; k < n; k++) {
                int d = Math.min(Math.floorMod(q - pick[k], bins), Math.floorMod(pick[k] - q, bins));
                if (d < far) {
                    far = d;
                    best = k;
                }
            }
            owner[i] = (byte) (sat[i] < 0.03f ? -1 : best);
        }
        return out;
    }

    private static float clamp(float v) {
        return Math.max(0, Math.min(1, v));
    }

    static int rgbOf(float hue, float s, float v) {
        float k = (hue % 1) * 6, f = k - (int) k, p = v * (1 - s), q = v * (1 - s * f), t = v * (1 - s * (1 - f));
        float[] c = switch ((int) k) {
            case 0 -> new float[]{v, t, p};
            case 1 -> new float[]{q, v, p};
            case 2 -> new float[]{p, v, t};
            case 3 -> new float[]{p, q, v};
            case 4 -> new float[]{t, p, v};
            default -> new float[]{v, p, q};
        };
        return Math.round(c[0] * 255) << 16 | Math.round(c[1] * 255) << 8 | Math.round(c[2] * 255);
    }

    // ---- Рух ----

    boolean open() {
        return got == hues.length;
    }

    float level(float delta) {
        return lastLevel + (level - lastLevel) * delta;
    }

    private void hurt() {
        if (melt > 0 || won) return;
        melt = 0.75f;
        hit++;
        falls++;
        if (rule == Rule.FIRE) level += h * 0.34f;
        past.clear();
        echo = null;
    }

    /** Один крок фізики, 1/60 секунди. */
    void step(Keys k) {
        time += STEP;
        lastX = x;
        lastY = y;
        lastLevel = level;
        born = Math.min(1, born + STEP * 2.2f);
        squash *= 0.86f;
        for (Hue d : hues) if (d.got()) d.since += STEP;
        for (Ledge l : ledges) l.bounce *= 0.88f;
        traps(k);
        if (won) return;
        if (melt > 0) { // розтікся; за мить збереться там, де востаннє стояв твердо
            melt -= STEP;
            vx = vy = 0;
            if (melt <= 0) {
                Ledge s = drowned(safe) ? highest() : safe;
                x = lastX = Math.max(s.x0 + half, Math.min(s.x1 - half, s == safe ? x : s.mid()));
                y = lastY = s.y;
                on = safe = s;
                born = 0;
                melt = 0;
            }
            return;
        }
        if (Math.abs(k.x) > 0.1f) face = Math.signum(k.x);
        if (rule == Rule.SWIM) swim(k);
        else walk(k);
        if (rule == Rule.ECHO) follow();
        for (int i = 0; i < hues.length; i++) {
            Hue d = hues[i];
            if (d.got() || Math.abs(d.x - x) > tall * 0.55f || Math.abs(d.y - (y - tall * 0.5f)) > tall * 0.72f) continue;
            d.since = 0;
            got++;
            picked = i;
            if (rule == Rule.FIRE) level += h * 0.16f;
        }
        if (open() && Math.abs(x - door.mid()) < tall * 0.45f && Math.abs(y - door.y) < tall * (rule == Rule.SWIM ? 1 : 0.4f)) won = true;
        if (y > h + tall) hurt();
    }

    private boolean drowned(Ledge l) {
        return (rule == Rule.TIDE || rule == Rule.FIRE) && l.y > level - tall * 0.2f;
    }

    private Ledge highest() {
        Ledge best = door;
        for (Ledge l : ledges) if (!drowned(l) && l.y > best.y) best = l; // найнижча із сухих
        return best;
    }

    private void walk(Keys k) {
        float want = k.x * run, grip = on != null ? 14 : 8;
        vx += (want - vx) * Math.min(1, grip * STEP);
        if (rule == Rule.WIND) vx += wind * run * 1.5f * STEP * (on != null ? 0.75f : 1.5f);
        vy += pull * STEP * (vy < 0 && !k.jump ? 1.9f : 1); // відпустив раніше - нижчий стрибок
        vy = Math.min(vy, jump * 1.5f);
        wish = k.jump && !held ? 0.12f : wish - STEP;
        held = k.jump;
        coyote = on != null ? 0.09f : coyote - STEP;
        through -= STEP;
        if (wish > 0 && coyote > 0) {
            vy = -jump;
            on = null;
            coyote = wish = 0;
            squash = -0.32f;
            jumped++;
        }
        if (k.down && on != null && on != ground) {
            through = 0.2f;
            on = null;
            y += 0.02f;
        }
        x += vx * STEP;
        if (x < half) {
            x = half;
            vx = Math.max(0, vx);
        }
        if (x > w - half) {
            x = w - half;
            vx = Math.min(0, vx);
        }
        float was = y;
        y += vy * STEP;
        Ledge under = null;
        if (vy >= 0) for (Ledge l : ledges) {
            if (through > 0 && l != ground || l.shade < 0.35f || x < l.x0 - half * 0.8f || x > l.x1 + half * 0.8f) continue;
            if (was <= l.y + 0.01f && y >= l.y && (under == null || l.y < under.y)) under = l;
        }
        if (under != null) {
            if (on == null && vy > jump * 0.3f) {
                squash = Math.min(0.42f, 0.3f * vy / jump);
                under.bounce = Math.min(1, vy / jump);
                landed++;
            }
            y = under.y;
            vy = 0;
            on = under;
            still += STEP;
            if (still > 0.25f && !drowned(under) && under.shade > 0.9f) safe = under;
        } else {
            on = null;
            still = 0;
        }
        stride += Math.abs(vx) * STEP / tall * 4.4f;
    }

    private void swim(Keys k) {
        float ax = k.x, ay = k.y + (k.jump ? -1 : 0) + (k.down ? 1 : 0);
        float len = (float) Math.sqrt(ax * ax + ay * ay);
        if (len > 1) {
            ax /= len;
            ay /= len;
        }
        vx += (ax * run * 0.95f - vx) * Math.min(1, 4.5f * STEP);
        vy += (ay * run * 0.95f + 0.1f * run * (float) Math.sin(time * 1.7f) - vy) * Math.min(1, 4.5f * STEP);
        x = Math.max(half, Math.min(w - half, x + vx * STEP));
        y = Math.max(tall, Math.min(ground.y, y + vy * STEP));
        on = null;
        stride += (0.6f + (float) Math.sqrt(vx * vx + vy * vy) / run * 2.6f) * STEP * 3;
    }

    /** Той, хто йде слідом, робить рівно те саме, тільки пізніше. */
    private void follow() {
        past.add(new float[]{x, y, face, stride, on == null ? 1 : 0});
        echo = null;
        if (past.size() <= LAG / STEP) return;
        echo = past.poll();
        if (Math.abs(echo[0] - x) < tall * 0.3f && Math.abs(echo[1] - y) < tall * 0.55f && Math.abs(vx) + Math.abs(vy) > 0.2f * run) hurt();
    }

    // ---- Що діється в картині ----

    private void traps(Keys k) {
        switch (rule) {
            case WIND -> {
                float c = time % 7.2f;
                float side = (int) (time / 7.2f) % 2 == 0 ? 1 : -1;
                wind = side * smooth((c - 3.4f) / 0.7f) * smooth((6.9f - c) / 0.7f);
            }
            case TIDE -> level = h - h * 0.4f * (0.5f - 0.5f * (float) Math.cos(Math.max(0, time - 2) * 2 * Math.PI / 11)) + tall * 0.25f;
            case FIRE -> level = Math.min(h * 1.04f, level - (won || open() ? 0 : h / 52f * STEP * Math.min(1, time / 3)));
            case WATCH -> {
                float c = time % 6.4f;
                eye = smooth((c - 3.7f) / 0.8f) * smooth((6.35f - c) / 0.3f);
                if (eye > 0.96f && melt <= 0 && born >= 1 && (Math.abs(vx) > run * 0.16f || on == null)) hurt();
            }
            case BLINK -> {
                for (int i = 1; i < ledges.size(); i++) {
                    float c = (time + (i % 2) * 3) % 6; // сусідні якусь мить видно разом: тоді й стрибати
                    ledges.get(i).shade = ledges.get(i) == door && open() ? 1 : Math.max(0.12f, 1 - smooth((c - 4.1f) / 0.7f) * smooth((5.9f - c) / 0.25f));
                    if (ledges.get(i).shade < 0.35f && on == ledges.get(i)) on = null;
                }
            }
            case DRIP -> {
                if ((next -= STEP) <= 0) {
                    next = 0.55f + 0.7f * random.nextFloat();
                    Blot b = new Blot();
                    b.x = Math.max(1, Math.min(w - 1, random.nextInt(5) < 3 ? x + (random.nextFloat() - 0.5f) * tall * 7 : random.nextFloat() * w));
                    b.r = tall * 0.2f;
                    b.wait = 0.95f;
                    blots.add(b);
                }
            }
            case ROLL -> {
                if ((next -= STEP) <= 0) {
                    next = 3.1f + random.nextFloat();
                    Ledge top = door;
                    Blot b = new Blot();
                    b.x = top.mid() + (random.nextFloat() - 0.5f) * (top.x1 - top.x0) * 0.6f;
                    b.r = tall * 0.34f;
                    b.wait = 0.9f;
                    b.vx = (random.nextBoolean() ? 1 : -1) * run * 0.5f;
                    blots.add(b);
                }
            }
            case SWIM -> {
                while (blots.size() < Math.max(1, Math.round(h / tall / 3.2f))) {
                    Blot b = new Blot();
                    int i = blots.size();
                    b.turn = i;
                    b.r = tall * 0.34f;
                    b.x = w * (0.35f + 0.5f * random.nextFloat());
                    b.vx = (i % 2 == 0 ? 1 : -1) * run * (0.3f + 0.12f * i % 3);
                    b.y = h * (i + 0.7f) / (Math.round(h / tall / 3.2f) + 0.4f);
                    b.vy = b.y;
                    blots.add(b);
                }
            }
            default -> {
            }
        }
        if ((rule == Rule.TIDE || rule == Rule.FIRE) && melt <= 0 && born >= 1 && y > level + tall * 0.22f) hurt();
        for (Blot b : blots) {
            if (b.wait > 0) {
                b.wait -= STEP;
                continue;
            }
            if (rule == Rule.SWIM) {
                b.x += b.vx * STEP;
                b.y = Math.max(b.r * 2, Math.min(h - b.r * 2, b.vy + tall * 0.7f * (float) Math.sin(time * 1.1f + b.turn * 2)));
                if (b.x < b.r * 2 && b.vx < 0 || b.x > w - b.r * 2 && b.vx > 0) b.vx = -b.vx;
            } else {
                b.vy += pull * (rule == Rule.DRIP ? 0.45f : 0.8f) * STEP;
                float was = b.y;
                b.y += b.vy * STEP;
                if (rule == Rule.ROLL) {
                    b.x += b.vx * STEP;
                    b.turn += b.vx * STEP / b.r;
                    if (b.x < b.r && b.vx < 0 || b.x > w - b.r && b.vx > 0) {
                        if (b.y > h * 0.8f) b.dead = true;
                        else b.vx = -b.vx;
                    }
                }
                for (Ledge l : ledges) if (b.x > l.x0 && b.x < l.x1 && was + b.r <= l.y + 0.05f && b.y + b.r >= l.y) {
                    if (rule == Rule.DRIP) {
                        b.dead = true;
                        l.bounce = Math.max(l.bounce, 0.4f);
                    } else {
                        b.y = l.y - b.r;
                        b.vy = 0;
                        b.on = l;
                    }
                }
                if (b.y > h + b.r * 2) b.dead = true;
            }
            if (melt <= 0 && born >= 1 && Math.abs(b.x - x) < b.r + half * 0.7f && b.y + b.r * 0.8f > y - tall && b.y - b.r * 0.8f < y) hurt();
        }
        blots.removeIf(b -> b.dead);
    }

    static float smooth(float t) {
        t = Math.max(0, Math.min(1, t));
        return t * t * (3 - 2 * t);
    }

    // ---- Той, хто вміє пройти: для перевірки ----

    private Ledge aim;
    private float press, stuck, best = 1e9f;

    /** Куди тиснути просто зараз, щоб колись зібрати все й вийти. */
    Keys solve() {
        Keys k = new Keys();
        Ledge goal = door;
        float gx = door.mid(), gy = door.y;
        if (!open()) {
            float near = 1e9f;
            hops(on == null ? safe : on);
            for (Hue d : hues) if (!d.got()) {
                float far = d.on.hops * tall * 3 + Math.abs(d.x - x) * 0.3f;
                if (far < near) {
                    near = far;
                    goal = d.on;
                    gx = d.x;
                    gy = d.y + tall * 0.5f;
                }
            }
        }
        if (rule == Rule.SWIM) {
            for (Blot b : blots) { // оминає плями
                float dx = x - b.x, dy = y - tall / 2 - b.y, far = (float) Math.sqrt(dx * dx + dy * dy);
                if (far < tall * 1.7f) {
                    k.y += Math.signum(dy == 0 ? 1 : dy) * 1.4f * (1 - far / (tall * 1.7f));
                    k.x += Math.signum(dx == 0 ? 1 : dx) * 0.7f * (1 - far / (tall * 1.7f));
                }
            }
            k.x += Math.max(-1, Math.min(1, (gx - x) / tall));
            k.y += Math.max(-1, Math.min(1, (gy - y) / tall));
            return k;
        }
        if (rule == Rule.WATCH && on != null) { // завмирає завчасно
            float c = time % 6.4f;
            if (c > 2.9f && c < 6.38f) return k;
        }
        if (on != null) {
            aim = null;
            if (on != goal) {
                hops(goal);
                // Шлях рахується назад, тож потрібні ті, звідки можна дійти: перебираємо сусідів
                int[] far = back(goal);
                int least = 999;
                for (Ledge l : ledges) if (l != on && can(on, l) && far[ledges.indexOf(l)] < least && !(drowned(l) && !drowned(on))) {
                    least = far[ledges.indexOf(l)];
                    aim = l;
                }
            }
        }
        Ledge to = aim == null ? goal : aim;
        float tx = to == goal && on == goal ? gx : Math.max(to.x0 + half, Math.min(to.x1 - half, to == goal ? gx : x));
        if (on == null) {
            k.x = Math.max(-1, Math.min(1, (tx - x) * 3 / tall));
            k.jump = vy < 0 && press > 0;
            press -= STEP;
            return k;
        }
        if (on == to) {
            k.x = Math.abs(tx - x) < tall * 0.12f ? 0 : Math.signum(tx - x);
            return k;
        }
        float start = Math.max(on.x0 + half * 0.6f, Math.min(on.x1 - half * 0.6f, tx));
        boolean below = to.y > on.y + 0.1f;
        if (rule == Rule.BLINK && (to.shade < 0.95f || (time + (ledges.indexOf(to) % 2) * 3) % 6 > 2.9f && !below)) { // чекає на краєчку, доки проступить
            if (on == ground || on.shade > 0.98f) {
                k.x = Math.abs(start - x) > tall * 0.16f ? Math.signum(start - x) : 0;
                return k;
            }
        }
        if (below && x > to.x0 && x < to.x1 && on != ground) {
            k.down = true;
            return k;
        }
        if (Math.abs(start - x) > tall * 0.16f) {
            k.x = Math.signum(start - x);
            return k;
        }
        for (Blot b : blots) if (rule == Rule.ROLL && b.wait <= 0 && Math.abs(b.y - y) < tall && Math.abs(b.x - x) < tall * 0.9f) { // перестрибує
            k.jump = true;
            press = 0.5f;
            return k;
        }
        k.x = Math.signum(tx - x);
        k.jump = !held;
        press = 0.6f;
        return k;
    }

    private int[] back(Ledge goal) {
        int n = ledges.size();
        int[] far = new int[n];
        Arrays.fill(far, 99);
        far[ledges.indexOf(goal)] = 0;
        for (int t = 0; t < n; t++) for (int i = 0; i < n; i++) for (int j = 0; j < n; j++) if (far[j] < 99 && far[j] + 1 < far[i] && can(ledges.get(i), ledges.get(j))) far[i] = far[j] + 1;
        return far;
    }
}
