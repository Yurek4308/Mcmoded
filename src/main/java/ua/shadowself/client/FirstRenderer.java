package ua.shadowself.client;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumer;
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
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;
import org.joml.Matrix4f;
import ua.shadowself.AbyssLand;
import ua.shadowself.FirstLight;

/** Перша у грі: тіло з {@link First}, а довкола - її світло: промені, що метуть підлогу, й зарево перед спалахом. */
public class FirstRenderer extends BipedEntityRenderer<FirstLight, PlayerEntityModel<FirstLight>> {
    private static final FirstSkin SKIN = new FirstSkin();

    public FirstRenderer(EntityRendererFactory.Context ctx) {
        super(ctx, new Bones0(ctx), 0);
        addFeature(new Flesh(this));
    }

    /** Кістки: руки складені перед собою, наче тримають свічку; перед ударом розходяться. */
    private static class Bones0 extends PlayerEntityModel<FirstLight> {
        Bones0(EntityRendererFactory.Context ctx) {
            super(ctx.getPart(EntityModelLayers.PLAYER), false);
        }

        @Override
        public void setAngles(FirstLight e, float limb, float speed, float age, float headYaw, float headPitch) {
            super.setAngles(e, 0, 0, age, 0, headPitch);
            float w = e.windup() > 0 ? MathHelper.clamp(1 - e.windup() / (float) e.doing().warn, 0, 1) : 0, open = w * w * (3 - 2 * w), sway = MathHelper.sin(age * 0.05f);
            boolean flash = e.doing() == FirstLight.Trick.FLASH && e.windup() > 0;
            rightArm.pitch = leftArm.pitch = MathHelper.lerp(open, -0.75f + 0.04f * sway, flash ? -2.7f : -1.35f);
            rightArm.yaw = MathHelper.lerp(open, -0.38f, 0.25f);
            leftArm.yaw = -rightArm.yaw;
            rightArm.roll = MathHelper.lerp(open, 0.05f, flash ? 0.45f : 0.3f);
            leftArm.roll = -rightArm.roll;
            head.pitch = e.phase() == 0 || e.phase() == 4 ? 0.26f + 0.03f * sway : MathHelper.lerp(open, 0.1f, flash ? -0.35f : 0);
        }
    }

    static Vitals.Look look(FirstLight e) {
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
                return First.strands();
            }

            @Override
            public Biped body(Vitals v, float delta) {
                First.State s = v.fill(new First.State(), e, delta);
                s.near = s.far < 26;
                s.rank = v.rank(delta);
                s.blaze = MathHelper.lerp(delta, e.lastBlaze, e.blaze);
                return new First(s);
            }

            @Override
            public float[][][] rest(Biped body) {
                return ((First) body).rest();
            }

