package ua.shadowself.client;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.model.ModelPart;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.EnderDragonEntityRenderer;
import net.minecraft.client.render.entity.LivingEntityRenderer;
import net.minecraft.client.render.entity.model.EntityModel;
import net.minecraft.client.render.entity.model.EntityModelLayers;
import net.minecraft.client.render.entity.model.PlayerEntityModel;
import net.minecraft.client.render.entity.model.SkullEntityModel;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.boss.WitherEntity;
import net.minecraft.entity.boss.dragon.EnderDragonEntity;
import net.minecraft.entity.mob.ElderGuardianEntity;
import net.minecraft.entity.mob.WardenEntity;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;
import net.minecraft.util.math.Vec3d;
import org.joml.Vector3f;
import ua.shadowself.Net;
import ua.shadowself.ShadowSelf;
import ua.shadowself.Trophies;

import java.util.function.BiConsumer;
import java.util.function.Consumer;

/**
 * Тіні переможених босів: ті самі ванільні постаті, але з живої рідини. Здіймаються з калюжі за спиною господаря,
 * роблять свою справу й стікають назад.
 */
final class Apparition {
    private static final RenderLayer DRAGON_EYES = RenderLayer.getEyes(Identifier.ofVanilla("textures/entity/enderdragon/dragon_eyes.png")),
            WARDEN_GLOW = RenderLayer.getEyes(Identifier.ofVanilla("textures/entity/warden/warden_bioluminescent_layer.png")),
            WARDEN_HEART = RenderLayer.getEyes(Identifier.ofVanilla("textures/entity/warden/warden_heart.png")),
            WITHER_GLOW = RenderLayer.getEyes(Identifier.ofVanilla("textures/entity/wither/wither.png")),
            GUARDIAN_EYE = RenderLayer.getEyes(ShadowSelf.id("textures/entity/guardian_eye.png"));
    /** Під рідиною лишається справжня шкура боса, тільки притемнена: ребра, шипи й морду видно. */
    private static final Skin WITHER = new Skin("wither/wither", 0xB79BE6), DRAGON = new Skin("enderdragon/dragon", 0xC4A8F0), WARDEN = new Skin("warden/warden", 0x8E7CC0), GUARDIAN = new Skin("guardian_elder", 0x6E569C);

    private record Skin(RenderLayer layer, int tint) {
        Skin(String path, int tint) {
            this(RenderLayer.getEntityTranslucent(Identifier.ofVanilla("textures/entity/" + path + ".png")), tint);
        }
    }

    private static ClientWorld world;
    private static WitherEntity wither;
    private static EnderDragonEntity dragon;
    private static WardenEntity warden;
    private static ElderGuardianEntity guardian;
    private static EnderDragonEntityRenderer.DragonEntityModel wings;
    private static SkullEntityModel skull;

    private Apparition() {
    }

    static void clear() {
        world = null;
        wither = null;
        dragon = null;
        warden = null;
        guardian = null;
    }

    private static void prepare(ClientWorld w) {
        if (world == w) return;
        world = w;
        wither = EntityType.WITHER.create(w);
        dragon = EntityType.ENDER_DRAGON.create(w);
        warden = EntityType.WARDEN.create(w);
        guardian = EntityType.ELDER_GUARDIAN.create(w);
    }

    private static float ease(float t) {
        t = MathHelper.clamp(t, 0, 1);
        return t * t * (3 - 2 * t);
    }

