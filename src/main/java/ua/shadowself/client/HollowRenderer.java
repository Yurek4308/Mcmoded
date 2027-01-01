package ua.shadowself.client;

import net.minecraft.client.model.ModelPart;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.BipedEntityRenderer;
import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.client.render.entity.feature.ArmorFeatureRenderer;
import net.minecraft.client.render.entity.feature.FeatureRenderer;
import net.minecraft.client.render.entity.feature.FeatureRendererContext;
import net.minecraft.client.render.entity.model.BipedEntityModel;
import net.minecraft.client.render.entity.model.EntityModelLayers;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import ua.shadowself.Hollow;

/** Порожні лати: саме залізо й меч, що висить у повітрі. Зсередини темно лише тоді, коли довкола темно. */
public class HollowRenderer extends BipedEntityRenderer<Hollow, HollowRenderer.Body> {
    public HollowRenderer(EntityRendererFactory.Context ctx) {
        super(ctx, new Body(ctx.getPart(EntityModelLayers.PLAYER)), 0);
        addFeature(new Dark(this));
        addFeature(new ArmorFeatureRenderer<>(this, new BipedEntityModel<>(ctx.getPart(EntityModelLayers.PLAYER_INNER_ARMOR)), new BipedEntityModel<>(ctx.getPart(EntityModelLayers.PLAYER_OUTER_ARMOR)), ctx.getModelManager()));
    }

    @Override
    public Identifier getTexture(Hollow e) {
        return ShadowEntityRenderer.SILHOUETTE;
    }

    /** Усередині нікого. */
    @Override
    protected RenderLayer getRenderLayer(Hollow e, boolean body, boolean translucent, boolean outline) {
        return outline ? super.getRenderLayer(e, body, translucent, true) : null;
    }

    /** Лати не падають набік, як убитий моб: вони просто перестають триматися купи. */
    @Override
    protected float getLyingAngle(Hollow e) {
        return 0;
    }

    @Override
    protected void setupTransforms(Hollow e, MatrixStack m, float age, float bodyYaw, float delta, float scale) {
        super.setupTransforms(e, m, age, bodyYaw, delta, scale);
        if (e.stage() == Hollow.WAKES) m.translate(0.016f * MathHelper.sin(age * 3.3f), 0.012f * Math.abs(MathHelper.sin(age * 2.1f)), 0.016f * MathHelper.cos(age * 2.7f));
        float k = Body.lean(e, delta);
        if (k != 0) { // у таран і в удар згори вкладається цілий
            m.translate(0, 0, -0.18f * k);
            m.multiply(net.minecraft.util.math.RotationAxis.POSITIVE_X.rotationDegrees(-16 * k));
        }
    }

    public static final class Body extends BipedEntityModel<Hollow> {
        Body(ModelPart root) {
            super(root);
        }

        private static float ease(float t) {
            t = MathHelper.clamp(t, 0, 1);
            return t * t * (3 - 2 * t);
        }

        /** Скільки вже занесено, скільки пройшов удар і скільки лишилося від пози. */
        private static float[] act(Hollow e, float delta) {
            Hollow.Trick t = e.trick();
            if (e.windup() > 0) return new float[]{ease((t.warn - e.windup() + delta) / (t.warn * 0.7f)), 0, 1};
            float s = e.since + delta, hold = t == Hollow.Trick.CHARGE ? 16 : t == Hollow.Trick.SMASH ? 17 : t == Hollow.Trick.SHADE ? 8 : t == Hollow.Trick.THRUST ? 7 : 5;
            return new float[]{1, t == Hollow.Trick.CHARGE ? 0 : ease(s / 3.4f), 1 - ease((s - hold) / 10)};
        }

        static float lean(Hollow e, float delta) {
            if (e.trick() == Hollow.Trick.SLASH || e.trick() == Hollow.Trick.SNUFF || e.trick() == Hollow.Trick.THRUST || e.trick() == Hollow.Trick.STOMP || e.trick() == Hollow.Trick.HURL || e.windup() == 0 && e.since > 60) return 0;
            float[] a = act(e, delta);
            if (e.trick() == Hollow.Trick.SHADE) return 0.3f * a[2] * a[1]; // спирається на меч, а не падає
            return a[2] * (e.trick() == Hollow.Trick.CHARGE ? a[0] : a[1] * 1.2f - a[0] * (1 - a[1]) * 0.6f);
        }

