package ua.shadowself.client;

/**
 * Як виглядає сила: у кожного моба й у кожної власної навички свій рисунок із рідини. Самі лише форми, без жодного класу гри:
 * тіло стоїть у нулі, R - наскільки воно широке, H - високе, k - скільки ефекту минуло від 0 до 1.
 */
final class Essence {
    /** На кому: удар по ворогу, сила з власних рук, слід, що лишається, приземлення кидка, зміна подоби, велетень, виводок, злиття двох стихій, власні навички. */
    static final int STRIKE = 0, CAST = 1, LINGER = 2, LAND = 3, TURN = 4, RISE = 5, CALL = 6, BLEND = 7, OWN = 8;
    /** Стихії в тому ж порядку, що й {@link ua.shadowself.Absorbed}. */
    static final int BLAST = 0, WARP = 1, FIRE = 2, ARROWS = 3, WEB = 4, HORDE = 5, WITCH = 6, SOAR = 7, BEAM = 8, SONIC = 9, FANGS = 10, DECAY = 11, FIREBALL = 12, FIST = 13, SWIFT = 14, FEAST = 15, FURY = 16;
    /** Власні навички: крик, саван, кратер, троянди, розрив, розкутий, душі, місяць-коса, двійник. */
    static final int SCREAM = 0, SHROUD = 1, CRATER = 2, ROSES = 3, RIFT = 4, UNCHAIN = 5, SOULS = 6, MOON = 7, TWIN = 8, MOUTH = 9, MASTER = 10, BREW = 11;

    /** Якого кольору жили в кожної стихії. */
    static final int[] COLORS = {0x8CFF6A, 0xE06BFF, 0xFF8A2A, 0xE8DCC0, 0xD4E2FF, 0x9ED060, 0x6CFFB0, 0x9FE8FF, 0x4FE6D2, 0x2FF0E0, 0xF4E6D0, 0xB4A8D8, 0xFF5A3C, 0xDCB27C, 0xFFE08A, 0xFF9AC8, 0xFF3048};
    static final int[] MINE = {0xD8C8FF, 0xA555FF, 0xB07AFF, 0xE0508C, 0xB070FF, 0xFFC04A, 0xB8F0E8, 0xE8DCFF, 0xA555FF, 0xC79CFF, 0xFFD98A, 0x86E05A};

    /** Чим малювати: у грі це рідина, у перегляді - звичайний олівець. */
    interface Pen {
        void tube(float[][] p, float[] r, float a0, float a1);

        void drop(float x, float y, float z, float r, float a);

        void orb(float x, float y, float z, float r, float a);

        void puddle(float x, float y, float z, float r, float a);
    }

    private interface Way {
        void at(float t, float[] to);
    }

    /** Обриси смуги: тонка з обох кінців, гостра наприкінці, рівна, язик полум'я. */
    private static final int LEAF = 0, THORN = 1, EVEN = 2, FLAME = 3;
    private static final float TAU = 6.2831855f, PI = 3.1415927f;

    private Essence() {
    }

    // ---- Дрібниці ----

    private static float sin(float a) {
        return (float) Math.sin(a);
    }

    private static float cos(float a) {
        return (float) Math.cos(a);
    }

    static float clamp(float v) {
        return v < 0 ? 0 : v > 1 ? 1 : v;
    }

    static float ease(float t) {
        t = clamp(t);
        return t * t * (3 - 2 * t);
    }

    private static float out(float t) {
        t = 1 - clamp(t);
        return 1 - t * t * t;
    }

    static float hash(int i, int salt) {
        int h = i * 374761393 + salt * 668265263;
        h = (h ^ h >>> 13) * 1274126177;
        return ((h ^ h >>> 16) & 0xFFFF) / 65535f;
    }

    private static void line(Pen q, int n, float wide, int cut, float a0, float a1, Way way) {
        if (wide < 0.002f) return;
        float[][] p = new float[n][3];
        float[] r = new float[n];
        for (int i = 0; i < n; i++) {
            float t = i / (n - 1f);
            way.at(t, p[i]);
            r[i] = 0.002f + wide * (cut == LEAF ? sin(PI * (0.04f + 0.92f * t)) : cut == THORN ? (float) Math.pow(1 - t, 0.8) : cut == FLAME ? Math.min(1, 0.35f + 3 * t) * (float) Math.pow(1 - t, 0.9) * 1.25f : 1);
        }
        q.tube(p, r, a0, a1);
    }

    private static void set(float[] to, float x, float y, float z) {
        to[0] = x;
        to[1] = y;
        to[2] = z;
    }

    /** Кільце на землі чи в повітрі з хвилястим краєм. */
    private static void ring(Pen q, float R, float y, float wide, float a, float wave, int petals, float turn) {
        if (R < 0.05f) return;
        line(q, 37, wide, EVEN, a, a, (t, o) -> {
            float w = t * TAU;
            o[0] = cos(w) * R;
            o[1] = y + wave * sin(w * petals + turn);
            o[2] = sin(w) * R;
        });
    }

    /** Тріщини від середини: ламані, гостряться назовні. */
    private static void cracks(Pen q, int n, float R, float open, float wide, float a, int seed) {
        for (int i = 0; i < n; i++) {
            int id = i;
            float w = (i + 0.6f * hash(i, seed)) * TAU / n, far = R * (0.6f + 0.6f * hash(i, seed + 1)) * open;
            line(q, 8, wide, THORN, a, a, (t, o) -> {
                float bend = (hash(id * 9 + Math.round(t * 7), seed + 2) - 0.5f) * 0.34f * Math.min(1, t * 4);
                set(o, cos(w + bend) * far * t, 0.045f, sin(w + bend) * far * t);
            });
        }
    }

    // ---- Стихії ----

