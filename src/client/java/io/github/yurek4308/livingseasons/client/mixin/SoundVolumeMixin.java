package io.github.yurek4308.livingseasons.client.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import io.github.yurek4308.livingseasons.client.Muffle;
import net.minecraft.client.sounds.SoundEngine;
import net.minecraft.sounds.SoundSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Fresh snow swallows sound: in a quiet snowfall everything around is softer. Left out quietly where the game works out loudness in another way. */
@Mixin(SoundEngine.class)
abstract class SoundVolumeMixin {
	@ModifyReturnValue(method = "calculateVolume(FLnet/minecraft/sounds/SoundSource;)F", require = 0, at = @At("RETURN"))
	private float livingseasons$muffled(float volume, float asked, SoundSource source) {
		return volume * Muffle.of(source);
	}
}
