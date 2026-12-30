package ua.shadowself.client;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.EntityRenderer;
import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Items;
import net.minecraft.util.Arm;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;
import ua.shadowself.InkBobber;

import java.util.HashMap;
import java.util.Map;

/** Калюжа під ногами рибалки: жива поверхня, силует унизу, поплавець і волосінь до вудки. */
public class BobberRenderer extends EntityRenderer<InkBobber> {
    private static final Identifier HOOK = Identifier.ofVanilla("textures/entity/fishing_hook.png");
    private static final float WIDE = 1.05f;
    private static final Map<Integer, State> ALL = new HashMap<>();

    private static final class State {
        final Pool pool = new Pool();
        int age = -1, phase, since;
        float swim, lastSwim, near, lastNear;
    }

    public BobberRenderer(EntityRendererFactory.Context ctx) {
        super(ctx);
        shadowRadius = 0;
    }

    static void clear() {
        ALL.clear();
    }

    private static State tick(InkBobber e) {
        State s = ALL.computeIfAbsent(e.getId(), k -> new State());
        if (s.age < 0) s.age = e.age - 1;
        if (e.age - s.age > 6) s.age = e.age - 1;
        while (s.age < e.age) {
            s.age++;
            if (s.phase != e.phase()) {
                s.phase = e.phase();
                s.since = 0;
                if (s.phase == InkBobber.BITE) s.pool.touch(e.bx / WIDE, e.bz / WIDE, -0.11f, 0.22f);
            } else s.since++;
            s.lastSwim = s.swim;
            s.lastNear = s.near;
            s.swim += s.phase == InkBobber.FIGHT ? 0.42f : 0.045f;
            float want = s.phase == InkBobber.WAIT ? 0.55f : s.phase == InkBobber.NIBBLE ? 0.24f : 0.06f;
            s.near += (want - s.near) * 0.08f;
            if (s.age % 5 == 0) s.pool.touch(e.bx / WIDE, e.bz / WIDE, -0.012f, 0.12f);
            if (s.phase == InkBobber.FIGHT && s.age % 3 == 0) s.pool.touch(e.bx / WIDE, e.bz / WIDE, -0.05f, 0.18f);
            if (s.phase == InkBobber.NIBBLE && s.age % 13 == 0) s.pool.touch(e.bx / WIDE, e.bz / WIDE, -0.05f, 0.13f);
            s.pool.tick(s.age, 0, 0.004f, 1);
        }
        if (ALL.size() > 12) ALL.keySet().removeIf(k -> k != e.getId());
        return s;
    }

