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
        // Силует ходить колами й підпливає ближче
        if (e.shape() > 0 && s.phase != InkBobber.GONE) {
            float a = MathHelper.lerp(delta, s.lastSwim, s.swim), r = MathHelper.lerp(delta, s.lastNear, s.near), size = e.shape() == 4 ? 0.34f : 0.24f + 0.13f * e.shape(), fx = x + r * MathHelper.sin(a), fz = z + r * MathHelper.cos(a);
            float room = WIDE - 0.85f * size, far = MathHelper.sqrt(fx * fx + fz * fz); // хвіст не вилазить на траву
            if (far > room) {
                fx *= room / far;
                fz *= room / far;
            }
            float turn = s.phase == InkBobber.BITE || s.phase == InkBobber.TIRED ? 0.1f : 0;
            m.push();
            m.translate(fx, 0.085f, fz);
            m.multiply(RotationAxis.POSITIVE_Y.rotation(a + (e.shape() == 4 ? 0 : MathHelper.HALF_PI) + 0.22f * MathHelper.sin(time * 0.5f)));
            flat(m, buffers, e.shape() == 4 ? "box" : "fish", size, size, (int) (225 * open) << 24 | 0xEBDFFF, turn);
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
