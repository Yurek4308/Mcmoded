package ua.shadowself.mixin;

import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ua.shadowself.Eclipse;

/** Поки сонце чорне, для гри надворі ніч: нежить не горить, а з темряви виходять ті, що й уночі. */
@Mixin(World.class)
public class WorldMixin {
    @Shadow
    private int ambientDarkness;

    @Inject(method = "calculateAmbientDarkness", at = @At("TAIL"))
    private void shadowself$eclipse(CallbackInfo ci) {
        float k = Eclipse.depth((World) (Object) this, 0);
        if (k > 0) ambientDarkness = Math.max(ambientDarkness, (int) (11 * k));
    }
}