        @Override
        public void setAngles(Hollow e, float limb, float speed, float age, float headYaw, float headPitch) {
            float delta = MathHelper.clamp(age - e.age, 0, 1);
            boolean still = e.stage() == Hollow.STANDS;
            rightArmPose = leftArmPose = ArmPose.EMPTY;
            sneaking = false;
            super.setAngles(e, still ? 0 : limb, still ? 0 : speed, still ? 0 : age, headYaw, headPitch);
            if (still) { // як на стійці: руки трохи осторонь
                rightArm.roll = 0.10f;
                leftArm.roll = -0.10f;
                rightArm.pitch = -0.18f;
                leftArm.pitch = 0;
                rightLeg.roll = 0.03f;
                leftLeg.roll = -0.03f;
                hat.copyTransform(head);
                return;
            }
            rightArm.pitch = rightArm.pitch * 0.5f - 0.3f; // меч важкий
            rightLeg.pitch *= 0.8f;
            leftLeg.pitch *= 0.8f;
            if (e.windup() == 0 && e.since > 60) {
                hat.copyTransform(head);
                return;
            }
            float[] a = act(e, delta);
            switch (e.trick()) {
                case THRUST -> { // лікоть назад, вістря вперед
                    set(rightArm, a, -0.35f, 0.55f, 0.15f, -1.62f, -0.12f, 0);
                    set(leftArm, a, -1.2f, -0.35f, 0, 0.5f, 0, -0.35f);
                    body.yaw = a[2] * MathHelper.lerp(a[1], 0.5f * a[0], -0.35f);
                }
                case SHADE -> { // встромлює меч собі під ноги, просто у власну тінь
                    set(rightArm, a, -2.7f, -0.35f, 0, -0.62f, -0.5f, 0);
                    set(leftArm, a, -2.65f, 0.4f, 0, -0.62f, 0.55f, 0);
                    head.pitch = MathHelper.lerp(a[0] * a[2], head.pitch, 0.42f);
                }
                case STOMP -> { // нога догори, руки врозтіч, і всією вагою в землю
                    float up = a[0] * (1 - a[1]) * a[2];
                    rightLeg.pitch = MathHelper.lerp(a[2], rightLeg.pitch, -1.35f * up + 0.1f * a[1]);
                    rightLeg.pivotY -= 2.5f * up;
                    leftLeg.pitch = MathHelper.lerp(a[2], leftLeg.pitch, 0.12f * up - 0.2f * a[1]);
                    set(rightArm, a, -0.5f, 0, 0.95f, -0.35f, 0, 0.3f);
                    set(leftArm, a, -0.5f, 0, -0.95f, -0.35f, 0, -0.3f);
                    head.pitch = MathHelper.lerp(a[0] * a[2], head.pitch, 0.5f);
                }
                case HURL -> { // заносить меча з-за спини й пускає колом
                    set(rightArm, a, -1.5f, 1.35f, 0.2f, -1.5f, -0.75f, 0);
                    set(leftArm, a, -1.3f, 0.2f, 0, 0.55f, 0, -0.4f);
                    body.yaw = a[2] * MathHelper.lerp(a[1], 0.7f * a[0], -0.55f);
                }
                case SLASH -> {
                    set(rightArm, a, -1.75f, 0.95f, 0.35f, -1.15f, -1.05f, 0.1f);
                    set(leftArm, a, -0.5f, 0.2f, -0.2f, 0.45f, 0, -0.35f);
                    body.yaw = a[2] * MathHelper.lerp(a[1], 0.38f * a[0], -0.42f);
                }
                case SMASH -> {
                    set(rightArm, a, -3.0f, -0.18f, 0, -0.75f, -0.35f, 0);
                    set(leftArm, a, -2.95f, 0.25f, 0, -0.75f, 0.45f, 0);
                }
                case CHARGE -> {
                    set(leftArm, a, -1.25f, 0.75f, 0, -1.25f, 0.75f, 0);
                    set(rightArm, a, 0.75f, 0, 0.25f, 0.75f, 0, 0.25f);
                    body.yaw = -0.5f * a[0] * a[2];
                    head.pitch = MathHelper.lerp(a[0] * a[2], head.pitch, 0.35f);
                }
                case SNUFF -> set(rightArm, a, -2.5f, 0.1f, 0, -0.9f, -0.1f, 0);
            }
            flow(e, age);
            hat.copyTransform(head);
        }

