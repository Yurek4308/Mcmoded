package ua.shadowself.mixin;

import net.minecraft.entity.EntityDimensions;
import net.minecraft.entity.EntityPose;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.player.PlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import ua.shadowself.Limbs;
import ua.shadowself.Net;
import ua.shadowself.ShadowData;

/** У формі тіні можна повзти по стінах. */
@Mixin(LivingEntity.class)
public abstract class LivingEntityMixin {
    @Inject(method = "isClimbing", at = @At("RETURN"), cancellable = true)
    private void shadowself$climbWalls(CallbackInfoReturnable<Boolean> cir) {
        if (!cir.getReturnValue() && (Object) this instanceof PlayerEntity p && p.horizontalCollision
                && !p.isSpectator() && ((Net.flags(p) & (ShadowData.FORM | ShadowData.PUDDLE)) == ShadowData.FORM || (Net.flags(p) & ShadowData.MORPH) != 0 && ua.shadowself.Morph.climbs(p))) {
            cir.setReturnValue(true);
        }
    }

    /** Кого вкрила тиша, того ніхто не бачить. */
    @Inject(method = "canTarget(Lnet/minecraft/entity/LivingEntity;)Z", at = @At("HEAD"), cancellable = true)
    private void shadowself$hush(LivingEntity target, CallbackInfoReturnable<Boolean> cir) {
        if (target instanceof net.minecraft.server.network.ServerPlayerEntity p && (ua.shadowself.Curios.quiet(p) || ua.shadowself.Gloam.hides(p))) cir.setReturnValue(false);
        else if (target instanceof net.minecraft.server.network.ServerPlayerEntity p && (Object) this instanceof MobEntity m && (ua.shadowself.Morph.fools(m, p) || ua.shadowself.Echoes.fools(m, p) || ua.shadowself.Dread.scared(m, p) || ua.shadowself.Sky.hides(m, p) || ua.shadowself.FalseLight.charms(m) || m.getTarget() != p && m.getMaxHealth() < 100 && ua.shadowself.Tracker.holds(p) && m.squaredDistanceTo(p) > 100)) cir.setReturnValue(false);
    }

    /** У щілині камінь не душить: калюжа і є ця щілина. */
    @Inject(method = "isInsideWall", at = @At("HEAD"), cancellable = true)
    private void shadowself$slit(CallbackInfoReturnable<Boolean> cir) {
        if ((Object) this instanceof PlayerEntity p && p.age > 0 && (Net.flags(p) & ShadowData.PUDDLE) != 0) cir.setReturnValue(false);
    }

    /** Істоти з тіні розтікаються димом і краплями, а не ванільними квадратними хмарками. */
    @Inject(method = "addDeathParticles", at = @At("HEAD"), cancellable = true)
    private void shadowself$melts(CallbackInfo ci) {
        LivingEntity e = (LivingEntity) (Object) this;
        if (!net.minecraft.registry.Registries.ENTITY_TYPE.getId(e.getType()).getNamespace().equals(ua.shadowself.ShadowSelf.ID)) return;
        ci.cancel();
        float w = e.getWidth(), h = e.getHeight();
        for (int i = 0; i < 18; i++) e.getWorld().addParticle(i % 3 == 0 ? ua.shadowself.ModParticles.DROP : ua.shadowself.ModParticles.WISP, e.getX() + (e.getRandom().nextFloat() - 0.5) * w, e.getY() + e.getRandom().nextFloat() * h * 0.8, e.getZ() + (e.getRandom().nextFloat() - 0.5) * w,
                (e.getRandom().nextFloat() - 0.5) * 0.06, 0.02, (e.getRandom().nextFloat() - 0.5) * 0.06);
    }

    /** Без ніг тіло повзе по землі, тож і займає менше місця. */
    @Inject(method = "getDimensions", at = @At("RETURN"), cancellable = true)
    private void shadowself$low(EntityPose pose, CallbackInfoReturnable<EntityDimensions> cir) {
        if ((Object) this instanceof MobEntity m && pose != EntityPose.SLEEPING && Limbs.crawls(m)) cir.setReturnValue(cir.getReturnValue().scaled(1, 0.45f));
    }

    @Inject(method = "jump", at = @At("HEAD"), cancellable = true)
    private void shadowself$legless(CallbackInfo ci) {
        if ((Object) this instanceof MobEntity m && Limbs.crawls(m)) ci.cancel();
    }

    /** Один удар чужої тіні не забирає все здоров'я відразу. */
    @Inject(method = "modifyAppliedDamage", at = @At("RETURN"), cancellable = true)
    private void shadowself$fair(net.minecraft.entity.damage.DamageSource source, float amount, org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable<Float> cir) {
        if (source.getAttacker() instanceof net.minecraft.server.network.ServerPlayerEntity by && by != (Object) this) cir.setReturnValue(ua.shadowself.Gloam.ambush(by, (LivingEntity) (Object) this) * cir.getReturnValueF());
        float most = ua.shadowself.Wits.most((LivingEntity) (Object) this, source);
        if (most > 0 && cir.getReturnValueF() > most) cir.setReturnValue(most);
    }
}
