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
import net.minecraft.client.render.model.json.ModelTransformationMode;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;
import net.minecraft.util.math.Vec3d;
import org.joml.Vector3f;
import ua.shadowself.AbyssEcho;
import ua.shadowself.ShadowSelf;

/** Людина зі спогаду: постать зі старого золота, крізь яку ледь видно світ. */
public class EchoRenderer extends EntityRenderer<AbyssEcho> {
    private static final Identifier[] SKINS = new Identifier[AbyssEcho.Who.values().length];

    static {
        for (AbyssEcho.Who w : AbyssEcho.Who.values()) SKINS[w.ordinal()] = ShadowSelf.id("textures/entity/echo/" + w.name().toLowerCase(java.util.Locale.ROOT) + ".png");
    }

    private static final Identifier LITTLE_EYES = ShadowSelf.id("textures/entity/echo/little_eyes.png"), FOLK_EYES = ShadowSelf.id("textures/entity/echo/folk_eyes.png");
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
        float come = MathHelper.clamp((e.shown + delta) / 14, 0, 1), go = e.going() ? MathHelper.clamp((e.fading + delta) / 24, 0, 1) : 0, alpha = (e.who() == AbyssEcho.Who.SELF ? 1 : e.who() == AbyssEcho.Who.LITTLE || e.who().folk() ? 0.96f : 0.88f) * come * (1 - go);
        if (alpha <= 0.02f) return;
        float time = e.age + delta, step = e.limbAnimator.getPos(delta), speed = Math.min(1, e.limbAnimator.getSpeed(delta)), low = pose(e, time, step, speed);
        Vector3f at = m.peek().getPositionMatrix().transformPosition(0, 0, 0, new Vector3f());
        Vec3d feet = new Vec3d(at.x, at.y, at.z), cam = dispatcher.camera.getPos();
        m.push();
        float size = e.getScale();
        m.translate(0, low * size + 0.35 * go * (e.who() == AbyssEcho.Who.HELPER ? 0 : 1) + (e.who() == AbyssEcho.Who.LITTLE || e.who() == AbyssEcho.Who.HELPER ? 0 : 0.03 * MathHelper.sin(time * 0.06f)), 0);
        m.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(180 - MathHelper.lerpAngleDegrees(delta, e.prevBodyYaw, e.bodyYaw)));
        m.scale(-0.9375f * size, -0.9375f * size, 0.9375f * size);
        m.translate(0, -1.501f, 0);
        if (e.who() == AbyssEcho.Who.HELPER) { // помічник зі зграї: рідкий, з ношею в руках
            float grow = come * (1 - go);
            Drench.pour(e, buffers, feet, cam, light, time, grow, 0.8f, 0xFFFFFF, 0xC79CFF, out -> {
                VertexConsumer body = out.getBuffer(RenderLayer.getEntityCutoutNoCull(getTexture(e)));
                for (ModelPart p : new ModelPart[]{model.head, model.hat, model.body, model.jacket, model.rightArm, model.rightSleeve, model.leftArm, model.leftSleeve, model.rightLeg, model.rightPants, model.leftLeg, model.leftPants}) p.render(m, body, light, OverlayTexture.DEFAULT_UV, -1);
                Drench.eyes(m, model.head);
            });
            if (grow > 0.8f) held(e, m, buffers, light);
            m.pop();
            return;
        }
        boolean folk = e.who().folk();
        boolean little = e.who() == AbyssEcho.Who.LITTLE, self = e.who() == AbyssEcho.Who.SELF || little || folk;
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
        if (little || folk) { // очі світяться крізь темряву
            m.push();
            if (child) {
                m.scale(1.32f, 1.32f, 1.32f);
                m.translate(0, -0.01f, 0);
            }
            draw(model.head, m, buffers.getBuffer(RenderLayer.getEyes(little ? LITTLE_EYES : FOLK_EYES)), alpha < 0.5f || e.stance() == AbyssEcho.Pose.SLEEP || (time + e.getId() * 13) % 130 < 5 ? 0 : 0xFFFFFFFF);
            m.pop();
        }
        if (folk && alpha > 0.5f) Gear.draw(e, model, new Props(m, buffers, light), time);
        if (e.asks() && alpha > 0.5f) { // чогось просить: над головою висить тепла крапля
            float bob = 0.04f * MathHelper.sin(time * 0.11f), beat = 0.8f + 0.2f * MathHelper.sin(time * 0.17f);
            Metal.draw(m, buffers, Liquid.BRIGHT, 1, o -> {
                o.spot(new float[]{0, -1.02f + bob, 0}, 0.62f, 0xFFB060, 0.5f * alpha * beat);
                o.spot(new float[]{0, -1.02f + bob, 0}, 0.2f, 0xFFF4D8, alpha);
                for (int i = 0; i < 3; i++) {
                    float a = time * 0.07f + i * MathHelper.TAU / 3;
                    o.spot(new float[]{0.2f * MathHelper.cos(a), -1.02f + bob + 0.05f * MathHelper.sin(a * 2), 0.2f * MathHelper.sin(a)}, 0.09f, 0xFFD890, 0.8f * alpha);
                }
            });
        }
        if (!self) Metal.draw(m, buffers, Liquid.BRIGHT, 1, o -> o.spot(new float[]{0, 0.55f, 0}, 2.6f, 0xFFC070, 0.16f * alpha));
        m.pop();
    }

    /** Те, що в руці, або ноша над головою. */
    private void held(AbyssEcho e, MatrixStack m, VertexConsumerProvider buffers, int light) {
        ItemStack stack = e.getMainHandStack();
        if (stack.isEmpty()) return;
        var items = MinecraftClient.getInstance().getItemRenderer();
        m.push();
        if (e.stance() == AbyssEcho.Pose.CARRY) {
            m.translate(0, -0.92f, 0);
            m.scale(-1.1f, -1.1f, 1.1f);
            items.renderItem(stack, ModelTransformationMode.GROUND, light, OverlayTexture.DEFAULT_UV, m, buffers, e.getWorld(), e.getId());
        } else {
            model.rightArm.rotate(m);
            m.multiply(RotationAxis.POSITIVE_X.rotationDegrees(-90));
            m.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(180));
            m.translate(1 / 16f, 0.125f, -0.625f);
            items.renderItem(e, stack, ModelTransformationMode.THIRD_PERSON_RIGHT_HAND, false, m, buffers, e.getWorld(), light, OverlayTexture.DEFAULT_UV, e.getId());
        }
        m.pop();
    }

    /** За столом: сидить, хоч що робить руками. */
    private float seated() {
        model.rightLeg.pitch = model.leftLeg.pitch = -1.45f;
        model.rightLeg.yaw = 0.16f;
        model.leftLeg.yaw = -0.16f;
        return -0.6f;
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
                if (e.who() == AbyssEcho.Who.LITTLE) low = 0.07f * Math.abs(MathHelper.sin(time * 0.3f)); // підстрибує з радощів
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
            case RIM -> { // сидить на цямринні й хитає ногами
                low = -0.6f;
                model.rightLeg.pitch = -1.1f + 0.32f * MathHelper.sin(time * 0.13f);
                model.leftLeg.pitch = -1.1f - 0.32f * MathHelper.sin(time * 0.13f);
                model.rightArm.pitch = model.leftArm.pitch = -0.25f;
                model.rightArm.roll = 0.32f;
                model.leftArm.roll = -0.32f;
                model.head.pitch = -0.16f + 0.08f * MathHelper.sin(time * 0.031f);
                model.head.roll = 0.12f * MathHelper.sin(time * 0.043f);
            }
            case HOP -> { // на одній нозі, руки в боки для рівноваги
                model.rightLeg.pitch = 0.9f;
                model.leftLeg.pitch = -0.1f;
                model.rightArm.roll = 1.15f + 0.2f * MathHelper.sin(time * 0.5f);
                model.leftArm.roll = -1.15f + 0.2f * MathHelper.sin(time * 0.5f);
                model.rightArm.pitch = model.leftArm.pitch = 0;
                model.head.pitch = 0.32f;
            }
            case SLEEP -> { // куняє, обхопивши коліна
                low = -0.6f;
                model.rightLeg.pitch = model.leftLeg.pitch = -1.9f;
                model.rightArm.pitch = model.leftArm.pitch = -1.25f;
                model.rightArm.yaw = 0.35f;
                model.leftArm.yaw = -0.35f;
                model.head.pitch = 0.62f + 0.05f * breath;
                model.head.roll = 0.14f;
            }
            case HOE -> { // жне: згинається й махає перед собою
                float cut = MathHelper.sin(time * 0.55f);
                model.body.pitch = 0.42f;
                model.head.pivotY += 1.2f;
                model.head.pitch = 0.5f;
                model.rightArm.pitch = -0.95f + 0.5f * cut;
                model.rightArm.yaw = -0.35f + 0.35f * cut;
                model.leftArm.pitch = -0.8f + 0.18f * cut;
                model.rightArm.pivotY += 1;
                model.leftArm.pivotY += 1;
                model.rightLeg.pivotZ = model.leftLeg.pivotZ = 3.6f;
                model.rightLeg.pitch = 0.18f;
                model.leftLeg.pitch = -0.25f;
            }
            case DIG -> { // по пояс у власній калюжі, а кирка бʼє вглиб
                low = -0.62f + 0.05f * MathHelper.sin(time * 0.35f);
                float beat = (time * 0.11f) % 1, k = beat < 0.62f ? beat / 0.62f : 1 - (beat - 0.62f) / 0.38f;
                k = k * k * (3 - 2 * k);
                model.rightArm.pitch = model.leftArm.pitch = -0.55f - 2.1f * k;
                model.rightArm.yaw = -0.3f;
                model.leftArm.yaw = 0.45f;
                model.body.pitch = 0.32f - 0.36f * k;
                model.head.pitch = 0.42f - 0.3f * k;
            }
            case CARRY -> { // ноша над головою
                model.rightArm.pitch = model.leftArm.pitch = -2.95f + 0.05f * MathHelper.sin(step * 0.66f);
                model.rightArm.roll = -0.16f;
                model.leftArm.roll = 0.16f;
                model.head.pitch = -0.12f;
                low = 0.03f * Math.abs(MathHelper.sin(step * 0.6662f)) * speed;
            }
            case OFFER -> { // показує крам: долонею вперед, раз на раз киває
                float nod = Math.max(0, MathHelper.sin(time * 0.055f + e.getId()));
                model.rightArm.pitch = -0.95f + 0.10f * MathHelper.sin(time * 0.09f);
                model.rightArm.yaw = 0.25f + 0.3f * MathHelper.sin(time * 0.045f);
                model.leftArm.pitch = -0.42f;
                model.leftArm.yaw = 0.4f;
                model.head.pitch = 0.1f + 0.2f * nod * nod * nod;
                model.head.roll = 0.07f * MathHelper.sin(time * 0.037f);
            }
            case RIDE -> { // верхи: ноги обабіч, руки на жердині
                low = -0.62f;
                model.rightLeg.pitch = model.leftLeg.pitch = -1.25f;
                model.rightLeg.yaw = 0.42f;
                model.leftLeg.yaw = -0.42f;
                model.rightArm.pitch = model.leftArm.pitch = -1.35f + 0.06f * MathHelper.sin(time * 0.085f);
                model.rightArm.yaw = -0.35f;
                model.leftArm.yaw = 0.35f;
                model.head.pitch = -0.12f + 0.1f * MathHelper.sin(time * 0.043f);
                model.head.yaw = 0.35f * MathHelper.sin(time * 0.03f + e.getId());
            }
            case EAT -> {
                float bite = MathHelper.sin(time * 0.16f + e.getId());
                low = -0.6f;
                model.rightLeg.pitch = model.leftLeg.pitch = -1.45f;
                model.rightLeg.yaw = 0.16f;
                model.leftLeg.yaw = -0.16f;
                if (e.gear() == AbyssEcho.CANDY && speed > 0.05f || e.gear() != AbyssEcho.MUG && e.getY() % 1 < 0.01) { // на ходу, а не за столом
                    low = 0;
                    model.rightLeg.pitch = model.leftLeg.pitch = 0;
                }
                model.rightArm.pitch = -1.15f - 0.75f * Math.max(0, bite);
                model.rightArm.yaw = -0.35f;
                model.leftArm.pitch = low == 0 ? 0 : -0.85f;
                model.head.pitch = 0.16f - 0.3f * Math.max(0, bite);
            }
            case CHAT -> { // балакає: руками показує, головою киває
                float a = time * 0.11f + e.getId() * 2;
                model.rightArm.pitch = -0.75f + 0.4f * MathHelper.sin(a);
                model.rightArm.yaw = 0.25f * MathHelper.sin(a * 0.7f);
                model.leftArm.pitch = -0.45f + 0.3f * MathHelper.sin(a * 0.8f + 1);
                model.head.yaw = 0.3f * MathHelper.sin(a * 0.4f);
                model.head.pitch = 0.1f * MathHelper.sin(a * 1.3f);
                if (e.getY() % 1 > 0.3) low = seated();
            }
            case LAUGH -> {
                float a = Math.abs(MathHelper.sin(time * 0.35f + e.getId()));
                model.head.pitch = -0.45f + 0.12f * a;
                model.body.pitch = -0.08f;
                model.rightArm.pitch = model.leftArm.pitch = -0.7f;
                model.rightArm.yaw = -0.5f;
                model.leftArm.yaw = 0.5f;
                low = 0.03f * a;
                if (e.getY() % 1 > 0.3) low = seated() + 0.03f * a;
            }
            case CLAP -> {
                float a = Math.abs(MathHelper.sin(time * 0.314f));
                model.rightArm.pitch = model.leftArm.pitch = -1.25f;
                model.rightArm.yaw = -0.12f - 0.45f * (1 - a);
                model.leftArm.yaw = 0.12f + 0.45f * (1 - a);
                model.head.pitch = -0.05f + 0.06f * a;
                low = 0.02f * a;
            }
            case CHEER -> { // стрибає, руки вгорі
                float a = Math.abs(MathHelper.sin(time * 0.26f + e.getId()));
                low = 0.22f * a;
                model.rightArm.pitch = -2.8f + 0.3f * MathHelper.sin(time * 0.5f);
                model.leftArm.pitch = -2.8f - 0.3f * MathHelper.sin(time * 0.5f);
                model.rightArm.roll = -0.2f;
                model.leftArm.roll = 0.2f;
                model.head.pitch = -0.2f;
                model.rightLeg.pitch = 0.2f * a;
                model.leftLeg.pitch = -0.25f * a;
            }
            case DANCE -> { // хоровод: руки в сусідів, ноги навхрест, на другий такт присідають
                double beat = (e.getWorld().getTime() + (time - e.age)) / 10.0;
                float a = (float) (beat % 2) * MathHelper.PI, hop = Math.abs(MathHelper.sin(a)), kick = MathHelper.sin(a);
                low = 0.12f * hop - 0.05f;
                model.rightArm.pitch = model.leftArm.pitch = -0.35f - 0.2f * hop;
                model.rightArm.roll = 1.25f + 0.12f * kick;
                model.leftArm.roll = -1.25f + 0.12f * kick;
                model.rightLeg.pitch = -0.75f * Math.max(0, kick);
                model.leftLeg.pitch = -0.75f * Math.max(0, -kick);
                model.rightLeg.roll = 0.22f * Math.max(0, kick);
                model.leftLeg.roll = -0.22f * Math.max(0, -kick);
                model.head.roll = 0.14f * kick;
                model.head.pitch = -0.1f;
            }
            case DRUM -> {
                double beat = (e.getWorld().getTime() + (time - e.age)) / 5.0;
                float a = (float) (beat % 2) * MathHelper.PI;
                model.rightArm.pitch = -0.95f - 0.5f * Math.max(0, MathHelper.sin(a));
                model.leftArm.pitch = -0.95f - 0.5f * Math.max(0, -MathHelper.sin(a));
                model.rightArm.yaw = -0.35f;
                model.leftArm.yaw = 0.35f;
                model.head.pitch = 0.1f + 0.12f * Math.abs(MathHelper.sin(a));
                low = 0.02f * Math.abs(MathHelper.sin(a));
            }
            case LUTE -> {
                float a = MathHelper.sin(time * 0.63f);
                model.rightArm.pitch = -0.85f + 0.16f * a;
                model.rightArm.yaw = -0.62f;
                model.leftArm.pitch = -1.15f + 0.05f * MathHelper.sin(time * 0.21f);
                model.leftArm.yaw = 0.65f + 0.12f * MathHelper.sin(time * 0.17f);
                model.head.pitch = 0.18f;
                model.head.roll = 0.12f * MathHelper.sin(time * 0.157f);
                model.head.yaw = 0.25f;
                low = 0.02f * Math.abs(MathHelper.sin(time * 0.157f));
            }
            case PIPE -> {
                float a = MathHelper.sin(time * 0.157f);
                model.rightArm.pitch = -1.42f + 0.05f * MathHelper.sin(time * 0.7f);
                model.rightArm.yaw = -0.5f;
                model.leftArm.pitch = -1.42f - 0.05f * MathHelper.sin(time * 0.8f);
                model.leftArm.yaw = 0.5f;
                model.body.roll = 0.07f * a;
                model.head.roll = 0.09f * a;
                model.head.pitch = 0.06f;
                model.rightLeg.pitch = -0.2f * Math.max(0, a);
            }
            case HOLD -> {
                model.rightArm.pitch = e.gear() == AbyssEcho.POLE ? -2.75f : -1.45f + 0.05f * breath;
                if (e.gear() == AbyssEcho.POLE) model.leftArm.pitch = -2.75f;
                low = 0.03f * Math.abs(MathHelper.sin(step * 0.6662f)) * speed;
            }
            case JUGGLE -> {
                float a = time * 0.42f;
                model.rightArm.pitch = -1.15f + 0.3f * MathHelper.sin(a);
                model.leftArm.pitch = -1.15f + 0.3f * MathHelper.sin(a + MathHelper.PI);
                model.rightArm.yaw = -0.15f + 0.2f * MathHelper.cos(a);
                model.leftArm.yaw = 0.15f - 0.2f * MathHelper.cos(a);
                model.head.pitch = -0.35f + 0.08f * MathHelper.sin(a * 0.5f);
            }
            case SKY -> { // дивиться, як горить небо
                model.head.pitch = -0.85f + 0.05f * breath;
                model.head.yaw = 0.25f * MathHelper.sin(time * 0.02f + e.getId());
                if (e.getId() % 3 == 0) {
                    model.rightArm.pitch = -2.2f;
                    model.rightArm.yaw = -0.2f;
                }
                if (e.getY() % 1 > 0.3 && !e.hasVehicle()) low = seated();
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
        if (e.gear() == AbyssEcho.STILTS) low += 1.35f;
        if ((e.gear() == AbyssEcho.BALLOON || e.gear() == AbyssEcho.BALLOONS || e.gear() == AbyssEcho.LAMP) && e.stance() != AbyssEcho.Pose.HOLD) model.leftArm.pitch = -1.25f + 0.05f * breath;
        if ((e.gear() == AbyssEcho.CANDY || e.gear() == AbyssEcho.MUG) && e.stance() == AbyssEcho.Pose.STAND) model.rightArm.pitch = -0.95f;
        model.hat.copyTransform(model.head);
        model.jacket.copyTransform(model.body);
        model.rightSleeve.copyTransform(model.rightArm);
        model.leftSleeve.copyTransform(model.leftArm);
        model.rightPants.copyTransform(model.rightLeg);
        model.leftPants.copyTransform(model.leftLeg);
        return low;
    }
}