            @Override
            public float puddle() {
                return 0.01f;
            }
        };
    }

    @Override
    public Identifier getTexture(FirstLight entity) {
        return ShadowEntityRenderer.SILHOUETTE;
    }

    @Override
    protected RenderLayer getRenderLayer(FirstLight e, boolean body, boolean translucent, boolean outline) {
        return outline ? super.getRenderLayer(e, body, translucent, true) : null;
    }

    @Override
    protected boolean hasLabel(FirstLight e) {
        return false;
    }

    @Override
    public boolean shouldRender(FirstLight e, net.minecraft.client.render.Frustum frustum, double x, double y, double z) {
        return e.rays() > 0 || super.shouldRender(e, frustum, x, y, z);
    }

    @Override
    public void render(FirstLight e, float yaw, float delta, MatrixStack m, VertexConsumerProvider buffers, int light) {
        super.render(e, yaw, delta, m, buffers, Liquid.BRIGHT);
        float time = e.age + delta, blaze = MathHelper.lerp(delta, e.lastBlaze, e.blaze), warn = e.windup() > 0 && e.doing() == FirstLight.Trick.FLASH ? 1 - (e.windup() - delta) / e.doing().warn : 0;
        float down = (float) (AbyssLand.FLOOR - MathHelper.lerp(delta, e.prevY, e.getY()));
        Metal.draw(m, buffers, Liquid.BRIGHT, 1, o -> {
            o.spot(new float[]{0, 2, 0}, 7 * blaze + 12 * warn, 0xFFC26A, 0.2f * blaze + 0.3f * warn);
            for (int i = 0; i < 9; i++) { // повільні промені врізнобіч: далеко видно, де світло
                float a = i * 2.399f + time * 0.007f, up = MathHelper.sin(i * 1.9f + time * 0.011f), r = (4 + 3 * MathHelper.sin(i * 3.1f + time * 0.02f)) * blaze + 14 * warn;
                float[] c = {0, 2, 0}, p = {MathHelper.cos(a) * r, 2 + up * r * 0.7f, MathHelper.sin(a) * r};
                o.beam(c, p, 0.5f + 0.9f * warn, 0xFFD890, 0.13f * blaze + 0.4f * warn);
            }
        });
        // Світло лягає на дзеркальну підлогу; за спалахом воно заливає весь купол
        pond(buffers.getBuffer(RenderLayer.getLightning()), m.peek().getPositionMatrix(), down + 0.03f, 1.6f + 3 * blaze + 3 * warn, 6 + 15 * blaze + 14 * warn, 0.62f + 0.3f * warn, 0.24f + 0.14f * blaze + 0.4f * warn);
        if (e.rays() <= 0) return;
        float turn = MathHelper.lerp(delta, e.lastAngle, e.angle()), grow = MathHelper.clamp((e.rayAge + delta) / 14, 0, 1);
        Vec3d at = e.getLerpedPos(delta);
        Vec3d eye = new Vec3d(at.x, AbyssLand.FLOOR + 0.8, at.z);
        for (int i = 0; i < e.rays(); i++) {
            float a = turn + i * MathHelper.TAU / e.rays(), c = MathHelper.cos(a), s = MathHelper.sin(a);
            Vec3d end = eye.add(c * 38, 0, s * 38);
            var hit = e.getWorld().raycast(new RaycastContext(eye, end, RaycastContext.ShapeType.COLLIDER, RaycastContext.FluidHandling.NONE, e));
            float far = hit.getType() == HitResult.Type.MISS ? 38 : (float) hit.getPos().distanceTo(eye);
            Metal.draw(m, buffers, Liquid.BRIGHT, 1, o -> {
                float y = down + 0.8f;
                int bits = 10;
                for (int k = 0; k < bits; k++) { // шматками: далекий край інакше блід би разом із ближнім
                    float[] p = {c * far * k / bits, y, s * far * k / bits}, q = {c * far * (k + 1) / bits, y, s * far * (k + 1) / bits};
                    float pulse = 0.85f + 0.15f * MathHelper.sin(time * 0.8f - k * 1.3f);
                    o.beam(p, q, 1.5f * grow + 0.1f, 0xFF9A3C, 0.5f * grow * pulse);
                    o.beam(p, q, 0.75f * grow + 0.06f, 0xFFD27A, 0.85f * pulse * (0.3f + 0.7f * grow));
                    o.beam(p, q, 0.28f * grow + 0.03f, 0xFFFFFF, 1);
                    o.beam(new float[]{p[0], down + 0.04f, p[2]}, new float[]{q[0], down + 0.04f, q[2]}, 1.1f * grow, 0xFFB050, 0.35f * grow);
                }
                o.spot(new float[]{c * far, y, s * far}, 1.7f * grow, 0xFFF0C8, 0.9f);
            });
        }
    }

    /** Пляма світла на підлозі: яскрава посередині, довга й тиха по краях. Одним шаром, бо два затуляли б один одного. */
    private static void pond(VertexConsumer out, Matrix4f at, float y, float near, float far, float hot, float soft) {
        int n = 30;
        float[] r = {0, near, (near + far) * 0.5f, far}, a = {hot, soft, soft * 0.36f, 0};
        for (int k = 0; k < 3; k++) for (int i = 0; i < n; i++) for (int q = 0; q < 4; q++) {
            float w = (i + (q < 2 ? 1 : 0)) * MathHelper.TAU / n;
            int e = q == 1 || q == 2 ? k + 1 : k;
            out.vertex(at, MathHelper.cos(w) * r[e], y, MathHelper.sin(w) * r[e]).color(1, 0.76f - 0.05f * e, 0.44f - 0.05f * e, a[e]);
        }
    }

    private static class Flesh extends FeatureRenderer<FirstLight, PlayerEntityModel<FirstLight>> {
        Flesh(FeatureRendererContext<FirstLight, PlayerEntityModel<FirstLight>> ctx) {
            super(ctx);
        }

        @Override
        public void render(MatrixStack matrices, VertexConsumerProvider buffers, int light, FirstLight e, float limbAngle, float limbDistance, float tickDelta, float age, float headYaw, float headPitch) {
            Vitals v = Vitals.of(e);
            v.pose = ShadowPose.snapshot(getContextModel());
            First body = (First) look(e).body(v, tickDelta);
            float[][][] hair = v.local(body.rest(), e, tickDelta);
            SKIN.open = e.fights() && (e.windup() > 0 && e.doing() == FirstLight.Trick.FLASH || e.phase() == 3);
            Vitals.paint(matrices, buffers, Liquid.BRIGHT, LivingEntityRenderer.getOverlay(e, 0), Coat.of("first", Hide.FIRST, () -> SKIN, MinecraftClient.getInstance().world.getTime()), 1, (c, ink, drops) -> body.draw(c, ink, drops, hair), body::lights);
        }
    }
}
