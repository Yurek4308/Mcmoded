package ua.shadowself.client;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.model.ModelPart;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.EntityRenderer;
import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.client.render.entity.model.EntityModelLayers;
import net.minecraft.client.render.entity.model.PlayerEntityModel;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;
import ua.shadowself.AbyssEcho;
import ua.shadowself.ShadowSelf;

/** Людина зі спогаду: постать зі старого золота, крізь яку ледь видно світ. */
public class EchoRenderer extends EntityRenderer<AbyssEcho> {
    private static final Identifier[] SKINS = new Identifier[AbyssEcho.Who.values().length];

    static {
        for (AbyssEcho.Who w : AbyssEcho.Who.values()) SKINS[w.ordinal()] = ShadowSelf.id("textures/entity/echo/" + w.name().toLowerCase(java.util.Locale.ROOT) + ".png");
    }

    private final PlayerEntityModel<AbyssEcho> model;

    public EchoRenderer(EntityRendererFactory.Context ctx) {
        super(ctx);
        model = new PlayerEntityModel<>(ctx.getPart(EntityModelLayers.PLAYER), false);
        shadowRadius = 0;
    }

    @Override
    public Identifier getTexture(AbyssEcho e) {
        if (e.who() == AbyssEcho.Who.SELF) { // обличчя господаря: своє, а не той чорний силует, яким він тут ходить
            var net = MinecraftClient.getInstance().getNetworkHandler();
            var p = e.getWorld().getEntityById(e.owner());
            var entry = net == null || p == null ? null : net.getPlayerListEntry(p.getUuid());
            return entry == null ? ShadowEntityRenderer.SILHOUETTE : entry.getSkinTextures().texture();
        }
        return SKINS[e.who().ordinal()];
    }

    @Override
    protected boolean hasLabel(AbyssEcho e) {
        return false;
    }

    @Override
    public void render(AbyssEcho e, float yaw, float delta, MatrixStack m, VertexConsumerProvider buffers, int light) {
        float come = MathHelper.clamp((e.shown + delta) / 14, 0, 1), go = e.going() ? MathHelper.clamp((e.fading + delta) / 24, 0, 1) : 0, alpha = (e.who() == AbyssEcho.Who.SELF ? 1 : 0.88f) * come * (1 - go);
        if (alpha <= 0.02f) return;
        float time = e.age + delta, step = e.limbAnimator.getPos(delta), speed = Math.min(1, e.limbAnimator.getSpeed(delta)), low = pose(e, time, step, speed);
        m.push();
        float size = e.getScale();
        m.translate(0, low * size + 0.35 * go + 0.03 * MathHelper.sin(time * 0.06f), 0);
        m.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(180 - MathHelper.lerpAngleDegrees(delta, e.prevBodyYaw, e.bodyYaw)));
        m.scale(-0.9375f * size, -0.9375f * size, 0.9375f * size);
        m.translate(0, -1.501f, 0);
        boolean self = e.who() == AbyssEcho.Who.SELF;
        int color = (int) (255 * alpha) << 24 | 0xFFFFFF;
        VertexConsumer out = buffers.getBuffer(self ? RenderLayer.getEntityTranslucent(getTexture(e)) : RenderLayer.getEntityTranslucentEmissive(getTexture(e)));
        boolean child = e.who().child();
        m.push();
        if (child) { // у дітей голова більша
            m.scale(1.32f, 1.32f, 1.32f);
            m.translate(0, -0.01f, 0);
        }
        draw(model.head, m, out, color);
        draw(model.hat, m, out, color);
        m.pop();
        for (ModelPart p : new ModelPart[]{model.body, model.jacket, model.rightArm, model.rightSleeve, model.leftArm, model.leftSleeve, model.rightLeg, model.rightPants, model.leftLeg, model.leftPants}) draw(p, m, out, color);
        if (!self) Metal.draw(m, buffers, Liquid.BRIGHT, 1, o -> o.spot(new float[]{0, 0.55f, 0}, 2.6f, 0xFFC070, 0.16f * alpha));
        m.pop();
    }

    private static void draw(ModelPart p, MatrixStack m, VertexConsumer out, int color) {
        p.render(m, out, Liquid.BRIGHT, OverlayTexture.DEFAULT_UV, color);
    }

    /** Поза моделі; повертає, на скільки опустити тіло. */
    private float pose(AbyssEcho e, float time, float step, float speed) {
        for (ModelPart p : new ModelPart[]{model.head, model.body, model.rightArm, model.leftArm, model.rightLeg, model.leftLeg}) p.resetTransform();
        float breath = MathHelper.sin(time * 0.07f), low = 0;
        model.rightLeg.pitch = MathHelper.cos(step * 0.6662f) * 1.3f * speed;
        model.leftLeg.pitch = MathHelper.cos(step * 0.6662f + MathHelper.PI) * 1.3f * speed;
        model.rightArm.pitch = MathHelper.cos(step * 0.6662f + MathHelper.PI) * 1.1f * speed;
        model.leftArm.pitch = MathHelper.cos(step * 0.6662f) * 1.1f * speed;
        model.rightArm.roll = 0.06f + 0.03f * breath;
        model.leftArm.roll = -model.rightArm.roll;
        model.head.pitch = 0.05f * breath + 0.1f * speed;
        switch (e.stance()) {
            case WAVE -> {
                model.rightArm.pitch = 0;
                model.rightArm.roll = 2.45f + 0.35f * MathHelper.sin(time * 0.42f);
                model.head.roll = 0.09f * MathHelper.sin(time * 0.21f);
            }
            case GUARD -> {
                model.rightArm.pitch = -1.05f + 0.03f * breath;
                model.rightArm.yaw = -0.42f;
                model.leftArm.pitch = -1.05f + 0.03f * breath;
                model.leftArm.yaw = 0.42f;
                model.rightLeg.roll = 0.09f;
                model.leftLeg.roll = -0.09f;
            }
            case AIM -> {
                model.head.yaw = 0.35f;
                model.leftArm.pitch = -1.57f + 0.02f * breath;
                model.leftArm.yaw = 0.35f;
                model.rightArm.pitch = -1.52f;
                model.rightArm.yaw = -0.5f - 0.05f * breath;
                model.rightLeg.pitch = 0.16f;
                model.leftLeg.pitch = -0.16f;
            }
            case KNEEL -> {
                low = -0.34f;
                model.rightLeg.pitch = -1.35f;
                model.rightLeg.pivotY = 13.5f;
                model.leftLeg.pitch = 1.05f;
                model.leftLeg.pivotY = 13;
                model.rightArm.pitch = model.leftArm.pitch = -1.15f + 0.05f * breath;
                model.rightArm.yaw = 0.28f;
                model.leftArm.yaw = -0.28f;
                model.head.pitch = 0.18f;
            }
            case SIT -> {
                low = -0.6f;
                model.rightLeg.pitch = model.leftLeg.pitch = -1.45f;
                model.rightLeg.yaw = 0.16f;
                model.leftLeg.yaw = -0.16f;
                model.rightArm.pitch = model.leftArm.pitch = -0.72f;
                model.head.pitch = -0.1f + 0.06f * breath;
            }
            default -> {
            }
        }
        model.hat.copyTransform(model.head);
        model.jacket.copyTransform(model.body);
        model.rightSleeve.copyTransform(model.rightArm);
        model.leftSleeve.copyTransform(model.leftArm);
        model.rightPants.copyTransform(model.rightLeg);
        model.leftPants.copyTransform(model.leftLeg);
        return low;
    }
}
