package ua.shadowself.client;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.client.resource.language.I18n;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;
import net.minecraft.util.math.Vec3d;
import org.joml.Vector3f;
import ua.shadowself.Burden;
import ua.shadowself.FallenHeart;
import ua.shadowself.Net;

import java.util.HashSet;
import java.util.Set;

/** Ноша на екрані: саме серце, руки, що його тримають, і стукіт унизу екрана. */
public final class Bearer {
    private static final Set<Integer> HANDS = new HashSet<>();
    private static final int GLOW = 0x2CE8B4, PALE = 0xD0FFF0, HURT = 0xFF5A7A;
    private static FallenHeart near;
    private static float shown, lastShown;
    private static boolean mine;
    /** Скільки сердець намальовано в останньому кадрі: для перевірки. */
    public static int drawn;

    private Bearer() {
    }

    static void init() {
        Burden.held = p -> HANDS.contains(p.getId());
    }

    static void clear() {
        HANDS.clear();
        near = null;
        shown = lastShown = 0;
        mine = false;
    }

    /** Чи серце зараз у моїх руках. */
    public static boolean carrying() {
        return mine;
    }

    static void tick(MinecraftClient mc) {
        lastShown = shown;
        HANDS.clear();
        FallenHeart found = null;
        boolean was = mine;
        mine = false;
        if (mc.world != null && mc.player != null) for (Entity e : mc.world.getEntities()) {
            if (!(e instanceof FallenHeart h)) continue;
            if (h.bearer() != 0) {
                HANDS.add(h.bearer());
                mine |= h.bearer() == mc.player.getId();
            }
            if (h.state() < FallenHeart.DONE && (h.state() != FallenHeart.LIES || h.health() < 1)) found = h;
        }
        if (found != null) near = found;
        shown = MathHelper.clamp(shown + (found != null ? 0.1f : -0.1f), 0, 1);
        if (mine && !was && mc.player != null) mc.player.stopUsingItem();
        if (found != null && mc.player != null && found.squaredDistanceTo(mc.player) < 20 * 20) { // стукіт чути тому, хто поруч, і в чиїх воно руках, тому гучніше
            float a = MathHelper.fractionalPart(found.lastBeat), b = MathHelper.fractionalPart(found.beat);
            if (b < a || a < 0.24f && b >= 0.24f) mc.player.playSound(ua.shadowself.ModSounds.HEARTBEAT, (mine ? 0.5f : 0.22f) * (b < a ? 1 : 0.6f), b < a ? 0.8f : 0.95f);
        }
    }

    /** Руки складені перед грудьми. */
    static void pose(LivingEntity e, float[] p, float delta) {
        if (HANDS.isEmpty() || !HANDS.contains(e.getId())) return;
        float sway = 0.03f * MathHelper.sin((e.age + delta) * 0.3f);
        Moves.arm(p, Moves.RIGHT_ARM, 1, -0.92f + sway, -0.36f, 0, 0.85f);
        Moves.arm(p, Moves.LEFT_ARM, 1, -0.92f + sway, 0.36f, 0, 0.85f);
    }

    static void hud(DrawContext ctx, float delta) {
        MinecraftClient mc = MinecraftClient.getInstance();
        float a = MathHelper.lerp(delta, lastShown, shown);
        if (a <= 0.02f || near == null || mc.player == null || mc.options.hudHidden) return;
        a = a * a * (3 - 2 * a);
        float whole = MathHelper.lerp(delta, near.lastWhole, near.whole), thump = FallenHeart.thump(MathHelper.lerp(delta, near.lastBeat, near.beat)), hurt = MathHelper.lerp(delta, near.lastHurt, near.hurt);
        float x = ctx.getScaledWindowWidth() / 2f, y = ctx.getScaledWindowHeight() - 94 + 40 * (1 - a), r = 12 + 1.6f * thump;
        int hue = whole < 0.3f ? HURT : GLOW;
        ctx.draw();
        Shapes.ring(ctx, x, y, 0, r + 5, 0xB0100820, 0x00100820);
        Shapes.ring(ctx, x, y, r, r + 2.6f, 0xFF1C1034);
        Shapes.arc(ctx, x, y, r, r + 2.6f, whole, 0xFF000000 | hue);
        if (near.heavy() > 0.02f) Shapes.arc(ctx, x, y, r + 3.4f, r + 4.8f, near.heavy(), near.heavy() > 0.95f && mc.player.age % 10 < 5 ? 0xFFFF9AA6 : 0xFFB98CFF); // що важче, то далі замикається друге коло
        float k = (r - 3.5f) / 10, beat = 1 + 0.16f * thump;
        for (int i = 0; i < 2; i++) { // саме серце: темне, а в ньому світле
            Shapes.heart(ctx, x, y, k * beat * (i == 0 ? 9.6f : 6.4f), i == 0 ? hurt > 0.15f ? 0xFF6A1830 : 0xFF0E3A34 : 0xFF000000 | (hurt > 0.15f ? HURT : hue));
        }
        if (mine) {
            String one = mc.options.attackKey.getBoundKeyLocalizedText().getString() + " · " + I18n.translate("burden.shadowself.push"), two = mc.options.useKey.getBoundKeyLocalizedText().getString() + " · " + I18n.translate("burden.shadowself.throw");
            Type.BODY.draw(ctx, one, x - r - 12 - Type.BODY.width(one, 9), y + 3, 9, 0xE0D0FFF0);
            if (near.state() == FallenHeart.CARRIED) Type.BODY.draw(ctx, two, x + r + 12, y + 3, 9, 0xE0D0FFF0);
        }
    }

