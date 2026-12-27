package ua.shadowself.client;

/** Журавель із лічилки: єдиний світлий птах у Безодні. Стоїть на одній нозі, кланяється й танцює. Чиста математика. */
final class Crane extends Brush {
    static final class Skin extends Hide {
        private static final Sheet SHEET = new Sheet();
        static final Box BODY = SHEET.box(-2.5f, -2.5f, -4.5f, 5, 5, 9), RUMP = SHEET.box(-2, -2, -8.5f, 4, 4, 4);
        static final Box NECK = SHEET.box(-1, 0, -1, 2, 13, 2), HEAD = SHEET.box(-1.25f, -1, -1.25f, 2.5f, 2.5f, 3.5f), BEAK = SHEET.box(-0.5f, -0.6f, 2, 1, 1, 5);
        static final Box THIGH = SHEET.box(-0.75f, -5, -0.75f, 1.5f, 5, 1.5f), SHANK = SHEET.box(-0.5f, -7, -0.5f, 1, 7, 1), FOOT = SHEET.box(-1.5f, -0.4f, -0.5f, 3, 0.4f, 3);
        /** Крило: плече й перо. Лежить у площині XZ. */
        static final Box[] ARM = {SHEET.box(0, -0.5f, -4, 9, 1, 7), SHEET.box(-9, -0.5f, -4, 9, 1, 7)}, HAND = {SHEET.box(0, -0.4f, -4, 11, 0.8f, 6), SHEET.box(-11, -0.4f, -4, 11, 0.8f, 6)};
        static final Box SLAB = SHEET.box(-2, -2, -2, 4, 4, 4);

        Skin() {
            this(CRANE);
        }

        /** Та сама звірина в чужих кольорах: іграшка чи скакун каруселі. */
        Skin(int kind) {
            super(kind);
            grain(SLAB);
            paint(THIGH, (f, u, v, x, y, z) -> v < 3 ? 4 : PLATE + 1);
            paint(SHANK, (f, u, v, x, y, z) -> PLATE + (v % 3 == 0 ? 2 : 1));
            paint(FOOT, (f, u, v, x, y, z) -> f == TOP ? u % 2 == 0 ? PLATE + 1 : -1 : f == BOTTOM ? u % 2 == 0 ? PLATE : -1 : -1);
            paint(BEAK, (f, u, v, x, y, z) -> z > 5.5f ? PLATE : z > 3.5f ? PLATE + 1 : PLATE + 2);
            paint(RUMP, (f, u, v, x, y, z) -> z < -6.5f ? PLATE + (hash(u, v, f) > 0.5f ? 1 : 0) : 4);
            flow(0);
        }

        private int feather(int f, float along, float back, int u, int v, boolean end) {
            if (f != TOP && f != BOTTOM) return end && along > 0.3f ? PLATE : 4;
            boolean gap = back > 0.86f && u % 2 == 1; // кінці пер нарізно
            if (gap) return -1;
            if (end && along > 0.92f && back > 0.45f) return -1;
            float dark = (end ? 0.55f + 0.5f * along : 0.1f + 0.2f * along) + 0.45f * back - 0.35f;
            if (dark > 0.62f) return PLATE + (hash(u, v, 3) > 0.6f ? 2 : 1);
            if (dark > 0.5f) return GLOW + (sin(along * 6 + time * 0.08f) > 0.2f ? 1 : 0);
            return f == BOTTOM ? 3 : u % 2 == 0 ? 5 : 4;
        }

