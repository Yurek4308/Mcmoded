package ua.shadowself.client;

/** Квочка на каркасі ванільної курки, тільки вища за людину: сливове пір'я в кілька шарів, гребінь, що жевріє, і крила, під якими тепло. Чиста математика. */
final class Hen extends Brush {
    static final class Skin extends Hide {
        private static final Sheet SHEET = new Sheet();
        static final Box BODY = SHEET.box(-6.5f, -6, -9, 13, 12, 17), CHEST = SHEET.box(-5.5f, -5.5f, 0, 11, 11, 4), NECK = SHEET.box(-3.25f, -2, -3.25f, 6.5f, 11, 6.5f), RUFF = SHEET.box(-4.5f, -3, -4.5f, 9, 7, 9);
        static final Box HEAD = SHEET.box(-3, -1, -3, 6, 7, 6), BEAK = SHEET.box(-1.5f, 0, 0, 3, 1.5f, 4), JAW = SHEET.box(-1.25f, -1, 0, 2.5f, 1, 3), COMB = SHEET.box(-0.5f, 0, -4, 1, 5, 8), WATTLE = SHEET.box(-1, -4, -0.5f, 2, 4, 1);
        static final Box WING = SHEET.box(-0.75f, -12, -9, 1.5f, 13, 17), PLUME = SHEET.box(-2, 0, -0.5f, 4, 14, 1), THIGH = SHEET.box(-2.25f, -6, -2.5f, 4.5f, 7, 5), PLAIN = SHEET.box(-4, -4, -4, 8, 8, 8);
        /** Пташеня: пухнасте тільце, голова, крильце. */
        static final Box SMALL = SHEET.box(-2.5f, -2, -3, 5, 5, 6), DOWN = SHEET.box(-3, -2.5f, -3.5f, 6, 6, 7), POLL = SHEET.box(-2, 0, -2, 4, 4, 4), STUB = SHEET.box(-0.5f, -3, -2, 1, 3.5f, 4);

        Skin() {
            super(BROOD);
            grain(PLAIN);
            flow(0);
        }

        /** Пір'я черепицею: кожен ряд зсунутий на пів пера, кінчик світліший, під ним темний проміжок. */
        private int feathers(int a, int b, float up, int seed, float ember) {
            int row = Math.floorDiv(b, 3), at = Math.floorMod(a + (row % 2 == 0 ? 0 : 2), 4), in = Math.floorMod(b, 3);
            float tone = hash(Math.floorDiv(a + (row % 2 == 0 ? 0 : 2), 4), row, seed);
            if (in == 2) return at == 0 ? 0 : ember > 0 && sin(time * 0.06f + row * 0.9f + a * 0.3f) > 1 - ember ? GLOW : at == 2 ? 4 : 3;
            return at == 0 ? 0 : Math.max(0, Math.min(4, Math.round(0.6f + 1.7f * up + (tone - 0.5f) * 1.2f - (in == 0 ? 0.6f : 0))));
        }

