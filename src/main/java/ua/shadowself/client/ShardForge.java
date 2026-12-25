package ua.shadowself.client;

/**
 * Уламки: зброя, яку тінь тримає вже сама. Кожен кристал живе окремо: пливе, обертається, міняється місцем,
 * у замаху відстає від руки й летить слідом роєм, а тоді знову складається в лезо.
 */
final class ShardForge extends Forge {
    ShardForge(Out out, Skin k, State s) {
        super(out, k, s);
    }

    private static float wild(int seed) {
        float v = sin(seed * 12.9898f) * 43758.547f;
        return (v - (float) Math.floor(v)) * 2 - 1;
    }

    // ---- Політ ----

    /**
     * Де зараз уламок, чий дім у точці home. along - від 0 біля руки до 1 на вістрі, loose - наскільки вільно літає,
     * lag - на скільки тіків відстає в замаху.
     */
    private float[] flight(int seed, float[] home, float along, float loose, float lag) {
        float t = time, w1 = wild(seed), w2 = wild(seed + 71), w3 = wild(seed + 143);
        // Спокій: повільне ширяння й погойдування
        float da = loose * (0.019f * sin(t * 0.055f + seed) + 0.016f * sin(t * 0.023f + seed * 1.3f)), db = loose * 0.02f * sin(t * 0.071f + seed * 2.1f), dc = loose * 0.028f * sin(t * 0.053f + seed * 3.3f);
        float roll = loose * 26 * sin(t * 0.049f + seed * 1.7f), yaw = loose * 8 * sin(t * 0.039f + seed), pitch = loose * 13 * sin(t * 0.037f + seed * 2.3f);
        // Хвиля: раз на кілька секунд лезо розсипається від руків'я до вістря, перевертається і збирається знову
        float wave = ((t - along * 26) % 86 + 86) % 86 / 38;
        if (wave < 1) {
            float k = sin(wave * PI), e = ease(wave);
            dc += 0.1f * k * (w1 > 0 ? 1 : -1) * (0.6f + 0.4f * loose);
            db += 0.085f * k * w2;
            da += 0.06f * k * (0.3f + along);
            roll += 360 * e * (w3 > 0 ? 1 : -1);
        }
        // Удар: розлітаються вздовж леза
        float far = s.spread() * loose;
        da += far * (0.05f + 0.16f * along);
        db += far * 0.05f * w2;
        dc += far * 0.05f * w3;
        roll += far * 70 * w1;
        // Збирання: злітаються звідусіль, далекі пізніше
        float g = ease(s.grow() * 1.7f - along * 0.7f), away = (1 - g) * (1 - g);
        da += away * (0.35f * w1 - 0.2f);
        db += away * 0.55f * w2;
        dc += away * 0.55f * w3;
        roll += (1 - g) * 420 * w1;
        yaw += (1 - g) * 160 * w3;
        float[] m = Rig.mul(Rig.move(home[0] + da, home[1] + db, dc), Rig.rotX(roll), Rig.rotY(pitch), Rig.rotZ(yaw), Rig.scale(Math.max(0.02f, g)), Rig.move(-home[0], -home[1], 0));
        float[] past = s.drift() == null || lag <= 0 ? null : s.drift().back(lag);
        return past == null ? m : Rig.mul(past, m);
    }

    /** Відставання точки на осі: чим далі від руки, тим більше; нитка й уламки на ній відстають однаково. */
    private float far(float[] at) {
        float a = Math.abs(at[0] - hold);
        return a < 0.12f ? 0 : (a - 0.12f) * 0.5f;
    }

    /** Де рука тримає зброю. */
    private float hold = -0.3f;

    /** Великий уламок: огранений кристал зі скошеними краями й світлом усередині. */
    private void shard(float[][] outline, float thick, int seed, float along, float loose) {
        int n = outline.length;
        float ca = 0, cb = 0;
        for (float[] o : outline) {
            ca += o[0] / n;
            cb += o[1] / n;
        }
        float[] home = {ca, cb};
        moved(flight(seed, home, along, loose, far(home) + loose * (0.1f + 1.05f * along)), () -> {
            float[][] in = new float[n][];
            float tilt = 0.18f * wild(seed + 5);
            for (int i = 0; i < n; i++) in[i] = new float[]{home[0] + (outline[i][0] - home[0]) * 0.62f, home[1] + (outline[i][1] - home[1]) * 0.55f};
            for (int z = -1; z <= 1; z += 2) for (int i = 0; i < n; i++) {
                int j = (i + 1) % n, c = blend(skin.dark(), skin.lite(), ((i * 5 + seed * 3) % 7) / 6f), d = blend(skin.dark(), skin.lite(), ((i * 3 + seed) % 5) / 9f);
                float h0 = z * thick * (1 + tilt * (in[i][1] - home[1]) * 14), h1 = z * thick * (1 + tilt * (in[j][1] - home[1]) * 14);
                out.face(q(outline[i], 0), q(outline[j], 0), q(in[j], h1), q(in[i], h0), skin.edge(), skin.edge(), c, c, 0.12f, 0.2f, CRYSTAL, null);
                out.face(q(in[i], h0), q(in[j], h1), q(home, z * thick * 1.04f), q(home, z * thick * 1.04f), d, blend(d, skin.lite(), 0.3f), blend(d, skin.mid(), 0.5f), blend(d, skin.mid(), 0.5f), 0.03f, 0.22f, CRYSTAL, null);
            }
            for (int i = 0; i < n; i++) {
                float[] a = q(outline[i], 0), b = q(outline[(i + 1) % n], 0);
                line(a, b, 0.0026f, skin.core(), 1);
                out.beam(a, b, 0.032f, skin.glow(), 0.42f);
            }
            out.spot(q(home, 0), thick * 6, skin.glow(), 0.16f + 0.1f * sin(time * 0.1f + seed));
        });
    }

