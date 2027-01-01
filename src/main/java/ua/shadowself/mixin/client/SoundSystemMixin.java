package ua.shadowself.mixin.client;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.client.sound.SoundInstance;
import net.minecraft.client.sound.SoundSystem;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import ua.shadowself.ShadowSelf;
import ua.shadowself.client.Options;

/** Гучність мода з його власних налаштувань. */
@Mixin(SoundSystem.class)
public abstract class SoundSystemMixin {
    @ModifyExpressionValue(method = "play(Lnet/minecraft/client/sound/SoundInstance;)V", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/sound/SoundInstance;getVolume()F"), require = 0)
    private float shadowself$loud(float loud, @Local(argsOnly = true) SoundInstance sound) {
        ua.shadowself.client.Muffle.hears(sound, loud);
        return sound.getId().getNamespace().equals(ShadowSelf.ID) ? loud * Options.sound() : loud;
    }
}