        @Override
        void flow(float time) {
            this.time = time;
            paint(BODY, (f, u, v, x, y, z) -> f == BOTTOM ? 3 : f == TOP ? 5 : 3 + Math.max(0, Math.min(2, Math.round(1.1f + (y + 1) * 0.5f + 0.7f * sin(z * 1.1f + y * 1.6f + time * 0.03f)))));
            paint(NECK, (f, u, v, x, y, z) -> y > 9 ? f == FRONT ? 5 : PLATE + 1 : y > 7.5f ? f == BACK ? 5 : PLATE + 2 : 4 + (hash(u, v, f) > 0.5f ? 1 : 0));
            paint(HEAD, (f, u, v, x, y, z) -> f == TOP && z > -0.5f ? GLOW + (sin(time * 0.07f) > 0 ? 2 : 1) : f < TOP && v == 1 && z > 0.4f && z < 1.4f ? GLOW + 1 : f < TOP && v == 2 ? PLATE + 1 : f == BOTTOM ? PLATE + 1 : 5);
            for (int s = 0; s < 2; s++) {
                paint(ARM[s], (f, u, v, x, y, z) -> feather(f, Math.abs(x) / 9, 1 - (z + 4) / 7, u, v, false));
                paint(HAND[s], (f, u, v, x, y, z) -> feather(f, Math.abs(x) / 11, 1 - (z + 4) / 6, u, v, true));
            }
        }
    }

    /** fly - від землі до повного польоту; bow - уклін; dance - танець; peck - п'є; one - стоїть на одній нозі. */
    float step, stride, fly, flap, bow, dance, peck, one, yaw, pitch, bank;
    /** Чистить пір'я; спить, сховавши голову; крила вшир - не підходь; чатує на рибу; сідає; розбігається. */
    float preen, sleep, show, fish, flare;
    int seed;

    Crane(float time) {
        super(Hide.FUR[Hide.CRANE], Hide.LIGHT[Hide.CRANE], Hide.STEEL[Hide.CRANE], Skin.SLAB);
        this.time = time;
    }