    /**
     * Рій: дрібні кристали нескінченно течуть уздовж шляху, обвиваючи його гвинтом. У замаху кожен відстає по-своєму,
     * тому за лезом тягнеться справжній хвіст.
     */
    private void swarm(float[][] path, float radius, int count, float size) {
        if (!s.rich()) count = count / 2;
        for (int i = 0; i < count; i++) {
            float r0 = wild(i * 7 + 1), r1 = wild(i * 11 + 3), r2 = wild(i * 13 + 5), speed = 0.0045f + 0.004f * Math.abs(r0);
            float u = (i * 0.618034f + time * speed) % 1, fade = Math.min(1, Math.min(u, 1 - u) * 9), w = time * (0.05f + 0.05f * Math.abs(r1)) * (r2 > 0 ? 1 : -1) + i * 2.4f;
            float[] c = spline(path, u), e = spline(path, Math.min(1, u + 0.02f));
            float da = e[0] - c[0], db = e[1] - c[1], l = (float) Math.sqrt(da * da + db * db) + 1e-6f, na = -db / l, nb = da / l;
            float breathe = 1.2f + 0.45f * sin(time * 0.05f + i), r = radius * (0.65f + 0.55f * Math.abs(r2)) * breathe * (1 + 1.1f * s.spread()) * (0.55f + 0.45f * sin(PI * Math.min(1, u * 1.3f + 0.15f)));
            float g = ease(s.grow() * 1.6f - u * 0.6f);
            r += (1 - g) * 0.5f;
            float x = cos(w) * r, y = sin(w) * r;
            float[] at = {c[0] + na * x, c[1] + nb * x, y}, dir = {da / l + 0.7f * sin(time * 0.06f + i * 1.9f), db / l + 0.7f * cos(time * 0.052f + i * 2.7f), 0.8f * sin(time * 0.047f + i)};
            float k = size * (0.7f + 0.85f * Math.abs(r1)) * fade * Math.max(0.05f, g), lag = 0.4f + 3.4f * Math.abs(wild(i * 17 + 9));
            float[] past = s.drift() == null ? null : s.drift().back(lag);
            int seed = i;
            float[] a = {c[0] - da / l * 0.05f + na * cos(w - 0.5f) * r, c[1] - db / l * 0.05f + nb * cos(w - 0.5f) * r, sin(w - 0.5f) * r};
            Runnable body = () -> {
                crystal(at, dir, k * 1.7f, k * 0.62f, seed, time * 0.07f + seed, seed % 4 == 0 ? 0.7f : 0.16f);
                out.spot(at, k * 4.2f, skin.glow(), 0.5f * fade);
                if (seed % 3 == 0) out.beam(a, at, k * 0.8f, skin.edge(), 0.55f * fade); // іскра за найшвидшими
            };
            if (past == null) body.run();
            else moved(past, body);
        }
    }

    /** Нитка світла, що тримає рій: тремтить, як блискавка, і нею біжать імпульси. */
    private void thread(float[][] path, float wide) {
        int n = 14;
        float[] last = null;
        for (int i = 0; i <= n; i++) {
            float t = i / (float) n, jump = (int) (time * 0.5f) * 1.7f + i * 2.3f, amp = 0.0065f * (1 + 2 * s.spread()) * sin(t * PI);
            float[] c = spline(path, Math.min(0.9999f, t * Math.max(0.05f, Math.min(1, s.grow() * 1.3f)))), v = {c[0], c[1] + amp * sin(jump * 3.1f), amp * cos(jump * 2.3f)};
            float[] past = s.drift() == null ? null : s.drift().back(far(c));
            if (past != null) v = Rig.at(past, v[0], v[1], v[2]);
            if (last != null) {
                float run = Math.max(0, sin(time * 0.16f - t * 6));
                line(last, v, 0.0032f + 0.002f * run, skin.core(), 1);
                out.beam(last, v, wide * 0.75f, skin.glow(), 0.35f + 0.45f * run);
                out.beam(last, v, wide * 0.22f, skin.edge(), 0.55f);
            }
            last = v;
        }
    }

