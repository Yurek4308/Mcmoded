package ua.shadowself.client;

/** Опудало: жердина з перекладиною, стара свита, мішок із вирізаним обличчям, капелюх і солома з усіх дірок. Чиста математика. */
final class Scare extends Brush {
    static final class Skin extends Hide {
        private static final Sheet SHEET = new Sheet();
        static final Box POLE = SHEET.box(-1, 0, -1, 2, 30, 2), BAR = SHEET.box(-10, -1, -1, 20, 2, 2), COAT = SHEET.box(-5, -13, -3, 10, 14, 6), SKIRT = SHEET.box(-5.5f, -8, -3.5f, 11, 8, 7), SLEEVE = SHEET.box(-2.5f, -10, -2.5f, 5, 10, 5), CUFF = SHEET.box(-3, -3, -3, 6, 4, 6);
        static final Box HEAD = SHEET.box(-4, 0, -4, 8, 8, 8), TIE = SHEET.box(-4.5f, -1.5f, -4.5f, 9, 2, 9), BRIM = SHEET.box(-7.5f, 0, -7.5f, 15, 1, 15), CROWN = SHEET.box(-4.5f, 0, -4.5f, 9, 5, 9), TIP = SHEET.box(-3, 0, -3, 6, 4, 6);
        static final Box TUFT = SHEET.box(-2.5f, -6, -2.5f, 5, 6, 5), SCARF = SHEET.box(-5, -2, -5, 10, 3, 10), END = SHEET.box(-1.5f, -9, -0.5f, 3, 9, 1), PLAIN = SHEET.box(-4, -4, -4, 8, 8, 8);

        Skin() {
            super(STRAW);
            grain(PLAIN);
            flow(0);
        }

        /** Сукно в латках: нитка видна, краї латок світліші, подекуди дірка, крізь яку стирчить солома. */
        private int cloth(int u, int v, int f, int seed, float up) {
            float patch = hash(u / 4, v / 5, seed + f);
            boolean edge = patch > 0.62f && (u % 4 == 0 || v % 5 == 0);
            if (edge) return 5;
            if (hash(u, v, seed + f * 3) > 0.955f) return PLATE + 2;
            int base = Math.round(1.1f + 1.3f * up + (patch > 0.62f ? 1.2f : 0) + 0.7f * hash(u, v / 2, seed + 1));
            return Math.max(0, Math.min(4, base - ((u + v) % 2 == 0 ? 0 : 1)));
        }

        private int sack(int u, int v, int f, float up) {
            return hash(u, v, f + 31) > 0.9f ? PLATE + 3 : (u + v * 2) % 3 == 0 ? PLATE : up > 0.7f ? PLATE + 2 : PLATE + 1;
        }

        private int straw(int u, int v, int seed) {
            float k = hash(u, v / 4, seed);
            return k > 0.8f ? PLATE + 3 : k > 0.4f ? PLATE + 2 : k > 0.15f ? PLATE + 1 : PLATE;
        }

        /** 0 - сумне, 1 - усміхнене: що ближче до хати, то ширше. */
        float grin, lit;