    @Override
    public void render(InkBobber e, float yaw, float delta, MatrixStack m, VertexConsumerProvider buffers, int light) {
        State s = tick(e);
        float time = e.age + delta, open = MathHelper.lerp(delta, e.lastOpen, e.open);
        if (open <= 0.01f) return;
        open = open * open * (3 - 2 * open);
        float wide = WIDE * open, x = MathHelper.lerp(delta, e.lastBx, e.bx), z = MathHelper.lerp(delta, e.lastBz, e.bz), dip = MathHelper.lerp(delta, e.lastDip, e.dip);
        m.push();
        m.scale(wide, 0.45f, wide);
        Liquid.draw(m, buffers, light, time, 0.3f, Liquid.VIOLET, 1, q -> q.pool(s.pool, 0, time, delta, 0.96f));
        m.pop();
        // Рибина ходить колами й підпливає ближче
        if (e.shape() > 0 && s.phase != InkBobber.GONE) {
            float a = MathHelper.lerp(delta, s.lastSwim, s.swim), r = MathHelper.lerp(delta, s.lastNear, s.near), size = e.shape() == 4 ? 0.34f : 0.24f + 0.13f * e.shape(), fx = x + r * MathHelper.sin(a), fz = z + r * MathHelper.cos(a);
            float room = WIDE - 0.85f * size, far = MathHelper.sqrt(fx * fx + fz * fz); // хвіст не вилазить на траву
            if (far > room) {
                fx *= room / far;
                fz *= room / far;
            }
            BOXES.clear();
            float half = s.phase == InkBobber.FIGHT ? 1 : 0, spent = s.phase == InkBobber.TIRED ? 1 : 0, bite = s.phase == InkBobber.BITE ? Math.max(0, 1 - (s.since + delta) / 24) : 0;
            // Спина й плавець ріжуть поверхню; клює - висувається з води, смикає - б'ється, втомилася - лягає на бік
            float high = 0.045f + 0.02f * MathHelper.sin(time * 0.13f) + 0.13f * bite + half * 0.1f * Math.abs(MathHelper.sin(time * 0.42f));
            new Fish(BOXES).draw(e.shape(), size, time, half, spent, bite);
            m.push();
            m.translate(fx, high, fz);
            m.multiply(RotationAxis.POSITIVE_Y.rotation(a + (e.shape() == 4 ? 0 : MathHelper.HALF_PI)));
            m.scale(open, open, open);
            Coat.of("pool_fish", Hide.CRANE, Crane.Skin::new, 0).boxes(BOXES, m, buffers, light, OverlayTexture.DEFAULT_UV, 0.9f);
            m.pop();
        }
        if (s.phase == InkBobber.TIRED || s.phase == InkBobber.BITE) { // кільце стискається: тисни, доки не зімкнулося
            float left = 1 - (s.since + delta) / (s.phase == InkBobber.TIRED ? 15 : 24), big = 0.16f + 0.5f * MathHelper.clamp(left, 0, 1);
            m.push();
            m.translate(x, 0.105f, z);
            flat(m, buffers, "ring", big, big, 0xFFFFD98A, 0);
            m.pop();
        }
        // Поплавець
        float y = 0.1f - dip + 0.012f * MathHelper.sin(time * 0.12f);
        m.push();
        m.translate(x, y + 0.06f, z);
        m.push();
        float body = s.phase == InkBobber.GONE ? 0.42f * Math.min(1, open * 1.6f) : 0.42f; // тоне разом із калюжею
        m.scale(body, body, body);
        m.multiply(dispatcher.getRotation());
        VertexConsumer v = buffers.getBuffer(RenderLayer.getEntityCutout(HOOK));
        MatrixStack.Entry p = m.peek();
        for (int k = 0; k < 4; k++) {
            float u = k == 1 || k == 2 ? 1 : 0, w = k >= 2 ? 1 : 0;
            v.vertex(p, u - 0.5f, w - 0.5f, 0).color(0xFFD9C2FF).texture(u, 1 - w).overlay(OverlayTexture.DEFAULT_UV).light(light).normal(p, 0, 1, 0);
        }
        m.pop();
        if (e.owner() != null && s.phase != InkBobber.GONE) line(e, e.owner(), x, y + 0.12f, z, delta, m, buffers);
        m.pop();
    }

    private static final Brush.Cast BOXES = new Brush.Cast();

    /** Рибина в калюжі: бліда, з довгими плавцями; або те, що зачепилося замість неї. */
    private static final class Fish extends Brush {
        Fish(Cast cast) {
            super(Hide.FUR[Hide.CRANE], Hide.LIGHT[Hide.CRANE], Hide.STEEL[Hide.CRANE], Crane.Skin.SLAB);
            c = cast;
        }

