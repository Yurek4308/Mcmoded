package ua.shadowself.client;

import net.minecraft.block.Block;
import net.minecraft.block.Blocks;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.EntityRenderer;
import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;
import ua.shadowself.DreamOre;

/** Блок руди з очима й короткими ніжками. */
public class OreRenderer extends EntityRenderer<DreamOre> {
    public OreRenderer(EntityRendererFactory.Context ctx) {
        super(ctx);
        shadowRadius = 0.35f;
    }

    @Override
    public void render(DreamOre e, float yaw, float delta, MatrixStack m, VertexConsumerProvider buffers, int light) {
        float run = Math.min(1, e.limbAnimator.getSpeed(delta) * 1.6f), step = e.limbAnimator.getPos(delta) * 1.5f, time = e.age + delta;
        m.push();
        m.multiply(RotationAxis.NEGATIVE_Y.rotationDegrees(MathHelper.lerpAngleDegrees(delta, e.prevBodyYaw, e.bodyYaw)));
        float hop = Math.abs(MathHelper.sin(step)) * 0.09f * run, breath = 0.015f * MathHelper.sin(time * 0.16f + e.getId());
        for (int side = -1; side <= 1; side += 2) {
            m.push();
            m.translate(side * 0.13f, 0.24f, 0);
            m.multiply(RotationAxis.POSITIVE_X.rotationDegrees(55 * run * MathHelper.sin(step + (side > 0 ? MathHelper.PI : 0))));
            box(Blocks.BLACK_CONCRETE, -0.045f, -0.24f, -0.045f, 0.09f, 0.26f, 0.09f, m, buffers, light);
            box(Blocks.BLACK_CONCRETE, -0.06f, -0.24f, -0.045f, 0.12f, 0.06f, 0.17f, m, buffers, light);
            m.pop();
        }
        m.translate(0, 0.2f + hop, 0);
        m.multiply(RotationAxis.POSITIVE_X.rotationDegrees(-9 * run)); // тікає, відкинувшись назад
        m.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(7 * run * MathHelper.sin(step)));
        m.push();
        m.scale(0.56f, 0.56f + breath, 0.56f);
        m.translate(-0.5, 0, -0.5);
        MinecraftClient.getInstance().getBlockRenderManager().renderBlockAsEntity(e.block(), m, buffers, light, OverlayTexture.DEFAULT_UV);
        m.pop();
        boolean blink = (e.age + e.getId() * 7) % 74 < 4;
        for (int side = -1; side <= 1; side += 2) {
            float tall = blink ? 0.02f : 0.12f, x = side * 0.115f;
            box(Blocks.WHITE_CONCRETE, x - 0.055f, 0.34f - tall / 2, 0.275f, 0.11f, tall, 0.02f, m, buffers, light);
            if (!blink) box(Blocks.BLACK_CONCRETE, x - 0.025f + 0.012f * side, 0.31f, 0.287f, 0.05f, 0.065f, 0.015f, m, buffers, light);
        }
        m.pop();
    }

    private static void box(Block b, float x, float y, float z, float w, float h, float d, MatrixStack m, VertexConsumerProvider buffers, int light) {
        m.push();
        m.translate(x, y, z);
        m.scale(w, h, d);
        MinecraftClient.getInstance().getBlockRenderManager().renderBlockAsEntity(b.getDefaultState(), m, buffers, light, OverlayTexture.DEFAULT_UV);
        m.pop();
    }

    @Override
    public Identifier getTexture(DreamOre e) {
        return ShadowEntityRenderer.SILHOUETTE;
    }
}