        @Override
        void flow(float time) {
            this.time = time;
            paint(BODY, (f, u, v, x, y, z) -> f == FRONT ? 1 : f == BOTTOM ? 1 : feathers(f == BACK ? u : f == TOP ? u : u, v, f == TOP ? 0.95f : 0.3f + (y + 6) / 18, 2, 0.05f));
            paint(CHEST, (f, u, v, x, y, z) -> f == BACK || f == BOTTOM ? 1 : feathers(u, v, f == TOP ? 0.9f : 0.45f + (y + 5) / 20, 4, 0.14f));
            paint(NECK, (f, u, v, x, y, z) -> f == BOTTOM ? -1 : u % 2 == 0 && f != TOP ? hash(u, v / 2, f) > 0.72f ? 4 : 2 : 1);
            paint(RUFF, (f, u, v, x, y, z) -> { // комір із довгих пер, унизу зубцями
                if (f == BOTTOM || f == TOP) return f == TOP ? 2 : -1;
                float hem = -3 + 3.4f * hash(u, f, 31);
                return y < hem ? -1 : y < hem + 1.2f ? sin(time * 0.05f + u + f) > 0.55f ? GLOW : 4 : u % 2 == 0 ? 3 : hash(u, v, 32) > 0.5f ? 2 : 1;
            });
            paint(HEAD, (f, u, v, x, y, z) -> {
                if (f < TOP) { // велике розумне око збоку
                    float r = sq((z - 0.3f) / 1.5f) + sq((y - 2.6f) / 1.5f);
                    if (r < 0.22f) return 0;
                    if (r < 1) return y > 2.9f && z > 0.4f ? GLOW + 2 : GLOW + 1;
                    if (r < 1.9f) return 0;
                }
                return hash(u, v, f + 41) > 0.7f ? 3 : f == TOP ? 3 : 2;
            });
            paint(BEAK, (f, u, v, x, y, z) -> f == BOTTOM ? PLATE : f == TOP ? z > 3 ? PLATE + 1 : u == 1 ? PLATE + 3 : PLATE + 2 : f == FRONT ? PLATE + 1 : v == 0 ? PLATE + 2 : PLATE + 1);
            paint(JAW, (f, u, v, x, y, z) -> f == TOP ? GLOW : PLATE);
            paint(COMB, (f, u, v, x, y, z) -> {
                float tooth = 1.4f + 3.4f * Math.abs(sin((z + 4) * 0.62f)) * (1 - 0.05f * Math.abs(z));
                return f == TOP ? -1 : y > tooth ? -1 : y > tooth - 1.3f ? GLOW + 1 : hash(u, v, (int) (time * 0.05f)) > 0.75f ? GLOW + 1 : GLOW;
            });
            paint(WATTLE, (f, u, v, x, y, z) -> v == 3 && u == 0 && f >= FRONT ? -1 : v == 3 ? GLOW + 1 : GLOW);
            paint(WING, (f, u, v, x, y, z) -> {
                float t = (z + 9) / 17, hem = -12 + 7 * sq(1 - t) + 2.2f * hash(f < TOP ? u / 2 : v / 2, 3, 51); // довгі махові ззаду, короткі спереду
                if (f == BOTTOM || f == BACK && y < -2 || f == FRONT && y < -8) return -1;
                if (f == TOP) return 3;
                hem = -12 + 6.5f * t * t + 1.8f * hash(f < TOP ? u / 2 : 0, 3, 51);
                if (y < hem) return -1;
                if (y > -3.5f) return feathers(u, v, 0.7f, 6, 0);
                return u % 2 == 0 && f < TOP ? 0 : y < hem + 1.4f ? 5 : y < hem + 3 ? 4 : y > -6.5f ? 3 : 2;
            });
            paint(PLUME, (f, u, v, x, y, z) -> {
                float w = 2.1f * (float) Math.sqrt(Math.max(0, 1 - sq((y - 8) / 6.4f))) + (y < 8 ? 0.8f : 0);
                if (f < TOP || Math.abs(x) > w) return f < TOP && y < 9 ? 1 : -1;
                return Math.abs(x) < 0.6f ? 4 : Math.abs(x) > w - 0.9f ? y > 11 ? GLOW : 3 : 1;
            });
            paint(THIGH, (f, u, v, x, y, z) -> f == BOTTOM ? 0 : feathers(u, v, 0.4f, 8, 0));
            paint(SMALL, (f, u, v, x, y, z) -> hash(u, v, f + 61) > 0.6f ? 4 : 3);
            paint(DOWN, (f, u, v, x, y, z) -> hash(u, v, f + 62) > 0.62f ? hash(v, u, f) > 0.5f ? 5 : 4 : -1);
            paint(POLL, (f, u, v, x, y, z) -> f == FRONT && v == 1 && (u == 0 || u == 3) ? GLOW + 2 : f < TOP && v == 1 && u == (f == LEFT ? 0 : 3) ? GLOW + 1 : hash(u, v, f + 63) > 0.55f ? 5 : 4);
            paint(STUB, (f, u, v, x, y, z) -> f == BOTTOM || v == 3 && u % 2 == 0 && f < TOP ? -1 : v > 1 ? 5 : 3);
        }
    }

    /** Крок, розмах, біг; погляд; сіла; крила розведено; дзьобає; розлючена; махає; у повітрі; схилила голову; гребе. */
    float step, stride, run, yaw, pitch, sit, spread, peck, rage, flap, air, coo, scratch;
    /** Скільки малих зараз під крилами. */
    int under;
    int seed;

    Hen(float time) {
        super(Hide.FUR[Hide.BROOD], Hide.LIGHT[Hide.BROOD], Hide.STEEL[Hide.BROOD], Skin.PLAIN);
        this.time = time;
    }

