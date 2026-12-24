package ua.shadowself.mixin.client;

import net.minecraft.client.MinecraftClient;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ua.shadowself.client.ShadowSelfClient;

/** Поки гравець у тілі тіні, його власні руки нічого не чіпають. */
@Mixin(MinecraftClient.class)
public abstract class MinecraftClientMixin {
    @Inject(method = "doItemUse", at = @At("HEAD"), cancellable = true)
    private void shadowself$handsAway(CallbackInfo ci) {
        if (ShadowSelfClient.controlling()) ci.cancel();
    }
}
