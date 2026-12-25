package ua.shadowself.client;

import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.util.math.MathHelper;
import org.joml.Quaternionf;
import ua.shadowself.Net;
import ua.shadowself.RiftEntity;
import ua.shadowself.ShadowData;

import java.util.HashMap;
import java.util.Map;

/** Живі калюжі тих, хто стоїть у тіні довго: гравця у формі тіні, того, хто медитує, і самого розлому. */
public final class Pools {
    /** Розлом ширший за сітку хвиль, тож його калюжа розтягнута. */
    static final float RIFT = 1.9f;
    private static final Map<Integer, Pools> ALL = new HashMap<>();

    private final Pool pool = new Pool();
    private float yaw, size;
    private int pulse = 99;

    static void clear() {
        ALL.clear();
    }

    static void tick(ClientWorld world) {
        ALL.keySet().removeIf(id -> world.getEntityById(id) == null);
        for (AbstractClientPlayerEntity p : world.getPlayers()) {
            int flags = Net.flags(p);
            boolean calm = (flags & ShadowData.MEDITATE) != 0, form = (flags & (ShadowData.FORM | ShadowData.PUDDLE)) == ShadowData.FORM;
            Pools s = ALL.get(p.getId());
            if (!calm && !form) {
                if (s != null && (s.size -= 0.12f) <= 0) ALL.remove(p.getId());
                continue;
            }
            if (s == null) ALL.put(p.getId(), s = new Pools());
            s.size = 1;
            float time = p.age;
            if (calm) for (int i = 0; i < 7; i++) { // крапля відірвалась від поверхні - лишила коло
                if ((time * 0.012f + i * 0.143f) % 1 < 0.012f) {
                    float w = i * 2.4f + time * 0.02f, r = 0.45f + 0.5f * ((i * 37 % 10) / 10f);
                    s.pool.touch(MathHelper.cos(w) * r, MathHelper.sin(w) * r, 0.035f, 0.11f);
                }
            }
            // Подих і серце колишуть усю поверхню
            s.pool.touch(0, 0, (calm ? 0.0065f : 0.004f) * MathHelper.sin(time * (calm ? 0.14f : 0.4f)), calm ? 0.4f : 0.2f);
            float along = s.walk(p, calm ? 1.35f : 0.75f);
            if (along > 0.05f && p.age % 5 == 0) s.pool.touch(p.age % 10 == 0 ? 0.13f : -0.13f, 0.1f, -0.03f, 0.12f);
        }
        for (Entity e : world.getEntities()) if (e instanceof RiftEntity r) {
            Pools s = ALL.computeIfAbsent(r.getId(), k -> new Pools());
            s.size = 1;
            if (r.pulse < s.pulse) s.pool.touch(0, 0, -0.16f, 0.42f); // хтось вийшов: поверхню вдарило зсередини
            s.pulse = r.pulse;
            float time = r.age;
            for (int i = 0; i < 3; i++) s.pool.touch(0.75f * MathHelper.sin(time * 0.05f + i * 2.1f), 0.75f * MathHelper.cos(time * 0.041f + i * 2.1f), 0.006f * MathHelper.sin(time * 0.5f + i), 0.16f);
            s.pool.tick(time, 0, 0.012f, 1.15f * (r.isClosing() ? Math.max(0, 1 - r.closing / (float) RiftEntity.CLOSE) : Math.min(1, r.age / 30f)));
        }
    }

    /** Повертає швидкість уперед. */
    private float walk(LivingEntity e, float radius) {
        double dx = e.getX() - e.prevX, dz = e.getZ() - e.prevZ;
        float turned = MathHelper.wrapDegrees(e.bodyYaw - yaw) * MathHelper.RADIANS_PER_DEGREE, a = e.bodyYaw * MathHelper.RADIANS_PER_DEGREE, along = dx * dx + dz * dz > 9 ? 0 : (float) (dx * -Math.sin(a) + dz * Math.cos(a));
        yaw = e.bodyYaw;
        pool.tick(e.age, along, turned, e.isOnGround() ? radius : 0);
        return Math.abs(along);
    }

    /** Калюжа гравця: під формою тіні чи під тим, хто медитує. */
    public static void player(AbstractClientPlayerEntity p, float delta, MatrixStack m, VertexConsumerProvider buffers, int light) {
        if (p.isInvisible() || !ALL.containsKey(p.getId())) return;
        float calm = ShadowAnim.get(p.getId(), ShadowData.MEDITATE, delta), form = ShadowAnim.get(p.getId(), ShadowData.FORM, delta);
        float grow = Math.max(calm, form > 0.3f ? form : 0) * ALL.get(p.getId()).size;
        draw(p, m, buffers, light, Liquid.VIOLET, calm > 0.05f ? 0.8f : 0.5f, 0.008f - calm * ShadowGearFeature.meditationOffset(p.age + delta), grow, 1, delta);
    }

    /** Матриця - біля ніг, осі світу. ground - де поверхня, grow - наскільки калюжа вже розлилась. */
    static void draw(Entity e, MatrixStack m, VertexConsumerProvider buffers, int light, int color, float glow, float ground, float grow, float scale, float delta) {
        Pools s = ALL.get(e.getId());
        if (s == null || grow < 0.03f) return;
        m.push();
        if (e instanceof LivingEntity l) m.multiply(new Quaternionf().rotationY(-MathHelper.lerpAngleDegrees(delta, l.prevBodyYaw, l.bodyYaw) * MathHelper.RADIANS_PER_DEGREE));
        m.scale(scale * grow, scale, scale * grow);
        Liquid.draw(m, buffers, light, e.age + delta, glow, color, 1, q -> q.pool(s.pool, ground / scale, e.age + delta, delta, 0.95f));
        m.pop();
    }
}
