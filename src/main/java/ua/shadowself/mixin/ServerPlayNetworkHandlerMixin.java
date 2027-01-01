package ua.shadowself.mixin;

import net.minecraft.network.packet.c2s.play.VehicleMoveC2SPacket;
import net.minecraft.server.network.ServerPlayNetworkHandler;
import net.minecraft.server.network.ServerPlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ua.shadowself.ShadowData;
import ua.shadowself.ShadowSteed;

/** Крила, повзання стінами й калюжа на стелі - не шахрайство: сервер за них не викидає. */
@Mixin(ServerPlayNetworkHandler.class)
public abstract class ServerPlayNetworkHandlerMixin {
    @Shadow
    public ServerPlayerEntity player;
    @Shadow
    private int floatingTicks;

    /** Скакун щойно перенісся крізь тінь: рух зі старого місця, що ще в дорозі, повернув би його назад. */
    @Inject(method = "onVehicleMove", at = @At(value = "INVOKE", target = "Lnet/minecraft/network/NetworkThreadUtils;forceMainThread(Lnet/minecraft/network/packet/Packet;Lnet/minecraft/network/listener/PacketListener;Lnet/minecraft/server/world/ServerWorld;)V", shift = At.Shift.AFTER), cancellable = true)
    private void shadowself$stale(VehicleMoveC2SPacket packet, CallbackInfo ci) {
        if (player.getVehicle() instanceof ShadowSteed s && s.stale(packet.getX(), packet.getY(), packet.getZ())) ci.cancel();
    }

    @Inject(method = "tick", at = @At("HEAD"))
    private void shadowself$mayFloat(CallbackInfo ci) {
        if (player.getVehicle() instanceof ShadowSteed || ua.shadowself.Brolly.glides(player) || ua.shadowself.Uprain.light(player)) floatingTicks = 0;
        if ((ShadowData.flagsOf(player) & (ShadowData.WINGS | ShadowData.FORM | ShadowData.PUDDLE)) != 0) floatingTicks = 0;
    }
}