    /** Матриця - у точці ефекту, осі світу. */
    static void draw(Net.Fx d, ClientWorld w, float age, float time, MatrixStack m, VertexConsumerProvider buffers, Vec3d cam, int light) {
        prepare(w);
        float left = d.ticks() - age, rise = ease(age / 12), sink = ease(1 - left / 12);
        int which = Math.round(d.b());
        float yaw = d.a();
        if (which != Trophies.DRAGON && which != Trophies.GUARDIAN) {
            float grow = rise * (1 - sink);
            Liquid.draw(m, buffers, light, time, 0.6f, Liquid.VIOLET, 1, q -> q.puddle(0, 0.02f, 0, (which == Trophies.LORD ? 2.6f : 1.9f) * grow, 0.95f));
        }
        if (which == Trophies.WITHER) streams(rise * (1 - sink), time, m, buffers, light);
        if (which == Trophies.GUARDIAN) drips(rise * (1 - sink), time, m, buffers, light);
        m.push();
        switch (which) {
            case Trophies.WITHER -> {
                m.translate(0, (rise - 1) * 3.4f - sink * 3.4f + 0.12f * MathHelper.sin(time * 0.12f), 0);
                m.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(180 - yaw));
                m.scale(1.25f, 1.25f, 1.25f);
                wither.age = Math.round(age);
                wither.bodyYaw = wither.prevBodyYaw = wither.headYaw = wither.prevHeadYaw = 0;
                living(wither, age, 0, 12 * MathHelper.sin(time * 0.17f), m, buffers, cam, light, time, 0.95f, d.y(), WITHER, model -> model.render(m, buffers.getBuffer(WITHER_GLOW), Liquid.BRIGHT, OverlayTexture.DEFAULT_UV, 0xFF8A62D8));
            }
            case Trophies.WARDEN -> {
                m.translate(0, (rise - 1) * 3 - sink * 3, 0);
                m.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(180 - yaw));
                warden.age = Math.round(age);
                if (age < 2) {
                    warden.roaringAnimationState.stop();
                    warden.attackingAnimationState.stop();
                }
                if (age >= 3) warden.roaringAnimationState.startIfNotRunning(warden.age);
                float beat = 0;
                for (int t : new int[]{18, 34, 50}) beat = Math.max(beat, 1 - Math.abs(age - t - 2) / 6);
                float hot = MathHelper.clamp(beat, 0, 1);
                living(warden, age, 0, 0, m, buffers, cam, light, time, 0.95f, d.y(), WARDEN, model -> {
                    int c = 0xFF000000 | Math.round(90 + 165 * hot) * 0x010101;
                    model.render(m, buffers.getBuffer(WARDEN_GLOW), Liquid.BRIGHT, OverlayTexture.DEFAULT_UV, 0xFF9C70E0);
                    model.render(m, buffers.getBuffer(WARDEN_HEART), Liquid.BRIGHT, OverlayTexture.DEFAULT_UV, c);
                });
            }
            case Trophies.GUARDIAN -> {
                float grow = rise * (1 - sink);
                m.translate(0, 0.18f * MathHelper.sin(time * 0.08f), 0);
                m.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(180 - yaw + 14 * MathHelper.sin(time * 0.03f)));
                m.scale(1.9f * grow, 1.9f * grow, 1.9f * grow);
                m.translate(0, -0.95f, 0);
                guardian.age = Math.round(age);
                living(guardian, age, 0, 0, m, buffers, cam, light, time, 0.95f, -1e6, GUARDIAN, model -> model.render(m, buffers.getBuffer(GUARDIAN_EYE), Liquid.BRIGHT, OverlayTexture.DEFAULT_UV, -1));
            }
            case Trophies.DRAGON -> dragon(age, left, yaw, time, m, buffers, cam, light);
            default -> LordRenderer.ghost(age, rise, sink, yaw, time, m, buffers, light);
        }
        m.pop();
    }

    // ---- У Лігві ----

    private static PlayerEntityModel<LivingEntity> human;

    /** Тінь, що живе в Лігві: стоїть у власній калюжі, дихає й дивиться. Номер - місце в півколі, матриця - на землі. */
    static void statue(int place, ClientWorld w, float time, float yaw, MatrixStack m, VertexConsumerProvider buffers, Vec3d cam, int light, double floor) {
        prepare(w);
        float wide = place == 6 ? 1.2f : place == 4 || place == 1 || place == 5 ? 1.55f : 1.25f;
        Liquid.draw(m, buffers, light, time, place == 3 ? 1.1f : 0.6f, place == 3 ? Liquid.GOLD : Liquid.VIOLET, 1, q -> q.puddle(0, 0.02f, 0, wide, 0.95f));
        m.push();
        switch (place) {
            case 0 -> {
                m.translate(0, 0.35f + 0.12f * MathHelper.sin(time * 0.05f), 0);
                m.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(180 - yaw));
                m.scale(1.35f, 1.35f, 1.35f);
                guardian.age = Math.round(time);
                living(guardian, time, 0, 0, m, buffers, cam, light, time, 0.95f, floor, GUARDIAN, model -> model.render(m, buffers.getBuffer(GUARDIAN_EYE), Liquid.BRIGHT, OverlayTexture.DEFAULT_UV, -1));
            }
            case 1 -> {
                m.translate(0, 0.1f + 0.08f * MathHelper.sin(time * 0.06f), 0);
                m.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(180 - yaw));
                m.scale(1.05f, 1.05f, 1.05f);
                wither.age = Math.round(time);
                wither.bodyYaw = wither.prevBodyYaw = wither.headYaw = wither.prevHeadYaw = 0;
                living(wither, time, 0, 8 * MathHelper.sin(time * 0.03f), m, buffers, cam, light, time, 0.95f, floor, WITHER, model -> model.render(m, buffers.getBuffer(WITHER_GLOW), Liquid.BRIGHT, OverlayTexture.DEFAULT_UV, 0xFF9C70E0));
            }
            case 2 -> {
                if (human == null) human = new PlayerEntityModel<>(MinecraftClient.getInstance().getEntityModelLoader().getModelPart(EntityModelLayers.PLAYER), false);
                Rebel.State s = new Rebel.State();
                s.pose = Vitals.stand();
                Spine.settle(s.pose);
                s.time = time;
                s.rank = 2;
                s.near = true;
                stand(m, yaw, 1.15f);
                human.setVisible(true);
                human.child = false;
                for (ModelPart p : new ModelPart[]{human.head, human.body, human.rightArm, human.leftArm, human.rightLeg, human.leftLeg}) {
                    p.resetTransform();
                    p.render(m, buffers.getBuffer(RenderLayer.getEntityTranslucent(ShadowEntityRenderer.SILHOUETTE)), light, OverlayTexture.DEFAULT_UV, 0xFFFFFFFF);
                }
                Rebel body = new Rebel(s);
                float[][][] hair = body.rest();
                Coat coat = Coat.of("rebel_2", Hide.REBEL, () -> new RebelSkin(2), w.getTime());
                Vitals.paint(m, buffers, light, OverlayTexture.DEFAULT_UV, coat, 0.85f, (c, ink, drops) -> body.draw(c, ink, drops, hair), body::lights);
            }
            case 3 -> {
                First.State s = new First.State();
                s.pose = Vitals.stand();
                Spine.settle(s.pose);
                s.time = time;
                s.blaze = 0.55f + 0.1f * MathHelper.sin(time * 0.05f);
                s.near = true;
                stand(m, yaw, 1.35f);
                First body = new First(s);
                float[][][] hair = body.rest();
                Vitals.paint(m, buffers, Liquid.BRIGHT, OverlayTexture.DEFAULT_UV, Coat.of("first_calm", Hide.FIRST, FirstSkin::new, w.getTime()), 1, (c, ink, drops) -> body.draw(c, ink, drops, hair), body::lights);
            }
            case 4 -> {
                m.scale(0.86f, 0.86f, 0.86f);
                LordRenderer.ghost(12 + 2 * MathHelper.sin(time * 0.02f), 1, 0, yaw, time, m, buffers, light);
            }
            case 5 -> {
                m.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(180 - yaw));
                m.scale(0.95f, 0.95f, 0.95f);
                warden.age = Math.round(time);
                warden.roaringAnimationState.stop();
                float hot = (float) Math.pow(Math.max(0, MathHelper.sin(time * 0.09f)), 8);
                living(warden, time, 0, 0, m, buffers, cam, light, time, 0.95f, floor, WARDEN, model -> {
                    model.render(m, buffers.getBuffer(WARDEN_GLOW), Liquid.BRIGHT, OverlayTexture.DEFAULT_UV, 0xFF9C70E0);
                    model.render(m, buffers.getBuffer(WARDEN_HEART), Liquid.BRIGHT, OverlayTexture.DEFAULT_UV, 0xFF000000 | Math.round(90 + 165 * hot) * 0x010101);
                });
            }
            default -> { // дракон кружляє над своїм місцем, маленький
                float a = time * 0.03f;
                m.translate(1.5f * MathHelper.cos(a), 2.6f + 0.35f * MathHelper.sin(time * 0.045f), 1.5f * MathHelper.sin(a));
                m.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(-(float) Math.toDegrees(a)));
                m.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(180));
                m.scale(-0.2f, -0.2f, 0.2f);
                m.translate(0, -1.501f, 0);
                if (wings == null) wings = new EnderDragonEntityRenderer.DragonEntityModel(MinecraftClient.getInstance().getEntityModelLoader().getModelPart(EntityModelLayers.ENDER_DRAGON));
                dragon.prevWingPosition = dragon.wingPosition = time * 0.02f;
                wings.animateModel(dragon, 0, 0, 0);
                flood((o, c) -> wings.render(m, o, light, OverlayTexture.DEFAULT_UV, c), DRAGON, buffers, cam, light, time, 0.95f, 0.8f, -1e6);
                wings.render(m, buffers.getBuffer(DRAGON_EYES), Liquid.BRIGHT, OverlayTexture.DEFAULT_UV, -1);
            }
        }
        m.pop();
    }

    private static void stand(MatrixStack m, float yaw, float size) {
        m.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(180 - yaw));
        m.scale(-size, -size, size);
        m.translate(0, -1.501f, 0);
    }

    @SuppressWarnings("unchecked")
    private static <T extends LivingEntity> void living(T e, float age, float headYaw, float headPitch, MatrixStack m, VertexConsumerProvider buffers, Vec3d cam, int light, float time, float alpha, double floor, Skin skin,
                                                        Consumer<EntityModel<T>> extra) {
        if (!(MinecraftClient.getInstance().getEntityRenderDispatcher().getRenderer(e) instanceof LivingEntityRenderer<?, ?> r)) return;
        EntityModel<T> model = (EntityModel<T>) r.getModel();
        m.push();
        m.scale(-1, -1, 1);
        m.translate(0, -1.501f, 0);
        model.handSwingProgress = 0;
        model.riding = model.child = false;
        model.animateModel(e, 0, 0, age - e.age);
        model.setAngles(e, 0, 0, age, headYaw, headPitch);
        flood((o, c) -> model.render(m, o, light, OverlayTexture.DEFAULT_UV, c), skin, buffers, cam, light, time, alpha, 0.75f, floor);
        if (extra != null) extra.accept(model);
        m.pop();
    }

    /** Шкура боса, на ній плівка темної рідини, а поверх світні жили. */
    private static void flood(BiConsumer<VertexConsumer, Integer> shape, Skin skin, VertexConsumerProvider buffers, Vec3d cam, int light, float time, float alpha, float glow, double floor) {
        shape.accept(buffers.getBuffer(skin.layer), Math.round(255 * Math.min(1, alpha * 1.05f)) << 24 | skin.tint);
        shape.accept(Liquid.soak(buffers, false, light, time, glow, Liquid.VIOLET, cam, alpha * 0.42f, floor), -1);
        shape.accept(Liquid.soak(buffers, true, light, time, glow, Liquid.VIOLET, cam, alpha, floor), -1);
    }

    /** Візера тримає калюжа: струмені здіймаються з неї й обвивають хребет. */
    private static void streams(float grow, float time, MatrixStack m, VertexConsumerProvider buffers, int light) {
        if (grow < 0.05f) return;
        Liquid.draw(m, buffers, light, time, 0.9f, Liquid.VIOLET, 1, q -> {
            for (int j = 0; j < 6; j++) {
                int n = 16;
                Vector3f[] p = new Vector3f[n];
                float[] r = new float[n];
                for (int i = 0; i < n; i++) {
                    float t = i / (n - 1f), w = j * MathHelper.TAU / 6 + t * (j % 2 == 0 ? 3.6f : -3.1f) + time * 0.05f, wide = 0.95f * (1 - t) * (1 - t) + 0.16f + 0.04f * MathHelper.sin(t * 8 - time * 0.2f + j);
                    p[i] = new Vector3f(MathHelper.cos(w) * wide, 0.03f + 2.1f * grow * t * (0.75f + 0.25f * t), MathHelper.sin(w) * wide);
                    r[i] = (0.11f * (1 - t) + 0.022f) * (1 + 0.3f * MathHelper.sin(t * 11 - time * 0.45f + j * 2));
                }
                q.tube(p, r, 6, 0.96f, 0.2f, 0.12f);
            }
        });
    }

    /** Зі стародавнього вартового стікає: цівки тягнуться донизу, рвуться й падають краплями. */
    private static void drips(float grow, float time, MatrixStack m, VertexConsumerProvider buffers, int light) {
        if (grow < 0.3f) return;
        Liquid.draw(m, buffers, light, time, 0.9f, Liquid.VIOLET, 1, q -> {
            for (int j = 0; j < 8; j++) {
                float a = j * 2.4f + 0.3f, wide = 0.2f + 0.36f * (j * 0.618f % 1), beat = (time * 0.021f + j * 0.37f) % 1, x = MathHelper.cos(a) * wide * grow, z = MathHelper.sin(a) * wide * grow, deep = (0.16f + 0.42f * MathHelper.sin(beat * MathHelper.PI)) * grow;
                int n = 8;
                Vector3f[] p = new Vector3f[n];
                float[] r = new float[n];
                for (int i = 0; i < n; i++) {
                    float t = i / (n - 1f);
                    p[i] = new Vector3f(x, -0.62f * grow - deep * t, z);
                    r[i] = grow * (0.075f * (1 - t) * (1 - t) + 0.016f + 0.034f * (float) Math.pow(t, 6));
                }
                q.tube(p, r, 6, 0.96f, 0.3f, 0.1f);
                if (beat > 0.6f) {
                    float fall = (beat - 0.6f) * 2.5f, y = -0.62f * grow - 0.52f * grow - 2.4f * fall * fall;
                    q.tube(new Vector3f[]{new Vector3f(x, y + 0.09f, z), new Vector3f(x, y + 0.03f, z), new Vector3f(x, y - 0.03f, z), new Vector3f(x, y - 0.07f, z)}, new float[]{0.004f, 0.035f, 0.045f, 0.004f}, 6, 0.96f, 0.3f, 0.1f);
                }
            }
        });
    }

    /** Летить із-за спини вперед, знижуючись посередині; tick - вік ефекту. Повертає {уперед, угору}. */
    static float[] flight(float tick) {
        float t = MathHelper.clamp(tick / 66, 0, 1);
        return new float[]{-20 + 72 * t, 10.5f - 5 * MathHelper.sin(t * MathHelper.PI)};
    }

    private static void dragon(float age, float left, float yaw, float time, MatrixStack m, VertexConsumerProvider buffers, Vec3d cam, int light) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (wings == null) {
            ModelPart part = mc.getEntityModelLoader().getModelPart(EntityModelLayers.ENDER_DRAGON);
            wings = new EnderDragonEntityRenderer.DragonEntityModel(part);
        }
        float[] at = flight(age), next = flight(age + 1);
        float a = yaw * MathHelper.RADIANS_PER_DEGREE, fx = -MathHelper.sin(a), fz = MathHelper.cos(a), alpha = 0.94f * ease(age / 8) * ease(left / 10), dive = (next[1] - at[1]) * 14;
        m.push();
        m.translate(fx * at[0], at[1], fz * at[0]);
        m.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(-yaw));
        m.multiply(RotationAxis.NEGATIVE_X.rotationDegrees(-dive));
        // Модель дракона дивиться назад відносно решти істот
        m.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(180));
        m.scale(-0.8f, -0.8f, 0.8f);
        m.translate(0, -1.501f, 0);
        dragon.prevWingPosition = dragon.wingPosition = age * 0.062f;
        wings.animateModel(dragon, 0, 0, 0);
        flood((o, c) -> wings.render(m, o, light, OverlayTexture.DEFAULT_UV, c), DRAGON, buffers, cam, light, time, alpha, 0.8f, -1e6);
        wings.render(m, buffers.getBuffer(DRAGON_EYES), Liquid.BRIGHT, OverlayTexture.DEFAULT_UV, -1);
        m.pop();
        // Подих: рідкий вогонь ллється з пащі вперед і вниз
        float burn = MathHelper.clamp(Math.min(age - 14, 46 - age) / 4, 0, 1);
        if (burn <= 0) return;
        Vector3f mouth = new Vector3f(fx * (at[0] + 5.2f), at[1] - 0.4f, fz * (at[0] + 5.2f)), land = new Vector3f(fx * (at[0] + 5.4f + at[1] * 0.9f), 0.1f, fz * (at[0] + 5.4f + at[1] * 0.9f));
        Liquid.draw(m, buffers, Liquid.BRIGHT, time, 1.6f, Liquid.VIOLET, 1, q -> {
            for (int j = 0; j < 7; j++) {
                int n = 12;
                Vector3f[] p = new Vector3f[n];
                float[] r = new float[n];
                for (int i = 0; i < n; i++) {
                    float t = i / (n - 1f), w = j * 0.9f + t * 5 - time * 0.55f, wide = (j == 0 ? 0 : 0.12f + 1.25f * t) * burn;
                    p[i] = new Vector3f(mouth).lerp(land, t).add(MathHelper.cos(w) * wide, 0.5f * MathHelper.sin(t * MathHelper.PI) + 0.3f * MathHelper.sin(w * 1.3f) * t, MathHelper.sin(w) * wide);
                    r[i] = burn * (0.06f + 0.24f * t) * (j == 0 ? 1.9f : 1) * (1 + 0.35f * MathHelper.sin(t * 13 - time * 1.2f + j));
                }
                q.tube(p, r, 6, 0.9f, 0.25f, 0.12f);
            }
        });
    }

    /** Промінь від ока стародавнього до жертви. Матриця - в оці. */
    static void gaze(Vec3d to, float age, float left, float time, MatrixStack m, VertexConsumerProvider buffers) {
        float grow = ease((age - 8) / 6) * ease(left / 8);
        if (grow <= 0.02f) return;
        Vector3f end = new Vector3f((float) to.x, (float) to.y, (float) to.z), dir = new Vector3f(end).normalize();
        Vector3f a = dir.cross(Math.abs(dir.y) > 0.9f ? new Vector3f(1, 0, 0) : new Vector3f(0, 1, 0), new Vector3f()).normalize(), b = dir.cross(a, new Vector3f());
        float beat = 0.7f + 0.3f * MathHelper.sin(time * 0.6f);
        Liquid.draw(m, buffers, Liquid.BRIGHT, time, 1.5f * beat, Liquid.VIOLET, 1, q -> {
            for (int j = 0; j < 3; j++) {
                int n = 22;
                Vector3f[] p = new Vector3f[n];
                float[] r = new float[n];
                for (int i = 0; i < n; i++) {
                    float t = i / (n - 1f), w = j * MathHelper.TAU / 3 + t * 9 + time * 0.35f, wide = 0.13f * MathHelper.sin(t * MathHelper.PI) + 0.02f;
                    p[i] = new Vector3f(end).mul(t * Math.min(1, grow * 1.2f)).add(new Vector3f(a).mul(MathHelper.cos(w) * wide)).add(new Vector3f(b).mul(MathHelper.sin(w) * wide));
                    // Згустки життя біжать назад, до ока
                    r[i] = grow * (0.028f + 0.045f * (float) Math.pow(Math.max(0, MathHelper.sin(t * 14 + time * 0.8f + j)), 6));
                }
                q.tube(p, r, 5, 0.95f, 0.95f, 0.1f);
            }
        });
    }

    /** Череп, що летить: матриця - у його середині. */
    static void skull(Vec3d dir, float time, MatrixStack m, VertexConsumerProvider buffers, Vec3d cam, int light) {
        if (skull == null) skull = new SkullEntityModel(MinecraftClient.getInstance().getEntityModelLoader().getModelPart(EntityModelLayers.WITHER_SKULL));
        float yaw = (float) Math.toDegrees(Math.atan2(-dir.x, dir.z)), pitch = (float) Math.toDegrees(-Math.atan2(dir.y, dir.horizontalLength()));
        m.push();
        m.translate(0, -0.3f, 0);
        m.scale(-1.25f, -1.25f, 1.25f);
        skull.setHeadRotation(0, yaw, pitch);
        flood((o, c) -> skull.render(m, o, light, OverlayTexture.DEFAULT_UV, c), WITHER, buffers, cam, light, time, 0.98f, 1.2f, -1e6);
        skull.render(m, buffers.getBuffer(WITHER_GLOW), Liquid.BRIGHT, OverlayTexture.DEFAULT_UV, 0xFFB48CFF);
        m.pop();
        Vector3f back = new Vector3f((float) -dir.x, (float) -dir.y, (float) -dir.z);
        Liquid.draw(m, buffers, Liquid.BRIGHT, time, 1.2f, Liquid.VIOLET, 1, q -> {
            for (int j = 0; j < 5; j++) {
                Vector3f[] p = new Vector3f[8];
                float[] r = new float[8];
                for (int i = 0; i < 8; i++) {
                    float t = i / 7f, w = j * 1.26f + t * 4 - time * 0.5f, wide = 0.2f * (1 - t * 0.4f);
                    p[i] = new Vector3f(back).mul(0.1f + 1.3f * t).add(MathHelper.cos(w) * wide, MathHelper.sin(w * 1.2f) * wide, MathHelper.sin(w) * wide);
                    r[i] = 0.075f * (1 - t) + 0.004f;
                }
                q.tube(p, r, 5, 0.96f, 0.2f, 0.1f);
            }
        });
    }
}
