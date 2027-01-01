package ua.shadowself.client;

import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.decoration.ArmorStandEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import ua.shadowself.Reckoner;
import ua.shadowself.ShadowEntity;
import ua.shadowself.ShadowSteed;

/** Цифри, написані світлом: над Лічильником і, коли в тебе його рахівниця, над кожним ворогом. */
public final class Figures {
    /** Кожен знак - кілька мазків від нижнього лівого кута: ширина 1, висота 1.6. */
    private static final float[][][] DIGITS = {
            {{0.5f, 1.6f, 0.12f, 1.35f, 0.02f, 0.8f, 0.14f, 0.22f, 0.5f, 0, 0.88f, 0.24f, 0.98f, 0.8f, 0.86f, 1.36f, 0.5f, 1.6f}},
            {{0.14f, 1.2f, 0.56f, 1.6f, 0.52f, 0.8f, 0.5f, 0}, {0.16f, 0, 0.86f, 0.02f}},
            {{0.06f, 1.22f, 0.24f, 1.52f, 0.56f, 1.6f, 0.9f, 1.36f, 0.86f, 0.98f, 0.46f, 0.46f, 0.04f, 0.02f, 0.98f, 0.04f}},
            {{0.06f, 1.5f, 0.5f, 1.6f, 0.9f, 1.36f, 0.78f, 0.98f, 0.38f, 0.86f, 0.82f, 0.74f, 0.96f, 0.38f, 0.64f, 0.04f, 0.04f, 0.1f}},
            {{0.66f, 1.6f, 0.04f, 0.54f, 0.98f, 0.52f}, {0.72f, 1.04f, 0.68f, 0}},
            {{0.9f, 1.58f, 0.18f, 1.56f, 0.12f, 0.92f, 0.56f, 1.02f, 0.94f, 0.7f, 0.86f, 0.22f, 0.44f, 0, 0.04f, 0.14f}},
            {{0.84f, 1.56f, 0.36f, 1.28f, 0.06f, 0.66f, 0.14f, 0.16f, 0.52f, 0, 0.92f, 0.24f, 0.9f, 0.68f, 0.52f, 0.88f, 0.1f, 0.62f}},
            {{0.04f, 1.52f, 0.96f, 1.58f, 0.58f, 0.84f, 0.38f, 0}, {0.3f, 0.82f, 0.82f, 0.86f}},
            {{0.5f, 0.86f, 0.14f, 1.16f, 0.26f, 1.52f, 0.56f, 1.6f, 0.86f, 1.42f, 0.8f, 1.06f, 0.5f, 0.86f, 0.1f, 0.54f, 0.12f, 0.18f, 0.48f, 0, 0.88f, 0.16f, 0.9f, 0.54f, 0.5f, 0.86f}},
            {{0.9f, 1.02f, 0.5f, 0.74f, 0.1f, 0.96f, 0.12f, 1.4f, 0.48f, 1.6f, 0.88f, 1.38f, 0.92f, 0.8f, 0.7f, 0.26f, 0.24f, 0}}};
    private static final float[][] PLUS = {{0.1f, 0.78f, 0.9f, 0.8f}, {0.5f, 1.2f, 0.49f, 0.38f}}, MINUS = {{0.1f, 0.78f, 0.9f, 0.8f}}, TIMES = {{0.14f, 1.1f, 0.86f, 0.42f}, {0.84f, 1.12f, 0.16f, 0.4f}};
    /** Скільки чисел намальовано в останньому кадрі й скільки ударів лишилося тому, на кого дивишся: для перевірки. */
    public static int drawn, last;

    private Figures() {
    }

    private static float[][] of(char c) {
        return c >= '0' && c <= '9' ? DIGITS[c - '0'] : c == '+' ? PLUS : c == '-' ? MINUS : TIMES;
    }

