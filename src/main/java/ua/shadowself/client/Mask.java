package ua.shadowself.client;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.attribute.EntityAttributeInstance;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.mob.WaterCreatureEntity;
import net.minecraft.entity.passive.BatEntity;
import net.minecraft.entity.passive.ChickenEntity;
import net.minecraft.entity.passive.ParrotEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;
import net.minecraft.util.math.Vec3d;
import ua.shadowself.Morph;
import ua.shadowself.Net;
import ua.shadowself.ShadowData;
import ua.shadowself.ShadowEntity;

import java.util.HashMap;
import java.util.Map;

/** Чужа шкура на екрані: гравець малюється мобом, вилитим із рідкої тіні. Стара подоба стікає в калюжу, нова з неї виростає. */
public final class Mask {
    private static final int MELT = 5, RISE = 9;

    private static final class Skin {
        LivingEntity now, was;
        int since, posed = -1;
        float size = 1, lastSize = 1;
    }

    private static final Map<Integer, Skin> ALL = new HashMap<>();
    /** Тіні зграї в подобі господаря. */
    private static final Map<Integer, LivingEntity> PACK = new HashMap<>();

    private Mask() {
    }

    static void clear() {
        ALL.clear();
        PACK.clear();
        Net.SHAPES.clear();
        Pelt.forget();
    }

    static void receive(Net.Shape m) {
        MinecraftClient mc = MinecraftClient.getInstance();
        Net.Shape old = Net.SHAPES.get(m.entity());
        if (old != null && old.type().equals(m.type()) || old == null && m.type().isEmpty()) return;
        if (m.type().isEmpty()) Net.SHAPES.remove(m.entity());
        else Net.SHAPES.put(m.entity(), m);
        if (mc.world == null) return;
        Skin s = ALL.computeIfAbsent(m.entity(), k -> new Skin());
        s.was = s.now;
        s.now = make(m.shape());
        s.since = 0;
        s.posed = -1;
        PACK.clear();
        Entity e = mc.world.getEntityById(m.entity());
        if (e != null) e.calculateDimensions();
    }

