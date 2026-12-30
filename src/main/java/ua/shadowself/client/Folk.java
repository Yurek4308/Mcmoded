package ua.shadowself.client;

import net.minecraft.client.model.ModelData;
import net.minecraft.client.model.ModelPart;
import net.minecraft.client.model.ModelPartBuilder;
import net.minecraft.client.model.ModelPartData;
import net.minecraft.client.model.ModelTransform;
import net.minecraft.client.model.TexturedModelData;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import ua.shadowself.OddShadow;

/** Ті, що встали із землі: чоловік у циліндрі й довгому плащі та дівчинка з хвостиками. Обʼємні, вилиті з рідини. */
final class Folk {
    private static Folk man, child;
    private static LivingEntity soul;

    private final ModelPart root, head, body, skirt, right, left, rightLeg, leftLeg, a, b;
    private final boolean small;

    private Folk(boolean small) {
        this.small = small;
        ModelData d = new ModelData();
        ModelPartData r = d.getRoot();
        if (small) {
            ModelPartData h = r.addChild("head", ModelPartBuilder.create().uv(0, 0).cuboid(-3.5f, -7, -3.5f, 7, 7, 7), ModelTransform.pivot(0, 11, 0));
            h.addChild("a", ModelPartBuilder.create().uv(0, 0).cuboid(-2, 0, -1, 2, 6, 2), ModelTransform.pivot(-3.2f, -6, 0.6f));
            h.addChild("b", ModelPartBuilder.create().uv(0, 0).cuboid(0, 0, -1, 2, 6, 2), ModelTransform.pivot(3.2f, -6, 0.6f));
            ModelPartData t = r.addChild("body", ModelPartBuilder.create().uv(0, 0).cuboid(-2, 0, -1.25f, 4, 4, 2.5f), ModelTransform.pivot(0, 11, 0));
            t.addChild("skirt", ModelPartBuilder.create().uv(0, 0).cuboid(-2.6f, 0, -1.9f, 5.2f, 2, 3.8f).cuboid(-3.4f, 2, -2.7f, 6.8f, 3, 5.4f), ModelTransform.pivot(0, 3.4f, 0));
            r.addChild("right", ModelPartBuilder.create().uv(0, 0).cuboid(-1, -0.5f, -1, 2, 6.5f, 2), ModelTransform.pivot(-2.9f, 11.8f, 0));
            r.addChild("left", ModelPartBuilder.create().uv(0, 0).cuboid(-1, -0.5f, -1, 2, 6.5f, 2), ModelTransform.pivot(2.9f, 11.8f, 0));
            r.addChild("right_leg", ModelPartBuilder.create().uv(0, 0).cuboid(-1, 0, -1, 2, 7, 2), ModelTransform.pivot(-1.2f, 17, 0));
            r.addChild("left_leg", ModelPartBuilder.create().uv(0, 0).cuboid(-1, 0, -1, 2, 7, 2), ModelTransform.pivot(1.2f, 17, 0));
        } else {
            ModelPartData h = r.addChild("head", ModelPartBuilder.create().uv(0, 0).cuboid(-3.6f, -7.4f, -3.6f, 7.2f, 7.4f, 7.2f), ModelTransform.NONE);
            h.addChild("a", ModelPartBuilder.create().uv(0, 0).cuboid(-5.6f, -1, -5.6f, 11.2f, 1.1f, 11.2f).cuboid(-3.2f, -7.2f, -3.2f, 6.4f, 6.4f, 6.4f).cuboid(-3.6f, -7.8f, -3.6f, 7.2f, 0.9f, 7.2f), ModelTransform.of(0, -6.7f, 0, -0.1f, 0, 0.05f)); // циліндр
            h.addChild("b", ModelPartBuilder.create().uv(0, 0).cuboid(-4.7f, -1.2f, -3.2f, 9.4f, 2.6f, 6.4f), ModelTransform.pivot(0, 1, 0)); // комір
            ModelPartData t = r.addChild("body", ModelPartBuilder.create().uv(0, 0).cuboid(-4.2f, 0, -2.2f, 8.4f, 12, 4.4f), ModelTransform.NONE);
            t.addChild("skirt", ModelPartBuilder.create().uv(0, 0).cuboid(-4.5f, 0, -2.6f, 9, 4, 5.2f).cuboid(-5.3f, 4, -3.4f, 10.6f, 4.4f, 6.8f), ModelTransform.pivot(0, 9.5f, 0));
            ModelPartData hand = r.addChild("right", ModelPartBuilder.create().uv(0, 0).cuboid(-3, -2, -2, 4, 12, 4), ModelTransform.pivot(-5, 2, 0));
            hand.addChild("cane", ModelPartBuilder.create().uv(0, 0).cuboid(-0.5f, -1.5f, -0.5f, 1, 14.5f, 1).cuboid(-0.8f, -2.2f, -1.6f, 1.6f, 1.2f, 3.2f), ModelTransform.pivot(-1, 9.6f, -1.6f)); // ціпок
            r.addChild("left", ModelPartBuilder.create().uv(0, 0).cuboid(-1, -2, -2, 4, 12, 4), ModelTransform.pivot(5, 2, 0));
            r.addChild("right_leg", ModelPartBuilder.create().uv(0, 0).cuboid(-2, 0, -2, 4, 12, 4), ModelTransform.pivot(-1.9f, 12, 0));
            r.addChild("left_leg", ModelPartBuilder.create().uv(0, 0).cuboid(-2, 0, -2, 4, 12, 4), ModelTransform.pivot(1.9f, 12, 0));
        }
        root = TexturedModelData.of(d, 64, 64).createModel();
        head = root.getChild("head");
        a = head.getChild("a");
        b = head.getChild("b");
        body = root.getChild("body");
        skirt = body.getChild("skirt");
        right = root.getChild("right");
        left = root.getChild("left");
        rightLeg = root.getChild("right_leg");
        leftLeg = root.getChild("left_leg");
    }

