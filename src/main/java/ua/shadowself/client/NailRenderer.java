package ua.shadowself.client;

import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.EntityRenderer;
import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;
import net.minecraft.util.math.Vec3d;
import ua.shadowself.ModItems;
import ua.shadowself.Net;
import ua.shadowself.ShadowData;
import ua.shadowself.ShadowNail;
import ua.shadowself.ShadowWeapon;

/** Кинджал-цвях: летить, перекидаючись, а тоді стирчить у чужій тіні й тремтить, коли її рвуть. */
public class NailRenderer extends EntityRenderer<ShadowNail> {
    public NailRenderer(EntityRendererFactory.Context ctx) {
        super(ctx);
        shadowRadius = 0;
    }

    @Override
    public void render(ShadowNail e, float yaw, float delta, MatrixStack m, VertexConsumerProvider buffers, int light) {
        float time = e.age + delta, taut = MathHelper.lerp(delta, e.lastTaut, e.taut);
        int stage = 0;
        if (e.owner() != null) {
            Net.Sync s = Net.CLIENT.get(e.owner().getId());
            if (s != null) stage = ShadowData.stage(s.level());
        }
        boolean flies = e.state() == ShadowNail.FLIES || e.state() == ShadowNail.BACK;
        if (flies && e.age < 1) return;
        Forge.Skin skin = Forge.skin(stage);
        m.push();
        if (flies) {
            Vec3d v = new Vec3d(e.getX() - e.prevX, e.getY() - e.prevY, e.getZ() - e.prevZ);
            m.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(v.horizontalLengthSquared() < 1e-5 ? -e.getYaw() : (float) Math.toDegrees(Math.atan2(v.x, v.z))));
            m.multiply(RotationAxis.POSITIVE_X.rotationDegrees(time * 68));
        } else {
            // Щойно ввійшов: дзвенить і поволі стихає; коли тінь натягнута, гнеться до неї
            float since = e.stuckAt < 0 ? 0 : time - e.stuckAt, ring = 16 * (float) Math.exp(-since * 0.16f) * MathHelper.sin(since * 2.3f) + taut * 5 * MathHelper.sin(time * 1.7f);
            float turn = 0, lean = 14;
            if (e.host() != null) {
                Vec3d to = e.host().getLerpedPos(delta).subtract(e.getLerpedPos(delta));
                turn = (float) Math.toDegrees(Math.atan2(to.x, to.z));
                lean = 12 + 16 * taut;
            }
            m.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(turn));
            m.multiply(RotationAxis.POSITIVE_X.rotationDegrees(lean + ring));
            m.multiply(RotationAxis.POSITIVE_X.rotationDegrees(180)); // вістрям униз
        }
        m.push();
        // Лезо кинджала в кузні йде вздовж x: повертаємо його вздовж y
        m.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(90));
        float size = 1.15f;
        m.scale(size, size, size);
        m.translate(flies ? -0.12f : -0.36f, 0, 0);
        ItemStack stack = new ItemStack(ModItems.WEAPONS[ShadowWeapon.DAGGER.ordinal()]);
        Metal.weapon(ShadowWeapon.DAGGER, stage, WeaponRenderer.state(null, stack, ShadowWeapon.DAGGER, delta, 1, m), Metal.distant(m), m, buffers, light);
        m.pop();
        if (flies) Metal.draw(m, buffers, Liquid.BRIGHT, 1, o -> o.spot(new float[]{0, 0, 0}, 0.9f, skin.glow(), 0.5f));
        m.pop();
        if (flies) return;
        float in = e.stuckAt < 0 ? 1 : Math.min(1, (time - e.stuckAt) / 6);
        Liquid.draw(m, buffers, light, time, 1 + taut, Liquid.VIOLET, 1, q -> {
            q.puddle(0, 0.05f, 0, (0.26f + 0.05f * MathHelper.sin(time * 0.13f)) * in, 0.95f);
            for (int i = 0; i < 5; i++) { // бризки довкола леза
                float w = i * 1.257f + 0.4f, k = Math.min(1, in * 1.4f);
                org.joml.Vector3f[] c = new org.joml.Vector3f[5];
                float[] r = new float[5];
                for (int j = 0; j < 5; j++) {
                    float t = j / 4f;
                    c[j] = new org.joml.Vector3f(MathHelper.cos(w) * (0.05f + 0.17f * t * k), 0.05f + (0.16f + 0.05f * taut) * MathHelper.sin(t * 2.2f) * k, MathHelper.sin(w) * (0.05f + 0.17f * t * k));
                    r[j] = 0.024f * (1 - t) + 0.003f;
                }
                q.tube(c, r, 5, 0.97f, 0.7f, 0.03f);
            }
        });
        float beat = 0.55f + 0.45f * MathHelper.sin(time * (0.18f + 0.3f * taut));
        Metal.draw(m, buffers, Liquid.BRIGHT, 1, o -> o.spot(new float[]{0, 0.12f, 0}, 0.8f + 0.5f * taut, skin.glow(), (0.35f + 0.5f * taut) * beat));
    }

    @Override
    public Identifier getTexture(ShadowNail e) {
        return ShadowEntityRenderer.SILHOUETTE;
    }
}