    /** Рисунок однієї стихії довкола тіла; many - наскільки густо. */
    static void shape(Pen q, int el, float k, float R, float H, float many, float time, int seed) {
        float fade = 1 - k * k * k, open = ease(k * 3.2f), turn = hash(seed, 7) * TAU;
        switch (el) {
            case BLAST -> { // надувається, як кріпер, і рветься клаптями
                if (k < 0.24f) {
                    float s = k / 0.24f;
                    q.orb(0, H * 0.5f, 0, R * (0.3f + 0.55f * s * s) * (1 + 0.06f * sin(time * 3)), 0.97f);
                    return;
                }
                float u = (k - 0.24f) / 0.76f, far = out(u), f = 1 - u * u;
                int n = Math.round(18 * many);
                for (int i = 0; i < n; i++) {
                    int id = i;
                    float y = 1 - 2 * (i + 0.5f) / n, flat = (float) Math.sqrt(1 - y * y), w = i * 2.39996f + turn, long_ = 0.7f + 0.7f * hash(i, seed);
                    line(q, 7, 0.15f * R * f, THORN, 0.97f * f, 0.8f * f, (t, o) -> {
                        float d = R * (0.35f + 1.7f * far * long_ * (0.4f + 0.6f * t)), b = 0.12f * R * sin(t * 8 + id * 2 + time * 0.4f) * t;
                        set(o, cos(w) * flat * d + b, Math.max(0.05f, H * 0.5f + y * d * 0.9f - u * u * t * 0.8f), sin(w) * flat * d - b);
                    });
                }
                ring(q, R * (0.7f + 2.1f * far), 0.07f, 0.07f * R * f, 0.95f * f, 0.05f, 9, time * 0.4f);
                for (int i = 0; i < 10 * many; i++) {
                    float w = i * 2.4f, d = R * (0.6f + 2 * far * (0.6f + 0.6f * hash(i, 3)));
                    q.drop(cos(w) * d, H * 0.4f + 1.5f * u * (1 - u) * (1 + hash(i, 5)) * R + 0.1f, sin(w) * d, 0.06f * R * f, 0.97f);
                }
            }
            case WARP -> { // простір розходиться мигдалем, і в нього затягує краплі
                float wide = R * 0.62f * sin(PI * clamp(k * 1.05f)), tall = H * 1.2f;
                for (int c = 0; c < 2; c++) {
                    float w = turn + c * PI * 0.5f + k * 0.8f, cx = cos(w), cz = sin(w), size = c == 0 ? 1 : 0.55f;
                    for (int s = -1; s <= 1; s += 2) {
                        int side = s;
                        line(q, 15, 0.075f * R * (c == 0 ? 1 : 0.6f) * (0.4f + 0.6f * fade), LEAF, 0.97f, 0.97f, (t, o) -> {
                            float b = side * wide * size * sin(PI * t) * (1 + 0.07f * sin(t * 13 + time * 0.7f));
                            set(o, cx * b, tall * (0.5f + (t - 0.5f) * (0.75f + 0.25f * size)), cz * b);
                        });
                    }
                }
                for (int i = 0; i < 14 * many; i++) {
                    float u = hash(i, 1) + k * 1.7f, w = i * 2.4f + u * 5;
                    u -= (int) u;
                    float d = R * 1.7f * (1 - u) * (1 - u);
                    q.drop(cos(w) * d, H * (0.1f + 0.9f * hash(i, 2)) * (1 - u) + H * 0.55f * u, sin(w) * d, 0.055f * R * sin(PI * u), 0.95f);
                }
            }
            case FIRE -> { // чорні язики полум'я лижуть угору
                int n = Math.round(10 * many);
                for (int i = 0; i < n; i++) {
                    int id = i;
                    float w = i * TAU / n + turn, base = R * (0.75f + 0.25f * hash(i, seed)), tall = H * (0.45f + 0.75f * hash(i, seed + 4)) * open * (0.35f + 0.65f * fade) * (0.85f + 0.15f * sin(time * 0.9f + i * 2));
                    line(q, 10, 0.13f * R * fade, FLAME, 0.97f, 0.6f, (t, o) -> {
                        float d = base * (1 - 0.62f * t * t) + 0.05f * R, sway = 0.24f * R * t * sin(time * 0.55f + id * 1.7f - t * 4.5f);
                        set(o, cos(w) * d - sin(w) * sway, 0.03f + tall * t, sin(w) * d + cos(w) * sway);
                    });
                }
                for (int i = 0; i < 9 * many; i++) {
                    float u = hash(i, 9) + time * 0.03f, w = i * 2.4f + u * 2;
                    u -= (int) u;
                    q.drop(cos(w) * R * (0.8f - 0.4f * u), H * 1.35f * u, sin(w) * R * (0.8f - 0.4f * u), 0.045f * R * (1 - u) * fade, 0.95f);
                }
            }
            case ARROWS -> { // стріли падають згори й лишаються стирчати
                int n = Math.round(6 * many);
                for (int i = 0; i < n; i++) {
                    float late = clamp((k - 0.05f * i / Math.max(1, many)) / 0.2f), w = i * 2.4f + turn, dip = 0.75f + 0.35f * hash(i, seed), far = R * (0.1f + 3.2f * (1 - out(late)));
                    if (late <= 0) continue;
                    float dx = cos(w) * cos(dip), dy = sin(dip), dz = sin(w) * cos(dip), y = H * (0.3f + 0.5f * hash(i, seed + 2)), len = 0.95f * Math.max(0.7f, R), quake = late >= 1 ? 0.03f * sin(time * 2.6f) * (1 - k) : 0, f = clamp((1 - k) * 4);
                    line(q, 4, 0.03f, EVEN, 0.97f * f, 0.97f * f, (t, o) -> set(o, dx * (far + len * t) + quake * t, y + dy * (far + len * t), dz * (far + len * t)));
                    line(q, 3, 0.075f, THORN, 0.97f * f, 0.97f * f, (t, o) -> set(o, dx * (far + 0.16f - 0.3f * t), y + dy * (far + 0.16f - 0.3f * t), dz * (far + 0.16f - 0.3f * t)));
                    for (int s = -1; s <= 1; s += 2) {
                        int side = s;
                        line(q, 4, 0.045f, LEAF, 0.95f * f, 0.95f * f, (t, o) -> {
                            float a = far + len * (0.74f + 0.3f * t), b = side * 0.1f * sin(PI * (0.25f + 0.6f * t));
                            set(o, dx * a - dz * b, y + dy * a, dz * a + dx * b);
                        });
                    }
                }
                ring(q, R * (0.5f + 0.9f * out(k * 1.5f)), 0.05f, 0.03f * fade, 0.9f * fade, 0.02f, 5, time);
            }
            case WEB -> { // павутина падає наметом і стягується
                float tight = 1.55f - 0.5f * open, f = clamp((1 - k) * 3.5f);
                for (int i = 0; i < 9; i++) {
                    float w = i * TAU / 9 + turn;
                    line(q, 9, 0.027f * (0.7f + 0.3f * R), EVEN, 0.97f * f, 0.97f * f, (t, o) -> {
                        float d = R * (0.12f + 1.2f * (float) Math.pow(t, 1.4)) * tight;
                        set(o, cos(w) * d, H * 1.12f * (1 - t) * (0.4f + 0.6f * open) + 0.04f, sin(w) * d);
                    });
                }
                for (int j = 1; j <= 5; j++) {
                    float t = j / 5.4f, d = R * (0.12f + 1.2f * (float) Math.pow(t, 1.4)) * tight, y = H * 1.12f * (1 - t) * (0.4f + 0.6f * open) + 0.04f;
                    line(q, 55, 0.019f * (0.7f + 0.3f * R), EVEN, 0.95f * f, 0.95f * f, (u, o) -> {
                        float w = u * TAU, sag = 1 - 0.16f * Math.abs(sin((w - turn) * 4.5f));
                        set(o, cos(w) * d * sag, y - 0.06f * Math.abs(sin((w - turn) * 4.5f)), sin(w) * d * sag);
                    });
                }
            }
            case HORDE -> { // руки з-під землі
                int n = Math.round(5 * many);
                float rise = out(k * 3) * (1 - ease((k - 0.68f) / 0.32f));
                for (int i = 0; i < n; i++) {
                    int id = i;
                    float w = i * TAU / n + turn + 0.4f * hash(i, seed), c = cos(w), s = sin(w), tall = H * (0.42f + 0.25f * hash(i, seed + 1)) * rise, from = R * (1.05f + 0.35f * hash(i, seed + 2)), grab = 0.75f * ease(k * 4 - 0.4f);
                    float[] wrist = new float[3], palm = new float[3];
                    Way arm = (t, o) -> {
                        float d = from * (1 - grab * 0.55f * t * t), b = 0.08f * sin(time * 0.25f + id * 2 + t * 4) * t;
                        set(o, c * d - s * b, tall * sin(t * 1.75f) - 0.05f, s * d + c * b);
                    };
                    line(q, 9, 0.085f * R, EVEN, 0.97f, 0.97f, arm);
                    arm.at(0.93f, wrist);
                    arm.at(1, palm);
                    q.drop(palm[0], palm[1], palm[2], 0.13f * R * rise, 0.97f);
                    for (int j = 0; j < 4; j++) {
                        float a = (j - 1.5f) * 0.42f;
                        line(q, 5, 0.035f * R, THORN, 0.97f, 0.97f, (t, o) -> {
                            float in = 0.36f * R * t * rise, curl = 0.3f * R * t * t * rise * (0.5f + 0.5f * grab);
                            set(o, palm[0] - (c * cos(a) - s * sin(a)) * in, palm[1] + 0.12f * R * sin(t * 2.4f) * rise - curl, palm[2] - (s * cos(a) + c * sin(a)) * in);
                        });
                    }
                    q.puddle(c * from, 0.03f, s * from, 0.3f * R * rise, 0.95f);
                }
            }
            case WITCH -> { // казан: дві стрічки в'ються, бульки піднімаються й лускають
                q.puddle(0, 0.03f, 0, R * 1.35f * open * (0.4f + 0.6f * fade), 0.95f);
                for (int j = 0; j < 2; j++) {
                    float from = j * PI + turn;
                    line(q, 22, 0.075f * R * fade, LEAF, 0.97f, 0.9f, (t, o) -> {
                        float w = from + t * 7.5f + time * 0.16f, d = R * (1.05f - 0.45f * t + 0.08f * sin(t * 9 + time * 0.3f));
                        set(o, cos(w) * d, H * 1.25f * open * t + 0.04f, sin(w) * d);
                    });
                }
                for (int i = 0; i < 16 * many; i++) {
                    float u = hash(i, 11) + k * 1.4f, w = i * 2.4f + sin(u * 4) * 0.5f;
                    u -= (int) u;
                    float d = R * (0.35f + 0.75f * hash(i, 12)), r = 0.11f * R * (0.4f + 0.6f * u) * (u > 0.88f ? 1.4f * (1 - u) / 0.12f : 1) * fade;
                    q.orb(cos(w) * d, 0.08f + H * 1.15f * u, sin(w) * d, r, 0.9f);
                }
            }
            case SOAR -> { // порив: серпи вітру й пера
                for (int j = 0; j < 3; j++) {
                    int id = j;
                    line(q, 17, 0.1f * R * fade, LEAF, 0.95f, 0.8f, (t, o) -> {
                        float w = turn + id * 2.1f + t * 3.7f + k * 5.5f, d = R * (0.75f + 0.95f * k + 0.25f * t);
                        set(o, cos(w) * d, H * (0.12f + 0.32f * id + 0.75f * k * t) + 0.08f * sin(t * 6), sin(w) * d);
                    });
                }
                for (int i = 0; i < 8 * many; i++) {
                    int id = i;
                    float w = i * 2.4f + k * 3, d = R * (0.7f + 1.5f * out(k) * (0.5f + 0.7f * hash(i, 4))), y = H * (0.15f + 0.6f * hash(i, 6) + 0.9f * k * (1 - 0.6f * k)), spin = time * 0.35f + i * 2;
                    line(q, 5, 0.06f * R * fade, LEAF, 0.95f, 0.95f, (t, o) -> {
                        float a = (t - 0.5f) * 0.5f * R;
                        set(o, cos(w) * d + a * cos(spin + id), y + a * 0.7f * sin(spin * 0.7f) + 0.06f * sin(t * PI), sin(w) * d + a * sin(spin + id));
                    });
                }
            }
            case BEAM -> { // зіниця: кільця сходяться в одну точку
                for (int j = 0; j < 4; j++) {
                    float u = clamp(k * 1.5f - j * 0.12f), r = R * 1.75f * (1 - ease(u)), tilt = turn + j * 0.8f;
                    if (u <= 0 || r < 0.06f) continue;
                    line(q, 33, 0.045f * R * (0.4f + 0.6f * (1 - u)), EVEN, 0.95f, 0.95f, (t, o) -> {
                        float w = t * TAU, a = cos(w) * r, b = sin(w) * r;
                        set(o, a * cos(tilt) - b * 0.35f * sin(tilt), H * 0.55f + b * 0.94f, a * sin(tilt) + b * 0.35f * cos(tilt));
                    });
                }
                float hot = ease(k * 2.2f) * fade;
                q.orb(0, H * 0.55f, 0, 0.26f * R * hot * (1 + 0.15f * sin(time * 1.7f)), 0.97f);
                for (int i = 0; i < 8 * many; i++) {
                    float w = i * TAU / (8 * many) + turn, a = hash(i, 5) * 2 - 1;
                    line(q, 4, 0.035f * R * hot, THORN, 0.97f, 0.7f, (t, o) -> {
                        float d = R * (0.15f + 1.25f * t * hot);
                        set(o, cos(w) * d, H * 0.55f + a * d * 0.8f, sin(w) * d);
                    });
                }
            }
            case SONIC -> { // луна: кільця розходяться одне за одним
                for (int j = 0; j < 5; j++) {
                    float u = k * 1.7f - j * 0.17f;
                    if (u <= 0 || u >= 1) continue;
                    float r = R * (0.25f + 2.1f * out(u)), f = 1 - u, lean = j % 2 == 0 ? 0.22f : -0.22f, way = turn + j;
                    line(q, 41, 0.075f * R * f, EVEN, 0.97f * f, 0.97f * f, (t, o) -> {
                        float w = t * TAU, d = r * (1 + 0.05f * sin(w * 9 + time));
                        set(o, cos(w) * d, H * 0.52f + lean * d * cos(w - way) + 0.05f * sin(w * 9 - time * 1.3f), sin(w) * d);
                    });
                }
                for (int i = 0; i < 6; i++) { // розрізи, крізь які чути
                    float w = i * TAU / 6 + turn;
                    line(q, 5, 0.05f * R * fade, LEAF, 0.95f, 0.95f, (t, o) -> set(o, cos(w) * R * 0.75f, H * (0.2f + 0.7f * t), sin(w) * R * 0.75f));
                }
            }
            case FANGS -> { // паща клацає знизу
                float rise = out(k / 0.26f), shut = ease((k - 0.24f) / 0.14f), sink = ease((k - 0.62f) / 0.38f), c = cos(turn), s = sin(turn);
                int n = many > 1.2f ? 7 : 5;
                for (int side = -1; side <= 1; side += 2) for (int i = 0; i < n; i++) {
                    float z = (i - (n - 1) / 2f) * R * 0.36f, tall = H * (0.75f - 0.07f * Math.abs(i - (n - 1) / 2f)) * rise * (1 - sink), root = side * R * 0.95f, tip = side * R * (0.95f * (1 - shut) + (i % 2 == 0 ? 0.03f : 0.14f));
                    line(q, 8, 0.15f * R, THORN, 0.98f, 0.98f, (t, o) -> {
                        float x = root + (tip - root) * t * t + root * 0.35f * sin(PI * t) * (1 - 0.4f * shut);
                        set(o, x * c - z * s, tall * t - 0.03f, x * s + z * c);
                    });
                }
                q.puddle(0, 0.03f, 0, R * 1.25f * rise * (1 - sink), 0.96f);
                if (shut > 0.5f) for (int i = 0; i < 9; i++) {
                    float w = i * 2.4f, d = R * 1.3f * (k - 0.3f) * 1.6f;
                    q.drop(cos(w) * d, H * 0.6f + (k - 0.3f) * (1.2f - 2.8f * (k - 0.3f)) * H, sin(w) * d, 0.06f * R * fade, 0.96f);
                }
            }
            case DECAY -> { // терен обплітає тіло, сиплеться попіл
                int n = Math.round(5 * many);
                for (int i = 0; i < n; i++) {
                    float from = i * TAU / n + turn;
                    float[] at = new float[3];
                    Way vine = (t, o) -> {
                        float w = from + t * 3.4f, d = R * (0.95f - 0.25f * t + 0.05f * sin(t * 12));
                        set(o, cos(w) * d, H * 1.05f * open * t + 0.03f, sin(w) * d);
                    };
                    line(q, 17, 0.048f * R * (0.35f + 0.65f * fade), THORN, 0.97f, 0.9f, vine);
                    for (int j = 1; j <= 6; j++) {
                        float t = j / 7f, w = from + t * 3.4f, side = j % 2 == 0 ? 0.6f : -0.6f;
                        vine.at(t, at);
                        float x = at[0], y = at[1], z = at[2];
                        line(q, 3, 0.03f * R * fade, THORN, 0.95f, 0.95f, (u, o) -> set(o, x + cos(w + side) * 0.24f * R * u, y + 0.1f * R * u, z + sin(w + side) * 0.24f * R * u));
                    }
                }
                for (int i = 0; i < 12 * many; i++) {
                    float u = hash(i, 13) + k * 1.2f, w = i * 2.4f + u;
                    u -= (int) u;
                    q.drop(cos(w) * R * (0.7f + 0.7f * u), H * 1.1f * (1 - u) * open + 0.03f, sin(w) * R * (0.7f + 0.7f * u), 0.045f * R * fade, 0.8f);
                }
            }
            case FIREBALL -> { // сльози вогню падають дощем
                int n = Math.round(9 * many);
                for (int i = 0; i < n; i++) {
                    float u = 0.3f + k * 1.75f - 0.75f * i / n, w = i * 2.4f + turn, land = R * (0.35f + 1.05f * hash(i, seed));
                    if (u <= 0) continue;
                    if (u < 1) {
                        line(q, 7, 0.12f * R, THORN, 0.97f, 0.5f, (t, o) -> {
                            float v = Math.max(0, u - 0.28f * t), d = land * (1.35f - 0.35f * v);
                            set(o, cos(w) * d, H * 1.9f * (1 - v * v) + 0.05f, sin(w) * d);
                        });
                    } else {
                        float v = clamp((u - 1) / 0.5f), f = 1 - v;
                        for (int j = 0; j < 4; j++) {
                            float a = w + j * PI / 2 + 0.5f;
                            line(q, 5, 0.06f * R * f, THORN, 0.95f * f, 0.6f * f, (t, o) -> set(o, cos(w) * land + cos(a) * 0.4f * R * t * v, 0.04f + 0.55f * R * sin(t * 2.2f) * v * f, sin(w) * land + sin(a) * 0.4f * R * t * v));
                        }
                        q.puddle(cos(w) * land, 0.03f, sin(w) * land, 0.22f * R * f, 0.95f);
                    }
                }
            }
            case FIST -> { // земля стає сторч довкола удару
                float up = out(k * 4) * (1 - ease((k - 0.6f) / 0.4f));
                int n = Math.round(9 * many);
                for (int i = 0; i < n; i++) {
                    float w = (i + 0.5f * hash(i, seed)) * TAU / n + turn, near = R * (0.7f + 0.35f * hash(i, seed + 1)), tall = R * (0.45f + 0.55f * hash(i, seed + 3)) * up, lean = R * (0.45f + 0.3f * hash(i, seed + 2));
                    line(q, 5, 0.2f * R * (0.4f + 0.6f * up), THORN, 0.98f, 0.98f, (t, o) -> {
                        float d = near + lean * t * up;
                        set(o, cos(w) * d, tall * t - 0.05f, sin(w) * d);
                    });
                }
                cracks(q, 9, R * 2.2f, out(k * 3), 0.07f * R * fade, 0.95f, seed);
                ring(q, R * (0.6f + 1.9f * out(k * 1.3f)), 0.09f, 0.09f * R * (1 - k), 0.95f * fade, 0.07f, 7, time * 0.4f);
            }
            case SWIFT -> { // промайнуло: довгі смуги, наче щойно хтось пробіг наскрізь
                float c = cos(turn), s = sin(turn);
                int n = Math.round(6 * many);
                for (int i = 0; i < n; i++) {
                    int id = i;
                    float go = k * 2.7f - 0.55f - 0.35f * hash(i, seed), side = R * (((i + 0.5f) / n - 0.5f) * 1.7f), y = H * (0.12f + 0.8f * hash(i, seed + 1));
                    line(q, 11, 0.06f * R * fade, LEAF, 0.95f, 0.95f, (t, o) -> {
                        float x = R * (go * 2.2f - 2.6f * (1 - t)), z = side + 0.1f * R * sin(t * 5 + id);
                        set(o, x * c - z * s, y + 0.12f * R * sin(t * PI), x * s + z * c);
                    });
                }
                for (int j = 0; j < 5; j++) { // сліди лап
                    float x = R * (-1.7f + j * 0.85f), z = (j % 2 == 0 ? 0.28f : -0.28f) * R, on = clamp((k * 2.4f - j * 0.22f) * 4) * fade;
                    q.puddle(x * c - z * s, 0.03f, x * s + z * c, 0.17f * R * on, 0.95f);
                }
            }
            case FEAST -> { // під ногами розпускається квітка, світло тягнеться вгору
                for (int layer = 0; layer < 2; layer++) {
                    int n = layer == 0 ? 8 : 6;
                    float size = layer == 0 ? 1.35f : 0.85f, high = layer == 0 ? 0.28f : 0.55f;
                    for (int i = 0; i < n; i++) {
                        float w = i * TAU / n + layer * 0.35f + turn + 0.25f * k;
                        line(q, 8, 0.19f * R * size * (0.3f + 0.7f * open) * fade, LEAF, 0.95f, 0.95f, (t, o) -> {
                            float d = R * size * t * (0.35f + 0.65f * open);
                            set(o, cos(w) * d, 0.05f + R * high * sin(t * 2.3f) * (1.4f - 0.7f * open), sin(w) * d);
                        });
                    }
                }
                for (int i = 0; i < 13 * many; i++) {
                    float u = hash(i, 15) + k * 1.1f, w = i * 2.4f + u * 3.5f;
                    u -= (int) u;
                    float d = R * (0.9f - 0.65f * u);
                    q.drop(cos(w) * d, H * 1.35f * u, sin(w) * d, 0.06f * R * sin(PI * u) * fade, 0.95f);
                }
            }
            case FURY -> { // зубчаста корона б'є всередину
                int n = Math.round(11 * many);
                for (int i = 0; i < n; i++) {
                    int id = i;
                    float w = i * TAU / n + turn, y = H * (0.2f + 0.65f * hash(i, seed)), in = out(k * 3.5f), up = (hash(i, seed + 5) - 0.3f) * R;
                    line(q, 7, 0.085f * R * fade, THORN, 0.97f, 0.97f, (t, o) -> {
                        float jag = (Math.round(t * 6) % 2 == 0 ? 0.13f : -0.13f) * R * Math.min(1, t * 6) * (1 - t) * 1.8f, d = R * (1.95f - (1.95f - 0.35f) * t * in);
                        set(o, cos(w) * d - sin(w) * jag, y + up * (1 - t) + 0.05f * sin(time * 2 + id), sin(w) * d + cos(w) * jag);
                    });
                }
                ring(q, R * (1.5f - 0.9f * out(k * 2)), H * 0.5f, 0.05f * R * fade, 0.9f * fade, 0.12f * R, 11, time);
            }
            default -> {
            }
        }
    }

