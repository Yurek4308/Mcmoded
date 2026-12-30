package ua.shadowself.mixin;

import net.minecraft.entity.Entity;
import net.minecraft.world.tick.TickManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import ua.shadowself.Still;

/** Зупинена мить: хто потрапив у неї, той пропускає свої тіки. */
@Mixin(TickManager.class)
public class TickManagerMixin {
    @Inject(method = "shouldSkipTick", at = @At("HEAD"), cancellable = true)
    private void shadowself$still(Entity e, CallbackInfoReturnable<Boolean> cir) {
        if (Still.holds(e)) cir.setReturnValue(true);
    }
}
