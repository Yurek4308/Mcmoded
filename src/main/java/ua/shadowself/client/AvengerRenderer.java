package ua.shadowself.client;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.BipedEntityRenderer;
import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.client.render.entity.LivingEntityRenderer;
import net.minecraft.client.render.entity.feature.FeatureRenderer;
import net.minecraft.client.render.entity.feature.FeatureRendererContext;
import net.minecraft.client.render.entity.model.BipedEntityModel;
import net.minecraft.client.render.entity.model.EntityModelLayers;
import net.minecraft.client.render.entity.model.PlayerEntityModel;
import net.minecraft.client.render.model.json.ModelTransformationMode;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;
import ua.shadowself.Avenger;

/** Кровник: кістки гравця, тіло {@link Reaver}, а в спині стирчить уламок саме тієї зброї, якою його ранили. */
public class AvengerRenderer extends BipedEntityRenderer<Avenger, PlayerEntityModel<Avenger>> {
    static final int VIOLET = 0xA05CFF;

    public AvengerRenderer(EntityRendererFactory.Context ctx) {
        super(ctx, new PlayerEntityModel<>(ctx.getPart(EntityModelLayers.PLAYER), false) {
            private final java.util.Map<Integer, Float> up = new java.util.HashMap<>();

            @Override
            public void setAngles(Avenger e, float limbs, float speed, float age, float headYaw, float headPitch) {
                super.setAngles(e, limbs, speed, age, headYaw, headPitch);
                float k = up.merge(e.getId(), e.mood() == Avenger.GUARDS ? 0.09f : -0.1f, (a, b) -> MathHelper.clamp(a + b, 0, 1));
                if (up.size() > 40) up.clear();
                k = k * k * (3 - 2 * k);
                if (k > 0) { // глухий захист: зброя впоперек, друга рука підпирає
                    rightArm.pitch = MathHelper.lerp(k, rightArm.pitch, -1.55f + 0.03f * MathHelper.sin(age * 0.2f));
                    rightArm.yaw = MathHelper.lerp(k, rightArm.yaw, -0.85f);
                    leftArm.pitch = MathHelper.lerp(k, leftArm.pitch, -1.35f);
                    leftArm.yaw = MathHelper.lerp(k, leftArm.yaw, 0.7f);
                    head.pitch += 0.22f * k;
                }
                if (e.mood() == Avenger.FLEES) { // біжить, тримаючись за рану
                    leftArm.pitch = -0.95f;
                    leftArm.yaw = 0.75f;
                    head.pitch += 0.25f;
                    body.pitch += 0.12f;
                }
            }
        }, 0.45f);
        addFeature(new Flesh(this));
    }

    static Vitals.Look look(Avenger e) {
        return new Vitals.Look() {
            @Override
            public int kind() {
                return 0;
            }

            @Override
            public Strands strands() {
                return Reaver.strands();
            }

            @Override
            public Biped body(Vitals v, float delta) {
                Reaver.State s = v.fill(new Reaver.State(), e, delta);
                s.from = e.from();
                s.scars = e.scars();
                s.cut = e.cut();
                s.rank = e.rank();
                s.spent = Beads.spent(e.getId()) ? 1 : 0;
                return new Reaver(s);
            }

            @Override
            public float[][][] rest(Biped body) {
                return ((Reaver) body).rest();
            }

            @Override
            public float puddle() {
                return 0.42f;
            }
        };
    }

    @Override
    public Identifier getTexture(Avenger e) {
        return ShadowEntityRenderer.SILHOUETTE;
    }

    @Override
    protected RenderLayer getRenderLayer(Avenger e, boolean body, boolean translucent, boolean outline) {
        return outline ? super.getRenderLayer(e, body, translucent, true) : null;
    }

    @Override
    public void render(Avenger e, float yaw, float delta, MatrixStack m, VertexConsumerProvider buffers, int light) {
        if (e.isInvisible()) return;
        model.rightArmPose = e.getMainHandStack().isEmpty() ? BipedEntityModel.ArmPose.EMPTY : BipedEntityModel.ArmPose.ITEM;
        if (!(buffers instanceof Umbra)) Vitals.of(e).puddle(e, m, buffers, light, VIOLET, delta);
        super.render(e, yaw, delta, m, buffers, light);
    }

    @Override
    protected void setupTransforms(Avenger e, MatrixStack m, float age, float bodyYaw, float delta, float scale) {
        super.setupTransforms(e, m, age, bodyYaw, delta, scale);
        ShadowPose.root(e, m, delta);
    }

    private static class Flesh extends FeatureRenderer<Avenger, PlayerEntityModel<Avenger>> {
        Flesh(FeatureRendererContext<Avenger, PlayerEntityModel<Avenger>> ctx) {
            super(ctx);
        }

        @Override
        public void render(MatrixStack m, VertexConsumerProvider buffers, int light, Avenger e, float limbAngle, float limbDistance, float delta, float age, float headYaw, float headPitch) {
            PlayerEntityModel<Avenger> model = getContextModel();
            Vitals v = Vitals.of(e);
            v.pose = ShadowPose.snapshot(model);
            Reaver body = (Reaver) look(e).body(v, delta);
            float[][][] hair = v.local(body.rest(), e, delta);
            float beat = 0.75f + 0.15f * MathHelper.sin((age + e.getId()) * 0.1f) + 0.25f * body.warn;
            Vitals.paint(m, buffers, light, LivingEntityRenderer.getOverlay(e, 0), Coat.of("avenger", Hide.AVENGE, Reaver.Skin::new, e.getWorld().getTime()), Math.min(1, beat), (c, ink, drops) -> body.draw(c, ink, drops, hair), body::lights);
            ItemStack shard = e.shard();
            if (!shard.isEmpty() && e.deathTime == 0) { // зайшла зі спини під лопатку, руків'я стирчить догори
                m.push();
                model.body.rotate(m);
                m.translate(0.13f, 0.1f, 0.2f);
                m.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(24));
                m.multiply(RotationAxis.POSITIVE_X.rotationDegrees(-38));
                m.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(90));
                m.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(45));
                m.scale(0.72f, 0.72f, 0.72f);
                MinecraftClient.getInstance().getItemRenderer().renderItem(shard, ModelTransformationMode.NONE, light, OverlayTexture.DEFAULT_UV, m, buffers, e.getWorld(), e.getId());
                m.pop();
            }
            int warn = e.windup();
            if (warn <= 0 || buffers instanceof Umbra) return;
            float t = Math.min(1, (warn - delta) / 20f);
            Metal.draw(m, buffers, Liquid.BRIGHT, 1, o -> {
                float[] c = {0, -0.2f, -0.32f};
                o.spot(c, 0.45f + 0.8f * t, 0x7A3CE0, 0.7f);
                o.spot(c, 0.33f, 0xF2E8FF, 1 - 0.5f * t);
                for (int i = 0; i < 4; i++) {
                    float a = 0.78f + i * MathHelper.HALF_PI + t * 1.5f, len = 0.35f + 0.7f * t;
                    o.beam(c, new float[]{MathHelper.cos(a) * len, c[1] + MathHelper.sin(a) * len, c[2]}, 0.08f, 0xC79BFF, 1 - 0.4f * t);
                }
            });
        }
    }
}