        @Override
        void flow(float time) {
            this.time = time;
            paint(POLE, (f, u, v, x, y, z) -> f >= TOP && f < FRONT ? 2 : hash(u, v / 6, f) > 0.6f ? 4 : v % 9 == 4 ? 1 : 3);
            paint(BAR, (f, u, v, x, y, z) -> hash(u / 6, v, f) > 0.6f ? 4 : 3);
            paint(COAT, (f, u, v, x, y, z) -> f == FRONT && Math.abs(x) < 0.9f ? v % 4 == 1 ? PLATE + 2 : 0 : cloth(u, v, f, 3, 0.25f + 0.05f * y + 0.5f));
            paint(SKIRT, (f, u, v, x, y, z) -> {
                if (f == TOP || f == BOTTOM) return -1;
                float hem = -7.6f + 4.2f * hash(u / 2, f, 17);
                return y < hem ? y > hem - 1.4f && u % 3 == 0 ? PLATE + 2 : -1 : y < hem + 1 ? 0 : cloth(u, v, f, 9, 0.3f);
            });
            paint(SLEEVE, (f, u, v, x, y, z) -> cloth(u, v, f, 21, 0.5f));
            paint(CUFF, (f, u, v, x, y, z) -> {
                if (f == TOP || f == BOTTOM) return f == TOP ? -1 : straw(u, v, 5);
                float hem = -2.8f + 2.2f * hash(u, f, 23);
                return y < hem ? -1 : y < hem + 0.9f ? 5 : cloth(u, v, f, 25, 0.6f);
            });
            paint(HEAD, (f, u, v, x, y, z) -> {
                if (f == TOP || f == BOTTOM) return sack(u, v, f, 1);
                if (f != FRONT) return u == 4 && v % 2 == 0 && f == BACK ? 1 : sack(u, v, f, y / 8);
                // Праве око - діра, з якої хтось дивиться; ліве зашите навхрест. Рот розпоротий, і що ближче до хати, то ширше
                float ax = Math.abs(x);
                if (sq((x - 1.9f) / 1.5f) + sq((y - 5.1f) / 1.6f) < 1) return 0;
                if (x < -0.6f && x > -3.3f && y > 3.9f && y < 6.3f) return Math.abs(Math.abs(x + 1.95f) - Math.abs(y - 5.1f)) < 0.6f ? 1 : PLATE;
                if (x > 1 && x < 2.9f && y < 3.5f && hash(u, 3, 55) > 0.35f && y > 1.6f) return 1; // з діри натекло
                float mouth = 1.7f + 0.09f * x * x * grin, half = 0.45f + 0.95f * grin * Math.max(0.35f, 1 - ax * 0.17f);
                if (ax < 1.8f + 2.4f * grin && Math.abs(y - mouth) < half) return 0;
                if (ax < 2.1f + 2.4f * grin && Math.abs(y - mouth) < half + 0.6f) return u % 2 == 0 ? 1 : PLATE;
                return sack(u, v, f, y / 8);
            });
            paint(TIE, (f, u, v, x, y, z) -> f == TOP || f == BOTTOM ? -1 : v == 0 ? 4 : (u % 3 == 0 ? straw(u, v, 7) : -1));
            paint(BRIM, (f, u, v, x, y, z) -> {
                float r = x * x + z * z;
                if (f > RIGHT && f < FRONT) return r > 54 - 9 * hash(u / 2, v / 2, 41) ? -1 : r > 42 ? (u + v) % 2 == 0 ? 3 : 2 : (u + v) % 3 == 0 ? 1 : 2;
                return -1;
            });
            paint(CROWN, (f, u, v, x, y, z) -> f < TOP || f >= FRONT ? y < 1.6f ? PLATE : cloth(u, v, f, 33, 0.35f) : 2);
            paint(TIP, (f, u, v, x, y, z) -> cloth(u, v, f, 37, 0.5f));
            paint(TUFT, (f, u, v, x, y, z) -> {
                if (f == TOP) return PLATE;
                if (f == BOTTOM) return -1;
                return y < -5.8f + 3.6f * hash(u, f, 51) ? -1 : straw(u, v, f + 3);
            });
            paint(SCARF, (f, u, v, x, y, z) -> f == BOTTOM ? 2 : (u / 2 + v) % 2 == 0 ? GLOW + 2 : PLATE + 3);
            paint(END, (f, u, v, x, y, z) -> y < -8 + hash(u, 2, 3) ? -1 : (u + v / 2) % 2 == 0 ? GLOW + 2 : PLATE + 3);
        }
    }