    static LivingEntity make(EntityType<?> t) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (t == null || mc.world == null) return null;
        try {
            return t.create(mc.world) instanceof LivingEntity l ? l : null;
        } catch (RuntimeException ex) { // чужа істота може не любити життя поза світом
            org.slf4j.LoggerFactory.getLogger("shadowself").warn("No body for {}", t, ex);
            return null;
        }
    }

    static void tick(MinecraftClient mc) {
        if (mc.world == null) return;
        ALL.entrySet().removeIf(e -> {
            Skin s = e.getValue();
            s.since++;
            if (!(mc.world.getEntityById(e.getKey()) instanceof PlayerEntity p)) return s.since > 100 && !Net.SHAPES.containsKey(e.getKey());
            s.lastSize = s.size;
            s.size += (p.getScale() - s.size) * 0.22f;
            return s.now == null && s.since > MELT + 1;
        });
        if (mc.world.getTime() % 100 == 0) PACK.keySet().removeIf(id -> mc.world.getEntityById(id) == null);
    }

    /** Ким малюється цей гравець: для перевірки й для зграї. */
    public static LivingEntity of(int player) {
        Skin s = ALL.get(player);
        return s == null ? null : s.now;
    }

    /** true - намальовано моба, самого гравця малювати не треба. */
    public static boolean render(AbstractClientPlayerEntity p, float delta, MatrixStack m, VertexConsumerProvider buffers, int light) {
        Skin s = ALL.get(p.getId());
        if (s == null) return false;
        boolean melts = s.since < MELT && s.was != null;
        LivingEntity g = melts ? s.was : s.now;
        if (g == null) return false;
        float t = s.since + delta, rise = melts ? 1 - t / MELT : MathHelper.clamp((t - (s.was == null ? 0 : MELT)) / RISE, 0.05f, 1);
        if (s.posed != p.age) {
            s.posed = p.age;
            for (LivingEntity b : new LivingEntity[]{s.now, s.was}) if (b != null) follow(b, p);
        }
        EntityType<?> kind = g.getType();
        scale(g, MathHelper.lerp(delta, s.lastSize, s.size) * Morph.natural(kind));
        boolean tamed = (Net.flags(p) & ShadowData.TAMED) != 0;
        return pour(g, p, delta, rise, m, buffers, light, tamed ? 0xFFD98A : 0xD9B8FF);
    }

    /** Тінь зграї: та сама подоба, що й у господаря, тільки трохи менша. */
    static boolean pack(ShadowEntity e, float delta, MatrixStack m, VertexConsumerProvider buffers, int light) {
        PlayerEntity owner = e.ownerId() == null ? null : e.getWorld().getPlayerByUuid(e.ownerId());
        Skin s = owner == null ? null : ALL.get(owner.getId());
        if (s == null || s.now == null || s.since < MELT) return false;
        LivingEntity g = PACK.get(e.getId());
        if (g == null || g.getType() != s.now.getType()) {
            g = make(s.now.getType());
            if (g == null) return false;
            PACK.put(e.getId(), g);
        }
        if (g.age != e.age) follow(g, e);
        scale(g, MathHelper.clamp(s.size, 0.5f, 1.3f) * 0.85f * Morph.natural(g.getType()));
        return pour(g, e, delta, MathHelper.clamp((e.age + delta) / ShadowEntity.RISE, 0.05f, 1), m, buffers, light, 0xD9B8FF);
    }

    private static boolean pour(LivingEntity g, LivingEntity from, float delta, float rise, MatrixStack m, VertexConsumerProvider buffers, int light, int iris) {
        Vec3d cam = MinecraftClient.getInstance().gameRenderer.getCamera().getPos();
        org.joml.Vector3f at = new org.joml.Matrix4f(m.peek().getPositionMatrix()).transformPosition(0, 0, 0, new org.joml.Vector3f());
        MatrixStack own = new MatrixStack();
        own.peek().getPositionMatrix().set(m.peek().getPositionMatrix());
        own.peek().getNormalMatrix().set(m.peek().getNormalMatrix());
        float jig = Disco.hop(from, delta);
        if (jig > 0) {
            own.translate(0, 0.14f * jig, 0);
            own.multiply(RotationAxis.POSITIVE_Z.rotation(0.12f * jig));
        }
        var r = MinecraftClient.getInstance().getEntityRenderDispatcher().getRenderer(g);
        try {
            Drench.pour(g, buffers, new Vec3d(at.x, at.y, at.z), cam, light, from.age + delta, rise, from.hurtTime > 0 ? 1.8f : 0.8f, 0x4A3A70, iris, out -> r.render(g, g.getYaw(delta), delta, own, out, light));
            return true;
        } catch (RuntimeException ex) {
            org.slf4j.LoggerFactory.getLogger("shadowself").warn("No shape for {}", g.getType(), ex);
            return false;
        }
    }

    static void scale(LivingEntity g, float k) {
        EntityAttributeInstance a = g.getAttributeInstance(EntityAttributes.GENERIC_SCALE);
        if (a != null && Math.abs(a.getBaseValue() - k) > 0.002) a.setBaseValue(k);
    }

    /** Раз на тік: усе, з чого рендер бере рух, повторює того, хто всередині. */
    static void follow(LivingEntity g, LivingEntity p) {
        if (g instanceof WaterCreatureEntity) {
            g.setPos(p.getX(), p.getY(), p.getZ());
            g.baseTick(); // риба має знати, що вона у воді
        }
        g.setPos(p.getX(), p.getY(), p.getZ());
        g.prevX = p.prevX;
        g.prevY = p.prevY;
        g.prevZ = p.prevZ;
        g.lastRenderX = p.lastRenderX;
        g.lastRenderY = p.lastRenderY;
        g.lastRenderZ = p.lastRenderZ;
        g.age = p.age;
        double dx = p.getX() - p.prevX, dz = p.getZ() - p.prevZ;
        g.limbAnimator.updateLimbs(Math.min(1, (float) Math.sqrt(dx * dx + dz * dz) * 4 / Math.max(0.5f, p.getScale())), 0.4f);
        g.setYaw(p.getYaw());
        g.prevYaw = p.prevYaw;
        g.setPitch(p.getPitch());
        g.prevPitch = p.prevPitch;
        g.bodyYaw = p.bodyYaw;
        g.prevBodyYaw = p.prevBodyYaw;
        g.headYaw = p.headYaw;
        g.prevHeadYaw = p.prevHeadYaw;
        g.handSwingProgress = p.handSwingProgress;
        g.lastHandSwingProgress = p.lastHandSwingProgress;
        g.setVelocity(p.getVelocity());
        g.setOnGround(p.isOnGround());
        g.setSneaking(p.isSneaking());
        g.setStackInHand(net.minecraft.util.Hand.MAIN_HAND, p.getMainHandStack());
        if (g instanceof MobEntity k) k.setAttacking(p.handSwinging);
        boolean air = !p.isOnGround();
        if (g instanceof BatEntity b) {
            b.setRoosting(false);
            b.flyingAnimationState.startIfNotRunning(b.age);
        }
        if (g instanceof ChickenEntity c) {
            c.prevFlapProgress = c.flapProgress;
            c.prevMaxWingDeviation = c.maxWingDeviation;
            c.maxWingDeviation = MathHelper.clamp(c.maxWingDeviation + (air ? 0.4f : -0.3f), 0, 1);
            c.flapProgress += air ? 1.4f : 0;
        }
        if (g instanceof ParrotEntity c) {
            c.prevFlapProgress = c.flapProgress;
            c.prevMaxWingDeviation = c.maxWingDeviation;
            c.maxWingDeviation = MathHelper.clamp(c.maxWingDeviation + (air ? 0.4f : -0.3f), 0, 1);
            c.flapProgress += air ? 1.6f : 0;
        }
    }
}
