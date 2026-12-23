package ua.shadowself.client;

import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;
import org.joml.Vector3f;
import ua.shadowself.ShadowData;

/** Гравець, що розтікся калюжею: рідка пляма з очима. */
public class ShadowPuddle {
    /** true - намальовано калюжу, звичайна модель не потрібна. */
    public static boolean render(AbstractClientPlayerEntity p, float tickDelta, MatrixStack matrices, VertexConsumerProvider buffers, int light) {
        float k = ShadowAnim.get(p.getId(), ShadowData.PUDDLE, tickDelta);
        if (k < 0.35f) return false;
        float time = p.age + tickDelta;
        double dx = p.getX() - p.prevX, dz = p.getZ() - p.prevZ;
        float speed = (float) Math.min(1, Math.sqrt(dx * dx + dz * dz) * 5);
        matrices.push();
        matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(-MathHelper.lerpAngleDegrees(tickDelta, p.prevYaw, p.getYaw())));
        Liquid.draw(matrices, buffers, light, time, 0.7f, 1, q -> {
            q.puddle(0, 0.025f, 0, 0.62f + 0.35f * k, 0.97f);
            // Хвильки й краплі, що тягнуться слідом
            for (int i = 0; i < 5; i++) {
                float w = i * 1.257f + time * 0.03f, r = 0.42f + 0.12f * MathHelper.sin(time * 0.11f + i * 2);
                q.drop(MathHelper.cos(w) * r, 0.03f + 0.03f * MathHelper.sin(time * 0.2f + i), MathHelper.sin(w) * r, 0.055f, 0.95f);
            }
            if (speed > 0.05f) {
                for (int i = -1; i <= 1; i++) {
                    Vector3f[] tail = new Vector3f[7];
                    float[] r = new float[7];
                    for (int j = 0; j < 7; j++) {
                        float t = j / 6f;
                        tail[j] = new Vector3f(i * 0.3f * (1 - t) + 0.1f * MathHelper.sin(time * 0.5f - t * 5 + i), 0.03f, -0.5f - t * 1.3f * speed);
                        r[j] = 0.09f * (1 - t) + 0.006f;
                    }
                    q.tube(tail, r, 5, 0.95f, 0.4f, 0.06f);
                }
            }
        });
        // Очі лежать на поверхні й дивляться вперед
        VertexConsumer eyes = buffers.getBuffer(ShadowGearFeature.EYES);
        MatrixStack.Entry e = matrices.peek();
        float s = 0.34f, y = 0.075f, z = 0.2f;
        float[][] c = {{s, z + s, 0.125f, 0.125f}, {-s, z + s, 0.25f, 0.125f}, {-s, z - s, 0.25f, 0.25f}, {s, z - s, 0.125f, 0.25f}};
        for (int side = 0; side < 2; side++) for (int i = 0; i < 4; i++) {
            float[] v = c[side == 0 ? i : 3 - i];
            eyes.vertex(e.getPositionMatrix(), v[0], y, v[1]).color(255, 255, 255, 255).texture(v[2], v[3])
                    .overlay(OverlayTexture.DEFAULT_UV).light(Liquid.BRIGHT).normal(e, 0, 1, 0);
        }
        matrices.pop();
        return true;
    }
}