    /** Замах, удар, крутиться, у повітрі, купа, паморочиться, б'ється, пірнає; скільки рядів пройшло. */
    float grin, wind, cut, whirl, air, heap, dizzy, fight, dive, spin, yaw, fork = -1;
    float[] stance = {1, 0, 0, 0, 0, 0};
    int kind, seed, row;
    boolean scarf;
    /** Де очі: туди лягає світло. Де шарф: його малюють своїм кольором. */
    float[] eyes = new float[3];
    final Cast wool = new Cast();

    Scare(float time) {
        super(Hide.FUR[Hide.STRAW], Hide.LIGHT[Hide.STRAW], Hide.STEEL[Hide.STRAW], Skin.PLAIN);
        this.time = time;
    }

    void draw(Cast cast, Drops drip) {
        c = cast;
        drops = drip;
        float w = smooth(wind) * (1 - cut), sway = 0.02f * sin(time * 0.045f + seed), flat = smooth(heap);
        float lean = 0.34f * stance[3] + sway * 0.6f + (kind == 0 ? -0.22f * w + 0.3f * cut : 0) + 0.14f * air * fight, side = sway + 0.26f * dizzy * sin(time * 0.24f), fore = 0.24f * dizzy * cos(time * 0.24f);
        float[] base = place(0, (-26 * dive) * P, 0, (lean + fore) * (1 - flat), side * (1 - flat), dive * time * 0.9f);
        float down = 21 * flat;
        if (flat < 0.6f) {
            for (int i = 0; i < 12; i += 4) if (flat > 0) base[i + 1] *= 1 - 0.9f * flat;
            box(Skin.POLE, base, 0, 0);
        }
        float[] top = mul(base, place(0, (22.5f - down) * P, 0, 0, 0.24f * flat, spin));
        if (flat > 0.02f) for (int i = 0; i < 12; i += 4) { // осідає купою ганчір'я
            top[i] *= 1 + 0.35f * flat;
            top[i + 1] *= 1 - 0.62f * flat;
            top[i + 2] *= 1 + 0.6f * flat;
        }
        box(Skin.COAT, top, 0.2f, 0);
        if (flat < 0.5f) { // жердина наскрізь, а крізь свиту лізуть гілки, мов ребра
            plain(top, -1, -4, -2.6f, 1, 9.5f, -0.6f, 3);
            for (int i = 0; i < 6; i++) {
                float q = i % 2 == 0 ? 1 : -1, y = -2.5f - 2.1f * (i / 2) * 1.5f;
                float[] b = mul(top, place(q * 2.2f * P, y * P, 2.6f * P, 0.15f * sin(i * 2.1f), 0, q * 0.25f));
                plain(b, -0.4f, -0.4f, 0, 0.4f, 0.4f, 2.6f, 3);
                b = mul(b, place(0, 0, 2.5f * P, 0.1f, 0, -q * 1.35f));
                plain(b, -0.32f, -0.32f, 0, 0.32f, 0.32f, 2.9f - 0.5f * (i / 2), 4);
            }
        }
        float flap = 0.08f * sin(time * 0.1f + seed) + 0.5f * whirl + 0.3f * air;
        for (int i = 0; i < 1; i++) {
            float[] s = mul(top, place(0, -11.5f * P, 0, 0, 0, 0));
            for (int r = 0; r < 12; r += 4) {
                s[r] *= 1 + 0.35f * flap;
                s[r + 2] *= 1 + 0.35f * flap;
            }
            box(Skin.SKIRT, s, 0.1f, THIN);
        }
        // Солома з-під свити
        for (int i = 0; i < 9; i++) {
            float a = i * TAU / 9 + 0.3f, l = 3 + 3 * hash(i, 1, seed);
            plain(mul(top, place(cos(a) * 3.6f * P, -12.5f * P, sin(a) * 2.2f * P, sin(a) * 0.35f, cos(a) * 0.35f, 0)), -0.25f, -l, -0.25f, 0.25f, 0.5f, 0.25f, Hide.PLATE + 1 + i % 3);
        }
        if (flat > 0.05f) for (int i = 0; i < 26; i++) { // купа соломи довкола
            float a = hash(i, 1, 7) * TAU, l = (7 + 8 * hash(i, 2, 7)) * flat, r = 3 * hash(i, 3, 7);
            plain(place(cos(a) * r * P, (0.6f + 2.6f * hash(i, 4, 7)) * P, sin(a) * r * P, PI / 2 - 0.16f - 0.25f * hash(i, 5, 7), 0, a), -0.3f, -l, -0.3f, 0.3f, 0, 0.3f, Hide.PLATE + i % 4);
        }
        for (int i = 0; i < 2; i++) arm(top, i, w, flat);
        // Голова: набік, на грудях або просто на тебе
        float nod = 0.62f * stance[1] + 0.12f * stance[0] - 0.35f * stance[4] - 0.1f * stance[5] + 0.5f * flat - (kind == 2 ? 0.4f * w : 0), tilt = 0.2f * stance[0] + 0.42f * stance[2] + 0.3f * stance[5] * (0.6f + 0.4f * sin(time * 0.12f)) + 0.03f * sin(time * 0.06f + seed) + 0.16f * fight * sin(time * 0.13f);
        float[] head = mul(top, place(0, 1.4f * P, 0.3f * P, nod, tilt, yaw * (1 - whirl)));
        if (flat < 0.6f) box(Skin.TIE, head, 0, THIN);
        for (int j = 0; j < 3; j++) { // мішок витягнувся й обвис
            head[j * 4] *= 1.06f;
            head[j * 4 + 1] *= 1.14f;
        }
        if (flat < 0.6f) {
            box(Skin.HEAD, head, 0, VEINS);
            if (grin > 0.25f) for (int k = 0; k < 2; k++) for (int q = -1; q <= 1; q++) { // замість зубів іржаві цвяхи
                float x = q * 2.3f, lift = 0.09f * x * x * grin + 1.7f, half = 0.5f + 0.8f * grin;
                teeth(head, x - 1.15f, x + 1.15f, k == 0 ? lift + half : lift - half, 4.15f, 3, (0.8f + 0.7f * grin) * (1 + 0.3f * Math.max(w, cut)), k == 0, k == 0 ? 5 : Hide.PLATE + 3, 50 + q + k * 5);
            }
            if (grin > 0.1f) plain(mul(head, place((1.9f + 0.25f * sin(time * 0.05f + seed)) * P, (5.1f + 0.2f * sin(time * 0.037f)) * P, 3.6f * P, 0, 0, 0)), -0.32f, -0.32f, 0, 0.32f, 0.32f, 0.6f, Hide.GLOW + 2);
            float[] noose = mul(top, place(0, 0.6f * P, 0.2f * P, 0.12f, 0.1f, 0)); // зашморг на шиї, кінець теліпається
            for (int i = 0; i < 10; i++) plain(mul(noose, place(0, 0, 0, 0, 0, i * TAU / 10)), -1.5f, -0.55f, 4.1f, 1.5f, 0.55f, 5, i % 2 == 0 ? Hide.PLATE + 2 : Hide.PLATE + 1);
            float[] rope = mul(noose, place(-2.4f * P, 0, 4.8f * P, 0, 0.06f * sin(time * 0.06f), 0));
            for (int i = 0; i < 5; i++) {
                plain(rope, -0.5f, -2, -0.5f, 0.5f, 0, 0.5f, i % 2 == 0 ? Hide.PLATE + 1 : Hide.PLATE + 2);
                rope = mul(rope, place(0, -1.9f * P, 0, 0.05f * sin(time * 0.07f - i), 0.07f * sin(time * 0.05f - i * 0.6f), 0));
            }
        }
        eyes = at(head, 0, 5 * P, 4.4f * P);
        float[] hat = flat < 0.6f ? mul(head, place(0, 7 * P, 0.2f * P, -0.1f + 0.05f * sin(time * 0.07f), 0.09f, 0.2f)) : place(1.5f * P, 4.6f * P, -1 * P, 0.16f, -0.14f, 0.7f); // з купи стирчить лише капелюх
        hat(hat);
        if (flat < 0.6f) for (int i = 0; i < 8; i++) { // солома з-під капелюха
            float a = i * TAU / 8 + 0.2f, l = 2.2f + 2.6f * hash(i, 3, seed);
            plain(mul(head, place(cos(a) * 4 * P, 7 * P, sin(a) * 4 * P, sin(a) * 0.3f, cos(a) * 0.3f, 0)), -0.25f, -l, -0.25f, 0.25f, 0.3f, 0.25f, Hide.PLATE + 1 + i % 3);
        }
        if (scarf) {
            Cast all = c;
            wool.clear();
            c = wool;
            box(Skin.SCARF, mul(head, place(0, 0.2f * P, 0, 0.05f, 0, 0)), 0, 0);
            soft(Skin.END, 1, 4, 0, THIN, y -> mul(top, place(2.6f * P, 1.4f * P, 3.4f * P, -0.12f + 0.03f * y * sin(time * 0.09f + y * 0.3f) - 0.25f * air, 0.1f, 0.15f)));
            c = all;
        }
        for (int i = 0; i < many(3 + Math.round(9 * Math.max(whirl, Math.max(cut, dizzy * 0.5f)))); i++) { // порохнява
            float t = wrap(time * (0.02f + 0.03f * whirl) + hash(i, 1, seed)), a = hash(i, 2, seed) * TAU + time * 0.3f * whirl, r = (6 + 16 * t * whirl) * P;
            drop(cos(a) * r, (26 - 24 * t) * P * (1 - 0.7f * flat), sin(a) * r, 0, 0.05f, 0, 0.55f * sin(t * PI), i % 2 == 0);
        }
    }

