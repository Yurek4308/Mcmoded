package ua.shadowself.mixin;

import net.minecraft.entity.mob.CreeperEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ua.shadowself.Witness;

/** Тінь памʼятає, де рвонуло й звідки він прийшов. */
@Mixin(CreeperEntity.class)
public abstract class CreeperEntityMixin {
    @Inject(method = "explode", at = @At("HEAD"))
    private void shadowself$seen(CallbackInfo ci) {
        Witness.blast((CreeperEntity) (Object) this);
    }
}
