package ua.shadowself.client;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.client.render.entity.LivingEntityRenderer;
import net.minecraft.client.render.model.json.ModelTransformationMode;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.LivingEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.text.Text;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;
import ua.shadowself.Smithy;
import ua.shadowself.Twain;

/** Великі: Дві голови, що сваряться вголос, і Кузня на ногах. */
final class Giants {
    private static final Brush.Cast BOXES = new Brush.Cast();
    private static final Brush.Drops DROPS = new Brush.Drops();

    private Giants() {
    }

    private static void turn(LivingEntity e, float delta, MatrixStack m, float k) {
        float gone = e.deathTime > 0 ? Math.min(1, (e.deathTime + delta) / 19) : 0;
        m.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(-MathHelper.lerpAngleDegrees(delta, e.prevBodyYaw, e.bodyYaw)));
        m.scale(k * (1 + 0.6f * gone), k * (1 - gone * gone), k * (1 + 0.6f * gone));
    }

    private static float yaw(LivingEntity e, float delta, float most) {
        float body = MathHelper.lerpAngleDegrees(delta, e.prevBodyYaw, e.bodyYaw), head = MathHelper.lerpAngleDegrees(delta, e.prevHeadYaw, e.headYaw);
        return -MathHelper.clamp(MathHelper.wrapDegrees(head - body), -most, most) * MathHelper.RADIANS_PER_DEGREE;
    }

    /** Річ у повітрі, там, де її тримає істота: at - у власних осях істоти. */
    private static void thing(LivingEntity e, ItemStack s, float[] at, float size, float spin, MatrixStack m, VertexConsumerProvider buffers, int light) {
        m.push();
        m.translate(at[0], at[1], at[2]);
        m.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(spin));
        m.scale(size, size, size);
        MinecraftClient.getInstance().getItemRenderer().renderItem(s, ModelTransformationMode.FIXED, light, OverlayTexture.DEFAULT_UV, m, buffers, e.getWorld(), e.getId());
        m.pop();
    }

    // ---- Дві голови ----

    static final class OfTwain extends PreyRenderer.Of<Twain> {
        OfTwain(EntityRendererFactory.Context ctx) {
            super(ctx, 1.1f);
        }

        @Override
        protected boolean hasLabel(Twain e) {
            return false;
        }

        @Override
        public void render(Twain e, float yaw, float delta, MatrixStack m, VertexConsumerProvider buffers, int light) {
            boolean umbra = buffers instanceof Umbra;
            Ettin s = new Ettin(e.age + delta);
            s.seed = Math.floorMod(e.getId(), 90);
            s.kind = e.trick();
            s.wind = e.mood(0, delta);
            s.cut = e.mood(1, delta);
            s.bicker = e.mood(2, delta);
            s.agree = e.mood(3, delta);
            s.left = e.mood(4, delta);
            s.right = e.mood(5, delta);
            for (int i = 0; i < 2; i++) s.say[i] = e.line(i) >= 0 ? 1 : 0;
            s.stride = Math.min(1, e.limbAnimator.getSpeed(delta) * 1.5f);
            s.step = e.limbAnimator.getPos(delta) * 0.42f;
            s.yaw = yaw(e, delta, 50);
            s.pitch = MathHelper.lerp(delta, e.prevPitch, e.getPitch()) * 0.5f * MathHelper.RADIANS_PER_DEGREE;
            BOXES.clear();
            DROPS.clear();
            s.draw(BOXES, DROPS);
            m.push();
            turn(e, delta, m, Ettin.BIG);
            Coat.of("ettin", Hide.ETTIN, Ettin.Skin::new, e.getWorld().getTime()).boxes(BOXES, m, buffers, light, LivingEntityRenderer.getOverlay(e, 0), 0.95f);
            if (!umbra && e.deathTime == 0) {
                for (int i = 0; i < 2; i++) if (!e.has(i).isEmpty()) thing(e, e.has(i), s.mouths[i], 0.34f, 0, m, buffers, light);
                Metal.draw(m, buffers, Liquid.BRIGHT, 1, o -> {
                    o.spot(s.eyes[0], 0.14f + 0.1f * s.wind, 0xFFB43A, 0.5f);
                    for (int i = 1; i < 3; i++) o.spot(s.eyes[i], 0.16f + 0.1f * s.wind, 0xFFF2BE, 0.28f + 0.3f * s.wind);
                });
            }
            m.pop();
            if (umbra || e.deathTime > 0 || e.getId() < 0 || e.squaredDistanceTo(dispatcher.camera.getPos()) > 34 * 34) return;
            for (int i = 0; i < 2; i++) if (e.line(i) >= 0) { // слова над кожною головою; права трохи вище, щоб не злипались
                var at = e.head(i, delta).subtract(e.getLerpedPos(delta));
                m.push();
                m.translate(at.x, at.y - e.getHeight() + (i == 0 ? 0.35 : 0.72), at.z);
                renderLabelIfPresent(e, Text.translatable("twain.shadowself." + (i == 0 ? "l" : "r") + e.line(i)).withColor(i == 0 ? 0xE8B46A : 0xF0E6CB), m, buffers, LightmapTextureManager.MAX_LIGHT_COORDINATE, delta);
                m.pop();
            }
        }
    }

    // ---- Кузня на ногах ----

    static final class OfSmithy extends PreyRenderer.Of<Smithy> {
        private static final Hearth.Skin SKIN = new Hearth.Skin();

        OfSmithy(EntityRendererFactory.Context ctx) {
            super(ctx, 1.1f);
        }

        @Override
        public void render(Smithy e, float yaw, float delta, MatrixStack m, VertexConsumerProvider buffers, int light) {
            boolean umbra = buffers instanceof Umbra;
            Hearth s = new Hearth(e.age + delta);
            s.seed = Math.floorMod(e.getId(), 90);
            s.kind = e.trick();
            s.weapon = e.getId() < 0 ? Smithy.HAMMER : e.weapon();
            s.wind = e.mood(0, delta);
            s.cut = e.mood(1, delta);
            s.work = e.mood(2, delta);
            s.cold = e.mood(3, delta);
            s.full = e.mood(4, delta);
            s.clang = MathHelper.lerp(delta, e.lastClang, e.clang);
            s.stride = Math.min(1, e.limbAnimator.getSpeed(delta) * 1.6f);
            s.step = e.limbAnimator.getPos(delta) * 0.6f;
            s.yaw = yaw(e, delta, 50);
            BOXES.clear();
            DROPS.clear();
            s.draw(BOXES, DROPS);
            m.push();
            turn(e, delta, m, Hearth.BIG);
            SKIN.heat = 1 - s.cold;
            Coat coat = Coat.of("hearth", Hide.HEARTH, () -> SKIN, e.getWorld().getTime());
            int warm = LightmapTextureManager.pack(Math.max(LightmapTextureManager.getBlockLightCoordinates(light), Math.round(7 * (1 - s.cold))), LightmapTextureManager.getSkyLightCoordinates(light));
            coat.boxes(BOXES, m, buffers, warm, LivingEntityRenderer.getOverlay(e, 0), 0.95f);
            if (!umbra) {
                coat.drops(DROPS, m, buffers, light);
                if (!e.fed().isEmpty()) thing(e, e.fed(), s.maw, 0.55f, 20 * MathHelper.sin(s.time * 0.05f), m, buffers, LightmapTextureManager.MAX_LIGHT_COORDINATE);
                if (e.deathTime == 0 && s.cold < 0.9f) Metal.draw(m, buffers, Liquid.BRIGHT, 1, o -> {
                    float k = (1 - s.cold) * (0.85f + 0.15f * MathHelper.sin(s.time * 0.4f) * MathHelper.sin(s.time * 0.27f));
                    o.spot(s.maw, 1.15f + 0.6f * Math.max(s.wind, s.cut), 0xFF8A1E, 0.42f * k);
                    for (float[] q : s.eyes) o.spot(q, 0.24f, 0xFFB03A, 0.5f * k);
                    if (s.weapon > 0 || s.work > 0.4f) o.spot(s.tip, 0.7f, 0xFF8A1E, 0.35f * k);
                    if (s.work > 0.3f) o.spot(s.block, 0.5f + 0.9f * s.clang, 0xFFD27A, (0.3f + 0.6f * s.clang) * k);
                });
            }
            m.pop();
            super.render(e, yaw, delta, m, buffers, light);
        }
    }
}
