package ua.shadowself.client;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.BipedEntityRenderer;
import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.client.render.entity.feature.FeatureRenderer;
import net.minecraft.client.render.entity.feature.FeatureRendererContext;
import net.minecraft.client.render.entity.model.BipedEntityModel;
import net.minecraft.client.render.entity.model.EntityModelLayers;
import net.minecraft.client.render.entity.model.PlayerEntityModel;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import org.joml.Vector3f;
import ua.shadowself.RiftShade;
import ua.shadowself.ShadowSelf;

/** Чужа тінь із розлому: холодні бірюзові очі, рвані лахи, а перед ударом - спалах, який не пропустиш. */
public class ShadeRenderer extends BipedEntityRenderer<RiftShade, PlayerEntityModel<RiftShade>> {
    public static final int TEAL = 0x2CE8B4;
    private static final RenderLayer EYES = RenderLayer.getEyes(ShadowSelf.id("textures/entity/rift_eyes.png"));

    public ShadeRenderer(EntityRendererFactory.Context ctx) {
        super(ctx, new PlayerEntityModel<>(ctx.getPart(EntityModelLayers.PLAYER), false), 0.45f);
        addFeature(new Rags(this));
    }

    @Override
    public Identifier getTexture(RiftShade entity) {
        return ShadowEntityRenderer.SILHOUETTE;
    }

    @Override
    public void render(RiftShade e, float yaw, float tickDelta, MatrixStack matrices, VertexConsumerProvider buffers, int light) {
        model.rightArmPose = e.kind() == RiftShade.Kind.ARCHER ? e.isUsingItem() ? BipedEntityModel.ArmPose.BOW_AND_ARROW : BipedEntityModel.ArmPose.ITEM : BipedEntityModel.ArmPose.ITEM;
        model.sneaking = e.kind() == RiftShade.Kind.STALKER; // переслідувач скрадається зігнувшись
        super.render(e, yaw, tickDelta, matrices, buffers, light);
    }

    @Override
    protected void scale(RiftShade e, MatrixStack matrices, float amount) {
        super.scale(e, matrices, amount);
        if (e.windup() > 0) { // тремтить, збираючи силу
            float age = e.age + amount;
            matrices.translate(0.018f * MathHelper.sin(age * 3.1f), 0, 0.018f * MathHelper.cos(age * 3.7f));
        }
    }

    @Override
    protected void setupTransforms(RiftShade e, MatrixStack m, float age, float bodyYaw, float tickDelta, float scale) {
        super.setupTransforms(e, m, age, bodyYaw, tickDelta, scale);
        ShadowPose.root(e, m, tickDelta);
    }

    private static class Rags extends FeatureRenderer<RiftShade, PlayerEntityModel<RiftShade>> {
        Rags(FeatureRendererContext<RiftShade, PlayerEntityModel<RiftShade>> ctx) {
            super(ctx);
        }

        @Override
        public void render(MatrixStack matrices, VertexConsumerProvider buffers, int light, RiftShade e,
                           float limbAngle, float limbDistance, float tickDelta, float age, float headYaw, float headPitch) {
            RiftShade.Kind kind = e.kind();
            PlayerEntityModel<RiftShade> model = getContextModel();
            boolean far = e.squaredDistanceTo(MinecraftClient.getInstance().gameRenderer.getCamera().getPos()) > 22 * 22;
            model.render(matrices, buffers.getBuffer(EYES), Liquid.BRIGHT, OverlayTexture.DEFAULT_UV);
            if (kind == RiftShade.Kind.BRUTE && (ua.shadowself.Limbs.mask(e) & ua.shadowself.Limbs.ARMS) == 0) ShadowGearFeature.gauntlets(model, e, matrices, buffers, light, tickDelta);
            float run = (float) Math.min(1, e.getVelocity().horizontalLength() * 4);
            Liquid.draw(matrices, buffers, light, age + e.getId() * 11, far ? 0 : 0.75f, TEAL, -1, q -> {
                if (e.isOnGround()) q.puddle(0, 1.485f, 0, kind == RiftShade.Kind.GUARDIAN ? 0.95f : 0.6f, 0.9f);
                if (kind == RiftShade.Kind.GUARDIAN) q.tendrils(0, 1.49f, 0, 0.85f, 0.9f, 5, 1.6f, 0.05f, 1);
            });
            if (!far) ShadowGearFeature.flames(model, matrices, buffers, light, age + e.getId() * 11, 0.75f, TEAL, 0.12f + run * 0.5f);
            matrices.push();
            model.body.rotate(matrices);
            Liquid.draw(matrices, buffers, light, age + e.getId() * 7, far ? 0 : 0.6f, TEAL, -1, q -> ShadowGearFeature.cloak(q, kind == RiftShade.Kind.GUARDIAN ? 1.1f : kind == RiftShade.Kind.STALKER ? 0.55f : 0.8f, Drape.of(e.getId(), tickDelta), 1));
            matrices.pop();
            if (kind == RiftShade.Kind.GUARDIAN) { // корона з рогів
                matrices.push();
                model.head.rotate(matrices);
                Liquid.draw(matrices, buffers, light, age, 0.9f, TEAL, -1, q -> {
                    for (int i = 0; i < 6; i++) {
                        float w = (i - 2.5f) * 0.55f;
                        ShadowGearFeature.horn(q, new Vector3f(MathHelper.sin(w) * 0.25f, -0.44f, -MathHelper.cos(w) * 0.2f), new Vector3f(MathHelper.sin(w) * 0.9f, -1, 0.35f), i == 0 || i == 5 ? 0.55f : 0.3f, 0.05f);
                    }
                });
                matrices.pop();
            }
            int warn = e.windup();
            if (warn <= 0) return;
            // Попередження: спалах в очах і на грудях, що стискається до самої миті удару
            float t = Math.min(1, (warn - tickDelta) / 20f), big = kind == RiftShade.Kind.STALKER ? 0.8f : 1.2f;
            Metal.draw(matrices, buffers, Liquid.BRIGHT, 1, o -> {
                float[] c = {0, -0.2f, -0.32f};
                o.spot(c, big * (0.5f + 0.9f * t), 0x1FE0A8, 0.7f);
                o.spot(c, 0.35f * big, 0xE8FFF8, 1 - 0.5f * t);
                for (int i = 0; i < 4; i++) {
                    float a = 0.78f + i * MathHelper.HALF_PI + t * 1.5f, len = big * (0.35f + 0.75f * t);
                    o.beam(c, new float[]{MathHelper.cos(a) * len, c[1] + MathHelper.sin(a) * len, c[2]}, 0.09f, 0x8CFFE0, 1 - 0.4f * t);
                }
            });
        }
    }
}
