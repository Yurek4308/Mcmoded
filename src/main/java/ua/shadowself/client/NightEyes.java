package ua.shadowself.client;

import com.mojang.blaze3d.systems.RenderSystem;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.block.BlockState;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.BufferRenderer;
import net.minecraft.client.render.BuiltBuffer;
import net.minecraft.client.render.GameRenderer;
import net.minecraft.client.render.Tessellator;
import net.minecraft.client.render.VertexFormat;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.decoration.ArmorStandEntity;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.mob.Monster;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.registry.tag.EntityTypeTags;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.EmptyBlockView;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import ua.shadowself.Hollow;
import ua.shadowself.Net;
import ua.shadowself.Seep;
import ua.shadowself.ShadowData;
import ua.shadowself.ShadowEntity;

/** Очі тіні на екрані: кліпнув, і темрява розступилась. З дев'ятнадцятого рівня видно ще й тепло живого крізь стіни. Тут же темрява щілини, в яку протік. */
public final class NightEyes {
    private static float open, last, slit, lastSlit;
    private static int blink = 20, after = 100;
    private static boolean was;
    /** Скільки сердець намальовано в останньому кадрі: для перевірки. */
    public static int hearts;

    private NightEyes() {
    }

    static void clear() {
        open = last = slit = lastSlit = 0;
        blink = 20;
        after = 100;
        was = false;
    }

    public static float open() {
        return open;
    }

    public static float slit() {
        return slit;
    }

    static void tick(MinecraftClient mc) {
        Net.Sync s = Net.CLIENT.get(mc.player.getId());
        boolean on = s != null && (s.flags() & ShadowData.SEES) != 0;
        if (on != was) {
            was = on;
            blink = 0;
            after = 0;
        }
        blink++;
        after++;
        last = open;
        open = MathHelper.clamp(open + (on ? 0.14f : -0.14f), 0, 1);
        lastSlit = slit;
        BlockState in = s != null && (s.flags() & ShadowData.PUDDLE) != 0 ? Seep.inside(mc.player) : null;
        float want = in == null ? 0 : in.isFullCube(EmptyBlockView.INSTANCE, net.minecraft.util.math.BlockPos.ORIGIN) ? 0.72f : 0.4f;
        slit += (want - slit) * 0.35f;
    }

    /** Нічний зір у грі вмикається одразу на повну; наш проступає, поки стулені повіки. */
    public static float strength(LivingEntity e, float delta, float full) {
        if (e != MinecraftClient.getInstance().player || after > 45) return full;
        StatusEffectInstance n = e.getStatusEffect(StatusEffects.NIGHT_VISION);
        if (n == null || !n.isAmbient() || n.shouldShowIcon() || n.getDuration() > 260) return full;
        float k = MathHelper.lerp(delta, last, open);
        return full * k * k * (3 - 2 * k);
    }