    void draw(Cast cast, Drops drip) {
        c = cast;
        drops = drip;
        float breath = sin(time * 0.06f + seed), beat = sin(flap), hop = dance * Math.max(0, sin(time * 0.28f)) * 3.5f, stand = 1 - fly;
        float quick = (time * 0.0213f + seed * 0.13f) % 1, stab = fish * (quick > 0.8f ? sin((quick - 0.8f) * 5 * PI) : 0); // стоїть-стоїть, і раптом - раз
        float[] root = place(0, (12.6f + 0.3f * Math.abs(sin(step)) * stride * stand + hop + fly * (1.2f - 1.4f * beat) - 1.2f * show - 1.4f * sleep) * P, 0,
                -0.32f * stand + 0.62f * bow * stand - 0.18f * dance + 0.05f * fly + 0.42f * show + 0.2f * fish + 0.3f * stab - 0.75f * flare, bank, 0);
        box(Skin.BODY, root, 0.06f * breath, 0);
        box(Skin.RUMP, mul(root, place(0, 0.6f * P, 0.4f * P, -0.12f + 0.3f * bow - 0.35f * dance, 0, 0)), 0, 0);
        // Шия вигнута літерою S; у польоті - пряма, як спис
        float low = Math.max(Math.max(bow, peck), Math.max(stab, 0.42f * fish + 0.25f * show)), back = Math.max(preen, sleep), nib = preen * 0.5f * sin(time * 0.5f), sway = 0.25f * dance * sin(time * 0.28f + 1);
        soft(Skin.NECK, 1, 5, 0, VEINS, y -> {
            float t = y / 13, s = stand * (1 - low * 0.7f);
            float ang = fly * 1.35f + stand * (0.75f * cos(t * 3.6f) * s + low * (1.0f + 0.9f * t) + 0.05f * breath) - 0.5f * dance * (1 - t);
            float zz = 3.8f + stand * (2.6f * sin(t * 3.1f) * s + low * 9.5f * t * (0.6f + 0.4f * t)) + fly * 12.2f * t - 2.2f * dance * t, yy = 1.5f + stand * (12.4f * t * (1 - low) + low * (3.4f * t - 13.5f * t * t)) + fly * 3 * t;
            float wrap = back * smooth(t);
            zz -= back * (7.4f * t * t + 1.5f * t);
            yy -= back * (5.4f * t * t);
            ang -= 1.1f * back * t;
            return mul(root, mul(place(((sway + yaw * 0.6f * stand * (1 - back)) * t * t * 4 + 3.2f * back * sin(t * PI * 0.8f)) * P, yy * P, zz * P, ang, 0, yaw * t * stand * (1 - back) + 2.2f * wrap), place(0, -y * P, 0, 0, 0, 0)));
        });
        float s = stand * (1 - low * 0.7f), top = 13;
        float zz = 3.8f + stand * (2.6f * sin(3.1f) * s + low * 9.5f) + fly * 12.2f - 2.2f * dance, yy = 1.5f + stand * (12.4f * (1 - low) - low * 10.1f) + fly * 3;
        zz -= 8.9f * back;
        yy -= 5.4f * back + 0.8f * nib;
        float[] head = mul(root, place(((sway + yaw * 0.6f * stand * (1 - back)) * 4 + 1.9f * back) * P, (yy + 0.4f) * P, zz * P, stand * (0.32f + 0.9f * low) + pitch * stand * (1 - back) - 0.45f * dance + 0.03f * breath + 0.55f * back + 0.25f * nib + 0.3f * flare, 0, yaw * stand * (1 - back) + 2.75f * back));
        box(Skin.HEAD, head, 0, VEINS);
        box(Skin.BEAK, head, 0, 0);
        wings(root, beat);
        for (int i = 0; i < 2; i++) {
            float side = i == 0 ? 1 : -1, gait = step + (i == 0 ? 0 : PI), swing = 0.55f * stride * sin(gait) * stand, fold = Math.max(0, 0.8f * stride * cos(gait)) * stand, tuck = i == 0 ? one * stand : 0, down = fly * (1 - flare);
            float[] hip = mul(root, place(side * 1.3f * P, -2 * P, -0.6f * P, 0.32f * stand - 0.62f * bow * stand + 0.18f * dance - swing + 1.35f * down - 0.5f * tuck - 0.42f * show - 0.2f * fish - 0.3f * stab + 0.3f * flare, 0, side * 0.05f));
            box(Skin.THIGH, hip, 0, 0);
            float[] shank = mul(hip, place(0, -4.8f * P, 0, fold + 0.06f * down + 1.9f * tuck, 0, 0));
            box(Skin.SHANK, shank, 0, 0);
            box(Skin.FOOT, mul(shank, place(0, -6.7f * P, 0, 0.9f * down + 0.9f * tuck, 0, 0)), 0, THIN);
        }
    }

    private void wings(float[] root, float beat) {
        float open = Math.max(Math.max(fly, show), Math.max(dance, Math.max(0.35f * bow, 0.22f * preen))), ease = smooth(open);
        for (int i = 0; i < 2; i++) {
            float side = i == 0 ? 1 : -1;
            // Складене крило лежить уздовж боку: плече назад, перо вниз до хвоста
            float up = fly * (0.15f + 0.75f * beat) + dance * (0.55f + 0.5f * sin(time * 0.28f)) * (1 - fly) + show * (0.5f + 0.42f * sin(time * 0.262f)) + 0.5f * flare, hand = fly * (0.55f * sin(flap - 0.9f)) + dance * 0.25f * (1 - fly);
            float shut = 1 - ease;
            float[] arm = mul(root, place(side * (2.4f + 0.5f * shut) * P, (1.9f - 0.9f * shut) * P, (1.5f + 2.2f * shut) * P, 1.5f * shut, side * (up * ease - 0.1f * shut), side * shut * 1.5f));
            box(Skin.ARM[i], arm, 0, VEINS | THIN);
            box(Skin.HAND[i], mul(arm, place(side * (8.8f * ease + 2.6f * shut) * P, side * 0.35f * shut * P, (0.6f * ease - 0.4f * shut) * P, 0, side * hand * ease, side * (0.1f * ease - 0.1f * shut))), 0, VEINS | THIN);
        }
    }
}
