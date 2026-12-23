package ua.shadowself.client;

import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.EntityRenderer;
import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import org.joml.Vector3f;
import ua.shadowself.ModItems;
import ua.shadowself.ShadowBolt;
import ua.shadowself.ShadowWeapon;

/** Снаряди з рідкої тіні: стріла-крапля з хвостом або довгий спис зі спіраллю. */
public class BoltRenderer extends EntityRenderer<ShadowBolt> {
    public BoltRenderer(EntityRendererFactory.Context ctx) {
        super(ctx);
    }

    @Override
    public void render(ShadowBolt e, float yaw, float tickDelta, MatrixStack matrices, VertexConsumerProvider buffers, int light) {
        // Щойно випущений снаряд ще перед самими очима: не малюємо, щоб не затуляв усе
        if (e.age < 2 && dispatcher.camera.getFocusedEntity().squaredDistanceTo(e) < 12.25) return;
        Vec3d v = e.getVelocity();
        Vector3f dir = v.lengthSquared() < 1e-4 ? new Vector3f(0, 0, 1) : new Vector3f((float) v.x, (float) v.y, (float) v.z).normalize();
        Vector3f a = dir.cross(Math.abs(dir.y) > 0.9f ? new Vector3f(1, 0, 0) : new Vector3f(0, 1, 0), new Vector3f()).normalize(), b = dir.cross(a, new Vector3f());
        boolean spear = e.getStack().isOf(ModItems.WEAPONS[ShadowWeapon.JAVELIN.ordinal()]);
        float length = spear ? 2.1f : 1.15f, thick = spear ? 0.075f : 0.06f, time = e.age + tickDelta;
        matrices.push();
        matrices.translate(0, 0.17f, 0);
        Liquid.draw(matrices, buffers, Liquid.BRIGHT, time, 1.1f, 1, q -> {
            int n = 9;
            Vector3f[] p = new Vector3f[n];
            float[] r = new float[n];
            for (int i = 0; i < n; i++) {
                float t = i / (n - 1f);
                p[i] = new Vector3f(dir).mul(0.35f - t * length).add(new Vector3f(a).mul(0.05f * t * MathHelper.sin(time * 1.3f - t * 7)));
                // Гостре вістря, важка голова, тонкий хвіст
                r[i] = i == 0 ? 0.004f : i == 1 ? thick * 1.6f : i == 2 ? thick * (spear ? 1.0f : 1.35f) : thick * (1.05f - t) + 0.005f;
            }
            q.tube(p, r, 6, 0.98f, 0.45f, 0.2f);
            if (!spear) return;
            for (int s = 0; s < 2; s++) {
                Vector3f[] c = new Vector3f[12];
                float[] cr = new float[12];
                for (int i = 0; i < 12; i++) {
                    float t = i / 11f, w = t * 11 - time * 1.1f + s * MathHelper.PI;
                    c[i] = new Vector3f(dir).mul(0.05f - t * length * 0.9f).add(new Vector3f(a).mul(MathHelper.cos(w) * 0.13f)).add(new Vector3f(b).mul(MathHelper.sin(w) * 0.13f));
                    cr[i] = 0.024f * (1 - t) + 0.003f;
                }
                q.tube(c, cr, 5, 0.95f, 0.3f, 0.2f);
            }
        });
        matrices.pop();
    }

    @Override
    public Identifier getTexture(ShadowBolt entity) {
        return ShadowEntityRenderer.SILHOUETTE;
    }
}
