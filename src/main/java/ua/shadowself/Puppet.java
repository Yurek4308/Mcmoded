package ua.shadowself;

import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.MovementType;
import net.minecraft.entity.ai.RangedAttackMob;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.mob.CreeperEntity;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.Hand;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Ляльковод: п'ять ниток від твоїх пальців до моба. Ти крок - він крок, ти стрибок - він стрибок, ти б'єш - він б'є того, хто перед ним.
 * Стрілець стріляє, а кріпер, якщо замахнутися, підпалює сам себе.
 */
public final class Puppet {
    private static final class Doll {
        MobEntity who;
        Vec3d was;
        int left;
        boolean swung;
    }

    private static final Map<UUID, List<Doll>> ON = new HashMap<>();
    static final double FAR = 26;

    private Puppet() {
    }

    static void init() {
        net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents.DISCONNECT.register((h, server) -> ON.remove(h.player.getUuid())); // пута з ляльок спадуть самі за пів секунди
    }

    static void clear() {
        ON.clear();
    }

    public static MobEntity of(ServerPlayerEntity p) {
        List<Doll> all = ON.get(p.getUuid());
        return all == null || all.isEmpty() ? null : all.get(0).who;
    }

    static boolean use(ServerPlayerEntity p, ShadowData d) {
        List<Doll> all = ON.get(p.getUuid());
        LivingEntity t = ShadowLogic.lookTarget(p, p, 10 + d.level * 0.3);
        if (all != null && (d.level < ShadowData.LV_DOLLS || all.size() > 1 || !(t instanceof MobEntity) || all.get(0).who == t)) {
            for (Doll l : List.copyOf(all)) cut(p, l);
            ShadowLogic.say(p, "puppet_off");
            return false;
        }
        if (!(t instanceof MobEntity m)) {
            ShadowLogic.say(p, "no_target");
            return false;
        }
        if (m.getMaxHealth() >= 100 || m instanceof RebelShadow || m instanceof RiftShade) {
            ShadowLogic.say(p, "puppet_strong");
            return false;
        }
        Doll l = new Doll();
        l.who = m;
        l.was = p.getPos();
        l.left = 240 + d.level * 7;
        ON.computeIfAbsent(p.getUuid(), k -> new ArrayList<>()).add(l);
        if (m.hasVehicle()) m.stopRiding();
        send(p, m, true);
        ShadowLogic.sound(m, ModSounds.HOOK, 1.35f);
        ShadowLogic.fx(m, Net.Fx.at(Net.FX_PUDDLE, m.getPos(), m.getWidth() * 0.6f + 0.5f, 0, 24));
        ShadowLogic.say(p, "puppet", m.getDisplayName());
        Path.done(p, Path.PUPPET);
        Lore.open(p, Lore.Page.PUPPET);
        return true;
    }

    private static void send(ServerPlayerEntity p, MobEntity m, boolean on) {
        Net.Strings s = new Net.Strings(p.getId(), m.getId(), on);
        ServerPlayNetworking.send(p, s);
        for (ServerPlayerEntity o : PlayerLookup.tracking(p)) if (o != p) ServerPlayNetworking.send(o, s);
    }

    /** Обрізати нитки: лялька падає, а тоді згадує, хто вона. */
    private static void cut(ServerPlayerEntity p, Doll l) {
        List<Doll> all = ON.get(p.getUuid());
        if (all == null || !all.remove(l)) return;
        if (all.isEmpty()) ON.remove(p.getUuid());
        send(p, l.who, false);
        if (l.who.isAlive()) {
            l.who.removeStatusEffect(ModEffects.BOUND);
            Special.stun(p, l.who, 16);
        }
        ShadowLogic.sound(l.who, ModSounds.CUT, 1.5f);
    }

    static void tick(ServerPlayerEntity p, ShadowData d) {
        List<Doll> all = ON.get(p.getUuid());
        if (all == null) return;
        boolean swings = p.handSwinging;
        for (Doll l : List.copyOf(all)) move(p, d, l, swings);
    }

