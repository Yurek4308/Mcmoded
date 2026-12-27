package ua.shadowself;

import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.minecraft.advancement.AdvancementEntry;
import net.minecraft.advancement.criterion.CriterionProgress;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.registry.Registries;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundEvents;
import net.minecraft.stat.Stats;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Vec3d;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Тіні босів: хто впав перед гравцем, той лишає йому свою тінь і одну силу.
 * Переможених памʼятає сама гра, бо кожна перемога - крок шляху.
 */
public final class Trophies {
    /** Чия тінь постає: номер іде клієнтові разом з ефектом. */
    public static final int WITHER = 0, DRAGON = 1, WARDEN = 2, GUARDIAN = 3, LORD = 4;

    private Trophies() {
    }

    public static Path of(EntityType<?> type) {
        if (type == EntityType.WITHER) return Path.WITHER;
        if (type == EntityType.ENDER_DRAGON) return Path.DRAGON;
        if (type == EntityType.WARDEN) return Path.WARDEN;
        if (type == EntityType.ELDER_GUARDIAN) return Path.GUARDIAN;
        return null;
    }

    static void init() {
        ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> {
            Path trophy = of(entity.getType());
            if (trophy == null || !(entity.getWorld() instanceof ServerWorld w)) return;
            for (ServerPlayerEntity p : winners(entity, source, w)) win(p, trophy);
        });
    }

    /** Переміг той, хто добив, чи той, із ким бос бився; дракона валять гуртом. */
    private static List<ServerPlayerEntity> winners(LivingEntity boss, DamageSource source, ServerWorld w) {
        List<ServerPlayerEntity> list = new ArrayList<>();
        if (boss.getType() == EntityType.ENDER_DRAGON) {
            for (ServerPlayerEntity p : w.getPlayers()) if (p.squaredDistanceTo(boss) < 200 * 200) list.add(p);
            return list;
        }
        Entity by = source.getAttacker();
        if (by instanceof ShadowEntity s && s.ownerId() != null) by = w.getPlayerByUuid(s.ownerId());
        if (!(by instanceof ServerPlayerEntity)) by = boss.getPrimeAdversary();
        if (by instanceof ServerPlayerEntity p) list.add(p);
        return list;
    }

    static void win(ServerPlayerEntity p, Path trophy) {
        ShadowData d = ShadowData.get(p);
        if (trophy.in(d.path)) return;
        Path.done(p, trophy);
        p.sendMessage(Text.translatable("msg.shadowself.trophy", Text.translatable("skill.shadowself." + power(trophy).id()), Text.keybind("key.shadowself.next_set")).formatted(Formatting.GOLD), false);
        ShadowLogic.sound(p, SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, 0.6f);
        ShadowLogic.fx(p, Net.Fx.on(Net.FX_AWAKEN, p, ShadowData.stage(d.level), 3, 40));
    }

    public static Skill power(Path trophy) {
        return switch (trophy) {
            case WITHER -> Skill.SKULLS;
            case DRAGON -> Skill.BREATH;
            case WARDEN -> Skill.HEARTBEAT;
            case GUARDIAN -> Skill.CURSE;
            default -> Skill.ABYSS;
        };
    }

    /** Кого вже здолано до цієї версії, знають статистика гри й ванільне досягнення про всіх чудовиськ. */
    static boolean before(ServerPlayerEntity p, Path trophy) {
        AdvancementEntry all = p.server.getAdvancementLoader().get(Identifier.ofVanilla("adventure/kill_all_mobs"));
        for (EntityType<?> t : new EntityType<?>[]{EntityType.WITHER, EntityType.ENDER_DRAGON, EntityType.WARDEN, EntityType.ELDER_GUARDIAN}) {
            if (of(t) != trophy) continue;
            if (p.getStatHandler().getStat(Stats.KILLED.getOrCreateStat(t)) > 0) return true;
            CriterionProgress c = all == null ? null : p.getAdvancementTracker().getProgress(all).getCriterionProgress(Registries.ENTITY_TYPE.getId(t).toString());
            return c != null && c.isObtained();
        }
        return false;
    }

    static boolean any(ShadowData d) {
        return Path.WITHER.in(d.path) || Path.DRAGON.in(d.path) || Path.WARDEN.in(d.path) || Path.GUARDIAN.in(d.path) || Path.LORD.in(d.path);
    }

    // ---- Сили ----

    private static void appear(ServerPlayerEntity p, int which, Vec3d at, float yaw, int ticks) {
        ShadowLogic.fx(p, new Net.Fx(Net.FX_BOSS, p.getId(), at.x, at.y, at.z, yaw, which, ticks));
    }

    private static Vec3d ahead(ServerPlayerEntity p, double far) {
        return p.getPos().add(Vec3d.fromPolar(0, p.getYaw()).multiply(far));
    }

    private static List<LivingEntity> near(ServerPlayerEntity p, Vec3d at, double r, int most) {
        List<LivingEntity> list = ShadowLogic.enemies(p, at, r);
        list.sort(Comparator.comparingDouble(e -> e.squaredDistanceTo(at)));
        return new ArrayList<>(list.subList(0, Math.min(most, list.size())));
    }

    /** Візер постає за спиною, і три його голови по черзі плюють черепами. */
    static void skulls(ServerPlayerEntity p, ShadowData d) {
        ServerWorld w = p.getServerWorld();
        Vec3d stand = ahead(p, -1.9);
        float yaw = p.getYaw();
        appear(p, WITHER, stand, yaw, 62);
        ShadowLogic.sound(p, SoundEvents.ENTITY_WITHER_AMBIENT, 0.6f);
        float k = d.level;
        ShadowTasks.run(i -> {
            if (!p.isAlive() || p.getWorld() != w) return false;
            if (i < 14 || (i - 14) % 6 != 0) return i < 46;
            int n = (i - 14) / 6;
            Vec3d side = Vec3d.fromPolar(0, yaw + 90).multiply(n % 3 == 0 ? 0 : n % 3 == 1 ? 1.35 : -1.35), from = stand.add(side).add(0, n % 3 == 0 ? 3.7 : 3, 0);
            // Кожен другий череп - тому, на кого дивишся, решта порівну між його сусідами
            LivingEntity main = ShadowLogic.lookTarget(p, p, 30);
            List<LivingEntity> prey = Skills.cone(p, 24, 0.35);
            prey.remove(main);
            prey.sort(Comparator.comparingDouble(e -> e.squaredDistanceTo(p)));
            if (main != null) prey.add(0, main);
            LivingEntity t = prey.isEmpty() ? null : prey.size() == 1 || n % 2 == 0 ? prey.get(0) : prey.get(1 + n / 2 % (prey.size() - 1));
            Vec3d to = t != null ? t.getPos().add(0, t.getHeight() * 0.5, 0) : p.getEyePos().add(p.getRotationVector().multiply(20));
            ShadowBolt b = new ShadowBolt(p, w, 5 + k * 0.12f, 0);
            b.skull();
            b.boom = 2.6f;
            b.boomDamage = 6 + k * 0.2f;
            b.homing = t;
            b.setPosition(from);
            b.setVelocity(to.subtract(from).normalize().multiply(1.25));
            w.spawnEntity(b);
            ShadowLogic.sound(p, SoundEvents.ENTITY_WITHER_SHOOT, 0.75f + 0.05f * n);
            return i < 46;
        });
    }

    /** Дракон пролітає над головою й випалює смугу перед тобою. */
    static void breath(ServerPlayerEntity p, ShadowData d) {
        ServerWorld w = p.getServerWorld();
        Vec3d from = p.getPos(), dir = Vec3d.fromPolar(0, p.getYaw());
        appear(p, DRAGON, from, p.getYaw(), 66);
        ShadowLogic.sound(p, SoundEvents.ENTITY_ENDER_DRAGON_GROWL, 0.8f);
        float k = d.level;
        List<Vec3d> burnt = new ArrayList<>();
        ShadowTasks.run(i -> {
            if (p.getWorld() != w || p.isDisconnected()) return false;
            if (i % 9 == 0 && i < 50) ShadowLogic.sound(p, SoundEvents.ENTITY_ENDER_DRAGON_FLAP, 0.7f);
            // Дракон над точкою за {@link #flight} блоків попереду, полум'я торкається землі трохи згодом
            if (i >= 18 && i <= 44 && (i - 18) % 3 == 0) {
                Vec3d at = Skills.ground(w, from.add(dir.multiply(3 + (i - 18) * 0.95)));
                burnt.add(at);
                ShadowLogic.fx(p, Net.Fx.at(Net.FX_PUDDLE, at, 2.3f, 0, 92));
                for (LivingEntity e : ShadowLogic.enemies(p, at, 2.8)) {
                    Skills.hit(p, e, 6 + k * 0.2f);
                    e.takeKnockback(0.5, -dir.x, -dir.z);
                }
                w.spawnParticles(ModParticles.DROP, at.x, at.y + 0.6, at.z, 16, 1, 0.5, 1, 0.12);
                if (i % 6 == 0) ShadowLogic.sound(p, SoundEvents.ENTITY_ENDER_DRAGON_SHOOT, 0.8f);
            }
            if (i > 24 && i % 10 == 0) {
                List<LivingEntity> done = new ArrayList<>();
                for (Vec3d at : burnt) for (LivingEntity e : ShadowLogic.enemies(p, at, 2.4)) if (!done.contains(e)) {
                    done.add(e);
                    e.timeUntilRegen = 0;
                    e.damage(p.getDamageSources().indirectMagic(p, p), 2 + k * 0.07f);
                }
            }
            return i < 130;
        });
    }

    /** Варден бʼє себе в груди: три поштовхи крізь землю й стіни. */
    static void heartbeat(ServerPlayerEntity p, ShadowData d) {
        ServerWorld w = p.getServerWorld();
        appear(p, WARDEN, ahead(p, -2.1), p.getYaw(), 74);
        float k = d.level;
        ShadowTasks.run(i -> {
            if (!p.isAlive() || p.getWorld() != w) return false;
            if (i == 4) ShadowLogic.sound(p, SoundEvents.ENTITY_WARDEN_ROAR, 0.9f);
            if (i != 18 && i != 34 && i != 50) return i < 50;
            boolean last = i == 50;
            float r = last ? 15 : 12;
            ShadowLogic.fx(p, Net.Fx.at(Net.FX_RING, p.getPos(), r, 4, 18));
            ShadowLogic.fx(p, Net.Fx.at(Net.FX_BURST, p.getPos().add(0, 1, 0), 3.5f, 4, 12));
            ShadowLogic.sound(p, last ? SoundEvents.ENTITY_WARDEN_SONIC_BOOM : SoundEvents.ENTITY_WARDEN_HEARTBEAT, last ? 1 : 0.8f);
            for (LivingEntity e : ShadowLogic.enemies(p, p.getPos(), r)) {
                Skills.hit(p, e, (last ? 9 : 5) + k * (last ? 0.3f : 0.15f));
                Special.stun(p, e, last ? 36 : 12);
                e.addStatusEffect(new StatusEffectInstance(StatusEffects.GLOWING, 200, 0, false, false), p);
                if (last) e.takeKnockback(1.2, p.getX() - e.getX(), p.getZ() - e.getZ());
            }
            return !last;
        });
    }

    /** Око стародавнього: промені тягнуть з ворогів життя, поки вони не вирвуться з кола. */
    static boolean curse(ServerPlayerEntity p, ShadowData d) {
        List<LivingEntity> prey = near(p, p.getPos(), 16, 6);
        prey.removeIf(e -> !p.canSee(e));
        if (prey.isEmpty()) {
            ShadowLogic.say(p, "no_target");
            return false;
        }
        ServerWorld w = p.getServerWorld();
        Vec3d eye = p.getPos().add(0, 4.1, 0);
        appear(p, GUARDIAN, eye, p.getYaw(), 112);
        for (LivingEntity e : prey) ShadowLogic.fx(p, new Net.Fx(Net.FX_GAZE, e.getId(), eye.x, eye.y, eye.z, 0, 0, 104));
        ShadowLogic.sound(p, SoundEvents.ENTITY_ELDER_GUARDIAN_CURSE, 0.9f);
        float k = d.level;
        ShadowTasks.run(i -> {
            if (!p.isAlive() || p.getWorld() != w) return false;
            if (i < 14 || i % 10 != 4) return i < 104;
            float drunk = 0;
            for (LivingEntity e : prey) {
                if (!e.isAlive() || e.squaredDistanceTo(eye) > 22 * 22) continue;
                e.timeUntilRegen = 0;
                if (e.damage(p.getDamageSources().indirectMagic(p, p), 2.5f + k * 0.08f)) drunk += 0.6f;
                e.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOWNESS, 24, 2, false, false), p);
                e.addStatusEffect(new StatusEffectInstance(StatusEffects.WEAKNESS, 60, 0, false, false), p);
            }
            p.heal(Math.min(2.5f, drunk));
            return i < 104;
        });
        return true;
    }

    /** Безодня: під ворогами відкривається розлом, тягне всіх до себе й змикається. */
    static void abyss(ServerPlayerEntity p, ShadowData d) {
        ServerWorld w = p.getServerWorld();
        LivingEntity look = ShadowLogic.lookTarget(p, p, 20);
        net.minecraft.util.hit.HitResult hit = p.raycast(18, 1, false);
        Vec3d at = Skills.ground(w, look != null ? look.getPos() : hit.getPos());
        appear(p, LORD, ahead(p, -2.4), p.getYaw(), 90);
        ShadowLogic.fx(p, Net.Fx.at(Net.FX_PUDDLE, at, 5.5f, 4, 84));
        ShadowLogic.sound(p, ModSounds.RIFT, 0.6f);
        for (LivingEntity e : near(p, at, 9, 8)) ShadowLogic.fx(p, new Net.Fx(Net.FX_CHAIN, 0, at.x, at.y + 0.1, at.z, e.getId(), 70, 76));
        float k = d.level;
        ShadowTasks.run(i -> {
            if (p.getWorld() != w || p.isDisconnected()) return false;
            if (i < 8) return true;
            if (i < 72) {
                for (LivingEntity e : ShadowLogic.enemies(p, at, 9.5)) {
                    Vec3d way = at.subtract(e.getPos());
                    double far = way.horizontalLength();
                    if (e.getMaxHealth() < 100 && far > 0.6) {
                        e.addVelocity(way.x / far * 0.13, 0.01, way.z / far * 0.13);
                        e.velocityModified = true;
                    }
                    if (i % 12 == 0) Skills.hit(p, e, 2 + k * 0.07f);
                }
                return true;
            }
            for (LivingEntity e : ShadowLogic.enemies(p, at, 7)) {
                boolean weak = e.getMaxHealth() < 100 && e.getHealth() < e.getMaxHealth() * 0.3f;
                Skills.hit(p, e, weak ? 1000 : 14 + k * 0.5f);
                if (e.getMaxHealth() < 100) {
                    e.setVelocity(0, 0.75, 0);
                    e.velocityModified = true;
                }
            }
            ShadowLogic.fx(p, Net.Fx.at(Net.FX_SPIKES, at, 5, 4, 24));
            ShadowLogic.fx(p, Net.Fx.at(Net.FX_BURST, at.add(0, 1, 0), 7, 4, 16));
            ShadowLogic.sound(p, ModSounds.BURST, 0.5f);
            return false;
        });
    }
}