    /** Те, що додається до рисунка, коли сила йде з власних рук; dx, dy, dz - куди дивиться. */
    static void cast(Pen q, int el, float k, float R, float H, float time, int seed, float dx, float dy, float dz) {
        float fade = 1 - k * k * k, open = out(k * 2.2f);
        switch (el) {
            case WEB -> { // павутина по землі
                float far = R * 6.5f * open, f = clamp((1 - k) * 3);
                for (int i = 0; i < 16; i++) {
                    float w = i * TAU / 16 + 0.1f;
                    line(q, 8, 0.045f, EVEN, 0.95f * f, 0.95f * f, (t, o) -> set(o, cos(w) * far * t, 0.06f + 0.05f * sin(t * PI), sin(w) * far * t));
                }
                for (int j = 1; j <= 7; j++) {
                    float r = far * j / 7.4f;
                    line(q, 65, 0.032f, EVEN, 0.95f * f, 0.95f * f, (t, o) -> {
                        float w = t * TAU, sag = 1 - 0.09f * Math.abs(sin((w - 0.1f) * 8));
                        set(o, cos(w) * r * sag, 0.07f, sin(w) * r * sag);
                    });
                }
            }
            case SONIC, BEAM -> { // кільця летять туди, куди дивишся
                float side = (float) Math.sqrt(dx * dx + dz * dz), rx = side < 0.01f ? 1 : -dz / side, rz = side < 0.01f ? 0 : dx / side, ux = -dy * (side < 0.01f ? 0 : dx / side), uz = -dy * (side < 0.01f ? 0 : dz / side), uy = Math.max(0.01f, side);
                for (int j = 0; j < 7; j++) {
                    float u = k * 1.6f - j * 0.09f;
                    if (u <= 0 || u >= 1) continue;
                    float far = 1 + 17 * u, r = el == SONIC ? 0.45f + 1.9f * u : 0.75f * (1 - 0.5f * u), f = 1 - u;
                    line(q, 29, (el == SONIC ? 0.11f : 0.05f) * f, EVEN, 0.97f * f, 0.97f * f, (t, o) -> {
                        float w = t * TAU, a = cos(w) * r, b = sin(w) * r, v = far + 0.12f * sin(w * 6 + time);
                        set(o, dx * v + rx * a + ux * b, H * 0.8f + dy * v + uy * b, dz * v + rz * a + uz * b);
                    });
                }
                if (el == BEAM) for (int s = 0; s < 2; s++) {
                    float from = s * PI;
                    line(q, 40, 0.05f * fade, LEAF, 0.95f, 0.8f, (t, o) -> {
                        float v = 0.6f + 17 * t * open, w = from + v * 1.6f - time * 0.8f, a = cos(w) * 0.42f, b = sin(w) * 0.42f;
                        set(o, dx * v + rx * a + ux * b, H * 0.8f + dy * v + uy * b, dz * v + rz * a + uz * b);
                    });
                }
            }
            case DECAY -> { // терен проростає колом
                for (int i = 0; i < 12; i++) {
                    float w = i * TAU / 12 + 0.3f * hash(i, seed), d = R * (3 + 5.5f * hash(i, seed + 1)) * 0.75f, rise = ease(k * 3.5f - 0.12f * (i % 4)) * (1 - ease((k - 0.7f) / 0.3f)), x = cos(w) * d, z = sin(w) * d;
                    for (int j = 0; j < 3; j++) {
                        float a = j * TAU / 3 + i;
                        line(q, 8, 0.07f * rise, THORN, 0.97f, 0.97f, (t, o) -> set(o, x + cos(a + t * 2.2f) * 0.5f * t, 1.25f * rise * sin(t * 1.8f), z + sin(a + t * 2.2f) * 0.5f * t));
                    }
                }
            }
            case SOAR -> { // два крила б'ють донизу
                for (int s = -1; s <= 1; s += 2) for (int j = 0; j < 5; j++) {
                    int side = s, id = j;
                    float a = 1.15f - 0.42f * j - 2.1f * out(k * 2.6f) * (1 - 0.12f * j), len = R * (3.4f - 0.42f * j), yaw = (float) Math.atan2(dz, dx);
                    line(q, 9, 0.16f * fade, LEAF, 0.96f, 0.8f, (t, o) -> {
                        float x = side * len * t * cos(a * t), y = H * 0.75f + len * t * sin(a * t) * 0.75f, back = -0.25f * R - 0.15f * R * id * t;
                        set(o, -sin(yaw) * x + cos(yaw) * back, Math.max(0.05f, y), cos(yaw) * x + sin(yaw) * back);
                    });
                }
            }
            case FIST -> cracks(q, 13, R * 5, out(k * 2.6f), 0.1f * fade, 0.95f, seed + 3);
            case FURY -> { // роги
                float yaw = (float) Math.atan2(dz, dx);
                for (int s = -1; s <= 1; s += 2) {
                    int side = s;
                    line(q, 11, 0.13f * R * fade, THORN, 0.98f, 0.98f, (t, o) -> {
                        float x = side * R * (0.28f + 0.85f * sin(t * 1.9f)) * open, y = H * 0.92f + R * 1.25f * t * t * open, z = R * 0.25f * t;
                        set(o, -sin(yaw) * x + cos(yaw) * z, y, cos(yaw) * x + sin(yaw) * z);
                    });
                }
            }
            case BLAST -> ring(q, R * (1 + 5 * out(k * 1.2f)), 0.1f, 0.16f * (1 - k), 0.95f * fade, 0.12f, 13, time * 0.5f);
            case SWIFT -> {
                for (int j = 0; j < 3; j++) ring(q, R * (0.8f + 1.3f * out(clamp(k * 1.5f - j * 0.14f))), 0.08f, 0.06f * fade, 0.9f * fade, 0.03f, 5, j);
            }
            default -> {
            }
        }
    }

