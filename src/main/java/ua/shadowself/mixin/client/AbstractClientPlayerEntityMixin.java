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
import ua.shadowself.client.Twin;

/** У формі тіні скін гравця стає чорним силуетом. */
@Mixin(AbstractClientPlayerEntity.class)
public abstract class AbstractClientPlayerEntityMixin {
    @Inject(method = "getSkinTextures", at = @At("RETURN"), cancellable = true)
    private void shadowself$silhouette(CallbackInfoReturnable<SkinTextures> cir) {
        int flags = Net.flags((AbstractClientPlayerEntity) (Object) this);
        SkinTextures s = cir.getReturnValue();
        // Звичайний плащ заважав би крилам і плащу з тіні
        if ((flags & (ShadowData.WINGS | ShadowData.ARMOR)) != 0 && s.capeTexture() != null) cir.setReturnValue(s = new SkinTextures(s.texture(), s.textureUrl(), null, s.elytraTexture(), s.model(), s.secure()));
        // У Безодні вони міняються місцями: гравець темний, а обличчя в його тіні
        boolean swapped = !((Object) this instanceof Twin) && ((AbstractClientPlayerEntity) (Object) this).getWorld().getRegistryKey() == ua.shadowself.Abyss.WORLD;
        if ((flags & (ShadowData.FORM | ShadowData.SPIRIT)) == 0 && !swapped) return;
        cir.setReturnValue(new SkinTextures(ShadowEntityRenderer.SILHOUETTE, null, null, null, s.model(), s.secure()));
    }

    /** Ривок ледь ширить поле зору. */
    @Inject(method = "getFovMultiplier", at = @At("RETURN"), cancellable = true)
    private void shadowself$rush(CallbackInfoReturnable<Float> cir) {
        if ((Object) this != net.minecraft.client.MinecraftClient.getInstance().player) return;
        float k = ua.shadowself.client.Movement.fov(net.minecraft.client.MinecraftClient.getInstance().getRenderTickCounter().getTickDelta(false));
        if (k > 1.001f) cir.setReturnValue(cir.getReturnValue() * k);
    }
}
