package ua.shadowself.client;

import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.feature.EyesFeatureRenderer;
import net.minecraft.client.render.entity.feature.FeatureRendererContext;
import net.minecraft.client.render.entity.model.WolfEntityModel;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.passive.WolfEntity;
import ua.shadowself.ShadowSelf;

/** Очі чорнильних вовків світяться в темряві. */
final class WolfEyes extends EyesFeatureRenderer<WolfEntity, WolfEntityModel<WolfEntity>> {
    private static final RenderLayer EYES = RenderLayer.getEyes(ShadowSelf.id("textures/entity/wolf_ink_eyes.png"));

    WolfEyes(FeatureRendererContext<WolfEntity, WolfEntityModel<WolfEntity>> ctx) {
        super(ctx);
    }

    @Override
    public void render(MatrixStack m, VertexConsumerProvider buffers, int light, WolfEntity e, float limb, float speed, float delta, float age, float yaw, float pitch) {
        if (e.getVariant().matchesId(ShadowSelf.id("ink"))) super.render(m, buffers, light, e, limb, speed, delta, age, yaw, pitch);
    }

    @Override
    public RenderLayer getEyesTexture() {
        return EYES;
    }
}
