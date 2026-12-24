package ua.shadowself.mixin;

import net.minecraft.server.network.ServerPlayNetworkHandler;
import net.minecraft.server.network.ServerPlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ua.shadowself.ShadowData;

/** Крила, повзання стінами й калюжа на стелі - не шахрайство: сервер за них не викидає. */
@Mixin(ServerPlayNetworkHandler.class)
public abstract class ServerPlayNetworkHandlerMixin {
    @Shadow
    public ServerPlayerEntity player;
    @Shadow
    private int floatingTicks;

    @Inject(method = "tick", at = @At("HEAD"))
    private void shadowself$mayFloat(CallbackInfo ci) {
        if ((ShadowData.flagsOf(player) & (ShadowData.WINGS | ShadowData.FORM | ShadowData.PUDDLE)) != 0) floatingTicks = 0;
    }
}