    /** Мандрівні уламки: кружляють далеко, лишаючи хвости. */
    private void wander(float a, float b, float far, int count) {
        if (!s.rich()) return;
        for (int i = 0; i < count; i++) {
            float w = time * 0.034f * (i % 2 == 0 ? 1 : -1.25f) + i * TAU / count, tilt = i * 1.1f;
            float[] last = null;
            for (int k = 6; k >= 0; k--) {
                float t = w - k * 0.09f * (i % 2 == 0 ? 1 : -1), x = cos(t) * far, y = sin(t) * far;
                float[] v = {a + 0.3f * sin(t * 0.5f + i), b + x * cos(tilt) - y * 0.35f * sin(tilt), y * cos(tilt * 0.6f) + x * 0.3f};
                if (last != null) out.beam(last, v, 0.026f * (1 - k / 7f), skin.glow(), 0.7f * (1 - k / 7f) * s.grow());
                last = v;
            }
            crystal(last, new float[]{sin(w), cos(w * 1.3f), sin(w * 0.7f)}, 0.04f, 0.0155f, i, time * 0.1f, 0.35f);
            out.spot(last, 0.085f, skin.edge(), 0.8f * s.grow());
        }
    }

    // ---- Руків'я ----

    /** Держак із довгих уламків: вони по черзі прокручуються довкола нитки. */
    private void staff(float from, float to, float r, int parts, int hold0, int hold1) {
        float len = (to - from) / parts;
        for (int i = 0; i < parts; i++) {
            float a = from + len * i, mid = a + len / 2, along = i / (float) parts * 0.6f;
            boolean grip = i >= hold0 && i <= hold1;
            int seed = 200 + i;
            float turn = grip ? 0 : 360 * ease(((time * 0.011f + i * 0.19f) % 1) * 3 - 1), bob = grip ? 0 : 0.006f * sin(time * 0.06f + i * 1.9f);
            moved(Rig.mul(flight(seed, new float[]{mid, 0}, along, grip ? 0.12f : 0.4f, grip ? 0 : far(new float[]{mid, 0})), Rig.move(0, bob, 0), Rig.rotX(turn)), () -> {
                int n = 5;
                float[][] c = {{a + 0.006f, 0, 0}, {a + len * 0.16f, 0, 0}, {a + len * 0.5f, 0, 0}, {a + len * 0.86f, 0, 0}, {a + len - 0.006f, 0, 0}};
                tube(c, new float[]{r * 0.35f, r * 1.12f, r * 0.92f, r * 1.16f, r * 0.35f}, 6, new int[]{skin.edge(), skin.mid(), blend(skin.dark(), skin.mid(), 0.5f), skin.lite(), skin.edge()}, 0.06f, 0.6f, CRYSTAL);
                for (int k = 0; k < n; k++) { // світні грані
                    float w = k * TAU / n;
                    out.beam(new float[]{a + len * 0.16f, cos(w) * r * 1.1f, sin(w) * r * 1.1f}, new float[]{a + len * 0.86f, cos(w) * r * 1.1f, sin(w) * r * 1.1f}, 0.013f, skin.edge(), 0.5f);
                }
            });
        }
        thread(new float[][]{{from, 0}, {(from * 2 + to) / 3, 0}, {(from + to * 2) / 3, 0}, {to, 0}}, 0.075f);
    }

    // ---- Зброя ----

    private void blade(float from, float to, int count, float wide, float thick, int seed) {
        float step = (to - from) / count;
        for (int i = 0; i < count; i++) {
            float a = from + step * i, t = i / (float) count, w = wide * (1 - 0.32f * t), jag = 0.018f * (i % 2 == 0 ? 1 : -1);
            float[][] o = i == count - 1
                    ? new float[][]{{a + 0.02f, -w * 0.95f}, {a + 0.055f, 0}, {a + 0.02f, w * 0.95f}, {a + step * 0.45f, w * 0.72f}, {a + step + 0.035f, 0}, {a + step * 0.45f, -w * 0.72f}}
                    : new float[][]{{a + 0.01f + jag * 0.5f, -w}, {a + 0.028f, -w * 0.15f}, {a + 0.01f - jag * 0.5f, w * 0.92f}, {a + step * 0.55f, w * (1.04f + jag * 4)}, {a + step - 0.012f + jag, w * 0.8f}, {a + step + 0.012f, w * 0.1f}, {a + step - 0.014f - jag, -w * 0.86f}, {a + step * 0.45f, -w * (1.02f - jag * 4)}};
            shard(o, thick * (1 - 0.35f * t), seed + i * 5, t, 0.45f + 0.7f * t);
            // Дрібні сколи вздовж країв кожного уламка
            for (int k = -1; k <= 1; k += 2) {
                float b = w * 1.22f * k, m = a + step * (0.3f + 0.35f * (k > 0 ? 1 : 0.3f));
                shard(new float[][]{{m - step * 0.2f, b * 0.96f}, {m, b * 1.18f}, {m + step * 0.32f, b}, {m + step * 0.02f, b * 0.86f}}, thick * 0.45f, seed + i * 5 + 40 + k, t, 1.25f + 0.4f * t);
            }
        }
    }