    void draw(Cast cast, Drops drip) {
        c = cast;
        drops = drip;
        float breath = sin(time * (0.07f + 0.08f * rage) + seed), low = smooth(sit), walk = stride * (1 - low), beat = sin(time * 0.95f) * flap;
        float high = 18.5f - 10.2f * low + 0.7f * walk * Math.abs(sin(step)) + 1.6f * run * Math.abs(sin(step)) + 0.25f * breath + 0.8f * beat - 2.2f * rage * (1 - low);
        float lean = 0.16f * rage + 0.22f * run + 0.55f * peck * (1 - low) - 0.3f * air + 0.05f * walk * sin(step * 2);
        float[] root = place(0, high * P, 0, lean, 0.09f * walk * sin(step), 0.08f * walk * sin(step));
        // Тулуб дихає; на грудях окрема подушка пір'я
        box(Skin.BODY, root, 0.18f * breath + 0.35f * rage, VEINS);
        box(Skin.CHEST, mul(root, place(0, -0.3f * P, 7.6f * P, 0.12f - 0.05f * breath, 0, 0)), 0.2f * breath + 0.2f * rage, VEINS);
        for (int i = 0; i < 7; i++) { // хвіст віялом
            float a = i - 3, open = 0.17f + 0.13f * Math.max(rage, spread) + 0.02f * sin(time * 0.08f + i);
            float[] m = mul(root, place(a * 0.55f * P, 2.6f * P, (-7.4f - 0.25f * Math.abs(a)) * P, -0.62f + 0.35f * rage + 0.05f * sin(time * 0.06f + i * 0.7f) + 0.1f * Math.abs(a) * 0.4f, -a * open, 0));
            box(Skin.PLUME, m, 0, THIN | VEINS);
        }
        // Голова тримається на місці, поки тіло йде, і тоді наздоганяє: справжня курка
        float saw = wrap(step / PI), hold = walk * (saw < 0.72f ? mix(1.9f, -1.9f, saw / 0.72f) : mix(-1.9f, 1.9f, smooth((saw - 0.72f) / 0.28f)));
        float dip = clamp(peck), stretch = 1 - 0.25f * low - 0.3f * rage;
        float[] neck = mul(root, place(0, (3.4f - 1.2f * dip) * P, (6.6f + 1.5f * dip) * P, -lean + 0.28f + 0.55f * rage + 1.15f * dip + 0.06f * hold + 0.25f * run, 0.12f * coo, yaw * 0.35f));
        for (int r = 0; r < 12; r += 4) neck[r + 1] *= stretch;
        box(Skin.NECK, neck, 0.05f * breath, 0);
        box(Skin.RUFF, mul(neck, place(0, 1 * P, 0, 0, 0, 0)), 0.1f * breath + 0.9f * rage, THIN | VEINS);
        float[] top = at(neck, 0, 8 * P, 0), axis = place(top[0], top[1], top[2] + hold * P, pitch + 0.1f * dip * 6 - 0.12f * rage + 0.04f * breath, -0.45f * coo, yaw);
        box(Skin.HEAD, axis, 0, VEINS);
        float gape = 0.5f * rage * (0.7f + 0.3f * sin(time * 0.9f)) + 0.35f * coo * Math.max(0, sin(time * 0.5f));
        box(Skin.BEAK, mul(axis, place(0, 0.9f * P, 2.9f * P, 0.14f - 0.25f * gape, 0, 0)), 0, 0);
        box(Skin.JAW, mul(axis, place(0, 1 * P, 2.9f * P, 0.16f + gape, 0, 0)), 0, VEINS);
        box(Skin.COMB, mul(axis, place(0, 5.6f * P, 0.2f * P, -0.1f, 0.06f * sin(time * 0.21f) + 0.1f * walk * sin(step), 0)), 0.1f * rage, BRIGHT | VEINS | THIN);
        for (int s = -1; s <= 1; s += 2) box(Skin.WATTLE, mul(axis, place(s * 1.2f * P, 0.2f * P, 3.1f * P, -0.1f + 0.3f * walk * sin(step * 2) - 0.2f * dip, s * (0.12f + 0.08f * sin(time * 0.17f + s)), 0)), 0, VEINS);
        // Крила: складені до боків, розведені накривають малих, у люті б'ють
        for (int s = -1; s <= 1; s += 2) {
            float out = Math.max(Math.max(0.14f + 0.03f * breath, 0.95f * low * (0.35f + 0.65f * spread)), Math.max(1.15f * spread * (1 - low), 0.75f * rage)) + 0.65f * beat + 0.9f * air;
            float[] m = mul(root, place(s * 6.7f * P, 4.6f * P, -0.5f * P, 0.1f + 0.3f * rage - 0.12f * low, s * out, -s * (0.05f + 0.25f * Math.max(rage, spread * (1 - low)))));
            box(Skin.WING, m, 0, THIN);
            if (under > 0) for (int i = 0; i < Math.min(3, (under + (s > 0 ? 1 : 0)) / 2); i++) { // з-під крил блимають оченята
                float wink = (time * 0.7f + i * 37 + s * 19 + seed) % 90;
                if (wink < 6) continue;
                float[] e = mul(root, place(s * 7.4f * P, (-4.6f + 0.6f * sin(time * 0.1f + i * 2)) * P, (-5 + 4.4f * i) * P, 0, 0, s * PI / 2));
                for (int k = -1; k <= 1; k += 2) plain(e, k * 0.95f - 0.45f, -0.5f, 0, k * 0.95f + 0.45f, 0.5f, 0.3f, Hide.GLOW + 2);
            }
        }
        for (int s = -1; s <= 1; s += 2) shank(root, s, walk, low);
        int n = many(6);
        for (int i = 0; i < n; i++) { // пір'їни-краплі
            float t = wrap(time * (0.013f + 0.008f * hash(i, 2, 3)) + hash(i, 1, seed)), fall = Math.max(0, t - 0.3f) * 26;
            float[] q = at(root, (hash(i, 5, seed) - 0.5f) * 14 * P, -5 * P, (hash(i, 6, seed) - 0.6f) * 15 * P);
            float y = q[1] - fall * 0.028f;
            if (y > 0.04f) drop(q[0] + 0.05f * sin(fall * 0.4f + i), y, q[2], 0.05f * cos(fall * 0.4f + i), 0.05f, 0, 0.6f * smooth(t * 5) * (1 - t * 0.5f), i % 3 == 0);
        }
    }

