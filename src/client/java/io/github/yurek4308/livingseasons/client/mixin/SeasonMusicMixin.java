package io.github.yurek4308.livingseasons.client.mixin;

import io.github.yurek4308.livingseasons.client.SeasonMusic;
import net.minecraft.client.Minecraft;
import net.minecraft.sounds.Music;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Now and then the music of the season instead of the usual one. Left out quietly if the game picks its music another way. */
@Mixin(Minecraft.class)
abstract class SeasonMusicMixin {
	@Inject(method = "getSituationalMusic", require = 0, at = @At("RETURN"), cancellable = true)
	private void livingseasons$seasonalMusic(CallbackInfoReturnable<Music> info) {
		Music chosen = SeasonMusic.choose((Minecraft) (Object) this, info.getReturnValue());
		if (chosen != info.getReturnValue()) {
			info.setReturnValue(chosen);
		}
	}
}
