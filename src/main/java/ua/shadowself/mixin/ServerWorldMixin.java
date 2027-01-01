package ua.shadowself.mixin;

import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.event.GameEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ua.shadowself.Sightless;

/** Сліпий чує все, що чує відлуння. */
@Mixin(ServerWorld.class)
public class ServerWorldMixin {
    @Inject(method = "emitGameEvent(Lnet/minecraft/registry/entry/RegistryEntry;Lnet/minecraft/util/math/Vec3d;Lnet/minecraft/world/event/GameEvent$Emitter;)V", at = @At("HEAD"), cancellable = true)
    private void shadowself$heard(RegistryEntry<GameEvent> event, Vec3d at, GameEvent.Emitter from, CallbackInfo ci) {
        if (ua.shadowself.Hush.mutes(event, from)) {
            ci.cancel();
            return;
        }
        Sightless.event((ServerWorld) (Object) this, event, at, from);
    }
}