    private void shank(float[] root, int s, float walk, float low) {
        float ph = step + (s > 0 ? 0 : PI), lift = Math.max(0, cos(ph)) * walk * (4.5f + 2 * run), go = sin(ph) * walk * (5.5f + 4 * run), claw = scratch * (s > 0 ? 1 : 0);
        float[] hip = at(root, s * 3.3f * P, -5 * P, 0.5f * P), foot = {s * 3.6f * P, (0.6f + lift) * P, hip[2] + (go + 1) * P};
        if (claw > 0) {
            float w = time * 0.55f;
            foot = mix(foot, new float[]{s * 3.8f * P, (0.6f + 3.2f * Math.max(0, cos(w))) * P, hip[2] + (1 - 6 * sin(w)) * P}, claw);
        }
        foot = mix(foot, new float[]{s * 3.8f * P, hip[1] - 9 * P, hip[2] - 4 * P}, air);
        foot = mix(foot, new float[]{s * 3.6f * P, 0.6f * P, hip[2] + 5 * P}, low);
        float[] k = bend(new float[]{hip[1], hip[2]}, new float[]{foot[1], foot[2]}, 6.5f * P, 7.5f * P, 1), knee = {(hip[0] + foot[0]) / 2, k[0], k[1]};
        box(Skin.THIGH, rod(hip, knee, hip, 6.5f * P, 0), 0, 0);
        float[] m = rod(knee, foot, knee, 7.5f * P, 0);
        slab(m, -0.9f, -7.5f, -0.9f, 0.9f, 0.5f, 0.9f, 5);
        float curl = 0.9f * lift / 5 + 0.8f * air;
        for (int t = -1; t <= 2; t++) { // три пальці вперед, один назад
            boolean heel = t == 2;
            float[] a = place(foot[0], foot[1], foot[2], heel ? 0 : curl * 0.7f, 0, heel ? PI : t * 0.45f + s * 0.08f);
            plain(a, -0.6f, -0.6f, -0.4f, 0.6f, 0.5f, heel ? 2.6f : 4, Hide.PLATE + 1);
            plain(mul(a, place(0, 0, (heel ? 2.5f : 3.9f) * P, 0.35f + curl, 0, 0)), -0.4f, -0.55f, 0, 0.4f, 0.3f, 1.8f, Hide.PLATE + 3);
        }
    }
}
