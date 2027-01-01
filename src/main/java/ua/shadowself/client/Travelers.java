package ua.shadowself.client;

import com.mojang.authlib.GameProfile;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.PlayerListEntry;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.client.render.entity.LivingEntityRenderer;
import net.minecraft.client.render.entity.model.BipedEntityModel;
import net.minecraft.client.render.entity.model.EntityModel;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.LivingEntity;
import net.minecraft.text.Text;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;
import net.minecraft.util.math.Vec3d;
import ua.shadowself.Balloon;
import ua.shadowself.Nameless;
import ua.shadowself.StiltLeg;
import ua.shadowself.StiltRide;
import ua.shadowself.Stilter;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Ті, хто приходить із дороги: Безіменний, Ходульник, ходулі під гравцем і порожня повітряна куля. */
public final class Travelers {
    private static final Brush.Cast BOXES = new Brush.Cast();
    private static final Brush.Drops DROPS = new Brush.Drops();
    /** Скільки кого намальовано в останньому кадрі: для перевірки. */
    public static int copies, balloons;

    private Travelers() {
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

    // ---- Безіменний ----

    static final class OfNameless extends PreyRenderer.Of<Nameless> {
        private static final Map<Integer, Integer> WALKED = new HashMap<>();
        private static final Blank.Skin SKIN = new Blank.Skin();

        OfNameless(EntityRendererFactory.Context ctx) {
            super(ctx, 0.5f);
        }

        @Override
        protected boolean hasLabel(Nameless e) {
            return false;
        }

        @Override
        public void render(Nameless e, float yaw, float delta, MatrixStack m, VertexConsumerProvider buffers, int light) {
            float you = e.mood(2, delta);
            if (e.state() == Nameless.YOU && you > 0.45f && e.who() != null) {
                copy(e, delta, m, buffers, light);
                copies++;
            } else blank(e, delta, you, m, buffers, light);
            if (!(buffers instanceof Umbra) && !e.name().isEmpty() && e.isAlive() && e.squaredDistanceTo(dispatcher.camera.getPos()) < 40 * 40) renderLabelIfPresent(e, Text.literal(e.name()), m, buffers, light, delta);
        }

        private void blank(Nameless e, float delta, float you, MatrixStack m, VertexConsumerProvider buffers, int light) {
            boolean umbra = buffers instanceof Umbra;
            Blank s = new Blank(e.age + delta);
            s.seed = Math.floorMod(e.getId(), 90);
            s.ask = e.mood(3, delta) * (e.state() == Nameless.GLAD ? 0 : 1);
            s.glad = e.state() == Nameless.GLAD ? 1 : 0;
            s.mouth = s.glad > 0 ? 0.55f + 0.1f * MathHelper.sin(s.time * 0.3f) : s.ask * (0.35f + 0.3f * Math.max(0, MathHelper.sin(s.time * 0.27f)) * Math.max(0, MathHelper.sin(s.time * 0.09f))) + 0.5f * you;
            s.stride = Math.min(1, e.limbAnimator.getSpeed(delta) * 1.6f);
            s.step = e.limbAnimator.getPos(delta) * 0.8f;
            s.yaw = yaw(e, delta, 70);
            s.pitch = MathHelper.lerp(delta, e.prevPitch, e.getPitch()) * 0.6f * MathHelper.RADIANS_PER_DEGREE;
            BOXES.clear();
            DROPS.clear();
            s.draw(BOXES, DROPS);
            m.push();
            turn(e, delta, m);
            float k = 0.94f * (1 + 0.1f * you);
            m.scale(k * (1 - 0.3f * you), k, k * (1 - 0.3f * you));
            SKIN.open = s.mouth;
            Coat coat = Coat.of("blank", Hide.BLANK, () -> SKIN, e.getWorld().getTime());
            coat.boxes(BOXES, m, buffers, light, LivingEntityRenderer.getOverlay(e, 0), 0.8f);
            if (!umbra) {
                coat.drops(DROPS, m, buffers, light);
                if (e.deathTime == 0 && s.ask > 0.1f) Metal.draw(m, buffers, Liquid.BRIGHT, 1, o -> o.spot(s.tag, 0.55f, 0xE8EEFF, 0.28f * s.ask * (0.8f + 0.2f * MathHelper.sin(s.time * 0.12f))));
            }
            m.pop();
        }

        /** Твоє обличчя, твої речі, твоє ім'я. Лише очі порожні, і за спиною лишилося кілька бирок. */
        private void copy(Nameless e, float delta, MatrixStack m, VertexConsumerProvider buffers, int light) {
            MinecraftClient mc = MinecraftClient.getInstance();
            UUID who = e.who();
            PlayerListEntry entry = mc.getNetworkHandler() == null ? null : mc.getNetworkHandler().getPlayerListEntry(who);
            GameProfile profile = entry == null ? new GameProfile(who, e.name().isEmpty() ? "?" : e.name()) : entry.getProfile();
            Likeness l = Likeness.of("nameless" + e.getId(), (ClientWorld) e.getWorld(), profile);
            float wind = e.mood(0, delta), cut = e.mood(1, delta), time = e.age + delta, body = MathHelper.lerpAngleDegrees(delta, e.prevBodyYaw, e.bodyYaw), head = MathHelper.lerpAngleDegrees(delta, e.prevHeadYaw, e.headYaw);
            int trick = e.trick();
            if (trick == Nameless.SPIN) body += 360 * Moves.ease(cut) - 50 * wind;
            l.sit = 0;
            l.alert = trick == Nameless.LUNGE ? wind : 0;
            l.right = trick == Nameless.LUNGE ? cut : trick == Nameless.ECHO || trick == Nameless.SPIN ? -wind + cut : -wind;
            l.left = trick == Nameless.CALL ? -wind + cut : trick == Nameless.ECHO ? -wind + cut : 0;
            l.wave = 0;
            for (EquipmentSlot s : EquipmentSlot.values()) if (s.getType() != EquipmentSlot.Type.ANIMAL_ARMOR && !net.minecraft.item.ItemStack.areEqual(l.getEquippedStack(s), e.getEquippedStack(s))) l.equipStack(s, e.getEquippedStack(s).copy());
            l.stand(e.getLerpedPos(delta), body, trick == Nameless.SPIN ? body : body + MathHelper.clamp(MathHelper.wrapDegrees(head - body), -70, 70), MathHelper.lerp(delta, e.prevPitch, e.getPitch()));
            if (!Integer.valueOf(e.age).equals(WALKED.put(e.getId(), e.age))) l.limbAnimator.updateLimbs(e.limbAnimator.getSpeed(1), 1);
            if (WALKED.size() > 40) WALKED.clear();
            l.hurtTime = e.hurtTime;
            l.deathTime = e.deathTime;
            @SuppressWarnings("unchecked") var r = (net.minecraft.client.render.entity.EntityRenderer<Likeness>) (Object) dispatcher.getRenderer(l);
            r.render(l, body, delta, m, buffers, light);
            if (buffers instanceof Umbra || e.deathTime > 0) return;
            m.push();
            m.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(-head));
            float pitch = e.getPitch(delta) * MathHelper.RADIANS_PER_DEGREE, lean = 0.42f * l.alert;
            Metal.draw(m, buffers, Liquid.BRIGHT, 1, o -> { // очі світяться, мов дві дірки в папері
                for (int i = -1; i <= 1; i += 2) o.spot(new float[]{i * 0.115f, 1.62f - 0.25f * lean - 0.25f * MathHelper.sin(pitch), 0.27f + 0.5f * lean}, 0.11f + 0.05f * wind, 0xF2F6FF, 0.75f + 0.2f * MathHelper.sin(time * 0.3f));
            });
            m.pop();
        }
    }