    /** Що лишається на ворогові й далі: легке, бо таких буває багато водночас. */
    static void linger(Pen q, int el, float grow, float R, float H, float time, int seed) {
        switch (el) {
            case BLAST, FIRE, FIREBALL -> {
                for (int i = 0; i < 5; i++) {
                    int id = i;
                    float w = i * 2.4f + seed, y = H * (0.1f + 0.65f * hash(i, seed)), tall = H * 0.24f * grow * (0.8f + 0.3f * sin(time * 0.8f + i * 2));
                    line(q, 6, 0.06f * R * grow, THORN, 0.95f, 0.5f, (t, o) -> {
                        float d = R * (0.72f - 0.12f * t), s = 0.09f * R * t * sin(time * 0.6f + id - t * 4);
                        set(o, cos(w) * d - sin(w) * s, y + tall * t, sin(w) * d + cos(w) * s);
                    });
                }
            }
            case WEB, HORDE, FANGS -> {
                for (int i = 0; i < 4; i++) { // нитки до землі, напнуті
                    float w = i * PI / 2 + 0.6f + seed, y = H * (0.35f + 0.4f * hash(i, seed));
                    line(q, 7, 0.026f, EVEN, 0.95f * grow, 0.95f * grow, (t, o) -> {
                        float d = R * (0.45f + 1.15f * t);
                        set(o, cos(w) * d, y * (1 - t) - 0.12f * sin(t * PI) + 0.03f + 0.02f * sin(time + t * 9), sin(w) * d);
                    });
                }
                for (int j = 0; j < 2; j++) ring(q, R * 0.72f, H * (0.35f + 0.3f * j), 0.028f * grow, 0.95f * grow, 0.06f, 3, j * 2 + seed);
            }
            case SOAR, SWIFT, WARP, ARROWS -> {
                for (int j = 0; j < 2; j++) {
                    float from = j * PI + time * 0.32f;
                    int id = j;
                    line(q, 11, 0.05f * R * grow, LEAF, 0.9f, 0.9f, (t, o) -> {
                        float w = from + t * 1.7f;
                        set(o, cos(w) * R * 0.95f, H * (0.35f + 0.35f * id) + 0.12f * sin(w * 2 + time * 0.2f), sin(w) * R * 0.95f);
                    });
                }
            }
            case WITCH, DECAY, FEAST -> {
                for (int i = 0; i < 7; i++) {
                    float u = hash(i, seed) + time * 0.022f, w = i * 2.4f + seed;
                    u -= (int) u;
                    q.drop(cos(w) * R * 0.8f, H * (0.95f - 0.95f * u), sin(w) * R * 0.8f, 0.05f * R * grow * sin(PI * u), 0.95f);
                }
                line(q, 15, 0.034f * R * grow, THORN, 0.95f, 0.9f, (t, o) -> {
                    float w = seed + t * 6;
                    set(o, cos(w) * R * 0.78f, H * 0.85f * t * grow, sin(w) * R * 0.78f);
                });
            }
            default -> {
                float beat = (time * 0.05f) % 1;
                ring(q, R * (0.6f + 0.6f * beat), H * 0.5f, 0.04f * R * grow * (1 - beat), 0.9f * grow * (1 - beat), 0.05f, 6, time * 0.2f);
                for (int i = 0; i < 3; i++) {
                    int id = i;
                    float w = i * TAU / 3 + seed;
                    line(q, 6, 0.032f * R * grow, THORN, 0.95f, 0.95f, (t, o) -> {
                        float a = w + (hash(id * 7 + Math.round(t * 5), seed) - 0.5f) * 0.7f;
                        set(o, cos(a) * R * 0.76f, H * (0.75f - 0.55f * t), sin(a) * R * 0.76f);
                    });
                }
            }
        }
    }

