package ua.shadowself.client;

import net.minecraft.client.model.Dilation;
import net.minecraft.client.model.ModelPart;
import net.minecraft.client.model.TexturedModelData;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.client.render.entity.PlayerEntityRenderer;
import net.minecraft.client.render.entity.feature.FeatureRenderer;
import net.minecraft.client.render.entity.model.BipedEntityModel;
import net.minecraft.client.render.entity.model.EntityModelLayer;
import net.minecraft.client.render.entity.model.PlayerEntityModel;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import org.joml.Vector3f;
import ua.shadowself.Net;
import ua.shadowself.ShadowData;
import ua.shadowself.ShadowSelf;

/** Усе рідке на гравцеві: броня, крила, руки й ноги у воді, щит, медитація, форма тіні. */
public class ShadowGearFeature extends FeatureRenderer<AbstractClientPlayerEntity, PlayerEntityModel<AbstractClientPlayerEntity>> {
    public static final EntityModelLayer ARMOR = new EntityModelLayer(ShadowSelf.id("shadow_armor"), "main");
    private static final RenderLayer[] ARMOR_LAYERS = new RenderLayer[3], ARMOR_GLOW = new RenderLayer[3];
    public static final RenderLayer EYES = RenderLayer.getEyes(ShadowSelf.id("textures/entity/silhouette_eyes.png"));
    private static final Identifier FLOW = ShadowSelf.id("textures/entity/liquid_glow.png");

    static {
        for (int i = 0; i < 3; i++) {
            ARMOR_LAYERS[i] = RenderLayer.getEntityTranslucent(ShadowSelf.id("textures/entity/armor_" + (i + 1) + ".png"));
            ARMOR_GLOW[i] = RenderLayer.getEyes(ShadowSelf.id("textures/entity/armor_" + (i + 1) + "_glow.png"));
        }
    }

    private final BipedEntityModel<AbstractClientPlayerEntity> armor;

    public ShadowGearFeature(PlayerEntityRenderer renderer, EntityRendererFactory.Context ctx) {
        super(renderer);
        armor = new BipedEntityModel<>(ctx.getPart(ARMOR));
    }

    public static TexturedModelData armorModel() {
        return TexturedModelData.of(BipedEntityModel.getModelData(new Dilation(0.7f), 0), 64, 64);
    }

    /** На скільки опущений і як гойдається гравець у медитації. */
    public static float meditationOffset(float age) {
        return -0.38f + MathHelper.sin(age * 0.07f) * 0.06f;
    }

    @Override
    public void render(MatrixStack matrices, VertexConsumerProvider buffers, int light, AbstractClientPlayerEntity player,
                       float limbAngle, float limbDistance, float tickDelta, float age, float headYaw, float headPitch) {
        Net.Sync s = Net.CLIENT.get(player.getId());
        if (s == null || player.isInvisible()) return;
        int id = player.getId();
        float armorOn = ShadowAnim.get(id, ShadowData.ARMOR, tickDelta), wings = ShadowAnim.get(id, ShadowData.WINGS, tickDelta);
        float shield = ShadowAnim.get(id, ShadowData.SHIELD, tickDelta), swim = ShadowAnim.get(id, ShadowData.SWIM, tickDelta);
        float meditate = ShadowAnim.get(id, ShadowData.MEDITATE, tickDelta), form = ShadowAnim.get(id, ShadowData.FORM, tickDelta);

        if (form > 0.3f && (s.flags() & ShadowData.FORM) != 0) {
            getContextModel().render(matrices, buffers.getBuffer(EYES), Liquid.BRIGHT, OverlayTexture.DEFAULT_UV);
            Liquid.draw(matrices, buffers, light, age, 0.45f, -1, q -> {
                if (player.isOnGround()) q.puddle(0, 1.485f, 0, 0.75f * form, 0.9f);
                flames(q, getContextModel().head.pivotY / 16f - 0.42f);
            });
        }
        if (armorOn > 0 && form < 0.5f) armor(matrices, buffers, light, age, Math.min(2, s.level() / 20), armorOn);
        if (swim > 0) {
            limb(getContextModel().rightArm, -0.0625f, 0.62f, 0.185f, 0.62f, 0.2f, swim, matrices, buffers, age);
            limb(getContextModel().leftArm, 0.0625f, 0.62f, 0.185f, 0.62f, 0.2f, swim, matrices, buffers, age + 9);
            limb(getContextModel().rightLeg, 0, 0.75f, 0.18f, 0.95f, 0.27f, swim, matrices, buffers, age + 4);
            limb(getContextModel().leftLeg, 0, 0.75f, 0.18f, 0.95f, 0.27f, swim, matrices, buffers, age + 13);
        }
        float out = wings * (1 - swim);
        if (out > 0.01f) {
            boolean air = !player.isOnGround() && !player.isTouchingWater();
            float lift = MathHelper.clamp((float) (player.getY() - player.prevY) * 2, -1, 1);
            float flap = air ? MathHelper.sin(age * 0.45f) * (0.28f + 0.35f * Math.max(0, lift)) : MathHelper.sin(age * 0.07f) * 0.05f;
            matrices.push();
            getContextModel().body.rotate(matrices);
            Liquid.draw(matrices, buffers, light, age, 0.8f, -1, q -> {
                wing(q, 1, out, air ? 1 : 0.12f, flap);
                wing(q, -1, out, air ? 1 : 0.12f, flap);
            });
            matrices.pop();
        }
        if (shield > 0.01f) shield(matrices, buffers, light, age, shield, ShadowFx.block(id, tickDelta), player.bodyYaw);
        if (meditate > 0.01f) {
            float ground = 1.5f + meditationOffset(age) / 0.9375f; // модель гравця трохи зменшена
            Liquid.draw(matrices, buffers, light, age, 0.9f, -1, q -> {
                q.puddle(0, ground - 0.02f, 0, 1.35f * meditate, 0.95f);
                petals(q, ground, 9, 0.62f, 0.8f, 0.95f, 0, meditate);
                petals(q, ground, 9, 0.8f, 1.0f, 0.55f, 0.35f, meditate);
                for (int i = 0; i < 7; i++) { // краплі, що піднімаються з калюжі
                    float t = (age * 0.012f + i * 0.143f) % 1, w = i * 2.4f + age * 0.02f, r = 0.45f + 0.5f * ((i * 37 % 10) / 10f);
                    q.drop(MathHelper.cos(w) * r, ground - t * 2.1f, MathHelper.sin(w) * r, 0.05f * MathHelper.sin(t * MathHelper.PI) * meditate, 0.95f);
                }
            });
        }
    }