        /** size - пів довжини в блоках; fight - б'ється, spent - видихалася, bite - висунулась і роззявила рота. */
        void draw(int shape, float size, float time, float fight, float spent, float bite) {
            float k = size / (shape == 4 ? 0.36f : 0.64f);
            if (shape == 4) { // щось квадратне: ріг скриньки
                float[] m = mul(place(0, 0.02f, 0, 0.22f + 0.1f * sin(time * 0.09f), 0.3f + 0.08f * sin(time * 0.07f), 0), grow(k));
                plain(m, -5, -5, -4, 5, 1, 4, 1);
                plain(m, -5.2f, 1, -4.2f, 5.2f, 3.4f, 4.2f, 2);
                plain(m, -5.3f, 0.6f, -4.3f, 5.3f, 1.2f, 4.3f, Hide.PLATE + 2);
                plain(m, -1, -0.6f, 3.9f, 1, 2, 4.9f, Hide.GLOW + 2);
                return;
            }
            float beat = time * (0.24f + 0.75f * fight - 0.12f * spent), wag = 0.2f + 0.35f * fight, roll = 1.15f * spent + 0.5f * fight * sin(time * 0.6f);
            float[] m = mul(place(0, 0, 0, -0.55f * bite - 0.12f * fight * sin(time * 0.5f), roll, 0.12f * sin(beat)), grow(k));
            // Голова: чоло, писок, щелепа, вуса
            float[] head = mul(m, place(0, 0, 3.6f * P, 0, 0, -0.5f * wag * sin(beat)));
            plain(head, -2.2f, -1.9f, 0, 2.2f, 2.3f, 3.6f, 4);
            plain(head, -1.6f, -0.6f, 3.6f, 1.6f, 1.5f, 5.6f, 5);
            plain(mul(head, place(0, -0.6f * P, 3 * P, 0.15f + 0.7f * bite, 0, 0)), -1.4f, -1, 0, 1.4f, 0, 2.4f, 3);
            for (int i = -1; i <= 1; i += 2) {
                plain(head, i * 2.25f - 0.3f, 0.5f, 1.7f, i * 2.25f + 0.3f, 1.6f, 2.8f, spent > 0 ? Hide.PLATE : Hide.GLOW + 2);
                plain(mul(head, place(i * 1.5f * P, 0.1f * P, 5 * P, 0.2f, 0, i * (0.7f + 0.2f * sin(time * 0.2f + i)))), -0.2f, -0.2f, 0, 0.2f, 0.2f, 3.2f, Hide.GLOW + 1);
            }
            // Тулуб і хвіст: кожна ланка відстає від попередньої
            plain(m, -2.6f, -2.3f, -2.2f, 2.6f, 2.8f, 3.8f, 3);
            plain(m, -1.4f, 2.7f, -2, 1.4f, 3.1f, 3.2f, Hide.GLOW);
            float[] rear = mul(m, place(0, 0, -2 * P, 0, 0, wag * sin(beat - 0.9f)));
            plain(rear, -2, -1.8f, -4.2f, 2, 2.2f, 0.2f, 3);
            plain(rear, -1, 2.1f, -4, 1, 2.5f, 0, Hide.GLOW);
            float[] stem = mul(rear, place(0, 0, -4 * P, 0, 0, wag * 1.3f * sin(beat - 1.8f)));
            plain(stem, -1.1f, -1.1f, -3, 1.1f, 1.4f, 0.2f, 2);
            for (int i = -1; i <= 1; i += 2) { // хвіст-вуаль, розкладений навсібіч, щоб було видно згори
                float[] fan = mul(stem, place(0, 0.2f * P, -2.8f * P, 0.1f * i, i * 0.35f, i * -0.42f + wag * 1.5f * sin(beat - 2.7f)));
                plain(fan, i < 0 ? -2.4f : 0, -0.25f, -4.6f, i < 0 ? 0 : 2.4f, 0.25f, 0.2f, 4);
                plain(fan, i < 0 ? -2.8f : 0.8f, -0.2f, -6.4f, i < 0 ? -0.8f : 2.8f, 0.2f, -4.4f, Hide.GLOW + 1);
            }
            // Спинний плавець ріже поверхню, бічні веслують
            float[] sail = mul(m, place(0, 2.8f * P, 1.6f * P, 0, 0.12f * sin(beat - 0.5f), 0));
            plain(sail, -0.35f, 0, -4.4f, 0.35f, 1.6f, 0.6f, 4);
            plain(sail, -0.3f, 1.6f, -4.8f, 0.3f, 2.6f, -1.2f, Hide.GLOW + 1);
            for (int i = -1; i <= 1; i += 2) {
                float[] fin = mul(m, place(i * 2.4f * P, 0.2f * P, 2.2f * P, 0, i * (0.12f + 0.3f * sin(beat * 0.6f + i)), i * 0.5f));
                plain(fin, i < 0 ? -4 : 0, -0.25f, -2.6f, i < 0 ? 0 : 4, 0.25f, 0.4f, 4);
                plain(fin, i < 0 ? -5.4f : 3.4f, -0.2f, -3.8f, i < 0 ? -3.4f : 5.4f, 0.2f, -1.2f, Hide.GLOW + 1);
            }
        }

