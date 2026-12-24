package ua.shadowself.client;

import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.MathHelper;
import org.joml.Vector3f;

/** Рідина, що зривається з леза: плівка вздовж його шляху, гостра кромка, тонкі пасма й бризки. */
final class BladeTrail {
    private BladeTrail() {
    }

    /** Кулак лишає за собою хвіст комети. */
    static void comet(MatrixStack matrices, VertexConsumerProvider buffers, int light, float time, int color, float up, Vector3f[] path, float[] fresh, float size) {
        int n = path.length;
        Liquid.draw(matrices, buffers, light, time, 1.5f, color, up, q -> {
            for (int strand = 0; strand < 4; strand++) {
                Vector3f[] p = new Vector3f[n];
                float[] r = new float[n];
                for (int i = 0; i < n; i++) {
                    // Де рука ще стояла, хвоста немає: інакше пасма звиваються в кільця
                    float moved = MathHelper.clamp(path[Math.min(n - 1, i + 1)].distance(path[Math.max(0, i - 1)]) * 1.6f / size - 0.3f, 0, 1);
                    float f = Math.max(0, fresh[i]) * moved, w = strand * 2.09f + i * 0.28f - time * 0.5f, off = strand == 0 ? 0 : size * (0.75f + 0.5f * (1 - f)) * moved;
                    p[i] = new Vector3f(path[i]).add(MathHelper.cos(w) * off, MathHelper.sin(w) * off, MathHelper.sin(w * 0.7f) * off * 0.5f);
                    r[i] = size * (strand == 0 ? 0.85f : 0.2f) * f * f * (i == n - 1 ? 0.6f : 1) + 0.002f * moved;
                }
                q.tube(p, r, 7, 0.05f, 0.95f, 0.12f);
            }
        });
    }

    /** in, out - шлях основи й вістря від найстарішої точки до найновішої, fresh - свіжість кожної від 0 до 1. */
    static void draw(MatrixStack matrices, VertexConsumerProvider buffers, int light, float time, int color, float up,
                     Vector3f[] in, Vector3f[] out, float[] fresh, boolean thrust, boolean last) {
        if (thrust) {
            comet(matrices, buffers, light, time, color, up, out, fresh, last ? 0.1f : 0.075f);
            return;
        }
        int n = out.length;
        float power = last ? 1.35f : 1;
        Liquid.draw(matrices, buffers, light, time, 1.35f * power, color, up, q -> {
            q.sheet(6, n - 1, 2.4f, 0.7f, 0.05f, (s, t, o) -> {
                int i = Math.round(t * (n - 1));
                // Старий край розтікається назовні й тоншає
                float old = 1 - fresh[i], spread = 0.1f * old, wave = 0.025f * old * MathHelper.sin(i * 1.3f + time * 0.9f);
                o.set(out[i]).lerp(in[i], s * (0.95f - 0.5f * old) - spread + wave);
            }, (s, t) -> {
                float f = fresh[Math.round(t * (n - 1))];
                return MathHelper.clamp(f * f * 1.25f, 0, 0.96f) * (1 - 0.92f * s * s);
            });
            for (int strand = 0; strand < 3; strand++) {
                Vector3f[] p = new Vector3f[n];
                float[] r = new float[n];
                float at = strand == 0 ? 0 : strand * 0.32f, thick = (strand == 0 ? 0.026f : 0.012f) * power;
                for (int i = 0; i < n; i++) {
                    float old = 1 - fresh[i];
                    p[i] = new Vector3f(out[i]).lerp(in[i], at - 0.12f * old + 0.05f * strand * old * MathHelper.sin(i * 0.8f + time * 0.5f + strand * 2));
                    r[i] = thick * MathHelper.sqrt(Math.max(0, fresh[i])) * (i == 0 ? 0.1f : 1) + 0.001f;
                }
                q.tube(p, r, 5, 0.2f, 0.98f, 0.1f);
            }
            for (int d = 0; d < 7; d++) { // краплі летять далі туди, куди рухалось лезо
                int i = 1 + d * (n - 3) / 6;
                float old = 1 - fresh[i], wild = Math.abs(MathHelper.sin(d * 12.9f + 1));
                if (old < 0.04f) continue;
                Vector3f fly = new Vector3f(out[i]).sub(out[i - 1]);
                if (fly.lengthSquared() > 1e-7f) fly.normalize();
                Vector3f away = new Vector3f(out[i]).sub(in[i]).normalize();
                Vector3f p = new Vector3f(out[i]).add(fly.mul(old * (0.25f + 0.5f * wild))).add(away.mul(old * (0.1f + 0.35f * wild)));
                q.drop(p.x, p.y - up * 0.45f * old * old, p.z, (0.018f + 0.026f * wild) * (1 - old) * power, 0.97f);
            }
        });
    }
}
