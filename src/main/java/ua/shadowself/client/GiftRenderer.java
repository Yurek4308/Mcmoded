package ua.shadowself.client;

import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.EntityRenderer;
import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import ua.shadowself.Pit;
import ua.shadowself.PitGift;

/** Крапля-дарунок: тремтить у повітрі, а зблизька видно, що в ній. */
public class GiftRenderer extends EntityRenderer<PitGift> {
    public GiftRenderer(EntityRendererFactory.Context ctx) {
        super(ctx);
    }

    @Override
    public Identifier getTexture(PitGift e) {
        return ShadowEntityRenderer.SILHOUETTE;
    }

    @Override
    public void render(PitGift e, float yaw, float delta, MatrixStack m, VertexConsumerProvider buffers, int light) {
        float time = e.age + delta, grow = Math.min(1, time / 14);
        boolean home = e.kind() == Pit.Gift.HOME;
        m.push();
        m.translate(0, 0.35 + 0.1 * MathHelper.sin(time * 0.08f + e.getId()), 0);
        float beat = 1 + 0.06f * MathHelper.sin(time * 0.17f + e.getId());
        m.scale(grow / beat, grow * beat, grow / beat);
        Liquid.draw(m, buffers, LightmapTextureManager.MAX_LIGHT_COORDINATE, time, 1.15f, home ? Liquid.GOLD : Liquid.VIOLET, 1, q -> q.orb(0, 0, 0, 0.44f, 1));
        m.pop();
        double far = dispatcher.getSquaredDistanceToCamera(e);
        float show = MathHelper.clamp((float) (11 - Math.sqrt(far)) / 3, 0, 1) * grow;
        if (show < 0.05f) return;
        int a = (int) (255 * show) << 24;
        line(e.kind().title(), 1.42f, 0.028f, a | (home ? 0xFFD98A : 0xF0E4FF), m, buffers);
        line(e.kind().about(), 1.12f, 0.018f, a | (home ? 0xD8B880 : 0xA88AD8), m, buffers);
    }

    private void line(Text t, float y, float size, int color, MatrixStack m, VertexConsumerProvider buffers) {
        TextRenderer font = getTextRenderer();
        m.push();
        m.translate(0, y, 0);
        m.multiply(dispatcher.getRotation());
        m.scale(size, -size, size);
        font.draw(t, -font.getWidth(t) / 2f, 0, color, false, m.peek().getPositionMatrix(), buffers, TextRenderer.TextLayerType.NORMAL, 0, LightmapTextureManager.MAX_LIGHT_COORDINATE);
        m.pop();
    }
}
