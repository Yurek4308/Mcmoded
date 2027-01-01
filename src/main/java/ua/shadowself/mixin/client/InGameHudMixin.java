package ua.shadowself.mixin.client;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.hud.InGameHud;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Хто тебе схопив, той не скакун: його сердець під руками не видно. */
@Mixin(InGameHud.class)
public class InGameHudMixin {
    @Inject(method = "getRiddenEntity", at = @At("HEAD"), cancellable = true)
    private void shadowself$captor(CallbackInfoReturnable<LivingEntity> cir) {
        MinecraftClient mc = MinecraftClient.getInstance();
        Entity v = mc.player == null ? null : mc.player.getVehicle();
        if (v instanceof ua.shadowself.Hush || v instanceof ua.shadowself.Rime || v instanceof ua.shadowself.Sightless || v instanceof ua.shadowself.StiltRide) cir.setReturnValue(null);
    }

    /** У ніч без імен річ у руці теж ніяк не зветься. */
    @Inject(method = "renderHeldItemTooltip", at = @At("HEAD"), cancellable = true)
    private void shadowself$nameless(net.minecraft.client.gui.DrawContext ctx, org.spongepowered.asm.mixin.injection.callback.CallbackInfo ci) {
        if (ua.shadowself.client.Erase.hides()) ci.cancel();
    }
}