    @Override
    void sword() {
        float[][] path = {{-0.2f, 0}, {0.1f, 0}, {0.45f, 0}, {0.88f, 0}};
        blade(-0.17f, 0.87f, 5, 0.07f, 0.024f, 2);
        for (int k = -1; k <= 1; k += 2) {
            shard(new float[][]{{-0.2f, 0.045f * k}, {-0.165f, 0.12f * k}, {-0.195f, 0.225f * k}, {-0.232f, 0.12f * k}}, 0.022f, 31 + k, 0.1f, 0.7f);
            shard(new float[][]{{-0.245f, 0.05f * k}, {-0.23f, 0.1f * k}, {-0.29f, 0.165f * k}, {-0.27f, 0.09f * k}}, 0.016f, 35 + k, 0.05f, 0.9f);
        }
        shard(new float[][]{{-0.15f, 0}, {-0.2f, 0.036f}, {-0.25f, 0}, {-0.2f, -0.036f}}, 0.036f, 3, 0, 0.25f);
        staff(-0.53f, -0.25f, 0.0215f, 3, 0, 2);
        shard(new float[][]{{-0.545f, 0}, {-0.575f, 0.03f}, {-0.635f, 0}, {-0.575f, -0.03f}}, 0.026f, 9, 0, 0.6f);
        thread(path, 0.12f);
        swarm(path, 0.1f, 40, 0.0215f);
        wander(0.28f, 0, 0.2f, 5);
    }

    @Override
    void dagger() {
        root = -0.14f;
        float[][] path = {{-0.14f, 0}, {0.05f, 0}, {0.3f, 0}, {0.54f, 0}};
        blade(-0.12f, 0.53f, 3, 0.06f, 0.021f, 4);
        for (int k = -1; k <= 1; k += 2) shard(new float[][]{{-0.145f, 0.035f * k}, {-0.115f, 0.085f * k}, {-0.135f, 0.15f * k}, {-0.172f, 0.082f * k}}, 0.018f, 41 + k, 0.1f, 0.8f);
        shard(new float[][]{{-0.11f, 0}, {-0.15f, 0.028f}, {-0.19f, 0}, {-0.15f, -0.028f}}, 0.028f, 6, 0, 0.25f);
        staff(-0.4f, -0.18f, 0.0205f, 3, 0, 2);
        shard(new float[][]{{-0.41f, 0}, {-0.44f, 0.026f}, {-0.49f, 0}, {-0.44f, -0.026f}}, 0.022f, 12, 0, 0.6f);
        thread(path, 0.1f);
        swarm(path, 0.085f, 28, 0.0185f);
        wander(0.15f, 0, 0.16f, 4);
    }

    @Override
    void spear() {
        root = 0.2f;
        staff(-0.76f, 0.24f, 0.0175f, 7, 2, 4);
        float[][] path = {{0.1f, 0}, {0.35f, 0}, {0.6f, 0}, {0.88f, 0}};
        shard(new float[][]{{0.33f, 0}, {0.42f, 0.074f}, {0.52f, 0.062f}, {0.6f, 0.012f}, {0.52f, -0.062f}, {0.42f, -0.074f}}, 0.03f, 1, 0.4f, 0.5f);
        shard(new float[][]{{0.585f, 0.03f}, {0.62f, 0.048f}, {0.88f, 0}, {0.62f, -0.048f}, {0.585f, -0.03f}, {0.61f, 0}}, 0.024f, 7, 0.9f, 0.85f);
        for (int k = -1; k <= 1; k += 2) {
            shard(new float[][]{{0.31f, 0.04f * k}, {0.35f, 0.115f * k}, {0.53f, 0.13f * k}, {0.39f, 0.07f * k}}, 0.02f, 18 + k, 0.5f, 1.1f);
            shard(new float[][]{{0.2f, 0.03f * k}, {0.22f, 0.085f * k}, {0.34f, 0.105f * k}, {0.27f, 0.045f * k}}, 0.016f, 24 + k, 0.3f, 1);
            shard(new float[][]{{0.58f, 0.075f * k}, {0.62f, 0.1f * k}, {0.74f, 0.075f * k}, {0.64f, 0.062f * k}}, 0.012f, 28 + k, 0.8f, 1.3f);
        }
        shard(new float[][]{{0.31f, 0}, {0.265f, 0.034f}, {0.21f, 0}, {0.265f, -0.034f}}, 0.034f, 3, 0.1f, 0.3f);
        thread(new float[][]{{0.2f, 0}, {0.4f, 0}, {0.62f, 0}, {0.84f, 0}}, 0.11f);
        swarm(path, 0.105f, 34, 0.02f);
        wander(0.45f, 0, 0.19f, 5);
    }

