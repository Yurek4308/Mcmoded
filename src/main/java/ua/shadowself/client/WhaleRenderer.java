package ua.shadowself.client;

import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.EntityRenderer;
import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import ua.shadowself.AbyssWhale;

/** Кит у грі: коробки на гнучкому хребті, жива шкура й краплі, що стікають із нього вгору. */
public class WhaleRenderer extends EntityRenderer<AbyssWhale> {
    private static final Brush.Cast BOXES = new Brush.Cast();
    private static final Brush.Drops DROPS = new Brush.Drops();

    public WhaleRenderer(EntityRendererFactory.Context ctx) {
        super(ctx);
    }

    @Override
    public Identifier getTexture(AbyssWhale entity) {
        return ShadowEntityRenderer.SILHOUETTE;
    }

    @Override
    public void render(AbyssWhale e, float yaw, float delta, MatrixStack m, VertexConsumerProvider buffers, int light) {
        float time = e.getWorld().getTime() % 100000 + delta;
        BOXES.clear();
        DROPS.clear();
        new Whale(e.along(delta), time).draw(BOXES, DROPS);
        Coat coat = Coat.of("whale", Hide.WHALE, WhaleSkin::new, e.getWorld().getTime());
        coat.boxes(BOXES, m, buffers, light, OverlayTexture.DEFAULT_UV, 0.85f + 0.15f * MathHelper.sin(time * 0.05f));
        coat.drops(DROPS, m, buffers, light);
    }
}