    // ---- Навички чужої шкури ----

    /** Приземлився всім тілом: корона бризок і тріщини. */
    static void land(Pen q, float k, float R, float time, int seed) {
        float open = out(k * 2.4f), fade = 1 - k * k, tall = R * 0.75f;
        for (int i = 0; i < 16; i++) {
            float w = (i + 0.4f * hash(i, seed)) * TAU / 16, len = 0.75f + 0.5f * hash(i, seed + 1);
            line(q, 9, 0.09f * R * fade, THORN, 0.97f, 0.85f, (t, o) -> {
                float d = R * (0.45f + 0.75f * open * t * len);
                set(o, cos(w) * d, Math.max(0.03f, tall * len * sin(t * 2.5f) * open * (1 - k) * 1.1f), sin(w) * d);
            });
        }
        cracks(q, 11, R * 1.55f, out(k * 3.4f), 0.055f * R * fade, 0.95f, seed + 5);
        for (int i = 0; i < 18; i++) {
            float w = i * 2.4f, d = R * (0.5f + 1.1f * open * hash(i, seed + 2));
            q.drop(cos(w) * d, tall * (0.5f + hash(i, seed + 3)) * 4 * k * (1 - k) + 0.04f, sin(w) * d, 0.04f * R * fade, 0.95f);
        }
    }

