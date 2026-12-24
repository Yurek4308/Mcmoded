package ua.shadowself.client;

/**
 * Слід удару - мазок туші: щільна чорна плівка вздовж справжнього шляху леза, що рветься на сухі пасма,
 * хлющі темних крапель і димок, який ще мить висить у повітрі. Світиться лише тонкий обідок там, де лезо пройшло щойно.
 */
final class BladeTrail {
    /** Скільки тіків висить слід. */
    static final float LASTS = 5.5f;

    private BladeTrail() {
    }

    /** in, out - шлях основи й вістря від найстарішої точки до найновішої, fresh - свіжість кожної від 0 до 1, up - де верх: 1 або -1. */
    static void draw(Forge.Out o, float time, Forge.Skin skin, float up, float[][] in, float[][] out, float[] fresh, boolean thrust, boolean last) {
        if (thrust) {
            comet(o, time, skin, up, out, fresh, last ? 0.2f : 0.15f);
            return;
        }
        int n = out.length, first = turn(out);
        float reach = Forge.len(Forge.sub(out[n - 1], in[n - 1])), power = last ? 1.25f : 1;
        // Мазок: два шари, другий відстає й лягає трохи осторонь, тому пасма розходяться
        for (int layer = 0; layer < 2; layer++) {
            float[][] a = new float[n][], b = new float[n][];
            for (int i = first; i < n; i++) {
                float old = 1 - fresh[i], wave = 0.03f * old * (float) Math.sin(i * 0.9f + time * 0.7f + layer * 2);
                a[i] = Forge.lerp(out[i], in[i], -0.05f - 0.2f * old * layer + wave);
                b[i] = Forge.lerp(out[i], in[i], (layer == 0 ? 0.98f : 0.7f) - 0.35f * old + wave);
                float drop = up * 0.1f * old * old * reach * (layer + 1);
                a[i][1] -= drop;
                b[i][1] -= drop;
            }
            int color = Forge.blend(Forge.BLACK, skin.glow(), layer == 0 ? 0.05f : 0.14f);
            // Мазок починається тонко, як від дотику пензля
            for (int i = first; i < n - 1; i++) o.ink(a[i], b[i], b[i + 1], a[i + 1], age(fresh[i], layer), age(fresh[i + 1], layer), 0.02f, 0.98f, color, alpha(fresh[i], layer) * touch(i - first), alpha(fresh[i + 1], layer) * touch(i + 1 - first));
        }
        for (int i = first; i < n - 1; i++) { // свіжий обідок
            float k = Math.max(0, (fresh[i + 1] - 0.62f) / 0.38f);
            if (k <= 0) continue;
            float[] a = Forge.lerp(out[i], in[i], -0.03f), b = Forge.lerp(out[i + 1], in[i + 1], -0.03f);
            o.beam(a, b, 0.07f * reach * power * k, skin.glow(), 0.75f * k);
            o.beam(a, b, 0.018f * reach * power, skin.core(), 0.85f * k * k);
        }
        for (int s = 0; s < 5; s++) { // пасма, що зриваються з мазка
            float at = -0.12f + s * 0.23f, wild = 0.5f + 0.5f * (float) Math.sin(s * 7.3f);
            float[] before = null;
            for (int i = first; i < n; i++) {
                float old = 1 - fresh[i], swing = 0.09f * old * (float) Math.sin(i * 0.55f + time * 0.6f + s * 2.1f);
                float[] p = Forge.lerp(out[i], in[i], at - (0.25f + 0.2f * wild) * old + swing);
                p[1] -= up * 0.12f * old * old * reach;
                if (before != null) o.smoke(before, p, 0.05f * reach * fresh[i] * power, 0.05f * reach * fresh[i] * power, Forge.BLACK, 0.75f * (float) Math.sqrt(fresh[i]) * touch(i - 1 - first), 0.75f * (float) Math.sqrt(fresh[i]) * touch(i - first));
                before = p;
            }
        }
        int drops = last ? 16 : 11;
        for (int d = 0; d < drops; d++) { // краплі летять далі туди, куди рухалось лезо
            int i = first + 1 + d * (n - 3 - first) / drops;
            if (i >= n) break;
            float old = 1 - fresh[i], wild = Math.abs((float) Math.sin(d * 12.9f + 1));
            if (old < 0.03f) continue;
            float[] fly = Forge.sub(out[i], out[i - 1]), away = Forge.sub(out[i], in[i]);
            Forge.norm(fly);
            Forge.norm(away);
            float go = reach * old * (0.4f + 0.9f * wild), off = reach * old * (0.1f + 0.45f * wild);
            float[] p = {out[i][0] + fly[0] * go + away[0] * off, out[i][1] + fly[1] * go + away[1] * off - up * reach * 0.6f * old * old, out[i][2] + fly[2] * go + away[2] * off};
            float r = reach * (0.045f + 0.06f * wild) * (1 - old * 0.8f) * power;
            float[] tail = {p[0] - fly[0] * r * 2.2f, p[1] - fly[1] * r * 2.2f + up * r * old, p[2] - fly[2] * r * 2.2f};
            o.smoke(p, p, r * 1.5f, 0, Forge.BLACK, 0.95f * (1 - old * old), 0);
            o.smoke(p, tail, r, r * 0.2f, Forge.BLACK, 0.8f * (1 - old * old), 0);
        }
        for (int i = Math.max(2, first); i < n; i += 2) { // димок, що ще висить
            float old = 1 - fresh[i];
            float[] p = Forge.lerp(out[i], in[i], 0.35f + 0.25f * (float) Math.sin(i * 2.3f) - 0.3f * old);
            p[1] += up * 0.1f * old * reach;
            // Де лезо вже стояло, клубки не збираються в одну пляму
            float moved = Math.min(1, Forge.len(Forge.sub(out[Math.min(n - 1, i + 2)], out[i - 2])) / reach * 2.2f);
            o.smoke(p, p, reach * (0.55f + 1.1f * old), 0, Forge.BLACK, 0.26f * power * old * (1 - old) * moved, 0);
        }
    }

