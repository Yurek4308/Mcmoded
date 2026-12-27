package ua.shadowself.client;

/**
 * Інерція тіла. Коли один рух змінюється іншим, кінцівки не стрибають у нову позу й не завмирають: вони ще мить летять туди,
 * куди летіли, а тоді пружно лягають на новий шлях. Самі рухи при цьому лишаються такими, як записані.
 */
final class Flow {
    /** Як швидко зникає залишок старого руху, за тік. */
    private static final float GRIP = 1.55f;
    private static final float TURN = 1.1f, PUSH = 4;

    private final float[] off = new float[Moves.SIZE], speed = new float[Moves.SIZE], last = new float[Moves.SIZE], pace = new float[Moves.SIZE];
    private float at = -100;
    private int mark;

    /** pose - поза без згину хребта в мить time; mark змінюється щоразу, коли починається інший рух. */
    void pass(float[] pose, float time, int mark) {
        float dt = time - at;
        if (dt > 4 || dt < -1) { // давно не бачили або світ інший: починаємо з чистого аркуша
            java.util.Arrays.fill(off, 0);
            java.util.Arrays.fill(speed, 0);
            java.util.Arrays.fill(pace, 0);
            System.arraycopy(pose, 0, last, 0, pose.length);
            at = time;
            this.mark = mark;
            return;
        }
        if (dt <= 0.001f) { // той самий кадр ще раз: наприклад, для тіней чи обладунку
            for (int i = 0; i < Moves.SPINE; i++) pose[i] += off[i];
            return;
        }
        boolean cut = mark != this.mark;
        this.mark = mark;
        float fall = (float) Math.exp(-GRIP * dt);
        for (int i = 0; i < Moves.SPINE; i++) {
            if (i >= Moves.HEAD + 3 && i < Moves.BODY) continue; // очі дивляться туди, куди й гравець, а от шия їде разом із плечима
            if (cut) {
                float most = angle(i) ? TURN : PUSH, v = Moves.clamp(pace[i], -most, most);
                float o = last[i] + v * dt - pose[i];
                // Різниця на пів оберта - це та сама рука, записана іншими кутами
                off[i] = Math.abs(o) > most * 1.6f ? 0 : Moves.clamp(o, -most, most);
                speed[i] = v;
            } else {
                float j = speed[i] + GRIP * off[i];
                off[i] = fall * (off[i] + j * dt);
                speed[i] = fall * (speed[i] - j * GRIP * dt);
            }
            pose[i] += off[i];
            pace[i] = (pose[i] - last[i]) / Math.max(dt, 0.1f);
            last[i] = pose[i];
        }
        at = time;
    }

    /** Кут чи зсув: у кожній частині по три числа того й того. */
    private static boolean angle(int i) {
        return i >= Moves.BEND_RIGHT || i % 6 > 2;
    }
}