    /** Одне тіло стікає, друге встає: стрічки обмотують і розходяться. */
    static void turn(Pen q, float k, float R, float H, float time, int seed) {
        float up = ease(k * 2.1f), late = ease((k - 0.5f) / 0.5f), fade = 1 - late;
        for (int i = 0; i < 9; i++) {
            float from = i * TAU / 9 + seed;
            line(q, 17, 0.09f * R * (0.25f + 0.75f * fade), LEAF, 0.97f, 0.97f * (0.4f + 0.6f * fade), (t, o) -> {
                float w = from + t * 4.6f + k * 3.2f, d = R * (1.3f - 0.62f * sin(PI * t)) * (1 + 1.1f * late * (0.4f + 0.6f * t));
                set(o, cos(w) * d, H * 1.2f * t * up + 0.03f, sin(w) * d);
            });
        }
        ring(q, R * (0.9f + 2.2f * out(k * 1.2f)), 0.06f, 0.07f * (1 - k), 0.95f * (1 - k), 0.05f, 7, time * 0.3f);
        for (int i = 0; i < 16; i++) {
            float u = clamp(k * 1.5f - 0.5f * hash(i, seed)), w = i * 2.4f + u * 2;
            q.drop(cos(w) * R * (1 + 0.5f * u), H * 1.4f * u, sin(w) * R * (1 + 0.5f * u), 0.07f * R * sin(PI * u), 0.96f);
        }
    }

    /** Росте: стовпи рідини тягнуть тіло вгору, кільця піднімаються одне за одним. */
    static void rise(Pen q, float k, float R, float H, float time, int seed) {
        float up = out(k * 1.6f), fade = 1 - ease((k - 0.6f) / 0.4f);
        for (int i = 0; i < 6; i++) {
            float from = i * TAU / 6 + seed;
            line(q, 15, 0.17f * R * fade, THORN, 0.97f, 0.9f, (t, o) -> {
                float w = from + t * 1.9f + time * 0.06f, d = R * (1.5f - 0.75f * t);
                set(o, cos(w) * d, H * 1.15f * t * up, sin(w) * d);
            });
        }
        for (int j = 0; j < 4; j++) {
            float u = k * 1.5f - j * 0.17f;
            if (u <= 0 || u >= 1) continue;
            ring(q, R * (1.65f - 0.55f * u), H * 1.1f * u, 0.07f * R * (1 - u), 0.95f * (1 - u), 0.05f * R, 9, time * 0.5f);
        }
        q.puddle(0, 0.03f, 0, R * 1.9f * out(k * 3) * fade, 0.95f);
    }

    /** Кличе виводок: довкола набрякають калюжі, до кожної тягнеться пуповина. */
    static void call(Pen q, float k, float R, float time, int seed) {
        float open = out(k * 2.4f), fade = 1 - ease((k - 0.65f) / 0.35f);
        for (int i = 0; i < 7; i++) {
            int id = i;
            float w = i * TAU / 7 + seed, far = R * (2 + 0.7f * hash(i, seed)), x = cos(w) * far, z = sin(w) * far, on = clamp(k * 5 - 0.4f * (i % 4)) * fade;
            q.puddle(x, 0.03f, z, R * 0.75f * on, 0.96f);
            q.orb(x, 0.1f + 0.2f * R * on, z, 0.3f * R * on * (1 + 0.16f * sin(time * 0.9f + i * 2)), 0.95f);
            line(q, 11, 0.06f * R * fade, LEAF, 0.95f, 0.95f, (t, o) -> {
                float v = t * open;
                set(o, x * v + 0.1f * sin(t * 7 + time * 0.4f + id), 0.06f + R * 0.85f * sin(PI * t) * fade, z * v);
            });
        }
    }

    /** Дві стихії зливаються: кожна малює свій бік цього вузла. */
    static void blend(Pen q, int side, float k, float R, float H, float time, int seed) {
        float in = ease(k / 0.42f), burst = out((k - 0.42f) / 0.58f), f = 1 - ease((k - 0.55f) / 0.45f);
        for (int j = 0; j < 3; j++) {
            float from = side * PI + j * TAU / 3 + seed;
            line(q, 21, 0.085f * R * f, LEAF, 0.97f, 0.97f, (t, o) -> {
                float w = from + t * 6 + k * 6, d = R * (2.4f * (1 - in) + 0.55f + 0.25f * sin(PI * t) + 1.5f * burst * t);
                set(o, cos(w) * d, H * (0.05f + 1.1f * t), sin(w) * d);
            });
        }
        if (burst <= 0) return;
        for (int i = 0; i < 9; i++) {
            float w = (i + 0.5f * side) * TAU / 9 + seed, a = hash(i + side * 9, seed) * 1.5f - 0.55f;
            line(q, 7, 0.1f * R * f, THORN, 0.97f, 0.8f, (t, o) -> {
                float d = R * (0.3f + 2.5f * burst * (0.25f + 0.75f * t));
                set(o, cos(w) * d * cos(a), H * 0.5f + d * sin(a), sin(w) * d * cos(a));
            });
        }
        ring(q, R * (0.5f + (side == 0 ? 3.1f : 2.3f) * burst), H * 0.5f, 0.07f * R * f, 0.95f * f, 0.09f * R, 9, time * 0.5f + side);
    }

    // ---- Власні навички ----

