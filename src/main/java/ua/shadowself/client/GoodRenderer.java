package ua.shadowself.client;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.EntityRenderer;
import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.client.render.model.json.ModelTransformationMode;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;
import ua.shadowself.FairGood;

/** Крам: висить над килимом, обертається й підпливає ближче, коли на нього дивляться. */
public class GoodRenderer extends EntityRenderer<FairGood> {
    public GoodRenderer(EntityRendererFactory.Context ctx) {
        super(ctx);
        shadowRadius = 0.18f;
    }

    @Override
    public Identifier getTexture(FairGood e) {
        return ShadowEntityRenderer.SILHOUETTE;
    }

    @Override
    public void render(FairGood e, float yaw, float delta, MatrixStack m, VertexConsumerProvider buffers, int light) {
        float time = e.age + delta + e.place() * 23, come = MathHelper.clamp((e.shown + delta - 16) / 14, 0, 1), near = MathHelper.lerp(delta, e.lastNear, e.near);
        boolean mine = Market.taken(e.place());
        if (come <= 0) return;
        come = come * come * (3 - 2 * come);
        m.push();
        m.translate(0, 0.12 + 0.045 * MathHelper.sin(time * 0.07f) + 0.10 * near, 0);
        float glow = come * (mine ? 0.12f : 0.34f + 0.3f * near);
        int hue = mine ? 0x8070A8 : 0xC79CFF;
        Metal.draw(m, buffers, LightmapTextureManager.MAX_LIGHT_COORDINATE, 1, o -> o.spot(new float[]{0, 0.14f, 0}, 0.95f, hue, glow));
        if (!mine) {
            float s = come * (1.05f + 0.35f * near);
            // Під поглядом повертається лицем до покупця
            float to = -MinecraftClient.getInstance().gameRenderer.getCamera().getYaw() + 180, spin = time * 1.6f;
            m.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(spin + MathHelper.wrapDegrees(to - spin) * near));
            m.scale(s, s, s);
            MinecraftClient.getInstance().getItemRenderer().renderItem(e.good(), ModelTransformationMode.GROUND, LightmapTextureManager.pack(13, 15), OverlayTexture.DEFAULT_UV, m, buffers, e.getWorld(), e.getId());
        }
        m.pop();
    }
}