    private void hat(float[] m) {
        box(Skin.BRIM, m, 0, THIN);
        box(Skin.CROWN, mul(m, place(0, 0.6f * P, 0, 0, 0, 0)), 0, 0);
        box(Skin.TIP, mul(m, place(0.4f * P, 5 * P, -0.6f * P, -0.28f, 0.12f, 0)), 0, 0);
    }

    /** Самий капелюх на чиїйсь голові: нуль - верх шиї, вісь угору. */
    void worn(Cast cast) {
        c = cast;
        float[] m = place(0, 7.1f * P, 0, -0.08f + 0.02f * sin(time * 0.07f), 0.06f, 0);
        for (int i = 0; i < 3; i++) for (int k = 0; k < 3; k++) m[i * 4 + k] *= 1.12f;
        hat(m);
        for (int i = 0; i < 8; i++) {
            float a = i * TAU / 8 + 0.2f, l = 1.2f + 1.6f * hash(i, 3, 5);
            if (sin(a) > 0.5f) l *= 0.5f; // не на очі
            plain(place(cos(a) * 4.5f * P, 7.2f * P, sin(a) * 4.5f * P, sin(a) * 0.3f, cos(a) * 0.3f, 0), -0.25f, -l, -0.25f, 0.25f, 0.3f, 0.25f, Hide.PLATE + 1 + i % 3);
        }
    }

