package ua.shadowself.client;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.EnderDragonEntityRenderer;
import net.minecraft.client.render.entity.model.EntityModelLayers;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.boss.dragon.EnderDragonEntity;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;
import net.minecraft.util.math.Vec3d;
import ua.shadowself.ModParticles;
import ua.shadowself.OddShadow;

import java.util.HashMap;
import java.util.Map;

/**
 * Дракон із курячої тіні: ванільна постать, вилита з рідини. Підводиться із землі, шия й хвіст тягнуться слідом за польотом,
 * на поворотах він лягає на крило, а падаючи - ширяє.
 */
final class Drake {
    private static final float SIZE = 0.62f;
    /** Спина під вершником: на стільки пікселів моделі позаду крил. */
    private static final float SEAT = 13;

    private static final class Body {
        EnderDragonEntity d;
        int age = -1;
        float bank, lastBank;
    }

    private static final Map<Integer, Body> ALL = new HashMap<>();
    private static EnderDragonEntityRenderer.DragonEntityModel model;

    private Drake() {
    }

    static void clear() {
        ALL.clear();
    }

    private static Body tick(OddShadow e) {
        Body b = ALL.computeIfAbsent(e.getId(), k -> new Body());
        if (b.d == null || b.d.getWorld() != e.getWorld()) {
            b.d = EntityType.ENDER_DRAGON.create(e.getWorld());
            b.age = -1;
        }
        if (b.d == null) return b;
        if (b.age < 0) {
            for (double[] s : b.d.segmentCircularBuffer) {
                s[0] = e.getYaw();
                s[1] = e.getY();
            }
            b.d.latestSegment = 0;
            b.age = e.age - 1;
        }
        if (e.age - b.age > 6) b.age = e.age - 1;
        while (b.age < e.age) {
            b.age++;
            b.d.latestSegment = b.d.latestSegment + 1 & 63;
            double[] s = b.d.segmentCircularBuffer[b.d.latestSegment];
            double dy = e.getY() - e.prevY;
            s[0] = e.getYaw();
            s[1] = e.getY();
            b.lastBank = b.bank;
            b.bank += (MathHelper.clamp(MathHelper.wrapDegrees(e.getYaw() - e.prevYaw) * 6.5f, -42, 42) - b.bank) * 0.18f;
            b.d.prevWingPosition = b.d.wingPosition;
            // Угору б'є крилами частіше, вниз ширяє
            b.d.wingPosition += MathHelper.clamp(0.072f + (float) dy * 0.05f, 0.026f, 0.105f);
            var r = e.getRandom();
            if (e.up > 0.5f && r.nextInt(2) == 0) e.getWorld().addParticle(r.nextInt(5) == 0 ? ModParticles.WISP : ModParticles.DROP, e.getX() + (r.nextFloat() - 0.5f) * 7, e.getY() + 0.4, e.getZ() + (r.nextFloat() - 0.5f) * 7, 0, -0.03, 0);
        }
        if (ALL.size() > 4) ALL.keySet().removeIf(k -> k != e.getId());
        return b;
    }

    static void draw(OddShadow e, float delta, float up, float shown, MatrixStack m, VertexConsumerProvider buffers, int light, Vec3d cam) {
        Body b = tick(e);
        if (b.d == null) return;
        if (model == null) model = new EnderDragonEntityRenderer.DragonEntityModel(MinecraftClient.getInstance().getEntityModelLoader().getModelPart(EntityModelLayers.ENDER_DRAGON));
        float time = e.age + delta, grown = up * up * (3 - 2 * up), wide = 1 + 0.45f * (1 - grown);
        float beat = MathHelper.lerp(delta, b.d.prevWingPosition, b.d.wingPosition), g = MathHelper.sin(beat * MathHelper.TAU - 1) + 1;
        g = (g * g + g * 2) * 0.05f;
        m.push();
        m.multiply(RotationAxis.NEGATIVE_Y.rotationDegrees(MathHelper.lerpAngleDegrees(delta, e.prevYaw, e.getYaw())));
        m.multiply(RotationAxis.POSITIVE_X.rotationDegrees(MathHelper.lerp(delta, e.prevPitch, e.getPitch()) * grown));
        m.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(MathHelper.lerp(delta, b.lastBank, b.bank)));
        m.scale(wide, Math.max(0.04f, grown), wide);
        m.translate(0, 0.62f, 0); // спина рівно під вершником
        m.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(180)); // модель дракона дивиться назад відносно решти істот
        m.scale(-SIZE, -SIZE, SIZE);
        m.translate(0, 2 - g - 4 / 16f, 3 - SEAT / 16f); // модель сама підстрибує на g, а вершник - ні
        model.animateModel(b.d, 0, 0, delta);
        Apparition.flood((o, c) -> model.render(m, o, light, OverlayTexture.DEFAULT_UV, c), Apparition.DRAGON, buffers, cam, light, time, 0.97f * Math.min(1, shown * 1.4f), 0.7f, -1e6);
        if (grown > 0.6f) model.render(m, buffers.getBuffer(Apparition.DRAGON_EYES), Liquid.BRIGHT, OverlayTexture.DEFAULT_UV, -1);
        m.pop();
    }
}
