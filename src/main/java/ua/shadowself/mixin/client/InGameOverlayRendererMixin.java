package ua.shadowself.mixin.client;

import net.minecraft.block.BlockState;
import net.minecraft.client.gui.hud.InGameOverlayRenderer;
import net.minecraft.entity.player.PlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import ua.shadowself.Net;
import ua.shadowself.ShadowData;

/** Калюжа в потрісканій цеглі бачить щілину, а не цеглу на весь екран. */
@Mixin(InGameOverlayRenderer.class)
public abstract class InGameOverlayRendererMixin {
    @Inject(method = "getInWallBlockState", at = @At("HEAD"), cancellable = true)
    private static void shadowself$slit(PlayerEntity p, CallbackInfoReturnable<BlockState> cir) {
        if ((Net.flags(p) & ShadowData.PUDDLE) != 0) cir.setReturnValue(null);
    }
}
