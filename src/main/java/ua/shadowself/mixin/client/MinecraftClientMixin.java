package ua.shadowself.mixin.client;

import net.minecraft.client.MinecraftClient;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import ua.shadowself.client.Movement;
import ua.shadowself.client.ShadowSelfClient;

/** Поки гравець у тілі тіні, його власні руки нічого не чіпають. */
@Mixin(MinecraftClient.class)
public abstract class MinecraftClientMixin {
    /** Удар у стрибку, у падінні чи з перекату починається ще до того, як гра порахує влучання. */
    @Inject(method = "doAttack", at = @At("HEAD"))
    private void shadowself$strike(CallbackInfoReturnable<Boolean> cir) {
        MinecraftClient mc = (MinecraftClient) (Object) this;
        if (mc.player != null && !ShadowSelfClient.controlling() && !mc.player.isRiding()) Movement.attack(mc.player);
    }

    @Inject(method = "doItemUse", at = @At("HEAD"), cancellable = true)
    private void shadowself$handsAway(CallbackInfo ci) {
        if (ShadowSelfClient.controlling()) ci.cancel();
    }
}
