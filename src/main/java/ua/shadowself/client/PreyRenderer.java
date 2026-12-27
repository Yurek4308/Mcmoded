package ua.shadowself.client;

import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.EntityRenderer;
import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.client.render.entity.LivingEntityRenderer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.Entity;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;
import net.minecraft.util.math.Vec3d;
import ua.shadowself.AbyssEel;
import ua.shadowself.AbyssHound;

/** Хижаки Безодні: гончі й мурена. */
final class PreyRenderer {
    private static final Brush.Cast BOXES = new Brush.Cast();
    private static final Brush.Drops DROPS = new Brush.Drops();

    private PreyRenderer() {
    }

    abstract static class Of<T extends Entity> extends EntityRenderer<T> {
        Of(EntityRendererFactory.Context ctx, float shadow) {
            super(ctx);
            shadowRadius = shadow;
        }

        @Override
        public Identifier getTexture(T e) {
            return ShadowEntityRenderer.SILHOUETTE;
        }
    }

    static final class OfHound extends Of<AbyssHound> {
        OfHound(EntityRendererFactory.Context ctx) {
            super(ctx, 0.5f);
        }

        @Override
        public void render(AbyssHound e, float yaw, float delta, MatrixStack m, VertexConsumerProvider buffers, int light) {
            float time = e.age + delta, body = MathHelper.lerpAngleDegrees(delta, e.prevBodyYaw, e.bodyYaw), head = MathHelper.lerpAngleDegrees(delta, e.prevHeadYaw, e.headYaw), speed = Math.min(1, e.limbAnimator.getSpeed(delta));
            Hound h = new Hound(time);
            h.seed = e.getId() % 100;
            h.run = e.mood(0, delta);
            h.step = e.limbAnimator.getPos(delta) * 0.6662f * (1 + 0.3f * h.run);
            h.stride = Math.min(1, speed * 1.6f);
            h.low = e.mood(1, delta);
            h.howl = e.mood(2, delta);
            h.snarl = e.mood(3, delta);
            h.sniff = e.mood(4, delta);
            h.air = e.mood(5, delta);
            h.tug = e.mood(6, delta);
            h.skid = e.mood(7, delta);
            h.bank = e.mood(8, delta);
            h.coil = e.mood(9, delta);
            h.cower = e.mood(10, delta);
            h.yaw = -MathHelper.clamp(MathHelper.wrapDegrees(head - body), -75, 75) * MathHelper.RADIANS_PER_DEGREE;
            h.pitch = MathHelper.lerp(delta, e.prevPitch, e.getPitch()) * MathHelper.RADIANS_PER_DEGREE;
            BOXES.clear();
            DROPS.clear();
            h.draw(BOXES, DROPS);
            float k = e.getScale(), gone = e.deathTime > 0 ? Math.min(1, (e.deathTime + delta) / 19) : 0;
            m.push();
            m.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(-body));
            // Помираючи, не падає набік, а стікає в землю
            m.scale(k * (1 + 0.7f * gone), k * (1 - gone * gone), k * (1 + 0.7f * gone));
            Coat coat = Coat.of("abyss_hound", Hide.HOUND, Hound.Skin::new, e.getWorld().getTime() / 2 * 2);
            coat.boxes(BOXES, m, buffers, light, LivingEntityRenderer.getOverlay(e, 0), 0.95f);
            coat.drops(DROPS, m, buffers, light);
            m.pop();
            if (h.coil > 0.1f) { // спалах в очах: зараз стрибне
                Vec3d f = Vec3d.fromPolar(0, head).multiply(0.85 * k);
                Metal.draw(m, buffers, Liquid.BRIGHT, 1, o -> {
                    float[] at = {(float) f.x, 0.62f * k, (float) f.z};
                    o.spot(at, 1.1f * k, 0x1FE0A8, 0.75f * h.coil);
                    o.spot(at, 0.4f * k, 0xE8FFF8, h.coil);
                });
            }
            super.render(e, yaw, delta, m, buffers, light);
        }
    }

    static final class OfEel extends Of<AbyssEel> {
        OfEel(EntityRendererFactory.Context ctx) {
            super(ctx, 0);
        }

        @Override
        public boolean shouldRender(AbyssEel e, net.minecraft.client.render.Frustum frustum, double x, double y, double z) {
            return true;
        }

        @Override
        protected int getBlockLight(AbyssEel e, net.minecraft.util.math.BlockPos pos) {
            return Math.max(9, super.getBlockLight(e, pos));
        }

        @Override
        public void render(AbyssEel e, float yaw, float delta, MatrixStack m, VertexConsumerProvider buffers, int light) {
            Vec3d now = e.getLerpedPos(delta);
            // Дорога, якою пропливла голова: тіло лежить уздовж неї
            int n = e.trail.size();
            float[][] p = new float[n + 2][];
            float[] far = new float[n + 2];
            Vec3d last = now;
            p[0] = new float[]{0, 0.45f, 0};
            int c = 1;
            for (int i = 0; i < n; i++) {
                Vec3d at = e.trail.get(i);
                double d = at.distanceTo(last);
                if (d < 1e-4) continue;
                far[c] = far[c - 1] + (float) d;
                p[c++] = new float[]{(float) (at.x - now.x), (float) (at.y - now.y) + 0.45f, (float) (at.z - now.z)};
                last = at;
            }
            int count = c;
            float head = MathHelper.lerpAngleDegrees(delta, e.prevYaw, e.getYaw()) * MathHelper.RADIANS_PER_DEGREE, tilt = MathHelper.lerp(delta, e.prevPitch, e.getPitch()) * MathHelper.RADIANS_PER_DEGREE;
            Eel.Spine spine = s -> {
                int i = 1;
                while (i < count && far[i] < s) i++;
                if (i >= count) { // слід іще закороткий: далі просто назад
                    float[] a = p[count - 1];
                    float over = s - far[count - 1];
                    return new float[]{a[0] + MathHelper.sin(head) * over, a[1] + MathHelper.sin(tilt) * over, a[2] - MathHelper.cos(head) * over};
                }
                float k = (s - far[i - 1]) / Math.max(1e-5f, far[i] - far[i - 1]);
                float[] a = p[i - 1], b = p[i];
                return new float[]{a[0] + (b[0] - a[0]) * k, a[1] + (b[1] - a[1]) * k, a[2] + (b[2] - a[2]) * k};
            };
            float time = e.age + delta, gone = e.deathTime > 0 ? Math.min(1, (e.deathTime + delta) / 19) : 0;
            Eel b = new Eel(spine, time);
            b.gape = MathHelper.lerp(delta, e.lastGape, e.gape);
            b.dim = MathHelper.lerp(delta, e.lastDim, e.dim);
            b.yaw = -head;
            b.pitch = tilt;
            BOXES.clear();
            DROPS.clear();
            b.draw(BOXES, DROPS);
            m.push();
            m.translate(0, 0.45 * gone, 0);
            m.scale(1, 1 - 0.9f * gone, 1);
            Coat coat = Coat.of("abyss_eel", Hide.EEL, Eel.Skin::new, e.getWorld().getTime());
            coat.boxes(BOXES, m, buffers, light, LivingEntityRenderer.getOverlay(e, 0), 1 - 0.6f * b.dim);
            coat.drops(DROPS, m, buffers, light);
            m.pop();
            float hot = Math.max(0, b.gape - 0.3f) / 0.7f;
            if (hot > 0.02f && gone == 0) Metal.draw(m, buffers, Liquid.BRIGHT, 1, o -> { // у пащі розгоряється світло
                float[] at = {-MathHelper.sin(head) * 0.7f * MathHelper.cos(tilt), 0.42f - MathHelper.sin(tilt) * 0.7f, MathHelper.cos(head) * 0.7f * MathHelper.cos(tilt)};
                o.spot(at, 2.2f, 0x1FE0C0, 0.55f * hot);
                o.spot(at, 0.7f, 0xE8FFF8, 0.9f * hot);
            });
            super.render(e, yaw, delta, m, buffers, light);
        }
    }
}
