package ua.shadowself.mixin;

import net.minecraft.entity.ItemEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ua.shadowself.ShadowWeaponItem;

/** Викинута зброя з тіні розсіюється, її не можна передати чи втратити. */
@Mixin(ItemEntity.class)
public abstract class ItemEntityMixin {
    @Inject(method = "tick", at = @At("HEAD"), cancellable = true)
    private void shadowself$dissolve(CallbackInfo ci) {
        ItemEntity self = (ItemEntity) (Object) this;
        if (!self.getWorld().isClient && self.getStack().getItem() instanceof ShadowWeaponItem) {
            self.discard();
            ci.cancel();
        }
    }
}
