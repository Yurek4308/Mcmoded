package ua.shadowself;

import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.boss.WitherEntity;
import net.minecraft.entity.boss.dragon.EnderDragonEntity;
import net.minecraft.entity.passive.MerchantEntity;
import net.minecraft.entity.effect.StatusEffectCategory;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.mob.Monster;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.Vec3d;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Що тінь уміє після того, як зʼїла моба. */
public enum Absorbed {
    BLAST, WARP, FIRE, ARROWS, WEB, HORDE, WITCH, SOAR, BEAM, SONIC, FANGS, DECAY, FIREBALL, FIST, SWIFT, FEAST, FURY;

    private static final Map<EntityType<?>, Absorbed> KNOWN = new HashMap<>();

    static {
        put(BLAST, EntityType.CREEPER);
        put(WARP, EntityType.ENDERMAN, EntityType.ENDERMITE, EntityType.SHULKER);
        put(FIRE, EntityType.BLAZE, EntityType.MAGMA_CUBE, EntityType.STRIDER);
        put(ARROWS, EntityType.SKELETON, EntityType.STRAY, EntityType.BOGGED, EntityType.PILLAGER, EntityType.LLAMA);
        put(WEB, EntityType.SPIDER, EntityType.CAVE_SPIDER, EntityType.SILVERFISH);
        put(HORDE, EntityType.ZOMBIE, EntityType.HUSK, EntityType.DROWNED, EntityType.ZOMBIE_VILLAGER, EntityType.ZOMBIFIED_PIGLIN);
        put(WITCH, EntityType.WITCH, EntityType.AXOLOTL, EntityType.ALLAY);
        put(SOAR, EntityType.PHANTOM, EntityType.BREEZE, EntityType.SLIME, EntityType.RABBIT, EntityType.GOAT, EntityType.PARROT, EntityType.BAT, EntityType.BEE);
        put(BEAM, EntityType.GUARDIAN);
        put(SONIC, EntityType.WARDEN, EntityType.ELDER_GUARDIAN);
        put(FANGS, EntityType.EVOKER, EntityType.VEX);
        put(DECAY, EntityType.WITHER_SKELETON);
        put(FIREBALL, EntityType.GHAST);
        put(FIST, EntityType.IRON_GOLEM, EntityType.RAVAGER, EntityType.HOGLIN, EntityType.ZOGLIN, EntityType.POLAR_BEAR, EntityType.PANDA);
        put(SWIFT, EntityType.HORSE, EntityType.DONKEY, EntityType.MULE, EntityType.WOLF, EntityType.FOX, EntityType.OCELOT, EntityType.CAT, EntityType.DOLPHIN, EntityType.CAMEL);
    }

    private static void put(Absorbed kind, EntityType<?>... types) {
        for (EntityType<?> t : types) KNOWN.put(t, kind);
    }

    /** Мобам з інших модів теж знайдеться сила: ворожі дають лють, мирні - ситість. */
    public static Absorbed of(LivingEntity e) {
        return KNOWN.getOrDefault(e.getType(), e instanceof Monster ? FURY : FEAST);
    }

    public static Absorbed byName(String name) {
        for (Absorbed a : values()) if (a.name().equals(name)) return a;
        return null;
    }

    /** Сила пішла: у кожної стихії свій рисунок довкола того, хто її випустив. */
    boolean use(ServerPlayerEntity p, ShadowData d) {
        Vec3d from = p.getPos();
        if (!cast(p, d)) return false;
        ShadowLogic.fx(p, Net.Fx.essence(p, Net.Fx.CAST, ordinal(), 0, 1, this == WEB || this == DECAY || this == WITCH ? 40 : this == HORDE || this == FEAST ? 34 : 24));
        if (this == WARP) ShadowLogic.fx(p, Net.Fx.essence(from, Net.Fx.STRIKE, ordinal(), 1.5f, 20));
        return true;
    }

    /** Скільки триває рисунок удару. */
    int lasts() {
        return this == WEB || this == DECAY || this == FIRE || this == FEAST || this == WITCH ? 24 : this == ARROWS || this == HORDE ? 28 : 17;
    }