    /** Пелюстки рідкого лотоса навколо того, хто медитує. */
    private static void petals(Liquid q, float ground, int count, float radius, float out, float height, float shift, float grow) {
        for (int j = 0; j < count; j++) {
            float w = (j + shift) * MathHelper.TAU / count + q.time * 0.006f, breath = 1 + 0.07f * MathHelper.sin(q.time * 0.07f + shift * 9);
            float cos = MathHelper.cos(w), sin = MathHelper.sin(w);
            q.sheet(8, 4, 0.5f, 0.9f, 0.015f, (s, t, o) -> {
                float side = (t - 0.5f) * 2, wide = 0.3f * MathHelper.sin(0.35f + s * 2.8f) * grow;
                float dist = radius + out * 0.55f * MathHelper.sin(s * 2.3f) * breath - 0.06f * side * side;
                float y = ground - s * height * grow * breath;
                o.set(cos * dist - sin * side * wide, y, sin * dist + cos * side * wide);
            }, (s, t) -> 0.95f - 0.35f * s);
        }
    }

    // ---- Крило: пʼять струменів від лопатки і плівка між ними ----

    private static final float[] SPREAD = {-0.95f, -0.45f, 0.1f, 0.62f, 1.15f};
    private static final float[] FOLDED = {0.95f, 1.12f, 1.28f, 1.42f, 1.54f};
    private static final float[] LENGTH = {1.45f, 1.85f, 1.8f, 1.5f, 1.05f};

    private static Vector3f finger(float i, float t, int side, float open, float flap, float grow, float time) {
        int a = MathHelper.clamp((int) i, 0, 3);
        float f = i - a;
        float angle = MathHelper.lerp(open, MathHelper.lerp(f, FOLDED[a], FOLDED[a + 1]), MathHelper.lerp(f, SPREAD[a], SPREAD[a + 1]));
        float length = MathHelper.lerp(f, LENGTH[a], LENGTH[a + 1]) * grow * MathHelper.lerp(open, 0.86f, 1);
        // Спершу вгору й назад, далі вигин униз під власною вагою
        float bend = angle - (0.55f + 2.1f * (1 - open)) * (1 - t) * (1 - t) + 0.75f * t * t * open;
        float d = t * length;
        float x = 0.06f + MathHelper.cos(bend) * d, y = 0.12f + MathHelper.sin(bend) * d;
        float ripple = MathHelper.sin(time * 0.16f - t * 5 + i * 1.3f) * 0.05f * t;
        float turn = MathHelper.lerp(open, 0.5f, 0.28f) + flap * (0.4f + 0.6f * t);
        return new Vector3f(side * (x * MathHelper.cos(turn)), y + ripple, 0.15f + x * MathHelper.sin(turn) + ripple * 0.7f);
    }