    /** Звідки лезо пішло в один бік: замах, що передував, сліду не лишає. */
    private static int turn(float[][] p) {
        int n = p.length, peak = 0;
        float most = 0;
        for (int i = 0; i < n - 1; i++) {
            float l = Forge.len(Forge.sub(p[i + 1], p[i]));
            if (l > most) {
                most = l;
                peak = i;
            }
        }
        for (int i = Math.min(peak, n - 2); i > 0; i--) { // від найшвидшої миті назад, поки шлях не зламається
            float[] a = Forge.sub(p[i], p[i - 1]), b = Forge.sub(p[i + 1], p[i]);
            float d = a[0] * b[0] + a[1] * b[1] + a[2] * b[2], l = Forge.len(a) * Forge.len(b);
            if (l > 1e-8f && d < 0.55f * l) return i;
        }
        return 0;
    }

    private static float touch(int i) {
        return Math.min(1, Math.max(0, i) / 4f);
    }

    private static float age(float fresh, int layer) {
        return Math.min(0.99f, (1 - fresh) * (layer == 0 ? 0.92f : 1.15f) + 0.01f);
    }

    private static float alpha(float fresh, int layer) {
        return Math.min(1, fresh * 2.4f) * (layer == 0 ? 0.94f : 0.6f);
    }

    /** Укол і кулак лишають за собою чорну комету з розжареним осердям. */
    static void comet(Forge.Out o, float time, Forge.Skin skin, float up, float[][] path, float[] fresh, float size) {
        int n = path.length;
        for (int strand = 0; strand < 5; strand++) {
            float[] before = null;
            float width = 0, alpha = 0;
            for (int i = 0; i < n; i++) {
                // Де рука ще стояла, хвоста немає: інакше пасма звиваються в кільця
                float moved = Forge.clamp(Forge.len(Forge.sub(path[Math.min(n - 1, i + 1)], path[Math.max(0, i - 1)])) * 1.6f / size - 0.2f, 0, 1);
                float f = Math.max(0, fresh[i]) * moved, w = strand * 1.57f + i * 0.26f - time * 0.4f, off = strand == 0 ? 0 : size * (0.35f + 0.9f * (1 - f)) * moved;
                float[] p = {path[i][0] + (float) Math.cos(w) * off, path[i][1] + (float) Math.sin(w) * off, path[i][2] + (float) Math.sin(w * 0.7f) * off * 0.5f};
                float wide = size * (strand == 0 ? 2.6f : 0.85f) * (0.25f + 0.75f * f) * (i == n - 1 ? 0.5f : 1), dark = Math.min(1, f * 2) * (strand == 0 ? 0.92f : 0.75f);
                if (before != null) o.smoke(before, p, width, wide, Forge.BLACK, alpha, dark);
                if (strand == 0 && before != null && fresh[i] > 0.6f) {
                    float k = (fresh[i] - 0.6f) / 0.4f * moved;
                    o.beam(before, p, size * 0.7f * k, skin.glow(), 0.7f * k);
                    o.beam(before, p, size * 0.16f, skin.core(), 0.9f * k);
                }
                before = p;
                width = wide;
                alpha = dark;
            }
        }
        for (int d = 0; d < 7; d++) {
            int i = 1 + d * (n - 2) / 7;
            float old = 1 - fresh[i], w = d * 2.4f, r = size * (0.5f + 1.6f * old);
            if (old < 0.05f) continue;
            float[] p = {path[i][0] + (float) Math.cos(w) * r, path[i][1] + (float) Math.sin(w) * r - up * size * 1.5f * old * old, path[i][2] + (float) Math.sin(w * 1.7f) * r};
            o.smoke(p, p, size * 0.55f * (1 - 0.6f * old), 0, Forge.BLACK, 0.9f * (1 - old * old), 0);
        }
    }
}
