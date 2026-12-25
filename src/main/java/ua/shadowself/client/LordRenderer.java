package ua.shadowself.client;

import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.BipedEntityRenderer;
import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.client.render.entity.LivingEntityRenderer;
import net.minecraft.client.render.entity.feature.FeatureRenderer;
import net.minecraft.client.render.entity.feature.FeatureRendererContext;
import net.minecraft.client.render.entity.model.EntityModelLayers;
import net.minecraft.client.render.entity.model.PlayerEntityModel;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;
import ua.shadowself.RiftLord;

/** Володар розломів у грі: кістки гравця, а тіло з {@link Lord}. Перед ударом розлом у грудях спалахує. */
public class LordRenderer extends BipedEntityRenderer<RiftLord, PlayerEntityModel<RiftLord>> {
    static final int COLOR = 0x4FC8F0;

    public LordRenderer(EntityRendererFactory.Context ctx) {
        super(ctx, new PlayerEntityModel<>(ctx.getPart(EntityModelLayers.PLAYER), false), 0.9f);
        addFeature(new Flesh(this));
    }

    static Vitals.Look look(RiftLord e) {
        return new Vitals.Look() {
            @Override
            public int kind() {
                return 0;
            }

            @Override
            public float rank() {
                return MathHelper.clamp(e.phase(), 1, 3);
            }

            @Override
            public Strands strands() {
                return Lord.strands();
            }

            @Override
            public Biped body(Vitals v, float delta) {
                Lord.State s = v.fill(new Lord.State(), e, delta);
                s.near = s.far < 26; // велетня роздивляються здалеку
                s.rank = v.rank(delta);
                return new Lord(s);
            }

            @Override
            public float[][][] rest(Biped body) {
                return ((Lord) body).rest();
            }

            @Override
            public float puddle() {
                return 1.05f + 0.1f * e.phase();
            }
        };
    }

    private static Coat coat(long time) {
        return Coat.of("lord", Hide.LORD, LordSkin::new, time);
    }

    @Override
    public Identifier getTexture(RiftLord entity) {
        return ShadowEntityRenderer.SILHOUETTE;
    }

    /** Сама модель не малюється: вона лише тримає кістки. */
    @Override
    protected RenderLayer getRenderLayer(RiftLord e, boolean body, boolean translucent, boolean outline) {
        return outline ? super.getRenderLayer(e, body, translucent, true) : null;
    }

    @Override
    public void render(RiftLord e, float yaw, float tickDelta, MatrixStack matrices, VertexConsumerProvider buffers, int light) {
        Vitals.of(e).puddle(e, matrices, buffers, light, COLOR, tickDelta);
        super.render(e, yaw, tickDelta, matrices, buffers, bright(light));
    }

    /** Глибокої ночі обладунок усе одно видно: він світиться сам від себе. */
    private static int bright(int light) {
        return LightmapTextureManager.pack(Math.max(7, LightmapTextureManager.getBlockLightCoordinates(light)), LightmapTextureManager.getSkyLightCoordinates(light));
    }

    @Override
    protected void setupTransforms(RiftLord e, MatrixStack m, float age, float bodyYaw, float tickDelta, float scale) {
        float rise = MathHelper.clamp(age / RiftLord.RISE, 0, 1);
        rise = rise * rise * (3 - 2 * rise);
        m.translate(0, (rise - 1) * 2.6f * scale, 0);
        super.setupTransforms(e, m, age, bodyYaw, tickDelta, scale);
        ShadowPose.root(e, m, tickDelta);
    }

    /** Тінь Володаря, що служить гравцеві: напівпрозора, без власної памʼяті. Матриця - у точці появи. */
    static void ghost(float age, float rise, float sink, float yaw, float time, MatrixStack m, VertexConsumerProvider buffers, int light) {
        Lord.State s = new Lord.State();
        s.pose = Vitals.stand();
        // Руки розведені, долоні вперед: тримає безодню
        float hold = MathHelper.clamp((age - 10) / 8, 0, 1) * (1 - sink);
        Moves.arm(s.pose, Moves.RIGHT_ARM, hold, -1.35f, 0.25f, 0.35f, 0.5f);
        Moves.arm(s.pose, Moves.LEFT_ARM, hold, -1.35f, -0.25f, -0.35f, 0.5f);
        Spine.settle(s.pose);
        s.time = time;
        s.rank = 3;
        s.warn = 0.35f + 0.35f * hold;
        s.near = true;
        m.push();
        m.translate(0, (rise - 1) * 4.6f - sink * 4.6f, 0);
        m.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(180 - yaw));
        m.scale(-1.9f, -1.9f, 1.9f);
        m.translate(0, -1.501f, 0);
        Lord body = new Lord(s);
        float[][][] hair = body.rest();
        Vitals.paint(m, buffers, bright(light), OverlayTexture.DEFAULT_UV, coat((long) time), 1, (c, ink, drops) -> body.draw(c, ink, drops, hair), body::lights);
        m.pop();
    }

    private static class Flesh extends FeatureRenderer<RiftLord, PlayerEntityModel<RiftLord>> {
        Flesh(FeatureRendererContext<RiftLord, PlayerEntityModel<RiftLord>> ctx) {
            super(ctx);
        }

        @Override
        public void render(MatrixStack matrices, VertexConsumerProvider buffers, int light, RiftLord e,
                           float limbAngle, float limbDistance, float tickDelta, float age, float headYaw, float headPitch) {
            Vitals v = Vitals.of(e);
            v.pose = ShadowPose.snapshot(getContextModel());
            Lord body = (Lord) look(e).body(v, tickDelta);
            float[][][] hair = v.local(body.rest(), e, tickDelta);
            float beat = 0.8f + 0.15f * MathHelper.sin(age * 0.1f) + 0.3f * body.warn;
            Vitals.paint(matrices, buffers, light, LivingEntityRenderer.getOverlay(e, 0), coat(e.getWorld().getTime()), Math.min(1, beat), (c, ink, drops) -> body.draw(c, ink, drops, hair), body::lights);

            int warn = e.windup();
            if (warn <= 0) return;
            // Попередження: промені з грудей збігаються докупи саме тоді, коли прийде удар
            float t = Math.min(1, (warn - tickDelta) / 22f);
            Metal.draw(matrices, buffers, Liquid.BRIGHT, 1, o -> {
                float[] c = {0, 0.25f, -0.4f};
                o.spot(c, 0.7f + 1.4f * t, 0x3AA8E8, 0.8f);
                o.spot(c, 0.5f, 0xFFF1C4, 1 - 0.5f * t);
                for (int i = 0; i < 6; i++) {
                    float a = i * MathHelper.TAU / 6 + t * 1.6f, len = 0.4f + 1.1f * t;
                    o.beam(c, new float[]{MathHelper.cos(a) * len, c[1] + MathHelper.sin(a) * len, c[2]}, 0.1f, i % 2 == 0 ? 0xFFE9A6 : 0x8FE9FF, 1 - 0.4f * t);
                }
            });
        }
    }
}
