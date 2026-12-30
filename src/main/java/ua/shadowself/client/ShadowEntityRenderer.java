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

    /** Коли господар у чужій шкурі, зграя теж у ній. */
    @Override
    public void render(ShadowEntity e, float yaw, float delta, MatrixStack m, VertexConsumerProvider buffers, int light) {
        if (e.isAlive() && Mask.pack(e, delta, m, buffers, light)) return;
        super.render(e, yaw, delta, m, buffers, light);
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

    /** Нахил усієї тіні: уперед за рухом і вбік у повороті. */
    static org.joml.Quaternionf lean(Drape.View d) {
        return RotationAxis.NEGATIVE_X.rotationDegrees(d.back() * 24).mul(RotationAxis.POSITIVE_Z.rotationDegrees(d.side() * 9 + d.bank() * 16));
    }

    @Override
    protected void setupTransforms(ShadowEntity e, MatrixStack m, float age, float bodyYaw, float tickDelta, float scale) {
        float rise = MathHelper.clamp(age / ShadowEntity.RISE, 0, 1);
        rise = 1 - (1 - rise) * (1 - rise);
        m.translate(0, (rise - 1) * 2.2f + MathHelper.sin(age * 0.09f + e.getId()) * 0.05f, 0);
        super.setupTransforms(e, m, age, bodyYaw, tickDelta, scale);
        m.multiply(lean(Drape.of(e.getId(), tickDelta)));
        ShadowPose.root(e, m, tickDelta);
    }

    private static class Model extends PlayerEntityModel<ShadowEntity> {
        Model(EntityRendererFactory.Context ctx) {
            super(ctx.getPart(EntityModelLayers.PLAYER), false);
        }

        @Override
        public void setAngles(ShadowEntity e, float limbAngle, float limbDistance, float age, float headYaw, float headPitch) {
            super.setAngles(e, 0, 0, age, headYaw, headPitch);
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
            Drape.View drape = Drape.of(e.getId(), tickDelta);
            // Здалеку подробиць не видно, а на максимумі тіней десятки
            boolean far = e.squaredDistanceTo(MinecraftClient.getInstance().gameRenderer.getCamera().getPos()) > 15 * 15;
            float[][][] tails = Shroud.of(e).local(e, tickDelta);
            Liquid.draw(matrices, buffers, light, age + e.getId() * 13, far ? 0 : 0.55f, -1, q -> {
                for (int j = 0; j < tails.length; j += far ? 2 : 1) {
                    int bits = tails[j].length;
                    Vector3f[] p = new Vector3f[bits];
                    float[] r = new float[bits];
                    for (int i = 0; i < bits; i++) {
                        float t = i / (bits - 1f);
                        p[i] = new Vector3f(tails[j][i][0], tails[j][i][1], tails[j][i][2]);
                        r[i] = Math.max(0.006f, (far ? 0.15f : 0.115f) * (1 - t * 0.93f) + 0.012f * MathHelper.sin(t * 9 - q.time * 0.3f + j));
                    }
                    q.tube(p, r, far ? 4 : 5, 0.97f, 0.35f, 0.045f);
                }
            });
            if (!far) ShadowGearFeature.flames(getContextModel(), matrices, buffers, light, age + e.getId() * 13, 0.55f, Liquid.VIOLET, 0.12f + 0.35f * Math.max(0, drape.back()));
            matrices.push();
            getContextModel().body.rotate(matrices);
            Liquid.draw(matrices, buffers, light, age + e.getId() * 7, far ? 0 : 0.45f, -1, q -> ShadowGearFeature.cloak(q, 0.95f, drape, MathHelper.clamp((age - 4) / 14, 0, 1)));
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