    private boolean cast(ServerPlayerEntity p, ShadowData d) {
        ServerWorld w = p.getServerWorld();
        Vec3d look = p.getRotationVector();
        float power = d.level * 0.25f;
        switch (this) {
            case BLAST -> Skills.burst(p, p.getPos(), 5.5, 14 + power * 1.4f);
            case WARP -> {
                return Skills.step(p, d, 24 + d.level * 0.5, false);
            }
            case FIRE -> {
                for (int i = 0; i < 5; i++) {
                    ShadowBolt b = Skills.bolt(p, 6 + power, p.getPitch(), p.getYaw() + (i - 2) * 5, 1.8f, 2);
                    b.fire = true;
                }
            }
            case ARROWS -> {
                for (int i = 0; i < 9; i++) Skills.bolt(p, 5 + power, p.getPitch(), p.getYaw() + (i - 4) * 4, 2.8f, 2);
            }
            case WEB -> {
                List<LivingEntity> near = ShadowLogic.enemies(p, p.getPos(), 9);
                for (LivingEntity e : near) Skills.hold(p, e, 100);
                if (near.isEmpty()) {
                    ShadowLogic.say(p, "no_target");
                    return false;
                }
            }
            case HORDE -> {
                for (int i = 0; i < 4; i++) ShadowEntity.release(p, d, ShadowEntity.Mode.GUARD, p.getPos()).temporary(500);
            }
            case WITCH -> {
                p.heal(10 + power);
                Skills.cleanse(p);
                p.addStatusEffect(new StatusEffectInstance(StatusEffects.REGENERATION, 160, 1));
            }
            case SOAR -> {
                p.setVelocity(look.x * 0.8, 1.6, look.z * 0.8);
                p.velocityModified = true;
                p.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOW_FALLING, 160));
            }
            case BEAM -> Skills.beam(p, 18, 1.0, 10 + power * 1.5f);
            case SONIC -> Skills.beam(p, 26, 2.2, 26 + power * 2);
            case FANGS -> Skills.spikeLine(p, 14, 1.5, 9 + power, 0.5);
            case DECAY -> {
                for (LivingEntity e : ShadowLogic.enemies(p, p.getPos(), 7)) {
                    Skills.hit(p, e, 5 + power);
                    e.addStatusEffect(new StatusEffectInstance(StatusEffects.WITHER, 160, 2), p);
                }
                ShadowLogic.fx(p, Net.Fx.at(Net.FX_RING, p.getPos(), 7, 0, 16));
            }
            case FIREBALL -> {
                ShadowBolt b = Skills.bolt(p, 8, p.getPitch(), p.getYaw(), 1.7f, 0);
                b.boom = 5;
                b.boomDamage = 16 + power * 1.5f;
                b.fire = true;
            }
            case FIST -> {
                for (LivingEntity e : Skills.cone(p, 6, 0.2)) {
                    Skills.hit(p, e, 12 + power * 1.4f);
                    e.setVelocity(look.x * 0.5, 1.2, look.z * 0.5);
                    e.velocityModified = true;
                }
                ShadowLogic.fx(p, Net.Fx.at(Net.FX_RING, p.getPos(), 5, 0, 14));
            }
            case SWIFT -> {
                p.addStatusEffect(new StatusEffectInstance(StatusEffects.SPEED, 400, 3));
                p.addStatusEffect(new StatusEffectInstance(StatusEffects.JUMP_BOOST, 400, 1));
            }
            case FEAST -> {
                p.getHungerManager().add(10, 0.8f);
                p.heal(6);
            }
            case FURY -> {
                p.addStatusEffect(new StatusEffectInstance(StatusEffects.STRENGTH, 300, 2));
                p.addStatusEffect(new StatusEffectInstance(StatusEffects.SPEED, 300, 1));
            }
        }
        ShadowLogic.puff(p, 14);
        return true;
    }

    /** Чи може тінь проковтнути цього моба просто зараз. */
    public static boolean edible(ShadowData d, LivingEntity e) {
        // Без дракона Краю й Візера світ не піде далі, а жителів і названих улюбленців шкода
        if (e instanceof EnderDragonEntity || e instanceof WitherEntity || e instanceof MerchantEntity || e.hasCustomName()) return false;
        if (!(e instanceof MobEntity) || e.getMaxHealth() >= 300 && d.level < 45 || e instanceof RebelShadow || e instanceof RiftShade || e instanceof RiftLord) return false;
        return e.getHealth() <= e.getMaxHealth() * (e.getWorld().getTime() < d.comboUntil ? 0.7f : 0.4f) || e.getMaxHealth() <= 8 + d.level * 0.4f;
    }

    static boolean harmful(StatusEffectInstance e) {
        return e.getEffectType().value().getCategory() == StatusEffectCategory.HARMFUL;
    }
}
