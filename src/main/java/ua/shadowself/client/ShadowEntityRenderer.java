package ua.shadowself.client;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.BipedEntityRenderer;
import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.client.render.entity.feature.FeatureRenderer;
import net.minecraft.client.render.entity.feature.FeatureRendererContext;
import net.minecraft.client.render.entity.model.EntityModelLayers;
import net.minecraft.client.render.entity.model.PlayerEntityModel;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;
import org.joml.Vector3f;
import ua.shadowself.Net;
import ua.shadowself.ShadowData;
import ua.shadowself.ShadowEntity;
import ua.shadowself.ShadowSelf;

/** Тінь виростає з калюжі, замість ніг у неї тягнеться рідкий шлейф, а очі світяться. */
public class ShadowEntityRenderer extends BipedEntityRenderer<ShadowEntity, PlayerEntityModel<ShadowEntity>> {
    public static final Identifier SILHOUETTE = ShadowSelf.id("textures/entity/silhouette.png");

    public ShadowEntityRenderer(EntityRendererFactory.Context ctx) {
        super(ctx, new Model(ctx), 0);
        addFeature(new Smoke(this));
    }

    @Override
    public Identifier getTexture(ShadowEntity entity) {
        return SILHOUETTE;
    }

    private static final RenderLayer TAMED_EYES = RenderLayer.getEyes(ShadowSelf.id("textures/entity/tamed_eyes.png"));

    /** Після перемоги над власною тінню очі всіх її тіней стають золотими. */
    private static boolean tamed(ShadowEntity e) {
        PlayerEntity owner = e.ownerId() == null ? null : e.getWorld().getPlayerByUuid(e.ownerId());
        return owner != null && (Net.flags(owner) & ShadowData.TAMED) != 0;
    }

    private static float speed(ShadowEntity e) {
        double x = e.getX() - e.prevX, z = e.getZ() - e.prevZ;
        return (float) Math.min(1, Math.sqrt(x * x + z * z) * 1.6);
    }

    @Override
    protected void setupTransforms(ShadowEntity e, MatrixStack m, float age, float bodyYaw, float tickDelta, float scale) {
        float rise = MathHelper.clamp(age / ShadowEntity.RISE, 0, 1);
        rise = 1 - (1 - rise) * (1 - rise);
        m.translate(0, (rise - 1) * 2.2f + MathHelper.sin(age * 0.09f + e.getId()) * 0.05f, 0);
        super.setupTransforms(e, m, age, bodyYaw, tickDelta, scale);
        m.multiply(RotationAxis.NEGATIVE_X.rotationDegrees(speed(e) * 32));
        ShadowPose.root(e, m, tickDelta);
    }

    private static class Model extends PlayerEntityModel<ShadowEntity> {
        Model(EntityRendererFactory.Context ctx) {
            super(ctx.getPart(EntityModelLayers.PLAYER), false);
        }

        @Override
        public void setAngles(ShadowEntity e, float limbAngle, float limbDistance, float age, float headYaw, float headPitch) {
            super.setAngles(e, 0, 0, age, headYaw, headPitch);
            float back = speed(e) * 0.9f, sway = MathHelper.sin(age * 0.08f + e.getId()) * 0.08f;
            if (ShadowPose.current(e.getId()) == null) {
                if (e.getMainHandStack().isEmpty()) rightArm.pitch = back - 0.15f + sway;
                rightArm.roll = 0.22f + sway;
                leftArm.pitch = back - 0.15f - sway;
                leftArm.roll = -0.22f + sway;
            }
            rightSleeve.copyTransform(rightArm);
            leftSleeve.copyTransform(leftArm);
            rightLeg.visible = leftLeg.visible = rightPants.visible = leftPants.visible = false;
        }
    }

    private static class Smoke extends FeatureRenderer<ShadowEntity, PlayerEntityModel<ShadowEntity>> {
        Smoke(FeatureRendererContext<ShadowEntity, PlayerEntityModel<ShadowEntity>> ctx) {
            super(ctx);
        }

        @Override
        public void render(MatrixStack matrices, VertexConsumerProvider buffers, int light, ShadowEntity e,
                           float limbAngle, float limbDistance, float tickDelta, float age, float headYaw, float headPitch) {
            getContextModel().render(matrices, buffers.getBuffer(tamed(e) ? TAMED_EYES : ShadowGearFeature.EYES), Liquid.BRIGHT, OverlayTexture.DEFAULT_UV);
            float drag = speed(e) * 0.75f;
            // Здалеку подробиць не видно, а на максимумі тіней десятки
            boolean far = e.squaredDistanceTo(MinecraftClient.getInstance().gameRenderer.getCamera().getPos()) > 15 * 15;
            int tails = far ? 5 : 9, bits = far ? 5 : 8;
            Liquid.draw(matrices, buffers, light, age + e.getId() * 13, far ? 0 : 0.55f, -1, q -> {
                for (int j = 0; j < tails; j++) {
                    float w = j * MathHelper.TAU / tails, len = 0.62f + 0.22f * ((j * 5 % 9) / 9f);
                    Vector3f[] p = new Vector3f[bits];
                    float[] r = new float[bits];
                    for (int i = 0; i < bits; i++) {
                        float t = i / (bits - 1f), in = 1 - 0.45f * t;
                        p[i] = new Vector3f(MathHelper.cos(w) * 0.17f * in + MathHelper.sin(q.time * 0.13f + j * 1.9f - t * 3) * 0.13f * t,
                                0.62f + t * len,
                                MathHelper.sin(w) * 0.08f * in + MathHelper.cos(q.time * 0.11f + j - t * 2) * 0.08f * t + drag * t * t);
                        r[i] = 0.115f * (1 - t * 0.93f) + 0.012f * MathHelper.sin(t * 9 - q.time * 0.3f + j);
                        r[i] = Math.max(0.006f, r[i]);
                    }
                    q.tube(p, r, far ? 4 : 5, 0.97f, 0.35f, 0.045f);
                }
                if (!far) ShadowGearFeature.flames(q, -0.42f, 0.2f);
            });
            matrices.push();
            getContextModel().body.rotate(matrices);
            Liquid.draw(matrices, buffers, light, age + e.getId() * 7, far ? 0 : 0.45f, -1, q -> ShadowGearFeature.cloak(q, 0.95f, speed(e), MathHelper.clamp((age - 4) / 14, 0, 1)));
            matrices.pop();
            for (int side = 0; side < 2; side++) {
                if (far || side == 0 && !e.getMainHandStack().isEmpty()) continue;
                float x = side == 0 ? -0.0625f : 0.0625f;
                matrices.push();
                Bones.follow(side == 0 ? getContextModel().rightArm : getContextModel().leftArm, matrices);
                Liquid.draw(matrices, buffers, light, age, 0.7f, -1, q -> ShadowGearFeature.claws(q, x, 0.24f));
                matrices.pop();
            }
        }
    }
}
