package ua.shadowself.mixin;

import net.minecraft.entity.mob.MobEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ua.shadowself.Bout;

/** На мирній складності чудовиська зникають, але бійці в колі нікого не чіпають, тож лишаються. */
@Mixin(MobEntity.class)
public abstract class MobEntityMixin {
    @Inject(method = "checkDespawn", at = @At("HEAD"), cancellable = true)
    private void shadowself$stays(CallbackInfo ci) {
        if (Bout.puppet((MobEntity) (Object) this)) ci.cancel();
    }
}
