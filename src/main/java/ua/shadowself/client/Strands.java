package ua.shadowself.client;

/**
 * Грива й хвіст, що живуть за власною вагою: кожне пасмо - ланцюжок точок у світі. Корінь іде за тілом, решта наздоганяє,
 * тому на розгоні вони стеляться назад, на повороті заносяться, а на місці колишуться, мов чорнило у воді.
 */
final class Strands {
    /** Переводить точку з простору скакуна у світ. */
    interface Frame {
        double[] at(float[] local);
    }

    final int count, nodes;
    private final double[][] now, before;
    /** Попереднє місце кожної точки за тік до теперішнього: між ними малюють кадри. */
    private final double[][] last;
    private final float stiff, soft, sway;
    private boolean fresh = true;

    /** stiff і soft - як міцно корінь і кінчик тримаються своєї форми; sway - сила хвиль. */
    Strands(int count, int nodes, float stiff, float soft, float sway) {
        this.count = count;
        this.nodes = nodes;
        this.stiff = stiff;
        this.soft = soft;
        this.sway = sway;
        now = new double[count][nodes * 3];
        before = new double[count][nodes * 3];
        last = new double[count][nodes * 3];
    }

    void reset() {
        fresh = true;
    }

    /** rest[i] - точки пасма i в спокої, у просторі скакуна. */
    void tick(float[][][] rest, Frame frame, float time, float speed) {
        for (int i = 0; i < count; i++) {
            double[] p = now[i], b = before[i];
            System.arraycopy(p, 0, last[i], 0, p.length);
            double[] root = frame.at(rest[i][0]);
            double jump = sq(root[0] - p[0]) + sq(root[1] - p[1]) + sq(root[2] - p[2]);
            if (fresh || jump > 9) { // з'явився чи перенісся: одразу на місце
                for (int j = 0; j < nodes; j++) {
                    double[] t = frame.at(rest[i][j]);
                    for (int k = 0; k < 3; k++) p[j * 3 + k] = b[j * 3 + k] = last[i][j * 3 + k] = t[k];
                }
                continue;
            }
            for (int k = 0; k < 3; k++) {
                b[k] = p[k];
                p[k] = root[k];
            }
            double[] prev = root;
            for (int j = 1; j < nodes; j++) {
                double[] t = frame.at(rest[i][j]);
                float far = j / (nodes - 1f), hold = stiff + (soft - stiff) * (float) Math.sqrt(far);
                double wave = sway * far * (1 + 1.6 * speed), a = time * (0.11 + 0.25 * speed) - j * 0.75 + i * 1.3;
                double[] push = {Math.sin(a) * wave, Math.cos(a * 0.83 + i) * wave * 0.7, Math.sin(a * 0.71 + 2) * wave};
                for (int k = 0; k < 3; k++) {
                    double v = (p[j * 3 + k] - b[j * 3 + k]) * 0.72;
                    b[j * 3 + k] = p[j * 3 + k];
                    p[j * 3 + k] += v + (t[k] - p[j * 3 + k]) * hold + push[k];
                }
                // Довжина ланки майже стала: рідина тягнеться лише трохи
                double len = Math.sqrt(sq(rest[i][j][0] - rest[i][j - 1][0]) + sq(rest[i][j][1] - rest[i][j - 1][1]) + sq(rest[i][j][2] - rest[i][j - 1][2])) * (1 + 0.35 * speed);
                double dx = p[j * 3] - prev[0], dy = p[j * 3 + 1] - prev[1], dz = p[j * 3 + 2] - prev[2], d = Math.sqrt(dx * dx + dy * dy + dz * dz) + 1e-9, s = len / d;
                p[j * 3] = prev[0] + dx * s;
                p[j * 3 + 1] = prev[1] + dy * s;
                p[j * 3 + 2] = prev[2] + dz * s;
                prev = new double[]{p[j * 3], p[j * 3 + 1], p[j * 3 + 2]};
            }
        }
        fresh = false;
    }

    /** Точка пасма у світі посеред тіка. */
    void at(int strand, int node, float delta, double[] to) {
        for (int k = 0; k < 3; k++) to[k] = last[strand][node * 3 + k] + (now[strand][node * 3 + k] - last[strand][node * 3 + k]) * delta;
    }

    private static double sq(double v) {
        return v * v;
    }
}