    @Override
    void javelin() {
        root = 0.2f;
        staff(-0.7f, 0.3f, 0.0135f, 8, 2, 4);
        shard(new float[][]{{0.37f, 0}, {0.45f, 0.044f}, {0.56f, 0.03f}, {0.6f, 0}, {0.56f, -0.03f}, {0.45f, -0.044f}}, 0.023f, 2, 0.5f, 0.5f);
        shard(new float[][]{{0.59f, 0.012f}, {0.63f, 0.026f}, {0.85f, 0}, {0.63f, -0.026f}, {0.59f, -0.012f}}, 0.017f, 5, 0.9f, 0.9f);
        for (int k = -1; k <= 1; k += 2) {
            shard(new float[][]{{0.4f, 0.03f * k}, {0.34f, 0.072f * k}, {0.22f, 0.086f * k}, {0.33f, 0.036f * k}}, 0.014f, 16 + k, 0.4f, 1.1f);
            shard(new float[][]{{-0.52f, 0.02f * k}, {-0.56f, 0.06f * k}, {-0.72f, 0.075f * k}, {-0.62f, 0.022f * k}}, 0.011f, 56 + k, 0.1f, 0.9f);
        }
        float[][] path = {{-0.55f, 0}, {-0.1f, 0}, {0.35f, 0}, {0.86f, 0}};
        thread(new float[][]{{0.28f, 0}, {0.45f, 0}, {0.65f, 0}, {0.83f, 0}}, 0.085f);
        swarm(path, 0.07f, 34, 0.016f);
        wander(0.35f, 0, 0.14f, 4);
    }

    @Override
    void scythe() {
        root = 0.3f;
        staff(-0.78f, 0.36f, 0.0185f, 8, 2, 5);
        int n = 15;
        float[][] back = new float[n][], front = new float[n][], path = new float[7][];
        for (int i = 0; i < n; i++) {
            float t = i / (n - 1f), w = 0.115f * (float) Math.pow(1 - Math.pow(t, 2.4), 0.8) * Math.min(1, 0.55f + t * 3);
            float[] v = sickle(t);
            back[i] = new float[]{v[0] + v[2] * w * 0.42f, v[1] + v[3] * w * 0.42f};
            front[i] = new float[]{v[0] - v[2] * w * 0.72f, v[1] - v[3] * w * 0.72f};
        }
        for (int i = 0; i < 7; i++) {
            float[] v = sickle(i / 6f);
            path[i] = new float[]{v[0], v[1]};
        }
        int[] cut = {0, 2, 4, 6, 8, 10, 12, 14};
        for (int k = 0; k < 7; k++) {
            int i = cut[k], j = cut[k + 1], m = (i + j) / 2;
            float gap = 0.13f, along = k / 6f;
            float[][] o = k == 6 ? new float[][]{mix(back[i], back[j], gap), back[m], back[j], front[m], mix(front[i], front[j], gap)}
                    : new float[][]{mix(back[i], back[j], gap), back[m], mix(back[j], back[i], gap * 0.4f), mix(front[j], front[i], gap), front[m], mix(front[i], front[j], gap * 0.4f)};
            shard(o, 0.027f - k * 0.0025f, 20 + k * 3, along, 0.45f + 0.75f * along);
            float[] v = sickle((m + 0.5f) / (n - 1f)); // колючий осколок на спинці
            float e = 0.045f * (1 - 0.5f * along);
            shard(new float[][]{{back[m][0] + v[2] * 0.012f + v[3] * e, back[m][1] + v[3] * 0.012f - v[2] * e}, {back[m][0] + v[2] * 0.075f + v[3] * e * 0.8f, back[m][1] + v[3] * 0.075f - v[2] * e * 0.8f}, {back[m][0] + v[2] * 0.035f - v[3] * e, back[m][1] + v[3] * 0.035f + v[2] * e}, {back[m][0] + v[2] * 0.008f - v[3] * e * 0.5f, back[m][1] + v[3] * 0.008f + v[2] * e * 0.5f}}, 0.013f, 60 + k, along, 1.2f);
        }
        float[] h = sickle(0);
        shard(new float[][]{{h[0] + 0.095f, h[1]}, {h[0], h[1] + 0.056f}, {h[0] - 0.09f, h[1]}, {h[0], h[1] - 0.056f}}, 0.042f, 2, 0, 0.25f);
        shard(new float[][]{{h[0] + 0.05f, h[1] + 0.05f}, {h[0] + 0.1f, h[1] + 0.13f}, {h[0] + 0.22f, h[1] + 0.2f}, {h[0] + 0.14f, h[1] + 0.09f}}, 0.02f, 77, 0.1f, 0.8f);
        thread(path, 0.12f);
        swarm(path, 0.115f, 52, 0.0225f);
        wander(0.5f, 0.35f, 0.3f, 6);
    }

