package ua.shadowself.client;

import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.EntityRenderer;
import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import ua.shadowself.HomeShade;

/** Тінь біля хати: постать господаря з темної рідини, що сидить, махає або стає на захист. */
final class HomeShadeRenderer extends EntityRenderer<HomeShade> {
    HomeShadeRenderer(EntityRendererFactory.Context ctx) {
        super(ctx);
        shadowRadius = 0;
    }

    @Override
    public Identifier getTexture(HomeShade e) {
        return ShadowEntityRenderer.SILHOUETTE;
    }

    @Override
    public void render(HomeShade e, float yaw, float delta, MatrixStack m, VertexConsumerProvider buffers, int light) {
        if (e.who().isEmpty()) return;
        float time = e.age + delta, rise = MathHelper.lerp(delta, e.lastShown, e.shown);
        Likeness l = Likeness.of("home" + e.getId(), (ClientWorld) e.getWorld(), Likeness.profile(e.who()));
        l.sit = MathHelper.lerp(delta, e.lastSit, e.sit);
        l.alert = MathHelper.lerp(delta, e.lastAlert, e.alert);
        float w = time - e.wavedAt, b = time - e.blowAt;
        l.wave = w < 0 || w > 46 ? 0 : MathHelper.clamp(Math.min(w / 7, (46 - w) / 8), 0, 1);
        l.left = 0;
        l.right = b < 0 || b > 13 ? 0 : b < 3 ? -Moves.ease(b / 3) : b < 6 ? -1 + 2 * Moves.ease((b - 3) / 3) : 1 - Moves.ease((b - 6) / 7);
        float body = MathHelper.lerpAngleDegrees(delta, e.prevBodyYaw, e.bodyYaw), head = MathHelper.lerpAngleDegrees(delta, e.prevHeadYaw, e.headYaw);
        l.stand(e.getLerpedPos(delta), body, body + MathHelper.clamp(MathHelper.wrapDegrees(head - body), -70, 70), MathHelper.lerp(delta, e.prevPitch, e.getPitch()) + 6 * l.sit);
        l.limbAnimator.setSpeed(e.limbAnimator.getSpeed(delta));
        l.limbAnimator.updateLimbs(e.limbAnimator.getSpeed(delta), 1);
        Vec3d cam = dispatcher.camera.getPos();
        Liquid.draw(m, buffers, light, time, 0.6f, 1, q -> q.puddle(0, 0.03f, 0, (0.75f + 0.25f * l.sit) * rise, 0.95f));
        m.push();
        m.translate(0, -0.62 * Moves.ease(l.sit), 0);
        l.draw(m, buffers, cam, light, time, delta, rise, 0.5f, 0x54457C, l.alert > 0.4f ? 0xFF8E9A : 0xBFE4FF);
        m.pop();
        if (rise > 0.9f && dispatcher.getSquaredDistanceToCamera(e) < 100) name(e.who().getString("name"), 2.05 - 0.75 * l.sit, m, buffers, light);
    }

    private void name(String who, double y, MatrixStack m, VertexConsumerProvider buffers, int light) {
        TextRenderer font = getTextRenderer();
        m.push();
        m.translate(0, y, 0);
        m.multiply(dispatcher.getRotation());
        m.scale(0.022f, -0.022f, 0.022f);
        font.draw(who, -font.getWidth(who) / 2f, 0, 0xFFBFDCFF, false, m.peek().getPositionMatrix(), buffers, TextRenderer.TextLayerType.NORMAL, 0x500A0418, light);
        m.pop();
    }
}