    static void overlay(DrawContext ctx, float delta) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.player == null || !mc.options.getPerspective().isFirstPerson()) return;
        int w = ctx.getScaledWindowWidth(), h = ctx.getScaledWindowHeight();
        float k = MathHelper.lerp(delta, last, open), t = blink - 1 + delta, shut = t < 9 ? 0.55f * MathHelper.sin(t / 9 * MathHelper.PI) : 0, crack = MathHelper.lerp(delta, lastSlit, slit);
        if (k > 0.02f) { // краї зору темні й лілові
            int c = (int) (95 * k) << 24 | 0x1A0B33;
            ctx.fillGradient(0, 0, w, h / 5, c, 0x001A0B33);
            ctx.fillGradient(0, h - h / 5, w, h, 0x001A0B33, c);
        }
        if (Math.max(shut, crack) > 0.02f) Blind.lids(ctx, w, h, Math.max(shut, crack), 0x07040E);
        ctx.draw();
    }

    // ---- Тепло живого ----

    static void render(WorldRenderContext ctx) {
        hearts = 0;
        MinecraftClient mc = MinecraftClient.getInstance();
        if (open <= 0 || mc.player == null || mc.world == null || ctx.matrixStack() == null) return;
        Net.Sync s = Net.CLIENT.get(mc.player.getId());
        if (s == null || s.level() < ShadowData.LV_WARM) return;
        float delta = ctx.tickCounter().getTickDelta(false), k = MathHelper.lerp(delta, last, open);
        Vec3d cam = ctx.camera().getPos();
        Matrix4f m = ctx.matrixStack().peek().getPositionMatrix();
        Vector3f right = new Vector3f(1, 0, 0).rotate(ctx.camera().getRotation()), up = new Vector3f(0, 1, 0).rotate(ctx.camera().getRotation());
        RenderSystem.enableBlend();
        RenderSystem.blendFunc(com.mojang.blaze3d.platform.GlStateManager.SrcFactor.SRC_ALPHA, com.mojang.blaze3d.platform.GlStateManager.DstFactor.ONE);
        RenderSystem.disableDepthTest();
        RenderSystem.disableCull();
        RenderSystem.setShader(GameRenderer::getPositionColorProgram);
        BufferBuilder buf = Tessellator.getInstance().begin(VertexFormat.DrawMode.QUADS, VertexFormats.POSITION_COLOR);
        for (LivingEntity e : mc.world.getEntitiesByClass(LivingEntity.class, mc.player.getBoundingBox().expand(16), e -> e != mc.player && e.isAlive() && !e.isInvisible() && !(e instanceof ArmorStandEntity) && !(e instanceof ShadowEntity) && !(e instanceof Hollow) && !(e instanceof ua.shadowself.Stalker) && !(e instanceof ua.shadowself.Swarm))) {
            float far = e.distanceTo(mc.player), a = k * MathHelper.clamp((16 - far) / 5, 0, 1) * MathHelper.clamp((far - 1.5f) / 2, 0, 1);
            if (mc.player.canSee(e)) a *= 0.35f; // кого й так видно, тому досить жаринки
            if (a < 0.02f) continue;
            boolean cold = e.getType().isIn(EntityTypeTags.UNDEAD);
            int c = cold ? 0x7FA0FF : e instanceof Monster ? 0xFF4E6E : e instanceof PlayerEntity ? 0x8FEBD8 : 0xFFB067;
            float rate = 0.16f + 0.14f * (1 - e.getHealth() / e.getMaxHealth()), t = (e.age + delta) * rate + e.getId(), beat = cold ? 0.2f : Math.max(0, MathHelper.sin(t)) * Math.max(0, MathHelper.sin(t)) + 0.5f * Math.max(0, MathHelper.sin(t - 0.9f));
            Vec3d at = e.getLerpedPos(delta).add(0, e.getHeight() * 0.62, 0).subtract(cam);
            float r = MathHelper.clamp(e.getWidth() * 0.55f, 0.2f, 0.9f) * (0.8f + 0.25f * beat);
            glow(buf, m, at, right, up, r * 1.7f, c, a * 0.34f);
            glow(buf, m, at, right, up, r * 0.6f, c, a * (0.55f + 0.35f * beat));
            hearts++;
        }
        BuiltBuffer done = buf.endNullable();
        if (done != null) BufferRenderer.drawWithGlobalProgram(done);
        RenderSystem.defaultBlendFunc();
        RenderSystem.enableCull();
        RenderSystem.enableDepthTest();
        RenderSystem.disableBlend();
    }

    private static void glow(BufferBuilder buf, Matrix4f m, Vec3d at, Vector3f right, Vector3f up, float r, int color, float alpha) {
        int in = (int) (255 * MathHelper.clamp(alpha, 0, 1)) << 24 | color;
        for (int i = 0; i < 16; i++) {
            float a = i * MathHelper.TAU / 16, b = (i + 1) * MathHelper.TAU / 16;
            buf.vertex(m, (float) at.x, (float) at.y, (float) at.z).color(in);
            buf.vertex(m, (float) at.x, (float) at.y, (float) at.z).color(in);
            edge(buf, m, at, right, up, r, a, color);
            edge(buf, m, at, right, up, r, b, color);
        }
    }

    private static void edge(BufferBuilder buf, Matrix4f m, Vec3d at, Vector3f right, Vector3f up, float r, float a, int color) {
        float x = MathHelper.cos(a) * r, y = MathHelper.sin(a) * r;
        buf.vertex(m, (float) at.x + right.x * x + up.x * y, (float) at.y + right.y * x + up.y * y, (float) at.z + right.z * x + up.z * y).color(color & 0xFFFFFF);
    }
}
