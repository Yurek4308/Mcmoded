package ua.shadowself.mixin.client;

import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.util.SkinTextures;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import ua.shadowself.Net;
import ua.shadowself.ShadowData;
import ua.shadowself.client.ShadowEntityRenderer;

/** У формі тіні скін гравця стає чорним силуетом. */
@Mixin(AbstractClientPlayerEntity.class)
public abstract class AbstractClientPlayerEntityMixin {
    @Inject(method = "getSkinTextures", at = @At("RETURN"), cancellable = true)
    private void shadowself$silhouette(CallbackInfoReturnable<SkinTextures> cir) {
        int flags = Net.flags((AbstractClientPlayerEntity) (Object) this);
        SkinTextures s = cir.getReturnValue();
        // Звичайний плащ заважав би крилам і плащу з тіні
        if ((flags & (ShadowData.WINGS | ShadowData.ARMOR)) != 0 && s.capeTexture() != null) cir.setReturnValue(s = new SkinTextures(s.texture(), s.textureUrl(), null, s.elytraTexture(), s.model(), s.secure()));
        if ((flags & ShadowData.FORM) == 0) return;
        cir.setReturnValue(new SkinTextures(ShadowEntityRenderer.SILHOUETTE, null, null, null, s.model(), s.secure()));
    }
}