    /** step - фаза ходи, pace - наскільки розігнався (0..1). */
    private void pose(float time, float step, float pace) {
        for (ModelPart p : new ModelPart[]{head, a, b, body, skirt, right, left, rightLeg, leftLeg}) p.resetTransform();
        float s = MathHelper.sin(step), c = MathHelper.cos(step), breath = MathHelper.sin(time * 0.07f), still = 1 - pace;
        rightLeg.pitch = 1.05f * s * pace;
        leftLeg.pitch = -1.05f * s * pace;
        skirt.pitch = 0.12f * pace + 0.05f * breath;
        skirt.roll = 0.05f * s * pace;
        root.pivotY = -1.1f * Math.abs(c) * pace;
        if (small) {
            float hop = Math.abs(s) * pace; // біжить підстрибом, руки вгору
            root.pivotY = -3.2f * hop;
            head.pitch = -0.12f - 0.1f * hop;
            head.roll = 0.16f * MathHelper.sin(step * 0.5f) * pace + 0.12f * still * MathHelper.sin(time * 0.09f);
            a.roll = 0.75f + 0.55f * hop + 0.1f * breath;
            b.roll = -0.75f - 0.55f * hop - 0.1f * breath;
            a.pitch = b.pitch = 0.5f * pace;
            right.roll = 1.9f * pace + (0.25f + 0.1f * breath) * still + 0.35f * s * pace;
            left.roll = -1.9f * pace - (0.25f + 0.1f * breath) * still + 0.35f * s * pace;
            float wave = Math.max(0, MathHelper.sin(time * 0.045f)) * still; // махає: ану дожени
            right.roll += wave * (2.2f + 0.35f * MathHelper.sin(time * 0.5f));
            skirt.pitch += 0.15f * hop;
        } else {
            head.pitch = 0.06f + 0.03f * breath;
            head.yaw = 0.5f * still * MathHelper.sin(time * 0.05f);
            body.pitch = 0.07f * pace;
            right.pitch = -0.62f * s * pace - 0.2f;
            left.pitch = 0.95f * s * pace;
            right.roll = 0.16f + 0.02f * breath;
            left.roll = -0.18f - 0.02f * breath;
            float call = still * MathHelper.clamp(2 * MathHelper.sin(time * 0.055f), 0, 1); // стоїть і кличе рукою
            left.pitch -= call * 1.5f;
            left.roll -= call * (0.5f + 0.3f * MathHelper.sin(time * 0.35f));
            root.getChild("right").getChild("cane").pitch = -right.pitch;
        }
    }

    static void draw(OddShadow e, float delta, float up, MatrixStack m, VertexConsumerProvider buffers, int light, Vec3d cam) {
        boolean small = e.kind() == OddShadow.Kind.CHILD;
        if (small && child == null) child = new Folk(true);
        if (!small && man == null) man = new Folk(false);
        if (soul == null || soul.getWorld() != e.getWorld()) soul = EntityType.ARMOR_STAND.create(e.getWorld());
        if (soul == null) return;
        soul.setId(e.getId());
        Folk f = small ? child : man;
        float time = e.age + delta, size = small ? 1.02f : 1.03f;
        f.pose(time, MathHelper.lerp(delta, e.lastStep, e.step), MathHelper.lerp(delta, e.lastPace, e.pace));
        Vector3f at = new Matrix4f(m.peek().getPositionMatrix()).transformPosition(0, 0, 0, new Vector3f());
        m.push();
        m.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(180 - MathHelper.lerpAngleDegrees(delta, e.prevYaw, e.getYaw())));
        m.scale(-size, -size, size);
        m.translate(0, -1.501f, 0);
        Drench.pour(soul, buffers, new Vec3d(at.x, at.y, at.z), cam, light, time, up, 0.8f, 0x4A3A66, small ? 0xFFD98A : 0xD9B8FF, o -> {
            VertexConsumer v = o.getBuffer(RenderLayer.getEntityTranslucent(ShadowEntityRenderer.SILHOUETTE));
            f.root.render(m, v, light, OverlayTexture.DEFAULT_UV, -1);
            m.push();
            f.root.rotate(m);
            Drench.eyes(m, f.head);
            m.pop();
        });
        m.pop();
    }
}
