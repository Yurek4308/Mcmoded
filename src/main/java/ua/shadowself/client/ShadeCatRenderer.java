package ua.shadowself.client;

import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.CatEntityRenderer;
import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.passive.CatEntity;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import org.joml.Vector3f;

/** Кіт із тіні: звичайний кіт, тільки чорний, мокрий і з очима, що світяться. */
public class ShadeCatRenderer extends CatEntityRenderer {
    private static final Identifier SKIN = Identifier.ofVanilla("textures/entity/cat/all_black.png");

    public ShadeCatRenderer(EntityRendererFactory.Context ctx) {
        super(ctx);
        shadowRadius = 0.25f;
    }

    @Override
    public Identifier getTexture(CatEntity e) {
        return SKIN;
    }

    @Override
    public void render(CatEntity e, float yaw, float delta, MatrixStack m, VertexConsumerProvider buffers, int light) {
        Vector3f at = m.peek().getPositionMatrix().transformPosition(0, 0, 0, new Vector3f());
        Vec3d cam = dispatcher.camera.getPos();
        Drench.pour(e, buffers, new Vec3d(at.x, at.y, at.z), cam, light, e.age + delta, MathHelper.clamp((e.age + delta) / 16, 0, 1), 0.7f, 0x8A78B8, 0xFFD070, out -> super.render(e, yaw, delta, m, out, light));
    }
}
