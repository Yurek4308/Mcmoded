package ua.shadowself.client;

import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.BipedEntityRenderer;
import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.client.render.entity.LivingEntityRenderer;
import net.minecraft.client.render.entity.feature.FeatureRenderer;
import net.minecraft.client.render.entity.feature.FeatureRendererContext;
import net.minecraft.client.render.entity.model.BipedEntityModel;
import net.minecraft.client.render.entity.model.EntityModelLayers;
import net.minecraft.client.render.entity.model.PlayerEntityModel;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import ua.shadowself.RiftShade;

/** Чужа тінь із розлому: рухається на кістках гравця, а тіло в кожної своє, див. {@link Shade}. Перед ударом - спалах, який не проґавиш. */
public class ShadeRenderer extends BipedEntityRenderer<RiftShade, PlayerEntityModel<RiftShade>> {
    public static final int TEAL = 0x2CE8B4;

    public ShadeRenderer(EntityRendererFactory.Context ctx) {
        super(ctx, new PlayerEntityModel<>(ctx.getPart(EntityModelLayers.PLAYER), false) {
            @Override
            public void setAngles(RiftShade e, float limbs, float speed, float age, float headYaw, float headPitch) {
                super.setAngles(e, limbs, speed, age, headYaw, headPitch);
                float k = up.merge(e.getId(), e.guarded() ? 0.09f : -0.12f, (a, b) -> MathHelper.clamp(a + b, 0, 1));
                if (k <= 0) {
                    up.remove(e.getId());
                    return;
                }
                k = k * k * (3 - 2 * k); // руки сходяться перед обличчям
                rightArm.pitch = MathHelper.lerp(k, rightArm.pitch, -1.95f + 0.04f * MathHelper.sin(age * 0.2f));
                leftArm.pitch = MathHelper.lerp(k, leftArm.pitch, -1.85f - 0.04f * MathHelper.sin(age * 0.2f));
                rightArm.yaw = MathHelper.lerp(k, rightArm.yaw, -0.62f);
                leftArm.yaw = MathHelper.lerp(k, leftArm.yaw, 0.62f);
                head.pitch += 0.3f * k;
            }
        }, 0.45f);
        addFeature(new Flesh(this));
    }

    /** Наскільки громило вже затулився, за номером сутності. */
    private static final java.util.Map<Integer, Float> up = new java.util.HashMap<>();

    static Vitals.Look look(RiftShade e) {
        int kind = switch (e.kind()) {
            case STALKER -> Shade.STALKER;
            case BRUTE -> Shade.BRUTE;
            case ARCHER -> Shade.ARCHER;
            case GUARDIAN -> Shade.GUARDIAN;
        };
        return new Vitals.Look() {
            @Override
            public int kind() {
                return kind;
            }

            @Override
            public Strands strands() {
                return Shade.strands(kind);
            }

            @Override
            public Biped body(Vitals v, float delta) {
                Shade.State s = v.fill(new Shade.State(), e, delta);
                s.kind = kind;
                return new Shade(s);
            }

            @Override
            public float[][][] rest(Biped body) {
                return ((Shade) body).rest();
            }

            @Override
            public float puddle() {
                return kind == Shade.GUARDIAN ? 0.85f : kind == Shade.ARCHER ? 0.38f : 0.52f;
            }
        };
    }

    @Override
    public Identifier getTexture(RiftShade entity) {
        return ShadowEntityRenderer.SILHOUETTE;
    }

    /** Сама модель не малюється: вона лише тримає кістки. */
    @Override
    protected RenderLayer getRenderLayer(RiftShade e, boolean body, boolean translucent, boolean outline) {
        return outline ? super.getRenderLayer(e, body, translucent, true) : null;
    }

    @Override
    public void render(RiftShade e, float yaw, float tickDelta, MatrixStack matrices, VertexConsumerProvider buffers, int light) {
        if (e.isInvisible()) return; // сховався в калюжу
        model.rightArmPose = e.kind() == RiftShade.Kind.ARCHER ? e.isUsingItem() ? BipedEntityModel.ArmPose.BOW_AND_ARROW : BipedEntityModel.ArmPose.ITEM : BipedEntityModel.ArmPose.EMPTY;
        model.sneaking = e.kind() == RiftShade.Kind.STALKER; // переслідувач скрадається зігнувшись
        Vitals.of(e).puddle(e, matrices, buffers, light, TEAL, tickDelta);
        super.render(e, yaw, tickDelta, matrices, buffers, light);
    }