    private static void move(ServerPlayerEntity p, ShadowData d, Doll l, boolean swings) {
        MobEntity m = l.who;
        if (!p.isAlive() || !m.isAlive() || m.isRemoved() || m.getWorld() != p.getWorld() || --l.left <= 0 || m.squaredDistanceTo(p) > FAR * FAR || d.has(ShadowData.LENT) || !d.spend(0.16f)) {
            cut(p, l);
            ShadowLogic.say(p, "puppet_off");
            return;
        }
        ServerWorld w = p.getServerWorld();
        if (l.left % 5 == 0 || !m.hasStatusEffect(ModEffects.BOUND)) m.addStatusEffect(new StatusEffectInstance(ModEffects.BOUND, 12, 0, true, false, false), p); // власної волі в ляльки немає
        Vec3d step = p.getPos().subtract(l.was);
        l.was = p.getPos();
        float yaw = p.getYaw();
        m.setYaw(yaw);
        m.setBodyYaw(yaw);
        m.setHeadYaw(yaw);
        m.setPitch(p.getPitch());
        if (step.lengthSquared() < 4 && step.lengthSquared() > 1e-6) {
            m.move(MovementType.SELF, new Vec3d(step.x, step.y > 0 ? step.y : 0, step.z));
            if (step.y > 0.05) m.fallDistance = 0;
        }
        if (swings && !l.swung) strike(p, d, m, w, l);
        l.swung = swings && p.handSwingTicks < 5;
        if (l.left == 60) ShadowLogic.say(p, "puppet_soon");
    }

    /** Замах іде нитками: б'є, стріляє або рветься. */
    private static void strike(ServerPlayerEntity p, ShadowData d, MobEntity m, ServerWorld w, Doll l) {
        m.swingHand(Hand.MAIN_HAND);
        ShadowLogic.fx(p, Net.Fx.on(Net.FX_PLUCK, p, m.getId(), 0, 8));
        if (m instanceof CreeperEntity c) {
            cut(p, l);
            c.removeStatusEffect(ModEffects.BOUND);
            c.ignite();
            return;
        }
        Vec3d look = Vec3d.fromPolar(0, m.getYaw());
        LivingEntity best = null;
        double near = 1e9, reach = 2.4 + m.getWidth();
        for (LivingEntity e : w.getEntitiesByClass(LivingEntity.class, m.getBoundingBox().expand(reach), e -> e != m && e != p && e.isAlive() && !(e instanceof ShadowEntity) && !(e instanceof Calm))) {
            Vec3d to = e.getPos().subtract(m.getPos()).multiply(1, 0, 1);
            double far = to.length();
            if (far > reach + e.getWidth() * 0.5 || far > 0.6 && to.normalize().dotProduct(look) < 0.35 || far >= near) continue;
            near = far;
            best = e;
        }
        // Скелет без лука, як і той, кому відтяли руку, вистрілити не може: гра від такого падає
        boolean empty = m instanceof net.minecraft.entity.mob.AbstractSkeletonEntity && m.getStackInHand(net.minecraft.entity.projectile.ProjectileUtil.getHandPossiblyHolding(m, net.minecraft.item.Items.BOW)).isEmpty();
        if (best == null && !empty && m instanceof RangedAttackMob r) { // стрілець дістає далі
            Vec3d eye = m.getEyePos(), way = p.getRotationVector();
            for (LivingEntity e : w.getEntitiesByClass(LivingEntity.class, m.getBoundingBox().expand(20), e -> e != m && e != p && e.isAlive() && !(e instanceof ShadowEntity) && m.canSee(e))) {
                Vec3d to = e.getEyePos().subtract(eye);
                if (to.normalize().dotProduct(way) > 0.9 && to.length() < near) {
                    near = to.length();
                    best = e;
                }
            }
            if (best != null) {
                r.shootAt(best, 1);
                return;
            }
        }
        if (best == null) return;
        best.timeUntilRegen = 0;
        if (m.getAttributes().hasAttribute(EntityAttributes.GENERIC_ATTACK_DAMAGE)) m.tryAttack(best);
        else best.damage(w.getDamageSources().mobAttack(m), 3);
        // Що вище рівень, то дужче смикаєш
        best.timeUntilRegen = 0;
        best.damage(w.getDamageSources().mobAttack(m), 2 + d.level * 0.16f);
        best.takeKnockback(0.5, MathHelper.sin(m.getYaw() * MathHelper.RADIANS_PER_DEGREE), -MathHelper.cos(m.getYaw() * MathHelper.RADIANS_PER_DEGREE));
        if (!best.isAlive()) {
            ShadowLogic.addXp(p, d, Math.min(60, 4 + (int) (best.getMaxHealth() / 4)));
            Path.done(p, Path.PUPPET_KILL);
        } else if (best instanceof MobEntity o && o.getMaxHealth() < 100) o.setTarget(m); // образився на ляльку, а не на тебе
    }
}
