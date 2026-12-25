package ua.shadowself;

import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.damage.DamageTypes;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

/**
 * Рух: перекати, ривки, підкат, повзання, стрибки від стін і удари з кожного з цих положень.
 * Сам політ рахує клієнт, як і звичайну ходу, а тут - ціна, невразливість, розмір тіла й сила ударів.
 */
public final class Agile {
    /** Дії в пакеті: Net.MOVE + одне з цих чисел. Перші вісім - перекат і ривок: вперед, назад, ліворуч, праворуч. */
    public static final int ROLL = 0, DASH = 4, SLIDE = 8, STAND = 9, LIE = 10, KIP = 11, WALL_JUMP = 12, WALL_LEFT = 13, WALL_RIGHT = 14, WALL_END = 15, TUMBLE = 16, CONTACT = 17;
    /** Звідки б'ють: Net.STRIKE + одне з цих чисел. */
    public static final int NONE = 0, JUMP = 1, FALL = 2, CROUCH = 3, PRONE = 4, RUN = 5, FROM_ROLL = 6, FROM_SLIDE = 7, FROM_DASH = 8;

    private static final int POSES = ShadowData.LOW | ShadowData.PRONE | ShadowData.WALL_LEFT | ShadowData.WALL_RIGHT;

    private Agile() {
    }

    /** Тінь несе тіло, лише коли вона на ньому: у руці, на плечах чи замість нього. */
    public static boolean carried(PlayerEntity p, int flags) {
        return p.getMainHandStack().getItem() instanceof ShadowWeaponItem || (flags & (ShadowData.FORM | ShadowData.ARMOR | ShadowData.WINGS)) != 0;
    }

    /** Скільки ривків у повітрі до наступного приземлення. */
    public static int dashes(int level) {
        return level >= 40 ? 3 : level >= 15 ? 2 : 1;
    }

    static void move(ServerPlayerEntity p, ShadowData d, int what) {
        if (what == CONTACT) {
            ShadowWeaponItem.contact(p, d);
            return;
        }
        long now = p.getWorld().getTime();
        if (p.hasVehicle() || d.has(ShadowData.PUDDLE)) return;
        switch (what) {
            case ROLL, ROLL + 1, ROLL + 2, ROLL + 3, DASH, DASH + 1, DASH + 2, DASH + 3 -> {
                if (now - d.movedAt < 6 && now >= d.movedAt) return;
                boolean dash = what >= DASH;
                d.movedAt = now;
                Path.done(p, Path.MOVE);
                pose(p, d, 0);
                // Без енергії тіло перекотиться, але тінь його не сховає
                if (d.spend(dash ? 7 : 5)) d.dodgeUntil = now + (dash ? 6 : 8);
                d.dodged = false;
                ShadowLogic.act(p, Act.values()[Act.ROLL_FORWARD.ordinal() + what]);
                ShadowLogic.sound(p, dash ? ModSounds.STEP : ModSounds.SWING, dash ? 1.35f : 0.75f);
                ShadowLogic.puff(p, dash ? 7 : 4);
            }
            case SLIDE -> {
                pose(p, d, ShadowData.LOW);
                d.movedAt = now;
                d.spend(3);
                ShadowLogic.sound(p, ModSounds.SWING, 0.6f);
            }
            case STAND, WALL_END -> pose(p, d, 0);
            case LIE -> pose(p, d, ShadowData.PRONE);
            case KIP -> {
                pose(p, d, 0);
                d.movedAt = now;
                ShadowLogic.act(p, Act.KIP);
                ShadowLogic.sound(p, ModSounds.SWING, 1.1f);
                // Ноги, що злітають угору, відштовхують тих, хто стояв над тілом
                for (LivingEntity e : ShadowLogic.enemies(p, p.getPos(), 2)) {
                    Skills.hit(p, e, 3 + d.level * 0.1f);
                    e.takeKnockback(0.8, p.getX() - e.getX(), p.getZ() - e.getZ());
                }
            }
            case WALL_JUMP -> {
                pose(p, d, 0);
                p.fallDistance = 0;
                d.spend(3);
                ShadowLogic.act(p, Act.WALL_JUMP);
                ShadowLogic.sound(p, ModSounds.STEP, 1.5f);
                p.getServerWorld().spawnParticles(ModParticles.DROP, p.getX(), p.getY() + 0.2, p.getZ(), 8, 0.2, 0.1, 0.2, 0.05);
            }
            case WALL_LEFT, WALL_RIGHT -> {
                p.fallDistance = 0;
                pose(p, d, what == WALL_LEFT ? ShadowData.WALL_LEFT : ShadowData.WALL_RIGHT);
            }
            case TUMBLE -> d.tumbleUntil = now + 14;
            default -> {
            }
        }
    }

    /** Одна з поз або жодної; разом із нею міняється розмір тіла. */
    private static void pose(ServerPlayerEntity p, ShadowData d, int flag) {
        int was = d.flags & POSES;
        if (was == flag) {
            d.poseAt = p.getWorld().getTime();
            return;
        }
        d.flags = d.flags & ~POSES | flag;
        d.poseAt = p.getWorld().getTime();
        if (((was | flag) & (ShadowData.LOW | ShadowData.PRONE)) != 0) p.calculateDimensions();
    }

