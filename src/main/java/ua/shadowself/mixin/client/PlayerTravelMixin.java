package ua.shadowself.mixin.client;

import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.math.Vec3d;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ua.shadowself.client.PuddleCrawl;

/** Калюжа рухається за власними правилами: по стінах і стелі. */
@Mixin(PlayerEntity.class)
public abstract class PlayerTravelMixin {
    @Inject(method = "travel", at = @At("HEAD"), cancellable = true)
    private void shadowself$crawl(Vec3d input, CallbackInfo ci) {
        if ((Object) this instanceof ClientPlayerEntity p && PuddleCrawl.travel(p)) ci.cancel();
    }
}