    @Override
    void kama() {
        root = 0.05f;
        staff(-0.5f, 0.18f, 0.0205f, 6, 1, 3);
        int n = 13;
        float[][] back = new float[n][], front = new float[n][], path = new float[6][];
        for (int i = 0; i < n; i++) {
            float t = i / (n - 1f), w = 0.105f * (float) Math.pow(1 - Math.pow(t, 2.6), 0.8) * Math.min(1, 0.62f + t * 2.6f);
            float[] v = kama(t);
            back[i] = new float[]{v[0] + v[2] * w * 0.42f, v[1] + v[3] * w * 0.42f};
            front[i] = new float[]{v[0] - v[2] * w * 0.72f, v[1] - v[3] * w * 0.72f};
        }
        for (int i = 0; i < 6; i++) {
            float[] v = kama(i / 5f);
            path[i] = new float[]{v[0], v[1]};
        }
        for (int k = 0; k < 6; k++) {
            int i = k * 2, j = i + 2, m = i + 1;
            float gap = 0.13f, along = k / 5f;
            float[][] o = k == 5 ? new float[][]{mix(back[i], back[j], gap), back[m], back[j], front[m], mix(front[i], front[j], gap)}
                    : new float[][]{mix(back[i], back[j], gap), back[m], mix(back[j], back[i], gap * 0.4f), mix(front[j], front[i], gap), front[m], mix(front[i], front[j], gap * 0.4f)};
            shard(o, 0.028f - k * 0.0028f, 320 + k * 3, along, 0.4f + 0.7f * along);
        }
        shard(new float[][]{{0.285f, 0}, {0.2f, 0.05f}, {0.12f, 0}, {0.2f, -0.05f}}, 0.04f, 340, 0, 0.25f);
        shard(new float[][]{{0.23f, 0.05f}, {0.25f, 0.12f}, {0.13f, 0.2f}, {0.16f, 0.1f}}, 0.02f, 341, 0.1f, 0.8f);
        thread(path, 0.11f);
        swarm(path, 0.1f, 34, 0.02f);
        wander(0.25f, -0.15f, 0.26f, 4);
        out.spot(new float[]{-0.55f, 0, 0}, 0.16f, skin.edge(), 0.7f * s.grow());
    }

    /** Зірка з уламків: довге вістря, довкола якого кружляють решта. */
    @Override
    void weight() {
        hold = 0;
        shard(new float[][]{{0.05f, 0}, {0.17f, 0.06f}, {0.52f, 0}, {0.17f, -0.06f}}, 0.045f, 350, 0.1f, 0.2f);
        for (int k = 0; k < 5; k++) {
            float w = k * TAU / 5 + time * 0.09f;
            moved(Rig.rotX((float) Math.toDegrees(w)), () -> {
                float open = 0.02f * sin(time * 0.11f) + 0.05f * s.spread();
                float[][] o = {{0.2f, 0.07f + open}, {0.13f, 0.14f + open}, {-0.06f, 0.2f + open * 1.5f}, {0.08f, 0.075f + open}};
                shard(o, 0.02f, 360, 0.2f, 0.3f);
            });
        }
        float[][] path = {{0, 0}, {0.2f, 0}, {0.42f, 0}};
        thread(path, 0.1f);
        swarm(path, 0.13f, 16, 0.02f);
    }

    /** Кристали пливуть один за одним і не торкаються. */
    @Override
    void link(int i, float size) {
        float bob = size * 0.22f, w = time * 0.13f + i * 0.9f, big = i % 4 == 0 ? 1.35f : 0.85f + 0.25f * Math.abs(wild(i));
        crystal(new float[]{0, bob * sin(w), bob * cos(w * 0.8f)}, new float[]{1, 0.25f * sin(w * 0.7f), 0.25f * cos(w)}, size * 0.52f * big, size * 0.24f * big, i, time * 0.12f * (i % 2 == 0 ? 1 : -1) + i, i % 4 == 0 ? 0.6f : 0.2f);
        if (i % 4 == 0) out.spot(new float[]{0, 0, 0}, size * 2.6f, skin.edge(), 0.45f);
    }

    @Override
    void cord(float[][] path, float whole) {
        for (int i = 0; i + 1 < path.length; i++) {
            float run = Math.max(0, sin(time * 0.35f - i * 0.9f));
            out.beam(path[i], path[i + 1], 0.1f, skin.glow(), 0.4f + 0.5f * run);
            out.beam(path[i], path[i + 1], 0.024f, skin.core(), 0.8f);
        }
    }

