package ua.shadowself.mixin;

import net.minecraft.entity.EntityDimensions;
import net.minecraft.entity.EntityPose;
import net.minecraft.entity.player.PlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import ua.shadowself.Net;
import ua.shadowself.ShadowData;

/** Калюжа: тіло тонше за найвужчу щілину, яке не чіпляється за краї. */
@Mixin(PlayerEntity.class)
public abstract class PlayerEntityMixin {
    @Unique
    private static final EntityDimensions shadowself$PUDDLE = EntityDimensions.changing(0.36f, 0.18f).withEyeHeight(0.15f);

    @Unique
    private boolean shadowself$isPuddle() {
        PlayerEntity self = (PlayerEntity) (Object) this;
        // Розміри рахуються ще в конструкторі, коли гравця до кінця не створено
        return self.getGameProfile() != null && self.age > 0 && (Net.flags(self) & ShadowData.PUDDLE) != 0;
    }

    /** Підкат: тіло стелиться землею й проходить під блоком. */
    @Unique
    private static final EntityDimensions shadowself$LOW = EntityDimensions.changing(0.6f, 0.9f).withEyeHeight(0.62f);

    @Unique
    private int shadowself$flags() {
        PlayerEntity self = (PlayerEntity) (Object) this;
        return self.getGameProfile() != null && self.age > 0 ? Net.flags(self) : 0;
    }

    /** Лежачи гравець повзе, доки сам не встане. */
    @Inject(method = "updatePose", at = @At("HEAD"), cancellable = true)
    private void shadowself$lie(CallbackInfo ci) {
        if ((shadowself$flags() & ShadowData.PRONE) == 0) return;
        ((PlayerEntity) (Object) this).setPose(EntityPose.SWIMMING);
        ci.cancel();
    }

    @Inject(method = "getBaseDimensions", at = @At("HEAD"), cancellable = true)
    private void shadowself$flat(EntityPose pose, CallbackInfoReturnable<EntityDimensions> cir) {
        if ((shadowself$flags() & ShadowData.LOW) != 0) {
            cir.setReturnValue(shadowself$LOW);
            return;
        }
        if (shadowself$isPuddle()) {
            cir.setReturnValue(shadowself$PUDDLE);
            return;
        }
        // У чужій шкурі й тіло чуже: і зріст, і очі
        if (pose != EntityPose.SLEEPING && (shadowself$flags() & ShadowData.MORPH) != 0) {
            net.minecraft.entity.EntityType<?> t = ua.shadowself.Morph.of((PlayerEntity) (Object) this);
            if (t != null) cir.setReturnValue(ua.shadowself.Morph.body(t));
        }
    }

    @Inject(method = "shouldDismount", at = @At("HEAD"), cancellable = true)
    private void shadowself$carried(CallbackInfoReturnable<Boolean> cir) {
        if (((PlayerEntity) (Object) this).getVehicle() instanceof ua.shadowself.OddShadow s && s.holds() || ((PlayerEntity) (Object) this).getVehicle() instanceof ua.shadowself.Sightless || ((PlayerEntity) (Object) this).getVehicle() instanceof ua.shadowself.Hush || ((PlayerEntity) (Object) this).getVehicle() instanceof ua.shadowself.Rime) cir.setReturnValue(false);
    }

    @Inject(method = "clipAtLedge", at = @At("HEAD"), cancellable = true)
    private void shadowself$flowDown(CallbackInfoReturnable<Boolean> cir) {
        if (shadowself$isPuddle()) cir.setReturnValue(false);
    }
}
