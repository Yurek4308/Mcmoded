package ua.shadowself.client;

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
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import org.joml.Vector3f;
import ua.shadowself.RebelShadow;
import ua.shadowself.ShadowEntity;
import ua.shadowself.ShadowSelf;

/** Бунтівна тінь: багряні очі й прожилки, а в останній фазі - крила. */
public class RebelRenderer extends BipedEntityRenderer<RebelShadow, PlayerEntityModel<RebelShadow>> {
    public static final int RED = 0xFF2A4A;
    private static final RenderLayer EYES = RenderLayer.getEyes(ShadowSelf.id("textures/entity/rebel_eyes.png"));

    public RebelRenderer(EntityRendererFactory.Context ctx) {
        super(ctx, new PlayerEntityModel<>(ctx.getPart(EntityModelLayers.PLAYER), false), 0.5f);
        addFeature(new Fury(this));
    }

    @Override
    public Identifier getTexture(RebelShadow entity) {
        return ShadowEntityRenderer.SILHOUETTE;
    }

    @Override
    protected void setupTransforms(RebelShadow e, MatrixStack m, float age, float bodyYaw, float tickDelta, float scale) {
        float rise = MathHelper.clamp(age / (ShadowEntity.RISE * 2), 0, 1);
        m.translate(0, (rise * (2 - rise) - 1) * 2.2f, 0);
        super.setupTransforms(e, m, age, bodyYaw, tickDelta, scale);
        ShadowPose.root(e, m, tickDelta);
    }

    private static class Fury extends FeatureRenderer<RebelShadow, PlayerEntityModel<RebelShadow>> {
        Fury(FeatureRendererContext<RebelShadow, PlayerEntityModel<RebelShadow>> ctx) {
            super(ctx);
        }

        @Override
        public void render(MatrixStack matrices, VertexConsumerProvider buffers, int light, RebelShadow e,
                           float limbAngle, float limbDistance, float tickDelta, float age, float headYaw, float headPitch) {
            getContextModel().render(matrices, buffers.getBuffer(EYES), Liquid.BRIGHT, OverlayTexture.DEFAULT_UV);
            Liquid.draw(matrices, buffers, light, age, 0.8f, RED, -1, q -> {
                if (e.isOnGround()) {
                    q.puddle(0, 1.485f, 0, e.isClone() ? 0.7f : 1.15f, 0.92f);
                    if (!e.isClone()) q.tendrils(0, 1.49f, 0, 1.0f, 0.7f + e.phase() * 0.35f, 3 + e.phase(), 1.6f, 0.06f, 1);
                }
            });
            ShadowGearFeature.flames(getContextModel(), matrices, buffers, light, age, 0.8f, RED, 0.15f + 0.4f * Math.max(0, Drape.of(e.getId(), tickDelta).back()));
            matrices.push();
            getContextModel().body.rotate(matrices);
            Drape.View drape = Drape.of(e.getId(), tickDelta);
            if (e.phase() < 3) Liquid.draw(matrices, buffers, light, age, 0.6f, RED, -1, q -> ShadowGearFeature.cloak(q, 1.05f, drape, 1));
            matrices.pop();
            if (!e.isClone()) {
                matrices.push();
                getContextModel().head.rotate(matrices);
                Liquid.draw(matrices, buffers, light, age, 0.9f, RED, -1, q -> {
                    for (int i = 0; i < 7; i++) {
                        float w = (i - 3) * 0.4f;
                        ShadowGearFeature.horn(q, new Vector3f(MathHelper.sin(w) * 0.27f, -0.46f, -MathHelper.cos(w) * 0.24f), new Vector3f(MathHelper.sin(w) * 0.5f, -1, -MathHelper.cos(w) * 0.25f), i % 2 == 1 ? 0.4f : 0.24f, 0.045f);
                    }
                });
                matrices.pop();
            }
            if (e.isClone() || e.phase() < 3) return;
            boolean air = !e.isOnGround();
            matrices.push();
            getContextModel().body.rotate(matrices);
            Liquid.draw(matrices, buffers, light, age, 0.9f, RED, -1, q -> {
                ShadowGearFeature.wing(q, 1, 1, air ? 1 : 0.55f, 0, drape);
                ShadowGearFeature.wing(q, -1, 1, air ? 1 : 0.55f, 0, drape);
            });
            matrices.pop();
        }
    }
}
