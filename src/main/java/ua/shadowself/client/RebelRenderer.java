package ua.shadowself.client;

import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.BipedEntityRenderer;
import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.client.render.entity.LivingEntityRenderer;
import net.minecraft.client.render.entity.feature.FeatureRenderer;
import net.minecraft.client.render.entity.feature.FeatureRendererContext;
import net.minecraft.client.render.entity.model.EntityModelLayers;
import net.minecraft.client.render.entity.model.PlayerEntityModel;
import net.minecraft.client.util.DefaultSkinHelper;
import net.minecraft.client.util.SkinTextures;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import ua.shadowself.RebelShadow;
import ua.shadowself.ShadowEntity;

/** Бунтівна тінь: твоє власне обличчя, тільки чорне й потріскане. З кожною фазою крізь нього проростає більше, див. {@link Rebel}. */
public class RebelRenderer extends BipedEntityRenderer<RebelShadow, PlayerEntityModel<RebelShadow>> {
    public static final int RED = 0xFF2A4A;
    /** У стільки разів темніша шкура господаря. */
    private static final int DUSK = 0xFF4C3640;

    private final PlayerEntityModel<RebelShadow> wide, slim;

    public RebelRenderer(EntityRendererFactory.Context ctx) {
        super(ctx, new PlayerEntityModel<>(ctx.getPart(EntityModelLayers.PLAYER), false), 0.5f);
        wide = model;
        slim = new PlayerEntityModel<>(ctx.getPart(EntityModelLayers.PLAYER_SLIM), true);
        addFeature(new Fury(this));
    }

    static Vitals.Look look(RebelShadow e) {
        return new Vitals.Look() {
            @Override
            public int kind() {
                return e.isClone() ? 1 : 0;
            }

            @Override
            public float rank() {
                return e.isClone() ? 1 : MathHelper.clamp(e.phase(), 1, 3);
            }

            @Override
            public Strands strands() {
                return Rebel.strands();
            }

            @Override
            public Biped body(Vitals v, float delta) {
                Rebel.State s = v.fill(new Rebel.State(), e, delta);
                s.rank = v.rank(delta);
                s.clone = e.isClone();
                return new Rebel(s);
            }

            @Override
            public float[][][] rest(Biped body) {
                return ((Rebel) body).rest();
            }

            @Override
            public float puddle() {
                return e.isClone() ? 0.5f : 0.62f + 0.22f * e.phase();
            }
        };
    }

    private static SkinTextures skin(RebelShadow e) {
        if (e.face() != null && e.getWorld().getPlayerByUuid(e.face()) instanceof AbstractClientPlayerEntity p) return p.getSkinTextures();
        return DefaultSkinHelper.getSkinTextures(e.face() == null ? e.getUuid() : e.face());
    }

    @Override
    public Identifier getTexture(RebelShadow e) {
        return skin(e).texture();
    }

    /** Модель малює {@link Fury}: темнішою, ніж уміє гра. */
    @Override
    protected RenderLayer getRenderLayer(RebelShadow e, boolean body, boolean translucent, boolean outline) {
        return outline ? super.getRenderLayer(e, body, translucent, true) : null;
    }

    @Override
    public void render(RebelShadow e, float yaw, float tickDelta, MatrixStack matrices, VertexConsumerProvider buffers, int light) {
        if (e.isInvisible()) return; // сховалась у калюжу
        model = skin(e).model() == SkinTextures.Model.SLIM ? slim : wide;
        boolean legs = Vitals.of(e).rank(tickDelta) < 2.5f;
        if (e.mimic()) legs = true;
        model.rightLeg.visible = model.leftLeg.visible = model.rightPants.visible = model.leftPants.visible = legs;
        if (e.mimic() && e.age > ShadowEntity.RISE) {
            super.render(e, yaw, tickDelta, matrices, buffers, light);
            return;
        }
        if ((e.age + tickDelta) > ShadowEntity.RISE) Vitals.of(e).puddle(e, matrices, buffers, light, RED, tickDelta);
        else Liquid.draw(matrices, buffers, light, e.age + tickDelta, 0.8f, RED, 1, q -> q.puddle(0, 0.03f, 0, 1.4f * Math.min(1, (e.age + tickDelta) / 6), 0.95f));
        super.render(e, yaw, tickDelta, matrices, buffers, light);
    }

    @Override
    protected float getShadowRadius(RebelShadow e) {
        return e.mimic() ? 0 : super.getShadowRadius(e);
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
            PlayerEntityModel<RebelShadow> model = getContextModel();
            int overlay = LivingEntityRenderer.getOverlay(e, 0);
            if (e.mimic()) { // точнісінько він. Лише тіні під ногами нема
                model.render(matrices, buffers.getBuffer(RenderLayer.getEntityTranslucent(skin(e).texture())), light, overlay, -1);
                return;
            }
            model.render(matrices, buffers.getBuffer(RenderLayer.getEntityCutoutNoCull(skin(e).texture())), light, overlay, DUSK);
            Vitals v = Vitals.of(e);
            v.pose = ShadowPose.snapshot(model);
            Rebel body = (Rebel) look(e).body(v, tickDelta);
            float[][][] hair = v.local(body.rest(), e, tickDelta);
            int phase = e.isClone() ? 1 : MathHelper.clamp(e.phase(), 1, 3);
            Coat coat = Coat.of("rebel_" + phase, Hide.REBEL, () -> new RebelSkin(phase), e.getWorld().getTime());
            Vitals.paint(matrices, buffers, light, overlay, coat, Math.min(1, 0.7f + 0.1f * phase + 0.15f * MathHelper.sin(age * 0.15f)), (c, ink, drops) -> body.draw(c, ink, drops, hair), body::lights);
            float wings = MathHelper.clamp(v.rank(tickDelta) - 2, 0, 1);
            if (e.isClone() || wings < 0.05f) return;
            boolean air = !e.isOnGround();
            Drape.View drape = Drape.of(e.getId(), tickDelta);
            matrices.push();
            model.body.rotate(matrices);
            Liquid.draw(matrices, buffers, light, age, 0.9f, RED, -1, q -> {
                ShadowGearFeature.wing(q, 1, wings, air ? 1 : 0.55f, 0, drape);
                ShadowGearFeature.wing(q, -1, wings, air ? 1 : 0.55f, 0, drape);
            });
            matrices.pop();
        }
    }
}
