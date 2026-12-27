package ua.shadowself.client;

import ua.shadowself.WhalePath;

/** Тіло кита-тіні: шість коробок на гнучкому хребті, що лежить уздовж його дороги. Чиста математика. */
class Whale extends Brush {
    /** Один піксель шкури - чверть блока. */
    static final float SIZE = 4;
    /** Верх спини над серединою. */
    static final float BACK = 6.5f * SIZE * P;

    private final double s;
    private final double[] here;
    private final float beat;

    /** s - місце на дорозі, time - у тіках. */
    Whale(double s, float time) {
        super(Hide.FUR[Hide.WHALE], Hide.LIGHT[Hide.WHALE], Hide.STEEL[Hide.WHALE], WhaleSkin.SLAB);
        this.s = s;
        this.time = time;
        here = WhalePath.at(s);
        beat = time * 0.055f;
    }

    /** Мале: пливе власним колом, тож дорога йому не потрібна. */
    Whale(float time) {
        this(0, time);
    }

    /** Хвиля хребтом: голова майже спокійна, хвіст розмахується. z - у блоках від середини. */
    static float wave(float z, float beat) {
        float k = Math.max(0, 3 - z) / 13;
        return (0.16f + 1.5f * k * k) * sin(beat + z * 0.23f);
    }

    /** Крапка хребта відносно середини кита, у блоках світу. */
    float[] spine(float z) {
        double[] p = WhalePath.at(s + z);
        return new float[]{(float) (p[0] - here[0]), (float) (p[1] - here[1]) + wave(z, beat), (float) (p[2] - here[2])};
    }

    /** Осі тіла на відстані z пікселів від середини. */
    float[] frame(float px) {
        float z = px * SIZE * P, e = 0.7f;
        float[] at = spine(z), a = spine(z - e), b = spine(z + e), f = {b[0] - a[0], b[1] - a[1], b[2] - a[2]};
        norm(f);
        // Крен у повороті: куди веде дорога, туди й нахил
        float[] l = spine(z - 7), r = spine(z + 7);
        float turn = (at[0] - l[0]) * (r[2] - at[2]) - (at[2] - l[2]) * (r[0] - at[0]), roll = clamp(Math.abs(turn) / 24) * 0.42f * Math.signum(turn);
        float[] x = {f[2], 0, -f[0]};
        norm(x);
        float[] y = {f[1] * x[2] - f[2] * x[1], f[2] * x[0] - f[0] * x[2], f[0] * x[1] - f[1] * x[0]};
        float c = cos(roll), k = sin(roll);
        float[] m = new float[12];
        for (int i = 0; i < 3; i++) {
            m[i * 4] = (x[i] * c + y[i] * k) * SIZE;
            m[i * 4 + 1] = (y[i] * c - x[i] * k) * SIZE;
            m[i * 4 + 2] = f[i] * SIZE;
            m[i * 4 + 3] = at[i] - f[i] * z;
        }
        return m;
    }

    void draw(Cast cast, Drops drip) {
        c = cast;
        drops = drip;
        soft(WhaleSkin.HEAD, 2, 2, 0, VEINS, this::frame);
        box(WhaleSkin.JAW, frame(8), 0, 0);
        soft(WhaleSkin.BODY, 2, 3, 0, VEINS, this::frame);
        soft(WhaleSkin.LOIN, 2, 4, 0, VEINS, this::frame);
        soft(WhaleSkin.STEM, 2, 4, 0, VEINS, this::frame);
        soft(WhaleSkin.TIP, 2, 3, 0, VEINS, this::frame);
        box(WhaleSkin.DORSAL, mul(frame(-15), place(0, 4.8f * P, -15 * P, 0, 0, 0)), 0, VEINS);
        float whip = -0.55f * cos(beat + -10 * 0.23f - 0.5f);
        for (int i = 0; i < 2; i++) {
            float side = i == 0 ? 1 : -1, flap = 0.42f * sin(beat * 0.8f - 0.4f) - 0.22f;
            box(WhaleSkin.FLUKE[i], mul(frame(-40), place(side * 1.2f * P, 0, -38.5f * P, whip * 0.6f, side * (0.1f + 0.16f * whip), side * -0.32f)), 0, VEINS | THIN);
            float[] fin = mul(frame(4), place(side * 6.6f * P, -4.2f * P, 5 * P, 0.12f, side * flap, side * -0.5f));
            box(WhaleSkin.FIN[i], fin, 0, VEINS | THIN);
            box(WhaleSkin.END[i], mul(fin, place(side * 8.8f * P, 0, -0.3f * P, 0.08f, side * 0.5f * (0.42f * sin(beat * 0.8f - 1.3f) - 0.1f), side * -0.3f)), 0, VEINS | THIN);
        }
        // Рідина стікає з нього вгору, як усе в Безодні
        for (int i = 0; i < 22; i++) {
            float t = (time * (0.008f + 0.004f * hash(i, 1, 3)) + hash(i, 2, 3)) % 1, z = -34 + 56 * hash(i, 4, (int) (time * 0.008f + hash(i, 2, 3)));
            float[] m = frame(z);
            float w = 5.5f * (2 * hash(i, 5, 9) - 1) * (z < -10 ? 0.5f : 1), high = z < -21 ? 3.4f : z < -8 ? 5 : 6;
            float[] p = at(m, w * P, high * P, z * P);
            drop(p[0], p[1] + 5.5f * t * t, p[2], 0, -0.4f - 1.2f * t, 0, 3.4f * (0.4f + hash(i, 6, 2)) * (1 - t * t), hash(i, 7, 1) > 0.6f);
        }
    }

    static float hash(int a, int b, int c) {
        return Hide.hash(a, b, c);
    }
}
