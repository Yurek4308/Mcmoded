package ua.shadowself;

import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.attribute.EntityAttributeModifier;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.effect.StatusEffect;
import net.minecraft.entity.effect.StatusEffectCategory;
import net.minecraft.entity.mob.CreeperEntity;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.Vec3d;

public class ModEffects {
    /** Моб скований тінню: не ходить, не цілиться, крипер не вибухає. */
    public static final RegistryEntry<StatusEffect> BOUND = Registry.registerReference(Registries.STATUS_EFFECT,
            ShadowSelf.id("bound"), new BoundEffect()
                    .addAttributeModifier(EntityAttributes.GENERIC_MOVEMENT_SPEED, ShadowSelf.id("bound_speed"),
                            -1, EntityAttributeModifier.Operation.ADD_MULTIPLIED_TOTAL)
                    .addAttributeModifier(EntityAttributes.GENERIC_JUMP_STRENGTH, ShadowSelf.id("bound_jump"),
                            -1, EntityAttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));

    /** Від чорної матерії: +50% досвіду тіні. */
    public static final RegistryEntry<StatusEffect> GROWTH = Registry.registerReference(Registries.STATUS_EFFECT,
            ShadowSelf.id("growth"), new PlainEffect());

    public static void init() {
    }

    private static class PlainEffect extends StatusEffect {
        PlainEffect() {
            super(StatusEffectCategory.BENEFICIAL, 0x2A0F45);
        }
    }

    private static class BoundEffect extends StatusEffect {
        BoundEffect() {
            super(StatusEffectCategory.HARMFUL, 0x0B0612);
        }

        @Override
        public boolean canApplyUpdateEffect(int duration, int amplifier) {
            return true;
        }

        @Override
        public boolean applyUpdateEffect(LivingEntity e, int amplifier) {
            Vec3d v = e.getVelocity();
            e.setVelocity(0, Math.min(v.y, 0), 0);
            if (e instanceof MobEntity mob) {
                mob.getNavigation().stop();
                mob.setTarget(null);
            }
            if (e instanceof CreeperEntity creeper) creeper.setFuseSpeed(-1);
            // Щупальця навколо моба малює клієнт (ShadowFx), тут лише трохи диму
            if (e.getWorld() instanceof ServerWorld w && e.age % 10 == 0) {
                w.spawnParticles(ModParticles.WISP, e.getX(), e.getY() + 0.1, e.getZ(), 1, e.getWidth() * 0.4, 0.05, e.getWidth() * 0.4, 0.005);
            }
            return true;
        }
    }
}
