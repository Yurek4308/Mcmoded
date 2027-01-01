package ua.shadowself.client;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.client.render.entity.LivingEntityRenderer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.LivingEntity;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;
import ua.shadowself.Brood;
import ua.shadowself.Chick;
import ua.shadowself.Hush;
import ua.shadowself.Standard;
import ua.shadowself.Straw;
import ua.shadowself.Tracker;
import ua.shadowself.Veiled;

/** Слідопит, Квочка з виводком, Незримий, Німота і стяги облоги. */
public final class Kindred {
    private static final Brush.Cast BOXES = new Brush.Cast();
    private static final Brush.Drops DROPS = new Brush.Drops();
    /** Кого намальовано в останньому кадрі: для перевірки. */
    public static int veiled, flags, mute;

    private Kindred() {
    }

    private static void turn(LivingEntity e, float delta, MatrixStack m) {
        float gone = e.deathTime > 0 ? Math.min(1, (e.deathTime + delta) / 19) : 0;
        m.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(-MathHelper.lerpAngleDegrees(delta, e.prevBodyYaw, e.bodyYaw)));
        m.scale(1 + 0.6f * gone, 1 - gone * gone, 1 + 0.6f * gone);
    }

    private static float yaw(LivingEntity e, float delta, float most) {
        float body = MathHelper.lerpAngleDegrees(delta, e.prevBodyYaw, e.bodyYaw), head = MathHelper.lerpAngleDegrees(delta, e.prevHeadYaw, e.headYaw);
        return -MathHelper.clamp(MathHelper.wrapDegrees(head - body), -most, most) * MathHelper.RADIANS_PER_DEGREE;
    }

    static final class OfTracker extends PreyRenderer.Of<Tracker> {
        OfTracker(EntityRendererFactory.Context ctx) {
            super(ctx, 0.8f);
        }

        @Override
        public void render(Tracker e, float yaw, float delta, MatrixStack m, VertexConsumerProvider buffers, int light) {
            Snout s = new Snout(e.age + delta);
            s.seed = e.getId() % 90;
            float speed = Math.min(1, e.limbAnimator.getSpeed(delta));
            s.step = e.limbAnimator.getPos(delta) * 0.9f;
            s.stride = Math.min(1, speed * 1.8f);
            s.run = MathHelper.clamp((speed - 0.62f) * 2.6f, 0, 1);
            s.sniff = e.mood(0, delta);
            s.rear = e.mood(1, delta);
            s.arms = e.mood(2, delta);
            s.dig = e.mood(3, delta);
            s.air = e.mood(4, delta);
            s.lost = e.mood(5, delta);
            s.sweep = e.mood(6, delta);
            s.pant = e.mood(7, delta);
            s.yaw = yaw(e, delta, 45) * (1 - 0.6f * s.sniff);
            BOXES.clear();
            DROPS.clear();
            s.draw(BOXES, DROPS);
            m.push();
            turn(e, delta, m);
            if (e.turn > 0) m.multiply(net.minecraft.util.math.RotationAxis.POSITIVE_Y.rotationDegrees(MathHelper.lerp(delta, e.lastTurn, e.turn)));
            Coat coat = Coat.of("snout", Hide.SNOUT, Snout.Skin::new, e.getWorld().getTime());
            coat.boxes(BOXES, m, buffers, light, LivingEntityRenderer.getOverlay(e, 0), 0.95f);
            if (!(buffers instanceof Umbra)) {
                coat.drops(DROPS, m, buffers, light);
                if (e.deathTime == 0) Metal.draw(m, buffers, Liquid.BRIGHT, 1, o -> { // ніс теплиться, коли він щось чує
                    float k = 0.35f + 0.4f * s.sniff + (e.windup() > 0 ? 0.6f : 0);
                    o.spot(s.nose, 0.42f, 0xF2B344, 0.55f * k);
                    if (e.windup() > 0) o.spot(new float[]{0, 1.1f, 1.3f}, 0.5f + 0.05f * e.windup(), 0xFFD27A, 0.35f);
                });
            }
            m.pop();
            super.render(e, yaw, delta, m, buffers, light);
        }
    }

    static final class OfBrood extends PreyRenderer.Of<Brood> {
        OfBrood(EntityRendererFactory.Context ctx) {
            super(ctx, 0.7f);
        }

        @Override
        public void render(Brood e, float yaw, float delta, MatrixStack m, VertexConsumerProvider buffers, int light) {
            Hen h = new Hen(e.age + delta);
            h.seed = e.getId() % 90;
            float speed = Math.min(1, e.limbAnimator.getSpeed(delta));
            h.step = e.limbAnimator.getPos(delta) * 0.8f;
            h.stride = Math.min(1, speed * 1.8f);
            h.run = MathHelper.clamp((speed - 0.6f) * 2.5f, 0, 1);
            h.sit = e.mood(0, delta);
            h.spread = Math.min(1, e.mood(1, delta));
            h.peck = e.mood(2, delta);
            h.rage = e.mood(3, delta);
            h.flap = Math.min(1.3f, e.mood(4, delta));
            h.air = e.mood(5, delta);
            h.coo = e.mood(6, delta);
            h.scratch = e.mood(7, delta);
            h.under = e.under();
            h.yaw = yaw(e, delta, 65);
            h.pitch = MathHelper.lerp(delta, e.prevPitch, e.getPitch()) * MathHelper.RADIANS_PER_DEGREE * 0.6f;
            BOXES.clear();
            DROPS.clear();
            h.draw(BOXES, DROPS);
            m.push();
            turn(e, delta, m);
            Coat coat = Coat.of("brood", Hide.BROOD, Hen.Skin::new, e.getWorld().getTime());
            coat.boxes(BOXES, m, buffers, light, LivingEntityRenderer.getOverlay(e, 0), 0.95f);
            if (!(buffers instanceof Umbra)) {
                coat.drops(DROPS, m, buffers, light);
                if (h.sit > 0.2f) Metal.draw(m, buffers, Liquid.BRIGHT, 1, o -> o.spot(new float[]{0, 0.35f, 0}, 1.6f, 0xFF8240, 0.22f * h.sit)); // тепло під крилами
            }
            m.pop();
            super.render(e, yaw, delta, m, buffers, light);
        }
    }

    static final class OfChick extends PreyRenderer.Of<Chick> {
        OfChick(EntityRendererFactory.Context ctx) {
            super(ctx, 0.2f);
        }

        @Override
        public void render(Chick e, float yaw, float delta, MatrixStack m, VertexConsumerProvider buffers, int light) {
            if (e.state() == Chick.TUCKED) return;
            Fluff c = new Fluff(e.age + delta);
            c.seed = e.getId() % 90;
            float speed = Math.min(1, e.limbAnimator.getSpeed(delta));
            c.step = e.limbAnimator.getPos(delta) * 2.4f;
            c.stride = e.hasVehicle() ? 0 : Math.min(1, speed * 1.8f);
            c.peep = e.mood(0, delta);
            c.held = e.mood(1, delta);
            c.fear = e.mood(2, delta);
            c.hop = e.mood(3, delta);
            c.yaw = yaw(e, delta, 60);
            BOXES.clear();
            DROPS.clear();
            c.draw(BOXES, DROPS);
            m.push();
            turn(e, delta, m);
            Coat coat = Coat.of("brood", Hide.BROOD, Hen.Skin::new, e.getWorld().getTime());
            coat.boxes(BOXES, m, buffers, light, OverlayTexture.DEFAULT_UV, 0.95f);
            m.pop();
            super.render(e, yaw, delta, m, buffers, light);
        }
    }

    static final class OfVeiled extends PreyRenderer.Of<Veiled> {
        OfVeiled(EntityRendererFactory.Context ctx) {
            super(ctx, 0);
        }

        @Override
        public void render(Veiled e, float yaw, float delta, MatrixStack m, VertexConsumerProvider buffers, int light) {
            var me = MinecraftClient.getInstance().player;
            boolean shown = me == null || e.getId() < 0 || e.shown(me);
            e.look(shown || e.hurtTime > 4);
            float k = e.getId() < 0 ? 1 : e.mood(3, delta);
            if (k < 0.03f || buffers instanceof Umbra && !shown) return;
            veiled++;
            Unseen u = new Unseen(e.age + delta);
            u.seed = e.getId() % 90;
            u.kind = e.trick() == Veiled.FAN ? Veiled.SWEEP : e.trick() == Veiled.THRICE ? Veiled.THRUST : e.trick();
            u.wind = e.mood(0, delta);
            u.cut = e.mood(1, delta);
            u.caught = e.mood(2, delta);
            u.stride = e.mood(4, delta);
            u.yaw = yaw(e, delta, 50);
            BOXES.clear();
            DROPS.clear();
            u.draw(BOXES, DROPS);
            m.push();
            turn(e, delta, m);
            float thin = MathHelper.clamp(k * 1.05f, 0, 1); // проступає з порожнечі, наче розгортається
            m.scale(thin, 0.86f + 0.14f * thin, thin);
            Coat coat = Coat.of("unseen", Hide.UNSEEN, Unseen.Skin::new, e.getWorld().getTime());
            coat.boxes(BOXES, m, buffers, Math.max(light, 0x90), LivingEntityRenderer.getOverlay(e, 0), 0.95f * k);
            if (!(buffers instanceof Umbra)) {
                coat.drops(DROPS, m, buffers, light);
                float hot = Math.max(u.wind * (1 - u.cut), u.cut);
                if (u.tips[0] != null) Metal.draw(m, buffers, Liquid.BRIGHT, 1, o -> {
                    o.spot(new float[]{0, 2.55f, 0.35f}, 0.7f, 0x9CD0FF, 0.35f * k);
                    for (float[] t : u.tips) o.spot(t, 0.35f + 0.4f * hot, 0xCFE8FF, (0.25f + 0.6f * hot) * k);
                });
            }
            m.pop();
            super.render(e, yaw, delta, m, buffers, light);
        }
    }

    /** Її саму видно, лише коли вдавилась; доти - самі кола та горло, якщо вже повне так, що світиться. */
    static final class OfHush extends PreyRenderer.Of<Hush> {
        OfHush(EntityRendererFactory.Context ctx) {
            super(ctx, 0);
        }

        @Override
        public void render(Hush e, float yaw, float delta, MatrixStack m, VertexConsumerProvider buffers, int light) {
            float choke = e.mood(2, delta), full = e.mood(4, delta), k = e.shown() ? 1 : Math.max(Math.max(choke, e.isGlowing() ? 0.9f : 0), Math.max(0.94f * e.mood(5, delta), 0.8f * e.mood(1, delta))); // видно, коли б'є й коли тримає
            boolean umbra = buffers instanceof Umbra;
            if (umbra && k < 0.5f) return;
            Mum u = new Mum(e.age + delta);
            u.seed = Math.floorMod(e.getId(), 90);
            u.kind = e.trick();
            u.wind = e.mood(0, delta);
            u.cut = e.mood(1, delta);
            u.choke = e.choked() > 0 ? choke : choke * 0.4f;
            u.stride = e.mood(3, delta);
            u.step = e.limbAnimator.getPos(delta) * 0.85f;
            u.full = e.getId() < 0 ? 0.45f + 0.25f * MathHelper.sin((e.age + delta) * 0.05f) : full;
            u.hold = e.mood(5, delta);
            u.yaw = yaw(e, delta, 50);
            BOXES.clear();
            DROPS.clear();
            u.draw(BOXES, DROPS);
            m.push();
            turn(e, delta, m);
            if (k > 0.03f) {
                mute++;
                m.push();
                m.scale(0.35f + 0.65f * k, 0.9f + 0.1f * k, 0.35f + 0.65f * k); // згущується з порожнечі
                Coat coat = Coat.of("mum", Hide.MUM, Mum.Skin::new, e.getWorld().getTime());
                coat.boxes(BOXES, m, buffers, Math.max(light, 0xA0), LivingEntityRenderer.getOverlay(e, 0), 0.97f);
                if (!umbra) coat.drops(DROPS, m, buffers, light);
                m.pop();
            }
            if (!umbra && e.deathTime == 0) Metal.draw(m, buffers, Liquid.BRIGHT, 1, o -> {
                float hot = e.shown() ? 0.3f + 0.5f * choke : MathHelper.clamp((full - 0.45f) * 1.6f, 0, 0.8f), beat = 0.75f + 0.25f * MathHelper.sin((e.age + delta) * (0.2f + 0.35f * full));
                o.spot(u.throat, 0.5f + 0.5f * full + 0.5f * choke, Hush.HUE, hot * beat);
                if (choke > 0.2f && e.choked() > 0) o.spot(u.mouth, 0.5f + 0.25f * beat, 0xF4FEFF, 0.8f * choke * beat);
            });
            m.pop();
            super.render(e, yaw, delta, m, buffers, light);
        }
    }

    static final class OfStraw extends PreyRenderer.Of<Straw> {
        private static Scare.Skin skin;
        private static final Brush.Cast WORN = new Brush.Cast();

        private static Coat coat(long time) {
            return Coat.of("straw", Hide.STRAW, () -> skin = new Scare.Skin(), time);
        }

        /** Його капелюх на чужій голові. */
        static void worn(MatrixStack m, VertexConsumerProvider buffers, net.minecraft.entity.LivingEntity e, int light, net.minecraft.client.render.entity.model.BipedEntityModel<?> body) {
            m.push();
            body.head.rotate(m);
            m.scale(1, -1, -1);
            WORN.clear();
            new Scare(e.age + MinecraftClient.getInstance().getRenderTickCounter().getTickDelta(false)).worn(WORN);
            coat(e.getWorld().getTime()).boxes(WORN, m, buffers, light, LivingEntityRenderer.getOverlay(e, 0), 0.97f);
            m.pop();
        }

        OfStraw(EntityRendererFactory.Context ctx) {
            super(ctx, 0.45f);
        }

        @Override
        public void render(Straw e, float yaw, float delta, MatrixStack m, VertexConsumerProvider buffers, int light) {
            Scare s = new Scare(e.age + delta);
            s.seed = Math.floorMod(e.getId(), 90);
            s.row = e.row();
            s.kind = e.trick();
            s.wind = e.mood(0, delta);
            s.cut = e.mood(1, delta);
            s.whirl = e.mood(2, delta);
            s.air = e.mood(4, delta);
            s.heap = e.mood(5, delta);
            s.dizzy = e.mood(6, delta);
            s.fight = e.getId() < 0 ? 0.3f : e.mood(7, delta);
            s.dive = e.mood(8, delta);
            s.spin = MathHelper.lerp(delta, e.lastSpin, e.spin) * MathHelper.RADIANS_PER_DEGREE;
            for (int i = 0; i < 6; i++) s.stance[i] = e.stance(i, delta) * (1 - 0.8f * e.mood(7, delta));
            s.yaw = yaw(e, delta, 85);
            s.scarf = e.scarf() >= 0;
            s.grin = s.scarf ? 0.12f : e.getId() < 0 ? 1 : Math.min(1, e.row() / (float) Straw.ROWS); // зігрітий уже не шкіриться
            float t = (e.blow() + delta) / Straw.REACH;
            s.fork = e.trick() == Straw.FORK && e.mode() == Straw.FIGHTS && e.windup() == 0 && t < 1 ? (float) Straw.reach(t) : -1;
            BOXES.clear();
            DROPS.clear();
            s.draw(BOXES, DROPS);
            m.push();
            turn(e, delta, m);
            Coat coat = coat(e.getWorld().getTime());
            skin.grin = s.grin;
            skin.lit = e.mode() == Straw.FIGHTS || e.getId() < 0 ? 1 : e.getWorld().isNight() && e.row() >= 4 ? 0.3f : 0;
            coat.boxes(BOXES, m, buffers, light, LivingEntityRenderer.getOverlay(e, 0), 0.97f);
            if (s.scarf) coat.tinted(s.wool, m, buffers, light, e.scarf());
            if (!(buffers instanceof Umbra)) {
                coat.drops(DROPS, m, buffers, light);
                if (e.deathTime == 0 && skin.lit > 0) Metal.draw(m, buffers, Liquid.BRIGHT, 1, o -> o.spot(s.eyes, 0.75f, 0xFFA838, 0.5f * skin.lit * (0.8f + 0.2f * MathHelper.sin((e.age + delta) * 0.3f))));
                if (e.dizzy() > 0) Metal.draw(m, buffers, Liquid.BRIGHT, 1, o -> { // зірки довкола голови
                    for (int i = 0; i < 5; i++) {
                        float a = (e.age + delta) * 0.22f + i * MathHelper.TAU / 5;
                        o.spot(new float[]{MathHelper.cos(a) * 0.55f, 2.25f + 0.06f * MathHelper.sin(a * 2), MathHelper.sin(a) * 0.55f}, 0.2f, 0xFFE9A0, 0.9f);
                    }
                });
            }
            m.pop();
            super.render(e, yaw, delta, m, buffers, light);
        }
    }

    static final class OfStandard extends PreyRenderer.Of<Standard> {
        private static final int[] KINDS = {0, Hide.RIFT, Hide.GILT, Hide.ROSE}, HUES = {0x9A4DF0, 0x2CE8B4, 0xFFB840, 0xFF7890};
        private static final Flag.Skin[] SKINS = new Flag.Skin[4];

        OfStandard(EntityRendererFactory.Context ctx) {
            super(ctx, 0.3f);
        }

        @Override
        public boolean shouldRender(Standard e, net.minecraft.client.render.Frustum frustum, double x, double y, double z) {
            return true;
        }

        @Override
        public void render(Standard e, float yaw, float delta, MatrixStack m, VertexConsumerProvider buffers, int light) {
            int i = Math.floorMod(e.side(), 4);
            Flag f = new Flag(e.age + delta, KINDS[i]);
            f.seed = e.getId() % 60;
            f.up = MathHelper.clamp(e.part(e.lastUp, e.up, delta), 0, 1);
            f.whole = MathHelper.clamp(e.part(e.lastWhole, e.whole, delta), 0, 1);
            f.shake = e.part(e.lastShake, e.shake, delta);
            BOXES.clear();
            DROPS.clear();
            f.draw(BOXES, DROPS);
            flags++;
            Coat coat = Coat.of("flag_" + i, KINDS[i], () -> SKINS[i] = new Flag.Skin(KINDS[i]), e.getWorld().getTime());
            if (SKINS[i] != null) SKINS[i].whole = f.whole;
            float time = e.age + delta, fallen = 1 - f.whole;
            if (!(buffers instanceof Umbra)) Liquid.draw(m, buffers, light, time, 0.8f, HUES[i], 1, q -> q.puddle(0, 0.02f, 0, 0.85f, 0.92f));
            m.push();
            m.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(-e.getYaw() + 90));
            coat.boxes(BOXES, m, buffers, light, OverlayTexture.DEFAULT_UV, 0.95f);
            if (!(buffers instanceof Umbra)) coat.drops(DROPS, m, buffers, light);
            m.pop();
            if (!(buffers instanceof Umbra)) Metal.draw(m, buffers, Liquid.BRIGHT, 1, o -> { // стовп світла видно через усе село; коли стяг гризуть, він блимає
                float k = (0.2f + 0.25f * f.shake + 0.12f * fallen) * (0.85f + 0.15f * MathHelper.sin(time * (fallen > 0.4f ? 0.7f : 0.12f)));
                o.beam(new float[]{0, 3.8f, 0}, new float[]{0, 26, 0}, 0.34f, HUES[i], k);
                o.beam(new float[]{0, 3.8f, 0}, new float[]{0, 20, 0}, 0.1f, 0xFFFFFF, 0.7f * k);
                o.spot(new float[]{0, 3.7f, 0}, 0.8f, HUES[i], 0.6f);
            });
            super.render(e, yaw, delta, m, buffers, light);
        }
    }
}