    @Override
    void bow() {
        root = hold = 0;
        int n = 9;
        for (int k = -1; k <= 1; k += 2) {
            float[][] back = new float[n][], belly = new float[n][], path = new float[6][];
            for (int i = 0; i < n; i++) {
                float t = i / (n - 1f), w = 0.05f * (1 - 0.8f * t) + (i == 3 ? 0.014f : 0);
                float[] v = limb(k, t);
                back[i] = new float[]{v[0] + v[2] * w, v[1] + v[3] * w};
                belly[i] = new float[]{v[0] - v[2] * w, v[1] - v[3] * w};
            }
            for (int i = 0; i < 6; i++) {
                float[] v = limb(k, i / 5f);
                path[i] = new float[]{v[0], v[1]};
            }
            for (int j = 0; j < 4; j++) {
                int a = j * 2, b = a + 2, m = a + 1;
                float along = j / 4f;
                shard(new float[][]{mix(back[a], back[b], 0.1f), back[m], mix(back[b], back[a], 0.1f), mix(belly[b], belly[a], 0.1f), belly[m], mix(belly[a], belly[b], 0.1f)}, 0.027f - j * 0.004f, 30 + j * 2 + k, along, 0.4f + 0.35f * j + 0.5f * s.pull());
                float[] v = limb(k, (m + 0.4f) / (n - 1f));
                shard(new float[][]{{back[m][0] - 0.03f * k + v[2] * 0.01f, back[m][1] + v[3] * 0.01f}, {back[m][0] + v[2] * 0.055f, back[m][1] + v[3] * 0.055f}, {back[m][0] + 0.055f * k + v[2] * 0.045f, back[m][1] + v[3] * 0.045f}, {back[m][0] + 0.02f * k + v[2] * 0.008f, back[m][1] + v[3] * 0.008f}}, 0.01f, 90 + j * 2 + k, along, 1.2f);
            }
            thread(path, 0.085f);
            swarm(path, 0.075f + 0.05f * s.charge(), 17, 0.0165f);
        }
        float b = bowAt(0, 0.36f)[1];
        shard(new float[][]{{0.1f, b}, {0, b - 0.055f}, {-0.1f, b}, {0, b + 0.036f}}, 0.034f, 2, 0, 0.2f);
        wander(0, b + 0.12f, 0.2f, 5);
        string();
    }

    @Override
    void gauntlet() {
        float hot = s.charge(), open = 0.3f + 0.75f * hot + s.spread();
        tube(new float[][]{{0.2f, 0, 0}, {0.3f, 0, 0}, {0.4f, 0, 0}, {0.47f, 0, 0}, {0.53f, 0, 0}}, new float[]{0.064f, 0.078f, 0.09f, 0.082f, 0.045f}, 10, new int[]{BLACK, skin.dark(), skin.dark(), skin.dark(), BLACK}, 0, 0.8f, CRYSTAL);
        for (int i = 0; i < 3; i++) for (int k = 0; k < 6; k++) { // три кільця пластин обертаються назустріч одне одному
            float w = k * TAU / 6 + PI / 2 + time * 0.012f * (i % 2 == 0 ? 1 : -1) + 0.3f * i, r = 0.128f - 0.008f * i + 0.035f * open + 0.008f * sin(time * 0.07f + k * 2 + i), a = 0.02f + i * 0.125f;
            plate(a, a + 0.115f, w, r, 0.052f, 40 + i * 7 + k, open);
        }
        plate(0.36f, 0.515f, PI / 2, 0.104f + 0.02f * open, 0.078f, 60, open * 0.4f);
        for (int k = -1; k <= 1; k += 2) plate(0.36f, 0.48f, PI / 2 + k * 1.35f, 0.112f + 0.02f * open, 0.042f, 64 + k, open);
        for (int i = 0; i < 4; i++) {
            float b = (i - 1.5f) * 0.055f, away = 0.025f + 0.045f * open, bob = 0.012f * sin(time * 0.09f + i * 1.7f);
            tube(new float[][]{{0.49f, b, 0.004f}, {0.53f, b * 1.05f, 0.016f}, {0.57f, b * 1.1f, 0.01f}}, new float[]{0.025f, 0.026f, 0.015f}, 7, new int[]{BLACK, skin.mid(), skin.dark()}, 0, 0.6f, CRYSTAL);
            float[] from = {0.585f + away, b * 1.25f, 0.014f + bob};
            float[] claw = {from[0] + 0.07f, from[1] + b * 0.12f, from[2]}, tip = {claw[0] + 0.17f * s.grow(), claw[1] + b * 0.27f * s.grow(), claw[2] + 0.01f};
            crystal(claw, new float[]{1, b * 1.6f, 0.05f}, 0.17f * s.grow(), 0.027f, i, 0.78f, 0.1f);
            for (int k = -1; k <= 1; k += 2) out.beam(new float[]{claw[0] - 0.02f, claw[1] + 0.02f * k, claw[2] + 0.012f}, tip, 0.016f, skin.edge(), 0.75f);
            out.beam(new float[]{0.55f, b * 1.1f, 0.01f}, claw, 0.04f, skin.glow(), 0.7f);
            crystal(new float[]{claw[0] - 0.02f - 0.03f * open, claw[1] + 0.03f * sin(time * 0.08f + i * 2), claw[2] + 0.035f}, new float[]{1, 0.4f * sin(time * 0.05f + i), 0.4f}, 0.032f, 0.01f, i, time * 0.06f, 0.4f);
        }
        crystal(new float[]{0.47f, -0.155f - 0.03f * open, -0.02f}, new float[]{1, 0.12f, -0.1f}, 0.1f, 0.03f, 9, 0.5f, 0.12f);
        float[][] path = {{-0.05f, 0}, {0.15f, 0}, {0.35f, 0}, {0.6f, 0}};
        swarm(path, 0.17f + 0.06f * hot, 30, 0.0165f);
        out.beam(new float[]{0, 0, 0}, new float[]{0.5f, 0, 0}, 0.26f, skin.glow(), 0.35f + 0.6f * hot);
        surge();
    }

