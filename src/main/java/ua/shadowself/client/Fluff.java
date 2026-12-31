package ua.shadowself.client;

/** Пташеня Квочки: пуху більше, ніж самого пташеняти. Чиста математика. */
final class Fluff extends Brush {
    /** Крок, розмах; погляд; підскік; пищить; на руках; спить; злякане. */
    float step, stride, yaw, pitch, hop, peep, held, nap, fear;
    int seed;

    Fluff(float time) {
        super(Hide.FUR[Hide.BROOD], Hide.LIGHT[Hide.BROOD], Hide.STEEL[Hide.BROOD], Hen.Skin.PLAIN);
        this.time = time;
    }

    void draw(Cast cast, Drops drip) {
        c = cast;
        drops = drip;
        float breath = sin(time * (0.2f + 0.3f * fear) + seed), shiver = 0.2f * fear * sin(time * 2.7f), high = 4.6f - 2.4f * nap + 3.5f * hop + 0.5f * stride * Math.abs(sin(step));
        float[] root = place(shiver * P, high * P, 0, 0.1f * stride + 0.2f * peep - 0.25f * hop, 0.16f * stride * sin(step), 0.1f * stride * sin(step));
        box(Hen.Skin.SMALL, root, 0.1f * breath, 0);
        box(Hen.Skin.DOWN, root, 0.12f * breath + 0.3f * fear, THIN);
        float sink = 0.8f * nap + 0.5f * fear;
        float[] head = mul(root, place(0, (2.3f - 1.8f * sink + 0.4f * Math.abs(sin(step)) * stride) * P, (1.8f + 0.5f * peep) * P, pitch - 0.3f * peep + 0.5f * nap - 0.1f * stride, 0.22f * sin(time * 0.07f + seed) * (1 - nap) * (1 - fear), yaw));
        box(Hen.Skin.POLL, head, 0.08f * breath, nap > 0.6f ? 0 : VEINS);
        float open = 0.9f * peep * Math.max(0, sin(time * 0.8f));
        plain(mul(head, place(0, 1.6f * P, 2 * P, -0.25f * open, 0, 0)), -0.7f, 0, 0, 0.7f, 0.7f, 1.7f, Hide.PLATE + 2);
        plain(mul(head, place(0, 1.55f * P, 2 * P, 0.15f + open, 0, 0)), -0.6f, -0.6f, 0, 0.6f, 0, 1.4f, Hide.PLATE + 1);
        for (int i = 0; i < 3; i++) plain(mul(head, place((i - 1) * 0.5f * P, 4 * P, -0.3f * P, -0.35f - 0.2f * i + 0.12f * sin(time * 0.3f + i), (1 - i) * 0.35f, 0)), -0.2f, 0, -0.2f, 0.2f, 1.7f, 0.2f, 5); // чубчик
        for (int s = -1; s <= 1; s += 2) {
            float flutter = Math.max(hop, Math.max(peep * 0.6f, fear * 0.35f));
            box(Hen.Skin.STUB, mul(root, place(s * 2.6f * P, 1.4f * P, 0, 0, s * (0.12f + flutter * (0.8f + 0.7f * sin(time * 1.9f))), 0)), 0, THIN);
            float ph = step + (s > 0 ? 0 : PI), lift = Math.max(0, cos(ph)) * stride * 1.4f, go = sin(ph) * stride * 1.9f;
            float[] hip = at(root, s * 1.2f * P, -1.9f * P, 0), foot = {hip[0], (0.3f + lift + 3.4f * hop) * P, hip[2] + go * P};
            foot = mix(foot, new float[]{hip[0], hip[1] - 2.2f * P, hip[2] + 0.6f * sin(time * 0.5f + s) * P}, held);
            if (nap < 0.7f) {
                plain(rod(hip, foot, hip, 2.2f * P, 0), -0.3f, -2.3f, -0.3f, 0.3f, 0.2f, 0.3f, Hide.PLATE + 1);
                plain(place(foot[0], foot[1], foot[2], 0.5f * held, 0, 0), -0.8f, -0.3f, -0.4f, 0.8f, 0.1f, 1.5f, Hide.PLATE + 2);
            }
        }
    }
}