    @Override
    protected void scale(RiftShade e, MatrixStack matrices, float amount) {
        super.scale(e, matrices, amount);
        if (e.windup() > 0) { // тремтить, збираючи силу
            float age = e.age + amount;
            matrices.translate(0.018f * MathHelper.sin(age * 3.1f), 0, 0.018f * MathHelper.cos(age * 3.7f));
        }
    }

    @Override
    protected void setupTransforms(RiftShade e, MatrixStack m, float age, float bodyYaw, float tickDelta, float scale) {
        super.setupTransforms(e, m, age, bodyYaw, tickDelta, scale);
        ShadowPose.root(e, m, tickDelta);
    }

    /** Приймає вершини й нікуди їх не малює: модель проходить лише заради відсічених кінцівок. */
    private record Mute() implements VertexConsumer {
        @Override
        public void vertex(float x, float y, float z, int color, float u, float v, int overlay, int light, float nx, float ny, float nz) {
        }

        @Override
        public VertexConsumer vertex(float x, float y, float z) {
            return this;
        }

        @Override
        public VertexConsumer color(int r, int g, int b, int a) {
            return this;
        }

        @Override
        public VertexConsumer texture(float u, float v) {
            return this;
        }

        @Override
        public VertexConsumer overlay(int u, int v) {
            return this;
        }

        @Override
        public VertexConsumer light(int u, int v) {
            return this;
        }

        @Override
        public VertexConsumer normal(float x, float y, float z) {
            return this;
        }
    }

    private static class Flesh extends FeatureRenderer<RiftShade, PlayerEntityModel<RiftShade>> {
        Flesh(FeatureRendererContext<RiftShade, PlayerEntityModel<RiftShade>> ctx) {
            super(ctx);
        }

        @Override
        public void render(MatrixStack matrices, VertexConsumerProvider buffers, int light, RiftShade e,
                           float limbAngle, float limbDistance, float tickDelta, float age, float headYaw, float headPitch) {
            PlayerEntityModel<RiftShade> model = getContextModel();
            if (Stumps.mask != 0) {
                buffers.getBuffer(RenderLayer.getEntityCutoutNoCull(ShadowEntityRenderer.SILHOUETTE));
                model.render(matrices, new Mute(), light, OverlayTexture.DEFAULT_UV, -1);
            }
            Vitals v = Vitals.of(e);
            v.pose = ShadowPose.snapshot(model);
            Shade body = (Shade) look(e).body(v, tickDelta);
            float[][][] hair = v.local(body.rest(), e, tickDelta);
            float beat = 0.75f + 0.15f * MathHelper.sin((age + e.getId()) * 0.12f) + 0.25f * body.warn;
            Vitals.paint(matrices, buffers, light, LivingEntityRenderer.getOverlay(e, 0), Coat.shades(e.getWorld().getTime()), Math.min(1, beat), (c, ink, drops) -> body.draw(c, ink, drops, hair), body::lights);

            int warn = e.windup();
            if (warn <= 0) return;
            // Попередження: спалах в очах і на грудях, що стискається до самої миті удару
            float t = Math.min(1, (warn - tickDelta) / 20f), big = e.kind() == RiftShade.Kind.STALKER ? 0.8f : 1.2f;
            Metal.draw(matrices, buffers, Liquid.BRIGHT, 1, o -> {
                float[] c = {0, -0.2f, -0.32f};
                o.spot(c, big * (0.5f + 0.9f * t), 0x1FE0A8, 0.7f);
                o.spot(c, 0.35f * big, 0xE8FFF8, 1 - 0.5f * t);
                for (int i = 0; i < 4; i++) {
                    float a = 0.78f + i * MathHelper.HALF_PI + t * 1.5f, len = big * (0.35f + 0.75f * t);
                    o.beam(c, new float[]{MathHelper.cos(a) * len, c[1] + MathHelper.sin(a) * len, c[2]}, 0.09f, 0x8CFFE0, 1 - 0.4f * t);
                }
            });
        }
    }
}
