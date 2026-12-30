package ua.shadowself.client;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.client.render.entity.LivingEntityRenderer;
import net.minecraft.client.render.model.json.ModelTransformationMode;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import ua.shadowself.ShadeHound;

import static ua.shadowself.ShadeHound.*;

/** Приручена гонча: та сама звірина на тому самому каркасі, але молода, з шарфом і з палицею в зубах. */
final class PalRenderer extends PreyRenderer.Of<ShadeHound> {
    private static final Brush.Cast BOXES = new Brush.Cast();
    private static final Brush.Drops DROPS = new Brush.Drops();

    PalRenderer(EntityRendererFactory.Context ctx) {
        super(ctx, 0.42f);
    }

    /** Своя: її видно й у найтемнішому закутку. */
    @Override
    protected int getBlockLight(ShadeHound e, net.minecraft.util.math.BlockPos pos) {
        return Math.max(super.getBlockLight(e, pos), e.tame() ? 11 : 7);
    }

    @Override
    protected boolean hasLabel(ShadeHound e) {
        return false; // імʼя вже на підказці поруч
    }

    @Override
    public void render(ShadeHound e, float yaw, float delta, MatrixStack m, VertexConsumerProvider buffers, int light) {
        float time = e.age + delta, body = MathHelper.lerpAngleDegrees(delta, e.prevBodyYaw, e.bodyYaw), head = MathHelper.lerpAngleDegrees(delta, e.prevHeadYaw, e.headYaw), speed = Math.min(1, e.limbAnimator.getSpeed(delta));
        boolean tame = e.tame();
        int kind = tame ? Hide.PAL : Hide.HOUND, care = Math.max(0, e.care());
        Hound h = new Hound(time, kind);
        h.seed = e.getId() % 100;
        h.young = ShadeHound.young(care);
        h.old = MathHelper.clamp((care - 80) / 120f, 0, 1);
        h.run = e.mood(RUN, delta);
        // Короткі лапи дріботять частіше
        h.step = e.limbAnimator.getPos(delta) * 0.6662f * (1 + 0.3f * h.run + 0.5f * h.young);
        h.stride = Math.min(1, speed * 1.6f);
        h.low = e.mood(LOW, delta);
        h.howl = e.mood(HOWLS, delta);
        h.snarl = e.mood(SNARLS, delta);
        h.sniff = e.mood(SNIFFS, delta);
        h.air = e.mood(AIR, delta);
        h.tug = 0.7f * e.mood(SHAKES, delta);
        h.bank = e.mood(BANK, delta) + 0.28f * e.mood(SPINS, delta);
        h.coil = e.mood(COILS, delta);
        h.cower = e.mood(COWER, delta);
        h.sit = e.mood(SITS, delta);
        h.lie = e.mood(LIES, delta);
        h.roll = e.mood(ROLLS, delta);
        h.bow = e.mood(BOWS, delta);
        h.wag = e.mood(WAG, delta);
        h.dig = e.mood(DIGS, delta);
        h.eat = e.mood(EATS, delta);
        h.nap = e.mood(NAPS, delta);
        float look = 1 - Math.max(Math.max(h.roll, h.nap), h.howl);
        h.yaw = -MathHelper.clamp(MathHelper.wrapDegrees(head - body), -70, 70) * MathHelper.RADIANS_PER_DEGREE * look;
        if (h.bank > 0.2f && e.state() == SPIN) h.yaw = 1.1f;
        h.pitch = MathHelper.clamp(MathHelper.lerp(delta, e.prevPitch, e.getPitch()), -40, 35) * MathHelper.RADIANS_PER_DEGREE * look;
        float[] jig = Disco.hound(e, delta); // {наскільки танцює, доля}
        if (jig[0] > 0.01f) {
            float w = jig[0], b = jig[1], hop = Math.abs(MathHelper.sin(b * MathHelper.PI));
            h.wag = Math.max(h.wag, w);
            h.sit *= 1 - w;
            h.lie *= 1 - w;
            h.nap *= 1 - w;
            h.bow = Math.max(h.bow, w * (b % 8 < 2 ? hop : 0));
            h.howl = Math.max(h.howl, w * (b % 16 > 14 ? 1 : 0));
            h.bank += 0.22f * w * MathHelper.sin(b * MathHelper.PI);
            h.step += w * b * MathHelper.PI;
            h.stride = Math.max(h.stride, 0.35f * w);
            body += w * (b % 8 >= 4 && b % 8 < 6 ? 360 * Moves.ease((b % 8 - 4) / 2) : 18 * MathHelper.sin(b * MathHelper.HALF_PI));
        }
        BOXES.clear();
        DROPS.clear();
        h.draw(BOXES, DROPS);
        float k = e.getScale(), gone = e.deathTime > 0 ? Math.min(1, (e.deathTime + delta) / 19) : 0;
        m.push();
        m.translate(0, 0.16f * jig[0] * Math.abs(MathHelper.sin(jig[1] * MathHelper.PI)), 0);
        m.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(-body));
        m.scale(k * (1 + 0.7f * gone), k * (1 - gone * gone), k * (1 + 0.7f * gone));
        Coat coat = tame ? Coat.of("shade_hound", kind, () -> new Hound.Skin(Hide.PAL), e.getWorld().getTime() / 2 * 2) : Coat.of("abyss_hound", kind, Hound.Skin::new, e.getWorld().getTime() / 2 * 2);
        coat.boxes(BOXES, m, buffers, light, LivingEntityRenderer.getOverlay(e, 0), tame ? 0.8f : 0.55f);
        coat.drops(DROPS, m, buffers, light);
        if (e.scarf() >= 0) scarf(new Props(m, buffers, light), h, e.scarf(), time);
        if (!e.mouth().isEmpty()) {
            m.push();
            multiply(m, h.headAt);
            float big = 1 + 0.36f * h.young, stick = (4.6f - 1.4f * h.young) * big;
            m.translate(0, -1.6f * big / 16, stick / 16);
            boolean wood = e.mouth().isOf(net.minecraft.item.Items.STICK) || e.mouth().isOf(net.minecraft.item.Items.BONE);
            if (wood) { // навскіс намальована палиця лягає рівно впоперек
                m.multiply(RotationAxis.POSITIVE_X.rotationDegrees(90));
                m.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(45));
                m.scale(0.62f, 0.62f, 0.62f);
            } else {
                m.translate(0, -0.02f, 0.04f);
                m.multiply(RotationAxis.POSITIVE_X.rotationDegrees(70));
                m.scale(0.42f, 0.42f, 0.42f);
            }
            MinecraftClient.getInstance().getItemRenderer().renderItem(e.mouth(), ModelTransformationMode.NONE, light, OverlayTexture.DEFAULT_UV, m, buffers, e.getWorld(), e.getId());
            m.pop();
        }
        m.pop();
        super.render(e, yaw, delta, m, buffers, light);
    }

    /** Матриці тіла рядками, а гра тримає стовпцями. */
    private static void multiply(MatrixStack m, float[] a) {
        Matrix4f j = new Matrix4f(a[0], a[4], a[8], 0, a[1], a[5], a[9], 0, a[2], a[6], a[10], 0, a[3], a[7], a[11], 1);
        m.multiplyPositionMatrix(j);
        m.peek().getNormalMatrix().mul(new Matrix3f(j));
    }

    /** Шарф: виток довкола шиї, вузол збоку й два хвости, що маються на бігу. */
    private static void scarf(Props p, Hound h, int color, float time) {
        float slim = 1 - 0.1f * h.young, w = 3.95f * slim, up = 3.4f * slim, down = -3.9f * slim;
        int dark = Props.mix(color, 0x1A1030, 0.42f), pale = Props.mix(color, 0xFFFFFF, 0.14f);
        p.of(Props.LINEN);
        ring(p, h.neckAt, w, up, down, -1.35f, 0.15f, color);
        ring(p, h.neckAt, w - 0.35f, up - 0.35f, down + 0.35f, 0.15f, 1.25f, pale);
        block(p, h.neckAt, w - 1.6f, down - 0.4f, -1.2f, w + 0.55f, down + 1.9f, 1.3f, dark); // вузол
        float blow = Math.min(1.35f, 0.2f + 0.85f * h.run + 0.35f * h.stride) - 0.6f * h.roll;
        for (int i = 0; i < 2; i++) {
            float x = w - 0.9f + 0.3f * i, y = down + 0.2f, z = 0.3f - 0.8f * i, long_ = i == 0 ? 1.9f : 1.5f;
            for (int s = 0; s < 3; s++) {
                float swing = blow * (0.55f + 0.25f * s) + 0.13f * (float) Math.sin(time * 0.22f - s * 0.9f + i), y1 = y - long_ * (float) Math.cos(swing), z1 = z - long_ * (float) Math.sin(swing), wide = 1.1f;
                quad(p, h.neckAt, x - 0.2f, y, z, x + wide, y, z, x + wide, y1, z1, x - 0.2f, y1, z1, s == 2 ? dark : i == 0 ? color : pale);
                y = y1;
                z = z1;
            }
        }
    }

    private static void ring(Props p, float[] at, float w, float up, float down, float z0, float z1, int c) {
        block(p, at, -w, down, z0, w, down + 0.7f, z1, c);
        block(p, at, -w, up - 0.7f, z0, w, up, z1, c);
        block(p, at, -w, down, z0, -w + 0.7f, up, z1, c);
        block(p, at, w - 0.7f, down, z0, w, up, z1, c);
    }

    private static void block(Props p, float[] at, float x0, float y0, float z0, float x1, float y1, float z1, int c) {
        quad(p, at, x0, y1, z0, x1, y1, z0, x1, y0, z0, x0, y0, z0, c);
        quad(p, at, x1, y1, z1, x0, y1, z1, x0, y0, z1, x1, y0, z1, c);
        quad(p, at, x0, y1, z1, x0, y1, z0, x0, y0, z0, x0, y0, z1, c);
        quad(p, at, x1, y1, z0, x1, y1, z1, x1, y0, z1, x1, y0, z0, c);
        quad(p, at, x0, y1, z1, x1, y1, z1, x1, y1, z0, x0, y1, z0, c);
        quad(p, at, x0, y0, z0, x1, y0, z0, x1, y0, z1, x0, y0, z1, c);
    }

    private static void quad(Props p, float[] at, float ax, float ay, float az, float bx, float by, float bz, float cx, float cy, float cz, float dx, float dy, float dz, int color) {
        float u = Math.abs(bx - ax) + Math.abs(bz - az), v = Math.abs(cy - by) + Math.abs(cz - bz);
        p.quad(Brush.at(at, ax / 16, ay / 16, az / 16), Brush.at(at, bx / 16, by / 16, bz / 16), Brush.at(at, cx / 16, cy / 16, cz / 16), Brush.at(at, dx / 16, dy / 16, dz / 16), 0, 0, u / 16, v / 16, color);
    }
}