    private static void wing(Liquid q, int side, float grow, float open, float flap) {
        for (int i = 0; i < 5; i++) {
            int n = 10;
            Vector3f[] p = new Vector3f[n];
            float[] r = new float[n];
            for (int k = 0; k < n; k++) {
                float t = k / (n - 1f);
                p[k] = finger(i, t, side, open, flap, grow, q.time);
                float pulse = Math.max(0, MathHelper.sin(t * 9 - q.time * 0.3f + i * 1.9f));
                r[k] = (0.062f * (1 - t * 0.8f) + 0.022f * pulse + (k == n - 2 ? 0.022f : 0)) * grow;
            }
            r[n - 1] = 0.006f;
            q.tube(p, r, 6, 0.98f, 0.95f, 0.035f);
            // Краплі зриваються з кінчиків
            for (int c = 0; c < 2; c++) {
                float fall = (q.time * 0.017f + i * 0.37f + c * 0.5f) % 1;
                Vector3f tip = p[n - 1];
                q.drop(tip.x, tip.y + 0.04f + fall * fall * 1.1f, tip.z, 0.042f * (1 - fall) * grow, 0.95f);
            }
        }
        for (int i = 0; i < 4; i++) {
            int base = i;
            q.sheet(9, 5, 0.45f, 1.5f, 0.02f, (s, t, o) -> {
                float hang = 1 - (0.26f + 0.05f * MathHelper.sin(q.time * 0.11f + base * 2)) * MathHelper.sin(t * MathHelper.PI);
                o.set(finger(base + t, s * hang, side, open, flap, grow, q.time));
                o.z += 0.05f * MathHelper.sin(t * MathHelper.PI) * MathHelper.sin(s * 6 - q.time * 0.18f + base);
            }, (s, t) -> 0.93f - 0.32f * s);
        }
    }

    // ---- Щит: краплі-лінзи літають навколо, а від удару зливаються у хвилю ----

    private static void shield(MatrixStack matrices, VertexConsumerProvider buffers, int light, float age, float grow, float[] hit, float bodyYaw) {
        float burst = hit == null ? 0 : hit[0];
        Liquid.draw(matrices, buffers, light, age, 0.85f + burst * 1.5f, -1, q -> {
            float rest = grow * (1 - Math.min(1, burst * 2.5f));
            for (int i = 0; i < 3; i++) {
                float w = i * MathHelper.TAU / 3 + age * 0.045f;
                lens(q, w, 0.62f + 0.16f * MathHelper.sin(age * 0.06f + i * 2.1f), 1.02f, 0.3f * rest, 0.34f * rest, 0, 0, i);
            }
            if (hit != null) {
                // Напрям удару у світі -> у простір моделі, що повернута разом із тілом
                float w = -(float) Math.toRadians(hit[2] - bodyYaw) - MathHelper.HALF_PI;
                float open = Math.min(1, hit[1] / 3) * Math.min(1, burst * 3);
                lens(q, w, 0.6f, 1.0f, 1.0f * open, 1.0f * open, burst, hit[1], 7);
            }
        });
    }

    private static void lens(Liquid q, float around, float y, float distance, float wide, float tall, float wave, float since, int seed) {
        if (wide < 0.03f) return;
        q.sheet(6, 22, 1.5f, 0.8f, 0.012f, (s, t, o) -> {
            float w = t * MathHelper.TAU;
            float edge = 1 + 0.1f * MathHelper.sin(w * 3 + q.time * 0.17f + seed) + 0.06f * MathHelper.sin(w * 5 - q.time * 0.23f);
            float a = around + MathHelper.cos(w) * s * edge * wide / distance;
            float bulge = distance + (1 - s * s) * 0.13f + wave * 0.12f * MathHelper.sin(s * 13 - since * 1.1f);
            o.set(MathHelper.cos(a) * bulge, y + MathHelper.sin(w) * s * edge * tall, MathHelper.sin(a) * bulge);
        }, (s, t) -> s > 0.99f ? 0.98f : 0.62f + 0.3f * s);
        // Товстий мокрий край
        int n = 23;
        Vector3f[] p = new Vector3f[n];
        float[] r = new float[n];
        for (int i = 0; i < n; i++) {
            float w = i * MathHelper.TAU / (n - 1);
            float edge = 1 + 0.1f * MathHelper.sin(w * 3 + q.time * 0.17f + seed) + 0.06f * MathHelper.sin(w * 5 - q.time * 0.23f);
            float a = around + MathHelper.cos(w) * edge * wide / distance;
            p[i] = new Vector3f(MathHelper.cos(a) * distance, y + MathHelper.sin(w) * edge * tall, MathHelper.sin(a) * distance);
            r[i] = Math.min(0.045f, wide * 0.16f) * (1 + 0.35f * MathHelper.sin(w * 2 - q.time * 0.12f + seed));
        }
        q.tube(p, r, 5, 0.98f, 0.98f, 0.03f);
    }

