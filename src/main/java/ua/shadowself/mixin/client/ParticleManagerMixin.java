package ua.shadowself.mixin.client;

import net.minecraft.client.particle.ParticleManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ua.shadowself.client.Halt;

/** Поки мить стоїть, іскри, дим і бризки висять у повітрі. */
@Mixin(ParticleManager.class)
public class ParticleManagerMixin {
    @Inject(method = "tick", at = @At("HEAD"), cancellable = true)
    private void shadowself$still(CallbackInfo ci) {
        if (Halt.on()) ci.cancel();
    }

    @ModifyVariable(method = "renderParticles", at = @At("HEAD"), argsOnly = true)
    private float shadowself$frozen(float delta) {
        return Halt.on() ? 1 : delta;
    }
}
