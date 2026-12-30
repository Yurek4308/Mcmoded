package ua.shadowself.client;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.EntityRenderer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.LivingEntity;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/** Постать, вилита з рідкої тіні: будь-яка істота, якої в світі немає, а є лише її подоба на екрані. */
final class Guise {
    private Guise() {
    }

    /** Матриця - в оці; at - ноги. Повертає false, якщо чужий мод не зумів намалювати свою істоту. */
    static boolean pour(LivingEntity g, Vec3d at, float delta, MatrixStack m, VertexConsumerProvider buffers, Vec3d cam, int light, float time, float rise, float glow, int tint, int iris) {
        EntityRenderer<? super LivingEntity> r = MinecraftClient.getInstance().getEntityRenderDispatcher().getRenderer(g);
        m.push();
        m.translate(at.x - cam.x, at.y - cam.y, at.z - cam.z);
        MatrixStack own = new MatrixStack();
        own.peek().getPositionMatrix().set(m.peek().getPositionMatrix());
        own.peek().getNormalMatrix().set(m.peek().getNormalMatrix());
        Vector3f o = new Matrix4f(m.peek().getPositionMatrix()).transformPosition(0, 0, 0, new Vector3f());
        m.pop();
        try {
            Drench.pour(g, buffers, new Vec3d(o.x, o.y, o.z), cam, light, time, rise, glow, tint, iris, out -> r.render(g, g.getYaw(delta), delta, own, out, light));
            return true;
        } catch (RuntimeException ex) {
            org.slf4j.LoggerFactory.getLogger("shadowself").warn("No shape for {}", g.getType(), ex);
            return false;
        }
    }
}