    // ---- Ходульник ----

    static final class OfStilter extends PreyRenderer.Of<Stilter> {
        OfStilter(EntityRendererFactory.Context ctx) {
            super(ctx, 0);
        }

        @Override
        public boolean shouldRender(Stilter e, net.minecraft.client.render.Frustum frustum, double x, double y, double z) {
            return e.squaredDistanceTo(x, y, z) < 140 * 140;
        }

        private static StiltLeg[] legs(Stilter e) {
            StiltLeg[] all = new StiltLeg[2];
            for (StiltLeg l : e.getWorld().getEntitiesByClass(StiltLeg.class, e.getBoundingBox().expand(9, 14, 9), q -> q.owner() == e)) all[l.side() & 1] = l;
            return all;
        }

        @Override
        public void render(Stilter e, float yaw, float delta, MatrixStack m, VertexConsumerProvider buffers, int light) {
            boolean umbra = buffers instanceof Umbra;
            Strider s = new Strider(e.age + delta);
            s.seed = Math.floorMod(e.getId(), 90);
            s.kind = e.trick();
            s.wind = e.mood(0, delta);
            s.cut = e.mood(1, delta);
            s.lies = e.mood(2, delta);
            s.falls = e.mood(3, delta);
            s.foot = e.mood(4, delta);
            s.stride = Math.min(1, e.limbAnimator.getSpeed(delta) * 1.5f) * s.foot;
            s.step = e.limbAnimator.getPos(delta) * 0.8f;
            s.yaw = yaw(e, delta, 60);
            s.pitch = s.foot > 0.5f ? MathHelper.lerp(delta, e.prevPitch, e.getPitch()) * 0.5f * MathHelper.RADIANS_PER_DEGREE : 0.5f * (1 - s.lies) * (1 - s.falls);
            float body = MathHelper.lerpAngleDegrees(delta, e.prevBodyYaw, e.bodyYaw) * MathHelper.RADIANS_PER_DEGREE, sin = MathHelper.sin(body), cos = MathHelper.cos(body);
            Vec3d here = e.getLerpedPos(delta);
            boolean up = e.state() == Stilter.ALOFT || e.state() == Stilter.FALLS || e.state() == Stilter.RISES;
            StiltLeg[] legs = up ? legs(e) : new StiltLeg[2];
            for (int i = 0; i < 2; i++) {
                if (!up) s.tips[i] = null;
                else if (legs[i] != null) {
                    Vec3d d = legs[i].getLerpedPos(delta).subtract(here);
                    s.tips[i] = new float[]{(float) (d.x * cos + d.z * sin), (float) d.y, (float) (-d.x * sin + d.z * cos)};
                    s.part[i] = legs[i].part();
                    s.shake[i] = MathHelper.lerp(delta, legs[i].lastShake, legs[i].shake);
                } else if (e.getId() < 0) s.tips[i] = new float[]{i == 0 ? 0.3f : -0.3f, -3.3f, i == 0 ? 0.2f : -0.3f}; // сторінка бестіарію невисока
                else s.tips[i] = e.tall() < 0.9f ? null : new float[]{i == 0 ? 0.3f : -0.3f, -e.tall(), 0};
            }
            if (e.state() == Stilter.FALLS || e.state() == Stilter.LIES) { // валиться туди, куди хилило
                float t = e.state() == Stilter.LIES ? 1 : s.falls, way = e.lean() * MathHelper.RADIANS_PER_DEGREE - body;
                s.fore = 1.35f * t * MathHelper.cos(way);
                s.side = 1.35f * t * MathHelper.sin(way);
            }
            BOXES.clear();
            DROPS.clear();
            s.draw(BOXES, DROPS);
            m.push();
            turn(e, delta, m);
            Coat coat = Coat.of("strider", Hide.STRIDE, Strider.Skin::new, e.getWorld().getTime());
            coat.boxes(BOXES, m, buffers, light, LivingEntityRenderer.getOverlay(e, 0), 0.95f);
            if (!umbra && e.deathTime == 0) Metal.draw(m, buffers, Liquid.BRIGHT, 1, o -> {
                float flick = 0.85f + 0.15f * MathHelper.sin(s.time * 0.37f) * MathHelper.sin(s.time * 0.23f);
                o.spot(s.lamp, 1.6f * flick, 0xFFB23E, 0.5f);
                o.spot(s.lamp, 0.5f, 0xFFF0BC, 0.6f);
                o.spot(s.eyes, 0.3f + 0.35f * Math.max(s.wind, s.cut), 0xFFD48A, 0.22f + 0.25f * Math.max(s.wind, s.cut));
                for (int i = 0; i < 2; i++) if (s.cracks[i] != null) o.spot(s.cracks[i], 0.35f + 0.5f * (1 - s.part[i]), 0xFF8A2E, 0.4f + 0.3f * s.shake[i]);
            });
            m.pop();
            super.render(e, yaw, delta, m, buffers, light);
        }
    }