    /** Напис лицем до ока; size - висота знака, done - яку частину вже дописано. */
    static void write(MatrixStack m, VertexConsumerProvider buffers, String s, float size, int hue, int core, float alpha, float time, float done) {
        float step = 1.32f, wide = s.length() * step - (step - 1), k = size / 1.6f;
        m.push();
        m.multiply(MinecraftClient.getInstance().gameRenderer.getCamera().getRotation());
        Metal.draw(m, buffers, Liquid.BRIGHT, 1, o -> {
            o.smoke(new float[]{-wide * k * 0.5f, 0.8f * k, -0.02f}, new float[]{wide * k * 0.5f, 0.8f * k, -0.02f}, 2.4f * k, 2.4f * k, 0x0A0616, 0.55f * alpha, 0.55f * alpha);
            for (int i = 0; i < s.length(); i++) {
                float x0 = (i * step - wide / 2) * k, born = i / (float) s.length(), seen = MathHelper.clamp((done - born) * s.length(), 0, 1);
                for (float[] line : of(s.charAt(i))) {
                    int n = line.length / 2 - 1;
                    for (int j = 0; j < n; j++) {
                        float part = MathHelper.clamp(seen * n - j, 0, 1);
                        if (part <= 0) break;
                        float wob = 0.03f * MathHelper.sin(time * 0.13f + i * 2 + j), ax = line[j * 2] + wob, ay = line[j * 2 + 1], bx = line[j * 2 + 2] + 0.03f * MathHelper.sin(time * 0.13f + i * 2 + j + 1), by = line[j * 2 + 3];
                        float[] a = {x0 + ax * k, ay * k, 0}, b = {x0 + (ax + (bx - ax) * part) * k, (ay + (by - ay) * part) * k, 0};
                        o.beam(a, b, 0.52f * k, hue, 0.75f * alpha);
                        o.beam(a, b, 0.2f * k, core, alpha);
                    }
                }
            }
        });
        m.pop();
    }

    /** Сила удару того, що в руці. Сервер її не розповідає, тож рахуємо з самої речі й зілля. */
    private static double blow(PlayerEntity p) {
        double[] k = {p.getAttributeBaseValue(EntityAttributes.GENERIC_ATTACK_DAMAGE), 0, 1};
        p.getMainHandStack().applyAttributeModifiers(net.minecraft.entity.EquipmentSlot.MAINHAND, (a, m) -> {
            if (!a.matches(EntityAttributes.GENERIC_ATTACK_DAMAGE)) return;
            switch (m.operation()) {
                case ADD_VALUE -> k[0] += m.value();
                case ADD_MULTIPLIED_BASE -> k[1] += m.value();
                case ADD_MULTIPLIED_TOTAL -> k[2] *= 1 + m.value();
            }
        });
        var strong = p.getStatusEffect(net.minecraft.entity.effect.StatusEffects.STRENGTH);
        var weak = p.getStatusEffect(net.minecraft.entity.effect.StatusEffects.WEAKNESS);
        if (strong != null) k[0] += 3 * (strong.getAmplifier() + 1);
        if (weak != null) k[0] -= 4 * (weak.getAmplifier() + 1);
        return Math.max(0, k[0] * (1 + k[1]) * k[2]);
    }

    /** Скільки моїх ударів лишилося йому жити: сила удару мінус те, що стримає броня. */
    static int hits(PlayerEntity p, LivingEntity e) {
        float blow = (float) blow(p), armor = e.getArmor(), tough = (float) e.getAttributeValue(EntityAttributes.GENERIC_ARMOR_TOUGHNESS);
        float held = MathHelper.clamp(armor - blow / (2 + tough / 4), armor * 0.2f, 20);
        blow *= 1 - held / 25;
        return blow <= 0.01f ? 99 : Math.min(99, MathHelper.ceil((e.getHealth() + e.getAbsorptionAmount()) / blow - 0.001f));
    }

    static void render(WorldRenderContext ctx) {
        last = -1;
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.world == null || mc.player == null || ctx.matrixStack() == null || ctx.consumers() == null) return;
        boolean counts = mc.player.getMainHandStack().isOf(Reckoner.ABACUS) || mc.player.getOffHandStack().isOf(Reckoner.ABACUS);
        if (!counts) return;
        float delta = ctx.tickCounter().getTickDelta(false);
        Vec3d cam = ctx.camera().getPos();
        MatrixStack m = ctx.matrixStack();
        for (Entity x : mc.world.getEntities()) {
            if (!(x instanceof LivingEntity e) || e == mc.player || !e.isAlive() || e.isInvisible() || e instanceof ArmorStandEntity || e instanceof Reckoner || e instanceof ShadowEntity || e instanceof ShadowSteed || e.squaredDistanceTo(mc.player) > 18 * 18 || !mc.player.canSee(e)) continue;
            int n = hits(mc.player, e);
            Vec3d at = e.getLerpedPos(delta);
            float far = (float) at.distanceTo(cam), size = MathHelper.clamp(0.2f + far * 0.018f, 0.22f, 0.5f);
            boolean low = n <= 1;
            m.push();
            m.translate(at.x - cam.x, at.y - cam.y + e.getHeight() + 0.32 + (e.hasCustomName() ? 0.3 : 0), at.z - cam.z);
            write(m, ctx.consumers(), String.valueOf(n), size, low ? 0xFF5A4A : 0xE8A83A, low ? 0xFFF0E0 : 0xFFF6DA, 0.9f * MathHelper.clamp((20 - far) / 4, 0, 1), e.age + delta, 1);
            m.pop();
            drawn++;
            if (mc.targetedEntity == e) last = n;
        }
    }
}