    static void tick(ServerPlayerEntity p, ShadowData d) {
        long now = p.getWorld().getTime(), since = now - d.poseAt;
        int flag = d.flags & POSES;
        if (flag != 0) {
            boolean over = p.hasVehicle() || p.isSleeping() || p.isFallFlying() || p.isSubmergedInWater() || d.has(ShadowData.PUDDLE) || d.has(ShadowData.MEDITATE);
            if (flag == ShadowData.LOW && since > 34 || flag != ShadowData.LOW && flag != ShadowData.PRONE && since > 40) over = true;
            if (over) pose(p, d, 0);
            if ((flag & (ShadowData.WALL_LEFT | ShadowData.WALL_RIGHT)) != 0) p.fallDistance = 0;
        }
        if (!d.plunging) return;
        // Удар у падінні: що вище почав, то ширша й важча хвиля
        p.fallDistance = 0;
        if (p.isOnGround() || p.isTouchingWater()) {
            d.plunging = false;
            double height = Math.max(0, d.plungeY - p.getY());
            d.plungedAt = now;
            if (height < 1.2) return;
            Path.done(p, Path.PLUNGE);
            ShadowWeapon w = p.getMainHandStack().getItem() instanceof ShadowWeaponItem i ? i.weapon : ShadowWeapon.SWORD;
            float damage = (float) w.damage * 0.8f + (float) Math.min(26, height * 1.4) + d.level * 0.16f;
            Skills.slam(p, 2 + Math.min(4.2, height * 0.3), damage);
            if (height > 6) Skills.spikes(p, p.getPos(), 1.6 + Math.min(3, height * 0.12), 0, 0.35);
        } else if (now - d.strikeAt > 200 || p.isClimbing() || p.getAbilities().flying || p.hasVehicle()) d.plunging = false;
    }

    // ---- Удари з руху ----

    static void strike(ServerPlayerEntity p, ShadowData d, int from) {
        if (from <= NONE || from > FROM_DASH || !(p.getMainHandStack().getItem() instanceof ShadowWeaponItem i) || i.weapon == ShadowWeapon.BOW) return;
        long now = p.getWorld().getTime();
        d.strike = from;
        d.strikeAt = now;
        d.landed = false;
        if (from == FALL && !p.isOnGround()) {
            d.plunging = true;
            d.plungeY = p.getY() + Math.min(p.fallDistance, 24);
        }
        ShadowLogic.act(p, Act.values()[Act.HIT_JUMP.ordinal() + from - 1]);
    }

    /** Звідки б'ють цієї миті. */
    static int from(ServerPlayerEntity p, ShadowData d) {
        if (d.landed) return NONE; // цей замах уже влучив
        long now = p.getWorld().getTime(), since = now - d.strikeAt;
        if (d.strike == FALL && (d.plunging || now >= d.plungedAt && now - d.plungedAt <= 6)) return FALL;
        return since >= 0 && since <= 9 ? d.strike : NONE;
    }

    /** Наскільки сильніший удар, ніж той самий стоячи. */
    static float power(int from) {
        return switch (from) {
            case JUMP -> 1.15f;
            case CROUCH -> 0.9f;
            case RUN -> 1.35f;
            case FROM_ROLL -> 1.3f;
            case FROM_SLIDE -> 1.1f;
            case FROM_DASH -> 1.4f;
            default -> 1;
        };
    }

    /** Що стається з тим, кого вдарили. */
    static void landed(ServerPlayerEntity p, ShadowData d, LivingEntity t, int from) {
        if (from == NONE || t.getMaxHealth() >= 100) return;
        switch (from) {
            case JUMP -> { // підкидає в повітря
                t.setVelocity(t.getVelocity().x * 0.3, 0.62, t.getVelocity().z * 0.3);
                t.velocityModified = true;
            }
            case CROUCH, PRONE, FROM_SLIDE -> { // збиває з ніг
                t.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOWNESS, 24, 5, false, false, false));
                t.addStatusEffect(new StatusEffectInstance(StatusEffects.WEAKNESS, 24, 1, false, false, false));
                if (from == FROM_SLIDE) t.addVelocity(0, 0.28, 0);
                t.velocityModified = true;
            }
            case RUN, FROM_DASH -> t.takeKnockback(0.7, p.getX() - t.getX(), p.getZ() - t.getZ());
            default -> {
            }
        }
    }

    static boolean trips(int from) {
        return from == CROUCH || from == PRONE || from == FROM_SLIDE;
    }

    // ---- Ухиляння ----

    /** false - шкода не проходить. */
    static boolean allowDamage(ServerPlayerEntity p, ShadowData d, DamageSource source, float amount) {
        long now = p.getWorld().getTime();
        if (source.isOf(DamageTypes.FALL)) {
            if (d.plunging || now - d.plungedAt <= 2 && now >= d.plungedAt) return false;
            if (now > d.tumbleUntil) return true;
            // Перекат гасить падіння
            d.tumbleUntil = 0;
            ShadowLogic.puff(p, 6);
            if (amount > 6) p.damage(source, (amount - 6) * 0.4f);
            return false;
        }
        if (now > d.dodgeUntil || source.getAttacker() == null || source.getAttacker() == p) return true;
        if (d.dodged) return false;
        // Ухилився саме від удару: тінь віддячує
        d.dodged = true;
        d.energy = Math.min(d.maxEnergy(), d.energy + 10);
        d.riposteUntil = now + 30;
        ServerWorld w = p.getServerWorld();
        w.spawnParticles(ParticleTypes.REVERSE_PORTAL, p.getX(), p.getY() + 0.8, p.getZ(), 24, 0.4, 0.5, 0.4, 0.05);
        ShadowLogic.fx(p, Net.Fx.at(Net.FX_DODGE, p.getPos().add(0, p.getHeight() * 0.5, 0), p.getId(), ShadowData.stage(d.level), 14));
        ShadowLogic.sound(p, ModSounds.PARRY, 1.6f);
        return false;
    }

    /** Куди дивиться тіло, уздовж землі. */
    static Vec3d ahead(PlayerEntity p) {
        float a = p.getYaw() * MathHelper.RADIANS_PER_DEGREE;
        return new Vec3d(-MathHelper.sin(a), 0, MathHelper.cos(a));
    }
}
