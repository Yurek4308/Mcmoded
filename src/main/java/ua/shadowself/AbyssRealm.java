package ua.shadowself;

/**
 * Чотири краї Безодні. Навколо пристані все фіолетове, як і було, а далі світ розходиться на боки:
 * на північ крижаний край, на схід квітучий, на південь попелястий, на захід лишається фіолетовий.
 * Чиста математика: ґрунт і трава беруть барву з місця, тому й давно відкриті острови стають собою без перебудови.
 */
public enum AbyssRealm {
    VIOLET(0, 0, 0x8450E2, 0x8A54EA, 0xA46EFF, 0xFFFFFF, 0xFFFFFF, 0xC6DEFF, 0xFF7E5C, 0xFFFFFF, 0x382066, 0x2C1758, 0x0B0519, 0x5A3C8C),
    ICE(0, -1, 0xACE0FF, 0xC4F0FF, 0x7CCCFF, 0xB4DEFF, 0xA8F2FF, 0xBCE8FF, 0x58A8FF, 0xA6E0FF, 0x2F6590, 0x1B4470, 0x06122A, 0x5CA8E0),
    BLOOM(1, 0, 0x74CE92, 0xFF9CCB, 0xFF82C2, 0xE6FFE8, 0xFFC4E6, 0xFFB4DC, 0xFF58A6, 0xFFC8DE, 0x7A4478, 0x542E62, 0x160A24, 0xC85A94),
    ASH(0, 1, 0xD8C8BA, 0xE8946A, 0xE07A48, 0xFFE2C6, 0xFFC27A, 0xCFC4BC, 0xFF7830, 0xFFA45C, 0x6A5650, 0x453638, 0x140C10, 0x9A5434);

    /** Де закінчується спільна фіолетова середина й де край уже зовсім свій. */
    public static final float NEAR = 215, DEEP = 290;
    public static final AbyssRealm[] ALL = values();
    /** Що фарбується: земля, трава, листя, камінь, жили, бліде листя, жарке листя, ліхтарі, далеч, небо внизу й угорі, пасма. */
    public static final int TURF = 0, GRASS = 1, LEAF = 2, STONE = 3, VEIN = 4, PALE = 5, EMBER = 6, LAMP = 7, FOG = 8, SKY = 9, TOP = 10, STRAND = 11;

    private final int dx, dz;
    private final int[] colors;

    AbyssRealm(int dx, int dz, int... colors) {
        this.dx = dx;
        this.dz = dz;
        this.colors = colors;
    }

    /** Скільки тут від кожного краю; разом завжди одиниця. */
    public static float[] weights(float x, float z) {
        float[] w = new float[ALL.length];
        float d = (float) Math.sqrt(x * x + z * z), far = Math.abs(x) > AbyssLand.FAR - 260 ? 0 : AbyssLand.smooth((d - NEAR) / (DEEP - NEAR));
        if (far <= 0) {
            w[0] = 1;
            return w;
        }
        // Межа не пряма лінія, а хвиля
        double turn = Math.atan2(z, x) + 0.16 * AbyssLand.noise(x / 130f, z / 130f, 77);
        float a = (float) Math.cos(turn), b = (float) Math.sin(turn), all = 0;
        for (AbyssRealm r : ALL) {
            float dot = r == VIOLET ? -a : a * r.dx + b * r.dz;
            all += w[r.ordinal()] = AbyssLand.smooth((dot - 0.655f) / 0.1f) + (dot > 0.7071f ? 1e-3f : 0);
        }
        for (int i = 0; i < w.length; i++) w[i] = w[i] / Math.max(1e-4f, all) * far;
        w[0] += 1 - far;
        return w;
    }

    /** Чий це край. */
    public static AbyssRealm at(double x, double z) {
        float[] w = weights((float) x, (float) z);
        int best = 0;
        for (int i = 1; i < w.length; i++) if (w[i] > w[best]) best = i;
        return ALL[best];
    }

    public int color(int what) {
        return colors[what];
    }

    /** Барва цього місця: на межі країв вона плавно переходить. */
    public static int color(int what, float x, float z) {
        return mix(what, weights(x, z));
    }

    public static int mix(int what, float[] w) {
        float r = 0, g = 0, b = 0;
        for (AbyssRealm k : ALL) {
            float q = w[k.ordinal()];
            if (q == 0) continue;
            int c = k.colors[what];
            r += q * (c >> 16 & 255);
            g += q * (c >> 8 & 255);
            b += q * (c & 255);
        }
        return Math.min(255, Math.round(r)) << 16 | Math.min(255, Math.round(g)) << 8 | Math.min(255, Math.round(b));
    }

    public String id() {
        return name().toLowerCase(java.util.Locale.ROOT);
    }
}
