package ua.shadowself.client;

import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.MathHelper;
import org.joml.Vector3f;
import ua.shadowself.ShadowData;

/** Рідкі руки, що гребуть воду, від першого лиця. */
public class ShadowArms {
    /** true - намальовано, звичайні руки не потрібні. */
    public static boolean render(float tickDelta, MatrixStack matrices, VertexConsumerProvider buffers, ClientPlayerEntity p, int light) {
        float grow = ShadowAnim.get(p.getId(), ShadowData.SWIM, tickDelta);
        if (grow < 0.02f || !p.isSwimming() && !p.getMainHandStack().isEmpty()) return false;
        float time = p.age + tickDelta;
        float speed = p.isSwimming() ? 0.3f : 0.1f;
        Liquid.draw(matrices, buffers, Math.max(light, 0x900090), time, 1.0f, 1, q -> {
            arm(q, 1, time * speed, grow);
            arm(q, -1, time * speed, grow);
        });
        return true;
    }

    private static void arm(Liquid q, int side, float phase, float grow) {
        float open = 0.5f - 0.5f * MathHelper.cos(phase), sink = (1 - grow) * 0.9f;
        Vector3f shoulder = new Vector3f(side * 0.66f, -0.86f - sink, -0.2f);
        Vector3f elbow = new Vector3f(side * (0.62f + 0.22f * open), -0.52f - sink, -0.62f);
        Vector3f hand = new Vector3f(side * (0.2f + 0.62f * open), -0.36f - 0.1f * open - sink, -1.12f + 0.32f * open);
        int n = 10;
        Vector3f[] p = new Vector3f[n];
        float[] r = new float[n];
        for (int i = 0; i < n; i++) {
            float t = i / (n - 1f), u = 1 - t;
            p[i] = new Vector3f(shoulder).mul(u * u).add(new Vector3f(elbow).mul(2 * u * t)).add(new Vector3f(hand).mul(t * t));
            r[i] = MathHelper.lerp(t, 0.13f, 0.07f) * (1 + 0.1f * MathHelper.sin(t * 9 - q.time * 0.35f + side));
        }
        q.tube(p, r, 8, 0.98f, 0.98f, 0.05f);

        Vector3f dir = new Vector3f(hand).sub(elbow).normalize();
        Vector3f across = dir.cross(new Vector3f(0, 1, 0), new Vector3f()).normalize();
        Vector3f palm = new Vector3f(hand).sub(new Vector3f(dir).mul(0.05f));
        q.sheet(6, 8, 0.6f, 0.6f, 0.04f, (s, t, o) -> point(o, palm, dir, across, s * (1 - 0.2f * Math.abs(MathHelper.sin(t * MathHelper.PI * 4))), (t - 0.5f) * 2, q.time), (s, t) -> 0.95f - 0.4f * s);
        for (int f = 0; f < 5; f++) {
            Vector3f[] b = new Vector3f[7];
            float[] br = new float[7];
            for (int i = 0; i < 7; i++) {
                float s = i / 6f;
                b[i] = point(new Vector3f(), palm, dir, across, s * 1.05f, (f - 2) / 2f, q.time);
                br[i] = 0.028f * (1 - 0.8f * s);
            }
            q.tube(b, br, 6, 0.98f, 0.95f, 0.05f);
        }
    }

    private static Vector3f point(Vector3f o, Vector3f palm, Vector3f dir, Vector3f across, float s, float side, float time) {
        float wide = side * (0.06f + 0.13f * s), far = s * 0.36f * (1 - 0.16f * side * side);
        return o.set(palm).add(dir.x * far + across.x * wide, dir.y * far + across.y * wide + 0.03f * MathHelper.sin(time * 0.3f - s * 3) * s - 0.05f * s * s, dir.z * far + across.z * wide);
    }
}
