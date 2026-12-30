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
        if (target instanceof net.minecraft.server.network.ServerPlayerEntity p && ua.shadowself.Curios.quiet(p)) cir.setReturnValue(false);
        else if (target instanceof net.minecraft.server.network.ServerPlayerEntity p && (Object) this instanceof MobEntity m && (ua.shadowself.Morph.fools(m, p) || ua.shadowself.Echoes.fools(m, p) || ua.shadowself.Dread.scared(m, p) || ua.shadowself.Sky.hides(m, p))) cir.setReturnValue(false);
    }

    /** У щілині камінь не душить: калюжа і є ця щілина. */
    @Inject(method = "isInsideWall", at = @At("HEAD"), cancellable = true)
    private void shadowself$slit(CallbackInfoReturnable<Boolean> cir) {
        if ((Object) this instanceof PlayerEntity p && p.age > 0 && (Net.flags(p) & ShadowData.PUDDLE) != 0) cir.setReturnValue(false);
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
}