    // ---- Ходулі під гравцем ----

    private static Strider pace(StiltRide e, float delta) {
        Strider s = new Strider(e.age + delta);
        s.stride = Math.min(1, e.limbAnimator.getSpeed(delta) * 1.4f);
        s.step = e.limbAnimator.getPos(delta) * 0.45f;
        return s;
    }

    static final class OfRide extends PreyRenderer.Of<StiltRide> {
        OfRide(EntityRendererFactory.Context ctx) {
            super(ctx, 0.3f);
        }

        @Override
        public void render(StiltRide e, float yaw, float delta, MatrixStack m, VertexConsumerProvider buffers, int light) {
            Strider s = pace(e, delta);
            BOXES.clear();
            DROPS.clear();
            s.pair(BOXES, DROPS, StiltRide.HIGH);
            m.push();
            turn(e, delta, m);
            Coat.of("strider", Hide.STRIDE, Strider.Skin::new, e.getWorld().getTime()).boxes(BOXES, m, buffers, light, LivingEntityRenderer.getOverlay(e, 0), 0.6f);
            m.pop();
            super.render(e, yaw, delta, m, buffers, light);
        }

        @Override
        protected boolean hasLabel(StiltRide e) {
            return false;
        }
    }

    /** На ходулях і в кошику стоять, а не сидять. */
    public static boolean stands(Entity e) {
        return e.getVehicle() instanceof StiltRide || e.getVehicle() instanceof Balloon || e.getVehicle() instanceof ua.shadowself.Rope.Sling;
    }

