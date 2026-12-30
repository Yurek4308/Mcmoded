package ua.shadowself.client;

import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.block.entity.BlockEntityRenderer;
import net.minecraft.client.render.block.entity.BlockEntityRendererFactory;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.MathHelper;
import ua.shadowself.StarJar;

/** Зірка в банці: світить кольором місця, де стоїть. */
public final class StarJarRenderer implements BlockEntityRenderer<StarJar.Entity> {
    public StarJarRenderer(BlockEntityRendererFactory.Context ctx) {
    }

    @Override
    public void render(StarJar.Entity e, float delta, MatrixStack m, VertexConsumerProvider buffers, int light, int overlay) {
        if (e.getWorld() == null) return;
        if (e.color == 0 || e.getWorld().getTime() % 200 == 0) e.color = StarJar.color(e.getWorld(), e.getPos());
        float time = e.getWorld().getTime() % 720000 + delta + Math.floorMod(e.getPos().hashCode(), 997), beat = 0.9f + 0.1f * MathHelper.sin(time * 0.09f);
        int c = e.color;
        m.push();
        m.translate(0.5, 0.34 + 0.03 * MathHelper.sin(time * 0.06f), 0.5);
        WonderRenderer.jewel(m, buffers, 0, 0, 0, 0.42f * beat, c, 1, time);
        Metal.draw(m, buffers, Liquid.BRIGHT, 1, o -> {
            o.spot(new float[]{0, 0, 0}, 1.7f * beat, c, 0.3f);
            for (int i = 0; i < 5; i++) { // порошинки кружляють у склі
                float a = time * 0.03f + i * 2.4f, y = 0.17f * MathHelper.sin(time * 0.021f + i * 1.9f);
                o.spot(new float[]{MathHelper.cos(a) * 0.17f, y, MathHelper.sin(a) * 0.17f}, 0.055f, 0xFFFFFF, 0.6f + 0.4f * MathHelper.sin(time * 0.2f + i));
            }
        });
        m.pop();
    }
}