    static final class OfHeart extends PreyRenderer.Of<FallenHeart> {
        OfHeart(EntityRendererFactory.Context ctx) {
            super(ctx, 0.25f);
        }

        @Override
        public boolean shouldRender(FallenHeart e, net.minecraft.client.render.Frustum frustum, double x, double y, double z) {
            return true;
        }

        @Override
        public void render(FallenHeart e, float yaw, float delta, MatrixStack m, VertexConsumerProvider buffers, int light) {
            boolean umbra = buffers instanceof Umbra;
            if (umbra) return;
            drawn++;
            float time = e.age + delta, held = MathHelper.lerp(delta, e.lastHeld, e.held), whole = MathHelper.lerp(delta, e.lastWhole, e.whole), hurt = MathHelper.lerp(delta, e.lastHurt, e.hurt), deep = MathHelper.lerp(delta, e.lastDeep, e.deep);
            float thump = FallenHeart.thump(MathHelper.lerp(delta, e.lastBeat, e.beat)), gone = e.state() == FallenHeart.BURST ? Math.min(1, (e.since + delta) / 16) : 0, done = e.state() == FallenHeart.DONE ? Math.min(1, (e.since + delta) / 70) : 0;
            if (gone >= 1) return;
            Vec3d at = Vec3d.ZERO;
            float turn = time * 0.02f;
            boolean own = false;
            if (e.getWorld().getEntityById(e.bearer()) instanceof LivingEntity p && e.state() == FallenHeart.CARRIED) { // у руках: рівно там, де груди того, хто несе
                float body = MathHelper.lerpAngleDegrees(delta, p.prevBodyYaw, p.bodyYaw);
                at = p.getLerpedPos(delta).subtract(e.getLerpedPos(delta)).add(Vec3d.fromPolar(0, body).multiply(0.5)).add(0, p.getHeight() * 0.58, 0);
                turn = -body * MathHelper.RADIANS_PER_DEGREE;
                MinecraftClient mc = MinecraftClient.getInstance();
                own = p == mc.getCameraEntity() && mc.options.getPerspective().isFirstPerson();
                if (own) at = at.add(Vec3d.fromPolar(0, body).multiply(0.14)).add(0, -0.16, 0); // щоб не затуляло, куди йдеш
            } else at = at.add(0, e.state() == FallenHeart.FLIES ? 1.05 : 0.42 + 0.06 * MathHelper.sin(time * 0.09f) + 0.25 * deep + 0.5 * done, 0);
            if (e.state() == FallenHeart.FLIES) turn = time * 0.5f;
            float size = (own ? 0.78f : 1) * (0.27f + 0.12f * deep + 0.16f * done) * (1 + 0.14f * thump) * (1 - gone * gone) * (1 - 0.6f * done * done);
            m.push();
            m.translate(at.x, at.y, at.z);
            float low = (float) -at.y;
            if (e.state() != FallenHeart.CARRIED && e.state() != FallenHeart.FLIES) Liquid.draw(m, buffers, light, time, 0.9f, GLOW, 1, q -> {
                q.puddle(0, low + 0.02f, 0, 0.5f + 1.5f * deep + 0.05f * thump, 0.9f * (1 - done));
                if (deep > 0.05f) q.tendrils(0, low + 0.02f, 0, 1.1f + 0.7f * deep, 0.9f * deep, 7, 1.4f, 0.06f, deep * (1 - done)); // вростає корінням
            });
            int hue = hurt > 0.2f || whole < 0.3f && MathHelper.fractionalPart(time * 0.05f) < 0.5f ? HURT : GLOW;
            if (e.state() == FallenHeart.LIES || deep > 0.1f) Metal.draw(m, buffers, Liquid.BRIGHT, 1, o -> { // промінь угору рівний, хоч саме серце й похилене
                o.beam(new float[]{0, 0.3f, 0}, new float[]{0, 14 + 26 * done, 0}, 0.3f + 0.5f * done, hue, 0.22f + 0.15f * thump + 0.6f * done * (1 - done));
                o.beam(new float[]{0, 0.3f, 0}, new float[]{0, 11 + 20 * done, 0}, 0.09f + 0.2f * done, 0xFFFFFF, 0.4f * (1 - 0.5f * done));
            });
            m.multiply(RotationAxis.POSITIVE_Y.rotation(turn));
            m.multiply(RotationAxis.POSITIVE_Z.rotation(-0.16f));
            Liquid.draw(m, buffers, Math.max(light, 0x60), time, 1.1f, hurt > 0.2f ? HURT : GLOW, 1, q -> {
                q.sheet(14, 20, 1.5f, 1.3f, 0.01f, (s, t, o) -> surface(s, t, size, time, thump, o), (s, t) -> 1);
                for (int i = 0; i < 3; i++) { // судини вгорі обірвані й досі шукають, куди вернутися
                    float a = i * 2.1f + 0.5f, w = 0.1f * MathHelper.sin(time * 0.13f + i * 2);
                    Vector3f[] p = {new Vector3f(0.16f * MathHelper.cos(a) * size / 0.27f * 0.5f, 0.35f * size, 0.14f * MathHelper.sin(a) * size / 0.27f * 0.4f), new Vector3f((0.34f * MathHelper.cos(a) + w * 0.3f) * size, 1.02f * size, 0.3f * MathHelper.sin(a) * size),
                            new Vector3f((0.72f * MathHelper.cos(a) + w) * size, (1.42f - 0.1f * i) * size, (0.6f * MathHelper.sin(a) + w) * size), new Vector3f((1.05f * MathHelper.cos(a) + 2 * w) * size, (1.3f - 0.14f * i + w) * size, (0.95f * MathHelper.sin(a) + w) * size)};
                    q.tube(p, new float[]{0.2f * size, 0.17f * size, 0.12f * size, 0.03f * size}, 6, 1, 0.9f, 0.05f);
                }
            });
            Metal.draw(m, buffers, Liquid.BRIGHT, 1, o -> {
                Vector3f a = new Vector3f(), b = new Vector3f();
                float power = (0.3f + 0.75f * thump) * (0.4f + 0.6f * whole);
                for (int v = 0; v < 7; v++) { // прожилки біжать від судин до вістря; що слабше серце, то їх менше
                    if (v / 7f > whole + 0.15f) break;
                    float w = v / 7f + 0.04f;
                    for (int i = 2; i < 12; i++) {
                        float s0 = i / 14f, s1 = (i + 1) / 14f;
                        surface(s0, w + 0.05f * MathHelper.sin(i * 1.9f + v), size * 1.015f, time, thump, a);
                        surface(s1, w + 0.05f * MathHelper.sin((i + 1) * 1.9f + v), size * 1.015f, time, thump, b);
                        float run = MathHelper.fractionalPart(s0 * 1.2f - time * 0.035f + v * 0.31f);
                        o.beam(new float[]{a.x, a.y, a.z}, new float[]{b.x, b.y, b.z}, 0.05f + 0.03f * thump, run > 0.8f ? PALE : hue, power * (0.5f + 0.5f * run));
                    }
                }
                o.spot(new float[]{0, 0, 0}, 0.55f + 0.35f * thump + 0.5f * deep, hue, 0.3f + 0.35f * thump);
            });
            m.pop();
            super.render(e, yaw, delta, m, buffers, light);
        }

        /** Серце: дві частки вгорі, западина між ними й вістря внизу. s - згори донизу, t - довкола. */
        private static void surface(float s, float t, float size, float time, float thump, Vector3f o) {
            float w = t * MathHelper.TAU, c = MathHelper.cos(w), d = MathHelper.sin(w), r, y;
            if (s < 0.5f) {
                float q = s * 2;
                r = MathHelper.sin(q * MathHelper.HALF_PI);
                y = 0.3f * (1 - q * q) + 0.5f * MathHelper.sin(q * MathHelper.PI) * Math.abs(c) + 0.12f * (1 - q);
            } else {
                float q = s * 2 - 1;
                r = (float) Math.pow(Math.max(0, 1 - q), 0.72);
                y = -1.18f * q;
            }
            float live = 1 + 0.035f * MathHelper.sin(w * 3 + time * 0.14f + s * 6) + 0.05f * thump * MathHelper.sin(s * 9 - time * 0.4f);
            o.set(c * r * live * size, y * size, d * r * 0.72f * live * size);
        }
    }
}