    /** Пластина, що ширяє довкола руки. */
    private void plate(float a0, float a1, float w, float r, float half, int seed, float open) {
        float mid = (a0 + a1) / 2, len = (a1 - a0) / 2 * 0.94f, g = ease(s.grow() * 1.4f - 0.2f);
        // Плаский уламок у власних осях, поставлений на циліндр: a - уздовж руки, b - по колу, c - назовні
        float cw = cos(w), sw = sin(w), rr = r + (1 - g) * 0.4f;
        moved(Rig.mul(new float[]{1, 0, 0, mid, 0, -sw, cw, cw * rr, 0, cw, sw, sw * rr, 0, 0, 0, 1}, Rig.rotY(-6 * open), Rig.rotX(open * 14 * sin(seed * 5f + time * 0.03f)), Rig.rotZ(4 * sin(time * 0.05f + seed))), () -> {
            float[][] f = {{-1, -0.78f}, {-0.86f, 0.8f}, {-0.1f, 1}, {1, 0.62f}, {0.84f, -0.72f}, {0.1f, -1}};
            int n = f.length;
            float[][] o = new float[n][], in = new float[n][];
            for (int i = 0; i < n; i++) {
                o[i] = new float[]{f[i][0] * len, f[i][1] * half, -0.004f * Math.abs(f[i][1]) * 3};
                in[i] = new float[]{f[i][0] * len * 0.62f, f[i][1] * half * 0.55f, 0.016f};
            }
            float[] top = {0, 0, 0.0185f}, low = {0, 0, -0.012f};
            for (int i = 0; i < n; i++) {
                int j = (i + 1) % n, c = blend(skin.dark(), skin.lite(), ((i * 5 + seed) % 7) / 6f), d = blend(skin.dark(), skin.lite(), ((i * 3 + seed) % 5) / 7f);
                out.face(o[i], o[j], in[j], in[i], skin.edge(), skin.edge(), c, c, 0.12f, 0.2f, CRYSTAL, null);
                out.face(in[i], in[j], top, top, d, blend(d, skin.lite(), 0.3f), skin.mid(), skin.mid(), 0.04f, 0.65f, CRYSTAL, null);
                out.face(o[i], o[j], low, low, skin.mid(), skin.mid(), skin.dark(), skin.dark(), 0, 0, CRYSTAL, null);
                line(o[i], o[j], 0.0024f, skin.core(), 1);
                out.beam(o[i], o[j], 0.03f, skin.glow(), 0.5f);
            }
        });
    }

    @Override
    void fingertip(int finger, float[] at, float[] dir) {
        float bob = 0.006f * sin(time * 0.1f + finger * 1.8f);
        if (finger < 4) {
            float x = (finger - 1.5f) * 0.0425f, w = 0.95f, y = cos(w) * (0.07f + bob), z = sin(w) * (0.084f + bob);
            crystal(new float[]{x, y, z}, new float[]{0.15f, -sin(w), cos(w)}, 0.026f, 0.014f, finger, time * 0.02f, 0.18f);
            out.spot(new float[]{x, y, z}, 0.06f, skin.glow(), 0.5f);
        }
        out.spot(at, 0.05f, skin.edge(), 0.6f);
    }

    @Override
    void cuff(float length) {
        for (int i = 0; i < 2; i++) for (int k = 0; k < 5; k++) {
            float w = k * TAU / 5 + time * 0.012f * (i == 0 ? 1 : -1), a = 0.15f + i * 0.15f;
            plate(a, a + 0.12f, w, 0.082f + 0.012f * i + 0.008f * sin(time * 0.07f + k * 2), 0.04f, 80 + i * 6 + k, 0.4f + s.spread());
        }
        swarm(new float[][]{{0.05f, 0}, {0.2f, 0}, {0.35f, 0}, {length, 0}}, 0.11f, 10, 0.011f);
    }
}