    static void own(Pen q, int what, float k, float R, float H, float time, int seed, float yaw) {
        float fade = 1 - k * k * k, open = out(k * 2.2f);
        switch (what) {
            case SCREAM -> { // крик: роззявлені роти котяться навсібіч
                for (int i = 0; i < 9; i++) {
                    float w = i * TAU / 9 + seed, far = R * (0.12f + 0.88f * out(k * 1.15f)), size = (0.4f + 1.1f * open) * fade, c = cos(w), s = sin(w), y = H * 0.45f + 0.62f * size + 0.18f * sin(time * 0.7f + i);
                    line(q, 19, 0.075f * size, EVEN, 0.97f, 0.97f, (t, o) -> { // рот
                        float a = t * TAU, b = cos(a) * 0.42f * size, u = sin(a) * 0.72f * size * (1 + 0.08f * sin(time * 2));
                        set(o, c * far - s * b, y + u - 0.2f * size, s * far + c * b);
                    });
                    for (int e = -1; e <= 1; e += 2) q.drop(c * far - s * e * 0.36f * size, y + 0.85f * size, s * far + c * e * 0.36f * size, 0.17f * size, 0.98f);
                    line(q, 9, 0.12f * size, THORN, 0.9f, 0.2f, (t, o) -> set(o, c * far * (1 - 0.3f * t), y + 0.9f * size + 0.3f * t * sin(time * 0.5f + t * 6), s * far * (1 - 0.3f * t)));
                }
                for (int j = 0; j < 3; j++) ring(q, R * out(clamp(k * 1.5f - j * 0.16f)), 0.1f + 0.35f * j, 0.07f * fade, 0.9f * fade, 0.12f, 14, time + j);
            }
            case MOUTH -> { // чужий голос: із землі на стеблі виростає рот і говорить
                float up = out(k * 5) * (1 - ease((k - 0.78f) / 0.22f)), w = yaw + seed, c = cos(w), s = sin(w), tall = 1.15f * R * up, say = up * (0.25f + 0.75f * Math.abs(sin(time * 0.62f)) * clamp((0.86f - k) * 8)), wide = 0.44f * R * up, high = 0.34f * R * say;
                q.puddle(0, 0.03f, 0, 0.5f * R * up, 0.95f);
                for (int i = 0; i < 3; i++) { // стебло звите з трьох пасом
                    float at = i * TAU / 3;
                    line(q, 12, 0.085f * R * up, EVEN, 0.97f, 0.97f, (t, o) -> {
                        float a = at + t * 5 + time * 0.12f, d = R * (0.24f * (1 - t) + 0.05f);
                        set(o, cos(a) * d + 0.1f * R * sin(time * 0.2f + t * 2) * t, tall * t * 0.86f, sin(a) * d);
                    });
                }
                float bx = 0.1f * R * sin(time * 0.2f + 2), by = tall, bz = 0;
                for (int lip = -1; lip <= 1; lip += 2) { // губи: верхня з вигином, нижня повніша
                    int side = lip;
                    line(q, 15, (side > 0 ? 0.085f : 0.1f) * R * up, EVEN, 0.98f, 0.98f, (t, o) -> {
                        float a = (t - 0.5f) * 2, in = 1 - a * a, h = side * (0.05f * R * up + high * in) + (side > 0 ? 0.05f * R * up * (1 - in) - 0.045f * R * up * (float) Math.exp(-a * a * 30) : 0), out = 0.13f * R * in * up;
                        set(o, bx - s * a * wide + c * out, by + h, bz + c * a * wide + s * out);
                    });
                    for (int i = 0; i < 5; i++) { // зуби
                        float a = (i - 2) * 0.32f, in = 1 - a * a, len = 0.15f * R * say * (1 - 0.25f * Math.abs(i - 2));
                        line(q, 4, 0.032f * R * up, THORN, 0.95f, 0.95f, (t, o) -> set(o, bx - s * a * wide + c * 0.1f * R * in, by + side * (high * in - len * t), bz + c * a * wide + s * 0.1f * R * in));
                    }
                }
                for (int j = 0; j < 4; j++) { // звук котиться вперед колами
                    float u = (k * 2.6f + j * 0.25f) % 1, far = R * (0.35f + 2.6f * u), r = R * (0.2f + 0.75f * u);
                    if (k > 0.8f) break;
                    line(q, 25, 0.035f * R * (1 - u) * up, EVEN, 0.85f * (1 - u), 0.85f * (1 - u), (t, o) -> {
                        float a = t * TAU, rr = r * (1 + 0.09f * sin(a * 6 + time));
                        set(o, bx + c * far - s * cos(a) * rr, by + sin(a) * rr, bz + s * far + c * cos(a) * rr);
                    });
                }
            }
            case SHROUD -> { // саван: смуги тканини кружляють і ховають
                float on = clamp(k * 6) * clamp((1 - k) * 6);
                for (int i = 0; i < 11; i++) {
                    int id = i;
                    float from = i * TAU / 11 + time * 0.09f * (i % 2 == 0 ? 1 : -0.7f);
                    line(q, 13, 0.16f * on, LEAF, 0.85f * on, 0.6f * on, (t, o) -> {
                        float w = from + t * 1.1f + 0.2f * sin(time * 0.1f + id), d = R * (1.05f + 0.22f * sin(t * 5 + time * 0.13f + id));
                        set(o, cos(w) * d, H * 1.2f * t, sin(w) * d);
                    });
                }
                q.puddle(0, 0.03f, 0, R * 1.6f * on, 0.95f);
            }
            case CRATER -> {
                float up = out(k * 4) * (1 - ease((k - 0.62f) / 0.38f));
                for (int ringOf = 0; ringOf < 2; ringOf++) {
                    int n = ringOf == 0 ? 11 : 15;
                    float base = R * (ringOf == 0 ? 0.42f : 0.8f);
                    for (int i = 0; i < n; i++) {
                        float w = (i + 0.5f * hash(i, seed + ringOf)) * TAU / n, tall = R * (0.14f + 0.16f * hash(i, seed + 3)) * up, near = base * (0.9f + 0.25f * hash(i, seed + 4));
                        line(q, 5, 0.055f * R * (0.4f + 0.6f * up), THORN, 0.98f, 0.98f, (t, o) -> {
                            float d = near + 0.17f * R * t * up;
                            set(o, cos(w) * d, tall * t - 0.05f, sin(w) * d);
                        });
                    }
                }
                cracks(q, 13, R * 1.15f, out(k * 3), 0.022f * R * fade, 0.95f, seed);
                for (int i = 0; i < 20; i++) {
                    float w = i * 2.4f, d = R * (0.25f + 0.85f * open * hash(i, seed + 6));
                    q.drop(cos(w) * d, R * 0.55f * (0.4f + hash(i, seed + 7)) * 4 * k * (1 - k) + 0.05f, sin(w) * d, 0.09f * fade, 0.96f);
                }
            }
            case ROSES -> { // чорні троянди розквітають і осипаються
                for (int i = 0; i < 15; i++) {
                    float d = R * (float) Math.sqrt((i + 0.6f) / 15), w = i * 2.39996f + seed, x = cos(w) * d, z = sin(w) * d, grow = ease(k * 4.5f - 0.7f * d / R), wilt = ease((k - 0.62f) / 0.38f), tall = (0.55f + 0.45f * hash(i, seed)) * grow * (1 - 0.6f * wilt), lean = 0.25f * (hash(i, seed + 1) - 0.5f) + 0.5f * wilt;
                    if (grow <= 0.03f) continue;
                    line(q, 7, 0.035f * (1 - 0.5f * wilt), EVEN, 0.97f, 0.97f, (t, o) -> set(o, x + lean * t * t, tall * t, z + 0.1f * sin(t * 3 + w)));
                    float hx = x + lean, hy = tall, hz = z + 0.1f * sin(3 + w), bloom = ease(k * 4 - 1 - 0.6f * d / R) * (1 - wilt);
                    for (int j = 0; j < 7; j++) {
                        float a = j * 2.4f + w, size = (0.15f + 0.035f * j) * (0.35f + 0.65f * bloom);
                        line(q, 5, 0.11f * (0.4f + 0.6f * bloom) * (1 - wilt), LEAF, 0.97f, 0.97f, (t, o) -> set(o, hx + cos(a) * size * sin(t * 2.1f) * 1.7f, hy + size * 1.25f * t * (1.5f - 0.8f * bloom), hz + sin(a) * size * sin(t * 2.1f) * 1.7f));
                    }
                    if (wilt > 0) for (int j = 0; j < 3; j++) {
                        float u = clamp(wilt * 1.3f - 0.15f * j);
                        q.drop(hx + 0.35f * sin(u * 5 + j * 2 + w), hy * (1 - u) + 0.04f, hz + 0.3f * cos(u * 4 + j), 0.05f * (1 - u), 0.95f);
                    }
                }
            }
            case RIFT -> { // розрив: двоє країв розходяться й змикаються
                float wide = R * 0.75f * sin(PI * clamp(k * 1.04f)), c = cos(yaw), s = sin(yaw), tall = H * 1.25f;
                for (int side = -1; side <= 1; side += 2) for (int j = 0; j < 3; j++) {
                    float go = side * (1 + 0.32f * j), thin = 1 - 0.3f * j;
                    int id = j;
                    line(q, 17, 0.085f * thin * (0.35f + 0.65f * fade), LEAF, 0.97f, 0.97f, (t, o) -> {
                        float b = go * wide * sin(PI * t) + 0.05f * sin(t * 15 + time * 0.8f + id) * sin(PI * t);
                        set(o, c * b, tall * t + 0.02f, s * b);
                    });
                }
                for (int i = 0; i < 16; i++) {
                    float u = hash(i, seed) + k * 1.5f, side = i % 2 == 0 ? 1 : -1;
                    u -= (int) u;
                    float b = side * (wide + 0.9f * u), y = tall * hash(i, seed + 1);
                    q.drop(c * b - s * 0.3f * (hash(i, 4) - 0.5f), y, s * b + c * 0.3f * (hash(i, 4) - 0.5f), 0.05f * (1 - u) * fade, 0.95f);
                }
            }
            case UNCHAIN -> { // ланцюги довкола тіла рвуться
                float torn = 1 - clamp((k - 0.26f) / 0.74f), snap = 1 - torn * torn;
                for (int j = 0; j < 3; j++) for (int i = 0; i < 12; i++) {
                    float w = i * TAU / 12 + j * 0.26f + seed, tilt = 0.35f * (j - 1), d = R * (0.8f - 0.12f * ease(k * 4) * (1 - snap) + 2.4f * snap * (0.6f + 0.6f * hash(i + j * 12, seed))), y = H * (0.28f + 0.26f * j) + tilt * R * 0.5f * cos(w) + 1.5f * snap * (0.4f - snap) * hash(i, j + 3), spin = i % 2 * PI / 2 + snap * 7 * hash(i, 5), size = 0.13f * R * (1 - 0.7f * snap);
                    line(q, 11, 0.032f * R * (1 - snap), EVEN, 0.97f, 0.97f, (t, o) -> { // ланка
                        float a = t * TAU, u = cos(a) * size * 1.5f, v = sin(a) * size;
                        set(o, cos(w) * d - sin(w) * u + cos(w) * v * cos(spin), Math.max(0.03f, y + v * sin(spin)), sin(w) * d + cos(w) * u + sin(w) * v * cos(spin));
                    });
                }
                if (snap > 0) for (int i = 0; i < 12; i++) {
                    float w = i * TAU / 12 + seed;
                    line(q, 6, 0.055f * R * (1 - snap), THORN, 0.97f, 0.5f, (t, o) -> set(o, cos(w) * R * 0.5f, 0.05f + H * 1.5f * snap * t, sin(w) * R * 0.5f));
                }
            }
            case SOULS -> { // душі злітаються до господаря
                for (int i = 0; i < 12; i++) {
                    int id = i;
                    float u = clamp(k * 1.6f - 0.6f * hash(i, seed)), from = i * 2.4f + seed, far = R * (0.55f + 0.45f * hash(i, seed + 1));
                    if (u <= 0 || u >= 1) continue;
                    line(q, 11, 0.1f * sin(PI * u), THORN, 0.95f, 0.25f, (t, o) -> {
                        float v = Math.max(0, u - 0.3f * t), w = from + v * 3.4f, d = far * (1 - ease(v)) + 0.15f;
                        set(o, cos(w) * d, H * (0.25f + 0.4f * v) + 0.9f * sin(PI * v) * (0.5f + 0.5f * hash(id, 8)) + 0.08f * sin(t * 8 + time * 0.5f), sin(w) * d);
                    });
                }
                q.orb(0, H * 0.62f, 0, 0.2f * ease(k * 2 - 0.5f) * fade, 0.95f);
            }
            case MOON -> { // велетенський серп обходить повне коло
                float a = seed + 7.2f * ease(k * 1.25f), f = clamp((1 - k) * 4);
                line(q, 31, 0.42f * f, LEAF, 0.98f, 0.98f, (t, o) -> {
                    float w = a - 2.6f * (1 - t), d = R * (0.55f + 0.42f * sin(PI * (0.15f + 0.8f * t)));
                    set(o, cos(w) * d, H * 0.55f + 0.25f * sin(w), sin(w) * d);
                });
                line(q, 31, 0.13f * f, LEAF, 0.98f, 0.98f, (t, o) -> {
                    float w = a - 2.4f * (1 - t) + 0.08f, d = R * (0.78f + 0.24f * sin(PI * (0.15f + 0.8f * t)));
                    set(o, cos(w) * d, H * 0.55f + 0.25f * sin(w), sin(w) * d);
                });
                for (int j = 0; j < 3; j++) {
                    float late = j * 0.5f;
                    line(q, 25, 0.075f * f, LEAF, 0.8f, 0.1f, (t, o) -> {
                        float w = a - 2.2f - late * 0.3f - 2.4f * t, d = R * (0.62f + 0.14f * late * 2);
                        set(o, cos(w) * d, H * (0.4f + 0.2f * late) + 0.2f * sin(w), sin(w) * d);
                    });
                }
            }
            case TWIN -> { // тінь відривається від господаря
                for (int s = -1; s <= 1; s += 2) {
                    int side = s;
                    float gap = side * 0.75f * R * ease(k * 1.8f);
                    for (int i = 0; i < 6; i++) {
                        float from = i * TAU / 6;
                        line(q, 11, 0.085f * fade, LEAF, 0.95f, 0.8f, (t, o) -> {
                            float w = from + side * (t * 2.6f + k * 3), d = R * (0.55f + 0.12f * sin(t * 6));
                            set(o, cos(w) * d - sin(yaw) * gap, H * 1.05f * t * open, sin(w) * d + cos(yaw) * gap);
                        });
                    }
                }
            }
            case MASTER -> { // скільки ступенів у навички, стільки крапель зривається з пояса; велика ще й розкриває корону
                int n = seed % 10;
                boolean great = seed >= 10;
                for (int i = 0; i < n; i++) {
                    float from = i * TAU / n + yaw + k * 5.2f, far = 0.55f + 0.95f * open, y = H * 0.36f + 0.5f * sin(PI * k);
                    line(q, 9, 0.05f * fade, THORN, 0.96f, 0.3f, (t, o) -> {
                        float w = from - 0.9f * t;
                        set(o, cos(w) * far * (1 - 0.18f * t), y - 0.28f * t * k, sin(w) * far * (1 - 0.18f * t));
                    });
                    q.drop(cos(from) * far, y, sin(from) * far, 0.085f * fade, 0.98f);
                }
                if (great) for (int i = 0; i < 9; i++) {
                    float w = i * TAU / 9 + k * 1.4f, up = H * (0.5f + 0.95f * open);
                    line(q, 10, 0.075f * fade, THORN, 0.98f, 0.5f, (t, o) -> {
                        float d = 0.5f + 0.55f * open + 0.35f * t * t;
                        set(o, cos(w + 0.5f * t) * d, 0.05f + up * t, sin(w + 0.5f * t) * d);
                    });
                }
            }
            case BREW -> { // пляшка розбилася: корона бризок, а над нею бульбашки
                float R0 = R * out(k * 2.6f);
                for (int i = 0; i < 14; i++) {
                    int id = i;
                    float w = i * TAU / 14 + hash(i, seed), far = R0 * (0.6f + 0.45f * hash(i, seed + 1)), tall = 0.9f * (0.5f + 0.7f * hash(i, seed + 2));
                    line(q, 8, 0.1f * fade, THORN, 0.96f, 0.5f, (t, o) -> set(o, cos(w) * far * (0.35f + 0.65f * t), 0.05f + tall * sin(PI * clamp(k * 1.5f)) * (1 - t) * (1 + 0.1f * sin(time + id)), sin(w) * far * (0.35f + 0.65f * t)));
                }
                for (int i = 0; i < 12; i++) {
                    float u = clamp(k * 1.5f - 0.5f * hash(i, seed + 4)), w = hash(i, seed + 5) * TAU, d = R0 * hash(i, seed + 6) * 0.8f;
                    q.drop(cos(w) * d, 0.15f + 1.5f * u, sin(w) * d, 0.09f * (1 - u) * (0.5f + hash(i, seed + 7)), 0.92f);
                }
                q.puddle(0, 0.05f, 0, R0 * 0.55f * fade, 0.8f * fade);
            }
            default -> {
            }
        }
    }
}