        private static float[] grow(float k) {
            return new float[]{k, 0, 0, 0, 0, k, 0, 0, 0, 0, k, 0};
        }
    }

    /** Плаский клаптик, повернутий догори. */
    static void flat(MatrixStack m, VertexConsumerProvider buffers, String what, float w, float h, int color, float up) {
        VertexConsumer v = buffers.getBuffer(Layers.decal(what));
        Matrix4f p = m.peek().getPositionMatrix();
        v.vertex(p, -w, up, -h).texture(0, 0).color(color);
        v.vertex(p, -w, 0, h).texture(0, 1).color(color);
        v.vertex(p, w, 0, h).texture(1, 1).color(color);
        v.vertex(p, w, up, -h).texture(1, 0).color(color);
    }

    private void line(InkBobber e, PlayerEntity p, float x, float y, float z, float delta, MatrixStack m, VertexConsumerProvider buffers) {
        int side = (p.getMainArm() == Arm.RIGHT ? 1 : -1) * (p.getMainHandStack().isOf(Items.FISHING_ROD) ? 1 : -1);
        MinecraftClient mc = MinecraftClient.getInstance();
        Vec3d hand;
        if (p == mc.player && mc.options.getPerspective().isFirstPerson()) {
            Vec3d eye = p.getCameraPosVec(delta), look = p.getRotationVec(delta), right = Vec3d.fromPolar(0, p.getYaw(delta) + 90), up = Vec3d.fromPolar(p.getPitch(delta) - 90, p.getYaw(delta));
            hand = eye.add(look.multiply(0.9)).add(right.multiply(0.44 * side)).add(up.multiply(0.06));
        } else {
            float body = MathHelper.lerpAngleDegrees(delta, p.prevBodyYaw, p.bodyYaw);
            Vec3d way = Vec3d.fromPolar(0, body), right = Vec3d.fromPolar(0, body + 90);
            hand = p.getLerpedPos(delta).add(way.multiply(0.85)).add(right.multiply(0.36 * side)).add(0, p.getStandingEyeHeight() - 0.42, 0);
        }
        Vec3d at = e.getLerpedPos(delta).add(x, y, z), to = hand.subtract(at);
        VertexConsumer v = buffers.getBuffer(RenderLayer.getLineStrip());
        MatrixStack.Entry q = m.peek();
        boolean tight = e.phase() == InkBobber.FIGHT || e.phase() == InkBobber.BITE;
        for (int i = 0; i <= 16; i++) {
            float t = i / 16f, sag = tight ? 0 : -0.35f * t * (1 - t);
            float dx = (float) to.x / 16, dy = (float) to.y / 16, dz = (float) to.z / 16, len = MathHelper.sqrt(dx * dx + dy * dy + dz * dz);
            v.vertex(q, (float) to.x * t, 0.06f + (float) to.y * t + sag, (float) to.z * t).color(tight ? 0xFFCBA8FF : 0xFF1A0E2C).normal(q, dx / len, dy / len, dz / len);
        }
    }

    @Override
    public Identifier getTexture(InkBobber e) {
        return HOOK;
    }
}