    /** Ноги йдуть разом із ходулями. */
    public static void pose(EntityModel<?> model, Entity e, float delta) {
        Skyfolk.pose(model, e, delta);
        if (!(e.getVehicle() instanceof StiltRide r) || !(model instanceof BipedEntityModel<?> b)) return;
        Strider s = pace(r, delta);
        b.leftLeg.pitch = -s.swing(0);
        b.rightLeg.pitch = -s.swing(1);
        b.leftLeg.yaw = b.rightLeg.yaw = b.leftLeg.roll = b.rightLeg.roll = 0;
        Bones.straighten(b.rightLeg, b.leftLeg);
        if (model instanceof net.minecraft.client.render.entity.model.PlayerEntityModel<?> p) {
            p.leftPants.copyTransform(b.leftLeg);
            p.rightPants.copyTransform(b.rightLeg);
        }
    }

    // ---- Порожня куля ----

    static final class OfBalloon extends PreyRenderer.Of<Balloon> {
        OfBalloon(EntityRendererFactory.Context ctx) {
            super(ctx, 1.1f);
        }

        @Override
        public boolean shouldRender(Balloon e, net.minecraft.client.render.Frustum frustum, double x, double y, double z) {
            return e.shouldRender(e.squaredDistanceTo(x, y, z));
        }

        @Override
        public void render(Balloon e, float yaw, float delta, MatrixStack m, VertexConsumerProvider buffers, int light) {
            boolean umbra = buffers instanceof Umbra;
            float time = e.age + delta, fire = MathHelper.lerp(delta, e.lastFire, e.fire), tilt = MathHelper.lerp(delta, e.lastTilt, e.tilt);
            int warm = LightmapTextureManager.pack(Math.max(LightmapTextureManager.getBlockLightCoordinates(light), Math.round(4 + 10 * fire)), LightmapTextureManager.getSkyLightCoordinates(light));
            Coat silk = Coat.of("silk", Hide.SILK, Silk.Skin::new, e.getWorld().getTime()), wicker = Coat.of("basket", Hide.SILK, Basket.Skin::new, e.getWorld().getTime());
            m.push();
            m.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(-e.getYaw(delta)));
            Silk c = new Silk(time);
            c.seed = Math.floorMod(e.seed(), 90);
            c.tilt = tilt;
            c.fire = fire;
            BOXES.clear();
            DROPS.clear();
            c.draw(BOXES, DROPS);
            silk.boxes(BOXES, m, buffers, warm, OverlayTexture.DEFAULT_UV, 0.35f + 0.6f * fire);
            Basket b = new Basket(time);
            b.seed = c.seed;
            b.fire = fire;
            BOXES.clear();
            b.draw(BOXES, DROPS);
            wicker.boxes(BOXES, m, buffers, warm, OverlayTexture.DEFAULT_UV, 0.8f);
            if (!umbra) Metal.draw(m, buffers, Liquid.BRIGHT, 1, o -> {
                float y = Basket.NOZZLE, lick = 0.16f + fire * (1.25f + 0.2f * MathHelper.sin(time * 1.1f));
                for (int i = 0; i < 7; i++) { // полум'я: язики сходяться до середини й ніколи не стоять
                    float a = i * MathHelper.TAU / 7 + time * 0.05f, w = 0.05f + 0.05f * fire, h = lick * (0.55f + 0.45f * MathHelper.sin(time * 0.9f + i * 2.4f) * MathHelper.sin(time * 0.53f + i));
                    o.beam(new float[]{MathHelper.sin(a) * w, y, MathHelper.cos(a) * w}, new float[]{0.05f * MathHelper.sin(time * 0.7f + i), y + 0.1f + h, 0.05f * MathHelper.cos(time * 0.6f + i)}, 0.05f + 0.05f * fire, i % 2 == 0 ? 0xFF8A2E : 0xFFD27A, 0.7f);
                }
                o.spot(new float[]{0, y + 0.1f, 0}, 0.3f + 0.25f * fire, 0xFFF3C8, 0.8f);
                o.spot(new float[]{0, y + 0.5f * lick + 0.2f, 0}, 0.9f + 2.2f * fire, 0xFFA23E, 0.22f + 0.4f * fire);
                o.spot(new float[]{0, c.mouth + 2, 0}, 3.4f, 0xFFA23E, 0.3f * fire);
            });
            m.pop();
            if (!umbra) balloons++;
            super.render(e, yaw, delta, m, buffers, light);
        }
    }
}
