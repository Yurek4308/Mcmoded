package ua.shadowself.client;

import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.block.entity.BlockEntityRenderer;
import net.minecraft.client.render.block.entity.BlockEntityRendererFactory;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.MathHelper;
import ua.shadowself.MothJar;

/** Нічниці в банці: кружляють довкола одна одної й сідають на скло перепочити. */
public final class MothJarRenderer implements BlockEntityRenderer<MothJar.Entity> {
    private static final Brush.Cast BOXES = new Brush.Cast();

    public MothJarRenderer(BlockEntityRendererFactory.Context ctx) {
    }

    @Override
    public void render(MothJar.Entity e, float delta, MatrixStack m, VertexConsumerProvider buffers, int light, int overlay) {
        if (e.getWorld() == null) return;
        float time = e.getWorld().getTime() % 720000 + delta;
        int seed = Math.floorMod(e.getPos().hashCode(), 997);
        BOXES.clear();
        Moth pen = new Moth(BOXES);
        for (int i = 0; i < 3; i++) {
            float a = seed + i * 2.1f, w = time * (0.05f + 0.013f * i) * (i % 2 == 0 ? 1 : -1) + a, r = 0.085f + 0.03f * MathHelper.sin(time * 0.041f + a);
            float x = r * MathHelper.cos(w), z = r * MathHelper.sin(w), y = 0.32f + 0.14f * MathHelper.sin(time * 0.033f + a * 3) + 0.02f * MathHelper.sin(time * 0.3f + a);
            float rest = MathHelper.clamp(MathHelper.sin(time * 0.012f + a * 5) * 4 - 2.4f, 0, 1); // сіла на скло
            float face = (i % 2 == 0 ? -w : MathHelper.PI - w) + 0.3f * MathHelper.sin(time * 0.2f + a);
            pen.one(MathHelper.lerp(rest, x, 0.17f * MathHelper.cos(a)), y, MathHelper.lerp(rest, z, 0.17f * MathHelper.sin(a)), face, -0.3f * (1 - rest), 0.2f + 0.04f * i, MathHelper.lerp(rest, 0.25f + 0.85f * MathHelper.sin(time * 0.95f + a * 3), 1.1f));
        }
        m.push();
        m.translate(0.5, 0, 0.5);
        Coat.of("moth", Hide.FOX, Moth.Skin::new, 0).boxes(BOXES, m, buffers, light, OverlayTexture.DEFAULT_UV, 1);
        Metal.draw(m, buffers, LightmapTextureManager.MAX_LIGHT_COORDINATE, 1, o -> o.spot(new float[]{0, 0.36f, 0}, 0.9f, 0xFFB860, 0.22f + 0.05f * MathHelper.sin(time * 0.07f + seed)));
        m.pop();
        BOXES.clear();
    }
}