    private void arm(float[] top, int i, float w, float flat) {
        float s = i == 0 ? 1 : -1, sway = 0.05f * sin(time * 0.07f + i * 2 + seed);
        // Кут руки: 0 - убік, додатний - угору; forward - уперед
        float up = -0.05f + sway + (i == 1 ? 0.15f : -0.1f) * stance[0] - 0.95f * stance[1] + 0.95f * stance[4] + (i == 1 ? 1.1f + 0.35f * sin(time * 0.35f) : -0.5f) * stance[5] - 0.2f * stance[3] + 0.25f * fight * sin(time * 0.17f + i * PI), forward = (i == 1 ? 1.45f : 0.1f) * stance[2] + 0.5f * stance[3];
        up = up * (1 - whirl) + 0.08f * whirl;
        if (kind == 2) up += 1.05f * w + 0.75f * cut;
        if (kind == 0 && i == 1) {
            forward += -0.9f * w;
            up += 0.35f * w;
            if (fork >= 0) {
                forward = 1.5f;
                up = 0.05f;
            }
        }
        if (kind == 3) up += 1.2f * Math.max(w, dive);
        up += (-0.2f + 0.25f * s - up) * flat;
        forward *= 1 - whirl;
        float[] root = mul(top, place(s * 4.6f * P, -1.4f * P, 0, 0, 0, s * -forward));
        // Рукав висить на перекладині: вісь коробки вниз, тож повертаємо її вбік
        float[] m = mul(root, place(0, 0, 0, 0, s * (PI / 2 + up), 0));
        box(Skin.SLEEVE, m, 0.1f, THIN);
        float flap = 0.12f * sin(time * 0.13f + i) + 0.4f * air;
        float[] cuff = mul(m, place(0, -9.6f * P, 0, flap * 0.5f, 0, 0));
        box(Skin.CUFF, cuff, 0.1f, THIN);
        boolean flung = i == 1 && fork >= 0;
        box(Skin.TUFT, mul(cuff, place(0, -1.5f * P, 0, flap, 0, 0.4f)), flung ? -0.6f : 0, THIN);
        for (int k = 0; k < 5; k++) { // солом'яні пальці
            float a = (k - 2) * 0.27f, l = 8 + 4 * hash(k, i, 9), curl = 0.5f + 0.12f * sin(time * 0.06f + k * 1.9f) + 0.35f * Math.max(w, cut);
            float[] q = mul(cuff, place(a * 3.4f * P, -2.5f * P, 0, flap * 0.5f + 0.1f, a, 0));
            plain(q, -0.55f, -l * 0.5f, -0.55f, 0.55f, 0.5f, 0.55f, 3);
            q = mul(q, place(0, -l * 0.48f * P, 0, -curl, -a * 0.6f, 0));
            plain(q, -0.65f, -0.6f, -0.65f, 0.65f, 0.6f, 0.65f, 4);
            plain(q, -0.42f, -l * 0.42f, -0.42f, 0.42f, 0, 0.42f, 2);
            q = mul(q, place(0, -l * 0.4f * P, 0, -curl * 1.1f, 0, 0));
            plain(q, -0.28f, -l * 0.34f, -0.28f, 0.28f, 0, 0.28f, Hide.PLATE + 3);
        }
        if (i == 1 && (fight > 0.3f || fork >= 0)) {
            float far = fork < 0 ? 0 : fork * 16;
            float[] hand = mul(cuff, place(0, -5 * P, 0, 0, 0, 0));
            if (far > 2) { // мотузка із соломи
                int n = Math.max(3, Math.round(far / 9));
                float[] last = at(hand, 0, 0, 0);
                for (int k = 1; k <= n; k++) {
                    float t = k / (float) n, wave = 1.6f * sin(t * 9 - time * 1.1f) * sin(t * PI) * P;
                    float[] next = at(hand, wave, -far * t * P, wave * 0.6f);
                    plain(rod(last, next, last, 99, 0), -0.55f, -(float) Math.sqrt(sq(last[0] - next[0]) + sq(last[1] - next[1]) + sq(last[2] - next[2])) / P - 0.3f, -0.55f, 0.55f, 0, 0.55f, Hide.PLATE + 1 + k % 2);
                    last = next;
                }
            }
            float[] f = mul(hand, place(0, -far * P, 0, 0, 0, 0));
            plain(f, -0.6f, -12, -0.6f, 0.6f, 9, 0.6f, 4);
            plain(f, -3.4f, -13, -0.6f, 3.4f, -12, 0.6f, Hide.PLATE);
            for (int k = -1; k <= 1; k++) plain(f, k * 3 - 0.45f, -20, -0.45f, k * 3 + 0.45f, -12.5f, 0.45f, k == 0 ? Hide.PLATE + 3 : Hide.PLATE + 2);
        }
    }
}
