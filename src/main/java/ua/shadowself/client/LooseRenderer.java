package ua.shadowself.client;

import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.EntityRenderer;
import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import ua.shadowself.LooseShade;

/** Вільна тінь: подоба її моба, перелита в рідину. Виростає з калюжі, дивиться світними очима й стікає назад. */
public class LooseRenderer extends EntityRenderer<LooseShade> {
    public LooseRenderer(EntityRendererFactory.Context ctx) {
        super(ctx);
        shadowRadius = 0;
    }

    @Override
    public Identifier getTexture(LooseShade e) {
        return ShadowEntityRenderer.SILHOUETTE;
    }

    @Override
    public void render(LooseShade e, float yaw, float delta, MatrixStack m, VertexConsumerProvider buffers, int light) {
        LivingEntity g = guise(e);
        float rise = MathHelper.clamp((e.shown + delta) / LooseShade.RISE, 0, 1) * (e.going() ? 1 - MathHelper.clamp((e.fading + delta) / LooseShade.MELT, 0, 1) : 1);
        if (g == null || rise <= 0.02f) return;
        Vector3f at = new Matrix4f(m.peek().getPositionMatrix()).transformPosition(0, 0, 0, new Vector3f());
        Vec3d cam = dispatcher.camera.getPos();
        EntityRenderer<? super LivingEntity> r = dispatcher.getRenderer(g);
        // Чужий мод може малювати свого моба як завгодно, тож матриця в нього своя, а помилка коштує лише подоби
        MatrixStack own = new MatrixStack();
        own.peek().getPositionMatrix().set(m.peek().getPositionMatrix());
        own.peek().getNormalMatrix().set(m.peek().getNormalMatrix());
        try { // люті очі червоні, полохливі - теплі
            Drench.pour(g, buffers, new Vec3d(at.x, at.y, at.z), cam, light, e.age + delta, rise, e.hurtTime > 0 ? 1.7f : 0.85f, 0x3A2C58, e.fierce() ? 0xFF4A5E : 0xD9B8FF, out -> r.render(g, yaw, delta, own, out, light));
        } catch (RuntimeException ex) {
            e.faceless = true;
            org.slf4j.LoggerFactory.getLogger("shadowself").warn("No shape for the shadow of {}", e.kind(), ex);
        }
    }

    /** Тіло-подоба: сам моб у світі не стоїть, а лише позує. */
    private static LivingEntity guise(LooseShade e) {
        if (e.faceless) return null;
        if (e.guise == null) {
            Entity made = e.kind().create(e.getWorld());
            if (!(made instanceof LivingEntity l)) return null;
            if (l instanceof MobEntity k) k.setBaby(e.small());
            l.setId(e.getId());
            e.guise = l;
        }
        LivingEntity g = e.guise;
        net.minecraft.entity.attribute.EntityAttributeInstance big = g.getAttributeInstance(net.minecraft.entity.attribute.EntityAttributes.GENERIC_SCALE);
        if (big != null && big.getBaseValue() != e.getScale()) big.setBaseValue(e.getScale()); // вовк із чужої тіні більший за справжнього
        if (e.posed != e.age) { // раз на тік: усе, з чого рендер бере рух
            e.posed = e.age;
            g.setPos(e.getX(), e.getY(), e.getZ());
            g.prevX = e.prevX;
            g.prevY = e.prevY;
            g.prevZ = e.prevZ;
            g.age = e.age;
            double dx = e.getX() - e.prevX, dz = e.getZ() - e.prevZ;
            g.limbAnimator.updateLimbs(Math.min(1, (float) Math.sqrt(dx * dx + dz * dz) * 4), 0.4f);
            g.setYaw(e.getYaw());
            g.prevYaw = e.prevYaw;
            g.setPitch(e.getPitch());
            g.prevPitch = e.prevPitch;
            g.bodyYaw = e.bodyYaw;
            g.prevBodyYaw = e.prevBodyYaw;
            g.headYaw = e.headYaw;
            g.prevHeadYaw = e.prevHeadYaw;
            g.handSwingProgress = e.handSwingProgress;
            g.lastHandSwingProgress = e.lastHandSwingProgress;
            g.setOnGround(e.isOnGround());
            if (g instanceof MobEntity k) k.setAttacking(e.isAttacking());
        }
        return g;
    }
}
