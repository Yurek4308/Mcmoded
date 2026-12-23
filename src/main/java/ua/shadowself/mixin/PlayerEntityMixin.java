package ua.shadowself.mixin;

import net.minecraft.entity.EntityDimensions;
import net.minecraft.entity.EntityPose;
import net.minecraft.entity.player.PlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import ua.shadowself.Net;
import ua.shadowself.ShadowData;

/** Калюжа: тіло заввишки в чверть блока, яке не чіпляється за краї. */
@Mixin(PlayerEntity.class)
public abstract class PlayerEntityMixin {
    @Unique
    private static final EntityDimensions shadowself$PUDDLE = EntityDimensions.changing(0.5f, 0.2f).withEyeHeight(0.17f);

    @Unique
    private boolean shadowself$isPuddle() {
        PlayerEntity self = (PlayerEntity) (Object) this;
        // Розміри рахуються ще в конструкторі, коли гравця до кінця не створено
        return self.getGameProfile() != null && self.age > 0 && (Net.flags(self) & ShadowData.PUDDLE) != 0;
    }

    @Inject(method = "getBaseDimensions", at = @At("HEAD"), cancellable = true)
    private void shadowself$flat(EntityPose pose, CallbackInfoReturnable<EntityDimensions> cir) {
        if (shadowself$isPuddle()) cir.setReturnValue(shadowself$PUDDLE);
    }

    @Inject(method = "clipAtLedge", at = @At("HEAD"), cancellable = true)
    private void shadowself$flowDown(CallbackInfoReturnable<Boolean> cir) {
        if (shadowself$isPuddle()) cir.setReturnValue(false);
    }
}