        /** Удар перетікає в удар: руки не перескакують, а доганяють. */
        private void flow(Hollow e, float age) {
            float dt = age - e.posed, k = e.posed < 0 || dt < 0 || dt > 4 ? 1 : 1 - (float) Math.exp(-dt * 1.35f);
            e.posed = age;
            float[] now = {rightArm.pitch, rightArm.yaw, rightArm.roll, leftArm.pitch, leftArm.yaw, leftArm.roll, body.yaw};
            for (int i = 0; i < 7; i++) e.arms[i] += (now[i] - e.arms[i]) * k;
            rightArm.setAngles(e.arms[0], e.arms[1], e.arms[2]);
            leftArm.setAngles(e.arms[3], e.arms[4], e.arms[5]);
            body.yaw = e.arms[6];
        }

        private static void set(ModelPart p, float[] a, float pitch, float yaw, float roll, float toPitch, float toYaw, float toRoll) {
            float k = a[0] * a[2];
            p.pitch = MathHelper.lerp(k, p.pitch, MathHelper.lerp(a[1], pitch, toPitch));
            p.yaw = MathHelper.lerp(k, p.yaw, MathHelper.lerp(a[1], yaw, toYaw));
            p.roll = MathHelper.lerp(k, p.roll, MathHelper.lerp(a[1], roll, toRoll));
        }
    }

    /** Коли гасне світло, тінь заходить досередини: темрява в щілинах і двоє очей під забралом. А на світлі з коміра лише тягнеться дим. */
    private static final class Dark extends FeatureRenderer<Hollow, Body> {
        Dark(FeatureRendererContext<Hollow, Body> ctx) {
            super(ctx);
        }

        @Override
        public void render(MatrixStack m, VertexConsumerProvider buffers, int light, Hollow e, float limb, float speed, float delta, float age, float yaw, float pitch) {
            if (buffers instanceof Umbra || !e.isAlive()) return;
            float in = MathHelper.lerp(delta, e.lastInside, e.inside);
            Body b = getContextModel();
            if (in > 0.02f) {
                b.setVisible(true);
                m.push();
                m.scale(0.985f, 0.985f, 0.985f);
                b.render(m, buffers.getBuffer(RenderLayer.getEntityTranslucent(ShadowEntityRenderer.SILHOUETTE)), light, OverlayTexture.DEFAULT_UV, (int) (240 * in) << 24 | 0x140B26);
                m.pop();
                m.push();
                b.head.rotate(m);
                float blink = MathHelper.sin(age * 0.07f) > 0.985f ? 0.1f : 1;
                Metal.draw(m, buffers, Liquid.BRIGHT, 1, o -> {
                    for (int s = -1; s <= 1; s += 2) o.spot(new float[]{s * 0.115f, -0.235f, -0.275f}, 0.17f * blink, 0xC9A2FF, in);
                });
                m.pop();
            }
            boolean open = e.getEquippedStack(EquipmentSlot.HEAD).isEmpty();
            Metal.draw(m, buffers, light, 1, o -> {
                for (int i = 0; i < 4; i++) {
                    float t = (age * 0.017f + i * 0.25f) % 1, w = i * 2.1f + age * 0.03f, y = -0.02f - t * (open ? 0.75f : 0.5f), x = 0.09f * MathHelper.sin(w), z = 0.09f * MathHelper.cos(w);
                    o.smoke(new float[]{x, y, z}, new float[]{x, y, z}, 0.16f + 0.2f * t, 0.16f + 0.2f * t, 0x120A20, (open ? 0.6f : 0.25f) * MathHelper.sin(t * MathHelper.PI), 0);
                }
            });
        }
    }
}
