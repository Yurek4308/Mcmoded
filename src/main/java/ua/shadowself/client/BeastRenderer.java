package ua.shadowself.client;

import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.EntityRenderer;
import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;
import ua.shadowself.AbyssBeast;
import ua.shadowself.AbyssCrane;
import ua.shadowself.AbyssDeer;
import ua.shadowself.AbyssFox;
import ua.shadowself.AbyssJelly;

/** Тварини Безодні в грі: коробки, жива шкура й краплі. */
abstract class BeastRenderer<T extends AbyssBeast> extends EntityRenderer<T> {
    static final Brush.Cast BOXES = new Brush.Cast();
    static final Brush.Drops DROPS = new Brush.Drops();

    BeastRenderer(EntityRendererFactory.Context ctx, float shadow) {
        super(ctx);
        shadowRadius = shadow;
    }

    @Override
    public Identifier getTexture(T e) {
        return ShadowEntityRenderer.SILHOUETTE;
    }

    @Override
    protected boolean hasLabel(T e) {
        return false;
    }

    abstract void cast(T e, float time, float step, float speed, float yaw, float pitch, float delta);

    abstract Coat coat(long time);

    @Override
    public void render(T e, float entityYaw, float delta, MatrixStack m, VertexConsumerProvider buffers, int light) {
        float time = e.age + delta, body = MathHelper.lerpAngleDegrees(delta, e.prevBodyYaw, e.bodyYaw), head = MathHelper.lerpAngleDegrees(delta, e.prevHeadYaw, e.headYaw);
        float yaw = -MathHelper.clamp(MathHelper.wrapDegrees(head - body), -70, 70) * MathHelper.RADIANS_PER_DEGREE, pitch = MathHelper.lerp(delta, e.prevPitch, e.getPitch()) * MathHelper.RADIANS_PER_DEGREE;
        BOXES.clear();
        DROPS.clear();
        cast(e, time, e.limbAnimator.getPos(delta) * 0.6662f, Math.min(1, e.limbAnimator.getSpeed(delta)), yaw, pitch, delta);
        m.push();
        m.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(-body));
        float k = e.getScale();
        m.scale(k, k, k);
        Coat coat = coat(e.getWorld().getTime() / 2 * 2);
        coat.boxes(BOXES, m, buffers, light, OverlayTexture.DEFAULT_UV, 0.9f);
        coat.drops(DROPS, m, buffers, light);
        m.pop();
        super.render(e, entityYaw, delta, m, buffers, light);
    }

    static final class OfDeer extends BeastRenderer<AbyssDeer> {
        OfDeer(EntityRendererFactory.Context ctx) {
            super(ctx, 0.5f);
        }

        @Override
        void cast(AbyssDeer e, float time, float step, float speed, float yaw, float pitch, float delta) {
            Deer d = new Deer(time);
            d.seed = e.getId() % 100;
            d.step = step;
            d.stride = Math.min(1, speed * 1.5f);
            d.run = e.mood(1, delta);
            d.graze = e.mood(0, delta);
            d.rest = e.mood(2, delta);
            d.watch = e.mood(3, delta);
            d.aim = e.mood(4, delta);
            d.paw = Math.max(e.mood(5, delta), e.state() == AbyssDeer.PAW ? d.aim : 0);
            d.bank = e.mood(6, delta);
            d.air = e.mood(7, delta);
            d.yaw = yaw;
            d.pitch = pitch;
            d.horn = e.looks() == AbyssDeer.STAG ? 1 : e.looks() == AbyssDeer.DOE ? 0.45f : 0;
            d.draw(BOXES, DROPS);
        }

        @Override
        Coat coat(long time) {
            return Coat.of("ink_deer", Hide.DEER, Deer.Skin::new, time);
        }
    }

    static final class OfFox extends BeastRenderer<AbyssFox> {
        OfFox(EntityRendererFactory.Context ctx) {
            super(ctx, 0.4f);
        }

        @Override
        void cast(AbyssFox e, float time, float step, float speed, float yaw, float pitch, float delta) {
            Fox f = new Fox(time);
            f.seed = e.getId() % 100;
            f.run = e.mood(0, delta);
            f.sit = e.mood(1, delta);
            f.step = step * (1 + 0.4f * f.run);
            f.stride = Math.min(1, speed * 1.6f);
            f.stalk = e.mood(3, delta);
            f.wiggle = e.mood(4, delta);
            f.dive = e.mood(5, delta);
            f.nose = e.mood(6, delta);
            f.shake = e.mood(7, delta);
            f.sleep = e.mood(8, delta);
            f.stretch = e.mood(9, delta);
            f.scratch = e.mood(10, delta);
            f.sniff = e.mood(11, delta);
            f.bank = e.mood(12, delta);
            f.wag = e.mood(2, delta) * MathHelper.sin(time * 0.9f);
            f.yaw = yaw;
            f.pitch = pitch;
            f.draw(BOXES, DROPS);
        }

        @Override
        Coat coat(long time) {
            return Coat.of("dusk_fox", Hide.FOX, Fox.Skin::new, time);
        }
    }

    static final class OfCrane extends BeastRenderer<AbyssCrane> {
        OfCrane(EntityRendererFactory.Context ctx) {
            super(ctx, 0.35f);
        }

        @Override
        void cast(AbyssCrane e, float time, float step, float speed, float yaw, float pitch, float delta) {
            Crane c = new Crane(time);
            c.seed = e.getId() % 100;
            c.fly = MathHelper.clamp(e.mood(0, delta), 0, 1);
            c.bow = e.mood(1, delta);
            c.dance = e.mood(2, delta);
            c.peck = e.mood(3, delta);
            c.preen = e.mood(7, delta);
            c.sleep = e.mood(8, delta);
            c.show = e.mood(9, delta);
            c.fish = e.mood(10, delta);
            c.flare = e.mood(11, delta);
            c.one = e.mood(4, delta) * (1 - Math.min(1, speed * 4));
            c.flap = e.mood(5, delta);
            c.bank = e.mood(6, delta) * c.fly;
            c.step = step * 1.3f;
            c.stride = Math.min(1, speed * 2.2f);
            c.yaw = yaw;
            c.pitch = pitch;
            c.draw(BOXES, DROPS);
        }

        @Override
        Coat coat(long time) {
            return Coat.of("rhyme_crane", Hide.CRANE, Crane.Skin::new, time);
        }
    }

    /** Медуза: стискається в такт і пружинить під тим, хто на неї впав. */
    static final class OfJelly extends EntityRenderer<AbyssJelly> {
        OfJelly(EntityRendererFactory.Context ctx) {
            super(ctx);
        }

        @Override
        public Identifier getTexture(AbyssJelly e) {
            return ShadowEntityRenderer.SILHOUETTE;
        }

        @Override
        protected int getBlockLight(AbyssJelly e, net.minecraft.util.math.BlockPos pos) {
            return Math.max(11, super.getBlockLight(e, pos));
        }

        @Override
        public void render(AbyssJelly e, float yaw, float delta, MatrixStack m, VertexConsumerProvider buffers, int light) {
            float t = e.struck + delta;
            Jelly j = new Jelly(e.getWorld().getTime() % 100000 + delta);
            j.seed = e.seed();
            j.squash = t < 40 ? MathHelper.cos(t * 0.62f) * (float) Math.exp(-t * 0.13f) : 0; // пружинить і заспокоюється
            BOXES.clear();
            DROPS.clear();
            j.draw(BOXES, DROPS);
            Coat coat = Coat.of("sky_jelly", Hide.JELLY, Jelly.Skin::new, e.getWorld().getTime());
            coat.boxes(BOXES, m, buffers, light, OverlayTexture.DEFAULT_UV, 1);
            coat.drops(DROPS, m, buffers, light);
        }
    }
}