    // ---- Рука чи нога у воді: рідкий рукав, а за ним довгий плавець ----

    private static void limb(ModelPart part, float x, float length, float radius, float fin, float wide, float grow,
                             MatrixStack matrices, VertexConsumerProvider buffers, float age) {
        matrices.push();
        part.rotate(matrices);
        Liquid.draw(matrices, buffers, Liquid.BRIGHT, age, 1.1f, -1, q -> {
            int n = 9;
            Vector3f[] p = new Vector3f[n];
            float[] r = new float[n];
            for (int i = 0; i < n; i++) {
                float t = i / (n - 1f);
                p[i] = new Vector3f(x, -0.1f + t * (length + 0.1f) * grow, 0);
                r[i] = radius * (0.92f + 0.12f * MathHelper.sin(t * 8 - age * 0.35f));
            }
            r[0] = 0.02f;
            q.tube(p, r, 7, 0.95f, 0.98f, 0.05f);
            float from = length * grow - 0.06f;
            q.sheet(7, 6, 0.8f, 1.2f, 0.05f, (s, t, o) -> {
                float side = (t - 0.5f) * 2, spread = wide * MathHelper.sin(0.5f + s * 1.9f) * grow;
                float cut = 1 - 0.22f * Math.abs(MathHelper.sin(t * MathHelper.PI * 3));
                o.set(x + side * spread, from + s * fin * cut * grow, MathHelper.sin(age * 0.3f - s * 3.2f) * 0.16f * s);
            }, (s, t) -> 0.95f - 0.45f * s);
            for (int f = 0; f < 4; f++) { // промені плавця
                Vector3f[] b = new Vector3f[7];
                float[] br = new float[7];
                float t = (f + 0.5f) / 4, side = (t - 0.5f) * 2;
                for (int i = 0; i < 7; i++) {
                    float s = i / 6f;
                    b[i] = new Vector3f(x + side * wide * MathHelper.sin(0.5f + s * 1.9f) * grow, from + s * fin * 1.06f * grow, MathHelper.sin(age * 0.3f - s * 3.2f) * 0.16f * s);
                    br[i] = 0.034f * (1 - s * 0.85f) * grow;
                }
                q.tube(b, br, 5, 0.98f, 0.85f, 0.06f);
            }
        });
        matrices.pop();
    }

    /** Язички темного полумʼя над плечима й головою. */
    static void flames(Liquid q, float top) {
        for (int j = 0; j < 7; j++) {
            Vector3f[] p = new Vector3f[6];
            float[] r = new float[6];
            float sx = (j - 3) * 0.095f, start = Math.abs(j - 3) < 2 ? top : top + 0.42f, life = 0.75f + 0.25f * MathHelper.sin(q.time * 0.21f + j * 2.3f);
            for (int i = 0; i < 6; i++) {
                float t = i / 5f;
                p[i] = new Vector3f(sx * (Math.abs(j - 3) < 2 ? 1 : 1.15f) + MathHelper.sin(q.time * 0.19f + j * 1.7f - t * 3) * 0.07f * t,
                        start + 0.05f - t * 0.42f * life, 0.06f + 0.16f * t);
                r[i] = 0.075f * (1 - t) * life + 0.004f;
            }
            q.tube(p, r, 5, 0.85f, 0.15f, 0.05f);
        }
    }

    private void armor(MatrixStack matrices, VertexConsumerProvider buffers, int light, float age, int look, float grow) {
        getContextModel().copyBipedStateTo(armor);
        armor.setVisible(true);
        int alpha = (int) (grow * 255) << 24;
        armor.render(matrices, buffers.getBuffer(ARMOR_LAYERS[look]), light, OverlayTexture.DEFAULT_UV, alpha | 0xFFFFFF);
        if (grow < 0.6f) return;
        armor.hat.visible = false; // інакше потік світиться порожньою рамкою навколо шолома
        // Рідина повільно тече по пластинах
        float move = age * 0.004f % 1;
        armor.render(matrices, buffers.getBuffer(RenderLayer.getEnergySwirl(FLOW, move * 0.5f, move)), light, OverlayTexture.DEFAULT_UV, 0xFF3A2358);
        armor.render(matrices, buffers.getBuffer(ARMOR_GLOW[look]), Liquid.BRIGHT, OverlayTexture.DEFAULT_UV);
    }
}
